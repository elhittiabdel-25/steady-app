package app.steady.live

import android.opengl.GLES30 as G
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import org.json.JSONObject

/*
 * What every 3D scene needs to be drawn: people with bones, faces and clothes, light, shadows and ink lines. Shaders: assets/live/live.glsl.
 * Stage3D plays Hamza's call, FilmStage plays the episodes. The people are made by tools/live (people.py, castout.py) and lie in assets/live.
 * Sizes: 1 = 10 cm. Matrices are written row by row.
 */

internal class Prog(val id: Int) {
    private val at = HashMap<String, Int>()
    /** the last light whose numbers this program was given */
    var stamp = -1
    fun loc(n: String): Int = at[n] ?: G.glGetUniformLocation(id, n).also { at[n] = it }
    fun i(n: String, v: Int) = G.glUniform1i(loc(n), v)
    fun f(n: String, v: Float) = G.glUniform1f(loc(n), v)
    fun f2(n: String, a: Float, b: Float) = G.glUniform2f(loc(n), a, b)
    fun f3(n: String, v: FloatArray, o: Int = 0, count: Int = 1) = G.glUniform3fv(loc(n), count, v, o)
    fun f4(n: String, v: FloatArray, o: Int = 0, count: Int = 1) = G.glUniform4fv(loc(n), count, v, o)
    fun m4(n: String, v: FloatArray) = G.glUniformMatrix4fv(loc(n), 1, true, v, 0)
}

internal class Draw(val moving: Boolean, val first: Int, val n: Int, val mat: Int, val tex: Int, val wri: Int, val casts: Boolean, val inked: Boolean, val farOnly: Boolean, val uvs: FloatArray, val wuv: FloatArray?, val body: Prog, val hull: Prog, val depth: Prog, /** the lighter shape: from where, how many */ val far: IntArray?, /** how much closer to the eye it is drawn */ val pull: Float = 0f)

/** Everything a program needs to know about the light and the camera. */
internal class Light {
    val vp = FloatArray(16); val sm = FloatArray(16); val eye = FloatArray(3)
    val l = FloatArray(3); val lc = FloatArray(3); val sc = FloatArray(3); val rd = FloatArray(3); val rc = FloatArray(3); val ac = FloatArray(3)
    val pp = FloatArray(3); val pc = FloatArray(3); val pn = FloatArray(3); val m = FloatArray(12)
    var thr = 0f; var soft = .05f; var hatch = 0f; var texel = 0f; var lagX = 0f; var lagY = 0f; var px = 0f; var w = 0f; var h = 0f; var line = 1f
    val wrinkle = FloatArray(4); val ec = FloatArray(6); val er = FloatArray(18); var iris = FloatArray(3); var pupil = 1f; var lid0 = .5f; var lid1 = .5f
    /** colour of the whole picture, and how much colour is left */
    val grade = floatArrayOf(1f, 1f, 1f, 1f)
    var stamp = 0
}

internal class Model(p: Pack, skinned: Boolean, val draws: List<Draw>, val tex: IntArray) {
    val still = IntArray(1)
    /** three sets for the face, used in turn, so the graphics chip never waits for us */
    val moving = IntArray(3); val movingBuf = IntArray(3)
    val bones = if (skinned) p.head.getJSONArray("bones").ints() else IntArray(0)
    val eyeBone = if (skinned) p.head.getJSONArray("eyeb").ints() else IntArray(0)
    val eyeAt = if (skinned) p.head.getJSONArray("eyec").let { a -> FloatArray(6) { a.getJSONArray(it / 3).getDouble(it % 3).toFloat() } } else FloatArray(0)
    val iris = if (skinned) p.head.getJSONArray("iris").floats() else FloatArray(3)
    val boneBuf = IntArray(1); val buffers = ArrayList<Int>()
    // the face at rest, and what each expression moves
    var p0 = FloatArray(0); var n0 = FloatArray(0); var v = FloatArray(0); var nn = FloatArray(0); var out = IntArray(0); var outBuf: IntBuffer = IntBuffer.allocate(0)
    var start = IntArray(0); var count = IntArray(0); var mi = ShortArray(0); var mp = FloatArray(0); var mn = FloatArray(0)
    class Push(val at: ShortArray, val c: FloatArray, val r: Float, val back: Float)
    var push: List<Push> = emptyList()
    val lamp = p.head.optJSONArray("lamp")?.floats()
    /** which bone hangs on which */
    val up = p.head.optJSONArray("parents")?.ints() ?: IntArray(0)
    /** how high the chin is: what hangs below it may be drawn in front of the clothes (see pull) */
    val chin = p.head.optJSONObject("body")?.optJSONArray("chin")?.optDouble(0)?.toFloat() ?: 5.5f
    /** other colours than the painted ones, one for each draw */
    var tints: List<FloatArray>? = null
    /** where this person's bones are in each clip */
    val where = HashMap<Clip, IntArray>()
}

/** @param open gives a file of assets/live; @param unpack opens a picture */
open class Engine(internal val open: (String) -> InputStream, internal val unpack: (ByteArray) -> Dots) {
    var w = 0; internal set
    var h = 0; internal set
    /** the best look, or a lighter one for slower phones */
    var fine = true
    internal val progs = HashMap<String, Prog>()
    private var glsl: Map<String, String> = emptyMap()
    internal var noise = 0
    internal val shadow = IntArray(2); internal var shadowSize = 2048
    internal class Back(val w: Int, val h: Int, val multi: Int, val a: IntArray, val b: IntArray, val rb: IntArray)
    internal val none = IntArray(1)
    internal var stamp = 0; internal var frames = 0
    internal val proj = FloatArray(16); internal val view = FloatArray(16)
    internal val dust = FloatArray(26 * 4)
    internal val rnd = java.util.Random(3).let { q -> FloatArray(26 * 9) { q.nextFloat() } }
    private val boneOut: FloatBuffer = floats(BONES * 12)

    /** the first job of every start: words for the graphics chip, noise, the shadow map */
    internal fun wake() {
        progs.clear()
        glsl = String(open("live.glsl").use { it.readBytes() }, Charsets.UTF_8).split(Regex("(?m)^//@")).drop(1).associate { it.substringBefore('\n').trim() to it.substringAfter('\n') }
        val dots = ByteBuffer.allocateDirect(256 * 256 * 4); val q = java.util.Random(1); for (i in 0 until 256 * 256 * 4) dots.put(q.nextInt(256).toByte()); dots.flip()
        noise = picture(256, 256, intArrayOf(dots.capacity()), dots, false, G.GL_REPEAT)
        G.glGenVertexArrays(1, none, 0); shadowSize = if (fine) 2048 else 1536; depthMap(shadowSize).copyInto(shadow)
    }

    /** the small jobs that bring a person, a room or a thing to the graphics chip; [pack] is null until it has been read */
    internal fun bring(skinned: Boolean, isRoom: Boolean, pack: () -> Pack?, done: (Model) -> Unit): List<() -> Boolean> {
        var pic = 0; val tex = ArrayList<Int>(); var d = 0; val draws = ArrayList<Draw>()
        return listOf(
            { pack()?.let { p -> val a = p.head.getJSONArray("draws"); if (d < a.length()) draws += drawOf(a.getJSONObject(d++), skinned, isRoom); d >= a.length() } ?: false },
            { val p = pack()!!; val a = p.head.getJSONArray("tex"); if (pic < a.length()) a.getJSONObject(pic).let { t -> tex += picture(t.getInt("w"), t.getInt("h"), t.getJSONArray("n").ints(), p["tex$pic"], t.getString("fmt") == "etc", G.GL_CLAMP_TO_EDGE); p.drop("tex$pic"); pic++ }; pic >= a.length() },
            { done(model(pack()!!, skinned, draws, tex.toIntArray())); true },
        )
    }
    internal fun drop(m: Model) {
        G.glDeleteTextures(m.tex.size, m.tex, 0); G.glDeleteBuffers(m.buffers.size, m.buffers.toIntArray(), 0); G.glDeleteVertexArrays(1, m.still, 0); if (m.moving[0] != 0) G.glDeleteVertexArrays(3, m.moving, 0); if (m.boneBuf[0] != 0) G.glDeleteBuffers(1, m.boneBuf, 0)
    }

    /** bones of this moment go to the graphics chip */
    internal fun bones(m: Model, b: FloatArray, n: Int) {
        boneOut.clear(); boneOut.put(b, 0, n * 12); boneOut.flip()
        G.glBindBuffer(G.GL_UNIFORM_BUFFER, m.boneBuf[0]); G.glBufferData(G.GL_UNIFORM_BUFFER, BONES * 48, null, G.GL_DYNAMIC_DRAW); G.glBufferSubData(G.GL_UNIFORM_BUFFER, 0, n * 48, boneOut)
    }
    internal fun wear(m: Model) = G.glBindBufferBase(G.GL_UNIFORM_BUFFER, 0, m.boneBuf[0])

    /** The room is drawn small and then put out of focus: far for close-ups, a little for wider shots. */
    internal fun back(a: Int, b: Int): Back {
        val fb = IntArray(1); G.glGenFramebuffers(1, fb, 0); G.glBindFramebuffer(G.GL_FRAMEBUFFER, fb[0])
        val rb = IntArray(2); G.glGenRenderbuffers(2, rb, 0)
        val most = IntArray(1); G.glGetIntegerv(G.GL_MAX_SAMPLES, most, 0); val s = min(4, most[0])
        G.glBindRenderbuffer(G.GL_RENDERBUFFER, rb[0]); G.glRenderbufferStorageMultisample(G.GL_RENDERBUFFER, s, G.GL_RGBA8, a, b); G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_RENDERBUFFER, rb[0])
        G.glBindRenderbuffer(G.GL_RENDERBUFFER, rb[1]); G.glRenderbufferStorageMultisample(G.GL_RENDERBUFFER, s, G.GL_DEPTH_COMPONENT24, a, b); G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER, G.GL_DEPTH_ATTACHMENT, G.GL_RENDERBUFFER, rb[1])
        return Back(a, b, fb[0], target(a, b), target(a, b), rb)
    }

    internal fun target(a: Int, b: Int): IntArray {
        val t = picture(a, b, intArrayOf(0), null, false, G.GL_CLAMP_TO_EDGE); val f = IntArray(1)
        G.glGenFramebuffers(1, f, 0); G.glBindFramebuffer(G.GL_FRAMEBUFFER, f[0]); G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_COLOR_ATTACHMENT0, G.GL_TEXTURE_2D, t, 0)
        return intArrayOf(f[0], t)
    }

    internal fun depthMap(n: Int): IntArray {
        val t = IntArray(1); G.glGenTextures(1, t, 0); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, t[0])
        G.glTexImage2D(G.GL_TEXTURE_2D, 0, G.GL_DEPTH_COMPONENT24, n, n, 0, G.GL_DEPTH_COMPONENT, G.GL_UNSIGNED_INT, null)
        for ((k, v) in listOf(G.GL_TEXTURE_MIN_FILTER to G.GL_LINEAR, G.GL_TEXTURE_MAG_FILTER to G.GL_LINEAR, G.GL_TEXTURE_WRAP_S to G.GL_CLAMP_TO_EDGE, G.GL_TEXTURE_WRAP_T to G.GL_CLAMP_TO_EDGE, G.GL_TEXTURE_COMPARE_MODE to G.GL_COMPARE_REF_TO_TEXTURE, G.GL_TEXTURE_COMPARE_FUNC to G.GL_LEQUAL)) G.glTexParameteri(G.GL_TEXTURE_2D, k, v)
        val f = IntArray(1); G.glGenFramebuffers(1, f, 0); G.glBindFramebuffer(G.GL_FRAMEBUFFER, f[0]); G.glFramebufferTexture2D(G.GL_FRAMEBUFFER, G.GL_DEPTH_ATTACHMENT, G.GL_TEXTURE_2D, t[0], 0)
        G.glDrawBuffers(1, intArrayOf(G.GL_NONE), 0); G.glReadBuffer(G.GL_NONE)
        return intArrayOf(f[0], t[0])
    }

    private val sharp by lazy { (G.glGetString(G.GL_EXTENSIONS) ?: "").contains("texture_filter_anisotropic") }

    /** @param sizes bytes of each size of the picture, from large to small; @param packed compressed (ETC2) */
    internal fun picture(w: Int, h: Int, sizes: IntArray, data: ByteBuffer?, packed: Boolean, tall: Int): Int {
        val t = IntArray(1); G.glGenTextures(1, t, 0); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, t[0]); var at = 0
        for ((i, n) in sizes.withIndex()) {
            val a = max(1, w shr i); val b = max(1, h shr i)
            data?.let { it.position(at); it.limit(at + n) }
            if (packed) G.glCompressedTexImage2D(G.GL_TEXTURE_2D, i, G.GL_COMPRESSED_RGB8_ETC2, a, b, 0, n, data) else G.glTexImage2D(G.GL_TEXTURE_2D, i, G.GL_RGBA8, a, b, 0, G.GL_RGBA, G.GL_UNSIGNED_BYTE, data)
            data?.let { it.limit(it.capacity()) }; at += n
        }
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, if (sizes.size > 1) G.GL_LINEAR_MIPMAP_LINEAR else G.GL_LINEAR); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAG_FILTER, G.GL_LINEAR)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, if (data == null) G.GL_CLAMP_TO_EDGE else G.GL_REPEAT); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_T, tall); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAX_LEVEL, sizes.size - 1)
        if (sizes.size > 1 && sharp) G.glTexParameterf(G.GL_TEXTURE_2D, 0x84FE, if (fine) 4f else 2f)
        return t[0]
    }

    internal fun prog(v: String, f: String, vararg set: Pair<String, Int>): Prog {
        val on = set.toMap(); val names = listOf("MAT" to 1, "TEX" to 0, "WRI" to 0, "BONES" to 0, "ROOM" to 0, "FAR" to 0, "MOUTH" to 0).joinToString("") { (k, d) -> "#define $k ${on[k] ?: d}\n" } + "#define FINE ${if (fine && on["ROOM"] != 1) 1 else 0}\n" // the room is out of focus anyway
        return progs.getOrPut(v + f + names) {
            val id = G.glCreateProgram()
            for ((kind, name) in listOf(G.GL_VERTEX_SHADER to v, G.GL_FRAGMENT_SHADER to f)) {
                val s = G.glCreateShader(kind); G.glShaderSource(s, "#version 300 es\n" + names + glsl.getValue(name)); G.glCompileShader(s)
                val ok = IntArray(1); G.glGetShaderiv(s, G.GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "$name $names " + G.glGetShaderInfoLog(s) }
                G.glAttachShader(id, s)
            }
            G.glLinkProgram(id); val ok = IntArray(1); G.glGetProgramiv(id, G.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "$v $f " + G.glGetProgramInfoLog(id) }
            val b = G.glGetUniformBlockIndex(id, "Bones"); if (b != G.GL_INVALID_INDEX) G.glUniformBlockBinding(id, b, 0)
            Prog(id)
        }
    }

    internal fun buffer(kind: Int, data: ByteBuffer, use: Int = G.GL_STATIC_DRAW): Int { val b = IntArray(1); G.glGenBuffers(1, b, 0); G.glBindBuffer(kind, b[0]); G.glBufferData(kind, data.remaining(), data, use); made += b[0]; return b[0] }
    /** buffers of the model that is being made */
    private var made = ArrayList<Int>()

    internal fun drawOf(d: JSONObject, skinned: Boolean, isRoom: Boolean): Draw {
        val mat = d.getInt("mat"); val t = d.getInt("tex"); val wr = d.getInt("wri"); val hairy = if (mat == 2) 2 else 1; val sk = if (skinned) 1 else 0
        return Draw(d.getString("g") == "M", d.getInt("first"), d.getInt("n"), mat, t, wr, d.getBoolean("cast"), d.getBoolean("ow"), d.optBoolean("med"), d.getJSONArray("uvs").floats(), d.optJSONArray("wuv")?.floats(),
            prog("body.vert", "body.frag", "MAT" to mat, "TEX" to (if (t >= 0 && mat != 5) 1 else 0), "WRI" to (if (wr >= 0) 1 else 0), "BONES" to sk, "ROOM" to (if (isRoom) 1 else 0), "MOUTH" to (if (skinned && mat == 1 && !d.getBoolean("cast") && !d.getBoolean("ow")) 1 else 0)),
            prog("hull.vert", "hull.frag", "MAT" to hairy, "BONES" to sk), prog("depth.vert", "depth.frag", "MAT" to hairy, "BONES" to sk), d.optJSONArray("far")?.ints(), d.optDouble("pull", 0.0).toFloat())
    }

    internal fun model(p: Pack, skinned: Boolean, draws: List<Draw>, tex: IntArray): Model {
        val m = Model(p, skinned, draws, tex); made = m.buffers
        shape(p, "S", skinned, m.still, null)
        if (skinned) {
            shape(p, "M", true, m.moving, m.movingBuf); face(m, p)
            G.glGenBuffers(1, m.boneBuf, 0); G.glBindBuffer(G.GL_UNIFORM_BUFFER, m.boneBuf[0]); G.glBufferData(G.GL_UNIFORM_BUFFER, BONES * 48, null, G.GL_DYNAMIC_DRAW)
        }
        return m
    }

    /** position and normal (16 bytes a point), then picture place, colour, shade, bones and weights (20 bytes) */
    internal fun shape(p: Pack, g: String, skinned: Boolean, sets: IntArray, moving: IntArray?) {
        val rest = buffer(G.GL_ARRAY_BUFFER, p[g + "a"]); val more = buffer(G.GL_ARRAY_BUFFER, p[g + "b"]); G.glBindVertexArray(0); val ix = buffer(G.GL_ELEMENT_ARRAY_BUFFER, p[g + "i"])
        G.glGenVertexArrays(sets.size, sets, 0)
        for (i in sets.indices) {
            G.glBindVertexArray(sets[i])
            val now = if (moving != null) buffer(G.GL_ARRAY_BUFFER, p[g + "a"], G.GL_DYNAMIC_DRAW).also { moving[i] = it } else rest
            G.glBindBuffer(G.GL_ARRAY_BUFFER, now); G.glVertexAttribPointer(0, 3, G.GL_FLOAT, false, 16, 0); G.glVertexAttribPointer(1, 4, G.GL_INT_2_10_10_10_REV, true, 16, 12)
            G.glBindBuffer(G.GL_ARRAY_BUFFER, rest); G.glVertexAttribPointer(7, 3, G.GL_FLOAT, false, 16, 0)
            G.glBindBuffer(G.GL_ARRAY_BUFFER, more); G.glVertexAttribPointer(2, 2, G.GL_UNSIGNED_SHORT, true, 20, 0); G.glVertexAttribPointer(3, 4, G.GL_UNSIGNED_BYTE, true, 20, 4); G.glVertexAttribPointer(4, 4, G.GL_UNSIGNED_BYTE, true, 20, 8)
            if (skinned) { G.glVertexAttribIPointer(5, 4, G.GL_UNSIGNED_BYTE, 20, 12); G.glVertexAttribPointer(6, 4, G.GL_UNSIGNED_BYTE, true, 20, 16); G.glEnableVertexAttribArray(6) } else G.glVertexAttribPointer(5, 4, G.GL_BYTE, true, 20, 12)
            for (k in intArrayOf(0, 1, 2, 3, 4, 5, 7)) G.glEnableVertexAttribArray(k)
            G.glBindBuffer(G.GL_ELEMENT_ARRAY_BUFFER, ix)
        }
        G.glBindVertexArray(0)
    }

    internal fun face(m: Model, p: Pack) {
        val a = p["Ma"]; val n = a.capacity() / 16; m.p0 = FloatArray(n * 3); m.n0 = FloatArray(n * 3); m.v = FloatArray(n * 3); m.nn = FloatArray(n * 3); m.out = IntArray(n * 4)
        m.outBuf = ByteBuffer.allocateDirect(n * 16).order(ByteOrder.nativeOrder()).asIntBuffer()
        for (i in 0 until n) { for (k in 0..2) m.p0[i * 3 + k] = a.getFloat(i * 16 + k * 4); val q = a.getInt(i * 16 + 12); for (k in 0..2) m.n0[i * 3 + k] = ((q shl (22 - 10 * k)) shr 22) / 511f }
        val s = p.head.getJSONArray("morphs"); m.start = IntArray(s.length()) { s.getJSONArray(it).getInt(0) }; m.count = IntArray(s.length()) { s.getJSONArray(it).getInt(1) }
        m.mi = ShortArray(p["mi"].capacity() / 2).also { p["mi"].asShortBuffer().get(it) }
        fun numbers(k: String, by: Float) = p[k].asShortBuffer().let { b -> FloatArray(b.capacity()) { i -> b.get(i) / by } }
        m.mp = numbers("mp", 16384f); m.mn = numbers("mn", 8192f)
        m.push = p.head.getJSONArray("push").let { l -> (0 until l.length()).map { i -> l.getJSONObject(i).let { o -> Model.Push(ShortArray(p["push$i"].capacity() / 2).also { p["push$i"].asShortBuffer().get(it) }, o.getJSONArray("c").floats(), o.getDouble("r").toFloat(), o.getDouble("zb").toFloat()) } } }
    }

    // ------------------------------------------------------------ one frame

    /** The expression of this moment: every moving part of the face, added up. */
    internal fun express(m: Model, set: Int, face: FloatArray, at: Int = 0) {
        val v = m.v; val nn = m.nn; System.arraycopy(m.p0, 0, v, 0, v.size); System.arraycopy(m.n0, 0, nn, 0, nn.size)
        val mi = m.mi; val mp = m.mp; val mn = m.mn
        for (k in m.start.indices) {
            val x = face[at + k]; if (abs(x) < 1e-4f) continue
            for (q in m.start[k] until m.start[k] + m.count[k]) {
                val j = (mi[q].toInt() and 0xffff) * 3; val s = q * 3
                v[j] += mp[s] * x; v[j + 1] += mp[s + 1] * x; v[j + 2] += mp[s + 2] * x; nn[j] += mn[s] * x; nn[j + 1] += mn[s + 1] * x; nn[j + 2] += mn[s + 2] * x
            }
        }
        // the lids slide over the eyeballs, never through them
        for (p in m.push) for (q in p.at) {
            val j = (q.toInt() and 0xffff) * 3; val x = v[j] - p.c[0]; val y = v[j + 1] - p.c[1]; val z = v[j + 2] - p.c[2]; val d = x * x + y * y + z * z
            if (d < p.r * p.r && z > -p.back) { val s = p.r / sqrt(d); v[j] = p.c[0] + x * s; v[j + 1] = p.c[1] + y * s; v[j + 2] = p.c[2] + z * s }
        }
        val o = m.out; var a = 0; var i = 0
        while (i < v.size) {
            val x = nn[i]; val y = nn[i + 1]; val z = nn[i + 2]; val s = 511f / sqrt(x * x + y * y + z * z)
            o[a] = java.lang.Float.floatToRawIntBits(v[i]); o[a + 1] = java.lang.Float.floatToRawIntBits(v[i + 1]); o[a + 2] = java.lang.Float.floatToRawIntBits(v[i + 2])
            o[a + 3] = ((x * s).toInt() and 1023) or (((y * s).toInt() and 1023) shl 10) or (((z * s).toInt() and 1023) shl 20); a += 4; i += 3
        }
        m.outBuf.clear(); m.outBuf.put(o); m.outBuf.flip()
        G.glBindBuffer(G.GL_ARRAY_BUFFER, m.movingBuf[set]); G.glBufferSubData(G.GL_ARRAY_BUFFER, 0, o.size * 4, m.outBuf)
    }

    internal fun give(p: Prog, l: Light) {
        p.stamp = l.stamp
        p.m4("VP", l.vp); p.m4("SM", l.sm); p.f3("eye", l.eye); p.f3("L", l.l); p.f3("Lc", l.lc); p.f3("Sc", l.sc); p.f3("Rd", l.rd); p.f3("Rc", l.rc); p.f3("Ac", l.ac); p.f3("Pp", l.pp); p.f3("Pc", l.pc); p.f3("Pn", l.pn)
        p.f("thr", l.thr); p.f("soft", l.soft); p.f("hatchK", l.hatch); p.f("texel", l.texel); p.f2("lag", l.lagX, l.lagY); p.f("px", l.px); p.f2("vp", l.w, l.h); p.f("hk", l.line); p.f4("M", l.m, 0, 3)
        p.f4("W", l.wrinkle); p.f3("ec", l.ec, 0, 2); G.glUniformMatrix3fv(p.loc("er"), 2, true, l.er, 0); p.f3("iris", l.iris); p.f("pup", l.pupil); p.f2("lids", l.lid0, l.lid1)
        p.f4("grade", l.grade); p.i("sm", 0); p.i("tex", 1); p.i("wri", 2); p.i("noi", 3)
    }

    internal fun draw(m: Model, pass: Int, l: Light, near: Boolean, set: Int, lit: Boolean = true) {
        var now = -1; var last = -1
        for ((n, d) in m.draws.withIndex()) {
            if (d.farOnly && near || pass == HULL && !d.inked || pass == DEPTH && !d.casts || !lit && d.mat == 4) continue
            val p = when (pass) { BODY -> d.body; HULL -> d.hull; else -> d.depth }
            if (p.id != last) { G.glUseProgram(p.id); last = p.id }
            if (p.stamp != l.stamp) give(p, l)
            if (pass != DEPTH) p.f2("pull", d.pull, m.chin)
            if (pass == BODY) {
                p.f4("uvs", d.uvs); if (d.mat < 3) p.f4("tint", m.tints?.get(n) ?: PLAIN)
                if (d.tex >= 0) { G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, m.tex[d.tex]) }
                if (d.wri >= 0) { G.glActiveTexture(G.GL_TEXTURE2); G.glBindTexture(G.GL_TEXTURE_2D, m.tex[d.wri]); d.wuv?.let { p.f4("wuv", it) } }
            }
            val va = if (d.moving) m.moving[set] else m.still[0]
            if (va != now) { G.glBindVertexArray(va); now = va }
            val f = if (near) null else d.far
            G.glDrawElements(G.GL_TRIANGLES, f?.get(1) ?: d.n, G.GL_UNSIGNED_INT, (f?.get(0) ?: d.first) * 4)
        }
    }

    internal fun copy(a: Light, b: Light) {
        a.vp.copyInto(b.vp); a.sm.copyInto(b.sm); a.eye.copyInto(b.eye); a.l.copyInto(b.l); a.lc.copyInto(b.lc); a.sc.copyInto(b.sc); a.rd.copyInto(b.rd); a.rc.copyInto(b.rc); a.ac.copyInto(b.ac); a.pp.copyInto(b.pp); a.pc.copyInto(b.pc); a.pn.copyInto(b.pn)
        b.thr = a.thr; b.soft = a.soft; b.hatch = a.hatch; b.texel = a.texel; b.px = a.px; b.w = a.w; b.h = a.h; b.line = a.line
    }


    internal companion object {
        const val BODY = 0; const val HULL = 1; const val DEPTH = 2; const val BONES = 80
        /** thickness of the ink on a screen 1080 dots wide, compared to the film version */
        const val LINE = 1.6f
        val PLAIN = floatArrayOf(1f, 1f, 1f, 0f)
        val OFF = intArrayOf(G.GL_COLOR_ATTACHMENT0, G.GL_DEPTH_ATTACHMENT)
        val WARM = floatArrayOf(.95f, .70f, .42f); val BLUE = floatArrayOf(.45f, .62f, 1f)

        fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        fun set(o: FloatArray, a: Float, b: Float, c: Float) { o[0] = a; o[1] = b; o[2] = c }
        fun unit(o: FloatArray) { val l = sqrt(o[0] * o[0] + o[1] * o[1] + o[2] * o[2]); o[0] /= l; o[1] /= l; o[2] /= l }

        fun perspective(o: FloatArray, fov: Float, asp: Float) { val t = 1 / tan(fov / 2); val n = 1f; val f = 300f; o.fill(0f); o[0] = t / asp; o[5] = t; o[10] = -(f + n) / (f - n); o[11] = -2 * f * n / (f - n); o[14] = -1f }

        fun look(o: FloatArray, ex: Float, ey: Float, ez: Float, cx: Float, cy: Float, cz: Float, roll: Float) {
            var zx = ex - cx; var zy = ey - cy; var zz = ez - cz; val l = sqrt(zx * zx + zy * zy + zz * zz); zx /= l; zy /= l; zz /= l
            var xx = zz; var xy = 0f; var xz = -zx; val k = sqrt(xx * xx + xz * xz); xx /= k; xz /= k
            var yx = zy * xz - zz * xy; var yy = zz * xx - zx * xz; var yz = zx * xy - zy * xx
            if (roll != 0f) { val a = cos(roll); val b = sin(roll); val p = xx; val q = xy; val s = xz; xx = p * a + yx * b; xy = q * a + yy * b; xz = s * a + yz * b; yx = yx * a - p * b; yy = yy * a - q * b; yz = yz * a - s * b }
            o[0] = xx; o[1] = xy; o[2] = xz; o[3] = -(xx * ex + xy * ey + xz * ez); o[4] = yx; o[5] = yy; o[6] = yz; o[7] = -(yx * ex + yy * ey + yz * ez); o[8] = zx; o[9] = zy; o[10] = zz; o[11] = -(zx * ex + zy * ey + zz * ez); o[12] = 0f; o[13] = 0f; o[14] = 0f; o[15] = 1f
        }

        private val eye = FloatArray(16); private val box = FloatArray(16)
        /** the light's own view, for the shadows: a box of half width [half] round a point */
        fun sun(o: FloatArray, l: FloatArray, x: Float, y: Float, z: Float, half: Float) {
            look(eye, x + l[0] * 30, y + l[1] * 30, z + l[2] * 30, x, y, z, 0f); box.fill(0f); box[0] = 1 / half; box[5] = 1 / half; box[10] = -2f / 59; box[11] = -61f / 59; box[15] = 1f; times(box, eye, o)
        }

        fun times(a: FloatArray, b: FloatArray, o: FloatArray) { for (i in 0..3) for (j in 0..3) o[i * 4 + j] = a[i * 4] * b[j] + a[i * 4 + 1] * b[4 + j] + a[i * 4 + 2] * b[8 + j] + a[i * 4 + 3] * b[12 + j] }

        /** where a point lands on the screen (-1..1), and how far away it is */
        fun put(m: FloatArray, x: Float, y: Float, z: Float, o: FloatArray, at: Int) { val q = m[12] * x + m[13] * y + m[14] * z + m[15]; o[at] = (m[0] * x + m[1] * y + m[2] * z + m[3]) / q; o[at + 1] = (m[4] * x + m[5] * y + m[6] * z + m[7]) / q; o[at + 2] = q }
    }
}
