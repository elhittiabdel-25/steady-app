package app.steady.mind

import android.content.Context
import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.steady.data.Hero

/** The still pictures of the cards, panels and little games: painted places, and the people of the films (tools/live/sprites.py). Loaded on demand and cached. */
object Painted {
    private var am: AssetManager? = null
    private var chars: Set<String> = emptySet()
    private var bgs: Set<String> = emptySet()
    private var overs: Map<String, IntArray> = emptyMap()
    private val cache = LruCache<String, ImageBitmap>(40)

    fun init(ctx: Context) {
        am = ctx.assets
        chars = am?.list("art/chars")?.map { it.removeSuffix(".webp") }?.toSet().orEmpty()
        bgs = am?.list("art/bg")?.map { it.removeSuffix(".webp") }?.toSet().orEmpty()
        overs = runCatching {
            val o = org.json.JSONObject(am!!.open("art/over/index.json").bufferedReader().use { it.readText() })
            o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { intArrayOf(it.getInt(0), it.getInt(1)) } }
        }.getOrDefault(emptyMap())
    }

    fun hasBg(name: String) = name in bgs
    fun hasChar(who: String) = "${who}_neutral" in chars

    private fun read(path: String): ImageBitmap? = runCatching { am?.open(path)?.use { BitmapFactory.decodeStream(it) } }.getOrNull()?.asImageBitmap()
    private fun load(path: String): ImageBitmap? = cache.get(path) ?: read(path)?.let { if (Hero.on && ("/you_" in path || "/youw_" in path)) own(it) else it }?.also { cache.put(path, it) }
    private var look = -1
    /** the hero's small pictures in the colours the player chose: blue is cloth, warm is skin, the sand between them the hijab */
    private fun own(i: ImageBitmap): ImageBitmap {
        val skin = Hero.tint(0, 0); val top = Hero.tint(1, 5); val scarf = Hero.tint(1, 6); val w = i.width; val h = i.height; val d = IntArray(w * h); val src = i.asAndroidBitmap(); src.getPixels(d, 0, w, 0, 0, w, h)
        for (k in d.indices) {
            val q = d[k]; val a = q ushr 24; if (a < 8) continue; val r = (q shr 16 and 255).toFloat(); val g = (q shr 8 and 255).toFloat(); val b = (q and 255).toFloat(); val l = .30f * r + .59f * g + .11f * b
            val t = if (b > r * 1.12f) top else if (r > b * 1.42f && r > 60) skin else if (Hero.woman && r > 90) scarf else continue
            fun c(x: Float, m: Float) = ((if (t[3] > .5f) l * m else x * m).toInt()).coerceIn(0, 255)
            d[k] = (a shl 24) or (c(r, t[0]) shl 16) or (c(g, t[1]) shl 8) or c(b, t[2])
        }
        return android.graphics.Bitmap.createBitmap(d, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    fun bg(name: String): ImageBitmap? = if (hasBg(name)) load("art/bg/$name.webp") else null
    /** The large painting of a place, for a phone that can't show the films. */
    fun large(name: String): ImageBitmap? = read("art/hqbg/$name.webp") ?: bg(name)

    /** An animation patch (closed eyes, open mouth) and where it sits on the sprite, in sprite pixels. */
    private fun overlay(name: String): Pair<ImageBitmap, IntArray>? {
        val at = overs[name] ?: return null
        return load("art/over/$name.webp")?.let { it to at }
    }
    fun blink(who: String, face: String) = overlay("${faceOf(who, face)}_blink")
    fun talk(who: String, face: String) = overlay("${faceOf(who, face)}_talk")

    private fun faceOf(person: String, face: String): String { val who = Hero.body(person); return if ("${who}_$face" in chars) "${who}_$face" else "${who}_neutral" }
    fun sprite(who: String, face: String): ImageBitmap? { if (look != Hero.version) { look = Hero.version; cache.evictAll() }; return faceOf(who, face).let { if (it in chars) load("art/chars/$it.webp") else null } }
}
