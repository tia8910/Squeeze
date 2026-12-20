package com.squeeze.core.workout

import com.squeeze.core.program.ExerciseLibrary
import kotlin.test.Test
import kotlin.test.assertTrue

class ExerciseGuidesTest {
    private val generic = ExerciseGuides.forName("Something nobody does")

    @Test
    fun `every library exercise has its own how to`() {
        val missing = ExerciseLibrary.ALL.map { it.name }.filter { ExerciseGuides.forName(it) == generic }
        assertTrue(missing.isEmpty(), "No guide: $missing")
        ExerciseLibrary.ALL.forEach { e ->
            val g = ExerciseGuides.forName(e.name)
            assertTrue(g.how.size >= 3 && g.mistakes.size >= 2, e.name)
        }
    }

    @Test
    fun `guides keep the app's wording`() {
        val all = ExerciseLibrary.ALL.map { ExerciseGuides.forName(it.name) } + ExerciseGuides.forName("Box jump")
        all.flatMap { it.how + it.mistakes }.forEach { line ->
            assertTrue(" - " !in line && "—" !in line && "–" !in line, "Dash in: $line")
            assertTrue("never" !in line.lowercase(), "Never in: $line")
        }
    }

    @Test
    fun `a move with no guide of its own gets one for its kind`() {
        assertTrue(ExerciseGuides.forName("Wall sit hold").how.first().contains("brace"))
        assertTrue(ExerciseGuides.forName("Tuck jump").mistakes.any { "Landing" in it })
    }
}
