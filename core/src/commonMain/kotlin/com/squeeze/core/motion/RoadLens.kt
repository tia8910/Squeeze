package com.squeeze.core.motion

import com.squeeze.core.brain.RoadPlan
import com.squeeze.core.brain.RoadUnit

/**
 * A moment on the user's road.
 *
 * @param day its date, or null for the way already walked, whose days the road does not keep
 * @param softness and [build] shape the hologram, see [HoloView]
 */
data class RoadMoment(val value: Double, val day: Long?, val softness: Float, val build: Float)

/** Looks along a road at any point, from where it began (0) through today to the target (1). */
object RoadLens {

    /** Where today sits along the slider. Kept off the ends, so both ways can be slid. */
    fun today(road: RoadPlan): Float = road.progress.toFloat().coerceIn(0.12f, 0.88f)

    fun at(road: RoadPlan, share: Float, today: Long): RoadMoment {
        val now = today(road)
        val s = share.coerceIn(0f, 1f)
        val value: Double
        val day: Long?
        if (s <= now) {
            value = road.origin + (road.current - road.origin) * (s / now)
            day = if (s >= now - 1e-4f) today else null
        } else {
            val t = ((s - now) / (1f - now)).toDouble()
            value = road.current + (road.target - road.current) * t
            day = today + ((road.deadline - today).coerceAtLeast(0) * t).toLong()
        }
        val gaining = road.target > road.origin
        val softness = when {
            road.unit == RoadUnit.BODY_FAT -> value - LEAN
            gaining -> 0.0
            road.target <= 0.0 -> 0.0
            // Weight lost shows about as one point of body fat for each two per cent of weight.
            else -> (value - road.target) / road.target * 50.0 + 1.0
        }
        val whole = road.target - road.origin
        val build = if (gaining && road.unit != RoadUnit.BODY_FAT && whole != 0.0) ((value - road.origin) / whole).coerceIn(0.0, 1.0) else 0.0
        return RoadMoment(value, day, softness.coerceIn(-3.0, 16.0).toFloat(), build.toFloat())
    }

    /** The body fat the hologram is drawn at as it is. */
    private const val LEAN = 12.0
}
