package com.squeeze.core.workout

import com.squeeze.core.brain.Feel
import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Answer
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.VolumeResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartTrainTest {
    private val eight = Prescription(sets = 3, reps = 6..10, rir = 2, restSeconds = 150)

    /** Sessions a few days apart, each three equal sets. */
    private fun log(vararg sets: Pair<Double, Int>): List<ExerciseSession> = ProgressAnalysis.sessions(
        sets.flatMapIndexed { i, (kg, reps) -> List(3) { DatedSet(i * 3L, "Bench press", LoggedSet(kg, reps)) } },
    ).getValue("Bench press")

    @Test
    fun `with little history the call is the last session's`() {
        val s = log(60.0 to 8, 60.0 to 9)
        val c = SmartLoad.call(s, eight, compound = true, lowerBody = false)
        assertEquals(Coaching.next(s.last().sets, eight, true, false), c.suggestion)
        assertNull(c.line)
        assertEquals(Coaching.next(emptyList(), eight, true, false), SmartLoad.call(emptyList(), eight, true, false).suggestion)
    }

    @Test
    fun `one off day does not take weight off a rising lift`() {
        val s = log(60.0 to 8, 60.0 to 9, 60.0 to 10, 62.5 to 9, 62.5 to 3)
        val c = SmartLoad.call(s, eight, true, false)
        assertTrue(assertNotNull(c.line).lastWasOff)
        assertEquals(62.5, c.suggestion.weightKg)
        assertTrue("off day" in c.suggestion.reason)
    }

    @Test
    fun `a stuck lift goes heavier, but not for a teen`() {
        val s = log(80.0 to 8, 80.0 to 8, 80.0 to 7, 80.0 to 8, 80.0 to 7, 80.0 to 7)
        val c = SmartLoad.call(s, eight, true, false)
        assertTrue(c.unstuck)
        assertEquals(4..6, c.prescription.reps)
        assertTrue(c.suggestion.weightKg!! in 80.0..90.0)
        assertFalse(SmartLoad.call(s, eight, true, false, teen = true).unstuck)
        assertFalse(SmartLoad.call(s, eight, true, false, ageYears = 70).unstuck)
    }

    @Test
    fun `a slide takes a set off and never adds load`() {
        val s = log(80.0 to 10, 80.0 to 9, 80.0 to 9, 80.0 to 8, 80.0 to 7, 80.0 to 6)
        val c = SmartLoad.call(s, eight, compound = false, lowerBody = false)
        assertEquals(2, c.prescription.sets)
        assertTrue(c.suggestion.weightKg!! <= 80.0)
    }

    @Test
    fun `a step up lands on a weight the user has`() {
        val s = log(20.0 to 10, 20.0 to 10)
        val plain = SmartLoad.call(s, eight, false, false).suggestion.weightKg!!
        assertTrue(plain > 20.0)
        val c = SmartLoad.call(s, eight, false, false, owned = listOf(10.0, 12.0, 16.0, 18.0, 20.0, 22.0, 24.0))
        assertEquals(22.0, c.suggestion.weightKg)
    }

    @Test
    fun `a great day moves a rising lift up early`() {
        val s = log(80.0 to 6, 80.0 to 7, 80.0 to 8, 80.0 to 9)
        assertEquals(80.0, SmartLoad.call(s, eight, true, false).suggestion.weightKg)
        assertTrue(SmartLoad.call(s, eight, true, false, feel = Feel.GREAT).suggestion.weightKg!! > 80.0)
    }

    @Test
    fun `holds and bodyweight stay with the last session`() {
        val s = log(0.0 to 12, 0.0 to 12, 0.0 to 13, 0.0 to 13, 0.0 to 14)
        assertEquals(Coaching.next(s.last().sets, eight, true, false), SmartLoad.call(s, eight, true, false, Feel.GREAT).suggestion)
    }

    private val week = HybridPlanner.plan(setOf(Discipline.GYM), 4, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE)
    private val gym = week.days.first { !it.rest }.sessions.first()

    @Test
    fun `a session with time to spare is untouched and a short one keeps its first lift`() {
        val full = SessionFit.fit(gym.items, 180)
        assertEquals(gym.items, full.items)
        assertTrue(full.pairs.isEmpty() && full.dropped.isEmpty())
        val key = gym.items.first { it.compound && it.prescription != null }.name
        for (limit in listOf(50, 40, 30, 20)) {
            val f = SessionFit.fit(gym.items, limit)
            assertTrue(f.items.any { it.name == key }, "$limit minutes lost $key")
            assertTrue(f.minutes <= maxOf(limit, 22), "$limit gave ${f.minutes}")
            assertTrue(f.items.all { it.prescription == null || it.prescription!!.sets >= 1 })
        }
    }

    @Test
    fun `without edits the week is the plan`() {
        assertEquals(week, WeekRepair.repair(week, 3, setOf(0), WeekEdits()).week)
    }

    @Test
    fun `missed sessions move into free days and past days stay`() {
        val days = week.days.filter { !it.rest }.map { it.index }
        val today = days[1] + 1
        val done = setOf(days[1])
        assertEquals(listOf(days[0]), WeekRepair.missed(week, today, done))
        val r = WeekRepair.repair(week, today, done, WeekEdits(move = true, extra = (today..6).toSet()))
        val ahead = r.week.days.filter { it.index >= today && !it.rest }
        assertEquals(days.count { it >= today } + 1, ahead.size)
        assertTrue(r.notes.isNotEmpty() && r.moved.isNotEmpty())
        assertTrue(r.week.days[days[0]].rest)
        assertEquals(week.days[days[1]], r.week.days[days[1]])
        assertEquals(week.trainingDays, r.week.trainingDays)
    }

    @Test
    fun `days off lose no more than they must`() {
        val days = week.days.filter { !it.rest }.map { it.index }
        for (off in listOf(setOf(days[0]), days.take(2).toSet(), days.take(3).toSet(), days.toSet())) {
            val r = WeekRepair.repair(week, 0, emptySet(), WeekEdits(off = off))
            assertTrue(r.week.days.filter { it.index in off }.all { it.rest })
            assertEquals(days.size - off.size, r.week.trainingDays)
            assertTrue(r.notes.isNotEmpty())
        }
    }

    @Test
    fun `a trained yesterday instead of Monday is not missed`() {
        val first = week.days.first { !it.rest }.index
        val rest = week.days.first { it.rest && it.index > first }.index
        assertTrue(first !in WeekRepair.missed(week, rest + 1, setOf(rest)) )
    }

    private fun lift(name: String, maxes: List<Double>) =
        maxes.flatMapIndexed { i, kg -> List(2) { DatedSet(100L + i * 5, name, LoggedSet(kg, 8)) } }

    @Test
    fun `muscles that climb earn sets and muscles that slide lose them`() {
        val sets = lift("Bench press", listOf(60.0, 61.0, 62.0, 63.5, 65.0)) +
            lift("Leg press", listOf(200.0, 198.0, 195.0, 190.0, 186.0)) +
            lift("Curl", listOf(14.0, 14.0, 14.0, 14.0, 14.0))
        val groups = mapOf("Bench press" to MuscleGroup.CHEST, "Leg press" to MuscleGroup.QUADS, "Curl" to MuscleGroup.BICEPS)
        val a = VolumeResponse.of(sets, groups, monday = 130)
        assertEquals(Answer.GROWING, a.getValue(MuscleGroup.CHEST).answer)
        assertEquals(Answer.SLIPPING, a.getValue(MuscleGroup.QUADS).answer)
        assertEquals(Answer.STEADY, a.getValue(MuscleGroup.BICEPS).answer)
        // This week's own sets do not change this week's plan.
        assertTrue(VolumeResponse.of(sets, groups, monday = 100).isEmpty())
    }

    @Test
    fun `the plan follows the answers, and a teen's does not`() {
        fun sets(answers: Map<MuscleGroup, Answer>, teen: Boolean = false) = HybridPlanner.plan(
            setOf(Discipline.GYM), 4, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE, teen = teen, answers = answers,
        ).weeklySets()
        val base = sets(emptyMap())
        val up = sets(mapOf(MuscleGroup.CHEST to Answer.GROWING))
        val down = sets(mapOf(MuscleGroup.CHEST to Answer.SLIPPING))
        assertTrue(up.getValue(MuscleGroup.CHEST) >= base.getValue(MuscleGroup.CHEST), "$up $base")
        assertTrue(down.getValue(MuscleGroup.CHEST) < base.getValue(MuscleGroup.CHEST), "$down $base")
        assertEquals(sets(emptyMap(), true), sets(mapOf(MuscleGroup.CHEST to Answer.GROWING), true))
    }

    @Test
    fun `a taken machine has other ways to train the same muscle`() {
        val all = com.squeeze.core.program.Equipment.entries.toSet()
        val s = ExerciseSwaps.of("Barbell Bench Press", MuscleGroup.CHEST, all, TrainingAge.NOVICE, taken = setOf("Incline Dumbbell Press"))
        assertTrue(s.isNotEmpty() && s.size <= 3)
        assertTrue("Barbell Bench Press" !in s && "Incline Dumbbell Press" !in s)
        assertEquals("Dumbbell Bench Press", s.first())
        assertTrue(ExerciseSwaps.of("Back Squat", MuscleGroup.QUADS, setOf(com.squeeze.core.program.Equipment.BODYWEIGHT), TrainingAge.NOVICE).none { it == "Leg Press" })
        assertTrue(ExerciseSwaps.of("Zercher thing", null, all, TrainingAge.NOVICE).isEmpty())
    }
}
