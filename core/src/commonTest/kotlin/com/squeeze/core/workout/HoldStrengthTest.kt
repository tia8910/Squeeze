package com.squeeze.core.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HoldStrengthTest {
    @Test
    fun aWeightedHoldIsReadByItsLoadNotItsSeconds() {
        // 20 kg for 30 s is not a 40 kg one rep max.
        val s = Coaching.strengthOf("Weighted plank hold", LoggedSet(20.0, 30))
        assertEquals(20.0, s, 0.01)
        // A lift still uses the one rep max estimate.
        assertEquals(Coaching.estimatedOneRepMax(LoggedSet(100.0, 5)), Coaching.strengthOf("Bench press", LoggedSet(100.0, 5)))
    }

    @Test
    fun aLongerHoldAtTheSameLoadIsABestButNotAHeavierMax() {
        val history = listOf(LoggedSet(20.0, 30))
        assertTrue(ProgressAnalysis.isAllTimeBest(history, LoggedSet(20.0, 40), "Weighted plank hold"))
        // Fewer seconds with a little more load beats it; far fewer at less load does not.
        assertTrue(ProgressAnalysis.isAllTimeBest(history, LoggedSet(22.5, 10), "Weighted plank hold"))
        assertFalse(ProgressAnalysis.isAllTimeBest(history, LoggedSet(15.0, 60), "Weighted plank hold"))
    }
}
