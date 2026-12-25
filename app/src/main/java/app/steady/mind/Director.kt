package app.steady.mind

import app.steady.live.Cam
import app.steady.live.Ch
import app.steady.live.Key
import app.steady.live.Part
import app.steady.live.Setup
import app.steady.live.Speech
import java.util.Random
import kotlin.math.max
import kotlin.math.min

/**
 * Turns a shot of the script into a living picture: where everybody stands and looks, what faces, heads and hands do and when, and how the camera moves.
 * People act on the words: they nod on the stressed ones, begin a new gesture with a new breath, look away to think and back to be believed.
 */
internal object Director {
    /** how somebody is when they feel like this: energy, head (nod, tilt), lean, shoulders, gestures while speaking, and what the hands do at rest */
    private class Mood(val energy: Float, val nod: Float, val tilt: Float, val lean: Float, val up: Float, val hands: List<String>, val rest: List<String>, val away: Float)
    private fun l(s: String) = s.split(" ")
    private val moods = mapOf(
        "neutral" to Mood(.60f, .02f, .02f, .02f, 0f, l("lowopen offer low list"), l("hang low hang clasp"), .25f),
        "happy" to Mood(.90f, -.02f, .05f, .03f, .02f, l("offer lowopen chest wide list"), l("hang low clasp"), .12f),
        "sad" to Mood(.35f, .12f, .04f, .04f, -.06f, l("low chest lowopen"), l("hang clasp hang"), .65f),
        "thinking" to Mood(.42f, .03f, .06f, .0f, 0f, l("low list chin"), l("chin hang low"), .60f),
        "worried" to Mood(.62f, .05f, .04f, .05f, .05f, l("low lowopen palms chest"), l("clasp low hang"), .40f),
        "angry" to Mood(1.10f, .09f, -.03f, .11f, .07f, l("chop point fist wide offer palms"), l("fistlow fist low"), .08f),
        "smug" to Mood(.62f, -.06f, .07f, -.03f, 0f, l("lowopen offer list"), l("hang low"), .20f),
        "surprised" to Mood(.90f, -.07f, .02f, -.05f, .11f, l("palms offer lowopen"), l("low hang"), .05f),
    )
    /** people who move more, or less, than others */
    private val temper = mapOf("yassine" to 1.2f, "ines" to 1.2f, "mehdi" to 1.25f, "vendor" to 1.3f, "khadija" to 1.2f, "farid" to 1.15f, "hamza" to 1.1f, "karim" to .8f, "nadia" to .9f, "roux" to .75f, "durand" to .7f, "alaoui" to .75f, "bennani" to .8f, "theo" to .7f, "witness" to .7f, "examiner" to .7f, "christian" to .95f, "sophie" to .85f)
    /** Hamza's call: when it isn't at the ear */
    private val calls = mapOf("open1" to "answer", "out03" to "hangup", "out04" to "read", "out20" to "hangup", "out22" to "read", "out23" to "read")
    /** gestures that stay close to the body, for people who stand next to each other */
    private val CLOSE = setOf("low", "lowopen", "chest", "list", "chin", "fist")
    /** they stand with their hands together */
    private val formal = setOf("durand", "alaoui", "bennani", "examiner", "sophie", "mum", "roux", "khadija", "marc")

    /** who looks which way in this scene, so that two people who talk look at each other from one shot to the next */
    fun sides(f: FilmScene): Map<String, Int> {
        val n = HashMap<String, Int>(); for (s in f.open + f.pre + f.outcomes.flatten()) for (c in s.chars) if (c.look != 0) n[c.who] = (n[c.who] ?: 0) + c.look
        val you = n["you"]?.let { if (it > 0) 1 else -1 } ?: -1
        return object : AbstractMap<String, Int>() { override val entries = emptySet<Map.Entry<String, Int>>(); override fun get(key: String) = if (key == "you") you else n[key]?.takeIf { it != 0 }?.let { if (it > 0) 1 else -1 } ?: -you }
    }

    /** what the words say that somebody does; [you]: "you nod", others "he nods" */
    private val deeds = listOf(
        "laugh" to Regex("\\b(laugh(s|ing)?|bursts? out|chuckles?|grins?)\\b"), "nod" to Regex("\\b(nod(s|ding)?|agrees?|says? yes)\\b"), "shake" to Regex("\\b(shakes? (his|her|your) head|refuses?|says? no)\\b"), "smile" to Regex("\\b(smil(e|es|ing)|beams?|glow(s|ing))\\b"),
        "phone" to Regex("\\b(phone|scroll(s|ing)?|notification|you type|your screen|you post|pinned)\\b"), "down" to Regex("\\b(looks? down|(his|her|your) (shoes|hands|notes|plate|cup)|ashamed|guilty|embarrass\\w*)\\b"), "away" to Regex("\\b(looks? (away|out|at the (window|door|clock|time|ceiling))|stares?|staring|gaz(e|es|ing))\\b"),
        "sigh" to Regex("\\b(sighs?|groans?|exhales?|breathes?|exhausted|tired|drained)\\b"), "sleep" to Regex("\\b(you sleep|sleeps|asleep|close your eyes|closes (his|her) eyes)\\b"), "shrug" to Regex("\\b(shrugs?)\\b"), "freeze" to Regex("\\b(freezes?|stunned|speechless|silence)\\b"), "frown" to Regex("\\b(frowns?|squints?)\\b"),
    )
    fun deed(words: String): Pair<String, Int>? = deeds.mapNotNull { (k, r) -> r.find(words.lowercase())?.let { k to it.range.first } }.minByOrNull { it.second }

    /** the acting of one person in one shot */
    private class Role(val who: String, val face: String, val side: Int, val kind: String, val say: Speech?, val hears: Speech?, val thinks: Boolean, val words: String, val length: Float, val r: Random, val phone: String?, val hold: Boolean, val middle: Boolean = false) {
        val m = moods[face] ?: moods.getValue("neutral"); val e = m.energy * (temper[who] ?: 1f); val keys = ArrayList<Key>()
        val turn = side * when (kind) { "close" -> .24f; "medium" -> .42f; "ots" -> .30f; "wide" -> if (middle) .22f else .62f; else -> .0f }
        /** where the other one is */
        val aim = side * when (kind) { "close" -> .50f; "medium" -> .74f; "ots" -> .40f; "wide" -> 1.18f; else -> .0f }
        /** the hand on the side of the other one speaks */
        val near = if (side > 0) 0 else 1
        fun f(a: Float) = (r.nextFloat() * 2 - 1) * a
        fun key(t: Float, face: String? = null, speed: Float = 8f, vararg set: Pair<Int, Float>, hand: String? = null, other: String? = null, strength: Float = 1f) { keys += Key(max(0f, t), face, speed, set.toList(), if (near == 0) hand else other, if (near == 0) other else hand, strength) }
        /** head and eyes turn to a direction: the eyes first and further */
        fun look(yaw: Float, down: Float = 0f, tilt: Float = 0f): Array<Pair<Int, Float>> { val d = yaw - turn; val h = (d * .58f).coerceIn(-.62f, .62f); return arrayOf(Ch.HY to h, Ch.GX to (d - h).coerceIn(-.42f, .42f), Ch.GY to down * .75f, Ch.HP to m.nod + down * .38f, Ch.HR to m.tilt * -side + tilt) }
        fun away(k: Int): Array<Pair<Int, Float>> = when (face) {
            "sad" -> look(aim * .1f + f(.2f), .42f, .05f); "thinking" -> look(if (k % 2 == 0) -side * .35f else aim * 1.25f, if (k % 3 == 1) .18f else -.22f, .04f * side); "worried" -> look(-side * .28f + f(.15f), .22f)
            else -> look(aim * .3f - side * .35f + f(.2f), if (k % 2 == 0) .12f else -.10f)
        }
    }

    private fun act(k: Role): List<Key> {
        val m = k.m; val e = k.e; val r = k.r; val s = k.side; val T = k.length; val wide = k.kind == "wide"; val rest = if (k.who in formal && r.nextFloat() < .6f && k.face != "angry") "clasp" else m.rest[r.nextInt(m.rest.size)]
        val both = rest == "clasp"; val restOther = if (both) "claspover" else if (rest == "fistlow" || rest == "fist") "fistlow" else "hang"
        // ---- how the shot begins: a moment before the feeling reaches the face
        val soft = mapOf("angry" to "cold", "sad" to "hurt", "happy" to "smile", "worried" to "worried", "surprised" to "alert")[k.face] ?: k.face; val quick = k.face == "surprised"
        val first = if (quick) "neutral" else soft; val from = if (k.face == "sad" || k.thinks) k.away(0) else k.look(k.aim)
        val body = arrayOf(Ch.RY to k.turn, Ch.LEAN to m.lean * .4f, Ch.TWIST to -.05f * s, Ch.SIDE to k.f(.03f), Ch.SHL to m.up * .5f, Ch.SHR to m.up * .5f, Ch.BREATH to (if (k.face == "angry" || k.face == "worried") 1.7f else 1.1f), Ch.EAR to (if (k.phone == "ear" || k.phone == "hangup") 1f else 0f), Ch.PH to (if (k.phone == "read") 5.3f else 5.45f))
        if (!k.hold) k.key(0f, first, 8f, *body, *from, hand = rest, other = restOther, strength = if (k.face == "angry") .8f else 1f)
        else k.key(0f, null, 6f, *body.filter { it.first == Ch.RY || it.first == Ch.EAR || it.first == Ch.BREATH }.toTypedArray())
        k.key(if (quick) .10f else .16f, k.face, if (quick) 17f else if (k.face == "sad") 4.5f else 8f, Ch.LEAN to m.lean, Ch.SHL to m.up, Ch.SHR to m.up, *(if (quick) arrayOf(Ch.PUP to .78f) else emptyArray()))

        when (k.phone) {
            "read" -> { reading(k); return k.keys }
            // it rings: a look at the name, then up to the ear
            "answer" -> { k.key(0f, null, 8f, Ch.HP to .27f, Ch.GY to .30f, Ch.GX to -.05f, Ch.HY to -.04f); k.key(.55f, k.face, 8f, Ch.EAR to 1f, Ch.HP to .10f, Ch.GY to .06f); k.key(1.05f, null, 8f, *k.look(k.aim)) }
            // the line is dead: the hand comes down, the eyes stay on the phone
            "hangup" -> { k.key(.75f, null, 5.5f, Ch.EAR to 0f, Ch.PH to 5.9f); k.key(1.15f, null, 6f, Ch.HP to .27f, Ch.GY to .32f, Ch.GX to -.05f, Ch.HY to -.04f); return k.keys }
        }
        val say = k.say
        if (say != null) speaking(k, say, rest, restOther) else if (k.hears != null) hearing(k, k.hears) else silent(k)
        k.words.takeIf { say == null && it.isNotEmpty() && k.kind != "ots" }?.let { w -> deed(w)?.let { (d, at) -> doing(k, d, .25f + at.toFloat() / w.length * T * .85f) } }
        return k.keys
    }

    private fun speaking(k: Role, say: Speech, rest: String, restOther: String) {
        val m = k.m; val e = k.e; val r = k.r; val s = k.side; var last = ""; var nod = m.nod; val end = say.length; val beats = say.beats; val base = m.lean
        for ((i, p) in say.phrases.withIndex()) {
            val t = p - .12f; val long = (say.phrases.getOrNull(i + 1) ?: end) - p
            if (i == 0 || long > .55f && r.nextFloat() < .55f + .3f * e) { // a new breath, a new gesture
                val set = if (k.kind == "wide") m.hands.filter { it in CLOSE } + "low" else m.hands; var g = set[r.nextInt(set.size)]; if (g == last) g = set[(set.indexOf(g) + 1) % set.size]; last = g
                val two = r.nextFloat() < (e - .35f) * .55f && g !in setOf("chin", "point"); val talkative = e > .5f || r.nextFloat() < .6f
                if (talkative) k.key(t, null, 7f + 3.5f * e, Ch.TWIST to (-.05f - .06f * e * r.nextFloat()) * s, Ch.LEAN to base + .03f * e * r.nextFloat(), hand = g, other = if (two) (if (g == "chest") "low" else g) else if (restOther == "claspover") "low" else restOther)
            }
            if (r.nextFloat() < m.away && i > 0 && long > .5f) { k.key(t + .05f, null, 8f, *k.away(i)); k.key(p + min(long * .6f, 1.1f), null, 9f, *k.look(k.aim)) } else k.key(t + .02f, null, 8f, *k.look(k.aim + k.f(.05f), k.f(.04f), k.f(.05f) * (.5f + e)))
        }
        for ((i, b) in beats.withIndex()) { // the head and the hand fall on the stressed words
            val big = i % 3 == 0 || i == beats.lastIndex; val a = (if (big) .115f else .065f) * (.45f + e * .75f); nod = m.nod + a
            k.key(b - .10f, null, 11f + 2.5f * e, Ch.HP to nod, Ch.BOB to (if (big) 1f else .6f) * e.coerceAtMost(1.1f), *(if (big && k.face != "angry" && r.nextFloat() < .6f) arrayOf(Ch.BU to .30f + .25f * e) else emptyArray()))
            k.key(b + .11f, null, 9f, Ch.HP to m.nod - .03f * e, Ch.BOB to 0f)
            if (big) k.key(b + .30f, k.face, 7f)
        }
        k.key(end + .10f, k.face, 6f, *k.look(k.aim), Ch.LEAN to base * .7f, Ch.BOB to 0f)
        if (e < 1f || r.nextFloat() < .4f) k.key(end + .45f, null, 5.5f, hand = rest, other = restOther)
        // the last thought after the words
        if (k.length > end + .8f) k.key(end + .75f, if (k.face == "angry") "cold" else null, 6f, Ch.HP to m.nod + .03f, Ch.HR to m.tilt * -s + k.f(.04f))
    }

    /** somebody listens: the eyes stay on the one who speaks, small nods at the end of a thought */
    private fun hearing(k: Role, o: Speech) {
        val n = if (k.face in setOf("happy", "neutral", "thinking", "smug")) 1f else .4f
        for ((i, p) in o.phrases.withIndex()) if (i > 0) { k.key(p - .05f, null, 9f, Ch.HP to k.m.nod + .09f * n); k.key(p + .20f, null, 8f, Ch.HP to k.m.nod - .01f) } else k.key(p + .35f, null, 6f, *k.look(k.aim, 0f, k.f(.05f)))
        if (o.length > 1.6f) { k.key(o.length * .55f, null, 5f, Ch.HR to k.m.tilt * -k.side + k.f(.06f), Ch.SIDE to k.f(.05f)); if (k.r.nextFloat() < k.m.away) { k.key(o.length * .62f, null, 8f, *k.away(1)); k.key(o.length * .62f + .8f, null, 8f, *k.look(k.aim)) } }
    }

    /** nobody speaks: what goes on inside is seen in the eyes, the breath, the mouth */
    private fun silent(k: Role) {
        val T = k.length; val r = k.r; val s = k.side; val m = k.m
        when (k.face) {
            "angry" -> { k.key(.55f, null, 7f, Ch.HP to .13f, Ch.LEAN to .14f, Ch["nd"] to .7f, Ch.SHL to .10f, Ch.SHR to .10f); k.key(1.3f, "cold", 5f, Ch["cr"] to .65f, Ch.HP to .09f); if (T > 2.4f) { k.key(T * .55f, "angry", 7f, *k.away(1)); k.key(T * .55f + .9f, "angry", 10f, *k.look(k.aim), Ch.HP to .12f, Ch["ne"] to .55f) } }
            "sad" -> { k.key(.7f, null, 4f, *k.look(k.aim * .5f, .15f)); k.key(max(1.1f, T * .4f), "sad", 3.5f, *k.away(0), Ch.SHL to -.08f, Ch.SHR to -.08f); if (T > 3f) k.key(T * .75f, "hurt", 5f, *k.look(k.aim * .8f, .08f), Ch["cr"] to .4f) }
            "worried" -> { k.key(.6f, null, 7f, *k.look(k.aim, .05f)); k.key(max(.9f, T * .32f), null, 8f, *k.away(0), Ch["cr"] to .45f); k.key(max(1.7f, T * .62f), "worried", 8f, *k.look(k.aim), Ch.BI to 1.2f); if (T > 3.4f) k.key(T * .85f, null, 6f, *k.away(1), Ch.SHL to .09f, Ch.SHR to .09f) }
            "thinking" -> { k.key(.35f, null, 7f, *k.away(0)); k.key(max(1.2f, T * .42f), "thinking", 8f, *k.away(1), Ch["cr"] to .5f); if (T > 2.6f) k.key(T * .75f, null, 7f, *k.look(k.aim), Ch.BU to .25f) }
            "happy" -> { k.key(.45f, "happy", 6f, *k.look(k.aim, 0f, -.05f * s)); k.key(max(1f, T * .45f), "smile", 5f, Ch.HP to .05f, Ch.HR to .08f * s); k.key(max(1.8f, T * .7f), "happy", 6f, Ch.HP to -.03f) }
            "smug" -> { k.key(.5f, null, 5f, Ch.HP to -.09f, Ch.HR to -.09f * s); k.key(max(1.1f, T * .5f), "smug", 6f, *k.look(k.aim), Ch.BO to .75f) }
            "surprised" -> { k.key(.75f, null, 9f, *k.look(k.aim, .04f), Ch.LEAN to -.02f); k.key(1.25f, if (T > 2f) "alert" else null, 6f, Ch["jaw"] to .16f, Ch.SHL to .04f, Ch.SHR to .04f); if (T > 2.6f) k.key(T * .6f, "worried", 6f, *k.away(1)) }
            else -> { k.key(max(.7f, T * .3f), null, 7f, *(if (r.nextFloat() < .5f) k.away(r.nextInt(3)) else k.look(k.aim, .06f, k.f(.06f)))); k.key(max(1.5f, T * .62f), null, 7f, *k.look(k.aim), Ch.SIDE to k.f(.05f)) }
        }
        // people on their feet shift their weight
        if (T > 3f && k.kind != "close") k.key(T * .5f, null, 3.5f, Ch.SIDE to k.f(.07f), Ch.TWIST to k.f(.08f), Ch.PX to k.f(.12f))
        if (k.thinks) k.key(T * .5f, null, 5f, *k.away(1 + r.nextInt(2)))
    }

    /** the phone in the hand: the eyes read, line by line */
    private fun reading(k: Role) {
        val T = k.length; val r = k.r; fun at(t: Float, x: Float, y: Float) = k.key(t, null, 9f, Ch.GX to x, Ch.GY to y)
        k.key(.02f, null, 8f, Ch.HY to -.04f, Ch.HP to .27f, Ch.GY to .30f, Ch.GX to -.05f, Ch.HR to .03f, Ch.LEAN to .05f)
        var t = .5f; var i = 0; while (t < T) { at(t, if (i % 2 == 0) .05f else -.09f, .28f + (i % 4) * .02f); t += .45f + r.nextFloat() * .5f; i++ }
        when (k.face) { "surprised", "worried", "angry" -> k.key(T * .45f, null, 10f, Ch.HP to .20f, Ch.BU to (if (k.face == "surprised") 1.1f else .1f), Ch.LEAN to .08f); "happy" -> k.key(T * .4f, "happy", 6f, Ch.HP to .22f, Ch.HR to .06f); "sad" -> k.key(T * .5f, "sad", 4f, Ch.HP to .33f, Ch.SHL to -.05f, Ch.SHR to -.05f) }
        if (T > 2.6f && r.nextFloat() < .7f) k.key(T * .7f, null, 8f, *k.look(k.side * .4f, -.02f)) // and up again, to take it in
    }

    private fun doing(k: Role, what: String, t: Float) {
        val s = k.side; val n = k.m.nod
        when (what) {
            "laugh" -> { k.key(t, "laugh", 10f, Ch.HP to -.12f, Ch.SHL to .08f, Ch.SHR to .08f); for (i in 0..3) { k.key(t + .16f + i * .22f, null, 13f, Ch.HP to (if (i % 2 == 0) .06f else -.05f), Ch.SHL to (if (i % 2 == 0) .02f else .09f), Ch.SHR to (if (i % 2 == 0) .02f else .09f)) }; k.key(t + 1.2f, "happy", 6f, Ch.HP to 0f, Ch.SHL to 0f, Ch.SHR to 0f) }
            "nod" -> for (i in 0..1) { k.key(t + i * .42f, null, 10f, Ch.HP to n + .15f); k.key(t + i * .42f + .20f, null, 9f, Ch.HP to n - .03f) }
            "shake" -> { val h = k.look(k.aim)[0].second; for (i in 0..3) k.key(t + i * .20f, null, 11f, Ch.HY to h + (if (i % 2 == 0) .17f else -.17f)); k.key(t + .85f, null, 8f, Ch.HY to h) }
            "smile" -> { k.key(t, "smile", 6f); k.key(t + .35f, "happy", 5f, Ch.HR to -.06f * s) }
            "down" -> k.key(t, null, 6f, *k.look(k.aim * .2f, .5f, .04f)); "away" -> k.key(t, null, 6f, *k.look(-s * .55f, -.05f))
            "sigh" -> { k.key(t, null, 4f, Ch.SHL to .13f, Ch.SHR to .13f, Ch.HP to n - .05f); k.key(t + .55f, "tired", 4f, Ch.SHL to -.07f, Ch.SHR to -.07f, Ch.HP to n + .13f, Ch["jaw"] to .10f); k.key(t + 1.5f, null, 4f, Ch["jaw"] to 0f) }
            "sleep" -> k.key(t, "tired", 3f, Ch.CL to 1f, Ch.HP to .16f, Ch.HR to .12f, Ch.BD to 0f)
            "shrug" -> { k.key(t, null, 11f, Ch.SHL to .30f, Ch.SHR to .30f, Ch.HR to .10f * s, Ch.BU to .6f, Ch["de"] to .5f, hand = "lowopen", other = "lowopen"); k.key(t + .65f, k.face, 7f, Ch.SHL to 0f, Ch.SHR to 0f, hand = "hang", other = "hang") }
            "freeze" -> k.key(t, "alert", 12f, Ch.LEAN to -.03f, Ch.HP to n - .04f); "frown" -> k.key(t, null, 7f, Ch.BD to .9f, Ch["sl"] to .35f, Ch["w1"] to .7f, Ch.HP to n + .05f)
        }
    }

    /** the people and places of the next shots, in the order they appear, but not more than [most] people */
    fun needs(l: List<Shot>, most: Int): List<String> {
        val o = LinkedHashSet<String>(); var n = 0; var p = 0
        for (s in l) { if (s.shot != "title" && s.bg !in o && p < 2) { o += s.bg; p++ }; for (w in s.chars.map { it.who } + listOfNotNull(s.over.takeIf { s.shot == "ots" })) if ("@$w" !in o && n < most) { o += "@$w"; n++ } }
        return o.toList()
    }

    // ------------------------------------------------------------ the shot

    /**
     * @param where episode, scene and moment, e.g. "s2e1/call/open1"; @param words what is written under the picture; @param say the voice that is heard with it, or null;
     * @param again how many shots of the same person, just as close, came right before this one; @param seconds how long the shot is expected to last; @param screen somebody is about to read a phone, or has just done so
     */
    fun setup(s: Shot, f: FilmScene, where: String, words: String, say: Speech?, seconds: Float, seed: Int, screen: Boolean, again: Int = 0): Setup {
        val r = Random(seed * 31L + 7); val side = sides(f); val hold = s.tr == "hold"; val wide = s.shot == "wide"
        val speaks = s.who?.takeIf { !s.thought && words.isNotEmpty() && !words.trimStart().startsWith("(") }
        val T = max(seconds, say?.length ?: 0f)
        fun phoneOf(who: String): String? = if (where.startsWith("s2e1/call/")) calls[where.substringAfterLast('/')] ?: "ear" else if (who == "you" && !wide && s.shot != "ots" && speaks == null && (screen || deed(words)?.first == "phone")) "read" else null
        val n = s.chars.size
        val cast = s.chars.mapIndexed { i, c ->
            val sd = if (wide && c.look != 0) c.look else side[c.who] ?: 1; val ph = phoneOf(c.who); val me = speaks == c.who
            val role = Role(c.who, c.face, if (s.shot == "title") 0 else sd, s.shot, if (me) say else null, if (!me && speaks != null) say else null, s.thought && s.who == c.who, words, T, Random(seed * 131L + i * 17 + c.who.hashCode()), ph, hold, wide && n >= 3 && i == 1)
            // three people don't stand in a row
            val x = c.x ?: .5f; Part(c.who, if (s.shot == "title") stare(role) else act(role), if (wide) .5f + (x - .5f) * (if (n >= 3) 1.10f else 1.12f) else x, if (wide) (if (n >= 3 && i == 1) -2.4f else if (n == 2 && i == 1) -.8f else 0f) else 0f, ph != null, if (wide || s.shot == "medium") (if (r.nextFloat() < .5f) -1f else 1f) * (.5f + .5f * r.nextFloat()) else .3f)
        }
        val sd = s.chars.firstOrNull()?.let { side[it.who] } ?: 1; val turn = (if (r.nextFloat() < .5f) 1 else -1) * (.6f + .5f * r.nextFloat()); val long = min(1f, T / 4f)
        // closer when it hurts, a little further when it doesn't
        val tight = when (s.chars.firstOrNull()?.face) { "angry", "sad", "worried" -> .94f; "happy", "neutral" -> 1.04f; else -> 1f }
        val v = if (s.chars.isEmpty() || s.shot != "close" && s.shot != "medium" || cast.any { it.phone }) VIEW[0] else view(s.chars[0].face, again, r.nextFloat()); val va = v[0] * sd; val ve = v[1]; val vd = v[2]; val vy = v[3]
        val cam = when (s.shot) {
            "medium" -> Cam(floatArrayOf(.05f * turn + va, -.05f * turn * long + va), floatArrayOf(.04f + ve * .6f, .01f + ve * .6f), floatArrayOf(20.8f * vd, 19.4f * vd), 30f, .5f - sd * .065f, .268f + vy)
            "ots" -> Cam(floatArrayOf(sd * .05f, sd * .01f), floatArrayOf(.03f, .02f), floatArrayOf(15.6f, 14.8f), 26f, .5f - sd * .11f, .285f)
            else -> Cam(floatArrayOf(.05f * turn + va, -.035f * turn * long + va), floatArrayOf(.02f + ve, -.02f + ve), floatArrayOf(12.7f * tight * vd, 11.9f * tight * vd), 23f, .5f - sd * .025f, .295f + vy)
        }
        // seen from somewhere else, another part of the place is behind them
        fun behind(p: Float) = if (v[4] == 0f) p else (p + v[4] * sd).let { if (it < .02f || it > .98f) p - v[4] * sd else it }.coerceIn(0f, 1f)
        val over = s.over?.takeIf { s.shot == "ots" && cast.isNotEmpty() && it != cast[0].who }?.let { w -> Part(w, listOf(Key(0f, "neutral", 5f, listOf(Ch.HY to -sd * .10f, Ch.HP to .02f)), Key(T * .5f, null, 4f, listOf(Ch.HP to .07f, Ch.HR to .03f)), Key(T * .5f + .5f, null, 4f, listOf(Ch.HP to .01f))), sd.toFloat(), 8f) }
        val loud = say != null && s.chars.firstOrNull { it.who == speaks }?.face == "angry"
        return Setup(s.shot, s.bg, s.grade, f.weather == "rain" && s.bg == f.bg, cast, over, cam, behind(s.panA), behind(s.panB), s.zoomA, s.zoomB, speaks, if (speaks != null) say else null, T, seed, hold, if (s.sfx == "hit") .10f else if (loud) .03f else 0f)
    }

    /** where the camera stands: how far round to the side they look to, how high, how far away, how much lower the eyes are in the frame, how much the place behind them moves */
    private val VIEW = arrayOf(floatArrayOf(0f, 0f, 1f, 0f, 0f), floatArrayOf(.30f, .01f, .84f, .022f, .20f), floatArrayOf(-.34f, -.03f, 1.10f, -.006f, -.22f), floatArrayOf(.05f, -.16f, .95f, .010f, 0f), floatArrayOf(.04f, .15f, 1.03f, .004f, 0f))
    /** The angle says how they feel: strong from below, small from above, close and open when they worry, from the side when they think. The same face twice in a row never comes from the same spot. */
    private fun view(face: String, again: Int, r: Float): FloatArray = VIEW[if (again % 3 == 1) 1 else if (again % 3 == 2) 2 else when (face) {
        "angry" -> if (r < .45f) 3 else 0
        "smug" -> if (r < .35f) 3 else if (r < .5f) 2 else 0
        "sad" -> if (r < .40f) 4 else if (r < .55f) 1 else 0
        "worried" -> if (r < .25f) 1 else if (r < .45f) 4 else 0
        "thinking" -> if (r < .35f) 2 else 0
        else -> if (r < .18f) 1 else if (r < .36f) 2 else 0
    }]

    /** the title: eyes that look straight at you */
    private fun stare(k: Role): List<Key> { k.key(0f, k.face, 6f, Ch.HP to .03f, Ch.HR to k.f(.05f), Ch.HY to k.f(.10f)); k.key(1.2f + k.r.nextFloat(), null, 9f, Ch.GX to k.f(.22f)); k.key(2.4f + k.r.nextFloat() * .6f, k.face, 8f, Ch.GX to 0f, Ch.HP to .06f, *(if (k.face == "angry") arrayOf(Ch.BD to 1.3f) else emptyArray())); return k.keys }
}
