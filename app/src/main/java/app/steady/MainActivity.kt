package app.steady

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import app.steady.data.Backup
import app.steady.data.Library
import app.steady.data.Store
import app.steady.mind.Episodes
import app.steady.mind.MindStore
import app.steady.reminder.Reminders
import app.steady.speech.Speaker
import app.steady.ui.SteadyApp

class MainActivity : ComponentActivity() {
    private lateinit var speaker: Speaker

    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) toast(if (Backup.write(this, uri)) "Progress saved" else "Couldn't save the backup")
    }
    private val loadBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (Backup.read(this, uri)) { toast("Progress restored"); recreate() } else toast("That file isn't a Steady backup")
        }
    }

    private fun toast(s: String) = android.widget.Toast.makeText(this, app.steady.data.t(s), android.widget.Toast.LENGTH_SHORT).show()

    /** The nudges of the daily practice; who only plays the story is never asked about notifications. */
    private fun nudge() {
        Reminders.schedule(this)
        val prefs = getSharedPreferences("steady", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("askedNotify", false) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("askedNotify", true).apply()
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra("lang")?.let { if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) app.steady.data.Lang.choose(this, it == "ar") }
        // test runs only: a man or a woman, and glasses
        if (BuildConfig.GAME_ONLY && applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 && savedInstanceState == null) intent.getStringExtra("hero")?.let { h -> val p = h.split(","); app.steady.data.Hero.change(this, woman = p[0] == "w", skin = p.getOrNull(1)?.toIntOrNull() ?: 1, scarf = p.getOrNull(2)?.toIntOrNull() ?: 0, hair = p.getOrNull(2)?.toIntOrNull()?.coerceAtMost(3) ?: 0, cloth = p.getOrNull(3)?.toIntOrNull() ?: 0, glasses = p.getOrNull(4) == "g", goal = p.getOrNull(5)?.toIntOrNull() ?: -1, made = true) }
        app.steady.data.Lang.start(this)
        app.steady.mind.Painted.init(this)
        // the app is always dark, so the clock and battery icons must be light
        val bar = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        val lib = Library.load(this)
        val store = Store(this, lib)
        speaker = Speaker(this)
        val mind = MindStore(this, Episodes.loadAll(this))
        if (store.remindersOn && store.onboarded && !app.steady.data.Lang.ar && !BuildConfig.GAME_ONLY) nudge()
        // test runs only (debug builds): open an episode at a given moment, or let it play itself
        val debug = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        val open = if (debug) intent.getStringExtra("ep") else null
        if (open != null) {
            app.steady.mind.Auto.watch()
            app.steady.mind.Auto.on = intent.getBooleanExtra("auto", false)
            app.steady.mind.Auto.at = intent.getStringExtra("at")
            app.steady.mind.Auto.slow = intent.getBooleanExtra("slow", false)
            app.steady.mind.Auto.told = intent.getBooleanExtra("told", false)
            mind.setAutoRead(app.steady.mind.Auto.told)
        }
        setContent {
            SteadyApp(lib, store, speaker, mind, onReminders = { on ->
                store.setReminders(on)
                if (on) nudge() else Reminders.cancel(this)
            }, onBackup = {
                saveBackup.launch("steady-backup-" + java.time.LocalDate.now() + ".json")
            }, onRestore = {
                loadBackup.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
            }, onLanguage = { arabic -> speaker.stop(); app.steady.data.Lang.choose(this, arabic); recreate() }, onHero = { speaker.stop(); recreate() }, open = open)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        speaker.shutdown()
    }
}
