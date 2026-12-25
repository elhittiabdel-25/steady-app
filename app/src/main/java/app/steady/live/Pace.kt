package app.steady.live

import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer

/**
 * When the next picture is drawn: at every beat of the screen, but only at every second one if it beats 120 times a second, so that the phone stays cool during a long evening.
 * It counts on a thread of its own: whatever the interface is busy with, the film goes on.
 */
internal class Pace(private val view: GLSurfaceView) : Choreographer.FrameCallback {
    private val thread = HandlerThread("Pace").also { it.start() }; private val clock = Handler(thread.looper)
    // only touched on that thread
    private var on = false; private var last = 0L

    init { view.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY; go(true) }
    fun go(yes: Boolean) { clock.post { if (yes != on) { on = yes; if (yes) Choreographer.getInstance().postFrameCallback(this) else Choreographer.getInstance().removeFrameCallback(this) } } }
    override fun doFrame(t: Long) { if (t - last > 10_500_000L) { last = t; view.requestRender() }; if (on) Choreographer.getInstance().postFrameCallback(this) }
    fun stop() { go(false); thread.quitSafely() }
}
