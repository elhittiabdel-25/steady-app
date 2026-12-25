package app.steady.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.CATEGORIES
import app.steady.data.Lesson
import app.steady.data.Library
import app.steady.data.Store
import app.steady.data.catName
import app.steady.speech.Speaker

@Composable
fun LessonScreen(lib: Library, store: Store, speaker: Speaker, id: Int, item: String, go: (Screen) -> Unit, back: () -> Unit) {
    // every card, in library order (by theme), so you can swipe from one to the next
    val list = remember(lib) { CATEGORIES.keys.flatMap { c -> lib.lessons.filter { it.cat == c } } }
    val startPage = list.indexOfFirst { it.id == id }
    if (startPage < 0) { back(); return }
    val pager = rememberPagerState(initialPage = startPage) { list.size }
    val l = list[pager.currentPage]
    @Suppress("UNUSED_VARIABLE") val v = store.version
    val level = store.levelOf(l.id)
    val isStarted = l.id in store.started

    fun listenFrom(page: Int) = speaker.play(
        list.map { it.id }, page,
        title = { cid -> lib[cid]?.title ?: "Steady" },
        parts = { cid -> lib[cid]?.let { readParts(it, store.levelOf(cid)) } ?: emptyList() },
    )

    // reading moved on to the next card (also while the phone was locked): follow it
    LaunchedEffect(speaker.cardId) {
        val idx = list.indexOfFirst { it.id == speaker.cardId }
        if (speaker.speaking && idx >= 0 && idx != pager.currentPage) pager.animateScrollToPage(idx)
    }
    // you swiped to another card while listening: read from that card on
    LaunchedEffect(pager.settledPage) {
        store.markSeen(list[pager.settledPage].id)
        val reading = speaker.cardId
        if (speaker.speaking && reading != 0 && reading != list[pager.settledPage].id) listenFrom(pager.settledPage)
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(catName(l.cat), back) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (speaker.speaking) Pal.amberDim else Pal.panel)
                    .clickable { if (speaker.speaking) speaker.stop() else listenFrom(pager.currentPage) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(if (speaker.speaking) "Stop" else "Listen", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            if (speaker.speaking) "Card ${pager.currentPage + 1} of ${list.size} · reading on to the next card"
            else "Card ${pager.currentPage + 1} of ${list.size} · swipe for the next one",
            color = Pal.quiet, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 0, key = { list[it].id }) { page ->
            LessonBody(list[page], store, speaker)
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!isStarted) {
                SecondaryButton("Later", Modifier.weight(1f)) { back() }
                PrimaryButton("Add to my practice", Modifier.weight(2f)) { store.start(l.id) }
            } else {
                SecondaryButton(if (level > 3) "Done" else "Pause", Modifier.weight(1f)) { store.pause(l.id) }
                PrimaryButton("Log the result", Modifier.weight(2f)) { go(Screen.Log(l.id, null)) }
            }
        }
    }
}

/** What Listen reads for a card. Keys match the texts on screen so the word being read can be highlighted. */
fun readParts(l: Lesson, level: Int): List<Speaker.Part> = buildList {
    add(Speaker.Part("title", l.title))
    add(Speaker.Part("idea", l.idea))
    l.more.forEachIndexed { i, (h, t) ->
        add(Speaker.Part("", "$h."))
        t.split("\n").forEachIndexed { j, para -> add(Speaker.Part("m$i-$j", para)) }
    }
    l.keep?.let { add(Speaker.Part("", "Remember.")); add(Speaker.Part("keep", it)) }
    l.story?.let { add(Speaker.Part("", "In real life.")); add(Speaker.Part("story", it)) }
    l.case?.let { add(Speaker.Part("", "In therapy.")); add(Speaker.Part("case", it)) }
    l.voice?.let { add(Speaker.Part("", "From someone online, not verified.")); add(Speaker.Part("voice", it)) }
    if (level <= 3) { add(Speaker.Part("", "Your action, level $level.")); add(Speaker.Part("action", l.levels[level - 1])) }
}

/** A text that lights up while it's being read, with the current word highlighted, and scrolls into view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Spoken(text: String, key: String, cardId: Int, speaker: Speaker, style: TextStyle, modifier: Modifier = Modifier) {
    val active = speaker.speaking && speaker.cardId == cardId && speaker.partKey == key
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(active) { if (active) runCatching { requester.bringIntoView() } }
    val shown = if (!active) AnnotatedString(text) else buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(background = Pal.amber.copy(alpha = 0.10f)), 0, text.length)
        val s = speaker.wordStart
        val e = speaker.wordEnd
        if (s in 0 until e && e <= text.length) addStyle(SpanStyle(background = Pal.amber.copy(alpha = 0.45f), color = Color.White), s, e)
    }
    Text(shown, style = style, modifier = modifier.bringIntoViewRequester(requester))
}

@Composable
private fun LessonBody(l: Lesson, store: Store, speaker: Speaker) {
    @Suppress("UNUSED_VARIABLE") val v = store.version
    val level = store.levelOf(l.id)
    val isStarted = l.id in store.started
    val uri = LocalUriHandler.current
    val panelText = TextStyle(color = Pal.text, fontSize = 14.sp, lineHeight = 21.sp)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CardScene(l, Modifier.fillMaxWidth().height(if (hasScene(l.id)) 250.dp else 130.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow("Card ${l.id}", Pal.amberSoft)
            Eyebrow("Evidence: ${l.ev}", evColor(l.ev))
            if (isStarted) Eyebrow("In your practice", Pal.teal)
        }
        Spoken(l.title, "title", l.id, speaker, Heading.copy(fontSize = 25.sp, lineHeight = 30.sp))
        Spoken(l.idea, "idea", l.id, speaker, Body)
        l.more.forEachIndexed { i, (h, t) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow(h, Pal.amberSoft)
                t.split("\n").forEachIndexed { j, para -> Spoken(para, "m$i-$j", l.id, speaker, Body) }
            }
        }
        l.keep?.let {
            Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
                Eyebrow("Remember", Pal.amberSoft)
                Spoken(it, "keep", l.id, speaker, TextStyle(color = Pal.text, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium))
            }
        }
        l.story?.let {
            Panel(color = Pal.tealPanel, border = Pal.tealLine) {
                Eyebrow("In real life", Pal.teal)
                Spoken(it, "story", l.id, speaker, panelText)
                l.storyUrl?.let { u -> LinkText("Read the source") { runCatching { uri.openUri(u) } } }
            }
        }
        l.case?.let {
            Panel(color = Pal.tealPanel, border = Pal.tealLine) {
                Eyebrow("In therapy · a real patient, described by researchers", Pal.teal)
                Spoken(it, "case", l.id, speaker, panelText)
                l.caseUrl?.let { u -> LinkText("Read the paper") { runCatching { uri.openUri(u) } } }
            }
        }
        l.voice?.let {
            Panel(border = Pal.line) {
                Eyebrow("From someone online · shared anonymously, not verified", Pal.quiet)
                Spoken(it, "voice", l.id, speaker, panelText.copy(color = Pal.text2))
                l.voiceUrl?.let { u -> LinkText("Read the post") { runCatching { uri.openUri(u) } } }
            }
        }
        Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
            Eyebrow(if (level > 3) "All three levels done" else "Your action · Level $level", Pal.amberSoft)
            l.levels.forEachIndexed { i, a ->
                val n = i + 1
                val c = when {
                    n == level -> Pal.text
                    n < level -> Pal.teal
                    else -> Pal.quiet
                }
                Row {
                    Text(if (n < level) "✓ " else "$n  ", color = c, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    val st = TextStyle(color = c, fontSize = if (n == level) 16.sp else 14.sp, lineHeight = 22.sp, fontWeight = if (n == level) FontWeight.Medium else FontWeight.Normal)
                    if (n == level) Spoken(a, "action", l.id, speaker, st) else Text(a, style = st)
                }
            }
        }
        Text("Source: ${l.src}", color = Pal.quiet, fontSize = 13.sp, lineHeight = 19.sp)
        l.url?.let { u -> LinkText("Read the study") { runCatching { uri.openUri(u) } } }
        Box(Modifier.height(8.dp))
    }
}

@Composable
fun StoryScreen(lib: Library, store: Store, logId: Long, back: () -> Unit, go: (Screen) -> Unit) {
    val e = store.log(logId) ?: run { back(); return }
    val card = lib[e.cardId]
    Column(Modifier.fillMaxSize()) {
        TopBar("Your story", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Eyebrow(e.day.toString() + " · " + e.place, Pal.teal)
            Text("You expected ${e.expected}/10. It was ${e.actual}/10.", style = Heading, fontSize = 26.sp, lineHeight = 31.sp)
            Text(
                "Your fear overestimated this by ${e.gap} points. This is your own data, not a study: the same forecast error the research describes, measured on you.",
                style = Body,
            )
            if (e.what.isNotBlank()) Panel { Eyebrow("What you did"); Text(e.what, color = Pal.text, fontSize = 15.sp) }
            if (e.notes.isNotBlank()) Panel { Eyebrow("What happened"); Text(e.notes, color = Pal.text, fontSize = 15.sp) }
            Panel { Text("Fear before ${e.dreadBefore}/10 → during ${e.dreadDuring}/10", color = Pal.text, fontSize = 15.sp) }
            card?.let { c -> Panel(onClick = { go(Screen.Lesson(c.id, "story")) }) { Eyebrow("From card ${c.id}"); Text(c.title, color = Pal.text, fontSize = 15.sp) } }
        }
    }
}

@Composable
fun LinkText(label: String, onClick: () -> Unit) {
    Text(
        label, color = Pal.amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 8.dp),
    )
}
