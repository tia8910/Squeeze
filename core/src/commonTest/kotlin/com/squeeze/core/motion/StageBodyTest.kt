package com.squeeze.core.motion

import com.squeeze.core.model.Sex
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StageBodyTest {
    private fun man(kg: Double, fat: Double) = StageBody.of(Sex.MALE, kg, 178.0, fat)

    @Test
    fun theSameWeightIsBiggerWithLessFat() {
        assertEquals(30f, man(90.0, 30.0).fatPercent)
        assertTrue(man(90.0, 12.0).build > man(90.0, 30.0).build + 0.8f)
    }

    @Test
    fun losingFatAloneKeepsTheMuscle() {
        assertTrue(abs(man(85.0, 25.0).build - man(85.0 * 0.75 / 0.85, 15.0).build) < 0.02f)
    }

    @Test
    fun badNumbersGiveTheCoach() {
        assertEquals(StageBody.coach(Sex.FEMALE), StageBody.of(Sex.FEMALE, 0.0, 165.0, 25.0))
        assertTrue(man(200.0, 5.0).build <= 1.3f && man(35.0, 40.0).build >= -1f)
    }

    @Test
    fun thePackFindsThePictureForAPercent() {
        val pack = BodyPack(byteArrayOf(3, 10, 2, 0, 0, 0, 2, 0, 0, 0, 1, 0, 0, 0, 3) + ByteArray(6))
        assertTrue(pack.whole)
        assertEquals(listOf(0, 0, 1, 2, 2), listOf(5f, 10.9f, 12f, 13.1f, 40f).map(pack::nearest))
        assertEquals(17 to 1, pack.place(1))
        assertEquals(18 to 3, pack.place(2))
        assertEquals(0.5f, pack.along(12f))
        assertTrue(!BodyPack(byteArrayOf(2, 10, 2, 0, 0, 0, 2, 0, 0, 0, 1, 7)).whole)
    }
}
