package com.squeeze.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class MeasurementInputTest {

    @Test
    fun aCommaIsADecimalPointAndNotDropped() {
        assertEquals("80.5", MeasurementInput.clean("80,5"))
        assertEquals(80.5, MeasurementInput.WEIGHT.valueOf("80,5"))
        assertEquals(80.5, MeasurementInput.WEIGHT.valueOf("٨٠٫٥"))
    }

    @Test
    fun onlyTheFirstPointCounts() {
        assertEquals("80.55", MeasurementInput.clean("80.5.5"))
    }

    @Test
    fun aHalfTypedNumberIsReadable() {
        assertEquals(80.0, MeasurementInput.WEIGHT.valueOf("80."))
    }

    @Test
    fun aDroppedPointIsRefusedWithTheBounds() {
        assertNull(MeasurementInput.WAIST.valueOf("850"))
        assertEquals("Enter 40 to 200 cm", MeasurementInput.WAIST.error("850"))
        assertNotNull(MeasurementInput.BODY_FAT.error("0"))
    }

    @Test
    fun blankIsNoError() {
        assertNull(MeasurementInput.HIP.error(""))
        assertNull(MeasurementInput.HIP.valueOf(""))
    }

    @Test
    fun storedFiguresShowWithoutRoundingAwayTheTenth() {
        assertEquals("12.5", MeasurementInput.show(12.5))
        assertEquals("12", MeasurementInput.show(12.0))
        assertEquals("175.5", MeasurementInput.show(175.5))
    }

    @Test
    fun aSwappedDigitIsAskedAboutAndNormalChangeIsNot() {
        assertEquals("Last time: 84 cm. Is this right?", MeasurementInput.WAIST.unlikeLast("48", 84.0, 7))
        assertNull(MeasurementInput.WAIST.unlikeLast("82.5", 84.0, 7))
        assertNull(MeasurementInput.WAIST.unlikeLast("72", 84.0, 180))
        assertNull(MeasurementInput.WAIST.unlikeLast("84", null, 0))
    }
}
