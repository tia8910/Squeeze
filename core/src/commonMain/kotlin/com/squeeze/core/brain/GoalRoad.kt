package com.squeeze.core.brain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the road measures. */
enum class RoadUnit(val suffix: String, /** Close enough to call it reached. */ val tolerance: Double) {
    BODY_FAT("%", 0.3),
    WEIGHT(" kg", 0.4),
}

/** The trend's pace: its weekly change, how sure the trend is of it, and what it was read from. */
data class Pace(val perWeek: Double, val stdDev: Double, val significant: Boolean, val readings: Int, val spanDays: Long)

/** This week, for the mission. */
data class RoadWeek(
    val sessionsDone: Int,
    val sessionsPlanned: Int,
    /** Days this week with protein on target; null without a meal plan. */
    val proteinDays: Int? = null,
    val scannedThisWeek: Boolean = false,
)

/**
 * @param originValue where the user stood when this target was set; the whole journey is measured from it
 * @param anchorDay the day the present date was set, and [anchorValue] the value then: checkpoints run from here
 * @param readings the trend's levels, oldest first, as (day, value)
 * @param safePerWeek the fastest healthy change a week, as a positive number
 * @param healthyTarget the nearest healthy target; the same as [target] when it already is one
 */
data class RoadInput(
    val today: Long,
    val unit: RoadUnit,
    val originValue: Double,
    val anchorDay: Long,
    val anchorValue: Double,
    val current: Double,
    val currentStdDev: Double,
    val target: Double,
    val deadline: Long,
    val readings: List<Pair<Long, Double>>,
    val pace: Pace?,
    val safePerWeek: Double,
    val healthyTarget: Double,
    val week: RoadWeek,
)

enum class RoadStatus(val label: String) {
    ARRIVED("You made it"),
    AHEAD("Ahead of plan"),
    ON_ROAD("On the road"),
    STARTING("Finding your pace"),
    SLIPPING("Slipping a little"),
    OFF_ROAD("Off the road"),
    TOO_STEEP("Too steep to be healthy"),
    DATE_PASSED("Time for a new date"),
    ;

    /** The road needs a new route, not just more effort. */
    val needsRoute: Boolean get() = this == SLIPPING || this == OFF_ROAD || this == TOO_STEEP || this == DATE_PASSED
}

enum class CheckpointState { REACHED, MISSED, UNREAD, NEXT, AHEAD }

/** One stop on the way: where to be, and by when. */
data class Checkpoint(val day: Long, val value: Double, val state: CheckpointState, val finish: Boolean)

enum class MissionKind { SESSIONS, PROTEIN, SCAN }

/** One thing to do this week. [key] marks the one that moves the user most. */
data class Mission(val kind: MissionKind, val title: String, val done: Int, val total: Int, val key: Boolean = false) {
    val complete: Boolean get() = done >= total
}

/** A way back onto the road, ready to apply: a new date, a new target, or both. */
data class Reroute(val title: String, val detail: String, val target: Double, val deadline: Long)

/**
 * @param progress how much of the journey is behind the user, 0 to 1
 * @param chance percent chance of arriving by the date at the present pace, 5 to 95; null before a pace shows
 * @param arrival the day the present pace arrives, when it is heading there
 */
data class RoadPlan(
    val unit: RoadUnit,
    /** Where the journey began. */
    val origin: Double,
    val target: Double,
    val current: Double,
    val deadline: Long,
    val status: RoadStatus,
    val headline: String,
    val progress: Double,
    val checkpoints: List<Checkpoint>,
    val missions: List<Mission>,
    val reroutes: List<Reroute>,
    val chance: Int?,
    val arrival: Long?,
) {
    val next: Checkpoint? get() = checkpoints.firstOrNull { it.state == CheckpointState.NEXT }

    /** The next stop in one line, for the coach's reasons: "Next checkpoint: 17%, in 6 days." */
    fun note(today: Long): String? {
        val n = next ?: return null
        if (status == RoadStatus.ARRIVED || status.needsRoute) return null
        val days = n.day - today
        val inDays = when {
            days <= 0L -> "today"
            days == 1L -> "tomorrow"
            else -> "in $days days"
        }
        return (if (n.finish) "The finish" else "Next checkpoint") + ": ${GoalRoad.show(n.value, unit)}, $inDays."
    }
}

/**
 * The way from where the user stands to the target they set: checkpoints to pass, the week's
 * mission, and a new route whenever the present one stops working.
 *
 * No plan can promise a body its result. What this holds to is that there is always a healthy
 * way forward on screen: a date the present pace can keep, or a target the present date can.
 */
object GoalRoad {

    private const val MAX_CHECKPOINTS = 8
    private const val MAX_WEEKS = 104
    private const val PROTEIN_DAYS = 5

    /** The share of the fastest healthy pace a new route is planned at: one a person can keep. */
    private const val STEADY = 0.7

    /**
     * Whether the user stands off the target on a side their journey never came from. A target of 9%
     * set at 8.9% was reached that day; at 11% later, being past it from below is no arrival.
     */
    fun outgrown(unit: RoadUnit, origin: Double, target: Double, current: Double): Boolean = when {
        abs(current - target) <= unit.tolerance -> false
        abs(origin - target) <= unit.tolerance -> true
        // Going over a body fat target is the way back from it, whichever way it was set.
        else -> unit == RoadUnit.BODY_FAT && origin < target && current > target
    }

    fun plan(i: RoadInput): RoadPlan {
        val gap = i.target - i.current
        val direction = if (i.target >= i.originValue) 1 else -1
        // Past the target in the direction of travel counts as there.
        val arrived = gap * direction <= i.unit.tolerance
        val weeksLeft = (i.deadline - i.today) / 7.0
        val needed = if (weeksLeft > 0) gap / weeksLeft else 0.0
        val pace = i.pace
        val sure = pace?.takeIf { it.significant }
        // Weeks of readings and still no slope is a flat line, not a lack of data.
        val flat = pace != null && !pace.significant && pace.readings >= 4 && pace.spanDays >= 21

        val status = when {
            arrived -> RoadStatus.ARRIVED
            i.healthyTarget != i.target -> RoadStatus.TOO_STEEP
            weeksLeft < 1 -> RoadStatus.DATE_PASSED
            abs(needed) > i.safePerWeek * 1.02 -> RoadStatus.TOO_STEEP
            sure != null && sure.perWeek * gap < 0 -> RoadStatus.OFF_ROAD
            sure != null && abs(sure.perWeek) >= abs(needed) * 1.25 -> RoadStatus.AHEAD
            sure != null && abs(sure.perWeek) >= abs(needed) * 0.85 -> RoadStatus.ON_ROAD
            sure != null || flat -> RoadStatus.SLIPPING
            else -> RoadStatus.STARTING
        }

        val arrival = sure?.takeIf { !arrived && it.perWeek * gap > 0 }
            ?.let { i.today + ceil(gap / it.perWeek * 7).toLong() }
            ?.takeIf { it - i.today <= MAX_WEEKS * 7 }
        val whole = i.target - i.originValue
        val progress = when {
            arrived -> 1.0
            abs(whole) < i.unit.tolerance -> 0.0
            else -> ((i.current - i.originValue) / whole).coerceIn(0.0, 0.99)
        }
        val checkpoints = checkpoints(i, direction, arrived)
        val next = checkpoints.firstOrNull { it.state == CheckpointState.NEXT }
        val chance = if (arrived || weeksLeft < 1 || pace == null || pace.readings < 4 || pace.spanDays < 14) null else chance(i, pace, weeksLeft, direction)

        return RoadPlan(
            unit = i.unit, origin = i.originValue, target = i.target, current = i.current, deadline = i.deadline,
            status = status,
            headline = headline(status, i, next, flat),
            progress = progress,
            checkpoints = checkpoints,
            missions = if (arrived) emptyList() else missions(i),
            reroutes = if (status.needsRoute) reroutes(i, sure, gap, weeksLeft) else emptyList(),
            chance = chance,
            arrival = arrival,
        )
    }

    /** Evenly spaced stops from the anchor to the finish, a week apart or more. */
    private fun checkpoints(i: RoadInput, direction: Int, arrived: Boolean): List<Checkpoint> {
        val span = i.deadline - i.anchorDay
        if (span < 7) return listOf(Checkpoint(i.deadline, i.target, if (arrived) CheckpointState.REACHED else CheckpointState.NEXT, finish = true))
        val n = (span / 7).toInt().coerceIn(1, MAX_CHECKPOINTS)
        var nextFound = false
        return (1..n).map { k ->
            val day = i.anchorDay + (span * k / n.toDouble()).roundToInt()
            val value = i.anchorValue + (i.target - i.anchorValue) * k / n
            val finish = k == n
            val state = when {
                arrived -> CheckpointState.REACHED
                // Already past a stop still ahead on the calendar: it counts now.
                (value - i.current) * direction <= 0 && !finish -> CheckpointState.REACHED
                day < i.today -> {
                    // The reading nearest the day, from half a stop before to a few days after.
                    val from = day - span / n / 2
                    val read = i.readings.lastOrNull { it.first in from..(day + 3) }?.second
                    when {
                        read == null -> CheckpointState.UNREAD
                        (value - read) * direction <= i.unit.tolerance -> CheckpointState.REACHED
                        else -> CheckpointState.MISSED
                    }
                }
                !nextFound -> CheckpointState.NEXT.also { nextFound = true }
                else -> CheckpointState.AHEAD
            }
            Checkpoint(day, value, state, finish)
        }
    }

    /** Chance the value is at the target or past it on the date, from the pace and how sure it is. */
    private fun chance(i: RoadInput, pace: Pace, weeksLeft: Double, direction: Int): Int {
        val expected = i.current + pace.perWeek * weeksLeft
        val spread = sqrt(i.currentStdDev * i.currentStdDev + pace.stdDev * pace.stdDev * weeksLeft * weeksLeft).coerceAtLeast(0.05)
        val beyond = (expected - i.target) * direction + i.unit.tolerance
        return (normal(beyond / spread) * 100).roundToInt().coerceIn(5, 95)
    }

    /** The standard normal's cumulative share, by Zelen and Severo's approximation. */
    private fun normal(z: Double): Double {
        val t = 1 / (1 + 0.2316419 * abs(z))
        val tail = exp(-z * z / 2) / sqrt(2 * PI) *
            t * (0.319381530 + t * (-0.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))))
        return if (z >= 0) 1 - tail else tail
    }

    /** The week's three jobs, the one furthest behind the calendar marked as the key. */
    private fun missions(i: RoadInput): List<Mission> {
        val w = i.week
        val list = buildList {
            if (w.sessionsPlanned > 0) add(Mission(MissionKind.SESSIONS, "Finish ${w.sessionsPlanned} sessions", w.sessionsDone.coerceAtMost(w.sessionsPlanned), w.sessionsPlanned))
            w.proteinDays?.let { add(Mission(MissionKind.PROTEIN, "Hit your protein on $PROTEIN_DAYS days", it.coerceAtMost(PROTEIN_DAYS), PROTEIN_DAYS)) }
            add(Mission(MissionKind.SCAN, "Scan once to check the road", if (w.scannedThisWeek) 1 else 0, 1))
        }
        val gone = (CoachBrain.weekday(i.today) + 1) / 7.0
        val key = list.filter { !it.complete }.maxByOrNull { m ->
            val behind = gone - m.done / m.total.toDouble()
            // A scan only shows the road; food and training move the user along it.
            if (m.kind == MissionKind.SCAN) behind - 0.5 else behind
        }
        return list.map { it.copy(key = it === key) }
    }

    /** Every healthy way back, the gentlest change first. */
    private fun reroutes(i: RoadInput, sure: Pace?, gap: Double, weeksLeft: Double): List<Reroute> {
        val steady = i.safePerWeek * STEADY
        if (steady <= 0) return emptyList()
        val target = i.healthyTarget
        val toGo = target - i.current
        val out = mutableListOf<Reroute>()

        // The same target, on a date the user's own pace keeps; a steady pace when there is none.
        val own = sure?.takeIf { it.perWeek * gap > 0 }?.let { abs(it.perWeek) }
        val rate = (own ?: steady).coerceIn(i.safePerWeek * 0.3, i.safePerWeek)
        val weeks = ceil(abs(toGo) / rate).toInt().coerceAtLeast(1)
        val moved = i.today + weeks * 7L
        if (weeks <= MAX_WEEKS && (moved > i.deadline + 3 || target != i.target)) {
            out += Reroute(
                if (target != i.target) "Aim for ${show(target, i.unit)}" else "Keep ${show(target, i.unit)}, move the date",
                "$weeks ${if (weeks == 1) "week" else "weeks"} from today, at " + (if (own != null && own in i.safePerWeek * 0.3..i.safePerWeek) "the pace you already keep." else "a steady pace you can keep."),
                target, moved,
            )
        }
        // The same date, on the target it can honestly reach.
        if (weeksLeft >= 3 && target == i.target) {
            val reach = i.current + (if (toGo < 0) -1 else 1) * steady * weeksLeft
            val step = if (i.unit == RoadUnit.BODY_FAT) 0.5 else 1.0
            // Rounded toward today, so the number is one the date can hold.
            val near = if (toGo < 0) ceil(reach / step) * step else kotlin.math.floor(reach / step) * step
            val worth = abs(near - i.current) >= step && abs(near - i.current) < abs(toGo) - step / 2
            if (worth) out += Reroute("Keep the date, aim for ${show(near, i.unit)}", "A real step this time. The rest comes on the next road.", near, i.deadline)
        }
        return out
    }

    private fun headline(status: RoadStatus, i: RoadInput, next: Checkpoint?, flat: Boolean): String {
        val stop = next?.let { if (it.finish) "The finish is next." else "Next checkpoint: ${show(it.value, i.unit)}." }
        return when (status) {
            RoadStatus.ARRIVED -> "You reached ${show(i.target, i.unit)}. Hold it for two weeks, then set the next road."
            RoadStatus.AHEAD -> listOfNotNull("You are moving faster than the road asks.", stop).joinToString(" ")
            RoadStatus.ON_ROAD -> listOfNotNull("Your pace gets you there on time.", stop).joinToString(" ")
            RoadStatus.STARTING -> listOfNotNull("A scan each week shows your pace.", stop).joinToString(" ")
            RoadStatus.SLIPPING -> if (flat) "Your line is flat, so this date slips away. Pick a way back below." else "You are moving the right way, but not fast enough for the date."
            RoadStatus.OFF_ROAD -> "You are drifting away from your target. Finish this week's mission, or pick a new route."
            RoadStatus.TOO_STEEP -> if (i.healthyTarget != i.target) {
                "${show(i.target, i.unit)} is outside a healthy range for you. Here is one that is not."
            } else {
                "This date asks for more than your body can do well. Pick a route that keeps your muscle."
            }
            RoadStatus.DATE_PASSED -> "The date is here and there is still some road left. Set the next one."
        }
    }

    /** "14%", "17.5%", "72.4 kg". */
    fun show(value: Double, unit: RoadUnit): String {
        val r = (value * 10).roundToInt()
        return (if (r % 10 == 0) "${r / 10}" else "${r / 10}.${abs(r % 10)}") + unit.suffix
    }
}
