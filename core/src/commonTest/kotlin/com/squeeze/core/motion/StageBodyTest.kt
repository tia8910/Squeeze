package com.squeeze.core.motion

import com.squeeze.core.model.Sex
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StageBodyTest {
    private fun man(kg: Double, fat: Double) = StageBody.of(Sex.MALE, kg, 178.0, fat)

    @Test
    fun aLeanMuscularManIsTheCoach() {
        val b = man(76.5, 11.0)
        assertTrue(abs(b.softness) < 0.15f && abs(b.build) < 0.15f)
        assertEquals(0f, b.cover)
    }

    @Test
    fun fatCoversTheAbsStepByStep() {
        val steps = listOf(10.0, 13.0, 16.0, 19.0, 22.0, 30.0).map { man(80.0, it).cover }
        assertEquals(steps.sorted(), steps)
        assertTrue(steps[1] < 0.2f && steps[2] in 0.4f..0.6f && steps[4] == 1f)
    }

    @Test
    fun theSameWeightLooksSofterWithMoreFatAndBiggerWithLess() {
        val soft = man(90.0, 30.0)
        val lean = man(90.0, 12.0)
        assertTrue(soft.softness > lean.softness + 0.8f)
        assertTrue(lean.build > soft.build + 1f)
    }

    @Test
    fun losingFatAloneKeepsTheMuscle() {
        val before = man(85.0, 25.0)
        val after = man(85.0 * 0.75 / 0.85, 15.0)
        assertTrue(abs(before.build - after.build) < 0.02f)
        assertTrue(after.softness < before.softness - 0.4f)
    }
}
