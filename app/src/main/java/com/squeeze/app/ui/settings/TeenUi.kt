package com.squeeze.app.ui.settings

import com.squeeze.core.model.Goal
import java.time.LocalDate

/**
 * The teen program as the screens see it, from the year of birth alone.
 *
 * Same ages as core's `Teen` rules (13 to 17 is a teen, under 13 cannot use the app); kept here
 * so the onboarding and You screens can decide before a profile exists. A teen gets maintenance
 * or growth goals only: Lose fat and Reach a weight are not offered, and there is no body fat or
 * weight loss target.
 */
object TeenUi {
    const val MIN_AGE = 13
    const val ADULT_AGE = 18

    /** Age this calendar year, or null without a year. */
    fun age(birthYear: Int?, today: LocalDate = LocalDate.now()): Int? = birthYear?.let { today.year - it }

    fun isTeen(birthYear: Int?, today: LocalDate = LocalDate.now()): Boolean =
        age(birthYear, today)?.let { it in MIN_AGE until ADULT_AGE } ?: false

    fun tooYoung(birthYear: Int?, today: LocalDate = LocalDate.now()): Boolean =
        age(birthYear, today)?.let { it < MIN_AGE } ?: false

    /** The goals a teen can pick, in order. */
    val options: List<GoalOption> = listOf(GoalOption.BUILD_MUSCLE, GoalOption.RECOMP)

    /** A goal a teen can hold: fat loss and making weight fall back to eating what you burn. */
    fun safe(goal: Goal): Goal = when (goal) {
        Goal.CUT, Goal.MAKE_WEIGHT -> Goal.RECOMP
        else -> goal
    }

    fun safe(option: GoalOption): GoalOption = if (option in options) option else GoalOption.RECOMP
}
