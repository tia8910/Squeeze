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
)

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

/** When the trend reaches the target, if it is heading there at all. */
data class Forecast(val current: Double, val target: Double, val perWeek: Double, val reachDay: Long?)

enum class FindingKind { PROTEIN, STRENGTH, SKILL, MISSED_DAY, STREAK, STALL }

/** Something the log shows that the user would not see on their own. */
data class Finding(val kind: FindingKind, val title: String, val detail: String)

/** One lift's line: its estimated max over time and the change from first to last. */
data class LiftLine(val name: String, val series: List<Double>, val changeKg: Double)

object Insights {

    private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    /** Days in [span] ending today, never before the first thing ever logged. */
    private fun window(input: InsightInput, span: Span): LongRange {
        val first = listOfNotNull(
            input.trainedDays.minOrNull(),
            input.proteinByDay.keys.minOrNull(),
            input.bodyFat.firstOrNull()?.first,
        ).minOrNull() ?: input.today
        val start = max(input.today - span.days + 1, min(first, input.today))
        return start..input.today
    }

    fun report(input: InsightInput, span: Span): Report {
        val range = window(input, span)
        val days = (range.last - range.first + 1).toInt()
        val sessions = input.trainedDays.count { it in range }
        val planned = max(1, (input.plannedPerWeek * days / 7.0).roundToInt())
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
        val rate = input.bodyFatPerWeek ?: return null
        val toGo = current - target
        val reach = when {
            abs(toGo) < 0.1 -> input.today
            toGo > 0 && rate < -0.02 -> input.today + (toGo / -rate * 7).roundToInt()
            toGo < 0 && rate > 0.02 -> input.today + (-toGo / rate * 7).roundToInt()
            else -> null
        }?.takeIf { it - input.today <= 730 }
        return Forecast(current, target, rate, reach)
    }

    /** The last [weeks] weeks, oldest first, each a list of seven days: trained or not. */
    fun consistency(input: InsightInput, weeks: Int = 12): List<List<Boolean>> {
        val start = input.today - weeks * 7 + 1
        return (0 until weeks).map { w -> (0 until 7).map { d -> (start + w * 7 + d) in input.trainedDays } }
    }

    /** Share of planned sessions done over the last [weeks] weeks. */
    fun consistencyPercent(input: InsightInput, weeks: Int = 12): Int {
        val start = input.today - weeks * 7 + 1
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

    fun findings(input: InsightInput, usualDays: Set<Int> = emptySet()): List<Finding> {
        val out = mutableListOf<Finding>()

        // Protein: weeks with five good days against the rest, by lean mass change.
        val target = input.proteinTarget
        if (target != null && input.lean.size >= 3) {
            val weeks = input.lean.zipWithNext().map { (a, b) ->
                val good = input.proteinByDay.count { (d, g) -> d in a.first..b.first && g >= target * 0.9 }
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

        // The weekday most often missed, among the days the user usually trains.
        if (usualDays.isNotEmpty()) {
            val missed = usualDays.associateWith { wd ->
                (1..6).count { w ->
                    val day = lastWeekday(input.today, wd) - (w - 1) * 7
                    day !in input.trainedDays
                }
            }
            missed.maxByOrNull { it.value }?.takeIf { it.value >= 3 }?.let { (wd, n) ->
                out += Finding(
                    FindingKind.MISSED_DAY,
                    "${DAY_NAMES[wd]} is your most missed day",
                    "Missed $n of the last 6. Move it to a day that suits you better.",
                )
            }
        }

        val streak = streakWeeks(input)
        if (streak >= 3) {
            out += Finding(FindingKind.STREAK, "$streak weeks in a row", "Every week on plan since then. Keep the chain going.")
        }
        return out
    }

    /** Weeks in a row, ending last week, with at least the planned sessions. */
    fun streakWeeks(input: InsightInput): Int {
        var n = 0
        var end = input.today - 7
        while (n < 104) {
            val done = input.trainedDays.count { it in (end - 6)..end }
            if (done < max(1, input.plannedPerWeek)) break
            n++
            end -= 7
        }
        return n
    }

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
