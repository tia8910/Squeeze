package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HybridAthleteTest {

    private val monday = 4L + 7 * 2900

    private fun plan(
        d: Discipline, n: Int, p: SportProfile, age: TrainingAge = TrainingAge.INTERMEDIATE, w: Int? = 2, others: Set<Discipline> = emptySet(),
        fit: EnduranceFit? = null, years: Int = 30, teen: Boolean = false, goal: Goal = Goal.RECOMP,
    ) = HybridPlanner.plan(
        others + d, n, goal, age, weekInBlock = w, ageYears = years, teen = teen,
        sports = SportContext(mapOf(d to p), fit?.let { mapOf(d to it) }.orEmpty(), monday),
    )

    private fun all(w: HybridWeek) = w.days.flatMap { it.sessions }
    private fun a(vararg x: Pair<String, String>) = SportProfile(x.toMap())
    private fun roles(w: HybridWeek) = all(w).groupingBy { it.role }.eachCount()

    @Test
    fun `a hybrid week holds both and the goal decides which leads`() {
        for (goal in listOf("BOTH", "STRONG", "FAST")) for (n in 3..6) {
            val r = roles(plan(Discipline.HYBRID, n, a("goal" to goal)))
            assertEquals(n, r.values.sum(), "$goal $n")
            assertTrue((r[Discipline.GYM] ?: 0) >= 1 && (r[Discipline.RUNNING] ?: 0) >= 1, "$goal $n $r")
        }
        val strong = roles(plan(Discipline.HYBRID, 4, a("goal" to "STRONG")))
        val fast = roles(plan(Discipline.HYBRID, 4, a("goal" to "FAST")))
        assertTrue(strong.getValue(Discipline.GYM) > fast.getValue(Discipline.GYM))
        assertTrue(fast.getValue(Discipline.RUNNING) > strong.getValue(Discipline.RUNNING))
        // What holds the user back comes in with fewer days.
        assertTrue(Discipline.HYBRID in roles(plan(Discipline.HYBRID, 3, a("goal" to "BOTH", "need" to "LEGS"))))
        assertFalse(Discipline.HYBRID in roles(plan(Discipline.HYBRID, 3, a("goal" to "BOTH"))))
    }

    @Test
    fun `hard runs stay off the day after leg day`() {
        for (d in listOf(Discipline.HYBRID, Discipline.HYROX)) for (n in 3..5) for (age in TrainingAge.entries) for (w in 1..12) {
            val week = plan(d, n, a("goal" to if (d == Discipline.HYROX) "FIT" else "BOTH"), age, w)
            assertEquals(0, WeekScheduler.legClashes(week.days.filter { !it.rest }.associate { it.index to it.sessions.first() }), "$d $n $age $w")
            assertTrue(all(week).count { it.intensity == Intensity.HARD } <= HybridPlanner.hardBudget(age))
        }
    }

    @Test
    fun `a lifting day leaves room for the endurance work`() {
        for (d in listOf(Discipline.HYBRID, Discipline.HYROX)) for (n in 2..6) for (age in TrainingAge.entries) for (w in listOf(1, 3, 6, 10)) {
            all(plan(d, n, a("goal" to if (d == Discipline.HYROX) "FIT" else "BOTH"), age, w)).filter { it.role == Discipline.GYM }.forEach { s ->
                assertTrue(s.items.filter { it.group != null && it.prescription != null }.sumOf { it.prescription!!.sets } <= 15 + 6, "$d $n $age $w")
                assertTrue(s.minutes <= 80, "$d $n $age $w ${s.minutes}")
            }
        }
        val race = plan(Discipline.HYROX, 5, a("goal" to "FIRST").copy(targetDay = monday + 5))
        assertEquals(1, all(race).count { it.role == Discipline.GYM })
        assertTrue(race.days[6].sessions.none { it.role == Discipline.GYM })
    }

    @Test
    fun `lifting is logged as lifting and runs as runs`() {
        val week = all(plan(Discipline.HYBRID, 5, a("goal" to "BOTH")))
        assertTrue(week.filter { it.role == Discipline.GYM }.all { s -> s.sport == Sport.STRENGTH && s.items.count { it.prescription != null && it.group != null } >= 4 })
        assertTrue(week.any { it.sport == Sport.RUNNING } && week.any { it.sport == Sport.HYBRID })
        assertEquals(Sport.CYCLING, all(plan(Discipline.HYBRID, 3, a("goal" to "BOTH", "engine" to "BIKE"))).first { it.role.kind == DisciplineKind.ENDURANCE }.sport)
        val s = week.first { it.role == Discipline.GYM }
        assertTrue(blocksOf(s.items, s.discipline).any { it.first == MoveBlock.WEIGHTS })
    }

    @Test
    fun `a sport the user already trains is not planned twice`() {
        val gym = plan(Discipline.HYBRID, 5, a("goal" to "BOTH"), others = setOf(Discipline.GYM))
        assertTrue(all(gym).none { it.discipline == Discipline.HYBRID && it.role == Discipline.GYM })
        val run = plan(Discipline.HYROX, 6, a("goal" to "FIT"), others = setOf(Discipline.RUNNING))
        assertTrue(all(run).none { it.discipline == Discipline.HYROX && it.role == Discipline.RUNNING })
    }

    @Test
    fun `a race counts back through its phases to its own day`() {
        fun at(left: Int, n: Int = 4, w: Int = 2) = plan(Discipline.HYROX, n, a("goal" to "FASTER", "weights" to "MO", "kit" to "RACE").copy(targetDay = monday + left * 7 + 5), w = w)
        val race = at(0).days[5].sessions.single()
        assertEquals("HYROX race day", race.title)
        assertTrue(race.items.any { "152 kg" in it.detail })
        assertTrue(all(at(0)).filter { it.day == null }.all { it.intensity == Intensity.EASY })
        assertTrue(at(0).days[4].sessions.none { WeekScheduler.legDay(it) })
        assertTrue(all(at(1)).sumOf { it.minutes } < all(at(3)).sumOf { it.minutes })
        assertTrue((2..4).flatMap { l -> (1..3).flatMap { all(at(l, w = it)) } }.any { it.title == "HYROX, half race" && it.items.size >= 11 })
    }

    @Test
    fun `stations follow the kit the weights and the level`() {
        fun text(p: SportProfile, age: TrainingAge = TrainingAge.ADVANCED, teen: Boolean = false) =
            (1..12).flatMap { all(plan(Discipline.HYROX, 4, p, age, it, teen = teen, years = if (teen) 15 else 30)) }.flatMap { it.items }.joinToString { "${it.name} ${it.detail}" }
        assertTrue("102 kg with the sled" in text(a("goal" to "FIT", "weights" to "WO", "kit" to "RACE")))
        val home = text(a("goal" to "FIT", "weights" to "MO", "kit" to "HOME"))
        assertFalse("kg with the sled" in home || "kg sandbag" in home, home)
        assertFalse(" kg" in text(a("goal" to "FIT"), teen = true).replace(Regex("Medicine.*?,"), ""))
        // All eight stations come up within a few weeks.
        val names = text(a("goal" to "FIT", "kit" to "RACE"))
        listOf("SkiErg", "Sled push", "Sled pull", "Burpee broad jumps", "Rowing", "Farmer carry", "Sandbag lunges", "Wall balls").forEach { assertTrue(it in names, it) }
    }

    @Test
    fun `the log sets the pace and the finish time`() {
        val fit = EnduranceFit.of(Discipline.RUNNING, listOf(SportEntry(monday - 2, 25, 5.0, Intensity.HARD)), monday)
        val p = a("goal" to "FASTER").copy(targetDay = monday + 70)
        assertTrue(all(plan(Discipline.HYROX, 4, p, w = 2, fit = fit)).filter { it.role == Discipline.HYROX }.flatMap { it.items }.any { "/km" in it.detail })
        val read = assertNotNull(SportReads.of(Discipline.HYROX, SportContext(mapOf(Discipline.HYROX to p), mapOf(Discipline.HYROX to fit), monday), TrainingAge.INTERMEDIATE, 30, 2, monday))
        assertTrue(read.paces.any { it.first == "Race" } && read.notes.any { it.startsWith("Raced today, about 1:") }, read.toString())
        assertTrue(HybridAthlete.raceMinutes(fit.threshold!!, TrainingAge.INTERMEDIATE) in 80..100)
    }

    @Test
    fun `the week moves on and the test comes back the same`() {
        val p = a("goal" to "BOTH")
        assertNotEquals(all(plan(Discipline.HYBRID, 5, p, w = 2)), all(plan(Discipline.HYBRID, 5, p, w = 3)))
        for ((d, x) in listOf(Discipline.HYBRID to p, Discipline.HYROX to a("goal" to "FIT"))) {
            fun test(w: Int) = all(plan(d, 5, x, w = w)).firstOrNull { "test" in it.title }?.items?.map { it.name }
            assertNotNull(test(1))
            assertEquals(test(1), test(5))
            assertEquals(null, test(2))
        }
    }

    @Test
    fun `the engine's best time is read in its own unit`() {
        assertEquals(MarkKind.CYCLE_WATTS, SportSetup.mark(Discipline.HYBRID, mapOf("engine" to "BIKE")))
        val moved = SportSetup.clean(Discipline.HYBRID, a("goal" to "BOTH", "engine" to "BIKE").copy(mark = 1500))
        assertEquals(null, moved.mark)
        assertEquals(1500, SportSetup.clean(Discipline.HYROX, a("goal" to "FIT").copy(mark = 1500)).mark)
    }
}
