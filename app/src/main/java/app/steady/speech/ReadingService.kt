package app.steady.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import app.steady.data.t
import app.steady.MainActivity
import app.steady.R

/**
 * Keeps the app alive while cards are read aloud, so reading carries on (card after card) with the screen locked.
 * Shows a small notification with the card's title and a Stop button.
 */
class ReadingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Speaker.current?.stop()
            running = false
            stopSelf()
            return START_NOT_STICKY
        }
        val n = build(this, intent?.getStringExtra(EXTRA_TITLE) ?: "Reading your card")
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(ID, n)
            running = true
        } catch (_: Exception) {
            running = false
            stopSelf()
        }
        starting = false
        // reading ended before we were even here
        if (!wanted) { running = false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "reading"
        private const val ID = 7
        private const val ACTION_STOP = "app.steady.STOP_READING"
        private const val EXTRA_TITLE = "title"
        @Volatile private var running = false
        /** asked for, but not there yet: Android closes the app if we stop the service in that moment */
        @Volatile private var starting = false
        @Volatile private var wanted = false

        private fun build(ctx: Context, title: String): Notification {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, t("Reading aloud"), NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val stop = PendingIntent.getService(
                ctx, 1, Intent(ctx, ReadingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
            return Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(t("Reading aloud"))
                .setContentText(t(title))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(Notification.Action.Builder(null, t("Stop"), stop).build())
                .build()
        }

        /** Starts the service, or just updates its notification when it's already running (e.g. the next card). */
        fun start(ctx: Context, title: String) {
            wanted = true
            if (starting) return
            if (running) {
                try { ctx.getSystemService(NotificationManager::class.java).notify(ID, build(ctx, title)) } catch (_: Exception) { }
                return
            }
            val i = Intent(ctx, ReadingService::class.java).putExtra(EXTRA_TITLE, title)
            try {
                starting = true
                ctx.startForegroundService(i)
            } catch (_: Exception) { starting = false }
        }

        fun end(ctx: Context) {
            wanted = false
            if (starting) return // it stops itself as soon as it's there
            running = false
            try { ctx.stopService(Intent(ctx, ReadingService::class.java)) } catch (_: Exception) { }
        }
    }
}
