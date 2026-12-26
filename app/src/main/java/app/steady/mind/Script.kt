package app.steady.mind

import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- texts that depend on what you did before

/** A text shown only when all the conditions match the saved flags; no conditions = default. [acted]: the English of a translated text that says what somebody does: the actors follow it. */
data class Variant(val cond: Map<String, String>, val text: String, val fx: List<Cue> = emptyList(), val acted: String? = null)
/** A noise of the story (assets/sound/fx) and when it is heard: seconds into the shot, or, on a text, the letter it starts at. */
data class Cue(val name: String, val at: Float)

/** A condition: a flag value to match exactly, or a number test like ">=5" or "<=-2" (used for trust). */
fun condOk(have: String?, want: String): Boolean = when {
    '|' in want -> have != null && have in want.split('|')
    want.startsWith(">=") -> (have?.toFloatOrNull() ?: 0f) >= (want.drop(2).toFloatOrNull() ?: 0f)
    want.startsWith("<=") -> (have?.toFloatOrNull() ?: 0f) <= (want.drop(2).toFloatOrNull() ?: 0f)
    else -> have == want
}
fun condsOk(cond: Map<String, String>, flags: Map<String, String>) = cond.all { (k, x) -> condOk(flags[k], x) }

/** Index of the variant [pick] would choose. */
fun List<Variant>.pickIndex(flags: Map<String, String>): Int {
    val i = indexOfFirst { v -> v.cond.isNotEmpty() && condsOk(v.cond, flags) }
    if (i >= 0) return i
    val d = indexOfFirst { it.cond.isEmpty() }
    return if (d >= 0) d else lastIndex
}

/** Picks the first variant whose conditions all match; falls back to the first without conditions. */
fun List<Variant>.pick(flags: Map<String, String>): String =
    (firstOrNull { v -> v.cond.isNotEmpty() && condsOk(v.cond, flags) }
        ?: firstOrNull { it.cond.isEmpty() } ?: lastOrNull())?.text ?: ""

// ---------------------------------------------------------------- the shooting script (written in tools/film_*.py)

data class FChar(val who: String, val face: String, val x: Float?, val look: Int)
data class Insert(val kind: String, val title: String?, val lines: List<String>, val sub: String?, val max: Float)
/** One shot: who is in frame, how, for how long, and what is said over it. */
data class Shot(
    val shot: String, val bg: String, val chars: List<FChar>, val over: String?, val text: List<Variant>, val who: String?, val thought: Boolean,
    val grade: String, val tr: String, val panA: Float, val panB: Float, val zoomA: Float, val zoomB: Float,
    val score: String?, val sfx: String?, val secs: Float?, val card: String?, val insert: Insert?, val cond: Map<String, String>, val part: Int?,
    /** One of several versions of the story: play this shot only when the first condition that fits is number [version]. */
    val versions: List<Map<String, String>> = emptyList(), val version: Int = 0,
    /** What you did earlier that brought this scene about. */
    val because: String? = null,
    val fx: List<Cue> = emptyList(),
)
data class FilmScene(val bg: String, val grade: String, val weather: String?, val open: List<Shot>, val pre: List<Shot>, val outcomes: List<List<Shot>>)

object FilmParser {
    private fun arr(a: JSONArray?): List<JSONObject> = if (a == null) emptyList() else (0 until a.length()).map { a.getJSONObject(it) }
    private fun map(o: JSONObject?): Map<String, String> = o?.keys()?.asSequence()?.associateWith { o.getString(it) }.orEmpty()
    private fun cues(a: JSONArray?): List<Cue> = if (a == null) emptyList() else (0 until a.length()).map { i -> a.getJSONArray(i).let { Cue(it.getString(0), it.getDouble(1).toFloat()) } }
    private fun JSONObject.s(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    fun shot(o: JSONObject): Shot {
        val kind = o.getString("shot")
        val soft = kind == "medium" || kind == "close" || kind == "ots"
        fun pair(k: String, a: Float, b: Float) = o.optJSONArray(k)?.let { it.getDouble(0).toFloat() to it.getDouble(1).toFloat() } ?: (a to b)
        val pan = pair("pan", if (soft) .42f else .46f, if (soft) .5f else .54f)
        val zoom = pair("zoom", 1f, if (kind == "close") 1.05f else 1.06f)
        return Shot(
            kind, o.getString("bg"), arr(o.optJSONArray("chars")).map { FChar(it.getString("who"), it.getString("face"), if (it.has("x")) it.getDouble("x").toFloat() else null, it.optInt("look", 0)) },
            o.s("over"), arr(o.optJSONArray("text")).map { Variant(map(it.optJSONObject("if")), it.getString("text"), cues(it.optJSONArray("fx")), it.s("en")) }, o.s("who"), o.optBoolean("thought"),
            o.optString("grade", "day"), o.optString("tr", "cut"), pan.first, pan.second, zoom.first, zoom.second,
            o.s("score"), o.s("sfx"), if (o.has("secs")) o.getDouble("secs").toFloat() else null, o.s("card"),
            o.optJSONObject("insert")?.let { i -> Insert(i.getString("kind"), i.s("title"), i.getJSONArray("lines").let { l -> (0 until l.length()).map { l.getString(it) } }, i.s("sub"), i.optDouble("max", 0.0).toFloat()) },
            map(o.optJSONObject("if")), if (o.has("part")) o.getInt("part") else null,
            o.optJSONObject("case")?.let { c -> arr(c.getJSONArray("of")).map(::map) }.orEmpty(), o.optJSONObject("case")?.getInt("is") ?: 0, o.s("because"), cues(o.optJSONArray("fx")),
        )
    }
    fun scene(o: JSONObject) = FilmScene(
        o.getString("bg"), o.getString("grade"), o.s("weather"), arr(o.optJSONArray("open")).map(::shot), arr(o.optJSONArray("pre")).map(::shot),
        o.getJSONArray("outcomes").let { a -> (0 until a.length()).map { arr(a.getJSONArray(it)).map(::shot) } },
    )
    fun ending(o: JSONObject): List<Shot> = arr(o.optJSONArray("ending")).map(::shot)
}

internal fun shotOk(s: Shot, flags: Map<String, String>) = (s.versions.isEmpty() || s.versions.map { Variant(it, "") }.pickIndex(flags) == s.version) && s.cond.all { (k, v) -> if (v.startsWith("!")) flags[k] !in v.drop(1).split("|") else condOk(flags[k], v) }
