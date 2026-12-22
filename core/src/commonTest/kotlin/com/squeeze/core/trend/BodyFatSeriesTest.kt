package com.squeeze.core.trend

import com.squeeze.core.bodycomp.PersonalCalibration
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.EstimationMethod
import com.squeeze.core.model.EstimationMethod.DEURENBERG_BMI
import com.squeeze.core.model.EstimationMethod.NAVY_CIRCUMFERENCE
import com.squeeze.core.model.EstimationMethod.REFERENCE_SCAN
import com.squeeze.core.model.EstimationMethod.VISUAL_ASSESSMENT
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BodyFatSeriesTest {

    private fun at(day: Long, percent: Double, method: EstimationMethod, calibrated: Boolean = false) =
        DatedEstimate(day, BodyFatEstimate(percent, method, method.standardErrorPercent, calibrated))

    private fun trend(readings: List<DatedEstimate>) = TrendEngine().filter(
        readings.map { Observation(it.epochDay, it.estimate.percent, it.estimate.method.repeatabilityPercent) },
    )

    private val scans = (0..7).map { at(it * 7L, 14.0 + if (it % 2 == 0) 0.4 else -0.4, VISUAL_ASSESSMENT) }

    @Test
    fun aWeighInDoesNotMoveTheBodyFatTrend() {
        val withWeighIn = scans + at(52, 24.0, DEURENBERG_BMI)
        // Before: the BMI figure alone dragged the line most of the way to 24.
        assertTrue(trend(withWeighIn).last().level > 18.0)
        assertEquals(14.0, trend(BodyFatSeries.aligned(withWeighIn)).last().level, 0.5)
    }

    @Test
    fun bmiStandsWhileThereIsNothingElse() {
        val only = listOf(at(0, 22.0, DEURENBERG_BMI))
        assertEquals(only, BodyFatSeries.aligned(only))
    }

    @Test
    fun switchingToATapeIsNotReadAsLosingFat() {
        val mixed = scans + (0..2).map { at(50L + it * 2, 10.5, NAVY_CIRCUMFERENCE) }
        val naive = trend(mixed).last()
        assertTrue(naive.isChangeSignificant && naive.weeklyChange < 0)
        val lined = trend(BodyFatSeries.aligned(mixed)).last()
        assertEquals(14.0, lined.level, 0.6)
        assertTrue(abs(lined.weeklyChange) < 0.1)
    }

    @Test
    fun aRealLossStillShowsAcrossAMethodChange() {
        val scan = (0..7).map { at(it * 7L, 20.0 - it * 0.5, VISUAL_ASSESSMENT) }
        val tape = (5..12).map { at(it * 7L + 1, 17.0 - it * 0.5, NAVY_CIRCUMFERENCE) }
        val last = trend(BodyFatSeries.aligned(scan + tape)).last()
        assertTrue(last.isChangeSignificant)
        assertEquals(-0.5, last.weeklyChange, 0.12)
    }

    @Test
    fun aLabResultIsNotMovedAndATunedMethodLeads() {
        val r = BodyFatSeries.aligned(scans + at(50, 11.0, REFERENCE_SCAN))
        assertEquals(11.0, r.first { it.estimate.method == REFERENCE_SCAN }.estimate.percent)
        assertEquals(NAVY_CIRCUMFERENCE, BodyFatSeries.mainMethod(scans + at(50, 11.0, NAVY_CIRCUMFERENCE, calibrated = true)))
    }

    @Test
    fun aMethodUsedMonthsApartHasNothingToLineUpBy() {
        val r = BodyFatSeries.aligned(scans + at(400, 10.0, NAVY_CIRCUMFERENCE))
        assertEquals(10.0, r.last().estimate.percent)
    }

    @Test
    fun aLabResultTunesTheScansNearItAndNotOnlyItsOwnRow() {
        // The lab row carries a weight, so its own equation is BMI; the scan was four days before.
        val points = BodyFatSeries.calibrationPoints(
            references = listOf(60L to 11.0),
            readings = scans + at(56, 14.0, VISUAL_ASSESSMENT) + at(60, 24.0, DEURENBERG_BMI),
        )
        assertEquals(14.0, points.getValue(VISUAL_ASSESSMENT).single().estimatedPercent)
        val tuned = PersonalCalibration.fit(points.getValue(VISUAL_ASSESSMENT)).apply(at(70, 13.5, VISUAL_ASSESSMENT).estimate)
        assertEquals(10.5, tuned.percent, 1e-9)
        assertTrue(tuned.calibrated)
    }

    @Test
    fun aLabResultFarFromAnyScanTunesNothing() =
        assertNull(BodyFatSeries.calibrationPoints(listOf(200L to 11.0), scans)[VISUAL_ASSESSMENT])

    @Test
    fun oneOddReadingBarelyMovesTheLineButARealShiftIsFollowed() {
        val steady = (0..9).map { at(it * 7L, 15.0, NAVY_CIRCUMFERENCE) }
        val odd = trend(steady + at(70, 22.0, NAVY_CIRCUMFERENCE)).last()
        assertTrue(odd.level < 16.0, "was ${odd.level}")
        val shifted = trend(steady + (10..17).map { at(it * 7L, 18.0, NAVY_CIRCUMFERENCE) }).last()
        assertTrue(shifted.level > 17.0, "was ${shifted.level}")
    }
}
