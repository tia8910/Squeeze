package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.render.FlexFigure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FlexibilityTest {

    private fun everyone(check: (FlexSession) -> Unit) {
        for (d in Discipline.entries) for (k in FlexKind.entries) for (age in TrainingAge.entries) for (years in listOf(15, 30, 70)) for (turn in 0..4) {
            check(Flexibility.session(d, k, age, teen = years < 18, ageYears = years, turn = turn))
            check(Flexibility.session(d, k, age, teen = years < 18, ageYears = years, tight = FlexArea.entries.toSet(), turn = turn))
        }
    }

    @Test
    fun `every sport has all three sessions, whole and without repeats`() = everyone { s ->
        val size = mapOf(FlexKind.BEFORE to 4, FlexKind.AFTER to 5, FlexKind.DEEP to 8).getValue(s.kind)
        assertEquals(size, s.steps.size, s.title)
        assertEquals(size, s.steps.map { it.move.id }.toSet().size, s.title)
        assertTrue(s.minutes in 2..18, "${s.title} ${s.minutes}")
    }

    @Test
    fun `nothing is held before training and nothing bounces after`() = everyone { s ->
        assertTrue(s.steps.all { it.move.moving == (s.kind == FlexKind.BEFORE) }, s.title)
    }

    @Test
    fun `what is tight comes first`() {
        val s = Flexibility.session(Discipline.RUNNING, FlexKind.AFTER, tight = setOf(FlexArea.NECK))
        assertEquals(FlexArea.NECK, s.steps.first().move.area)
        assertEquals(5, s.steps.size)
        // A place the sport already stretches uses the sport's own move.
        assertEquals("calf_wall", Flexibility.session(Discipline.RUNNING, FlexKind.AFTER, tight = setOf(FlexArea.CALVES)).steps.first().move.id)
    }

    @Test
    fun `beginners and older adults get the easier positions`() {
        fun ids(age: TrainingAge, years: Int, k: FlexKind) = Flexibility.session(Discipline.YOGA, k, age, ageYears = years).steps.map { it.move.id }
        assertTrue("pigeon" in ids(TrainingAge.ADVANCED, 30, FlexKind.AFTER))
        assertTrue("pigeon" !in ids(TrainingAge.NOVICE, 30, FlexKind.AFTER))
        assertTrue("pigeon" !in ids(TrainingAge.ADVANCED, 70, FlexKind.AFTER))
        assertTrue("lunge_twist" !in ids(TrainingAge.ADVANCED, 70, FlexKind.BEFORE))
    }

    @Test
    fun `rest day holds grow with experience and change from time to time`() {
        fun deep(age: TrainingAge, turn: Int = 0, teen: Boolean = false) = Flexibility.session(Discipline.RUNNING, FlexKind.DEEP, age, teen, turn = turn)
        assertEquals(45, deep(TrainingAge.NOVICE).steps.first().seconds)
        assertEquals(60, deep(TrainingAge.ADVANCED).steps.first().seconds)
        assertEquals(30, deep(TrainingAge.ADVANCED, teen = true).steps.first().seconds)
        assertNotEquals(deep(TrainingAge.ADVANCED, 0).steps.map { it.move.id }, deep(TrainingAge.ADVANCED, 1).steps.map { it.move.id })
    }

    @Test
    fun `both sides get the same time`() {
        val s = Flexibility.session(Discipline.RUNNING, FlexKind.AFTER)
        s.steps.forEachIndexed { i, step ->
            val held = s.parts.filter { it.step == i && !it.ready }
            assertEquals(if (step.move.sided) 2 else 1, held.size)
            assertEquals(1, held.map { it.seconds }.toSet().size)
        }
    }

    @Test
    fun `the moment picks the session`() {
        assertEquals(FlexKind.BEFORE, Flexibility.suggest(trainsToday = true, trained = false))
        assertEquals(FlexKind.AFTER, Flexibility.suggest(trainsToday = true, trained = true))
        assertEquals(FlexKind.DEEP, Flexibility.suggest(trainsToday = false, trained = false))
    }

    @Test
    fun `every move is drawn, inside the picture and above the floor`() {
        Flexibility.moves.forEach { m ->
            val pose = assertNotNull(FlexFigure.pose(m.id), m.id)
            assertEquals(m.moving, pose.frames.size > 1, m.id)
            for (t in listOf(0.0, 0.5, 1.0)) FlexFigure.body(pose, t).points.forEach { p ->
                assertTrue(p.x in 1.0..99.0 && p.y in -6.0..FlexFigure.FLOOR + 1.5, "${m.id} at $t: $p")
            }
            // Someone has to be standing, sitting or lying on something.
            if (m.id != "ankle_bounce") assertTrue(FlexFigure.body(pose).points.maxOf { it.y } > 83.0, m.id)
        }
    }
}
