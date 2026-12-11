package com.squeeze.app.ui.composition

import java.time.LocalDate

/**
 * Whether the person is in the teen program (13 to 17), from their birth year.
 *
 * The body screens use it to hide body fat and weight targets, goal ETAs and "lowest body fat"
 * records for teens, keeping the focus on skill, strength and habits. It matches
 * `com.squeeze.core.model.Teen.isTeen(birthYear, currentYear)` and
 * `CoachRepository.isTeen()`; it is computed here from the profile the screen already holds,
 * so no extra read is needed.
 */
fun isTeenAge(birthYear: Int?, currentYear: Int = LocalDate.now().year): Boolean {
    if (birthYear == null || birthYear <= 0) return false
    val age = currentYear - birthYear
    return age in TEEN_MIN_AGE until ADULT_AGE
}

private const val TEEN_MIN_AGE = 13
private const val ADULT_AGE = 18
