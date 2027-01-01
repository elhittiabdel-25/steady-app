package app.steady.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.Lang
import app.steady.mind.Painted

/** The first page of the app: what it is, and in which language. */
@Composable
fun Welcome(onLanguage: (Boolean) -> Unit, onStart: () -> Unit) {
    val place = remember { Painted.large("terrace") }
    Box(Modifier.fillMaxSize()) {
        place?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Pal.ink.copy(alpha = .55f), .35f to Pal.ink.copy(alpha = .35f), .72f to Pal.ink.copy(alpha = .94f), 1f to Pal.ink)))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("العربية", Lang.ar) { if (!Lang.ar) onLanguage(true) }
                Chip("English ", !Lang.ar) { if (Lang.ar) onLanguage(false) }
            }
            Spacer(Modifier.weight(1f))
            Text(if (app.steady.BuildConfig.GAME_ONLY) "Qararat " else "Steady ", color = Color.White, fontSize = 46.sp, fontWeight = FontWeight.Bold)
            Text("A story you play. Behind every decision, the science of how minds really work.", color = Pal.text, fontSize = 19.sp, lineHeight = 28.sp)
            Spacer(Modifier.height(2.dp))
            for (l in listOf("45 episodes that remember what you choose", "After every decision: what was going on in your head, and the study behind it", "Works offline. Nothing you do leaves your phone.")) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("•", color = Pal.amber, fontSize = 15.sp); Text(l, color = Pal.text2, fontSize = 15.sp, lineHeight = 22.sp)
            }
            Spacer(Modifier.height(6.dp))
            PrimaryButton("Start playing", Modifier.fillMaxWidth(), onClick = onStart)
            Text("Made to learn from and enjoy. It's not medical advice, and it doesn't replace a professional.", color = Pal.quiet, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

/** Where the sounds, voices, bodies and letters come from: many of their makers only ask to be named. */
@Composable
fun CreditsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val text = remember { runCatching { ctx.assets.open(Lang.file(ctx, "credits.txt")).bufferedReader().use { it.readText() } }.getOrDefault("") }
    Column(Modifier.fillMaxSize()) {
        TopBar("Credits and licences", back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.Start) {
            for (p in text.split("\n").filter { it.isNotBlank() }) if (p.startsWith("# ")) Text(p.drop(2), color = Pal.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp)) else Text(p, color = Pal.text2, fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(24.dp))
        }
    }
}
