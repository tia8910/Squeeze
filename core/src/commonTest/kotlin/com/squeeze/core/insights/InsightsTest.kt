package com.squeeze.core.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InsightsTest {

    // Epoch day 19 996 is a Monday (30 September 2024).
    private val today = 19_996L + 7 * 12 - 1

    private fun input(
        trained: Set<Long> = emptySet(),
        protein: Map<Long, Int> = emptyMap(),
        bodyFat: List<Pair<Long, Double>> = emptyList(),
        perWeek: Double? = null,
        lean: List<Pair<Long, Double>> = emptyList(),
        target: Double? = null,
        lifts: Map<String, List<Pair<Long, Double>>> = emptyMap(),
    ) = InsightInput(today, trained, 4, protein, 140, bodyFat, perWeek, lean, target, lifts)

    @Test
    fun `a goal with no pace yet gets a forecast without a date`() {
        // The pace is passed only once the trend can tell it from noise. Before that the goal
        // is still set: the card must not ask for a goal, it has no date to give yet.
        val f = Insights.forecast(input(bodyFat = listOf(today - 7 to 20.0, today to 19.9), perWeek = null, target = 15.0))
        assertNotNull(f)
        assertNull(f.reachDay)
        assertEquals(15.0, f.target)
    }

    @Test
    fun `a full week scores high and says so`() {
        val week = (today - 6..today).toList()
        val r = Insights.report(
            input(trained = week.take(4).toSet(), protein = week.associateWith { 150 }),
            Span.WEEK,
        )
        assertEquals(4, r.sessions)
        assertEquals(7, r.proteinDays)
        assertEquals(100, r.score)
        assertTrue(r.headline.startsWith("Every session done"))
    }

    @Test
    fun `an empty week is a fresh start, not a failure`() {
        val r = Insights.report(input(), Span.WEEK)
        assertEquals(0, r.score)
        assertTrue(r.headline.startsWith("A fresh start"))
    }

    @Test
    fun `the forecast reaches the target at the current rate`() {
        val f = Insights.forecast(input(bodyFat = listOf(today to 18.0), perWeek = -0.5, target = 14.0))
        assertNotNull(f)
        assertEquals(today + 56, f.reachDay)
        assertNull(Insights.forecast(input(bodyFat = listOf(today to 18.0), perWeek = 0.1, target = 14.0))!!.reachDay)
    }

    @Test
    fun `the most missed weekday is found`() {
        // Trains Monday and Thursday, but skipped four of the last six Mondays.
        val trained = (0 until 12).flatMap { w ->
            val monday = 19_996L + w * 7
            listOfNotNull(monday.takeIf { w < 8 }, monday + 3)
        }.toSet()
        val f = Insights.findings(input(trained = trained), usualDays = setOf(0, 3))
        val missed = f.first { it.kind == FindingKind.MISSED_DAY }
        assertTrue(missed.title.startsWith("Monday"), missed.title)
    }

    @Test
    fun `days before there was a plan are not missed`() {
        fun missed(since: Long?) = Insights.findings(input(), usualDays = setOf(0, 2, 4), planSince = since).firstOrNull { it.kind == FindingKind.MISSED_DAY }
        assertEquals(null, missed(today), "joined today")
        assertEquals(null, missed(today - 13), "two weeks are too few to say")
        assertEquals(null, missed(null))
        assertTrue(missed(today - 28)!!.detail.contains("of the last 4"), missed(today - 28)!!.detail)
        assertTrue(missed(today - 200)!!.detail.contains("Missed 6 of the last 6"))
    }

    @Test
    fun `a rising lift and a streak are noticed`() {
        val trained = (today - 7 * 5 + 1..today).filter { (it - 19_996L) % 7 < 4 }.toSet()
        val f = Insights.findings(
            input(trained = trained, lifts = mapOf("Squat" to listOf(today - 30 to 100.0, today - 20 to 105.0, today - 10 to 110.0))),
        )
        assertTrue(f.any { it.kind == FindingKind.STRENGTH && it.title.startsWith("Squat") })
        assertTrue(f.any { it.kind == FindingKind.STREAK })
        assertEquals(12, Insights.consistency(input(trained = trained)).size)
    }

    @Test
    fun `the week is Monday to today against the whole week's plan`() {
        // A Wednesday: last Sunday's session belongs to last week.
        val wednesday = today + 3
        val r = Insights.report(
            InsightInput(wednesday, setOf(today, wednesday - 1), 4, emptyMap(), 140, emptyList(), null, emptyList(), null, emptyMap()),
            Span.WEEK,
        )
        assertEquals(1, r.sessions)
        assertEquals(4, r.sessionsPlanned)
        assertEquals(3, r.days)
    }

    @Test
    fun `the consistency grid runs Monday to Sunday`() {
        val wednesday = today + 3
        val monday = today + 1
        val grid = Insights.consistency(
            InsightInput(wednesday, setOf(monday, today), 4, emptyMap(), 140, emptyList(), null, emptyList(), null, emptyMap()),
        )
        assertEquals(12, grid.size)
        // This week: Monday trained, the days still to come are not.
        assertEquals(listOf(true, false, false, false, false, false, false), grid.last())
        // Last week: its Sunday.
        assertTrue(grid[10][6])
    }

    @Test
    fun `a protein day shared by two readings counts once`() {
        // Readings a week apart; the boundary day is the first day of the second stretch only.
        val d0 = today - 21
        val lean = listOf(d0 to 60.0, d0 + 7 to 60.3, d0 + 14 to 60.2)
        // Four good days inside the first stretch plus its end day: four, not five.
        val protein = ((d0 + 3)..(d0 + 7)).associateWith { 150 }
        val f = Insights.findings(input(protein = protein, lean = lean))
        assertTrue(f.none { it.kind == FindingKind.PROTEIN })
    }
}
