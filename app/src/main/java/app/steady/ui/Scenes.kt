package app.steady.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.Lesson
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/*
 * Per-card storyboards: a short scene in beats that acts out the card's idea.
 * Cards without a storyboard fall back to their category art.
 */

internal class Beat(val ms: Int, val caption: String)

/** draw(beat, p, t, tm): p is 0..1 progress inside the current beat; t is seconds since the loop started. */
internal class Story(val beats: List<Beat>, val draw: DrawScope.(Int, Float, Float, TextMeasurer) -> Unit) {
    val total = beats.sumOf { it.ms }
    fun locate(ms: Float): Pair<Int, Float> {
        var acc = 0f
        beats.forEachIndexed { i, b ->
            if (ms < acc + b.ms) return i to ((ms - acc) / b.ms).coerceIn(0f, 1f)
            acc += b.ms
        }
        return beats.lastIndex to 1f
    }
}

/** Four (or more) captions, about 3 seconds each; the last beat lingers a little longer. */
internal fun scene(vararg caps: String, draw: DrawScope.(Int, Float, Float, TextMeasurer) -> Unit) =
    Story(caps.mapIndexed { i, c -> Beat(if (i == caps.lastIndex) 3400 else 2900, c) }, draw)

private val STORIES: Map<Int, Story> by lazy {
    mapOf(
        1 to sc1, 2 to sc2, 3 to sc3, 4 to sc4, 5 to sc5, 6 to sc6, 7 to likingGap, 8 to sc8,
        9 to sc9, 10 to sc10, 11 to sc11, 12 to sc12, 13 to sc13, 14 to sc14, 15 to sc15, 16 to sc16,
        17 to sc17, 18 to sc18, 19 to sc19, 20 to till, 21 to sc21, 22 to sc22, 23 to sc23,
        24 to sc24, 25 to sc25, 26 to sc26, 27 to sc27, 28 to sc28, 29 to sc29, 30 to sc30,
        31 to sc31, 32 to sc32, 33 to sc33, 34 to redChart, 35 to sc35, 36 to sc36, 37 to sc37,
        38 to sc38, 39 to sc39, 40 to sc40, 41 to sc41, 42 to sc42, 43 to sc43, 44 to sc44,
        45 to sc45, 46 to sc46, 47 to sc47, 48 to sc48, 49 to sc49, 50 to sc50, 51 to sc51, 52 to sc52,
        53 to sc53, 54 to sc54, 55 to sc55, 56 to sc56, 57 to sc57, 58 to sc58, 59 to sc59, 60 to sc60,
    )
}

fun hasScene(id: Int) = STORIES.containsKey(id)

@Composable
fun CardScene(l: Lesson, modifier: Modifier = Modifier, captions: Boolean = true) {
    val story = STORIES[l.id]
    if (story == null) {
        CategoryArt(l.cat, modifier)
        return
    }
    val tm = rememberTextMeasurer()
    val clock by rememberInfiniteTransition(label = "scene").animateFloat(
        initialValue = 0f, targetValue = story.total.toFloat(),
        animationSpec = infiniteRepeatable(tween(story.total, easing = LinearEasing), RepeatMode.Restart),
        label = "clock",
    )
    val beat by remember(story) { derivedStateOf { story.locate(clock).first } }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val (b, p) = story.locate(clock)
            story.draw(this, b, p, clock / 1000f, tm)
        }
        if (captions) {
            Text(
                story.beats[beat].caption, color = Pal.text, fontSize = 14.sp, lineHeight = 19.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(42.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- kit

internal val kGrey = Color(0xFF5B6875)
internal val kLine = Color(0xFF26303A)
internal val kSlate = Color(0xFF3A434D)
internal val kTeal = Color(0xFF5DCAA5)
internal val kTealDark = Color(0xFF1D6E56)
internal val kRed = Color(0xFFE24B4A)
internal val kGreen = Color(0xFF639922)
internal val kPaper = Color(0xFFE8ECEF)
internal val kMint = Color(0xFFE1F5EE)
internal val kPink = Color(0xFFD4537E)
internal val kPurple = Color(0xFF7F77DD)
internal val kYellow = Color(0xFFEF9F27)
internal val kBlue = Color(0xFF378ADD)
internal val kSoft = Color(0xFFCFD6DD)
internal const val PIf = 3.1415927f

internal fun ease(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3 - 2 * c) }
internal fun appear(p: Float, len: Float = 0.25f) = ease(p / len)
internal fun bob(t: Float, phase: Float = 0f) = sin(2 * PIf * (t * 0.8f + phase))
internal fun lerp(a: Float, b: Float, x: Float) = a + (b - a) * x

/** Unit: 1/140 of the scene height. */
internal val DrawScope.u: Float get() = size.height / 140f
internal fun DrawScope.fx(f: Float) = size.width * f

internal fun DrawScope.ground(fy: Float = 0.84f): Float {
    val b = size.height * fy
    drawLine(kLine, Offset(0f, b), Offset(size.width, b), strokeWidth = 2f * u)
    return b
}

/** A simple figure standing on y = base. Head down when [sad]. */
internal fun DrawScope.fig(cx: Float, base: Float, s: Float, color: Color, alpha: Float = 1f, sad: Boolean = false) {
    val c = color.copy(alpha = color.alpha * alpha)
    drawRoundRect(c, topLeft = Offset(cx - 11f * s, base - 26f * s), size = Size(22f * s, 26f * s), cornerRadius = CornerRadius(9f * s))
    val headY = base - (if (sad) 30f else 35f) * s
    drawCircle(c, radius = 8.5f * s, center = Offset(cx + (if (sad) 3f * s else 0f), headY))
}

/** Figure at fraction [f] of the width; returns the head center. */
internal fun DrawScope.man(f: Float, base: Float, color: Color, k: Float = 1.4f, alpha: Float = 1f, sad: Boolean = false, dx: Float = 0f, dy: Float = 0f): Offset {
    val cx = fx(f) + dx
    fig(cx, base + dy, u * k, color, alpha, sad)
    return Offset(cx + (if (sad) 3f * u * k else 0f), base + dy - (if (sad) 30f else 35f) * u * k)
}

internal fun DrawScope.label(tm: TextMeasurer, text: String, center: Offset, color: Color, sizeSp: Float = 12f, maxW: Float = size.width * 0.42f, bold: Boolean = false, alpha: Float = 1f) {
    if (alpha <= 0.01f) return
    val r = tm.measure(
        text,
        TextStyle(color = color.copy(alpha = alpha), fontSize = sizeSp.sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal, textAlign = TextAlign.Center),
        constraints = Constraints(maxWidth = maxW.toInt().coerceAtLeast(1)),
    )
    drawText(r, topLeft = Offset(center.x - r.size.width / 2f, center.y - r.size.height / 2f))
}

/** Thought bubble above a head at (hx, hy). */
internal fun DrawScope.thought(tm: TextMeasurer, text: String, hx: Float, hy: Float, bubbleCx: Float, s: Float, fill: Color, textColor: Color, alpha: Float, wide: Float = 0.44f) {
    if (alpha <= 0.01f) return
    val f = fill.copy(alpha = alpha)
    drawCircle(f, 3f * s, Offset(lerp(hx, bubbleCx, 0.2f), hy - 14f * s))
    drawCircle(f, 5f * s, Offset(lerp(hx, bubbleCx, 0.45f), hy - 24f * s))
    val w = size.width * wide
    val h = 30f * s
    drawRoundRect(f, topLeft = Offset(bubbleCx - w / 2, hy - 34f * s - h), size = Size(w, h), cornerRadius = CornerRadius(14f * s))
    label(tm, text, Offset(bubbleCx, hy - 34f * s - h / 2), textColor, 12f, w - 12f * s, alpha = alpha)
}

/** Fearful thought (grey) or the reality (teal). */
internal fun DrawScope.think(tm: TextMeasurer, text: String, head: Offset, bubbleF: Float, real: Boolean, a: Float, wide: Float = 0.44f) =
    thought(tm, text, head.x, head.y, fx(bubbleF), u, if (real) kTealDark else kSlate, if (real) kMint else kPaper, a, wide)

/** Speech bubble with a tail pointing at the speaker's head. */
internal fun DrawScope.say(tm: TextMeasurer, text: String, head: Offset, bubbleF: Float, a: Float, fill: Color = kPaper, ink: Color = Pal.ink, wide: Float = 0.5f, lift: Float = 18f) {
    if (a <= 0.01f) return
    val w = size.width * wide
    val h = 30f * u
    val cx = fx(bubbleF)
    val top = head.y - lift * u - h
    val f = fill.copy(alpha = a)
    drawRoundRect(f, Offset(cx - w / 2, top), Size(w, h), CornerRadius(10f * u))
    val tail = Path().apply {
        moveTo(lerp(cx, head.x, 0.5f) - 6f * u, top + h - 1f)
        lineTo(lerp(cx, head.x, 0.5f) + 6f * u, top + h - 1f)
        lineTo(head.x, head.y - 11f * u)
        close()
    }
    drawPath(tail, f)
    label(tm, text, Offset(cx, top + h / 2), ink, 11.5f, w - 10f * u, alpha = a)
}

/** Rounded label block. */
internal fun DrawScope.chip(tm: TextMeasurer, text: String, center: Offset, fill: Color, ink: Color, a: Float, wF: Float = 0.38f, hU: Float = 22f, sp: Float = 11.5f) {
    if (a <= 0.01f) return
    val w = size.width * wF
    val h = hU * u
    drawRoundRect(fill.copy(alpha = a), Offset(center.x - w / 2, center.y - h / 2), Size(w, h), CornerRadius(8f * u))
    label(tm, text, center, ink, sp, w - 8f * u, alpha = a)
}

/** Two comparison bars with labels, e.g. what you expected vs what happened. */
internal fun DrawScope.bars(tm: TextMeasurer, la: String, va: Float, ca: Color, lb: String, vb: Float, cb: Color, grow: Float, y: Float) {
    val x0 = fx(0.06f)
    val full = fx(0.56f)
    listOf(Triple(la, va, ca), Triple(lb, vb, cb)).forEachIndexed { i, (l, v, c) ->
        val yy = y + i * 14f * u
        drawRoundRect(kLine, Offset(x0, yy), Size(full, 8f * u), CornerRadius(4f * u))
        drawRoundRect(c, Offset(x0, yy), Size(full * v * grow, 8f * u), CornerRadius(4f * u))
        label(tm, l, Offset(x0 + full + fx(0.18f), yy + 4f * u), c, 10f, fx(0.34f), alpha = grow)
    }
}

internal fun DrawScope.tick(c: Offset, a: Float, r: Float = 11f) {
    if (a <= 0.01f) return
    drawCircle(kTeal.copy(alpha = a), r * u, c)
    drawLine(Pal.ink.copy(alpha = a), Offset(c.x - 5f * u, c.y), Offset(c.x - 1f * u, c.y + 4f * u), 2.5f * u, StrokeCap.Round)
    drawLine(Pal.ink.copy(alpha = a), Offset(c.x - 1f * u, c.y + 4f * u), Offset(c.x + 6f * u, c.y - 4f * u), 2.5f * u, StrokeCap.Round)
}

internal fun DrawScope.cross(c: Offset, a: Float, r: Float = 9f, color: Color = kRed) {
    if (a <= 0.01f) return
    val col = color.copy(alpha = a)
    drawLine(col, Offset(c.x - r * u, c.y - r * u), Offset(c.x + r * u, c.y + r * u), 3f * u, StrokeCap.Round)
    drawLine(col, Offset(c.x + r * u, c.y - r * u), Offset(c.x - r * u, c.y + r * u), 3f * u, StrokeCap.Round)
}

/** Strike through a horizontal band (for crossing out words). */
internal fun DrawScope.strike(from: Offset, to: Offset, a: Float) {
    if (a <= 0.01f) return
    drawLine(kRed.copy(alpha = a), from, Offset(lerp(from.x, to.x, a), lerp(from.y, to.y, a)), 2.5f * u, StrokeCap.Round)
}

internal fun DrawScope.table(y: Float, f0: Float = 0.1f, f1: Float = 0.9f) =
    drawRoundRect(kSlate, Offset(fx(f0), y), Size(fx(f1 - f0), 8f * u), CornerRadius(4f * u))

internal fun DrawScope.desk(base: Float, f0: Float, f1: Float) =
    drawRoundRect(kSlate, Offset(fx(f0), base - 30f * u), Size(fx(f1 - f0), 30f * u), CornerRadius(4f * u))

internal fun DrawScope.heart(c: Offset, r: Float, col: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y + r)
        cubicTo(c.x - r * 1.6f, c.y - r * 0.2f, c.x - r * 0.6f, c.y - r * 1.4f, c.x, c.y - r * 0.5f)
        cubicTo(c.x + r * 0.6f, c.y - r * 1.4f, c.x + r * 1.6f, c.y - r * 0.2f, c.x, c.y + r)
        close()
    }
    drawPath(p, col)
}

/** The fear, drawn as a little grey creature that grows or shrinks. */
internal fun DrawScope.blob(c: Offset, r: Float, a: Float = 1f) {
    if (a <= 0.01f || r <= 0f) return
    drawCircle(Color(0xFF6B5B7A).copy(alpha = a), r, c)
    drawCircle(kPaper.copy(alpha = a), r * 0.16f, Offset(c.x - r * 0.32f, c.y - r * 0.15f))
    drawCircle(kPaper.copy(alpha = a), r * 0.16f, Offset(c.x + r * 0.32f, c.y - r * 0.15f))
}

internal fun DrawScope.arrow(from: Offset, to: Offset, col: Color, a: Float = 1f, w: Float = 2.5f) {
    if (a <= 0.01f) return
    val c = col.copy(alpha = a)
    drawLine(c, from, to, w * u, StrokeCap.Round)
    val ang = atan2(to.y - from.y, to.x - from.x)
    val l = 7f * u
    drawLine(c, to, Offset(to.x - l * cos(ang - 0.5f), to.y - l * sin(ang - 0.5f)), w * u, StrokeCap.Round)
    drawLine(c, to, Offset(to.x - l * cos(ang + 0.5f), to.y - l * sin(ang + 0.5f)), w * u, StrokeCap.Round)
}

internal fun DrawScope.paper(topLeft: Offset, w: Float, h: Float, a: Float = 1f, lines: Int = 3, mark: Color? = null) {
    if (a <= 0.01f) return
    drawRoundRect(kPaper.copy(alpha = a), topLeft, Size(w, h), CornerRadius(3f * u))
    for (i in 0 until lines) {
        val y = topLeft.y + h * (0.25f + i * 0.22f)
        val col = if (mark != null && i == 1) mark else kSoft
        drawLine(col.copy(alpha = a), Offset(topLeft.x + w * 0.15f, y), Offset(topLeft.x + w * (if (i == lines - 1) 0.6f else 0.85f), y), 2f * u)
    }
}

internal fun DrawScope.clockFace(c: Offset, r: Float, frac: Float, a: Float = 1f) {
    if (a <= 0.01f) return
    drawCircle(kPaper.copy(alpha = a), r, c, style = Stroke(2.5f * u))
    val ang = 2 * PIf * frac - PIf / 2
    drawLine(kPaper.copy(alpha = a), c, Offset(c.x + r * 0.75f * cos(ang), c.y + r * 0.75f * sin(ang)), 2.5f * u, StrokeCap.Round)
    drawLine(kPaper.copy(alpha = a), c, Offset(c.x, c.y - r * 0.5f), 2.5f * u, StrokeCap.Round)
}

internal fun DrawScope.phone(c: Offset, a: Float = 1f, shake: Float = 0f) {
    if (a <= 0.01f) return
    val x = c.x + shake
    drawRoundRect(kPaper.copy(alpha = a), Offset(x - 11f * u, c.y - 20f * u), Size(22f * u, 40f * u), CornerRadius(5f * u))
    drawRoundRect(Pal.ink.copy(alpha = a), Offset(x - 8f * u, c.y - 15f * u), Size(16f * u, 28f * u), CornerRadius(2f * u))
}

/** Shaking lines beside a head. */
internal fun DrawScope.shakes(head: Offset, a: Float, t: Float) {
    if (a <= 0.01f) return
    val j = sin(t * 30f) * 1.5f * u
    for (side in listOf(-1f, 1f)) for (k in 0..1) {
        val x = head.x + side * (16f + k * 5f) * u + j
        drawLine(kYellow.copy(alpha = a), Offset(x, head.y - 6f * u), Offset(x, head.y + 6f * u), 2f * u, StrokeCap.Round)
    }
}

internal fun DrawScope.dashed(from: Offset, to: Offset, col: Color, a: Float) {
    if (a <= 0.01f) return
    drawLine(col.copy(alpha = a), from, to, 2f * u, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(6f * u, 5f * u)))
}

/** A vertical gauge filled to [v]. */
internal fun DrawScope.gauge(tm: TextMeasurer, x: Float, top: Float, h: Float, v: Float, col: Color, name: String, a: Float = 1f) {
    if (a <= 0.01f) return
    val w = 12f * u
    drawRoundRect(kLine.copy(alpha = a), Offset(x - w / 2, top), Size(w, h), CornerRadius(6f * u))
    val fh = h * v.coerceIn(0f, 1f)
    drawRoundRect(col.copy(alpha = a), Offset(x - w / 2, top + h - fh), Size(w, fh), CornerRadius(6f * u))
    label(tm, name, Offset(x, top + h + 9f * u), col, 9.5f, fx(0.3f), alpha = a)
}

// ---------------------------------------------------------------- card 7: the liking gap

private val likingGap = Story(
    listOf(
        Beat(2600, "You chat with someone new."),
        Beat(2800, "Afterwards, your mind says: they were bored."),
        Beat(2800, "What they actually thought: \"I liked them.\""),
        Beat(3400, "The liking gap: people like you more than you guess."),
    ),
) { beat, p, t, tm ->
    val s = u
    val base = size.height * 0.80f
    val youX = size.width * 0.30f
    val themX = size.width * 0.70f
    drawLine(kLine, Offset(0f, base), Offset(size.width, base), strokeWidth = 2f * s)
    fig(youX, base + bob(t) * 1.2f * s, s * 1.5f, Pal.amber, sad = beat == 1)
    fig(themX, base + bob(t, 0.3f) * 1.2f * s, s * 1.5f, kTeal)
    val headY = base - 52f * s
    if (beat == 0) {
        for (i in 0..2) {
            val on = ((t * 3).toInt() % 3) >= i
            drawCircle(kSoft.copy(alpha = if (on) 0.9f else 0.25f), 3f * s, Offset(size.width * 0.44f + i * 12f * s, headY + 6f * s))
        }
    }
    val yourA = when (beat) { 1 -> appear(p); 2 -> 1f; 3 -> 1f - appear(p, 0.2f) * 0.6f; else -> 0f }
    val theirA = when (beat) { 2 -> appear(p); 3 -> 1f; else -> 0f }
    thought(tm, "They were bored.", youX, headY, size.width * 0.25f, s, kSlate, kPaper, yourA)
    thought(tm, "I really liked them!", themX, headY, size.width * 0.75f, s, kTealDark, kMint, theirA)
    if (beat == 3) {
        val y = base + 12f * s
        val x0 = size.width * 0.12f
        val full = size.width * 0.76f
        val grow = appear(p, 0.5f)
        drawRoundRect(kLine, Offset(x0, y), Size(full, 7f * s), CornerRadius(4f * s))
        drawRoundRect(kTeal, Offset(x0, y), Size(full * 0.82f * grow, 7f * s), CornerRadius(4f * s))
        drawRoundRect(Pal.amber, Offset(x0, y + 10f * s), Size(full * 0.38f * grow, 7f * s), CornerRadius(4f * s))
        label(tm, "their real liking", Offset(x0 + full * 0.82f * grow, y + 3.5f * s), kTeal, 9f, alpha = grow)
    }
}

// ---------------------------------------------------------------- card 20: take your time at the till

private val till = Story(
    listOf(
        Beat(2600, "A queue forms behind you. The urge: rush."),
        Beat(2800, "Rushing is a safety behavior. Things fall, and the fear stays."),
        Beat(3200, "Instead, pack at a normal pace."),
        Beat(3200, "Nobody minded. Next time feels easier."),
    ),
) { beat, p, t, tm ->
    val s = u
    val base = size.height * 0.84f
    drawLine(kLine, Offset(0f, base), Offset(size.width, base), strokeWidth = 2f * s)
    val cx0 = size.width * 0.06f
    val cTop = base - 30f * s
    drawRoundRect(kSlate, Offset(cx0, cTop), Size(size.width * 0.42f, 30f * s), CornerRadius(4f * s))
    val youX = size.width * 0.56f
    val jitter = if (beat <= 1) sin(t * 40f) * 1.5f * s else 0f
    fig(youX + jitter, base, s * 1.5f, Pal.amber)
    val bagX = size.width * 0.38f
    drawRoundRect(Color(0xFFBFA27A), Offset(bagX, cTop - 22f * s), Size(22f * s, 22f * s), CornerRadius(3f * s))
    for (i in 0..2) {
        val qx = size.width * (0.72f + i * 0.1f)
        val impatient = beat == 0 && i == 0
        fig(qx + (if (impatient) bob(t * 3f) * 1.5f * s else 0f), base, s * 1.25f, kGrey, alpha = 0.9f)
    }
    if (beat == 0) label(tm, "!", Offset(youX + 16f * s, base - 64f * s), kRed, 16f, bold = true, alpha = appear(p))
    val colors = listOf(kTeal, kPink, kPurple, kYellow)
    val startX = cx0 + 10f * s
    val endX = bagX + 11f * s
    colors.forEachIndexed { i, col ->
        val (x, y, show) = when (beat) {
            0 -> Triple(startX + i * 14f * s, cTop - 6f * s, true)
            1 -> {
                val q = ((p * 1.6f) - i * 0.15f).coerceIn(0f, 1f)
                if (i == 3) Triple(lerp(startX + i * 14f * s, bagX - 8f * s, q), lerp(cTop - 6f * s, base - 5f * s, ease(q)), true)
                else Triple(lerp(startX + i * 14f * s, endX, q), cTop - 6f * s - sin(q * PIf) * 18f * s, q < 1f)
            }
            2 -> {
                val q = ((p * 1.2f) - i * 0.22f).coerceIn(0f, 1f)
                Triple(lerp(startX + i * 14f * s, endX, ease(q)), cTop - 6f * s - sin(ease(q) * PIf) * 10f * s, q < 1f)
            }
            else -> Triple(endX, cTop - 6f * s, false)
        }
        if (show) drawRoundRect(col, Offset(x - 5f * s, y - 5f * s), Size(10f * s, 10f * s), CornerRadius(2f * s))
    }
    if (beat == 3) tick(Offset(youX, base - 72f * s), appear(p))
}

// ---------------------------------------------------------------- card 34: the red chart (Ford, 2006)

private val redChart = Story(
    listOf(
        Beat(2800, "Every status chart says green, yet the company is losing billions."),
        Beat(2800, "One manager shows the first red. He expects to be fired."),
        Beat(2800, "The boss claps: \"Who can help?\""),
        Beat(3400, "Kindness after a failure brings honesty and effort back."),
    ),
) { beat, p, t, tm ->
    val s = u
    val base = size.height * 0.86f
    val bx = size.width * 0.30f
    val by = size.height * 0.06f
    val bw = size.width * 0.40f
    val bh = 52f * s
    drawRoundRect(kLine, Offset(bx, by), Size(bw, bh), CornerRadius(6f * s))
    for (r in 0 until 4) {
        val y = by + 8f * s + r * 11f * s
        drawRoundRect(kSlate, Offset(bx + 22f * s, y + 2f * s), Size(bw - 32f * s, 5f * s), CornerRadius(2f * s))
        val col = when {
            r == 1 && beat >= 1 -> if (beat == 3 && p > 0.7f) kYellow else kRed
            r == 3 && beat == 3 && p > 0.35f -> kYellow
            else -> kGreen
        }
        val pulse = if (r == 1 && beat == 1) 1f + 0.25f * sin(t * 8f) else 1f
        drawCircle(col, 4f * s * pulse, Offset(bx + 12f * s, y + 4.5f * s))
    }
    drawRoundRect(kSlate, Offset(size.width * 0.1f, base - 10f * s), Size(size.width * 0.8f, 8f * s), CornerRadius(4f * s))
    val xs = listOf(0.18f, 0.36f, 0.64f, 0.82f)
    val presenter = 1
    val boss = 3
    xs.forEachIndexed { i, f ->
        var x = size.width * f
        val color = when (i) { presenter -> Pal.amber; boss -> kTeal; else -> kGrey }
        if (beat == 3 && i != presenter && i != boss) x = lerp(x, size.width * xs[presenter] + (if (i == 0) -28f else 28f) * s, ease(p) * 0.6f)
        if (beat == 3 && i == boss) x = lerp(x, size.width * 0.58f, ease(p) * 0.6f)
        fig(x, base - 10f * s, s * 1.3f, color, sad = i == presenter && (beat == 1 || (beat == 2 && p < 0.4f)))
    }
    val bossX = size.width * xs[boss]
    val bossHead = base - 10f * s - 46f * s
    if (beat == 1) label(tm, "...", Offset(size.width * xs[presenter], bossHead - 8f * s), kGrey, 14f, alpha = appear(p))
    if (beat == 2) {
        val clap = (sin(t * 14f) + 1f) / 2f
        for (k in -1..1) {
            val a = appear(p) * (0.4f + 0.6f * clap)
            drawLine(kTeal.copy(alpha = a), Offset(bossX + k * 8f * s, bossHead - 4f * s), Offset(bossX + k * 11f * s, bossHead - 12f * s), 2f * s, StrokeCap.Round)
        }
        val a = appear((p - 0.3f) / 0.7f)
        if (a > 0f) {
            val w = 84f * s
            drawRoundRect(kTealDark.copy(alpha = a), Offset(bossX - w * 0.75f, bossHead - 40f * s), Size(w, 22f * s), CornerRadius(10f * s))
            label(tm, "Who can help?", Offset(bossX - w * 0.25f, bossHead - 29f * s), kMint, 11f, alpha = a)
        }
    }
    if (beat == 3) label(tm, "honest reports", Offset(bx + bw / 2, by + bh + 9f * s), Pal.amber, 10f, alpha = appear(p, 0.4f))
}
