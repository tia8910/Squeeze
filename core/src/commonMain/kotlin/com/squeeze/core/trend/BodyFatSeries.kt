package com.squeeze.core.trend

import com.squeeze.core.bodycomp.CalibrationPoint
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.EstimationMethod
import kotlin.math.abs

/** One reading and the day it was taken. */
data class DatedEstimate(val epochDay: Long, val estimate: BodyFatEstimate)

/**
 * Turns every body fat reading into one series that can be compared with itself.
 *
 * Two things made the trend move when the body had not:
 *
 *  - **A weigh-in counted as a body fat reading.** A row with nothing but a weight falls back to
 *    the BMI equation, which is very repeatable and blind to muscle. The trend weighs a reading
 *    by its repeatability, so one weigh-in outvoted every scan before it.
 *  - **Each method has its own offset.** A scan at 18% and a tape at 15% on the same day are the
 *    same body. Joined in one line they read as three points lost.
 *
 * So BMI is left out once anything has been measured, and each method is lined up with the one
 * the user relies on, by how far the two differ when taken close together.
 */
object BodyFatSeries {

    /** Two methods this close in time are read as the same body. */
    const val OVERLAP_DAYS = 21L

    /** A lab result tunes the readings taken within this many days of it. */
    const val PAIRING_DAYS = 7L

    /** The readings worth a place in the trend: BMI only while there is nothing better. */
    fun measured(readings: List<DatedEstimate>): List<DatedEstimate> =
        readings.filter { it.estimate.method != EstimationMethod.DEURENBERG_BMI }.ifEmpty { readings }

    /**
     * The method the series is told in: one tuned by a lab result when there is one, then the
     * one used most, then the more accurate.
     */
    fun mainMethod(readings: List<DatedEstimate>): EstimationMethod? {
        val groups = measured(readings).groupBy { it.estimate.method }
        val usable = groups.filterKeys { it != EstimationMethod.REFERENCE_SCAN }.ifEmpty { groups }
        return usable.entries.sortedWith(
            compareByDescending<Map.Entry<EstimationMethod, List<DatedEstimate>>> { e -> e.value.any { it.estimate.calibrated } }
                .thenByDescending { it.value.size }
                .thenBy { it.key.standardErrorPercent },
        ).firstOrNull()?.key
    }

    /**
     * Every measured reading, each method moved onto [mainMethod]'s level. A lab result is the
     * truth and is not moved, and neither is a method a lab result already tuned. One that was
     * not used near the main method has nothing to line up by and stays as it is.
     */
    fun aligned(readings: List<DatedEstimate>): List<DatedEstimate> {
        val kept = measured(readings).sortedBy { it.epochDay }
        val main = mainMethod(kept) ?: return kept
        val spine = kept.filter { it.estimate.method == main }
        val offsets = kept.groupBy { it.estimate.method }
            .filterKeys { it != main && it != EstimationMethod.REFERENCE_SCAN }
            .filterValues { group -> group.none { it.estimate.calibrated } }
            .mapValues { (_, group) ->
                median(group.mapNotNull { r -> levelAt(spine, r.epochDay)?.let { r.estimate.percent - it } }) ?: 0.0
            }
        return kept.map { r ->
            val offset = offsets[r.estimate.method] ?: 0.0
            if (offset == 0.0) r else r.copy(estimate = r.estimate.copy(percent = (r.estimate.percent - offset).coerceIn(2.0, 70.0)))
        }
    }

    /** The main method's level on [day]: between its readings either side, or the nearest one. */
    private fun levelAt(spine: List<DatedEstimate>, day: Long): Double? {
        val before = spine.lastOrNull { it.epochDay <= day && day - it.epochDay <= OVERLAP_DAYS }
        val after = spine.firstOrNull { it.epochDay >= day && it.epochDay - day <= OVERLAP_DAYS }
        return when {
            before != null && after != null && after.epochDay > before.epochDay -> {
                val share = (day - before.epochDay).toDouble() / (after.epochDay - before.epochDay)
                before.estimate.percent + (after.estimate.percent - before.estimate.percent) * share
            }
            else -> (before ?: after)?.estimate?.percent
        }
    }

    /**
     * Lab results paired with what each method said nearest to them, for the personal
     * calibration. Every method used near the lab visit gets its own pair: pairing a result only
     * with its own row tied it to the weight typed beside it, and the scans were left untuned.
     *
     * @param references lab results as (day, percent)
     * @param readings what the equations said, with no lab result mixed in
     */
    fun calibrationPoints(
        references: List<Pair<Long, Double>>,
        readings: List<DatedEstimate>,
    ): Map<EstimationMethod, List<CalibrationPoint>> {
        val byMethod = readings.filter { it.estimate.method != EstimationMethod.REFERENCE_SCAN }.groupBy { it.estimate.method }
        return byMethod.mapValues { (_, group) ->
            references.mapNotNull { (day, truth) ->
                group.filter { abs(it.epochDay - day) <= PAIRING_DAYS }
                    .minByOrNull { abs(it.epochDay - day) }
                    ?.let { CalibrationPoint(it.estimate.percent, truth) }
            }
        }.filterValues { it.isNotEmpty() }
    }

    private fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val s = values.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
    }
}
