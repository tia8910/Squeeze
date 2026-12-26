package com.squeeze.core.workout

import com.squeeze.core.program.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoveSearchTest {

    private fun names(query: String) = MoveSearch.find(query).moves.map { it.name }

    @Test
    fun `a wrong letter still finds the move`() {
        val blank = MoveSearch.find("blank")
        assertFalse(blank.sure)
        assertTrue("Plank" in blank.moves.map { it.name }, "$blank")
        assertTrue(names("deadlfit").any { "eadlift" in it })
        assertTrue(names("sqaut").any { "quat" in it })
        assertTrue(names("dumbell curl").any { it == "Dumbbell Curl" })
    }

    @Test
    fun `the name as typed comes first`() {
        assertEquals("Plank", names("plank").first())
        assertTrue(MoveSearch.find("plank").sure)
        assertTrue("Side plank" in names("plank"))
        assertEquals("Leg Press", names("leg press").first())
    }

    @Test
    fun `hyphens plurals and short forms do not matter`() {
        assertEquals("Push-Up", names("pushup").first())
        assertTrue("Push-Up" in names("push ups"))
        assertTrue("Pull-Up" in names("pullups"))
        assertTrue("Romanian Deadlift" in names("rdl"))
        assertTrue("Overhead Press" in names("OHP"))
    }

    @Test
    fun `a muscle finds its moves`() {
        val abs = MoveSearch.find("abs").moves
        assertTrue(abs.size >= 15, "${abs.size}")
        assertTrue(abs.all { it.group == MuscleGroup.ABS || "abs" in it.name.lowercase() }, "$abs")
    }

    @Test
    fun `nonsense finds nothing and an empty box shows everything`() {
        assertTrue(names("zzzzqq").isEmpty())
        assertEquals(MoveSearch.ALL.size, names("  ").size)
    }

    @Test
    fun `a name in the user's language is searched too`() {
        val moves = listOf(MoveSearch.Move("Back Squat", MuscleGroup.QUADS, also = "القرفصاء الخلفية"))
        assertEquals(1, MoveSearch.find("قرفصاء", moves).moves.size)
    }

    @Test
    fun `no move is offered twice and all of them are known names`() {
        val all = MoveSearch.ALL
        assertEquals(all.size, all.distinctBy { MoveSearch.squash(it.name) }.size)
        assertTrue(all.size >= 90, "${all.size}")
        all.forEach { assertTrue(MoveNames.isName(it.name), it.name) }
    }
}
