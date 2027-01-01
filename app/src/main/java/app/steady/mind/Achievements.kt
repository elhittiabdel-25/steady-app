package app.steady.mind

/** Goals across the whole story. They're computed from what you've done, so they survive replays and backups. */
data class Achievement(val id: String, val title: String, val desc: String, val check: (MindStore) -> Boolean)

object Achievements {
    private fun MindStore.doneEps() = episodes.filter { isDone(it.id) }

    private fun MindStore.cleanEpisode(): Boolean = doneEps().any { e ->
        val picks = picks().filter { it.ep == e.id }
        picks.size >= e.scenes.count { !it.echo && it.needs.isEmpty() } && picks.all { it.tag == "resisted" }
    }

    private fun MindStore.timedResisted(n: Int): Boolean = picks().count { p ->
        p.tag == "resisted" && episode(p.ep)?.scenes?.firstOrNull { it.id == p.scene }?.timer != null
    } >= n

    private fun MindStore.allEndings(): Boolean = doneEps().any { endingsFound(it) >= endingsTotal(it) }

    fun all(m: MindStore): List<Achievement> = buildList {
        add(Achievement("first", "Pilot", "Finish your first episode.") { it.doneEps().isNotEmpty() })
        m.episodes.map { it.season }.distinct().forEach { s ->
            val topic = m.episodes.first { it.season == s }.topic
            add(Achievement("season$s", "Season $s complete", "Finish every episode of \"$topic\".") { st -> st.episodes.filter { it.season == s }.all { st.isDone(it.id) } })
        }
        add(Achievement("clean", "Clear head", "Resist the bias in every scene of one episode.") { it.cleanEpisode() })
        add(Achievement("pressure", "Cool under pressure", "Make the strong choice in a timed scene.") { it.timedResisted(1) })
        add(Achievement("pressure5", "Ice in your veins", "Make the strong choice in five timed scenes.") { it.timedResisted(5) })
        add(Achievement("voice", "Your own voice", "Reach 8/10 for \"Your own voice\".") { it.stat("voice") >= 8f })
        add(Achievement("calm", "Calm in the storm", "Reach 8/10 for \"Your calm\".") { it.stat("calm") >= 8f })
        add(Achievement("family", "Family first", "Reach 9/10 for family harmony.") { it.stat("family") >= 9f })
        add(Achievement("hamza", "Brothers", "Reach 8/10 with Hamza.") { it.stat("hamza") >= 8f })
        add(Achievement("savings", "Steady saver", "Finish with more than €12k in savings.") { it.stat("savings") > 12f && it.isDone("s1e5") })
        add(Achievement("replay", "Second look", "Replay an episode with different choices.") { it.replays() >= 1 })
        add(Achievement("paths", "Every path", "Find every ending line of one episode.") { it.allEndings() })
        add(Achievement("quiz", "Sharp memory", "Get a perfect score on 3 quizzes.") { it.quizBestCount() >= 3 })
        add(Achievement("game1", "Hands on", "Win your first playable moment.") { it.gamesWon() >= 1 })
        add(Achievement("game25", "Sharp eyes, steady hands", "Win 25 playable moments.") { it.gamesWon() >= 25 })
        if (m.missions.isNotEmpty()) { add(Achievement("walk1", "On your feet", "Find everything in a place you walk through.") { it.walksDone() >= 1 }); add(Achievement("walk12", "Every corner", "Find everything in all the places you walk through.") { it.walksDone() >= m.missions.size }) }
        add(Achievement("echo1", "It came back", "Live through a scene caused by something you did earlier.") { it.echoesLived() >= 1 })
        add(Achievement("echo10", "Everything counts", "Live through 10 of those scenes.") { it.echoesLived() >= 10 })
        add(Achievement("earned", "You earned this", "Take an option that was only open because of who you've been.") { it.earnedUsed() >= 1 })
        add(Achievement("case1", "Bias spotter", "Solve your first Case of the day.") { it.caseCorrect >= 1 })
        add(Achievement("case20", "Detective", "Spot the right idea in 20 cases.") { it.caseCorrect >= 20 })
        add(Achievement("streak7", "Every day", "Keep a 7-day Case of the day streak.") { it.caseBest >= 7 })
        add(Achievement("streak30", "A month of practice", "Keep a 30-day Case of the day streak.") { it.caseBest >= 30 })
    }

    fun unlocked(m: MindStore): List<Achievement> = all(m).filter { it.check(m) }
}
