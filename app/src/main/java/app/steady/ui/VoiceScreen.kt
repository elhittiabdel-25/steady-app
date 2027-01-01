package app.steady.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.mind.MindStore
import app.steady.speech.SPEEDS
import app.steady.speech.Speaker

/**
 * Voices and reading: speed, the narrator's voice (Steady cards and the story's narration),
 * one voice per story character, and whether episodes are read aloud automatically.
 */
@Composable
fun VoiceScreen(speaker: Speaker, mind: MindStore, back: () -> Unit) {
    // null = the overview; "narrator" or a character id = choosing a voice for that role
    var picking by remember { mutableStateOf<String?>(null) }
    @Suppress("UNUSED_VARIABLE") val cv = speaker.castVersion
    val role = speaker.roles.firstOrNull { it.who == picking }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            when {
                picking == null -> "Voices and reading"
                role != null -> "Voice for ${role.name.substringBefore(',')}"
                else -> "Narrator's voice"
            },
            { if (picking != null) picking = null else back() },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (picking == null) {
                Eyebrow("Speed")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPEEDS.forEach { s -> Chip("x" + ("%.2f".format(s)).trimEnd('0').trimEnd('.'), speaker.speed == s) { speaker.changeSpeed(s) } }
                }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Read episodes aloud automatically", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("In the game, each scene is read as it appears. Tap Stop to pause.", color = Pal.quiet, fontSize = 12.sp)
                        }
                        Switch(
                            checked = mind.autoNarrate, onCheckedChange = { mind.setAutoRead(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber),
                        )
                    }
                }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Sound effects and vibration", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("In the game: choices, timers, the moments they'll remember.", color = Pal.quiet, fontSize = 12.sp)
                        }
                        Switch(
                            checked = mind.effects, onCheckedChange = { mind.switchEffects(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber),
                        )
                    }
                }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ambience and music", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("In the game: the sound of each place during the story, soft music during the debriefs.", color = Pal.quiet, fontSize = 12.sp)
                        }
                        Switch(
                            checked = mind.ambient, onCheckedChange = { mind.switchAmbient(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber),
                        )
                    }
                }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("3D films", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("In the game: the episodes are played by living 3D people. Off: simple drawn panels, for a phone that gets hot or slow.", color = Pal.quiet, fontSize = 12.sp)
                        }
                        Switch(
                            checked = mind.painted, onCheckedChange = { mind.switchPainted(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber),
                        )
                    }
                }
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Recorded voices", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (speaker.recordedCount > 0) "Every character has their own voice: ${speaker.recordedCount} recorded lines. The story itself is read by the voices below."
                                else "Not recorded yet. Story lines use the voices below.",
                                color = Pal.quiet, fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = speaker.recorded, onCheckedChange = { speaker.switchRecorded(it) }, enabled = speaker.recordedCount > 0,
                            colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber),
                        )
                    }
                }
                if (!app.steady.BuildConfig.GAME_ONLY) Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Hard mode", color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("Every choice is timed. If you hesitate, the bias chooses for you.", color = Pal.quiet, fontSize = 12.sp)
                        }
                        Switch(
                            checked = mind.hard, onCheckedChange = { mind.switchHard(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Pal.onAmber, checkedTrackColor = Pal.amber),
                        )
                    }
                }
                Eyebrow("Narrator", modifier = Modifier.padding(top = 8.dp))
                RoleRow("Narrator", if (app.steady.BuildConfig.GAME_ONLY) "The story's narration and your lines" else "Steady cards, and the story's narration and your lines", speaker.labelOf(speaker.selected)) { picking = "narrator" }
                Eyebrow("Story characters", modifier = Modifier.padding(top = 8.dp))
                speaker.roles.forEach { r ->
                    RoleRow(r.name, null, speaker.labelOf(speaker.castVoice(r.who))) { picking = r.who }
                }
                Text(
                    "For more distinct voices, install extra English voices in your phone's settings: Text-to-speech, Google, Install voice data, English.",
                    color = Pal.quiet, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                if (speaker.voices.isEmpty()) {
                    Panel {
                        Text(
                            if (speaker.available) "Loading voices… If none appear, your phone's speech engine has no English voices installed yet."
                            else "Your phone's speech engine isn't available. Install or update \"Speech Services by Google\" from the Play Store, then reopen Steady.",
                            color = Pal.text2, fontSize = 14.sp, lineHeight = 20.sp,
                        )
                    }
                }
                val current = if (role != null) speaker.castVoice(role.who) else speaker.selected
                speaker.voices.forEach { v ->
                    val chosen = v.name == current
                    Panel(border = if (chosen) Pal.amber else null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(v.label, color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(v.detail, color = Pal.quiet, fontSize = 12.sp)
                            }
                            Text("Play", color = Pal.teal, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { if (role != null) speaker.sampleAs(role.who, v.name) else speaker.sample(v.name) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp))
                            Text(if (chosen) "Chosen" else "Use", color = if (chosen) Pal.amberSoft else Pal.amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { if (role != null) speaker.setCast(role.who, v.name) else speaker.choose(v.name) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp))
                        }
                    }
                }
                Text(
                    "Voices marked \"needs internet\" are streamed by your phone's speech engine. The others work offline.",
                    color = Pal.quiet, fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun RoleRow(name: String, detail: String?, voice: String, onClick: () -> Unit) {
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, color = Pal.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                detail?.let { Text(it, color = Pal.quiet, fontSize = 12.sp) }
                Text(voice, color = Pal.teal, fontSize = 13.sp)
            }
            Text("Change", color = Pal.amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
