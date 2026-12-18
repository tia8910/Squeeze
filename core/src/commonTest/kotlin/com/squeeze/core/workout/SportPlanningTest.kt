package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.Teen
import com.squeeze.core.model.TrainingAge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Sport by sport planning: block progression, the hard day budget and the week's layout. */
class SportPlanningTest {

    private fun sessions(week: HybridWeek) = week.days.flatMap { it.sessions }
    private fun items(week: HybridWeek) = sessions(week).flatMap { it.items }
    private fun lifts(week: HybridWeek) = items(week).filterNot(PowerTraining::isPower)

    // ── Gym and calisthenics through a block ────────────────────────────────────────────

    @Test
    fun `gym volume and effort build through the block`() {
        fun week(w: Int, teen: Boolean = false) =
            HybridPlanner.plan(setOf(Discipline.GYM), 4, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE, weekInBlock = w, teen = teen)
        val first = week(1)
        val fourth = week(4)
        assertTrue(fourth.weeklySets().values.sum() > first.weeklySets().values.sum())
        val rirFirst = items(first).mapNotNull { it.prescription?.rir }.average()
        val rirFourth = items(fourth).mapNotNull { it.prescription?.rir }.average()
        assertTrue(rirFourth < rirFirst, "$rirFirst -> $rirFourth")
        assertTrue(lifts(fourth).all { it.prescription!!.rir >= 1 })
        assertTrue(fourth.notes.any { it.startsWith("Strength this week") }, fourth.notes.toString())
        // Cards say what the numbers say.
        lifts(fourth).forEach { assertEquals(it.prescription!!.summary, it.detail) }
        // Teens hold their volume and stay at two or more in the tank.
        val teen = week(4, teen = true)
        assertEquals(week(1, teen = true).weeklySets(), teen.weeklySets())
        assertTrue(lifts(teen).all { it.prescription!!.rir >= Teen.MIN_RIR })
    }

    @Test
    fun `a calisthenics skill is practised in every session of a short week`() {
        val skill = Calisthenics.skills.first { it.id == "front_lever" }
        val week = HybridPlanner.plan(
            setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE, skill = skill, skillLevel = 2,
        )
        sessions(week).forEach { s ->
            val first = s.items.first { !PowerTraining.isPower(it) }
            assertEquals("Front lever: Tuck front lever", first.name)
            assertTrue(first.hold && first.prescription!!.restSeconds >= 120)
        }
    }

    // ── Endurance ────────────────────────────────────────────────────────────────────────

    private fun runs(w: Int?, n: Int = 4, age: TrainingAge = TrainingAge.INTERMEDIATE, d: Discipline = Discipline.RUNNING) =
        sessions(HybridPlanner.plan(setOf(d), n, Goal.RECOMP, age, weekInBlock = w))

    @Test
    fun `endurance stays about 80 percent easy`() {
        for (age in TrainingAge.entries) for (n in 1..5) for (d in listOf(Discipline.RUNNING, Discipline.CYCLING, Discipline.SWIMMING)) {
            val week = runs(1, n, age, d)
            val hard = week.filter { it.intensity == Intensity.HARD }
            assertTrue(hard.size <= maxOf(1, n / 2), "$d $age $n: ${week.map { it.title }}")
            // Session time, warm-ups and recoveries included: the hard part itself is about 20%.
            if (n >= 3) assertTrue(hard.sumOf { it.minutes } <= week.sumOf { it.minutes } * 0.4, "$d $age $n")
        }
        // A novice on two runs a week builds the base first: no hard session.
        assertTrue(runs(1, 2, TrainingAge.NOVICE).none { it.intensity == Intensity.HARD })
    }

    @Test
    fun `the quality session alternates tempo and intervals and grows`() {
        fun quality(w: Int) = runs(w).first { it.intensity == Intensity.HARD }
        assertTrue(quality(1).title.startsWith("Tempo"))
        assertTrue(quality(2).title.startsWith("Intervals"))
        assertTrue(quality(3).title.startsWith("Tempo"))
        assertNotEquals(quality(1).items[1].detail, quality(3).items[1].detail)
        // The easy week has none.
        assertTrue(runs(4).none { it.intensity == Intensity.HARD })
        // An intermediate runner gets strides on an easy day.
        assertTrue(runs(1).any { s -> s.items.any { it.name == "Strides" } })
    }

    @Test
    fun `every swim starts with technique`() {
        for (age in TrainingAge.entries) {
            val swims = runs(1, 3, age, Discipline.SWIMMING)
            assertTrue(swims.all { s -> s.items.any { "drill" in it.name.lowercase() || "drill" in it.detail } }, "$age")
        }
        assertTrue(runs(1, 3, TrainingAge.NOVICE, Discipline.SWIMMING).any { s -> s.items.any { it.name == "Kick set" } })
    }

    // ── Hard days ────────────────────────────────────────────────────────────────────────

    @Test
    fun `hard days stay inside the budget for the experience`() {
        val mix = setOf(Discipline.HIIT, Discipline.CROSSFIT, Discipline.RUNNING)
        for (age in TrainingAge.entries) {
            val week = HybridPlanner.plan(mix, 6, Goal.CUT, age)
            val hard = sessions(week).count { it.intensity == Intensity.HARD }
            assertTrue(hard <= HybridPlanner.hardBudget(age), "$age: $hard ${sessions(week).map { it.title }}")
        }
        val novice = HybridPlanner.plan(mix, 6, Goal.CUT, TrainingAge.NOVICE)
        assertTrue(sessions(novice).any { it.why.startsWith("A steadier session") })
        assertTrue(novice.notes.any { it.startsWith("Hard days are capped") }, novice.notes.toString())
    }

    @Test
    fun `a novice crossfit WOD is scaled`() {
        val week = HybridPlanner.plan(setOf(Discipline.CROSSFIT), 2, Goal.RECOMP, TrainingAge.NOVICE)
        val text = items(week).joinToString { it.detail }
        assertFalse("pull-ups" in text || "box jumps" in text, text)
    }

    @Test
    fun `the crossfit strength piece gets heavier through the block`() {
        fun strength(w: Int) = items(HybridPlanner.plan(setOf(Discipline.CROSSFIT), 2, Goal.RECOMP, TrainingAge.ADVANCED, weekInBlock = w))
            .first { it.name == "Strength" }.detail
        assertTrue(strength(1).startsWith("5 × 5"))
        assertTrue(strength(3).startsWith("5 × 3"), strength(3))
    }

    // ── Skill sports and mobility ────────────────────────────────────────────────────────

    @Test
    fun `a third practice is technique, not another hard day`() {
        val week = HybridPlanner.plan(setOf(Discipline.TEAM_SPORTS), 3, Goal.RECOMP, TrainingAge.INTERMEDIATE)
        val practice = sessions(week)
        assertEquals(2, practice.count { it.intensity == Intensity.HARD })
        assertTrue(practice.any { it.title.endsWith("technique") })
        assertTrue(practice.flatMap { it.items }.any { it.name == "Sprints and cuts" })
    }

    @Test
    fun `hangboard work is for experienced adult climbers`() {
        fun hangs(age: TrainingAge, teen: Boolean = false, years: Int? = null) =
            items(HybridPlanner.plan(setOf(Discipline.CLIMBING), 2, Goal.RECOMP, age, teen = teen, ageYears = years)).any { it.name == "Hangboard" }
        assertTrue(hangs(TrainingAge.ADVANCED))
        assertFalse(hangs(TrainingAge.NOVICE))
        assertFalse(hangs(TrainingAge.ADVANCED, teen = true, years = 16))
        assertFalse(hangs(TrainingAge.ADVANCED, years = 60))
    }

    @Test
    fun `yoga works on what the rest of the week loads`() {
        val week = HybridPlanner.plan(setOf(Discipline.YOGA, Discipline.RUNNING), 4, Goal.RECOMP, TrainingAge.INTERMEDIATE)
        assertTrue(items(week).any { it.name == "Wide-leg forward fold" })
        val alone = HybridPlanner.plan(setOf(Discipline.YOGA), 2, Goal.RECOMP, TrainingAge.INTERMEDIATE)
        assertEquals("Savasana", sessions(alone).first().items.last().name)
        assertTrue(items(alone).none { it.name == "Wide-leg forward fold" })
    }

    @Test
    fun `novice pilates gets the easier versions`() {
        val week = HybridPlanner.plan(setOf(Discipline.PILATES), 2, Goal.RECOMP, TrainingAge.NOVICE)
        val names = items(week).map { it.name }
        assertTrue("Half roll-back" in names && "Roll-up" !in names, names.toString())
    }

    // ── Layout ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `hard runs stay off the day after legs, on the user's own weekdays`() {
        val week = HybridPlanner.plan(
            setOf(Discipline.GYM, Discipline.RUNNING), 4, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE,
            trainingWeekdays = listOf(0, 1, 2, 3),
        )
        assertEquals(listOf(0, 1, 2, 3), week.days.filter { !it.rest }.map { it.index })
        val byDay = week.days.associate { it.index to it.sessions.firstOrNull() }.filterValues { it != null }.mapValues { it.value!! }
        assertEquals(0, WeekScheduler.legClashes(byDay), week.days.map { d -> d.sessions.map { it.title } }.toString())
        assertTrue(week.notes.any { it.startsWith("Hard runs, rides and games stay off") }, week.notes.toString())
    }

    @Test
    fun `strength days that share muscles are not back to back when the week allows`() {
        for (days in 2..3) {
            val week = HybridPlanner.plan(setOf(Discipline.GYM), days, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE)
            val on = week.days.filter { !it.rest }.map { it.index }
            on.zipWithNext().forEach { (a, b) -> assertTrue(b - a >= 2, "$days days: $on") }
        }
    }

    @Test
    fun `the long session goes on the weekend when the week has one`() {
        val week = HybridPlanner.plan(setOf(Discipline.RUNNING), 5, Goal.RECOMP, TrainingAge.INTERMEDIATE)
        val longDay = week.days.first { d -> d.sessions.any { it.title.startsWith("Long") } }.index
        assertTrue(longDay >= 5, "long run on day $longDay")
    }
}
