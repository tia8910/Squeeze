package com.squeeze.core.scan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SteadyReadTest {

    private val dim = 8
    private fun axis(i: Int) = DoubleArray(dim).also { it[i] = 1.0 }

    private val ladder = PromptSet(
        anchors = doubleArrayOf(5.0, 10.0, 15.0, 20.0, 28.0),
        embeddings = (0 until 5).map { axis(it) },
    )

    @Test
    fun `looks that agree read the same as one look, with no spread to speak of`() {
        val one = assertNotNull(AppearanceEstimator.read(axis(2), listOf(ladder)))
        val many = assertNotNull(AppearanceEstimator.readSteady(List(4) { axis(2) }, listOf(ladder)))
        assertEquals(one.percent, many.percent, 1e-9)
        assertEquals(0.0, assertNotNull(many.spread), 1e-9)
        assertEquals(AppearanceEstimator.STANDARD_ERROR_PERCENT, AppearanceEstimator.standardError(many), 1e-9)
    }

    @Test
    fun `looks that disagree are averaged, and the interval widens`() {
        val many = assertNotNull(AppearanceEstimator.readSteady(listOf(axis(1), axis(3)), listOf(ladder)))
        // Halfway between 10 and 20 on the embedding, so near 15 once read.
        assertTrue(many.percent in 12.0..18.0, "read ${many.percent}")
        assertEquals(10.0, assertNotNull(many.spread), 0.1)
        assertTrue(AppearanceEstimator.standardError(many) > AppearanceEstimator.STANDARD_ERROR_PERCENT)
        assertTrue(assertNotNull(many.spread) > AppearanceEstimator.UNSTEADY_SPREAD)
    }

    @Test
    fun `a single look carries no spread, and unreadable looks are dropped`() {
        val bad = DoubleArray(dim) { Double.NaN }
        val reading = assertNotNull(AppearanceEstimator.readSteady(listOf(axis(0), bad), listOf(ladder)))
        assertNull(reading.spread)
        assertNull(AppearanceEstimator.readSteady(listOf(bad), listOf(ladder)))
        assertNull(AppearanceEstimator.readSteady(emptyList(), listOf(ladder)))
    }

    @Test
    fun `embeddings are normalised before averaging, so one long vector cannot dominate`() {
        val long = axis(0).map { it * 50.0 }.toDoubleArray()
        val a = assertNotNull(AppearanceEstimator.readSteady(listOf(long, axis(4)), listOf(ladder)))
        val b = assertNotNull(AppearanceEstimator.readSteady(listOf(axis(0), axis(4)), listOf(ladder)))
        assertEquals(b.percent, a.percent, 1e-9)
    }
}
