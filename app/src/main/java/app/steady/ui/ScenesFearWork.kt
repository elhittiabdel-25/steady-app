package app.steady.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------- fear

internal val sc1 = scene(
    "You speak. Inside, your voice feels shaky.",
    "You assume everyone can see it.",
    "The audience sees someone fairly calm.",
    "Your nerves show far less than they feel.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.22f, base, Pal.amber, 1.5f, dx = if (b <= 1) sin(t * 25f) * 1.2f * u else 0f)
    if (b <= 1) shakes(you, if (b == 0) appear(p) else 1f, t)
    val heads = listOf(0.58f, 0.74f, 0.9f).map { man(it, base, kGrey, 1.15f) }
    if (b == 1) think(tm, "They can all see me shaking.", you, 0.3f, false, appear(p), 0.5f)
    if (b == 2) think(tm, "Seems fine.", heads[1], 0.72f, true, appear(p), 0.36f)
    if (b == 3) bars(tm, "how nervous you feel", 0.9f, Pal.amber, "how nervous you look", 0.35f, kTeal, appear(p, 0.5f), size.height * 0.08f)
}

internal val sc2 = scene(
    "You walk in wearing an embarrassing T-shirt.",
    "It feels like a spotlight is on you.",
    "In the study, far fewer noticed than people guessed.",
    "Everyone is busy with their own spotlight.",
) { b, p, t, tm ->
    val base = ground()
    val youX = if (b == 0) lerp(0.05f, 0.45f, ease(p)) else 0.45f
    val coneW = when (b) { 1 -> lerp(0.05f, 0.2f, appear(p)); 2 -> lerp(0.2f, 0.09f, appear(p)); 3 -> 0.09f; else -> 0f }
    if (coneW > 0f) {
        val cone = Path().apply { moveTo(fx(youX), 0f); lineTo(fx(youX - coneW), base); lineTo(fx(youX + coneW), base); close() }
        drawPath(cone, Pal.amber.copy(alpha = 0.18f))
    }
    val others = listOf(0.12f, 0.75f, 0.9f)
    if (b == 3) others.forEach { f ->
        val cone = Path().apply { moveTo(fx(f), 0f); lineTo(fx(f - 0.07f), base); lineTo(fx(f + 0.07f), base); close() }
        drawPath(cone, kTeal.copy(alpha = 0.14f * appear(p)))
    }
    val you = man(youX, base, Pal.amber, 1.5f)
    drawRoundRect(kPink, Offset(you.x - 6f * u, you.y + 22f * u), Size(12f * u, 10f * u), CornerRadius(2f * u))
    others.forEach { man(it, base, kGrey, 1.2f) }
    if (b == 1) label(tm, "!", Offset(you.x + 18f * u, you.y - 14f * u), kRed, 16f, bold = true, alpha = appear(p))
    if (b == 2) bars(tm, "you guessed", 0.5f, Pal.amber, "really noticed", 0.25f, kTeal, appear(p, 0.5f), size.height * 0.06f)
}

internal val sc3 = scene(
    "It starts with a prediction: \"I'll mess this up.\"",
    "Attention turns inward, and you reach for safety behaviors.",
    "Less attention is left for the talk, so you stumble.",
    "Break any link: look outward, drop one safety behavior.",
) { b, p, t, tm ->
    val c = Offset(fx(0.5f), size.height * 0.5f)
    val r = size.height * 0.33f
    val names = listOf("Predict failure", "Look inward", "Safety behavior", "Stumble")
    val pts = (0..3).map { i -> val ang = -PIf / 2 + i * PIf / 2; Offset(c.x + r * 1.5f * cos(ang), c.y + r * sin(ang)) }
    drawCircle(kLine, r * 1.05f, c, style = Stroke(2f * u))
    val dot = (t * 0.35f) % 1f
    val ang = -PIf / 2 + dot * 2 * PIf
    if (b < 3) drawCircle(kRed, 5f * u, Offset(c.x + r * 1.05f * cos(ang), c.y + r * 1.05f * sin(ang)))
    pts.forEachIndexed { i, pt ->
        val active = b < 3 && (i == b || (b == 2 && i == 3))
        chip(tm, names[i], pt, if (active) Pal.amber else kSlate, if (active) Pal.ink else kPaper, 1f, 0.3f, 20f, 10.5f)
    }
    if (b == 3) {
        val a = appear(p)
        cross(Offset((pts[1].x + pts[2].x) / 2, (pts[1].y + pts[2].y) / 2), a)
        chip(tm, "Look outward", c, kTeal, Pal.ink, a, 0.3f, 20f, 10.5f)
    }
}

internal val sc4 = scene(
    "Rehearsing ten times, avoiding eyes, speaking fast.",
    "They feel like a shield.",
    "But they make you look less at ease, and the fear stays.",
    "Drop the shield. You were fine without it.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.3f, base, Pal.amber, 1.5f)
    val other = man(0.82f, base, kGrey, 1.3f)
    val shieldX = when (b) { 0 -> lerp(0.7f, 0.42f, appear(p, 0.6f)); 3 -> lerp(0.42f, 0.42f, 1f); else -> 0.42f }
    val shieldA = if (b == 3) 1f - appear(p, 0.5f) else 1f
    val dy = if (b == 3) ease(p) * 50f * u else 0f
    drawRoundRect(kBlue.copy(alpha = 0.55f * shieldA), Offset(fx(shieldX) - 7f * u, base - 70f * u + dy), Size(14f * u, 62f * u), CornerRadius(6f * u))
    if (b == 0) {
        val items = listOf("rehearse x10", "avoid eyes", "speak fast")
        items.forEachIndexed { i, s -> chip(tm, s, Offset(fx(0.62f), size.height * (0.12f + i * 0.14f)), kSlate, kPaper, appear(p - i * 0.15f), 0.32f, 18f, 10f) }
    }
    if (b == 2) think(tm, "Seems distant...", other, 0.72f, false, appear(p), 0.38f)
    if (b == 3) tick(Offset(you.x, you.y - 30f * u), appear(p - 0.4f))
}

internal val sc5 = scene(
    "You stay silent. Instant relief.",
    "Relief teaches your brain: that was dangerous.",
    "Next time, the fear is bigger. Instead, speak up.",
    "Each time you face it, the fear shrinks.",
) { b, p, t, tm ->
    val base = ground()
    val youF = when (b) { 0 -> lerp(0.45f, 0.25f, ease(p)); 1 -> 0.25f; 2 -> lerp(0.25f, 0.5f, ease(p)); else -> 0.5f }
    val you = man(youF, base, Pal.amber, 1.5f)
    drawRoundRect(kSlate, Offset(fx(0.68f), base - 70f * u), Size(fx(0.14f), 70f * u), CornerRadius(3f * u))
    label(tm, "meeting", Offset(fx(0.75f), base - 76f * u), kSoft, 10f)
    val r = when (b) { 0 -> 12f; 1 -> lerp(12f, 26f, ease(p)); 2 -> 26f; else -> lerp(26f, 8f, ease(p)) } * u
    blob(Offset(fx(0.6f), size.height * 0.28f), r + bob(t) * u)
    if (b == 0) label(tm, "phew", Offset(you.x, you.y - 22f * u), kSoft, 12f, alpha = appear(p))
    if (b == 2) say(tm, "I have a point.", you, 0.38f, appear(p - 0.3f), wide = 0.34f)
}

internal val sc6 = scene(
    "While you wait, dread climbs.",
    "It usually peaks just before you start.",
    "Once you begin, it falls.",
    "Log both numbers: dread before, and during.",
) { b, p, t, tm ->
    val x0 = fx(0.08f); val x1 = fx(0.92f)
    val y0 = size.height * 0.82f; val hgt = size.height * 0.62f
    drawLine(kLine, Offset(x0, y0), Offset(x1, y0), 2f * u)
    fun curve(x: Float): Float = if (x < 0.5f) 0.15f + 0.8f * ease(x / 0.5f) else 0.95f - 0.6f * ease((x - 0.5f) / 0.5f)
    val upTo = when (b) { 0 -> 0.4f * ease(p); 1 -> 0.4f + 0.1f * ease(p); 2 -> 0.5f + 0.5f * ease(p); else -> 1f }
    val path = Path()
    val n = 60
    for (i in 0..n) {
        val x = upTo * i / n
        val pt = Offset(lerp(x0, x1, x), y0 - hgt * curve(x))
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    drawPath(path, Pal.amber, style = Stroke(3f * u, cap = StrokeCap.Round))
    val startX = lerp(x0, x1, 0.5f)
    dashed(Offset(startX, y0), Offset(startX, y0 - hgt * 1.05f), kSoft, if (b >= 1) 0.7f else 0.25f)
    label(tm, "you start", Offset(startX, y0 + 9f * u), kSoft, 9.5f)
    label(tm, "waiting", Offset(lerp(x0, x1, 0.22f), y0 + 9f * u), kGrey, 9.5f)
    label(tm, "speaking", Offset(lerp(x0, x1, 0.78f), y0 + 9f * u), kGrey, 9.5f)
    if (b == 3) {
        chip(tm, "before: 8", Offset(fx(0.3f), size.height * 0.12f), Pal.amber, Pal.ink, appear(p), 0.24f, 20f)
        chip(tm, "during: 4", Offset(fx(0.72f), size.height * 0.12f), kTeal, Pal.ink, appear(p - 0.2f), 0.24f, 20f)
    }
}

internal val sc8 = scene(
    "The meeting is over. You're home.",
    "You replay every word, again and again.",
    "It feels like learning, but it rehearses shame.",
    "Note one lesson, then stop the tape.",
) { b, p, t, tm ->
    val base = ground()
    drawRoundRect(kSlate, Offset(fx(0.08f), base - 22f * u), Size(fx(0.36f), 22f * u), CornerRadius(6f * u))
    val you = man(0.26f, base - 8f * u, Pal.amber, 1.4f, sad = b == 1 || b == 2)
    val tc = Offset(fx(0.66f), size.height * 0.32f)
    if (b in 1..2) {
        drawCircle(kSlate, 30f * u, tc)
        val rot = t * 4f
        for (k in 0..2) {
            val a0 = rot + k * 2 * PIf / 3
            drawCircle(kSoft, 4f * u, Offset(tc.x + 18f * u * cos(a0), tc.y + 18f * u * sin(a0)))
        }
        drawCircle(kRed, 4f * u, tc)
        label(tm, "\"Why did I say that?\"", Offset(tc.x, tc.y + 44f * u), kSoft, 10.5f, alpha = appear(p))
    }
    if (b == 2) blob(Offset(fx(0.9f), size.height * 0.62f), lerp(8f, 18f, ease(p)) * u)
    if (b == 3) {
        paper(Offset(tc.x - 26f * u, tc.y - 24f * u), 52f * u, 46f * u, appear(p), 3, kTeal)
        label(tm, "1 lesson", Offset(tc.x, tc.y + 34f * u), kTeal, 11f, alpha = appear(p))
        tick(Offset(you.x, you.y - 26f * u), appear(p - 0.4f), 9f)
    }
}

// ---------------------------------------------------------------- work

internal val sc9 = scene(
    "You wait for the perfect moment to speak...",
    "...pressure builds, and the moment passes.",
    "Say one prepared sentence in the first 10 minutes.",
    "Your voice is in the room. The pressure drops.",
) { b, p, t, tm ->
    val base = size.height * 0.84f
    table(base - 10f * u)
    val you = man(0.3f, base - 10f * u, Pal.amber, 1.3f)
    man(0.55f, base - 10f * u, kGrey, 1.3f); man(0.78f, base - 10f * u, kGrey, 1.3f)
    val v = when (b) { 0 -> lerp(0.2f, 0.6f, p); 1 -> lerp(0.6f, 0.95f, p); 2 -> 0.95f - 0.5f * ease(p); else -> lerp(0.45f, 0.2f, ease(p)) }
    gauge(tm, fx(0.06f), size.height * 0.1f, size.height * 0.5f, v, if (v > 0.7f) kRed else Pal.amber, "pressure")
    clockFace(Offset(fx(0.9f), size.height * 0.16f), 13f * u, (t * 0.25f) % 1f)
    if (b == 2) say(tm, "One point on the timeline:", you, 0.42f, appear(p), wide = 0.46f)
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

internal val sc10 = scene(
    "Rambling loses the room.",
    "1. Headline: \"I recommend Tuesday.\"",
    "2. Reason: \"It overlaps the peak.\"",
    "3. Ask: \"I need a decision today.\"",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.2f, base, Pal.amber, 1.5f)
    man(0.86f, base, kGrey, 1.2f)
    if (b == 0) {
        val path = Path()
        path.moveTo(you.x + 18f * u, you.y)
        for (i in 1..40) {
            val q = i / 40f * ease(p)
            path.lineTo(you.x + 18f * u + q * fx(0.5f), you.y - 20f * u + sin(q * 30f) * 14f * u + cos(q * 13f) * 8f * u)
        }
        drawPath(path, kGrey, style = Stroke(2f * u))
    }
    val blocks = listOf("Headline", "Reason", "Ask")
    blocks.forEachIndexed { i, s ->
        val a = when { b > i + 1 -> 1f; b == i + 1 -> appear(p); else -> 0f }
        val col = if (b == i + 1) Pal.amber else kSlate
        chip(tm, s, Offset(fx(0.55f), size.height * (0.66f - i * 0.2f)), col, if (b == i + 1) Pal.ink else kPaper, a, 0.34f, 24f, 12f)
    }
}

internal val sc11 = scene(
    "\"Sorry, just a quick thing...\"",
    "It signals your point is a bother before they hear it.",
    "Start directly: \"One point on the budget.\"",
    "Just as polite, and it lands.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val other = man(0.78f, base, kGrey, 1.4f, dx = if (b == 3) -6f * u * ease(p) else 0f)
    if (b <= 1) {
        say(tm, "Sorry, just a quick thing...", you, 0.38f, if (b == 0) appear(p) else 1f, wide = 0.52f)
        if (b == 1) think(tm, "Minor, then.", other, 0.74f, false, appear(p), 0.3f)
    } else {
        say(tm, "One point on the budget.", you, 0.38f, if (b == 2) appear(p) else 1f, wide = 0.48f)
        if (b == 3) think(tm, "Go on.", other, 0.76f, true, appear(p), 0.26f)
    }
}

internal val sc12 = scene(
    "No new idea to bring yet? That's fine.",
    "Ask: \"Just to check: you want X by Friday?\"",
    "It helps the whole group.",
    "And your voice is in the room.",
) { b, p, t, tm ->
    val base = size.height * 0.86f
    table(base - 10f * u)
    val you = man(0.22f, base - 10f * u, Pal.amber, 1.3f)
    val heads = listOf(0.5f, 0.68f, 0.86f).mapIndexed { i, f -> man(f, base - 10f * u, kGrey, 1.3f, dy = if (b == 2) -bob(t * 2f, i * 0.2f).coerceAtLeast(0f) * 3f * u else 0f) }
    if (b == 1) say(tm, "You want X by Friday?", you, 0.36f, appear(p), wide = 0.44f)
    if (b == 2) heads.forEachIndexed { i, h -> tick(Offset(h.x, h.y - 24f * u), appear(p - i * 0.15f), 7f) }
    if (b == 3) { chip(tm, "you spoke", Offset(you.x, you.y - 30f * u), Pal.amber, Pal.ink, appear(p), 0.24f, 20f) }
}

internal val sc13 = scene(
    "Mid-sentence, your mind goes blank.",
    "From inside, two seconds feel endless.",
    "To listeners, a pause sounds like thinking.",
    "Pause, breathe, then continue.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val other = man(0.78f, base, kGrey, 1.4f)
    val speed = if (b == 1) 2.5f else 0.25f
    clockFace(Offset(fx(0.5f), size.height * 0.2f), 16f * u, (t * speed) % 1f, if (b <= 1) 1f else 0.4f)
    if (b == 0) say(tm, "...", you, 0.3f, appear(p), wide = 0.18f)
    if (b == 1) label(tm, "endless", Offset(fx(0.5f), size.height * 0.2f + 26f * u), kRed, 11f, alpha = appear(p))
    if (b == 2) think(tm, "Thoughtful.", other, 0.76f, true, appear(p), 0.3f)
    if (b == 3) say(tm, "So, the plan is...", you, 0.34f, appear(p - 0.3f), wide = 0.4f)
}

internal val sc14 = scene(
    "The meeting ends. You said less than you wanted.",
    "Within 2 hours, write a short summary.",
    "Send it to the people who were there.",
    "Your thinking is now on record.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.2f, base, Pal.amber, 1.5f, sad = b == 0)
    val people = listOf(0.66f, 0.8f, 0.94f).map { man(it, base, kGrey, 1.1f) }
    val doc = Offset(fx(0.32f), size.height * 0.18f)
    if (b == 1) {
        paper(doc, 44f * u, 54f * u, appear(p), (1 + (p * 4).toInt()).coerceAtMost(4))
        clockFace(Offset(fx(0.55f), size.height * 0.3f), 12f * u, p * 0.33f)
    }
    if (b == 2) {
        val q = ease(p)
        val x = lerp(doc.x + 22f * u, fx(0.8f), q)
        val y = lerp(doc.y + 20f * u, size.height * 0.2f, q) - sin(q * PIf) * 20f * u
        drawRoundRect(kPaper, Offset(x - 12f * u, y - 8f * u), Size(24f * u, 16f * u), CornerRadius(2f * u))
        drawLine(kGrey, Offset(x - 12f * u, y - 8f * u), Offset(x, y + 1f * u), 1.5f * u)
        drawLine(kGrey, Offset(x + 12f * u, y - 8f * u), Offset(x, y + 1f * u), 1.5f * u)
    }
    if (b == 3) people.forEachIndexed { i, h -> tick(Offset(h.x, h.y - 22f * u), appear(p - i * 0.12f), 7f) }
    if (b == 3) paper(doc, 44f * u, 54f * u, 1f, 4, Pal.amber)
}

internal val sc15 = scene(
    "The day before: send your proposal to the decision-maker.",
    "They read it calmly, with time to think.",
    "In the meeting, they already know it.",
    "The meeting confirms it. Lower stakes for you.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.22f, base, Pal.amber, 1.5f)
    val boss = man(0.75f, base, kTeal, 1.5f)
    label(tm, if (b <= 1) "the day before" else "the meeting", Offset(fx(0.5f), size.height * 0.08f), kSoft, 11f)
    if (b == 0) {
        val q = ease(p)
        paper(Offset(lerp(you.x + 12f * u, boss.x - 40f * u, q), you.y - 6f * u), 28f * u, 34f * u)
    }
    if (b == 1) paper(Offset(boss.x - 44f * u, boss.y), 28f * u, 34f * u, 1f, 3, kTeal)
    if (b >= 2) table(base - 34f * u, 0.3f, 0.7f)
    if (b == 2) think(tm, "I've read this. Makes sense.", boss, 0.7f, true, appear(p), 0.48f)
    if (b == 3) { say(tm, "Agreed.", boss, 0.72f, appear(p), kMint, kTealDark, 0.22f); tick(Offset(you.x, you.y - 26f * u), appear(p - 0.3f), 9f) }
}

internal val sc16 = scene(
    "\"What's the exact figure?\" You don't know it.",
    "Say: \"I don't know yet. I'll send it by 3pm.\"",
    "Then send it before 3pm.",
    "A clear \"not yet\", kept on time, builds trust.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val boss = man(0.76f, base, kGrey, 1.5f)
    if (b == 0) say(tm, "What's the exact figure?", boss, 0.7f, appear(p), wide = 0.46f)
    if (b == 1) say(tm, "I don't know yet. I'll send it by 3pm.", you, 0.4f, appear(p), wide = 0.6f)
    val cc = Offset(fx(0.5f), size.height * 0.62f)
    if (b == 2) {
        clockFace(cc, 14f * u, lerp(0.1f, 0.24f, p))
        val q = ease(p)
        drawRoundRect(kPaper, Offset(lerp(you.x, boss.x, q) - 10f * u, you.y - 30f * u - sin(q * PIf) * 16f * u), Size(20f * u, 13f * u), CornerRadius(2f * u))
    }
    if (b == 3) bars(tm, "trust", 0.85f, kTeal, "trust after a guess", 0.35f, kGrey, appear(p, 0.5f), size.height * 0.08f)
}
