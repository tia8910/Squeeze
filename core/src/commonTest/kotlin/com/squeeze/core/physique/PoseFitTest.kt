package com.squeeze.core.physique

import com.squeeze.core.form.Joint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PoseFitTest {

    /**
     * A body facing the camera, arms out to the sides, in a frame [aspect] wide over high.
     * Positions are in true proportions (frame height units), centred at [cx], [cy], scaled by
     * [s], then turned into frame fractions.
     */
    private fun body(
        aspect: Double = 9.0 / 16.0,
        cx: Double = 0.28,
        cy: Double = 0.5,
        s: Double = 1.0,
        leftWristY: Double = -0.2,
        ankleHalf: Double = 0.06,
    ): Map<Int, Joint> {
        // Offsets from the torso middle; the torso is 0.2 long (shoulders at -0.1, hips at 0.1).
        val shape = mapOf(
            11 to (0.07 to -0.1), 12 to (-0.07 to -0.1),
            13 to (0.15 to -0.1), 14 to (-0.15 to -0.1),
            15 to (0.15 to leftWristY), 16 to (-0.15 to -0.2),
            23 to (0.05 to 0.1), 24 to (-0.05 to 0.1),
            25 to (0.055 to 0.25), 26 to (-0.055 to 0.25),
            27 to (ankleHalf to 0.4), 28 to (-ankleHalf to 0.4),
        )
        return shape.mapValues { (_, o) -> Joint((cx + o.first * s) / aspect, cy + o.second * s, 0.95) }
    }

    @Test
    fun `the same pose anywhere in the picture and at any size matches fully`() {
        val target = body()
        val user = body(aspect = 3.0 / 4.0, cx = 0.45, cy = 0.55, s = 0.7)
        val fit = PoseFit.compare(user, 3.0 / 4.0, target, 9.0 / 16.0)
        assertEquals(100, fit.percent)
        assertEquals(PoseFit.TARGETS.toSet(), fit.inPlace)
        assertNull(fit.nudge)
        assertTrue(fit.matched)
        assertEquals(PoseFit.Band.MATCHED, PoseFit.band(fit.percent))
    }

    @Test
    fun `a low hand is the nudge, named on the side the user feels`() {
        val target = body(leftWristY = -0.3)
        val user = body(leftWristY = 0.0)
        val fit = PoseFit.compare(user, 9.0 / 16.0, target, 9.0 / 16.0)
        assertEquals(LiveRead.WRIST_LEFT, fit.worst)
        assertFalse(LiveRead.WRIST_LEFT in fit.inPlace)
        val nudge = assertNotNull(fit.nudge)
        assertEquals(PoseFit.Fix.RAISE_HAND, nudge.fix)
        assertEquals("Raise your left hand", nudge.text(mirrored = false))
        // On a mirror the hand the model calls left is the user's right.
        assertEquals("Raise your right hand", nudge.text(mirrored = true))
        assertTrue(fit.percent < 100)
    }

    @Test
    fun `feet together against a wide stance asks for a wider stance`() {
        val target = body(ankleHalf = 0.16)
        val user = body(ankleHalf = 0.03)
        val fit = PoseFit.compare(user, 9.0 / 16.0, target, 9.0 / 16.0)
        assertEquals(PoseFit.Fix.STAND_WIDER, fit.nudge?.fix)
        assertEquals("Stand a little wider", fit.nudge?.text(false))
    }

    @Test
    fun `nobody in view is not seen and is asked in`() {
        val fit = PoseFit.compare(emptyMap(), 0.75, body(), 9.0 / 16.0)
        assertFalse(fit.seen)
        assertEquals(0, fit.percent)
        assertEquals(PoseFit.Fix.STEP_IN, fit.nudge?.fix)
    }

    @Test
    fun `feet out of the picture ask the user to step back`() {
        val user = body().toMutableMap()
        user[27] = user.getValue(27).copy(visibility = 0.05)
        val fit = PoseFit.compare(user, 9.0 / 16.0, body(), 9.0 / 16.0)
        assertEquals(PoseFit.Fix.STEP_BACK, fit.nudge?.fix)
        assertFalse(27 in fit.inPlace)
    }

    @Test
    fun `score bands`() {
        assertEquals(PoseFit.Band.FAR, PoseFit.band(59))
        assertEquals(PoseFit.Band.CLOSE, PoseFit.band(60))
        assertEquals(PoseFit.Band.CLOSE, PoseFit.band(84))
        assertEquals(PoseFit.Band.MATCHED, PoseFit.band(85))
    }

    @Test
    fun `mirroring flips x and swaps sides`() {
        val m = PoseFit.mirrored(mapOf(15 to Joint(0.2, 0.3), 16 to Joint(0.7, 0.3), 0 to Joint(0.5, 0.1)))
        assertEquals(0.8, m.getValue(16).x, 1e-9)
        assertEquals(0.3, m.getValue(15).x, 1e-9)
        assertEquals(0.5, m.getValue(0).x, 1e-9)
    }

    @Test
    fun `a pose matches the mirror image of itself once mirrored`() {
        val target = body(leftWristY = -0.35)
        val fit = PoseFit.compare(PoseFit.mirrored(PoseFit.mirrored(target)), 9.0 / 16.0, target, 9.0 / 16.0)
        assertEquals(100, fit.percent)
    }

    @Test
    fun `glows sit on the muscles each pose shows`() {
        val joints = body()
        val glows = PoseFit.glows(PoseFit.muscles(VideoCheck.Step.FRONT_DOUBLE_BICEPS), joints, 9.0 / 16.0)
        assertEquals(2, glows.count { it.muscle == PoseFit.Muscle.BICEPS })
        assertEquals(1, glows.count { it.muscle == PoseFit.Muscle.ABS })
        val abs = glows.first { it.muscle == PoseFit.Muscle.ABS }
        // Between the shoulders and the hips, nearer the hips.
        assertTrue(abs.y > 0.5 && abs.y < 0.6)
        assertTrue(abs.radius > 0.0 && abs.radius < 0.2)
        assertTrue(PoseFit.glows(setOf(PoseFit.Muscle.LATS), emptyMap(), 0.5).isEmpty())
        VideoCheck.steps.forEach { assertTrue(PoseFit.muscles(it).isNotEmpty()) }
    }

    @Test
    fun `the lock needs three seconds held and forgives a small wobble`() {
        val lock = PoseLock()
        assertFalse(lock.update(70, 0))
        assertFalse(lock.holding)
        assertFalse(lock.update(90, 1_000))
        assertTrue(lock.holding)
        assertEquals(3, lock.secondsLeft(1_000))
        // A dip to 80 keeps the count going.
        assertFalse(lock.update(80, 2_000))
        assertEquals(0.5, lock.progress(2_500), 1e-9)
        assertEquals(2, lock.secondsLeft(2_500))
        assertTrue(lock.update(88, 4_000))
        assertTrue(lock.locked)
        assertFalse(lock.update(90, 4_100))
        assertEquals(1.0, lock.progress(5_000), 1e-9)
    }

    @Test
    fun `falling well under the match restarts the hold`() {
        val lock = PoseLock()
        lock.update(90, 0)
        lock.update(60, 2_000)
        assertFalse(lock.holding)
        assertFalse(lock.update(90, 2_500))
        assertFalse(lock.update(90, 5_000))
        assertTrue(lock.update(90, 5_500))
        lock.reset()
        assertFalse(lock.locked)
    }
}
