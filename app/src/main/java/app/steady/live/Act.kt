package app.steady.live

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Acting, computed while you watch. A person has a few dozen "channels" (brows, jaw, head, shoulders, eyes...), each on a spring:
 * the director says where they go and when (Key), the springs get there without jumps and settle. The mouth follows the sounds of the recorded voice.
 * The same numbers as in tools/live (scene.py, faces.py), where they were tried out.
 */

/** The channels. Face: brows (down, up, inner, outer), eyes (closed, wide, narrow), nose, jaw, mouth, four wrinkles. Body: turn, place, lean, shoulders, head, eyes. */
internal object Ch {
    private val names = "bd bu bi bo cl op sl nd ne jaw cp cr de dr el ev pr pu re ur np ndp w1 w2 w3 w4 ry px pz lean twist side shL shR hy hp hr gx gy pup ear breath ph tap bob".split(" ")
    const val FACE = 26
    val N = names.size
    private val at = names.withIndex().associate { it.value to it.index }
    operator fun get(k: String) = at[k] ?: error("no channel $k")
    val BD = get("bd"); val BU = get("bu"); val BI = get("bi"); val BO = get("bo"); val CL = get("cl"); val OP = get("op"); val NE = get("ne"); val JAW = get("jaw"); val W1 = get("w1")
    val RY = get("ry"); val PX = get("px"); val PZ = get("pz"); val LEAN = get("lean"); val TWIST = get("twist"); val SIDE = get("side"); val SHL = get("shL"); val SHR = get("shR"); val HY = get("hy"); val HP = get("hp"); val HR = get("hr")
    val GX = get("gx"); val GY = get("gy"); val PUP = get("pup"); val EAR = get("ear"); val BREATH = get("breath"); val PH = get("ph"); val TAP = get("tap"); val BOB = get("bob")
    /** how quick and how springy each one is */
    val quick = FloatArray(N) { if (it < FACE) 1.45f else 1f }; val calm = FloatArray(N) { if (it < FACE) .86f else .80f }
    init {
        for ((k, f, z) in listOf(Triple("lean", .62f, .72f), Triple("twist", .70f, .66f), Triple("side", .6f, .7f), Triple("ry", .42f, .95f), Triple("px", .4f, 1f), Triple("pz", .4f, 1f), Triple("shL", .9f, .75f), Triple("shR", .9f, .72f), Triple("hy", .95f, .66f), Triple("hp", 1f, .62f), Triple("hr", .85f, .68f),
            Triple("gx", 3.6f, .95f), Triple("gy", 3.6f, .95f), Triple("ear", .92f, .90f), Triple("ph", .7f, .9f), Triple("tap", 1.8f, .9f), Triple("pup", .7f, 1f), Triple("bob", 1.25f, .62f))) { quick[get(k)] = f; calm[get(k)] = z }
    }
    /** the parts of the mouth that speech moves */
    val MOUTH = intArrayOf(get("jaw"), get("cr"), get("de"), get("dr"), get("el"), get("ev"), get("pr"), get("pu"), get("re"), get("ur"))
}

internal object Faces {
    private fun f(vararg v: Pair<String, Float>) = FloatArray(Ch.FACE).also { o -> for ((k, x) in v) o[Ch[k]] = x }
    val all = mapOf(
        "neutral" to f("cr" to .08f, "cp" to .10f),
        "happy" to f("cp" to .95f, "re" to .20f, "ur" to .44f, "dr" to .10f, "jaw" to .11f, "sl" to .22f, "bu" to .16f, "cl" to .06f, "w3" to .40f, "w4" to .45f),
        "smile" to f("cp" to .62f, "cr" to .12f, "sl" to .14f, "bu" to .10f, "w3" to .22f, "w4" to .25f),
        "smug" to f("cp" to .58f, "cr" to .20f, "sl" to .38f, "bo" to .35f, "cl" to .08f, "w3" to .25f, "w4" to .25f),
        "thinking" to f("bd" to .32f, "bi" to .22f, "sl" to .22f, "cr" to .25f, "pu" to .16f, "de" to .10f, "w1" to .35f),
        "surprised" to f("bu" to 1.10f, "bo" to .45f, "op" to 1.0f, "jaw" to .30f, "w2" to .9f),
        "worried" to f("bi" to 1.05f, "bd" to .30f, "op" to .26f, "de" to .40f, "cr" to .12f, "w1" to .40f, "w2" to .55f),
        "angry" to f("bd" to 1.05f, "sl" to .30f, "ne" to .35f, "cr" to .25f, "de" to .32f, "nd" to .3f, "w1" to .85f, "w3" to .35f, "w4" to .30f),
        "furious" to f("bd" to 1.25f, "op" to .35f, "ne" to .85f, "ur" to .50f, "dr" to .45f, "np" to .6f, "nd" to .7f, "jaw" to .08f, "w1" to 1f, "w3" to .85f, "w4" to .25f),
        "cold" to f("bd" to .72f, "sl" to .42f, "cr" to .42f, "de" to .46f, "ne" to .1f, "w1" to .55f, "w3" to .12f, "w4" to .28f),
        "hurt" to f("bi" to .95f, "bd" to .32f, "cl" to .10f, "de" to .72f, "el" to .22f, "w1" to .5f, "w2" to .4f, "w3" to .18f),
        "sad" to f("bi" to 1.10f, "cl" to .24f, "de" to .80f, "el" to .28f, "w1" to .30f, "w2" to .42f, "w3" to .12f),
        "tired" to f("cl" to .22f, "bi" to .12f, "de" to .18f, "w2" to .1f),
        "alert" to f("op" to .30f, "bu" to .28f, "w2" to .25f),
        "laugh" to f("cp" to 1f, "re" to .28f, "ur" to .52f, "dr" to .16f, "jaw" to .36f, "sl" to .42f, "bu" to .22f, "cl" to .22f, "w3" to .5f, "w4" to .7f),
    )
    /** each channel moves these parts of the face (left, right); numbers are the order of EXP in tools/live/person.py */
    private val parts = "eye-left-closure eye-left-opened-up eye-left-slit eye-right-closure eye-right-opened-up eye-right-slit eyebrows-left-down eyebrows-left-extern-up eyebrows-left-inner-up eyebrows-left-up eyebrows-right-down eyebrows-right-extern-up eyebrows-right-inner-up eyebrows-right-up mouth-compression mouth-corner-puller mouth-depression-retraction mouth-depression mouth-elevation mouth-eversion mouth-open mouth-parling mouth-part-later mouth-protusion mouth-pursing mouth-retraction mouth-upward-retraction neck-platysma nose-compression nose-depression nose-left-dilatation nose-left-elevation nose-right-dilatation nose-right-elevation".split(" ")
    val COUNT = parts.size
    val CLOSED = intArrayOf(parts.indexOf("eye-left-closure"), parts.indexOf("eye-right-closure")); val WIDE = intArrayOf(parts.indexOf("eye-left-opened-up"), parts.indexOf("eye-right-opened-up"))
    private val map = "bd:eyebrows-@-down bu:eyebrows-@-up bi:eyebrows-@-inner-up bo:eyebrows-@-extern-up op:eye-@-opened-up sl:eye-@-slit nd:nose-@-dilatation ne:nose-@-elevation jaw:mouth-open cp:mouth-corner-puller cr:mouth-compression de:mouth-depression dr:mouth-depression-retraction el:mouth-elevation ev:mouth-eversion pr:mouth-protusion pu:mouth-pursing re:mouth-retraction ur:mouth-upward-retraction np:neck-platysma ndp:nose-depression"
    val from = map.split(" ").map { it.split(":") }.map { (k, p) -> Triple(Ch[k], parts.indexOf(p.replace("@", "left")), parts.indexOf(p.replace("@", "right"))) }
}

/** Where a hand is and what it does. Place: from the shoulder (out, up, forward), fingers point to, palm faces, finger curls, spread, thumb across. */
class Hand(val n: FloatArray, /** 0: from the shoulder, 1: from the middle of the belly, 2: from the chin */ val from: Int = 0) {
    companion object {
        private val RELAX = floatArrayOf(.15f, .25f, .2f, .22f, .32f, .2f, .30f, .42f, .25f, .36f, .48f, .28f, .42f, .50f, .30f, .02f, .3f, .5f)
        private val OPEN = floatArrayOf(-.10f, .05f, .05f, .02f, .10f, .06f, .05f, .12f, .08f, .10f, .18f, .10f, .16f, .22f, .12f, .27f, -.05f, .12f)
        private val POINT = floatArrayOf(.3f, -.3f, -.8f, .02f, .06f, .04f, 1.1f, 1.4f, .9f, 1.2f, 1.45f, .9f, 1.25f, 1.45f, .9f, .05f, .4f, .95f)
        private val FIST = floatArrayOf(.3f, -.3f, -.8f, 1.2f, 1.5f, .9f, 1.25f, 1.5f, .9f, 1.3f, 1.5f, .9f, 1.3f, 1.45f, .9f, 0f, .4f, 1f)
        private val SOFT = floatArrayOf(.10f, .20f, .15f, .30f, .40f, .22f, .34f, .46f, .26f, .38f, .50f, .28f, .42f, .52f, .30f, .03f, .15f, .45f)
        private fun h(p: FloatArray, f: FloatArray, q: FloatArray, s: FloatArray, from: Int = 0): Hand { V.unit(f); V.unit(q); return Hand(p + f + q + s, from) }
        private fun v(a: Float, b: Float, c: Float) = floatArrayOf(a, b, c)
        val all = hashMapOf(
            "hang" to h(v(.50f, -4.35f, .60f), v(.05f, -1f, .22f), v(-1f, -.05f, .12f), RELAX), "offer" to h(v(-.20f, -1.30f, 2.60f), v(.10f, .30f, 1f), v(-.30f, 1f, .05f), OPEN),
            "chop" to h(v(-.45f, -.80f, 2.75f), v(-.15f, .55f, 1f), v(-1f, .10f, 0f), OPEN.copyOf().also { it[15] = .14f }), "wide" to h(v(.30f, .05f, 2.05f), v(.42f, .95f, .38f), v(-.35f, .10f, 1f), OPEN),
            "point" to h(v(-.25f, -.60f, 3.55f), v(-.15f, .10f, 1f), v(-.6f, -.8f, 0f), POINT), "fist" to h(v(.05f, -2.0f, 2.85f), v(-.25f, .55f, .85f), v(-.8f, .45f, -.1f), FIST),
            "chest" to h(v(-1.35f, -1.35f, 1.95f), v(-.95f, .22f, .25f), v(-.25f, 0f, -1f), RELAX), "fistlow" to h(v(.42f, -4.05f, .75f), v(.05f, -1f, .25f), v(-1f, -.05f, .12f), FIST),
            "low" to h(v(.0f, -2.60f, 2.05f), v(.12f, -.10f, 1f), v(-.75f, .65f, .10f), RELAX), "lowopen" to h(v(.10f, -2.30f, 2.15f), v(.30f, -.02f, 1f), v(-.35f, 1f, .10f), OPEN),
            "palms" to h(v(-.30f, -.95f, 2.70f), v(.10f, .95f, .35f), v(-.10f, -.25f, 1f), OPEN), "list" to h(v(-.50f, -1.35f, 2.45f), v(-.55f, .35f, .85f), v(-.55f, .85f, .1f), OPEN.copyOf().also { it[15] = .2f }),
            // the hands rest on each other in front of the belly
            "clasp" to h(v(.62f, .05f, .30f), v(-1f, -.18f, .30f), v(-.12f, .25f, -1f), SOFT, 1), "claspover" to h(v(.50f, .10f, .62f), v(-1f, -.30f, .12f), v(-.10f, .10f, -1f), SOFT, 1),
            "chin" to h(v(.40f, -.84f, .58f), v(-.30f, 1f, -.12f), v(-.20f, -.10f, -1f), floatArrayOf(.05f, .15f, .10f, .55f, .75f, .45f, .95f, 1.25f, .7f, 1.05f, 1.3f, .7f, 1.1f, 1.3f, .7f, .05f, -.10f, 0f), 2),
        )
        const val N = 27
    }
}

/** From time [t] on: this face (null keeps it), how quickly, which channels go where, what the left and the right hand do (null keeps them). */
class Key(val t: Float, val face: String?, val speed: Float, val set: List<Pair<Int, Float>> = emptyList(), val left: String? = null, val right: String? = null, val strength: Float = 1f)

/** When each sound of a line happens: the shapes of the mouth, how loud it is, and the words that are stressed. */
class Speech private constructor(ids: IntArray, lasts: FloatArray, loud: FloatArray, stress: BooleanArray, wait: Float) {
    private val n: Int; val length: Float
    private val x: Array<FloatArray>; private val on: FloatArray; private val acc: FloatArray
    /** moments that are stressed, and where a new breath begins */
    val beats: List<Float>; val phrases: List<Float>

    init {
        val from = FloatArray(ids.size); var t = wait; for (i in ids.indices) { from[i] = t; t += lasts[i] }; length = t; n = ((t + .4f) * RATE).toInt() + 2
        val m = Array(10) { FloatArray(n) }; val o = FloatArray(n); val shut = FloatArray(n); val a = FloatArray(n)
        for (i in ids.indices) {
            val lead = .035f; val u = max(0f, from[i] - lead); val z = max(0f, from[i] + lasts[i] - lead); val j0 = (u * RATE).toInt().coerceIn(0, n - 1); val j1 = (z * RATE).toInt().coerceIn(j0, n - 1); val g = min(loud[i], 1.35f)
            for (j in (from[i] * RATE).toInt().coerceAtLeast(0) until min(n, ((from[i] + lasts[i]) * RATE).toInt() + 1)) a[j] = max(a[j], loud[i])
            val s = when { ids[i] == 0 -> null; ids[i] == H -> (i + 1 until ids.size).firstOrNull { ids[it] in 1 until H }?.let { SHAPES[ids[it]] }; else -> SHAPES[ids[i]] }
            if (s == null) { for (j in j0 until j1) { o[j] = max(o[j], if (z - u < .13f) 1f else .35f) }; continue }
            val weak = if (ids[i] == H) .75f else 1f; val open = .52f + .80f * g; val more = .7f + .35f * g
            for (j in j0..j1) {
                o[j] = 1f; val q = if (s.size > 1 && j > j0 + (j1 - j0) * .52f) s[1] else s[0]
                for (k in 0..9) m[k][j] = q[k] * weak * (when (k) { 0 -> open; 9, 3, 8 -> more; else -> 1f })
            }
            if (ids[i] == P) { val c = (j0 + j1) / 2; val h = max(3, (j1 - j0) / 2 + 1); for (j in max(0, c - h) until min(n, c + h)) shut[j] = 1f }
        }
        x = Array(10) { soft(m[it], 3f) }; val c = soft(shut, 1.7f)
        for (j in 0 until n) { val k = min(1f, c[j] * 1.15f); x[0][j] *= 1 - .97f * k; x[1][j] = max(x[1][j], .80f * k); for (q in intArrayOf(9, 3, 6, 7)) x[q][j] *= 1 - .45f * k }
        on = soft(o, 4.2f); acc = soft(a, 7.5f)
        // stressed: marked in the dictionary and louder than its neighbours
        val b = ArrayList<Pair<Float, Float>>(); for (i in ids.indices) if (stress[i]) b += from[i] + lasts[i] * .4f to loud[i] + lasts[i]
        val mid = b.map { it.second }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }; val kept = ArrayList<Pair<Float, Float>>()
        for (k in b) if (k.second >= mid * .98f) { val l = kept.lastOrNull(); if (l == null || k.first - l.first > .42f) kept += k else if (k.second > l.second) kept[kept.size - 1] = k }
        beats = kept.map { it.first }
        phrases = listOf(wait) + ids.indices.filter { ids[it] == 0 && lasts[it] > .13f && it + 1 < ids.size }.map { from[it] + lasts[it] }
    }

    fun mouth(t: Float, k: Int) = at(x[k], t); fun voice(t: Float) = at(on, t); fun loud(t: Float) = at(acc, t)
    private fun at(a: FloatArray, t: Float): Float { val q = t * RATE; if (q < 0 || q >= n - 1) return 0f; val i = q.toInt(); return a[i] + (a[i + 1] - a[i]) * (q - i) }

    companion object {
        const val RATE = 100f
        private const val P = 18; private const val H = 29
        // jaw cr de dr el ev pr pu re ur
        private fun m(jaw: Float = 0f, cr: Float = 0f, dr: Float = 0f, el: Float = 0f, pr: Float = 0f, pu: Float = 0f, re: Float = 0f, ur: Float = 0f) = floatArrayOf(jaw, cr, 0f, dr, el, 0f, pr, pu, re, ur)
        private val A = m(.60f, re = .10f, ur = .12f); private val E = m(.40f, re = .32f, ur = .16f, dr = .10f); private val I = m(.17f, re = .52f, ur = .20f, dr = .17f); private val O = m(.44f, pr = .38f, pu = .40f); private val U = m(.18f, pr = .50f, pu = .54f)
        /** in the order of IDS in tools/live/lips.py */
        private val SHAPES: Array<Array<FloatArray>> = arrayOf(arrayOf(FloatArray(10)), arrayOf(A), arrayOf(m(.54f, re = .30f, ur = .16f, dr = .08f)), arrayOf(m(.42f, re = .08f, ur = .10f)), arrayOf(m(.25f, re = .08f)), arrayOf(E), arrayOf(m(.25f, pr = .32f, pu = .28f)), arrayOf(m(.50f, pr = .36f, pu = .38f)), arrayOf(O),
            arrayOf(m(.23f, re = .34f, ur = .15f, dr = .10f)), arrayOf(I), arrayOf(m(.26f, pr = .36f, pu = .36f)), arrayOf(U), arrayOf(E, I), arrayOf(A, I), arrayOf(O, U), arrayOf(A, U), arrayOf(O, I), arrayOf(m(cr = .80f)), arrayOf(m(.07f, ur = .30f, cr = .22f, el = .18f)), arrayOf(m(.12f, pr = .48f, pu = .58f)), arrayOf(m(.18f, re = .45f, ur = .15f)),
            arrayOf(m(.14f, re = .14f, dr = .15f, ur = .10f)), arrayOf(m(.16f, re = .22f, dr = .20f, ur = .10f)), arrayOf(m(.24f, re = .20f, ur = .12f)), arrayOf(m(.08f, re = .40f, ur = .22f, dr = .30f)), arrayOf(m(.12f, pr = .34f, pu = .22f, dr = .18f, ur = .12f)), arrayOf(m(.24f, re = .18f, dr = .12f)), arrayOf(m(.18f, pr = .28f, pu = .20f)))
        private const val LETTERS = "a:1 e:5 i:9 o:8 u:3 y:10 b:18 p:18 m:18 f:19 v:19 w:20 j:21 t:23 d:23 n:23 l:24 s:25 z:25 c:27 k:27 g:27 q:27 x:27 r:28 h:29"
        private val letter = LETTERS.split(" ").associate { it[0] to it.substring(2).toInt() }

        private fun soft(a: FloatArray, s: Float): FloatArray {
            val r = (s * 3).toInt() + 1; val g = FloatArray(2 * r + 1) { exp(-.5f * (it - r) * (it - r) / (s * s)) }; val w = g.sum()
            return FloatArray(a.size) { i -> var v = 0f; for (k in -r..r) { val j = i + k; if (j in a.indices) v += a[j] * g[k + r] }; v / w }
        }

        /** a line nobody recorded: the letters stand for the sounds */
        fun ofText(text: String, seconds: Float): Speech? {
            val w = text.replace(Regex("\\([^)]*\\)"), " ").lowercase(); val id = ArrayList<Int>(); val d = ArrayList<Float>(); val st = ArrayList<Boolean>(); var fresh = true; var word = 0
            for ((i, c) in w.withIndex()) {
                val q = letter[c]
                if (q == null) { if (id.isNotEmpty()) { id += 0; d += if (c in ".,!?;:…") 3.2f else .7f; st += false }; fresh = true; word++; continue }
                if (i > 0 && w[i - 1] == c) continue
                val vowel = q < 18; val len = w.drop(i).takeWhile { it.isLetter() }.length; id += q; d += if (vowel) 1.5f else .9f; st += vowel && fresh && len > 2; if (vowel) fresh = false
            }
            if (id.none { it > 0 }) return null
            val k = seconds / d.sum(); return Speech(id.toIntArray(), FloatArray(d.size) { d[it] * k }, FloatArray(d.size) { if (id[it] == 0) 0f else .85f + .15f * sin(it * .7f) }, st.toBooleanArray(), .05f)
        }

        /** the sounds of all recorded lines, by key */
        class Book(b: ByteArray) {
            private val d = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); private val n = d.getInt(4); private val at = HashMap<Long, IntArray>(n * 2); private val all: Int; private val from = 8 + n * 12
            init { var s = 0; for (i in 0 until n) { val o = 8 + i * 12; val k = java.lang.Long.reverseBytes(d.getLong(o)); val c = d.getShort(o + 10).toInt() and 0xffff; at[k] = intArrayOf(d.getShort(o + 8).toInt() and 0xffff, c, s); s += c }; all = s }
            operator fun get(key: String): Speech? {
                val (w, c, s) = at[java.lang.Long.parseUnsignedLong(key, 16)] ?: return null; fun u(f: Int, i: Int) = d.get(from + f * all + s + i).toInt() and 255
                return Speech(IntArray(c) { u(0, it) and 127 }, FloatArray(c) { u(1, it) / 100f }, FloatArray(c) { u(2, it) / 160f }, BooleanArray(c) { u(0, it) >= 128 }, w / 100f)
            }
        }
    }
}

/** How this person holds a phone (found by tools/live/gripfit.py). */
class Grip(private val o: org.json.JSONObject) {
    private fun a(k: String) = o.getJSONArray(k).floats()
    private fun hold(k: String) = o.getJSONObject(k).let { h -> val f = h.getJSONArray("f"); Array(5) { f.getJSONArray(it).floats() } to (h.getJSONArray("sp").floats() to h.getJSONArray("tv").floats()) }
    val ph = a("ph"); internal val hold = hold("hold"); internal val press = hold("press"); val side = if (o.getString("hand") == "L") 0 else 1
    val earAt = o.getJSONObject("ear").getJSONArray("c").floats(); val earLong = o.getJSONObject("ear").getJSONArray("L").floats(); val earOut = o.getJSONObject("ear").getJSONArray("n").floats()
}

/** One person on the set: what the channels do, moment by moment, and the pose that comes out of it. */
class Actor(val who: String, val body: Body, val grip: Grip?) {
    val pose = Pose(body)
    private val x = FloatArray(Ch.N); private val v = FloatArray(Ch.N); private val goal = FloatArray(Ch.N)
    private val h = Array(2) { FloatArray(Hand.N) }; private val hv = Array(2) { FloatArray(Hand.N) }; private val hg = Array(2) { Hand.all.getValue("hang") }
    /** the voice begins a little after the picture: everything planned for its words waits for it */
    var late = 0f
    private fun due(k: Key, t: Float) = k.t + (if (k.t > .2f) late else 0f) <= t
    private var keys: List<Key> = emptyList(); private var next = 0; private var speed = 8f; private var now = 0f
    private var speech: Speech? = null; private var rnd = java.util.Random(1); private var phase = 0f
    private val blinks = ArrayList<Float>()
    /** holds a phone in this shot; how much they are looking at it, 0 (at the ear) to 1 */
    var phone = false
    val reads: Float get() = if (phone) 1 - x[Ch.EAR].coerceIn(0f, 1f) else 0f
    /** steps from side to side when standing: which leg carries the weight */
    var weight = 1f
    val face = FloatArray(Faces.COUNT); val wrinkles = FloatArray(4); var pupil = 1f; var lid = .55f; var lag = 0f; private var lagV = 0f; private var lastTurn = 0f
    /** the phone: 9 numbers of turn, 3 of place */
    val phoneTurn = FloatArray(9); val phoneAt = FloatArray(3)
    /** in the world: between the eyes, chest */
    val eyes = FloatArray(3); val chest = FloatArray(3)
    private val c = FloatArray(Ch.N)
    /** how much each hand is at the chin */
    private val chinK = FloatArray(2)

    private var baseX = 0f; private var baseZ = 0f; private var baseTurn = 0f; private var sunk = 0f
    /** walking: how much of it (0 stands still), and where in the step */
    var going = 0f; var gait = 0f
    /** where this person stands on the set, and how they are turned */
    fun stand(x: Float, z: Float, turn: Float = 0f, lower: Float = 0f) { baseX = x; baseZ = z; baseTurn = turn; sunk = lower }

    /** a new shot. [keep]: it goes on from the last one without a jump */
    fun begin(k: List<Key>, say: Speech?, seed: Int, length: Float, keep: Boolean, holds: Boolean) {
        keys = k.sortedBy { it.t }; next = 0; late = 0f; idleAt = 0f; back = null; speech = say; now = 0f; rnd = java.util.Random(seed * 7919L + who.hashCode()); if (!keep) phase = rnd.nextFloat() * 6f; phone = holds && grip != null
        if (!keep) {
            goal.fill(0f); goal[Ch.PUP] = 1f; goal[Ch.BREATH] = 1f; goal[Ch.PH] = 5.45f; hg.fill(Hand.all.getValue("hang")); while (next < keys.size && keys[next].t <= 0f) take(keys[next++])
            goal.copyInto(x); v.fill(0f); fresh = true; for (s in 0..1) chinK[s] = if (hg[s].from == 2) 1f else 0f; lag = 0f; lagV = 0f; blinks.clear(); for (s in 0..1) { place(s, h[s]); hv[s].fill(0f) }; shape(0f, -1f); fresh = false; for (s in 0..1) place(s, h[s])
        }
        blinks.clear(); var t = .35f + rnd.nextFloat() * 1.8f; while (t < length + 30) { blinks += t; if (rnd.nextFloat() < .14f) blinks += t + .30f; t += 1.7f + rnd.nextFloat() * 3.1f }
    }
    /** nothing has been posed yet: a hand can't look for the chin */
    private var fresh = false

    private fun take(k: Key) {
        speed = k.speed; k.face?.let { f -> val a = Faces.all[f] ?: Faces.all.getValue("neutral"); for (i in 0 until Ch.FACE) goal[i] = a[i] * k.strength }
        for ((i, q) in k.set) { if (i == Ch.GX && abs(q - goal[Ch.GX]) > .28f && k.t > 0 && blinks.none { abs(it - k.t) < .8f }) blinks += k.t + .03f; goal[i] = q }
        k.left?.let { hg[0] = Hand.all.getValue(it) }; k.right?.let { hg[1] = Hand.all.getValue(it) }
    }

    /** where a hand should be now, measured from its shoulder */
    private fun place(s: Int, o: FloatArray) {
        val g = hg[s]; g.n.copyInto(o); val r = body.reach
        if (g.from == 0 || fresh && g.from == 2) { val n = if (g.from == 0) g.n else Hand.all.getValue("low").n; for (k in 0..2) o[k] = n[k] * r; if (o[1] < -3.6f * r) o[0] += hang; return }
        // measured from the belly or from the chin: turned into "from the shoulder", so that the way there stays smooth
        val so = if (s == 0) 1f else -1f; val i = Body.UPPER1 + s
        if (g.from == 1) { val y = body.head[Body.SPINE1 * 3 + 1] - 3.05f * r; o[0] = (so * g.n[0] - body.head[i * 3]) * so; o[1] = y + g.n[1] - body.head[i * 3 + 1]; o[2] = belly(y) + g.n[2] - body.head[i * 3 + 2]; return }
        val p = FloatArray(3); val q = FloatArray(3); pose.point(Body.HEAD, so * g.n[0], body.chin[0] + g.n[1], body.chin[1] + g.n[2], p); for (k in 0..2) p[k] -= pose.at[i * 3 + k]
        for (k in 0..2) q[k] = pose.turn[Body.SPINE1 * 9 + k] * p[0] + pose.turn[Body.SPINE1 * 9 + 3 + k] * p[1] + pose.turn[Body.SPINE1 * 9 + 6 + k] * p[2]
        o[0] = q[0] * so; o[1] = q[1]; o[2] = q[2]
    }
    /** how far out the hands hang, past the hips and the clothes */
    private val hang: Float by lazy { val y = body.shoulder - 4.35f * body.reach; max(0f, wide(y) + .42f - (abs(body.head[Body.UPPER1 * 3]) + .50f * body.reach)) }
    private fun row(y: Float, k: Int): Float { val a = body.round; if (a.isEmpty()) return if (k == 3) .1f else 1.3f; val n = a.size / 4; var i = 0; while (i < n - 2 && a[(i + 1) * 4] < y) i++; val u = ((y - a[i * 4]) / (a[(i + 1) * 4] - a[i * 4])).coerceIn(0f, 1f); return a[i * 4 + k] * (1 - u) + a[(i + 1) * 4 + k] * u }
    private fun wide(y: Float) = row(y, 1)
    private fun belly(y: Float) = row(y, 3) + row(y, 2)

    // nothing is planned any more (you are choosing, or reading): people who wait look aside and back, tilt their head, shift their weight, breathe in, raise a brow, press their lips together
    private var idleAt = 0f; private var back: List<Pair<Int, Float>>? = null; private var backAt = 7f
    private fun idle() {
        if (next < keys.size || now < idleAt) return
        back?.let { b -> back = null; take(Key(now, null, backAt, b)); idleAt = now + 1.8f + rnd.nextFloat() * 3.0f; return }
        if (idleAt == 0f) { idleAt = now + 1.4f + rnd.nextFloat() * 2f; return }
        val r = rnd.nextFloat(); val q = rnd.nextFloat() - .5f; backAt = 7f; var stays = .8f + rnd.nextFloat() * 1.2f; fun more(c: Int, a: Float) = c to goal[c] + a
        val to = when {
            r < .40f -> { val sg = if (goal[Ch.HY] > 0) -1f else 1f; listOf(more(Ch.HY, sg * .15f), Ch.GX to (goal[Ch.GX] + sg * .33f).coerceIn(-.42f, .42f), more(Ch.GY, q * .25f)) }
            r < .58f -> listOf(more(Ch.HR, q * .16f), more(Ch.HP, .05f))
            r < .73f -> listOf(more(Ch.SIDE, q * .12f), more(Ch.TWIST, q * .14f), more(Ch.SHL, .05f), more(Ch.SHR, .05f))
            r < .84f -> { backAt = 3.6f; stays = .9f; listOf(more(Ch.SHL, .11f), more(Ch.SHR, .11f), more(Ch.HP, -.05f), more(Ch.LEAN, -.02f)) }
            r < .93f -> { stays *= .6f; listOf(more(Ch.BU, .34f), more(Ch.HP, -.03f), more(Ch.HR, q * .10f)) }
            else -> listOf(more(Ch["cr"], .38f), more(Ch["de"], .14f), more(Ch.HP, .04f))
        }
        back = to.map { it.first to goal[it.first] }; take(Key(now, null, backAt.coerceAtMost(7f), to)); idleAt = now + stays
    }

    /** the springs move on to the moment [t] of the shot */
    fun step(t: Float) {
        val gone = (t - now).coerceIn(0f, .12f); if (gone <= 0f) return; idle()
        val n = max(1, (gone / .0042f + .5f).toInt()); val dt = gone / n; val aim = Array(2) { FloatArray(Hand.N) }; for (s in 0..1) place(s, aim[s])
        for (q in 0 until n) {
            now += dt; while (next < keys.size && due(keys[next], now)) { take(keys[next++]); for (s in 0..1) place(s, aim[s]) }
            for (i in 0 until Ch.N) { val w = speed * Ch.quick[i]; v[i] += (w * w * (goal[i] - x[i]) - 2 * Ch.calm[i] * w * v[i]) * dt; x[i] += v[i] * dt }
            val w = speed * .88f; for (s in 0..1) { val a = h[s]; val b = hv[s]; val g = aim[s]; for (i in 0 until Hand.N) { b[i] += (w * w * (g[i] - a[i]) - 1.4f * w * b[i]) * dt; a[i] += b[i] * dt } }
        }
        now = t
        for (s in 0..1) chinK[s] += ((if (hg[s].from == 2) 1f else 0f) - chinK[s]) * (1 - exp(-gone * 7))
        // loose things follow late
        val turn = x[Ch.HY] + x[Ch.RY]; val vel = ((turn - lastTurn) / gone).let { if (abs(it) > 12) 0f else it }; lastTurn = turn; lagV += (-vel * 22 - lag * 150 - lagV * 10) * min(gone, .033f); lag = (lag + lagV * min(gone, .033f)).coerceIn(-1f, 1f)
    }

    /** a small swing that never repeats itself */
    private fun dart(k: Int, t: Float): Float { val i = (t / .47f).toInt() * 7 + k + who.hashCode() % 1000; var q = i * -0x61c88647; q = q xor (q ushr 15); q *= 0x2c1b3c6d; q = q xor (q ushr 12); return (q and 0xffff) / 32768f - 1f }

    /** everything of this moment. [sayT]: how far the voice is; below 0 it hasn't begun */
    fun shape(t: Float, sayT: Float, quietHands: Boolean = false) {
        x.copyInto(c); val ph = phase; val breath = sin(t * 2f + ph); val br = breath * c[Ch.BREATH]
        c[Ch.HY] += .014f * sin(t * .83f + 1 + ph) + .008f * sin(t * 2.1f); c[Ch.HP] += .010f * sin(t * 1.17f + 2) + .008f * breath; c[Ch.HR] += .010f * sin(t * .71f + ph); c[Ch.LEAN] += .008f * breath; c[Ch.TWIST] += .012f * sin(t * .6f + ph); c[Ch.SIDE] += .012f * sin(t * .53f + 1 + ph)
        c[Ch.GX] += .030f * dart(1, t + ph); c[Ch.GY] += .022f * dart(2, t + ph)
        var b = 0f; for (z in blinks) { val d = t - z; if (d >= 0 && d < .25f) b = max(b, if (d < .07f) ease(d / .07f) else if (d < .105f) 1f else 1 - ease((d - .105f) / .145f)) }
        speech?.let { s -> val k = if (sayT < -.05f) 0f else s.voice(sayT); if (k > 0) {
            for ((i, m) in Ch.MOUTH.withIndex()) c[m] = c[m] * (1 - k * .80f) + s.mouth(sayT, i) * k
            val a = s.loud(sayT); c[Ch.HP] += .050f * (a - .55f) * k; c[Ch.BU] += .10f * max(0f, a - .8f) * k
        } }
        // the face
        face.fill(0f)
        for ((k, l, r) in Faces.from) { val q = c[k]; if (abs(q) < 1e-3f) continue; if (l == r) face[l] = q else { val u = if (k == Ch.BO) .30f else if (k < Ch.CL || k == Ch.NE) .06f else 0f; face[l] = q * (1 + u * lop); face[r] = q * (1 - u * lop) } }
        val cl = max(c[Ch.CL] * (1 - b), 0f) + b; for (e in 0..1) { face[Faces.CLOSED[e]] = (cl + max(0f, c[Ch.GY]) * .55f).coerceIn(0f, 1f); if (b > .3f) face[Faces.WIDE[e]] *= 1 - b }
        for (k in 0..3) wrinkles[k] = c[Ch.W1 + k].coerceIn(0f, 1.1f); pupil = c[Ch.PUP]; lid = .60f - .35f * cl - .25f * max(0f, c[Ch.GY])
        // the body
        val p = pose; val m = FloatArray(9); val ry = c[Ch.RY]; val tilt = .035f * weight
        p.clear(baseX + c[Ch.PX] - tilt * 2.2f, -body.floor, baseZ + c[Ch.PZ]); V.yxz(0f, ry + baseTurn, tilt, m); p.set(Body.ROOT, m)
        val le = c[Ch.LEAN]; val tw = c[Ch.TWIST]; val sd = c[Ch.SIDE] - tilt * .9f
        for (i in 0..4) { val k = Body.SPINE_K[i]; turnZ(tw * k, (le + .010f * br) * k * 1.25f, sd * k, m); p.set(Body.SPINE[i], m) }
        val hy = c[Ch.HY] - tw * .6f; val hp = c[Ch.HP] - le * .75f; val hr = c[Ch.HR]; for (i in 0..3) { val k = Body.NECK_K[i]; turnZ(hy * k, hp * k, hr * k, m); p.set(Body.NECK[i], m) }
        val ear = if (phone) c[Ch.EAR].coerceIn(0f, 1.04f) else 0f
        for (s in 0..1) { val sg = if (s == 0) 1f else -1f; val up = c[Ch.SHL + s] + .035f * max(0f, br) + if (phone && grip!!.side == s) .10f * ear else 0f; V.yxz(0f, 0f, sg * up * .9f, m); p.set(Body.CLAV + s, m); V.yxz(0f, 0f, sg * up * .35f, m); p.set(Body.SHOULDER + s, m) }
        // one leg carries the weight, the other one rests
        val free = if (weight > 0) 1 else 0; V.yxz(-.10f * abs(weight), if (free == 0) .16f else -.16f, -tilt, m); p.set(Body.LEG1 + free, m); V.yxz(.17f * abs(weight), 0f, 0f, m); p.set(Body.LEG2 + free, m); V.yxz(0f, if (free == 0) -.06f else .06f, -tilt, m); p.set(Body.LEG1 + 1 - free, m)
        if (going > .01f) for (s in 0..1) {
            // the leg swings from the hip, bends on its way forward, and the foot rolls off the floor
            val a = gait + s * PI.toFloat(); val sw = sin(a); val lift = max(0f, kotlin.math.cos(a)); val g = going; val r = 1 - g; val rest = if (s == free) 1f else 0f
            val hip = -.40f * sw * g - .16f * lift * g - .10f * rest * r * abs(weight); val knee = (.10f + .78f * lift * lift) * g + .17f * rest * r * abs(weight)
            V.yxz(hip, 0f, 0f, m); p.set(Body.LEG1 + s, m); V.yxz(knee, 0f, 0f, m); p.set(Body.LEG2 + s, m); V.yxz((-hip - knee) * .75f * g, 0f, 0f, m); p.set(FOOT + s, m)
        }
        p.trunk(); p.lower(soles() + sunk); val body3 = Body.SPINE1 * 9; val w = FloatArray(3); val f = FloatArray(3); val q = FloatArray(3); val pole = FloatArray(3)
        for (s in 0..1) {
            if (phone && grip!!.side == s) { phoneArm(ear, f, q); continue }
            val a = h[s]; val so = if (s == 0) 1f else -1f; val i = Body.UPPER1 + s; val sh = body.parent[i]; val from = FloatArray(3)
            V.turn(p.turn, sh * 9, body.off[i * 3], body.off[i * 3 + 1], body.off[i * 3 + 2], from); for (k in 0..2) from[k] += p.at[sh * 3 + k]
            V.turn(p.turn, body3, so * a[0], a[1] + .03f * br - .42f * c[Ch.BOB] * (if (a[1] > -3.4f) 1f else .15f), a[2] + (if (going > .01f) 1.25f * sin(gait + s * PI.toFloat() + PI.toFloat()) * going else 0f) , w); for (k in 0..2) w[k] += from[k]
            V.turn(p.turn, body3, so * a[3], a[4], a[5], f); V.turn(p.turn, body3, so * a[6], a[7], a[8], q); p.handTurn(s, f, q, m); clear(s, w, m)
            // with a hand at the chin the elbow is in front of the ribs, not behind them
            val z = chinK[s]; V.turn(p.turn, body3, so * (.75f - .20f * z), -.85f - .15f * z, -.75f + 1.10f * z, pole); p.reach(s, w, pole, m)
            // the forearm goes round the body as well
            for (k in 0..2) f[k] = (w[k] + p.elbow[k]) / 2; if (out(this, f, .12f, q)) { for (k in 0..2) w[k] += q[k] * 1.8f; p.reach(s, w, pole, m) }
            p.fingers(s, a, 9, a[24], a[25], a[26])
        }
        p.arms(); p.look(c[Ch.GX], -c[Ch.GY] * .80f); p.finish()
        for (k in 0..2) eyes[k] = 0f; p.point(Body.HEAD, body.eyes[0], body.eyes[1], body.eyes[2], eyes); p.point(Body.SPINE1, 0f, body.head[Body.SPINE1 * 3 + 1] - 2f, .6f, chest)
        if (phone) phonePlace()
    }
    /** nobody's face is the same on both sides */
    private val lop = if (who.hashCode() and 1 == 0) 1f else -1f

    private fun turnZ(y: Float, x: Float, z: Float, m: FloatArray) = V.yxz(x, y, z, m)

    /** people who stand close by: hands keep out of them too */
    var others: List<Actor> = emptyList()

    /** the hand passes the clothes, never through them: pushes its place outward */
    private fun clear(s: Int, w: FloatArray, m: FloatArray) {
        val a = body.arm[s]; val d = FloatArray(3); val q = FloatArray(3); val best = FloatArray(3)
        for (who in listOf(this) + others) repeat(2) {
            var worst = 0f
            for (k in 0..3) {
                val along = ALONG[k]; V.turn(m, 0, a.fingers[0] * along, a.fingers[1] * along, a.fingers[2] * along, d); for (i in 0..2) d[i] += w[i]
                if (out(who, d, .22f, q)) { val l = V.len(q); if (l > worst) { worst = l; q.copyInto(best) } }
            }
            if (worst > 0f) for (i in 0..2) w[i] += best[i]
        }
    }
    /** if the point [d] is inside the clothes of [o] (or closer than [gap]): the way out, into [way] */
    private fun out(o: Actor, d: FloatArray, gap: Float, way: FloatArray): Boolean {
        val b = o.body; val p = o.pose; if (b.round.isEmpty()) return false
        val near = if (d[1] > p.at[Body.SPINE[3] * 3 + 1]) Body.SPINE1 else if (d[1] > p.at[Body.SPINE[1] * 3 + 1]) Body.SPINE[2] else Body.ROOT; val z0 = d[0] - p.at[near * 3]; val z1 = d[1] - p.at[near * 3 + 1]; val z2 = d[2] - p.at[near * 3 + 2]; val t = near * 9
        val x = p.turn[t] * z0 + p.turn[t + 3] * z1 + p.turn[t + 6] * z2 + b.head[near * 3]; val y = p.turn[t + 1] * z0 + p.turn[t + 4] * z1 + p.turn[t + 7] * z2 + b.head[near * 3 + 1]; val z = p.turn[t + 2] * z0 + p.turn[t + 5] * z1 + p.turn[t + 8] * z2 + b.head[near * 3 + 2]
        if (y > b.shoulder - .3f || y < b.round[0]) return false
        val mid = o.row(y, 3); val rx = o.row(y, 1) + gap; val rz = o.row(y, 2) + gap; val u = x / rx; val v = (z - mid) / rz; val r = sqrt(u * u + v * v); if (r >= 1f || r < .02f) return false
        val k = 1 / r - 1; V.turn(p.turn, t, x * k, 0f, (z - mid) * k, way); return true
    }

    private val held = FloatArray(9); private val heldAt = FloatArray(3)
    private fun phoneArm(ear: Float, f: FloatArray, q: FloatArray) {
        val g = grip!!; val d = g.side; val s = if (d == 0) 1f else -1f; val p = pose; val b = body; val sp = Body.SPINE1; val dy = b.head[Body.NECK[0] * 3 + 1] - 7.5f; val t3 = p.turn; val c0 = FloatArray(3); p.point(sp, s * .55f, c[Ch.PH] + dy, 3.05f, c0)
        val em = FloatArray(3); p.point(Body.HEAD, b.eyes[0], b.eyes[1], b.eyes[2], em); val n = FloatArray(3) { em[it] - c0[it] }; V.unit(n); val o = FloatArray(3); V.turn(t3, sp * 9, 0f, 0f, -.34f, o); for (k in 0..2) n[k] += o[k]; n[1] -= .22f; V.unit(n)
        val up = FloatArray(3); V.turn(t3, sp * 9, s * -.16f, 1f, .25f, up); V.flat(up, n); V.unit(up); val f0 = lay(up, n)
        // at the ear: the earpiece on the ear, the side along the cheek
        val i = Body.HEAD; val c1 = FloatArray(3); p.point(i, s * (g.earAt[0] + .012f), b.eye[1] + g.earAt[1], b.zc + g.earAt[2], c1); val l1 = floatArrayOf(g.earLong[0] * s, g.earLong[1], g.earLong[2]); val n1 = floatArrayOf(g.earOut[0] * s, g.earOut[1], g.earOut[2]); V.unit(l1); V.flat(n1, l1); V.unit(n1); val f1 = FloatArray(9); V.mul(t3, i * 9, lay(l1, n1), 0, f1, 0)
        val k = if (ear < 1) ear * .35f + ease(ear) * .65f else 1f; val a = FloatArray(3); V.turn(t3, sp * 9, s * .75f, -.15f, .85f, a); val arc = sin(PI.toFloat() * min(1f, k)); val to = FloatArray(3) { c0[it] * (1 - k) + c1[it] * k + a[it] * arc }
        val tf = FloatArray(9); val m = FloatArray(9); V.turned(f0, tf); V.mul(f1, tf, m); V.part(m, k, tf); V.mul(tf, f0, held)
        // the hand that holds it
        val arm = b.arm[d]; val along = FloatArray(3); val sg = if (d == 0) 1f else -1f; val side = FloatArray(3) { b.head[Body.finger(2, 1, d) * 3 + it] - b.head[Body.finger(5, 1, d) * 3 + it] }; V.flat(side, arm.fingers); V.flat(side, arm.palm); V.unit(side)
        for (r in 0..2) along[r] = kotlin.math.cos(g.ph[3]) * arm.fingers[r] + sin(g.ph[3]) * side[r]; val r1 = lay(along, arm.palm); val ry = FloatArray(9); val rx = FloatArray(9); V.yxz(0f, g.ph[4] * sg, 0f, ry); V.yxz(g.ph[5], 0f, 0f, rx); V.mul(r1, ry, tf); val ff = FloatArray(9); V.mul(tf, rx, ff)
        for (r in 0..2) heldAt[r] = arm.fingers[r] * g.ph[0] + side[r] * g.ph[1] + arm.palm[r] * g.ph[2]
        V.turned(ff, tf); val hand = FloatArray(9); V.mul(held, tf, hand); V.turn(hand, 0, heldAt[0], heldAt[1], heldAt[2], o); for (r in 0..2) to[r] -= o[r]
        val pole = FloatArray(3); V.turn(t3, sp * 9, s * (.75f - .33f * k), -1f, -.35f + .65f * k, pole); p.reach(d, to, pole, hand); p.grip(d, g, c[Ch.TAP].coerceIn(0f, 1f)); ff.copyInto(gripFrame)
    }
    private val gripFrame = FloatArray(9)
    private fun lay(l: FloatArray, n: FloatArray): FloatArray { val x = FloatArray(3); V.cross(l, n, x); return floatArrayOf(x[0], l[0], n[0], x[1], l[1], n[1], x[2], l[2], n[2]) }
    private fun phonePlace() { val w = Body.WRIST + grip!!.side; V.mul(pose.turn, w * 9, gripFrame, 0, phoneTurn, 0); V.turn(pose.turn, w * 9, heldAt[0], heldAt[1], heldAt[2], phoneAt); for (k in 0..2) phoneAt[k] += pose.at[w * 3 + k] }

    /** how far the soles are above the floor */
    fun soles(): Float { var y = 99f; for (s in 0..1) { val b = FOOT + s; y = min(y, pose.at[b * 3 + 1] - (body.head[b * 3 + 1] - body.floor)) }; return y }

    companion object { const val FOOT = 14; private val ALONG = floatArrayOf(-.1f, .55f, 1.05f, 1.6f); fun ease(a: Float): Float { val k = a.coerceIn(0f, 1f); return k * k * (3 - 2 * k) } }
}
