package app.steady.mind

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/**
 * Background sound for episodes: a loop for the place of the scene, and the score.
 * Every place has its own sound, made of real recordings (tools/sound/places.py); the score is real pieces (effects.py). All in assets/sound, sources in tools/sound/CREDITS.md.
 */
class Ambience(private val ctx: Context) {
    private var player: MediaPlayer? = null
    private var current: String? = null
    private val main = Handler(Looper.getMainLooper())
    private var fadeStep: Runnable? = null

    // how loud we want it, and how far it steps back while somebody speaks
    private var vol = 0f
    private var back = 1f
    private var backTo = 1f
    private fun put(p: MediaPlayer) = p.setVolume(vol * back, vol * back)

    /** Somebody speaks: the rest gets quieter ([to] = 1 is back to normal). Down quickly, up slowly. */
    fun under(to: Float) {
        if (to == backTo) return
        backTo = to
        val step = (to - back) / (if (to < back) 5 else 16)
        main.post(object : Runnable {
            override fun run() {
                if (backTo != to) return
                back = if (kotlin.math.abs(to - back) <= kotlin.math.abs(step)) to else back + step
                player?.let { try { put(it) } catch (_: Exception) { } }
                if (back != to) main.postDelayed(this, 45)
            }
        })
    }

    /** Play [name] (an assets/sound file without .ogg), or nothing when null. The old one fades out while the new one fades in. */
    fun play(name: String?, volume: Float) {
        if (name == current) { level(volume); return }
        leave()
        current = name ?: return
        try {
            // each mood has a few pieces, so the same one doesn't come back every scene
            val afd = ctx.assets.openFd(app.steady.data.Lang.file(ctx, "sound/" + (if (name.startsWith("score")) name + (1..3).random() else name) + ".ogg"))
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = true
                setVolume(0f, 0f)
                prepare()
                // a place is already alive when we get there, and never opens on the same sound twice
                if (!name.startsWith("score") && name != "heartbeat") seekTo((Math.random() * duration * .9).toInt())
                start()
            }
            fadeIn(volume)
        } catch (_: Exception) { player = null; current = null }
    }

    private var leaving: MediaPlayer? = null
    private fun leave() {
        fadeStep?.let { main.removeCallbacks(it) }; fadeStep = null
        leaving?.release()
        val old = player ?: return
        val from = vol * back; player = null; current = null; leaving = old; var n = 0
        main.post(object : Runnable {
            override fun run() {
                if (leaving !== old) return
                n++
                try { old.setVolume(from * (1 - n / 10f), from * (1 - n / 10f)) } catch (_: Exception) {}
                if (n < 10) main.postDelayed(this, 60) else { leaving = null; old.release() }
            }
        })
    }

    private fun fadeIn(target: Float) {
        this.target = target
        vol = 0f
        val step = object : Runnable {
            override fun run() {
                val p = player ?: return
                vol = (vol + target / 20f).coerceAtMost(target)
                try { put(p) } catch (_: Exception) { return }
                if (vol < target) main.postDelayed(this, 45)
            }
        }
        fadeStep = step
        main.post(step)
    }

    private var target = 0f
    /** Glide to another loudness without restarting. */
    fun level(to: Float) { if (to != target && player != null) glide(to) }
    fun fadeOut() { if (player != null) { current = null; glide(0f) } }
    private fun glide(to: Float) {
        fadeStep?.let { main.removeCallbacks(it) }
        val from = vol; target = to; var n = 0
        val step = object : Runnable {
            override fun run() {
                val p = player ?: return
                n++
                vol = from + (to - from) * n / 12f
                try { put(p) } catch (_: Exception) { return }
                if (n < 12) main.postDelayed(this, 60) else if (to == 0f) stop()
            }
        }
        fadeStep = step; main.post(step)
    }

    fun pause() { leaving?.release(); leaving = null; try { player?.pause() } catch (_: Exception) {} }
    fun resume() { try { player?.start() } catch (_: Exception) {} }

    fun stop() {
        fadeStep?.let { main.removeCallbacks(it) }
        fadeStep = null
        leaving?.release(); leaving = null
        try { player?.stop() } catch (_: Exception) {}
        player?.release()
        player = null
        current = null
    }

    companion object {
        private val AFTER_DARK = setOf("office", "street", "terrace")
        /** The loop of a place in the comic, "home" in the dark being the bedroom's. */
        fun forPlace(bg: String, night: Boolean = false): String? = when {
            night && bg in AFTER_DARK -> bg + "_night"
            night && bg == "home" -> "night"
            bg == "screen" -> "office"
            bg in setOf("airport", "bank", "building", "cafe", "clinic", "gym", "hall", "home", "mall", "medina", "meeting", "night", "office", "park", "riad", "showroom", "street", "terrace", "tram") -> bg
            else -> null
        }
    }
}
