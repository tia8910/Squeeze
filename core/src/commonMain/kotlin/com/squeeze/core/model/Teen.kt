package com.squeeze.core.model

/**
 * The teen program: users aged 13 to 17 train and eat for growth, skill and habits, not body size.
 *
 * Shared by every screen that changes for teens: no calorie deficit or weight loss goals, no body
 * fat or weight targets, teen nutrient values, no sets to failure, lower starting volume and a
 * technique first exercise order. Under 13 cannot use the app.
 */
object Teen {
    /** The youngest age allowed to use the app. */
    const val MIN_AGE = 13

    /** From this age the adult program applies. */
    const val ADULT_AGE = 18

    /** True for ages 13 to 17. An unknown age counts as adult. */
    fun isTeen(age: Int?): Boolean = age != null && age >= MIN_AGE && age < ADULT_AGE

    /** Age in the given year from a birth year; null when the birth year is unknown. */
    fun age(birthYear: Int?, currentYear: Int): Int? = birthYear?.let { currentYear - it }

    /** True when a birth year makes the user a teen in the given year. */
    fun isTeen(birthYear: Int?, currentYear: Int): Boolean = isTeen(age(birthYear, currentYear))

    /** Reps to leave in the tank on every set for teens: no sets to failure. */
    const val MIN_RIR = 2

    /** The goals a teen can pick: growth, strength and recomposition at maintenance. */
    val GOALS: List<Goal> = listOf(Goal.HYPERTROPHY, Goal.STRENGTH, Goal.RECOMP)

    /**
     * The goal a teen trains and eats for. Lose fat and Making weight are not offered, and a
     * saved one falls back to [Goal.RECOMP], which the teen program runs at maintenance
     * calories.
     */
    fun safeGoal(goal: Goal): Goal = if (goal in GOALS) goal else Goal.RECOMP

    /** Protein for a teen, grams per kg of bodyweight. */
    const val PROTEIN_G_PER_KG = 1.2

    /**
     * Energy availability a growing body needs, kcal per kg of lean mass after exercise.
     * Intake never goes below this for a teen.
     */
    const val ENERGY_AVAILABILITY = 45.0
}
