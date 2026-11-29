package com.squeeze.core.scan

import com.squeeze.core.model.Goal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MuscleBalanceTest {

    @Test
    fun `a gap inside the read's noise is not named`() {
        assertNull(MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, 0.60, 0.70))
    }

    @Test
    fun `a clear gap names the weaker side and its points`() {
        val finding = assertNotNull(MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, 0.45, 0.70))
        assertEquals(BodySide.LEFT, finding.weaker)
        assertEquals(25, finding.points)
        assertTrue(finding.text.startsWith("Your left arm"))
    }

    @Test
    fun `a missing side gives no finding`() {
        assertNull(MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, null, 0.7))
        assertNull(MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, 0.3, Double.NaN))
    }

    @Test
    fun `symmetry for a hidden group is dropped from the report`() {
        val finding = assertNotNull(MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, 0.3, 0.7))
        val report = assertNotNull(
            PhysiqueAnalysis.report(
                mapOf(MuscleGroup.CHEST to 0.5, MuscleGroup.ARMS to 0.5),
                Goal.HYPERTROPHY,
                hidden = setOf(MuscleGroup.ARMS),
                symmetry = listOf(finding),
            ),
        )
        assertTrue(report.symmetry.isEmpty())
    }

    @Test
    fun `augmented crops keep the centre and stay inside the photo`() {
        val region = CropRegion(0.2, 0.3, 0.6, 0.7)
        val crops = PhysiqueRegions.augment(region)
        assertEquals(3, crops.size)
        assertEquals(region, crops.first())
        crops.forEach { c ->
            assertEquals(0.4, (c.left + c.right) / 2, 1e-9)
            assertEquals(0.5, (c.top + c.bottom) / 2, 1e-9)
            assertTrue(c.left >= 0.0 && c.right <= 1.0 && c.top >= 0.0 && c.bottom <= 1.0)
        }
        assertTrue(crops[1].right - crops[1].left < region.right - region.left)
        assertTrue(crops[2].right - crops[2].left > region.right - region.left)
    }
}
