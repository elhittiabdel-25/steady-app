package app.steady.mind

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.steady.R
import java.io.IOException

/** Short sound effects for Mind: real instruments and small everyday sounds (tools/sound/effects.py). */
class Sfx(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    // the dramatic ones come in a few versions, so the same one never plays twice in a row
    private val ids = mapOf(
        "tap" to listOf(R.raw.sfx_tap), "whoosh" to listOf(R.raw.sfx_whoosh, R.raw.sfx_whoosh2, R.raw.sfx_whoosh3), "remember" to listOf(R.raw.sfx_remember),
        "up" to listOf(R.raw.sfx_up), "down" to listOf(R.raw.sfx_down), "tick" to listOf(R.raw.sfx_tick),
        "timeout" to listOf(R.raw.sfx_timeout), "title" to listOf(R.raw.sfx_title), "rise" to listOf(R.raw.sfx_rise),
        "hit" to listOf(R.raw.sfx_hit, R.raw.sfx_hit2, R.raw.sfx_hit3),
        "sting" to listOf(R.raw.sfx_sting, R.raw.sfx_sting2, R.raw.sfx_sting3, R.raw.sfx_sting4, R.raw.sfx_sting5),
    ).mapValues { (_, all) -> all.map { pool.load(ctx, it, 1) } }
    private val last = HashMap<String, Int>()

    fun play(name: String, volume: Float = 0.8f) {
        val all = ids[name] ?: return
        val n = if (all.size == 1) 0 else (all.indices - (last[name] ?: -1)).random()
        last[name] = n
        pool.play(all[n], volume, volume, 1, 0, 1f)
    }
}

/**
 * The noises of what happens in the story: a door, a cup, a message coming in (tools/sound/foley.py makes them, cues.py hangs them on the words).
 * Only those of the episode being played are in memory.
 */
class Foley(private val ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val ids = HashMap<String, Int>()
    private val ready = HashSet<Int>()
    private val main = Handler(Looper.getMainLooper())
    private var heard = listOf<Int>()

    init { pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready += id } }

    /** Load the noises [names] and forget all others. */
    fun prepare(names: Set<String>) {
        (ids.keys - names).forEach { n -> ids.remove(n)?.let { pool.unload(it); ready -= it } }
        (names - ids.keys).forEach { n ->
            try { ctx.assets.openFd("sound/fx/$n.ogg").use { ids[n] = pool.load(it, 1) } } catch (x: IOException) { Log.w("SteadyAuto", "no noise $n", x) }
        }
    }

    fun play(name: String, volume: Float) {
        val id = ids[name]?.takeIf { it in ready } ?: return
        val s = pool.play(id, volume, volume, 1, 0, 1f)
        if (s != 0) heard = (heard + s).takeLast(8)
    }

    /** We leave the place: what is still sounding there fades away. */
    fun hush() {
        val old = heard; heard = emptyList(); var n = 0
        if (old.isEmpty()) return
        main.post(object : Runnable {
            override fun run() {
                n++; val v = (1 - n / 8f) * .7f
                old.forEach { if (n < 8) pool.setVolume(it, v, v) else pool.stop(it) }
                if (n < 8) main.postDelayed(this, 45)
            }
        })
    }
}
