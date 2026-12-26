package app.steady.mind

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import app.steady.data.Lang
import app.steady.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.ui.Eyebrow
import app.steady.ui.Heading
import app.steady.ui.Pal
import app.steady.ui.Panel
import app.steady.ui.PrimaryButton
import app.steady.ui.SecondaryButton
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- the playable moments (content in tools/games.py)

data class GameBase(val title: String, val intro: String, val win: String, val lose: String, val stat: String)
sealed interface Game { val base: GameBase }
data class SortGame(override val base: GameBase, val left: String, val right: String, val items: List<Pair<String, Int>>, val seconds: Int) : Game
data class Spot(val x: Float, val y: Float, val name: String, val clue: String, val good: Boolean)
data class SearchGame(override val base: GameBase, val bg: String, val looks: Int, val spots: List<Spot>) : Game
data class CatchGame(override val base: GameBase, val who: String, val face: String, val fact: String, val lines: List<String>, val wrong: Int) : Game
data class ChatReply(val text: String, val good: Boolean, val answer: String)
data class ChatStep(val msgs: List<String>, val replies: List<ChatReply>)
data class ChatGame(override val base: GameBase, val who: String, val steps: List<ChatStep>, val phone: Boolean) : Game
data class SteadyGame(override val base: GameBase, val rounds: Int) : Game
data class GaugeGame(override val base: GameBase, val q: String, val min: Int, val max: Int, val answer: Int, val tol: Int, val unit: String) : Game

private val RED = Color(0xFFE88A7A)

/** One playable moment: its title and rules, the game itself, and what you found out. [onEnd] is called once, with the result. */
@Composable
fun PlayMoment(m: MindStore, g: Game, painted: Boolean, onEnd: (Boolean) -> Unit) {
    var won by remember(g) { mutableStateOf<Boolean?>(null) }
    val view = LocalView.current
    fun buzz(k: Int) { if (m.effects) view.performHapticFeedback(k) }
    fun end(w: Boolean) {
        if (won != null) return
        won = w
        m.sound(if (w) "remember" else "down", 0.7f)
        buzz(if (w) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.LONG_PRESS)
        onEnd(w)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Eyebrow("Your move", Pal.amber)
        Text(g.base.title, style = Heading, fontSize = 23.sp)
        Text(g.base.intro, color = Pal.text2, fontSize = 15.sp, lineHeight = 22.sp)
        val live = won == null
        when (g) {
            is SortGame -> SortPlay(m, g, live, ::buzz, ::end)
            is SearchGame -> SearchPlay(m, g, live, painted, ::buzz, ::end)
            is CatchGame -> CatchPlay(m, g, live, painted, ::buzz, ::end)
            is ChatGame -> ChatPlay(m, g, live, ::buzz, ::end)
            is SteadyGame -> SteadyPlay(m, g, live, ::buzz, ::end)
            is GaugeGame -> GaugePlay(m, g, live, ::buzz, ::end)
        }
        AnimatedVisibility(won != null, enter = fadeIn(tween(500, delayMillis = 250)) + slideInVertically(tween(500, delayMillis = 250)) { it / 3 }) {
            val w = won == true
            Panel(color = (if (w) Pal.teal else RED).copy(alpha = 0.12f), border = if (w) Pal.teal else RED) {
                Eyebrow(if (w) "You've got it" else "Not this time", if (w) Pal.teal else RED)
                Text(if (w) g.base.win else g.base.lose, color = Pal.text, fontSize = 16.sp, lineHeight = 24.sp)
            }
        }
    }
}

@Composable
private fun TimeBar(left: Float) {
    val urgent = left < 0.3f
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Pal.track)) {
        Box(Modifier.fillMaxWidth(left.coerceIn(0.001f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (urgent) RED else Pal.amber))
    }
}

// ---------------------------------------------------------------- two piles

@Composable
private fun SortPlay(m: MindStore, g: SortGame, live: Boolean, buzz: (Int) -> Unit, end: (Boolean) -> Unit) {
    val deck = remember(g) { g.items.shuffled() }
    var started by remember(g) { mutableStateOf(false) }
    var i by remember(g) { mutableIntStateOf(0) }
    val marks = remember(g) { mutableStateListOf<Boolean>() }
    var left by remember(g) { mutableFloatStateOf(1f) }
    val x = remember(g) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val need = g.items.size - 1
    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        val total = g.seconds * 1000L
        var t = 0L
        while (t < total && i < deck.size) {
            delay(100); t += 100; left = 1f - t.toFloat() / total
            if (t % 1000L == 0L && total - t <= 4000L) m.sound("tick", 0.6f)
        }
        if (i < deck.size) end(marks.count { it } >= need)
    }
    fun put(side: Int) {
        if (!live || !started || i >= deck.size || x.isRunning) return
        val ok = deck[i].second == side
        scope.launch {
            x.animateTo(if (side == 0) -900f else 900f, tween(170))
            marks.add(ok)
            m.sound(if (ok) "tap" else "down", if (ok) 0.7f else 0.45f)
            buzz(if (ok) HapticFeedbackConstants.KEYBOARD_TAP else HapticFeedbackConstants.LONG_PRESS)
            i++
            x.snapTo(0f)
            if (i == deck.size) end(marks.count { it } >= need)
        }
    }
    TimeBar(left)
    if (!started) {
        PrimaryButton("Start · ${g.items.size} cards, ${g.seconds} seconds", Modifier.fillMaxWidth()) { m.sound("whoosh", 0.4f); started = true }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        deck.indices.forEach { j ->
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(marks.getOrNull(j)?.let { if (it) Pal.teal else RED } ?: Pal.track))
        }
    }
    if (i < deck.size) {
        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
            // the next card waits underneath
            if (i + 1 < deck.size) Box(Modifier.fillMaxWidth(0.88f).height(118.dp).offset(y = 8.dp).clip(RoundedCornerShape(18.dp)).background(Pal.track))
            Box(
                Modifier.fillMaxWidth(0.94f).height(124.dp)
                    .graphicsLayer { translationX = x.value; rotationZ = x.value / 60f }
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (x.value < -60f) Color(0xFF3A3348) else if (x.value > 60f) Color(0xFF24433F) else Pal.panel)
                    .border(1.dp, Pal.amberDim, RoundedCornerShape(18.dp))
                    .pointerInput(i) {
                        detectHorizontalDragGestures(
                            onDragEnd = { if (abs(x.value) > 130f) put(if (x.value < 0) 0 else 1) else scope.launch { x.animateTo(0f, tween(180)) } },
                        ) { ch, d -> ch.consume(); scope.launch { x.snapTo(x.value + d) } }
                    }.padding(16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(deck[i].first, color = Pal.text, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("← ${g.left}", "${g.right} →").forEachIndexed { side, label ->
                Box(
                    Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(14.dp)).background(if (side == 0) Color(0xFF3A3348) else Color(0xFF24433F))
                        .clickable { put(side) }.padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
            }
        }
    } else {
        // what went where
        g.items.forEach { (t, s) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (s == 0) "←" else "→", color = if (s == 0) Color(0xFFB9A8E0) else Pal.teal, fontSize = 13.sp)
                Text("$t · ${if (s == 0) g.left else g.right}", color = Pal.text2, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- look around

@Composable
private fun SearchPlay(m: MindStore, g: SearchGame, live: Boolean, painted: Boolean, buzz: (Int) -> Unit, end: (Boolean) -> Unit) {
    val seen = remember(g) { mutableStateListOf<Int>() }
    val goods = g.spots.count { it.good }
    val pulse by rememberInfiniteTransition(label = "glint").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p")
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))) {
        ComicPanel(ComicFrame(g.bg, emptyList(), null, null, emptyList()), painted = painted, film = true)
        val w = maxWidth
        val h = w * (225f / 360f)
        g.spots.forEachIndexed { i, s ->
            val on = i in seen
            Column(
                Modifier.width(78.dp).offset(x = (w * s.x - 39.dp).coerceIn(0.dp, w - 78.dp), y = (h * s.y - 24.dp).coerceIn(0.dp, h - 66.dp))
                    .clickable(enabled = live && !on && seen.size < g.looks) {
                        seen.add(i)
                        m.sound(if (s.good) "up" else "tap", 0.6f)
                        buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (seen.size == g.looks) end(seen.count { g.spots[it].good } >= minOf(2, goods))
                    },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Canvas(Modifier.size(30.dp)) {
                    val r = size.minDimension / 2
                    val c = if (!on) Pal.amber else if (s.good) Color(0xFF7FD6C2) else Color(0xFF9AA3AD)
                    if (!on && live) drawCircle(c.copy(alpha = (1f - pulse) * 0.7f), r * (0.4f + 0.6f * ((pulse + i * 0.2f) % 1f)), style = Stroke(3f))
                    drawCircle(Color(0xCC0B0F14), r * 0.52f)
                    drawCircle(c, r * 0.34f)
                }
                Text(
                    s.name, color = Color.White, fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, maxLines = 2, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0xCC0B0F14)).padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
    }
    Text(if (live) "Looks left: ${g.looks - seen.size}" else "What you found", color = Pal.quiet, fontSize = 13.sp)
    seen.forEach { i ->
        val s = g.spots[i]
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Pal.panel).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(if (s.good) "◆" else "◇", color = if (s.good) Pal.teal else Pal.quiet, fontSize = 14.sp)
            Column {
                Text(s.name, color = Pal.quiet, fontSize = 12.sp)
                Text(s.clue, color = Pal.text, fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- catch the contradiction

@Composable
private fun CatchPlay(m: MindStore, g: CatchGame, live: Boolean, painted: Boolean, buzz: (Int) -> Unit, end: (Boolean) -> Unit) {
    val tried = remember(g) { mutableStateListOf<Int>() }
    val found = g.wrong in tried
    ComicPanel(
        ComicFrame("office".takeIf { g.who in setOf("christian", "marc", "karim") } ?: "cafe", listOf(CharSpot(g.who, 0.5f, if (found) "worried" else g.face, 0f)), null, null, emptyList()),
        Modifier.clip(RoundedCornerShape(12.dp)), painted = painted, film = true, focus = g.who, mood = if (found) "bad" else null,
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFFF6E9C8)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("WHAT YOU KNOW", color = Color(0xFF8A6A2A), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
        Text(g.fact, color = Color(0xFF2B2416), fontSize = 14.sp, lineHeight = 20.sp)
    }
    Text(if (live) "Tap the line that can't be true. Tries left: ${2 - tried.size}" else "The line that gave it away", color = Pal.quiet, fontSize = 13.sp)
    g.lines.forEachIndexed { i, l ->
        val shown = !live && i == g.wrong
        val out = i in tried && i != g.wrong
        Panel(border = if (shown) RED else Pal.line, color = if (shown) RED.copy(alpha = 0.14f) else Pal.panel, onClick = if (live && !out) ({
            tried.add(i)
            if (i == g.wrong) end(true) else {
                m.sound("down", 0.5f); buzz(HapticFeedbackConstants.LONG_PRESS)
                if (tried.size >= 2) end(false)
            }
        }) else null) {
            Text("“$l”", color = if (out) Pal.quiet else Pal.text, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}

// ---------------------------------------------------------------- live chat

@Composable
private fun ChatPlay(m: MindStore, g: ChatGame, live: Boolean, buzz: (Int) -> Unit, end: (Boolean) -> Unit) {
    data class Line(val me: Boolean, val text: String)
    val log = remember(g) { mutableStateListOf<Line>() }
    var started by remember(g) { mutableStateOf(false) }
    var step by remember(g) { mutableIntStateOf(0) }
    var typing by remember(g) { mutableStateOf(false) }
    var asking by remember(g) { mutableStateOf(false) }
    var good by remember(g) { mutableIntStateOf(0) }
    var left by remember(g) { mutableFloatStateOf(1f) }
    var sending by remember(g) { mutableStateOf<ChatReply?>(null) }
    val options = remember(g) { g.steps.map { it.replies.shuffled() } }
    val seconds = 16

    suspend fun they(t: String) { typing = true; delay(500L + Lang.long(t).toInt() * 16L); typing = false; log.add(Line(false, t)); m.sound("tap", 0.45f); delay(250) }

    LaunchedEffect(started, step) {
        if (!started || step >= g.steps.size) return@LaunchedEffect
        g.steps[step].msgs.forEach { they(it) }
        asking = true; left = 1f
        var t = 0L
        while (asking && t < seconds * 1000L) {
            delay(100); t += 100; left = 1f - t / (seconds * 1000f)
            if (t % 1000L == 0L && seconds * 1000L - t <= 4000L) m.sound("tick", 0.6f)
        }
        if (asking) {
            asking = false
            they(if (g.phone) "Hello? ...Never mind." else "...Nothing to say?")
            if (step == g.steps.lastIndex) end(good >= 2) else step++
        }
    }
    LaunchedEffect(sending) {
        val r = sending ?: return@LaunchedEffect
        delay(r.text.length * 22L + 200L) // it types itself out, then goes
        log.add(Line(true, r.text)); sending = null
        buzz(HapticFeedbackConstants.KEYBOARD_TAP)
        if (r.good) good++
        delay(350)
        they(r.answer)
        if (step == g.steps.lastIndex) end(good >= 2) else step++
    }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0C1218)).border(1.dp, Pal.line, RoundedCornerShape(18.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (g.phone) Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(Color(0xFF5FCF8B)))
            else Portrait(g.who, Modifier.size(44.dp))
            Text(People.name(g.who), color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(if (g.phone) (if (typing) "typing..." else "online") else if (typing) "..." else "in front of you", color = Pal.quiet, fontSize = 12.sp)
        }
        log.takeLast(7).forEach { l ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (l.me) Arrangement.End else Arrangement.Start) {
                Text(
                    l.text, color = Pal.text, fontSize = 15.sp, lineHeight = 20.sp,
                    modifier = Modifier.fillMaxWidth(0.8f).let { if (l.text.length < 26) Modifier else it }.clip(RoundedCornerShape(14.dp))
                        .background(if (l.me) Color(0xFF2E5A4E) else Pal.panel).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        if (typing) Text("● ● ●", color = Pal.quiet, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
        sending?.let { r ->
            var n by remember(r) { mutableIntStateOf(0) }
            LaunchedEffect(r) { while (n < r.text.length) { delay(22); n++ } }
            Text(r.text.take(Lang.written(r.text, n)) + "|", color = Pal.text2, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.panel).padding(horizontal = 14.dp, vertical = 9.dp))
        }
    }
    if (!started) PrimaryButton(if (g.phone) "Open the chat" else "Start talking", Modifier.fillMaxWidth()) { m.sound("whoosh", 0.4f); started = true }
    else if (asking && live) {
        TimeBar(left)
        options[step].forEach { r ->
            Panel(border = Pal.amberDim, onClick = { if (asking) { asking = false; sending = r; m.sound("tap", 0.5f) } }) {
                Text(r.text, color = Pal.text, fontSize = 15.sp, lineHeight = 20.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- hold steady

@Composable
private fun SteadyPlay(m: MindStore, g: SteadyGame, live: Boolean, buzz: (Int) -> Unit, end: (Boolean) -> Unit) {
    val grow = 3.4f
    val shrink = 4.6f
    var started by remember(g) { mutableStateOf(false) }
    var t by remember(g) { mutableFloatStateOf(0f) }
    var held by remember(g) { mutableStateOf(false) }
    var right by remember(g) { mutableFloatStateOf(0f) }
    var bpm by remember(g) { mutableFloatStateOf(124f) }
    val total = g.rounds * (grow + shrink)
    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        var last = withFrameNanos { it }
        var beat = 0f
        while (t < total) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceAtMost(0.1f); last = now
            t += dt
            val inPhase = (t % (grow + shrink)) < grow
            val ok = held == inPhase
            if (ok) right += dt
            bpm = (bpm + (if (ok) -2.6f else 2.2f) * dt).coerceIn(72f, 132f)
            beat += dt * bpm / 60f
            if (beat >= 1f) { beat -= 1f; buzz(HapticFeedbackConstants.CLOCK_TICK) }
        }
        end(right / total >= 0.68f)
    }
    val cyc = t % (grow + shrink)
    val growing = cyc < grow
    val size = if (!started) 0f else if (growing) cyc / grow else 1f - (cyc - grow) / shrink
    val glow by animateFloatAsState(if (started && live && held == growing) 1f else 0f, tween(250), label = "glow")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("♥ ${bpm.roundToInt()}", color = if (bpm > 110) RED else Pal.teal, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text("Breath ${(t / (grow + shrink)).toInt().coerceAtMost(g.rounds - 1) + 1} of ${g.rounds}", color = Pal.quiet, fontSize = 13.sp)
    }
    // the heartbeat line gets calmer with you
    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
        val p = Path(); val rate = bpm / 60f
        val n = 120
        for (i in 0..n) {
            val u = i / n.toFloat() * 4f + t
            val f = (u * rate) % 1f
            val y = when { f < 0.06f -> -f / 0.06f; f < 0.12f -> -1f + (f - 0.06f) / 0.06f * 1.6f; f < 0.18f -> 0.6f - (f - 0.12f) / 0.06f * 0.6f; else -> 0f }
            val pt = Offset(this.size.width * i / n, this.size.height * (0.55f + y * 0.42f * (bpm - 50f) / 80f))
            if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
        }
        drawPath(p, if (bpm > 110) RED else Color(0xFF7FD6C2), style = Stroke(4f, cap = StrokeCap.Round))
    }
    if (!started) {
        Text("Press and hold while the circle grows, and breathe in. Let go while it shrinks, and breathe out slowly.", color = Pal.text2, fontSize = 14.sp, lineHeight = 20.sp)
        PrimaryButton("Start · about ${total.roundToInt()} seconds", Modifier.fillMaxWidth()) { started = true }
    } else if (live) {
        Box(
            Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0C1218)).pointerInput(g) {
                awaitEachGesture { awaitFirstDown(); held = true; waitForUpOrCancellation(); held = false }
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(240.dp)) {
                val r = this.size.minDimension / 2
                drawCircle(Pal.line, r * 0.96f, style = Stroke(2f))
                drawCircle(Pal.line, r * 0.34f, style = Stroke(2f))
                val rr = r * (0.34f + 0.62f * size)
                drawCircle((if (glow > 0.5f) Color(0xFF7FD6C2) else Pal.amber).copy(alpha = 0.22f + 0.2f * glow), rr)
                drawCircle(if (glow > 0.5f) Color(0xFF7FD6C2) else Pal.amber, rr, style = Stroke(5f))
            }
            Text(if (growing) "Hold\nbreathe in" else "Let go\nbreathe out", color = Pal.text, fontSize = 17.sp, lineHeight = 22.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------- guess the number

@Composable
private fun GaugePlay(m: MindStore, g: GaugeGame, live: Boolean, buzz: (Int) -> Unit, end: (Boolean) -> Unit) {
    var v by remember(g) { mutableFloatStateOf(((g.min + g.max) / 2f).roundToInt().toFloat()) }
    var touched by remember(g) { mutableStateOf(false) }
    val real by animateFloatAsState(if (live) g.min.toFloat() else g.answer.toFloat(), tween(1300), label = "real")
    fun f(x: Int) = if (g.unit.startsWith("€")) "€$x" else if (g.unit == "k€") "€${x}k" else "$x ${g.unit}"
    Text(g.q, color = Pal.text, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium)
    Text(f(v.roundToInt()), color = Pal.amber, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Slider(
        value = v, enabled = live, valueRange = g.min.toFloat()..g.max.toFloat(),
        onValueChange = { n -> if (n.roundToInt() != v.roundToInt()) buzz(HapticFeedbackConstants.CLOCK_TICK); v = n.roundToInt().toFloat(); touched = true },
        colors = SliderDefaults.colors(thumbColor = Pal.amber, activeTrackColor = Pal.amber, inactiveTrackColor = Pal.track, disabledThumbColor = Pal.amber, disabledActiveTrackColor = Pal.amberDim, disabledInactiveTrackColor = Pal.track),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(f(g.min), color = Pal.quiet, fontSize = 12.sp); Text(f(g.max), color = Pal.quiet, fontSize = 12.sp)
    }
    if (live && !touched) SecondaryButton("Move the slider", Modifier.fillMaxWidth()) {}
    else if (live) PrimaryButton("That's my guess", Modifier.fillMaxWidth()) { end(abs(v.roundToInt() - g.answer) <= g.tol) }
    else {
        val frac = ((real - g.min) / (g.max - g.min).toFloat()).coerceIn(0.01f, 1f)
        Text("The real number: ${f(real.roundToInt())}", color = Pal.teal, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Pal.track)) {
            Box(Modifier.fillMaxWidth(frac).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Pal.teal))
        }
    }
}

/** An option you haven't earned: visible, so you know it existed. */
@Composable
fun LockedOption(o: Option) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Pal.line, RoundedCornerShape(16.dp)).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🔒", fontSize = 15.sp)
        Text(o.lock ?: "Locked", color = Pal.quiet, fontSize = 14.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic)
    }
}
