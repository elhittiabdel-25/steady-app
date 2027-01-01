package app.steady.mind

import app.steady.ui.local
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Comic panels drawn in code. Everything is laid out on a 360 x 225 grid, then scaled to the screen.
 * Characters are half-body, with hair styles, faces and expressions; they blink and breathe a little.
 */

private const val W = 360f
private const val H = 225f
private val INK = Color(0xFF1B1F24)

data class CharLook(
    val skin: Color, val hair: Color, val style: String, val top: Color,
    val collar: Color? = null, val tie: Color? = null, val beard: Boolean = false, val glasses: Boolean = false,
    val cap: Color? = null,
)

val LOOKS = mapOf(
    "you" to CharLook(Color(0xFFB9825B), Color(0xFF1E1A18), "short", Color(0xFF24406B), collar = Color(0xFFE9EDF2), beard = true),
    "christian" to CharLook(Color(0xFFE3B796), Color(0xFF6F6B67), "short", Color(0xFF2E3238), collar = Color(0xFFDDE2E8), glasses = true),
    "salma" to CharLook(Color(0xFFC48E63), Color(0xFF3A2418), "long", Color(0xFF2E8C8C)),
    "bruno" to CharLook(Color(0xFFE9BE9C), Color(0xFF4A3226), "short", Color(0xFF8A2B2B), collar = Color(0xFFF4F4F4)),
    "mehdi" to CharLook(Color(0xFFB07D58), Color(0xFF0F0D0C), "short", Color(0xFF1F1F1F), beard = true),
    "vendor" to CharLook(Color(0xFFA0704C), Color(0xFF9A9590), "cap", Color(0xFF8C6A43), beard = true, cap = Color(0xFFEDE7DA)),
    "ines" to CharLook(Color(0xFFD9A77C), Color(0xFF2B1D16), "long", Color(0xFFE0A23A)),
    "karim" to CharLook(Color(0xFF8F5B3A), Color(0xFF15110F), "curly", Color(0xFF3F7D5A), glasses = true),
    "marc" to CharLook(Color(0xFFEDC7A8), Color(0xFF8E8A86), "bald", Color(0xFF2A2D34), collar = Color(0xFFF4F4F4), tie = Color(0xFF8B2E2E)),
    "yassine" to CharLook(Color(0xFFA8724E), Color(0xFF191512), "short", Color(0xFFB8463C)),
    "mum" to CharLook(Color(0xFFB07A55), Color(0xFF6B4E8C), "scarf", Color(0xFF6B4E8C)),
    "hamza" to CharLook(Color(0xFFB37C55), Color(0xFF17120F), "curly", Color(0xFF5E6B3A), beard = true),
    "farid" to CharLook(Color(0xFFA9744F), Color(0xFF2A211C), "short", Color(0xFFF4F4F2), collar = Color(0xFFE2E2DE)),
    "lea" to CharLook(Color(0xFFF0CDB0), Color(0xFF9C5A2E), "bob", Color(0xFF4A6FA5)),
    "nabil" to CharLook(Color(0xFFC08A62), Color(0xFF1C1612), "short", Color(0xFF7A4FA0)),
    "julien" to CharLook(Color(0xFFF0CFB4), Color(0xFF5A4030), "curly", Color(0xFF3B5B7A), collar = Color(0xFFEDEFF2)),
    "lina" to CharLook(Color(0xFFD4A27A), Color(0xFF231812), "long", Color(0xFF2F7F6F), glasses = true),
    "roux" to CharLook(Color(0xFFF2D2BA), Color(0xFFD9D4CE), "bob", Color(0xFFB0546A)),
    "theo" to CharLook(Color(0xFFE6BE9A), Color(0xFF3A2A20), "cap", Color(0xFF2C2C2C), cap = Color(0xFFD9483B)),
    "karl" to CharLook(Color(0xFFC9946B), Color(0xFF111111), "bald", Color(0xFF3A3A44), collar = Color(0xFFF6F6F6), tie = Color(0xFF2E5C8A)),
    "durand" to CharLook(Color(0xFFE9C4A6), Color(0xFF2B1E16), "cap", Color(0xFF1E2F5C), cap = Color(0xFF1E2F5C), collar = Color(0xFF9FB4D9)),
    "witness" to CharLook(Color(0xFFE3B796), Color(0xFFDADADA), "bald", Color(0xFF6E6250), glasses = true),
    "examiner" to CharLook(Color(0xFFDDB08A), Color(0xFF1A1310), "long", Color(0xFF8C2F39), glasses = true),
    "khadija" to CharLook(Color(0xFFB98257), Color(0xFF3A2A20), "scarf", Color(0xFF2E7D5B)),
    "nadia" to CharLook(Color(0xFFD8A47C), Color(0xFF2A1C14), "long", Color(0xFFB5543C), glasses = false),
    "bennani" to CharLook(Color(0xFFC99A74), Color(0xFF1E1612), "bob", Color(0xFF2B3A55), collar = Color(0xFFF3EFE8), glasses = true),
    "alaoui" to CharLook(Color(0xFFC08A62), Color(0xFF9A9A9A), "short", Color(0xFFF4F4F4), collar = Color(0xFF6E8CA8), glasses = true),
    "sophie" to CharLook(Color(0xFFE8C3A4), Color(0xFFB59A6E), "bob", Color(0xFF1F2A44), collar = Color(0xFFF1F1F1)),
)

/** in the public game every woman wears a hijab, also in the drawings */
private fun lookOf(who: String): CharLook {
    val l = LOOKS[who] ?: LOOKS.getValue("you"); if (!app.steady.data.Hero.on) return l
    val h = app.steady.data.Hero; fun c(t: app.steady.data.Hero.Tone) = Color(t.r.coerceIn(0f, 1f), t.g.coerceIn(0f, 1f), t.b.coerceIn(0f, 1f))
    return when {
        who == "you" -> { val s = h.skins[h.skin]; val k = Color((l.skin.red * s.r).coerceAtMost(1f), (l.skin.green * s.g).coerceAtMost(1f), (l.skin.blue * s.b).coerceAtMost(1f)); if (h.woman) CharLook(k, c(h.scarves[h.scarf]), "scarf", c(h.clothes[h.cloth]), glasses = h.glasses) else l.copy(skin = k, top = c(h.clothes[h.cloth]), glasses = h.glasses) }
        who in People.women && l.style != "scarf" -> l.copy(style = "scarf", hair = if (who == "yassine") Color(0xFF7A9E8E) else l.top.copy(red = l.top.red * .6f + .3f, green = l.top.green * .6f + .3f, blue = l.top.blue * .6f + .3f), beard = false, cap = null)
        else -> l
    }
}

private val EaseOut = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private fun easeOutBack(x: Float): Float { val c1 = 1.70158f; val c3 = c1 + 1; val y = x - 1; return 1 + c3 * y * y * y + c1 * y * y }
private fun prog(v: Float, start: Float, len: Float) = ((v - start) / len).coerceIn(0f, 1f)

/**
 * A comic panel. When [animate] is on, characters walk in, the speech bubble pops up and types itself out,
 * and the camera slowly pushes in towards whoever is talking. [talking] makes that character's mouth move.
 */
@Composable
fun ComicPanel(
    p: ComicFrame, modifier: Modifier = Modifier, animate: Boolean = true, talking: String? = null, autoTalk: Boolean = true, painted: Boolean = false,
    /** Film mode: the camera moves in on [focus], depth between people and background, dust and light. */
    film: Boolean = false, focus: String? = null,
    /** Who was already standing there in the shot before, so they don't walk in again. */
    present: Set<String> = emptySet(),
    /** How the moment feels: "bad" shakes and darkens, "good" warms. */
    mood: String? = null,
) {
    val tm = rememberTextMeasurer()
    val t by rememberInfiniteTransition(label = "comic").animateFloat(
        0f, 60f, infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    // seconds since this panel appeared
    // expressions can change during a conversation without replaying the entrance
    val animKey = listOf(p.bg, p.caption, p.say, p.chars.map { it.who })
    val clock = remember(animKey) { Animatable(if (animate) 0f else 99f) }
    LaunchedEffect(animKey, animate) {
        if (animate) clock.animateTo(30f, tween(30_000, easing = LinearEasing))
    }
    // the camera eases between framings instead of cutting
    val spot = focus?.let { f -> p.chars.firstOrNull { it.who == f } }
    val camZoom by animateFloatAsState(if (spot != null) (if (p.chars.size > 1) 1.42f else 1.24f) else 1f, tween(1100, easing = EaseOut), label = "zoom")
    val camX by animateFloatAsState(spot?.x ?: 0.5f, tween(1100, easing = EaseOut), label = "camx")
    val cam = if (film) Cam(camZoom, camX, present, mood) else null
    Canvas(modifier.fillMaxWidth().aspectRatio(W / H)) {
        val k = size.width / W
        withTransform({ scale(k, k, pivot = Offset.Zero) }) {
            clipRect(0f, 0f, W, H) { drawPanel(p, t, clock.value, talking, autoTalk, tm, k, painted && p.bg != "phone", cam) }
        }
    }
}

private fun shade(c: Color, f: Float) = Color(c.red * f, c.green * f, c.blue * f, c.alpha)
private fun oval(cx: Float, cy: Float, rx: Float, ry: Float) = Rect(cx - rx, cy - ry, cx + rx, cy + ry)

private fun DrawScope.fillStroke(path: Path, color: Color, w: Float = 2f, line: Color = INK) {
    drawPath(path, color)
    drawPath(path, line, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.line(path: Path, w: Float, color: Color = INK) =
    drawPath(path, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun DrawScope.ovalFS(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, w: Float = 2f) =
    fillStroke(Path().apply { addOval(oval(cx, cy, rx, ry)) }, color, w)

private fun DrawScope.rectF(x: Float, y: Float, w: Float, h: Float, color: Color, outline: Boolean = false) {
    drawRect(color, Offset(x, y), Size(w, h))
    if (outline) drawRect(INK, Offset(x, y), Size(w, h), style = Stroke(1.4f))
}

private fun DrawScope.text(tm: TextMeasurer, s: String, x: Float, y: Float, k: Float, sizeU: Float, color: Color, bold: Boolean = false, maxW: Float = W) {
    // measured in screen pixels, drawn inside the scaled grid
    val r = tm.measure(
        local(s), TextStyle(color = color, fontSize = (sizeU * k).toSp(), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal).local(),
        constraints = Constraints(maxWidth = (maxW * k).toInt().coerceAtLeast(1)),
    )
    withTransform({ scale(1f / k, 1f / k, pivot = Offset(x, y)) }) { drawText(r, topLeft = Offset(x, y)) }
}

// ---------------------------------------------------------------- panel

private fun DrawScope.drawPanel(p: ComicFrame, t: Float, c: Float, talking: String?, autoTalk: Boolean, tm: TextMeasurer, k: Float, painted: Boolean = false, cam: Cam? = null) {
    val n = p.chars.size
    // the camera: a slow push-in towards the speaker (or the middle), after everyone has arrived
    val speakerX = p.say?.let { s -> p.chars.firstOrNull { it.who == s.who }?.x } ?: 0.5f
    val push = EaseOut.transform(prog(c, 0.6f, 9f))
    // without anyone to look at, the camera drifts slowly across the place
    val drift = if (cam != null && cam.zoom < 1.01f && p.say == null && p.bg != "phone") 0.25f + 0.5f * push else speakerX
    val px = if (cam == null) speakerX else drift + (cam.x - drift) * ((cam.zoom - 1f) / 0.24f).coerceIn(0f, 1f)
    // a bad moment: a short, sharp shake
    val jolt = if (cam?.mood == "bad") (1f - prog(c, 0.75f, 0.6f)) * (if (c > 0.75f) 1f else 0f) else 0f
    val zoom = (1f + 0.07f * push) * (cam?.zoom ?: 1f) + 0.05f * jolt
    val pivot = Offset(px * W, H * (if ((cam?.zoom ?: 1f) > 1.05f) 0.34f else 0.5f))
    val shake = Offset(sin(c * 71f) * 5f * jolt, sin(c * 93f) * 3.5f * jolt)
    // the background is further away, so it grows less than the people do
    val far = if (cam == null) zoom else 1f + (zoom - 1f) * 0.55f
    val heads = mutableMapOf<String, Offset>()
    val paintedBg = if (painted) Painted.bg(p.bg) else null
    withTransform({ translate(shake.x, shake.y); scale(far, far, pivot = pivot) }) {
        if (paintedBg != null) cover(paintedBg) else background(p.bg, p.props, tm, k, t)
        if (paintedBg != null && "rain" in p.props && p.bg in setOf("street", "park", "medina", "terrace")) rain(t)
    }
    if (cam != null) air(p.bg, t)
    withTransform({ translate(shake.x, shake.y); scale(zoom, zoom, pivot = pivot) }) {
        p.chars.forEachIndexed { i, ch ->
            // walk in from the nearest side, one after the other
            val a = if (cam != null && ch.who in cam.present) 1f else EaseOut.transform(prog(c, 0.05f + i * 0.14f, 0.7f))
            val fromLeft = ch.x < 0.5f || (n == 1 && i % 2 == 0)
            val off = (1f - a) * (if (fromLeft) -(ch.x * W + 80f) else (W - ch.x * W + 80f))
            val hop = if (a < 1f) -kotlin.math.abs(sin(a * PI.toFloat() * 3f)) * 5f * (1f - a) else 0f
            val blink = ((t + i * 1.7f) % 4.3f) < 0.14f
            val breathe = sin(t * 1.6f + i) * 0.6f
            val talk = if (talking == ch.who || (talking == null && autoTalk && p.say?.who == ch.who && c in 0.9f..typingEnd(p))) {
                kotlin.math.abs(sin(t * 13f)) * (0.55f + 0.45f * kotlin.math.abs(sin(t * 3.1f)))
            } else -1f
            withTransform({ translate(off, hop) }) {
                val sprite = if (painted) Painted.sprite(ch.who, ch.face) else null
                val h = if (sprite != null) paintedCharacter(sprite, ch.who, ch.face, ch.x * W, ch.look, breathe, talk, blink, p.bg == "night")
                    else character(ch.who, ch.x * W, ch.face, ch.look, blink, breathe, talk)
                heads[ch.who] = Offset(pivot.x + (h.x + off - pivot.x) * zoom, pivot.y + (h.y + hop - pivot.y) * zoom)
            }
        }
        foreground(p.bg, if (paintedBg != null) p.props.filter { it in PAINTED_PROPS } else p.props, tm, k, paintedBg != null)
    }
    if (cam != null && p.bg != "phone") light(cam.mood, c, p.bg == "night")
    var top = 8f
    p.caption?.let {
        val a = EaseOut.transform(prog(c, 0f, 0.45f))
        withTransform({ translate(0f, -30f * (1f - a)) }) { caption(tm, it, k) }
        top = 30f
    }
    p.say?.let { s ->
        val h = heads[s.who] ?: Offset(W / 2, H * 0.52f)
        val pop = prog(c, 0.75f, 0.35f)
        if (pop > 0f) {
            val shown = ((c - 0.9f) * CHARS_PER_SEC).toInt().coerceIn(0, s.text.length)
            val paintedSpeaker = painted && Painted.sprite(s.who, p.chars.firstOrNull { it.who == s.who }?.face ?: "neutral") != null
            bubble(tm, s.text, h, top, k, easeOutBack(pop), if (c >= 99f) s.text.length else shown, below = paintedSpeaker,
                leftOnly = paintedSpeaker && p.props.any { it in PAINTED_PROPS })
        }
    }
    drawRect(INK, Offset(0.75f, 0.75f), Size(W - 1.5f, H - 1.5f), style = Stroke(2.5f))
}

/** Where the camera is and what kind of moment it is (film mode). */
private data class Cam(val zoom: Float, val x: Float, val present: Set<String>, val mood: String?)

/** What floats in the air of each place: dust indoors, leaves outside, fireflies at night. */
private fun DrawScope.air(bg: String, t: Float) {
    val (n, col, r) = when (bg) {
        "phone" -> return
        "night" -> Triple(9, Color(0xFFFFE9A8), 1.1f)
        "park", "riad", "terrace" -> Triple(8, Color(0xFFF7F3C6), 1.5f)
        "street", "medina", "tram" -> Triple(7, Color(0xFFFFFFFF), 0.9f)
        else -> Triple(14, Color(0xFFFFF4D6), 0.8f)
    }
    for (i in 0 until n) {
        val s = i * 37.7f
        val x = ((s * 13.1f + t * (3f + i % 4)) % (W + 20f)) - 10f
        val y = (s * 7.3f + sin(t * 0.5f + s) * 14f) % H
        val a = 0.25f + 0.25f * sin(t * (0.7f + (i % 3) * 0.4f) + s)
        drawCircle(col.copy(alpha = a.coerceIn(0f, 0.6f)), r + (i % 3) * 0.4f, Offset(x, y))
    }
}

private fun DrawScope.rain(t: Float) {
    for (i in 0 until 46) {
        val x = (i * 53.7f) % (W + 30f)
        val y = ((i * 91.3f + t * (260f + (i % 5) * 30f)) % (H + 30f)) - 20f
        drawLine(Color(0x66DCE9F5), Offset(x, y), Offset(x - 3f, y + 13f), 1f)
    }
}

/** Lens darkness at the edges, tinted by the mood of the moment. */
private fun DrawScope.light(mood: String?, c: Float, night: Boolean) {
    val m = EaseOut.transform(prog(c, 0.4f, 1.2f))
    val (edge, a) = when (mood) {
        "bad" -> Color(0xFF3A0A08) to 0.28f + 0.34f * m
        "good" -> Color(0xFF4A2A00) to 0.26f
        else -> Color(0xFF05070C) to if (night) 0.5f else 0.34f
    }
    drawRect(androidx.compose.ui.graphics.Brush.radialGradient(0.45f to Color.Transparent, 1f to edge.copy(alpha = a), center = Offset(W / 2, H * 0.45f), radius = W * 0.66f), Offset.Zero, Size(W, H))
    if (mood == "good") drawRect(Color(0xFFFFC46B).copy(alpha = 0.10f * m), Offset.Zero, Size(W, H))
}

private const val CHARS_PER_SEC = 38f

/** Props that carry story information, kept on top of painted backgrounds. Small clutter (cups, laptops) is left to the painting. */
private val PAINTED_PROPS = setOf("leaflet", "budget_note", "calendar_crosses", "chart_conv", "chart_up", "chart_down", "chart_flat", "chart_split")

/** A painted background, scaled to cover the panel. */
private fun DrawScope.cover(img: ImageBitmap) {
    val s = maxOf(W / img.width, H / img.height)
    val dx = (W - img.width * s) / 2f
    val dy = (H - img.height * s) / 2f
    withTransform({ translate(dx, dy); scale(s, s, pivot = Offset.Zero) }) {
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset.Zero, IntSize(img.width, img.height), filterQuality = FilterQuality.Medium)
    }
}

private val NIGHT = ColorFilter.lighting(Color(0xFF8E96C4), Color(0xFF05070F))

/**
 * A painted character, framed like a game's medium shot: head near the top, legs below the panel.
 * The sprite turns to face [look], breathes, and bobs slightly while talking. Returns the head position.
 */
private fun DrawScope.paintedCharacter(img: ImageBitmap, who: String, face: String, x: Float, look: Float, breathe: Float, talk: Float, blink: Boolean, night: Boolean): Offset {
    val sh = H * 1.72f
    val sc = sh / img.height
    val sw = img.width * sc
    val bob = if (talk >= 0f) -talk * 1.6f else 0f
    val top = H * 0.12f + breathe * 0.6f + bob
    val flip = look < 0f   // they are all drawn looking to the right
    withTransform({
        translate(x - sw / 2f, top)
        scale(sc, sc, pivot = Offset.Zero)
        if (flip) scale(-1f, 1f, pivot = Offset(img.width / 2f, 0f))
    }) {
        drawImage(img, IntOffset.Zero, IntSize(img.width, img.height), IntOffset.Zero, IntSize(img.width, img.height),
            colorFilter = if (night) NIGHT else null, filterQuality = FilterQuality.Medium)
        // animation patches painted over the face: an open mouth while talking, closed eyes when blinking
        val patch = when {
            talk > 0.35f -> Painted.talk(who, face)
            blink -> Painted.blink(who, face)
            else -> null
        }
        patch?.let { (p, at) ->
            drawImage(p, IntOffset.Zero, IntSize(p.width, p.height), IntOffset(at[0], at[1]), IntSize(p.width, p.height),
                colorFilter = if (night) NIGHT else null, filterQuality = FilterQuality.Medium)
        }
    }
    return Offset(x, top + sh * 0.075f)
}
private fun typingEnd(p: ComicFrame) = 0.9f + (p.say?.text?.length ?: 0) / CHARS_PER_SEC

private fun DrawScope.caption(tm: TextMeasurer, s: String, k: Float) {
    val r = tm.measure(local(s), TextStyle(fontSize = (9.5f * k).toSp(), fontWeight = FontWeight.Bold, color = Color(0xFF1A1206)).local())
    val w = r.size.width / k + 14f
    rectF(6f, 6f, w, 18f, Color(0xFFF2A541), outline = true)
    withTransform({ scale(1f / k, 1f / k, pivot = Offset(13f, 15f - r.size.height / k / 2)) }) {
        drawText(r, topLeft = Offset(13f, 15f - r.size.height / k / 2))
    }
}

private fun DrawScope.bubble(tm: TextMeasurer, said: String, head: Offset, top: Float, k: Float, scale: Float = 1f, shown: Int = said.length, below: Boolean = false, leftOnly: Boolean = false) {
    val s = local(said); val style = TextStyle(fontSize = (10.5f * k).toSp(), color = INK).local()
    val cons = Constraints(maxWidth = ((if (leftOnly) 200f else 250f) * k).toInt())
    val r = tm.measure(s, style, constraints = cons)
    // the partly typed text keeps the full text's line breaks: the hidden part is drawn transparent
    val partial = if (shown >= s.length) r else tm.measure(
        androidx.compose.ui.text.buildAnnotatedString {
            append(s.substring(0, shown))
            pushStyle(androidx.compose.ui.text.SpanStyle(color = Color.Transparent)); append(s.substring(shown)); pop()
        }, style, constraints = cons,
    )
    val tw = r.size.width / k
    val th = r.size.height / k
    val bw = tw + 18f
    val bh = th + 12f
    // a chart or note sits in the bottom-right corner: keep the bubble to its left
    val bx = (head.x - bw / 2).coerceIn(6f, (if (leftOnly) 230f else W - 6f) - bw)
    // painted characters fill the top of the panel, so their bubbles sit at the bottom, over the bodies
    val by = if (below) H - bh - 8f else top
    val tx = head.x.coerceIn(bx + 16f, bx + bw - 16f)
    val edge = if (below) by + 1f else by + bh - 1f
    val tipY = if (below) maxOf(head.y + 36f, by - 26f) else minOf(head.y - 36f, by + bh + 14f)
    withTransform({ scale(scale, scale, pivot = Offset(tx, if (below) by else by + bh)) }) {
    val path = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(bx, by, bx + bw, by + bh), CornerRadius(10f)))
    }
    val tail = Path().apply {
        moveTo(tx - 7f, edge); lineTo(tx + (head.x - tx) * 0.5f, tipY); lineTo(tx + 7f, edge); close()
    }
    drawPath(tail, Color.White)
    drawPath(tail, INK, style = Stroke(1.6f, join = StrokeJoin.Round))
    fillStroke(path, Color.White, 1.6f)
    val seam = if (below) by + 0.8f else by + bh - 0.8f
    drawLine(Color.White, Offset(tx - 5.5f, seam), Offset(tx + 5.5f, seam), 2.4f)
    withTransform({ scale(1f / k, 1f / k, pivot = Offset(bx + 9f, by + 6f)) }) { drawText(partial, topLeft = Offset(bx + 9f, by + 6f)) }
    }
}

// ---------------------------------------------------------------- characters

private fun DrawScope.character(who: String, x: Float, face: String, look: Float, blink: Boolean, breathe: Float, talk: Float = -1f): Offset {
    val L = lookOf(who)
    val hy = H * 0.52f + breathe * 0.5f
    val rx = 24f
    val ry = 29f
    val skin = L.skin
    // hair behind the head
    if (L.style == "long") {
        fillStroke(Path().apply {
            moveTo(x - rx - 6, hy - 8)
            cubicTo(x - rx - 14, hy + 40, x - rx - 10, hy + 70, x - rx + 4, hy + 78)
            lineTo(x + rx - 4, hy + 78)
            cubicTo(x + rx + 10, hy + 70, x + rx + 14, hy + 40, x + rx + 6, hy - 8); close()
        }, L.hair)
    }
    if (L.style == "scarf") {
        fillStroke(Path().apply {
            moveTo(x - rx - 10, hy + 20)
            cubicTo(x - rx - 26, hy + 50, x - rx - 34, hy + 70, x - rx - 36, H + 4)
            lineTo(x + rx + 36, H + 4)
            cubicTo(x + rx + 34, hy + 70, x + rx + 26, hy + 50, x + rx + 10, hy + 20); close()
        }, L.hair)
        ovalFS(x, hy + 4, rx + 11, ry + 14, L.hair)
    }
    // body
    val body = Path().apply {
        moveTo(x - 12, hy + 28)
        cubicTo(x - 30, hy + 44 + breathe, x - 52, hy + 46 + breathe, x - 58, hy + 64)
        lineTo(x - 66, H + 4); lineTo(x + 66, H + 4); lineTo(x + 58, hy + 64)
        cubicTo(x + 52, hy + 46 + breathe, x + 30, hy + 44 + breathe, x + 12, hy + 28); close()
    }
    drawPath(body, L.top)
    clipPath(body) { drawRect(Color.Black.copy(alpha = 0.14f), Offset(x + 22, hy), Size(60f, H)) }
    line(body, 2f)
    for (s in listOf(-1f, 1f)) {
        line(Path().apply { moveTo(x + s * 44, hy + 70); cubicTo(x + s * 46, hy + 95, x + s * 47, hy + 110, x + s * 48, H) }, 1.6f, shade(L.top, 0.55f))
    }
    // neck
    drawRect(skin, Offset(x - 9, hy + 14), Size(18f, 22f))
    drawRect(shade(skin, 0.82f), Offset(x - 9, hy + 22), Size(18f, 4f))
    // collar or round neckline
    if (L.collar != null) {
        fillStroke(Path().apply {
            moveTo(x - 13, hy + 28); lineTo(x, hy + 46); lineTo(x + 13, hy + 28)
            lineTo(x + 7, hy + 26); lineTo(x, hy + 36); lineTo(x - 7, hy + 26); close()
        }, L.collar, 1.4f)
        L.tie?.let { tie ->
            fillStroke(Path().apply {
                moveTo(x - 4, hy + 38); lineTo(x + 4, hy + 38); lineTo(x + 6, hy + 70); lineTo(x, hy + 78); lineTo(x - 6, hy + 70); close()
            }, tie, 1.4f)
        }
    } else if (L.style != "scarf") {
        drawPath(Path().apply {
            moveTo(x - 13, hy + 28); cubicTo(x - 8, hy + 37, x + 8, hy + 37, x + 13, hy + 28); lineTo(x + 13, hy + 26); lineTo(x - 13, hy + 26); close()
        }, skin)
        line(Path().apply { moveTo(x - 13, hy + 28); cubicTo(x - 8, hy + 37, x + 8, hy + 37, x + 13, hy + 28) }, 1.4f)
    }
    // ears
    if (L.style != "scarf") for (s in listOf(-1f, 1f)) ovalFS(x + s * rx, hy + 2, 5f, 8f, skin, 1.6f)
    // head with a soft shadow on one side
    val head = Path().apply { addOval(oval(x, hy, rx, ry)) }
    drawPath(head, skin)
    clipPath(head) {
        val crescent = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(x - 60, hy - 60, x + 60, hy + 60))
            addOval(oval(x - rx * 0.35f, hy - ry * 0.1f, rx * 1.05f, ry * 1.1f))
        }
        drawPath(crescent, shade(skin, 0.78f).copy(alpha = 0.45f))
    }
    line(head, 2f)
    line(Path().apply { moveTo(x - rx * 0.8f, hy + ry * 0.45f); cubicTo(x - rx * 0.4f, hy + ry, x + rx * 0.4f, hy + ry, x + rx * 0.8f, hy + ry * 0.45f) }, 1f, shade(skin, 0.8f).copy(alpha = 0.6f))
    // beard
    if (L.beard) {
        drawPath(Path().apply {
            moveTo(x - rx + 1, hy + 4)
            cubicTo(x - rx + 3, hy + ry * 0.85f, x - 10, hy + ry + 2, x, hy + ry + 2)
            cubicTo(x + 10, hy + ry + 2, x + rx - 3, hy + ry * 0.85f, x + rx - 1, hy + 4)
            cubicTo(x + rx - 5, hy + 12, x + rx - 8, hy + 16, x + 9, hy + 20)
            cubicTo(x + 6, hy + 27, x - 6, hy + 27, x - 9, hy + 20)
            cubicTo(x - rx + 8, hy + 16, x - rx + 5, hy + 12, x - rx + 1, hy + 4); close()
        }, L.hair.copy(alpha = 0.7f))
        line(Path().apply { moveTo(x - 9, hy + 15); cubicTo(x - 4, hy + 12, x + 4, hy + 12, x + 9, hy + 15) }, 2.6f, L.hair.copy(alpha = 0.85f))
    }
    // hair on top
    when (L.style) {
        "short" -> {
            fillStroke(Path().apply {
                moveTo(x - rx - 1, hy - 2)
                cubicTo(x - rx - 3, hy - ry - 8, x + rx + 3, hy - ry - 8, x + rx + 1, hy - 2)
                cubicTo(x + rx - 2, hy - 14, x + rx * 0.5f, hy - ry * 0.62f, x - rx * 0.15f, hy - ry * 0.7f)
                cubicTo(x - rx * 0.5f, hy - ry * 0.55f, x - rx + 1, hy - 14, x - rx - 1, hy - 2); close()
            }, L.hair)
            line(Path().apply { moveTo(x - rx * 0.15f, hy - ry * 0.72f); cubicTo(x + 2, hy - ry * 0.95f, x + 8, hy - ry - 2, x + 14, hy - ry - 1) }, 1.2f, Color.White.copy(alpha = 0.25f))
        }
        "bob" -> fillStroke(Path().apply {
            moveTo(x - rx - 7, hy + ry * 0.75f)
            cubicTo(x - rx - 14, hy - ry - 24, x + rx + 14, hy - ry - 24, x + rx + 7, hy + ry * 0.75f)
            lineTo(x + rx - 3, hy + ry * 0.7f)
            cubicTo(x + rx - 1, hy - 6, x + rx - 8, hy - ry * 0.5f, x - 2, hy - ry * 0.45f)
            cubicTo(x - 14, hy - ry * 0.4f, x - rx + 2, hy - 8, x - rx + 3, hy + ry * 0.7f); close()
        }, L.hair)
        "long" -> fillStroke(Path().apply {
            moveTo(x - rx - 5, hy + 6)
            cubicTo(x - rx - 9, hy - ry - 20, x + rx + 9, hy - ry - 20, x + rx + 5, hy + 6)
            cubicTo(x + rx - 4, hy - 10, x + 6, hy - ry * 0.5f, x - 6, hy - ry * 0.62f)
            cubicTo(x - 10, hy - ry * 0.3f, x - rx + 2, hy - 6, x - rx - 5, hy + 6); close()
        }, L.hair)
        "curly" -> {
            val radii = floatArrayOf(10.2f, 9.6f, 10.8f, 9.4f, 10.5f, 9.9f, 10.9f, 9.3f, 10.1f, 10.7f, 9.5f, 10.3f, 9.8f, 10.6f, 9.7f, 10.4f)
            for (i in 0 until 16) {
                val a = PI.toFloat() + i / 15f * PI.toFloat()
                ovalFS(x + cos(a) * (rx + 1), hy - 6 + sin(a) * (ry * 0.95f), radii[i], radii[i], L.hair, 1.4f)
            }
            drawOval(L.hair, Offset(x - rx * 0.95f, hy - ry * 0.62f - ry * 0.42f), Size(rx * 1.9f, ry * 0.84f))
        }
        "bald" -> {
            for (s in listOf(-1f, 1f)) drawOval(L.hair, Offset(x + s * (rx - 3) - 4.5f, hy - 16), Size(9f, 18f))
            drawArc(Color.White.copy(alpha = 0.5f), 198f, 90f, false, Offset(x - 14, hy - ry + 2), Size(12f, 12f), style = Stroke(2.2f, cap = StrokeCap.Round))
        }
        "cap" -> {
            fillStroke(Path().apply {
                moveTo(x - rx + 1, hy - ry * 0.42f)
                cubicTo(x - rx + 1, hy - ry - 8, x + rx - 1, hy - ry - 8, x + rx - 1, hy - ry * 0.42f)
                cubicTo(x + rx * 0.5f, hy - ry * 0.5f, x - rx * 0.5f, hy - ry * 0.5f, x - rx + 1, hy - ry * 0.42f); close()
            }, L.cap ?: Color.White, 1.6f)
            for (i in 0 until 5) drawLine(shade(L.cap ?: Color.White, 0.8f), Offset(x - 14 + i * 7f, hy - ry * 0.55f), Offset(x - 12 + i * 6f, hy - ry - 1), 0.8f)
        }
        "scarf" -> fillStroke(Path().apply {
            moveTo(x - rx - 2, hy - 2)
            cubicTo(x - rx, hy - ry - 6, x + rx, hy - ry - 6, x + rx + 2, hy - 2)
            cubicTo(x + rx - 4, hy - ry * 0.55f, x - rx + 4, hy - ry * 0.55f, x - rx - 2, hy - 2); close()
        }, shade(L.hair, 0.85f))
    }
    // eyes
    val ex = rx * 0.38f
    val ey = hy - 1
    val lx = look * 2.2f
    for (s in listOf(-1f, 1f)) {
        val cx = x + s * ex
        if (blink) {
            line(Path().apply { moveTo(cx - 5, ey); cubicTo(cx - 2, ey + 2, cx + 2, ey + 2, cx + 5, ey) }, 2f)
        } else {
            ovalFS(cx, ey, 5.6f, if (face == "surprised") 6.2f else 4.6f, Color.White, 1.4f)
            drawCircle(Color(0xFF2A1E17), 2.9f, Offset(cx + lx, ey + 0.6f))
            drawCircle(Color.White, 0.9f, Offset(cx + lx + 1, ey - 0.6f))
        }
    }
    // brows
    val by = if (face == "surprised") ey - 13 else ey - 10
    val browCol = if (L.style == "bald" || L.style == "scarf") Color(0xFF403330) else L.hair
    for (s in listOf(-1f, 1f)) {
        val cx = x + s * ex
        var iy = by
        var oy = by
        when (face) {
            "worried", "sad" -> { iy = by - 3; oy = by + 1.5f }
            "angry" -> { iy = by + 3; oy = by - 2 }
            "thinking", "smug" -> if (s > 0) { iy = by - 2.5f; oy = by - 4 }
        }
        drawLine(browCol, Offset(cx - s * 5.5f, iy), Offset(cx + s * 5.5f, oy), 3f, StrokeCap.Round)
    }
    // nose
    line(Path().apply { moveTo(x + 1, hy + 2); cubicTo(x + 4, hy + 8, x + 3, hy + 10, x - 1, hy + 10) }, 1.4f, shade(skin, 0.55f))
    // mouth
    val my = hy + 18
    val lip = Color(0xFF7A2E2A)
    if (talk >= 0f) {
        // talking: the mouth opens and closes, shaped a little by the expression
        val open = 1.2f + talk * 5.5f
        val wide = if (face == "happy" || face == "smug") 7.5f else 6f
        fillStroke(Path().apply { addOval(oval(x, my + open * 0.35f, wide - talk, open)) }, lip, 1.4f)
        if (open > 3f) drawOval(Color(0xFFE88A8A), Offset(x - 3f, my + open * 0.6f), Size(6f, open * 0.5f))
    } else when (face) {
        "happy" -> {
            fillStroke(Path().apply { moveTo(x - 8, my - 1); cubicTo(x - 5, my + 7, x + 5, my + 7, x + 8, my - 1); close() }, lip, 1.4f)
            drawPath(Path().apply { moveTo(x - 6, my); lineTo(x + 6, my); lineTo(x + 5, my + 1.8f); lineTo(x - 5, my + 1.8f); close() }, Color.White)
            for (s in listOf(-1f, 1f)) drawOval(Color(0xFFE0605A).copy(alpha = 0.25f), Offset(x + s * 14 - 5, hy + 7), Size(10f, 6f))
        }
        "smug" -> line(Path().apply { moveTo(x - 6, my + 1); cubicTo(x - 1, my + 3, x + 4, my + 2, x + 8, my - 3) }, 2f)
        "surprised" -> ovalFS(x, my + 1, 3.6f, 4.6f, lip, 1.4f)
        "worried", "sad" -> line(Path().apply { moveTo(x - 7, my + 3); cubicTo(x - 3, my - 2, x + 3, my - 2, x + 7, my + 3) }, 2f)
        "angry" -> line(Path().apply { moveTo(x - 7, my + 2); cubicTo(x - 3, my - 1, x + 3, my - 1, x + 7, my + 2) }, 2.4f)
        "thinking" -> line(Path().apply { moveTo(x - 3, my + 1); lineTo(x + 6, my - 1) }, 2f)
        else -> line(Path().apply { moveTo(x - 6, my); cubicTo(x - 2, my + 2.5f, x + 2, my + 2.5f, x + 6, my) }, 2f)
    }
    if (L.glasses) {
        for (s in listOf(-1f, 1f)) drawRect(INK, Offset(x + s * ex - 8, ey - 6.5f), Size(16f, 13f), style = Stroke(1.8f))
        drawLine(INK, Offset(x - ex + 8, ey - 2), Offset(x + ex - 8, ey - 2), 1.8f)
    }
    return Offset(x, hy)
}

// ---------------------------------------------------------------- backgrounds and props

private fun DrawScope.background(kind: String, props: List<String>, tm: TextMeasurer, k: Float, t: Float = 0f) {
    when (kind) {
        "office" -> {
            rectF(0f, 0f, W, H, Color(0xFFDDE4EC))
            rectF(150f, 22f, 150f, 105f, Color(0xFFA9CBE8), outline = true)
            listOf(158f to 50f, 182f to 70f, 214f to 40f, 240f to 62f, 272f to 48f).forEach { (bx, bh) -> rectF(bx, 127f - bh, 22f, bh, Color(0xFF86A9C9)) }
            rectF(225f, 22f, 3f, 105f, Color.White); rectF(150f, 73f, 150f, 3f, Color.White)
            rectF(0f, 150f, W, 75f, Color(0xFFCDD6E0))
            fillStroke(Path().apply { addRect(Rect(318f, 150f, 344f, 176f)) }, Color(0xFFB5643C), 1.4f)
            listOf(-0.6f, -0.2f, 0.2f, 0.6f).forEach { a -> ovalFS(331f + a * 22f, 128f - kotlin.math.abs(a) * 4f, 7f, 20f, Color(0xFF4E8A55), 1.2f) }
        }
        "cafe" -> {
            rectF(0f, 0f, W, H, Color(0xFFEAD5B7))
            for (row in 0 until 6) for (col in 0 until 9) {
                val ox = if (row % 2 == 1) 10f else 0f
                rectF(col * 42f + ox - 10f, row * 18f + 4f, 38f, 14f, Color(0xFFD9BE98))
            }
            rectF(110f, 18f, 140f, 66f, Color(0xFF3B3A36), outline = true)
            for (i in 0 until 4) {
                rectF(122f, 30f + i * 13f, 70f - i * 8f, 3f, Color(0xFFE8E2D0).copy(alpha = 0.85f))
                rectF(212f, 30f + i * 13f, 26f, 3f, Color(0xFFF2A541).copy(alpha = 0.85f))
            }
            for (lx in listOf(60f, 300f)) {
                drawLine(INK, Offset(lx, 0f), Offset(lx, 34f), 1.4f)
                drawCircle(Color(0xFFFFE6A8).copy(alpha = 0.35f), 26f, Offset(lx, 54f))
                fillStroke(Path().apply { moveTo(lx - 12, 44f); lineTo(lx + 12, 44f); lineTo(lx + 7, 34f); lineTo(lx - 7, 34f); close() }, Color(0xFF2F5D50), 1.4f)
            }
            rectF(0f, 160f, W, 65f, Color(0xFF8A5A3C), outline = true)
            rectF(0f, 160f, W, 6f, Color(0xFFA06C49))
        }
        "meeting" -> {
            rectF(0f, 0f, W, H, Color(0xFFE4E8EF))
            rectF(80f, 18f, 200f, 92f, Color.White, outline = true)
            rectF(80f, 110f, 200f, 5f, Color(0xFFB9C1CC), outline = true)
            if ("whiteboard_plan" in props) {
                text(tm, "Plan A: keep 200 for sure", 92f, 30f, k, 9f, Color(0xFF1F5FA8), bold = true)
                text(tm, "Plan B: 1/3 chance keep 600", 92f, 52f, k, 9f, Color(0xFFB03A2E), bold = true)
                text(tm, "2/3 chance keep 0", 104f, 66f, k, 9f, Color(0xFFB03A2E))
                text(tm, "600 at risk", 214f, 88f, k, 8f, Color(0xFF555555))
            }
            if ("slides_uplift" in props) {
                text(tm, "Campagne Q4 · uplift", 92f, 26f, k, 9f, Color(0xFF333333), bold = true)
                text(tm, "+3,1 %", 128f, 44f, k, 26f, Color(0xFF1F5FA8), bold = true)
                text(tm, "vs groupe de contrôle · 6 sem.", 98f, 88f, k, 8f, Color(0xFF555555))
            }
        }
        "home" -> {
            rectF(0f, 0f, W, H, Color(0xFF344257))
            rectF(220f, 24f, 100f, 90f, Color(0xFF1B2840), outline = true)
            drawCircle(Color(0xFFF4E7B8), 10f, Offset(290f, 50f))
            drawCircle(Color(0xFFFFD98A).copy(alpha = 0.12f), 34f, Offset(54f, 64f))
            fillStroke(Path().apply { moveTo(40f, 74f); lineTo(68f, 74f); lineTo(60f, 54f); lineTo(48f, 54f); close() }, Color(0xFFE8C77A), 1.4f)
            drawLine(INK, Offset(54f, 74f), Offset(54f, 140f), 2f)
            if ("rain" in props) {
                rectF(221f, 25f, 98f, 88f, Color(0xFF5C6B7E))
                clipRect(221f, 25f, 319f, 113f) {
                    for (i in 0 until 26) {
                        val rx = 221f + (i * 37f) % 104f
                        val ry = 25f + ((i * 53f + t * 140f) % 110f) - 12f
                        drawLine(Color(0xFFD7E3F0).copy(alpha = 0.6f), Offset(rx, ry), Offset(rx - 3f, ry + 10f), 1.1f)
                    }
                }
                drawRect(INK, Offset(220f, 24f), Size(100f, 90f), style = Stroke(2f))
                drawLine(INK, Offset(270f, 24f), Offset(270f, 114f), 1.6f)
            }
            rectF(40f, 140f, 290f, 85f, Color(0xFF7A5545), outline = true)
        }
        "building" -> {
            rectF(0f, 0f, W, H, Color(0xFFE6DCCB))
            rectF(0f, 0f, W, 14f, Color(0xFFD5C7AE))
            // mailboxes
            fillStroke(Path().apply { addRect(Rect(18f, 40f, 118f, 110f)) }, Color(0xFF8E9AA6), 1.4f)
            for (r in 0 until 3) for (c in 0 until 4) {
                rectF(22f + c * 24f, 44f + r * 22f, 20f, 18f, Color(0xFFB6C0CA), outline = true)
                drawLine(INK, Offset(26f + c * 24f, 50f + r * 22f), Offset(38f + c * 24f, 50f + r * 22f), 1f)
            }
            // stairs and banister
            for (i in 0 until 7) rectF(232f + i * 18f, 150f - i * 14f, 130f, 14f, Color(0xFFC9B59A), outline = true)
            drawLine(INK, Offset(232f, 112f), Offset(360f, 14f), 2.4f)
            for (i in 0 until 7) drawLine(INK, Offset(238f + i * 18f, 150f - i * 14f), Offset(238f + i * 18f, 108f - i * 14f), 1.4f)
            rectF(0f, 150f, W, 75f, Color(0xFFB08B62), outline = true)
            for (i in 0 until 12) drawLine(Color(0xFF9A774F), Offset(i * 32f, 150f), Offset(i * 32f - 20f, 225f), 1f)
            drawCircle(Color(0xFFFFF1C4).copy(alpha = 0.35f), 22f, Offset(180f, 18f))
            drawCircle(Color(0xFFFFF1C4), 6f, Offset(180f, 14f))
        }
        "gym" -> {
            rectF(0f, 0f, W, H, Color(0xFF2E3440))
            rectF(0f, 18f, W, 70f, Color(0xFF8FB3D0))
            for (i in 0..6) rectF(i * 60f, 18f, 4f, 70f, Color(0xFF4C566A))
            // a rack of weights and a mirror line
            fillStroke(Path().apply { addRect(Rect(22f, 104f, 118f, 150f)) }, Color(0xFF4C566A), 1.4f)
            for (i in 0 until 4) {
                val dx = 32f + i * 24f
                drawCircle(Color(0xFF1B1F24), 9f, Offset(dx, 116f)); drawCircle(Color(0xFF1B1F24), 9f, Offset(dx, 138f))
                drawCircle(Color(0xFF88C0D0), 3f, Offset(dx, 116f)); drawCircle(Color(0xFF88C0D0), 3f, Offset(dx, 138f))
            }
            fillStroke(Path().apply { addRect(Rect(250f, 96f, 344f, 150f)) }, Color(0xFF5E6A7E), 1.4f)
            text(tm, "KEEP GOING", 262f, 114f, k, 11f, Color(0xFFF2C94C), bold = true)
            rectF(0f, 150f, W, 75f, Color(0xFF3B4252), outline = true)
            for (i in 0 until 9) drawLine(Color(0xFF4C566A), Offset(i * 44f, 150f), Offset(i * 44f, 225f), 1f)
        }
        "airport" -> {
            rectF(0f, 0f, W, H, Color(0xFFE9EEF3))
            rectF(0f, 18f, W, 100f, Color(0xFFBFD8EA))
            for (i in 0..6) rectF(i * 60f, 18f, 4f, 100f, Color(0xFF8FA2B4))
            // a plane through the window
            fillStroke(Path().apply { moveTo(60f, 70f); lineTo(170f, 62f); cubicTo(182f, 61f, 186f, 68f, 176f, 70f); lineTo(60f, 76f); close() }, Color.White, 1.2f)
            fillStroke(Path().apply { moveTo(110f, 66f); lineTo(130f, 48f); lineTo(140f, 48f); lineTo(128f, 68f); close() }, Color.White, 1.2f)
            fillStroke(Path().apply { moveTo(64f, 72f); lineTo(58f, 56f); lineTo(70f, 56f); lineTo(76f, 70f); close() }, Color(0xFFE0605A), 1.2f)
            // departures board
            fillStroke(Path().apply { addRect(Rect(236f, 126f, 344f, 168f)) }, Color(0xFF1B2330), 1.4f)
            listOf("MONTRÉAL  12:55", "TANGIER    13:40", "PARIS      14:10").forEachIndexed { i, l -> text(tm, l, 242f, 129f + i * 12f, k, 7.5f, Color(0xFFF2C94C), bold = true) }
            rectF(0f, 168f, W, 57f, Color(0xFFCAD3DC), outline = true)
        }
        "night" -> {
            rectF(0f, 0f, W, H, Color(0xFF151C2E))
            rectF(36f, 22f, 110f, 92f, Color(0xFF0B1222), outline = true)
            drawCircle(Color(0xFFE9E4CC), 9f, Offset(120f, 44f))
            listOf(46f to 100f, 66f to 92f, 84f to 104f, 104f to 96f, 124f to 102f).forEach { (bx, by) -> rectF(bx, by, 14f, 114f - by, Color(0xFF1E2A44)) }
            for (i in 0 until 7) drawCircle(Color(0xFFFFD98A).copy(alpha = 0.7f), 1.2f, Offset(50f + i * 13f, 98f + (i % 3) * 5f))
            drawLine(INK, Offset(91f, 22f), Offset(91f, 114f), 1.6f)
            rectF(0f, 160f, W, 65f, Color(0xFF2B2F4A), outline = true)
            rectF(0f, 160f, W, 10f, Color(0xFFE6E2D8).copy(alpha = 0.25f))
            if ("phone" in props) drawCircle(Color(0xFF9FD3FF).copy(alpha = 0.08f + 0.03f * sin(t * 2f)), 62f, Offset(312f, 184f))
        }
        "hall" -> {
            rectF(0f, 0f, W, H, Color(0xFFF1E3C8))
            for (i in 0 until 4) {
                val ax = 10f + i * 90f
                fillStroke(Path().apply { moveTo(ax, 150f); lineTo(ax, 70f); cubicTo(ax, 30f, ax + 70f, 30f, ax + 70f, 70f); lineTo(ax + 70f, 150f); close() }, Color(0xFFE2C994), 1.4f)
                drawPath(Path().apply { moveTo(ax + 8, 150f); lineTo(ax + 8, 74f); cubicTo(ax + 8, 44f, ax + 62f, 44f, ax + 62f, 74f); lineTo(ax + 62f, 150f); close() }, Color(0xFF7A5A8C).copy(alpha = 0.35f))
            }
            for (i in 0 until 16) {
                val lx = 6f + i * 23f
                val ly = 14f + sin(i * 0.8f) * 5f
                val tw = 0.55f + 0.45f * sin(t * 3f + i)
                drawCircle(Color(0xFFFFE6A8).copy(alpha = 0.3f * tw), 6f, Offset(lx, ly))
                drawCircle(Color(0xFFFFE6A8), 1.8f, Offset(lx, ly))
            }
            rectF(0f, 150f, W, 75f, Color(0xFFC9A46A), outline = true)
            for (tx in listOf(30f, 330f)) {
                ovalFS(tx, 158f, 38f, 8f, Color.White, 1.2f)
                drawRect(Color.White, Offset(tx - 38f, 158f), Size(76f, 30f))
                drawLine(INK, Offset(tx - 38f, 158f), Offset(tx - 38f, 188f), 1.2f)
                drawLine(INK, Offset(tx + 38f, 158f), Offset(tx + 38f, 188f), 1.2f)
                drawCircle(Color(0xFFE0605A), 4f, Offset(tx - 6f, 152f)); drawCircle(Color(0xFFF2A541), 4f, Offset(tx + 4f, 151f))
            }
        }
        "street" -> {
            rectF(0f, 0f, W, H, Color(0xFFF3D29A))
            listOf(0f, 120f, 240f).forEachIndexed { i, bx ->
                val dy = if (i % 2 == 1) 12f else 0f
                rectF(bx, 30f + dy, 120f, 195f, listOf(Color(0xFFE2B57A), Color(0xFFD9A66A), Color(0xFFE8C08A))[i], outline = true)
                for (wy in listOf(48f, 96f)) for (wx in listOf(16f, 70f)) rectF(bx + wx, wy + dy, 30f, 34f, Color(0xFF5D7486), outline = true)
            }
        }
        "screen" -> {
            rectF(0f, 0f, W, H, Color(0xFF2B3440))
            rectF(40f, 18f, 280f, 172f, Color(0xFF111820), outline = true)
            rectF(48f, 26f, 264f, 156f, Color(0xFFF7F9FB))
            rectF(150f, 190f, 60f, 16f, Color(0xFF55606C)); rectF(120f, 206f, 120f, 6f, Color(0xFF55606C))
            if ("slides_numbers" in props) {
                text(tm, "Q3 · repeat order rate", 58f, 32f, k, 9f, Color(0xFF333333), bold = true)
                text(tm, "11.2%", 120f, 70f, k, 34f, Color(0xFF1F5FA8), bold = true)
                text(tm, "same as last year (11.2%)", 104f, 128f, k, 10f, Color(0xFF555555))
                text(tm, "180,000 customers", 124f, 150f, k, 9f, Color(0xFF888888))
            } else screenChart(props, tm, k)
        }
        "showroom" -> {
            rectF(0f, 0f, W, H, Color(0xFFEEF1F4))
            rectF(0f, 18f, W, 70f, Color(0xFFCFE0EE))
            for (i in 0..5) rectF(i * 64f, 18f, 3f, 70f, Color.White)
            rectF(0f, 150f, W, 75f, Color(0xFFD8DDE3))
            drawLine(Color.White.copy(alpha = 0.7f), Offset(0f, 152f), Offset(W, 152f), 2f)
            if ("car" in props) car(250f, 150f, Color(0xFFB8322E))
            if ("price_cards" in props) {
                listOf(Triple("Basic", "€14,000", Color(0xFF5D7486)), Triple("Plus + warranty", "€17,500", Color(0xFFF2A541)), Triple("Plus", "€17,400", Color(0xFF8A96A3))).forEachIndexed { i, (n, pr, c) ->
                    val bx = 22f + i * 112f
                    fillStroke(Path().apply { addRect(Rect(bx, 24f, bx + 96f, 62f)) }, Color.White, 1.4f)
                    drawRect(c, Offset(bx, 24f), Size(96f, 12f))
                    text(tm, n, bx + 5f, 24.5f, k, 8f, Color.White, bold = true)
                    text(tm, pr, bx + 8f, 40f, k, 12f, INK, bold = true)
                }
            }
        }
        "bank" -> {
            rectF(0f, 0f, W, H, Color(0xFFE6E9EE))
            rectF(24f, 20f, 120f, 90f, Color(0xFFB9D3E6), outline = true)
            rectF(83f, 20f, 3f, 90f, Color.White)
            rectF(200f, 30f, 130f, 22f, Color(0xFF2B3A55))
            text(tm, "BANQUE", 236f, 33f, k, 11f, Color.White, bold = true)
            rectF(0f, 150f, W, 75f, Color(0xFFCBD1D9))
            fillStroke(Path().apply { addRect(Rect(150f, 140f, 360f, 160f)) }, Color(0xFF8B6B4E), 1.4f)
        }
        "mall" -> {
            rectF(0f, 0f, W, H, Color(0xFFF3EDE4))
            listOf(Color(0xFFE07A5F), Color(0xFF3D85C6), Color(0xFF81B29A)).forEachIndexed { i, c ->
                val bx = 14f + i * 118f
                rectF(bx, 26f, 102f, 104f, Color(0xFFFAFAFA), outline = true)
                drawRect(c, Offset(bx, 26f), Size(102f, 18f))
                text(tm, if (i == 1) "SALE −40%" else "NEW", bx + 8f, 28f, k, 9f, Color.White, bold = true)
            }
            rectF(0f, 150f, W, 75f, Color(0xFFDCD3C6))
        }
        "tram" -> {
            rectF(0f, 0f, W, H, Color(0xFFE3E8EC))
            listOf(20f, 130f, 240f).forEach { x -> rectF(x, 26f, 96f, 70f, Color(0xFFBFD8E8), outline = true) }
            rectF(0f, 100f, W, 6f, Color(0xFFD9483B))
            listOf(60f, 300f).forEach { x -> rectF(x, 0f, 4f, 150f, Color(0xFFB0B8C0)) }
            rectF(0f, 150f, W, 75f, Color(0xFF8C939B))
        }
        "park" -> {
            rectF(0f, 0f, W, H, Color(0xFFCFE6F2))
            fillStroke(Path().apply { moveTo(0f, 120f); cubicTo(90f, 70f, 200f, 90f, W, 60f); lineTo(W, H); lineTo(0f, H); close() }, Color(0xFF9CC47E), 1.4f)
            for (tx in listOf(40f, 120f, 300f)) {
                rectF(tx - 3f, 80f, 6f, 50f, Color(0xFF7A5534))
                drawCircle(Color(0xFF4F8A4B), 26f, Offset(tx, 72f))
            }
            rectF(0f, 150f, W, 75f, Color(0xFFD9C9A3))
        }
        "clinic" -> {
            rectF(0f, 0f, W, H, Color(0xFFEAF2F2))
            rectF(24f, 24f, 90f, 66f, Color(0xFFCFE6EE), outline = true)
            rectF(220f, 28f, 70f, 90f, Color.White, outline = true)
            drawRect(Color(0xFF3FA27A), Offset(247f, 46f), Size(16f, 44f))
            drawRect(Color(0xFF3FA27A), Offset(233f, 60f), Size(44f, 16f))
            rectF(0f, 150f, W, 75f, Color(0xFFD5E0E0))
            for (i in 0..4) rectF(130f + i * 18f, 132f, 14f, 18f, Color(0xFF6E8CA8), outline = true)
        }
        "medina" -> {
            rectF(0f, 0f, W, H, Color(0xFFD9A86C))
            fillStroke(Path().apply { moveTo(130f, H); lineTo(130f, 70f); cubicTo(130f, 20f, 230f, 20f, 230f, 70f); lineTo(230f, H); close() }, Color(0xFF7A4E2D), 1.6f)
            fillStroke(Path().apply { moveTo(145f, H); lineTo(145f, 78f); cubicTo(145f, 40f, 215f, 40f, 215f, 78f); lineTo(215f, H); close() }, Color(0xFFF3D9A6), 1.2f)
            for ((i, c) in listOf(Color(0xFFB5352B), Color(0xFF2E6B8C), Color(0xFFE0A23A), Color(0xFF3F7D5A), Color(0xFF8C3A6B)).withIndex()) {
                drawRect(c, Offset(8f + i * 22f, 30f), Size(18f, 90f))
                drawRect(c, Offset(250f + i * 22f, 30f), Size(18f, 90f))
            }
            if ("lamp" in props) for (lx in listOf(40f, 100f, 260f, 320f)) {
                drawLine(INK, Offset(lx, 0f), Offset(lx, 16f), 1.2f)
                drawCircle(Color(0xFFFFD27A).copy(alpha = 0.3f), 16f, Offset(lx, 30f))
                fillStroke(Path().apply { moveTo(lx, 16f); lineTo(lx + 9, 30f); lineTo(lx, 44f); lineTo(lx - 9, 30f); close() }, Color(0xFFC98B2B), 1.2f)
            }
        }
        "riad" -> {
            rectF(0f, 0f, W, H, Color(0xFFF4ECDD))
            fillStroke(Path().apply { moveTo(140f, 120f); lineTo(140f, 60f); cubicTo(140f, 22f, 220f, 22f, 220f, 60f); lineTo(220f, 120f); close() }, Color(0xFFBFE0F0), 1.6f)
            drawLine(INK, Offset(180f, 30f), Offset(180f, 120f), 1.2f)
            val zc = listOf(Color(0xFF2E6B8C), Color(0xFF3F7D5A), Color(0xFFE0A23A), Color(0xFFB5352B))
            rectF(0f, 150f, W, 75f, Color(0xFFEDE3D0))
            for (i in 0 until 36) {
                val cx = 5f + i * 10f
                drawPath(Path().apply { moveTo(cx, 140f); lineTo(cx + 5, 145f); lineTo(cx, 150f); lineTo(cx - 5, 145f); close() }, zc[i % 4])
            }
            drawLine(INK, Offset(0f, 139f), Offset(W, 139f), 1.2f)
            drawLine(INK, Offset(0f, 151f), Offset(W, 151f), 1.2f)
        }
        "terrace" -> {
            rectF(0f, 0f, W, H, Color(0xFF3E3A5C))
            rectF(0f, 70f, W, 60f, Color(0xFFE08A5A))
            rectF(0f, 95f, W, 35f, Color(0xFFF2B36B))
            listOf(0f to 60f, 90f to 40f, 250f to 55f).forEach { (bx, bh) -> rectF(bx, 130f - bh, 110f, bh, Color(0xFF6B4A5A)) }
            rectF(0f, 130f, W, 95f, Color(0xFF5A4A44))
            for (i in 0 until 12) {
                val lx = 10f + i * 30f
                val ly = 14f + sin(i * 0.9f) * 4f
                drawCircle(Color(0xFFFFE6A8).copy(alpha = 0.35f), 6f, Offset(lx, ly))
                drawCircle(Color(0xFFFFE6A8), 2.2f, Offset(lx, ly))
            }
        }
        "phone" -> phoneScreen(props, tm, k)
        else -> rectF(0f, 0f, W, H, Color(0xFFDDE4EC))
    }
}

private fun DrawScope.car(cx: Float, base: Float, color: Color) {
    fillStroke(Path().apply {
        moveTo(cx - 70, base - 8); lineTo(cx - 70, base - 26); cubicTo(cx - 60, base - 30, cx - 44, base - 32, cx - 34, base - 34)
        lineTo(cx - 18, base - 52); lineTo(cx + 30, base - 52); lineTo(cx + 46, base - 34); cubicTo(cx + 62, base - 32, cx + 72, base - 28, cx + 72, base - 18)
        lineTo(cx + 72, base - 8); close()
    }, color, 1.6f)
    fillStroke(Path().apply { moveTo(cx - 14, base - 48); lineTo(cx + 4, base - 48); lineTo(cx + 4, base - 36); lineTo(cx - 26, base - 36); close() }, Color(0xFFCFE0EE), 1.2f)
    fillStroke(Path().apply { moveTo(cx + 9, base - 48); lineTo(cx + 27, base - 48); lineTo(cx + 38, base - 36); lineTo(cx + 9, base - 36); close() }, Color(0xFFCFE0EE), 1.2f)
    for (wx in listOf(cx - 44, cx + 46)) { ovalFS(wx, base - 8, 11f, 11f, Color(0xFF2A2D34), 1.6f); drawCircle(Color(0xFFB9C1CC), 4.5f, Offset(wx, base - 8)) }
}

/** Messages, chats and web pages, drawn on a phone. */
private val MESSAGES: Map<String, Pair<String, List<Pair<Boolean, String>>>> = mapOf(
    "msg_christian" to ("Christian" to listOf(false to "Corrections to the Q-review deck by Monday 8am.", false to "Slide 4: wrong font. Slide 9: numbers not aligned.", false to "Confirm you've seen this.")),
    "msg_buyers" to ("Leboncoin · Clio" to listOf(false to "Is the Clio still available?", false to "Would you take €2,200?", true to "€2,800 minimum.", false to "OK €2,700, I come tomorrow.")),
    "msg_suv_price" to ("Price comparison" to listOf(false to "Same SUV, same year:", false to "Dealer A: €15,500", false to "Dealer B: €15,450", false to "Available all year.")),
    "chat_gains" to ("Mehdi Trading Elite" to listOf(false to "+€340 this week!!", false to "Thanks Mehdi, paid my rent with it", false to "+12% in 10 days, unreal", false to "Who's in for round 2?")),
    "chat_welcome" to ("Mehdi Trading Elite" to listOf(false to "Welcome to the group!", false to "Your balance: growing (+2%)", false to "Invite friends for a bonus.")),
    "chat_friends" to ("Messages" to listOf(false to "Are you in this? Is it legit?", false to "My cousin wants to join. Thoughts?")),
    "msg_unlock" to ("TradeMax Pro" to listOf(false to "Withdrawal pending.", false to "A €300 compliance fee is required to release your funds.")),
    "msg_unlock2" to ("TradeMax Pro" to listOf(false to "Tax clearance required: €500.", false to "Your funds will be released after payment.")),
    "msg_offline" to ("TradeMax Pro" to listOf(false to "This site can't be reached.", false to "Group deleted by admin.")),
    "msg_flat" to ("Agence Comédie" to listOf(false to "Hello, the Place de la Comédie flat has been let to another applicant.", false to "We'll send you new listings soon. Best regards.")),
    "msg_canada" to ("Yassine" to listOf(false to "Bro. I got the job in Montréal.", false to "I leave on the 15th.", false to "Wanted you to hear it from me first.")),
    "msg_draft" to ("Hamza · draft" to listOf(true to "You know what? I'm tired of always being the one who...", true to "And while we're at it, last year when you...", true to "Don't you dare say I don't care about Mum.", true to "...")),
    "msg_sophie" to ("Fwd: Sophie Lambert" to listOf(false to "Need the Q1 forecast by Monday.", false to "Results must improve.")),
    "msg_nabil" to ("Nabil" to listOf(false to "Hey! Did you get a chance to talk to them about me?", false to "No pressure haha", false to "Just let me know 🙏")),
    "msg_legal" to ("Legal · urgent" to listOf(false to "3 complaints to the CNIL about Friday's send.", false to "Who launched it? Meeting at 9.")),
    "feed_perfect" to ("Feed" to listOf(false to "🎉 Thrilled to announce my promotion, Dubai!", false to "Last dinner before Montréal ❤️", false to "New flat, new life 🌿", false to "Honoured to speak at the summit today")),
    "feed_mine" to ("Your post" to listOf(true to "Throwback to Fès 🌅", false to "14 likes", false to "Salma: miss this!")),
    "post_outrage" to ("Trending" to listOf(false to "DISGUSTING. This owner refused to serve a family. Share so everyone knows!", false to "40K shares · 12K comments", false to "\"We know where he lives\"")),
    "post_update" to ("Trending · update" to listOf(false to "Full video: the family threatened staff for 20 minutes before the clip.", false to "Owner's daughter receiving threats.")),
    "msg_forward" to ("Family ❤️" to listOf(false to "↪ Forwarded many times", false to "DOCTORS CONFIRM: lemon + hot water CURES diabetes!! Stop your medication!!", false to "Aunt Khadija: I'll try it 🙏")),
    "msg_fight" to ("Family ❤️" to listOf(true to "This is FAKE NEWS, how can you believe this?!", false to "Uncle Driss: Don't talk to us like that.", false to "Uncle Driss left the group")),
    "chat_polar" to ("Résidence Cézanne" to listOf(false to "18:02 The shop opens late again 🙄", false to "19:40 Unacceptable. Typical.", false to "20:15 We should report him", false to "21:00 Petition to the mairie to close it! Who's in?")),
    "msg_card" to ("Search results" to listOf(false to "\"Elite Members Card\" reviews: 1.4★", false to "Valid in 2 lounges (Dubai, Doha)", false to "\"Same friendly guy in Nice and Lyon\"")),
    "msg_karl" to ("Karl (airport)" to listOf(false to "Brother! Still thinking about the card?", false to "Last day for the Tangier price 😉")),
    "msg_rare" to ("Yassine" to listOf(false to "Oct 3 · 🎤 Voice note (4:12)", false to "Nov 20 · ❤️ liked your photo", false to "Jan 8 · haha")),
    "msg_trip" to ("Trip 2027 🌍" to listOf(false to "Japan? Iceland? 🤔", false to "Let's decide in Jan", false to "(no new messages)")),
    "msg_apps" to ("Notifications" to listOf(false to "🔥 Don't break your streak!", false to "🏅 New badge unlocked!", false to "⏰ Time for your habit!", false to "🔥 Your streak is at risk!")),
    "msg_excuse" to ("Carmen (Spanish partner)" to listOf(false to "Lo siento! Can't tonight, so tired 😴", false to "Mañana?")),
    "msg_notifs" to ("34 notifications" to listOf(false to "Group \"Foot du jeudi\" · 12 messages", false to "Flash sale: -40% today only!", false to "Breaking: ...", false to "Your plants need water 🌱", false to "Salma: did you see my message?")),
    "msg_tax_late" to ("impots.gouv.fr" to listOf(false to "Your declaration was received after the deadline.", false to "A 10% late penalty applies.")),
    "shop_cart" to ("ShopNow" to listOf(false to "Trainers · €89", false to "Headphones · €129", false to "Buy now with one tap ✓", false to "Saved card ending 4417")),
    "feed_refresh" to ("For you" to listOf(false to "↻ Pull to refresh", false to "😂 (boring)", false to "🐱 (boring)", false to "🤯 (amazing!)", false to "(boring)")),
    "msg_police" to ("Police nationale" to listOf(false to "Accident of 14 March, Cours Gambetta.", false to "Traffic camera: light was GREEN for the scooter.", false to "Your statement mentions a red light.")),
    "msg_notes" to ("Notes · Thu 22:10" to listOf(true to "SAW: grey car turning left, scooter, contact. Rider red jacket.", true to "Driver: man 40s, glasses, short grey hair.", true to "Did NOT see: the traffic light.", true to "HEARD: driver said \"I didn't see him\".")),
    "msg_hamza_truck" to ("Hamza" to listOf(false to "Half the customers of Rabat 😕", false to "And the rent went up.", false to "Thinking of going back...")),
    "msg_live" to ("Live · 34 watching" to listOf(false to "Yassine: HAPPY BIRTHDAY KHALTI ❤️", false to "Cousin Imane: so beautiful 😭", false to "❤️❤️❤️❤️")),
    "msg_transfer" to ("Bank" to listOf(true to "Transfer to Maman · 5,000 MAD", false to "Mum: Thank you my son ❤️")),
    "msg_bonus" to ("Bank" to listOf(false to "Salary · €2,350", false to "Annual bonus · €2,400", false to "Balance · €3,912")),
    "msg_bonus_plan" to ("Bank" to listOf(true to "Laptop loan · repaid €900 ✓", true to "Savings pot · €1,000", true to "Treat pot · €500")),
    "msg_drift" to ("Bank · this month" to listOf(false to "Deliveroo · €23", false to "Zara · €69", false to "Uber · €14", false to "App upgrade · €9.99", false to "...and 41 more")),
    "msg_gym" to ("Bank · direct debits" to listOf(false to "FitClub · €39 · Jan", false to "FitClub · €39 · Feb", false to "FitClub · €39 · Mar", false to "FitClub · €39 · Apr", true to "Visits: 2")),
    "msg_salma_move" to ("Salma" to listOf(false to "Keys collected!! 🔑", false to "No sofa, no table, no curtains 😂", false to "Eating on a box tonight")),
    "msg_salma_thanks" to ("Salma" to listOf(false to "You sent me €200??", false to "Thank you so much ❤️", false to "Buying a lamp tomorrow")),
    "msg_salaries" to ("Shared drive" to listOf(false to "salaries_2026_FINAL.xlsx", false to "Julien M. · Paris · €46,000", false to "You · Montpellier · €42,000", false to "File removed by HR")),
    "msg_salma_job" to ("Salma" to listOf(false to "They're closing the company.", false to "Everyone's let go end of month.", false to "I just signed the lease 😭")),
    "msg_parked" to ("Notes · Tue 15:20" to listOf(true to "THU 19:00: call Salma, look at numbers", true to "1. How much can I lend?", true to "2. Her rent help options", true to "3. My buffer?")),
    "msg_loan_ad" to ("QuickCash" to listOf(false to "€1,000 in 10 minutes ⚡", false to "Only €105/month!", false to "No paperwork. Tap to apply.")),
    "msg_loan_terms" to ("QuickCash · contract" to listOf(false to "12 payments × €105", false to "Total repaid: €1,260", false to "APR: 44.9%")),
    "msg_card_debt" to ("Credit card" to listOf(false to "Balance · €900", false to "Interest rate · 20.9% a year", false to "Minimum payment · €27")),
    "msg_insurance" to ("AutoAssur" to listOf(false to "Your renewal was due on the 3rd.", false to "Late payment fee: €60.", false to "Please pay within 7 days.")),
    "msg_due_list" to ("Notes · due soon" to listOf(true to "Car insurance · 3rd · €48", true to "Dentist bill · 12th · €70", true to "Phone renewal · 20th · €15", true to "...8 more, all with reminders")),
    "msg_overdraft" to ("Bank" to listOf(false to "Direct debit · Internet · €35", false to "Account overdrawn", false to "Overdraft fee · €35")),
    "msg_market_drop" to ("Markets" to listOf(false to "📉 Stocks down 8% this week", false to "Mehdi: SELL EVERYTHING", false to "Mehdi: THIS IS THE BIG ONE")),
    "msg_two_stocks" to ("Portfolio" to listOf(true to "NovaTech · +25%", false to "GreenCell · −35%", false to "Need: €150 for Salma's trip")),
    "msg_two_stocks_later" to ("Portfolio · 3 months" to listOf(false to "NovaTech (sold) · +20% since", false to "GreenCell (kept) · −20% more")),
    "msg_retirement" to ("Bank" to listOf(true to "Retirement plan · created", true to "€150 · monthly · day after payday", true to "First transfer · next month")),
    "msg_trip_photos" to ("Family 💙" to listOf(false to "Mum: 📷 the blue door", false to "Salma: Hamza got lost AGAIN", false to "Hamza: we miss you bro")),
    "msg_ines_party" to ("Inès" to listOf(false to "KARAOKE BIRTHDAY 🎤🎂", false to "Saturday 21:00, Le Mic", false to "You're coming right?? 🥺")),
    "msg_ines_reply" to ("Inès" to listOf(true to "I'm exhausted and karaoke isn't my thing, but birthday coffee next week? ☕", false to "Haha I KNOW you hate karaoke 😂", false to "Coffee Tuesday!")),
    "msg_ines_seen" to ("Inès" to listOf(false to "You're coming right?? 🥺", false to "Seen Wednesday 19:02", true to "Sorry, didn't see it!")),
    "msg_nabil_bbq" to ("BBQ Sunday 🔥" to listOf(false to "Nabil: Need numbers by Friday for the meat! 🍖", false to "Karim: I'm in", false to "Lina: in!")),
    "msg_nabil_chase" to ("Nabil" to listOf(false to "So are you coming? 😄", false to "Need to know for the meat!", false to "Bro??")),
    "msg_nabil_thanks" to ("Nabil" to listOf(true to "Can't this time, exam prep. Have a great one!", false to "No worries, thanks for telling me early!", false to "Good luck 💪")),
    "msg_julien_late" to ("Julien" to listOf(false to "Here are the Paris files, sorry for the delay", false to "📎 campaign_paris_v3.zip", false to "Friday 17:40")),
    "msg_julien_hurt" to ("Julien" to listOf(true to "Great timing as always, Julien 👍", false to "Sorry. Family emergency this week.", false to "Won't happen again.")),
    "msg_julien_ok" to ("Julien" to listOf(true to "Got them, thanks! Tight for Monday, 15-min call first thing?", false to "Of course. Sorry, my dad was in hospital.", false to "Calling you now")),
    "msg_julien_unsure" to ("Julien" to listOf(true to "Great timing as always 😂😂😂", false to "haha sorry...")),
    "msg_reda_old" to ("Reda · new post" to listOf(false to "Back in Montpellier after 6 years! 🌊", false to "47 likes")),
    "msg_reda_text" to ("Reda" to listOf(true to "Hey! Saw you're back, welcome home!", false to "Thanks man!! ❤️ We should catch up!", true to "Definitely!")),
    "msg_benali" to ("Mr Benali" to listOf(true to "Sir, it's your two students from 2010. You got us through the bac. Thank you.", false to "Of course I remember. The two who never gave up.", false to "You made my month.")),
    "msg_school_page" to ("Lycée Ibn Toumert" to listOf(false to "Class of 2010 reunion photos 📷", false to "❤️ 12 likes")),
    "msg_christian_short" to ("Christian" to listOf(false to "Can we talk about the dashboard today?", false to "Need to discuss.")),
    "msg_hamza_low" to ("Hamza" to listOf(false to "Food truck's off. Again.", false to "Not going out this week.", false to "Don't come. I'm fine.")),
    "msg_mum_worried_head" to ("Mum" to listOf(false to "A headache for 3 days?? Drink water.", false to "Your cousin Rachid had headaches, it turned out to be something.", false to "Call me.", false to "Did you see a doctor??")),
    "msg_salma_mum_awake" to ("Salma" to listOf(false to "Mum just called me. She can't sleep.", false to "She told me not to tell you.", false to "So I'm telling you.")),
    "msg_salma_tired" to ("Salma" to listOf(false to "Mum called 4 times today.", false to "I'm so tired.", false to "Can you call her too?")),
    "msg_mum_result" to ("Mum" to listOf(false to "The doctor called.", false to "A cyst. Benign. Nothing to do!", false to "Lunch Sunday. Bring bread.")),
    "msg_mum_when" to ("Mum" to listOf(false to "When are you coming?", true to "Soon Mum, busy week.", false to "You always say soon.")),
    "msg_mum_forward" to ("Family 👨‍👩‍👧" to listOf(false to "Mum: Doctors confirm!! Lemon and garlic water cures high blood pressure. Stop your pills! 🍋🧄", false to "Mum: naturalhealthcouncil.org", false to "Aunt Khadija: Thank you sister ❤️")),
    "msg_mum_lemon" to ("Family 👨‍👩‍👧" to listOf(false to "Mum: Shared with everyone at the hammam", false to "Aunt Khadija: I'm drinking it 3 times a day", false to "Aunt Khadija: Maybe I can stop my pills soon")),
    "msg_aunt_pills" to ("Family 👨‍👩‍👧" to listOf(false to "Aunt Khadija: Stopped my pills! The lemon works 🍋", false to "Aunt Khadija: I feel great")),
    "msg_office_cars" to ("Office 🏢" to listOf(false to "Ines: WHAT?? No cars in the centre??", false to "Julien: How am I supposed to get in", false to "Karim: Guys. This article is from 2019. It was a proposal. Never adopted.")),
    "msg_debunk" to ("News" to listOf(false to "FACT CHECK: Viral video of mother misrepresents son's illness", false to "The diagnosis came months before vaccination, records show.")),
    "msg_hamza_video" to ("Hamza" to listOf(false to "WATCH THIS 🔥🔥", false to "youtube · The Real Story · They're DESTROYING us", false to "Nobody is talking about this")),
    "msg_hamza_join" to ("Hamza" to listOf(false to "Joined the Resistance group 💪", false to "9.99 a month but it's worth it", false to "Finally people who get it")),
    "msg_links" to ("Hamza" to listOf(true to "Here are 6 articles about that channel", true to "link · link · link · link · link · link", false to "👍")),
    "msg_headline_risk" to ("News" to listOf(false to "Daily energy drinks raise stroke risk by 50%, study finds", false to "Shared 48,000 times")),
    "msg_salma_test" to ("Salma" to listOf(false to "The screening came back positive", false to "The test is 90% accurate", false to "Can you come over? I can't stop crying")),
    "msg_mum_survey" to ("Mum" to listOf(false to "The small clinic: 70% recovered last month!!", false to "The big hospital: only 55%", false to "We should move your aunt there")),
    "msg_mum_survey2" to ("Mum" to listOf(false to "The small clinic is 40% this month??", false to "I don't understand anything")),
    "msg_yassine_knee" to ("Yassine" to listOf(false to "Torn ligament 😩", false to "Surgeon says surgery: 80% back to full sport", false to "Physio only: about 55%")),
    "msg_yassine_stories" to ("Yassine" to listOf(false to "But my teammate Karim had the surgery and never ran properly again", false to "My cousin did physio only, plays better than ever", false to "Thinking physio")),
    "msg_yassine_knee2" to ("Yassine" to listOf(false to "Physio it is", false to "Fingers crossed 🤞")),
    "msg_yassine_100" to ("Yassine" to listOf(true to "🟢🟢🟢🟢🟢🟢🟢🟢🔴🔴 ×10", true to "80 of 100 back to sport after surgery", false to "Okay. Karim is one red guy. I get it.")),
    "msg_yassine_annoyed" to ("Yassine" to listOf(false to "He's my friend, bro", false to "His knee is real")),
    "msg_reviews" to ("Reviews ★ 4.1" to listOf(false to "★★★★★ The lamb tagine. Go for the lamb tagine.", false to "★☆☆☆☆ WORST food in Tangier, waited 40 min, NEVER again", false to "★★★★★ Like eating at my grandmother's")),
    "msg_rumour_client" to ("Nadia" to listOf(false to "A client just asked me who's replacing me??", false to "Did you know people were saying I'm fired?")),
    "msg_group_rumour" to ("Company 🏢 (412)" to listOf(false to "BREAKING: all jobs moving to Portugal next year", false to "😱 80 reactions", false to "Is this real??")),
    "msg_group_source" to ("Company 🏢 (412)" to listOf(true to "HR said last week: no relocation plans (link). Does anyone have a source for this?", false to "Hm. No.", false to "Thanks, I was panicking")),
    "msg_hamza_ask" to ("Hamza" to listOf(false to "Can I ask you something before I share it?", false to "You're good at this stuff")),
    "msg_hamza_water" to ("Family 👨‍👩‍👧" to listOf(false to "Hamza: Drink hot water every 15 min, it kills the flu virus! No need for doctors", false to "Mum: Mon Dieu, really?")),
    "msg_hamza_left" to ("Family 👨‍👩‍👧" to listOf(false to "Hamza left the group", false to "Mum: Why do you always do this")),
    "msg_hamza_deleted" to ("Family 👨‍👩‍👧" to listOf(false to "Hamza deleted a message", false to "Hamza: Mum ignore that, it was wrong. See the doctor for your cough")),
    "msg_mum_water" to ("Mum" to listOf(false to "Drinking hot water every 15 min for my cough", false to "No need to bother the doctor")),
    "msg_cousin_what" to ("Hamza" to listOf(false to "He says: what's fake?? which part??", false to "Hm")),
    "msg_cousin_who" to ("Hamza" to listOf(false to "Why did you message my cousin?", false to "Now he's furious")),
    "msg_salma_struggle" to ("Salma" to listOf(false to "Can you come over?", false to "Don't tell Mum.", false to "I'm ok. Just tired. Really tired.")),
    "msg_mum_salma" to ("Mum" to listOf(false to "Have you spoken to your sister?", false to "She's exhausted. She cries on the phone.", false to "She didn't want to worry you.")),
    "msg_family_worried" to ("Family 💙" to listOf(false to "Mum: Salma habibti call me", false to "Khadija: what happened??", false to "Hamza: Salma you ok?")),
    "video_winners" to ("They changed their lives" to listOf(false to "Karim, Lyon: a new car", false to "Sara: quit her job", false to "Nabil: Dubai, all paid", false to "Your turn?")),
)

private fun DrawScope.phoneScreen(props: List<String>, tm: TextMeasurer, k: Float) {
    rectF(0f, 0f, W, H, Color(0xFF2B3440))
    fillStroke(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(104f, 6f, 256f, 232f), CornerRadius(16f))) }, Color(0xFF111820), 2f)
    drawRoundRect(Color(0xFFF2F4F6), Offset(110f, 14f), Size(140f, 216f), CornerRadius(10f))
    val key = props.firstOrNull { it in MESSAGES } ?: return
    val (title, msgs) = MESSAGES.getValue(key)
    drawRect(Color(0xFF2F5D50), Offset(110f, 14f), Size(140f, 22f))
    text(tm, title, 118f, 18f, k, 8.5f, Color.White, bold = true, maxW = 126f)
    var y = 44f
    msgs.forEach { (mine, m) ->
        val r = tm.measure(local(m), TextStyle(fontSize = (8.5f * k).toSp(), color = INK).local(), constraints = Constraints(maxWidth = (100f * k).toInt()))
        val w = r.size.width / k + 12f
        val h = r.size.height / k + 8f
        val x = if (mine) 244f - w else 116f
        drawRoundRect(if (mine) Color(0xFFDCF3D6) else Color.White, Offset(x, y), Size(w, h), CornerRadius(7f))
        drawRoundRect(Color(0xFFD5DAE0), Offset(x, y), Size(w, h), CornerRadius(7f), style = Stroke(0.8f))
        withTransform({ scale(1f / k, 1f / k, pivot = Offset(x + 6f, y + 4f)) }) { drawText(r, topLeft = Offset(x + 6f, y + 4f)) }
        y += h + 6f
    }
}

/** The dashboard drawn on the "screen" background. */
private fun DrawScope.screenChart(props: List<String>, tm: TextMeasurer, k: Float) {
    text(tm, "A/B test · open rate", 58f, 32f, k, 9f, Color(0xFF333333), bold = true)
    text(tm, "3,000 of 40,000 sent", 210f, 33f, k, 8f, Color(0xFF888888))
    val base = 160f
    listOf(Triple("Yours", 21.4f, Color(0xFFF2A541)), Triple("Inès", 20.9f, Color(0xFF5DCAA5))).forEachIndexed { i, (n, v, c) ->
        val h = (v - 15f) * 12f
        val bx = 110f + i * 90f
        fillStroke(Path().apply { addRect(Rect(bx, base - h, bx + 50f, base)) }, c, 1.4f)
        text(tm, "$v%", bx + 8f, base - h - 14f, k, 9f, Color(0xFF333333), bold = true)
        text(tm, n, bx + 10f, base + 4f, k, 9f, Color(0xFF333333))
    }
    drawLine(Color(0xFFAAAAAA), Offset(90f, base), Offset(290f, base), 1.2f)
    text(tm, "small sample", 236f, 64f, k, 8f, Color(0xFFB03A2E))
}

private fun DrawScope.foreground(kind: String, props: List<String>, tm: TextMeasurer, k: Float, painted: Boolean = false) {
    if (kind == "meeting" && !painted) fillStroke(Path().apply { addRect(Rect(-2f, 192f, W + 2f, 232f)) }, Color(0xFF6B4A36), 1.6f)
    if ("coffee" in props) {
        fillStroke(Path().apply { addRect(Rect(-2f, 206f, W + 2f, 230f)) }, Color(0xFF5E3E2B), 1.6f)
        for (cx in listOf(150f, 205f)) {
            fillStroke(Path().apply { moveTo(cx, 190f); lineTo(cx + 18, 190f); lineTo(cx + 16, 207f); lineTo(cx + 2, 207f); close() }, Color.White, 1.6f)
            drawArc(INK, -90f, 180f, false, Offset(cx + 14.5f, 192.5f), Size(9f, 9f), style = Stroke(1.8f))
            line(Path().apply { moveTo(cx + 6, 186f); cubicTo(cx + 3, 181f, cx + 10, 178f, cx + 7, 172f) }, 1.2f, Color.White.copy(alpha = 0.6f))
        }
    }
    if ("laptop" in props) {
        fillStroke(Path().apply { moveTo(130f, 228f); lineTo(140f, 198f); lineTo(220f, 198f); lineTo(230f, 228f); close() }, Color(0xFF9AA4AE), 1.6f)
        drawCircle(Color.White.copy(alpha = 0.7f), 3f, Offset(180f, 212f))
    }
    if ("papers" in props) {
        for (i in 0 until 3) fillStroke(Path().apply { addRect(Rect(40f + i * 3, 198f - i * 3, 96f + i * 3, 226f)) }, Color(0xFFF7F4EC), 1.2f)
    }
    if ("money" in props) {
        fillStroke(Path().apply { addRect(Rect(232f, 140f, 340f, 222f)) }, Color(0xFFFFF6D6), 1.4f)
        text(tm, "Market: €15-20k", 240f, 150f, k, 9f, Color(0xFF2E6B4A), bold = true)
        text(tm, "Their price:", 240f, 172f, k, 9f, Color(0xFF333333))
        text(tm, "€40,000", 240f, 186f, k, 14f, Color(0xFFB03A2E), bold = true)
    }
    if ("leaflet" in props) {
        fillStroke(Path().apply { addRect(Rect(236f, 150f, 330f, 222f)) }, Color.White, 1.4f)
        text(tm, "SIDE EFFECTS", 244f, 154f, k, 8f, Color(0xFFB03A2E), bold = true)
        for (i in 0 until 6) {
            rectF(244f, 170f + i * 8f, 76f, 3f, Color(0xFFBBBBBB))
            if (i % 2 == 0) drawRect(Color(0xFFFFE066).copy(alpha = 0.6f), Offset(242f, 168f + i * 8f), Size(70f, 6f))
        }
    }
    if ("notebook" in props) {
        fillStroke(Path().apply { addRect(Rect(250f, 190f, 320f, 222f)) }, Color(0xFFFDF8EC), 1.4f)
        for (i in 0 until 3) rectF(256f, 198f + i * 7f, 56f, 1.5f, Color(0xFF7A8FA6))
        drawLine(INK, Offset(300f, 214f), Offset(330f, 186f), 2f)
    }
    if ("book" in props) {
        fillStroke(Path().apply { addRect(Rect(250f, 196f, 330f, 214f)) }, Color(0xFF8C3A3A), 1.4f)
        rectF(252f, 198f, 76f, 3f, Color(0xFFF2E6CF))
        fillStroke(Path().apply { addRect(Rect(256f, 182f, 326f, 196f)) }, Color(0xFF2E6B8C), 1.4f)
    }
    if ("calendar_crosses" in props) {
        fillStroke(Path().apply { addRect(Rect(236f, 116f, 344f, 222f)) }, Color.White, 1.4f)
        drawRect(Color(0xFFE0605A), Offset(236f, 116f), Size(108f, 14f))
        text(tm, "FEBRUARY", 266f, 117f, k, 8.5f, Color.White, bold = true)
        for (d in 0 until 28) {
            val cx = 244f + (d % 7) * 14.5f
            val cy = 140f + (d / 7) * 19f
            drawRect(Color(0xFFDDE2E8), Offset(cx - 5f, cy - 5f), Size(11f, 11f), style = Stroke(0.8f))
            if (d < 20 && d % 7 != 6 && d != 9) {
                drawLine(Color(0xFF2E8C5A), Offset(cx - 4f, cy - 4f), Offset(cx + 5f, cy + 5f), 1.8f)
                drawLine(Color(0xFF2E8C5A), Offset(cx + 5f, cy - 4f), Offset(cx - 4f, cy + 5f), 1.8f)
            }
        }
    }
    if ("budget_note" in props) {
        fillStroke(Path().apply { addRect(Rect(238f, 150f, 344f, 222f)) }, Color(0xFFFFF6D6), 1.4f)
        text(tm, "Left in budget", 246f, 158f, k, 9f, Color(0xFF555555), bold = true)
        text(tm, "6,000 MAD", 246f, 176f, k, 15f, Color(0xFF2E6B4A), bold = true)
    }
    if ("calendar" in props) {
        fillStroke(Path().apply { addRect(Rect(236f, 128f, 340f, 222f)) }, Color.White, 1.4f)
        drawRect(Color(0xFFE0605A), Offset(236f, 128f), Size(104f, 14f))
        text(tm, "Last 3 templates", 242f, 129f, k, 8.5f, Color.White, bold = true)
        listOf("4 days", "5 days", "4 days").forEachIndexed { i, s -> text(tm, "• $s", 244f, 150f + i * 18f, k, 10f, Color(0xFF333333)) }
    }
    if ("car" in props && kind == "street") car(180f, 222f, Color(0xFF5D7486))
    if ("chart_down" in props) {
        fillStroke(Path().apply { addRect(Rect(236f, 124f, 344f, 196f)) }, Color(0xFF111820), 1.6f)
        drawRect(Color(0xFFF7F9FB), Offset(240f, 128f), Size(100f, 64f))
        line(Path().apply { moveTo(246f, 140f); lineTo(266f, 150f); lineTo(282f, 144f); lineTo(300f, 172f); lineTo(334f, 184f) }, 2f, Color(0xFFC0392B))
        drawRect(Color(0xFF55606C), Offset(282f, 196f), Size(16f, 14f))
    }
    if ("chart_up" in props) {
        fillStroke(Path().apply { addRect(Rect(236f, 124f, 344f, 196f)) }, Color(0xFF111820), 1.6f)
        drawRect(Color(0xFFF7F9FB), Offset(240f, 128f), Size(100f, 64f))
        line(Path().apply { moveTo(246f, 180f); lineTo(266f, 170f); lineTo(282f, 186f); lineTo(300f, 160f); lineTo(334f, 150f) }, 2f, Color(0xFF2E8C5A))
        drawRect(Color(0xFF55606C), Offset(282f, 196f), Size(16f, 14f))
    }
    if ("contract" in props) {
        fillStroke(Path().apply { addRect(Rect(130f, 182f, 230f, 228f)) }, Color(0xFFF7F4EC), 1.4f)
        for (i in 0 until 3) {
            val yy = 190f + i * 12f
            fillStroke(Path().apply { addRect(Rect(138f, yy, 146f, yy + 8f)) }, Color.White, 1f)
            line(Path().apply { moveTo(139.5f, yy + 4f); lineTo(141.5f, yy + 7f); lineTo(145f, yy + 1f) }, 1.4f, Color(0xFF1F5FA8))
            drawLine(Color(0xFFB9C1CC), Offset(152f, yy + 4f), Offset(220f, yy + 4f), 1.6f)
        }
    }
    if ("phone" in props && kind != "phone") {
        fillStroke(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(300f, 160f, 326f, 206f), CornerRadius(4f))) }, Color(0xFF2A2D34), 1.4f)
        drawRect(Color(0xFFBFE0F0), Offset(303f, 165f), Size(20f, 34f))
    }
    if ("chart_flat" in props) {
        fillStroke(Path().apply { addRect(Rect(226f, 120f, 344f, 222f)) }, Color(0xFFF7F9FB), 1.4f)
        text(tm, "Dashboard: 50%", 232f, 124f, k, 9f, Color(0xFF333333), bold = true)
        drawRect(Color(0xFFDDE4EC), Offset(236f, 150f), Size(96f, 12f))
        drawRect(Color(0xFFF2A541), Offset(236f, 150f), Size(48f, 12f))
        text(tm, "3 months in", 236f, 172f, k, 9f, Color(0xFF555555))
    }
    if ("chart_split" in props) {
        fillStroke(Path().apply { addRect(Rect(226f, 120f, 344f, 222f)) }, Color(0xFFF7F9FB), 1.4f)
        text(tm, "A/B test · 3,000 sent", 232f, 124f, k, 9f, Color(0xFF333333), bold = true)
        drawRect(Color(0xFF4A90C2), Offset(250f, 200f - 44f), Size(30f, 44f))
        drawRect(Color(0xFFF2A541), Offset(294f, 200f - 40f), Size(30f, 40f))
        text(tm, "A", 260f, 202f, k, 9f, Color(0xFF333333), bold = true)
        text(tm, "B", 304f, 202f, k, 9f, Color(0xFF333333), bold = true)
    }
    if ("chart_conv" in props) {
        fillStroke(Path().apply { addRect(Rect(226f, 120f, 344f, 222f)) }, Color(0xFFF7F9FB), 1.4f)
        text(tm, "Spring campaign", 232f, 124f, k, 9f, Color(0xFF333333), bold = true)
        text(tm, "0.4%", 250f, 142f, k, 24f, Color(0xFFC0392B), bold = true)
        text(tm, "conversion · target 2%", 232f, 180f, k, 8f, Color(0xFF555555))
    }
}
