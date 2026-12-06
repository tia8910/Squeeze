package com.squeeze.core.scan

import com.squeeze.core.model.Circumferences

/**
 * Girths from a short burst of front photos, merged site by site.
 *
 * One photo can catch a breath in, a slight twist or a waistband sitting high. The median
 * of three keeps whichever reading the other two agree with, so one bad shot cannot move
 * the answer.
 */
object ShotAverage {

    fun median(shots: List<Circumferences>): Circumferences {
        fun pick(get: (Circumferences) -> Double?): Double? {
            val values = shots.mapNotNull(get).filter { it.isFinite() && it > 0.0 }.sorted()
            if (values.isEmpty()) return null
            val mid = values.size / 2
            return if (values.size % 2 == 1) values[mid] else (values[mid - 1] + values[mid]) / 2.0
        }
        return Circumferences(
            neckCm = pick { it.neckCm },
            waistCm = pick { it.waistCm },
            hipCm = pick { it.hipCm },
            chestCm = pick { it.chestCm },
            thighCm = pick { it.thighCm },
            armCm = pick { it.armCm },
            calfCm = pick { it.calfCm },
        )
    }
}
