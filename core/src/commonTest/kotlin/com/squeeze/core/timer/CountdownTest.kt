package com.squeeze.core.timer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CountdownTest {
    private val five = CountdownPlan(300)

    @Test
    fun `the clock holds in the get ready then runs down`() {
        assertEquals(300_000L, five.leftMs(1_000))
        assertEquals(PhaseKind.READY, five.phaseAt(1_000).kind)
        assertEquals(299_000L, five.leftMs(five.leadInMs + 1_000))
        assertEquals(1_000L, five.workedMs(five.leadInMs + 1_000))
        assertEquals(PhaseKind.DONE, five.phaseAt(five.totalMs).kind)
        assertEquals(0L, five.leftMs(five.totalMs + 9_000))
    }

    @Test
    fun `every cue comes once however unevenly it is asked`() {
        val steps = listOf(0L, 900, 2_950, 4_000, 60_000, 154_001, 200_000, 244_500, 294_000, 303_999, 310_000)
        val heard = steps.zipWithNext().flatMap { (a, b) -> five.cuesBetween(a, b) }
        assertEquals(five.cuesBetween(-1, Long.MAX_VALUE), heard)
        val kinds = heard.map { it.kind }
        assertEquals(1, kinds.count { it == CountdownCueKind.HALF })
        assertEquals(1, kinds.count { it == CountdownCueKind.MINUTE })
        assertEquals(CountdownCueKind.DONE, kinds.last())
        // A ten second clock has no half, minute or ten second call.
        val short = CountdownPlan(10).cuesBetween(-1, Long.MAX_VALUE).map { it.kind }.toSet()
        assertEquals(setOf(CountdownCueKind.COUNT, CountdownCueKind.GO, CountdownCueKind.PIP, CountdownCueKind.DONE), short)
    }

    @Test
    fun `steps go up and back down the same way`() {
        for (s in listOf(10, 50, 60, 270, 300, 600)) assertEquals(s, CountdownPlan.stepDown(CountdownPlan.stepUp(s)))
        assertEquals(CountdownPlan.MAX_S, CountdownPlan.stepUp(CountdownPlan.MAX_S))
        assertTrue(TimerRecipe.ALL.all { it.plan.totalMs != null })
    }

    @Test
    fun `laps read for pace and fade`() {
        assertNull(LapStats.of(listOf(60_000, 61_000)))
        val even = assertNotNull(LapStats.of(listOf(60_000, 60_500, 59_800, 60_200)))
        assertTrue(even.steady >= 95)
        assertEquals(2, even.best)
        assertTrue("even" in even.line!!)
        assertTrue("slowed" in LapStats.of(listOf(60_000, 62_000, 70_000, 75_000))!!.line!!)
        assertTrue("faster" in LapStats.of(listOf(70_000, 68_000, 62_000, 60_000))!!.line!!)
    }
}
