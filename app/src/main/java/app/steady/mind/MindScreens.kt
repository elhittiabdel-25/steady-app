package app.steady.mind

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import app.steady.data.Lang
import app.steady.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.Lesson
import app.steady.speech.Speaker
import app.steady.ui.Body
import app.steady.ui.Eyebrow
import app.steady.ui.Heading
import app.steady.ui.LinkText
import app.steady.ui.Pal
import app.steady.ui.Panel
import app.steady.ui.PrimaryButton
import app.steady.ui.Screen
import app.steady.ui.SecondaryButton
import app.steady.ui.Spoken
import app.steady.ui.TopBar
import app.steady.ui.evColor
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun tagLabel(tag: String) = when (tag) {
    "resisted" -> "You saw through it"
    "fell" -> "You fell for it"
    else -> "Partly"
}

internal fun tagColor(tag: String) = when (tag) {
    "resisted" -> Pal.teal
    "fell" -> Color(0xFFE88A7A)
    else -> Pal.amberSoft
}

// ---------------------------------------------------------------- home

@Composable
fun MindHome(m: MindStore, go: (Screen) -> Unit, onBackup: () -> Unit = {}, onRestore: () -> Unit = {}) {
    @Suppress("UNUSED_VARIABLE") val v = m.version
    val seasons = m.episodes.groupBy { it.season }
    // the season you're in is open; the others fold away until you tap them
    val current = seasons.entries.firstOrNull { (_, eps) -> eps.any { !m.isDone(it.id) } }?.key ?: seasons.keys.lastOrNull()
    var open by remember { mutableStateOf(setOfNotNull(current)) }
    val anyDone = m.episodes.any { m.isDone(it.id) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!Lang.ar && !app.steady.BuildConfig.GAME_ONLY) Text("Mind", style = Heading, fontSize = 28.sp)
        Text("Play through real situations, see where your choices lead, and learn the psychology behind them. Your choices are remembered across the whole story.", style = Body)

        val hero = app.steady.data.Hero
        if (hero.on) {
            val fit = hero.goals.getOrNull(hero.goal)?.seasons.orEmpty().flatMap { s -> seasons[s].orEmpty() }.firstOrNull { !m.isDone(it.id) }
            app.steady.ui.HeroCard(fit?.let { "Fits what you want: season ${it.season}, episode ${it.number}" }, { fit?.let { go(Screen.MindPlay(it.id)) } }) { go(Screen.Hero) }
        }
        // this scene was acted for the man
        if (!hero.woman) Panel(border = Pal.amber, onClick = { go(Screen.MindLive) }) {
            Eyebrow("Short scene", Pal.amberSoft)
            Text("The call", color = Pal.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("Hamza calls, and reacts to what you answer. Two minutes, best with headphones. Your story doesn't change.", color = Pal.text2, fontSize = 14.sp, lineHeight = 20.sp)
        }

        // daily practice and things waiting for you
        if (anyDone) {
            val today = m.caseDoneToday()
            Panel(border = if (today) null else Pal.amber, onClick = { go(Screen.MindCase(daily = !today)) }) {
                Eyebrow(if (today) "Case of the day · done" else "Case of the day", if (today) Pal.teal else Pal.amberSoft)
                Text(
                    if (today) "Come back tomorrow to keep your streak. Tap to practise another case."
                    else "A scene from your story: spot the idea at play, then choose again. Two minutes.",
                    color = Pal.text2, fontSize = 14.sp, lineHeight = 20.sp,
                )
                Text("Streak: ${m.caseStreak} day${if (m.caseStreak == 1) "" else "s"} · best ${m.caseBest}", color = Pal.teal, fontSize = 13.sp)
            }
            val ready = m.episodes.filter { m.isDone(it.id) && m.quizReady(it.id) }
            if (ready.isNotEmpty()) {
                Eyebrow("Quizzes ready", Pal.amberSoft)
                ready.forEach { e ->
                    Panel(border = Pal.amber, onClick = { go(Screen.MindQuiz(e.id)) }) {
                        Text("S${e.season} · E${e.number} · ${e.title}", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("${e.quiz.size} quick questions" + (m.quizScore(e.id)?.let { " · last score $it / ${e.quiz.size}" } ?: ""), color = Pal.text2, fontSize = 13.sp)
                    }
                }
            }
            val got = Achievements.unlocked(m).size
            SecondaryButton("Achievements · $got of ${Achievements.all(m).size}", Modifier.fillMaxWidth()) { go(Screen.MindAchievements) }
            SecondaryButton("Relationships", Modifier.fillMaxWidth()) { go(Screen.MindPeople) }
        }

        seasons.forEach { (season, eps) ->
            val done = eps.count { m.isDone(it.id) }
            val expanded = season in open
            val first = eps.first()
            Panel(onClick = { open = if (expanded) open - season else open + season }) {
                if (expanded) ComicPanel(first.scenes.first().panels.first(), Modifier.clip(RoundedCornerShape(10.dp)), animate = false, painted = m.paintedFor(first))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Eyebrow("Season $season", Pal.amberSoft)
                        Text(first.topic, color = Pal.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(if (expanded) "▲" else "▼", color = Pal.quiet, fontSize = 14.sp)
                }
                Text(
                    when (done) {
                        eps.size -> "Finished · ${eps.sumOf { m.endingsFound(it) }} of ${eps.sumOf { m.endingsTotal(it) }} endings found"
                        0 -> "${eps.size} episodes"
                        else -> "$done of ${eps.size} episodes"
                    },
                    color = Pal.teal, fontSize = 13.sp,
                )
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Pal.track)) {
                    Box(Modifier.fillMaxWidth((done.toFloat() / eps.size).coerceAtLeast(0.001f)).height(4.dp).background(Pal.amber))
                }
            }
            if (expanded) {
                eps.forEach { e -> EpisodeRow(m, e, go) }
                val cards = eps.filter { m.isDone(it.id) }.flatMap { it.cards }
                if (cards.isNotEmpty()) {
                    Eyebrow("Ideas from this season · ${cards.size}", Pal.quiet, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
                    cards.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp).clip(RoundedCornerShape(10.dp)).background(Pal.panel)
                                .clickable { go(Screen.MindCard(c.id)) }.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(c.title, color = Pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text(c.ev, color = evColor(c.ev), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (m.picks().isNotEmpty()) SecondaryButton("Your patterns", Modifier.fillMaxWidth()) { go(Screen.MindPatterns) }
        SecondaryButton("Voices and reading", Modifier.fillMaxWidth()) { go(Screen.Voices) }
        SecondaryButton("Save a backup of your progress", Modifier.fillMaxWidth()) { onBackup() }
        SecondaryButton("Bring back a saved progress", Modifier.fillMaxWidth()) { onRestore() }
        SecondaryButton("Credits and licences", Modifier.fillMaxWidth()) { go(Screen.Credits) }
        if (app.steady.BuildConfig.GAME_ONLY) { // Google Play asks for this link in the app too
            val uri = androidx.compose.ui.platform.LocalUriHandler.current
            SecondaryButton("Privacy policy", Modifier.fillMaxWidth()) { runCatching { uri.openUri("https://claude.ai/artifact/1SaZ1qWBYgRcciny6oNC9P") } }
        }
        Box(Modifier.height(16.dp))
    }
}

/** One episode inside its season: status, endings found, and its quiz. */
@Composable
private fun EpisodeRow(m: MindStore, e: Episode, go: (Screen) -> Unit) {
    val done = m.isDone(e.id)
    val idx = m.sceneIndex(e.id)
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp).clip(RoundedCornerShape(12.dp)).background(Pal.panel)
            .clickable { go(Screen.MindPlay(e.id)) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(50)).background(if (done) Pal.amber else Pal.track),
            contentAlignment = Alignment.Center,
        ) { Text(if (done) "✓" else "${e.number}", color = if (done) Pal.onAmber else Pal.text, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text((if (e.finale) "Finale · " else "") + e.title, color = Pal.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                when {
                    done -> "Endings ${m.endingsFound(e)} / ${m.endingsTotal(e)} · tap to replay"
                    m.started(e.id) && idx > 0 -> "Continue · scene ${idx + 1}"
                    else -> "${e.scenes.count { !it.echo }} decisions"
                },
                color = Pal.teal, fontSize = 12.sp,
            )
            if (done) Text(
                "Endings and \"what if\" ›", color = Pal.amberSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { go(Screen.MindReplay(e.id)) },
            )
            if (done && !m.quizReady(e.id)) {
                Text(
                    "Quiz back ${m.quizDue(e.id)?.format(DateTimeFormatter.ofPattern(if (Lang.ar) "EEEE d MMMM" else "EEE d MMM", Lang.locale)) ?: "soon"}" + (m.quizScore(e.id)?.let { " · last $it/${e.quiz.size}" } ?: ""),
                    color = Pal.quiet, fontSize = 12.sp,
                    modifier = Modifier.clickable { m.quizNow(e.id); go(Screen.MindQuiz(e.id)) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- the episode player

/** Test runs on an emulator: plays by itself, or jumps to one moment. Only ever switched on in debug builds. */
object Auto {
    var on = false
    var stepMs = 150L
    /** at the real pace, with voices; only the answers are given by themselves */
    var slow = false
    /** and the story text is read too, as with "Voice on" */
    var told = false
    /** "scene/step" to open directly, e.g. "contract/game". Steps: shot number, talk, game, choice, outcome0..3, debrief, ending. */
    var at: String? = null
    var onEnd: (String) -> Unit = {}

    /** Writes down what the interface is busy with whenever it doesn't answer for more than half a second. */
    fun watch() = Thread({
        val ui = android.os.Looper.getMainLooper(); val h = android.os.Handler(ui)
        while (true) {
            val seen = java.util.concurrent.CountDownLatch(1); h.post { seen.countDown() }; var n = 0
            while (!seen.await(600, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                n++; android.util.Log.w("SteadyAuto", "interface busy for ${n * 600} ms: " + ui.thread.stackTrace.take(16).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName })
            }
            Thread.sleep(100)
        }
    }, "Watch").apply { isDaemon = true; start() }
}

private enum class Kind { SHOT, TALK, GAME, CHOICE }

@Composable
fun MindPlayer(m: MindStore, speaker: Speaker, epId: String, back: () -> Unit, go: (Screen) -> Unit) {
    val e = m.episode(epId) ?: run { back(); return }
    if (e.filmEnding.isNotEmpty() && m.paintedFor(e)) { FilmPlayer(m, speaker, e, back); return }
    @Suppress("UNUSED_VARIABLE") val v = m.version
    val jump = remember { Auto.at?.split("/").also { Auto.at = null } }
    // fresh start when never played or replaying a finished episode
    var sceneIdx by remember {
        mutableIntStateOf(
            when {
                jump != null -> e.scenes.indexOfFirst { it.id == jump[0] }.coerceAtLeast(0)
                !m.started(e.id) || m.isDone(e.id) -> { m.begin(e); m.firstScene(e) }
                // new scenes may have been added since you stopped: never resume on one that doesn't happen in your story
                else -> m.sceneIndex(e.id).coerceIn(0, e.scenes.lastIndex).let { if (m.sceneOk(e, it)) it else m.nextScene(e, it) ?: m.firstScene(e) }
            }
        )
    }
    val s = e.scenes[sceneIdx]
    val shots = s.panels.size.coerceAtLeast(1)
    val talkSize = s.talk.size
    val lastPos = shots + talkSize + (if (s.game != null) 1 else 0)
    fun kindOf(p: Int) = when { p < shots -> Kind.SHOT; p < shots + talkSize -> Kind.TALK; p < lastPos -> Kind.GAME; else -> Kind.CHOICE }

    var phase by remember { mutableStateOf(when { jump == null -> "story"; jump[1].startsWith("outcome") -> "outcome"; jump[1] in setOf("debrief", "ending") -> jump[1]; else -> "story" }) }
    var picked by remember { mutableIntStateOf(jump?.get(1)?.takeIf { it.startsWith("outcome") }?.removePrefix("outcome")?.toIntOrNull() ?: if (jump != null) 0 else -1) }
    // where we are inside the scene: its shots one by one, then each dialogue, then the playable moment, then the choice
    var pos by remember(sceneIdx) {
        mutableIntStateOf(when (jump?.takeIf { e.scenes[sceneIdx].id == it[0] }?.get(1)) { "talk" -> shots; "game" -> shots + talkSize; "choice" -> lastPos; "last" -> shots - 1; else -> 0 })
    }
    val kind = kindOf(pos)
    var replied by remember(sceneIdx, pos) { mutableIntStateOf(-1) }
    var played by remember(sceneIdx, pos) { mutableStateOf<Boolean?>(null) }
    var recap by remember(sceneIdx) { mutableStateOf(false) }
    // the options in a new random order each time; an earned one always comes last
    val order = remember(sceneIdx, phase == "ending") { s.options.indices.filter { s.options[it].needs.isEmpty() }.shuffled() + s.options.indices.filter { s.options[it].needs.isNotEmpty() } }
    val scroll = rememberScrollState()
    var narrate by remember { mutableStateOf(m.autoNarrate && !Auto.on) }
    var timedOut by remember { mutableStateOf(false) }
    var timeLeft by remember { mutableStateOf(1f) }
    // the episode's title card, shown when the episode starts from the beginning
    var titleCard by remember { mutableStateOf(jump == null && sceneIdx == m.firstScene(e) && !Auto.on) }
    LaunchedEffect(sceneIdx, phase, m.ambient) { m.backdrop(e, sceneIdx, phase) }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) m.ambience.pause()
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) m.ambience.resume()
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs); m.ambience.stop() }
    }
    val view = LocalView.current
    fun buzz(kind: Int) { if (m.effects) view.performHapticFeedback(kind) }

    val stepKey = sceneIdx * 1000 + when (phase) { "story" -> pos; "outcome" -> 900; "debrief" -> 901; else -> 999 }
    val pid = 700_000 + stepKey
    LaunchedEffect(stepKey) { scroll.scrollTo(0) }
    LaunchedEffect(replied) { if (replied >= 0) { delay(150); scroll.animateScrollTo(scroll.maxValue) } }
    LaunchedEffect(played) { if (played != null) { delay(500); scroll.animateScrollTo(scroll.maxValue) } }

    // reading aloud: each moment is read as it appears, and the story moves on by itself when there's nothing to decide
    val passive = phase == "story" && (kind == Kind.SHOT || kind == Kind.TALK && replied >= 0)
    LaunchedEffect(stepKey, narrate, titleCard, replied) {
        if (narrate && !titleCard) {
            val parts = phaseParts(m, e, sceneIdx, phase, picked, pos, replied, order)
            if (parts.isNotEmpty()) speaker.play(listOf(pid), 0, { e.title }, { parts })
        }
    }
    var heard by remember(stepKey, replied) { mutableStateOf(false) }

    fun nextScene() {
        val nx = m.nextScene(e, sceneIdx)
        m.sound("whoosh", 0.5f)
        if (nx == null) { m.finish(e); phase = "ending" } else {
            sceneIdx = nx
            m.advance(e, nx)
            picked = -1
            timedOut = false
            phase = "story"
        }
    }
    fun step() { if (phase == "story" && pos < lastPos) { m.sound("tap", 0.25f); speaker.stop(); pos++ } }
    fun choose(i: Int, late: Boolean = false) {
        if (phase != "story") return
        timedOut = late
        picked = i
        m.choose(e, sceneIdx, i)
        phase = "outcome"
        when (s.options[i].tag) {
            "fell" -> buzz(HapticFeedbackConstants.LONG_PRESS)
            else -> buzz(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
    LaunchedEffect(speaker.speaking, stepKey, replied) {
        if (speaker.speaking && speaker.cardId == pid) heard = true
        else if (!speaker.speaking && heard && passive && narrate) { delay(500); step() }
    }

    // timed choices: the clock starts once the options have been read (or straight away when not reading aloud)
    val timer = if (phase == "story" && kind == Kind.CHOICE && !s.echo) m.timerFor(s) else null
    val reading = narrate && speaker.speaking && speaker.available
    LaunchedEffect(stepKey, reading, titleCard, timer != null) {
        if (timer == null || titleCard || Auto.on) return@LaunchedEffect
        timeLeft = 1f
        if (reading) return@LaunchedEffect
        val total = timer.seconds * 1000L
        var elapsed = 0L
        while (elapsed < total) {
            delay(100)
            elapsed += 100
            timeLeft = 1f - elapsed.toFloat() / total
            if (elapsed % 1000L == 0L) {
                val left = (total - elapsed) / 1000L
                m.sound("tick", if (left <= 3) 0.9f else 0.35f)
                if (left <= 3) buzz(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        m.sound("timeout")
        choose(timer.default, late = true)
    }

    // the test player
    LaunchedEffect(stepKey, replied, played) {
        if (!Auto.on) return@LaunchedEffect
        delay(Auto.stepMs)
        when {
            phase == "ending" -> Auto.onEnd(e.id)
            phase == "debrief" || phase == "outcome" && (s.echo || e.debriefAtEnd) -> nextScene()
            phase == "outcome" -> phase = "debrief"
            kind == Kind.SHOT || replied >= 0 || played != null -> step()
            kind == Kind.TALK -> { val j = s.talk[pos - shots].replies.indices.random(); m.reply(e, sceneIdx, pos - shots, j); replied = j }
            kind == Kind.GAME -> { val w = listOf(true, false).random(); m.saveGame(e, s.id, w); played = w }
            else -> choose(s.options.indices.filter { m.open(s.options[it]) }.random())
        }
    }

    // which character is being read aloud right now, so their mouth moves
    fun talker(f: ComicFrame): String? {
        if (!(narrate && speaker.speaking && speaker.cardId == pid)) return null
        return when (speaker.partKey) {
            "say" -> f.say?.who
            "line", "ans" -> s.talk.getOrNull(pos - shots)?.who?.takeIf { w -> f.chars.any { it.who == w } }
            else -> null
        }
    }
    // the shot on stage: this one, or for a dialogue the last one where that person is standing
    val talkWith = if (phase == "story" && kind == Kind.TALK) s.talk[pos - shots].who else null
    val shotIdx = when {
        pos < shots -> pos
        talkWith != null -> s.panels.indexOfLast { f -> f.chars.any { it.who == talkWith } }.takeIf { it >= 0 } ?: (shots - 1)
        else -> shots - 1
    }
    fun withFaces(f: ComicFrame): ComicFrame {
        var out = f
        // faces follow what was said; after the first showing, the speech bubble makes room for the dialogue
        s.talk.take((pos - shots).coerceAtLeast(0) + (if (replied >= 0) 1 else 0)).forEachIndexed { i, b ->
            val face = b.replies.getOrNull(m.replyOf(e, sceneIdx, i))?.face ?: return@forEachIndexed
            out = out.copy(chars = out.chars.map { c -> if (c.who == b.who) c.copy(face = face) else c })
        }
        return if (pos >= shots) out.copy(say = null, caption = null) else out
    }
    val option = s.options.getOrNull(picked)
    val stage: ComicFrame? = when {
        phase == "outcome" -> option?.panel ?: s.panels.lastOrNull()?.copy(say = null, caption = null)
        phase == "story" && kind != Kind.GAME -> s.panels.getOrNull(shotIdx)?.let { withFaces(it) }
        else -> null
    }
    // people already in the previous shot of the same place don't walk in again
    var before by remember { mutableStateOf<ComicFrame?>(null) }
    val stageId = stage?.let { listOf(it.bg, it.chars.map { c -> c.who to c.x }, it.props, phase == "outcome") }
    val present = remember(sceneIdx, stageId, stage?.say, stage?.caption) { before?.takeIf { it.bg == stage?.bg }?.chars?.map { it.who }?.toSet().orEmpty() }
    LaunchedEffect(sceneIdx, stageId, stage?.say, stage?.caption) { if (stage != null) before = stage }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopBar(if (phase == "ending") e.title else "S${e.season} · ${e.title}", back) {
            Box(
                Modifier.padding(end = 8.dp).clip(RoundedCornerShape(50)).background(if (narrate) Pal.amberDim else Pal.panel)
                    .clickable { if (narrate) { narrate = false; speaker.stop() } else narrate = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(if (narrate) "Stop" else "Listen", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (phase != "ending") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                e.scenes.indices.filter { it == sceneIdx || (if (it < sceneIdx) m.allPicks().any { p -> p.ep == e.id && p.scene == e.scenes[it].id } else m.sceneOk(e, it)) }.forEach { i ->
                    val done = i < sceneIdx || (i == sceneIdx && phase != "story")
                    val fill by animateFloatAsState(if (done) 1f else if (i == sceneIdx) 0.1f + 0.8f * pos / (lastPos + 1f) else 0f, tween(600), label = "seg")
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Pal.track)) {
                        Box(Modifier.fillMaxWidth(fill.coerceAtLeast(0.001f)).height(4.dp).background(Pal.amber))
                    }
                }
            }
        }
        // the stage stays in place while the words change underneath
        if (stage != null) {
            val mood = if (phase != "outcome") null else when (option?.tag) { "fell" -> "bad"; "resisted" -> "good"; else -> null }
            val focus = when {
                phase == "outcome" -> stage.say?.who
                talkWith != null -> talkWith
                kind == Kind.CHOICE -> "you"
                else -> null
            }
            androidx.compose.animation.Crossfade(sceneIdx to stageId, animationSpec = tween(420), label = "stage") { key ->
                // only the current shot is live; the one fading out keeps its last picture
                val hold = remember { arrayOf(stage) }
                if (key == (sceneIdx to stageId)) hold[0] = stage
                val f = hold[0]
                ComicPanel(
                    f, Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { if (passive) step() },
                    talking = talker(f), autoTalk = !narrate, painted = m.paintedFor(e), film = true, focus = focus, present = present, mood = mood,
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp)) {
            Box(Modifier.height(12.dp))
            AnimatedContent(
                targetState = stepKey,
                transitionSpec = { (fadeIn(tween(380, delayMillis = 90)) + slideInVertically(tween(380, delayMillis = 90)) { it / 14 }) togetherWith fadeOut(tween(120)) },
                label = "moment",
            ) { key ->
                if (key != stepKey) { Box(Modifier.fillMaxWidth().height(1.dp)); return@AnimatedContent }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (phase) {
                        "ending" -> Ending(m, e, speaker, pid)
                        "debrief" -> option?.let { Debriefing(s, it, speaker, pid) }
                        "outcome" -> option?.let { o ->
                            if (timedOut) m.timerFor(s)?.note?.let { Text(it, color = Color(0xFFE88A7A), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                            Text(o.text, color = Pal.quiet, fontSize = 13.sp, lineHeight = 19.sp, fontStyle = FontStyle.Italic)
                            Spoken(o.outcome.pick(m.flags), "outcome", pid, speaker, story)
                            StatChanges(m, o)
                            o.note?.let { RememberNote(m, it, pid, speaker) { buzz(HapticFeedbackConstants.CONTEXT_CLICK) } }
                            TrustNote(m, o.trust, "${e.id}/${s.id}") { buzz(HapticFeedbackConstants.CONTEXT_CLICK) }
                        }
                        else -> when (kind) {
                            Kind.SHOT -> {
                                if (pos == 0 && s.echo) s.because?.let { Because(m, it, pid, speaker) }
                                if (pos == 0 && sceneIdx == m.firstScene(e)) m.previous(e)?.let { pe -> Previously(m, pe, pid, speaker) }
                                if (pos == shots - 1) Spoken(s.text.pick(m.flags), "narr", pid, speaker, story)
                            }
                            Kind.TALK -> {
                                val i = pos - shots
                                val b = s.talk[i]
                                TalkLine(speaker, b.who, b.line.pick(m.flags), "line", pid)
                                val r = b.replies.getOrNull(replied)
                                if (r != null) {
                                    TalkLine(speaker, null, r.text, "me", pid)
                                    r.answer?.let { TalkLine(speaker, b.who, it, "ans", pid) }
                                    TrustNote(m, r.trust, "${e.id}/${s.id}#$i", small = true) {}
                                } else b.replies.forEachIndexed { j, rp ->
                                    Panel(border = Pal.amberDim, onClick = {
                                        if (replied < 0) {
                                            m.sound("tap", 0.5f)
                                            buzz(HapticFeedbackConstants.KEYBOARD_TAP)
                                            m.reply(e, sceneIdx, i, j)
                                            replied = j
                                        }
                                    }) { Spoken(rp.text, "r$j", pid, speaker, TextStyle(color = Pal.text, fontSize = 15.sp, lineHeight = 21.sp)) }
                                }
                            }
                            Kind.GAME -> s.game?.let { g -> PlayMoment(m, g, m.paintedFor(e)) { w -> speaker.stop(); m.saveGame(e, s.id, w); played = w } }
                            Kind.CHOICE -> {
                                val res = m.gameResult(e.id, s.id)
                                if (res >= 0) s.game?.base?.let { g ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("◆", color = if (res == 1) Pal.teal else Pal.quiet, fontSize = 13.sp)
                                        Text(if (res == 1) g.win else g.lose, color = if (res == 1) Pal.teal else Pal.text2, fontSize = 13.sp, lineHeight = 19.sp)
                                    }
                                }
                                Text(
                                    if (recap) s.text.pick(m.flags) else "What was going on again? ›", color = if (recap) Pal.text2 else Pal.quiet, fontSize = if (recap) 14.sp else 13.sp, lineHeight = 20.sp,
                                    modifier = Modifier.clickable { recap = !recap },
                                )
                                Spoken(s.prompt, "prompt", pid, speaker, TextStyle(color = Pal.amberSoft, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold))
                                timer?.let { tmr ->
                                    val urgent = timeLeft < 0.3f
                                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Pal.track)) {
                                        Box(Modifier.fillMaxWidth(timeLeft.coerceIn(0.001f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (urgent) Color(0xFFE88A7A) else Pal.amber))
                                    }
                                    Text(
                                        if (reading) "Timed choice: the clock starts after the options are read" else "${(timeLeft * tmr.seconds).toInt() + 1} seconds",
                                        color = if (urgent) Color(0xFFE88A7A) else Pal.quiet, fontSize = 12.sp, fontWeight = if (urgent) FontWeight.SemiBold else FontWeight.Normal,
                                    )
                                }
                                order.forEach { i ->
                                    val o = s.options[i]
                                    if (!m.open(o)) { LockedOption(o); return@forEach }
                                    val earned = o.needs.isNotEmpty()
                                    Panel(border = if (earned) Pal.amber else Pal.line, color = if (earned) Pal.amber.copy(alpha = 0.10f) else Pal.panel, onClick = { m.sound("tap"); choose(i) }) {
                                        if (earned) Text("★ You earned this one", color = Pal.amber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Spoken(o.text, "opt$i", pid, speaker, TextStyle(color = Pal.text, fontSize = 15.sp, lineHeight = 22.sp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.height(12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val last = m.nextScene(e, sceneIdx) == null
            when (phase) {
                "story" -> when {
                    passive -> SecondaryButton("Continue", Modifier.weight(1f)) { step() }
                    kind == Kind.GAME && played != null -> PrimaryButton("Continue", Modifier.weight(1f)) { step() }
                    kind == Kind.GAME -> Text("Skip this ›", color = Pal.quiet, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clickable { step() }.padding(10.dp))
                }
                "outcome" -> if (!e.debriefAtEnd && !s.echo) PrimaryButton("What was going on?", Modifier.weight(1f)) { m.sound("whoosh", 0.4f); phase = "debrief" } else {
                    PrimaryButton(if (last) "See how it ends" else "Continue", Modifier.weight(1f)) { nextScene() }
                }
                "debrief" -> PrimaryButton(if (last) "See how it ends" else "Next scene", Modifier.weight(1f)) { nextScene() }
                else -> PrimaryButton("Done", Modifier.weight(1f)) { back() }
            }
        }
    }
    // between scenes: a short cut to black
    val cut = remember { Animatable(0f) }
    LaunchedEffect(sceneIdx, phase == "ending") { cut.snapTo(1f); cut.animateTo(0f, tween(650)) }
    if (cut.value > 0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = cut.value)))
    if (titleCard) TitleCard(m, e) { titleCard = false }
  }
}

/** What you did earlier that made this scene happen. */
@Composable
private fun Because(m: MindStore, text: String, pid: Int, speaker: Speaker) {
    LaunchedEffect(text) { delay(500); m.sound("remember", 0.6f) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.amber.copy(alpha = 0.12f)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("↩", color = Pal.amber, fontSize = 18.sp)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("EARLIER", color = Pal.amber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
            Spoken(text, "because", pid, speaker, TextStyle(color = Pal.amberSoft, fontSize = 15.sp, lineHeight = 21.sp, fontStyle = FontStyle.Italic))
        }
    }
}

/** One line in a conversation: theirs on the left with their name, yours on the right. */
@Composable
private fun TalkLine(speaker: Speaker, who: String?, text: String, key: String, pid: Int) {
    var shown by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) { shown = true }
    AnimatedVisibility(shown, enter = fadeIn(tween(350)) + slideInHorizontally(tween(350)) { if (who == null) it / 4 else -it / 4 }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (who == null) Arrangement.End else Arrangement.Start) {
            Column(
                Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(14.dp))
                    .background(if (who == null) Pal.amber.copy(alpha = 0.14f) else Pal.panel).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    who?.let { w -> speaker.roles.firstOrNull { it.who == w }?.name?.substringBefore(",") ?: w.replaceFirstChar { it.uppercase() } } ?: "You",
                    color = if (who == null) Pal.amberSoft else Pal.teal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp,
                )
                Spoken(text, key, pid, speaker, TextStyle(color = Pal.text, fontSize = 15.sp, lineHeight = 22.sp))
            }
        }
    }
}

/** "Previously": how the last episode ended, in your story. */
@Composable
private fun Previously(m: MindStore, pe: Episode, pid: Int, speaker: Speaker) {
    val flags = m.flags
    Panel(color = Pal.panel, border = Pal.line) {
        Eyebrow("Previously · ${pe.title}", Pal.quiet)
        pe.ending.forEachIndexed { i, part -> Spoken(part.text.pick(flags), "prev$i", pid, speaker, TextStyle(color = Pal.text2, fontSize = 14.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic)) }
    }
}

/** The opening card of an episode: season, number and title, like a chapter screen. Tap to skip. */
@Composable
private fun TitleCard(m: MindStore, e: Episode, done: () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        m.sound("title")
        a.animateTo(1f, tween(3400, easing = LinearEasing))
        done()
    }
    fun pr(v: Float, from: Float, len: Float) = ((v - from) / len).coerceIn(0f, 1f)
    val v = a.value
    val out = 1f - pr(v, 0.86f, 0.14f)
    Box(
        Modifier.fillMaxSize().background(Color(0xFF080B10).copy(alpha = out)).clickable { done() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(32.dp).graphicsLayer { alpha = out },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val a1 = pr(v, 0.02f, 0.14f)
            Text(
                if (e.finale) "SEASON ${e.season} · FINALE" else "SEASON ${e.season} · EPISODE ${e.number}",
                color = Pal.amberSoft, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 4.sp,
                modifier = Modifier.graphicsLayer { alpha = a1; translationY = (1f - a1) * 24f },
            )
            Box(Modifier.width((180f * pr(v, 0.1f, 0.22f)).dp).height(2.dp).background(Pal.amber))
            val a2 = pr(v, 0.16f, 0.2f)
            Text(
                e.title, style = Heading, fontSize = 36.sp, textAlign = TextAlign.Center, lineHeight = 42.sp,
                modifier = Modifier.graphicsLayer { alpha = a2; translationY = (1f - a2) * 36f; scaleX = 0.94f + 0.06f * a2; scaleY = 0.94f + 0.06f * a2 },
            )
            val a3 = pr(v, 0.34f, 0.2f)
            Text(e.topic, color = Pal.quiet, fontSize = 14.sp, letterSpacing = 1.sp, modifier = Modifier.graphicsLayer { alpha = a3 })
        }
    }
}

/** How this choice moved your stats, counting up or down. */
@Composable
internal fun StatChanges(m: MindStore, o: Option) {
    val defs = m.episodes.flatMap { it.stats }.distinctBy { it.key }
    val changes = o.stats.filter { it.value != 0f }
    if (changes.isEmpty()) return
    var shown by remember(o) { mutableStateOf(false) }
    LaunchedEffect(o) {
        delay(700)
        shown = true
        m.sound(if (changes.values.sum() >= 0f) "up" else "down", 0.6f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        changes.entries.forEachIndexed { i, (key, d) ->
            AnimatedVisibility(shown, enter = fadeIn(tween(400, delayMillis = i * 180)) + slideInHorizontally(tween(400, delayMillis = i * 180)) { -it / 3 }) {
                val after = m.stat(key)
                val v by animateFloatAsState(if (shown) after else after - d, tween(1100, delayMillis = 200 + i * 180), label = "stat")
                val money = key == "budget" || key == "savings"
                val col = if (d > 0) Pal.teal else Color(0xFFE88A7A)
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(col.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(if (d > 0) "▲" else "▼", color = col, fontSize = 11.sp)
                    Text(defs.firstOrNull { it.key == key }?.name ?: key, color = Pal.text2, fontSize = 13.sp)
                    Text(
                        if (money) (if (Lang.inDirhams) Lang.money(v) + " " + Lang.moneyUnit(v) else "€" + String.format(Locale.ENGLISH, "%.1f", v) + "k") else String.format(Locale.ENGLISH, "%.1f", v).removeSuffix(".0") + " / 10",
                        color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/** "Salma will remember that." for the people a choice affected; null if nobody. */
fun trustLine(t: Map<String, Float>): String? {
    val who = t.filter { it.value != 0f }.keys.toList(); val names = who.map { app.steady.data.t(People.name(it)) }
    if (Lang.ar) return if (who.isEmpty()) null else (if (who[0] in People.women) "ستتذكّر " else "سيتذكّر ") + names.joinToString(" و") + " هذا."
    return when (names.size) {
        0 -> null
        1 -> "${names[0]} will remember that."
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last() + " will remember that."
    }
}

/** Telltale's "X will remember that", with an arrow showing whether it brought you closer or not. */
@Composable
internal fun TrustNote(m: MindStore, t: Map<String, Float>, key: String, small: Boolean = false, buzz: () -> Unit) {
    val line = trustLine(t) ?: return
    val up = t.values.sum() >= 0f
    var shown by remember(key) { mutableStateOf(small) }
    LaunchedEffect(key) {
        if (!small) { delay(2100); shown = true; m.sound(if (up) "up" else "down", 0.6f); buzz() }
    }
    AnimatedVisibility(shown, enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 2 }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = if (small) 8.dp else 0.dp)) {
            Text(if (up) "▲" else "▼", color = if (up) Color(0xFF8FD19E) else Color(0xFFE88A7A), fontSize = if (small) 11.sp else 13.sp)
            Text(line, color = Pal.text2, fontSize = if (small) 12.sp else 14.sp, fontStyle = FontStyle.Italic)
        }
    }
}

/** "Hamza will remember that": slides in after a beat, with a soft bell. */
@Composable
internal fun RememberNote(m: MindStore, note: String, pid: Int, speaker: Speaker, buzz: () -> Unit) {
    var shown by remember(note) { mutableStateOf(false) }
    LaunchedEffect(note) {
        delay(1300)
        shown = true
        m.sound("remember", 0.7f)
        buzz()
    }
    AnimatedVisibility(shown, enter = fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 2 }) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.amber.copy(alpha = 0.10f)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(Pal.amber))
            Spoken(note, "note", pid, speaker, TextStyle(color = Pal.amberSoft, fontSize = 15.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
internal fun Debriefing(s: MScene, o: Option, speaker: Speaker, pid: Int, kp: String = "d") {
    val d = s.debrief
    Eyebrow(tagLabel(o.tag), tagColor(o.tag))
    Spoken(d.title, "$kp-title", pid, speaker, Heading.copy(fontSize = 24.sp))
    Spoken(d.body, "$kp-body", pid, speaker, Body)
    Eyebrow("The research", Pal.amberSoft)
    Spoken(d.research, "$kp-research", pid, speaker, Body)
    d.bar?.let { b -> BarPair(b) }
    Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
        Eyebrow("How it should have gone", Pal.amberSoft)
        Spoken(d.better, "$kp-better", pid, speaker, TextStyle(color = Pal.text, fontSize = 15.sp, lineHeight = 23.sp))
    }
}

private val story = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, color = Pal.text)

/** What Listen reads for each moment of an episode; characters' lines are read in their own voices. */
private fun phaseParts(m: MindStore, e: Episode, sceneIdx: Int, phase: String, picked: Int, pos: Int, replied: Int, order: List<Int>): List<Speaker.Part> = buildList {
    val flags = m.flags
    if (phase == "ending") {
        add(Speaker.Part("", "How it ended."))
        e.ending.forEachIndexed { i, part -> add(Speaker.Part("", part.title + ".")); add(Speaker.Part("end$i", part.text.pick(flags))) }
        if (e.debriefAtEnd) {
            add(Speaker.Part("", "What was really going on."))
            val picks = m.picks().filter { it.ep == e.id }
            e.scenes.forEachIndexed { i, sc ->
                if (sc.echo) return@forEachIndexed
                val o = sc.options.getOrNull(picks.firstOrNull { it.scene == sc.id }?.option ?: -1) ?: return@forEachIndexed
                add(Speaker.Part("", tagLabel(o.tag) + "."))
                add(Speaker.Part("e$i-title", sc.debrief.title))
                add(Speaker.Part("e$i-body", sc.debrief.body))
                add(Speaker.Part("e$i-research", sc.debrief.research))
                add(Speaker.Part("", "How it should have gone."))
                add(Speaker.Part("e$i-better", sc.debrief.better))
            }
        }
        e.teaser?.let { add(Speaker.Part("teaser", it)) }
        return@buildList
    }
    val s = e.scenes[sceneIdx]
    fun frame(f: ComicFrame, key: String) {
        f.caption?.let { add(Speaker.Part("", it.replace("·", ",") + ".")) }
        f.say?.let { add(Speaker.Part(key, it.text, it.who)) }
    }
    when (phase) {
        "story" -> {
            val shots = s.panels.size.coerceAtLeast(1)
            val i = pos - shots
            when {
                pos < shots -> {
                    if (pos == 0 && s.echo) s.because?.let { add(Speaker.Part("because", it)) }
                    if (pos == 0 && sceneIdx == m.firstScene(e)) m.previous(e)?.let { pe ->
                        add(Speaker.Part("", "Previously."))
                        pe.ending.forEachIndexed { k, part -> add(Speaker.Part("prev$k", part.text.pick(flags))) }
                    }
                    s.panels.getOrNull(pos)?.let { frame(it, "say") }
                    if (pos == shots - 1) add(Speaker.Part("narr", s.text.pick(flags)))
                }
                i < s.talk.size -> {
                    val b = s.talk[i]
                    val r = b.replies.getOrNull(replied)
                    if (r != null) {
                        add(Speaker.Part("me", r.text))
                        r.answer?.let { add(Speaker.Part("ans", it, b.who)) }
                    } else {
                        add(Speaker.Part("line", b.line.pick(flags), b.who))
                        b.replies.forEachIndexed { j, rp -> add(Speaker.Part("", "Reply ${j + 1}.")); add(Speaker.Part("r$j", rp.text)) }
                    }
                }
                s.game != null && i == s.talk.size -> { add(Speaker.Part("", s.game.base.title + ".")); add(Speaker.Part("", s.game.base.intro)) }
                else -> {
                    add(Speaker.Part("prompt", s.prompt))
                    order.filter { m.open(s.options[it]) }.forEachIndexed { n, o -> add(Speaker.Part("", "Option ${n + 1}.")); add(Speaker.Part("opt$o", s.options[o].text)) }
                }
            }
        }
        "outcome" -> {
            val o = s.options[picked.coerceIn(0, s.options.lastIndex)]
            o.panel?.let { frame(it, "say") }
            add(Speaker.Part("outcome", o.outcome.pick(flags)))
            o.note?.let { add(Speaker.Part("note", it)) }
            trustLine(o.trust)?.let { add(Speaker.Part("trust", it)) }
        }
        "debrief" -> {
            val o = s.options[picked.coerceIn(0, s.options.lastIndex)]
            add(Speaker.Part("", tagLabel(o.tag) + "."))
            add(Speaker.Part("d-title", s.debrief.title))
            add(Speaker.Part("d-body", s.debrief.body))
            add(Speaker.Part("", "The research."))
            add(Speaker.Part("d-research", s.debrief.research))
            add(Speaker.Part("", "How it should have gone."))
            add(Speaker.Part("d-better", s.debrief.better))
        }
    }
}

@Composable
private fun BarPair(b: Bar) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple(b.a, b.av, Pal.amber), Triple(b.b, b.bv, Pal.teal)).forEach { (label, value, c) ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, color = Pal.text2, fontSize = 13.sp)
                    Text(if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString(), color = c, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Pal.track)) {
                    Box(Modifier.fillMaxWidth((value / b.max).coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c))
                }
            }
        }
    }
}

@Composable
internal fun Ending(m: MindStore, e: Episode, speaker: Speaker, pid: Int) {
    val flags = m.flags
    Text("How it ended", style = Heading, fontSize = 26.sp)
    e.ending.forEachIndexed { i, part ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Eyebrow(part.title, Pal.amberSoft)
            Spoken(part.text.pick(flags), "end$i", pid, speaker, Body.copy(color = Pal.text, fontSize = 15.sp))
        }
    }
    Panel {
        Eyebrow("Where things stand", Pal.quiet)
        e.stats.forEach { st ->
            val value = m.stat(st.key)
            val delta = m.statDelta(e, st.key)
            val money = st.key == "budget" || st.key == "savings"
            fun fmt(x: Float) = if (x == x.toInt().toFloat()) x.toInt().toString() else String.format(Locale.ENGLISH, "%.1f", x)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(st.name, color = Pal.text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(
                    if (Lang.ar) (if (money) "${Lang.money(value)} ${Lang.moneyUnit(value)}" else "${fmt(value)} / 10") + (if (delta != 0f) "  (${if (money) Lang.money(delta, true) else (if (delta > 0) "+" else "") + fmt(delta)} في هذه الحلقة)" else "")
                    else (if (money && Lang.inDirhams) "${Lang.money(value)} ${Lang.moneyUnit(value)}" else if (money) "€${fmt(value)}k" else "${fmt(value)} / 10") + (if (delta != 0f) "  (${if (money && Lang.inDirhams) Lang.money(delta, true) else (if (delta > 0) "+" else "") + fmt(delta)} this episode)" else ""),
                    color = if (delta >= 0f) Pal.teal else Color(0xFFE88A7A), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    Panel {
        Eyebrow("Your decisions this episode", Pal.quiet)
        val picks = m.picks().filter { it.ep == e.id }
        e.scenes.filter { sc -> !sc.echo && picks.any { it.scene == sc.id } }.forEach { s ->
            val pk = picks.firstOrNull { it.scene == s.id }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s.debrief.title, color = Pal.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(pk?.let { tagLabel(it.tag) } ?: "-", color = pk?.let { tagColor(it.tag) } ?: Pal.quiet, fontSize = 13.sp)
            }
        }
    }
    if (e.debriefAtEnd) {
        Text("What was really going on", style = Heading, fontSize = 22.sp, modifier = Modifier.padding(top = 8.dp))
        val picks = m.picks().filter { it.ep == e.id }
        e.scenes.forEachIndexed { i, sc ->
            if (sc.echo) return@forEachIndexed
            val o = sc.options.getOrNull(picks.firstOrNull { it.scene == sc.id }?.option ?: -1) ?: return@forEachIndexed
            Panel(border = Pal.line) {
                Text("Your choice: " + o.text, color = Pal.quiet, fontSize = 13.sp, lineHeight = 18.sp)
                Debriefing(sc, o, speaker, pid, "e$i")
            }
        }
    }
    Text(
        "Endings found: ${m.endingsFound(e)} of ${m.endingsTotal(e)}. Replay with other choices to discover the rest.",
        color = Pal.amberSoft, fontSize = 14.sp,
    )
    NewAchievements(m)
    if (e.finale) SeasonRecap(m, e)
    Text("${e.cards.size} idea cards unlocked. Your quiz comes back in 3 days.", color = Pal.teal, fontSize = 14.sp)
    e.teaser?.let { Spoken(it, "teaser", pid, speaker, TextStyle(color = Pal.amberSoft, fontSize = 15.sp, fontStyle = FontStyle.Italic)) }
}

@Composable
private fun NewAchievements(m: MindStore) {
    val fresh = remember { Achievements.unlocked(m).filter { it.id !in m.seenAchievements() } }
    if (fresh.isEmpty()) return
    LaunchedEffect(Unit) { delay(600); m.sound("title", 0.6f); m.markAchievements(fresh.map { it.id }.toSet()) }
    fresh.forEach { a ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Pal.amber.copy(alpha = 0.14f)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("★", color = Pal.amber, fontSize = 22.sp)
            Column {
                Text("Achievement unlocked · ${a.title}", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(a.desc, color = Pal.text2, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun SeasonRecap(m: MindStore, e: Episode) {
    val seasonEps = m.episodes.filter { it.season == e.season }.map { it.id }.toSet()
    val picks = m.picks().filter { it.ep in seasonEps }
    val saw = picks.count { it.tag == "resisted" }
    Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
        Eyebrow("Season ${e.season} complete · ${e.topic}", Pal.amberSoft)
        Text("You saw through $saw of ${picks.size} traps", color = Pal.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        val caught = picks.filter { it.tag == "fell" }.map { it.biasTitle }.distinct()
        if (caught.isNotEmpty()) Text("The ones that caught you: " + caught.joinToString(Lang.comma) + ". Their idea cards are worth rereading.", color = Pal.text2, fontSize = 14.sp, lineHeight = 21.sp)
        else Text("None of the traps caught you this season.", color = Pal.text2, fontSize = 14.sp)
    }
}

// ---------------------------------------------------------------- idea cards

@Composable
fun MindCardScreen(m: MindStore, speaker: Speaker, id: Int, back: () -> Unit) {
    val c = m.card(id) ?: run { back(); return }
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Idea", back) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (speaker.speaking) Pal.amberDim else Pal.panel)
                    .padding(horizontal = if (app.steady.data.Hero.on) 14.dp else 0.dp),
            ) {
                LinkText(if (speaker.speaking) "Stop" else "Listen") {
                    if (speaker.speaking) speaker.stop()
                    else speaker.play(listOf(c.id), 0, { c.title }, { cardParts(c) })
                }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Eyebrow("Evidence: ${c.ev}", evColor(c.ev))
            Spoken(c.title, "title", c.id, speaker, Heading.copy(fontSize = 25.sp, lineHeight = 30.sp))
            Spoken(c.idea, "idea", c.id, speaker, Body)
            c.more.forEachIndexed { i, (h, t) ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow(h, Pal.amberSoft)
                    Spoken(t, "m$i", c.id, speaker, Body)
                }
            }
            c.keep?.let {
                Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
                    Eyebrow("Remember", Pal.amberSoft)
                    Spoken(it, "keep", c.id, speaker, TextStyle(color = Pal.text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium))
                }
            }
            Text("Source: ${c.src}", color = Pal.quiet, fontSize = 13.sp, lineHeight = 19.sp)
            c.url?.let { u -> LinkText("Read the study") { runCatching { uri.openUri(u) } } }
            Box(Modifier.height(16.dp))
        }
    }
}

private fun cardParts(c: Lesson): List<Speaker.Part> = buildList {
    add(Speaker.Part("title", c.title))
    add(Speaker.Part("idea", c.idea))
    c.more.forEachIndexed { i, (h, t) -> add(Speaker.Part("", "$h.")); add(Speaker.Part("m$i", t)) }
    c.keep?.let { add(Speaker.Part("", "Remember.")); add(Speaker.Part("keep", it)) }
}

// ---------------------------------------------------------------- quiz

@Composable
fun MindQuiz(m: MindStore, epId: String, back: () -> Unit) {
    val e = m.episode(epId) ?: run { back(); return }
    var i by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableIntStateOf(-1) }
    val answers = remember { mutableStateListOf<Boolean>() }
    var finished by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Quiz · Episode ${e.number}", back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (finished) {
                val score = answers.count { it }
                Text("$score / ${e.quiz.size}", style = Heading, fontSize = 40.sp)
                Text(
                    if (score == e.quiz.size) "All of it stuck. It comes back in a week, to keep it that way."
                    else "The ones you missed are the ones to reread. The quiz comes back in a week.",
                    style = Body,
                )
            } else {
                val q = e.quiz[i]
                Eyebrow("Question ${i + 1} of ${e.quiz.size}", Pal.amberSoft)
                Text(q.q, color = Pal.text, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
                q.options.forEachIndexed { j, opt ->
                    val border = when {
                        chosen < 0 -> Pal.line
                        j == q.answer -> Pal.teal
                        j == chosen -> Color(0xFFE88A7A)
                        else -> Pal.line
                    }
                    Panel(border = border, onClick = { if (chosen < 0) { chosen = j; answers.add(j == q.answer) } }) {
                        Text(opt, color = Pal.text, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                }
                if (chosen >= 0) {
                    Eyebrow(if (chosen == q.answer) "Right" else "Not quite", if (chosen == q.answer) Pal.teal else Color(0xFFE88A7A))
                    Text(q.why, style = Body)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp)) {
            when {
                finished -> PrimaryButton("Done", Modifier.weight(1f)) { back() }
                chosen >= 0 -> PrimaryButton(if (i == e.quiz.lastIndex) "See my score" else "Next", Modifier.weight(1f)) {
                    if (i == e.quiz.lastIndex) { m.saveQuiz(e.id, answers.count { it }); finished = true }
                    else { i++; chosen = -1 }
                }
                else -> {}
            }
        }
    }
}

// ---------------------------------------------------------------- patterns

@Composable
fun MindPatterns(m: MindStore, back: () -> Unit) {
    val picks = m.picks()
    Column(Modifier.fillMaxSize()) {
        TopBar("Your patterns", back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val resisted = picks.count { it.tag == "resisted" }
            Text("You saw through $resisted of ${picks.size} traps", style = Heading, fontSize = 24.sp)
            Text("Every decision you make in the game is kept here, grouped by the mental trap it tested. Over the seasons, this shows which traps catch you most.", style = Body)
            picks.groupBy { it.bias }.forEach { (_, list) ->
                Panel {
                    Text(list.first().biasTitle, color = Pal.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        list.forEach { pk ->
                            Box(Modifier.width(18.dp).height(18.dp).clip(RoundedCornerShape(5.dp)).background(tagColor(pk.tag)))
                        }
                    }
                    Text(list.joinToString(" · ") { tagLabel(it.tag) }, color = Pal.text2, fontSize = 13.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("resisted", "mixed", "fell").forEach { tg ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.width(12.dp).height(12.dp).clip(RoundedCornerShape(3.dp)).background(tagColor(tg)))
                        Text(tagLabel(tg), color = Pal.quiet, fontSize = 12.sp)
                    }
                }
            }
            Box(Modifier.height(16.dp))
        }
    }
}
