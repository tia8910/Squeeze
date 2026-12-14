package com.squeeze.core.model

/**
 * Training for older adults, from the age the profile's birth year gives.
 *
 * From about 50, joints and tendons recover more slowly than muscle: rests get longer, every
 * lift gets warm up sets, joint friendly movements come first, weekly volume has a lower
 * ceiling and heavy work stays at five reps or more (no one to three rep max work). From 65 all
 * of that goes a step further. Teens have their own rules in [Teen].
 */
object OlderAdult {
    /** From this age the older adult rules apply. */
    const val OLDER_AGE = 50

    /** From this age they go a step further. */
    const val SENIOR_AGE = 65

    /** 0 under [OLDER_AGE] or when the age is unknown, 1 from [OLDER_AGE], 2 from [SENIOR_AGE]. */
    fun band(age: Int?): Int = when {
        age == null -> 0
        age >= SENIOR_AGE -> 2
        age >= OLDER_AGE -> 1
        else -> 0
    }

    /** The fewest reps a working set is planned for, by [band]: no one to three rep max work. */
    fun minReps(band: Int): Int = when {
        band >= 2 -> 6
        band == 1 -> 5
        else -> 1
    }
}
