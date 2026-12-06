package com.squeeze.core.bodycomp

import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.EstimationMethod
import com.squeeze.core.model.Sex
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FemaleBodyFatTest {

    @Test fun `relative fat mass follows Woolcott for women`() {
        assertEquals(32.0, FemaleBodyFat.relativeFatMass(165.0, 75.0)!!, 0.01)
        assertEquals(26.0, FemaleBodyFat.relativeFatMass(165.0, 66.0)!!, 0.01)
    }

    @Test fun `relative fat mass refuses a waist that is not a body`() {
        assertNull(FemaleBodyFat.relativeFatMass(165.0, 30.0))
        assertNull(FemaleBodyFat.relativeFatMass(165.0, 0.0))
    }

    @Test fun `a side photo makes relative fat mass tighter`() {
        val c = Circumferences(waistCm = 72.0)
        val side = FemaleBodyFat.rfm(168.0, c, measuredDepth = true)!!
        val front = FemaleBodyFat.rfm(168.0, c, measuredDepth = false)!!
        assertTrue(side.standardErrorPercent < front.standardErrorPercent)
        assertEquals(side.percent, front.percent, 0.001)
    }

    @Test fun `waist to hip cannot drag a woman far from her measurements`() {
        // The outline says 16, the waist and the tape say about 29: the answer stays near
        // the measurements because the outline's anchors are weakest for women.
        val read = FemaleBodyFat.fromScan(
            heightCm = 165.0,
            circumferences = Circumferences(waistCm = 76.5, hipCm = 100.0, neckCm = 32.0),
            measuredDepth = true,
            tape = BodyFatEstimate(29.0, EstimationMethod.PHOTO_SILHOUETTE, 4.0),
            abdominalPercent = null,
            shape = BodyFatEstimate(16.0, EstimationMethod.PHOTO_SHAPE, 6.0),
        )
        assertNotNull(read)
        assertTrue(read.percent in 26.0..31.0, "${read.percent}")
    }

    @Test fun `with only a waist the answer is relative fat mass`() {
        val read = FemaleBodyFat.fromScan(165.0, Circumferences(waistCm = 70.0), false, null, null, null)!!
        assertTrue(abs(read.percent - (76.0 - 20.0 * 165.0 / 70.0)) < 0.01)
    }

    @Test fun `nothing measured gives nothing`() {
        assertNull(FemaleBodyFat.fromScan(165.0, Circumferences(), false, null, null, null))
    }

    @Test fun `the men's form answers a 360 scan without a neck`() {
        assertEquals(64.0 - 20.0 * 180.0 / 85.0, FemaleBodyFat.relativeFatMass(180.0, 85.0, Sex.MALE)!!, 0.01)
        val read = FemaleBodyFat.rfm(180.0, Circumferences(waistCm = 85.0), measuredDepth = true, sex = Sex.MALE)!!
        assertTrue(read.percent in 20.0..23.0, "${read.percent}")
    }
}
