package app.steady.data

import android.content.Context
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * The language of the app. The screens are written in English; in Arabic every text passes through [t], which looks it up in assets/ar/words.json
 * (made by tools/arabic/texts.py from words.txt). The stories and cards have files of their own (assets/ar/...), with the same ids, so progress is shared.
 * Numbers stay as they are: "Card 3 of 60" is looked up as "Card # of #".
 */
object Lang {
    @Volatile var ar = false; private set
    private var words: Map<String, String> = emptyMap()
    /** the same, by capital letters: headings are often written that way */
    private var loud: Map<String, String> = emptyMap()
    /** texts with something inserted: "Voice for *" */
    private var open: List<Pair<Regex, String>> = emptyList()
    private val known = ConcurrentHashMap<String, String>()
    /** the hero has another name: the texts are made again */
    fun forget() = known.clear()
    private val number = Regex("\\d+(?:[.,:]\\d+)*")
    private val latin = Regex("[A-Za-z]")
    private val arabic = Regex("[\\u0621-\\u064A]")
    /** the language of the phone itself */
    private val phone = Locale.getDefault().language

    /** for the names of days and months */
    val locale: Locale get() = if (ar) Locale("ar") else Locale.ENGLISH
    val comma get() = if (ar) "، " else ", "

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("steady", Context.MODE_PRIVATE)
    fun choose(ctx: Context, arabic: Boolean) { prefs(ctx).edit().putString("lang", if (arabic) "ar" else "en").apply(); start(ctx) }

    /** Before anything is read or shown. */
    fun start(ctx: Context) {
        Hero.start(ctx)
        val want = (prefs(ctx).getString("lang", null) ?: phone) == "ar"
        Locale.setDefault(Locale.US) // numbers are written 0123456789 on every phone
        if (want && words.isEmpty()) runCatching {
            val o = JSONObject(ctx.assets.open("ar/words.json").bufferedReader().use { it.readText() }); val m = HashMap<String, String>(); for (k in o.keys()) m[k] = o.getString(k)
            words = m; loud = m.entries.associate { it.key.uppercase() to it.value }
            open = m.entries.filter { '*' in it.key }.sortedByDescending { it.key.length }.map { (k, v) -> Regex(k.split('*').joinToString("(.+)") { Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL) to v }
        }
        ar = want && words.isNotEmpty(); known.clear()
        // the public game: its own English (other names, dirhams), and what is said differently to a woman
        if (Hero.on) {
            fun add(f: String, to: HashMap<String, String>) = runCatching { val o = JSONObject(ctx.assets.open(f).bufferedReader().use { it.readText() }); for (k in o.keys()) to[k] = o.getString(k) }
            val m = HashMap<String, String>(); if (!ar) add("en.json", m) else add("ar/words.json", m); if (Hero.woman) add(if (ar) "w/ar/words.json" else "w/en.json", m)
            if (ar) { words = m; loud = m.entries.associate { it.key.uppercase() to it.value } } else english = m + m.entries.associate { it.key.uppercase() to it.value.uppercase() }
        }
    }
    private var english: Map<String, String> = emptyMap()
    private val euros = Regex("€\\s?(\\d[\\d,.]*\\d|\\d)(k?)")
    /** the public story is told in dirhams, also where the drawing says euros */
    private fun dirhams(s: String) = if ('€' !in s || !ar && !Hero.on) s else euros.replace(s) { m -> val x = (m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@replace m.value) * 4 * (if (m.groupValues[2] == "k") 1000 else 1); String.format(Locale.ENGLISH, "%,.0f", x) + (if (ar) " درهم" else " dirhams") }

    /** The file of a text or a recording in the language of the app. */
    fun file(ctx: Context, name: String): String {
        fun there(f: String) = runCatching { ctx.assets.open(f).close(); true }.getOrDefault(false)
        if (Hero.woman) (if (ar) "w/ar/$name" else "w/$name").let { if (there(it)) return it }
        return if (ar && there("ar/$name")) "ar/$name" else name
    }

    /** A text of the interface in the language of the app. */
    fun t(s: String): String {
        if (!ar) { if (!Hero.on || s.isEmpty()) return s; known[s]?.let { return it }; if (known.size > 4000) known.clear(); return (Hero.named(dirhams(english[s] ?: number.replace(s, "#").let { k -> if (k == s) null else english[k]?.let { v -> fill(v, number.findAll(s).map { it.value }.toList()) } } ?: s))).also { known[s] = it } }
        if (s.isEmpty()) return s
        known[s]?.let { return it }
        val r = look(s, 0) ?: s.also { if (latin.containsMatchIn(s)) android.util.Log.i("SteadyArabic", "no Arabic for: ${s.take(200).replace('\n', '|')}") }
        if (known.size > 4000) known.clear()
        val q = Hero.named(dirhams(r)); known[s] = q; return q
    }

    private fun look(s: String, deep: Int): String? {
        words[s]?.let { return it }
        // nothing to translate: Arabic already, or only signs and numbers (arrows point the other way)
        if (!latin.containsMatchIn(s)) return if (arabic.containsMatchIn(s)) s else buildString { for (c in s) append(when (c) { '←' -> '→'; '→' -> '←'; '›' -> '‹'; '‹' -> '›'; else -> c }) }
        loud[s]?.let { return it }
        if (deep > 5) return null
        val core = s.trim(); if (core != s) return look(core, deep + 1)?.let { s.takeWhile { c -> c.isWhitespace() } + it + s.takeLastWhile { c -> c.isWhitespace() } }
        // with the numbers taken out
        val n = number.findAll(s).map { it.value }.toList()
        if (n.isNotEmpty()) { val k = number.replace(s, "#"); (words[k] ?: loud[k])?.let { return fill(it, n) } }
        // an arrow or a mark at the end
        for (e in listOf(" ›", " →", ":", "…", ".")) if (s.endsWith(e)) look(s.dropLast(e.length), deep + 1)?.let { return it + (if (e == " ›") " ‹" else if (e == " →") " ←" else e) }
        for ((re, v) in open) re.matchEntire(s)?.let { m -> var a = v; m.groupValues.drop(1).forEachIndexed { i, x -> a = a.replace("*${i + 1}", look(x, deep + 1) ?: x) }; return a }
        // several things in a row
        for (sep in listOf("\n", "  ·  ", " · ", ": ", ", ")) if (sep in s) { val q = s.split(sep, limit = if (sep == ": ") 2 else 0).map { look(it, deep + 1) }; if (q.all { it != null }) return q.joinToString(if (sep == ", ") "، " else sep) }
        return null
    }

    /** Puts the numbers back. Arabic counts in four ways: "one‖two‖3 to 10‖11 and more"; the first number decides, or the one after "@". */
    private fun fill(v: String, n: List<String>): String {
        var w = v; var by = 0
        if (w.startsWith("@")) { by = w[1].digitToInt() - 1; w = w.drop(2) }
        if ('‖' in w) w = w.split('‖')[count(n.getOrNull(by)?.filter { it.isDigit() }?.toLongOrNull() ?: 0L)]
        for (i in n.indices.reversed()) w = w.replace("#${i + 1}", n[i]); var j = 0
        while ('#' in w && j < n.size) w = w.replaceFirst("#", n[j++]); return w
    }
    private fun count(x: Long) = if (x == 1L) 0 else if (x == 2L) 1 else if (x % 100 in 3..10 || x == 0L) 2 else 3

    /** Money of the story, in thousands of euros: in Arabic the story is told in dirhams. */
    fun money(k: Float, sign: Boolean = false): String {
        fun f(x: Float) = (if (sign && x > 0) "+" else "") + (if (x == Math.rint(x.toDouble()).toFloat()) x.toInt().toString() else String.format(Locale.ENGLISH, "%.1f", x))
        return if (!inDirhams) f(k) else f(Math.round(k * 40) / 10f)
    }
    val inDirhams get() = ar || Hero.on
    fun moneyUnit(k: Float): String { if (!ar) return "thousand dirhams"; val x = k * 4; return if (x == x.toInt().toFloat() && Math.abs(x.toInt()) in 3..10) "آلاف درهم" else "ألف درهم" }

    /** How long a text is to read, in letters: Arabic says the same with about a fifth fewer. */
    fun long(s: String): Float = if (ar) s.length * 1.25f else s.length.toFloat()
    /** The first [n] letters of a text that is being written on the screen; in Arabic whole words, because their letters hold each other. */
    fun written(s: String, n: Int): Int { val k = n.coerceIn(0, s.length); if (!ar || k == 0 || k == s.length) return k; val e = s.indexOf(' ', k - 1); return if (e < 0) s.length else e }
}

/** A text of the interface in the language of the app. */
fun t(s: String) = Lang.t(s)
