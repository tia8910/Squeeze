package com.squeeze.core.physique

import com.squeeze.core.scan.MuscleGroup
import kotlin.math.abs
import kotlin.math.roundToInt

/** One thing that moved since the last video check. */
data class CheckChange(val text: String, val better: Boolean)

/**
 * This video check against the last one. Only what moved further than two checks of the same
 * body can differ by is said, so a change on the report is a change on the body.
 */
object CheckChanges {

    /** Two checks a day apart differ by about this much in body fat points. */
    const val BODY_FAT_POINTS = 1.5

    /** And in a muscle's score, 0 to 1: about twice what one settled score can be off by. */
    const val MUSCLE = 0.12

    private const val MOST = 4

    fun between(
        bodyFat: Double?, bodyFatBefore: Double?,
        scores: Map<MuscleGroup, Double>, scoresBefore: Map<MuscleGroup, Double>,
    ): List<CheckChange> {
        val out = mutableListOf<CheckChange>()
        if (bodyFat != null && bodyFatBefore != null) {
            val d = bodyFat - bodyFatBefore
            if (abs(d) >= BODY_FAT_POINTS) {
                val tenths = (abs(d) * 10).roundToInt()
                out += CheckChange("Body fat ${if (d < 0) "down" else "up"} ${tenths / 10}.${tenths % 10} points", d < 0)
            }
        }
        scores.mapNotNull { (g, now) -> scoresBefore[g]?.let { g to now - it } }
            .filter { abs(it.second) >= MUSCLE }
            .sortedByDescending { abs(it.second) }
            .forEach { (g, d) -> out += CheckChange("${g.label} ${if (d > 0) "up" else "down"} ${(abs(d) * 100).roundToInt()}", d > 0) }
        return out.take(MOST)
    }
}
