package com.squeeze.core.brain

import kotlin.math.abs
import kotlin.math.ceil

/**
 * What the arrival date rests on now, for trying a change before making it.
 *
 * @param perWeek the pace now, signed: from the trend, or the meal plan's until the trend shows one
 * @param fromTrend true when [perWeek] was measured rather than planned
 * @param unitsPerKg how far a kilogram moves the figure: 1 for weight, less than 2 points for body fat
 * @param kcalPerSession what one of this user's sessions burns above rest
 * @param mealKcal what a day on the meal plan is worth, in calories under or over; 0 when unknown
 */
data class WhatIfBase(
    val unit: RoadUnit,
    val today: Long,
    val current: Double,
    val target: Double,
    val perWeek: Double,
    val fromTrend: Boolean,
    val safePerWeek: Double,
    val unitsPerKg: Double,
    val kcalPerSession: Int,
    val mealKcal: Int = 0,
) {
    val losing: Boolean get() = target < current
}

/**
 * @param day when the target is reached, null when this pace does not get there within two years
 * @param daysSooner days gained against no change; null when no change does not arrive
 * @param capped the healthy limit was reached: doing more would not bring the day closer
 */
data class WhatIfResult(val day: Long?, val daysSooner: Int?, val perWeek: Double, val capped: Boolean)

/** Moves the arrival date by a change in training or food, inside the healthy pace. */
object WhatIf {
    const val MAX_EXTRA_SESSIONS = 3
    const val MAX_KCAL = 300
    const val KCAL_STEP = 50

    private const val KCAL_PER_KG = 7700.0

    /** Part of what a session burns is eaten back or moved less for, even by careful people. */
    private const val SESSION_KEPT = 0.7
    private const val MAX_DAYS = 730

    /**
     * @param extraSessions sessions a week on top of now; only moves a loss
     * @param kcalPerDay calories a day taken out for a loss, or added for a gain
     */
    fun arrival(base: WhatIfBase, extraSessions: Int, kcalPerDay: Int): WhatIfResult {
        val sessions = if (base.losing) extraSessions.coerceIn(0, MAX_EXTRA_SESSIONS) else 0
        return moved(base, sessions * base.kcalPerSession * SESSION_KEPT + kcalPerDay.coerceIn(0, MAX_KCAL) * 7)
    }

    /**
     * A whole week tried on: more or fewer sessions, and more or fewer days on the meal plan, than
     * the week the pace in [base] comes from.
     */
    fun week(base: WhatIfBase, moreSessions: Double, moreMealDays: Double): WhatIfResult {
        val sessions = if (base.losing) moreSessions else 0.0
        return moved(base, sessions * base.kcalPerSession * SESSION_KEPT + moreMealDays * base.mealKcal)
    }

    private fun moved(base: WhatIfBase, kcalWeek: Double): WhatIfResult {
        val direction = if (base.losing) -1 else 1
        val asked = base.perWeek + direction * kcalWeek / KCAL_PER_KG * base.unitsPerKg
        // A pace that is already past the limit is left as it is; a change is not what made it so.
        val limit = maxOf(base.safePerWeek, if (base.perWeek * direction > 0) abs(base.perWeek) else 0.0)
        val pace = asked.coerceIn(-limit, limit)
        val day = reach(base, pace)
        val before = reach(base, base.perWeek)
        return WhatIfResult(day, if (day != null && before != null) (before - day).toInt() else null, pace, capped = abs(asked) > limit + 1e-9)
    }

    private fun reach(base: WhatIfBase, perWeek: Double): Long? {
        val gap = base.target - base.current
        if (abs(gap) <= base.unit.tolerance) return base.today
        if (perWeek * gap <= 0 || abs(perWeek) < 0.01) return null
        val days = ceil(gap / perWeek * 7).toLong()
        return if (days <= MAX_DAYS) base.today + days else null
    }
}
