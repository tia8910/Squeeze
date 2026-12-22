package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SportProgramTest {

    // Epoch day 4 was a Monday, so this is one too.
    private val monday = 4L + 7 * 2900

    private fun plan(
        d: Discipline, n: Int = 3, p: SportProfile, age: TrainingAge = TrainingAge.INTERMEDIATE, w: Int? = 1,
        years: Int? = 30, teen: Boolean = false, fit: EnduranceFit? = null, others: Set<Discipline> = emptySet(), days: List<Int>? = null,
    ) = HybridPlanner.plan(
        setOf(d) + others, n, Goal.RECOMP, age, weekInBlock = w, ageYears = years, teen = teen, trainingWeekdays = days,
        sports = SportContext(mapOf(d to p), if (fit == null) emptyMap() else mapOf(d to fit), monday),
    )

    private fun sessions(w: HybridWeek) = w.days.flatMap { it.sessions }
    private fun a(vararg x: Pair<String, String>) = SportProfile(x.toMap())

    /** Every way of answering a sport's questions, with "not answered" for each after the first. */
    private fun combos(d: Discipline, teen: Boolean): List<Map<String, String>> {
        val out = mutableListOf<Map<String, String>>()
        fun go(sofar: Map<String, String>, asked: Int) {
            val q = SportSetup.questions(d, sofar, teen).getOrNull(asked) ?: run { out += sofar; return }
            q.options.forEach { go(sofar + (q.id to it.id), asked + 1) }
        }
        go(emptyMap(), 0)
        return out.filter { it.isNotEmpty() }
    }

    @Test
    fun `every answer of every sport builds a sound week`() {
        val banned = Regex("[—–]|\\bnever\\b|\\bAI\\b|null", RegexOption.IGNORE_CASE)
        var weeks = 0
        for (d in Discipline.entries) for (teen in listOf(false, true)) for (c in combos(d, teen)) {
            for (age in TrainingAge.entries) for ((w, years) in listOf(1 to 30, 3 to 55, 4 to 70, 11 to 25)) {
                if (teen && w != 1) continue
                val week = plan(d, 3, SportProfile(c), age, w, if (teen) 15 else years, teen)
                weeks++
                val all = sessions(week)
                val tag = "$d $c $age w$w"
                assertEquals(3, all.size, tag)
                assertTrue(all.count { it.intensity == Intensity.HARD } <= HybridPlanner.hardBudget(age, if (teen) 0 else com.squeeze.core.model.OlderAdult.band(years)), tag)
                all.forEach { s ->
                    assertTrue(s.minutes in 15..260, "$tag ${s.title} ${s.minutes}")
                    assertTrue(s.items.size >= 1 && s.title.isNotBlank() && s.why.isNotBlank(), tag)
                    assertEquals(s.items.size, s.items.map { it.name }.toSet().size, "$tag ${s.items.map { it.name }}")
                    (s.items.map { it.name + " " + it.detail } + s.title + s.why).forEach { assertFalse(banned.containsMatchIn(it), "$tag: $it") }
                    s.timer?.let { t -> assertTrue(t.totalMs!! / 60_000 <= s.minutes, "$tag ${s.title}: timer ${t.totalMs!! / 60_000} of ${s.minutes}") }
                }
            }
        }
        assertTrue(weeks > 500, "$weeks")
    }

    @Test
    fun `profiles survive being saved and drop answers that no longer fit`() {
        val p = SportProfile(mapOf("game" to "FOOTBALL", "position" to "KEEPER", "place" to "SOLO"), matchDay = 5, since = 20000)
        assertEquals(p, SportProfile.decode(p.encode()))
        assertEquals(SportProfile(), SportProfile.decode(null))
        val moved = SportSetup.clean(Discipline.TEAM_SPORTS, p.copy(answers = p.answers + ("game" to "VOLLEYBALL")))
        assertNull(moved["position"])
        assertEquals("SOLO", moved["place"])
        assertNull(SportSetup.clean(Discipline.RUNNING, a("goal" to "MARATHON"), teen = true)["goal"])
    }

    @Test
    fun `a sport without answers keeps the general plan`() {
        for (d in Discipline.entries) assertEquals(
            HybridPlanner.plan(setOf(d), 3, Goal.RECOMP, TrainingAge.INTERMEDIATE, weekInBlock = 2),
            HybridPlanner.plan(setOf(d), 3, Goal.RECOMP, TrainingAge.INTERMEDIATE, weekInBlock = 2, sports = SportContext(monday = monday)),
        )
    }

    // ── Pace ─────────────────────────────────────────────────────────────────────────────

    @Test
    fun `paces follow a best time the way coaches set them`() {
        // A 20 minute 5 km runner: tempo about 4:15, intervals about 3:55, easy past 5:00.
        val fit = EnduranceFit.of(Discipline.RUNNING, emptyList(), monday, mark = 1200)
        assertEquals("4:15", Pace.of(Discipline.RUNNING, fit.threshold!!))
        assertEquals("3:55", Pace.of(Discipline.RUNNING, fit.threshold * 1.08))
        assertEquals("5:10 to 5:50 /km", Pace.easy(Discipline.RUNNING, fit))
        assertEquals(41.7, fit.raceMinutes(10.0, TrainingAge.ADVANCED)!!, 0.2)
        assertTrue(fit.raceMinutes(42.2, TrainingAge.NOVICE)!! > fit.raceMinutes(42.2, TrainingAge.ADVANCED)!!)
    }

    @Test
    fun `the log finds the same runner from easy and hard runs`() {
        fun log(vararg r: Triple<Int, Double, Intensity>) = r.mapIndexed { i, (m, km, x) -> SportEntry(monday - 3 - i * 3, m, km, x) }
        val hard = EnduranceFit.of(Discipline.RUNNING, log(Triple(20, 5.0, Intensity.HARD)), monday)
        val easy = EnduranceFit.of(Discipline.RUNNING, log(Triple(44, 8.0, Intensity.EASY), Triple(55, 10.0, Intensity.EASY), Triple(33, 6.0, Intensity.EASY)), monday)
        assertEquals(hard.threshold!!, easy.threshold!!, 0.9)
        // A typing slip (50 km in 20 minutes) and this week's runs are left out.
        assertNull(EnduranceFit.of(Discipline.RUNNING, listOf(SportEntry(monday - 2, 20, 50.0, Intensity.HARD), SportEntry(monday, 20, 5.0, Intensity.HARD)), monday).threshold)
        // One slow day does not pull a best time down.
        assertTrue(EnduranceFit.of(Discipline.RUNNING, log(Triple(60, 7.0, Intensity.EASY)), monday, mark = 1200).fromMark)
    }

    // ── Running ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `a race plan goes through its phases, tapers, and puts the race on its day`() {
        fun week(left: Int) = plan(Discipline.RUNNING, 4, a("goal" to "K10").copy(targetDay = monday + left * 7 + 6), w = 2)
        fun ctx(left: Int) = SportContext(mapOf(Discipline.RUNNING to a("goal" to "K10").copy(targetDay = monday + left * 7 + 6)), monday = monday)
        assertEquals(listOf(ProgramPhase.EVENT, ProgramPhase.TAPER, ProgramPhase.SHARPEN, ProgramPhase.BUILD, ProgramPhase.BASE), listOf(0, 1, 3, 6, 12).map { ctx(it).phase(Discipline.RUNNING, 2) })
        val race = week(0).days[6].sessions.single()
        assertEquals("Race day", race.title)
        assertTrue(sessions(week(0)).sumOf { it.minutes } - race.minutes < sessions(week(3)).sumOf { it.minutes } * 0.6)
        assertTrue(sessions(week(1)).sumOf { it.minutes } < sessions(week(3)).sumOf { it.minutes })
        // The day before the race is not a hard one.
        assertTrue(week(0).days[5].sessions.none { it.intensity == Intensity.HARD })
        // Once the day has passed, training goes on without one.
        assertNull(ctx(-1).weeksLeft(Discipline.RUNNING))
    }

    @Test
    fun `the long run builds on what was really done`() {
        fun long(longest: Int, left: Int = 9) = sessions(
            plan(
                Discipline.RUNNING, 4, a("goal" to "MARATHON").copy(targetDay = monday + left * 7), w = 6,
                fit = EnduranceFit(sessions = 12, longest = longest, weekly = 150, gap = 1),
            ),
        ).first { it.title.startsWith("Long") }.minutes
        assertTrue(long(60) <= 75, "${long(60)}")
        assertTrue(long(140) in 140..170, "${long(140)}")
        assertTrue(long(200) <= 175)
    }

    @Test
    fun `run to thirty minutes starts at its first step however old the block is`() {
        val p = a("goal" to "START").copy(since = monday)
        val first = sessions(plan(Discipline.RUNNING, 3, p, TrainingAge.NOVICE, w = 9))
        assertTrue(first.last().items.any { "8 × 1 min" in it.detail }, first.last().items.toString())
        val later = sessions(plan(Discipline.RUNNING, 3, p.copy(since = monday - 7 * 14), TrainingAge.NOVICE, w = 15))
        assertTrue(later.any { s -> s.items.any { "30 min running" in it.detail } })
    }

    @Test
    fun `two weeks away means an easy first week`() {
        val week = sessions(plan(Discipline.RUNNING, 4, a("goal" to "K5"), fit = EnduranceFit(sessions = 2, longest = 50, gap = 18)))
        assertTrue(week.none { it.intensity == Intensity.HARD })
    }

    @Test
    fun `sessions carry the runner's own pace`() {
        val fit = EnduranceFit.of(Discipline.RUNNING, listOf(SportEntry(monday - 2, 20, 5.0, Intensity.HARD)), monday)
        val own = sessions(plan(Discipline.RUNNING, 4, a("goal" to "K5"), w = 2, fit = fit)).flatMap { it.items }
        assertTrue(own.any { "/km" in it.detail })
        // Also without a goal: the log alone is enough.
        val general = sessions(HybridPlanner.plan(setOf(Discipline.RUNNING), 3, Goal.CUT, TrainingAge.INTERMEDIATE, sports = SportContext(fitness = mapOf(Discipline.RUNNING to fit), monday = monday)))
        assertTrue(general.flatMap { it.items }.any { "/km" in it.detail })
    }

    // ── Swimming and cycling ─────────────────────────────────────────────────────────────

    @Test
    fun `a fifty meter pool gets lengths it can swim`() {
        for (goal in listOf("TECHNIQUE", "DISTANCE", "FAST", "OPEN")) for (w in 1..8) {
            val text = sessions(plan(Discipline.SWIMMING, 3, a("goal" to goal, "pool" to "50"), w = w)).flatMap { it.items }.joinToString { it.detail }
            assertFalse("× 25 m" in text, text)
        }
    }

    @Test
    fun `cycling speaks in watts once it has them`() {
        val fit = EnduranceFit.of(Discipline.CYCLING, emptyList(), monday, mark = 200)
        val text = sessions(plan(Discipline.CYCLING, 3, a("goal" to "FAST"), TrainingAge.NOVICE, fit = fit)).flatMap { it.items }.joinToString { it.detail }
        assertTrue("110 to 150 W" in text, text)
    }

    // ── Skill sports ─────────────────────────────────────────────────────────────────────

    @Test
    fun `a match sits on its day with nothing heavy the day before`() {
        for (day in 0..6) for (n in 3..5) {
            val week = plan(Discipline.TEAM_SPORTS, n, a("game" to "FOOTBALL", "position" to "FORWARD").copy(matchDay = day), others = setOf(Discipline.GYM))
            assertEquals("Match day", week.days[day].sessions.single().title, "$day $n")
            assertEquals(n, week.trainingDays)
            val before = week.days[(day + 6) % 7].sessions
            // With five days in seven, one light day before a match cannot always be found.
            if (n <= 4) assertTrue(before.none { it.intensity == Intensity.HARD || WeekScheduler.legDay(it) }, "$day $n ${before.map { it.title }}")
        }
    }

    @Test
    fun `a missed match is not moved to another day`() {
        val week = plan(Discipline.TEAM_SPORTS, 3, a("game" to "FOOTBALL").copy(matchDay = 0))
        assertFalse(0 in WeekRepair.missed(week, 3, emptySet()))
        val ahead = plan(Discipline.TEAM_SPORTS, 3, a("game" to "FOOTBALL").copy(matchDay = 5))
        val fixed = WeekRepair.repair(ahead, 4, emptySet(), WeekEdits(move = true, extra = setOf(4, 6)))
        assertEquals("Match day", fixed.week.days[5].sessions.first().title)
    }

    @Test
    fun `the position changes the work and the theme moves on`() {
        fun names(pos: String) = sessions(plan(Discipline.TEAM_SPORTS, 2, a("game" to "FOOTBALL", "position" to pos, "place" to "SOLO"))).flatMap { it.items }.map { it.name }.toSet()
        assertTrue("Finishing" in names("FORWARD") && "Finishing" !in names("KEEPER"))
        assertNotEquals(SkillPrograms.theme("BOXING", 0, TrainingAge.NOVICE), SkillPrograms.theme("BOXING", 1, TrainingAge.NOVICE))
        val box = sessions(plan(Discipline.MARTIAL_ARTS, 2, a("style" to "BOXING", "place" to "SOLO"))).first()
        assertEquals(6, assertNotNull(box.timer).rounds)
    }

    @Test
    fun `hangboard rules hold inside the climbing program`() {
        fun hangs(age: TrainingAge, years: Int, teen: Boolean = false) = sessions(plan(Discipline.CLIMBING, 2, a("style" to "BOULDER", "need" to "STRENGTH"), age, years = years, teen = teen)).any { s -> s.items.any { it.name == "Hangboard" } }
        assertTrue(hangs(TrainingAge.ADVANCED, 30))
        assertFalse(hangs(TrainingAge.NOVICE, 30) || hangs(TrainingAge.ADVANCED, 16, true) || hangs(TrainingAge.ADVANCED, 60))
    }

    // ── Studio and conditioning ──────────────────────────────────────────────────────────

    @Test
    fun `the test workout comes back the same every block`() {
        for ((d, p) in listOf(Discipline.HIIT to a("goal" to "BURN", "kit" to "NONE"), Discipline.CROSSFIT to a("goal" to "ENGINE", "kit" to "BOX"))) {
            fun test(w: Int) = sessions(plan(d, 2, p, w = w)).firstOrNull { "test" in it.title }?.items?.filterNot(PowerTraining::isPower)
            val interval = Deload.interval(TrainingAge.INTERMEDIATE, false)
            assertNotNull(test(1))
            assertEquals(test(1), test(1 + interval))
            assertNull(test(2))
        }
    }

    // ── The card ─────────────────────────────────────────────────────────────────────────

    @Test
    fun `the card says where the program is and what it sees`() {
        val p = a("goal" to "HALF").copy(targetDay = monday + 28, since = monday - 28)
        val fit = EnduranceFit.of(Discipline.RUNNING, listOf(SportEntry(monday - 2, 26, 5.0, Intensity.HARD)), monday)
        val ctx = SportContext(mapOf(Discipline.RUNNING to p), mapOf(Discipline.RUNNING to fit), monday)
        val read = assertNotNull(SportReads.of(Discipline.RUNNING, ctx, TrainingAge.NOVICE, 30, 5, monday))
        assertTrue(read.line.startsWith("4 weeks to go"), read.line)
        assertEquals(0.5f, read.progress!!, 0.01f)
        assertTrue(read.paces.any { it.first == "Race" })
        assertTrue(read.notes.any { "is short for this" in it }, read.notes.toString())
        for (d in Discipline.entries) for (c in combos(d, false)) {
            val r = assertNotNull(SportReads.of(d, SportContext(mapOf(d to SportProfile(c)), monday = monday), TrainingAge.INTERMEDIATE, 30, 3, monday + 2))
            assertTrue(r.title.isNotBlank() && r.line.isNotBlank())
        }
    }
}
