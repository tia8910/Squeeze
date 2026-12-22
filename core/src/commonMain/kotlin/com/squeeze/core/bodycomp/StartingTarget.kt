package com.squeeze.core.bodycomp

import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import com.squeeze.core.nutrition.NutritionPlanner
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

/**
 * The target onboarding opens with, worked out from the body someone has today, and what to say
 * about the one they pick instead.
 *
 * A lean body is not asked to cut, a target does not sit above today's body fat for someone who
 * wants less of it, and no suggestion is faster than the meal plan would go. Adults only: the
 * teen program has no body fat or weight targets.
 */
object StartingTarget {

    data class Target(val weightKg: Double, val bodyFatPercent: Double)

    /** What to say about a target and its date, worst first. */
    enum class Pace {
        /** Asks for less of a body that is already at the lean end. */
        ALREADY_LEAN,

        /** Loses weight faster than keeps muscle. */
        LOSS_TOO_FAST,

        /** Gains faster than muscle is built. */
        GAIN_TOO_FAST,

        /** Reaches a body fat that is held briefly, not lived at. */
        CONTEST_LEAN,

        STEADY,
    }

    /** Suggestions stay this far above the floor; going lower is the user's own choice. */
    private const val EDGE = 2.0

    fun floor(sex: Sex): Double = GoalPlanner.safeTargetRange(sex).start

    /**
     * Body fat today when nobody has measured it: Deurenberg's equation, from height, weight, age
     * and sex, in whole points. It cannot see muscle, so it reads high for someone who trains.
     */
    fun guessBodyFat(sex: Sex, heightCm: Double, weightKg: Double, ageYears: Int): Double {
        val bmi = weightKg / (heightCm / 100.0).pow(2)
        return round((1.2 * bmi + 0.23 * ageYears - if (sex == Sex.FEMALE) 5.4 else 16.2).coerceIn(8.0, 45.0))
    }

    /** True within a point of the lowest target the app plans toward. */
    fun isLean(bodyFat: Double, sex: Sex): Boolean = bodyFat <= floor(sex) + 1.0

    fun suggest(goal: Goal, sex: Sex, heightCm: Double, weightKg: Double, bodyFat: Double, weeks: Int): Target {
        val fat = suggestBodyFat(goal, sex, bodyFat)
        val lightest = NutritionPlanner.minSafeWeightKg(heightCm)
        val lean = isLean(bodyFat, sex)
        // A little under the fastest safe loss, so rounding to a whole kilo stays inside it.
        val loss = 0.8 * GoalPlanner.safeLossFraction(bodyFat, sex)
        val weight = when (goal) {
            Goal.HYPERTROPHY, Goal.STRENGTH -> weightKg * (1 + 0.0019 * weeks)
            Goal.RECOMP -> weightKg
            Goal.MAKE_WEIGHT -> if (lean) weightKg else weightKg * (1 - min(0.0042, loss) * weeks)
            // The fat comes off and the lean mass stays, as far as the weeks allow.
            Goal.CUT -> if (lean) weightKg else max(weightKg * (1 - loss * weeks), weightKg * (100 - bodyFat) / (100 - fat))
        }
        return Target(round(if (weight < weightKg) max(weight, min(lightest, weightKg)) else weight), fat)
    }

    private fun suggestBodyFat(goal: Goal, sex: Sex, today: Double): Double {
        val usual = if (sex == Sex.FEMALE) 24.0 else 15.0
        val edge = floor(sex) + EDGE
        val wanted = when (goal) {
            Goal.HYPERTROPHY, Goal.STRENGTH -> if (today < usual) today + 1 else today
            Goal.MAKE_WEIGHT -> today
            Goal.RECOMP -> if (today <= edge) today else max(edge, min(usual, today - 2))
            Goal.CUT -> when {
                isLean(today, sex) -> today
                today <= edge -> floor(sex)
                else -> max(edge, min(usual, today - 4))
            }
        }
        return round(wanted)
    }

    fun pace(sex: Sex, weightKg: Double, bodyFat: Double, target: Target, weeks: Int): Pace {
        val perWeek = (target.weightKg - weightKg) / weeks.coerceAtLeast(1)
        // Targets are whole kilos, so half of one is rounding and not a choice.
        val rounding = 0.5 / weeks.coerceAtLeast(1)
        val less = target.weightKg < weightKg - 0.5 || target.bodyFatPercent < bodyFat
        return when {
            less && isLean(bodyFat, sex) -> Pace.ALREADY_LEAN
            -perWeek > GoalPlanner.safeLossFraction(bodyFat, sex) * weightKg + rounding -> Pace.LOSS_TOO_FAST
            perWeek > 0.0025 * weightKg + rounding -> Pace.GAIN_TOO_FAST
            target.bodyFatPercent < floor(sex) + EDGE && target.bodyFatPercent < bodyFat -> Pace.CONTEST_LEAN
            else -> Pace.STEADY
        }
    }
}
