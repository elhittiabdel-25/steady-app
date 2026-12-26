package app.steady.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

const val OUT_YES = "Yes"
const val OUT_PARTLY = "Partly"
const val OUT_NO = "No"

val PLACES = listOf("Work", "Shop or pharmacy", "Social", "Phone", "Other")
val LANGS = listOf("My own language", "Another language")
val HELPED = listOf(
    "Spoke early", "Prepared one sentence", "Looked at faces", "Dropped a safety behavior",
    "Said \"I am excited\"", "Slow exhale", "Named the guess", "Asked a question",
)
val FEARS = listOf("Speaking in public", "Failing in public", "Being judged", "Being criticized")

val CHALLENGES = listOf(
    "Ask a stranger one question you'd normally avoid",
    "Speak in the first 10 minutes of three meetings",
    "Make one phone call instead of a message",
    "Ask one colleague for honest feedback",
    "Disagree politely once, with a reason",
    "Admit one small mistake out loud, with the fix",
    "Have a 2-minute chat with someone new",
    "Give one update with a number in it",
)

/** One logged action: what you did, where, and how it went against what you expected. */
data class LogEntry(
    val id: Long,
    val date: String,
    val cardId: Int,
    val level: Int,
    val what: String,
    val place: String,
    val lang: String,
    val outcome: String,
    val dreadBefore: Int,
    val dreadDuring: Int,
    val expected: Int,
    val actual: Int,
    val helped: List<String>,
    val notes: String,
    val challenge: Boolean,
) {
    val attempted get() = outcome != OUT_NO
    /** How much worse you expected it to go than it went (positive: the fear overestimated). */
    val gap get() = expected - actual
    val day: LocalDate get() = LocalDate.parse(date)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("date", date); put("cardId", cardId); put("level", level); put("what", what)
        put("place", place); put("lang", lang); put("outcome", outcome); put("dreadBefore", dreadBefore)
        put("dreadDuring", dreadDuring); put("expected", expected); put("actual", actual)
        put("helped", JSONArray(helped)); put("notes", notes); put("challenge", challenge)
    }

    companion object {
        fun from(o: JSONObject) = LogEntry(
            id = o.getLong("id"),
            date = o.getString("date"),
            cardId = o.optInt("cardId", 0),
            level = o.optInt("level", 1),
            what = o.optString("what", ""),
            place = o.optString("place", "Work"),
            lang = o.optString("lang", ""),
            outcome = o.optString("outcome", OUT_YES),
            dreadBefore = o.optInt("dreadBefore", 5),
            dreadDuring = o.optInt("dreadDuring", 5),
            expected = o.optInt("expected", 5),
            actual = o.optInt("actual", 5),
            helped = o.optJSONArray("helped")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
            notes = o.optString("notes", ""),
            challenge = o.optBoolean("challenge", false),
        )
    }
}

data class Streak(val days: Int, val passDays: Set<LocalDate>)

/** Everything kept on the phone (no account, no network): logs, started cards, ratings, today's plan. */
class Store(ctx: Context, private val lib: Library) {
    private val p = ctx.getSharedPreferences("steady", Context.MODE_PRIVATE)

    var logs by mutableStateOf(loadLogs())
        private set
    var started by mutableStateOf(csv("started"))
        private set
    /** The first page has been seen. Who used the app before it existed doesn't get it. */
    var welcomed by mutableStateOf(p.getBoolean("welcomed", false) || p.getBoolean("onboarded", false)); private set
    fun finishWelcome() { welcomed = true; p.edit().putBoolean("welcomed", true).apply() }
    var onboarded by mutableStateOf(p.getBoolean("onboarded", false))
        private set
    var remindersOn by mutableStateOf(p.getBoolean("remindersOn", true))
        private set
    /** Bumped on every change that the Today screen depends on. */
    var version by mutableStateOf(0)
        private set

    val firstDay: LocalDate = LocalDate.parse(p.getString("firstDay", null) ?: LocalDate.now().toString().also {
        p.edit().putString("firstDay", it).apply()
    })

    fun today(): LocalDate = LocalDate.now()
    fun dayNumber(): Long = ChronoUnit.DAYS.between(firstDay, today()) + 1

    // ---------- storage helpers ----------
    private fun csv(key: String): Set<Int> =
        (p.getString(key, "") ?: "").split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()

    private fun putCsv(key: String, s: Collection<Int>) = p.edit().putString(key, s.joinToString(",")).apply()

    private fun loadLogs(): List<LogEntry> {
        val arr = try { JSONArray(p.getString("logs", "[]")) } catch (_: Exception) { JSONArray() }
        return (0 until arr.length()).mapNotNull { i -> try { LogEntry.from(arr.getJSONObject(i)) } catch (_: Exception) { null } }
    }

    private fun bump() { version++ }

    // ---------- onboarding and settings ----------
    fun finishOnboarding(dread: Int, fears: List<Int>) {
        p.edit().putBoolean("onboarded", true).putInt("baselineDread", dread).apply()
        rateFears(fears)
        onboarded = true
    }

    val baselineDread: Int get() = p.getInt("baselineDread", -1)

    fun setReminders(on: Boolean) {
        p.edit().putBoolean("remindersOn", on).apply()
        remindersOn = on
    }

    // ---------- logs ----------
    fun addLog(e: LogEntry) {
        logs = logs + e
        val arr = JSONArray()
        logs.forEach { arr.put(it.toJson()) }
        p.edit().putString("logs", arr.toString()).apply()
        if (e.cardId > 0) start(e.cardId)
        bump()
    }

    fun log(id: Long): LogEntry? = logs.firstOrNull { it.id == id }

    // ---------- cards ----------
    fun start(cardId: Int) {
        if (cardId in started) return
        started = started + cardId
        putCsv("started", startedOrder() + cardId)
        bump()
    }

    /** Every card you're working on that still has levels left, in the order you started them. */
    fun active(): List<Lesson> = startedOrder().filter { levelOf(it) <= 3 }.mapNotNull { lib[it] }

    /** Stop practising a card for now. Its logs and level are kept. */
    fun pause(cardId: Int) {
        if (cardId !in started) return
        started = started - cardId
        putCsv("started", startedOrder() - cardId)
        bump()
    }

    private fun startedOrder(): List<Int> =
        (p.getString("started", "") ?: "").split(',').mapNotNull { it.trim().toIntOrNull() }

    /** The level to practise next on a card: 1 + successful logs on it, at most 3. 4 means all three levels done. */
    fun levelOf(cardId: Int): Int = 1 + logs.count { it.cardId == cardId && it.outcome == OUT_YES }.coerceAtMost(3)

    val seen: Set<Int> get() = csv("seen")
    fun markSeen(id: Int) { if (id !in seen) putCsv("seen", seen + id) }

    /** Today's new card: chosen once per day, in the library's interleaved order. */
    fun newCardToday(): Lesson {
        val key = "new_" + today()
        val saved = p.getInt(key, 0)
        lib[saved]?.let { return it }
        val seenNow = seen
        val next = lib.order.firstOrNull { it.id !in seenNow } ?: lib.order[(dayNumber() % lib.order.size).toInt()]
        p.edit().putInt(key, next.id).apply()
        putCsv("seen", seenNow + next.id)
        return next
    }

    /** A started card to practise again: not done in the last 2 days, levels left. */
    fun practiceToday(): Lesson? {
        val todayNew = newCardToday().id
        val t = today()
        return startedOrder().asSequence()
            .filter { it != todayNew && levelOf(it) <= 3 }
            .filter { id ->
                val last = logs.filter { it.cardId == id }.maxOfOrNull { it.day }
                last == null || ChronoUnit.DAYS.between(last, t) >= 2
            }
            .mapNotNull { lib[it] }
            .firstOrNull()
    }

    /** One of your own logs where the fear overestimated by 2 points or more, rotating day by day. */
    fun storyToday(): LogEntry? {
        val stories = logs.filter { it.gap >= 2 && it.day.isBefore(today()) }.sortedByDescending { it.gap }
        if (stories.isEmpty()) return null
        return stories[(dayNumber() % stories.size).toInt()]
    }

    fun stories(): List<LogEntry> = logs.filter { it.gap >= 2 }.sortedByDescending { it.id }

    // ---------- today's plan ----------
    private fun viewedKey() = "viewed_" + today()
    fun viewedToday(): Set<String> = (p.getString(viewedKey(), "") ?: "").split(',').filter { it.isNotBlank() }.toSet()
    fun markViewed(item: String) {
        val v = viewedToday() + item
        p.edit().putString(viewedKey(), v.joinToString(",")).apply()
        bump()
    }

    // ---------- streak and levels ----------
    fun loggedDays(): Set<LocalDate> = logs.filter { it.attempted }.map { it.day }.toSet()

    /** Days in a row with at least one attempted action. One missed day per week is bridged by the rest pass. */
    fun streak(): Streak {
        val days = loggedDays()
        var d = today()
        if (d !in days) d = d.minusDays(1)          // today isn't over yet
        var n = 0
        val passWeeks = mutableSetOf<String>()
        val passDays = mutableSetOf<LocalDate>()
        while (true) {
            if (d in days) {
                n++
                d = d.minusDays(1)
            } else {
                val wk = weekKey(d)
                if (n > 0 && wk !in passWeeks && d.minusDays(1) in days) {
                    passWeeks += wk
                    passDays += d
                    d = d.minusDays(1)
                } else break
            }
        }
        return Streak(n, passDays)
    }

    fun actionsIn(cat: String): Int = logs.count { it.attempted && lib[it.cardId]?.cat == cat }

    fun catLevel(cat: String): Int = (1 + actionsIn(cat) / 3).coerceAtMost(5)

    fun toNextLevel(cat: String): Int = if (catLevel(cat) >= 5) 0 else 3 - actionsIn(cat) % 3

    // ---------- weekly ----------
    fun weekKey(d: LocalDate): String = "${d.get(IsoFields.WEEK_BASED_YEAR)}-W${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}"

    fun challengeThisWeek(): String = CHALLENGES[today().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % CHALLENGES.size]

    fun challengeDone(): Boolean {
        val wk = weekKey(today())
        return logs.any { it.challenge && weekKey(it.day) == wk }
    }

    fun daysLeftInWeek(): Int = DayOfWeek.SUNDAY.value - today().dayOfWeek.value + 1

    /** Fear ratings, one set per week: four numbers 0-10 in [FEARS] order. */
    fun rateFears(values: List<Int>) {
        val all = fearHistoryJson()
        all.put(weekKey(today()), JSONArray(values))
        p.edit().putString("fears", all.toString()).apply()
        bump()
    }

    private fun fearHistoryJson(): JSONObject = try { JSONObject(p.getString("fears", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }

    /** (latest ratings, first ratings), or null before any rating. */
    fun fears(): Pair<List<Int>, List<Int>>? {
        val o = fearHistoryJson()
        val keys = o.keys().asSequence().toList().sortedWith(compareBy<String>({ it.substringBefore("-W").toInt() }, { it.substringAfter("-W").toInt() }))
        if (keys.isEmpty()) return null
        fun read(k: String) = o.getJSONArray(k).let { a -> List(a.length()) { a.getInt(it) } }
        return read(keys.last()) to read(keys.first())
    }

    fun fearsRatedThisWeek(): Boolean = fearHistoryJson().has(weekKey(today()))

    /** Average fear before, for each of the last [n] weeks (null: nothing logged that week). */
    fun weeklyDread(n: Int = 8): List<Pair<String, Float?>> {
        val t = today()
        return (n - 1 downTo 0).map { back ->
            val d = t.minusWeeks(back.toLong())
            val wk = weekKey(d)
            val vals = logs.filter { weekKey(it.day) == wk }.map { it.dreadBefore }
            ("W" + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)) to (if (vals.isEmpty()) null else vals.average().toFloat())
        }
    }
}
