package app.steady.ui

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.steady.data.Hero
import app.steady.data.Lang
import app.steady.live.Cam
import app.steady.live.FilmView
import app.steady.live.Key
import app.steady.live.Part
import app.steady.live.Setup

/** Who you are in the story: seen live above, chosen below. [onDone] gets true when the story has to be read again (another hero). */
@Composable
fun HeroScreen(first: Boolean, back: () -> Unit, onDone: (Boolean) -> Unit) {
    val ctx = LocalContext.current; val v = Hero.version; val was = remember { Hero.woman }; var name by remember { mutableStateOf(Hero.name) }
    fun done() { Hero.change(ctx, name = name.trim(), made = true); onDone(Hero.woman != was) }
    Column(Modifier.fillMaxSize().background(Pal.ink).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar("Who are you in this story?", { if (first) done() else { Hero.change(ctx, name = name.trim(), made = true); if (Hero.woman != was) onDone(true) else back() } })
        Box(Modifier.fillMaxWidth().weight(.44f)) { key(Hero.woman) { Preview(v) } }
        Column(Modifier.fillMaxWidth().weight(.56f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Big("A man", !Hero.woman, Modifier.weight(1f)) { Hero.change(ctx, woman = false) }
                Big("A woman", Hero.woman, Modifier.weight(1f)) { Hero.change(ctx, woman = true) }
            }
            Tones("Skin", Hero.skins, Hero.skin, base = Color(0xFFC08763)) { Hero.change(ctx, skin = it) }
            if (Hero.woman) Tones("Hijab", Hero.scarves, Hero.scarf) { Hero.change(ctx, scarf = it) } else Tones("Hair", Hero.hairs, Hero.hair, base = Color(0xFF241E22)) { Hero.change(ctx, hair = it) }
            Tones("Clothes", Hero.clothes, Hero.cloth) { Hero.change(ctx, cloth = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Label("Glasses"); Chip("No", !Hero.glasses) { Hero.change(ctx, glasses = false) }; Chip("Yes", Hero.glasses) { Hero.change(ctx, glasses = true) } }
            Label("Your name"); val hint = if (Hero.woman) "Samira" else "Samir"
            OutlinedTextField(name, { name = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(hint, color = Pal.quiet) }, colors = fieldColors())
            Text("Only written, never spoken. It stays on this phone.", color = Pal.quiet, fontSize = 12.sp)
            Label("What do you want to get better at?")
            Hero.goals.forEachIndexed { i, g ->
                val on = Hero.goal == i
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Pal.amberDim else Pal.panel).border(1.dp, if (on) Pal.amber else Color.Transparent, RoundedCornerShape(12.dp)).clickable { Hero.change(ctx, goal = if (on) -1 else i) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(g.name, color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(g.about, color = Pal.text2, fontSize = 12.sp)
                }
            }
            Label("How much time do you get to decide?")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("As much as I want", Hero.pace == 0) { Hero.change(ctx, pace = 0) }; Chip("Sometimes a clock", Hero.pace == 1) { Hero.change(ctx, pace = 1) } }
            Row { Chip("Always a clock", Hero.pace == 2) { Hero.change(ctx, pace = 2) } }
            if (first) Text("You can change all of this later.", color = Pal.quiet, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
        }
        PrimaryButton(if (first) "Begin the story" else "Save", Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) { done() }
    }
}

@Composable private fun Label(s: String) = Text(s, color = Pal.text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Big(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Pal.amber else Pal.panel).clickable(onClick = onClick).padding(vertical = 14.dp), contentAlignment = Alignment.Center) { Text(label, color = if (on) Pal.onAmber else Pal.text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }

@Composable
private fun Tones(label: String, all: List<Hero.Tone>, now: Int, base: Color? = null, pick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Label(label); Text(all[now].name, color = Pal.quiet, fontSize = 13.sp) }
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        all.forEachIndexed { i, t ->
            val c = if (base == null) t.swatch else Color((base.red * t.r).coerceAtMost(1f), (base.green * t.g).coerceAtMost(1f), (base.blue * t.b).coerceAtMost(1f))
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(50)).background(c).border(if (i == now) 3.dp else 1.dp, if (i == now) Pal.amber else Color(0x55FFFFFF), RoundedCornerShape(50)).clickable { pick(i) })
        }
    }
}

/** The hero, alive: looks round, and at you. */
@Composable
private fun Preview(version: Int) {
    val ctx = LocalContext.current; val film = remember { FilmView(ctx) }; val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(Hero.glasses) {
        film.low = .05f
        film.show(if (Hero.glasses) 2 else 1, Setup("medium", "terrace", "day", false, listOf(Part("you", listOf(Key(0f, "neutral", 5f), Key(.8f, "smile", 4f)), weight = .4f)), null, Cam(floatArrayOf(.16f, .16f), floatArrayOf(.02f, .02f), floatArrayOf(18.5f, 18.5f), 30f, .5f, .30f), .5f, .5f, 1f, 1f, null, null, 900f, 7, Hero.glasses), "cut", false)
    }
    DisposableEffect(lifecycle) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) film.onPause(); if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) film.onResume() }
        lifecycle.lifecycle.addObserver(o); onDispose { lifecycle.lifecycle.removeObserver(o); film.close() }
    }
    var there by remember { mutableStateOf(false) }; film.onCut = { there = true }
    AndroidView({ film }, Modifier.fillMaxSize())
    // the place, until the first picture of it is drawn
    val veil by androidx.compose.animation.core.animateFloatAsState(if (there) 0f else 1f, androidx.compose.animation.core.tween(700, 350), label = "veil")
    val still = remember { app.steady.mind.Painted.large("terrace") }
    if (veil > 0f && still != null) androidx.compose.foundation.Image(still, null, Modifier.fillMaxSize().alpha(veil), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}

/** On the home page of the game: who you are, and which season fits what you want to get better at. */
@Composable
fun HeroCard(suggest: String?, onSuggest: () -> Unit, open: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v = Hero.version
    Panel(onClick = open) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Eyebrow("You", Pal.amberSoft); androidx.compose.material3.Text(Hero.called, color = Pal.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
            Text("Change ›", color = Pal.teal, fontSize = 14.sp)
        }
        Hero.goals.getOrNull(Hero.goal)?.let { g -> Text(g.name, color = Pal.text2, fontSize = 14.sp) }
        if (suggest != null) Text(suggest, color = Pal.amber, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.fillMaxWidth().clickable(onClick = onSuggest).padding(vertical = 4.dp))
    }
}
