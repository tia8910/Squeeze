package com.squeeze.core.bodycomp

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Whether a new photo reading sits where the user's recent scans say it can.
 *
 * Body fat moves slowly. Even an aggressive cut takes off about a point a week, and two honest
 * readings of an unchanged body differ only by the method's repeatability. A new figure further
 * from the last scan than both of those allow together is far more likely to be the photograph
 * (other light, another spot, a different distance) than the body, so the result says so and
 * asks for a confirming photo instead of letting one odd frame bend the trend.
 *
 * The figure itself is never changed here. The trend already weighs each reading by its
 * repeatability; this only tells the user when one reading is worth checking.
 */
object ScanConsistency {

    /** Fastest believable change, in body-fat points per week, either way. */
    const val MAX_POINTS_PER_WEEK = 1.0

    /** Scans older than this say too little about today to judge against. */
    const val LOOKBACK_DAYS = 90L

    /** Two readings apart by more than this many of their combined errors disagree. */
    private const val SIGMA = 2.0

    /**
     * @param lastPercent the most recent earlier reading
     * @param daysSince days between it and today
     */
    data class Jump(val lastPercent: Double, val daysSince: Long)

    /**
     * @param previous earlier readings as epoch day to percent, in any order
     * @param repeatability the method's same-body scatter, in points
     * @return the earlier reading this one contradicts, or null when it fits
     */
    fun check(
        today: Long,
        percent: Double,
        previous: List<Pair<Long, Double>>,
        repeatability: Double,
    ): Jump? {
        val last = previous
            .filter { (day, value) -> day < today && today - day <= LOOKBACK_DAYS && value.isFinite() }
            .maxByOrNull { it.first }
            ?: return null
        val days = today - last.first
        val allowed = SIGMA * sqrt(2.0) * repeatability + MAX_POINTS_PER_WEEK * days / 7.0
        return if (abs(percent - last.second) > allowed) Jump(last.second, days) else null
    }
}
