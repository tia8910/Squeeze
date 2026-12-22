package com.squeeze.core.scan

import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MuscleFusionTest {

    @Test
    fun `the spreads are the ones measured`() {
        assertEquals(0.089, sqrt(MuscleFusion.lookVariance(1)), 0.002)
        assertEquals(0.066, sqrt(MuscleFusion.lookVariance(4)), 0.002)
    }

    @Test
    fun `more shots leave less doubt`() {
        val one = assertNotNull(MuscleFusion.settle(listOf(0.5 to 4)))
        val three = assertNotNull(MuscleFusion.settle(listOf(0.5 to 4, 0.5 to 1, 0.5 to 1)))
        assertTrue(three.error < one.error * 0.8, "${three.error} against ${one.error}")
    }

    @Test
    fun `a steadier read counts for more`() {
        val s = assertNotNull(MuscleFusion.settle(listOf(0.6 to 4, 0.4 to 1)))
        assertTrue(s.value > 0.5)
    }

    @Test
    fun `one bad crop among three is left out, but two reads are only averaged`() {
        assertEquals(0.6, MuscleFusion.settle(listOf(0.6 to 1, 0.6 to 1, 0.1 to 1))!!.value, 1e-9)
        assertEquals(0.35, MuscleFusion.settle(listOf(0.6 to 1, 0.1 to 1))!!.value, 1e-9)
    }

    @Test
    fun `settling three shots lands nearer the truth than one`() {
        val r = Random(7)
        fun noisy(looks: Int) = 0.5 + sqrt(MuscleFusion.lookVariance(looks)) * (List(12) { r.nextDouble() }.sum() - 6)
        var one = 0.0
        var three = 0.0
        repeat(4000) {
            val a = noisy(4)
            one += (a - 0.5) * (a - 0.5)
            val s = MuscleFusion.settle(listOf(a to 4, noisy(1) to 1, noisy(1) to 1))!!.value
            three += (s - 0.5) * (s - 0.5)
        }
        assertTrue(sqrt(three / one) < 0.8, "${sqrt(three / one)}")
    }

    @Test
    fun `groups are settled one by one and sides need both arms`() {
        val out = MuscleFusion.combine(
            listOf(
                MuscleRead(mapOf(MuscleGroup.ARMS to 0.4, MuscleGroup.CHEST to 0.6), 4),
                MuscleRead(mapOf(MuscleGroup.ARMS to 0.4), 1),
            ),
        )
        assertEquals(setOf(MuscleGroup.ARMS, MuscleGroup.CHEST), out.keys)
        assertTrue(out.getValue(MuscleGroup.ARMS).error < out.getValue(MuscleGroup.CHEST).error)
        assertNull(MuscleFusion.sides(listOf(listOf(0.5) to 4)))
        assertEquals(0.4, MuscleFusion.sides(listOf(listOf(0.4, 0.7) to 4, listOf(0.9) to 1))!!.first, 1e-9)
        assertNull(MuscleFusion.settle(emptyList()))
    }
}
