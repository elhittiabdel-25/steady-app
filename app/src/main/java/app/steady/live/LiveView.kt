package app.steady.live

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30 as G
import android.opengl.GLSurfaceView
import android.util.Log
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/** A WebP picture, unpacked by Android. */
internal class Photo(b: ByteArray) : Dots {
    private val p = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: error("a picture can't be read")
    override val w = p.width; override val h = p.height
    override fun rows(y: Int, n: Int, to: IntArray) = p.getPixels(to, 0, w, 0, y, w, n)
    override fun close() = p.recycle()
}

/**
 * The screen a live scene is played on. Loads in small steps, tries out how fast the phone is and picks the sharpness that stays smooth,
 * then draws whatever the sound is playing.
 * @param still a take and a moment ("call/7.2") to show without playing, for screenshots
 */
class LiveView(ctx: Context, private val names: List<String>, still: String? = null) : GLSurfaceView(ctx), GLSurfaceView.Renderer {
    val stage = Stage3D({ ctx.assets.open(app.steady.data.Lang.file(ctx, "live/$it")) }, ::Photo)
    val sound = LiveSound { ctx.assets.openFd(app.steady.data.Lang.file(ctx, "live/$it")) }
    private val hold = still?.split("/")?.let { it[0] to it[1].toFloat() }

    /** 0..1 while loading; [ready] once it can play; [problem] if this phone can't show it */
    @Volatile var progress = 0f; private set
    @Volatile var ready = false; private set
    @Volatile var problem: String? = null; private set
    /** how dark the bottom of the picture is, for words; and how bright the whole picture is */
    @Volatile var low = .5f
    @Volatile var light = 1f
    /** where the finger has turned the camera, in radians */
    @Volatile var turnX = 0f
    @Volatile var turnY = 0f

    // how smooth it was
    private var pictures = 0; private var seconds = 0.0; private val slow = LongArray(60)
    var sharpness = 1f; private set
    val average: Int get() = if (seconds > 0) (pictures / seconds).toInt() else 0
    /** the slowest moment: pictures a second that all but the worst hundredth reached */
    val slowest: Int get() { val n = slow.sum(); var k = 0L; for (i in slow.indices.reversed()) { k += slow[i]; if (k * 100 >= n) return (500f / (i + .5f)).toInt() }; return average }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(FourSamples())
        preserveEGLContextOnPause = true
        setRenderer(this)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
    private val pace = if (hold == null) Pace(this) else null
    override fun onPause() { pace?.go(false); super.onPause() }
    override fun onResume() { super.onResume(); pace?.go(true) }

    /** Files are read on a thread of their own, again if the phone threw our pictures away while we were in the background. */
    private fun fetch() {
        fetched = false
        Thread({ try { stage.read(names); if (hold == null && !sound.has) sound.read(names) { stage.clips.getValue(it).end }; fetched = true } catch (e: Throwable) { Log.e(TAG, "reading", e); problem = e.toString() } }, "LiveLoad").start()
    }

    @Volatile private var fetched = false
    private var loaded = false; private var tries = 0; private var spent = 0L; private var last = 0L; private var lx = 0f; private var ly = 0f; private var fade = 0f; private var dark = .5f; private var shown = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); fit(w, h) }
    private fun fit(w: Int, h: Int) { if (w > 0 && h > 0) { val k = min(1f, 1080f / w) * sharpness; holder.setFixedSize((w * k).toInt(), (h * k).toInt()) } }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { loaded = false; stage.begin(names); fetch() }
    // the interface stands still until the first picture after a change of size is there: that one must cost nothing
    private var newW = 0; private var newH = 0; private var calm = 0
    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { newW = w; newH = h; calm = if (loaded) 0 else 2 }
    private fun black() { G.glBindFramebuffer(G.GL_FRAMEBUFFER, 0); G.glClearColor(0f, 0f, 0f, 1f); G.glClear(G.GL_COLOR_BUFFER_BIT) }

    override fun onDrawFrame(gl: GL10?) {
        try { draw() } catch (e: Throwable) { if (problem == null) { Log.e(TAG, "drawing", e); problem = e.message ?: e.toString() } }
    }

    private fun draw() {
        if (problem != null) return
        if (calm > 0) { calm--; black(); return }
        if (newW > 0) { stage.resize(newW, newH); newW = 0 }
        if (!loaded) {
            black()
            loaded = stage.step() and fetched; progress = stage.ready * .95f
            if (loaded) { stage.forget(); val e = G.glGetError(); if (e != 0) Log.w(TAG, "GL error $e while loading") }
            return
        }
        hold?.let { (k, t) ->
            stage.frame(stage.clips.getValue(k), t, low = low); ready = true
            if (!shown) { shown = true; Log.i(TAG, "shown $k $t ${stage.w}x${stage.h} gl ${G.glGetError()} ${G.glGetString(G.GL_RENDERER)}"); post { renderMode = RENDERMODE_WHEN_DIRTY } }
            return
        }
        // the heaviest moments, drawn a few times behind the title: how sharp can the picture be and still move smoothly?
        if (tries < TRIES) {
            val t0 = System.nanoTime(); stage.frame(stage.clips.getValue("call"), if (tries % 2 == 0) 12.4f else 7.2f); G.glReadPixels(0, 0, 1, 1, G.GL_RGBA, G.GL_UNSIGNED_BYTE, one); if (tries >= TRIES / 3) spent += System.nanoTime() - t0
            if (++tries == TRIES) {
                val ms = spent / 1e6f / (TRIES - TRIES / 3); val s = sqrt(BUDGET / ms).coerceIn(.5f, 1f); sharpness = if (s > .93f) 1f else (s * 20).toInt() / 20f
                Log.i(TAG, "one picture ${"%.1f".format(ms)} ms at ${stage.w}x${stage.h}, sharpness $sharpness, ${G.glGetString(G.GL_RENDERER)}")
                if (sharpness < 1f) post { fit(width, height) }
                sound.start(); progress = 1f; ready = true
            }
            return
        }
        val now = System.nanoTime(); val gone = if (last == 0L) 0f else (now - last) / 1e9f; last = now
        if (gone > 0f && gone < .5f && sound.name.isNotEmpty()) { pictures++; seconds += gone; slow[(gone * 500).toInt().coerceIn(0, 59)]++ }
        sound.tick(min(gone, .1f))
        val c = stage.clips[sound.name]
        if (c == null) { black(); return }
        val k = 1 - exp(-gone * 10); lx += (turnX - lx) * k; ly += (turnY - ly) * k; dark += (low - dark) * (1 - exp(-gone * 6)); fade += (light - fade) * (1 - exp(-gone * 5))
        stage.frame(c, sound.time, lx, ly, dark, fade)
    }

    private val one: java.nio.ByteBuffer = java.nio.ByteBuffer.allocateDirect(4)
    fun freshCount() { pictures = 0; seconds = 0.0; slow.fill(0) }
    fun close() { pace?.stop(); sound.release() }

    private companion object { const val TAG = "SteadyLive"; const val TRIES = 12; const val BUDGET = 12.5f }
}

/** Four samples for every dot make the ink lines smooth; fewer if the phone can't. */
internal class FourSamples : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, d: EGLDisplay): EGLConfig {
        for (depth in intArrayOf(24, 16)) for (s in intArrayOf(4, 2, 0)) {
            val want = intArrayOf(EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_SAMPLE_BUFFERS, if (s > 0) 1 else 0, EGL10.EGL_SAMPLES, s, EGL10.EGL_NONE)
            val out = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            if (egl.eglChooseConfig(d, want, out, 1, n) && n[0] > 0) out[0]?.let { return it }
        }
        error("no OpenGL ES 3 screen")
    }
}
