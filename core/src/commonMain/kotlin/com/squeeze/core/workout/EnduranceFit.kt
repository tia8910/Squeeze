package com.squeeze.core.workout

import kotlin.math.pow
import kotlin.math.roundToInt

/** One logged session of a sport. */
data class SportEntry(val epochDay: Long, val minutes: Int, val km: Double?, val intensity: Intensity)

/**
 * What the log says about a runner, rider or swimmer.
 *
 * The one number everything else follows from is the threshold: the speed that could be held for
 * about an hour. A best time gives it straight away; without one it is worked out from logged
 * distance and minutes, reading a hard session as nearly all out and an easy one as well under
 * the threshold. Race times over other distances use Riegel's curve, time grows with distance to
 * the power 1.06.
 *
 * @param threshold km/h, or null when nothing logged can say (and for cycling, where wind and
 *   hills say more about speed than fitness does)
 * @param longest the longest session of the last four weeks, in minutes
 * @param weekly minutes a week over the last four weeks
 * @param hardShare the share of those minutes that were hard
 * @param gap days between the last session and the planned week; null without a session
 */
data class EnduranceFit(
    val threshold: Double? = null,
    val fromMark: Boolean = false,
    val watts: Int? = null,
    val sessions: Int = 0,
    val longest: Int = 0,
    val weekly: Int = 0,
    val hardShare: Double = 0.0,
    val gap: Int? = null,
) {
    /** Two weeks or more away: the first week back is shorter and easy. */
    val easeIn: Boolean get() = gap != null && gap >= EASE_IN_DAYS

    /** The speed that can be held for [km], from the threshold. */
    fun raceSpeed(km: Double, age: com.squeeze.core.model.TrainingAge = com.squeeze.core.model.TrainingAge.ADVANCED): Double? {
        val t = threshold ?: return null
        // Past two hours the curve asks for long-run training a newer runner does not have yet.
        val power = if (km < 20) FATIGUE else FATIGUE + when (age) {
            com.squeeze.core.model.TrainingAge.NOVICE -> 0.03
            com.squeeze.core.model.TrainingAge.INTERMEDIATE -> 0.015
            com.squeeze.core.model.TrainingAge.ADVANCED -> 0.0
        }
        val minutes = 60 * (km / t).pow(power)
        return km / (minutes / 60)
    }

    /** Minutes for [km] today. */
    fun raceMinutes(km: Double, age: com.squeeze.core.model.TrainingAge): Double? = raceSpeed(km, age)?.let { km / it * 60 }

    companion object {
        const val FATIGUE = 1.06
        const val EASE_IN_DAYS = 14
        const val LOOKBACK_DAYS = 56
        private const val RECENT_DAYS = 28

        /** The speed held for an hour by someone who covers [km] in [minutes] all out. */
        fun hourSpeed(km: Double, minutes: Double): Double = km * (60 / minutes).pow(1 / FATIGUE)

        /**
         * @param before the first day of the week being planned: sessions from it on are left
         *   out, so the plan does not change under a week that has begun
         */
        fun of(d: Discipline, log: List<SportEntry>, before: Long, mark: Int? = null): EnduranceFit {
            val past = log.filter { it.epochDay < before && it.epochDay >= before - LOOKBACK_DAYS && it.minutes > 0 }
            val recent = past.filter { it.epochDay >= before - RECENT_DAYS }
            val total = recent.sumOf { it.minutes }
            val marked = when (d) {
                Discipline.RUNNING -> mark?.let { hourSpeed(5.0, it / 60.0) }
                Discipline.SWIMMING -> mark?.let { hourSpeed(0.4, it / 60.0) }
                else -> null
            }
            val logged = if (d == Discipline.CYCLING) null else logged(d, past)
            // A best time can only be beaten by the log, never pulled down by it.
            val best = listOfNotNull(marked, logged).maxOrNull()
            return EnduranceFit(
                threshold = best,
                fromMark = marked != null && best == marked,
                watts = mark.takeIf { d == Discipline.CYCLING },
                sessions = recent.size,
                longest = recent.maxOfOrNull { it.minutes } ?: 0,
                weekly = total / 4,
                hardShare = if (total == 0) 0.0 else recent.filter { it.intensity == Intensity.HARD }.sumOf { it.minutes }.toDouble() / total,
                gap = past.maxOfOrNull { it.epochDay }?.let { (before - it).toInt() },
            )
        }

        private fun logged(d: Discipline, past: List<SportEntry>): Double? {
            val swim = d == Discipline.SWIMMING
            val sane = if (swim) 1.0..6.5 else 5.0..23.0
            val shortest = if (swim) 0.2 else 1.5
            val runs = past.filter { it.km != null && it.km >= shortest && it.minutes >= 6 && it.km / it.minutes * 60 in sane }
            if (runs.isEmpty()) return null
            val hard = runs.filter { it.intensity == Intensity.HARD }.maxOfOrNull { hourSpeed(it.km!!, it.minutes.toDouble()) }
            val rest = runs.filter { it.intensity != Intensity.HARD }.map {
                val speed = it.km!! / it.minutes * 60
                speed / when {
                    it.intensity == Intensity.MODERATE -> if (swim) 0.94 else 0.9
                    else -> if (swim) 0.88 else 0.8
                }
            }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
            // What was run hard is proof. The rest is a guess, so it counts for a little less.
            return if (hard != null) maxOf(hard, (rest ?: 0.0) * 0.95) else rest?.let { it * 0.97 }
        }
    }
}

/** Paces and zones from an [EnduranceFit], in the words the sport uses. */
internal object Pace {
    /** "5:10" for a run (per km) or "1:52" for a swim (per 100 m), to the nearest [to] seconds. */
    fun of(d: Discipline, speed: Double, to: Int = if (d == Discipline.SWIMMING) 1 else 5): String {
        val seconds = (if (d == Discipline.SWIMMING) 360.0 else 3600.0) / speed
        return clock((seconds / to).roundToInt() * to)
    }

    private fun unit(d: Discipline) = if (d == Discipline.SWIMMING) "/100 m" else "/km"

    /** One pace, or null when the log cannot say. */
    fun at(d: Discipline, fit: EnduranceFit?, share: Double): String? = fit?.threshold?.let { "${of(d, it * share)} ${unit(d)}" }

    fun range(d: Discipline, fit: EnduranceFit?, fast: Double, slow: Double): String? =
        fit?.threshold?.let { "${of(d, it * fast)} to ${of(d, it * slow)} ${unit(d)}" }

    fun easy(d: Discipline, fit: EnduranceFit?): String? = when (d) {
        Discipline.RUNNING -> range(d, fit, 0.82, 0.73)
        Discipline.SWIMMING -> range(d, fit, 0.92, 0.85)
        else -> watts(fit, 0.55, 0.75)
    }

    fun watts(fit: EnduranceFit?, low: Double, high: Double): String? =
        fit?.watts?.let { w -> "${(w * low / 5).roundToInt() * 5} to ${(w * high / 5).roundToInt() * 5} W" }

    /** The heart rate easy work stays under, for adults: three quarters of 208 less 0.7 × age. */
    fun easyHeart(ageYears: Int?): Int? = ageYears?.takeIf { it >= 18 }?.let { ((208 - 0.7 * it) * 0.75 / 5).roundToInt() * 5 }
}
