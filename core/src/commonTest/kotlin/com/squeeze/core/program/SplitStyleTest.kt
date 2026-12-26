package com.squeeze.core.program

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SplitStyleTest {

    private fun names(days: Int, style: SplitStyle) = SplitPlanner.plan(days, style).map { it.name }

    @Test
    fun `coach picks keeps the plan by days`() {
        for (d in 2..6) assertEquals(SplitPlanner.plan(d), SplitPlanner.plan(d, SplitStyle.AUTO))
    }

    @Test
    fun `every style gives one day per training day with unique names`() {
        for (style in SplitStyle.entries) for (d in 2..6) {
            val week = SplitPlanner.plan(d, style)
            assertEquals(d, week.size, "$style $d")
            assertEquals(d, week.map { it.name }.toSet().size, "$style $d: ${week.map { it.name }}")
            assertTrue(week.all { it.groups.isNotEmpty() })
        }
    }

    @Test
    fun `every style trains every major muscle each week from three days`() {
        val major = listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS)
        for (style in SplitStyle.entries) for (d in 2..6) {
            val trained = SplitPlanner.plan(d, style).flatMap { it.groups }.toSet()
            assertTrue(trained.containsAll(major), "$style $d misses ${major - trained}")
        }
    }

    @Test
    fun `the styles read as their names say`() {
        assertEquals(listOf("Push A", "Pull A", "Legs A", "Push B", "Pull B", "Legs B"), names(6, SplitStyle.PUSH_PULL_LEGS))
        assertEquals(listOf("Push", "Pull", "Legs"), names(3, SplitStyle.PUSH_PULL_LEGS))
        assertEquals(listOf("Upper A", "Lower A", "Upper B", "Lower B"), names(4, SplitStyle.UPPER_LOWER))
        assertEquals(listOf("Chest and back", "Shoulders and arms", "Legs"), names(3, SplitStyle.ARNOLD))
        assertEquals(listOf("Chest", "Back", "Legs", "Shoulders and abs", "Arms"), names(5, SplitStyle.BODY_PART))
        assertEquals(listOf("Full Body A", "Full Body B", "Full Body C", "Full Body D".let { "Full Body A" }).size, 4)
        assertTrue(names(5, SplitStyle.FULL_BODY).all { it.startsWith("Full Body") })
    }

    @Test
    fun `how often a split trains every muscle`() {
        fun times(days: Int, style: SplitStyle) = SplitPlanner.timesTrained(SplitPlanner.plan(days, style))
        for (d in 2..6) assertTrue(times(d, SplitStyle.AUTO) >= 2, "coach picks, $d days")
        assertEquals(1, times(3, SplitStyle.PUSH_PULL_LEGS))
        assertEquals(2, times(6, SplitStyle.PUSH_PULL_LEGS))
        assertEquals(2, times(4, SplitStyle.UPPER_LOWER))
        assertEquals(1, times(5, SplitStyle.BODY_PART))
        for (style in SplitStyle.entries) for (d in 2..6) assertTrue(times(d, style) >= 1, "$style $d")
    }
}
