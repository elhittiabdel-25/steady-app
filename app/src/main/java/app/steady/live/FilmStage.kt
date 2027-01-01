package app.steady.live

import android.opengl.GLES30 as G
import app.steady.data.Hero
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/*
 * Plays the episodes: living 3D people in the painted places. The people act on the phone itself (Act.kt), so an episode costs almost no space.
 * A shot comes as a Setup; people and places are fetched when they are needed and leave again when others need the room.
 */
class FilmStage(open: (String) -> InputStream, private val art: (String) -> InputStream, unpack: (ByteArray) -> Dots) : Engine(open, unpack) {
    private class Person(val model: Model, val actor: Actor) { var used = 0; val light = Light(); var set = 0 }
    private class Picture(val tex: Int, val w: Int, val h: Int) { var used = 0 }
    private val people = HashMap<String, Person>(); private val places = HashMap<String, Picture>()
    private var phone: Model? = null
    /** the hero's glasses, when the player wants them */
    private var specs: Model? = null; private val lens2 = Light()
    private val back = arrayOfNulls<Back>(2); private var near: Back? = null
    private var keep = IntArray(2); private var keeps = false
    private val floor = Light(); private val prop = Light()
    private val rain = FloatArray(12); private val feet = FloatArray(32); private val lens = FloatArray(16); private val crop = FloatArray(4); private val tmp = FloatArray(16)

    // ------------------------------------------------------------ getting ready

    private var jobs = ArrayDeque<() -> Boolean>()
    /** everything that isn't a person or a place is ready */
    @Volatile var awake = false; private set
    private val packs = java.util.concurrent.ConcurrentHashMap<String, Pack>(); private val dots = java.util.concurrent.ConcurrentHashMap<String, Triple<Int, Int, ByteBuffer>>()
    private val asked = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val wanted = java.util.concurrent.LinkedBlockingDeque<String>()
    /** what has been read lies in the app's memory until the graphics chip has it: never more than one person or place at a time */
    @Volatile private var room = java.util.concurrent.Semaphore(1)
    @Volatile private var over = false

    /** From the beginning, also after the phone has thrown our pictures away. */
    fun begin() {
        people.clear(); places.clear(); phone = null; specs = null; back.fill(null); near = null; keep = IntArray(2); keeps = false; awake = false; wanted.clear(); asked.clear(); packs.clear(); dots.clear(); jobs.clear(); synchronized(arrived) { arrived.clear() }; room = java.util.concurrent.Semaphore(1)
        jobs += { wake(); true }
        for (k in listOf("copy", "paint", "blur", "blurnear", "kept", "finish")) jobs += { prog("full.vert", "$k.frag"); true }
        jobs += { prog("full.vert", "blur.frag", "FAR" to 1); prog("dot.vert", "dot.frag"); prog("floor.vert", "floor.frag"); true }
        jobs += { if (w > 0) screens(); awake = true; true }
    }

    fun resize(w: Int, h: Int) { this.w = w; this.h = h; if (awake) screens() }
    private fun screens() {
        for (b in listOfNotNull(back[0], back[1], near)) { G.glDeleteFramebuffers(3, intArrayOf(b.multi, b.a[0], b.b[0]), 0); G.glDeleteTextures(2, intArrayOf(b.a[1], b.b[1]), 0); G.glDeleteRenderbuffers(2, b.rb, 0) }
        if (keep[0] != 0) { G.glDeleteFramebuffers(1, keep, 0); G.glDeleteTextures(1, keep, 1); G.glDeleteRenderbuffers(1, keepDepth, 0) }
        back[0] = back(max(w / 4, 8), max(h / 4, 8)); near = back(max(w / 4, 8), max(h / 4, 8)); keep = target(w, h); keeps = false
        G.glGenRenderbuffers(1, keepDepth, 0); G.glBindRenderbuffer(G.GL_RENDERBUFFER, keepDepth[0]); G.glRenderbufferStorage(G.GL_RENDERBUFFER, G.GL_DEPTH_COMPONENT24, w, h); G.glBindFramebuffer(G.GL_FRAMEBUFFER, keep[0]); G.glFramebufferRenderbuffer(G.GL_FRAMEBUFFER, G.GL_DEPTH_ATTACHMENT, G.GL_RENDERBUFFER, keepDepth[0])
    }
    private val keepDepth = IntArray(1)

    /** People ("@you") and places that are needed soon, the most urgent first. Safe from any thread. */
    fun want(names: List<String>) { for (k in names) if (asked.putIfAbsent(k, true) == null) wanted.add(k) }
    /** These first, and nobody else who isn't needed any more ([stay]): for somebody who taps through the story quickly. */
    fun hurry(first: List<String>, stay: Set<String>) {
        // a copy made in one go: the reading thread takes things out at the same time
        for (k in wanted.toTypedArray()) if (k !in first && k !in stay && wanted.remove(k)) asked.remove(k)
        for (k in first.reversed()) if (wanted.remove(k)) wanted.addFirst(k)
    }
    /** The episode is over: let go of everything that waits. */
    fun leave() { over = true; wanted.clear(); packs.clear(); dots.clear() }
    fun has(k: String) = if (k == "phone") phone != null else if (k == "glasses") specs != null else if (k[0] == '@') people.containsKey(k.drop(1)) else places.containsKey(k)
    fun ready(s: Setup) = awake && s.people.all { it in people } && (s.kind == "title" || s.place in places) && (s.cast.none { it.phone } || phone != null) && (!glassy(s) || specs != null)
    private fun glassy(s: Setup) = Hero.on && Hero.glasses && "you" in s.people
    fun needs(s: Setup) = s.people.map { "@$it" } + (if (s.kind == "title") emptyList() else listOf(s.place)) + (if (s.cast.any { it.phone }) listOf("phone") else emptyList()) + (if (glassy(s)) listOf("glasses") else emptyList())

    /** Reads what is wanted, one after the other. For a thread of its own; returns when it is interrupted. */
    fun fetch() {
        val mine = room
        try {
            while (!over) {
                val k = wanted.take(); mine.acquire(); if (mine !== room || over) return
                read(k); if (mine !== room || over) return
                synchronized(arrived) { arrived += k }
            }
        } catch (e: InterruptedException) { }
    }
    private fun read(k: String) {
        for (n in 1..5) try {
            if (k == "phone" || k == "glasses" || k[0] == '@') packs[k] = Pack(open((if (k == "phone") k else if (k == "glasses") (if (Hero.woman) "glassesw" else k) else "cast/" + Hero.body(k.drop(1))) + ".bin"), unpack)
            else unpack(art("$k.webp").use { it.readBytes() }).let { p ->
                val d = ByteBuffer.allocateDirect(p.w * p.h * 4).order(ByteOrder.LITTLE_ENDIAN); val row = IntArray(p.w * 32); var y = 0
                while (y < p.h) { val m = min(32, p.h - y); p.rows(y, m, row); for (i in 0 until p.w * m) { val q = row[i]; row[i] = (q and -0xff0100) or (q shr 16 and 255) or (q and 255 shl 16) }; d.position(y * p.w * 4); d.asIntBuffer().put(row, 0, p.w * m); y += m }
                d.clear(); dots[k] = Triple(p.w, p.h, d); p.close()
            }
            return
        } catch (e: OutOfMemoryError) { if (n == 5) throw e; System.gc(); Thread.sleep(300L * n) }   // the phone is short of memory: a moment later there is room again
    }
    private val arrived = ArrayDeque<String>()

    /** something is waiting for [step] */
    val busy: Boolean get() = jobs.isNotEmpty() || synchronized(arrived) { arrived.isNotEmpty() }
    /** Does one small job of bringing things to the graphics chip. Call it between two pictures. */
    fun step() {
        if (jobs.isEmpty()) synchronized(arrived) { arrived.removeFirstOrNull() }?.let { k ->
            if (has(k)) { dots.remove(k); packs.remove(k); room.release(); return@let }   // asked for twice at the same moment
            dots.remove(k)?.let { (a, b, d) -> jobs += { places[k] = Picture(painting(a, b, d), a, b).also { it.used = frames }; room.release(); true }; return@let }
            packs[k]?.let { p -> for (j in bring(k[0] == '@', false, { p }) { m -> if (k == "phone") phone = m else if (k == "glasses") specs = m else colours(k.drop(1), m).let { people[k.drop(1)] = Person(m, Actor(k.drop(1), Body(p), p.head.optJSONObject("grip")?.let(::Grip))).also { it.used = frames } }; packs.remove(k); room.release() }) jobs += j }
        }
        jobs.firstOrNull()?.let { if (it()) jobs.removeFirst() }
    }

    private fun painting(a: Int, b: Int, d: ByteBuffer): Int {
        val t = picture(a, b, intArrayOf(d.capacity()), d, false, G.GL_CLAMP_TO_EDGE); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MAX_LEVEL, 12); G.glGenerateMipmap(G.GL_TEXTURE_2D)
        G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_MIN_FILTER, G.GL_LINEAR_MIPMAP_LINEAR); G.glTexParameteri(G.GL_TEXTURE_2D, G.GL_TEXTURE_WRAP_S, G.GL_CLAMP_TO_EDGE); return t
    }

    /** Makes room: whoever hasn't been seen for the longest time leaves. [soon] stay. */
    fun tidy(soon: Set<String>) {
        while (people.size > PEOPLE) { val k = people.keys.filter { "@$it" !in soon }.minByOrNull { people.getValue(it).used } ?: break; drop(people.remove(k)!!.model); asked.remove("@$k") }
        while (places.size > PLACES) { val k = places.keys.filter { it !in soon }.minByOrNull { places.getValue(it).used } ?: break; G.glDeleteTextures(1, intArrayOf(places.remove(k)!!.tex), 0); asked.remove(k) }
    }

    // ------------------------------------------------------------ the shot

    private var s: Setup? = null; private var from: Setup? = null
    private val focus = FloatArray(3); private var lastT = 0f; private var camT0 = 0f; private var handT = 0f

    /** Keeps the last picture of the running shot, for a soft change to the next one. */
    fun remember(age: Float, camAge: Float, say: Float, look: Finish) { val was = s ?: return; if (!ready(was)) return; draw(was, age, camAge, say, look.copy(fade = 1f), keep[0], 0f); keeps = true }
    val remembers get() = keeps

    /** A cut: the people take their places. */
    /** the camera really goes on: the same person, just as close, in the same place; otherwise it begins anew */
    fun goesOn(n: Setup): Boolean { val o = s; return n.hold && o != null && o.kind == n.kind && o.place == n.place && o.cast.firstOrNull()?.who == n.cast.firstOrNull()?.who }

    fun cut(n: Setup) {
        val on = goesOn(n); if (!on) from = n; s = n; lastT = 0f
        for (p in n.cast + listOfNotNull(n.over)) people[p.who]?.let { q ->
            q.actor.others = if (n.kind == "wide") n.cast.filter { it.who != p.who }.mapNotNull { people[it.who]?.actor } else emptyList(); q.actor.weight = p.weight; q.actor.begin(p.keys, if (p.who == n.speaker) n.speech else null, n.seed, n.length, on, p.phone); q.actor.step(.0001f)
        }
        if (!on) n.cast.firstOrNull()?.let { p -> people[p.who]?.actor?.let { a -> stand(p, a, n, w / h.toFloat()); act(n, p, a, 0f, -1f); a.eyes.copyInto(focus) } }
    }

    class Finish(val low: Float, val fade: Float, val clock: Float) { fun copy(fade: Float) = Finish(low, fade, clock) }

    private fun act(s: Setup, p: Part, a: Actor, t: Float, say: Float) { if (s.speech != null) { if (say < 0f && a.late == 0f) a.late = 30f else if (say >= 0f && (a.late == 30f || a.late == 0f)) a.late = max(.001f, t - say) }; a.step(t); a.shape(t, if (p.who == s.speaker) say else -1f) }

    /** time passes without a picture (for tests, and when the phone was busy): the people go on acting */
    fun skip(age: Float) { val n = s ?: return; for (p in n.cast + listOfNotNull(n.over)) people[p.who]?.actor?.step(age); lastT = age }

    /**
     * One picture. [age]: since the cut, [camAge]: since the camera began (it goes on when a shot holds), [say]: how far the voice is (below 0: not begun).
     * [mix] 0..1: how much of the remembered picture still lies over it, and [move] how: 1 dissolve, 2 swept away.
     */
    fun frame(age: Float, camAge: Float, say: Float, look: Finish, move: Int = 0, mix: Float = 0f, screen: Int = 0) {
        val n = s ?: return; frames++; dress()
        if (move == 3) { kept(screen, 1f - mix, 0f, look); return }
        draw(n, age, camAge, say, look, screen, if (move == 2) mix * 2.4f else 0f)
        if (keeps && move == 1) kept(screen, mix, 0f, null) else if (keeps && move == 2) kept(screen, 1f, 1f - mix, null)
        if (move == 0) keeps = false
    }

    /** the remembered picture: over the new one, sliding away, or alone and getting darker */
    private fun kept(screen: Int, a: Float, slide: Float, alone: Finish?) {
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, screen); G.glViewport(0, 0, w, h); G.glDisable(G.GL_DEPTH_TEST); G.glBindVertexArray(none[0]); val p = prog("full.vert", "kept.frag"); G.glUseProgram(p.id); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, keep[1]); p.i("tex", 1); p.f("z", 0f); p.f("slide", slide * 1.2f)
        if (alone != null) { p.f("dark", a); p.f("a", 1f) } else { p.f("dark", 1f); p.f("a", a); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_SRC_ALPHA, G.GL_ONE_MINUS_SRC_ALPHA) }
        G.glDrawArrays(G.GL_TRIANGLES, 0, 3); G.glDisable(G.GL_BLEND); G.glBindVertexArray(0)
    }

    // ------------------------------------------------------------ light

    private fun light(l: Light, pl: Place, gr: Grade, kind: String) {
        fun tint(o: FloatArray, c: FloatArray, k: Float) { o[0] = c[0] * (1 + (gr.r - 1) * .70f) * k; o[1] = c[1] * (1 + (gr.g - 1) * .70f) * k; o[2] = c[2] * (1 + (gr.b - 1) * .70f) * k }
        l.stamp = ++stamp; l.l[0] = pl.side * .85f; l.l[1] = pl.high; l.l[2] = .62f; unit(l.l); tint(l.lc, pl.key, gr.lift); tint(l.sc, pl.fill, gr.lift); tint(l.rc, pl.rim, gr.lift)
        l.rd[0] = -pl.side * .9f; l.rd[1] = .25f; l.rd[2] = -.5f; unit(l.rd); for (k in 0..2) l.ac[k] = .40f + .12f * pl.fill[k]; l.pc.fill(0f); l.pn.fill(0f); l.pp.fill(0f)
        l.thr = .05f; l.soft = .055f; l.hatch = if (kind == "wide") .16f else .24f; l.texel = 1f / shadowSize; l.w = w.toFloat(); l.h = h.toFloat(); l.grade[0] = 1f; l.grade[1] = 1f; l.grade[2] = 1f; l.grade[3] = gr.sat
    }

    /** the person's own numbers: eyes, wrinkles, loose hair */
    private fun own(l: Light, p: Person) {
        val a = p.actor
        // a lit screen shines on the one who reads it, more so in the dark
        if (a.phone && a.reads > .05f) { val k = a.reads * (1.25f - (l.lc[0] + l.lc[1]) * .5f).coerceIn(.22f, .8f) * 1.5f; for (i in 0..2) { l.pp[i] = a.phoneAt[i] + a.phoneTurn[i * 3 + 2] * .5f; l.pn[i] = a.eyes[i] - l.pp[i] }; unit(l.pn); l.pc[0] = .60f * k; l.pc[1] = .80f * k; l.pc[2] = 1.02f * k }
        l.lagX = a.lag * .55f; l.lagY = abs(a.lag) * .12f; a.wrinkles.copyInto(l.wrinkle); l.iris = p.model.iris; l.pupil = a.pupil; l.lid0 = a.lid; l.lid1 = a.lid; a.pose.eyeTurn.copyInto(l.er); a.pose.eyeAt.copyInto(l.ec)
    }

    // ------------------------------------------------------------ one picture

    /** @param s who is there and what they do; the camera is the one of the shot it began with */
    private fun draw(s: Setup, age: Float, camAge: Float, say: Float, look: Finish, screen: Int, sweep: Float) {
        if (s.kind == "title") { title(s, age, look, screen); return }
        val b0 = from ?: s
        val asp = w / h.toFloat(); val gr = Sets.grade(s.grade); val pl = Sets.place(s.place); val dt = (age - lastT).coerceIn(0f, .1f); lastT = age; val set = frames % 3
        val q = 1 - exp(-camAge / 5.5f); val cast = s.cast.filter { it.who in people }; val clock = look.clock
        s.walk?.let { walk(it, s, asp, pl, dt) }
        // ---- acting
        for (p in cast) { val o = people.getValue(p.who); o.used = frames; stand(p, o.actor, s, asp); act(s, p, o.actor, age, say) }
        // ---- how much of the painting we see
        val pic = places[s.place] ?: return; pic.used = frames; val pa = pic.w / pic.h.toFloat(); val wide = s.kind == "wide"
        val base = when (s.kind) { "close" -> 1.5f; "medium", "insert" -> 1.28f; "ots" -> 1.36f; else -> 1.08f } * max(1f, 1.1f * asp / pa) // on a tablet held sideways, the painted place must still fill the picture
        val z0 = b0.zoomA + (b0.zoomB - b0.zoomA) * q; val zoom = base * (1 + (z0 - 1) * (if (s.soft) .5f else 1f))
        val hx = .006f * (sin(clock * .83f) + .6f * sin(clock * 1.9f + 1)); val hy = .0042f * sin(clock * 1.13f + 2)
        var pan = b0.panA + (b0.panB - b0.panA) * q
        val fu = asp / (pa * zoom); val fv = 1 / zoom
        if (s.walk != null) crop[0] = s.walk.left else if (wide && cast.isNotEmpty()) { val spot = pl.spots[(b0.seed ushr 3) % pl.spots.size]; val drift = (b0.panB - b0.panA).coerceIn(-.10f, .10f) * .5f * (q - .5f); pan = ((spot - fu / 2) / (1 - fu)).coerceIn(.01f, .99f); crop[0] = pan * (1 - fu) + drift * fu } else crop[0] = pan * (1 - fu)
        crop[0] = crop[0] - (if (s.walk != null) 0f else hx * fu); crop[1] = (1 - fv) / 2 + (if (s.walk != null) 0f else hy * fv); crop[2] = fu; crop[3] = fv
        // ---- the camera
        val main = cast.firstOrNull()?.let { people[it.who] }; val c = b0.cam; val vp = floor.vp; var tv = 0f; var ex = 0f; var ey = 0f; var ez = 40f; var dist = 40f
        if (wide && cast.isNotEmpty()) {
            // people stand on the painted floor: the painter's horizon is ours, and the crop of the picture moves them along
            val mid = base * (1 + ((b0.zoomA + b0.zoomB) / 2 - 1)); val fum = asp / (pa * mid); val fvm = 1 / mid; val u0 = if (s.walk != null) crop[0] else (pl.spots[(b0.seed ushr 3) % pl.spots.size] - fum / 2).coerceIn(.01f * (1 - fum), .99f * (1 - fum)); val v0 = (1 - fvm) / 2
            val tall = (if (s.walk != null) TALL else tall(cast.size)) / 17.6f; val yh = (pl.horizon - v0) / fvm; ey = (pl.feet - yh) / tall; dist = DEEP; ez = dist; tv = 1 / (2 * tall * dist)
            lensOf(tv, asp, 1 - 2 * yh); look(view, 0f, ey, ez, 0f, ey, 0f, 0f); times(proj, view, tmp)
            val kx = fum / fu; val ky = fvm / fv; val bx = kx + 2 * (u0 - crop[0]) / fu - 1; val by = 1 - 2 * (v0 - crop[1]) / fv - ky
            for (k in 0..3) { tmp[k] = tmp[k] * kx + bx * tmp[12 + k]; tmp[4 + k] = tmp[4 + k] * ky + by * tmp[12 + k] }
            if (sweep != 0f) for (k in 0..3) tmp[k] += sweep * tmp[12 + k]; tmp.copyInto(vp)
        } else if (main != null) {
            val a = main.actor; val f = 1 - exp(-dt * 2.6f); for (k in 0..2) focus[k] += (a.eyes[k] - focus[k]) * f
            val fov = Math.toRadians(c.fov.toDouble()).toFloat(); var th = tan(fov / 2) * .5625f; tv = th / asp; if (asp > .62f) { tv = tan(fov / 2); th = tv * asp }
            val jolt = if (s.shake > 0) s.shake * exp(-age * 7) else 0f; val m = if (s.kind == "close") 1f else 1.5f
            val az = c.az[0] + (c.az[1] - c.az[0]) * q; val el = c.el[0] + (c.el[1] - c.el[0]) * q; dist = (c.d[0] + (c.d[1] - c.d[0]) * q) / (1 + (z0 - 1) * .5f)
            val fx = focus[0] + (.030f * sin(clock * .83f) + .018f * sin(clock * 1.9f + 1)) * m + jolt * sin(age * 71); val fy = focus[1] + (.026f * sin(clock * 1.13f + 2) + .012f * sin(clock * 2.4f)) * m + jolt * cos(age * 83)
            val cx = fx + cos(az) * (.5f - c.ex) * 2 * dist * th; val cy = fy + (c.ey - .5f) * 2 * dist * tv; val cz = focus[2] - sin(az) * (.5f - c.ex) * 2 * dist * th
            ex = cx + dist * sin(az) * cos(el); ey = cy + dist * sin(el); ez = cz + dist * cos(az) * cos(el)
            perspective(proj, 2 * kotlin.math.atan(tv), asp); look(view, ex, ey, ez, cx, cy, cz, .004f * sin(clock * .9f)); times(proj, view, vp); if (sweep != 0f) for (k in 0..3) vp[k] += sweep * vp[12 + k]
            // the place moves behind them as the camera goes round
            crop[0] = (crop[0] + (az - (c.az[0] + c.az[1]) / 2) / (2 * th) * .5f * fu).coerceIn(0f, 1 - fu)
            // the one who listens stands between them and the lens, at the edge of the frame
            s.over?.let { p -> people[p.who]?.let { o ->
                o.used = frames; val e = p.x * (p.z * th + 1.25f); val gx = ex - sin(az) * p.z + cos(az) * e; val gz = ez - cos(az) * p.z - sin(az) * e
                // tall or small: the shoulder is always low in the frame
                val sh = o.actor.body.shoulder - o.actor.body.floor + .30f; val low = focus[1] - (.80f - c.ey) * 2 * p.z * tv
                o.actor.stand(gx, gz, atan2(focus[0] - gx, focus[2] - gz), sh - low); act(s, p, o.actor, age, say)
            } }
        }
        // ---- light, shadows
        val key = floor; light(key, pl, gr, s.kind); key.eye[0] = ex; key.eye[1] = ey; key.eye[2] = ez; key.px = h / (2 * max(tv, .05f)); key.line = LINE * w / 1080f * if (wide) .62f else 1f
        if (main != null && s.kind != "empty") {
            if (s.walk != null) sun(key.sm, key.l, main.actor.chest[0], 8f, main.actor.chest[2], 16f) else if (wide) sun(key.sm, key.l, 0f, 8f, 0f, 14f) else sun(key.sm, key.l, main.actor.chest[0], main.actor.chest[1] + 1.6f, main.actor.chest[2], if (s.kind == "close") 4.2f else 5.8f)
            for (p in cast) { val o = people.getValue(p.who); share(key, o.light); own(o.light, o); bones(o.model, o.actor.pose.out, o.actor.body.bones.size); o.set = set; express(o.model, set, o.actor.face) }
            G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDisable(G.GL_BLEND); G.glDisable(G.GL_CULL_FACE); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, 0)
            G.glEnable(G.GL_POLYGON_OFFSET_FILL); G.glPolygonOffset(1.5f, 2f); G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadow[0]); G.glViewport(0, 0, shadowSize, shadowSize); G.glClear(G.GL_DEPTH_BUFFER_BIT)
            for (p in cast) { val o = people.getValue(p.who); wear(o.model); draw(o.model, DEPTH, o.light, !wide, set); specs(p.who, o, DEPTH, !wide) }
            cast.firstOrNull { it.phone }?.let { p -> phoneLight(people.getValue(p.who)); phone?.let { draw(it, DEPTH, prop, true, 0) } }
            G.glDisable(G.GL_POLYGON_OFFSET_FILL)
        }
        val over = s.over?.let { people[it.who] }; if (over != null && main != null) shoulder(s, over, key, set, ex, ey, ez, asp)
        // ---- the place, out of focus behind close shots
        G.glDisable(G.GL_DEPTH_TEST); G.glDisable(G.GL_BLEND); G.glBindVertexArray(none[0]); val bk = back[0]!!
        if (s.soft) {
            G.glBindFramebuffer(G.GL_FRAMEBUFFER, bk.a[0]); G.glViewport(0, 0, bk.w, bk.h); paint(s, pic, pl, gr, clock, sweep, asp)
            G.glBindFramebuffer(G.GL_FRAMEBUFFER, bk.b[0]); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, bk.a[1]); val b = prog("full.vert", "blur.frag", "FAR" to 1); G.glUseProgram(b.id); val rad = (if (s.kind == "close") 20f else if (s.kind == "insert") 16f else 11f) / 1080f
            b.i("tex", 1); b.f("z", 0f); b.f2("r", rad, rad * asp); b.f("asp", asp); b.f4("g1", ZERO); b.f4("g2", ZERO); b.f3("c1", ZERO); b.f3("c2", ZERO); G.glDrawArrays(G.GL_TRIANGLES, 0, 3)
        }
        G.glBindFramebuffer(G.GL_FRAMEBUFFER, screen); G.glViewport(0, 0, w, h); G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        if (s.soft) { val cp = prog("full.vert", "copy.frag"); G.glUseProgram(cp.id); cp.i("tex", 1); cp.f("z", 0f); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, bk.b[1]); G.glDrawArrays(G.GL_TRIANGLES, 0, 3) } else paint(s, pic, pl, gr, clock, sweep, asp)
        // ---- the people, on their shadows
        if (main != null && s.kind != "empty") {
            G.glActiveTexture(G.GL_TEXTURE3); G.glBindTexture(G.GL_TEXTURE_2D, noise); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, shadow[1])
            if (wide) ground(cast, key, gr)
            G.glEnable(G.GL_DEPTH_TEST)
            for (p in cast) { val o = people.getValue(p.who); wear(o.model); draw(o.model, BODY, o.light, !wide, set); specs(p.who, o, BODY, !wide) }
            val held = cast.firstOrNull { it.phone }; if (held != null) phone?.let { draw(it, BODY, prop, true, 0, people.getValue(held.who).actor.reads > .3f) }
            G.glEnable(G.GL_CULL_FACE); G.glCullFace(G.GL_FRONT); for (p in cast) { val o = people.getValue(p.who); wear(o.model); draw(o.model, HULL, o.light, !wide, set); specs(p.who, o, HULL, !wide) }; if (held != null) phone?.let { draw(it, HULL, prop, true, 0) }
            G.glDisable(G.GL_CULL_FACE); G.glDisable(G.GL_DEPTH_TEST)
        }
        G.glEnable(G.GL_BLEND); G.glBindVertexArray(none[0])
        if (over != null && main != null) near?.let { b -> G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, b.b[1]); G.glBlendFunc(G.GL_ONE, G.GL_ONE_MINUS_SRC_ALPHA); val p = prog("full.vert", "kept.frag"); G.glUseProgram(p.id); p.i("tex", 1); p.f("z", 0f); p.f("slide", 0f); p.f("dark", 1f); p.f("a", -1f); G.glDrawArrays(G.GL_TRIANGLES, 0, 3) }
        lens(s, gr, look, clock, asp)
    }

    /** the walker moves, the camera follows, and everybody gets their place in the frame */
    private fun walk(k: Walk, s: Setup, asp: Float, pl: Place, dt: Float) {
        val pic = places[s.place] ?: return; val pa = pic.w / pic.h.toFloat(); val zoom = 1.08f * max(1f, 1.1f * asp / pa); k.wide = asp / (pa * zoom); k.high = 1 / zoom; k.top = (1 - k.high) / 2; k.horizon = pl.horizon; k.feet = pl.feet
        k.step(dt, TALL / 17.6f * k.high / pa)
        for (p in s.cast) { val (u, y) = k.at(p.who); val d = ((y - pl.horizon) / (pl.feet - pl.horizon)).coerceAtLeast(.2f); p.x = (u - k.left) / k.wide; p.z = DEEP * (1 - 1 / d); people[p.who]?.actor?.let { a -> a.going = if (p.who == k.who) k.going else 0f; a.gait = k.gait } }
    }

    private fun tall(n: Int) = if (n >= 3) .47f else .60f

    /** where somebody stands: across the frame in wide shots, else in the middle of the set */
    private fun stand(p: Part, a: Actor, s: Setup, asp: Float) {
        if (s.kind != "wide") { a.stand(0f, 0f); return }
        val k = (if (s.walk != null) TALL else tall(s.cast.size)) / 17.6f; a.stand((p.x - .5f) * asp / k * (1 - p.z / DEEP), p.z, s.walk?.turnOf(p.who) ?: 0f)
    }
    /** flat picture, moved lens: the horizon stays where the painter put it */
    private fun lensOf(tv: Float, asp: Float, ndc: Float) { val n = 1f; val f = 300f; proj.fill(0f); proj[0] = 1 / (tv * asp); proj[5] = 1 / tv; proj[6] = -ndc; proj[10] = -(f + n) / (f - n); proj[11] = -2 * f * n / (f - n); proj[14] = -1f }

    /** the player's own colours */
    private fun colours(who: String, m: Model) { if (Hero.on && who == "you") m.tints = m.draws.map { Hero.tint(it.mat, it.tex) } }
    private var dressed = -1
    private fun dress() { if (Hero.on && Hero.version != dressed) { dressed = Hero.version; people["you"]?.let { colours("you", it.model) } } }
    private fun specs(who: String, o: Person, pass: Int, near: Boolean) {
        val m = specs ?: return; if (who != "you" || !Hero.glasses) return
        val l = lens2; share(o.light, l); val p = o.actor.pose; val b = o.actor.body; val h = Body.HEAD; val t = h * 9
        for (r in 0..2) { for (k in 0..2) l.m[r * 4 + k] = p.turn[t + r * 3 + k]; l.m[r * 4 + 3] = p.at[h * 3 + r] - (p.turn[t + r * 3] * b.head[h * 3] + p.turn[t + r * 3 + 1] * b.head[h * 3 + 1] + p.turn[t + r * 3 + 2] * b.head[h * 3 + 2]) }
        draw(m, pass, l, near, 0)
    }
    private fun share(a: Light, b: Light) { copy(a, b); b.stamp = ++stamp; a.grade.copyInto(b.grade) }
    private fun phoneLight(o: Person) { share(floor, prop); for (r in 0..2) { for (k in 0..2) prop.m[r * 4 + k] = o.actor.phoneTurn[r * 3 + k]; prop.m[r * 4 + 3] = o.actor.phoneAt[r] } }

    private fun paint(s: Setup, pic: Picture, pl: Place, gr: Grade, t: Float, sweep: Float, asp: Float) {
        val p = prog("full.vert", "paint.frag"); G.glUseProgram(p.id); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, pic.tex); p.i("tex", 1); p.f("z", 0f); p.f("asp", asp); p.f("t", t)
        val dim = if (s.kind == "insert") .34f else if (s.soft) .86f else 1f; G.glUniform4f(p.loc("crop"), crop[0] - sweep * .5f * crop[2], crop[1], crop[2], crop[3]); G.glUniform4f(p.loc("grade"), gr.r * dim, gr.g * dim, gr.b * dim, gr.sat); p.f4("haze", gr.haze)
        val beam = gr.beam; if (beam != null) G.glUniform4f(p.loc("beam"), beam[0], beam[1], beam[2], .16f + .04f * sin(t * .4f)) else G.glUniform4f(p.loc("beam"), 0f, 0f, 0f, 0f)
        val wet = s.rain && (pl.window != null || pl.outside); p.f("rain", if (wet) 1f else 0f); if (wet) { val o = pl.window ?: ALL; for (i in 0 until 6) { val k = min(i, o.size / 2 - 1) * 2; rain[i * 2] = o[k]; rain[i * 2 + 1] = o[k + 1] }; G.glUniform2fv(p.loc("pane"), 6, rain, 0); p.f("fine", if (s.soft) 0f else 1f) }
        G.glDrawArrays(G.GL_TRIANGLES, 0, 3)
    }

    /** shadows on the painted floor: from the light, and close round the feet */
    private fun ground(cast: List<Part>, key: Light, gr: Grade) {
        val p = prog("floor.vert", "floor.frag"); G.glUseProgram(p.id); p.m4("VP", key.vp); p.m4("SM", key.sm); p.i("sm", 0); p.f("texel", key.texel); var n = 0
        for (c in cast) { val a = people.getValue(c.who).actor; for (k in 0..1) { val b = (Actor.FOOT + k) * 3; feet[n * 4] = a.pose.at[b]; feet[n * 4 + 1] = a.pose.at[b + 2] + .5f; feet[n * 4 + 2] = 1.5f; feet[n * 4 + 3] = .55f; n++ } }
        while (n < 8) { feet[n * 4 + 3] = 0f; feet[n * 4 + 2] = 1f; n++ }
        p.f4("feet", feet, 0, 8); G.glUniform3f(p.loc("col"), .34f * gr.r, .30f * gr.g, .36f); G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_DST_COLOR, G.GL_ZERO); G.glBindVertexArray(none[0]); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4); G.glDisable(G.GL_BLEND)
    }

    /** whoever listens, seen from behind, close to the lens and out of focus */
    private fun shoulder(s: Setup, o: Person, key: Light, set: Int, ex: Float, ey: Float, ez: Float, asp: Float) {
        val b = near!!; val a = o.actor; share(key, o.light); own(o.light, o); val l = o.light; for (k in 0..2) { l.lc[k] *= .62f; l.sc[k] *= .52f; l.rc[k] *= 1.1f }; l.w = b.w.toFloat(); l.h = b.h.toFloat(); l.hatch = 0f
        bones(o.model, a.pose.out, a.body.bones.size); express(o.model, set, a.face)
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDisable(G.GL_BLEND); G.glBindFramebuffer(G.GL_FRAMEBUFFER, b.multi); G.glViewport(0, 0, b.w, b.h); G.glClearColor(0f, 0f, 0f, 0f); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT)
        G.glActiveTexture(G.GL_TEXTURE3); G.glBindTexture(G.GL_TEXTURE_2D, noise); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, shadow[1]); wear(o.model); draw(o.model, BODY, l, false, set); specs(s.over!!.who, o, BODY, false)
        G.glBindFramebuffer(G.GL_READ_FRAMEBUFFER, b.multi); G.glBindFramebuffer(G.GL_DRAW_FRAMEBUFFER, b.a[0]); G.glBlitFramebuffer(0, 0, b.w, b.h, 0, 0, b.w, b.h, G.GL_COLOR_BUFFER_BIT, G.GL_NEAREST); G.glInvalidateFramebuffer(G.GL_READ_FRAMEBUFFER, 2, OFF, 0)
        G.glDisable(G.GL_DEPTH_TEST); G.glBindVertexArray(none[0]); G.glBindFramebuffer(G.GL_FRAMEBUFFER, b.b[0]); G.glActiveTexture(G.GL_TEXTURE1); G.glBindTexture(G.GL_TEXTURE_2D, b.a[1]); val p = prog("full.vert", "blurnear.frag"); G.glUseProgram(p.id); p.i("tex", 1); p.f("z", 0f); val rad = 15f / 1080f; p.f2("r", rad, rad * asp); G.glDrawArrays(G.GL_TRIANGLES, 0, 3)
    }

    /** what the lens adds: dust in the light, dark corners, room for the words, grain */
    private fun lens(s: Setup, gr: Grade, look: Finish, t: Float, asp: Float) {
        gr.beam?.let { c ->
            for (i in 0 until 26) { val d = i * 9; val x = ((rnd[d] + t * (.009f + .008f * rnd[d + 3])) % 1f) * 2.2f - 1.1f; val y = rnd[d + 1] * 2 - 1 + .10f * sin(t * .3f + i); dust[i * 4] = x; dust[i * 4 + 1] = y; dust[i * 4 + 2] = (2 * (1 + 2.2f * rnd[d + 5]) + 5) / 540f; dust[i * 4 + 3] = max(0f, .16f + .18f * sin(t * (.6f + rnd[d + 4]) + i)) * .62f }
            val p = prog("dot.vert", "dot.frag"); G.glUseProgram(p.id); p.f("asp", asp); p.f("z", 0f); p.f4("d", dust, 0, 26); p.f3("col", c); G.glBlendFunc(G.GL_ONE, G.GL_ONE); G.glDrawArraysInstanced(G.GL_TRIANGLE_STRIP, 0, 4, 26)
        }
        val p = prog("full.vert", "finish.frag"); G.glUseProgram(p.id); G.glActiveTexture(G.GL_TEXTURE3); G.glBindTexture(G.GL_TEXTURE_2D, noise); p.i("noi", 3); p.f("z", 0f); p.f("low", look.low); p.f("fade", look.fade); val n = (t * 24).toInt(); G.glUniform4f(p.loc("g"), (n * 37 % 256) / 256f, (n * 91 % 256) / 256f, 0f, 0f); p.f2("res", w.toFloat(), h.toFloat())
        G.glEnable(G.GL_BLEND); G.glBlendFunc(G.GL_DST_COLOR, G.GL_SRC_COLOR); G.glDrawArrays(G.GL_TRIANGLES, 0, 3); G.glDisable(G.GL_BLEND); G.glBindVertexArray(0)
    }

    /** the title: a stack of eyes, sliding in from both sides */
    private fun title(s: Setup, age: Float, look: Finish, screen: Int) {
        val cast = s.cast.filter { it.who in people }; val n = cast.size; val set = frames % 3; val band = (h * .20f).toInt(); val asp = w / (band.toFloat()); lastT = age
        // one map holds the shadows of all of them, each in its own square
        G.glEnable(G.GL_DEPTH_TEST); G.glDepthMask(true); G.glDisable(G.GL_BLEND); G.glDisable(G.GL_CULL_FACE); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, 0); G.glEnable(G.GL_POLYGON_OFFSET_FILL); G.glPolygonOffset(1.5f, 2f); G.glBindFramebuffer(G.GL_FRAMEBUFFER, shadow[0]); G.glDisable(G.GL_SCISSOR_TEST); G.glViewport(0, 0, shadowSize, shadowSize); G.glClear(G.GL_DEPTH_BUFFER_BIT); G.glEnable(G.GL_SCISSOR_TEST); val cell = shadowSize / 3
        for ((i, p) in cast.withIndex()) {
            val o = people.getValue(p.who); o.used = frames; o.actor.stand(0f, 0f); act(s, p, o.actor, age, -1f); val l = o.light; val cold = i % 2 == 0; light(l, if (cold) COLD else HOT, Sets.grade("day"), "close"); own(l, o); bones(o.model, o.actor.pose.out, o.actor.body.bones.size); express(o.model, set, o.actor.face)
            sun(l.sm, l.l, o.actor.eyes[0], o.actor.eyes[1], o.actor.eyes[2], 2.6f); val gx = i % 3; val gy = i / 3; for (k in 0..7) l.sm[k] /= 3f; l.sm[3] += (gx - 1) * 2f / 3; l.sm[7] += (gy - 1) * 2f / 3
            G.glScissor(gx * cell + 2, gy * cell + 2, cell - 4, cell - 4); wear(o.model); draw(o.model, DEPTH, l, true, set); specs(p.who, o, DEPTH, true)
        }
        G.glDisable(G.GL_POLYGON_OFFSET_FILL); G.glDisable(G.GL_SCISSOR_TEST); G.glBindFramebuffer(G.GL_FRAMEBUFFER, screen); G.glViewport(0, 0, w, h); G.glClearColor(.027f, .035f, .05f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT or G.GL_DEPTH_BUFFER_BIT); G.glEnable(G.GL_SCISSOR_TEST)
        for ((i, p) in cast.withIndex()) {
            val open = Actor.ease((age - .12f * i) / .5f); if (open <= 0f) continue
            val o = people.getValue(p.who); val l = o.light; val cold = i % 2 == 0; val y = if (i < n / 2) h - (i + 1) * band else (n - 1 - i) * band; val gap = (h * .004f).toInt()
            G.glViewport(0, y, w, band); G.glScissor(0, y + gap, w, band - 2 * gap); if (cold) G.glClearColor(.106f, .184f, .29f, 1f) else G.glClearColor(.353f, .165f, .078f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT)
            val d = 9f; val th = 1.02f / d; val tv = th / asp; val e = o.actor.eyes; val sg = if (cold) 1f else -1f; val sx = sg * (1.1f * (1 - open) + .03f - .012f * age) * 2
            perspective(proj, 2 * kotlin.math.atan(tv), asp); look(view, e[0] + sg * 1.1f, e[1] + .1f, e[2] + d, e[0], e[1], e[2], 0f); times(proj, view, l.vp); for (k in 0..3) l.vp[k] -= sx * l.vp[12 + k]; l.eye[0] = e[0] + sg * 1.1f; l.eye[1] = e[1] + .1f; l.eye[2] = e[2] + d; l.px = band / (2 * tv); l.w = w.toFloat(); l.h = band.toFloat(); l.line = LINE * w / 1080f * 1.15f; l.stamp = ++stamp
            G.glEnable(G.GL_DEPTH_TEST); G.glActiveTexture(G.GL_TEXTURE3); G.glBindTexture(G.GL_TEXTURE_2D, noise); G.glActiveTexture(G.GL_TEXTURE0); G.glBindTexture(G.GL_TEXTURE_2D, shadow[1]); wear(o.model); draw(o.model, BODY, l, true, set); specs(p.who, o, BODY, true); wear(o.model); G.glEnable(G.GL_CULL_FACE); G.glCullFace(G.GL_FRONT); draw(o.model, HULL, l, true, set); specs(p.who, o, HULL, true); G.glDisable(G.GL_CULL_FACE); G.glDisable(G.GL_DEPTH_TEST)
        }
        G.glDisable(G.GL_SCISSOR_TEST); G.glViewport(0, 0, w, h); G.glBindVertexArray(none[0]); lens(s, Sets.grade("day"), Finish(1f, look.fade, look.clock), look.clock, w / h.toFloat())
    }

    private companion object {
        const val PEOPLE = 6; const val PLACES = 3
        /** how far the camera is from people seen from head to foot */
        const val DEEP = 52f
        /** how much of the picture somebody who walks about fills, at the front of the floor */
        const val TALL = .53f
        val ZERO = FloatArray(4); val ALL = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        val COLD = Place(.5f, floatArrayOf(.5f), .9f, -.8f, .42f, floatArrayOf(.82f, .92f, 1.08f), floatArrayOf(.26f, .33f, .48f), floatArrayOf(.45f, .66f, 1.1f))
        val HOT = Place(.5f, floatArrayOf(.5f), .9f, .8f, .42f, floatArrayOf(1.08f, .86f, .66f), floatArrayOf(.42f, .27f, .22f), floatArrayOf(1.1f, .66f, .34f))
    }
}
