package app.steady.mind

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.ui.Body
import app.steady.ui.Eyebrow
import app.steady.ui.Heading
import app.steady.ui.Pal
import app.steady.ui.Panel
import app.steady.ui.PrimaryButton
import app.steady.ui.SecondaryButton
import app.steady.ui.TopBar
import java.time.LocalDate
import kotlin.random.Random

// ---------------------------------------------------------------- Case of the day

/** A scene from an episode you've finished, replayed as a puzzle: spot the idea, then choose again. Nothing in your story changes. */
@Composable
fun MindCase(m: MindStore, daily: Boolean, back: () -> Unit, again: () -> Unit) {
    val pool = remember { m.episodes.filter { m.isDone(it.id) }.flatMap { e -> e.scenes.filter { !it.echo }.map { e to it } } }
    if (pool.isEmpty()) { back(); return }
    val (e, s) = remember {
        val rnd = if (daily) Random(LocalDate.now().toEpochDay()) else Random(System.nanoTime())
        pool[rnd.nextInt(pool.size)]
    }
    val answers = remember {
        val rnd = Random(s.id.hashCode() + LocalDate.now().toEpochDay())
        val others = pool.map { it.second.debrief.title }.distinct().filter { it != s.debrief.title }.shuffled(rnd).take(2)
        (others + s.debrief.title).shuffled(rnd)
    }
    var spotted by remember { mutableIntStateOf(-1) }
    var chosen by remember { mutableIntStateOf(-1) }
    val flags = m.flags

    Column(Modifier.fillMaxSize()) {
        TopBar(if (daily) "Case of the day" else "Practice case", back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Eyebrow("From season ${e.season} · ${e.title}", Pal.quiet)
            s.panels.forEach { ComicPanel(it, Modifier.clip(RoundedCornerShape(10.dp)), painted = m.paintedFor(e)) }
            Text(s.text.pick(flags), style = Body.copy(color = Pal.text, fontSize = 16.sp, lineHeight = 25.sp))
            s.talk.firstOrNull()?.let { b -> Text("\"" + b.line.pick(flags) + "\"", color = Pal.text2, fontSize = 15.sp, lineHeight = 22.sp) }

            Eyebrow("Step 1 · Which idea is at play here?", Pal.amberSoft, modifier = Modifier.padding(top = 6.dp))
            answers.forEachIndexed { i, a ->
                val right = a == s.debrief.title
                val col = when {
                    spotted < 0 -> Pal.line
                    right -> Pal.teal
                    i == spotted -> Color(0xFFE88A7A)
                    else -> Pal.line
                }
                Panel(border = col, onClick = {
                    if (spotted < 0) {
                        spotted = i
                        m.sound(if (right) "up" else "down", 0.6f)
                        m.recordCase(daily, right)
                    }
                }) { Text(a, color = Pal.text, fontSize = 15.sp) }
            }
            if (spotted >= 0) {
                val right = answers[spotted] == s.debrief.title
                Text(
                    if (right) "Spotted. " + s.debrief.body else "It was \"${s.debrief.title}\". " + s.debrief.body,
                    color = if (right) Pal.teal else Pal.text2, fontSize = 14.sp, lineHeight = 21.sp,
                )
                Eyebrow("Step 2 · ${s.prompt}", Pal.amberSoft, modifier = Modifier.padding(top = 6.dp))
                s.options.forEachIndexed { i, o ->
                    if (!m.open(o)) return@forEachIndexed
                    Panel(border = if (i == chosen) Pal.amber else Pal.line, onClick = { if (chosen < 0) { chosen = i; m.sound("tap") } }) {
                        Text(o.text, color = Pal.text, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                }
            }
            if (chosen >= 0) {
                val o = s.options[chosen]
                Eyebrow(when (o.tag) { "resisted" -> "You resisted it"; "fell" -> "You fell for it"; else -> "Partly" }, when (o.tag) { "resisted" -> Pal.teal; "fell" -> Color(0xFFE88A7A); else -> Pal.amberSoft })
                Text(o.outcome.pick(flags), style = Body.copy(color = Pal.text))
                Panel(color = Pal.amber.copy(alpha = 0.08f), border = Pal.amber) {
                    Eyebrow("How it should go", Pal.amberSoft)
                    Text(s.debrief.better, color = Pal.text, fontSize = 15.sp, lineHeight = 23.sp)
                }
            }
            Text(
                "Streak: ${m.caseStreak} day${if (m.caseStreak == 1) "" else "s"} · ideas spotted: ${m.caseCorrect} of ${m.caseTotal}",
                color = Pal.quiet, fontSize = 13.sp,
            )
            Box(Modifier.height(8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Done", Modifier.weight(1f)) { back() }
            if (chosen >= 0) PrimaryButton("Another case", Modifier.weight(1f)) { again() }
        }
    }
}

// ---------------------------------------------------------------- achievements

@Composable
fun MindAchievements(m: MindStore, back: () -> Unit) {
    val all = remember { Achievements.all(m) }
    val got = remember { all.filter { it.check(m) }.map { it.id }.toSet() }
    Column(Modifier.fillMaxSize()) {
        TopBar("Achievements", back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${got.size} of ${all.size} unlocked", style = Heading, fontSize = 22.sp)
            all.sortedBy { it.id !in got }.forEach { a ->
                val on = a.id in got
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (on) Pal.amber.copy(alpha = 0.12f) else Pal.panel).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(if (on) "★" else "☆", color = if (on) Pal.amber else Pal.quiet, fontSize = 22.sp)
                    Column {
                        Text(a.title, color = if (on) Pal.text else Pal.text2, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(a.desc, color = Pal.quiet, fontSize = 13.sp)
                    }
                }
            }
            Box(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- relationships

/** How the five people closest to you see you now, and the moments they remember. */
@Composable
fun MindPeople(m: MindStore, back: () -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Relationships", back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("They remember what you do. Some scenes only happen if someone trusts you enough.", style = Body, color = Pal.text2)
            People.all.forEach { p ->
                val t = m.trust(p.who)
                val expanded = open == p.who
                Panel(onClick = { open = if (expanded) null else p.who }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Portrait(p.who, Modifier.size(56.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(p.name, color = Pal.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text("${p.role} · ${People.level(t)}", color = Pal.quiet, fontSize = 13.sp)
                            // the bar runs from distant (-6) to very close (+12)
                            val f = ((t + 6f) / 18f).coerceIn(0.03f, 1f)
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Pal.track)) {
                                Box(Modifier.fillMaxWidth(f).height(6.dp).clip(RoundedCornerShape(3.dp))
                                    .background(if (t >= 0) Color(0xFF8FD19E) else Color(0xFFE88A7A)))
                            }
                        }
                    }
                    if (expanded) {
                        val moments = m.trustMoments(p.who)
                        if (moments.isEmpty()) Text("Nothing remembered yet.", color = Pal.quiet, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                        moments.take(8).forEach { (e, what, d) ->
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (d >= 0) "▲" else "▼", color = if (d >= 0) Color(0xFF8FD19E) else Color(0xFFE88A7A), fontSize = 12.sp)
                                Column {
                                    Text(what, color = Pal.text2, fontSize = 13.sp)
                                    Text("S${e.season} · ${e.title}", color = Pal.quiet, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
            Box(Modifier.height(16.dp))
        }
    }
}

/** The painted head of a character, cropped from their sprite (falls back to their initial). */
@Composable
internal fun Portrait(who: String, modifier: Modifier) {
    val img = remember(who) { Painted.sprite(who, "happy") }
    // centre on the head: the middle of the opaque pixels at forehead height
    val cx = remember(who) {
        img?.let { im ->
            val bmp = im.asAndroidBitmap()
            val y = (bmp.height * 0.07f).toInt()
            val xs = (0 until bmp.width).filter { x -> (bmp.getPixel(x, y) ushr 24) > 128 }
            if (xs.isEmpty()) bmp.width / 2 else (xs.first() + xs.last()) / 2
        } ?: 0
    }
    Box(modifier.clip(RoundedCornerShape(50)).background(Pal.track), contentAlignment = Alignment.Center) {
        if (img == null) Text(People.name(who).take(1), color = Pal.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        else androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            // the face sits in the top ~16% of the sprite, centred
            val side = (img.height * 0.17f).toInt()
            val sx = (cx - side / 2).coerceIn(0, (img.width - side).coerceAtLeast(0))
            val sy = (img.height * 0.01f).toInt()
            drawImage(img, androidx.compose.ui.unit.IntOffset(sx, sy), androidx.compose.ui.unit.IntSize(side, side),
                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()))
        }
    }
}

// ---------------------------------------------------------------- endings gallery and "what if"

/**
 * For a finished episode: every ending line (found or still locked), and a sandbox to see what the other
 * choices would have led to. Nothing here changes your saved story.
 */
@Composable
fun MindReplay(m: MindStore, epId: String, back: () -> Unit) {
    val e = m.episode(epId) ?: run { back(); return }
    var tab by remember { mutableStateOf("endings") }
    var scene by remember { mutableIntStateOf(-1) }
    var tried by remember { mutableIntStateOf(-1) }
    val mine = remember(epId) { m.allPicks().filter { it.ep == e.id }.associate { it.scene to it.option } }
    val flags = m.flags
    Column(Modifier.fillMaxSize()) {
        TopBar(e.title, if (scene >= 0) ({ scene = -1; tried = -1 }) else back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (scene < 0) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("endings" to "Endings ${m.endingsFound(e)}/${m.endingsTotal(e)}", "whatif" to "What if").forEach { (k, label) ->
                    val on = tab == k
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Pal.amber else Pal.panel)
                            .clickable { tab = k }.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { Text(label, color = if (on) Pal.onAmber else Pal.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
            when {
                scene >= 0 -> {
                    val s = e.scenes[scene]
                    Eyebrow("What if · ${s.because ?: s.debrief.title}", Pal.amberSoft)
                    s.panels.forEach { f -> ComicPanel(f, Modifier.clip(RoundedCornerShape(10.dp)), animate = false, painted = m.paintedFor(e)) }
                    Text(s.text.pick(flags), style = Body)
                    Text(s.prompt, color = Pal.amberSoft, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    s.options.forEachIndexed { i, o ->
                        if (!m.open(o)) { LockedOption(o); return@forEachIndexed }
                        Panel(border = if (tried == i) Pal.amber else Pal.line, onClick = { m.sound("tap", 0.5f); tried = i }) {
                            if (mine[s.id] == i) Text("Your choice", color = Pal.teal, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(o.text, color = Pal.text, fontSize = 15.sp)
                        }
                    }
                    if (tried >= 0) {
                        val o = s.options[tried]
                        Eyebrow(tagLabel(o.tag), tagColor(o.tag), modifier = Modifier.padding(top = 6.dp))
                        o.panel?.let { f -> ComicPanel(f, Modifier.clip(RoundedCornerShape(10.dp)), animate = false, painted = m.paintedFor(e)) }
                        Text(o.outcome.pick(flags), style = Body)
                        o.note?.let { Text(it, color = Pal.amberSoft, fontSize = 14.sp) }
                        trustLine(o.trust)?.let { Text(it, color = Pal.text2, fontSize = 13.sp) }
                    }
                }
                tab == "endings" -> e.ending.forEachIndexed { pi, part ->
                    Eyebrow(part.title, Pal.amberSoft, modifier = Modifier.padding(top = 6.dp))
                    part.text.forEachIndexed { vi, v ->
                        val found = m.endingFound(e, pi, vi)
                        Panel(color = if (found) Pal.amber.copy(alpha = 0.08f) else Pal.panel) {
                            if (found) Text(v.text, color = Pal.text, fontSize = 14.sp)
                            else Text("Locked. A different path leads here.", color = Pal.quiet, fontSize = 13.sp)
                        }
                    }
                }
                else -> {
                    Text("Try the other choices without changing your saved story.", style = Body, color = Pal.text2)
                    e.scenes.forEachIndexed { i, s ->
                        Panel(onClick = { scene = i; tried = -1 }) {
                            if (s.echo) Text("Consequence", color = Pal.amberSoft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(s.because ?: s.debrief.title, color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(s.prompt, color = Pal.quiet, fontSize = 13.sp)
                        }
                    }
                }
            }
            Box(Modifier.height(16.dp))
        }
    }
}
