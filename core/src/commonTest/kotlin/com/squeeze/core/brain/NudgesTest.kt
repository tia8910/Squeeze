package com.squeeze.core.brain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NudgesTest {
    @Test
    fun `calls before the usual time, once there is one`() {
        assertNull(Nudges.trainingMinute(listOf(1140, 1150)))
        assertEquals(1140 - 60 - 45, Nudges.trainingMinute(listOf(1140, 1100, 1160, 1150, 1140)))
        // Trains whenever: nothing to follow.
        assertNull(Nudges.trainingMinute(listOf(400, 700, 1000, 1300, 480, 1200)))
    }

    @Test
    fun `quiet hours run over midnight`() {
        assertTrue(Nudges.quiet(23 * 60, 22 * 60, 7 * 60))
        assertTrue(Nudges.quiet(60, 22 * 60, 7 * 60))
        assertFalse(Nudges.quiet(7 * 60, 22 * 60, 7 * 60))
        assertTrue(Nudges.quiet(13 * 60, 12 * 60, 14 * 60))
        assertFalse(Nudges.quiet(0, 600, 600))
    }

    @Test
    fun `an ignored kind slows down but never stops`() {
        assertTrue(Nudges.worthSending(3, 0))
        assertFalse(Nudges.worthSending(4, 0))
        assertTrue(Nudges.worthSending(4, 1))
        assertFalse(Nudges.worthSending(20, 2))
        assertTrue(Nudges.worthSending(20, 3))
    }

    @Test
    fun `the training call names the session and the week`() {
        val d = TrainingDay("Push", 55, listOf("Bench Press", "Overhead Press", "Dip"), done = 2, planned = 4, left = 1)
        assertEquals(Nudge("Push today, 55 min", "2 of 4 done this week. You start with Bench Press, then Overhead Press and Dip."), Nudges.training(d))
        assertTrue("complete" in Nudges.training(d.copy(done = 3)).text)
        assertEquals("Time to train", Nudges.training(TrainingDay(null)).title)
    }

    @Test
    fun `the last call comes only when the week needs today`() {
        val d = TrainingDay("Push", 55, done = 2, planned = 4, left = 1)
        assertNotNull(Nudges.lastCall(d))
        assertNull(Nudges.lastCall(d.copy(left = 2)))
        assertNull(Nudges.lastCall(d.copy(done = 4)))
        assertTrue("5 week" in Nudges.lastCall(d.copy(streakWeeks = 5))!!.title)
    }

    @Test
    fun `water speaks up only when clearly behind`() {
        assertNull(Nudges.glassesBehind(1500, 3000, 14))
        assertEquals(4, Nudges.glassesBehind(0, 3000, 14))
        assertNull(Nudges.glassesBehind(0, 3000, 8))
        assertNull(Nudges.glassesBehind(0, 0, 20))
    }
}
