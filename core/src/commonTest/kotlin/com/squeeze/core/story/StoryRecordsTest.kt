package com.squeeze.core.story

import com.squeeze.core.workout.DatedSet
import com.squeeze.core.workout.LoggedSet
import com.squeeze.core.workout.ProgressAnalysis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Your story's records are the same records the workout summary and Progress find. */
class StoryRecordsTest {

    private fun summaryRecord(sets: List<StorySet>, day: Long): Boolean =
        ProgressAnalysis.summary(sets.map { DatedSet(it.epochDay, it.exercise, LoggedSet(it.weightKg, it.reps)) }, day)
            .records.isNotEmpty()

    @Test
    fun `a set of twenty is read with the same capped estimate`() {
        // 100 kg x 5 is about 117 kg; 72 kg x 20 read past twelve reps would be 120 kg, a
        // "record" no other screen shows. Capped at twelve reps it is about 101 kg.
        val sets = listOf(StorySet(1, "Squat", 100.0, 5), StorySet(8, "Squat", 72.0, 20))
        assertTrue(YourStory.records(sets).isEmpty(), "${YourStory.records(sets)}")
        assertEquals(summaryRecord(sets, 8), YourStory.records(sets).isNotEmpty())
    }

    @Test
    fun `a single is its own weight`() {
        // 80 kg x 3 is 88 kg; a single at 86 kg is 86 kg, not 88.9.
        val sets = listOf(StorySet(1, "Bench", 80.0, 3), StorySet(8, "Bench", 86.0, 1))
        assertTrue(YourStory.records(sets).isEmpty())
        assertEquals(summaryRecord(sets, 8), YourStory.records(sets).isNotEmpty())
    }

    @Test
    fun `a real best is still a record`() {
        val sets = listOf(StorySet(1, "Bench", 80.0, 5), StorySet(8, "Bench", 82.5, 5))
        assertEquals(listOf(StoryRecord(8, "Bench")), YourStory.records(sets))
        assertTrue(summaryRecord(sets, 8))
    }
}
