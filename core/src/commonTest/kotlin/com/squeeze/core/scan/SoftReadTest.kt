package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The model's own numbers for pictures of one body at known body fat (design/coach/body), read
 * with the shipped model by tools/vlm.
 */
class SoftReadTest {
    private val ladder = doubleArrayOf(5.0, 8.0, 15.0, 20.0, 30.0)
    private fun first(percent: Double, vararg weights: Double) = AppearanceReading(percent, ladder, weights)

    @Test
    fun aMuscularManWithASoftWaistIsNotReadAsLean() {
        val man18 = SoftRead.settle(first(9.8, .08, .68, .18, .06, .0), 0.63, 19.7, 0.795).percent
        val man24 = SoftRead.settle(first(12.7, .02, .44, .37, .17, .0), 0.61, 23.7, 0.82).percent
        val reported = SoftRead.settle(first(11.5, .03, .56, .28, .12, .0), 0.62, 23.7, 0.827).percent
        val man36 = SoftRead.settle(first(26.7, .0, .05, .12, .05, .79), 0.42, 30.5, 0.877).percent
        assertTrue(abs(man18 - 18) < 4, "18: $man18")
        assertTrue(abs(man24 - 24) < 4, "24: $man24")
        assertTrue(reported in 19.0..26.0, "reported $reported")
        assertTrue(man36 > 26, "36: $man36")
        assertTrue(man18 < man24 && man24 < man36)
    }

    @Test
    fun aSixPackOnShowKeepsTheFirstRead() {
        val lean = first(9.0, .08, .77, .11, .03, .0)
        assertEquals(9.0, SoftRead.settle(lean, 0.82, 16.4, 0.80).percent)
    }

    @Test
    fun aRealSoftManStaysWhereHeWas() {
        // Read at 15 before, known at 16 to 17, waist over hips 0.82.
        val percent = SoftRead.settle(first(15.0, .01, .25, .42, .3, .02), 0.4, 17.0, 0.82).percent
        assertTrue(percent in 15.0..18.5, "$percent")
    }

    @Test
    fun aHipMeasuredWrongIsLeftOut() {
        val heavy = first(26.0, .0, .06, .14, .05, .75)
        assertEquals(SoftRead.settle(heavy, 0.43, 30.5, null).percent, SoftRead.settle(heavy, 0.43, 30.5, 0.73).percent, 1e-9)
    }

    @Test
    fun theBarsAverageToTheFigure() {
        val r = SoftRead.settle(first(11.5, .03, .56, .28, .12, .0), 0.61, 23.7, null)
        val w = r.weights!!
        assertEquals(1.0, w.sum(), 1e-9)
        assertEquals(r.percent, ladder.indices.sumOf { ladder[it] * w[it] }, 0.05)
    }

    @Test
    fun theOutlineRisesWithTheWaist() {
        assertEquals(16.4, SoftRead.outlinePercent(0.82)!!, 0.2)
        assertTrue(SoftRead.outlinePercent(0.9)!! > SoftRead.outlinePercent(0.85)!!)
        assertNull(SoftRead.outlinePercent(null))
        assertNull(SoftRead.outlinePercent(0.5))
    }
}
