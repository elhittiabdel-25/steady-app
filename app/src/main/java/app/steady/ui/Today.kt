package app.steady.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.Library
import app.steady.data.Store
import app.steady.data.catName
import app.steady.reminder.Reminders
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayScreen(lib: Library, store: Store, go: (Screen) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v = store.version    // recompose when the plan changes
    val today = store.today()
    val newCard = store.newCardToday()
    val practice = store.practiceToday()
    val story = store.storyToday()
    val items = listOfNotNull("new", practice?.let { "practice" }, story?.let { "story" })
    val viewed = store.viewedToday()
    val done = items.count { it in viewed }
    val streak = store.streak()
    val hour = java.time.LocalTime.now().hour
    val greeting = when { hour < 12 -> "Good morning"; hour < 18 -> "Good afternoon"; else -> "Good evening" }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)} · Day ${store.dayNumber()}",
                    color = Pal.quiet, fontSize = 13.sp,
                )
                Text("$greeting, AEL", style = Heading, fontSize = 26.sp)
            }
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(Pal.panel).clickable { go(Screen.Path) }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${streak.days}", color = Pal.amber, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(if (streak.days == 1) " day" else " days", color = Pal.text, fontSize = 14.sp)
            }
        }

        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Today's 10 minutes", color = Pal.quiet, fontSize = 13.sp)
                Text("$done of ${items.size} done", color = Pal.quiet, fontSize = 13.sp)
            }
            Bar(done / items.size.toFloat())
            Text("Read a card · do its action for real · log what happened", color = Pal.text, fontSize = 14.sp)
        }

        if (done >= items.size) {
            Panel(color = Pal.tealPanel, border = Pal.tealLine) {
                Eyebrow("Done for today", Pal.teal)
                Text(
                    "Today's cards are done. The next one arrives ${Reminders.nextLabel()}. Did you do an action? Log it: that's what counts.",
                    color = Pal.text, fontSize = 14.sp, lineHeight = 21.sp,
                )
            }
        }

        Eyebrow("For you today")
        FeedCard(newCard, "New · " + catName(newCard.cat), newCard.title, "Tap for the science and today's action.", "new" in viewed) {
            store.markViewed("new"); go(Screen.Lesson(newCard.id, "new"))
        }
        practice?.let { p ->
            val lvl = store.levelOf(p.id)
            SmallItem("Practice again · Level $lvl", p.title, "practice" in viewed) {
                store.markViewed("practice"); go(Screen.Lesson(p.id, "practice"))
            }
        }
        val active = store.active()
        if (active.isNotEmpty()) {
            Eyebrow(if (active.size == 1) "You're working on 1 card" else "You're working on ${active.size} cards", modifier = Modifier.padding(top = 6.dp))
            active.forEach { c ->
                Panel(onClick = { go(Screen.Lesson(c.id, "active")) }) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Level ${store.levelOf(c.id)} of 3 · " + catName(c.cat), color = Pal.teal, fontSize = 12.sp)
                            Text(c.title, color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
                        }
                        Chip("Log", false) { go(Screen.Log(c.id, null)) }
                    }
                }
            }
        }
        story?.let { s ->
            SmallItem(
                "Your story",
                "At ${s.place.lowercase()} you expected ${s.expected}/10. It was ${s.actual}/10.",
                "story" in viewed,
            ) { store.markViewed("story"); go(Screen.Story(s.id)) }
        }

        Panel(color = Pal.tealPanel, border = Pal.tealLine, onClick = { go(Screen.Reset) }) {
            Text("Anxious right now? 90-second reset", color = Pal.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text("For the pharmacy, the shop, the meeting room.", color = Pal.quiet, fontSize = 13.sp)
        }

        Panel(onClick = { go(Screen.Path) }) {
            Eyebrow(if (store.challengeDone()) "Weekly challenge · done" else "Weekly challenge · ${store.daysLeftInWeek()} days left", Pal.amberSoft)
            Text(store.challengeThisWeek(), color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun FeedCard(card: app.steady.data.Lesson, eyebrow: String, title: String, sub: String, seen: Boolean, onClick: () -> Unit) {
    Panel(border = if (seen) null else Pal.line, onClick = onClick) {
        Eyebrow(eyebrow, Pal.amberSoft)
        CardScene(card, Modifier.fillMaxWidth().height(200.dp))
        Text(title, style = Heading, fontSize = 22.sp, lineHeight = 27.sp)
        Text(sub, color = Pal.text2, fontSize = 14.sp)
    }
}

@Composable
private fun SmallItem(label: String, title: String, seen: Boolean, onClick: () -> Unit) {
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = Pal.quiet, fontSize = 12.sp)
                Text(title, color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            if (seen) Box(Modifier.padding(start = 8.dp)) { Text("✓", color = Pal.teal, fontSize = 18.sp) }
        }
    }
}
