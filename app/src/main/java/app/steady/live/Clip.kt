package app.steady.live

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

internal fun JSONArray.floats() = FloatArray(length()) { getDouble(it).toFloat() }
internal fun JSONArray.ints() = IntArray(length()) { getInt(it) }
internal fun <T> JSONArray.each(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

/** The joints of a person standing still: which one hangs on which, and where they are. */
class Skeleton(p: Pack) {
    val parent = p.head.getJSONArray("parents").ints()
    val at = FloatArray(parent.size * 3).also { p.raw("sk").asFloatBuffer().get(it) }
}

/**
 * One take of acting: 30 poses a second for bones, face, camera and light.
 * The file only has how much each joint is turned against the one it hangs on; the places of all bones follow from that.
 */
class Clip(p: Pack, people: Map<String, Skeleton>) {
    class Shot(val n: Int, val who: String, val place: String, val close: Boolean, val fov: Float, val ex: Float, val ey: Float, val dx: Float)
    class Line(val from: Float, val to: Float, val who: String, val text: String)

    val n = p.head.getInt("n")
    val end = p.head.getDouble("end").toFloat()
    val bones = p.head.getJSONArray("bones").ints()
    val rot = ShortArray(n * bones.size * 9)
    val pos = FloatArray(n * bones.size * 3)
    val rec = FloatArray(n * REC)
    val shots = p.head.getJSONArray("shots").each { val e = it.getJSONArray("eyes"); Shot(it.getInt("n"), it.getString("who"), it.getString("place"), it.getString("size") == "close", it.getDouble("fov").toFloat(), e.getDouble(0).toFloat(), e.getDouble(1).toFloat(), it.getDouble("dx").toFloat()) }
    val lines = p.head.getJSONArray("lines").let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { Line(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getString(2), it.getString(3)) } } }

    init {
        val steps = p.head.getJSONArray("steps").floats(); val q = p.head.getDouble("q").toFloat(); val ps = p.head.getDouble("ps").toFloat()
        p.head.getJSONArray("parts").each { part(it, p, people.getValue(it.getString("who")), steps, q, ps) }
    }

    private fun part(h: JSONObject, p: Pack, sk: Skeleton, steps: FloatArray, q: Float, ps: Float) {
        val i = h.getInt("i"); val from = h.getInt("from"); val m = h.getInt("n"); val use = h.getJSONArray("use").ints(); val nb = sk.parent.size; val small = p.raw("k$i"); val large = p.raw("l$i").let { b -> IntArray(b.capacity() / 4).also { o -> for (k in o.indices) for (z in 0..3) o[k] = o[k] or ((b.get(z * o.size + k).toInt() and 255) shl (8 * z)) } }
        var big = 0; var at = 0
        /** the next column: numbers whose change hardly changes */
        fun column(to: IntArray) { var d = 0; var v = 0; for (k in 0 until m) { var u = small.get(at++).toInt() and 255; if (u == 255) u = large[big++]; d += (u ushr 1) xor -(u and 1); v += d; to[k] = v } }
        val turns = Array(use.size * 3) { IntArray(m).also(::column) }; val root = Array(3) { IntArray(m).also(::column) }; val c = IntArray(m)
        for (k in 0 until REC) { column(c); val s = steps[k]; for (f in 0 until m) rec[(from + f) * REC + k] = c[f] * s }
        val slot = IntArray(nb) { b -> use.indexOf(b) }; val g = FloatArray(nb * 9); val o = FloatArray(nb * 3); val l = FloatArray(9)
        for (f in 0 until m) {
            for (b in 0 until nb) {
                val up = sk.parent[b]; val s = slot[b]; val j = b * 9
                if (s >= 0) {
                    val x = turns[s * 3][f] / q; val y = turns[s * 3 + 1][f] / q; val z = turns[s * 3 + 2][f] / q; val w = sqrt(max(0f, 1 - x * x - y * y - z * z))
                    l[0] = 1 - 2 * (y * y + z * z); l[1] = 2 * (x * y - z * w); l[2] = 2 * (x * z + y * w); l[3] = 2 * (x * y + z * w); l[4] = 1 - 2 * (x * x + z * z); l[5] = 2 * (y * z - x * w); l[6] = 2 * (x * z - y * w); l[7] = 2 * (y * z + x * w); l[8] = 1 - 2 * (x * x + y * y)
                } else { l.fill(0f); l[0] = 1f; l[4] = 1f; l[8] = 1f }
                if (up < 0) { System.arraycopy(l, 0, g, j, 9); for (k in 0..2) o[b * 3 + k] = root[k][f] / ps + sk.at[b * 3 + k] }
                else {
                    val u = up * 9
                    for (r in 0..2) for (k in 0..2) g[j + r * 3 + k] = g[u + r * 3] * l[k] + g[u + r * 3 + 1] * l[3 + k] + g[u + r * 3 + 2] * l[6 + k]
                    val a = sk.at[b * 3] - sk.at[up * 3]; val e = sk.at[b * 3 + 1] - sk.at[up * 3 + 1]; val t = sk.at[b * 3 + 2] - sk.at[up * 3 + 2]
                    for (r in 0..2) o[b * 3 + r] = o[up * 3 + r] + g[u + r * 3] * a + g[u + r * 3 + 1] * e + g[u + r * 3 + 2] * t
                }
            }
            for ((k, b) in bones.withIndex()) {
                val j = b * 9; val a = ((from + f) * bones.size + k)
                for (r in 0..8) rot[a * 9 + r] = (g[j + r] * 32767f).coerceIn(-32767f, 32767f).let { Math.round(it) }.toShort()
                for (r in 0..2) pos[a * 3 + r] = o[b * 3 + r] - (g[j + r * 3] * sk.at[b * 3] + g[j + r * 3 + 1] * sk.at[b * 3 + 1] + g[j + r * 3 + 2] * sk.at[b * 3 + 2])
            }
        }
    }

    companion object { const val REC = 93 }
}
