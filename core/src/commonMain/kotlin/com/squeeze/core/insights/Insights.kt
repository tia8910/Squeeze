package com.squeeze.core.insights

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How far back a report looks. */
enum class Span(val days: Int) { WEEK(7), MONTH(30), ALL(3650) }

/**
 * Everything the insights are read from, all from the user's own log on this phone.
 *
 * @param trainedDays days with a logged workout of any kind
 * @param proteinByDay grams of protein ticked off in Fuel, per day
 * @param bodyFat the smoothed body fat trend, oldest first, as (day, percent)
 * @param lean the smoothed lean mass trend, oldest first, as (day, kg)
 * @param lifts each lift's estimated one rep max per session, oldest first
 * @param climbs calisthenics steps climbed, as (from, to)
 */
data class InsightInput(
    val today: Long,
    val trainedDays: Set<Long>,
    val plannedPerWeek: Int,
    val proteinByDay: Map<Long, Int>,
    val proteinTarget: Int?,
    val bodyFat: List<Pair<Long, Double>>,
    val bodyFatPerWeek: Double?,
    val lean: List<Pair<Long, Double>>,
    val targetBodyFat: Double?,
    val lifts: Map<String, List<Pair<Long, Double>>>,
    val climbs: List<Pair<String, String>> = emptyList(),
    /** Sets logged on each day. */
    val setsByDay: Map<Long, Int> = emptyMap(),
    /** How the night before each day was, by the user's own word: see [Sleep]. */
    val sleepByDay: Map<Long, Sleep> = emptyMap(),
    /** Water in ml on the days any was logged. */
    val waterByDay: Map<Long, Int> = emptyMap(),
    /** Days with a flexibility session done. */
    val flexDays: Set<Long> = emptySet(),
    /** The weekdays the plan trains on, Monday 0. */
    val usualDays: Set<Int> = emptySet(),
)

/** One tap in the morning: how was the night? */
enum class Sleep(val label: String) { SHORT("Too little"), NORMAL("As usual"), WELL("Well") }

/** A span at a glance: a score out of 100, one headline and four numbers. */
data class Report(
    val score: Int,
    val headline: String,
    val sessions: Int,
    val sessionsPlanned: Int,
    val proteinDays: Int,
    val loggedDays: Int,
    val days: Int,
    val bodyFatChange: Double?,
    val leanChange: Double?,
)

/** When the trend reaches the target, if it is heading there at all; [perWeek] is 0 before a pace shows. */
data class Forecast(val current: Double, val target: Double, val perWeek: Double, val reachDay: Long?)

enum class FindingKind { PROTEIN, STRENGTH, SKILL, MISSED_DAY, STREAK, STALL }

/** Something the log shows that the user would not see on their own. */
data class Finding(val kind: FindingKind, val title: String, val detail: String) {
    /** Where acting on it leads; see [com.squeeze.core.link.AppLinks]. */
    val open: String
        get() = when (kind) {
            FindingKind.PROTEIN -> "fuel"
            FindingKind.STRENGTH, FindingKind.STALL -> "progress"
            FindingKind.SKILL, FindingKind.MISSED_DAY -> "train"
            FindingKind.STREAK -> "awards"
        }
}

/** One lift's line: its estimated max over time and the change from first to last. */
data class LiftLine(val name: String, val series: List<Double>, val changeKg: Double)

object Insights {

    private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    /**
     * Days in [span] ending today, never before the first thing ever logged. The week is this
     * calendar week, Monday to today, the same week Train, Home and the streak count.
     */
    private fun window(input: InsightInput, span: Span): LongRange {
        val first = listOfNotNull(
            input.trainedDays.minOrNull(),
            input.proteinByDay.keys.minOrNull(),
            input.bodyFat.firstOrNull()?.first,
        ).minOrNull() ?: input.today
        val from = if (span == Span.WEEK) monday(input.today) else input.today - span.days + 1
        val start = max(from, min(first, input.today))
        return start..input.today
    }

    /** The Monday of [day]'s week. Epoch day 0 was a Thursday. */
    private fun monday(day: Long): Long = day - ((day % 7 + 7 + 3) % 7)

    fun report(input: InsightInput, span: Span): Report {
        val range = window(input, span)
        val days = (range.last - range.first + 1).toInt()
        val sessions = input.trainedDays.count { it in range }
        // This week is judged against the whole week's plan: "2 of 3" on a Wednesday, as Train shows.
        val planned = if (span == Span.WEEK) max(1, input.plannedPerWeek) else max(1, (input.plannedPerWeek * days / 7.0).roundToInt())
        val target = input.proteinTarget
        val logged = input.proteinByDay.filterKeys { it in range }
        val proteinDays = if (target == null) 0 else logged.count { (_, g) -> g >= target * 0.9 }
        val bf = input.bodyFat.filter { it.first in range }
        val bfChange = if (bf.size >= 2) bf.last().second - bf.first().second else null
        val ln = input.lean.filter { it.first in range }
        val leanChange = if (ln.size >= 2) ln.last().second - ln.first().second else null

        val training = min(1.0, sessions / planned.toDouble())
        val fuel = if (target == null) training else proteinDays / days.toDouble()
        val logging = logged.size / days.toDouble()
        val score = (training * 60 + fuel * 25 + logging * 15).roundToInt().coerceIn(0, 100)

        val headline = when {
            span == Span.ALL && bfChange != null && leanChange != null && bfChange < 0 && leanChange > 0 ->
                "${weeks(days)} weeks in: body fat down ${one(-bfChange)}%, muscle up ${one(leanChange)} kg."
            span == Span.ALL && bfChange != null && bfChange < 0 ->
                "${weeks(days)} weeks in: body fat down ${one(-bfChange)}%."
            sessions >= planned && target != null && proteinDays >= days * 0.7 ->
                "Every session done and protein on target $proteinDays of $days days."
            sessions >= planned -> "Every planned session done. That is how bodies change."
            bfChange != null && bfChange < -0.2 && (leanChange ?: 0.0) >= -0.1 ->
                "Body fat down ${one(-bfChange)}% with muscle held."
            sessions == 0 -> "A fresh start. One session gets the week moving."
            else -> "$sessions of $planned sessions done. One more lifts the week."
        }
        return Report(score, headline, sessions, planned, proteinDays, logged.size, days, bfChange, leanChange)
    }

    fun forecast(input: InsightInput): Forecast? {
        val current = input.bodyFat.lastOrNull()?.second ?: return null
        val target = input.targetBodyFat ?: return null
        // No pace yet (the trend cannot tell one from noise): the goal stands, with no date.
        val rate = input.bodyFatPerWeek ?: 0.0
        val toGo = current - target
        val reach = when {
            abs(toGo) < 0.1 -> input.today
            toGo > 0 && rate < -0.02 -> input.today + (toGo / -rate * 7).roundToInt()
            toGo < 0 && rate > 0.02 -> input.today + (-toGo / rate * 7).roundToInt()
            else -> null
        }?.takeIf { it - input.today <= 730 }
        return Forecast(current, target, rate, reach)
    }

    /**
     * The last [weeks] calendar weeks, oldest first, each Monday to Sunday: trained or not. The
     * days of this week still to come are not trained yet.
     */
    fun consistency(input: InsightInput, weeks: Int = 12): List<List<Boolean>> {
        val start = gridStart(input.today, weeks)
        return (0 until weeks).map { w -> (0 until 7).map { d -> (start + w * 7 + d).let { it <= input.today && it in input.trainedDays } } }
    }

    private fun gridStart(today: Long, weeks: Int) = monday(today) - (weeks - 1) * 7L

    /** Share of planned sessions done over the last [weeks] calendar weeks. */
    fun consistencyPercent(input: InsightInput, weeks: Int = 12): Int {
        val start = gridStart(input.today, weeks)
        val first = input.trainedDays.minOrNull() ?: return 0
        val from = max(start, first)
        val days = (input.today - from + 1).coerceAtLeast(1)
        val planned = max(1.0, input.plannedPerWeek * days / 7.0)
        val done = input.trainedDays.count { it in from..input.today }
        return min(100, (done / planned * 100).roundToInt())
    }

    fun lifts(input: InsightInput, limit: Int = 3): List<LiftLine> =
        input.lifts.filterValues { it.size >= 2 }
            .map { (name, s) -> LiftLine(name, s.map { it.second }, s.last().second - s.first().second) }
            .sortedByDescending { it.series.size }
            .take(limit)

    fun findings(input: InsightInput, usualDays: Set<Int> = emptySet(), planSince: Long? = null): List<Finding> {
        val out = mutableListOf<Finding>()

        // Protein: weeks with five good days against the rest, by lean mass change.
        val target = input.proteinTarget
        if (target != null && input.lean.size >= 3) {
            val weeks = input.lean.zipWithNext().map { (a, b) ->
                // From one reading up to the day before the next: the day they share counts once.
                val good = input.proteinByDay.count { (d, g) -> d >= a.first && d < b.first && g >= target * 0.9 }
                good to (b.second - a.second)
            }
            val high = weeks.filter { it.first >= 5 }.map { it.second }
            if (high.isNotEmpty() && high.average() > 0.05) {
                out += Finding(
                    FindingKind.PROTEIN,
                    "Protein makes the difference for you",
                    "In weeks you hit protein 5 days or more, your muscle grew ${one(high.average())} kg on average.",
                )
            }
        }

        input.climbs.firstOrNull()?.let { (from, to) ->
            out += Finding(FindingKind.SKILL, "$to unlocked", "You topped $from twice, so the next step came in.")
        }

        lifts(input, 5).filter { it.changeKg >= 2.5 }.maxByOrNull { it.changeKg }?.let { l ->
            out += Finding(FindingKind.STRENGTH, "${l.name} is climbing", "Estimated max up ${one(l.changeKg)} kg since you started logging it.")
        }
        lifts(input, 5).firstOrNull { l -> l.series.size >= 4 && l.series.takeLast(3).all { it <= l.series[l.series.size - 4] } }?.let { l ->
            out += Finding(FindingKind.STALL, "${l.name} has stalled", "Three sessions without a new best. Swap the rep range for two weeks.")
        }

        // The weekday most often missed, among the days the user usually trains. Only weeks that
        // had a plan count: someone who joined yesterday has missed nothing.
        val from = listOfNotNull(planSince, input.trainedDays.minOrNull()).minOrNull()
        if (usualDays.isNotEmpty() && from != null) {
            val gone = usualDays.associateWith { wd ->
                (0..5).map { lastWeekday(input.today, wd) - it * 7 }.filter { it >= from }
            }
            gone.mapValues { (_, days) -> days.count { it !in input.trainedDays } }
                .maxByOrNull { it.value }?.takeIf { it.value >= 3 }?.let { (wd, n) ->
                    out += Finding(
                        FindingKind.MISSED_DAY,
                        "${DAY_NAMES[wd]} is your most missed day",
                        "Missed $n of the last ${gone.getValue(wd).size}. Move it to a day that suits you better.",
                    )
                }
        }

        val streak = streakWeeks(input)
        if (streak >= 3) {
            out += Finding(FindingKind.STREAK, "$streak weeks in a row", "Every week on plan since then. Keep the chain going.")
        }
        return out
    }

    /** Weeks in a row with at least the planned sessions: [com.squeeze.core.coach.Achievements.currentWeekStreak]. */
    fun streakWeeks(input: InsightInput): Int =
        com.squeeze.core.coach.Achievements.currentWeekStreak(input.trainedDays, input.today, input.plannedPerWeek)

    /** The most recent [weekday] (0 = Monday) strictly before today. Epoch day 0 was a Thursday. */
    private fun lastWeekday(today: Long, weekday: Int): Long {
        val todayWd = ((today + 3) % 7).toInt()
        var back = (todayWd - weekday + 7) % 7
        if (back == 0) back = 7
        return today - back
    }

    private fun weeks(days: Int) = max(1, days / 7)

    private fun one(v: Double): String {
        val r = (v * 10).roundToInt() / 10.0
        return if (r % 1.0 == 0.0) r.toInt().toString() else r.toString()
    }
}
