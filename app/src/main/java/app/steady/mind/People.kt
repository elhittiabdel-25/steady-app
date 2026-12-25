package app.steady.mind

/** The people whose opinion of you carries from season to season. */
object People {
    data class Person(val who: String, val name: String, val role: String)

    val all = listOf(
        Person("hamza", "Hamza", "Your brother"),
        Person("salma", "Salma", "Your sister"),
        Person("mum", "Mum", "Your mother"),
        Person("yassine", "Yassine", "Your oldest friend"),
        Person("christian", "Christian", "Your manager"),
        Person("nadia", "Nadia", "Your colleague and friend"),
    )

    fun name(who: String) = all.firstOrNull { it.who == who }?.name ?: mapOf("theo" to "Théo", "ines" to "Inès", "lea" to "Léa", "vendor" to "The vendor")[who] ?: who.replaceFirstChar { it.uppercase() }

    /** A word for how things stand. */
    fun level(t: Float) = when {
        t >= 10 -> "Very close"
        t >= 5 -> "Close"
        t >= 2 -> "Warm"
        t > -2 -> "Neutral"
        t > -5 -> "Strained"
        else -> "Distant"
    }
}
