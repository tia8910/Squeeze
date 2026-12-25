package com.squeeze.core.insights

import com.squeeze.core.workout.StrengthLine
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/** How sure the analyst is that a pattern is real and not luck. */
enum class Sure(val label: String) { STRONG("Clear pattern"), LIKELY("Likely") }

enum class DiscoveryKind { BEST_DAY, BEST_REST, PROTEIN_LIFTS, MILESTONE, LOAD_JUMP, LEVER }

/**
 * Something the numbers show, with what it rests on.
 *
 * @param basis what was compared, so the user can judge it: "From 34 training days"
 * @param open where acting on it leads; see [com.squeeze.core.link.AppLinks]
 */
data class Discovery(
    val kind: DiscoveryKind,
    val title: String,
    val detail: String,
    val basis: String,
    val open: String,
    val sure: Sure? = null,
)

/**
 * The chance of finishing this week's plan.
 *
 * @param percent as things stand; [ifToday] once today is trained too, null when it already is
 */
data class WeekOdds(val percent: Int, val ifToday: Int?, val done: Int, val planned: Int)

/** One number over the last four weeks against the four before. */
data class Change(val label: String, val now: String, val before: String, val better: Boolean?)

/**
 * Looks for patterns in the user's own log and says only what holds up.
 *
 * Each pattern compares groups of training days, on how strong the user was against their own
 * trend, so getting stronger over time is not mistaken for a good weekday. Whether a difference
 * is more than luck is tested by shuffling the days a couple of thousand times and counting how
 * often chance does as well. The best of several groups is tested against the best of the
 * shuffled ones, so looking at seven weekdays does not turn one up by accident.
 */
object Analyst {
    private const val SHUFFLES = 2_000
    private const val LIFT_SESSIONS = 6
    internal const val DAYS = 14
    internal const val PER_GROUP = 4

    /** A difference smaller than this, as a share of strength, is not worth planning around. */
    internal const val WORTH = 0.012
    internal val NAMES = listOf("Mondays", "Tuesdays", "Wednesdays", "Thursdays", "Fridays", "Saturdays", "Sundays")

    fun discoveries(input: InsightInput): List<Discovery> {
        val form = form(input)
        return listOfNotNull(loadJump(input), lever(input), bestDay(form), bestRest(form, input), protein(form, input), milestone(input))
    }

    /** How far each training day was above or below the user's own trend, as a share of strength. */
    internal fun form(input: InsightInput): Map<Long, Double> {
        val byDay = mutableMapOf<Long, MutableList<Double>>()
        for (series in input.lifts.values) {
            if (series.size < LIFT_SESSIONS) continue
            val recent = series.takeLast(60)
            val x0 = recent.first().first
            val n = recent.size
            val mx = recent.sumOf { (it.first - x0).toDouble() } / n
            val my = recent.sumOf { it.second } / n
            val sxx = recent.sumOf { (it.first - x0 - mx).let { d -> d * d } }
            val slope = if (sxx == 0.0) 0.0 else recent.sumOf { (it.first - x0 - mx) * (it.second - my) } / sxx
            for ((day, v) in recent) {
                val fit = my + slope * (day - x0 - mx)
                // A share far off the line is a different exercise under the same name, or a typo.
                if (fit > 0) ((v - fit) / fit).takeIf { abs(it) < 0.3 }?.let { byDay.getOrPut(day) { mutableListOf() } += it }
            }
        }
        return byDay.mapValues { it.value.average() }
    }

    internal class Best(val group: Int, val lead: Double, val sure: Sure)

    /** The group that stands out most above the rest, when chance would seldom do as well. */
    internal fun standsOut(values: DoubleArray, groups: IntArray, only: Int? = null): Best? {
        if (values.size < DAYS) return null
        val kinds = groups.distinct().filter { g -> groups.count { it == g }.let { it >= PER_GROUP && it <= values.size - PER_GROUP } }
            .filter { only == null || it == only }
        if (kinds.isEmpty()) return null
        fun lead(v: DoubleArray, g: Int): Double {
            var a = 0.0; var na = 0; var b = 0.0
            for (i in v.indices) if (groups[i] == g) { a += v[i]; na++ } else b += v[i]
            return a / na - b / (v.size - na)
        }
        val best = kinds.maxBy { lead(values, it) }
        val found = lead(values, best)
        if (found < WORTH) return null
        val shuffled = values.copyOf()
        val random = Random(values.size * 7919 + 17)
        var asGood = 0
        repeat(SHUFFLES) {
            shuffled.shuffle(random)
            if (kinds.maxOf { lead(shuffled, it) } >= found) asGood++
        }
        val p = (asGood + 1.0) / (SHUFFLES + 1)
        return when {
            p < 0.01 -> Best(best, found, Sure.STRONG)
            p < 0.05 -> Best(best, found, Sure.LIKELY)
            else -> null
        }
    }

    private fun bestDay(form: Map<Long, Double>): Discovery? {
        val days = form.keys.sorted()
        val best = standsOut(DoubleArray(days.size) { form.getValue(days[it]) }, IntArray(days.size) { weekday(days[it]) }) ?: return null
        val name = NAMES[best.group]
        return Discovery(
            DiscoveryKind.BEST_DAY, "$name are your strongest days",
            "You lift about ${share(best.lead)}% more than on other days. Put your hardest session there.",
            "From ${days.size} training days", "train", best.sure,
        )
    }

    private fun bestRest(form: Map<Long, Double>, input: InsightInput): Discovery? {
        val trained = input.trainedDays.sorted()
        val rows = form.keys.sorted().mapNotNull { day ->
            val before = trained.lastOrNull { it < day } ?: return@mapNotNull null
            // Days fully off since the last session; a week or more away is a break, not a rest.
            (day - before - 1).toInt().takeIf { it <= 6 }?.let { day to minOf(it, 3) }
        }
        val best = standsOut(DoubleArray(rows.size) { form.getValue(rows[it].first) }, IntArray(rows.size) { rows[it].second }) ?: return null
        val rest = when (best.group) {
            0 -> "training the day after a session"
            1 -> "one rest day"
            2 -> "two rest days"
            else -> "three rest days or more"
        }
        return Discovery(
            DiscoveryKind.BEST_REST, if (best.group == 0) "Back to back days suit you" else "You're strongest after $rest",
            "About ${share(best.lead)}% more than with any other gap. Plan your big lifts around it.",
            "From ${rows.size} training days", "train", best.sure,
        )
    }

    private fun protein(form: Map<Long, Double>, input: InsightInput): Discovery? {
        val target = input.proteinTarget ?: return null
        val rows = form.keys.sorted().mapNotNull { day ->
            // Two days before, both logged: an unlogged day is unknown, not low.
            val a = input.proteinByDay[day - 1] ?: return@mapNotNull null
            val b = input.proteinByDay[day - 2] ?: return@mapNotNull null
            day to if (a + b >= target * 1.8) 1 else 0
        }
        val best = standsOut(DoubleArray(rows.size) { form.getValue(rows[it].first) }, IntArray(rows.size) { rows[it].second }, only = 1) ?: return null
        return Discovery(
            DiscoveryKind.PROTEIN_LIFTS, "Protein shows up in your lifts",
            "After two days on target you lift about ${share(best.lead)}% more than after two days short.",
            "From ${rows.size} training days with food logged", "fuel", best.sure,
        )
    }

    /** The next round number on the lift that will reach one soonest. */
    private fun milestone(input: InsightInput): Discovery? {
        class Next(val name: String, val kg: Int, val days: Int, val sessions: Int)
        val next = input.lifts.mapNotNull { (name, series) ->
            val line = StrengthLine.of(series.map { it.second }) ?: return@mapNotNull null
            val gain = line.rate * line.now
            if (gain <= 0.05 || input.today - series.last().first > 21) return@mapNotNull null
            val step = if (line.now >= 60) 10 else 5
            val goal = (ceil((line.now + 0.01) / step) * step).toInt()
            val recent = series.takeLast(6)
            val gap = (recent.last().first - recent.first().first).toDouble() / (recent.size - 1)
            // Gains slow down, so the road is taken as a quarter longer than the line says.
            val sessions = ceil((goal - line.now) / gain * 1.25).toInt()
            val days = (sessions * gap).roundToInt()
            if (goal <= series.maxOf { it.second } || days !in 1..90) null else Next(name.substringAfter(": "), goal, days, line.values.size)
        }.minByOrNull { it.days } ?: return null
        val weeks = (next.days / 7.0).roundToInt()
        val by = if (weeks <= 1) "in about a week" else "in about $weeks weeks"
        return Discovery(
            DiscoveryKind.MILESTONE, "${next.name}: ${next.kg} kg $by",
            "That is your estimated best single if your last ${next.sessions} sessions keep going like this.",
            "From your last ${next.sessions} sessions of it", "progress",
        )
    }

    /** Far more work than usual, all at once: worth a word before it becomes a sore joint. */
    private fun loadJump(input: InsightInput): Discovery? {
        fun sets(from: Long, until: Long) = (from until until).sumOf { input.setsByDay[it] ?: 0 }
        val now = sets(input.today - 6, input.today + 1)
        val before = (1..4).map { w -> sets(input.today - 6 - 7 * w, input.today + 1 - 7 * w) }
        if (before.count { it > 0 } < 3) return null
        val usual = before.average()
        if (usual < 12 || now < usual * 1.5) return null
        return Discovery(
            DiscoveryKind.LOAD_JUMP, "A big jump this week",
            "$now sets in seven days, against about ${usual.roundToInt()} before. Keep the next session easy, so your joints catch up.",
            "Against your last four weeks", "train",
        )
    }

    /** What costs the user the most points, over the last four weeks. */
    private fun lever(input: InsightInput): Discovery? {
        val first = listOfNotNull(input.trainedDays.minOrNull(), input.proteinByDay.keys.minOrNull()).minOrNull() ?: return null
        if (input.today - first < 28) return null
        val range = (input.today - 28) until input.today
        val planned = input.plannedPerWeek.coerceAtLeast(1) * 4
        val done = input.trainedDays.count { it in range }
        val logged = input.proteinByDay.count { it.key in range }
        val onTarget = input.proteinTarget?.let { t -> input.proteinByDay.count { it.key in range && it.value >= t * 0.9 } }
        val lost = listOfNotNull(
            Triple("sessions", 60.0 * (1 - minOf(1.0, done / planned.toDouble())), 0),
            onTarget?.let { Triple("protein", 25.0 * (1 - it / 28.0), 1) },
        ).maxBy { it.second }
        val points = lost.second.roundToInt()
        if (points < 8) return null
        return if (lost.third == 0) {
            Discovery(
                DiscoveryKind.LEVER, "Sessions move your score most",
                "$done of $planned done in four weeks. Each one you add is worth about ${(60.0 / planned * 4).roundToInt()} points in its week.",
                "From your last four weeks", "train",
            )
        } else {
            Discovery(
                DiscoveryKind.LEVER, "Protein moves your score most",
                if (logged < 14) "On target $onTarget of 28 days, and $logged logged. Log what you eat first, then fix the short days."
                else "On target $onTarget of 28 days. That costs you about $points points.",
                "From your last four weeks", "fuel",
            )
        }
    }

    /**
     * The chance of finishing this week, from how often the user really trains on each weekday
     * left. Null with under four weeks of history or nothing left to finish.
     */
    fun weekOdds(input: InsightInput): WeekOdds? {
        val monday = input.today - weekday(input.today)
        val first = input.trainedDays.minOrNull() ?: return null
        val weeks = minOf(12L, (monday - first) / 7).toInt()
        if (weeks < 4) return null
        val planned = input.plannedPerWeek
        val done = input.trainedDays.count { it in monday..input.today }
        if (planned <= 0) return null
        if (done >= planned) return WeekOdds(100, null, done, planned)
        fun chance(wd: Int): Double {
            val hits = (1..weeks).count { monday - 7L * it + wd in input.trainedDays }
            return (hits + 0.5) / (weeks + 1)
        }
        val today = weekday(input.today)
        val trainedToday = input.today in input.trainedDays
        val after = ((today + 1)..6).map(::chance)
        val withToday = atLeast(after, planned - done - 1)
        val rest = if (trainedToday) atLeast(after, planned - done) else atLeast(listOf(chance(today)) + after, planned - done)
        fun percent(p: Double) = (p * 100).roundToInt().coerceIn(1, 99)
        return WeekOdds(percent(rest), if (trainedToday) null else if (planned - done <= 1) 100 else percent(withToday), done, planned)
    }

    /** The chance that at least [need] of the days come off, each with its own chance. */
    internal fun atLeast(chances: List<Double>, need: Int): Double {
        if (need <= 0) return 1.0
        if (need > chances.size) return 0.0
        var dist = doubleArrayOf(1.0)
        for (p in chances) {
            val next = DoubleArray(dist.size + 1)
            for (k in dist.indices) {
                next[k] += dist[k] * (1 - p)
                next[k + 1] += dist[k] * p
            }
            dist = next
        }
        return (need until dist.size).sumOf { dist[it] }
    }

    /** The last four weeks against the four before. Empty until there are eight to compare. */
    fun changes(input: InsightInput): List<Change> {
        val first = listOfNotNull(input.trainedDays.minOrNull(), input.proteinByDay.keys.minOrNull()).minOrNull() ?: return emptyList()
        if (input.today - first < 55) return emptyList()
        val now = (input.today - 27)..input.today
        val before = (input.today - 55)..(input.today - 28)
        fun row(label: String, a: Int, b: Int) = if (a == 0 && b == 0) null else Change(label, "$a", "$b", if (a == b) null else a > b)
        val lifts = input.lifts.mapNotNull { (_, s) ->
            val a = s.filter { it.first in now }.maxOfOrNull { it.second } ?: return@mapNotNull null
            val b = s.filter { it.first in before }.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: return@mapNotNull null
            a / b - 1
        }
        val strength = lifts.takeIf { it.isNotEmpty() }?.average()?.let { v ->
            val text = (if (v >= 0.0005) "+" else if (v <= -0.0005) "−" else "") + share(abs(v)) + "%"
            Change("Best lifts", text, "", if (abs(v) < 0.005) null else v > 0)
        }
        return listOfNotNull(
            row("Sessions", input.trainedDays.count { it in now }, input.trainedDays.count { it in before }),
            row("Sets", input.setsByDay.filterKeys { it in now }.values.sum(), input.setsByDay.filterKeys { it in before }.values.sum()),
            input.proteinTarget?.let { t ->
                row("Protein days", input.proteinByDay.count { it.key in now && it.value >= t * 0.9 }, input.proteinByDay.count { it.key in before && it.value >= t * 0.9 })
            },
            strength,
        )
    }

    /** Monday 0. Epoch day 0 was a Thursday. */
    internal fun weekday(day: Long): Int = ((day % 7 + 7 + 3) % 7).toInt()

    internal fun share(v: Double): String = ((v * 1000).roundToInt() / 10.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
}
