package com.squeeze.core.timer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IntervalsTest {
    private val oneOne = IntervalPlan(60, 60)
    private val lead = INTERVAL_LEAD_IN_MS

    @Test
    fun starts_with_the_get_ready() {
        val p = oneOne.phaseAt(0)
        assertEquals(PhaseKind.READY, p.kind)
        assertEquals(1, p.round)
        assertEquals(lead, p.leftMs)
    }

    @Test
    fun work_then_break_then_work() {
        val w1 = oneOne.phaseAt(lead + 10_000)
        assertEquals(PhaseKind.WORK, w1.kind)
        assertEquals(1, w1.round)
        assertEquals(50_000, w1.leftMs)

        val b1 = oneOne.phaseAt(lead + 60_000)
        assertEquals(PhaseKind.BREAK, b1.kind)
        assertEquals(1, b1.round)
        assertEquals(60_000, b1.leftMs)

        val w2 = oneOne.phaseAt(lead + 120_000)
        assertEquals(PhaseKind.WORK, w2.kind)
        assertEquals(2, w2.round)
        assertTrue(w2.index > b1.index && b1.index > w1.index)
    }

    @Test
    fun unlimited_rounds_never_end() {
        assertNull(oneOne.totalMs)
        val far = oneOne.phaseAt(lead + 120_000L * 500 + 5_000)
        assertEquals(PhaseKind.WORK, far.kind)
        assertEquals(501, far.round)
    }

    @Test
    fun a_set_number_of_rounds_ends_after_the_last_work() {
        val plan = IntervalPlan(30, 30, 3)
        // No break after the last round.
        assertEquals(lead + 3 * 30_000L + 2 * 30_000L, plan.totalMs)
        assertEquals(PhaseKind.WORK, plan.phaseAt(plan.totalMs!! - 1).kind)
        assertEquals(PhaseKind.DONE, plan.phaseAt(plan.totalMs!!).kind)
    }

    @Test
    fun no_break_runs_rounds_back_to_back() {
        val plan = IntervalPlan(20, 0, 4)
        val p = plan.phaseAt(lead + 20_000)
        assertEquals(PhaseKind.WORK, p.kind)
        assertEquals(2, p.round)
        assertTrue(plan.cuesBetween(0, plan.totalMs!!).none { it.kind == CueKind.BREAK || it.kind == CueKind.CALL })
    }

    @Test
    fun break_cue_then_call_then_count_then_go() {
        val end1 = lead + 60_000
        val cues = oneOne.cuesBetween(end1 - 1, lead + 120_000)
        val kinds = cues.map { it.kind to it.count }
        assertEquals(
            listOf(
                CueKind.BREAK to 0,
                CueKind.CALL to 0,
                CueKind.COUNT to 3,
                CueKind.COUNT to 2,
                CueKind.COUNT to 1,
                CueKind.WORK to 0,
            ),
            kinds,
        )
        assertEquals(1, cues[0].round)
        assertEquals(2, cues[1].round)
        assertEquals(lead + 120_000 - CALL_AHEAD_MS, cues[1].atMs)
        assertEquals(lead + 117_000, cues[2].atMs)
        assertEquals(lead + 120_000, cues.last().atMs)
    }

    @Test
    fun the_lead_in_counts_three_two_one() {
        val cues = oneOne.cuesBetween(-1, lead)
        assertEquals(listOf(3, 2, 1), cues.filter { it.kind == CueKind.COUNT }.map { it.count })
        assertEquals(CueKind.WORK, cues.last().kind)
        assertTrue(cues.none { it.kind == CueKind.CALL })
    }

    @Test
    fun a_short_break_skips_the_call_but_keeps_the_count() {
        val plan = IntervalPlan(30, 5)
        val cues = plan.cuesBetween(lead + 30_000 - 1, lead + 35_000)
        assertTrue(cues.none { it.kind == CueKind.CALL })
        assertEquals(listOf(3, 2, 1), cues.filter { it.kind == CueKind.COUNT }.map { it.count })
    }

    @Test
    fun the_last_seconds_of_work_pip() {
        val cues = oneOne.cuesBetween(lead + 56_000, lead + 60_000)
        assertEquals(listOf(3, 2, 1), cues.filter { it.kind == CueKind.WARN }.map { it.count })
    }

    @Test
    fun done_comes_once_at_the_end() {
        val plan = IntervalPlan(30, 30, 2)
        val all = plan.cuesBetween(-1, plan.totalMs!! + 60_000)
        assertEquals(1, all.count { it.kind == CueKind.DONE })
        assertEquals(1, all.count { it.kind == CueKind.BREAK })
        assertEquals(2, all.count { it.kind == CueKind.WORK })
        assertEquals(plan.totalMs, all.last().atMs)
    }

    @Test
    fun uneven_checks_see_every_cue_exactly_once() {
        val plan = IntervalPlan(45, 15, 5)
        val whole = plan.cuesBetween(-1, plan.totalMs!!)
        val stepped = ArrayList<Cue>()
        var t = -1L
        var step = 1L
        while (t < plan.totalMs!!) {
            val next = (t + step).coerceAtMost(plan.totalMs!!)
            stepped += plan.cuesBetween(t, next)
            t = next
            step = (step * 7 + 13) % 2_300 + 1
        }
        assertEquals(whole, stepped)
    }

    @Test
    fun rounds_done_counts_finished_work() {
        assertEquals(0, oneOne.roundsDone(lead + 59_999))
        assertEquals(1, oneOne.roundsDone(lead + 60_000))
        assertEquals(1, oneOne.roundsDone(lead + 179_999))
        assertEquals(2, oneOne.roundsDone(lead + 180_000))
        assertEquals(3, IntervalPlan(10, 10, 3).roundsDone(10_000_000))
    }

    @Test
    fun steps_are_fine_then_wider() {
        assertEquals(35, IntervalPlan.stepUp(30))
        assertEquals(75, IntervalPlan.stepUp(60))
        assertEquals(55, IntervalPlan.stepDown(60))
        assertEquals(60, IntervalPlan.stepDown(75))
        assertEquals(330, IntervalPlan.stepUp(300))
        assertEquals(285, IntervalPlan.stepDown(300))
        assertEquals(0, IntervalPlan.stepDown(5))
    }

    @Test
    fun words_read_plainly() {
        assertEquals("Break. One minute.", IntervalWords.breakLine(60))
        assertEquals("Break. Thirty seconds.", IntervalWords.breakLine(30))
        assertEquals("Break. Forty five seconds.", IntervalWords.breakLine(45))
        assertEquals("Break. One minute thirty.", IntervalWords.breakLine(90))
        assertEquals("Break. Two minutes.", IntervalWords.breakLine(120))
        assertEquals("Get ready for round 3.", IntervalWords.callLine(3))
        assertTrue(IntervalWords.breakLine(45).none { it == '-' })
    }

    @Test
    fun clock_and_short_labels() {
        assertEquals("1:00", IntervalWords.clock(60_000))
        assertEquals("0:01", IntervalWords.clock(1))
        assertEquals("1:01:05", IntervalWords.clock(3_665_000))
        assertEquals("30s", IntervalWords.short(30))
        assertEquals("2m", IntervalWords.short(120))
        assertEquals("1:30", IntervalWords.short(90))
    }
}
