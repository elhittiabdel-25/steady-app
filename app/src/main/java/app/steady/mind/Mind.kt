package app.steady.mind

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.steady.data.Lesson
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.stream.Collectors

// ---------------------------------------------------------------- the episode model (loaded from assets/mind/*.json)

data class CharSpot(val who: String, val x: Float, val face: String, val look: Float)
data class Say(val who: String, val text: String)
data class ComicFrame(val bg: String, val chars: List<CharSpot>, val caption: String?, val say: Say?, val props: List<String>)
data class Option(
    val text: String, val tag: String, val set: Map<String, String>, val stats: Map<String, Float>,
    val note: String?, val panel: ComicFrame?, val outcome: List<Variant>,
    /** How this choice changes what people close to you think of you. */
    val trust: Map<String, Float> = emptyMap(),
    /** An option you have to earn: shown locked, with [lock] saying what was missing, unless these conditions hold. */
    val needs: Map<String, String> = emptyMap(), val lock: String? = null,
)
data class Bar(val a: String, val av: Float, val b: String, val bv: Float, val max: Float)
data class Debrief(val bias: String, val title: String, val body: String, val research: String, val better: String, val bar: Bar?)
/** A timed choice: when the time runs out, option [default] is chosen for you. */
data class Timer(val seconds: Int, val default: Int, val note: String?)
/** A small dialogue moment before the main choice: someone says a line, you pick a reply, they answer. */
data class Reply(val text: String, val answer: String?, val face: String?, val set: Map<String, String>, val stats: Map<String, Float>, val trust: Map<String, Float> = emptyMap())
data class Beat(val who: String, val line: List<Variant>, val replies: List<Reply>)
data class MScene(
    val id: String, val panels: List<ComicFrame>, val text: List<Variant>, val prompt: String, val options: List<Option>,
    val debrief: Debrief, val next: String?, val timer: Timer? = null, val talk: List<Beat> = emptyList(),
    /** Conditions for this scene to happen at all (e.g. "trust:salma" to ">=5"); otherwise it's skipped. */
    val needs: Map<String, String> = emptyMap(),
    /** A scene caused by something you did earlier: no trap, no debrief. [because] says what caused it. */
    val echo: Boolean = false, val because: String? = null,
    /** A playable moment before the choice. */
    val game: Game? = null,
    /** The shooting script, when this episode plays as a full-screen film. */
    val film: FilmScene? = null,
)
data class EndPart(val title: String, val text: List<Variant>)
data class StatDef(val key: String, val name: String, val start: Float)
data class QuizQ(val q: String, val options: List<String>, val answer: Int, val why: String)
data class Episode(
    val id: String, val season: Int, val number: Int, val topic: String, val title: String, val intro: String,
    val stats: List<StatDef>, val scenes: List<MScene>, val ending: List<EndPart>, val teaser: String?,
    val cards: List<Lesson>, val quiz: List<QuizQ>,
    /** Debriefs are held back until the end of the episode. */
    val debriefAtEnd: Boolean = false,
    /** The last episode of a season: shows a season recap. */
    val finale: Boolean = false,
    /** The closing montage of a film episode; empty for the others. */
    val filmEnding: List<Shot> = emptyList(),
)

object Episodes {
    fun loadAll(ctx: Context): List<Episode> {
        val names = ctx.assets.list("mind").orEmpty().filter { it.endsWith(".json") }.sorted()
        // read by all the cores of the phone at once: the app opens sooner
        return names.parallelStream().map<Episode?> { n ->
            runCatching { parse(JSONObject(ctx.assets.open(app.steady.data.Lang.file(ctx, "mind/$n")).bufferedReader().use { it.readText() })) }.getOrNull()
        }.collect(Collectors.toList()).filterNotNull().sortedWith(compareBy({ it.season }, { it.number }))
    }

    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.strMap(k: String): Map<String, String> = optJSONObject(k)?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } } ?: emptyMap()
    private fun JSONObject.numMap(k: String): Map<String, Float> = optJSONObject(k)?.let { o -> o.keys().asSequence().associateWith { o.getDouble(it).toFloat() } } ?: emptyMap()
    private fun <T> JSONArray?.map(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    private fun panel(o: JSONObject) = ComicFrame(
        bg = o.getString("bg"),
        chars = o.optJSONArray("chars").map { CharSpot(it.getString("who"), it.getDouble("x").toFloat(), it.optString("face", "neutral"), it.optDouble("look", 0.0).toFloat()) },
        caption = o.str("caption"),
        say = o.optJSONObject("say")?.let { Say(it.getString("who"), it.getString("text")) },
        props = o.optJSONArray("props")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
    )

    private fun strs(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }
    private fun game(o: JSONObject): Game? {
        val b = GameBase(o.getString("title"), o.getString("intro"), o.getString("win"), o.getString("lose"), o.optString("stat"))
        return when (o.getString("type")) {
            "sort" -> SortGame(b, o.getString("left"), o.getString("right"), o.optJSONArray("items").map { it.getString("text") to it.getInt("side") }, o.optInt("seconds", 24))
            "search" -> SearchGame(b, o.getString("bg"), o.getInt("looks"), o.optJSONArray("spots").map { Spot(it.getDouble("x").toFloat(), it.getDouble("y").toFloat(), it.getString("name"), it.getString("clue"), it.getBoolean("good")) })
            "catch" -> CatchGame(b, o.getString("who"), o.getString("face"), o.getString("fact"), strs(o.optJSONArray("lines")), o.getInt("wrong"))
            "chat" -> ChatGame(b, o.getString("who"), o.optJSONArray("steps").map { st -> ChatStep(strs(st.optJSONArray("msgs")), st.optJSONArray("replies").map { ChatReply(it.getString("text"), it.getBoolean("good"), it.getString("answer")) }) }, o.optBoolean("phone"))
            "steady" -> SteadyGame(b, o.getInt("rounds"))
            "gauge" -> GaugeGame(b, o.getString("q"), o.getInt("min"), o.getInt("max"), o.getInt("answer"), o.getInt("tol"), o.getString("unit"))
            else -> null
        }
    }

    private fun variants(a: JSONArray?) = a.map { Variant(it.strMap("if"), it.getString("text")) }

    private fun parse(o: JSONObject): Episode = Episode(
        id = o.getString("id"), season = o.getInt("season"), number = o.getInt("number"),
        topic = o.getString("topic"), title = o.getString("title"), intro = o.getString("intro"),
        stats = o.optJSONArray("stats").map { StatDef(it.getString("key"), it.getString("name"), it.getDouble("start").toFloat()) },
        scenes = o.getJSONArray("scenes").map { s ->
            val c = s.getJSONObject("choice")
            val d = s.optJSONObject("debrief") ?: JSONObject()
            MScene(
                id = s.getString("id"),
                panels = s.optJSONArray("panels").map { panel(it) },
                text = variants(s.optJSONArray("text")),
                prompt = c.getString("prompt"),
                options = c.getJSONArray("options").map { op ->
                    Option(
                        text = op.getString("text"), tag = op.optString("tag", "mixed"),
                        set = op.strMap("set"), stats = op.numMap("stats"), note = op.str("note"),
                        panel = op.optJSONObject("panel")?.let { panel(it) },
                        outcome = variants(op.optJSONArray("outcome")),
                        trust = op.numMap("trust"), needs = op.strMap("needs"), lock = op.str("lock"),
                    )
                },
                debrief = Debrief(
                    d.optString("bias"), d.optString("title"), d.optString("body"), d.optString("research"), d.optString("better"),
                    d.optJSONObject("bar")?.let { b -> Bar(b.getString("a"), b.getDouble("av").toFloat(), b.getString("b"), b.getDouble("bv").toFloat(), b.getDouble("max").toFloat()) },
                ),
                next = s.str("next"),
                timer = c.optJSONObject("timer")?.let { t -> Timer(t.getInt("seconds"), t.getInt("default"), t.str("note")) },
                needs = s.strMap("needs"),
                echo = s.optBoolean("echo"), because = s.str("because"), game = s.optJSONObject("game")?.let { game(it) }, film = s.optJSONObject("film")?.let { FilmParser.scene(it) },
                talk = s.optJSONArray("talk").map { b ->
                    Beat(
                        b.getString("who"), variants(b.optJSONArray("line")),
                        b.optJSONArray("replies").map { r -> Reply(r.getString("text"), r.str("answer"), r.str("face"), r.strMap("set"), r.numMap("stats"), r.numMap("trust")) },
                    )
                },
            )
        },
        ending = o.optJSONArray("ending").map { EndPart(it.getString("title"), variants(it.optJSONArray("text"))) },
        teaser = o.str("teaser"),
        cards = o.optJSONArray("cards").map { c ->
            Lesson(
                id = c.getInt("id"), cat = "mind", ev = c.getString("ev"), title = c.getString("title"), idea = c.getString("idea"),
                levels = emptyList(), src = c.optString("src"), story = null, url = c.str("url"),
                more = c.optJSONArray("more")?.let { a -> (0 until a.length()).map { j -> a.getJSONArray(j).let { it.getString(0) to it.getString(1) } } } ?: emptyList(),
                keep = c.str("keep"),
            )
        },
        quiz = o.optJSONArray("quiz").map { q ->
            QuizQ(q.getString("q"), q.getJSONArray("options").let { a -> (0 until a.length()).map { a.getString(it) } }, q.getInt("answer"), q.getString("why"))
        },
        debriefAtEnd = o.optBoolean("debriefAtEnd", false),
        finale = o.optBoolean("finale", false),
        filmEnding = o.optJSONObject("film")?.let { FilmParser.ending(it) }.orEmpty(),
    )
}

// ---------------------------------------------------------------- what's saved on the phone

/** One decision you made: which episode and scene, which option, and whether you resisted the bias. */
data class Pick(val ep: String, val scene: String, val option: Int, val tag: String, val bias: String, val biasTitle: String)

class MindStore(private val ctx: Context, val episodes: List<Episode>) {
    private val p = ctx.getSharedPreferences("mind", Context.MODE_PRIVATE)

    /** Bumped on every change, so screens recompose. */
    var version by mutableIntStateOf(0)
        private set
    /** Which space is open: "steady" or "mind". */
    var mode by mutableStateOf(p.getString("mode", null) ?: if (ctx.getSharedPreferences("steady", Context.MODE_PRIVATE).getBoolean("onboarded", false)) "steady" else "mind")
        private set

    fun switchTo(m: String) { mode = m; p.edit().putString("mode", m).apply() }

    private fun bump() { version++ }

    // flags carried across the whole story, plus each relationship as "trust:<who>"
    val flags: Map<String, String> get() =
        obj("flags").let { o -> o.keys().asSequence().associateWith { o.getString(it) } } +
            People.all.associate { "trust:${it.who}" to trust(it.who).toInt().toString() } + pickFlags()

    /** Every past decision as "episode/scene" to the option you took, so a much later scene can depend on it. */
    private fun pickFlags(): Map<String, String> = buildMap {
        val all = obj("picks")
        all.keys().forEach { ep -> all.optJSONObject(ep)?.let { o -> o.keys().forEach { sc -> put("$ep/$sc", o.optJSONObject(sc)?.optInt("o", -1).toString()) } } }
    }
    fun open(o: Option): Boolean = o.needs.isEmpty() || condsOk(o.needs, flags)

    /**
     * What someone close to you thinks of you: the sum of every choice and reply they'll remember,
     * computed from your saved decisions like the stats, so replays stay consistent.
     */
    fun trust(who: String): Float {
        val picks = obj("picks"); val talk = obj("talk")
        var v = 0f
        episodes.forEach { e ->
            val o = picks.optJSONObject(e.id)
            val t = talk.optJSONObject(e.id)
            e.scenes.forEach { s ->
                o?.optJSONObject(s.id)?.let { pk -> s.options.getOrNull(pk.optInt("o", -1))?.trust?.get(who)?.let { v += it } }
                if (t != null) s.talk.forEachIndexed { i, b -> b.replies.getOrNull(t.optInt("${s.id}#$i", -1))?.trust?.get(who)?.let { v += it } }
            }
        }
        return v
    }

    /** Moments a person remembers, newest episodes first: (episode, what you did, change). */
    fun trustMoments(who: String): List<Triple<Episode, String, Float>> {
        val picks = obj("picks"); val talk = obj("talk")
        val out = mutableListOf<Triple<Episode, String, Float>>()
        episodes.forEach { e ->
            val o = picks.optJSONObject(e.id); val t = talk.optJSONObject(e.id)
            e.scenes.forEach { s ->
                if (t != null) s.talk.forEachIndexed { i, b -> b.replies.getOrNull(t.optInt("${s.id}#$i", -1))?.let { r -> r.trust[who]?.let { out += Triple(e, r.text, it) } } }
                o?.optJSONObject(s.id)?.let { pk -> s.options.getOrNull(pk.optInt("o", -1))?.let { op -> op.trust[who]?.let { out += Triple(e, op.text, it) } } }
            }
        }
        return out.reversed()
    }

    /** Whether a scene happens, given its conditions (some only exist if someone trusts you enough). */
    fun sceneOk(e: Episode, i: Int): Boolean = e.scenes.getOrNull(i)?.let { condsOk(it.needs, flags) } ?: false
    /** The next scene that happens after [from], or null at the end of the episode. */
    fun nextScene(e: Episode, from: Int): Int? = ((from + 1)..e.scenes.lastIndex).firstOrNull { sceneOk(e, it) }
    /** The first scene that happens. */
    fun firstScene(e: Episode): Int = e.scenes.indices.firstOrNull { sceneOk(e, it) } ?: 0

    // playable moments: 1 won, 0 lost, missing = not played or skipped
    fun gameResult(ep: String, scene: String): Int = obj("games").optJSONObject(ep)?.optInt(scene, -1) ?: -1
    fun saveGame(e: Episode, scene: String, won: Boolean) {
        val g = obj("games"); val o = g.optJSONObject(e.id) ?: JSONObject()
        o.put(scene, if (won) 1 else 0); g.put(e.id, o); putObj("games", g); bump()
    }
    private fun gameDelta(e: Episode, key: String): Float {
        val g = obj("games").optJSONObject(e.id) ?: return 0f
        return e.scenes.count { it.game?.base?.stat == key && g.optInt(it.id, 0) == 1 } * 0.5f
    }
    /** the walks of the public game, by "episode/scene" */
    val missions: Map<String, Mission> by lazy { Missions.load(ctx) }
    fun mission(e: Episode, scene: Int): Mission? = if (missions.isEmpty()) null else e.scenes.getOrNull(scene)?.let { missions["${e.id}/${it.id}"] }
    /** how a walk ended: 1 everything found, 0 not everything, -1 not walked */
    fun walked(e: Episode, scene: String): Int = obj("walks").optInt("${e.id}/$scene", -1)
    fun saveWalk(e: Episode, scene: String, all: Boolean) { val w = obj("walks"); w.put("${e.id}/$scene", if (all) 1 else 0); putObj("walks", w); bump() }
    fun walksDone(): Int = obj("walks").let { w -> w.keys().asSequence().count { w.optInt(it) == 1 } }
    fun gamesWon(): Int = obj("games").let { g -> g.keys().asSequence().sumOf { ep -> g.getJSONObject(ep).let { o -> o.keys().asSequence().count { o.optInt(it) == 1 } } } }
    fun echoesLived(): Int = allPicks().count { p -> episode(p.ep)?.scenes?.firstOrNull { it.id == p.scene }?.echo == true }
    fun earnedUsed(): Int = allPicks().count { p -> episode(p.ep)?.scenes?.firstOrNull { it.id == p.scene }?.options?.getOrNull(p.option)?.needs?.isNotEmpty() == true }

    /** How much this episode's choices changed a stat. */
    fun statDelta(e: Episode, key: String): Float {
        val o = obj("picks").optJSONObject(e.id)
        val main = if (o == null) 0f else e.scenes.sumOf { s -> (o.optJSONObject(s.id)?.let { pk -> s.options.getOrNull(pk.optInt("o", -1))?.stats?.get(key) } ?: 0f).toDouble() }.toFloat()
        return main + talkDelta(e, key) + gameDelta(e, key)
    }

    private fun talkDelta(e: Episode, key: String): Float {
        val t = obj("talk").optJSONObject(e.id) ?: return 0f
        var v = 0f
        e.scenes.forEach { s -> s.talk.forEachIndexed { i, b -> b.replies.getOrNull(t.optInt("${s.id}#$i", -1))?.stats?.get(key)?.let { v += it } } }
        return v
    }

    /** Which reply you chose in a dialogue moment, or -1. */
    fun replyOf(e: Episode, sceneIdx: Int, beat: Int): Int =
        obj("talk").optJSONObject(e.id)?.optInt("${e.scenes[sceneIdx].id}#$beat", -1) ?: -1

    fun reply(e: Episode, sceneIdx: Int, beat: Int, idx: Int) {
        val s = e.scenes[sceneIdx]
        val r = s.talk[beat].replies[idx]
        val fl = obj("flags"); r.set.forEach { (k, v) -> fl.put(k, v) }; putObj("flags", fl)
        val t = obj("talk"); val o = t.optJSONObject(e.id) ?: JSONObject()
        o.put("${s.id}#$beat", idx); t.put(e.id, o); putObj("talk", t)
        bump()
    }

    /**
     * A stat is its starting value (from the first episode that defines it) plus the effect of every choice
     * you've made in the story so far, so it carries from episode to episode and replays stay consistent.
     */
    fun stat(key: String): Float {
        val start = episodes.flatMap { it.stats }.firstOrNull { it.key == key }?.start ?: 0f
        val all = obj("picks")
        var v = start
        episodes.forEach { e ->
            val o = all.optJSONObject(e.id) ?: return@forEach
            e.scenes.forEach { s ->
                val pk = o.optJSONObject(s.id) ?: return@forEach
                s.options.getOrNull(pk.optInt("o", -1))?.stats?.get(key)?.let { v += it }
            }
        }
        episodes.forEach { e -> v += talkDelta(e, key) + gameDelta(e, key) }
        return v
    }

    private fun obj(k: String) = runCatching { JSONObject(p.getString(k, "{}") ?: "{}") }.getOrDefault(JSONObject())
    private fun putObj(k: String, o: JSONObject) { p.edit().putString(k, o.toString()).apply() }

    fun episode(id: String) = episodes.firstOrNull { it.id == id }
    fun card(id: Int) = episodes.flatMap { it.cards }.firstOrNull { it.id == id }

    // progress
    fun sceneIndex(ep: String): Int = obj("scene").optInt(ep, 0)
    fun isDone(ep: String): Boolean = obj("done").has(ep)
    fun started(ep: String): Boolean = obj("scene").has(ep)

    /** Starts (or restarts) an episode: resets its own choices and stats, keeps the other episodes'. */
    fun begin(e: Episode) {
        orderKey = ""
        val sc = obj("scene"); sc.put(e.id, 0); putObj("scene", sc)
        val gm = obj("games"); gm.remove(e.id); putObj("games", gm)
        val wk = obj("walks"); e.scenes.forEach { wk.remove("${e.id}/${it.id}") }; putObj("walks", wk)
        val fl = obj("flags")
        e.scenes.flatMap { s -> s.options.flatMap { it.set.keys } + s.talk.flatMap { b -> b.replies.flatMap { it.set.keys } } }.forEach { fl.remove(it) }
        putObj("flags", fl)
        val picks = obj("picks"); picks.remove(e.id); putObj("picks", picks)
        val talk = obj("talk"); talk.remove(e.id); putObj("talk", talk)
        if (isDone(e.id)) { val r = obj("replays"); r.put(e.id, r.optInt(e.id, 0) + 1); putObj("replays", r) }
        bump()
    }

    /** Applies a choice: sets the story flags, changes the stats, records the decision. */
    fun choose(e: Episode, sceneIdx: Int, optionIdx: Int) {
        val s = e.scenes[sceneIdx]
        val o = s.options[optionIdx]
        val fl = obj("flags"); o.set.forEach { (k, v) -> fl.put(k, v) }; putObj("flags", fl)
        val picks = obj("picks")
        val list = picks.optJSONObject(e.id) ?: JSONObject()
        list.put(s.id, JSONObject().put("o", optionIdx).put("tag", o.tag).put("bias", s.debrief.bias).put("title", s.debrief.title))
        picks.put(e.id, list); putObj("picks", picks)
        bump()
    }

    fun advance(e: Episode, toIdx: Int) {
        val sc = obj("scene"); sc.put(e.id, toIdx); putObj("scene", sc); bump()
    }

    /** Finishing an episode unlocks its idea cards and schedules its quiz three days later. */
    fun finish(e: Episode) {
        val d = obj("done"); d.put(e.id, LocalDate.now().toString()); putObj("done", d)
        val fl = flags
        val found = obj("endings"); val list = found.optJSONObject(e.id) ?: JSONObject()
        e.ending.forEachIndexed { i, part -> list.put("$i:${part.text.pickIndex(fl)}", true) }
        found.put(e.id, list); putObj("endings", found)
        val q = obj("quizDue"); if (!q.has(e.id)) { q.put(e.id, LocalDate.now().plusDays(3).toString()); putObj("quizDue", q) }
        bump()
    }

    /** Different ending lines you've seen in an episode, out of all its possible ones. */
    fun endingsFound(e: Episode): Int = obj("endings").optJSONObject(e.id)?.length() ?: 0
    fun endingsTotal(e: Episode): Int = e.ending.sumOf { it.text.size }
    fun replays(): Int = obj("replays").let { o -> o.keys().asSequence().sumOf { o.optInt(it) } }

    /** The episode just before this one, if you've finished it: used for "Previously". */
    fun previous(e: Episode): Episode? {
        val i = episodes.indexOf(e)
        return episodes.getOrNull(i - 1)?.takeIf { isDone(it.id) }
    }

    // ---------------------------------------------------------------- case of the day
    fun caseDoneToday(): Boolean = p.getString("caseDay", "") == LocalDate.now().toString()
    val caseStreak: Int get() {
        val last = p.getString("caseDay", "")?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: return 0
        return if (last.isBefore(LocalDate.now().minusDays(1))) 0 else p.getInt("caseStreak", 0)
    }
    val caseCorrect: Int get() = p.getInt("caseCorrect", 0)
    val caseTotal: Int get() = p.getInt("caseTotal", 0)
    fun recordCase(daily: Boolean, correct: Boolean) {
        val ed = p.edit()
        ed.putInt("caseTotal", caseTotal + 1)
        if (correct) ed.putInt("caseCorrect", caseCorrect + 1)
        if (daily && !caseDoneToday()) {
            val yesterday = p.getString("caseDay", "") == LocalDate.now().minusDays(1).toString()
            ed.putInt("caseStreak", if (yesterday) p.getInt("caseStreak", 0) + 1 else 1)
            ed.putString("caseDay", LocalDate.now().toString())
            ed.putInt("caseBest", maxOf(p.getInt("caseBest", 0), if (yesterday) p.getInt("caseStreak", 0) + 1 else 1))
        }
        ed.apply(); bump()
    }
    val caseBest: Int get() = p.getInt("caseBest", 0)

    // ---------------------------------------------------------------- achievements
    fun quizBestCount(): Int = obj("quizScore").let { o -> o.keys().asSequence().count { k -> o.optInt(k) >= (episode(k)?.quiz?.size ?: 99) } }
    /** Achievements you've already been shown, so new ones can be announced once. */
    fun seenAchievements(): Set<String> = p.getStringSet("achSeen", emptySet()).orEmpty()
    fun markAchievements(ids: Set<String>) { p.edit().putStringSet("achSeen", seenAchievements() + ids).apply() }

    /** The traps you met. Scenes caused by earlier choices aren't traps, so they're left out. */
    fun picks(): List<Pick> = allPicks().filter { it.tag != "open" }
    fun allPicks(): List<Pick> {
        val all = obj("picks")
        return all.keys().asSequence().flatMap { ep ->
            val o = all.getJSONObject(ep)
            o.keys().asSequence().map { sc -> val x = o.getJSONObject(sc); Pick(ep, sc, x.optInt("o"), x.optString("tag"), x.optString("bias"), episode(ep)?.scenes?.firstOrNull { it.id == sc }?.debrief?.title?.ifEmpty { null } ?: x.optString("title")) }
        }.toList()
    }

    // quiz
    fun quizDue(ep: String): LocalDate? = obj("quizDue").optString(ep, "").takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
    fun quizReady(ep: String): Boolean = quizDue(ep)?.let { !it.isAfter(LocalDate.now()) } ?: false
    fun quizScore(ep: String): Int? = obj("quizScore").optInt(ep, -1).takeIf { it >= 0 }
    fun saveQuiz(ep: String, score: Int) {
        val s = obj("quizScore"); s.put(ep, score); putObj("quizScore", s)
        // bring it back again in a week: spaced recall
        val q = obj("quizDue"); q.put(ep, LocalDate.now().plusDays(7).toString()); putObj("quizDue", q)
        bump()
    }
    /** Lets you take the quiz now instead of waiting. */
    fun quizNow(ep: String) { val q = obj("quizDue"); q.put(ep, LocalDate.now().toString()); putObj("quizDue", q); bump() }

    /** Read episodes aloud automatically (you can pause). On by default. */
    var autoNarrate by mutableStateOf(p.getBoolean("autoNarrate", true))
        private set
    fun setAutoRead(on: Boolean) { autoNarrate = on; p.edit().putBoolean("autoNarrate", on).apply() }

    /** The characters speak their lines (recorded voices), also when the story itself isn't read. On by default. */
    var actors by mutableStateOf(p.getBoolean("actors", true))
        private set
    fun switchActors(on: Boolean) { actors = on; p.edit().putBoolean("actors", on).apply() }

    /** Sound effects and vibration in episodes. On by default. */
    var effects by mutableStateOf(p.getBoolean("effects", true))
        private set
    fun switchEffects(on: Boolean) { effects = on; p.edit().putBoolean("effects", on).apply() }
    private val sfx = Sfx(ctx)
    val foley = Foley(ctx)

    /** Background sound in episodes: the place's ambience during the story, soft music for debriefs. On by default. */
    var ambient by mutableStateOf(p.getBoolean("ambient", true))
        private set
    fun switchAmbient(on: Boolean) { ambient = on; p.edit().putBoolean("ambient", on).apply(); if (!on) ambience.stop() }
    val ambience = Ambience(ctx)
    /** The music of film episodes, on top of the place's own sound. */
    val score = Ambience(ctx)
    private var orderKey = ""
    private var orderNow: List<Int> = emptyList()
    /** The options of a scene in a random order that stays put while you're deciding; earned ones last. */
    fun orderOf(e: Episode, scene: Int): List<Int> {
        val o = e.scenes[scene].options; val k = "${e.id}/$scene"
        if (k != orderKey || orderNow.size != o.size) { orderKey = k; orderNow = o.indices.filter { o[it].needs.isEmpty() }.shuffled() + o.indices.filter { o[it].needs.isNotEmpty() } }
        return orderNow
    }
    /** Start the right loop for this moment of the episode (or keep the current one when the scene is only a phone screen). */
    fun backdrop(e: Episode, sceneIdx: Int, phase: String) {
        if (!ambient) { ambience.stop(); return }
        if (phase == "debrief" || phase == "ending") { ambience.play("score_think", 0.22f); return }
        val bg = e.scenes.getOrNull(sceneIdx)?.panels?.lastOrNull { it.bg != "phone" }?.bg ?: return
        ambience.play(Ambience.forPlace(bg), 0.40f)
    }

    /** The episodes as 3D films, and painted pictures everywhere else; off: panels drawn in code. */
    var painted by mutableStateOf(p.getBoolean("painted", true))
        private set
    fun switchPainted(on: Boolean) { painted = on; p.edit().putBoolean("painted", on).apply() }
    fun paintedFor(e: Episode) = painted

    /** Hard mode: every choice is timed, and running out of time picks the biased option. */
    var hard by mutableStateOf(p.getBoolean("hard", false))
        private set
    fun switchHard(on: Boolean) { hard = on; p.edit().putBoolean("hard", on).apply() }
    private val quick get() = if (app.steady.data.Hero.on) app.steady.data.Hero.pace == 2 else hard
    fun timerFor(s: MScene): Timer? = when {
        app.steady.data.Hero.on && app.steady.data.Hero.pace == 0 -> null
        !quick -> s.timer
        s.timer != null -> s.timer.copy(seconds = maxOf(5, s.timer.seconds * 2 / 3))
        else -> Timer(15, s.options.indexOfFirst { it.tag == "fell" }.coerceAtLeast(0), "Too slow. The bias chose for you.")
    }

    /** Whether you've seen this ending line (part [part], variant [variant]) of an episode. */
    fun endingFound(e: Episode, part: Int, variant: Int): Boolean = obj("endings").optJSONObject(e.id)?.has("$part:$variant") ?: false
    fun sound(name: String, volume: Float = 0.8f) { if (effects) sfx.play(name, volume) }
    /** A noise of the story itself. */
    fun noise(name: String) { if (effects) foley.play(name, .8f) }
}
