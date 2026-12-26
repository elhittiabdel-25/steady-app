package app.steady.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.steady.MainActivity
import app.steady.R
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Reminders at 7:30 and 17:30 on weekdays, once at 11:00 on weekends.
 * Alarms set on the phone itself, set again after a restart.
 */
object Reminders {
    private const val CHANNEL = "nudges"
    private const val ACTION_TICK = "app.steady.REMINDER_TICK"
    private const val LATE_LIMIT_MS = 2 * 3_600_000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("steady", Context.MODE_PRIVATE)

    private fun slots(day: DayOfWeek): List<LocalTime> =
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) listOf(LocalTime.of(11, 0))
        else listOf(LocalTime.of(7, 30), LocalTime.of(17, 30))

    /** The next reminder time after now. */
    fun next(now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        for (d in 0..7) {
            val day = now.plusDays(d.toLong())
            for (t in slots(day.dayOfWeek)) {
                val at = day.with(t).withSecond(0).withNano(0)
                if (at.isAfter(now.plusSeconds(5))) return at
            }
        }
        return now.plusDays(1)
    }

    /** Human label of the next nudge, for the "done for today" message. */
    fun nextLabel(): String {
        val n = next()
        val time = "%d:%02d".format(n.hour, n.minute)
        return if (n.toLocalDate() == ZonedDateTime.now().toLocalDate()) "today at $time" else "tomorrow at $time".let {
            if (n.toLocalDate() == ZonedDateTime.now().toLocalDate().plusDays(1)) it else "on ${n.dayOfWeek.name.lowercase().replaceFirstChar { c -> c.uppercase() }} at $time"
        }
    }

    fun schedule(ctx: Context) {
        val p = prefs(ctx)
        app.steady.data.Lang.start(ctx)
        if (!p.getBoolean("remindersOn", true) || !p.getBoolean("onboarded", false) || app.steady.data.Lang.ar) { cancel(ctx); return }
        val target = next().toInstant().toEpochMilli()
        p.edit().putLong("remindAt", target).apply()
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, tick(ctx))
                return
            }
        } catch (_: SecurityException) {
        }
        am.setWindow(AlarmManager.RTC_WAKEUP, target, 10 * 60_000L, tick(ctx))
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(tick(ctx))
        prefs(ctx).edit().remove("remindAt").apply()
    }

    private fun tick(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun onTick(ctx: Context) {
        val p = prefs(ctx)
        val target = p.getLong("remindAt", 0L)
        val now = System.currentTimeMillis()
        app.steady.data.Lang.start(ctx)
        if (p.getBoolean("remindersOn", true) && p.getBoolean("onboarded", false) && !app.steady.data.Lang.ar && target != 0L && now >= target - 60_000L && now - target < LATE_LIMIT_MS) show(ctx)
        schedule(ctx)
    }

    fun show(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return false
        ctx.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily nudges", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "A nudge at the times you'd usually scroll"
            },
        )
        val hour = ZonedDateTime.now().hour
        val (title, text) = when {
            hour < 10 -> "Before you scroll" to "Today's card takes 2 minutes. Pick your sentence for today."
            hour >= 16 -> "How did today go?" to "Log one action from today, even a small one. It keeps your streak."
            else -> "Your weekly challenge is waiting" to "One small action today. Open Steady."
        }
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFFF2A541.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try { nm.notify(1, n); true } catch (_: SecurityException) { false }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == "app.steady.REMINDER_TICK") Reminders.onTick(ctx) else Reminders.schedule(ctx)
    }
}
