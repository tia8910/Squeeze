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
}
