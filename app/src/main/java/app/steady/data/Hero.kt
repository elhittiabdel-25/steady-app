package app.steady.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import app.steady.BuildConfig

/**
 * Who you play in the public game: a man or a woman, how they look, what they are called, what you want to work on, and how much time you get.
 * The private app keeps its own hero: there, nothing of this is used.
 */
object Hero {
    /** a colour to choose. [r],[g],[b]: skin and hair are multiplied with it, clothes take it */
    class Tone(val name: String, val r: Float, val g: Float, val b: Float) { val swatch get() = androidx.compose.ui.graphics.Color(r.coerceAtMost(1f), g.coerceAtMost(1f), b.coerceAtMost(1f)) }
    val skins = listOf(Tone("Fair", 1.16f, 1.20f, 1.24f), Tone("Light brown", 1f, 1f, 1f), Tone("Tan", .84f, .79f, .74f), Tone("Brown", .64f, .57f, .51f), Tone("Dark brown", .45f, .38f, .34f))
    val hairs = listOf(Tone("Black", 1f, 1f, 1f), Tone("Dark brown", 1.9f, 1.45f, 1.05f), Tone("Brown", 3.0f, 2.15f, 1.35f), Tone("Grey", 3.7f, 5.1f, 5.0f))
    val scarves = listOf(Tone("Sand", .74f, .66f, .60f), Tone("White", .90f, .89f, .86f), Tone("Black", .13f, .13f, .15f), Tone("Navy", .16f, .22f, .38f), Tone("Rose", .80f, .54f, .55f), Tone("Olive", .44f, .47f, .31f), Tone("Burgundy", .42f, .13f, .18f))
    val clothes = listOf(Tone("Navy", .19f, .26f, .40f), Tone("Black", .13f, .13f, .15f), Tone("Green", .17f, .36f, .29f), Tone("Burgundy", .42f, .14f, .19f), Tone("Sand", .72f, .62f, .48f), Tone("Grey", .46f, .49f, .53f), Tone("Sky", .42f, .60f, .76f))
    /** what you want to get better at: the season that begins with it */
    class Goal(val name: String, val about: String, val seasons: List<Int>)
    val goals = listOf(Goal("Deciding better", "Work, money, first impressions", listOf(1, 5)), Goal("Staying calm", "Anger, stress, bad nights", listOf(2, 8)), Goal("Saying no", "Pressure, favours, other people", listOf(3, 7)), Goal("Keeping good habits", "Phone, gym, putting things off", listOf(4)), Goal("Handling money", "Spending, saving, tips from friends", listOf(6)), Goal("Seeing through what you read", "News, rumours, numbers", listOf(9)))

    val on = BuildConfig.GAME_ONLY
    var version by mutableIntStateOf(0); private set
    @Volatile var woman = false; private set
    @Volatile var skin = 1; private set
    @Volatile var hair = 0; private set
    @Volatile var scarf = 0; private set
    @Volatile var cloth = 0; private set
    @Volatile var glasses = false; private set
    /** 0 relaxed: no clocks, 1 as the story wants it, 2 every choice against the clock */
    @Volatile var pace = 1; private set
    @Volatile var goal = -1; private set
    @Volatile var name = ""; private set
    /** chosen for the first time: the app watches this to leave the first screen */
    var made by androidx.compose.runtime.mutableStateOf(false); private set
    /** the name when you gave none */
    val called: String get() = name.ifBlank { if (woman) (if (Lang.ar) "سميرة" else "Samira") else (if (Lang.ar) "سمير" else "Samir") }

    private fun prefs(c: Context) = c.getSharedPreferences("hero", Context.MODE_PRIVATE)
    fun start(c: Context) {
        if (!on) return
        val p = prefs(c); woman = p.getBoolean("woman", false); skin = p.getInt("skin", 1).coerceIn(skins.indices); hair = p.getInt("hair", 0).coerceIn(hairs.indices); scarf = p.getInt("scarf", 0).coerceIn(scarves.indices); cloth = p.getInt("cloth", 0).coerceIn(clothes.indices)
        glasses = p.getBoolean("glasses", false); pace = p.getInt("pace", 1).coerceIn(0, 2); goal = p.getInt("goal", -1); name = p.getString("name", "") ?: ""; made = p.getBoolean("made", false)
    }
    fun change(c: Context, woman: Boolean = this.woman, skin: Int = this.skin, hair: Int = this.hair, scarf: Int = this.scarf, cloth: Int = this.cloth, glasses: Boolean = this.glasses, pace: Int = this.pace, goal: Int = this.goal, name: String = this.name, made: Boolean = this.made) {
        if (this.name != name.take(20)) Lang.forget()
        this.woman = woman; this.skin = skin; this.hair = hair; this.scarf = scarf; this.cloth = cloth; this.glasses = glasses; this.pace = pace; this.goal = goal; this.name = name.take(20); this.made = made
        prefs(c).edit().putBoolean("woman", woman).putInt("skin", skin).putInt("hair", hair).putInt("scarf", scarf).putInt("cloth", cloth).putBoolean("glasses", glasses).putInt("pace", pace).putInt("goal", goal).putString("name", this.name).putBoolean("made", made).apply()
        version++
    }

    private val self = mapOf("you" to "youw", "yassine" to "yasmine")
    /** whose body and voice this person of the story has: a woman plays with her own, and her best friend is a woman too */
    fun body(who: String): String = if (woman) self[who] ?: who else who
    /** the name in the story becomes the name you chose */
    fun named(s: String): String = if (!on || name.isBlank()) s else s.replace("Samira", name).replace("Samir", name).replace("سميرة", name).replace("سمير", name)

    private val one = floatArrayOf(1f, 1f, 1f, 0f)
    /** the colour of one piece of the hero: [mat] 0 skin, 2 hair, 1 cloth; [tex] which picture it wears. Fourth number: 0 multiply, 1 replace */
    fun tint(mat: Int, tex: Int): FloatArray {
        if (!on) return one
        fun t(o: Tone, a: Float, by: Float = 1f) = floatArrayOf(o.r * by, o.g * by, o.b * by, a)
        return when {
            mat == 0 -> t(skins[skin], 0f)
            mat == 2 -> t(hairs[hair], 0f)
            mat == 1 && tex < 0 -> if (cloth == 0) one else t(clothes[cloth], 2f, 1 / .24f)
            mat == 1 && woman && (tex == 4 || tex == 5) -> if (cloth == 0) one else t(clothes[cloth], 1f, 1 / .252f)
            mat == 1 && woman && tex == 6 -> if (scarf == 0) one else t(scarves[scarf], 1f, 1 / .668f)
            mat == 1 && !woman && tex == 5 -> if (cloth == 0) one else t(clothes[cloth], 1f, 1 / .258f)
            else -> one
        }
    }
}
