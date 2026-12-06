package com.squeeze.core.scan

import com.squeeze.core.scan.TurnScan.Frame
import com.squeeze.core.scan.TurnScan.Level
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TurnScanTest {

    /** Silhouette width of an ellipse with half-axes a (across) and b (deep), seen at [deg]. */
    private fun ellipseWidth(a: Double, b: Double, deg: Double): Double {
        val t = deg * PI / 180.0
        return 2.0 * sqrt(a * a * cos(t) * cos(t) + b * b * sin(t) * sin(t))
    }

    /** Ramanujan's perimeter of the same ellipse, the answer a tape would give. */
    private fun ellipsePerimeter(a: Double, b: Double): Double {
        val h = (a - b) * (a - b) / ((a + b) * (a + b))
        return PI * (a + b) * (1 + 3 * h / (10 + sqrt(4 - 3 * h)))
    }

    private fun turn(a: Double, b: Double, steps: Int = 72, cmPerPx: Double = 0.5, from: Double = 0.0, to: Double = 360.0) =
        (0 until steps).map { i ->
            val deg = from + (to - from) * i / steps
            Frame(deg, mapOf(Level.WAIST to ellipseWidth(a, b, deg) / cmPerPx, Level.NECK to 12.0 / cmPerPx), cmPerPx)
        }

    @Test
    fun `a full turn round an elliptical waist reads its tape girth`() {
        // 32 cm across, 24 cm deep: a real waist, and far from a circle.
        val girth = assertNotNull(TurnScan.girth(turn(16.0, 12.0), Level.WAIST))
        val truth = ellipsePerimeter(16.0, 12.0)
        assertTrue(abs(girth.centimetres - truth) < 0.01 * truth, "read ${girth.centimetres}, tape $truth")
        assertEquals(TurnScan.BINS, girth.binsSeen)
        assertEquals(32.0, girth.frontCm, 1.0)
        assertEquals(24.0, girth.sideCm, 1.0)
    }

    @Test
    fun `a deeper belly reads a bigger girth at the same front width`() {
        val flat = assertNotNull(TurnScan.girth(turn(16.0, 11.0), Level.WAIST)).centimetres
        val deep = assertNotNull(TurnScan.girth(turn(16.0, 15.0), Level.WAIST)).centimetres
        assertTrue(deep > flat + 8.0, "flat $flat deep $deep")
    }

    @Test
    fun `turning faster through one side does not tilt the answer`() {
        val even = assertNotNull(TurnScan.girth(turn(16.0, 12.0), Level.WAIST)).centimetres
        // Twice as many frames from the front half as from the side.
        val uneven = turn(16.0, 12.0, steps = 48, from = -45.0, to = 45.0) + turn(16.0, 12.0, steps = 24, from = 45.0, to = 135.0)
        val read = assertNotNull(TurnScan.girth(uneven, Level.WAIST)).centimetres
        assertEquals(even, read, 0.02 * even)
    }

    @Test
    fun `a quarter turn is not enough`() {
        assertNull(TurnScan.girth(turn(16.0, 12.0, from = 0.0, to = 90.0), Level.WAIST))
        assertNull(TurnScan.read(turn(16.0, 12.0, steps = 10)))
    }

    @Test
    fun `the neck is read from a few directions because it is nearly round`() {
        // Seen only over a third of the half turn: too little for a waist, enough for a neck.
        val frames = turn(16.0, 12.0, from = 0.0, to = 60.0)
        assertNull(TurnScan.girth(frames, Level.WAIST))
        val neck = assertNotNull(TurnScan.girth(frames, Level.NECK))
        assertEquals(PI * 12.0, neck.centimetres, 0.5)
    }

    @Test
    fun `a few frames with an arm in the outline cannot move the median`() {
        val clean = turn(16.0, 12.0)
        val armed = clean.mapIndexed { i, f ->
            if (i % 6 == 0) f.copy(widthsPx = f.widthsPx + (Level.WAIST to f.widthsPx.getValue(Level.WAIST) * 1.4)) else f
        }
        val a = assertNotNull(TurnScan.girth(clean, Level.WAIST)).centimetres
        val b = assertNotNull(TurnScan.girth(armed, Level.WAIST)).centimetres
        assertEquals(a, b, 0.01 * a)
    }

    @Test
    fun `missing sectors are filled from their neighbours round the turn`() {
        val filled = TurnScan.fillCircular(listOf(10.0, null, 20.0, null, null, 40.0))
        listOf(10.0, 15.0, 20.0, 80.0 / 3, 100.0 / 3, 40.0).zip(filled).forEach { (want, got) -> assertEquals(want, got, 1e-9) }
        // The last sector wraps to the first.
        assertEquals(listOf(10.0, 20.0, 15.0), TurnScan.fillCircular(listOf(10.0, 20.0, null)))
    }

    @Test
    fun `facing the camera reads zero and side on reads ninety, folded to a half turn`() {
        val front = assertNotNull(TurnScan.facing(Point3(0.2, 0.0, 0.0), Point3(-0.2, 0.0, 0.0), Point3(0.1, 0.5, 0.0), Point3(-0.1, 0.5, 0.0)))
        assertEquals(0.0, front, 1e-9)
        val side = assertNotNull(TurnScan.facing(Point3(0.0, 0.0, 0.2), Point3(0.0, 0.0, -0.2), Point3(0.0, 0.5, 0.1), Point3(0.0, 0.5, -0.1)))
        assertEquals(90.0, side, 1e-9)
        assertEquals(0.0, TurnScan.fold(180.0), 1e-9)
        assertEquals(170.0, TurnScan.fold(-10.0), 1e-9)
        assertEquals(TurnScan.BINS - 1, TurnScan.binOf(179.9))
    }

    @Test
    fun `the body run at a row leaves a clear arm out`() {
        // arm, gap, torso, gap, arm
        val row = BooleanArray(40) { it in 2..5 || it in 10..29 || it in 34..37 }
        assertEquals(20, TurnScan.runWidth(row, centre = 20))
        assertEquals(20, TurnScan.runWidth(row, centre = 8, reach = 3), "nearest body within reach")
        assertNull(TurnScan.runWidth(BooleanArray(40), centre = 20))
    }

    @Test
    fun `levels sit between mouth, shoulders and hips`() {
        val rows = assertNotNull(TurnScan.rows(mouthY = 0.15, shoulderY = 0.25, hipY = 0.55))
        assertTrue(rows.neck in 0.15..0.25)
        assertTrue(rows.waist in 0.25..0.55)
        assertTrue(rows.hipFrom < 0.55 && rows.hipTo > 0.55)
        assertNull(TurnScan.rows(mouthY = 0.3, shoulderY = 0.25, hipY = 0.55))
    }

    @Test
    fun `scale comes from stature, or from depth when the two agree`() {
        val stature = assertNotNull(TurnScan.cmPerPxFromStature(180.0, 40, 939, 1000))
        assertEquals(0.2, stature, 1e-9)
        assertNull(TurnScan.cmPerPxFromStature(180.0, 0, 900, 1000), "head cut off")
        val depth = assertNotNull(TurnScan.cmPerPxFromDepth(239.0, 1250.0))
        assertEquals(0.2, depth, 1e-9)
        assertEquals(depth to true, TurnScan.chooseScale(stature, depth))
        assertEquals(stature to false, TurnScan.chooseScale(stature, depth * 1.3))
        assertNull(TurnScan.cmPerPxFromDepth(20.0, 1250.0))
    }
}
