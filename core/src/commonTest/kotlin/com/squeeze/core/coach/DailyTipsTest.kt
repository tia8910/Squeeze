package com.squeeze.core.coach

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DailyTipsTest {

    @Test fun `every day has a tip, and the same day the same tip`() {
        assertEquals(DailyTips.forDay(20000), DailyTips.forDay(20000))
        assertEquals(DailyTips.forDay(0), DailyTips.forDay(DailyTips.all.size.toLong()))
        DailyTips.forDay(-3)
    }

    @Test fun `every tip has three points and a way to do it`() {
        DailyTips.all.forEach { assertTrue(it.points.size == 3 && it.how.isNotBlank(), it.title) }
    }
}
