package com.squeeze.core.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProgressTest {

    private fun day(d: Long, vararg sets: Pair<Double, Int>) =
        sets.map { (kg, reps) -> DatedSet(d, "Bench", LoggedSet(kg, reps)) }

    @Test
    fun `adding reps at the same weight counts as progress`() {
        val log = day(1, 60.0 to 8, 60.0 to 8) + day(4, 60.0 to 10, 60.0 to 9)
        val p = ProgressAnalysis.progress(log).single()
        assertEquals(Trend.PROGRESSING, p.trend)
        assertTrue(p.changePercent!! > 0)
    }

    @Test
    fun `three sessions without a new best is a stall`() {
        val log = day(1, 70.0 to 8) + day(3, 67.5 to 8) + day(5, 67.5 to 8) + day(7, 67.5 to 9)
        assertEquals(Trend.STALLED, ProgressAnalysis.progress(log).single().trend)
    }

    @Test
    fun `today's summary compares with last time and flags a record`() {
        val log = day(1, 60.0 to 8, 60.0 to 8) + day(4, 62.5 to 8, 62.5 to 7)
        val summary = ProgressAnalysis.summary(log, 4)
        val bench = summary.exercises.single()
        assertEquals(2, summary.totalSets)
        assertEquals(62.5 * 15, summary.totalVolume, 1e-9)
        assertTrue(bench.personalRecord)
        assertTrue(bench.maxChangePercent!! > 0)
        assertEquals(listOf("Bench"), summary.records)
    }

    @Test
    fun `a first session is a start, not a record`() {
        val summary = ProgressAnalysis.summary(day(1, 50.0 to 10), 1)
        assertTrue(summary.records.isEmpty())
        assertEquals(Trend.NEW, ProgressAnalysis.progress(day(1, 50.0 to 10)).single().trend)
    }

    private val p = Prescription(3, 8..12, 2, 90)

    @Test
    fun `a set that was too easy moves the weight up now`() {
        val advice = Coaching.nextSet(listOf(LoggedSet(60.0, 13, 3)), p, compound = true, lowerBody = false)
        assertEquals(62.5, advice.weightKg)
        assertTrue("Too light" in advice.text)
    }

    @Test
    fun `a set below the range drops the weight`() {
        val advice = Coaching.nextSet(listOf(LoggedSet(80.0, 5, 0)), p, compound = true, lowerBody = false)
        assertTrue(advice.weightKg!! < 80.0)
        assertTrue("Too heavy" in advice.text)
    }

    @Test
    fun `a good set keeps the weight and asks for one more rep`() {
        val advice = Coaching.nextSet(listOf(LoggedSet(60.0, 9, 2)), p, compound = true, lowerBody = false)
        assertEquals(60.0, advice.weightKg)
        assertEquals(10, advice.reps)
    }

    @Test
    fun `after the planned sets it says done and sets next session`() {
        val advice = Coaching.nextSet(List(3) { LoggedSet(60.0, 12, 2) }, p, compound = true, lowerBody = false)
        assertTrue(advice.finished)
        assertTrue("62.5" in advice.text)
    }

    @Test
    fun `bodyweight moves progress by reps, never by a plate`() {
        val p = Prescription(4, 6..10, 2, 120)
        val mid = Coaching.next(listOf(LoggedSet(0.0, 7), LoggedSet(0.0, 7), LoggedSet(0.0, 6)), p, compound = true, lowerBody = false)
        assertEquals(null, mid.weightKg)
        assertEquals(8..10, mid.reps)
        val top = Coaching.next(List(4) { LoggedSet(0.0, 10) }, p, compound = true, lowerBody = false)
        assertEquals(null, top.weightKg)
        assertTrue("next step" in top.reason, top.reason)
    }

    @Test
    fun `bodyweight sets get no weight advice mid session`() {
        val p = Prescription(4, 6..10, 2, 120)
        val easy = Coaching.nextSet(listOf(LoggedSet(0.0, 20, 4)), p, compound = true, lowerBody = false)
        assertEquals(null, easy.weightKg)
        assertTrue("harder variation" in easy.text, easy.text)
        assertTrue("kg" !in easy.text, easy.text)
        val hard = Coaching.nextSet(listOf(LoggedSet(0.0, 3, 0)), p, compound = true, lowerBody = false)
        assertEquals(null, hard.weightKg)
        val good = Coaching.nextSet(listOf(LoggedSet(0.0, 8, 2)), p, compound = true, lowerBody = false)
        assertEquals(null, good.weightKg)
        assertEquals(9, good.reps)
    }

    @Test
    fun `a back-off is always a real drop on the exercise's own steps`() {
        // A curl at 10 kg on 1 kg steps, a squat at 20 kg on 5 kg steps, a bench at 60 kg on 2.5 kg.
        assertEquals(9.0, Coaching.backOff(10.0, 1.0))
        assertEquals(15.0, Coaching.backOff(20.0, 5.0))
        assertEquals(55.0, Coaching.backOff(60.0, 2.5))
        // Never to nothing: half the load when a step would empty the bar.
        assertEquals(1.0, Coaching.backOff(2.0, 5.0))
        val curl = Prescription(3, 10..15, 1, 75)
        val missed = Coaching.next(List(3) { LoggedSet(10.0, 8) }, curl, compound = false, lowerBody = false)
        assertEquals(9.0, missed.weightKg)
        val squat = Prescription(3, 6..10, 2, 120)
        val heavy = Coaching.nextSet(listOf(LoggedSet(20.0, 4, 0)), squat, compound = true, lowerBody = true)
        assertEquals(15.0, heavy.weightKg)
    }
}
