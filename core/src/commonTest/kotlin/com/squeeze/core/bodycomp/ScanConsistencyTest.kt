package com.squeeze.core.bodycomp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ScanConsistencyTest {

    private val rep = 1.8

    @Test
    fun `a reading close to last week's fits`() {
        assertNull(ScanConsistency.check(100, 15.5, listOf(93L to 15.0), rep))
    }

    @Test
    fun `a jump of eight points in a week is flagged against the latest scan`() {
        val jump = assertNotNull(ScanConsistency.check(100, 23.0, listOf(80L to 14.0, 93L to 15.0), rep))
        assertEquals(15.0, jump.lastPercent, 1e-9)
        assertEquals(7L, jump.daysSince)
    }

    @Test
    fun `the same gap over three months is believable`() {
        // 2 x 1.41 x 1.8 = 5.1 points of noise, plus a point a week for 12.9 weeks.
        assertNull(ScanConsistency.check(190, 25.0, listOf(100L to 14.0), rep))
    }

    @Test
    fun `old scans, future rows and no history say nothing`() {
        assertNull(ScanConsistency.check(500, 30.0, listOf(100L to 10.0), rep))
        assertNull(ScanConsistency.check(100, 30.0, listOf(100L to 10.0, 120L to 10.0), rep))
        assertNull(ScanConsistency.check(100, 30.0, emptyList(), rep))
    }
}
