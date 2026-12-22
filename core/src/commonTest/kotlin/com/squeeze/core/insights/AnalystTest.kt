package com.squeeze.core.insights

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnalystTest {
    private val monday = 20_444L

    private fun input(
        lifts: Map<String, List<Pair<Long, Double>>> = emptyMap(),
        trained: Set<Long> = lifts.values.flatten().map { it.first }.toSet(),
        protein: Map<Long, Int> = emptyMap(),
        today: Long = monday,
        sets: Map<Long, Int> = emptyMap(),
        planned: Int = 3,
    ) = InsightInput(today, trained, planned, protein, if (protein.isEmpty()) null else 150, emptyList(), null, emptyList(), null, lifts, setsByDay = sets)

    /** Three days a week for [weeks], rising steadily with noise, plus [extra] by day. */
    private fun bench(weeks: Int, seed: Int, extra: (Long) -> Double = { 0.0 }): Map<String, List<Pair<Long, Double>>> {
        val r = Random(seed)
        val days = (weeks downTo 1).flatMap { w -> listOf(0, 2, 4).map { monday - 7L * w + it } }
        return mapOf("Bench Press" to days.mapIndexed { i, d -> d to (80 + i * 0.3) * (1 + extra(d) + (r.nextDouble() - 0.5) * 0.03) })
    }

    @Test
    fun `finds a day that really is stronger`() {
        val found = Analyst.discoveries(input(bench(12, 1) { if ((it - monday).mod(7L) == 4L) 0.03 else 0.0 }))
        val best = assertNotNull(found.firstOrNull { it.kind == DiscoveryKind.BEST_DAY })
        assertTrue(best.title.startsWith("Fridays"), best.title)
        assertEquals(Sure.STRONG, best.sure)
    }

    @Test
    fun `noise is seldom taken for a pattern`() {
        val wrong = (1..60).count { seed ->
            Analyst.discoveries(input(bench(12, seed))).any { it.sure != null }
        }
        // Two tests at five percent each; a minimum size on top keeps it well under that.
        assertTrue(wrong <= 7, "$wrong of 60 random logs gave a pattern")
    }

    @Test
    fun `protein before a session is linked only when it helps`() {
        val r = Random(5)
        val lifts0 = bench(12, 3)
        val days = lifts0.values.first().map { it.first }
        val good = days.filter { r.nextBoolean() }.toSet()
        val protein = days.flatMap { d -> listOf(d - 1 to if (d in good) 160 else 90, d - 2 to if (d in good) 160 else 90) }.toMap()
        val helped = bench(12, 3) { if (it in good) 0.03 else 0.0 }
        assertTrue(Analyst.discoveries(input(helped, protein = protein)).any { it.kind == DiscoveryKind.PROTEIN_LIFTS })
        val hurt = bench(12, 3) { if (it in good) -0.03 else 0.0 }
        assertTrue(Analyst.discoveries(input(hurt, protein = protein)).none { it.kind == DiscoveryKind.PROTEIN_LIFTS })
    }

    @Test
    fun `the next round number and a flat lift`() {
        val rising = mapOf("Back Squat" to (0 until 8).map { monday - 28 + it * 4L to 92.0 + it })
        val m = assertNotNull(Analyst.discoveries(input(rising)).firstOrNull { it.kind == DiscoveryKind.MILESTONE })
        assertTrue("100 kg" in m.title, m.title)
        val flat = mapOf("Back Squat" to (0 until 8).map { monday - 28 + it * 4L to 92.0 })
        assertTrue(Analyst.discoveries(input(flat)).none { it.kind == DiscoveryKind.MILESTONE })
    }

    @Test
    fun `a jump in work is named, a steady week is not`() {
        val steady = (0L..34L).filter { it % 7 in 0..2 }.associate { monday - it to 10 }
        assertTrue(Analyst.discoveries(input(sets = steady)).none { it.kind == DiscoveryKind.LOAD_JUMP })
        val jump = steady + mapOf(monday - 1 to 25, monday - 2 to 25)
        assertTrue(Analyst.discoveries(input(sets = jump)).any { it.kind == DiscoveryKind.LOAD_JUMP })
    }

    @Test
    fun `odds follow the habit and rise when today is trained`() {
        val three = (1..10).flatMap { w -> listOf(0, 2, 4).map { monday - 7L * w + it } }.toSet()
        val start = assertNotNull(Analyst.weekOdds(input(trained = three)))
        assertTrue(start.percent > 75, "$start")
        // Friday with nothing done: three sessions no longer fit the habit.
        val late = assertNotNull(Analyst.weekOdds(input(trained = three, today = monday + 4)))
        assertTrue(late.percent < 10 && late.ifToday!! >= late.percent, "$late")
        val last = assertNotNull(Analyst.weekOdds(input(trained = three + setOf(monday, monday + 2), today = monday + 4)))
        assertEquals(100, last.ifToday)
        assertEquals(100, Analyst.weekOdds(input(trained = three + setOf(monday, monday + 1, monday + 2), today = monday + 2))?.percent)
        assertNull(Analyst.weekOdds(input(trained = setOf(monday - 3))))
    }

    @Test
    fun `the binomial by hand`() {
        assertEquals(0.75, Analyst.atLeast(listOf(0.5, 0.5), 1), 1e-9)
        assertEquals(0.25, Analyst.atLeast(listOf(0.5, 0.5), 2), 1e-9)
        assertEquals(0.0, Analyst.atLeast(listOf(0.5), 2))
        assertEquals(1.0, Analyst.atLeast(emptyList(), 0))
    }

    @Test
    fun `four weeks against four`() {
        val lifts = bench(9, 2)
        val c = Analyst.changes(input(lifts))
        assertEquals("Sessions", c.first().label)
        assertEquals(true, c.first { it.label == "Best lifts" }.better)
        assertTrue(Analyst.changes(input(bench(3, 2))).isEmpty())
    }
}
