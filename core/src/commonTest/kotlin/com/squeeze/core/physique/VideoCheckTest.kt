package com.squeeze.core.physique

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VideoCheckTest {

    @Test
    fun `quarter turns first, then the mandatory poses`() {
        assertEquals(10, VideoCheck.steps.size)
        assertEquals(VideoCheck.Step.RIGHT, VideoCheck.next(VideoCheck.Step.FRONT))
        assertEquals(VideoCheck.Step.ABS_AND_THIGH, VideoCheck.steps.last())
        assertNull(VideoCheck.next(VideoCheck.Step.ABS_AND_THIGH))
    }

    @Test
    fun `each pose owns its stretch of the video`() {
        val w = VideoCheck.windows(listOf(VideoCheck.Step.FRONT to 0L, VideoCheck.Step.RIGHT to 7_000L), 13_500L)
        assertEquals(Triple(VideoCheck.Step.FRONT, 0L, 7_000L), w[0])
        assertEquals(Triple(VideoCheck.Step.RIGHT, 7_000L, 13_500L), w[1])
        assertEquals(listOf(0L, 250L, 500L, 750L), VideoCheck.sampleTimes(0, 1_000))
        assertEquals(2.5, VideoCheck.median(listOf(4.0, 1.0, 2.0, 3.0))!!, 1e-9)
        assertNull(VideoCheck.median(emptyList()))
    }

    @Test
    fun `a pose locks in after three unbroken seconds`() {
        val hold = VideoCheck.Hold()
        assertFalse(hold.update(true, 1_000))
        assertEquals(3, hold.secondsLeft(1_000))
        assertFalse(hold.update(true, 2_500))
        assertEquals(0.5, hold.progress(2_500), 1e-9)
        assertEquals(2, hold.secondsLeft(2_500))
        assertTrue(hold.update(true, 4_000))
    }

    @Test
    fun `a break in the pose starts the count again`() {
        val hold = VideoCheck.Hold()
        hold.update(true, 0)
        hold.update(true, 2_900)
        assertFalse(hold.update(false, 2_950))
        assertFalse(hold.update(true, 3_000))
        assertFalse(hold.update(true, 5_900))
        assertTrue(hold.update(true, 6_000))
    }

    @Test
    fun `only the newest videos are kept`() {
        val checks = listOf("a" to 1L, "b" to 5L, "c" to 3L, "d" to 4L)
        assertEquals(listOf("c", "a"), VideoCheck.videosToDrop(checks, keep = 2))
        assertEquals(emptyList(), VideoCheck.videosToDrop(checks, keep = null))
        assertEquals(emptyList(), VideoCheck.videosToDrop(checks, keep = 8))
        assertEquals(4, VideoCheck.videosToDrop(checks, keep = 0).size)
    }
}
