package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CalisthenicsTest {

    private val push = Calisthenics.tracks.getValue(CaliTrack.PUSH)

    @Test
    fun `the library has the moves people ask for`() {
        val all = Calisthenics.tracks.values.flatten().map { it.name } + Calisthenics.skills.flatMap { s -> s.steps.map { it.name } }
        listOf("Pseudo-planche push-up", "Hollow body hold", "Hollow rocks", "Arch hold", "L-sit", "Dragon flag", "Muscle-up", "Pistol squat")
            .forEach { assertTrue(it in all, "missing $it") }
        assertEquals(8, Calisthenics.skills.size)
        Calisthenics.tracks.values.flatten().forEach { step ->
            assertEquals(3, step.how.size, step.name)
            assertEquals(2, step.mistakes.size, step.name)
        }
    }

    @Test
    fun `two sessions at the top of the range climb one step`() {
        val pushUp = push.indexOfFirst { it.name == "Push-up" }
        val log = mapOf("Push-up" to listOf(listOf(15, 15, 15), listOf(15, 15, 16)))
        assertEquals(pushUp + 1, Calisthenics.level(push, pushUp, log))
        assertTrue(Calisthenics.justClimbed(push, pushUp + 1, log))
    }

    @Test
    fun `one good session, or one short set, is not enough`() {
        val pushUp = push.indexOfFirst { it.name == "Push-up" }
        assertEquals(pushUp, Calisthenics.level(push, pushUp, mapOf("Push-up" to listOf(listOf(15, 15, 15)))))
        assertEquals(pushUp, Calisthenics.level(push, pushUp, mapOf("Push-up" to listOf(listOf(15, 15, 15), listOf(15, 12, 15)))))
        assertFalse(Calisthenics.justClimbed(push, pushUp, emptyMap()))
    }

    @Test
    fun `a harder move already done places the user there`() {
        val dips = push.indexOfFirst { it.name == "Dips" }
        assertEquals(dips, Calisthenics.level(push, 0, mapOf("Dips" to listOf(listOf(7, 7, 6)))))
    }

    @Test
    fun `holds count seconds`() {
        val core = Calisthenics.tracks.getValue(CaliTrack.CORE)
        val hollow = core.first { it.name == "Hollow body hold" }
        assertTrue(hollow.hold)
        assertTrue(Calisthenics.topped(hollow, listOf(40, 42, 40)))
        assertFalse(Calisthenics.topped(hollow, listOf(40, 30, 40)))
    }

    @Test
    fun `the planner uses the user's level and puts the skill first`() {
        val handstand = Calisthenics.skills.first { it.id == "handstand" }
        val week = HybridPlanner.plan(
            setOf(Discipline.CALISTHENICS), 3, Goal.HYPERTROPHY, TrainingAge.NOVICE,
            caliLevels = mapOf(CaliTrack.PUSH to 7),
            skill = handstand, skillLevel = 2,
        )
        val first = week.days.first { !it.rest }.sessions.first().items.filterNot(PowerTraining::isPower)
        assertEquals("Handstand: Chest-to-wall handstand", first.first().name)
        assertEquals("Pseudo-planche push-up", first.first { it.group == MuscleGroup.CHEST }.name)
        assertTrue(first.count { it.group == MuscleGroup.ABS } >= 2, "two core moves")
        assertNotNull(Calisthenics.find("Hollow body hold"))
    }
}
