package com.squeeze.core.link

import com.squeeze.core.timer.IntervalPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppLinksTest {
    @Test
    fun `a timer survives the trip through a link`() {
        val plan = IntervalPlan(20, 10, 8)
        val url = AppLinks.timer(plan)
        assertEquals("https://squeeze.fit/open/stopwatch?work=20&rest=10&rounds=8", url)
        assertEquals(plan, AppLinks.parse(url.removePrefix(AppLinks.BASE))?.intervals())
        assertEquals(600, AppLinks.parse("countdown?count=600")?.countdown())
    }

    @Test
    fun `words come through whatever they hold`() {
        val text = "2 eggs & foul + عيش 100%"
        assertEquals(text, AppLinks.parse(AppLink("fuel", params = mapOf("eat" to text)).text())?.food())
        assertEquals("2 eggs and foul", AppLinks.parse("food?eat=2+eggs%20and+foul")?.food())
        assertEquals("50% off", AppLinks.parse("ask?q=50% off")?.question())
        assertEquals("a%", AppLinks.parse("ask?q=a%")?.question())
    }

    @Test
    fun `unknown places and wild numbers are refused or tamed`() {
        for (bad in listOf(null, "", "delete", "../etc", "javascript:alert(1)", "x".repeat(900))) assertNull(AppLinks.parse(bad), "$bad")
        val p = AppLinks.parse("timer?work=999999&rest=-4&rounds=5000&evil=1")!!
        assertEquals(IntervalPlan(IntervalPlan.MAX_WORK_S, 0, IntervalPlan.MAX_ROUNDS), p.intervals())
        assertEquals(setOf("work", "rest", "rounds"), p.params.keys)
        assertNull(AppLinks.parse("stopwatch?work=abc")?.intervals())
        assertEquals(160, AppLinks.parse("fuel?eat=" + "a".repeat(400))?.food()?.length)
    }

    @Test
    fun `plain targets and exercises`() {
        assertEquals("train", AppLinks.parse("Workout")?.screen)
        assertEquals("Back Squat", AppLinks.parse("guide/back-squat")?.exercise())
        assertNull(AppLinks.parse("guide/moonwalk")?.exercise())
        for (s in AppLinks.SCREENS) assertEquals(s, AppLinks.parse(s)?.screen)
    }
}
