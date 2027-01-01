package app.steady.mind

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.steady.data.Lang
import app.steady.live.Cam
import app.steady.live.Key
import app.steady.live.Part
import app.steady.live.Setup
import app.steady.live.Walk
import app.steady.speech.Speaker
import app.steady.ui.Pal
import app.steady.ui.PrimaryButton
import app.steady.ui.Text
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/*
 * The parts of the story in which you walk about yourself and look for something (tools/game/missions.py). The place is one of the painted ones of the films;
 * live/Walk.kt moves the walker, this is what you see on top of it: marks on the things worth a look, the thumb stick, and what you find out.
 */
class WalkSpot(val u: Float, val y: Float, val v: Float, val key: Boolean, val name: String, val text: String, val who: String?)
class Mission(val place: String, val grade: String, val floor: FloatArray, val start: FloatArray, val need: Int, val seconds: Int, val title: String, val goal: String, val win: String, val lose: String, val spots: List<WalkSpot>)

object Missions {
    fun load(ctx: Context): Map<String, Mission> = runCatching {
        val o = JSONObject(ctx.assets.open(Lang.file(ctx, "missions.json")).bufferedReader().use { it.readText() }); fun f(a: JSONArray) = FloatArray(a.length()) { a.getDouble(it).toFloat() }
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { m -> Mission(m.getString("place"), m.getString("grade"), f(m.getJSONArray("floor")), f(m.getJSONArray("start")), m.getInt("need"), m.optInt("seconds"), m.getString("title"), m.getString("goal"), m.getString("win"), m.getString("lose"),
            m.getJSONArray("spots").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { s -> WalkSpot(s.getDouble("u").toFloat(), s.getDouble("y").toFloat(), s.getDouble("v").toFloat(), s.getBoolean("key"), s.getString("name"), s.getString("text"), s.optString("who").ifEmpty { null }) } } }) } }
    }.getOrDefault(emptyMap())

    fun walk(m: Mission) = Walk("you", m.floor, m.start[0], m.start[1], m.spots.filter { it.who != null }.associate { it.who!! to floatArrayOf(it.u, it.y, if (it.u > .5f) -.35f else .35f) })
    fun people(m: Mission) = listOf("@you", m.place) + m.spots.mapNotNull { s -> s.who?.let { "@$it" } }
    fun setup(m: Mission, w: Walk, seed: Int) = Setup("wide", m.place, m.grade, false, (listOf("you") + m.spots.mapNotNull { it.who }).map { Part(it, listOf(Key(0f, if (it == "you") "neutral" else "smile", 6f)), weight = if (it == "you") 0f else .6f) }, null,
        Cam(floatArrayOf(0f, 0f), floatArrayOf(0f, 0f), floatArrayOf(12f, 12f), 23f, .5f, .3f), .5f, .5f, 1f, 1f, null, null, 900f, seed, false, 0f, w)
}

/** @param ready the place is on the screen */
@Composable
internal fun WalkMoment(m: MindStore, speaker: Speaker, mission: Mission, walk: Walk, ready: Boolean, talk: Boolean, onEnd: (Boolean) -> Unit) {
    val found = remember(mission) { mutableStateListOf<Int>() }
    var begun by remember(mission) { mutableStateOf(false) }
    var open by remember(mission) { mutableIntStateOf(-1) }
    var done by remember(mission) { mutableStateOf<Boolean?>(null) }
    var near by remember(mission) { mutableIntStateOf(-1) }
    var left by remember(mission) { mutableFloatStateOf(1f) }
    var beat by remember { mutableStateOf(0L) }
    val keys = mission.spots.indices.filter { mission.spots[it].key }
    var stick by remember { mutableStateOf<Offset?>(null) }; var thumb by remember { mutableStateOf(Offset.Zero) }
    val pulse by rememberInfiniteTransition(label = "marks").animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "mark")
    fun end(all: Boolean) { if (done == null) { done = all; open = -1; walk.stickX = 0f; walk.stickY = 0f; walk.goal = null; m.sound(if (all) "remember" else "timeout", .6f) } }
    fun look(i: Int) {
        val s = mission.spots[i]; open = i; walk.stickX = 0f; walk.stickY = 0f; walk.goal = null; m.sound("tap", .5f)
        if (i !in found) { found += i; if (s.key) m.sound("remember", .35f) }
        if (talk && s.who != null && speaker.has(s.who, s.text)) speaker.play(listOf(880_000 + i), 0, { s.name }, { _ -> listOf(Speaker.Part("words", s.text, s.who)) }, locked = false)
    }
    LaunchedEffect(mission) { while (true) withFrameNanos { beat = it
        near = if (open >= 0 || done != null) -1 else mission.spots.indices.minByOrNull { abs(mission.spots[it].u - walk.u) + abs(mission.spots[it].y - walk.y) * .8f }?.takeIf { abs(mission.spots[it].u - walk.u) < (if (mission.spots[it].who != null) .115f else .085f) && abs(mission.spots[it].y - walk.y) < .10f } ?: -1 } }
    // against the clock, unless you play without it
    LaunchedEffect(begun, done, ready) {
        if (!begun || !ready || done != null || mission.seconds == 0 || app.steady.data.Hero.pace == 0) return@LaunchedEffect
        val all = mission.seconds * 1000L; var el = (all * (1 - left)).toLong()
        while (el < all) { delay(100); if (open < 0) el += 100; left = 1 - el / all.toFloat(); if (el % 1000L == 0L && all - el <= 5000) m.sound("tick", .7f) }
        end(false)
    }
    LaunchedEffect(open) { if (open < 0 && begun && done == null && found.count { it in keys } >= mission.need) { delay(350); end(true) } }
    if (Auto.on) LaunchedEffect(ready) { if (ready) { delay(if (Auto.slow) 1500 else 100); begun = true; if (Auto.slow) for (i in keys) { walk.goal = floatArrayOf(mission.spots[i].u, mission.spots[i].y); var n = 0; while (walk.goal != null && n++ < 80) delay(100); look(i); delay(1500); open = -1; delay(300) }; onEnd(true) } }

    Box(Modifier.fillMaxSize()) {
        if (!ready) return@Box
        Box(Modifier.fillMaxSize().pointerInput(mission) {
            awaitEachGesture {
                val d = awaitFirstDown(); if (!begun || done != null) return@awaitEachGesture
                val r = 74.dp.toPx(); val from = d.position; var moved = false; if (open >= 0) open = -1
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break
                    var q = c.position - from; val l = sqrt(q.x * q.x + q.y * q.y); if (l > r) q *= r / l; if (l > 10.dp.toPx()) moved = true
                    if (moved) { stick = from; thumb = q; walk.stickX = q.x / r; walk.stickY = q.y / r }; c.consume()
                }
                walk.stickX = 0f; walk.stickY = 0f; stick = null
                if (!moved) {
                    // a tap: go there; on a mark, go to what it stands for
                    val u = walk.left + from.x / size.width * walk.wide; val v = walk.top + from.y / size.height * walk.high
                    val s = mission.spots.minByOrNull { abs(it.u - u) * 1.6f + abs(it.v - v) }?.takeIf { abs(it.u - u) < .045f && abs(it.v - v) < .07f }
                    if (s != null) walk.goal = floatArrayOf(s.u, s.y) else if (v > walk.horizon) walk.goal = floatArrayOf(u, v.coerceIn(walk.back(u), .95f))
                }
            }
        })
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION") beat
            for ((i, s) in mission.spots.withIndex()) {
                val x = (s.u - walk.left) / walk.wide * size.width; val y = (s.v - walk.top) / walk.high * size.height; if (x < -60f || x > size.width + 60f) continue
                val was = i in found; val c = if (was) Pal.teal else if (i == near) Pal.amber else Color.White; val r = 9.dp.toPx() * (if (i == near) 1.35f else 1f)
                if (!was) drawCircle(c.copy(alpha = .55f * (1 - pulse)), r * (1f + 1.5f * pulse), Offset(x, y), style = Stroke(2.dp.toPx()))
                drawCircle(Color(0x99000000), r + 2.dp.toPx(), Offset(x, y)); drawCircle(c, r, Offset(x, y), style = Stroke(2.5f.dp.toPx())); drawCircle(c, r * (if (was) .55f else .32f), Offset(x, y))
            }
            // something outside the picture: a small arrow at the edge
            if (begun && done == null) for (i in keys) if (i !in found) { val s = mission.spots[i]; val x = (s.u - walk.left) / walk.wide; if (x in 0f..1f) continue; val y = (s.v - walk.top) / walk.high * size.height; val e = if (x < 0) 10.dp.toPx() else size.width - 10.dp.toPx(); val k = if (x < 0) 1 else -1; val a = 8.dp.toPx(); drawLine(Color.White.copy(alpha = .8f), Offset(e, y), Offset(e + k * a, y - a), 3.dp.toPx()); drawLine(Color.White.copy(alpha = .8f), Offset(e, y), Offset(e + k * a, y + a), 3.dp.toPx()) }
            stick?.let { drawCircle(Color(0x44FFFFFF), 58.dp.toPx(), it); drawCircle(Color(0x99FFFFFF), 58.dp.toPx(), it, style = Stroke(2.dp.toPx())); drawCircle(Color(0xCCFFFFFF), 24.dp.toPx(), it + thumb * .75f) }
        }
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout).padding(horizontal = 18.dp).padding(top = 66.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (begun && done == null) {
                Row(Modifier.clip(RoundedCornerShape(50)).background(Color(0x99000000)).padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(mission.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${min(found.count { it in keys }, mission.need)} / ${mission.need}", color = Pal.amber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                if (mission.seconds > 0 && app.steady.data.Hero.pace > 0) Box(Modifier.fillMaxWidth(.6f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x44FFFFFF))) { Box(Modifier.fillMaxWidth(left.coerceIn(.001f, 1f)).height(4.dp).background(if (left < .25f) Color(0xFFE88A7A) else Color.White)) }
                mission.spots.getOrNull(open)?.let { s ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xE0141A22)).clickable { open = -1 }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(s.name, color = if (s.key) Pal.amber else Pal.text2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(if (s.who != null) "\"${s.text}\"" else s.text, color = Color.White, fontSize = 17.sp, lineHeight = 24.sp)
                    }
                }
            }
        }
        if (near >= 0 && begun) mission.spots[near].let { s -> Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).clip(RoundedCornerShape(50)).background(Pal.amber).clickable { look(near) }.padding(horizontal = 26.dp, vertical = 14.dp)) { Text(if (s.who != null) "Talk" else "Look", color = Pal.onAmber, fontSize = 16.sp, fontWeight = FontWeight.Bold) } }
        if (!begun) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3000000)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(mission.title, color = Pal.amber, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(mission.goal, color = Color.White, fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium)
            Text("Drag anywhere to walk, or tap where you want to go. Come close to a mark to look at it.", color = Pal.text2, fontSize = 13.sp, lineHeight = 18.sp)
            PrimaryButton("Walk", Modifier.fillMaxWidth()) { begun = true }
            Text("Skip this ›", color = Pal.quiet, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clickable { onEnd(false) }.padding(8.dp))
        }
        done?.let { all -> Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3000000)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (all) mission.win else mission.lose, color = Color.White, fontSize = 18.sp, lineHeight = 26.sp)
            PrimaryButton("Continue", Modifier.fillMaxWidth()) { onEnd(all) }
        } }
    }
}
