package com.squeeze.core.scan

import com.squeeze.core.model.Sex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SexCheckTest {

    private fun body(shoulders: Double, hips: Double) = FrontPoseGeometry(
        shoulderLeft = PosePoint(0.5 + shoulders / 2, 0.3),
        shoulderRight = PosePoint(0.5 - shoulders / 2, 0.3),
        hipLeft = PosePoint(0.5 + hips / 2, 0.55),
        hipRight = PosePoint(0.5 - hips / 2, 0.55),
    )

    @Test fun `broad shoulders on a woman's profile read as a man`() {
        assertEquals(Sex.MALE, SexCheck.mismatch(Sex.FEMALE, body(0.34, 0.19)))
    }

    @Test fun `narrow shoulders on a man's profile read as a woman`() {
        assertEquals(Sex.FEMALE, SexCheck.mismatch(Sex.MALE, body(0.22, 0.20)))
    }

    @Test fun `anything in between says nothing`() {
        assertNull(SexCheck.mismatch(Sex.FEMALE, body(0.27, 0.20)))
        assertNull(SexCheck.mismatch(Sex.MALE, body(0.29, 0.20)))
    }

    @Test fun `a matching profile says nothing`() {
        assertNull(SexCheck.mismatch(Sex.MALE, body(0.34, 0.19)))
    }
}
