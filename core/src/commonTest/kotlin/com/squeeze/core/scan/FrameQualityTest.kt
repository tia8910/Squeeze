package com.squeeze.core.scan

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FrameQualityTest {

    private val w = 120
    private val h = 120

    /** Edges and fine texture, as skin and clothing have. */
    private val sharp = Random(3).let { r ->
        IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            ((if ((x / 17 + y / 23) % 2 == 0) 90 else 170) + r.nextInt(-12, 13)).coerceIn(0, 255)
        }
    }

    private fun soften(src: IntArray, r: Int, down: Boolean = true) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        var sum = 0
        var n = 0
        for (dx in -r..r) for (dy in if (down) -r..r else 0..0) {
            sum += src[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
            n++
        }
        sum / n
    }

    @Test
    fun `blur rises as a picture softens and crosses the line`() {
        val a = assertNotNull(FrameQuality.blur(sharp, w))
        val b = assertNotNull(FrameQuality.blur(soften(sharp, 1), w))
        val c = assertNotNull(FrameQuality.blur(soften(sharp, 4), w))
        assertTrue(a < b && b < c, "$a $b $c")
        assertTrue(a < FrameQuality.BLURRED && c > FrameQuality.BLURRED, "$a $c")
    }

    @Test
    fun `movement to one side only is still caught`() {
        val moved = assertNotNull(FrameQuality.blur(soften(sharp, 5, down = false), w))
        assertTrue(moved > FrameQuality.BLURRED, "$moved")
    }

    @Test
    fun `brightness does not change the blur`() {
        val dim = IntArray(sharp.size) { sharp[it] / 2 }
        assertEquals(FrameQuality.blur(sharp, w)!!, FrameQuality.blur(dim, w)!!, 0.05)
    }

    @Test
    fun `nothing to judge gives no answer`() {
        assertNull(FrameQuality.blur(IntArray(w * h) { 128 }, w))
        assertNull(FrameQuality.blur(IntArray(100), 10))
    }

    @Test
    fun `a dark room is dark, dark clothes in a lit room are not`() {
        assertTrue(FrameQuality.tooDark(IntArray(1000) { 20 + it % 40 }))
        assertTrue(!FrameQuality.tooDark(IntArray(1000) { if (it % 5 == 0) 170 else 25 }))
    }

    @Test
    fun `a burst gives its sharpest shots, and one shot even when all are soft`() {
        assertEquals(listOf(2, 0), FrameQuality.best(listOf(0.44, 0.7, 0.38)))
        assertEquals(listOf(1), FrameQuality.best(listOf(0.8, 0.6, 0.7)))
        assertEquals(3, FrameQuality.best(listOf(0.4, 0.41, 0.42, 0.43, 0.39)).size)
        assertTrue(FrameQuality.best(emptyList()).isEmpty())
    }

    @Test
    fun `an upright phone is level either way up, a leaning one is told`() {
        assertEquals(0.0, PhoneLevel.lean(0.0, 9.81, 0.0)!!, 1e-9)
        assertEquals(0.0, PhoneLevel.lean(9.81, 0.0, 0.0)!!, 1e-9)
        val t = 15 * PI / 180
        assertEquals(15.0, PhoneLevel.lean(0.0, 9.81 * kotlin.math.cos(t), 9.81 * sin(t))!!, 1e-6)
        assertNull(PhoneLevel.advice(6.0))
        assertNotNull(PhoneLevel.advice(15.0))
        assertNull(PhoneLevel.lean(0.0, 0.0, 0.0))
    }

    @Test
    fun `a lean takes more off the girths the further it goes`() {
        assertEquals(0.0, PhoneLevel.girthLoss(0.0), 1e-9)
        assertEquals(0.02, PhoneLevel.girthLoss(10.0), 0.005)
        assertEquals(0.04, PhoneLevel.girthLoss(15.0), 0.01)
    }

    @Test
    fun `advice that cannot be followed stops holding up the photo`() {
        val p = PatientAdvice(10_000)
        assertEquals("Dark", p.next("Dark", 0))
        assertNull(p.next(null, 3_000))
        assertEquals("Dark", p.next("Dark", 9_000))
        assertNull(p.next("Dark", 10_000))
        p.reset()
        assertEquals("Dark", p.next("Dark", 20_000))
    }
}
