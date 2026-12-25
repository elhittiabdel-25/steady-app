package app.steady.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.sin

// ---------------------------------------------------------------- pressure

internal val sc38 = scene(
    "Before you speak, your heart races.",
    "\"Calm down\" barely moves the needle.",
    "Say instead: \"I am excited.\"",
    "Same energy, now pointed forward.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val beat = 1f + 0.15f * abs(sin(t * 7f))
    heart(Offset(you.x, you.y + 22f * u), 6f * u * beat, kRed)
    val v = if (b == 1) 0.85f - 0.08f * appear(p) else 0.85f
    val col = if (b >= 2) Pal.amber else kRed
    gauge(tm, fx(0.85f), size.height * 0.1f, size.height * 0.55f, v, col, if (b >= 2) "excited" else "anxious")
    if (b == 1) say(tm, "Calm down...", you, 0.36f, appear(p), wide = 0.3f)
    if (b == 2) say(tm, "I am excited.", you, 0.36f, appear(p), Pal.amber, Pal.ink, 0.3f)
    if (b == 3) arrow(Offset(you.x + 20f * u, you.y), Offset(fx(0.65f), you.y), Pal.amber, appear(p))
}

internal val sc39 = scene(
    "A racing heart before an exam or a talk.",
    "It pumps more blood and oxygen to your brain.",
    "People taught this did better under stress.",
    "Treat the pounding as fuel.",
) { b, p, t, tm ->
    val c = Offset(fx(0.3f), size.height * 0.45f)
    val beat = 1f + 0.18f * abs(sin(t * 6f))
    heart(c, 22f * u * beat, kRed)
    if (b >= 1) {
        val bulb = Offset(fx(0.75f), size.height * 0.38f)
        for (i in 0..4) {
            val q = ((t * 0.8f + i * 0.2f) % 1f)
            drawCircle(kRed.copy(alpha = if (b == 1) appear(p) else 1f), 3.5f * u, Offset(lerp(c.x + 26f * u, bulb.x - 22f * u, q), lerp(c.y, bulb.y, q)))
        }
        val glow = if (b >= 2) (if (b == 2) appear(p) else 1f) else 0.2f
        drawCircle(Pal.amber.copy(alpha = 0.2f * glow), 34f * u, bulb)
        drawCircle(Pal.amber.copy(alpha = 0.4f + 0.6f * glow), 18f * u, bulb)
        drawRoundRect(kSoft, Offset(bulb.x - 7f * u, bulb.y + 16f * u), Size(14f * u, 10f * u), CornerRadius(2f * u))
    }
    if (b == 3) label(tm, "fuel", Offset(fx(0.52f), size.height * 0.8f), Pal.amber, 13f, bold = true, alpha = appear(p))
}

internal val sc40 = scene(
    "Breathe in through the nose.",
    "Then a second short sniff in.",
    "Breathe out slowly through the mouth.",
    "One or two rounds before a meeting.",
) { b, p, t, tm ->
    val c = Offset(fx(0.5f), size.height * 0.45f)
    val r = when (b) { 0 -> lerp(20f, 34f, ease(p)); 1 -> lerp(34f, 40f, ease(p)); 2 -> lerp(40f, 20f, ease(p)); else -> 20f + 10f * (0.5f + 0.5f * sin(t * 2f)) } * u
    drawCircle(kTeal.copy(alpha = 0.18f), r * 1.35f, c)
    drawCircle(kTeal, r, c)
    label(tm, when (b) { 0 -> "in"; 1 -> "in again"; 2 -> "out, slowly"; else -> "" }, c, Pal.ink, 12f, bold = true)
    val steps = listOf("in", "in", "out")
    steps.forEachIndexed { i, s ->
        val on = b == i || b == 3
        chip(tm, s, Offset(fx(0.2f + i * 0.3f), size.height * 0.9f), if (on) kTeal else kSlate, if (on) Pal.ink else kPaper, 1f, if (i == 2) 0.28f else 0.16f, 18f, 10.5f)
    }
}

internal val sc41 = scene(
    "Your hand shakes a little.",
    "You fight it. It gets louder.",
    "Let it be there, and carry on.",
    "Left alone, it settles sooner.",
) { b, p, t, tm ->
    val y = size.height * 0.45f
    val amp = when (b) { 0 -> 6f; 1 -> lerp(6f, 22f, ease(p)); 2 -> lerp(22f, 12f, ease(p)); else -> lerp(12f, 2f, ease(p)) } * u
    val path = Path()
    val n = 80
    for (i in 0..n) {
        val x = fx(0.05f) + fx(0.9f) * i / n
        val yy = y + amp * sin(i * 0.6f + t * 12f)
        if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
    }
    drawPath(path, if (b == 1) kRed else Pal.amber, style = Stroke(2.5f * u))
    if (b == 1) label(tm, "stop shaking!", Offset(fx(0.5f), size.height * 0.12f), kRed, 12f, alpha = appear(p))
    if (b == 2) label(tm, "okay, you can stay", Offset(fx(0.5f), size.height * 0.12f), kTeal, 12f, alpha = appear(p))
    if (b == 3) tick(Offset(fx(0.5f), size.height * 0.8f), appear(p))
}

internal val sc42 = scene(
    "Jog on the spot to raise your heart rate.",
    "Heart pounding, start speaking.",
    "Uncomfortable, but safe.",
    "You can still talk through it.",
) { b, p, t, tm ->
    val base = ground()
    val jog = if (b == 0) abs(sin(t * 10f)) * 6f * u else 0f
    val you = man(0.3f, base, Pal.amber, 1.5f, dy = -jog)
    val bpm = when (b) { 0 -> lerp(70f, 130f, p); else -> lerp(130f, 105f, if (b == 3) p else 0f) }.toInt()
    val hb = 1f + 0.15f * abs(sin(t * bpm / 20f))
    heart(Offset(fx(0.78f), size.height * 0.3f), 14f * u * hb, kRed)
    label(tm, "$bpm bpm", Offset(fx(0.78f), size.height * 0.3f + 26f * u), kRed, 11f, bold = true)
    if (b >= 1) say(tm, "Today I want to show you...", you, 0.36f, if (b == 1) appear(p) else 1f, wide = 0.5f)
    if (b == 3) tick(Offset(fx(0.78f), size.height * 0.72f), appear(p))
}

internal val sc43 = scene(
    "A full night with deep sleep...",
    "...and the next day, anxiety is lower.",
    "After a short night, anxiety rises.",
    "Protect your sleep before big days.",
) { b, p, t, tm ->
    val base = ground()
    drawRoundRect(kSlate, Offset(fx(0.08f), base - 20f * u), Size(fx(0.38f), 20f * u), CornerRadius(5f * u))
    val night = b == 0 || b == 2
    if (night) {
        drawCircle(kSoft, 12f * u, Offset(fx(0.2f), size.height * 0.16f))
        drawCircle(Pal.ink, 10f * u, Offset(fx(0.2f) + 6f * u, size.height * 0.16f - 3f * u))
        label(tm, if (b == 0) "8 h" else "4 h", Offset(fx(0.3f), size.height * 0.16f), kSoft, 11f)
        for (k in 0..2) label(tm, "z", Offset(fx(0.32f) + k * 10f * u, base - 30f * u - k * 10f * u - (t * 8f % 10f) * u), kSoft, 10f + k * 2f)
        fig(fx(0.27f), base - 10f * u, u * 1.1f, Pal.amber, alpha = 0.6f)
    } else {
        man(0.25f, base, Pal.amber, 1.5f)
    }
    val v = when (b) { 0 -> 0.4f; 1 -> lerp(0.4f, 0.25f, ease(p)); 2 -> lerp(0.25f, 0.75f, ease(p)); else -> 0.3f }
    gauge(tm, fx(0.8f), size.height * 0.1f, size.height * 0.55f, v, if (v > 0.55f) kRed else kTeal, "anxiety")
    if (b == 3) tick(Offset(fx(0.55f), size.height * 0.3f), appear(p))
}

internal val sc44 = scene(
    "Anxiety builds up in the body.",
    "A brisk walk.",
    "Movement most days lowers anxiety symptoms.",
    "A walk counts. It doesn't have to be a gym.",
) { b, p, t, tm ->
    val base = ground()
    val walkF = when (b) { 0 -> 0.15f; 1 -> lerp(0.15f, 0.55f, p); 2 -> lerp(0.55f, 0.8f, p); else -> 0.8f }
    val step = if (b in 1..2) abs(sin(t * 8f)) * 3f * u else 0f
    val you = man(walkF, base, Pal.amber, 1.5f, dy = -step)
    val r = when (b) { 0 -> 22f; 1 -> lerp(22f, 14f, p); 2 -> lerp(14f, 6f, p); else -> 6f } * u
    drawCircle(kGrey.copy(alpha = 0.7f), r, Offset(you.x, you.y - 30f * u))
    for (i in 0..3) drawCircle(kGreen, (4f + i) * u, Offset(fx(0.1f + i * 0.27f), base - 10f * u - i * 3f * u))
    if (b == 3) tick(Offset(you.x, you.y - 30f * u), appear(p), 9f)
}

// ---------------------------------------------------------------- authority

internal val sc45 = scene(
    "\"Um, I sort of think maybe it's X?\"",
    "Hedges and a rising tone lower credibility.",
    "\"The data shows X.\"",
    "Same facts, plainly stated: more credible.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val v = when (b) { 0 -> 0.5f; 1 -> lerp(0.5f, 0.25f, ease(p)); 2 -> lerp(0.25f, 0.8f, ease(p)); else -> 0.8f }
    gauge(tm, fx(0.85f), size.height * 0.1f, size.height * 0.55f, v, if (v < 0.4f) kRed else kTeal, "credibility")
    if (b <= 1) say(tm, "Um, I sort of think maybe it's X?", you, 0.4f, if (b == 0) appear(p) else 1f, wide = 0.58f)
    else say(tm, "The data shows X.", you, 0.36f, if (b == 2) appear(p) else 1f, Pal.amber, Pal.ink, 0.36f)
}

internal val sc46 = scene(
    "People judge others on two things.",
    "Can this person do the job? (competence)",
    "Do they mean well? (warmth)",
    "Respect comes from both together.",
) { b, p, t, tm ->
    val o = Offset(fx(0.2f), size.height * 0.85f)
    val w = fx(0.62f); val h = size.height * 0.72f
    arrow(o, Offset(o.x, o.y - h), if (b == 1) Pal.amber else kSoft)
    arrow(o, Offset(o.x + w, o.y), if (b == 2) kTeal else kSoft)
    label(tm, "competence", Offset(o.x + 34f * u, o.y - h + 4f * u), if (b == 1) Pal.amber else kSoft, 10f)
    label(tm, "warmth", Offset(o.x + w - 10f * u, o.y + 10f * u), if (b == 2) kTeal else kSoft, 10f)
    val target = when (b) { 0 -> Offset(0.2f, 0.2f); 1 -> Offset(0.2f, 0.85f); 2 -> Offset(0.85f, 0.2f); else -> Offset(0.85f, 0.85f) }
    val prev = when (b) { 0 -> Offset(0.85f, 0.85f); 1 -> Offset(0.2f, 0.2f); 2 -> Offset(0.2f, 0.85f); else -> Offset(0.85f, 0.2f) }
    val q = ease(p / 0.6f)
    val dot = Offset(o.x + w * lerp(prev.x, target.x, q), o.y - h * lerp(prev.y, target.y, q))
    if (b == 3) drawRoundRect(kTealDark.copy(alpha = 0.4f * appear(p)), Offset(o.x + w * 0.55f, o.y - h), Size(w * 0.45f, h * 0.45f), CornerRadius(8f * u))
    drawCircle(Pal.amber, 9f * u, dot)
    if (b == 3) label(tm, "respect", Offset(o.x + w * 0.78f, o.y - h * 0.62f), kMint, 11f, bold = true, alpha = appear(p))
}

internal val sc47 = scene(
    "\"I'll send it by Friday.\"",
    "Friday comes. You deliver, on time.",
    "Again, next week. Small promises, kept.",
    "That is how integrity becomes visible.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.22f, base, Pal.amber, 1.5f)
    val other = man(0.82f, base, kTeal, 1.4f)
    if (b == 0) say(tm, "I'll send it by Friday.", you, 0.34f, appear(p), wide = 0.42f)
    val days = listOf("M", "T", "W", "T", "F")
    days.forEachIndexed { i, d ->
        val c = Offset(fx(0.32f + i * 0.08f), size.height * 0.1f)
        drawRoundRect(if (i == 4) Pal.amber else kSlate, Offset(c.x - 10f * u, c.y - 10f * u), Size(20f * u, 20f * u), CornerRadius(4f * u))
        label(tm, d, c, if (i == 4) Pal.ink else kPaper, 10f)
    }
    if (b == 1) { val q = ease(p); paper(Offset(lerp(you.x, other.x - 30f * u, q), you.y), 24f * u, 30f * u) }
    if (b >= 1) tick(Offset(fx(0.64f), size.height * 0.1f - 18f * u), if (b == 1) appear(p - 0.5f) else 1f, 7f)
    if (b >= 2) bars(tm, "trust", if (b == 2) lerp(0.5f, 0.75f, ease(p)) else lerp(0.75f, 0.9f, ease(p)), kTeal, "", 0f, kTeal, 1f, size.height * 0.3f)
}

internal val sc48 = scene(
    "\"I went to Lisbon last week.\"",
    "Ask a follow-up: \"What surprised you there?\"",
    "They light up. People like those who ask follow-ups.",
    "And your attention is off yourself.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val other = man(0.75f, base, kTeal, 1.5f)
    if (b == 0) say(tm, "I went to Lisbon last week.", other, 0.68f, appear(p), wide = 0.48f)
    if (b == 1) say(tm, "What surprised you there?", you, 0.34f, appear(p), wide = 0.46f)
    if (b == 2) { heart(Offset(other.x, other.y - 26f * u), 8f * u * appear(p), kPink); drawCircle(kYellow.copy(alpha = 0.25f * appear(p)), 30f * u, other) }
    if (b == 3) arrow(Offset(you.x + 16f * u, you.y), Offset(other.x - 16f * u, other.y), Pal.amber, appear(p))
}

internal val sc49 = scene(
    "\"It's going well.\" Vague, and easy to forget.",
    "Bring one number instead.",
    "\"Open rate is 3 points above last month.\"",
    "Concrete, and it shows you did the work.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.2f, base, Pal.amber, 1.5f)
    val board = Offset(fx(0.42f), size.height * 0.1f)
    drawRoundRect(kSlate, board, Size(fx(0.5f), size.height * 0.5f), CornerRadius(6f * u))
    val mid = Offset(board.x + fx(0.25f), board.y + size.height * 0.25f)
    if (b == 0) {
        for (i in 0..2) drawCircle(kGrey.copy(alpha = 0.5f), (14f + i * 4f) * u, Offset(mid.x - 20f * u + i * 18f * u, mid.y + sin(t + i) * 4f * u))
        say(tm, "It's going well.", you, 0.26f, appear(p), wide = 0.32f)
    }
    if (b >= 1) label(tm, "+3 pts", mid, Pal.amber, 28f * (if (b == 1) appear(p) else 1f).coerceAtLeast(0.1f), bold = true)
    if (b >= 2) label(tm, "open rate vs last month", Offset(mid.x, mid.y + 30f * u), kSoft, 10f, alpha = if (b == 2) appear(p) else 1f)
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

internal val sc50 = scene(
    "\"I see one point differently.\"",
    "\"My concern is the deadline.\"",
    "\"Could we check last month's data?\"",
    "Polite, clear, and engaged.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.2f, base, Pal.amber, 1.5f)
    man(0.88f, base, kGrey, 1.3f)
    val parts = listOf("One point differently", "My concern is...", "Could we check...?")
    parts.forEachIndexed { i, s ->
        val a = when { b > i -> 1f; b == i -> appear(p); else -> 0f }
        val on = b == i
        chip(tm, s, Offset(fx(0.55f), size.height * (0.18f + i * 0.2f)), if (on) Pal.amber else kSlate, if (on) Pal.ink else kPaper, a, 0.44f, 22f)
    }
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

internal val sc51 = scene(
    "You know a little about many things.",
    "Pick one topic and make it consistently yours.",
    "People start to link that topic to you.",
    "And they come to you about it.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.5f, base, Pal.amber, 1.6f)
    if (b == 0) listOf(0.15f, 0.3f, 0.7f, 0.85f).forEachIndexed { i, f -> drawCircle(kSlate, 8f * u, Offset(fx(f), size.height * (0.15f + (i % 2) * 0.1f))) }
    if (b >= 1) {
        val a = if (b == 1) appear(p) else 1f
        chip(tm, "deliverability", Offset(you.x, you.y - 32f * u), Pal.amber, Pal.ink, a, 0.34f, 20f)
    }
    val others = listOf(0.1f, 0.9f)
    others.forEachIndexed { i, f ->
        val q = if (b == 3) ease(p) * 0.45f else 0f
        val h = man(lerp(f, 0.5f, q * (if (i == 0) 0.9f else 0.9f)), base, kGrey, 1.2f)
        if (b == 2) dashed(Offset(h.x, h.y), Offset(you.x, you.y - 32f * u), kTeal, appear(p))
    }
}

internal val sc52 = scene(
    "\"Can you take this by Friday?\"",
    "\"I can't by Friday, because of the launch.\"",
    "\"I can do Tuesday, or drop the report.\"",
    "A clear no with an option protects your work.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val boss = man(0.78f, base, kTeal, 1.5f)
    if (b == 0) say(tm, "Can you take this by Friday?", boss, 0.66f, appear(p), wide = 0.5f)
    if (b == 1) say(tm, "Not by Friday: the launch.", you, 0.38f, appear(p), wide = 0.48f)
    if (b >= 2) {
        val a = if (b == 2) appear(p) else 1f
        chip(tm, "Tuesday", Offset(fx(0.36f), size.height * 0.16f), if (b == 3) kTeal else kSlate, if (b == 3) Pal.ink else kPaper, a, 0.24f, 22f)
        chip(tm, "drop the report", Offset(fx(0.66f), size.height * 0.16f), kSlate, kPaper, a, 0.3f, 22f)
    }
    if (b == 3) tick(Offset(fx(0.36f), size.height * 0.16f - 20f * u), appear(p), 7f)
}

// ---------------------------------------------------------------- myths

internal val sc53 = scene(
    "The claim: 2 minutes of a power pose changes your hormones.",
    "A bigger replication tested it.",
    "Result: no hormone change.",
    "At most, you feel a little more powerful.",
) { b, p, t, tm ->
    val base = ground()
    val head = man(0.28f, base, Pal.amber, 1.5f)
    drawLine(Pal.amber, Offset(head.x - 10f * u, head.y + 16f * u), Offset(head.x - 22f * u, head.y + 2f * u), 4f * u)
    drawLine(Pal.amber, Offset(head.x + 10f * u, head.y + 16f * u), Offset(head.x + 22f * u, head.y + 2f * u), 4f * u)
    chip(tm, "hormones up", Offset(fx(0.7f), size.height * 0.2f), kSlate, kPaper, if (b == 0) appear(p) else 1f, 0.34f)
    if (b >= 1) { val q = if (b == 1) (p * 3 % 1f) else 1f; drawRoundRect(kSoft, Offset(fx(0.56f), size.height * 0.4f), Size(fx(0.28f) * q, 6f * u), CornerRadius(3f * u)) }
    if (b >= 2) { cross(Offset(fx(0.7f), size.height * 0.2f), if (b == 2) appear(p) else 1f); chip(tm, "no change", Offset(fx(0.7f), size.height * 0.55f), kTeal, Pal.ink, if (b == 2) appear(p) else 1f, 0.3f) }
    if (b == 3) label(tm, "feels a bit stronger", Offset(head.x, head.y - 26f * u), kSoft, 10f, alpha = appear(p))
}

internal val sc54 = scene(
    "Nerves are high. Everyone says: \"Just relax.\"",
    "Once arousal is high, calming down is hard.",
    "Work with the energy instead.",
    "Use it to speak with energy.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.25f, base, Pal.amber, 1.5f)
    val v = when (b) { 0 -> 0.85f; 1 -> 0.85f - 0.1f * sin(p * PIf); else -> 0.85f }
    gauge(tm, fx(0.85f), size.height * 0.1f, size.height * 0.55f, v, if (b >= 2) Pal.amber else kRed, if (b >= 2) "energy" else "nerves")
    if (b == 0) say(tm, "Just relax!", Offset(fx(0.6f), you.y), 0.6f, appear(p), wide = 0.26f)
    if (b == 1) arrow(Offset(fx(0.72f), size.height * 0.2f), Offset(fx(0.72f), size.height * 0.2f + 30f * u * sin(p * PIf)), kSoft)
    if (b == 3) say(tm, "Let's begin!", you, 0.34f, appear(p), Pal.amber, Pal.ink, 0.28f)
}

internal val sc55 = scene(
    "The tip: picture the audience naked.",
    "No research supports it.",
    "It keeps your attention on images in your head.",
    "What helps: attention on the real people.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.22f, base, Pal.amber, 1.5f)
    val aud = listOf(0.6f, 0.75f, 0.9f).map { man(it, base, kGrey, 1.2f) }
    if (b <= 2) {
        think(tm, "imagine...", you, 0.28f, false, if (b == 0) appear(p) else 1f, 0.3f)
        if (b >= 1) cross(Offset(fx(0.28f), you.y - 49f * u), if (b == 1) appear(p) else 1f, 8f)
    }
    if (b == 2) blob(Offset(you.x, you.y - 8f * u), 0f)
    if (b == 3) aud.forEachIndexed { i, h -> dashed(Offset(you.x + 10f * u, you.y), h, kTeal, appear(p - i * 0.1f)) }
}

internal val sc56 = scene(
    "The myth: first feel confident, then act.",
    "So you wait... and wait.",
    "Really: act, gain experience, then confidence grows.",
    "Doing the thing builds the belief.",
) { b, p, t, tm ->
    val y = size.height * 0.4f
    if (b <= 1) {
        chip(tm, "confidence", Offset(fx(0.25f), y), kSlate, kPaper, 1f, 0.3f)
        chip(tm, "action", Offset(fx(0.75f), y), kSlate, kPaper, 1f, 0.24f)
        arrow(Offset(fx(0.41f), y), Offset(fx(0.61f), y), kSoft)
        if (b == 1) { clockFace(Offset(fx(0.5f), size.height * 0.75f), 14f * u, (t * 0.6f) % 1f); cross(Offset(fx(0.51f), y), appear(p)) }
    } else {
        val names = listOf("action", "experience", "confidence")
        names.forEachIndexed { i, s ->
            val a = if (b == 2) appear(p - i * 0.2f) else 1f
            chip(tm, s, Offset(fx(0.18f + i * 0.32f), y), if (i == 2) kTeal else Pal.amber, Pal.ink, a, 0.28f)
            if (i < 2) arrow(Offset(fx(0.33f + i * 0.32f), y), Offset(fx(0.37f + i * 0.32f), y), kSoft, a)
        }
        if (b == 3) arrow(Offset(fx(0.82f), y + 16f * u), Offset(fx(0.18f), y + 16f * u), kSoft, appear(p))
    }
}

internal val sc57 = scene(
    "You repeat: \"I am a lovable person.\"",
    "Deep down, you don't believe it.",
    "For people with low self-esteem, it backfired.",
    "Try a believable line: \"I'm learning to do this.\"",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.28f, base, Pal.amber, 1.5f, sad = b == 2)
    drawRoundRect(Color(0xFF8A96A3).copy(alpha = 0.35f), Offset(fx(0.6f), size.height * 0.15f), Size(fx(0.26f), size.height * 0.65f), CornerRadius(30f * u))
    if (b <= 1) say(tm, "I am a lovable person.", you, 0.4f, if (b == 0) appear(p) else 1f, wide = 0.44f)
    if (b == 1) label(tm, "really?", Offset(fx(0.73f), size.height * 0.46f), kRed, 13f, alpha = appear(p))
    if (b == 2) bars(tm, "what you say", 0.9f, Pal.amber, "what you believe", 0.25f, kGrey, appear(p, 0.5f), size.height * 0.06f)
    if (b == 3) say(tm, "I'm learning to do this.", you, 0.4f, appear(p), kMint, kTealDark, 0.44f)
}

internal val sc58 = scene(
    "A quiet leader with a proactive team.",
    "The team brings ideas. The leader listens.",
    "Good ideas get taken up.",
    "Results were better than with loud leaders.",
) { b, p, t, tm ->
    val base = ground()
    val lead = man(0.5f, base, Pal.amber, 1.6f)
    val team = listOf(0.15f, 0.3f, 0.7f, 0.85f).map { man(it, base, kGrey, 1.15f) }
    if (b >= 1) team.forEachIndexed { i, h ->
        val a = if (b == 1) appear(p - i * 0.12f) else 1f
        drawCircle(kYellow.copy(alpha = a), 6f * u, Offset(h.x, h.y - 18f * u))
    }
    if (b == 1) label(tm, "listening", Offset(lead.x, lead.y - 26f * u), kSoft, 10f, alpha = appear(p))
    if (b == 2) team.forEachIndexed { i, h -> if (i % 2 == 0) arrow(Offset(h.x, h.y - 18f * u), Offset(lerp(h.x, lead.x, 0.7f), lead.y - 24f * u), kYellow, appear(p)) }
    if (b == 3) bars(tm, "quiet leader", 0.85f, kTeal, "loud leader", 0.6f, kGrey, appear(p, 0.5f), size.height * 0.06f)
}

internal val sc59 = scene(
    "Skipping the hard thing feels like rest.",
    "But it teaches your brain the situation is dangerous.",
    "Real rest: sleep, movement, people you're at ease with.",
    "Rest well, then face the hard thing.",
) { b, p, t, tm ->
    val base = ground()
    drawRoundRect(kSlate, Offset(fx(0.08f), base - 26f * u), Size(fx(0.3f), 26f * u), CornerRadius(8f * u))
    val you = man(if (b == 3) lerp(0.23f, 0.5f, ease(p)) else 0.23f, base - (if (b <= 1) 12f * u else 0f), Pal.amber, 1.4f)
    val r = when (b) { 0 -> 10f; 1 -> lerp(10f, 22f, ease(p)); else -> lerp(22f, 10f, if (b == 2) ease(p) else 1f) } * u
    blob(Offset(fx(0.78f), size.height * 0.3f), r)
    if (b == 2) {
        val names = listOf("sleep", "walk", "friends")
        names.forEachIndexed { i, s -> chip(tm, s, Offset(fx(0.2f + i * 0.2f), size.height * 0.12f), kTeal, Pal.ink, appear(p - i * 0.15f), 0.17f, 18f, 10f) }
    }
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p - 0.4f), 9f)
}

internal val sc60 = scene(
    "A smoke alarm goes off for burnt toast.",
    "Anxiety works the same way: built to fire too often.",
    "At the pharmacy, your heart pounds.",
    "Real and unpleasant, but a false alarm. Not evidence.",
) { b, p, t, tm ->
    val base = ground()
    val al = Offset(fx(0.5f), size.height * 0.1f)
    drawCircle(kPaper, 12f * u, al)
    val blink = sin(t * 12f) > 0f
    drawCircle(if (blink && b <= 2) kRed else kSlate, 4f * u, al)
    if (b <= 1) {
        drawRoundRect(Color(0xFFBFA27A), Offset(fx(0.42f), base - 18f * u), Size(fx(0.16f), 14f * u), CornerRadius(3f * u))
        for (k in 0..2) drawCircle(kGrey.copy(alpha = 0.5f), (5f + k * 2f) * u, Offset(fx(0.5f) + sin(t * 2f + k) * 5f * u, base - 26f * u - k * 14f * u - (t * 10f % 10f) * u))
        if (b == 1) label(tm, "false alarm", Offset(fx(0.5f), size.height * 0.1f + 24f * u), kSoft, 11f, alpha = appear(p))
    } else {
        desk(base, 0.6f, 0.95f)
        val you = man(0.35f, base, Pal.amber, 1.5f)
        man(0.8f, base - 30f * u, kTeal, 1.2f)
        heart(Offset(you.x, you.y + 22f * u), 6f * u * (1f + 0.2f * abs(sin(t * 8f))), kRed)
        if (b == 3) chip(tm, "false alarm", Offset(fx(0.5f), size.height * 0.1f + 26f * u), kTeal, Pal.ink, appear(p), 0.3f, 20f)
    }
}

