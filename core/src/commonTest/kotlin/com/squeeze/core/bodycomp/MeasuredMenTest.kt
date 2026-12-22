package com.squeeze.core.bodycomp

import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The equations against real men weighed underwater: every eighth man of the 252 measured by
 * A. G. Fisher and published by K. W. Penrose et al. (1985), waist at the navel. The whole set
 * gave 5.0 points off for the full tape, 4.9 for waist and weight, 7.8 for waist and height
 * and 7.9 for BMI.
 */
class MeasuredMenTest {

    private class Man(val lab: Double, val age: Int, val height: Double, val weight: Double, val neck: Double, val waist: Double) {
        val profile = Profile(heightCm = height, birthYear = 1950, sex = Sex.MALE)
    }

    private val men = listOf(
        Man(12.3, 23, 172.1, 70.0, 36.2, 85.2), Man(4.1, 25, 188.0, 86.6, 38.1, 82.5), Man(29.0, 34, 180.3, 88.8, 38.9, 96.4),
        Man(14.0, 28, 172.1, 68.6, 34.5, 76.3), Man(11.8, 27, 181.0, 76.2, 38.1, 79.1), Man(34.5, 45, 174.6, 119.2, 43.2, 126.2),
        Man(4.0, 47, 169.5, 57.8, 34.0, 70.4), Man(28.0, 62, 176.5, 91.3, 40.5, 104.2), Man(30.0, 55, 171.4, 83.2, 40.9, 100.3),
        Man(13.5, 55, 162.6, 56.7, 33.2, 76.0), Man(26.8, 64, 170.8, 68.2, 38.1, 89.0), Man(14.1, 48, 185.4, 79.8, 36.7, 86.5),
        Man(11.3, 50, 168.9, 73.7, 38.7, 86.7), Man(18.0, 43, 174.0, 75.1, 31.1, 87.3), Man(21.3, 42, 178.4, 73.9, 35.3, 89.6),
        Man(25.3, 44, 181.6, 84.0, 39.5, 98.1), Man(14.9, 42, 177.2, 75.0, 38.3, 87.0), Man(29.4, 43, 188.0, 85.2, 37.7, 98.6),
        Man(14.2, 24, 179.7, 70.8, 35.7, 81.9), Man(16.5, 27, 170.8, 71.1, 37.9, 88.2), Man(14.6, 33, 185.4, 88.9, 38.5, 95.6),
        Man(16.5, 35, 176.5, 78.4, 37.6, 90.8), Man(22.5, 38, 175.9, 84.9, 38.0, 92.7), Man(20.4, 41, 182.9, 95.5, 38.5, 98.9),
        Man(25.5, 42, 173.4, 81.6, 38.5, 96.6), Man(6.0, 44, 188.0, 83.5, 37.9, 89.1), Man(27.2, 49, 189.2, 98.1, 40.2, 104.0),
        Man(15.0, 53, 175.9, 70.1, 37.6, 88.7), Man(25.2, 55, 188.6, 90.0, 38.3, 96.7), Man(18.6, 62, 171.4, 76.5, 38.3, 95.6),
        Man(32.6, 67, 184.8, 103.3, 41.3, 113.4), Man(31.9, 74, 177.8, 94.1, 40.8, 108.5),
    )

    private fun error(of: (Man) -> Double?): Double = sqrt(men.map { (assertNotNull(of(it)) - it.lab).let { e -> e * e } }.average())

    @Test
    fun aWaistAloneBeatsBmiAndWaistToHeight() {
        val waist = error { BodyFatCalculator.waistOnly(it.profile, it.waist, it.weight)?.percent }
        val bmi = error { BodyFatCalculator.deurenbergBmi(it.profile, it.weight, it.age)?.percent }
        val ratio = error { FemaleBodyFat.relativeFatMass(it.height, it.waist, Sex.MALE) }
        assertTrue(waist < 5.5, "waist $waist")
        assertTrue(waist < bmi - 1.5 && waist < ratio - 1.5, "waist $waist, bmi $bmi, ratio $ratio")
    }

    @Test
    fun theFullTapeIsWithinItsStatedErrorAndTheLabs() {
        val tape = error { BodyFatCalculator.navy(it.profile, Circumferences(neckCm = it.neck, waistCm = it.waist))?.percent }
        assertTrue(tape < 5.5, "tape $tape")
    }

    @Test
    fun aManNeedsAWeightAndAWomanDoesNot() {
        assertNull(BodyFatCalculator.waistOnly(men[0].profile, 85.0, null))
        assertNull(BodyFatCalculator.waistOnly(men[0].profile, null, 70.0))
        assertNotNull(BodyFatCalculator.waistOnly(Profile(165.0, 1990, Sex.FEMALE), 70.0, null))
    }
}
