package com.squeeze.core.scan

import com.squeeze.core.model.Circumferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShotAverageTest {

    @Test fun `one bad shot cannot move the waist`() {
        val merged = ShotAverage.median(
            listOf(
                Circumferences(waistCm = 76.0, neckCm = 33.0),
                Circumferences(waistCm = 88.0, neckCm = 33.4),
                Circumferences(waistCm = 77.0),
            ),
        )
        assertEquals(77.0, merged.waistCm!!, 1e-9)
        assertEquals(33.2, merged.neckCm!!, 1e-9)
        assertNull(merged.hipCm)
    }

    @Test fun `a single shot is returned as it is`() {
        val one = Circumferences(waistCm = 80.0, hipCm = 98.0)
        assertEquals(one, ShotAverage.median(listOf(one)))
    }
}
