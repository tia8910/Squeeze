package com.squeeze.app.data

import android.content.Context
import com.squeeze.core.brain.GoalRoad
import com.squeeze.core.brain.RoadUnit
import kotlin.math.abs

/**
 * Where the road to the user's target began and where its present route starts.
 *
 * @param origin the value when the journey began, kept when only the route changes
 * @param day the day the present target and date were set, with the [value] then
 */
data class RoadAnchor(val origin: Double, val day: Long, val value: Double)

object RoadStore {
    private const val PREFS = "squeeze_road"

    /**
     * The anchor for this target and date. The first time either is seen, the route starts from
     * [current]. The journey's origin stays while the target is still further along the same way,
     * so a reroute does not wipe out what was done; a goal the other way starts a new journey.
     */
    fun anchor(context: Context, road: RoadUnit, target: Double, deadline: Long, current: Double, today: Long): RoadAnchor {
        val unit = road.name
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sameUnit = p.getString("unit", null) == unit
        val oldTarget = p.getFloat("target", Float.NaN).toDouble()
        val origin = p.getFloat("origin", Float.NaN).toDouble()
        val known = sameUnit && !origin.isNaN() && !oldTarget.isNaN()
        // A road that began at its target has no way to go; once the body moved off it, a new one starts here.
        val outgrown = known && GoalRoad.outgrown(road, origin, target, current)
        if (known && !outgrown && abs(oldTarget - target) < 0.01 && p.getLong("deadline", 0L) == deadline) {
            return RoadAnchor(origin, p.getLong("day", today), p.getFloat("value", current.toFloat()).toDouble())
        }
        // Still on the way: the old target was not reached yet, and the new one lies the same way.
        val sameWay = known && !outgrown && (oldTarget - origin) * (target - origin) > 0 && (oldTarget - current) * (oldTarget - origin) > 0
        val next = RoadAnchor(if (sameWay) origin else current, today, current)
        p.edit()
            .putString("unit", unit)
            .putFloat("target", target.toFloat())
            .putLong("deadline", deadline)
            .putFloat("origin", next.origin.toFloat())
            .putLong("day", next.day)
            .putFloat("value", next.value.toFloat())
            .apply()
        return next
    }
}
