package app.steady.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.CATEGORIES
import app.steady.data.FEARS
import app.steady.data.HELPED
import app.steady.data.LEVEL_NAMES
import app.steady.data.Library
import app.steady.data.OUT_YES
import app.steady.data.PLACES
import app.steady.data.Store
import java.time.DayOfWeek
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Progress

@Composable
fun ProgressScreen(lib: Library, store: Store, onReminders: (Boolean) -> Unit, go: (Screen) -> Unit, onBackup: () -> Unit = {}, onRestore: () -> Unit = {}) {
    @Suppress("UNUSED_VARIABLE") val v = store.version
    val logs = store.logs
    val attempted = logs.filter { it.attempted }
    var rating by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Progress", style = Heading, fontSize = 26.sp)

        if (logs.isEmpty()) {
            Panel(color = Pal.tealPanel, border = Pal.tealLine) {
                Text("Your charts fill in as you log actions. Log your first one, even a small one: asking a cashier a question counts.", color = Pal.text, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }

        // weekly fear before
        val weeks = store.weeklyDread()
        val first = weeks.firstNotNullOfOrNull { it.second }
        val last = weeks.lastOrNull { it.second != null }?.second
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Fear before, weekly average", color = Pal.quiet, fontSize = 13.sp)
                if (first != null && last != null) Text("%.1f → %.1f".format(first, last), color = Pal.teal, fontSize = 13.sp)
            }
            TrendLine(weeks.map { it.second }, Modifier.fillMaxWidth().height(90.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                weeks.forEach { Text(it.first, color = Pal.quiet, fontSize = 10.sp) }
            }
            if (store.baselineDread >= 0) Text("Your starting point: ${store.baselineDread}/10", color = Pal.quiet, fontSize = 12.sp)
        }

        // three numbers
        val gaps = logs.map { it.gap }
        val avgGap = if (gaps.isEmpty()) null else gaps.average()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${attempted.size}", "actions done", Modifier.weight(1f))
            Stat(avgGap?.let { "%+.1f".format(-it) } ?: "–", "reality vs my guess", Modifier.weight(1f))
            Stat("${store.streak().days}", "day streak", Modifier.weight(1f))
        }

        // four fears
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("My four fears (0 to 10)", color = Pal.quiet, fontSize = 13.sp)
                Text(if (store.fearsRatedThisWeek()) "Rate again" else "Rate this week", color = Pal.amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { rating = !rating }.padding(6.dp))
            }
            val f = store.fears()
            if (rating) {
                val vals = remember { mutableStateListOf(*(f?.first ?: listOf(5, 5, 5, 5)).toTypedArray()) }
                FEARS.forEachIndexed { i, name -> Rating(name, vals[i]) { vals[i] = it } }
                PrimaryButton("Save ratings", Modifier.fillMaxWidth()) { store.rateFears(vals.toList()); rating = false }
            } else if (f != null) {
                FEARS.forEachIndexed { i, name ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = Pal.text, fontSize = 13.sp, modifier = Modifier.width(130.dp))
                        Bar(f.first[i] / 10f, Modifier.weight(1f))
                        Text("${f.first[i]}", color = Pal.text, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.width(28.dp))
                    }
                }
                Text("At the start: " + f.second.joinToString(" · "), color = Pal.quiet, fontSize = 12.sp)
            }
        }

        // where it's hardest
        if (logs.isNotEmpty()) {
            Panel {
                Text("Fear before, by place", color = Pal.quiet, fontSize = 13.sp)
                PLACES.forEach { pl ->
                    val vals = logs.filter { it.place == pl }.map { it.dreadBefore }
                    if (vals.isNotEmpty()) {
                        val avg = vals.average().toFloat()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(pl, color = Pal.text, fontSize = 13.sp, modifier = Modifier.width(130.dp))
                            Bar(avg / 10f, Modifier.weight(1f), Pal.amberSoft)
                            Text("%.1f".format(avg), color = Pal.text, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
                        }
                    }
                }
                val fr = logs.filter { it.lang == "French" }.map { it.dreadBefore }
                val en = logs.filter { it.lang == "English" }.map { it.dreadBefore }
                if (fr.isNotEmpty() && en.isNotEmpty()) {
                    Text("Work meetings: French %.1f · English %.1f".format(fr.average(), en.average()), color = Pal.quiet, fontSize = 12.sp)
                }
            }
        }

        // what works
        val works = HELPED.mapNotNull { h ->
            val with = logs.filter { h in it.helped }
            if (with.size < 2) null else Triple(h, with.count { it.outcome == OUT_YES }, with.size)
        }.sortedByDescending { it.second.toFloat() / it.third }
        if (works.isNotEmpty()) {
            Panel(color = Pal.tealPanel, border = Pal.tealLine) {
                Eyebrow("What works for you", Pal.teal)
                works.take(4).forEach { (h, ok, n) -> Text("$h: worked $ok times out of $n", color = Pal.text, fontSize = 14.sp) }
            }
        }

        // your stories
        val stories = store.stories()
        if (stories.isNotEmpty()) {
            Eyebrow("Your stories")
            stories.take(5).forEach { s ->
                Panel(onClick = { go(Screen.Story(s.id)) }) {
                    Text("${s.day} · ${s.place}: expected ${s.expected}, it was ${s.actual}", color = Pal.text, fontSize = 14.sp)
                }
            }
        }

        Panel(onClick = { go(Screen.Voices) }) {
            Text("Voices and reading", color = Pal.text, fontSize = 15.sp)
            Text("Narrator, story characters, speed, reading aloud", color = Pal.quiet, fontSize = 12.sp)
        }

        Panel {
            Text("Your progress", color = Pal.text, fontSize = 15.sp)
            Text("Save everything (Steady and Mind) to a file, or restore it after reinstalling.", color = Pal.quiet, fontSize = 12.sp, lineHeight = 17.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Save a backup", Modifier.weight(1f)) { onBackup() }
                SecondaryButton("Restore", Modifier.weight(1f)) { onRestore() }
            }
        }

        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reminders", color = Pal.text, fontSize = 15.sp)
                    Text("Weekdays 7:30 and 17:30, weekends 11:00", color = Pal.quiet, fontSize = 12.sp)
                }
                Switch(store.remindersOn, { onReminders(it) }, colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber))
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Pal.panel).padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Heading, fontSize = 24.sp)
        Text(label, color = Pal.quiet, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TrendLine(values: List<Float?>, modifier: Modifier) {
    Canvas(modifier) {
        drawLine(Pal.track, Offset(0f, size.height - 2f), Offset(size.width, size.height - 2f), strokeWidth = 2f)
        val pts = values.mapIndexedNotNull { i, v ->
            v?.let { Offset(size.width * (i + 0.5f) / values.size, size.height - 6f - (it / 10f) * (size.height - 12f)) }
        }
        if (pts.size >= 2) {
            val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            drawPath(path, Pal.amber, style = Stroke(width = 5f, cap = StrokeCap.Round))
        }
        pts.lastOrNull()?.let { drawCircle(Pal.amber, radius = 9f, center = it) }
    }
}

// ---------------------------------------------------------------- Cards library

@Composable
fun LibraryScreen(lib: Library, store: Store, go: (Screen) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v = store.version
    store.newCardToday()
    val seen = store.seen
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your cards", style = Heading, fontSize = 26.sp)
        Text("All ${lib.lessons.size} cards are open. Today still picks one new card for you.", color = Pal.quiet, fontSize = 13.sp)
        CATEGORIES.forEach { (cat, name) ->
            val cards = lib.lessons.filter { it.cat == cat }
            if (cards.isNotEmpty()) {
                Eyebrow(name, Pal.amberSoft, Modifier.padding(top = 6.dp))
                cards.forEach { c ->
                    val lvl = store.levelOf(c.id)
                    Panel(onClick = { store.markSeen(c.id); go(Screen.Lesson(c.id, "library")) }) {
                        Text(c.title, color = if (c.id in seen) Pal.text else Pal.amber, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            when {
                                c.id !in seen -> "New"
                                c.id !in store.started -> "Not started"
                                lvl > 3 -> "All levels done"
                                else -> "In practice · Level $lvl"
                            },
                            color = if (c.id in store.started) Pal.teal else Pal.quiet, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Path: streak, challenge, levels

@Composable
fun PathScreen(store: Store, back: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v = store.version
    val streak = store.streak()
    val days = store.loggedDays()
    val monday = store.today().with(DayOfWeek.MONDAY)
    Column(Modifier.fillMaxSize()) {
        TopBar("Your path", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("This week", color = Pal.quiet, fontSize = 13.sp)
                    Text("Streak: ${streak.days} days", color = Pal.text, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, label ->
                        val d = monday.plusDays(i.toLong())
                        val done = d in days
                        val pass = d in streak.passDays
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (done) Pal.amber else Pal.track)
                                    .then(if (pass) Modifier.border(1.dp, Pal.teal, RoundedCornerShape(8.dp)) else Modifier),
                            )
                            Text(label, color = Pal.quiet, fontSize = 11.sp)
                        }
                    }
                }
                Text("One missed day a week is covered by your rest pass, so the streak survives a bad day.", color = Pal.quiet, fontSize = 12.sp)
            }
            Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
                Eyebrow(if (store.challengeDone()) "Weekly challenge · done" else "Weekly challenge · ${store.daysLeftInWeek()} days left", Pal.amberSoft)
                Text(store.challengeThisWeek(), color = Pal.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("When you log it, tick \"This was the weekly challenge\".", color = Pal.text2, fontSize = 13.sp)
            }
            Panel {
                Text("Levels, earned only by logged actions", color = Pal.quiet, fontSize = 13.sp)
                CATEGORIES.forEach { (cat, name) ->
                    val lvl = store.catLevel(cat)
                    val title = LEVEL_NAMES[cat]?.getOrNull(lvl - 1) ?: ""
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(if (lvl > 1) Pal.amberDim else Pal.track), contentAlignment = Alignment.Center) {
                            Text("$lvl", color = if (lvl > 1) Pal.amberSoft else Pal.text2, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("$name · \"$title\"", color = Pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (lvl >= 5) "Top level" else "${store.toNextLevel(cat)} actions to level ${lvl + 1}", color = Pal.quiet, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 90-second reset

private val RESET_STEPS = listOf(
    "Name the guess" to "Say inside: \"I am guessing what they think. That's a guess, not a fact.\"",
    "Check the facts" to "Answering questions is their job. People notice you far less than you feel.",
    "Look outward" to "Name 3 things you can see. Let your heartbeat do what it does.",
    "Say your sentence" to "Ask what you came to ask, at normal speed. No apology first.",
)

@Composable
fun ResetScreen(back: () -> Unit, go: (Screen) -> Unit) {
    var step by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF0B1A1E))) {
        TopBar("90-second reset", back) { Text("Step ${step + 1} of 4", color = Pal.teal, fontSize = 13.sp, modifier = Modifier.padding(end = 12.dp)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("They're thinking about you less than you think", style = Heading, fontSize = 24.sp, lineHeight = 29.sp)
            RESET_STEPS.forEachIndexed { i, (title, body) ->
                val on = i == step
                val done = i < step
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (on) androidx.compose.ui.graphics.Color(0xFF16343A) else androidx.compose.ui.graphics.Color(0xFF11222A))
                        .border(1.dp, if (on) Pal.teal else Pal.tealLine, RoundedCornerShape(16.dp))
                        .clickable { step = i }.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(if (on || done) Pal.teal else Pal.tealLine), contentAlignment = Alignment.Center) {
                        Text(if (done) "✓" else "${i + 1}", color = Pal.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Column {
                        Text(title, color = Pal.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        if (on || done) Text(body, color = Pal.text2, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
            Text("Based on the spotlight effect (Gilovich and colleagues, 2000) and outward attention (Clark and Wells model).", color = Pal.quiet, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (step < 3) {
                SecondaryButton("Close", Modifier.weight(1f)) { back() }
                PrimaryButton("Next step", Modifier.weight(2f), color = Pal.teal) { step++ }
            } else {
                SecondaryButton("Done", Modifier.weight(1f)) { back() }
                PrimaryButton("Log this moment", Modifier.weight(2f), color = Pal.teal) { go(Screen.Log(0, "Shop or pharmacy")) }
            }
        }
    }
}

@Suppress("unused")
private fun pct(a: Int, b: Int) = if (b == 0) 0 else (100f * a / b).roundToInt()
