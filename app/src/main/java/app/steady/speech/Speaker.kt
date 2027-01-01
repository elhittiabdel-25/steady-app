package app.steady.speech

import app.steady.BuildConfig
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.steady.data.Hero
import app.steady.data.Lang
import app.steady.data.t
import java.util.Locale

/** One voice installed on the phone, in the language of the app, with a readable label. */
data class VoiceOption(val name: String, val label: String, val detail: String, val online: Boolean)

val SPEEDS = listOf(0.85f, 0.95f, 1.1f, 1.25f)

/**
 * Reads cards aloud with the phone's own text-to-speech engine (no API).
 *
 * Cards are read as a playlist: when one card ends, the next one starts, also with the screen locked
 * (a foreground service keeps the app alive). Each card is split into parts (title, idea, sections...);
 * the part being read and the word being spoken are exposed so the screen can highlight them.
 */
class Speaker(ctx: Context) {
    /**
     * A piece of a card. [key] says where it appears on screen; an empty key is spoken but not shown (a label).
     * [who] is a story character: their lines are read in their own voice.
     */
    data class Part(val key: String, val text: String, val who: String? = null)

    private val app = ctx.applicationContext
    private val prefs = ctx.getSharedPreferences("steady", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    var speaking by mutableStateOf(false)
        private set
    var available by mutableStateOf(true)
        private set
    var voices by mutableStateOf<List<VoiceOption>>(emptyList())
        private set
    var selected by mutableStateOf(prefs.getString("voice", null))
        private set
    var speed by mutableFloatStateOf(prefs.getFloat("speed", 0.95f))
        private set

    /** The card being read (0 when none). */
    var cardId by mutableIntStateOf(0)
        private set
    /** The key of the part being read. */
    var partKey by mutableStateOf("")
        private set
    /** The word being spoken, as character offsets inside that part's text (-1 when unknown). */
    var wordStart by mutableIntStateOf(-1)
        private set
    var wordEnd by mutableIntStateOf(-1)
        private set

    private val tongue = if (Lang.ar) Locale("ar") else Locale.US
    private var ready = false
    private var raw: Map<String, Voice> = emptyMap()
    /** French voices installed on the phone, for characters who speak French. */
    private var french: List<Voice> = emptyList()
    /** Installed voices for other languages characters speak (French, Spanish), by language code. */
    private var foreign: Map<String, List<Voice>> = emptyMap()
    private var defaultVoice: Voice? = null
    private var pendingVoiceRestore: Voice? = null

    // playlist
    private var gen = 0
    private var playIds: List<Int> = emptyList()
    private var playIndex = 0
    private var stay = true
    private var titleOf: (Int) -> String = { "" }
    private var partsOf: (Int) -> List<Part> = { emptyList() }
    private var pendingStart: (() -> Unit)? = null
    /** Chunks of the current card: key, offset of the chunk inside the part's text. */
    private var chunks: List<Pair<String, Int>> = emptyList()

    // ---------------------------------------------------------------- the cast: one voice per character

    private val female = setOf("female", "iob", "iog", "sfg", "tpc", "tpf", "gba", "gbc", "gbg", "aua", "auc", "ena", "enc", "ufa", "fis", "arc", "arz")
    private val male = setOf("male", "iol", "iom", "tpd", "gbb", "gbd", "rjs", "aub", "aud", "end", "ene", "ufc", "sfm", "ard", "are")
    /** A story character: id, name shown in settings, gender, a small pitch shift, and a sample line. */
    data class Role(val who: String, val name: String, val gender: String, val pitch: Float, val line: String, val lang: String = "en")

    val roles = listOf(
        Role("christian", "Christian, your manager", "m", 0.88f, "I want the numbers on my desk by nine. Not nine fifteen."),
        Role("ines", "Inès, marketing", "f", 1.12f, "Quick one before the stand-up: how long will it take?"),
        Role("karim", "Karim, developer", "m", 1.0f, "Good call waiting for the full results."),
        Role("marc", "Marc, DataNova", "m", 0.96f, "For the full data licence, our price is forty thousand euros a year."),
        Role("yassine", "Yassine, your friend", if (Hero.woman) "f" else "m", 1.08f, "Trust me, bro, it's a great deal."),
        Role("salma", "Salma, your sister", "f", 1.04f, "Did you see the news? Let's drive instead."),
        Role("mum", "Mum", "f", 0.94f, "So, my children, what shall we do this week?"),
        Role("bruno", "Bruno, car dealer", "m", 1.0f, "Only today, my friend. Only today."),
        Role("mehdi", "Mehdi", "m", 1.02f, "Eight percent a month. The algorithm does everything."),
        Role("vendor", "Vendor in Fès", "m", 0.84f, "Last price, my friend! Decide now!"),
        Role("hamza", "Hamza, your brother", "m", 0.94f, "Mum told me everything. Who do you think you are?"),
        Role("farid", "Farid, the caterer", "m", 0.9f, "Not now! The starters come when they come!"),
        Role("lea", "Léa, bike buyer", "f", 1.1f, "I can do two hundred and fifty, cash, right now."),
        Role("nabil", "Nabil, Yassine's friend", "m", 1.04f, "So it's the buffet again? Everyone's fine with that, right?"),
        Role("julien", "Julien, Paris office", "m", 1.0f, "Found it. One line in the template."),
        Role("lina", "Lina, data", "f", 1.06f, "Wait, I'm checking... two more outages this year."),
        Role("roux", "Madame Roux, neighbour", "f", 0.9f, "Could you keep Minou for my month in Brittany?"),
        Role("theo", "Théo, the teenager upstairs", "m", 1.12f, "It's not even that loud."),
        Role("karl", "Karl, at the airport", "m", 0.96f, "Tangier? My mother's from there too!"),
        Role("durand", "Officer Durand", "f", 1.0f, "How fast was the car going when it smashed into the scooter?"),
        Role("witness", "The other witness", "m", 0.82f, "The scooter went through the red, obviously."),
        Role("examiner", "The Spanish examiner", "f", 1.04f, "Muy bien. Sigue, sigue.", lang = "es"),
        Role("khadija", "Aunt Khadija", "f", 0.86f, "Sixty! Look at her, she looks forty!"),
        Role("nadia", "Nadia, your colleague", "f", 1.06f, "Third floor, east wing... where is the east wing?"),
        Role("bennani", "Madame Bennani, bank adviser", "f", 0.98f, "Do you want to see yourself at seventy?"),
        Role("alaoui", "Dr Alaoui, family doctor", "m", 0.9f, "Three things. Good. Let's start with the neck."),
        Role("sophie", "Sophie Lambert, director", "f", 0.98f, "Ce chiffre, il est comparé à quoi, exactement ?", lang = "fr"),
    )
    private var cast: Map<String, Pair<Voice?, Float>> = emptyMap()

    private fun genderOf(v: Voice): String? {
        val n = v.name.lowercase()
        val tag = n.substringAfter("-x-", "").substringBefore("-")
        return when {
            tag in female || "female" in n -> "f"
            tag in male || ("male" in n && "female" !in n) -> "m"
            else -> null
        }
    }

    /**
     * Gives each character a voice: your own choice from settings if you made one, otherwise a different installed
     * voice of the right gender when possible (offline ones first), and a small pitch shift so voices stay distinct.
     */
    private fun buildCast() {
        val narrator = selected?.let { raw[it] } ?: defaultVoice
        val pool = raw.values.filter { !it.isNetworkConnectionRequired && it.name != narrator?.name }.sortedBy { it.name }
        val used = mutableSetOf<String>()
        roles.forEach { r -> prefs.getString("cast_" + r.who, null)?.let { used += it } }
        cast = roles.associate { r ->
            val chosen = prefs.getString("cast_" + r.who, null)?.let { raw[it] }
            val pool2 = foreign[r.lang].orEmpty()
            val fr = if (r.lang != "en") (pool2.firstOrNull { genderOf(it) == r.gender } ?: pool2.firstOrNull()) else null
            val v = chosen ?: fr ?: (pool.firstOrNull { it.name !in used && genderOf(it) == r.gender }
                ?: pool.firstOrNull { it.name !in used && genderOf(it) == null }
                ?: pool.firstOrNull { genderOf(it) == r.gender })
            if (v != null) used += v.name
            val p = if (v == null || v.name == narrator?.name) (if (r.gender == "f") r.pitch * 1.15f else r.pitch * 0.85f) else r.pitch
            r.who to (v to p)
        }
        castVersion++
    }

    /** Bumped when the cast changes, so the settings screen refreshes. */
    var castVersion by mutableIntStateOf(0)
        private set

    /** The voice currently used for a character (name), or null for the narrator's. */
    fun castVoice(who: String): String? = cast[who]?.first?.name

    fun setCast(who: String, voiceName: String) {
        prefs.edit().putString("cast_$who", voiceName).apply()
        buildCast()
    }

    /** Plays a character's sample line in a given voice, with their pitch. */
    fun sampleAs(who: String, voiceName: String) {
        val v = raw[voiceName] ?: return
        val r = roles.firstOrNull { it.who == who } ?: return
        gen++
        playIds = emptyList()
        cardId = 0
        partKey = ""
        use(v)
        tts.setPitch(r.pitch)
        speaking = true
        tts.speak(t(r.line), TextToSpeech.QUEUE_FLUSH, null, "sample|$gen|0|0")
        pendingVoiceRestore = selected?.let { raw[it] } ?: defaultVoice
    }

    /** A readable label for a voice name. */
    fun labelOf(name: String?): String = voices.firstOrNull { it.name == name }?.label
        ?: foreign.entries.firstOrNull { (_, l) -> l.any { it.name == name } }?.let { (lang, _) -> if (lang == "fr") "French voice" else "Spanish voice" }
        ?: "Same as the narrator"

    private fun applyVoice(who: String?) {
        val narrator = selected?.let { raw[it] } ?: defaultVoice
        val c = who?.let { cast[it] }
        val v = c?.first ?: narrator
        if (v != null && using != v.name) use(v)
        tts.setPitch(c?.second ?: 1f)
    }

    /** The voice the phone reads with now. Asking the phone itself unpacks hundreds of voices each time, which costs pictures. */
    private var using: String? = null
    /** Before it's ready the phone's voice says nothing, and asking it to stop would wait for it. */
    private fun hush() { if (ready) tts.stop() }
    private fun use(v: Voice) { try { tts.voice = v; using = v.name } catch (_: Exception) { } }

    private val tts: TextToSpeech = TextToSpeech(ctx.applicationContext) { status -> onReady(status) }

    // ---------------------------------------------------------------- the recorded voices of the characters (tools/voice/record.py)
    /** Every recorded line, by key, with when its mouth is open: fifteen times a second, four at a time as one hexadecimal digit. */
    private val folder = if (Lang.ar) "ar/voice" else "voice"
    private val lipsJob = java.util.concurrent.FutureTask<Map<String, String>> {
        runCatching { val o = org.json.JSONObject(app.assets.open("$folder/voices.json").use { it.reader().readText() }); val m = HashMap<String, String>(); for (k in o.keys()) m[k] = o.getString(k); m }.getOrDefault(emptyMap())
    }.also { Thread(it, "Voices").start() }
    private val lips: Map<String, String> get() = lipsJob.get()
    /** Lines that also exist with an ElevenLabs voice: those win. */
    private val better: Set<String> = runCatching { app.assets.list(folder).orEmpty().filter { it.endsWith(".mp3") }.map { it.removeSuffix(".mp3") }.toSet() }.getOrDefault(emptySet())
    /** Play recorded voices when a line has one. On by default. */
    var recorded by mutableStateOf(prefs.getBoolean("recorded", true))
        private set
    fun switchRecorded(on: Boolean) { recorded = on; prefs.edit().putBoolean("recorded", on).apply() }
    val recordedCount get() = (lips.keys + better).size
    private var player: android.media.MediaPlayer? = null
    /** letting go of a player takes a moment: not while a picture is waiting */
    private val letGo = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun silence() {
        val old = player ?: return
        player = null; rolling = false
        try { old.setOnCompletionListener(null); old.setOnPreparedListener(null); old.pause() } catch (_: Exception) { }
        letGo.execute { try { old.release() } catch (_: Exception) { } }
    }
    /** the recording is really playing (it needs a few hundredths of a second to get ready) */
    private var rolling = false
    /** the lips of the line that is being said */
    private var saying: String? = null

    fun keyOf(who: String, text: String) = java.security.MessageDigest.getInstance("SHA-1").digest("${Hero.body(who)}\n$text".toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    private fun clipFor(who: String?, text: String): String? {
        if (!recorded || who == null) return null
        val k = keyOf(who, text)
        return if (k in better) "$folder/$k.mp3" else if (k in lips) "$folder/$k.ogg" else null
    }
    /** Has this character really said this line? */
    fun has(who: String?, text: String) = clipFor(who, text) != null
    /** How long the recording of a line is, in seconds; null when there is none. */
    fun secondsOf(who: String?, text: String): Float? = if (who == null || !recorded) null else lips[keyOf(who, text)]?.let { it.length * 4 / 15f }
    /** How far the recording is, in seconds; null when none is playing (yet). */
    fun position(): Float? = if (!rolling || saying == null) null else try { player?.currentPosition?.let { it / 1000f } } catch (_: Exception) { null }
    /** Is the mouth of the one who is speaking open right now? Null when we can't know (a voice made by the phone). */
    fun mouth(): Boolean? {
        val l = saying ?: return null
        if (!rolling) return false
        val at = try { player?.currentPosition ?: return null } catch (_: Exception) { return null }
        val i = ((at / 1000f + .02f) * 15).toInt()
        return i / 4 < l.length && (Character.digit(l[i / 4], 16) shr (3 - i % 4)) and 1 == 1
    }

    // step-by-step playback, used when a card mixes recorded lines and synthesised ones
    private var seqTexts: List<String> = emptyList()
    private var seqWhos: List<String?> = emptyList()
    private var seqClips: List<String?> = emptyList()
    private var seqIndex = 0
    private var seqCard = 0

    private fun speakSeq() {
        val i = seqIndex
        saying = null
        if (i >= seqTexts.size) {
            // recorded lines only: the phone's own voice isn't needed for the pause at the end
            if (!canRead || seqClips.all { it != null }) { val g = gen; main.postDelayed({ if (g == gen) next() }, 200); return }
            applyVoice(null)
            tts.playSilentUtterance(900, TextToSpeech.QUEUE_FLUSH, "end|$gen|$seqCard|0")
            return
        }
        val clip = seqClips[i]
        if (clip == null) {
            // a phone without a voice of its own: only what has been recorded is heard
            if (!canRead) { seqIndex++; speakSeq(); return }
            applyVoice(seqWhos[i])
            tts.speak(seqTexts[i], TextToSpeech.QUEUE_FLUSH, null, "s|$gen|$seqCard|$i")
            android.util.Log.i("SteadyVoice", "the phone reads: ${seqTexts[i].take(60)}")
            return
        }
        val c = chunks.getOrNull(i)
        cardId = seqCard; partKey = c?.first ?: ""; wordStart = -1; wordEnd = -1
        val g = gen
        silence()
        val mp = android.media.MediaPlayer()
        player = mp
        try {
            app.assets.openFd(clip).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setOnCompletionListener { main.post { if (g == gen) { seqIndex++; speakSeq() } } }
            mp.setOnErrorListener { _, _, _ -> main.post { if (g == gen) { seqIndex++; speakSeq() } }; true }
            mp.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            saying = lips[clip.substringAfterLast('/').substringBefore('.')].takeIf { clip.endsWith(".ogg") }
            // it gets ready beside the film, so a new line never costs a picture
            mp.setOnPreparedListener {
                if (g == gen && player === mp) try {
                    // recorded at the right pace: only a pace you chose yourself changes it
                    if (kotlin.math.abs(speed - .95f) > .01f) mp.playbackParams = mp.playbackParams.setSpeed((speed / .95f).coerceIn(0.7f, 1.4f))
                    mp.start(); rolling = true
                    android.util.Log.i("SteadyVoice", "${seqWhos[i]} ${mp.duration} ms: ${seqTexts[i].take(60)}")
                } catch (x: Exception) { android.util.Log.w("SteadyVoice", "can't start $clip: $x"); seqIndex++; speakSeq() }
            }
            mp.prepareAsync()
        } catch (x: Exception) {
            android.util.Log.w("SteadyVoice", "can't play $clip: $x")
            // unreadable clip: fall back to the synthesised voice
            if (!canRead) { seqIndex++; main.post { if (g == gen) speakSeq() }; return }
            applyVoice(seqWhos[i])
            tts.speak(seqTexts[i], TextToSpeech.QUEUE_FLUSH, null, "s|$gen|$seqCard|$i")
        }
    }
    /** the phone has a voice of its own in the language of the app, and it's ready */
    private val canRead get() = ready && available

    init {
        current = this
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                main.post {
                    if (u.gen != gen) return@post
                    if (u.kind == "u" || u.kind == "s") {
                        val c = chunks.getOrNull(u.index) ?: return@post
                        cardId = u.card
                        partKey = c.first
                        wordStart = -1
                        wordEnd = -1
                    }
                }
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                val u = parse(utteranceId) ?: return
                main.post {
                    if (u.gen != gen || (u.kind != "u" && u.kind != "s")) return@post
                    val off = chunks.getOrNull(u.index)?.second ?: 0
                    wordStart = off + start
                    wordEnd = off + end
                }
            }

            override fun onDone(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                main.post {
                    if (u.gen != gen) return@post
                    when (u.kind) {
                        "s" -> { seqIndex++; speakSeq() }
                        "end" -> next()
                        "sample" -> finished()
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val u = parse(utteranceId) ?: return
                main.post { if (u.gen == gen) finished() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val u = parse(utteranceId) ?: return
                main.post { if (u.gen == gen) finished() }
            }
        })
    }

    private data class Utt(val kind: String, val gen: Int, val card: Int, val index: Int)

    private fun parse(id: String?): Utt? {
        val p = id?.split('|') ?: return null
        if (p.size < 4) return null
        return Utt(p[0], p[1].toIntOrNull() ?: return null, p[2].toIntOrNull() ?: 0, p[3].toIntOrNull() ?: 0)
    }

    private fun finished() {
        speaking = false; saying = null
        cardId = 0
        partKey = ""
        wordStart = -1
        wordEnd = -1
        playIds = emptyList()
        ReadingService.end(app)
    }

    private fun onReady(status: Int) {
        if (status != TextToSpeech.SUCCESS) { available = false; main.post { val p = pendingStart; pendingStart = null; p?.invoke() }; return }
        // the phone hands over hundreds of voices: they are unpacked beside the interface
        Thread({
            val r = try { tts.setLanguage(tongue) } catch (_: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
            val first = try { tts.voice } catch (_: Exception) { null }
            val all: Set<Voice> = try { tts.voices.orEmpty() } catch (_: Exception) { emptySet() }
            main.post {
                available = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                defaultVoice = first; using = first?.name
                loadVoices(all)
                selected?.let { name -> raw[name]?.let { use(it) } }
                buildCast()
                tts.setSpeechRate(speed)
                ready = true
                val p = pendingStart; pendingStart = null; p?.invoke()
            }
        }, "PhoneVoices").start()
    }

    private fun loadVoices(all: Set<Voice>) {
        val english = all
            .filter { it.locale.language == tongue.language }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
        raw = english.associateBy { it.name }
        french = all.filter { it.locale.language == "fr" && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { it.locale.country != "FR" }, { it.name }))
        val spanish = all.filter { it.locale.language == "es" && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { it.locale.country != "ES" }, { it.name }))
        foreign = mapOf("fr" to french, "es" to spanish)
        // group by accent, number the voices within each accent
        voices = english.groupBy { if (Lang.ar) "Arabic" else it.locale.displayCountry.ifBlank { "English" } }
            .toSortedMap()
            .flatMap { (country, list) ->
                list.sortedWith(compareBy<Voice>({ it.isNetworkConnectionRequired }, { it.name })).mapIndexed { i, v ->
                    VoiceOption(
                        name = v.name,
                        label = "$country · voice ${i + 1}",
                        detail = buildString {
                            append(v.name.substringAfter("-x-", v.name).substringBefore("-"))
                            if (v.quality >= Voice.QUALITY_HIGH) append(" · high quality")
                            if (v.isNetworkConnectionRequired) append(" · needs internet")
                        },
                        online = v.isNetworkConnectionRequired,
                    )
                }
            }
    }

    /**
     * Reads the cards [ids] in order, starting at [start], one after another until the end or [stop].
     * [parts] gives the text of a card; [title] names it in the notification.
     * [locked]: go on with the screen locked (films don't: they stop when you look away).
     */
    fun play(ids: List<Int>, start: Int, title: (Int) -> String, parts: (Int) -> List<Part>, locked: Boolean = true) {
        gen++
        stay = locked && !BuildConfig.GAME_ONLY // the game has no service for the locked screen
        hush()
        silence()
        pendingVoiceRestore?.let { use(it) }
        pendingVoiceRestore = null
        playIds = ids
        playIndex = start.coerceIn(0, (ids.size - 1).coerceAtLeast(0))
        titleOf = title
        partsOf = parts
        speaking = true; saying = null
        // recorded lines don't have to wait for the phone's own voice
        if (!ready && available && !(ids.size == 1 && parts(ids[0]).let { l -> l.isNotEmpty() && l.all { has(it.who, it.text) } })) { pendingStart = { speakCurrent() }; return }
        speakCurrent()
    }

    private fun speakCurrent() {
        val id = playIds.getOrNull(playIndex) ?: return finished()
        val max = (try { TextToSpeech.getMaxSpeechInputLength() } catch (_: Exception) { 4000 }).coerceAtMost(3500)
        // split long parts so each call fits the engine's limit; keep each chunk's offset for highlighting
        val list = mutableListOf<Pair<String, Int>>()
        val texts = mutableListOf<String>()
        val whos = mutableListOf<String?>()
        partsOf(id).forEach { part ->
            var off = 0
            splitLong(t(part.text), max).forEach { piece ->
                list += part.key to off
                texts += piece
                whos += part.who
                off += piece.length
            }
        }
        chunks = list
        cardId = id
        partKey = ""
        speaking = true
        if (stay) ReadingService.start(app, titleOf(id))
        // when any line has a recording, play the card line by line so recordings and synthesis alternate
        val clipList = texts.indices.map { i -> if (list[i].second == 0 && texts[i].length < 3500) clipFor(whos[i], texts[i]) else null }
        if (clipList.any { it != null }) {
            seqTexts = texts; seqWhos = whos; seqClips = clipList; seqIndex = 0; seqCard = id
            hush()
            speakSeq()
            return
        }
        if (!canRead) return finished()
        // the voice and pitch are taken when each line is queued, so each character keeps their own voice
        texts.forEachIndexed { i, t ->
            applyVoice(whos[i])
            tts.speak(t, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "u|$gen|$id|$i")
        }
        applyVoice(null)
        // a short pause, then the next card
        tts.playSilentUtterance(900, TextToSpeech.QUEUE_ADD, "end|$gen|$id|0")
    }

    private fun next() {
        playIndex++
        if (playIndex < playIds.size) speakCurrent() else finished()
    }

    private fun splitLong(text: String, max: Int): List<String> {
        if (text.length <= max) return listOf(text)
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            var end = (i + max).coerceAtMost(text.length)
            if (end < text.length) {
                val cut = text.lastIndexOf(". ", end)
                if (cut > i) end = cut + 2
            }
            out += text.substring(i, end)
            i = end
        }
        return out
    }

    /** Plays a short sample in a voice without choosing it. */
    fun sample(name: String) {
        val v = raw[name] ?: return
        gen++
        playIds = emptyList()
        cardId = 0
        partKey = ""
        use(v)
        tts.setPitch(1f)
        speaking = true
        tts.speak(t("This is how your cards will sound. People notice your nerves far less than you think."), TextToSpeech.QUEUE_FLUSH, null, "sample|$gen|0|0")
        // the chosen voice comes back for the next card
        pendingVoiceRestore = selected?.let { raw[it] } ?: defaultVoice
    }

    fun choose(name: String) {
        selected = name
        prefs.edit().putString("voice", name).apply()
        raw[name]?.let { use(it) }
        pendingVoiceRestore = null
        buildCast()
    }

    fun changeSpeed(s: Float) {
        speed = s
        prefs.edit().putFloat("speed", s).apply()
        if (ready) tts.setSpeechRate(s)
    }

    fun stop() {
        gen++
        pendingStart = null
        hush()
        silence()
        finished()
    }

    fun shutdown() {
        gen++
        silence(); letGo.shutdown()
        ReadingService.end(app)
        tts.shutdown()
        if (current === this) current = null
    }

    companion object {
        /** The live speaker, so the notification's Stop button can reach it. */
        @Volatile var current: Speaker? = null
    }
}
