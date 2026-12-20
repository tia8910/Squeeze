package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.OlderAdult
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeloadAndAgeTest {

    private fun items(week: HybridWeek) = week.days.flatMap { d -> d.sessions.flatMap { it.items } }
    private fun prescribed(week: HybridWeek) = items(week).mapNotNull { it.prescription }

    // ── Deload ───────────────────────────────────────────────────────────────────────────

    @Test
    fun `the block length follows training age, and endurance makes it four`() {
        assertEquals(6, Deload.interval(TrainingAge.NOVICE))
        assertEquals(5, Deload.interval(TrainingAge.INTERMEDIATE))
        assertEquals(4, Deload.interval(TrainingAge.ADVANCED))
        assertEquals(4, Deload.interval(TrainingAge.NOVICE, endurance = true))

        val novice = (1..12).filter { Deload.isDeloadWeek(it, TrainingAge.NOVICE) }
        assertEquals(listOf(6, 12), novice)
        val inter = (1..10).filter { Deload.isDeloadWeek(it, TrainingAge.INTERMEDIATE) }
        assertEquals(listOf(5, 10), inter)
        val adv = (1..8).filter { Deload.isDeloadWeek(it, TrainingAge.ADVANCED) }
        assertEquals(listOf(4, 8), adv)
        assertFalse(Deload.isDeloadWeek(null, TrainingAge.ADVANCED))
    }

    @Test
    fun `a stall brings the deload forward, but not into the first weeks`() {
        assertFalse(Deload.isDeloadWeek(2, TrainingAge.NOVICE, stalled = true))
        assertTrue(Deload.isDeloadWeek(3, TrainingAge.NOVICE, stalled = true))
        assertFalse(Deload.isDeloadWeek(3, TrainingAge.NOVICE, stalled = false))
    }

    @Test
    fun `week in block counts from the start of the current run of training`() {
        // Epoch day 102 is a Monday.
        assertEquals(1, Deload.weekInBlock(102, 102))
        assertEquals(1, Deload.weekInBlock(102, 108))
        assertEquals(2, Deload.weekInBlock(102, 109))
        assertEquals(5, Deload.weekInBlock(102, 130))
        assertEquals(1, Deload.weekInBlock(102, 132, restartEpochDay = 130))

        // A three week break starts a new block.
        val days = listOf(10L, 13L, 16L, 40L, 43L, 47L)
        assertEquals(40L, Deload.blockStart(days, 50))
        assertEquals(10L, Deload.blockStart(listOf(10L, 20L, 30L), 31))
        assertNull(Deload.blockStart(days, 80))
        assertNull(Deload.blockStart(emptyList(), 80))
    }

    @Test
    fun `block weeks are calendar weeks, so a deload never starts mid week`() {
        // A block that began on a Thursday (epoch day 105): the planned week runs Monday to
        // Sunday, so the week in block must not change between Wednesday and Thursday.
        val thursday = 105L
        assertEquals(1, Deload.weekInBlock(thursday, 108)) // the first Sunday
        assertEquals(2, Deload.weekInBlock(thursday, 109)) // the next Monday
        assertEquals(2, Deload.weekInBlock(thursday, 111)) // Wednesday
        assertEquals(2, Deload.weekInBlock(thursday, 112)) // Thursday, the same week
        assertEquals(3, Deload.weekInBlock(thursday, 116))
    }

    @Test
    fun `stalled means most lifts with history have stopped moving`() {
        fun p(trend: Trend) = ExerciseProgress("x", emptyList(), trend, null, "")
        assertTrue(Deload.stalled(listOf(p(Trend.STALLED), p(Trend.REGRESSING), p(Trend.PROGRESSING))))
        assertFalse(Deload.stalled(listOf(p(Trend.STALLED), p(Trend.PROGRESSING), p(Trend.PROGRESSING))))
        assertFalse(Deload.stalled(listOf(p(Trend.STALLED), p(Trend.NEW))))
    }

    @Test
    fun `a deload week cuts the sets by 40 to 50 percent and adds 2 reps in the tank`() {
        // Against the first week of the block, before the block's own build of sets and effort.
        val normal = HybridPlanner.plan(setOf(Discipline.GYM), 4, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE, weekInBlock = 1)
        val deload = HybridPlanner.plan(setOf(Discipline.GYM), 4, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE, weekInBlock = 5)
        val before = normal.weeklySets().values.sum()
        val after = deload.weeklySets().values.sum()
        val drop = 1.0 - after.toDouble() / before
        assertTrue(drop in 0.35..0.55, "sets $before -> $after")
        val rirBefore = prescribed(normal).map { it.rir }
        val rirAfter = prescribed(deload).map { it.rir }
        assertEquals(rirBefore.map { it + Deload.EXTRA_RIR }, rirAfter)
        assertTrue(deload.notes.any { it.startsWith("Lighter week") }, deload.notes.toString())
        val sessions = deload.days.flatMap { it.sessions }
        assertTrue(sessions.all { it.why.startsWith("Lighter week") }, sessions.map { it.why }.toString())
        // The text on the card matches the numbers.
        items(deload).filterNot(PowerTraining::isPower).forEach { item -> assertEquals(item.prescription!!.summary, item.detail) }
        val minutesBefore = normal.days.sumOf { d -> d.sessions.sumOf { it.minutes } }
        val minutesAfter = sessions.sumOf { it.minutes }
        assertTrue(minutesAfter < minutesBefore)
    }

    @Test
    fun `without a block week the plan is unchanged`() {
        val plain = HybridPlanner.plan(setOf(Discipline.GYM, Discipline.RUNNING), 5, Goal.RECOMP, TrainingAge.INTERMEDIATE)
        val first = HybridPlanner.plan(setOf(Discipline.GYM, Discipline.RUNNING), 5, Goal.RECOMP, TrainingAge.INTERMEDIATE, weekInBlock = 1)
        assertEquals(plain.days, first.days)
    }

    @Test
    fun `calisthenics deloads too`() {
        val deload = HybridPlanner.plan(setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.ADVANCED, weekInBlock = 4)
        val normal = HybridPlanner.plan(setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.ADVANCED, weekInBlock = 3)
        assertTrue(prescribed(deload).sumOf { it.sets } < prescribed(normal).sumOf { it.sets })
    }

    // ── Endurance progression ────────────────────────────────────────────────────────────

    private fun runMinutes(week: Int?, age: TrainingAge = TrainingAge.INTERMEDIATE): List<PlannedSession> =
        HybridPlanner.plan(setOf(Discipline.RUNNING), 4, Goal.RECOMP, age, weekInBlock = week)
            .days.flatMap { it.sessions }

    @Test
    fun `endurance volume grows about 10 percent a week with an easy fourth week`() {
        val totals = (1..8).map { w -> runMinutes(w).sumOf { it.minutes } }
        // Weeks 1 to 3 build, never more than about 10% at a time (rounding to 5 min aside).
        for (w in listOf(0, 1, 4, 5)) {
            assertTrue(totals[w + 1] > totals[w], totals.toString())
            assertTrue(totals[w + 1] <= totals[w] * 1.15, totals.toString())
        }
        // Week 4 and 8 are easy weeks: clearly less than the week before, with no intervals.
        assertTrue(totals[3] <= totals[2] * 0.85, totals.toString())
        assertTrue(totals[7] <= totals[6] * 0.85, totals.toString())
        assertTrue(runMinutes(4).none { it.intensity == Intensity.HARD })
        assertTrue(runMinutes(4).all { it.why.startsWith("Easy week") })
        // The next block starts above the last one.
        assertTrue(totals[4] > totals[0], totals.toString())
        // The long run grows.
        fun long(w: Int) = runMinutes(w).first { it.title.startsWith("Long") }.minutes
        assertTrue(long(3) > long(1))
        assertTrue(long(7) > long(3))
    }

    @Test
    fun `the long session stops at a cap for the experience`() {
        val long = runMinutes(60, TrainingAge.NOVICE).first { it.title.startsWith("Long") }
        assertTrue(long.minutes <= 90, long.toString())
    }

    // ── Older adults ─────────────────────────────────────────────────────────────────────

    @Test
    fun `age bands`() {
        assertEquals(0, OlderAdult.band(null))
        assertEquals(0, OlderAdult.band(49))
        assertEquals(1, OlderAdult.band(50))
        assertEquals(2, OlderAdult.band(65))
    }

    @Test
    fun `older adults get longer rests, warm-up sets, fewer sets and no low rep max work`() {
        for (goal in Goal.entries) for (age in TrainingAge.entries) for (compound in listOf(true, false)) {
            val adult = Coaching.prescribe(goal, age, compound, weakPoint = true)
            val fifty = Coaching.prescribe(goal, age, compound, weakPoint = true, ageYears = 58)
            val senior = Coaching.prescribe(goal, age, compound, weakPoint = true, ageYears = 70)
            assertEquals(0, adult.warmupSets)
            assertTrue(fifty.reps.first >= 5 && senior.reps.first >= 6, "$fifty $senior")
            assertTrue(fifty.restSeconds > adult.restSeconds && senior.restSeconds > fifty.restSeconds)
            assertTrue(fifty.sets <= 4 && senior.sets <= 3)
            assertTrue(fifty.warmupSets >= 1 && senior.warmupSets >= fifty.warmupSets)
            assertTrue(senior.rir >= 2)
            assertTrue("warm-up" in fifty.summary)
        }
        // A 45 year old trains as before.
        assertEquals(
            Coaching.prescribe(Goal.STRENGTH, TrainingAge.ADVANCED, true, false),
            Coaching.prescribe(Goal.STRENGTH, TrainingAge.ADVANCED, true, false, ageYears = 45),
        )
    }

    @Test
    fun `older adults get a lower weekly volume and joint friendly lifts first`() {
        fun gym(ageYears: Int?) = HybridPlanner.plan(
            setOf(Discipline.GYM), 4, Goal.HYPERTROPHY, TrainingAge.ADVANCED, ageYears = ageYears,
        )
        val young = gym(null)
        val fifty = gym(55)
        val senior = gym(70)
        assertTrue(fifty.weeklySets().values.sum() < young.weeklySets().values.sum())
        assertTrue(senior.weeklySets().values.sum() < fifty.weeklySets().values.sum())
        val seniorNames = items(senior).map { it.name }
        assertTrue(seniorNames.none { it in GymSessions.JOINT_HEAVY }, seniorNames.toString())
        assertTrue(prescribed(senior).all { it.reps.first >= 6 })
        assertTrue(prescribed(fifty).all { it.reps.first >= 5 })
        assertTrue(fifty.notes.any { "warm-up" in it })
        // The first lift of each older adult day is not a barbell squat, bench, row or press.
        val firsts = fifty.days.flatMap { it.sessions }.map { it.items.first().name }
        assertTrue(firsts.none { it in GymSessions.JOINT_HEAVY }, firsts.toString())
        // Sessions get longer for warm-up sets and rest, not shorter.
        assertTrue(items(fifty).first().prescription!!.warmupSets >= 2)
    }

    @Test
    fun `a home gym still plans for a 70 year old`() {
        val week = HybridPlanner.plan(
            setOf(Discipline.GYM), 3, Goal.STRENGTH, TrainingAge.INTERMEDIATE,
            equipment = setOf(Equipment.BODYWEIGHT, Equipment.DUMBBELL), ageYears = 70,
        )
        assertTrue(week.days.flatMap { it.sessions }.all { it.items.isNotEmpty() })
    }

    @Test
    fun `older adults do conditioning without jumps`() {
        val jumps = listOf("Jump squats", "Burpees", "Skater jumps", "box jumps")
        val week = HybridPlanner.plan(setOf(Discipline.HIIT, Discipline.CROSSFIT), 4, Goal.CUT, TrainingAge.INTERMEDIATE, ageYears = 62)
        val text = items(week).joinToString { "${it.name} ${it.detail}" }
        assertTrue(jumps.none { it in text }, text)
        val young = HybridPlanner.plan(setOf(Discipline.HIIT, Discipline.CROSSFIT), 4, Goal.CUT, TrainingAge.INTERMEDIATE)
        assertTrue(items(young).any { it.name == "Jump squats" })
    }

    @Test
    fun `teens keep the teen rules whatever the age argument`() {
        val teen = HybridPlanner.plan(setOf(Discipline.GYM), 3, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE, teen = true, ageYears = 16)
        assertTrue(prescribed(teen).all { it.rir >= 2 && it.warmupSets == 0 })
    }
}
