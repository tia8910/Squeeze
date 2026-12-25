package com.squeeze.core.insights

import com.squeeze.core.brain.RoadUnit
import com.squeeze.core.brain.WhatIf
import com.squeeze.core.brain.WhatIfBase
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StrengthMapTest {
    private val monday = 20_444L

    private fun days(weeks: Int) = (weeks downTo 1).flatMap { w -> listOf(0, 2, 4).map { monday - 7L * w + it } }

    private fun lifts(weeks: Int, seed: Int, extra: (Long) -> Double = { 0.0 }): Map<String, List<Pair<Long, Double>>> {
        val r = Random(seed)
        return mapOf("Squat" to days(weeks).mapIndexed { i, d -> d to (80 + i * .3) * (1 + extra(d) + (r.nextDouble() - .5) * .03) })
    }

    private fun input(lifts: Map<String, List<Pair<Long, Double>>> = emptyMap(), trained: Set<Long> = lifts.values.flatten().map { it.first }.toSet()) =
        InsightInput(monday, trained, 3, emptyMap(), null, emptyList(), null, emptyList(), null, lifts)

    private fun InsightInput.cause(kind: CauseKind) = StrengthMap.causes(this).first { it.kind == kind }

    @Test
    fun `an empty log waits on every cause`() {
        val all = StrengthMap.causes(input())
        assertEquals(CauseKind.entries.toList(), all.map { it.kind })
        assertTrue(all.all { it.state == CauseState.WAITING && it.daysLeft == Analyst.DAYS })
        assertTrue(StrengthMap.ideas(input()).isNotEmpty())
        assertTrue(StrengthMap.thenNow(input()).isEmpty())
    }

    @Test
    fun `good nights show when they are real`() {
        val r = Random(4)
        val well = days(12).filter { r.nextBoolean() }.toSet()
        val nights = days(12).associateWith { if (it in well) Sleep.WELL else Sleep.NORMAL }
        val found = input(lifts(12, 3) { if (it in well) .035 else 0.0 }).copy(sleepByDay = nights).cause(CauseKind.SLEEP)
        assertEquals(CauseState.FOUND, found.state)
        assertTrue(found.lead in .02.. .05, "${found.lead}")
        assertEquals(CauseState.NO_DIFFERENCE, input(lifts(12, 3)).copy(sleepByDay = nights).cause(CauseKind.SLEEP).state)
        // The same nights told as short ones against usual ones.
        val short = nights.mapValues { if (it.value == Sleep.WELL) Sleep.NORMAL else Sleep.SHORT }
        assertEquals("Short nights cost you weight", input(lifts(12, 3) { if (it in well) .035 else 0.0 }).copy(sleepByDay = short).cause(CauseKind.SLEEP).title)
    }

    @Test
    fun `a cause says how many days it still needs`() {
        val ten = days(12).take(10).associateWith { if (it % 2 == 0L) Sleep.WELL else Sleep.NORMAL }
        assertEquals(4, input(lifts(12, 1)).copy(sleepByDay = ten).cause(CauseKind.SLEEP).daysLeft)
        val same = days(12).associateWith { Sleep.NORMAL }
        assertEquals(4, input(lifts(12, 1)).copy(sleepByDay = same).cause(CauseKind.SLEEP).daysLeft)
    }

    @Test
    fun `luck seldom draws a line on the map`() {
        val wrong = (1..60).sumOf { seed ->
            val r = Random(seed)
            input(lifts(12, seed)).copy(
                sleepByDay = days(12).associateWith { Sleep.entries[r.nextInt(3)] },
                waterByDay = days(12).associate { it - 1 to 1000 + r.nextInt(8) * 250 },
                flexDays = days(12).filter { r.nextInt(3) == 0 }.map { it - 1 }.toSet(),
            ).let { i -> StrengthMap.causes(i).count { it.state == CauseState.FOUND } }
        }
        assertTrue(wrong <= 24, "$wrong lines of 300 were luck")
    }

    @Test
    fun `two weeks give a verdict`() {
        val start = monday - 14
        val better = input(lifts(12, 2) { if (it >= start) .06 else 0.0 })
        val done = StrengthMap.trial(better, Trial(CauseKind.PROTEIN, start))
        assertEquals(Verdict.WORKED, done.verdict)
        assertEquals(14, done.days.size)
        assertEquals(6, done.sessions)
        val luck = (1..60).count { StrengthMap.trial(input(lifts(12, it)), Trial(CauseKind.REST, start)).verdict == Verdict.WORKED }
        assertTrue(luck <= 9, "$luck of 60")
        assertEquals(Verdict.TOO_FEW, StrengthMap.trial(input(), Trial(CauseKind.SLEEP, start)).verdict)
        val going = StrengthMap.trial(better.copy(sleepByDay = mapOf(monday - 1 to Sleep.WELL)), Trial(CauseKind.SLEEP, monday - 1))
        assertNull(going.verdict)
        assertEquals(1, going.day)
        assertEquals(listOf(true, false), going.days)
    }

    @Test
    fun `ideas come from the log`() {
        val flat = mapOf("Bench Press" to days(6).map { it to 100.0 })
        val stuck = StrengthMap.ideas(input(flat)).first()
        assertEquals("Leave 10 kg on the floor", stuck.title)
        // Fridays missed every week, Saturdays trained.
        val trained = days(8).map { if ((it - monday).mod(7L) == 4L) it + 1 else it }.toSet()
        val swap = assertNotNull(StrengthMap.ideas(input(trained = trained).copy(usualDays = setOf(0, 2, 4))).firstOrNull { it.key == "swap" })
        assertEquals("Move your Friday session to Saturday", swap.title)
        for (s in 1..5) StrengthMap.ideas(input(lifts(12, s))).let { all -> assertEquals(all.size, all.map { it.key }.toSet().size) }
    }

    @Test
    fun `you against you`() {
        val rows = StrengthMap.thenNow(input(lifts(16, 1)).copy(bodyFat = listOf(monday - 60 to 18.0, monday - 1 to 16.0), targetBodyFat = 14.0))
        assertEquals(listOf("Squat", "Sessions in four weeks", "Body fat"), rows.map { it.label })
        assertEquals(true, rows.first().better)
        assertEquals("18%", rows.last().then)
        assertEquals(true, rows.last().better)
    }

    @Test
    fun `a fuller week moves the day closer and an emptier one away`() {
        val base = WhatIfBase(RoadUnit.BODY_FAT, 1000, 18.0, 14.0, -.25, true, .57, 82.0 / 80.0, 350, mealKcal = 400)
        val same = assertNotNull(WhatIf.week(base, 0.0, 0.0).day)
        assertTrue(assertNotNull(WhatIf.week(base, 2.0, 1.0).day) < same)
        assertTrue(assertNotNull(WhatIf.week(base, -1.0, 0.0).day) > same)
        assertNull(WhatIf.week(base, -3.0, -5.0).day)
    }
}
