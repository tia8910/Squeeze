package com.squeeze.core.physique

import com.squeeze.core.form.Joint
import com.squeeze.core.scan.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveReadTest {

    /** A person facing the camera: their left is on the image's right. */
    private fun standing(leftShoulderY: Double = 0.30, leftElbowX: Double = 0.70) = mapOf(
        LiveRead.SHOULDER_LEFT to Joint(0.62, leftShoulderY),
        LiveRead.SHOULDER_RIGHT to Joint(0.38, 0.30),
        LiveRead.ELBOW_LEFT to Joint(leftElbowX, 0.42),
        LiveRead.ELBOW_RIGHT to Joint(0.30, 0.42),
        LiveRead.HIP_LEFT to Joint(0.58, 0.55),
        LiveRead.HIP_RIGHT to Joint(0.42, 0.55),
        LiveRead.KNEE_LEFT to Joint(0.57, 0.75),
        LiveRead.KNEE_RIGHT to Joint(0.43, 0.75),
    )

    @Test
    fun `an even stance reads level and symmetric`() {
        val m = LiveRead.metrics(standing(), poseHeld = true)
        assertEquals(true, m.level)
        assertTrue(assertNotNull(m.symmetry) >= 95)
        assertEquals(1.5, assertNotNull(m.shoulderToHip), 0.01)
        assertTrue(m.match >= 90)
    }

    @Test
    fun `a raised left shoulder is named, and costs symmetry`() {
        val m = LiveRead.metrics(standing(leftShoulderY = 0.27), poseHeld = true)
        assertEquals(false, m.level)
        assertTrue(assertNotNull(m.shoulderTiltDegrees) > 0, "left high reads positive")
        assertTrue(assertNotNull(m.symmetry) < 95)
    }

    @Test
    fun `in a mirror image the other shoulder is the high one`() {
        val seen = assertNotNull(LiveRead.metrics(standing(leftShoulderY = 0.27), true, mirrored = true).shoulderTiltDegrees)
        assertTrue(seen < 0)
    }

    @Test
    fun `the frame's shape is allowed for in the tilt`() {
        val square = assertNotNull(LiveRead.metrics(standing(leftShoulderY = 0.28), true).shoulderTiltDegrees)
        val upright = assertNotNull(LiveRead.metrics(standing(leftShoulderY = 0.28), true, aspect = 0.75).shoulderTiltDegrees)
        assertTrue(upright > square * 1.25, "$upright against $square")
    }

    @Test
    fun `one arm flared and one tucked costs symmetry`() {
        val even = assertNotNull(LiveRead.metrics(standing(), true).symmetry)
        val flared = assertNotNull(LiveRead.metrics(standing(leftElbowX = 0.80), true).symmetry)
        assertTrue(flared < even)
    }

    @Test
    fun `a pose not yet held never reads as matched`() {
        assertTrue(LiveRead.metrics(standing(), poseHeld = false).match <= 85)
    }

    @Test
    fun `missing hips give no symmetry or ratio, and no geometry`() {
        val noHips = standing() - LiveRead.HIP_LEFT - LiveRead.HIP_RIGHT
        val m = LiveRead.metrics(noHips, poseHeld = false)
        assertNull(m.symmetry)
        assertNull(m.shoulderToHip)
        assertNull(LiveRead.geometry(noHips))
    }

    @Test
    fun `the back pose reads no chest or abs, and side poses read nothing`() {
        val back = LiveRead.groupsFor(PhysiquePose.BACK)
        assertTrue(MuscleGroup.CHEST !in back && MuscleGroup.ABS !in back)
        assertTrue(LiveRead.groupsFor(PhysiquePose.SIDE).isEmpty())
    }
}
