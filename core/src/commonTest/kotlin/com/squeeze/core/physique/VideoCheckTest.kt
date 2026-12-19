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

class VideoCheckReadPlanTest {

    private fun fullRecording(): List<Triple<VideoCheck.Step, Long, Long>> {
        val starts = VideoCheck.steps.mapIndexed { i, s -> s to i * VideoCheck.POSE_MS }
        return VideoCheck.windows(starts, VideoCheck.steps.size * VideoCheck.POSE_MS)
    }

    @Test
    fun `a full recording reads far fewer frames than every quarter second`() {
        val windows = fullRecording()
        val before = windows.sumOf { (_, from, to) -> VideoCheck.sampleTimes(from, to).size }
        val after = VideoCheck.readCount(windows)
        assertEquals(240, before)
        assertEquals(120, after)
        // The measuring poses read every frame they read before, so the girths keep their accuracy.
        for ((step, from, to) in windows.filter { VideoCheck.isTurn(it.first) || it.first == VideoCheck.Step.FRONT }) {
            assertEquals(VideoCheck.sampleTimes(from, to), VideoCheck.readTimes(step, from, to))
        }
        val locked = VideoCheck.readCount(windows, VideoCheck.steps.associateWith { s ->
            VideoCheck.steps.indexOf(s) * VideoCheck.POSE_MS + 5_000L
        })
        assertEquals(114, locked)
    }

    @Test
    fun `a held pose is read in its held part only`() {
        val times = VideoCheck.readTimes(VideoCheck.Step.FRONT_DOUBLE_BICEPS, 10_000, 16_000)
        assertEquals(VideoCheck.STEADY_FRAMES, times.size)
        assertTrue(times.all { it >= 12_500 && it < 16_000 }, "$times")
        assertEquals(times.sorted(), times)
    }

    @Test
    fun `a quarter turn is read through the turn for the girths`() {
        val times = VideoCheck.readTimes(VideoCheck.Step.RIGHT, 0, 6_000)
        assertTrue(times.count { it < 3_600 } >= 12, "$times")
        assertTrue(times.any { it > 4_000 })
    }

    @Test
    fun `a pose locked in live is read where it was held`() {
        val times = VideoCheck.readTimes(VideoCheck.Step.SIDE_CHEST, 0, 6_000, lockedAtMs = 4_500)
        assertEquals(VideoCheck.LOCKED_FRAMES, times.size)
        assertTrue(times.all { it in 1_500..4_500 }, "$times")
        // A lock outside the stretch is ignored.
        assertEquals(VideoCheck.STEADY_FRAMES, VideoCheck.readTimes(VideoCheck.Step.SIDE_CHEST, 0, 6_000, lockedAtMs = 9_000).size)
        assertTrue(VideoCheck.readTimes(VideoCheck.Step.FRONT, 5_000, 5_000).isEmpty())
    }
}
