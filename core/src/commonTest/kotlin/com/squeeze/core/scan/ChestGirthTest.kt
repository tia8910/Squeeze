package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChestGirthTest {

    @Test
    fun aLeanManOf75KgReadsAChestHisSizeAllows() {
        // Seen from the front only: 32 cm wide, depth assumed at 0.70 of it.
        val ellipse = CircumferenceEstimator.circumference(32.0, 32.0 * 0.70)
        val chest = assertNotNull(ChestGirth.fromPhoto(ellipse, 175.0, 75.0, female = false))
        assertTrue(chest in 94.0..104.0, "chest $chest")
    }

    @Test
    fun shouldersReadAsAChestAreLeftOut() {
        assertNull(ChestGirth.fromPhoto(124.0, 175.0, 75.0, female = false))
    }

    @Test
    fun aBroaderPhotoStillReadsABiggerChest() {
        val a = assertNotNull(ChestGirth.fromPhoto(84.0, 175.0, 75.0, female = false))
        val b = assertNotNull(ChestGirth.fromPhoto(92.0, 175.0, 75.0, female = false))
        assertTrue(b - a > 3.0)
    }

    @Test
    fun withoutAWeightThePhotoStandsAlone() {
        assertTrue(abs(assertNotNull(ChestGirth.fromPhoto(88.0, 175.0, null, female = false)) - 101.2) < 0.1)
    }
}
