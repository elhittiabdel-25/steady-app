package app.steady.live

import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import kotlin.math.abs
import kotlin.math.max

/**
 * The sound of a live scene: one finished mix per take (assets/live, 48 kHz stereo). Takes can follow each other without a gap,
 * loop, or cut in with a short fade. What is being heard right now is the clock of the picture.
 */
class LiveSound(private val open: (String) -> AssetFileDescriptor) {
    private class Take(val name: String, val data: ShortArray, val length: Int, val loop: Boolean, val from: Long, var fade: Float = 1f, var step: Float = 0f)

    private val data = java.util.concurrent.ConcurrentHashMap<String, ShortArray>()
    private val takes = ArrayList<Take>()
    private val lock = Object()
    private var mixed = 0L
    private var track: AudioTrack? = null
    private var room = 0
    private var mixer: Thread? = null
    @Volatile private var alive = false
    @Volatile private var paused = false
    /** 0 is silent; the picture keeps its time anyway */
    @Volatile var volume = 1f

    /** The take on screen, how far into it we are, and whether it has ended. */
    @Volatile var name = ""; private set
    @Volatile var time = 0f; private set
    @Volatile var over = false; private set

    val has: Boolean get() = data.isNotEmpty()

    /** Unpacks the takes, each exactly [seconds] long, so that they follow each other without a gap. Slow: call it on a thread of its own. */
    fun read(names: List<String>, seconds: (String) -> Float) {
        var wrong: Throwable? = null
        val helpers = names.chunked((names.size + 1) / 2).map { l -> Thread({ try { for (k in l) data[k] = unpack(k, Math.round(seconds(k).toDouble() * RATE).toInt()) } catch (e: Throwable) { wrong = e } }, "LiveOgg").also { it.start() } }
        helpers.forEach { it.join() }; wrong?.let { throw it }
    }

    private fun unpack(k: String, frames: Int): ShortArray {
        val out = ShortArray(frames * 2); var at = 0; var got = 0L; val x = MediaExtractor()
        open("$k.ogg").use { x.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        x.selectTrack(0); val f = x.getTrackFormat(0); val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
        try {
            c.configure(f, null, null, 0); c.start(); val info = MediaCodec.BufferInfo(); var fed = false
            while (true) {
                if (!fed) { val i = c.dequeueInputBuffer(5000); if (i >= 0) { val n = x.readSampleData(c.getInputBuffer(i)!!, 0); if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { c.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() } } }
                val i = c.dequeueOutputBuffer(info, 5000)
                if (i >= 0) {
                    val b = c.getOutputBuffer(i)!!; b.position(info.offset); b.limit(info.offset + info.size); val s = b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                    got += s.remaining() / 2; val n = minOf(s.remaining(), out.size - at); s.get(out, at, n); at += n; c.releaseOutputBuffer(i, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally { c.release(); x.release() }
        Log.i("SteadyLive", "sound $k: $got of $frames"); return out
    }

    fun start() {
        if (alive) return
        alive = true
        track = try {
            val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(max(least * 2, RATE / 12 * 4)).build().also { room = it.bufferSizeInFrames; it.play() }
        } catch (_: Exception) { null }
        if (track != null) mixer = Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO); mix() }, "LiveSound").also { it.start() }
    }

    /** Cut to a take now; whatever is playing fades away. */
    fun play(k: String, loop: Boolean = false, fade: Float = .18f) = synchronized(lock) {
        val at = if (track != null) mixed else heard.toLong()
        takes.removeAll { it.from >= at }
        for (t in takes) t.step = -1f / (fade * RATE)
        add(k, loop, at)
    }

    /** Follows the last take without a gap. */
    fun then(k: String, loop: Boolean = false) = synchronized(lock) { takes.last().let { add(k, loop, it.from + it.length) } }

    private fun add(k: String, loop: Boolean, at: Long) { val d = data.getValue(k); takes += Take(k, d, d.size / 2, loop, at) }

    private fun mix() {
        val n = RATE / 100; val sum = FloatArray(n * 2); val out = ShortArray(n * 2)
        while (alive) {
            if (paused) { synchronized(lock) { if (paused && alive) lock.wait(200) }; continue }
            synchronized(lock) {
                sum.fill(0f)
                for (t in takes) {
                    var q = mixed - t.from
                    for (i in 0 until n) {
                        if (q >= 0 && (t.loop || q < t.length) && t.fade > 0f) { val j = (q % t.length).toInt() * 2; sum[i * 2] += t.data[j] * t.fade; sum[i * 2 + 1] += t.data[j + 1] * t.fade; t.fade += t.step }
                        q++
                    }
                }
                mixed += n
            }
            val v = volume
            for (i in out.indices) out[i] = (sum[i] * v).coerceIn(-32767f, 32767f).toInt().toShort()
            if ((track?.write(out, 0, out.size) ?: return) < 0) return
        }
    }

    // ---- the clock
    private var heard = 0.0; private var fresh = false; private var baseAt = 0L; private var baseFrames = 0L; private var asked = 0L; private var since = 0L
    private val stamp = AudioTimestamp()

    /** Moves the clock on by [dt] seconds, gently pulled towards what the loudspeaker is really playing. */
    fun tick(dt: Float) {
        if (paused) return
        heard += dt * RATE
        track?.let { t ->
            val now = System.nanoTime()
            if (now - asked > 250_000_000L) { asked = now; if (t.getTimestamp(stamp) && stamp.framePosition > 0 && stamp.nanoTime > since) { baseFrames = stamp.framePosition; baseAt = stamp.nanoTime; fresh = true } }
            val real = if (fresh) baseFrames + (now - baseAt) * (RATE / 1e9) else max(0L, synchronized(lock) { mixed } - room).toDouble()
            val off = real - heard
            heard = if (abs(off) > RATE / 5) real else heard + off * .05
        }
        synchronized(lock) {
            val h = heard.toLong()
            takes.lastOrNull { it.from <= h }?.let { now ->
                takes.removeAll { it !== now && it.from < now.from && (it.fade <= 0f || !it.loop && it.from + it.length < h) }
                val f = (heard - now.from).coerceAtLeast(0.0)
                name = now.name; over = !now.loop && f >= now.length; time = ((if (now.loop) f % now.length else f.coerceAtMost(now.length.toDouble())) / RATE).toFloat()
            }
        }
    }

    fun pause() { paused = true; try { track?.pause() } catch (_: Exception) {} }
    fun resume() { if (!paused) return; since = System.nanoTime(); fresh = false; try { track?.play() } catch (_: Exception) {}; paused = false; synchronized(lock) { lock.notifyAll() } }

    fun release() {
        val t = track ?: return
        alive = false; synchronized(lock) { lock.notifyAll() }
        try { t.pause() } catch (_: Exception) {}
        // the mixer must be out of the way before the track is closed
        mixer?.join(500); track = null
        try { t.flush() } catch (_: Exception) {}; t.release()
    }

    private companion object { const val RATE = 48000 }
}
