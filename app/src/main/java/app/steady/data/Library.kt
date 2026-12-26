package app.steady.data

import android.content.Context
import org.json.JSONObject

/** One card: an idea, the same action at three levels, a source, and maybe a real-life story. */
data class Lesson(
    val id: Int,
    val cat: String,
    val ev: String,
    val title: String,
    val idea: String,
    val levels: List<String>,
    val src: String,
    val story: String?,
    val url: String? = null,
    val storyUrl: String? = null,
    val case: String? = null,
    val caseUrl: String? = null,
    val voice: String? = null,
    val voiceUrl: String? = null,
    /** Deeper sections: heading and text. */
    val more: List<Pair<String, String>> = emptyList(),
    /** The one line to remember. */
    val keep: String? = null,
)

/** Category keys in display order, with their names. */
val CATEGORIES = linkedMapOf(
    "fear" to "How the fear works",
    "work" to "Meetings and work",
    "everyday" to "Everyday places",
    "criticism" to "Criticism and judgment",
    "failure" to "Failure and mistakes",
    "pressure" to "Steady under pressure",
    "authority" to "Authority and respect",
    "myths" to "Myths",
)

/** What each category level is called (levels are earned by logged actions only). */
val LEVEL_NAMES = mapOf(
    "fear" to listOf("Notices the loop", "Names the guess", "Tests the guess", "Drops the props", "Sees clearly"),
    "work" to listOf("Shows up", "Speaks first", "Speaks early", "Holds the room", "Leads the item"),
    "everyday" to listOf("Asks anyway", "Takes their time", "Chats easily", "Calls instead", "At ease anywhere"),
    "criticism" to listOf("Listens first", "Separates work from self", "Asks for feedback", "Holds a view", "Welcomes critique"),
    "failure" to listOf("Logs it honestly", "Owns a mistake", "Fails on purpose", "Bounces back", "Unafraid to try"),
    "pressure" to listOf("Feels the energy", "Uses the energy", "Steady breath", "Speaks through it", "Steady"),
    "authority" to listOf("Speaks plainly", "Keeps promises", "Brings numbers", "Disagrees well", "Trusted voice"),
    "myths" to listOf("Questions advice", "Checks the evidence", "Acts first", "Myth-proof", "Evidence-led"),
)

fun catName(cat: String) = CATEGORIES[cat] ?: cat

class Library(val lessons: List<Lesson>) {
    private val byId = lessons.associateBy { it.id }
    operator fun get(id: Int): Lesson? = byId[id]

    /** The order new cards arrive in: one from each category in turn, so the feed never repeats a theme. */
    val order: List<Lesson> = run {
        val groups = CATEGORIES.keys.map { c -> lessons.filter { it.cat == c } }
        val max = groups.maxOf { it.size }
        (0 until max).flatMap { i -> groups.mapNotNull { it.getOrNull(i) } }
    }

    companion object {
        fun load(ctx: Context): Library {
            if (app.steady.BuildConfig.GAME_ONLY) return Library(emptyList())
            val text = ctx.assets.open(Lang.file(ctx, "cards.json")).bufferedReader().use { it.readText() }
            val arr = JSONObject(text).getJSONArray("cards")
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Lesson(
                    id = o.getInt("id"),
                    cat = o.getString("cat"),
                    ev = o.getString("ev"),
                    title = o.getString("title"),
                    idea = o.getString("idea"),
                    levels = listOf(o.getString("l1"), o.getString("l2"), o.getString("l3")),
                    src = o.getString("src"),
                    story = if (o.isNull("story")) null else o.optString("story").ifBlank { null },
                    url = if (o.isNull("url")) null else o.optString("url").ifBlank { null },
                    storyUrl = if (o.isNull("storyUrl")) null else o.optString("storyUrl").ifBlank { null },
                    case = o.opt("case").let { if (it is String && it.isNotBlank()) it else null },
                    caseUrl = o.opt("caseUrl").let { if (it is String && it.isNotBlank()) it else null },
                    voice = o.opt("voice").let { if (it is String && it.isNotBlank()) it else null },
                    voiceUrl = o.opt("voiceUrl").let { if (it is String && it.isNotBlank()) it else null },
                    more = o.optJSONArray("more")?.let { a ->
                        (0 until a.length()).map { j -> a.getJSONArray(j).let { it.getString(0) to it.getString(1) } }
                    } ?: emptyList(),
                    keep = o.opt("keep").let { if (it is String && it.isNotBlank()) it else null },
                )
            }
            return Library(list)
        }
    }
}
