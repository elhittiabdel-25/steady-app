package app.steady.live

/*
 * The places of the story as film sets: painted, with a floor people can stand on, a horizon, and a light that comes from somewhere.
 * All places in pictures are fractions of the painting, from its top left corner.
 */

/** @param horizon where the eye level of the painter is; [spots]: middle of the free floor, for upright pictures; [feet]: how low people stand in the frame; [side]: the light comes from the left (-1) or the right (1) */
class Place(val horizon: Float, val spots: FloatArray, val feet: Float, val side: Float, val high: Float, val key: FloatArray, val fill: FloatArray, val rim: FloatArray, val window: FloatArray? = null, val outside: Boolean = false)

/** The mood of the light: colour, how much colour is left, a beam from a window outside the frame, haze. */
class Grade(val r: Float, val g: Float, val b: Float, val sat: Float, val beam: FloatArray?, val haze: FloatArray, /** how light the people are kept */ val lift: Float = 1f)

object Sets {
    private fun c(a: Float, b: Float, c: Float) = floatArrayOf(a, b, c)
    private fun f(vararg v: Float) = v
    val places = mapOf(
        "airport" to Place(.61f, f(.50f, .42f, .58f), .88f, -.7f, .55f, c(.98f, 1f, 1.08f), c(.46f, .50f, .62f), c(.85f, .95f, 1.10f)),
        "bank" to Place(.44f, f(.87f), .90f, .8f, .50f, c(1.02f, .96f, .95f), c(.40f, .42f, .47f), c(1f, .74f, .74f)),
        "building" to Place(.55f, f(.47f, .36f), .88f, -.6f, .60f, c(1.04f, 1f, .86f), c(.43f, .41f, .35f), c(1f, .92f, .72f)),
        "cafe" to Place(.43f, f(.53f, .56f), .90f, -.7f, .50f, c(1.06f, .93f, .79f), c(.46f, .35f, .29f), c(1.05f, .74f, .48f)),
        "clinic" to Place(.39f, f(.80f), .90f, .8f, .55f, c(1.01f, 1.03f, .95f), c(.47f, .52f, .47f), c(.95f, 1f, .86f)),
        "gym" to Place(.43f, f(.50f, .34f, .62f), .88f, .7f, .55f, c(.96f, .95f, 1f), c(.31f, .33f, .43f), c(1.1f, .74f, .52f)),
        "hall" to Place(.57f, f(.50f), .88f, -.4f, .75f, c(1.08f, .95f, .70f), c(.50f, .39f, .24f), c(1.1f, .86f, .48f)),
        "home" to Place(.43f, f(.69f, .20f), .90f, .8f, .50f, c(1.05f, .96f, .82f), c(.46f, .39f, .33f), c(1.05f, .80f, .52f), f(.745f, .20f, .775f, .14f, .83f, .14f, .858f, .20f, .858f, .62f, .745f, .62f)),
        "mall" to Place(.575f, f(.50f), .88f, -.3f, .80f, c(.99f, 1.04f, 1.03f), c(.48f, .53f, .54f), c(.92f, 1.03f, 1.03f)),
        "medina" to Place(.60f, f(.43f, .54f), .89f, .6f, .60f, c(1.10f, 1f, .86f), c(.42f, .39f, .45f), c(1.05f, .90f, .70f), outside = true),
        "meeting" to Place(.47f, f(.86f, .13f), .91f, .8f, .50f, c(.94f, 1.02f, 1.07f), c(.37f, .42f, .48f), c(.72f, .95f, 1.05f), f(.512f, .155f, .67f, 0f, 1f, 0f, 1f, .735f, .512f, .635f)),
        "night" to Place(.42f, f(.27f), .90f, -.8f, .48f, c(.68f, .79f, 1.06f), c(.21f, .24f, .41f), c(.45f, .62f, 1.12f)),
        "office" to Place(.42f, f(.62f, .78f), .88f, -.8f, .45f, c(1.09f, .93f, .73f), c(.48f, .37f, .31f), c(1.1f, .82f, .54f)),
        "park" to Place(.41f, f(.38f, .62f), .88f, .6f, .65f, c(1.08f, 1.03f, .92f), c(.42f, .48f, .50f), c(.90f, 1f, .90f), outside = true),
        "riad" to Place(.46f, f(.17f, .83f), .91f, -.5f, .60f, c(1.08f, .91f, .70f), c(.44f, .33f, .27f), c(1.05f, .77f, .47f)),
        "showroom" to Place(.47f, f(.36f, .60f), .88f, -.6f, .60f, c(.99f, 1f, 1.02f), c(.44f, .46f, .52f), c(.85f, .92f, 1.05f)),
        "street" to Place(.62f, f(.40f, .90f), .90f, -.7f, .55f, c(1.04f, .96f, .85f), c(.42f, .39f, .41f), c(1f, .82f, .58f), outside = true),
        "terrace" to Place(.50f, f(.50f, .30f, .68f), .91f, .7f, .42f, c(1.06f, .80f, .65f), c(.43f, .30f, .39f), c(1.2f, .72f, .38f), outside = true),
        "tram" to Place(.46f, f(.50f), .90f, .7f, .55f, c(1.05f, 1.02f, .88f), c(.43f, .42f, .40f), c(1f, .98f, .84f)),
    )
    fun place(k: String) = places[k] ?: places.getValue("home")

    private fun h(v: Long) = floatArrayOf((v shr 16 and 255) / 255f, (v shr 8 and 255) / 255f, (v and 255) / 255f)
    private fun z(v: Long) = h(v) + floatArrayOf((v shr 24 and 255) / 255f)
    val grades = mapOf(
        "day" to Grade(1f, 1f, 1f, 1f, null, z(0x00000000)), "morning" to Grade(1.06f, 1f, .90f, 1.04f, h(0xFFE2A8), z(0x14FFB65C)), "cold" to Grade(.80f, .90f, 1.04f, .82f, h(0xBFD8FF), z(0x1C3C6CA8)),
        "evening" to Grade(1.04f, .82f, .66f, .96f, h(0xFFB067), z(0x24FF7A3C)), "dusk" to Grade(.92f, .74f, .86f, .92f, h(0xFF9A6B), z(0x22803C90)), "lamp" to Grade(.86f, .70f, .54f, .90f, h(0xFFC27A), z(0x1EFF9A3C), 1.12f),
        "moon" to Grade(.80f, .88f, 1.08f, .86f, h(0xA9C4FF), z(0x102848A0), 1.10f), "tense" to Grade(.86f, .94f, .84f, .70f, h(0xD8E8C0), z(0x20304028)), "night" to Grade(.50f, .60f, .86f, .66f, null, z(0x26203C78), 1.25f),
    )
    fun grade(k: String) = grades[k] ?: grades.getValue("day")
}

/**
 * Someone in the picture: what they do, where they are ([x]: across the frame, [z]: towards the camera), and whether they hold a phone.
 * For the one whose shoulder we look over, [x] is the side of the frame (-1, 1) and [z] how far from the lens they are.
 */
class Part(val who: String, val keys: List<Key>, var x: Float = .5f, var z: Float = 0f, val phone: Boolean = false, val weight: Float = 0f)

/** The camera of a closer shot, from its first to its last moment: angles, distance, lens, and where the eyes are in the frame. */
class Cam(val az: FloatArray, val el: FloatArray, val d: FloatArray, val fov: Float, val ex: Float, val ey: Float)

/** One shot, ready to be drawn. The director makes it (mind/Director.kt), FilmStage draws it. */
class Setup(
    /** empty, insert, close, medium, ots, wide, title */
    val kind: String, val place: String, val grade: String, val rain: Boolean, val cast: List<Part>, val over: Part?, val cam: Cam,
    val panA: Float, val panB: Float, val zoomA: Float, val zoomB: Float,
    /** who is speaking or thinking aloud, and how long the shot is expected to last */
    val speaker: String?, val speech: Speech?, val length: Float, val seed: Int,
    /** the camera goes on from the shot before */ val hold: Boolean, /** how much the camera shakes, and when */ val shake: Float = 0f,
    /** somebody walks about, led by the player's thumb */ val walk: Walk? = null,
) {
    val soft get() = kind == "close" || kind == "medium" || kind == "ots" || kind == "insert"
    val people get() = cast.map { it.who } + listOfNotNull(over?.who)
}
