package app.steady.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import app.steady.data.FEARS
import app.steady.mind.MindAchievements
import app.steady.mind.MindPeople
import app.steady.mind.MindReplay
import app.steady.mind.MindCase
import app.steady.mind.MindCardScreen
import app.steady.mind.LiveScene
import app.steady.mind.MindHome
import app.steady.mind.MindPatterns
import app.steady.mind.MindPlayer
import app.steady.mind.MindQuiz
import app.steady.mind.MindStore
import app.steady.data.Library
import app.steady.data.Store
import app.steady.speech.Speaker

sealed interface Screen {
    data object Today : Screen
    data object Cards : Screen
    data object Progress : Screen
    data class Lesson(val id: Int, val item: String) : Screen
    data class Log(val cardId: Int, val place: String?) : Screen
    data class Story(val logId: Long) : Screen
    data object Reset : Screen
    data object Path : Screen
    data object Voices : Screen
    data object MindHome : Screen
    data class MindPlay(val epId: String) : Screen
    data class MindCard(val id: Int) : Screen
    data class MindQuiz(val epId: String) : Screen
    data object MindPatterns : Screen
    data class MindCase(val daily: Boolean, val n: Int = 0) : Screen
    data object MindAchievements : Screen
    data object MindPeople : Screen
    data class MindReplay(val ep: String) : Screen
    data object MindLive : Screen
}

private val tabs = listOf(Screen.Today, Screen.Cards, Screen.Progress, Screen.MindHome)

@Composable
fun SteadyApp(lib: Library, store: Store, speaker: Speaker, mind: MindStore, onReminders: (Boolean) -> Unit, onBackup: () -> Unit = {}, onRestore: () -> Unit = {}, open: String? = null) {
    SteadyTheme {
        Box(Modifier.fillMaxSize().background(Pal.ink)) {
            if (!store.onboarded && open == null) {
                Onboarding(store)
                return@Box
            }
            val stack = remember { mutableStateListOf<Screen>(if (open == "live") Screen.MindLive else if (open == "mind") Screen.MindHome else if (open != null) Screen.MindPlay(open) else if (mind.mode == "mind") Screen.MindHome else Screen.Today) }
            val current = stack.last()
            fun go(s: Screen) { speaker.stop(); if (s in tabs) { stack.clear(); stack.add(s) } else stack.add(s) }
            fun back() { speaker.stop(); if (stack.size > 1) stack.removeAt(stack.size - 1) }
            if (app.steady.mind.Auto.on) app.steady.mind.Auto.onEnd = { id ->
                val i = mind.episodes.indexOfFirst { it.id == id }
                android.util.Log.i("SteadyAuto", "finished $id")
                mind.episodes.getOrNull(i + 1)?.let { stack.clear(); stack.add(Screen.MindPlay(it.id)) } ?: android.util.Log.i("SteadyAuto", "ALL DONE")
            }
            BackHandler(enabled = stack.size > 1) { back() }

            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                if (current in tabs) {
                    ModeSwitch(mind.mode) { m ->
                        mind.switchTo(m)
                        go(if (m == "mind") Screen.MindHome else Screen.Today)
                    }
                }
                Box(Modifier.weight(1f)) {
                    when (current) {
                        Screen.Today -> TodayScreen(lib, store, ::go)
                        Screen.Cards -> LibraryScreen(lib, store, ::go)
                        Screen.Progress -> ProgressScreen(lib, store, onReminders, ::go, onBackup, onRestore)
                        is Screen.Lesson -> LessonScreen(lib, store, speaker, current.id, current.item, ::go, ::back)
                        is Screen.Log -> LogScreen(lib, store, current.cardId, current.place, ::back, ::go)
                        is Screen.Story -> StoryScreen(lib, store, current.logId, ::back, ::go)
                        Screen.Reset -> ResetScreen(::back, ::go)
                        Screen.Path -> PathScreen(store, ::back)
                        Screen.Voices -> VoiceScreen(speaker, mind, ::back)
                        Screen.MindHome -> MindHome(mind, ::go, onBackup)
                        is Screen.MindPlay -> androidx.compose.runtime.key(current.epId) { MindPlayer(mind, speaker, current.epId, ::back, ::go) }
                        is Screen.MindCard -> MindCardScreen(mind, speaker, current.id, ::back)
                        is Screen.MindQuiz -> MindQuiz(mind, current.epId, ::back)
                        Screen.MindPatterns -> MindPatterns(mind, ::back)
                        is Screen.MindCase -> androidx.compose.runtime.key(current.n) {
                            MindCase(mind, current.daily, ::back) { back(); go(Screen.MindCase(false, current.n + 1)) }
                        }
                        Screen.MindAchievements -> MindAchievements(mind, ::back)
                        Screen.MindPeople -> MindPeople(mind, ::back)
                        is Screen.MindReplay -> MindReplay(mind, current.ep, ::back)
                        Screen.MindLive -> LiveScene(mind, ::back)
                    }
                }
                val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (!imeOpen && current != Screen.MindHome && (current in tabs || current is Screen.Log && stack.size == 1)) {
                    BottomBar(current) { tab -> if (tab == null) go(Screen.Log(0, null)) else go(tab) }
                }
            }
        }
    }
}

/** Switch between the two spaces: Steady (daily practice) and Mind (episodes). */
@Composable
private fun ModeSwitch(mode: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(50)).background(Pal.panel).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listOf("steady" to "Steady", "mind" to "Mind").forEach { (key, label) ->
            val on = mode == key
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(50)).background(if (on) Pal.amber else Pal.panel)
                    .clickable { if (!on) onChange(key) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) Pal.onAmber else Pal.text2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun BottomBar(current: Screen, onSelect: (Screen?) -> Unit) {
    HorizontalDivider(color = Pal.panel)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceAround) {
        NavItem("Today", Icons.Filled.Home, current == Screen.Today) { onSelect(Screen.Today) }
        NavItem("Cards", Icons.Filled.List, current == Screen.Cards) { onSelect(Screen.Cards) }
        NavItem("Log", Icons.Filled.Add, false) { onSelect(null) }
        NavItem("Progress", Icons.Filled.Star, current == Screen.Progress) { onSelect(Screen.Progress) }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val c = if (selected) Pal.amber else Pal.quiet
    Column(
        Modifier.widthIn(min = 64.dp).clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = c)
        Text(label, color = c, fontSize = 12.sp)
    }
}

/** First launch: the starting numbers you'll compare against in 3 months. */
@Composable
private fun Onboarding(store: Store) {
    var dread by remember { mutableStateOf(6) }
    val fears = remember { mutableStateListOf(6, 6, 6, 6) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Eyebrow("Steady · Day 1", Pal.amberSoft)
        Text("Your starting point", style = Heading, fontSize = 28.sp)
        Text(
            "Four honest numbers. In a few weeks, the app compares them with what your logs show. There are no right answers.",
            style = Body,
        )
        Panel {
            Rating("Dread before a typical meeting", dread) { dread = it }
        }
        Panel {
            Text("How strong is each fear today?", color = Pal.quiet, fontSize = 13.sp)
            FEARS.forEachIndexed { i, f -> Rating(f, fears[i]) { fears[i] = it } }
        }
        Text(
            "Everything stays on this phone. Steady has no internet access.",
            color = Pal.quiet, fontSize = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Start", Modifier.fillMaxWidth()) { store.finishOnboarding(dread, fears.toList()) }
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clickable(onClick = onBack).padding(12.dp)) {
            Text("←", color = Pal.text, fontSize = 22.sp)
        }
        Text(title, color = Pal.text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        trailing()
    }
}
