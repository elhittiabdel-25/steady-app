package app.steady.live

import android.opengl.GLES30 as G
import java.io.InputStream
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/*
 * Plays Hamza's call in real 3D, live: two people, their rooms, the phone. Acting and camera were made beforehand by tools/live (clips.py).
 */

/** @param open gives a file of assets/live; @param unpack opens a picture */
class Stage3D(open: (String) -> InputStream, unpack: (ByteArray) -> Dots) : Engine(open, unpack) {
    val clips: MutableMap<String, Clip> = java.util.concurrent.ConcurrentHashMap()
    private val models = HashMap<String, Model>()
    private val roomShadow = HashMap<String, IntArray>(); private val roomDone = HashSet<String>()
    private val back = arrayOfNulls<Back>(2)
    private val person = Light(); private val hand = Light(); private val room = Light()
    private val r = FloatArray(Clip.REC); private val bones = FloatArray(BONES * 12); private val glow = FloatArray(8); private val spark = FloatArray(26 * 4)

    // ------------------------------------------------------------ getting ready

    private val packs = java.util.concurrent.ConcurrentHashMap<String, Pack>()
    private var jobs = ArrayDeque<() -> Boolean>(); private var all = 1
    /** how much is ready, 0..1 */
    @Volatile var ready = 0f; private set

    /** Reads and unpacks the files. Slow: call it on a thread of its own; the drawing thread picks them up as they arrive. */
    fun read(names: List<String>) {
        var wrong: Throwable? = null
        val helpers = listOf(listOf("phone", "you"), listOf("home", "night", "hamza")).map { l -> Thread({ try { for (k in l) packs[k] = Pack(open(if (k == "you" || k == "hamza") "cast/$k.bin" else "$k.bin"), unpack) } catch (e: Throwable) { wrong = e } }, "LivePack").also { it.start() } }
        helpers.forEach { it.join() }; wrong?.let { throw it }
        val people = listOf("you", "hamza").associateWith { Skeleton(packs.getValue(it)) }
        for (k in names) clips[k] = Clip(Pack(open("$k.clip"), unpack), people)
    }

    /** From the beginning, also after the phone has thrown our pictures away. */
    fun begin(names: List<String>) {
        models.clear(); roomShadow.clear(); roomDone.clear(); back.fill(null); ready = 0f
        val l = ArrayDeque<() -> Boolean>()
        l += { wake(); true }
        for (k in listOf("night", "home")) l += { roomShadow[k] = depthMap(2048); true }
        // the programs one by one: building them is slow on some phones
        l += { prog("full.vert", "copy.frag"); prog("full.vert", "blur.frag", "FAR" to 1); prog("full.vert", "blur.frag"); true }
        l += { prog("dot.vert", "dot.frag"); prog("full.vert", "finish.frag"); true }
        for (k in listOf("phone", "you", "hamza", "night", "home")) l += bring(k == "you" || k == "hamza", k == "night" || k == "home", { packs[k] }) { models[k] = it }
        l += { clips.size == names.size }
        l += { for (m in models.values) if (m.bones.isNotEmpty()) for (c in clips.values) m.where[c] = IntArray(m.bones.size) { b -> var q = m.bones[b]; while (q !in c.bones && m.up[q] >= 0) q = m.up[q]; max(0, c.bones.indexOf(q)) }; true }
        jobs = l; all = l.size
    }

    /** Does the next small job; true when the scene is ready to play. Call on the drawing thread. */
    fun step(): Boolean {
        jobs.firstOrNull()?.let { if (it()) jobs.removeFirst() }
        ready = 1f - jobs.size / all.toFloat()
        return jobs.isEmpty()
    }

    /** The files were only needed for loading. */
    fun forget() = packs.clear()

    fun resize(w: Int, h: Int) {
        this.w = w; this.h = h
        for (i in 0..1) { back[i]?.let { b -> G.glDeleteFramebuffers(3, intArrayOf(b.multi, b.a[0], b.b[0]), 0); G.glDeleteTextures(2, intArrayOf(b.a[1], b.b[1]), 0); G.glDeleteRenderbuffers(2, b.rb, 0) }; back[i] = back(max(w / (if (i == 0) 4 else 2), 8), max(h / (if (i == 0) 4 else 2), 8)) }
    }


    /**
     * Draws the moment [t] of a take onto [screen] (0 = the display).
     * lookX, lookY: how far the viewer has turned the camera; low: how dark the bottom gets, for words; fade: 0 is black.
     */
    fun frame(c: Clip, t: Float, lookX: Float = 0f, lookY: Float = 0f, low: Float = .5f, fade: Float = 1f, screen: Int = 0) {
        val f = Clip.REC; val nb = c.bones.size
        val x = (t * 30f).coerceIn(0f, c.n - 1f); val a = x.toInt(); var i = 0; while (i + 1 < c.shots.size && a >= c.shots[i + 1].n) i++
        val sh = c.shots[i]; val b = min(a + 1, if (i + 1 < c.shots.size) c.shots[i + 1].n - 1 else c.n - 1); val u = if (b > a) x - a else 0f; val v = 1 - u
        for (k in 0 until f) r[k] = c.rec[a * f + k] * v + c.rec[b * f + k] * u
        val man = models.getValue(sh.who); val place = models.getValue(sh.place); val phone = models.getValue("phone"); val set = frames++ % 3; val asp = w / h.toFloat()

        // ---- the camera: the same picture on every screen shape, taller screens see more above and below
        val fov = Math.toRadians(sh.fov.toDouble()).toFloat(); var th = tan(fov / 2) * .5625f; var tv = th / asp; if (asp > .62f) { tv = tan(fov / 2); th = tv * asp }
        val az = r[3] + lookX; val el = r[4] + lookY; val dist = r[5]
        val cx = r[0] + cos(az) * (.5f - sh.ex) * 2 * dist * th; val cy = r[1] + (sh.ey - .5f) * 2 * dist * tv; val cz = r[2] - sin(az) * (.5f - sh.ex) * 2 * dist * th
        val ex = cx + dist * sin(az) * cos(el); val ey = cy + dist * sin(el); val ez = cz + dist * cos(az) * cos(el); val lens = 2 * atan(tv)
        perspective(proj, lens, asp); look(view, ex, ey, ez, cx, cy, cz, r[6]); times(proj, view, person.vp); person.eye[0] = ex; person.eye[1] = ey; person.eye[2] = ez
        val g = r[7]

        // ---- bones, eyes and face
        val ix = man.where.getValue(c)
        for (j in ix.indices) { val s = ix[j]; for (row in 0..2) { for (k in 0..2) bones[j * 12 + row * 4 + k] = (c.rot[(a * nb + s) * 9 + row * 3 + k] * v + c.rot[(b * nb + s) * 9 + row * 3 + k] * u) / 32767f; bones[j * 12 + row * 4 + 3] = c.pos[(a * nb + s) * 3 + row] * v + c.pos[(b * nb + s) * 3 + row] * u } }
        bones(man, bones, ix.size); wear(man)
        express(man, set, r, 16)
        val p = person
        for (e in 0..1) { val o = man.eyeBone[e] * 12; for (row in 0..2) { var q = bones[o + row * 4 + 3]; for (k in 0..2) { val z = bones[o + row * 4 + k]; p.er[e * 9 + row * 3 + k] = z; q += z * man.eyeAt[e * 3 + k] }; p.ec[e * 3 + row] = q } }

        // ---- light
        p.stamp = ++stamp; take(62, p.l); unit(p.l); take(65, p.lc); take(68, p.sc); take(71, p.rd); take(74, p.rc); take(77, p.ac); take(80, p.pp); take(83, p.pc); take(86, p.pn)
        sun(p.sm, p.l, r[89], r[90], r[91], r[92]); p.thr = .06f; p.soft = .055f; p.hatch = .26f; p.texel = 1f / shadowSize; p.lagX = r[8] * .55f; p.lagY = abs(r[8]) * .12f; p.px = h / (2 * tan(lens / 2)); p.w = w.toFloat(); p.h = h.toFloat(); p.line = LINE * w / 1080f
        for (k in 0..3) p.wrinkle[k] = r[12 + k]; p.iris = man.iris; p.pupil = r[9]; p.lid0 = r[10]; p.lid1 = r[11]
        val q = hand; q.stamp = ++stamp; copy(p, q); for (row in 0..2) { for (k in 0..2) q.m[row * 4 + k] = r[50 + row * 3 + k]; q.m[row * 4 + 3] = r[59 + row] }

        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDisable(G.GL_BLEND); G.glDisable(G.GL_CULL_FACE); G.glActiveTexture(G.GL_TEXTURE3); G.glBindTexture(G.GL_TEXTURE_2D, noise)
        // the shadow map must not be read while it is drawn
        G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, 0)
        G.glEnable(G.GL_POLYGON_OFFSET_FILL); G.glPolygonOffset(1.5f, 2f)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadow[0]); G.glViewport(0, 0, shadowSize, shadowSize); G.glClear(G.GL_DEPTH_BUFFER_BIT)
        draw(man, DEPTH, p, sh.close, set); draw(phone, DEPTH, q, sh.close, 0)

        // ---- the room, small, then out of focus
        val o = room; o.stamp = ++stamp; val night = sh.place == "night"; val s = roomShadow.getValue(sh.place)
        if (night) { set(o.l, -.35f, .62f, .70f); set(o.lc, .27f, .33f, .52f); set(o.sc, .115f, .13f, .24f); set(o.pc, 0f, 0f, 0f); set(o.ac, .35f, .35f, .5f) }
        else { set(o.l, -.45f, .60f, .66f); set(o.lc, .74f, .62f, .50f); set(o.sc, .34f, .225f, .20f); set(o.pc, .95f, .57f, .247f); set(o.ac, .40f, .30f, .30f); place.lamp?.copyInto(o.pp) }
        unit(o.l); set(o.rd, 0f, 0f, 1f); sun(o.sm, o.l, 0f, 4f, -7f, 20f); o.thr = 0f; o.soft = .05f; o.hatch = 0f; o.texel = 1f / 2048; o.m.fill(0f); o.m[0] = 1f; o.m[5] = 1f; o.m[10] = 1f
        val bk = back[if (sh.close) 0 else 1]!!
        look(view, ex + sh.dx, ey, ez, cx + sh.dx, cy, cz, r[6]); times(proj, view, o.vp); o.eye[0] = ex + sh.dx; o.eye[1] = ey; o.eye[2] = ez; o.px = bk.h / (2 * tan(lens / 2)); o.w = bk.w.toFloat(); o.h = bk.h.toFloat(); o.line = LINE * bk.w / 1080f
        if (roomDone.add(sh.place)) { G.glBindFramebuffer(G.GL_FRAMEBUFFER, s[0]); G.glViewport(0, 0, 2048, 2048); G.glClear(G.GL_DEPTH_BUFFER_BIT); draw(place, DEPTH, o, false, 0) }
        G.glDisable(G.GL_POLYGON_OFFSET_FILL)
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, bk.multi); G.glViewport(0, 0, bk.w, bk.h); G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, s[1]); draw(place, BODY, o, false, 0); G.glEnable(G.GL_CULL_FACE); G.glCullFace(G.GL_FRONT); draw(place, HULL, o, false, 0); G.glDisable(G.GL_CULL_FACE)
        G.glBindFramebuffer(G.GL_READ_FRAMEBUFFER, bk.multi); G.glBindFramebuffer(G.GL_DRAW_FRAMEBUFFER, bk.a[0]); G.glBlitFramebuffer(0, 0, bk.w, bk.h, 0, 0, bk.w, bk.h, G.GL_COLOR_BUFFER_BIT, G.GL_NEAREST)
        G.glInvalidateFramebuffer(G.GL_READ_FRAMEBUFFER, 2, OFF, 0)
        G.glDisable(G.GL_DEPTH_TEST); G.glBindVertexArray(none[0]); G.glBindFramebuffer(G.GL_FRAMEBUFFER, bk.b[0]); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, bk.a[1])
        val blur = prog("full.vert", "blur.frag", "FAR" to (if (sh.close) 1 else 0)); G.glUseProgram(blur.id); val rad = (if (sh.close) 20f else 5f) / 1080f
        blur.i("tex", 1); blur.f("z", 0f); blur.f2("r", rad, rad * asp); blur.f("asp", asp)
        if (night) { halo(0, o.vp, -6f, 8f, -12f, 7f, .30f, tv, asp); halo(4, o.vp, -6f, 8f, -12f, 1f, 0f, tv, asp) } else place.lamp?.let { halo(0, o.vp, it[0], it[1], it[2], 5f, .55f, tv, asp); halo(4, o.vp, it[0], it[1], it[2], 1.8f, .35f, tv, asp) }
        blur.f4("g1", glow, 0); blur.f4("g2", glow, 4); blur.f3("c1", if (night) MOON else LAMP); blur.f3("c2", if (night) BLACK else FLAME); G.glDrawArrays(G.GL_TRIANGLES, 0, 3)

        // ---- the picture: room, dust in the light, the person and the phone, ink
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, screen); G.glViewport(0, 0, w, h); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        val cp = prog("full.vert", "copy.frag"); G.glUseProgram(cp.id); cp.i("tex", 1); cp.f("z", 0f); G.glBindTexture(G.GL_TEXTURE_2D, bk.b[1]); G.glDrawArrays(G.GL_TRIANGLES, 0, 3)
        for (k in 0 until 26) {
            val d = k * 9; val px = rnd[d] * 10 - 5 + .5f * sin(t * (.2f + .3f * rnd[d + 3]) + k) + cx; val py = 2 + rnd[d + 1] * 11 + .35f * sin(t * (.2f + .25f * rnd[d + 4]) + 2 * k) + .12f * t % 1f; val pz = rnd[d + 2] * 13 - 7
            put(p.vp, px, py, pz, dust, k * 4); val far = dust[k * 4 + 2]; dust[k * 4 + 2] = (2 * (1 + 2.2f * rnd[d + 5]) + 6) / 540f; dust[k * 4 + 3] = if (far > 1) (.25f + .55f * rnd[d + 6]) * (.6f + .4f * sin(t * 1.3f + k)) * .47f else 0f
        }
        val dp = prog("dot.vert", "dot.frag"); G.glUseProgram(dp.id); dp.f("asp", asp); dp.f("z", 0f); dp.f4("d", dust, 0, 26); dp.f3("col", if (night) BLUE else WARM); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_ONE, G.GL_ONE); G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, 26); G.glDisable(G.GL_BLEND)
        G.glEnable(G.GL_DEPTH_TEST); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, shadow[1])
        draw(man, BODY, p, sh.close, set); draw(phone, BODY, q, sh.close, 0, g > .02f); G.glEnable(G.GL_CULL_FACE); draw(man, HULL, p, sh.close, set); draw(phone, HULL, q, sh.close, 0); G.glDisable(G.GL_CULL_FACE); G.glDisable(G.GL_DEPTH_TEST)
        G.glEnable(G.GL_BLEND); G.glBindVertexArray(none[0])
        if (g > .02f) { put(p.vp, r[59], r[60], r[61], spark, 0); spark[2] = 1.1f / (tv * spark[2]) / asp * 2.53f; spark[3] = .16f * g; G.glUseProgram(dp.id); G.glBlendFunc(G.GL_ONE_MINUS_DST_COLOR, G.GL_ONE); dp.f4("d", spark, 0, 1); dp.f3("col", SCREEN); G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, 1) }
        val fp = prog("full.vert", "finish.frag"); G.glUseProgram(fp.id); fp.i("noi", 3); fp.f("z", 0f); fp.f("low", low); fp.f("fade", fade); val n = (t * 24).toInt(); G.glUniform4f(fp.loc("g"), (n * 37 % 256) / 256f, (n * 91 % 256) / 256f, 0f, 0f); fp.f2("res", w.toFloat(), h.toFloat())
        G.glBlendFunc(G.GL_DST_COLOR, G.GL_SRC_COLOR); G.glDrawArrays(G.GL_TRIANGLES, 0, 3); G.glDisable(G.GL_BLEND); G.glBindVertexArray(0)
    }

    private fun take(k: Int, o: FloatArray) { o[0] = r[k]; o[1] = r[k + 1]; o[2] = r[k + 2] }

    /** a soft light in the room: where it is on the screen, how wide, how strong */
    private fun halo(at: Int, vp: FloatArray, x: Float, y: Float, z: Float, size: Float, a: Float, tv: Float, asp: Float) {
        put(vp, x, y, z, glow, at); val s = size / (2 * tv * glow[at + 2]) / asp
        glow[at] = glow[at] * .5f + .5f; glow[at + 1] = glow[at + 1] * .5f + .5f; glow[at + 2] = 1 / (2 * s * s); glow[at + 3] = a
    }

    private companion object {
        val MOON = floatArrayOf(.22f, .34f, .66f); val LAMP = floatArrayOf(1f, .62f, .28f); val FLAME = floatArrayOf(1f, .8f, .5f); val BLACK = FloatArray(3); val SCREEN = floatArrayOf(.45f, .68f, 1f)
    }
}
