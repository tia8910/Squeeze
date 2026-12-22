package com.squeeze.core.scan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LightMeterTest {

    private val w = 120
    private val h = 160
    private val pose = FrontPoseGeometry(
        shoulderLeft = PosePoint(0.65, 0.25), shoulderRight = PosePoint(0.35, 0.25),
        hipLeft = PosePoint(0.60, 0.55), hipRight = PosePoint(0.40, 0.55),
    )

    /** A frame with a trunk drawn by [body] (0..1 across, 0..1 down) in front of a room at [room]. */
    private fun frame(room: Int, body: (Double, Double) -> Int) = IntArray(w * h) { i ->
        val x = (i % w).toDouble() / w
        val y = (i / w).toDouble() / h
        if (x in 0.35..0.65 && y in 0.25..0.55) body((x - 0.35) / 0.3, (y - 0.25) / 0.3) else room
    }

    private fun kind(luma: IntArray, ev: Double? = 7.0, sideOn: Boolean = false, p: FrontPoseGeometry? = pose) =
        assertNotNull(LightMeter.read(luma, w, p, ev, sideOn)).kind

    @Test
    fun `even light in a bright room is good`() {
        assertEquals(LightReading(LightKind.GOOD, 4), LightMeter.read(frame(150) { _, _ -> 130 }, w, pose, 7.0))
    }

    @Test
    fun `a dim room the camera has brightened is still called dim or dark`() {
        // The picture is the same in all three: only the exposure tells them apart.
        val picture = frame(150) { _, _ -> 130 }
        assertEquals(LightKind.DARK, kind(picture, ev = 2.0))
        assertEquals(LightKind.DIM, kind(picture, ev = 4.0))
        assertEquals(LightKind.GOOD, kind(picture, ev = 6.0))
    }

    @Test
    fun `a dark picture is dark even when the camera gives no exposure`() {
        assertEquals(LightKind.DARK, kind(frame(20) { _, _ -> 15 }, ev = null))
        assertEquals(LightKind.GOOD, kind(frame(150) { _, _ -> 130 }, ev = null))
    }

    @Test
    fun `a window behind the body is found`() {
        assertEquals(LightKind.BEHIND, kind(frame(254) { _, _ -> 45 }))
    }

    @Test
    fun `a black shirt in good light is not called dark or backlit`() {
        assertEquals(LightKind.GOOD, kind(frame(170) { _, _ -> 30 }))
    }

    @Test
    fun `a white shirt in good light is not glare`() {
        assertEquals(LightKind.GOOD, kind(frame(140) { _, _ -> 235 }))
    }

    @Test
    fun `sun that burns out the skin is glare`() {
        assertEquals(LightKind.GLARE, kind(frame(140) { x, _ -> if (x < 0.5) 255 else 200 }))
    }

    @Test
    fun `a lamp to one side is found from either side, and ignored when standing side on`() {
        assertEquals(LightKind.ONE_SIDE, kind(frame(120) { x, _ -> (200 - 140 * x).toInt() }))
        assertEquals(LightKind.ONE_SIDE, kind(frame(120) { x, _ -> (60 + 140 * x).toInt() }))
        assertEquals(LightKind.GOOD, kind(frame(120) { x, _ -> (60 + 140 * x).toInt() }, sideOn = true))
    }

    @Test
    fun `the soft fall of light round a body is normal`() {
        assertEquals(LightKind.GOOD, kind(frame(120) { x, _ -> (150 - 30 * x).toInt() }))
    }

    @Test
    fun `light from above is shown but never asked about`() {
        val reading = kind(frame(120) { _, y -> (210 - 170 * y).toInt() })
        assertEquals(LightKind.ABOVE, reading)
        assertNull(reading.advice)
    }

    @Test
    fun `with nobody in view only the amount of light is judged`() {
        assertEquals(LightKind.GOOD, kind(frame(254) { _, _ -> 45 }, p = null))
        assertEquals(LightKind.DARK, kind(frame(150) { _, _ -> 130 }, ev = 1.0, p = null))
    }

    @Test
    fun `exposure value follows the camera`() {
        // f1.8, a fiftieth of a second at ISO 500, is an ordinary lit room.
        val room = assertNotNull(LightMeter.exposureValue(20_000_000, 500, 1.8))
        assertTrue(room in 4.9..5.1, "$room")
        // One stop less light: twice the time, one lower.
        assertEquals(room - 1, assertNotNull(LightMeter.exposureValue(40_000_000, 500, 1.8)), 1e-9)
        assertNull(LightMeter.exposureValue(null, 500, 1.8))
        assertNull(LightMeter.exposureValue(0, 500, 1.8))
    }

    @Test
    fun `a single odd frame does not change what is shown`() {
        val steady = SteadyLight()
        val good = LightReading(LightKind.GOOD, 4)
        val side = LightReading(LightKind.ONE_SIDE, 4)
        assertEquals(good, steady.next(good))
        assertEquals(good, steady.next(side))
        assertEquals(good, steady.next(good))
        assertEquals(good, steady.next(side))
        assertEquals(side, steady.next(side))
        assertEquals(side, steady.next(null))
    }
}
