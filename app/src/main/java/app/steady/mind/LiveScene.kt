package app.steady.mind

import android.app.ActivityManager
import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import app.steady.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.steady.data.Lang
import app.steady.live.LiveView
import app.steady.ui.Body
import app.steady.ui.Heading
import app.steady.ui.Pal
import app.steady.ui.PrimaryButton
import app.steady.ui.SecondaryButton
import kotlinx.coroutines.delay

/** one take for each answer of the scene, in the order of its options */
private val ANSWERS = listOf("fired", "named", "hungup")
/** Moments you feel in your hand: take, second, and whether the phone rings (or is only tapped). */
private val FEEL = listOf(Triple("call", 3.52f, true), Triple("fired", 10.75f, false), Triple("hungup", 2.35f, false))

/**
 * Hamza's call (season 2, episode 1) played live in 3D: the call, your answer, and what it does to him.
 * A test beside the real episodes: nothing you choose here is saved or changes your story.
 */
@Composable
fun LiveScene(m: MindStore, back: () -> Unit) {
    val s = remember { m.episode("s2e1")?.scenes?.firstOrNull { it.id == "call" } }
    val ctx = LocalContext.current
    val able = remember { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000 }
    if (s == null || !able) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Text("This phone can't show live 3D.", style = Body); SecondaryButton("Back", Modifier.fillMaxWidth(), back)
        }
        return
    }
    val still = remember { Auto.at.also { Auto.at = null } }
    val live = remember { LiveView(ctx, listOf("call", "wait") + ANSWERS, still) }
    val view = LocalView.current
    val buzzer = remember { ctx.getSystemService(Vibrator::class.java) }

    var picked by remember { mutableIntStateOf(-1) }
    // what the scene is doing, read once for every picture
    var take by remember { mutableStateOf("") }
    var t by remember { mutableFloatStateOf(0f) }
    var over by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos {
            val was = take; val before = t
            take = live.sound.name; t = live.sound.time; over = live.sound.over; ready = live.ready; progress = live.progress; problem = live.problem
            still?.split("/")?.let { take = it[0]; t = it[1].toFloat(); over = t >= (live.stage.clips[take]?.end ?: 99f); if (take in ANSWERS) picked = ANSWERS.indexOf(take) }
            if (m.effects && was == take && t > before && t - before < 1f) FEEL.firstOrNull { it.first == take && before < it.second && it.second <= t }?.let {
                if (it.third) buzzer?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 430, 200, 430), -1)) else view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            }
        }
    }

    var late by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var run by remember { mutableIntStateOf(0) }
    val choosing = take == "wait" && picked < 0
    val done = picked >= 0 && take == ANSWERS[picked] && over

    fun goOn() { paused = false; live.sound.resume() }
    fun begin() { goOn(); picked = -1; late = false; run++; live.freshCount(); live.sound.play("call", fade = .5f); live.sound.then("wait", loop = true) }
    fun again() { goOn(); picked = -1; late = false; live.sound.play("wait", loop = true, fade = .5f) }
    fun choose(n: Int, out: Boolean = false) {
        if (!choosing) return
        late = out; picked = n
        if (m.effects) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        live.sound.play(ANSWERS[n])
    }
    LaunchedEffect(ready) { if (ready && still == null && run == 0) { delay(300); begin() } }
    LaunchedEffect(choosing, done) { live.low = if (choosing) .20f else .5f; live.light = if (done) .30f else 1f }

    // the clock of the choice
    var left by remember { mutableFloatStateOf(1f) }
    val timer = m.timerFor(s)
    LaunchedEffect(choosing) { if (choosing) left = 1f }
    LaunchedEffect(choosing, paused) {
        if (!choosing || paused || timer == null || Auto.on || still != null) return@LaunchedEffect
        while (left > 0f) { val was = left; delay(50); left -= .05f / timer.seconds; val now = (left * timer.seconds).toInt(); if (now < 3 && now != (was * timer.seconds).toInt() && left > 0) m.sound("tick", .7f) }
        m.sound("timeout"); choose(timer.default, true)
    }

    // the test player answers everything once
    LaunchedEffect(choosing, done) {
        if (!Auto.on || still != null) return@LaunchedEffect
        if (choosing) { delay(1500); choose(run - 1) }
        if (done) { Log.i("SteadyLive", "finished ${ANSWERS[picked]}, ${live.average} pictures a second"); delay(1500); if (run < ANSWERS.size) { run++; again() } else Log.i("SteadyLive", "ALL DONE") }
    }

    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        m.ambience.stop()
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_PAUSE) { live.sound.pause(); live.onPause(); paused = true }
            if (ev == Lifecycle.Event.ON_RESUME) live.onResume()
        }
        lifecycle.lifecycle.addObserver(obs)
        val undo = wholeScreen(view)
        onDispose { lifecycle.lifecycle.removeObserver(obs); live.close(); undo() }
    }

    var ui by remember { mutableIntStateOf(0) }
    var showUi by remember { mutableStateOf(true) }
    LaunchedEffect(ui, paused, ready) { showUi = true; delay(4000); if (!paused) showUi = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ live }, Modifier.fillMaxSize())
        // drag to look around, let go and the camera swings back
        Box(
            Modifier.fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { ui++ } }
                .pointerInput(Unit) {
                    fun home() { live.turnX = 0f; live.turnY = 0f }
                    detectDragGestures(onDragEnd = ::home, onDragCancel = ::home) { _, d ->
                        live.turnX = (live.turnX - d.x / size.width * .9f).coerceIn(-.45f, .45f); live.turnY = (live.turnY + d.y / size.height * .7f).coerceIn(-.12f, .20f)
                    }
                },
        )

        live.stage.clips[take]?.lines?.let { lines ->
            val i = lines.indexOfLast { t >= it.from - .05f }
            lines.getOrNull(i)?.takeIf { t < minOf(it.to + .6f, lines.getOrNull(i + 1)?.let { n -> n.from - .05f } ?: 99f) }?.let { l ->
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 26.dp).padding(bottom = 84.dp)) { Words(l.who, l.text, (t - l.from) / (l.to - l.from)) }
            }
        }
        AnimatedVisibility(take == "call" && t in .6f..3.2f, enter = fadeIn(tween(200)), exit = fadeOut(tween(400))) { key(run) { PlaceCard("Tuesday, 22:40") } }
        AnimatedVisibility(take == "call" && t in 1.2f..3.3f, Modifier.align(Alignment.BottomCenter).padding(bottom = 60.dp), enter = fadeIn(tween(500)), exit = fadeOut(tween(400))) {
            Text("Drag the picture to look around", color = Color(0xCCFFFFFF), fontSize = 14.sp, style = shade)
        }

        if (choosing) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(s.prompt, color = Color.White, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, style = shade, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
            if (timer != null) Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF)), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth(left.coerceIn(.001f, 1f)).height(5.dp).background(if (left < .3f) Color(0xFFE88A7A) else Color.White))
            }
            s.options.forEachIndexed { n, o -> FilmOption(o.text, 200 + n * 140) { m.sound("tap"); choose(n) } }
        }

        AnimatedVisibility(done, enter = fadeIn(tween(900)), exit = fadeOut(tween(200))) {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom)) {
                s.options.getOrNull(picked)?.let { o ->
                    if (late) timer?.note?.let { Text(it, color = Color(0xFFE88A7A), fontSize = 15.sp, style = shade) }
                    o.note?.let { Text(it, color = Pal.amberSoft, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = shade) }
                    Text(o.outcome.pick(m.flags), color = Color.White, fontSize = 17.sp, lineHeight = 25.sp, style = shade)
                }
                Spacer(Modifier.height(2.dp))
                PrimaryButton("Try another answer", Modifier.fillMaxWidth()) { m.sound("tap"); again() }
                SecondaryButton("Play the call again", Modifier.fillMaxWidth()) { m.sound("tap"); begin() }
                Text("On this phone: ${live.average} pictures a second, ${live.slowest} at the slowest moment" + (if (live.sharpness < 1f) ", sharpness ${(live.sharpness * 100).toInt()}%" else ""), color = Pal.quiet, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }

        // the title, until everything is ready
        val cover by animateFloatAsState(if (run > 0 || still != null && ready) 0f else 1f, tween(700), label = "cover")
        if (cover > 0f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = cover }.background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 32.dp)) {
                Text("LIVE 3D TEST", color = Pal.amber, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                Text("The call", style = Heading, fontSize = 34.sp, color = Color.White)
                val p = problem
                if (p == null) Box(Modifier.padding(top = 10.dp).fillMaxWidth(.5f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Pal.track)) { Box(Modifier.fillMaxWidth(progress.coerceIn(.001f, 1f)).height(3.dp).background(Pal.amber)) }
                else { Text("This didn't work on your phone. Please send me this text:", style = Body, textAlign = TextAlign.Center); Text(p.take(400), color = Pal.quiet, fontSize = 12.sp) }
            }
        }

        val dim by animateFloatAsState(if (showUi || done || paused || !ready) 1f else 0f, tween(400), label = "ui")
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }.windowInsetsPadding(WindowInsets.displayCutout).padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Pill("←") { back() }
            if (run > 0 && !done) Pill(if (paused) "▶" else "❚❚") { if (paused) goOn() else { paused = true; live.sound.pause() } }
        }
        if (paused) Text("Paused", color = Color.White, fontSize = 15.sp, style = shade, modifier = Modifier.align(Alignment.Center))
    }
}

/** What is being said, arriving with the voice of the one who says it. */
@Composable
private fun Words(who: String, said: String, k: Float) {
    val text = app.steady.ui.local(said)
    val n = Lang.written(text, (text.length * k * 1.15f).toInt())
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text((if (who == "you") "You" else People.name(who)).uppercase(), color = if (who == "you") Pal.amber else Pal.teal, fontSize = 11.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.Bold, style = shade)
        Text(buildAnnotatedString { append(text.take(n)); pushStyle(SpanStyle(color = Color.Transparent, shadow = Shadow(Color.Transparent, Offset.Zero, .1f))); append(text.drop(n)); pop() }, Modifier.fillMaxWidth(), style = shade.copy(color = Color.White, fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
    }
}
