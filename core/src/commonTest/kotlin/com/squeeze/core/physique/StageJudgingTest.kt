package com.squeeze.core.physique

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StageJudgingTest {

    @Test fun `stage lean men score full conditioning`() {
        val c = StageJudging.card(listOf(0.8, 0.6), 6.0, female = false, pairs = emptyList(), posesHit = 10, posesTotal = 10)
        assertEquals(10.0, c.conditioning!!, 1e-9)
        assertEquals(7.0, c.muscularity!!, 1e-9)
        assertNull(c.symmetry)
        assertEquals(10.0, c.presentation, 1e-9)
        assertEquals(9.0, c.overall, 1e-9)
    }

    @Test fun `women are judged on their own conditioning scale`() {
        val c = StageJudging.card(emptyList(), 24.0, female = true, pairs = emptyList(), posesHit = 5, posesTotal = 10)
        assertEquals(5.0, c.conditioning!!, 1e-9)
        assertEquals(5.0, c.presentation, 1e-9)
    }

    @Test fun `a gap between sides costs symmetry`() {
        val c = StageJudging.card(emptyList(), null, female = false, pairs = listOf(0.70 to 0.60), posesHit = 0, posesTotal = 10)
        assertEquals(5.0, c.symmetry!!, 1e-9)
    }
}
