package app.steady.live

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import org.json.JSONObject

/** A picture that is being unpacked: gives its dots (alpha, red, green, blue) a few rows at a time. */
interface Dots { val w: Int; val h: Int; fun rows(y: Int, n: Int, to: IntArray); fun close() }

/**
 * A file of assets/live (tools/live/pack.py): "STDY", length of the header, header (json), then the parts.
 * They are small so that many episodes fit in the app: pictures are WebP; shapes and acting are whole numbers that hardly change from one to the next.
 * Here they become what the graphics chip wants. Slow: read them on a thread of their own.
 */
class Pack(stream: InputStream, private val picture: (ByteArray) -> Dots) {
    val head: JSONObject
    private val all: ByteBuffer
    private val from: Int
    private val made = HashMap<String, ByteBuffer>()

    init {
        val b = stream.use { it.readBytes() }
        all = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        require(all.getInt(0) == 0x59445453) { "not a scene file" }
        val n = all.getInt(4); head = JSONObject(String(b, 8, n, Charsets.UTF_8)); from = 8 + n
        head.optJSONObject("shapes")?.let { s -> for (g in s.keys()) shape(g, s.getJSONObject(g)) }
        if (part("mi") != null) {
            val k = head.getInt("points"); val by = head.getJSONArray("fine").ints()
            made["mi"] = shorts(1, k, "mi", 1); made["mp"] = shorts(3, k, "mp", by[0]); made["mn"] = shorts(3, k, "mn", by[1])
        }
        head.optJSONArray("tex")?.let { t -> for (i in 0 until t.length()) sizes(i, t.getJSONObject(i)) }
    }

    /** What the graphics chip gets. */
    operator fun get(k: String): ByteBuffer = made[k]?.also { it.clear() } ?: raw(k)
    /** The chip has it now. */
    fun drop(k: String) { made.remove(k) }

    private fun part(k: String) = head.getJSONObject("blobs").optJSONArray(k)
    fun raw(k: String): ByteBuffer { val a = part(k) ?: error("no $k"); val d = ByteBuffer.allocateDirect(a.getInt(1)).order(ByteOrder.LITTLE_ENDIAN); d.put(all.array(), from + a.getInt(0), a.getInt(1)); d.flip(); return d }

    /** Columns of whole numbers, [n] in each: all their low bytes first, then the next ones; each number is the step from the one before. */
    private fun steps(k: String, columns: Int, n: Int, bytes: Int, bits: Int): IntArray {
        val o = IntArray(columns * n); val at = from + part(k)!!.getInt(0); val b = all.array(); val m = (1 shl bits) - 1
        for (c in 0 until columns) {
            var v = 0; val s = c * n
            for (i in 0 until n) { val q = s + i; var u = b[at + q].toInt() and 255; if (bytes == 2) u = u or ((b[at + o.size + q].toInt() and 255) shl 8); v = v + ((u ushr 1) xor -(u and 1)) and m; o[q] = v }
        }
        return o
    }

    private fun shorts(columns: Int, n: Int, k: String, by: Int): ByteBuffer {
        val v = steps(k, columns, n, 2, 16); val d = ByteBuffer.allocateDirect(columns * n * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) for (c in 0 until columns) d.putShort((v[c * n + i].toShort() * by).toShort())
        d.flip(); return d
    }

    private fun shape(g: String, s: JSONObject) {
        val n = s.getInt("n"); val lo = s.getJSONArray("lo").floats(); val step = s.getDouble("step").toFloat(); val nb = s.getInt("nb")
        val p = steps(g + "p", 3, n, 2, 16); val o = steps(g + "n", 2, n, 2, nb); val a = ByteBuffer.allocateDirect(n * 16).order(ByteOrder.LITTLE_ENDIAN); val top = ((1 shl nb) - 1) / 2f
        for (i in 0 until n) {
            for (c in 0..2) a.putFloat(lo[c] + p[c * n + i] * step)
            // a direction as a point on a folded square
            var x = o[i] / top - 1f; var y = o[n + i] / top - 1f; val z = 1f - abs(x) - abs(y)
            if (z < 0) { val u = x; x = (1 - abs(y)) * (if (u >= 0) 1 else -1); y = (1 - abs(u)) * (if (y >= 0) 1 else -1) }
            val k = 511f / sqrt(x * x + y * y + z * z)
            a.putInt((Math.round(x * k) and 1023) or ((Math.round(y * k) and 1023) shl 10) or ((Math.round(z * k) and 1023) shl 20))
        }
        a.flip(); made[g + "a"] = a
        val uv = steps(g + "u", 2, n, 2, 16); val c = steps(g + "c", 8, n, 1, 8); val w = steps(g + "w", 8, n, 1, 8); val b = ByteBuffer.allocateDirect(n * 20).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) { b.putShort(uv[i].toShort()); b.putShort(uv[n + i].toShort()); for (k in 0..7) b.put(c[k * n + i].toByte()); for (k in 0..7) b.put(w[k * n + i].toByte()) }
        b.flip(); made[g + "b"] = b
        // triangles: how far back is each corner from the newest point
        val t = s.getInt("t"); val lighter = part(g + "k")?.let { it.getInt(1) / 3 } ?: 0; val d = ByteBuffer.allocateDirect((t + lighter) * 4).order(ByteOrder.LITTLE_ENDIAN); val at = from + part(g + "i")!!.getInt(0); val far = from + part(g + "j")!!.getInt(0); val fars = part(g + "j")!!.getInt(1) / 3; val q = all.array(); var new = 0; var f = 0
        for (i in 0 until t) {
            var k = q[at + i].toInt() and 255
            if (k == 255) { k = (q[far + f].toInt() and 255) or ((q[far + fars + f].toInt() and 255) shl 8) or ((q[far + 2 * fars + f].toInt() and 255) shl 16); f++ }
            d.putInt(new - k); if (k == 0) new++
        }
        // and the lighter shape for wide shots (castfar.py): the step from one corner to the next
        if (lighter > 0) { val o = from + part(g + "k")!!.getInt(0); var v = 0; for (i in 0 until lighter) { val u = (q[o + i].toInt() and 255) or ((q[o + lighter + i].toInt() and 255) shl 8) or ((q[o + 2 * lighter + i].toInt() and 255) shl 16); v += (u ushr 1) xor -(u and 1); d.putInt(v) } }
        d.flip(); made[g + "i"] = d
    }

    /** A picture in all its sizes, each half as large as the one before. It is cut in strips, and several hands work on them at the same time. */
    private fun sizes(i: Int, t: JSONObject) {
        val a = part("tex$i")!!; val pic = picture(all.array().copyOfRange(from + a.getInt(0), from + a.getInt(0) + a.getInt(1))); val etc = t.getString("fmt") == "etc"
        val w = ArrayList<Int>(); val h = ArrayList<Int>(); val n = ArrayList<Int>(); var x = pic.w; var y = pic.h
        while (true) { w += x; h += y; n += if (etc) Etc.size(x, y) else x * y * 4; if (x == 1 && y == 1) break; x = max(1, x / 2); y = max(1, y / 2) }
        val d = ByteBuffer.allocateDirect(n.sum()).order(ByteOrder.LITTLE_ENDIAN); var at = 0; val level = n.map { q -> d.position(at); at += q; d.slice().order(ByteOrder.LITTLE_ENDIAN) }
        // a strip of 64 rows is good for five sizes (64, 32, 16, 8, 4 rows); what is left goes on from the whole picture
        val deep = if (w[0] % STRIP == 0 && h[0] % STRIP == 0) 4 else 0; var kept = IntArray(if (deep + 1 < n.size) w[deep + 1] * h[deep + 1] else 1)
        val turn = java.util.concurrent.atomic.AtomicInteger(); val into = kept
        fun work() {
            val own = IntArray(w[0] * STRIP)
            while (true) {
                val r = turn.getAndIncrement() * STRIP; if (r >= h[0]) return
                var p = own; var k = min(STRIP, h[0] - r); var row = r; pic.rows(r, k, p)
                for (l in 0..deep) { put(p, w[l], k, level[l], etc, row); if (l == deep) smaller(p, w[l], k, into, row / 2, h[l]) else { val q = IntArray(w[l + 1] * (k / 2)); smaller(p, w[l], k, q, 0, k); p = q; k /= 2; row /= 2 } }
            }
        }
        val others = if (h[0] > 4 * STRIP) List(HANDS) { hands.submit { work() } } else emptyList()
        try { work() } finally { for (o in others) try { o.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e } }
        pic.close()
        for (l in deep + 1 until n.size) { put(kept, w[l], h[l], level[l], etc, 0); if (l + 1 < n.size) kept = IntArray(w[l + 1] * h[l + 1]).also { smaller(kept, w[l], h[l], it, 0, h[l]) } }
        d.clear(); made["tex$i"] = d; t.put("w", pic.w); t.put("h", pic.h); t.put("n", org.json.JSONArray(n))
    }

    private fun put(p: IntArray, w: Int, rows: Int, d: ByteBuffer, etc: Boolean, y: Int) {
        if (etc) Etc.pack(p, w, rows, d, y / 4 * ((w + 3) / 4) * 8)
        else { val at = y * w * 4; for (i in 0 until w * rows) { val q = p[i]; d.putInt(at + i * 4, (q and -0xff0100) or (q shr 16 and 255) or (q and 255 shl 16)) } }
    }

    private fun smaller(p: IntArray, w: Int, rows: Int, to: IntArray, y: Int, h: Int) {
        val hw = max(1, w / 2); val hh = max(1, h / 2); val dx = if (w > 1) 1 else 0
        for (r in 0 until max(1, rows / 2)) {
            if (y + r >= hh) break
            val a = r * 2 * w; val b = if (rows > 1) a + w else a; var o = (y + r) * hw
            for (x in 0 until hw) {
                val i = x * 2; val c = p[a + i]; val e = p[a + i + dx]; val f = p[b + i]; val g = p[b + i + dx]; val m = 0xff00ff
                val rb = ((c and m) + (e and m) + (f and m) + (g and m) + 0x20002 shr 2) and m; val ag = ((c ushr 8 and m) + (e ushr 8 and m) + (f ushr 8 and m) + (g ushr 8 and m) + 0x20002 shr 2) and m
                to[o++] = rb or (ag shl 8)
            }
        }
    }

    private companion object {
        const val STRIP = 64
        /** who helps the reading thread with the large pictures */
        val HANDS = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)
        val hands: java.util.concurrent.ExecutorService by lazy { java.util.concurrent.Executors.newFixedThreadPool(HANDS) { r -> Thread(r, "Pack").also { it.isDaemon = true; it.priority = Thread.NORM_PRIORITY - 1 } } }
    }
}
