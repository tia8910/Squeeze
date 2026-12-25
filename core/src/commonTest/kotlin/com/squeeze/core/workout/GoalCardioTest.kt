package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GoalCardioTest {
    private fun week(
        d: Set<Discipline> = setOf(Discipline.GYM), days: Int = 4, goal: Goal = Goal.CUT, age: TrainingAge = TrainingAge.INTERMEDIATE,
        on: Boolean = true, teen: Boolean = false, block: Int? = null, equipment: Set<Equipment> = Equipment.entries.toSet(),
    ) = HybridPlanner.plan(d, days, goal, age, teen = teen, weekInBlock = block, equipment = equipment, cardio = on)

    private fun cardio(w: HybridWeek) = w.days.flatMap { it.sessions }.filter { s -> s.items.any { it.minutes > 0 } }

    @Test
    fun `losing fat gets the most cardio and it comes last`() {
        val cut = cardio(week())
        assertEquals(3, cut.size)
        assertEquals(4, cardio(week(days = 5)).size)
        assertEquals(2, cardio(week(goal = Goal.HYPERTROPHY)).size)
        assertTrue(cut.all { it.items.last().minutes == 20 && it.items.count { i -> i.minutes > 0 } == 1 })
        assertTrue(week().notes.any { it.startsWith("Easy cardio ends 3") })
    }

    @Test
    fun `the lifting is the same with and without it`() {
        for (days in 1..6) for (goal in Goal.entries) for (age in TrainingAge.entries) {
            val with = week(days = days, goal = goal, age = age)
            val without = week(days = days, goal = goal, age = age, on = false)
            assertEquals(without.weeklySets(), with.weeklySets())
            with.days.zip(without.days).forEach { (a, b) ->
                a.sessions.zip(b.sessions).forEach { (s, t) ->
                    assertEquals(t.items, s.items.filter { it.minutes == 0 })
                    assertEquals(t.minutes, s.minutes - s.items.cardioMinutes)
                    assertTrue(s.items.none { it.minutes > 0 } || s.minutes <= GoalCardio.LONGEST, "${s.title} ${s.minutes}")
                }
            }
            assertTrue(cardio(with).isNotEmpty(), "$days $goal $age")
        }
    }

    @Test
    fun `someone who already does cardio or plays gets nothing extra`() {
        for (d in listOf(Discipline.RUNNING, Discipline.HIIT, Discipline.TEAM_SPORTS, Discipline.HYROX)) {
            assertTrue(cardio(week(setOf(Discipline.GYM, d))).isEmpty(), d.name)
        }
        assertFalse(GoalCardio.fits(setOf(Discipline.YOGA)))
        val yoga = week(setOf(Discipline.GYM, Discipline.YOGA))
        assertTrue(cardio(yoga).isNotEmpty(), yoga.days.flatMap { it.sessions }.joinToString { "${it.title} ${it.minutes}" })
        assertTrue(cardio(week(on = false)).isEmpty())
    }

    @Test
    fun `long full body days get a short finish and a walk on a free day`() {
        val w = week(days = 3, age = TrainingAge.NOVICE, goal = Goal.RECOMP)
        assertTrue(cardio(w).all { it.items.last().minutes >= 10 })
        val short = cardio(w).sumOf { 20 - it.items.last().minutes } >= 10
        assertEquals(short, w.notes.any { "30 minute walk" in it })
        assertTrue(cardio(week(setOf(Discipline.GYM), days = 3)).any { it.items.last().minutes < 20 })
    }

    @Test
    fun `teens hear about fitness and not about fat`() {
        val w = week(teen = true)
        assertEquals(2, cardio(w).size)
        assertTrue(w.notes.none { "fat" in it }, w.notes.joinToString())
    }

    @Test
    fun `without machines it is a walk and after legs it is the bike`() {
        assertTrue(cardio(week(equipment = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT))).all { it.items.last().name == "Brisk walk" })
        for (s in cardio(week(days = 5))) assertEquals(if (WeekScheduler.legDay(s)) "Easy bike" else "Incline walk", s.items.last().name)
        assertEquals("Brisk walk", cardio(week(setOf(Discipline.CALISTHENICS))).first().items.last().name)
    }

    @Test
    fun `short on time it is the first thing left out`() {
        val s = cardio(week()).first()
        assertEquals(s.items.last().name, SessionFit.fit(s.items, SessionFit.minutes(s.items) - 15).dropped.first())
        assertEquals(MoveBlock.CARDIO, blocksOf(s.items, s.discipline).last().first)
    }

    @Test
    fun `a lighter week is shorter`() {
        val deload = (1..8).first { Deload.isDeloadWeek(it, TrainingAge.INTERMEDIATE, false, false) }
        assertTrue(cardio(week(block = deload)).all { it.items.last().minutes == 15 })
    }
}
