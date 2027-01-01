package app.steady.mind

import android.content.Context
import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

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
    private fun load(path: String): ImageBitmap? = cache.get(path) ?: read(path)?.also { cache.put(path, it) }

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

    private fun faceOf(person: String, face: String): String { val who = app.steady.data.Hero.body(person); return if ("${who}_$face" in chars) "${who}_$face" else "${who}_neutral" }
    fun sprite(who: String, face: String): ImageBitmap? = faceOf(who, face).let { if (it in chars) load("art/chars/$it.webp") else null }
}
