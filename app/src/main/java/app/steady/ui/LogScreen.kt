package app.steady.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.HELPED
import app.steady.data.LANGS
import app.steady.data.Library
import app.steady.data.LogEntry
import app.steady.data.OUT_NO
import app.steady.data.OUT_PARTLY
import app.steady.data.OUT_YES
import app.steady.data.PLACES
import app.steady.data.Store

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogScreen(lib: Library, store: Store, cardIdArg: Int, placeArg: String?, back: () -> Unit, go: (Screen) -> Unit) {
    var cardId by remember { mutableStateOf(cardIdArg) }
    var what by remember { mutableStateOf("") }
    var place by remember { mutableStateOf(placeArg ?: "Work") }
    var lang by remember { mutableStateOf("") }
    var outcome by remember { mutableStateOf(OUT_YES) }
    var before by remember { mutableStateOf(6) }
    var during by remember { mutableStateOf(4) }
    var expected by remember { mutableStateOf(6) }
    var actual by remember { mutableStateOf(3) }
    val helped = remember { mutableStateListOf<String>() }
    var notes by remember { mutableStateOf("") }
    var challenge by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<LogEntry?>(null) }

    saved?.let { e ->
        Result(lib, store, e, back, go)
        return
    }

    val card = lib[cardId]
    val level = if (cardId > 0) store.levelOf(cardId).coerceAtMost(3) else 1

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("How did it go?", back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // what was practised
            if (card != null) {
                Panel {
                    Eyebrow("Card ${card.id} · Level $level")
                    Text(card.levels[level - 1], color = Pal.text, fontSize = 15.sp)
                }
            } else {
                Eyebrow("What did you do?")
                val startedCards = store.started.mapNotNull { lib[it] }
                if (startedCards.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        startedCards.forEach { c -> Chip("${c.id}. ${c.title.take(28)}", cardId == c.id) { cardId = if (cardId == c.id) 0 else c.id } }
                    }
                }
                OutlinedTextField(
                    value = what, onValueChange = { what = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Or describe it: asked the pharmacist a question") }, colors = fieldColors(),
                )
            }

            Eyebrow("Where")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PLACES.forEach { Chip(it, place == it) { place = it } }
            }
            if (place == "Work") {
                Eyebrow("Language")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LANGS.forEach { l -> Chip(l, lang == l) { lang = if (lang == l) "" else l } }
                }
            }

            Eyebrow("Did you do it?")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(OUT_YES, OUT_PARTLY, OUT_NO).forEach { Chip(it, outcome == it) { outcome = it } }
            }

            Panel {
                Rating("Fear before", before) { before = it }
                Rating("Fear during", during) { during = it }
            }
            Panel {
                Rating("How badly I expected it to go", expected) { expected = it }
                Rating("How badly it actually went", actual) { actual = it }
            }

            Eyebrow("What helped?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HELPED.forEach { h -> Chip(h, h in helped) { if (h in helped) helped.remove(h) else helped.add(h) } }
            }

            OutlinedTextField(
                value = notes, onValueChange = { notes = it }, modifier = Modifier.fillMaxWidth(), minLines = 3,
                placeholder = { Text("What happened, in facts") }, colors = fieldColors(),
            )

            if (!store.challengeDone()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(challenge, { challenge = it }, colors = CheckboxDefaults.colors(checkedColor = Pal.amber, uncheckedColor = Pal.quiet, checkmarkColor = Pal.onAmber))
                    Text("This was the weekly challenge: ${store.challengeThisWeek()}", color = Pal.text2, fontSize = 13.sp)
                }
            }
        }
        PrimaryButton("Save result", Modifier.fillMaxWidth().padding(20.dp)) {
            val e = LogEntry(
                id = System.currentTimeMillis(), date = store.today().toString(), cardId = cardId,
                level = level, what = what.trim(), place = place, lang = if (place == "Work") lang else "",
                outcome = outcome, dreadBefore = before, dreadDuring = during, expected = expected, actual = actual,
                helped = helped.toList(), notes = notes.trim(), challenge = challenge,
            )
            store.addLog(e)
            saved = e
        }
    }
}

/** What the result tells you: fixed rules, no AI. */
fun feedback(e: LogEntry, nextLevel: Int): List<String> {
    val out = mutableListOf<String>()
    when {
        e.gap >= 2 -> out += "You expected it to go ${e.gap} points worse than it did. That gap is the fear's forecast error, measured on you."
        e.gap <= -2 -> out += "It went harder than you expected. That's useful information: repeat this level before moving up."
        else -> out += "Your forecast was close. You're reading situations more accurately."
    }
    if (e.dreadDuring <= e.dreadBefore - 2) out += "Fear dropped from ${e.dreadBefore} before to ${e.dreadDuring} during. The dread was worse than the moment."
    if (e.dreadDuring >= e.dreadBefore + 2) out += "Fear rose during the moment. Next time, try the slow exhale or \"I am excited\" just before."
    out += when (e.outcome) {
        OUT_YES -> if (nextLevel in 2..3) "Level up: next time, try level $nextLevel." else if (nextLevel > 3) "All three levels done on this card." else "Done. Keep going."
        OUT_PARTLY -> "Partly counts: it keeps your streak. Repeat the same level within three days."
        else -> "Not done this time. That's data too: try Level 1 within two days, smaller is fine."
    }
    if (e.challenge) out += "Weekly challenge complete."
    return out
}

@Composable
private fun Result(lib: Library, store: Store, e: LogEntry, back: () -> Unit, go: (Screen) -> Unit) {
    val next = if (e.cardId > 0) store.levelOf(e.cardId) else 0
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Eyebrow("Saved · streak ${store.streak().days} days", Pal.teal)
        Text("What this tells you", style = Heading, fontSize = 26.sp)
        Panel(color = Pal.tealPanel, border = Pal.tealLine) {
            feedback(e, next).forEach { Text(it, color = Pal.text, fontSize = 15.sp, lineHeight = 22.sp) }
        }
        lib[e.cardId]?.let { c -> Text("From card ${c.id}: ${c.title}", color = Pal.quiet, fontSize = 13.sp) }
        PrimaryButton("Done", Modifier.fillMaxWidth()) { back() }
        SecondaryButton("See my progress", Modifier.fillMaxWidth()) { go(Screen.Progress) }
        Text("Expected ${e.expected}/10 · went ${e.actual}/10 · fear ${e.dreadBefore} → ${e.dreadDuring}", color = Pal.quiet, fontSize = 13.sp, fontWeight = FontWeight.Normal)
    }
}
