package app.steady.live

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Walking about in a painted place. Places are fractions of the painting: [u] from its left edge, [y] from its top (where the feet are).
 * The interface sets [stickX], [stickY] or [goal]; the drawing thread moves the walker and the camera and says what part of the painting is on the screen.
 * @param floor how far back you can walk: u, y, u, y... from left to right
 */
class Walk(val who: String, private val floor: FloatArray, @Volatile var u: Float, @Volatile var y: Float, private val others: Map<String, FloatArray> = emptyMap(), private val front: Float = .955f) {
    @Volatile var stickX = 0f; @Volatile var stickY = 0f
    /** somewhere to go by itself */
    @Volatile var goal: FloatArray? = null
    @Volatile var left = 0f; private set
    @Volatile var top = 0f; @Volatile var wide = .25f; @Volatile var high = .92f; @Volatile var horizon = .5f; @Volatile var feet = .9f
    @Volatile var going = 0f; private set
    @Volatile var gait = 0f; private set
    private var turn = 0f; private var begun = false; private var stuck = 0f

    fun back(x: Float): Float { var i = 0; while (i < floor.size / 2 - 2 && floor[i * 2 + 2] < x) i++; val a = floor[i * 2]; val b = floor[i * 2 + 2]; val k = ((x - a) / (b - a)).coerceIn(0f, 1f); return floor[i * 2 + 1] * (1 - k) + floor[i * 2 + 3] * k }
    fun at(w: String): Pair<Float, Float> = others[w]?.let { it[0] to it[1] } ?: (u to y)
    /** others look at you when you come near */
    fun turnOf(w: String): Float = if (w == who) turn else others[w]?.let { o -> val dx = (u - o[0]) * 3.2f; val dy = (y - o[1]) * 4f; if (sqrt(dx * dx + dy * dy) < .55f) atan2(dx, dy + .25f).coerceIn(-1.2f, 1.2f) else o.getOrElse(2) { 0f } } ?: 0f

    /** @param unit how much of the painting's width one unit (10 cm) is, at the front */
    fun step(dt: Float, unit: Float) {
        var sx = stickX; var sy = stickY; val g = goal
        val depth = ((y - horizon) / (feet - horizon)).coerceIn(.2f, 1.3f)
        if (abs(sx) + abs(sy) > .05f) goal = null
        else if (g != null) {
            val dx = (g[0] - u) / (unit * depth); val dy = (g[1] - y) / (feet - horizon) * 52f; val d = sqrt(dx * dx + dy * dy); val n = if (d < 6f) .55f else 1f
            if (d < (if (others.values.any { abs(it[0] - g[0]) + abs(it[1] - g[1]) < .01f }) ROOM + .3f else 1.2f) || stuck > .5f) { goal = null; stuck = 0f } else { sx = dx / d * n; sy = dy / d * n }
        }
        val m = min(1f, sqrt(sx * sx + sy * sy)); going += ((if (m > .05f) .35f + .65f * m else 0f) - going) * (1 - exp(-dt * 9))
        if (m > .05f) {
            val v = SPEED * dt; val u0 = u; val y0 = y
            u = (u + sx * v * unit * depth).coerceIn(.03f, .97f); if (y < back(u) - .012f && y < y0 + .001f && back(u) > back(u0)) { u = u0 }
            // further away, the same step is a smaller one in the picture
            y = (y + sy * v / 52f * depth * depth * (feet - horizon) * 1.35f).coerceIn(back(u), front)
            for (o in others.values) { val dx = (u - o[0]) / (unit * depth); val dz = (y - o[1]) / (feet - horizon) * 52f / (depth * depth); val d = sqrt(dx * dx + dz * dz); if (d < ROOM) { u = o[0] + (if (d < .01f) ROOM else dx / d * ROOM) * unit * depth; y = (o[1] + (if (d < .01f) 0f else dz / d * ROOM) / 52f * depth * depth * (feet - horizon)).coerceIn(back(u), front) } }   // nobody walks through anybody
            stuck = if (abs(u - u0) + abs(y - y0) < 1e-5f) stuck + dt else 0f
            val a = atan2(sx, sy * 1.1f); var d = a - turn; while (d > PI) d -= 2 * PI.toFloat(); while (d < -PI) d += 2 * PI.toFloat(); turn += d * (1 - exp(-dt * 9))
            gait += v * m * 2 * PI.toFloat() / 13.5f
        } else { gait += (Math.round(gait / PI) * PI.toFloat() - gait) * (1 - exp(-dt * 8)); turn += ((turn * .45f) - turn) * (1 - exp(-dt * 1.6f)) }
        val aim = (u - wide / 2 + sin(turn) * wide * .10f * going).coerceIn(0f, 1 - wide); left = if (!begun) aim else left + (aim - left) * (1 - exp(-dt * 3.2f)); begun = true
    }
    private fun sin(a: Float) = kotlin.math.sin(a)
    private companion object { const val SPEED = 11.5f; const val ROOM = 6.2f }
}
