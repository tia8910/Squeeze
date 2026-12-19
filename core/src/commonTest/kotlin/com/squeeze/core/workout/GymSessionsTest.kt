package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.VolumeLandmarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GymSessionsTest {

    private fun gymWeek(
        days: Int,
        goal: Goal = Goal.HYPERTROPHY,
        age: TrainingAge = TrainingAge.INTERMEDIATE,
        weak: List<MuscleGroup> = emptyList(),
        equipment: Set<Equipment> = Equipment.entries.toSet(),
    ) = HybridPlanner.plan(setOf(Discipline.GYM), days, goal, age, weakGroups = weak, equipment = equipment)

    /** The gym sessions, with the power block left out: these tests are about the lifting. */
    private fun sessions(week: HybridWeek) = week.days.flatMap { it.sessions }.filter { it.discipline == Discipline.GYM }
        .map { s -> s.copy(items = s.items.filterNot(PowerTraining::isPower)) }

    @Test
    fun `every gym day in a full gym is a real session`() {
        for (days in 2..6) for (goal in Goal.entries) for (age in TrainingAge.entries) {
            sessions(gymWeek(days, goal, age)).forEach { s ->
                val label = "$days days $goal $age ${s.title}"
                val sets = s.items.sumOf { it.prescription!!.sets }
                assertTrue(s.items.size in GymSessions.MIN_MOVES..GymSessions.maxMoves(days), "$label: ${s.items.size} moves")
                assertTrue(sets in GymSessions.MIN_SESSION_SETS..GymSessions.maxSessionSets(days), "$label: $sets sets")
                assertEquals(s.items.size, s.items.map { it.name }.distinct().size, "$label repeats a move")
                assertTrue(s.items.all { it.prescription!!.sets in 2..5 }, "$label has a move outside 2 to 5 sets")
                assertTrue(s.minutes in 30..100, "$label: ${s.minutes} min")
                assertTrue(s.items.first().compound, "$label starts with ${s.items.first().name}")
            }
        }
    }

    @Test
    fun `weekly volume reaches the minimum and stays recoverable`() {
        for (days in 4..6) for (age in TrainingAge.entries) {
            val landmarks = VolumeLandmarks.forTrainingAge(age)
            val weekly = gymWeek(days, Goal.HYPERTROPHY, age).weeklySets()
            for (g in listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS)) {
                val sets = weekly[g] ?: 0
                assertTrue(sets >= landmarks.getValue(g).minimumEffective, "$days days $age $g: $sets sets a week")
            }
        }
        for (days in 2..6) for (goal in Goal.entries) for (age in TrainingAge.entries) {
            val landmarks = VolumeLandmarks.forTrainingAge(age)
            gymWeek(days, goal, age, weak = listOf(MuscleGroup.SHOULDERS)).weeklySets().forEach { (g, sets) ->
                assertTrue(sets <= landmarks.getValue(g).maximumRecoverable, "$days days $goal $age $g: $sets past MRV")
            }
        }
    }

    @Test
    fun `the second push day is not a copy of the first`() {
        val all = sessions(gymWeek(6))
        val a = all.first { it.title == "Gym, Push A" }.items.map { it.name }
        val b = all.first { it.title == "Gym, Push B" }.items.map { it.name }
        assertNotEquals(a, b)
        assertTrue(a.size >= 5, "Push A has ${a.size} moves")
    }

    @Test
    fun `a weak point leads the day and gets more weekly sets`() {
        val plain = gymWeek(4).weeklySets().getValue(MuscleGroup.SHOULDERS)
        val week = gymWeek(4, weak = listOf(MuscleGroup.SHOULDERS))
        val boosted = week.weeklySets().getValue(MuscleGroup.SHOULDERS)
        assertTrue(boosted > plain, "weak shoulders $boosted vs $plain")
        sessions(week).filter { s -> s.items.any { it.group == MuscleGroup.SHOULDERS } }.forEach {
            assertEquals(MuscleGroup.SHOULDERS, it.items.first().group, it.title)
        }
    }

    @Test
    fun `a home setup only gets what it can do`() {
        val home = setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT)
        for (days in 2..6) {
            sessions(gymWeek(days, equipment = home)).forEach { s ->
                assertTrue(s.items.isNotEmpty(), s.title)
                s.items.forEach { item ->
                    val ex = ExerciseLibrary.ALL.first { it.name == item.name }
                    assertTrue(ex.equipment in home, "${s.title}: ${item.name} needs ${ex.equipment}")
                }
            }
        }
    }

    @Test
    fun `the library has no duplicates and every muscle has a home option`() {
        assertEquals(ExerciseLibrary.ALL.size, ExerciseLibrary.ALL.map { it.name.lowercase() }.distinct().size)
        MuscleGroup.entries.forEach { g ->
            assertTrue(
                ExerciseLibrary.forGroup(g, setOf(Equipment.DUMBBELL, Equipment.BODYWEIGHT)).isNotEmpty(),
                "$g has no home option",
            )
        }
    }

    @Test
    fun `two plans built side by side keep their own calisthenics levels`() {
        val a = HybridPlanner.plan(setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.ADVANCED,
            caliLevels = CaliTrack.entries.associateWith { 0 })
        val b = HybridPlanner.plan(setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.ADVANCED)
        val again = HybridPlanner.plan(setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.ADVANCED,
            caliLevels = CaliTrack.entries.associateWith { 0 })
        assertEquals(a, again)
        assertNotEquals(a, b)
    }
}
