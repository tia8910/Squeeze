package com.squeeze.core.nutrition

import kotlin.math.roundToInt

/**
 * What this body really burns in a day, from what was eaten and what the weight did.
 *
 * @param kcal the daily burn that explains both
 * @param trust 0 to 1, how much of the plan it should decide
 * @param averageIntake calories on a fully logged day
 * @param days fully logged days read
 */
data class RealBurn(val kcal: Int, val trust: Double, val averageIntake: Int, val days: Int) {
    companion object {
        /** From this trust the learned burn leads and the weekly calorie correction stands down. */
        const val LEADS = 0.5
        const val FIRST_DAYS = 7
        const val FULL_DAYS = 21

        /** The formula still has a say: people forget the odd snack. */
        private const val MOST_TRUST = 0.9

        /** Under this share of the formula a day was not logged in full. */
        private const val WHOLE_DAY = 0.6

        /** The formula is rarely further out than this, so an answer beyond it is a logging gap. */
        private val SENSIBLE = 0.8..1.25
        private const val KCAL_PER_KG = 7_700.0

        /** A weight trend this uncertain, in kcal a day, is worth nothing here. */
        private const val WORTHLESS_KCAL = 450.0

        /** Null until there are [FIRST_DAYS] full days and a weight trend. */
        fun of(eatenPerDay: List<Int>, slopeKgPerWeek: Double?, slopeStdDev: Double?, formula: Int): RealBurn? {
            if (slopeKgPerWeek == null || slopeStdDev == null || slopeStdDev <= 0 || formula <= 0) return null
            val full = eatenPerDay.filter { it >= formula * WHOLE_DAY }
            if (full.size < FIRST_DAYS) return null
            // Days logged in part say the log is patchy: the full ones may be the good ones.
            val whole = full.size.toDouble() / eatenPerDay.size
            val intake = full.average()
            val burn = (intake - slopeKgPerWeek * KCAL_PER_KG / 7).coerceIn(formula * SENSIBLE.start, formula * SENSIBLE.endInclusive)
            val byDays = ((full.size - FIRST_DAYS + 1.0) / (FULL_DAYS - FIRST_DAYS + 1)).coerceIn(0.0, 1.0)
            val byScale = (1 - slopeStdDev * KCAL_PER_KG / 7 / WORTHLESS_KCAL).coerceIn(0.0, 1.0)
            return RealBurn(
                kcal = (burn / 10).roundToInt() * 10,
                trust = (byDays * byScale * whole).coerceAtMost(MOST_TRUST),
                averageIntake = (intake / 10).roundToInt() * 10,
                days = full.size,
            )
        }
    }
}
