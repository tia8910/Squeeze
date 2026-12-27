package com.squeeze.core.workout

import kotlin.math.roundToInt

/** What the log works out for a sport session: which sports to offer first, and the pace. */
object SportSession {

    /**
     * Every sport but lifting, the user's own first: the most logged, then the latest.
     *
     * @param logged the sports of past sessions, newest first
     */
    fun order(logged: List<Sport>): List<Sport> {
        val mine = logged.filter { it != Sport.STRENGTH }
        val counts = mine.groupingBy { it }.eachCount()
        // The sort is stable, so equal counts keep the newest first.
        val first = mine.distinct().sortedByDescending { counts.getValue(it) }
        return first + Sport.entries.filter { it != Sport.STRENGTH && it !in first }
    }

    /** One tap on plus or minus for the distance, in km. */
    fun distanceStep(sport: Sport): Double = when (sport) {
        Sport.SWIMMING -> 0.1
        Sport.CYCLING -> 1.0
        else -> 0.5
    }

    /** The pace the way each sport reads it, or null without a distance. */
    fun pace(sport: Sport, km: Double?, minutes: Int): String? {
        if (!sport.hasDistance || km == null || km <= 0.0 || minutes <= 0) return null
        return when (sport) {
            Sport.CYCLING -> {
                val tenths = (km / minutes * 600).roundToInt()
                val speed = "${tenths / 10}.${tenths % 10}"
                "$speed km/h"
            }
            Sport.SWIMMING -> "${clock(minutes / km / 10)} / 100 m"
            Sport.ROWING -> "${clock(minutes / km / 2)} / 500 m"
            else -> "${clock(minutes / km)} / km"
        }
    }

    private fun clock(minutes: Double): String {
        val s = (minutes * 60).roundToInt()
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }
}
