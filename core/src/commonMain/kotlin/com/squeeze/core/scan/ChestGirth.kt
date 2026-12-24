package com.squeeze.core.scan

import kotlin.math.sqrt

/**
 * A tape's chest from the chest a photograph shows.
 *
 * An ellipse through the width and the depth falls short of a tape round the chest, which runs over
 * the shoulder blades and the back muscles beside them and is closer to a rounded box: in the 2012
 * US Army survey (ANSUR II) the average man is 28.9 cm wide, 25.4 cm deep and 105.9 cm round.
 *
 * The width is also the least sure of the scan's, with an arm on each side of it. Height and weight
 * place a chest within a few centimetres for most bodies, so the photo and the build are given equal
 * say, and a reading the build rules out is left out instead of shown.
 */
object ChestGirth {

    /** Tape over ellipse, for the wider outline a photo sees with the back muscles in it. */
    private const val TAPE_OVER_ELLIPSE = 1.15

    /** Chest in cm over the square root of kg per cm of height: close to constant across sizes. */
    private const val MAN = 150.0
    private const val WOMAN = 147.0

    /** How far the photo may stand from the build before it has something else in it. */
    private val BELIEVABLE = 0.82..1.20

    /** @return the chest in cm, or null when no chest of this height and weight reads like that */
    fun fromPhoto(ellipseCm: Double, heightCm: Double, weightKg: Double?, female: Boolean): Double? {
        val read = ellipseCm * TAPE_OVER_ELLIPSE
        if (weightKg == null || weightKg <= 0.0 || heightCm <= 0.0) return read
        val build = (if (female) WOMAN else MAN) * sqrt(weightKg / heightCm)
        return if (read / build in BELIEVABLE) sqrt(read * build) else null
    }
}
