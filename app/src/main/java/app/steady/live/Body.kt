package app.steady.live

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The body of a person: how the joints hang together, arms that reach for a point, fingers, hands and eyes.
 * Turns are written in the directions of the resting body: x nods, y turns, z tilts. Sizes: 1 = 10 cm. Matrices: 9 numbers, row by row.
 */

/** Small sums with points and turns; results go into [o], nothing new is made. */
internal object V {
    fun dot(a: FloatArray, i: Int, b: FloatArray, j: Int) = a[i] * b[j] + a[i + 1] * b[j + 1] + a[i + 2] * b[j + 2]
    fun cross(a: FloatArray, b: FloatArray, o: FloatArray) { val x = a[1] * b[2] - a[2] * b[1]; val y = a[2] * b[0] - a[0] * b[2]; o[2] = a[0] * b[1] - a[1] * b[0]; o[0] = x; o[1] = y }
    fun len(a: FloatArray) = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2])
    fun unit(a: FloatArray) { val l = len(a) + 1e-9f; a[0] /= l; a[1] /= l; a[2] /= l }
    /** takes the part of [a] along [u] away */
    fun flat(a: FloatArray, u: FloatArray) { val d = dot(a, 0, u, 0); for (k in 0..2) a[k] -= d * u[k] }
    fun one(o: FloatArray) { o.fill(0f); o[0] = 1f; o[4] = 1f; o[8] = 1f }
    fun mul(a: FloatArray, i: Int, b: FloatArray, j: Int, o: FloatArray, k: Int) {
        val b0 = b[j]; val b1 = b[j + 1]; val b2 = b[j + 2]; val b3 = b[j + 3]; val b4 = b[j + 4]; val b5 = b[j + 5]; val b6 = b[j + 6]; val b7 = b[j + 7]; val b8 = b[j + 8]
        for (r in 0..2) { val x = a[i + r * 3]; val y = a[i + r * 3 + 1]; val z = a[i + r * 3 + 2]; o[k + r * 3] = x * b0 + y * b3 + z * b6; o[k + r * 3 + 1] = x * b1 + y * b4 + z * b7; o[k + r * 3 + 2] = x * b2 + y * b5 + z * b8 }
    }
    fun mul(a: FloatArray, b: FloatArray, o: FloatArray) = mul(a, 0, b, 0, o, 0)
    /** a turned the other way round, times b */
    fun back(a: FloatArray, b: FloatArray, o: FloatArray) { val t = FloatArray(9); turned(a, t); mul(t, b, o) }
    fun turned(a: FloatArray, o: FloatArray) { val p = a[1]; val q = a[2]; val r = a[5]; o[0] = a[0]; o[4] = a[4]; o[8] = a[8]; o[1] = a[3]; o[2] = a[6]; o[5] = a[7]; o[3] = p; o[6] = q; o[7] = r }
    fun turn(m: FloatArray, i: Int, x: Float, y: Float, z: Float, o: FloatArray, k: Int = 0) { o[k] = m[i] * x + m[i + 1] * y + m[i + 2] * z; o[k + 1] = m[i + 3] * x + m[i + 4] * y + m[i + 5] * z; o[k + 2] = m[i + 6] * x + m[i + 7] * y + m[i + 8] * z }
    /** nod, turn, tilt: ry(y) * rx(x) * rz(z) */
    fun yxz(x: Float, y: Float, z: Float, o: FloatArray) {
        val cx = cos(x); val sx = sin(x); val cy = cos(y); val sy = sin(y); val cz = cos(z); val sz = sin(z)
        o[0] = cy * cz + sy * sx * sz; o[1] = -cy * sz + sy * sx * cz; o[2] = sy * cx; o[3] = cx * sz; o[4] = cx * cz; o[5] = -sx; o[6] = -sy * cz + cy * sx * sz; o[7] = sy * sz + cy * sx * cz; o[8] = cy * cx
    }
    /** a turn of [a] about the direction [u] (length 1) */
    fun axis(u: FloatArray, a: Float, o: FloatArray) {
        val c = cos(a); val s = sin(a); val t = 1 - c; val x = u[0]; val y = u[1]; val z = u[2]
        o[0] = c + t * x * x; o[1] = t * x * y - s * z; o[2] = t * x * z + s * y; o[3] = t * x * y + s * z; o[4] = c + t * y * y; o[5] = t * y * z - s * x; o[6] = t * x * z - s * y; o[7] = t * y * z + s * x; o[8] = c + t * z * z
    }
    /** the shortest turn from a to b (both of length 1) */
    fun arc(a: FloatArray, b: FloatArray, o: FloatArray) {
        val v = FloatArray(3); cross(a, b, v); val c = dot(a, 0, b, 0)
        if (c < -.9999f) { val p = floatArrayOf(0f, a[2], -a[1]); if (len(p) < .1f) { p[0] = -a[2]; p[1] = 0f; p[2] = a[0] }; unit(p); axis(p, PI.toFloat(), o); return }
        val k = 1 / (1 + c); val x = v[0]; val y = v[1]; val z = v[2]
        o[0] = 1 - k * (y * y + z * z); o[1] = -z + k * x * y; o[2] = y + k * x * z; o[3] = z + k * x * y; o[4] = 1 - k * (x * x + z * z); o[5] = -x + k * y * z; o[6] = -y + k * x * z; o[7] = x + k * y * z; o[8] = 1 - k * (x * x + y * y)
    }
    /** columns: a, b, a x b */
    fun frame(a: FloatArray, b: FloatArray, o: FloatArray) { for (k in 0..2) { o[k * 3] = a[k]; o[k * 3 + 1] = b[k] }; o[2] = a[1] * b[2] - a[2] * b[1]; o[5] = a[2] * b[0] - a[0] * b[2]; o[8] = a[0] * b[1] - a[1] * b[0] }
    /** how far R turns about [u] */
    fun twist(r: FloatArray, u: FloatArray): Float {
        val w = sqrt(max(1 + r[0] + r[4] + r[8], 1e-6f)) / 2; val d = ((r[7] - r[5]) * u[0] + (r[2] - r[6]) * u[1] + (r[3] - r[1]) * u[2]) / (4 * w)
        var a = 2 * atan2(d, w); val p = PI.toFloat(); if (a > p) a -= 2 * p; if (a < -p) a += 2 * p; return a
    }
    /** the part [k] of a turn */
    fun part(r: FloatArray, k: Float, o: FloatArray) {
        val a = acos(((r[0] + r[4] + r[8] - 1) / 2).coerceIn(-1f, 1f)); if (a < 1e-3f) { one(o); return }
        val u = floatArrayOf(r[7] - r[5], r[2] - r[6], r[3] - r[1]); unit(u); axis(u, a * k, o)
    }
}

/** What acting needs to know about a body: made once for each person. */
class Body(p: Pack) {
    val parent = p.head.getJSONArray("parents").ints()
    val n = parent.size
    val head = FloatArray(n * 3).also { p.raw("sk").asFloatBuffer().get(it) }
    private val tail = FloatArray(n * 3).also { p.raw("tl").asFloatBuffer().get(it) }
    /** bones the picture needs, in its order */
    val bones = p.head.getJSONArray("bones").ints()
    private val info = p.head.getJSONObject("body")
    val eye = info.getJSONArray("eye").let { a -> FloatArray(6) { a.getJSONArray(it / 3).getDouble(it % 3).toFloat() } }
    val zc = info.getDouble("zc").toFloat()
    /** the bottom of the chin, and how far forward the face is */
    val chin = info.optJSONArray("chin")?.floats() ?: floatArrayOf(eye[1] - 1.4f, eye[2])
    /** where the soles are */
    val floor = info.optDouble("floor", 0.0).toFloat()
    /** how wide and deep the clothes are, from the hips up: height, half width, half depth, middle */
    val round = info.optJSONArray("round")?.let { a -> FloatArray(a.length() * 4) { a.getJSONArray(it / 4).getDouble(it % 4).toFloat() } } ?: FloatArray(0)
    val off = FloatArray(n * 3) { i -> head[i] - (if (parent[i / 3] >= 0) head[parent[i / 3] * 3 + i % 3] else 0f) }
    internal val inArm = Array(2) { s -> val o = ArrayList<Int>(); for (b in 0 until n) if (b == UPPER1 + s || parent[b] in o) o += b; o.toIntArray() }
    internal val rest = inArm.let { a -> val s = a.flatMap { it.toList() }.toSet(); (0 until n).filter { it !in s }.toIntArray() }
    internal val arm = Array(2) { Arm(it) }
    /** eyes at rest, half way between them */
    val eyes = FloatArray(3) { (eye[it] + eye[3 + it]) / 2 }
    val shoulder = head[(UPPER1) * 3 + 1]
    /** arm length compared with Hamza's, for whom the hands were placed */
    val reach = arm[0].let { it.la + it.lb } / 4.86f

    internal inner class Arm(val s: Int) {
        val sign = if (s == 0) 1f else -1f
        private fun h(b: Int) = FloatArray(3) { head[b * 3 + it] }
        private fun between(a: Int, b: Int) = FloatArray(3) { head[b * 3 + it] - head[a * 3 + it] }
        val su = between(UPPER1 + s, LOWER1 + s); val el = between(LOWER1 + s, WRIST + s); val la = V.len(su); val lb = V.len(el)
        val fr = FloatArray(9); val fl = FloatArray(9)
        /** along the fingers, out of the palm */
        val fingers = FloatArray(3); val palm = FloatArray(3); val hand = FloatArray(9); val side = FloatArray(3)
        val bend = Array(15) { FloatArray(3) }
        init {
            val nn = FloatArray(3); V.cross(su, el, nn); V.unit(nn); V.unit(su); V.unit(el); V.frame(su, nn, fr); V.frame(el, nn, fl)
            val w = WRIST + s
            for (k in 0..2) fingers[k] = (head[finger(3, 1, s) * 3 + k] + head[finger(4, 1, s) * 3 + k]) / 2 - head[w * 3 + k]
            V.unit(fingers); val a = between(finger(5, 1, s), finger(2, 1, s)); V.cross(a, fingers, palm); V.unit(palm); if (s == 0) for (k in 0..2) palm[k] = -palm[k]
            V.flat(palm, fingers); V.unit(palm); V.frame(fingers, palm, hand); V.cross(palm, fingers, side)
            for (f in 1..5) for (j in 1..3) {
                val b = finger(f, j, s); val u = FloatArray(3) { tail[b * 3 + it] - head[b * 3 + it] }; V.unit(u)
                val q = if (f == 1) FloatArray(3) { palm[it] * .55f + side[it] * (if (s == 0) .2f else -.2f) }.also { V.unit(it) } else palm
                V.cross(u, q, bend[(f - 1) * 3 + j - 1]); V.unit(bend[(f - 1) * 3 + j - 1])
            }
        }
    }

    companion object {
        const val ROOT = 0; const val SPINE1 = 47; const val HEAD = 59; const val EYE = 127; const val CLAV = 48; const val SHOULDER = 53; const val UPPER1 = 55; const val UPPER2 = 57; const val LOWER1 = 69; const val LOWER2 = 71; const val WRIST = 93; const val LEG1 = 5; const val LEG2 = 9
        internal val SPINE = intArrayOf(1, 4, 13, 16, 47); internal val SPINE_K = floatArrayOf(.10f, .20f, .20f, .25f, .25f)
        internal val NECK = intArrayOf(50, 51, 52, 59); internal val NECK_K = floatArrayOf(.14f, .20f, .20f, .46f)
        fun finger(k: Int, j: Int, s: Int) = if (k == 1) 95 + (j - 1) * 2 + s else 129 + (k - 2) * 6 + (j - 1) * 2 + s
    }
}

/** One moment of a body: set the turns, then the joints fall into place. */
class Pose(val b: Body) {
    /** turn of each joint against the one it hangs on; places and turns in the world */
    internal val local = FloatArray(b.n * 9); val turn = FloatArray(b.n * 9); val at = FloatArray(b.n * 3)
    private val fixed = BooleanArray(b.n); private val root = FloatArray(3)
    /** 12 numbers a bone for the graphics chip */
    val out = FloatArray(b.bones.size * 12)
    val eyeTurn = FloatArray(18); val eyeAt = FloatArray(6)

    fun clear(x: Float, y: Float, z: Float) { for (i in 0 until b.n) { val j = i * 9; for (k in 0..8) local[j + k] = if (k == 0 || k == 4 || k == 8) 1f else 0f }; fixed.fill(false); root[0] = x; root[1] = y; root[2] = z }
    internal fun set(bone: Int, m: FloatArray) = System.arraycopy(m, 0, local, bone * 9, 9)
    private fun fix(bone: Int, m: FloatArray) { System.arraycopy(m, 0, turn, bone * 9, 9); fixed[bone] = true }

    private fun fall(list: IntArray) {
        for (i in list) {
            val p = b.parent[i]
            if (p < 0) { for (k in 0..2) at[i * 3 + k] = root[k] + b.off[i * 3 + k]; System.arraycopy(local, i * 9, turn, i * 9, 9); continue }
            V.turn(turn, p * 9, b.off[i * 3], b.off[i * 3 + 1], b.off[i * 3 + 2], at, i * 3); for (k in 0..2) at[i * 3 + k] += at[p * 3 + k]
            if (!fixed[i]) V.mul(turn, p * 9, local, i * 9, turn, i * 9)
        }
    }
    fun trunk() = fall(b.rest)
    /** down until the soles touch the floor */
    fun lower(y: Float) { for (i in 0 until b.n) at[i * 3 + 1] -= y; root[1] -= y }

    private val t1 = FloatArray(9); private val t2 = FloatArray(9); private val t3 = FloatArray(9); private val t4 = FloatArray(9)
    /** a point fixed to a bone, given where it is on the resting body */
    fun point(bone: Int, x: Float, y: Float, z: Float, o: FloatArray, k: Int = 0) { V.turn(turn, bone * 9, x - b.head[bone * 3], y - b.head[bone * 3 + 1], z - b.head[bone * 3 + 2], o, k); for (q in 0..2) o[k + q] += at[bone * 3 + q] }

    /** a hand whose fingers point to [f], palm to [q] (world directions) */
    fun handTurn(s: Int, f: FloatArray, q: FloatArray, o: FloatArray) { V.unit(f); V.flat(q, f); V.unit(q); V.frame(f, q, t1); V.turned(b.arm[s].hand, t2); V.mul(t1, t2, o) }

    /** where the last arm that was moved has its elbow */
    val elbow = FloatArray(3)
    /** the arm brings the wrist to [to], elbow towards [pole], hand turned as [hand] */
    fun reach(s: Int, to: FloatArray, pole: FloatArray, hand: FloatArray) {
        val a = b.arm[s]; val u1 = Body.UPPER1 + s; val sh = b.parent[u1]
        V.turn(turn, sh * 9, b.off[u1 * 3], b.off[u1 * 3 + 1], b.off[u1 * 3 + 2], at, u1 * 3); for (k in 0..2) at[u1 * 3 + k] += at[sh * 3 + k]
        val d = FloatArray(3) { to[it] - at[u1 * 3 + it] }; val l = V.len(d).coerceIn(abs(a.la - a.lb) * 1.01f, (a.la + a.lb) * .9995f); V.unit(d)
        val x = (a.la * a.la - a.lb * a.lb + l * l) / (2 * l); val h = sqrt(max(a.la * a.la - x * x, 0f)); val p = pole.copyOf(); V.flat(p, d); V.unit(p)
        val up = FloatArray(3) { d[it] * x + p[it] * h }; for (k in 0..2) elbow[k] = at[u1 * 3 + k] + up[k]; val lo = FloatArray(3) { d[it] * l - up[it] }; val nn = FloatArray(3); V.cross(up, lo, nn); if (V.len(nn) < 1e-3f) V.cross(up, pole, nn); V.unit(nn); V.unit(up); V.unit(lo)
        val ru = FloatArray(9); val rl = FloatArray(9); V.frame(up, nn, t1); V.turned(a.fr, t2); V.mul(t1, t2, ru); V.frame(lo, nn, t1); V.turned(a.fl, t2); V.mul(t1, t2, rl)
        // upper arm: a third of the roll at the shoulder, all of it at the elbow
        val rs = FloatArray(9); System.arraycopy(turn, sh * 9, rs, 0, 9); val e = FloatArray(3); V.turn(rs, 0, a.su[0], a.su[1], a.su[2], e); V.arc(e, up, t1); val sw = FloatArray(9); V.mul(t1, rs, sw); V.turned(sw, t1); V.mul(ru, t1, t2); V.part(t2, .35f, t3); V.mul(t3, sw, t4)
        fix(u1, t4); fix(Body.UPPER2 + s, ru)
        // the forearm turns with the hand
        V.turned(rl, t1); V.mul(hand, t1, t2); val g = V.twist(t2, lo); V.axis(lo, g * .25f, t1); V.mul(t1, rl, t3); fix(Body.LOWER1 + s, t3); V.axis(lo, g * .75f, t1); V.mul(t1, rl, t3); fix(Body.LOWER2 + s, t3); fix(Body.WRIST + s, hand)
    }

    /** curl of each finger joint (thumb first), how far they are spread, the thumb across the palm, and how close it lies to the index finger */
    fun fingers(s: Int, c: FloatArray, from: Int, spread: Float, across: Float, close: Float) {
        val a = b.arm[s]; val sg = a.sign
        for (f in 1..5) for (j in 1..3) {
            val i = (f - 1) * 3 + j - 1; V.axis(a.bend[i], c[from + i], t1)
            if (j == 1) { if (f == 1) { V.axis(a.fingers, -across * sg, t3); V.axis(a.palm, -close * sg, t4); V.mul(t4, t3, t2) } else V.axis(a.palm, spread * (3.4f - f) * .5f * sg, t2); V.mul(t2, t1, t3); set(Body.finger(f, j, s), t3) } else set(Body.finger(f, j, s), t1)
        }
    }
    /** fingers round a phone; [tap]: how far the thumb is on its way to the screen */
    internal fun grip(s: Int, g: Grip, tap: Float) {
        val a = b.arm[s]; val sg = a.sign; val (f0, r0) = g.hold; val (f1, r1) = g.press; val w = FloatArray(3)
        for (f in 1..5) for (j in 1..3) {
            val c = f0[f - 1][j - 1] * (1 - tap) + f1[f - 1][j - 1] * tap
            if (f == 1 && j == 1) {
                // the root of the thumb turns freely: about the line of the fingers, out of the palm, towards the index finger
                val side = FloatArray(3) { b.head[Body.finger(2, 1, s) * 3 + it] - b.head[Body.finger(5, 1, s) * 3 + it] }; V.flat(side, a.fingers); V.flat(side, a.palm); V.unit(side)
                val x = FloatArray(3) { r0.second[it] * (1 - tap) + r1.second[it] * tap }; for (k in 0..2) w[k] = (a.fingers[k] * x[0] + a.palm[k] * x[1] + side[k] * x[2]) * sg
                val l = V.len(w); if (l < 1e-6f) V.one(t3) else { V.unit(w); V.axis(w, l, t3) }; set(Body.finger(1, 1, s), t3); continue
            }
            V.axis(a.bend[(f - 1) * 3 + j - 1], c, t1)
            if (j == 1 && f > 1) { V.axis(a.palm, (r0.first[f - 2] * (1 - tap) + r1.first[f - 2] * tap) * sg, t2); V.mul(t2, t1, t3); set(Body.finger(f, j, s), t3) } else set(Body.finger(f, j, s), t1)
        }
    }
    fun arms() { fall(b.inArm[0]); fall(b.inArm[1]) }

    /** the eyes look [gx] to the side and [gy] up, against the head */
    fun look(gx: Float, gy: Float) {
        for (e in 0..1) {
            V.yxz(-gy, gx + (if (e == 1) .03f else -.03f), 0f, t1); V.mul(turn, Body.HEAD * 9, t1, 0, eyeTurn, e * 9)
            for (k in 0..2) eyeAt[e * 3 + k] = at[(Body.EYE + e) * 3 + k]
            System.arraycopy(eyeTurn, e * 9, turn, (Body.EYE + e) * 9, 9)
        }
    }

    /** bones as the graphics chip wants them: turn and shift from the resting body */
    fun finish() {
        for ((k, i) in b.bones.withIndex()) {
            val o = k * 12; val j = i * 9; val h = i * 3
            for (r in 0..2) { val a = turn[j + r * 3]; val c = turn[j + r * 3 + 1]; val d = turn[j + r * 3 + 2]; out[o + r * 4] = a; out[o + r * 4 + 1] = c; out[o + r * 4 + 2] = d; out[o + r * 4 + 3] = at[h + r] - (a * b.head[h] + c * b.head[h + 1] + d * b.head[h + 2]) }
        }
    }
}
