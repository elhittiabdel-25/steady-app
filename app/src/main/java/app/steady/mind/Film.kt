package app.steady.mind

import android.app.Activity
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.viewinterop.AndroidView
import app.steady.data.Lang
import app.steady.live.FilmView
import app.steady.live.Speech
import app.steady.speech.Speaker
import app.steady.ui.Heading
import app.steady.ui.Pal
import app.steady.ui.PrimaryButton
import app.steady.ui.ease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every noise an episode can make. */
private fun noises(e: Episode): Set<String> = (e.scenes.mapNotNull { it.film }.flatMap { listOf(it.open, it.pre) + it.outcomes }.flatten() + e.filmEnding).flatMap { s -> s.fx + s.text.flatMap { it.fx } }.map { it.name }.toSet()


/** What you really say in an answer: the part between quotation marks. */
private fun quoted(t: String) = Regex("\"([^\"]+)\"").findAll(t).joinToString(" ") { it.groupValues[1] }
/** The face you make while you say it. */
private fun myFace(r: Reply) = if (r.trust.values.sum() < 0) "angry" else if (r.face == "sad") "worried" else if (r.trust.values.sum() > 0) "happy" else "neutral"

// ---------------------------------------------------------------- the player

@Composable
fun FilmPlayer(m: MindStore, speaker: Speaker, e: Episode, back: () -> Unit) {
    val v = m.version
    val jump = remember { Auto.at?.split("/").also { Auto.at = null } }
    var sceneIdx by remember {
        mutableIntStateOf(when {
            jump != null -> e.scenes.indexOfFirst { it.id == jump[0] }.coerceAtLeast(0)
            !m.started(e.id) || m.isDone(e.id) -> { m.begin(e); m.firstScene(e) }
            else -> m.sceneIndex(e.id).coerceIn(0, e.scenes.lastIndex).let { if (m.sceneOk(e, it)) it else m.nextScene(e, it) ?: m.firstScene(e) }
        })
    }
    val s = e.scenes[sceneIdx]
    val f = s.film ?: return
    // where we are: open -> talk -> game -> pre -> choice -> out -> note -> debrief, then the next scene; end -> credits after the last
    var seg by remember { mutableStateOf(jump?.get(1)?.trimEnd { it.isDigit() } ?: if (sceneIdx == m.firstScene(e) && m.previous(e) != null) "prev" else if (m.mission(e, sceneIdx) != null && m.walked(e, e.scenes[sceneIdx].id) < 0) "walk" else "open") }
    var i by remember { mutableIntStateOf(jump?.get(1)?.takeLastWhile { it.isDigit() }?.toIntOrNull() ?: 0) }
    var talkI by remember { mutableIntStateOf(0) }
    var replied by remember { mutableIntStateOf(-1) }
    var played by remember { mutableStateOf<Boolean?>(null) }
    var picked by remember { mutableIntStateOf(jump?.getOrNull(2)?.toIntOrNull() ?: if (jump != null) 0 else -1) }
    var paused by remember { mutableStateOf(false) }
    // the whole story is read to you, or only the characters speak, or nobody
    var narrate by remember { mutableStateOf(m.autoNarrate && (!Auto.on || Auto.told)) }
    var actors by remember { mutableStateOf(m.actors && (!Auto.on || Auto.slow)) }
    /** the answer you are saying right now, before the other one reacts */
    var mine by remember { mutableIntStateOf(-1) }
    var timedOut by remember { mutableStateOf(false) }
    val option = s.options.getOrNull(picked)
    val flags = remember(v, seg, sceneIdx) { m.flags }
    val view = LocalView.current
    fun buzz(k: Int) { if (m.effects) view.performHapticFeedback(k) }

    val list: List<Shot> = remember(sceneIdx, seg, picked, flags) {
        when (seg) {
            "open" -> f.open; "pre" -> f.pre; "out" -> f.outcomes.getOrNull(picked).orEmpty(); "end" -> e.filmEnding; else -> emptyList()
        }.filter { shotOk(it, flags) }
    }
    val beat = s.talk.getOrNull(talkI)
    fun plain(kind: String, who: String, face: String) = Shot(kind, f.bg, listOf(FChar(who, face, null, 0)), if (kind == "ots") "you" else null, emptyList(), who, false, f.grade, "cut", .42f, .5f, 1f, 1.06f, null, null, null, null, null, emptyMap(), null)
    val lastFace = s.panels.flatMap { it.chars }.lastOrNull { it.who == beat?.who }?.face ?: "neutral"
    val shot: Shot = when (seg) {
        "talk" -> beat!!.let { b ->
            val r = b.replies.getOrNull(replied)
            if (mine >= 0) plain("close", "you", myFace(b.replies[mine])).copy(text = listOf(Variant(emptyMap(), quoted(b.replies[mine].text))))
            else if (r == null) plain(if (b.who == "you") "close" else "ots", b.who, lastFace).copy(text = b.line) else plain("close", b.who, r.face ?: lastFace).copy(text = listOfNotNull(r.answer?.let { Variant(emptyMap(), it) }))
        }
        "choice" -> f.pre.lastOrNull() ?: plain("close", "you", "thinking")
        "note", "debrief" -> f.outcomes.getOrNull(picked)?.lastOrNull { shotOk(it, flags) } ?: plain("close", "you", "thinking")
        "game" -> plain("medium", "you", "thinking")
        "walk" -> plain("medium", "you", "neutral").copy(bg = m.mission(e, sceneIdx)?.place ?: f.bg)
        "credits" -> e.filmEnding.last()
        else -> list.getOrNull(i) ?: f.open.first()
    }
    // the moment we're in, as one value: everything that must restart does so on this key
    val at = listOf(sceneIdx, seg, i, talkI, replied, mine).hashCode()
    val stageKey = when (seg) { "choice" -> listOf(sceneIdx, "pre", i, talkI, replied, mine).hashCode(); "note", "debrief" -> listOf(sceneIdx, "out", i, talkI, replied, mine).hashCode(); else -> at }

    // ---- words
    val words: String = shot.part?.let { e.ending.getOrNull(it)?.text?.pick(flags) } ?: if (shot.text.isEmpty() || seg == "note" || seg == "debrief" || seg == "game" || seg == "walk") "" else shot.text.pick(flags)
    /** what the actors follow: the same words in English when they were translated */
    val acted = if (shot.part != null || words.isEmpty()) words else shot.text.getOrNull(shot.text.pickIndex(flags))?.acted ?: words
    val pid = 800_000 + (at and 0xFFFF)
    /** whose words they are; a thought is only heard when it has been recorded */
    val voiceOf: String? = if (seg == "talk") (if (mine >= 0) "you" else beat?.who) else shot.who?.takeIf { !shot.thought || speaker.has(it, words) }
    val recorded = words.isNotEmpty() && seg in setOf("open", "talk", "pre", "out", "end") && speaker.has(voiceOf, words)

    // ---- the picture: living people in the painted places (live/FilmView.kt)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val film = remember { FilmView(ctx) }
    /** the shot that is really on the screen: a cut waits until everybody in it is ready */
    var shown by remember { mutableStateOf<Int?>(null) }
    var broken by remember { mutableStateOf(false) }
    val live = shown == stageKey || broken
    val screen = shot.shot != "wide" && (list.getOrNull(i - 1)?.insert?.kind == "phone" || list.getOrNull(i + 1)?.insert?.kind == "phone") && (seg == "open" || seg == "pre" || seg == "out")
    LaunchedEffect(Unit) {
        film.onCut = { shown = it }
        withContext(Dispatchers.IO) { film.book }
        while (true) withFrameNanos { film.voice = if (speaker.speaking && speaker.partKey == "words") speaker.position() ?: -1f else -1f; if (film.problem != null) broken = true }
    }
    /** the shot before, and how often the same face came in a row */
    val before = remember { arrayOfNulls<Shot>(1) }; val again = remember { intArrayOf(0) }
    val mission = if (seg == "walk") m.mission(e, sceneIdx) else null
    val walk = remember(mission) { mission?.let { Missions.walk(it) } }
    LaunchedEffect(stageKey) {
        if (mission != null && walk != null) { before[0] = null; film.keep(Missions.people(mission).toSet()); film.want(Missions.people(mission)); film.show(stageKey, Missions.setup(mission, walk, stageKey), "fade", false); return@LaunchedEffect }
        again[0] = if (before[0]?.let { it.shot == shot.shot && it.bg == shot.bg && it.chars.firstOrNull()?.who == shot.chars.firstOrNull()?.who } == true) again[0] + 1 else 0; before[0] = shot
        val say = shot.who?.takeIf { !shot.thought && words.isNotEmpty() }?.let { w -> film.book?.get(speaker.keyOf(w, words)) ?: Speech.ofText(words, .3f + Lang.long(words) / 15f) }
        film.show(stageKey, Director.setup(shot, f, "${e.id}/${s.id}/" + (if (seg in setOf("out", "note", "debrief")) "out$picked$i" else if (seg == "choice") "pre$i" else "$seg$i"), acted, say, maxOf(shot.secs ?: 0f, if (words.isEmpty()) 1.8f else 1.3f + Lang.long(words) / 14.5f), stageKey, screen, again[0]), shot.tr, (narrate || actors) && recorded)
        // who comes next: read while this shot plays
        val soon = Director.needs(list.drop(i) + (when (seg) { "prev" -> f.open; "open", "talk", "game" -> f.pre.ifEmpty { f.open }.take(4); "pre", "choice" -> f.outcomes.flatMap { it.take(3) }; else -> emptyList() }) + (m.nextScene(e, sceneIdx)?.takeIf { seg !in setOf("prev", "open") }?.let { e.scenes[it].film?.open?.take(5) } ?: emptyList()) + (if (seg == "open") s.talk.map { plain("ots", it.who, "neutral") } else emptyList()), 6)
        film.keep(soon.toSet()); film.want(soon)
    }
    film.paused = paused
    film.low = if (seg == "walk") .82f else if (seg == "choice" || seg == "talk" && replied < 0 && mine < 0) .16f else if (words.isEmpty()) .5f else .34f
    film.dark = when (seg) { "game", "debrief", "credits", "prev" -> .80f; else -> 0f }

    fun parts(): List<Speaker.Part> = if (!narrate) { if (actors && recorded) listOf(Speaker.Part("words", words, voiceOf)) else emptyList() } else buildList {
        when (seg) {
            "talk" -> {
                if (words.isNotEmpty()) add(Speaker.Part("words", words, voiceOf))
                if (replied < 0) beat?.replies?.forEachIndexed { j, r -> add(Speaker.Part("", "Reply ${j + 1}.")); add(Speaker.Part("r$j", r.text)) }
            }
            "game" -> s.game?.base?.let { add(Speaker.Part("", it.title + ".")); add(Speaker.Part("", it.intro)) }
            "choice" -> { add(Speaker.Part("prompt", s.prompt)); m.orderOf(e, sceneIdx).filter { m.open(s.options[it]) }.forEachIndexed { n, o -> add(Speaker.Part("", "Option ${n + 1}.")); add(Speaker.Part("opt$o", s.options[o].text)) } }
            "note" -> { option?.note?.let { add(Speaker.Part("note", it)) }; option?.let { trustLine(it.trust) }?.let { add(Speaker.Part("trust", it)) } }
            "debrief" -> { val d = s.debrief; add(Speaker.Part("d-title", d.title)); add(Speaker.Part("d-body", d.body)); add(Speaker.Part("", "The research.")); add(Speaker.Part("d-research", d.research)); add(Speaker.Part("", "How it should have gone.")); add(Speaker.Part("d-better", d.better)) }
            "credits" -> Unit
            "prev" -> m.previous(e)?.let { pe -> add(Speaker.Part("", "Previously.")); pe.ending.forEachIndexed { n, part -> add(Speaker.Part("prev$n", part.text.pick(flags))) } }
            else -> { shot.card?.let { add(Speaker.Part("", it.replace("\n", ", ") + ".")) }; shot.insert?.let { x -> x.title?.let { add(Speaker.Part("", "$it.")) }; x.lines.forEach { l -> add(Speaker.Part("", l.removePrefix("> ").replace("|", " ").replace("\n", " "))) }; x.sub?.let { add(Speaker.Part("", it)) } }; if (words.isNotEmpty()) add(Speaker.Part("words", words, voiceOf)) }
        }
    }
    var heard by remember(at) { mutableStateOf(false) }
    LaunchedEffect(at, narrate, actors, live) { if (!live) { speaker.stop(); return@LaunchedEffect }; parts().let { if (it.isNotEmpty()) speaker.play(listOf(pid), 0, { e.title }, { _ -> it }, locked = false) else speaker.stop() } }
    /** this moment lasts as long as its voice */
    val spoken = narrate && speaker.available && (words.isNotEmpty() || shot.insert != null) || (narrate || actors) && recorded
    val lasts = if ((narrate || actors) && recorded) speaker.secondsOf(voiceOf, words) else null

    // ---- moving on
    fun goScene() {
        val nx = m.nextScene(e, sceneIdx)
        i = 0; talkI = 0; replied = -1; mine = -1; played = null; timedOut = false
        if (nx == null) { m.finish(e); seg = "end" } else { sceneIdx = nx; m.advance(e, nx); picked = -1; seg = if (m.mission(e, nx) != null) "walk" else "open" }
    }
    fun next() {
        speaker.stop()
        when (seg) {
            "prev" -> { i = 0; seg = if (m.mission(e, sceneIdx) != null) "walk" else "open" }
            "walk" -> { i = 0; seg = "open" }
            "open" -> if (i < list.lastIndex) i++ else { i = 0; talkI = 0; replied = -1; seg = if (s.talk.isNotEmpty()) "talk" else if (s.game != null) "game" else "pre" }
            "talk" -> if (mine >= 0) mine = -1 else if (replied >= 0) { if (talkI < s.talk.lastIndex) { talkI++; replied = -1 } else { seg = if (s.game != null) "game" else "pre"; i = 0 } }
            "game" -> { seg = "pre"; i = 0 }
            "pre" -> if (i < list.lastIndex) i++ else seg = "choice"
            "out" -> if (i < list.lastIndex) i++ else seg = "note"
            "note" -> if (s.echo || e.debriefAtEnd) goScene() else seg = "debrief"
            "debrief" -> goScene()
            "end" -> if (i < list.lastIndex) i++ else seg = "credits"
        }
    }
    fun choose(n: Int, late: Boolean = false) {
        if (seg != "choice") return
        timedOut = late; picked = n; i = 0
        m.choose(e, sceneIdx, n)
        buzz(if (s.options[n].tag == "fell") HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
        speaker.stop(); seg = "out"
    }
    fun answer(j: Int) {
        m.reply(e, sceneIdx, talkI, j); speaker.stop(); replied = j
        mine = if ((narrate || actors) && speaker.has("you", quoted(beat!!.replies[j].text))) j else -1
    }
    val passive = seg in setOf("open", "pre", "out", "end") || seg == "talk" && replied >= 0
    LaunchedEffect(at, live, paused, narrate, actors, speaker.speaking) {
        if (!passive || paused || !live || Auto.on && !Auto.slow || jump != null) return@LaunchedEffect
        if (spoken) {
            if (speaker.speaking && speaker.cardId == pid) { heard = true; return@LaunchedEffect }
            // a voice that never comes doesn't stop the film
            delay(if (heard) 450 else 12_000L + words.length * 70)
        } else delay((maxOf(shot.secs ?: 0f, if (words.isEmpty()) 1.8f else 1.3f + Lang.long(words) / 14.5f) * 1000).toLong())
        next()
    }

    // ---- sound: the place, the score and the hits
    // each cut brings the sound of the place we're in; the room goes quiet when it's your turn
    val place = when {
        shot.shot == "title" -> null
        f.weather == "rain" && shot.bg == f.bg -> "rain"
        else -> Ambience.forPlace(shot.bg, shot.grade == "night")
    }
    val hush = seg == "pre" || seg == "choice"
    LaunchedEffect(place, hush, seg == "debrief" || seg == "game", seg == "credits", m.ambient) {
        if (!m.ambient || seg == "credits") m.ambience.stop() else if (place == null) m.ambience.fadeOut() else m.ambience.play(place, if (hush) .12f else if (seg == "debrief" || seg == "game") .2f else .42f)
    }
    LaunchedEffect(at, live, m.ambient) {
        if (!live) return@LaunchedEffect
        shot.sfx?.let { if (seg != "note" && seg != "choice" && seg != "debrief") m.sound(it, if (it == "hit") .95f else .7f) }
        if (!m.ambient) m.score.stop() else when (seg) {
            "debrief", "credits" -> m.score.play("score_think", .20f)
            else -> shot.score?.let { if (it.isEmpty()) m.score.fadeOut() else m.score.play(it, if (it == "heartbeat") .55f else .30f) }
        }
    }
    // the place and the music step back while somebody speaks, and don't jump up between two lines
    LaunchedEffect(speaker.speaking) {
        if (!speaker.speaking) delay(900)
        m.ambience.under(if (speaker.speaking) .66f else 1f); m.score.under(if (speaker.speaking) .55f else 1f)
    }
    // what happens on screen is heard when its word appears: a door, a cup, a message coming in
    LaunchedEffect(place) { m.foley.hush() }
    LaunchedEffect(at, live) {
        if (!live || seg !in setOf("open", "pre", "out", "end")) return@LaunchedEffect
        val letter = if (lasts != null) lasts / words.length else if (narrate && speaker.available) .045f else .026f
        val said = shot.text.takeIf { it.isNotEmpty() }?.let { it.getOrNull(it.pickIndex(flags)) }?.fx.orEmpty().map { it.copy(at = it.at * letter) }
        (shot.fx + said).forEach { c -> launch { delay((c.at * 1000).toLong()); if (!paused) m.noise(c.name) } }
    }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        m.foley.prepare(noises(e))
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { m.ambience.pause(); m.score.pause(); m.foley.hush(); film.onPause(); paused = true }
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { m.ambience.resume(); m.score.resume(); film.onResume() }
        }
        lifecycle.lifecycle.addObserver(obs)
        val undo = wholeScreen(view)
        onDispose {
            lifecycle.lifecycle.removeObserver(obs); m.ambience.stop(); m.score.stop(); m.foley.prepare(emptySet()); film.close(); undo()
        }
    }

    // ---- timed choices
    val timer = if (seg == "choice" && !s.echo) m.timerFor(s) else null
    var timeLeft by remember(sceneIdx) { mutableFloatStateOf(1f) }
    val reading = narrate && speaker.speaking && speaker.available
    LaunchedEffect(at, reading, timer != null) {
        if (timer == null || reading || Auto.on) return@LaunchedEffect
        val total = timer.seconds * 1000L; var el = 0L; timeLeft = 1f
        while (el < total) { delay(100); el += 100; timeLeft = 1f - el.toFloat() / total; if (el % 1000L == 0L && total - el <= 4000) m.sound("tick", .8f) }
        m.sound("timeout"); choose(timer.default, true)
    }

    // ---- the test player
    LaunchedEffect(at, played) {
        if (!Auto.on) return@LaunchedEffect
        delay(if (Auto.slow && !passive) (lasts ?: 0f).toLong() * 1000 + 1200 else Auto.stepMs)
        when {
            seg == "credits" -> Auto.onEnd(e.id)
            Auto.slow && passive -> Unit
            seg == "talk" && replied < 0 -> answer(beat!!.replies.indices.random())
            seg == "game" && played == null -> { val w = listOf(true, false).random(); m.saveGame(e, s.id, w); played = w }
            seg == "choice" -> choose(s.options.indices.filter { m.open(s.options[it]) }.random())
            seg == "walk" -> Unit
            else -> next()
        }
    }

    var ui by remember { mutableIntStateOf(0) }
    var showUi by remember { mutableStateOf(true) }
    LaunchedEffect(ui, paused) { showUi = true; delay(3500); if (!paused) showUi = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ film }, Modifier.fillMaxSize())
        if (broken) remember(shot.bg) { Painted.large(shot.bg) }?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize().graphicsLayer { alpha = .5f }, contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { ui++; if (passive) { if (paused) paused = false else next() } })

        if (live && shot.shot == "title" && seg == "open") FilmTitle(e)
        shot.insert?.let { if (live && (seg == "open" || seg == "out")) key(stageKey) { InsertCard(it) } }
        shot.card?.takeIf { passive && live }?.let { key(stageKey) { PlaceCard(it) } }

        // ---- the words, low in the frame
        if (live && words.isNotEmpty() && seg != "choice") {
            val replies = seg == "talk" && replied < 0
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 26.dp).padding(bottom = if (replies) 24.dp else 74.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                key(at) { Subtitle(shot, words, narrate && speaker.speaking, lasts) }
                if (replies) Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    beat!!.replies.forEachIndexed { j, r ->
                        FilmOption(r.text, 500 + j * 130, small = true, lit = narrate && speaker.partKey == "r$j") {
                            if (replied < 0) { m.sound("tap", .5f); buzz(HapticFeedbackConstants.KEYBOARD_TAP); answer(j) }
                        }
                    }
                }
            }
        }
        shot.because?.takeIf { live && seg == "open" }?.let { key(stageKey) { Earlier(m, it) } }
        if (seg == "talk" && replied >= 0 && mine < 0) beat?.replies?.getOrNull(replied)?.let { r -> CornerNote(r.text, trustLine(r.trust), r.trust.values.sum() >= 0) }

        if (mission != null && walk != null) key(stageKey) { WalkMoment(m, speaker, mission, walk, live, narrate || actors) { all -> speaker.stop(); m.saveWalk(e, s.id, all); if (seg == "walk") next() } }
        when (seg) {
            "choice" -> Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                m.mission(e, sceneIdx)?.let { q -> m.walked(e, s.id).takeIf { it >= 0 }?.let { r -> Text("◆ " + (if (r == 1) q.win else q.lose), color = if (r == 1) Pal.teal else Pal.text2, fontSize = 13.sp, lineHeight = 18.sp, style = shade) } }
                m.gameResult(e.id, s.id).takeIf { it >= 0 }?.let { r -> s.game?.base?.let { g -> Text("◆ " + if (r == 1) g.win else g.lose, color = if (r == 1) Pal.teal else Pal.text2, fontSize = 13.sp, lineHeight = 18.sp, style = shade) } }
                Text(s.prompt, color = Color.White, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, style = shade, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp))
                if (timer != null) Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x44FFFFFF)), contentAlignment = Alignment.Center) {
                    Box(Modifier.fillMaxWidth(timeLeft.coerceIn(.001f, 1f)).height(5.dp).background(if (timeLeft < .3f) Color(0xFFE88A7A) else Color.White))
                }
                m.orderOf(e, sceneIdx).forEachIndexed { n, o ->
                    val op = s.options[o]
                    if (!m.open(op)) LockedOption(op) else FilmOption(op.text, 250 + n * 160, lit = narrate && speaker.partKey == "opt$o", gold = op.needs.isNotEmpty()) { m.sound("tap"); choose(o) }
                }
            }
            "game" -> s.game?.let { g ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 20.dp).padding(top = 72.dp, bottom = 16.dp)) {
                    val sc = rememberScrollState()
                    LaunchedEffect(played) { if (played != null) { delay(500); sc.animateScrollTo(sc.maxValue) } }
                    Column(Modifier.weight(1f).verticalScroll(sc)) { PlayMoment(m, g, true) { w -> speaker.stop(); m.saveGame(e, s.id, w); played = w } }
                    if (played != null) PrimaryButton("Continue", Modifier.fillMaxWidth().padding(top = 10.dp)) { next() }
                    else Text("Skip this ›", color = Pal.quiet, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clickable { next() }.padding(12.dp))
                }
            }
            "prev" -> m.previous(e)?.let { pe ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 26.dp).padding(top = 72.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
                        Text("PREVIOUSLY", color = Pal.amber, fontSize = 12.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
                        Text(pe.title, style = Heading, fontSize = 28.sp, color = Color.White)
                        pe.ending.forEach { Text(it.text.pick(flags), color = Pal.text2, fontSize = 17.sp, lineHeight = 25.sp, fontStyle = FontStyle.Italic) }
                    }
                    PrimaryButton("Start the episode", Modifier.fillMaxWidth()) { next() }
                }
            }
            "note" -> option?.let { o ->
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (timedOut) m.timerFor(s)?.note?.let { Text(it, color = Color(0xFFE88A7A), fontSize = 15.sp, style = shade) }
                    StatChanges(m, o)
                    o.note?.let { RememberNote(m, it, pid, speaker) { buzz(HapticFeedbackConstants.CONTEXT_CLICK) } }
                    TrustNote(m, o.trust, "${e.id}/${s.id}") { buzz(HapticFeedbackConstants.CONTEXT_CLICK) }
                    PrimaryButton(if (s.echo) "Continue" else "What was going on?", Modifier.fillMaxWidth()) { m.sound("whoosh", .4f); next() }
                }
            }
            "debrief" -> option?.let { o ->
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 22.dp).padding(top = 72.dp, bottom = 20.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { Debriefing(s, o, speaker, pid) }
                    PrimaryButton(if (m.nextScene(e, sceneIdx) == null) "See how it ends" else "Next scene", Modifier.fillMaxWidth().padding(top = 12.dp)) { next() }
                }
            }
            "credits" -> Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 22.dp).padding(top = 72.dp, bottom = 20.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { Ending(m, e, speaker, pid) }
                PrimaryButton("Done", Modifier.fillMaxWidth().padding(top = 12.dp)) { back() }
            }
        }

        // ---- the controls: they fade away, a tap brings them back
        val dim by animateFloatAsState(if (showUi || !passive) 1f else 0f, tween(400), label = "ui")
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }.windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("←") { back() }
            Row(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                e.scenes.indices.forEach { n -> Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (n < sceneIdx || seg in setOf("end", "credits")) Pal.amber else if (n == sceneIdx) Color.White else Color(0x55FFFFFF))) }
            }
            if (passive) { Pill(if (paused) "▶" else "❚❚") { paused = !paused; if (paused) speaker.stop() }; Box(Modifier.width(8.dp)) }
            Pill(if (narrate) "Voice on" else if (actors) "Characters" else "Voice off") {
                // everything, only the characters, nothing
                if (narrate) { narrate = false; actors = true } else if (actors) actors = false else { narrate = true; actors = true }
                m.setAutoRead(narrate); m.switchActors(actors)
            }
        }
        if (paused) Text("Paused. Tap to go on", color = Color.White, fontSize = 15.sp, style = shade, modifier = Modifier.align(Alignment.Center))
    }
}

/** The whole screen, behind the camera hole too, and it stays on. Gives back how to undo it. */
internal fun wholeScreen(view: android.view.View): () -> Unit {
    val win = (view.context as? Activity)?.window
    val bars = win?.let { WindowCompat.getInsetsController(it, view) }
    bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    val cut = if (android.os.Build.VERSION.SDK_INT >= 28) win?.attributes?.layoutInDisplayCutoutMode else null
    if (android.os.Build.VERSION.SDK_INT >= 28) win?.let { it.attributes = it.attributes.apply { layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES } }
    bars?.hide(WindowInsetsCompat.Type.systemBars())
    view.keepScreenOn = true
    return {
        if (android.os.Build.VERSION.SDK_INT >= 28 && cut != null) win?.let { it.attributes = it.attributes.apply { layoutInDisplayCutoutMode = cut } }
        bars?.show(WindowInsetsCompat.Type.systemBars()); view.keepScreenOn = false
    }
}

internal val shade = TextStyle(shadow = Shadow(Color(0xE6000000), Offset(0f, 2f), 14f))

@Composable
internal fun Pill(label: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50)).background(Color(0x80000000)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Film subtitles: the name in its own colour, the words arriving at the speed of speech; thoughts are slanted. */
@Composable
private fun Subtitle(shot: Shot, said: String, voiced: Boolean, lasts: Float?) {
    val words = app.steady.ui.local(said)
    val n = remember { Animatable(0f) }
    LaunchedEffect(Unit) { n.animateTo(words.length.toFloat(), tween(lasts?.let { (it * 880).toInt() } ?: (Lang.long(words) * (if (voiced) 45 else 26)).toInt().coerceAtLeast(200), easing = LinearEasing)) }
    val shown = Lang.written(words, n.value.toInt())
    val speaks = shot.who != null && !shot.thought
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (speaks) Text((if (shot.who == "you") "You" else People.name(shot.who!!)).uppercase(), color = if (shot.who == "you") Pal.amber else Pal.teal, fontSize = 11.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.Bold, style = shade)
        Text(
            buildAnnotatedString { append(words.take(shown)); pushStyle(SpanStyle(color = Color.Transparent, shadow = Shadow(Color.Transparent, Offset.Zero, .1f))); append(words.drop(shown)); pop() },
            style = shade.copy(color = if (shot.thought) Pal.amberSoft else Color.White, fontSize = if (speaks) 20.sp else 18.sp, lineHeight = 27.sp, fontWeight = if (speaks) FontWeight.Medium else FontWeight.Normal,
                fontStyle = if (shot.thought) FontStyle.Italic else FontStyle.Normal, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth(), // a fixed width, so a line never jumps to two while it is written
        )
    }
}

/** An answer lying over the picture. */
@Composable
internal fun FilmOption(text: String, wait: Int, small: Boolean = false, lit: Boolean = false, gold: Boolean = false, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(wait.toLong()); on = true }
    AnimatedVisibility(on, enter = fadeIn(tween(320)) + slideInVertically(tween(320)) { it / 2 }) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xC20B0F14))
                .border(1.dp, if (lit || gold) Pal.amber else Color(0x66FFFFFF), RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = if (small) 12.dp else 14.dp),
        ) { Text(text, color = Color.White, fontSize = if (small) 15.sp else 16.sp, lineHeight = 22.sp) }
    }
}

/** What you just answered, and who will remember it, in the corner of the frame. */
@Composable
private fun CornerNote(mine: String, trust: String?, up: Boolean) {
    var on by remember(mine) { mutableStateOf(false) }
    LaunchedEffect(mine) { delay(250); on = true }
    AnimatedVisibility(on, enter = fadeIn(tween(400))) {
        Column(Modifier.windowInsetsPadding(WindowInsets.displayCutout).padding(start = 18.dp, end = 18.dp, top = 72.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("You: $mine", color = Pal.amberSoft, fontSize = 14.sp, lineHeight = 19.sp, style = shade)
            trust?.let { Text((if (up) "▲ " else "▼ ") + it, color = if (up) Color(0xFF8FD19E) else Color(0xFFE88A7A), fontSize = 13.sp, fontStyle = FontStyle.Italic, style = shade) }
        }
    }
}

/** Why this scene is happening: something you did, maybe long ago. */
@Composable
private fun Earlier(m: MindStore, text: String) {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(900); on = true; m.sound("remember", .6f) }
    Box(Modifier.fillMaxSize().padding(horizontal = 26.dp).padding(bottom = 150.dp), contentAlignment = Alignment.BottomStart) {
        AnimatedVisibility(on, enter = fadeIn(tween(700))) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("↩ EARLIER", color = Pal.amber, fontSize = 11.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.Bold, style = shade)
                Text(text, color = Pal.amberSoft, fontSize = 18.sp, lineHeight = 25.sp, fontStyle = FontStyle.Italic, style = shade)
            }
        }
    }
}

/** "Monday, 8:40": place and time, typed onto the picture. */
@Composable
internal fun PlaceCard(text: String) {
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(350); while (n < text.length) { n++; delay(45) } }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).padding(start = 26.dp, top = 100.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width((40 * n.toFloat() / text.length).dp).height(3.dp).background(Pal.amber))
            val head = text.substringBefore("\n")
            Text(head.take(n), color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, style = shade.merge(Heading))
            if (n > head.length) Text(text.substring(head.length + 1, n.coerceAtLeast(head.length + 1)), color = Color(0xFFE4E8EC), fontSize = 19.sp, lineHeight = 25.sp, style = shade)
        }
    }
}

@Composable
private fun FilmTitle(e: Episode) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(5000, easing = LinearEasing)) }
    fun p(from: Float, len: Float) = ease((a.value - from) / len)
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("SEASON ${e.season}  ·  EPISODE ${e.number}", color = Pal.amber, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = (3 + 2 * a.value).sp, modifier = Modifier.graphicsLayer { alpha = p(.10f, .10f) })
        Text(e.title, style = Heading, fontSize = 34.sp, lineHeight = 40.sp, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp).graphicsLayer { alpha = p(.14f, .06f); val z = 1.12f - .12f * p(.14f, .10f) + .03f * a.value; scaleX = z; scaleY = z })
    }
}

private class FilmBar(val name: String, value: String) {
    private val euro = value.startsWith("€")
    private val digits = value.removePrefix("€").takeWhile { it.isDigit() || it == '.' }
    private val unit = value.removePrefix("€").drop(digits.length).ifEmpty { if (euro) "" else "%" }
    val num = digits.toFloatOrNull() ?: 0f
    fun show(k: Float) = (if (euro) "€" else "") + String.format(java.util.Locale.ENGLISH, if (num % 1f == 0f) "%,.0f" else "%.1f", num * k) + unit
}

/** Things filmed up close: a price, a chart, a phone, a notebook, the whiteboard. */
@Composable
private fun InsertCard(x: Insert) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(450)) }
    var line by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(300); while (line < x.lines.size) { line++; delay(550) } }
    val grow by animateFloatAsState(if (line > 0) 1f else 0f, tween(1100), label = "grow")
    val base = Modifier.fillMaxWidth().padding(horizontal = 26.dp).graphicsLayer { alpha = a.value; val z = .9f + .1f * ease(a.value); scaleX = z; scaleY = z; translationY = (1 - a.value) * 60f }
    Box(Modifier.fillMaxSize().padding(bottom = 90.dp), contentAlignment = Alignment.Center) {
        when (x.kind) {
            "number" -> Column(base, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(x.lines[0], color = Color.White, fontSize = (if (x.lines[0].length <= 6) 72 else if (x.lines[0].length <= 8) 54 else 40).sp, fontWeight = FontWeight.Bold, style = shade, maxLines = 1)
                x.sub?.let { Text(it, color = Pal.amberSoft, fontSize = 20.sp, lineHeight = 27.sp, textAlign = TextAlign.Center, style = shade) }
            }
            "note" -> Column(base.graphicsLayer { rotationZ = -2.2f }.clip(RoundedCornerShape(4.dp)).background(Color(0xFFF6EBCB)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                x.title?.let { Text(it.uppercase(), color = Color(0xFF9A7A3A), fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold) }
                x.lines.forEachIndexed { i, l -> Text(l, color = Color(0xFF2A2416), fontSize = 22.sp, lineHeight = 28.sp, fontFamily = FontFamily.Cursive, modifier = Modifier.graphicsLayer { alpha = if (i < line) 1f else 0f }) }
            }
            "phone" -> Column(base.graphicsLayer { rotationZ = 1.5f }.clip(RoundedCornerShape(28.dp)).background(Color(0xFF11181F)).border(3.dp, Color(0xFF39434D), RoundedCornerShape(28.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                x.title?.let { Text(it, color = Pal.teal, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                x.lines.forEachIndexed { i, l ->
                    // your own messages are on the right
                    val mine = l.startsWith("> ")
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Text(l.removePrefix("> "), color = Color.White, fontSize = if (x.lines.size > 3) 16.sp else 19.sp, lineHeight = if (x.lines.size > 3) 21.sp else 25.sp, modifier = Modifier.graphicsLayer { alpha = if (i < line) 1f else 0f }.clip(RoundedCornerShape(14.dp)).background(if (mine) Color(0xFF2E5A4E) else Color(0xFF29323C)).padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
            }
            "bars" -> Column(base.clip(RoundedCornerShape(16.dp)).background(Color(0xF0111820)).border(1.dp, Pal.line, RoundedCornerShape(16.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                x.title?.let { Text(it, color = Pal.text2, fontSize = 15.sp) }
                val vals = x.lines.map { FilmBar(it.substringBefore("|"), it.substringAfter("|")) }
                val top = if (x.max > 0) x.max else vals.maxOf { it.num } * 1.12f
                vals.forEachIndexed { i, v ->
                    val num = v.num
                    val c = if (i == 0) Pal.amber else Pal.teal
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(v.name, color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f)); Text(v.show(grow), color = c, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).background(Pal.track)) { Box(Modifier.fillMaxWidth((num / top * grow).coerceIn(.001f, 1f)).height(16.dp).background(c)) }
                }
            }
            "board" -> Column(base.clip(RoundedCornerShape(6.dp)).background(Color(0xFFF7F8F6)).border(5.dp, Color(0xFFB9BEC2), RoundedCornerShape(6.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                x.lines.forEachIndexed { i, l ->
                    val (h, sub, body) = l.split("|")
                    Column(Modifier.graphicsLayer { alpha = if (i < line) 1f else 0f }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("$h · $sub", color = if (i == 0) Color(0xFF1C5FA8) else Color(0xFFB03A2E), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(body, color = Color(0xFF20262B), fontSize = 19.sp, lineHeight = 26.sp)
                    }
                }
            }
        }
    }
}
