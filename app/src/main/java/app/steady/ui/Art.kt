package app.steady.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val Figure = Color(0xFF5B6875)

/** One gently animated illustration per category, drawn in code. */
@Composable
fun CategoryArt(cat: String, modifier: Modifier = Modifier, animate: Boolean = true) {
    val t by rememberInfiniteTransition(label = "art").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )
    val time = if (animate) t else 0.25f
    Canvas(modifier) {
        when (cat) {
            "fear" -> spotlight(time)
            "work" -> meeting(time)
            "everyday" -> counter(time)
            "criticism" -> arrows(time)
            "failure" -> stairs(time)
            "pressure" -> heartbeat(time)
            "authority" -> voice(time)
            else -> myth(time)
        }
    }
}

private fun wave(t: Float, speed: Int = 1) = sin(2 * PI * t * speed).toFloat()

private fun DrawScope.person(cx: Float, base: Float, s: Float, color: Color) {
    drawCircle(color, radius = 9f * s, center = Offset(cx, base - 28f * s))
    drawRoundRect(color, topLeft = Offset(cx - 13f * s, base - 17f * s), size = Size(26f * s, 17f * s), cornerRadius = CornerRadius(7f * s))
}

/** A spotlight on you, while the audience looks elsewhere. */
private fun DrawScope.spotlight(t: Float) {
    val s = size.height / 120f
    val cx = size.width / 2 + wave(t) * 10f * s
    val base = size.height * 0.95f
    val cone = Path().apply {
        moveTo(size.width / 2, 0f); lineTo(cx - 55f * s, base); lineTo(cx + 55f * s, base); close()
    }
    drawPath(cone, Pal.amber.copy(alpha = 0.14f))
    person(cx, base, 1.4f * s, Pal.amber)
    val heads = listOf(0.1f, 0.22f, 0.78f, 0.9f)
    heads.forEachIndexed { i, x -> person(size.width * x + wave(t + i * 0.2f) * 2f * s, base, s, Figure) }
}

/** A meeting table: a speech bubble grows above you. */
private fun DrawScope.meeting(t: Float) {
    val s = size.height / 120f
    val base = size.height * 0.78f
    drawRoundRect(Pal.line, topLeft = Offset(size.width * 0.12f, base), size = Size(size.width * 0.76f, 10f * s), cornerRadius = CornerRadius(5f * s))
    val xs = listOf(0.25f, 0.5f, 0.75f)
    xs.forEachIndexed { i, x -> person(size.width * x, base, 1.1f * s, if (i == 1) Pal.amber else Figure) }
    val grow = (abs(wave(t)) * 0.4f + 0.6f)
    val bx = size.width * 0.5f
    val by = base - 62f * s
    drawRoundRect(Pal.amber.copy(alpha = 0.2f), topLeft = Offset(bx - 34f * s * grow, by - 16f * s * grow), size = Size(68f * s * grow, 32f * s * grow), cornerRadius = CornerRadius(12f * s))
    for (k in 0..2) drawCircle(Pal.amberSoft, radius = 3.5f * s, center = Offset(bx - 12f * s + k * 12f * s, by))
}

/** A counter: you, the person serving, three dots of conversation. */
private fun DrawScope.counter(t: Float) {
    val s = size.height / 120f
    val base = size.height * 0.8f
    drawRect(Pal.line, topLeft = Offset(size.width * 0.45f, base - 30f * s), size = Size(size.width * 0.45f, 30f * s + 6f * s))
    person(size.width * 0.32f, base + 6f * s, 1.3f * s, Pal.amber)
    person(size.width * 0.7f, base - 30f * s, 1.1f * s, Pal.teal)
    for (k in 0..2) {
        val a = ((t * 3 - k * 0.3f) % 1f).coerceIn(0f, 1f)
        drawCircle(Pal.amberSoft.copy(alpha = 0.3f + 0.7f * a), radius = 4f * s, center = Offset(size.width * (0.44f + k * 0.06f), base - 60f * s))
    }
}

/** Arrows of criticism slow down and become questions (dots) before they reach you. */
private fun DrawScope.arrows(t: Float) {
    val s = size.height / 120f
    val cx = size.width * 0.72f
    val base = size.height * 0.9f
    person(cx, base, 1.4f * s, Pal.amber)
    for (k in 0..2) {
        val p = (t + k / 3f) % 1f
        val x = size.width * 0.08f + p * (cx - size.width * 0.08f - 50f * s)
        val y = base - 40f * s + (k - 1) * 22f * s
        if (p < 0.7f) {
            drawLine(Figure, Offset(x - 26f * s, y), Offset(x, y), strokeWidth = 4f * s, cap = StrokeCap.Round)
            drawLine(Figure, Offset(x, y), Offset(x - 8f * s, y - 6f * s), strokeWidth = 4f * s, cap = StrokeCap.Round)
            drawLine(Figure, Offset(x, y), Offset(x - 8f * s, y + 6f * s), strokeWidth = 4f * s, cap = StrokeCap.Round)
        } else {
            drawCircle(Pal.teal, radius = 4f * s, center = Offset(x, y))
        }
    }
}

/** Steps: you climb, slip back one step, and climb again. */
private fun DrawScope.stairs(t: Float) {
    val s = size.height / 120f
    val steps = 5
    val w = size.width * 0.7f / steps
    val h = size.height * 0.6f / steps
    val left = size.width * 0.15f
    val bottom = size.height * 0.95f
    for (i in 0 until steps) {
        drawRect(Pal.line, topLeft = Offset(left + i * w, bottom - (i + 1) * h), size = Size(w, (i + 1) * h))
    }
    val path = listOf(0, 1, 2, 1, 2, 3, 4)
    val pos = t * (path.size - 1)
    val a = path[pos.toInt().coerceAtMost(path.size - 2)]
    val b = path[(pos.toInt() + 1).coerceAtMost(path.size - 1)]
    val f = pos - pos.toInt()
    val step = a + (b - a) * f
    person(left + step * w + w / 2, bottom - (step + 1) * h, 1.1f * s, Pal.amber)
}

/** A racing heartbeat that settles into a calm wave, and back. */
private fun DrawScope.heartbeat(t: Float) {
    val s = size.height / 120f
    val mid = size.height / 2
    val calm = (wave(t) + 1) / 2
    val path = Path()
    val n = 80
    for (i in 0..n) {
        val x = size.width * i / n
        val ph = (i.toFloat() / n + t) * 6f
        val spike = if ((ph % 1f) in 0.45f..0.55f) 1f else 0f
        val y = mid - (spike * 38f * (1 - calm) + sin(ph * 2 * PI).toFloat() * 10f * calm) * s
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(path, Pal.amber, style = Stroke(width = 3.5f * s, cap = StrokeCap.Round))
}

/** Your voice carries: rings widen from you. */
private fun DrawScope.voice(t: Float) {
    val s = size.height / 120f
    val cx = size.width * 0.3f
    val base = size.height * 0.9f
    person(cx, base, 1.5f * s, Pal.amber)
    for (k in 0..2) {
        val p = (t + k / 3f) % 1f
        drawCircle(Pal.teal.copy(alpha = 0.7f * (1 - p)), radius = (20f + p * 90f) * s, center = Offset(cx, base - 42f * s), style = Stroke(width = 2.5f * s))
    }
    listOf(0.7f, 0.82f).forEach { person(size.width * it, base, s, Figure) }
}

/** A popular claim, crossed out, then replaced by a tick. */
private fun DrawScope.myth(t: Float) {
    val s = size.height / 120f
    val cx = size.width / 2
    val cy = size.height / 2
    drawRoundRect(Pal.line, topLeft = Offset(cx - 70f * s, cy - 32f * s), size = Size(140f * s, 64f * s), cornerRadius = CornerRadius(16f * s))
    for (k in 0..2) drawLine(Figure, Offset(cx - 50f * s, cy - 14f * s + k * 14f * s), Offset(cx + 50f * s - k * 18f * s, cy - 14f * s + k * 14f * s), strokeWidth = 4f * s, cap = StrokeCap.Round)
    val p = ((t * 2) % 1f)
    if (p < 0.5f) {
        val q = (p / 0.5f).coerceIn(0f, 1f)
        drawLine(Pal.amber, Offset(cx - 60f * s, cy - 28f * s), Offset(cx - 60f * s + 120f * s * q, cy - 28f * s + 56f * s * q), strokeWidth = 5f * s, cap = StrokeCap.Round)
    } else {
        drawLine(Pal.amber, Offset(cx - 60f * s, cy - 28f * s), Offset(cx + 60f * s, cy + 28f * s), strokeWidth = 5f * s, cap = StrokeCap.Round)
        drawCircle(Pal.teal, radius = 16f * s, center = Offset(cx + 78f * s, cy - 30f * s))
        drawLine(Pal.ink, Offset(cx + 70f * s, cy - 30f * s), Offset(cx + 76f * s, cy - 24f * s), strokeWidth = 4f * s, cap = StrokeCap.Round)
        drawLine(Pal.ink, Offset(cx + 76f * s, cy - 24f * s), Offset(cx + 87f * s, cy - 37f * s), strokeWidth = 4f * s, cap = StrokeCap.Round)
    }
}
