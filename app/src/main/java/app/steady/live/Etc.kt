package app.steady.live

import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Pictures travel as WebP and are packed for the graphics chip here, on the phone (ETC, 4 bits a dot), because a jacket in full size would fill its memory otherwise.
 * Every block of 4 by 4 dots gets two colours, one for each half, and each dot one of four brightnesses of its colour.
 */
internal object Etc {
    private val SMALL = intArrayOf(2, 5, 9, 13, 18, 24, 33, 47)
    private val LARGE = intArrayOf(8, 17, 29, 42, 60, 80, 106, 183)
    /** which of the two halves a dot is in: side by side, or one above the other */
    private val HALF = Array(2) { f -> IntArray(16) { i -> if (f == 0) (i and 3) / 2 else (i shr 2) / 2 } }

    fun size(w: Int, h: Int) = ((w + 3) / 4) * ((h + 3) / 4) * 8

    /** @param p dots (alpha, red, green, blue) of [rows] rows of a picture [w] wide; writes the blocks at [at] */
    fun pack(p: IntArray, w: Int, rows: Int, out: ByteBuffer, at: Int) {
        val bw = (w + 3) / 4; val r = IntArray(16); val g = IntArray(16); val b = IntArray(16); val sum = IntArray(12); val c = IntArray(6); val y = IntArray(16)
        for (by in 0 until (rows + 3) / 4) for (bx in 0 until bw) {
            for (i in 0 until 16) { val q = p[minOf(by * 4 + (i shr 2), rows - 1) * w + minOf(bx * 4 + (i and 3), w - 1)]; r[i] = q shr 16 and 255; g[i] = q shr 8 and 255; b[i] = q and 255 }
            // the average colour of the left, right, upper and lower half
            sum.fill(0)
            for (i in 0 until 16) { val a = (i and 3) / 2 * 3; val u = 6 + (i shr 2) / 2 * 3; sum[a] += r[i]; sum[a + 1] += g[i]; sum[a + 2] += b[i]; sum[u] += r[i]; sum[u + 1] += g[i]; sum[u + 2] += b[i] }
            // cut the block where the two halves differ most
            var d0 = 0; var d1 = 0
            for (k in 0..2) { val e = sum[k] - sum[k + 3]; val f = sum[6 + k] - sum[9 + k]; d0 += e * e; d1 += f * f }
            val flip = if (d1 > d0) 1 else 0; val s = flip * 6; val half = HALF[flip]
            // both colours in 5 bits when they are close, in 4 bits when they aren't
            var near = true; var hi = 0
            for (k in 0..2) { c[k] = (sum[s + k] * 31 + 1020) / 2040; c[3 + k] = (sum[s + 3 + k] * 31 + 1020) / 2040; if (c[3 + k] - c[k] !in -4..3) near = false }
            if (near) { for (k in 0..2) { hi = hi or (c[k] shl (27 - 8 * k)) or ((c[3 + k] - c[k] and 7) shl (24 - 8 * k)); c[k] = c[k] shl 3 or (c[k] shr 2); c[3 + k] = c[3 + k] shl 3 or (c[3 + k] shr 2) }; hi = hi or 2 }
            else for (k in 0..2) { val u = (sum[s + k] * 15 + 1020) / 2040; val v = (sum[s + 3 + k] * 15 + 1020) / 2040; hi = hi or (u shl (28 - 8 * k)) or (v shl (24 - 8 * k)); c[k] = u * 17; c[3 + k] = v * 17 }
            // how much brighter or darker each dot is, and the pair of steps that fits its half best
            for (i in 0 until 16) { val h = half[i] * 3; y[i] = r[i] - c[h] + (g[i] - c[h + 1]) + (b[i] - c[h + 2]) }
            var t0 = 0; var t1 = 0
            for (h in 0..1) {
                var best = Int.MAX_VALUE; var pick = 0
                for (t in 0..7) {
                    val a = SMALL[t] * 3; val z = LARGE[t] * 3; var e = 0
                    for (i in 0 until 16) if (half[i] == h) { val v = abs(y[i]); val m = abs(v - a); val n = abs(v - z); val q = if (m < n) m else n; e += q * q }
                    if (e < best) { best = e; pick = t }
                }
                if (h == 0) t0 = pick else t1 = pick
            }
            hi = hi or (t0 shl 5) or (t1 shl 2) or flip
            var lo = 0
            for (i in 0 until 16) {
                val t = if (half[i] == 0) t0 else t1; val v = abs(y[i]); val far = if (abs(v - SMALL[t] * 3) < abs(v - LARGE[t] * 3)) 0 else 1; val bit = (i and 3) * 4 + (i shr 2)
                lo = lo or (far shl bit); if (y[i] < 0) lo = lo or (1 shl (bit + 16))
            }
            val o = at + (by * bw + bx) * 8; out.putInt(o, Integer.reverseBytes(hi)); out.putInt(o + 4, Integer.reverseBytes(lo))
        }
    }
}
