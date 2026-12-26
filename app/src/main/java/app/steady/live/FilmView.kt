package app.steady.live

import android.content.Context
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import android.util.Log
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/**
 * The screen an episode is played on. The player (mind/Film.kt) hands over one Setup after the other; people and places are read while the story goes on.
 * A cut happens as soon as everybody is ready; until then the last picture lives on, and [onCut] tells the player when to begin to speak.
 */
class FilmView(ctx: Context) : GLSurfaceView(ctx), GLSurfaceView.Renderer {
    private val stage = FilmStage({ ctx.assets.open("live/$it") }, { ctx.assets.open("art/hqbg/$it") }, ::Photo)
    /** when each sound of every recorded line happens */
    val book: Speech.Companion.Book? by lazy { runCatching { Speech.Companion.Book(ctx.assets.open(app.steady.data.Lang.file(ctx, "live/lips.bin")).use { it.readBytes() }) }.onFailure { Log.e(TAG, "lips", it) }.getOrNull() }
    private val prefs = ctx.getSharedPreferences("film", Context.MODE_PRIVATE)

    /** a new shot is on the screen: called on the main thread with its number */
    var onCut: (Int) -> Unit = {}
    /** this phone can't show it */
    @Volatile var problem: String? = null; private set
    /** how far the voice is in its line, in seconds; below 0: it hasn't begun */
    @Volatile var voice = -1f
    @Volatile var paused = false
    /** how dark the bottom gets, for words, and how dark everything is */
    @Volatile var low = .42f
    @Volatile var dark = 0f

    private class Cut(val id: Int, val s: Setup, val tr: String, val voiced: Boolean)
    /** the interface puts it here, the drawing thread takes it: whoever is second doesn't undo what the first one did */
    private val next = java.util.concurrent.atomic.AtomicReference<Cut?>()
    private var now: Cut? = null; private var age = 0f; private var camAge = 0f; private var clock = 0f; private var said = -1f; private var last = 0L; private var move = 0; private var lowNow = .42f; private var darkNow = 1f
    private var reader: Thread? = null; private var pw = 0; private var ph = 0
    /** every episode begins one step sharper than the last one ended: a phone that was hot or busy once isn't punished for ever */
    private var sharpness = min(1f, prefs.getFloat("sharpness", 1f) + .15f)

    // how smooth it is
    private var pictures = 0; private var seconds = 0.0; private var slow = 0; private var shots = 0
    val average: Int get() = if (seconds > 0) (pictures / seconds).toInt() else 0

    private val pace: Pace
    init { setEGLContextClientVersion(3); setEGLConfigChooser(FourSamples()); preserveEGLContextOnPause = true; setRenderer(this); pace = Pace(this) }
    override fun onPause() { pace.go(false); super.onPause() }
    override fun onResume() { super.onResume(); pace.go(true) }

    fun show(id: Int, s: Setup, tr: String, voiced: Boolean) { stage.needs(s).let { stage.want(it); stage.hurry(it, soon) }; next.set(Cut(id, s, tr, voiced)) }
    /** People ("@you") and places that come soon. */
    fun want(names: List<String>) = stage.want(names)
    @Volatile private var soon: Set<String> = emptySet()
    fun keep(names: Set<String>) { soon = names }
    fun close() { pace.stop(); reader?.interrupt(); reader = null; stage.leave() }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); pw = w; ph = h; fit() }
    private fun fit() { if (pw > 0 && ph > 0) { val k = min(1f, 1080f / pw) * sharpness; holder.setFixedSize((pw * k).toInt(), (ph * k).toInt()) } }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // also after the phone has thrown our pictures away: everything is fetched again and the running shot comes back
        reader?.interrupt(); stage.begin(); now?.let { next.compareAndSet(null, Cut(it.id, it.s, "cut", it.voiced)) }; now = null; next.get()?.let { stage.want(stage.needs(it.s)) }
        reader = Thread({ try { stage.fetch() } catch (e: Throwable) { Log.e(TAG, "reading", e); problem = e.toString() } }, "FilmReader").also { it.priority = Thread.NORM_PRIORITY - 1; it.start() }
        if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { holder.surface.setFrameRate(60f, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) }
    }
    private var newW = 0; private var newH = 0
    /** another sharpness is waiting; since when we have been in the dark for it; dark pictures still to come */
    private var refit = false; private var refitAt = 0L; private var blind = 0
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { newW = w; newH = h }
    private fun black() { G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT) }

    override fun onDrawFrame(gl: GL10?) { try { draw() } catch (e: Throwable) { if (problem == null) { Log.e(TAG, "drawing", e); problem = e.message ?: e.toString() } } }

    private fun draw() {
        if (problem != null) { black(); return }
        val sized = newW > 0; if (sized) { stage.resize(newW, newH); newW = 0 }
        // while somebody waits for a picture, as many small jobs as fit between two of them; otherwise one
        val from = System.nanoTime(); val room = if (now == null) 12_000_000L else if (next.get() != null) 5_000_000L else 0L
        do stage.step() while (stage.busy && System.nanoTime() - from < room)
        if (!stage.awake) { black(); return }
        val t = System.nanoTime(); val gone = if (last == 0L) 0f else (t - last) / 1e9f; last = t; val dt = min(gone, .1f)
        if (gone in .001f..0.5f && now != null) { pictures++; seconds += gone; if (gone > .027f) slow++ }
        // another sharpness only comes while a fade is dark: nobody sees the picture change its size
        if (refit && move == MOVE_FADE && age >= OUT) { refit = false; refitAt = t; post { fit() } }
        if (refitAt != 0L) { if (sized) { refitAt = 0L; blind = 3 } else if (t - refitAt < 500_000_000L) { black(); return } else refitAt = 0L }
        if (blind > 0) { blind--; black(); return }
        if (!paused) { age += dt; camAge += dt; clock += dt; if (move == MOVE_FADE && age < OUT) { /* the old picture goes dark first */ } }
        lowNow += (low - lowNow) * (1 - exp(-dt * 6)); darkNow += (dark - darkNow) * (1 - exp(-dt * (if (now == null) 3f else 7f)))
        next.get()?.let { n -> if (stage.ready(n.s)) { if (next.compareAndSet(n, null)) cut(n) } else { stage.want(stage.needs(n.s)); if (age > 4f && (age * 10).toInt() % 50 == 0 && !waiting) { waiting = true; Log.i(TAG, "waiting for ${stage.needs(n.s).filter { !stage.has(it) }}") } } }
        val c = now; if (c == null) { black(); return }
        // the voice has its own clock: follow it without jumps
        val v = voice; said = if (!c.voiced) age - .25f else if (v < 0f) (if (said >= 0f) said + (if (paused) 0f else dt) else -1f) else if (said < 0f || abs(v - said) > .15f) v else said + (if (paused) 0f else dt) + (v - said) * .08f
        val look = FilmStage.Finish(lowNow, 1 - darkNow, clock)
        when (move) {
            MOVE_DISSOLVE -> { val k = age / .8f; if (k >= 1) move = 0; stage.frame(age, camAge, said, look, 1, 1 - ease(k)) }
            MOVE_WHIP -> { val k = age / .34f; if (k >= 1) move = 0; stage.frame(age, camAge, said, look, 2, 1 - ease(k)) }
            MOVE_FADE -> { val k = age; if (k >= OUT + .6f) move = 0; if (k < OUT) stage.frame(age, camAge, said, look, 3, ease(k / OUT)) else stage.frame(age, camAge, said, look.copy(look.fade * ease((k - OUT) / .6f))) }
            else -> stage.frame(age, camAge, said, look)
        }
    }
    private var waiting = false

    private fun cut(n: Cut) {
        val first = now == null; waiting = false
        val look = FilmStage.Finish(lowNow, 1f, clock); move = if (first) MOVE_FADE_IN else when (n.tr) { "dissolve" -> MOVE_DISSOLVE; "whip" -> MOVE_WHIP; "fade" -> MOVE_FADE; else -> 0 }
        if (move in MOVE_DISSOLVE..MOVE_FADE) { stage.remember(age, camAge, said, look); if (!stage.remembers) move = 0 }
        if (first) { move = MOVE_FADE; age = OUT } else age = 0f
        if (!stage.goesOn(n.s)) camAge = 0f
        stage.cut(n.s); said = -1f; voice = -1f; now = n; stage.tidy(soon + stage.needs(n.s)); post { onCut(n.id) }
        // too slow for this phone: a little less sharp from the next shot on
        if (++shots % 6 == 0 && pictures > 120) { val late = slow / pictures.toFloat(); if (late > .35f && sharpness > .55f) { sharpness = (sharpness - .15f).coerceAtLeast(.55f); prefs.edit().putFloat("sharpness", sharpness).apply(); refit = true }; Log.i(TAG, "$average pictures a second, ${(late * 100).toInt()}% late, sharpness $sharpness, ${stage.w}x${stage.h}"); pictures = 0; seconds = 0.0; slow = 0 }
        if (shots == 1) Log.i(TAG, "first picture ${stage.w}x${stage.h} ${G.glGetString(G.GL_RENDERER)} gl ${G.glGetError()}")
    }

    private companion object { const val TAG = "SteadyFilm"; const val MOVE_DISSOLVE = 1; const val MOVE_WHIP = 2; const val MOVE_FADE = 3; const val MOVE_FADE_IN = 4; const val OUT = .4f; fun ease(a: Float) = Actor.ease(a) }
}
