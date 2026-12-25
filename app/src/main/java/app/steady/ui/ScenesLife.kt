package app.steady.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.sin

// ---------------------------------------------------------------- everyday

internal val sc17 = scene(
    "1. Name it: \"He thinks I'm wasting his time\" is a guess.",
    "2. Check the facts: he's just doing his job.",
    "3. Look outward: at his face, the shelves, the room.",
    "4. Say your sentence. All in about 90 seconds.",
) { b, p, t, tm ->
    val base = ground()
    desk(base, 0.55f, 0.95f)
    val you = man(0.3f, base, Pal.amber, 1.5f)
    val clerk = man(0.76f, base - 30f * u, kTeal, 1.2f)
    val total = (b + p) / 4f
    drawArc(kLine, -90f, 360f, false, Offset(fx(0.06f), size.height * 0.06f), Size(30f * u, 30f * u), style = Stroke(4f * u))
    drawArc(Pal.amber, -90f, 360f * total, false, Offset(fx(0.06f), size.height * 0.06f), Size(30f * u, 30f * u), style = Stroke(4f * u))
    when (b) {
        0 -> think(tm, "just a guess", you, 0.34f, false, appear(p), 0.3f)
        1 -> think(tm, "Normal day for him.", clerk, 0.7f, true, appear(p), 0.38f)
        2 -> { dashed(you, clerk, kTeal, appear(p)) }
        else -> say(tm, "Can this be taken with food?", you, 0.4f, appear(p), wide = 0.52f)
    }
}

internal val sc18 = scene(
    "At the pharmacy, a thought: \"I'm bothering him.\"",
    "His view: questions are what the job is.",
    "Your question is a normal part of his day.",
    "Ask it plainly.",
) { b, p, t, tm ->
    val base = ground()
    desk(base, 0.55f, 0.95f)
    drawRoundRect(kSlate, Offset(fx(0.6f), size.height * 0.08f), Size(fx(0.3f), 8f * u), CornerRadius(2f * u))
    for (i in 0..4) drawRoundRect(listOf(kTeal, kPink, kPurple, kYellow, kBlue)[i], Offset(fx(0.62f) + i * 9f * u, size.height * 0.08f - 12f * u), Size(6f * u, 12f * u), CornerRadius(1f * u))
    val you = man(0.3f, base, Pal.amber, 1.5f, sad = b == 0)
    val clerk = man(0.76f, base - 30f * u, kTeal, 1.2f)
    if (b == 0) think(tm, "I'm bothering him.", you, 0.3f, false, appear(p), 0.38f)
    if (b == 1) think(tm, "Helping people is my job.", clerk, 0.68f, true, appear(p), 0.46f)
    if (b == 2) for (i in 0..2) { val x = fx(0.08f) + i * 14f * u; man(0.05f + i * 0.06f, base, kGrey, 0.9f, alpha = appear(p)); if (i == 2) label(tm, "", Offset(x, base), kGrey) }
    if (b == 3) say(tm, "Is this one okay with coffee?", you, 0.4f, appear(p), wide = 0.52f)
}

internal val sc19 = scene(
    "On the train, you predict a chat would be awkward.",
    "You say hello anyway.",
    "Strangers are often keen to talk.",
    "Commuters who talked had a nicer journey than predicted.",
) { b, p, t, tm ->
    val base = ground()
    drawRoundRect(kSlate, Offset(fx(0.05f), size.height * 0.06f), Size(fx(0.9f), 30f * u), CornerRadius(8f * u))
    for (i in 0..3) drawRoundRect(Pal.ink, Offset(fx(0.1f + i * 0.22f), size.height * 0.06f + 6f * u), Size(fx(0.14f), 18f * u), CornerRadius(3f * u))
    val you = man(0.35f, base, Pal.amber, 1.4f, dy = bob(t * 0.5f) * u)
    val other = man(0.65f, base, kTeal, 1.4f, dy = bob(t * 0.5f, 0.4f) * u)
    if (b == 0) think(tm, "It'll be awkward.", you, 0.3f, false, appear(p), 0.36f)
    if (b == 1) say(tm, "Long day?", you, 0.3f, appear(p), wide = 0.24f)
    if (b == 2) say(tm, "Yes! Let me tell you...", other, 0.7f, appear(p), kMint, kTealDark, 0.44f)
    if (b == 3) bars(tm, "predicted", 0.35f, Pal.amber, "actual", 0.8f, kTeal, appear(p, 0.5f), size.height * 0.36f)
}

internal val sc21 = scene(
    "Texting feels safer: you control the timing.",
    "A call takes that control away.",
    "That is exactly what makes it good practice.",
    "Short, private, and over quickly.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.28f, base, Pal.amber, 1.5f)
    val ph = Offset(fx(0.62f), size.height * 0.42f)
    phone(ph, 1f, if (b == 1) sin(t * 40f) * 2f * u else 0f)
    if (b == 0) for (i in 0..2) chip(tm, "...", Offset(fx(0.84f), size.height * (0.2f + i * 0.14f)), kSlate, kPaper, appear(p - i * 0.2f), 0.14f, 16f)
    if (b == 1) for (k in 1..3) drawArc(Pal.amber.copy(alpha = (1f - ((t * 1.5f + k * 0.33f) % 1f))), -50f, 100f, false, Offset(ph.x + 4f * u * k, ph.y - 8f * u * k), Size(16f * u * k, 16f * u * k), style = Stroke(2f * u))
    if (b == 2) { val sec = (p * 45).toInt(); label(tm, "0:" + sec.toString().padStart(2, '0'), Offset(ph.x, ph.y + 30f * u), kTeal, 12f, bold = true) }
    if (b == 3) { label(tm, "0:45", Offset(ph.x, ph.y + 30f * u), kTeal, 12f, bold = true); tick(Offset(you.x, you.y - 26f * u), appear(p), 9f) }
}

internal val sc22 = scene(
    "Looking away feels safer.",
    "Hold eye contact for one sentence.",
    "Then look away naturally.",
    "No staring needed. One sentence at a time.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.3f, base, Pal.amber, 1.7f, sad = b == 0)
    val other = man(0.7f, base, kTeal, 1.7f)
    if (b == 1 || (b == 3 && p < 0.5f)) {
        dashed(Offset(you.x + 6f * u, you.y), Offset(other.x - 6f * u, other.y), Pal.amber, 0.8f)
        val bw = fx(0.5f)
        drawRoundRect(kLine, Offset(fx(0.25f), size.height * 0.12f), Size(bw, 7f * u), CornerRadius(4f * u))
        drawRoundRect(Pal.amber, Offset(fx(0.25f), size.height * 0.12f), Size(bw * (if (b == 1) p else 1f), 7f * u), CornerRadius(4f * u))
        label(tm, "one sentence", Offset(fx(0.5f), size.height * 0.12f + 16f * u), kSoft, 10f)
    }
    if (b == 2) label(tm, "glance away", Offset(you.x, you.y - 28f * u), kSoft, 10f, alpha = appear(p))
}

internal val sc23 = scene(
    "Returning something means asking, and maybe hearing no.",
    "Ask plainly: \"I'd like to return this.\"",
    "Most of the time: \"Sure.\"",
    "Even a no is survivable. You asked.",
) { b, p, t, tm ->
    val base = ground()
    desk(base, 0.55f, 0.95f)
    val boxX = if (b >= 2) lerp(fx(0.42f), fx(0.6f), ease(p)) else fx(0.42f)
    val you = man(0.28f, base, Pal.amber, 1.5f)
    val clerk = man(0.78f, base - 30f * u, kTeal, 1.2f)
    drawRoundRect(Color(0xFFBFA27A), Offset(boxX - 12f * u, base - 52f * u), Size(24f * u, 20f * u), CornerRadius(2f * u))
    if (b == 0) blob(Offset(fx(0.5f), size.height * 0.2f), 14f * u + bob(t) * u)
    if (b == 1) say(tm, "I'd like to return this.", you, 0.34f, appear(p), wide = 0.46f)
    if (b == 2) say(tm, "Sure.", clerk, 0.78f, appear(p), kMint, kTealDark, 0.2f)
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

// ---------------------------------------------------------------- criticism

internal val sc24 = scene(
    "\"This template has an error.\"",
    "Your mind hears: \"I'm incompetent.\"",
    "Separate the work from you.",
    "Fix the template. You stay intact.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.22f, base, Pal.amber, 1.5f, sad = b == 1)
    val doc = Offset(fx(0.62f), size.height * 0.3f)
    val fixed = b == 3 && p > 0.4f
    paper(doc, 50f * u, 62f * u, 1f, 4, if (fixed) kTeal else kRed)
    if (b == 0) label(tm, "error", Offset(doc.x + 25f * u, doc.y - 8f * u), kRed, 10f, alpha = appear(p))
    if (b == 1) think(tm, "I'm incompetent.", you, 0.28f, false, appear(p), 0.36f)
    if (b >= 2) {
        val a = if (b == 2) appear(p) else 1f
        drawLine(kTeal.copy(alpha = a), Offset(fx(0.45f), size.height * 0.1f), Offset(fx(0.45f), lerp(size.height * 0.1f, base, a)), 3f * u)
        label(tm, "you", Offset(fx(0.22f), size.height * 0.1f), Pal.amber, 10.5f, alpha = a)
        label(tm, "the work", Offset(fx(0.7f), size.height * 0.1f), kTeal, 10.5f, alpha = a)
    }
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p - 0.3f), 9f)
}

internal val sc25 = scene(
    "\"This part doesn't work.\"",
    "The urge: defend straight away.",
    "Ask first: \"Tell me more?\"",
    "You get real information, and look steady.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.26f, base, Pal.amber, 1.5f)
    val critic = man(0.76f, base, kGrey, 1.5f)
    if (b == 0) say(tm, "This part doesn't work.", critic, 0.7f, appear(p), wide = 0.46f)
    if (b == 1) {
        drawRoundRect(kBlue.copy(alpha = 0.5f * appear(p)), Offset(you.x + 18f * u, you.y - 10f * u), Size(10f * u, 50f * u), CornerRadius(5f * u))
        think(tm, "But I...", you, 0.24f, false, appear(p), 0.24f)
    }
    if (b == 2) say(tm, "Tell me more?", you, 0.32f, appear(p), wide = 0.3f)
    if (b == 3) {
        say(tm, "The dates are off in step 2.", critic, 0.66f, appear(p), kMint, kTealDark, 0.5f)
        tick(Offset(you.x, you.y - 26f * u), appear(p - 0.4f), 9f)
    }
}

internal val sc26 = scene(
    "Criticism usually arrives when you least expect it.",
    "Ask for it instead: \"What would you change?\"",
    "You choose when it comes.",
    "The feared moment becomes practice.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.26f, base, Pal.amber, 1.5f, sad = b == 0)
    val other = man(0.74f, base, kTeal, 1.5f)
    if (b == 0) { val q = ease(p); arrow(Offset(fx(0.95f), size.height * 0.1f), Offset(lerp(fx(0.95f), you.x + 20f * u, q), lerp(size.height * 0.1f, you.y, q)), kRed) }
    if (b == 1) { paper(Offset(lerp(you.x + 14f * u, other.x - 40f * u, ease(p)), you.y), 26f * u, 32f * u); say(tm, "What would you change?", you, 0.34f, appear(p), wide = 0.46f) }
    if (b == 2) {
        val cal = Offset(fx(0.5f), size.height * 0.16f)
        drawRoundRect(kPaper, Offset(cal.x - 22f * u, cal.y - 16f * u), Size(44f * u, 34f * u), CornerRadius(4f * u))
        drawRoundRect(kRed, Offset(cal.x - 22f * u, cal.y - 16f * u), Size(44f * u, 8f * u), CornerRadius(4f * u))
        drawCircle(Pal.amber, 5f * u * appear(p), Offset(cal.x, cal.y + 5f * u))
    }
    if (b == 3) { say(tm, "Two small tweaks.", other, 0.72f, appear(p), kMint, kTealDark, 0.34f); tick(Offset(you.x, you.y - 26f * u), appear(p - 0.4f), 9f) }
}

internal val sc27 = scene(
    "The fear says everyone must approve of you.",
    "In any group, someone will disagree.",
    "That's normal.",
    "And it rarely changes your standing.",
) { b, p, t, tm ->
    val base = ground()
    val fs = listOf(0.08f, 0.2f, 0.32f, 0.68f, 0.8f, 0.92f)
    val you = man(0.5f, base, Pal.amber, 1.6f)
    fs.forEachIndexed { i, f ->
        val h = man(f, base, kGrey, 1.1f)
        val dislikes = (i == 1 || i == 4) && b >= 1
        val a = if (b == 1) appear(p - i * 0.05f) else if (b >= 1) 1f else 0f
        if (dislikes) cross(Offset(h.x, h.y - 18f * u), a, 5f) else if (b >= 1) tick(Offset(h.x, h.y - 18f * u), a, 6f)
    }
    if (b == 0) think(tm, "Everyone must like me.", you, 0.5f, false, appear(p), 0.42f)
    if (b == 3) chip(tm, "still standing", Offset(you.x, you.y - 34f * u), Pal.amber, Pal.ink, appear(p), 0.28f, 20f)
}

internal val sc28 = scene(
    "Thought: \"They think I'm a loser.\"",
    "Write the evidence for it.",
    "Then the evidence against it.",
    "Balanced: \"One person frowned. Others asked follow-ups.\"",
) { b, p, t, tm ->
    val top = size.height * 0.08f
    chip(tm, "They think I'm a loser.", Offset(fx(0.5f), top + 10f * u), kSlate, kPaper, if (b == 0) appear(p) else if (b == 3) 0.4f else 1f, 0.6f)
    val colH = size.height * 0.5f
    val y0 = top + 30f * u
    label(tm, "for", Offset(fx(0.28f), y0 + 6f * u), kRed, 11f, alpha = if (b >= 1) 1f else 0f)
    label(tm, "against", Offset(fx(0.72f), y0 + 6f * u), kTeal, 11f, alpha = if (b >= 2) 1f else 0f)
    val forN = if (b >= 1) 1 else 0
    val againstN = when { b >= 3 -> 4; b == 2 -> (1 + (p * 4).toInt()).coerceAtMost(4); else -> 0 }
    for (i in 0 until forN) drawRoundRect(kRed.copy(alpha = if (b == 1) appear(p) else 1f), Offset(fx(0.12f), y0 + 16f * u + i * 14f * u), Size(fx(0.32f), 9f * u), CornerRadius(3f * u))
    for (i in 0 until againstN) drawRoundRect(kTeal, Offset(fx(0.56f), y0 + 16f * u + i * 14f * u), Size(fx(0.32f), 9f * u), CornerRadius(3f * u))
    if (b == 3) chip(tm, "One frowned. Others asked follow-ups.", Offset(fx(0.5f), y0 + colH * 0.95f), kTeal, Pal.ink, appear(p), 0.8f, 24f)
}

internal val sc29 = scene(
    "Anxiety jumps straight to the worst outcome.",
    "Write the worst, and the best.",
    "Then the most likely.",
    "The realistic one is back on the table.",
) { b, p, t, tm ->
    val y = size.height * 0.45f
    val items = listOf(Triple("Worst", kRed, 0.18f), Triple("Most likely", kTeal, 0.5f), Triple("Best", kGreen, 0.82f))
    items.forEachIndexed { i, (name, col, f) ->
        val a = when (i) { 0 -> 1f; 2 -> if (b >= 1) (if (b == 1) appear(p) else 1f) else 0f; else -> if (b >= 2) (if (b == 2) appear(p) else 1f) else 0f }
        val big = (i == 0 && b == 0) || (i == 1 && b == 3)
        val sc = if (big) 1.25f + 0.05f * sin(t * 4f) else 1f
        val w = fx(0.28f) * sc
        val h = 60f * u * sc
        drawRoundRect(col.copy(alpha = a), Offset(fx(f) - w / 2, y - h / 2), Size(w, h), CornerRadius(8f * u))
        label(tm, name, Offset(fx(f), y), Pal.ink, 12f, w - 6f * u, bold = true, alpha = a)
    }
    if (b == 3) tick(Offset(fx(0.5f), y - 50f * u), appear(p))
}

internal val sc30 = scene(
    "After a hard moment, the inner critic shouts.",
    "Would you say that to a friend?",
    "Speak to yourself the way you would to them.",
    "Your standards stay. The harshness goes.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.3f, base, Pal.amber, 1.5f, sad = b <= 1)
    if (b == 0) think(tm, "You idiot. Again!", you, 0.32f, false, appear(p), 0.36f)
    val friend = if (b >= 1) man(0.72f, base, kTeal, 1.5f, alpha = if (b == 1) appear(p) else 1f) else null
    if (b == 1 && friend != null) think(tm, "You idiot?", friend, 0.72f, false, appear(p - 0.3f), 0.28f)
    if (b == 2) { say(tm, "Hard moment. You'll fix it.", you, 0.36f, appear(p), kMint, kTealDark, 0.5f); heart(Offset(you.x, you.y + 24f * u), 6f * u * appear(p), kPink) }
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

// ---------------------------------------------------------------- failure

internal val sc31 = scene(
    "You drop your papers in front of everyone.",
    "You expect them to judge you harshly.",
    "They saw the whole situation: a busy day.",
    "Observers judged far less harshly than predicted.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.3f, base, Pal.amber, 1.5f, sad = b <= 1)
    val watchers = listOf(0.66f, 0.8f, 0.94f).map { man(it, base, kGrey, 1.1f) }
    val fall = if (b == 0) ease(p) else 1f
    for (i in 0..3) {
        val x = you.x + 20f * u + i * 12f * u * fall
        val y = lerp(you.y + 20f * u, base - 4f * u, fall)
        drawRoundRect(kPaper, Offset(x, y - 3f * u), Size(14f * u, 6f * u), CornerRadius(1f * u))
    }
    if (b == 1) think(tm, "They think I'm a mess.", you, 0.3f, false, appear(p), 0.42f)
    if (b == 2) think(tm, "Busy day for them.", watchers[1], 0.72f, true, appear(p), 0.38f)
    if (b == 3) bars(tm, "you predicted", 0.8f, Pal.amber, "their judgment", 0.3f, kTeal, appear(p, 0.5f), size.height * 0.06f)
}

internal val sc32 = scene(
    "A small mistake.",
    "Hiding it: you worry about being found out.",
    "Say: \"I got that wrong. Here's the fix.\"",
    "Honest, short, and the story ends.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.28f, base, Pal.amber, 1.5f, sad = b == 1)
    man(0.78f, base, kGrey, 1.4f)
    cross(Offset(fx(0.55f), size.height * 0.22f), if (b <= 1) 1f else 1f - appear(p), 8f)
    if (b == 1) blob(Offset(you.x, you.y - 34f * u), lerp(6f, 16f, ease(p)) * u)
    if (b == 2) say(tm, "I got that wrong. Here's the fix.", you, 0.42f, appear(p), wide = 0.6f)
    if (b == 3) tick(Offset(fx(0.55f), size.height * 0.22f), appear(p))
}

internal val sc33 = scene(
    "Do something mildly awkward on purpose.",
    "Embarrassment spikes...",
    "...then fades fast. Nothing follows.",
    "You learn you can tolerate the feeling.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.3f, base, Pal.amber, 1.5f)
    drawRoundRect(kPink, Offset(you.x - 6f * u, you.y + 14f * u), Size(12f * u, 4f * u), CornerRadius(2f * u))
    if (b == 0) say(tm, "Sorry, what day is it?", you, 0.34f, appear(p), wide = 0.42f)
    val v = when (b) { 0 -> 0.2f; 1 -> lerp(0.2f, 0.9f, ease(p)); 2 -> lerp(0.9f, 0.15f, ease(p)); else -> 0.15f }
    gauge(tm, fx(0.85f), size.height * 0.1f, size.height * 0.55f, v, if (v > 0.6f) kRed else kTeal, "embarrassed")
    man(0.62f, base, kGrey, 1.2f)
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

internal val sc35 = scene(
    "At the time, the road ahead was foggy.",
    "Later, hindsight clears the fog.",
    "Now the choice looks obviously wrong.",
    "Judge it by what you knew then.",
) { b, p, t, tm ->
    val base = ground()
    val y = base - 8f * u
    drawLine(kSlate, Offset(fx(0.05f), y), Offset(fx(0.4f), y), 6f * u)
    drawLine(kSlate, Offset(fx(0.4f), y), Offset(fx(0.95f), size.height * 0.4f), 6f * u)
    drawLine(kSlate, Offset(fx(0.4f), y), Offset(fx(0.95f), y), 6f * u)
    drawCircle(kRed, 6f * u, Offset(fx(0.92f), size.height * 0.4f - 2f * u))
    drawCircle(kGreen, 6f * u, Offset(fx(0.92f), y))
    val fogA = when (b) { 0 -> 0.9f; 1 -> lerp(0.9f, 0f, ease(p)); 3 -> lerp(0f, 0.9f, ease(p)); else -> 0f }
    drawRoundRect(Color(0xFF8A96A3).copy(alpha = fogA), Offset(fx(0.5f), size.height * 0.2f), Size(fx(0.5f), size.height * 0.7f), CornerRadius(30f * u))
    man(0.36f, y, Pal.amber, 1.3f)
    if (b == 2) label(tm, "obvious?", Offset(fx(0.7f), size.height * 0.14f), kRed, 12f, alpha = appear(p))
    if (b == 3) chip(tm, "what you knew then", Offset(fx(0.3f), size.height * 0.14f), Pal.amber, Pal.ink, appear(p), 0.4f, 20f)
}

internal val sc36 = scene(
    "You see others' highlights, not their doubts.",
    "Comparing upward with others drags mood down.",
    "Compare with yourself last month instead.",
    "A fair yardstick: your own progress.",
) { b, p, t, tm ->
    val base = ground()
    if (b <= 1) {
        listOf(0.55f, 0.72f, 0.89f).forEachIndexed { i, f ->
            val h = man(f, base, kGrey, 1.2f)
            drawCircle(kYellow.copy(alpha = appear(p - i * 0.1f)), 6f * u, Offset(h.x, h.y - 18f * u))
        }
    }
    val you = man(0.22f, base, Pal.amber, 1.5f, sad = b == 1)
    if (b >= 2) {
        val g = if (b == 2) appear(p, 0.6f) else 1f
        val bx = fx(0.6f)
        drawRoundRect(kGrey, Offset(bx, base - 40f * u), Size(22f * u, 40f * u), CornerRadius(3f * u))
        drawRoundRect(kTeal, Offset(bx + 34f * u, base - 40f * u - 26f * u * g), Size(22f * u, 40f * u + 26f * u * g), CornerRadius(3f * u))
        label(tm, "last month", Offset(bx + 11f * u, base + 9f * u), kGrey, 9f)
        label(tm, "now", Offset(bx + 45f * u, base + 9f * u), kTeal, 9f)
    }
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}

internal val sc37 = scene(
    "You tried, and fumbled.",
    "In this app, it still counts.",
    "Exposure works through doing...",
    "...not through doing perfectly.",
) { b, p, t, tm ->
    val base = ground()
    val you = man(0.3f, base, Pal.amber, 1.5f, sad = b == 0)
    if (b == 0) say(tm, "Uh, I, so...", you, 0.32f, appear(p), wide = 0.28f)
    val fl = Offset(fx(0.72f), size.height * 0.4f)
    val grow = if (b >= 1) (if (b == 1) appear(p) else 1f) else 0f
    drawCircle(Pal.amber.copy(alpha = 0.25f + 0.25f * grow), (18f + 8f * grow + bob(t * 2f) * 2f) * u, fl)
    drawCircle(Pal.amber, (10f + 4f * grow) * u, fl)
    label(tm, if (b >= 1) "streak +1" else "streak", Offset(fl.x, fl.y + 36f * u), Pal.amber, 11f, bold = b >= 1)
    if (b == 3) tick(Offset(you.x, you.y - 26f * u), appear(p), 9f)
}
