package com.squeeze.core.insights

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/** What may be making the user stronger. */
enum class CauseKind(val label: String) {
    WEEKDAY("Weekday"), REST("Rest"), PROTEIN("Protein"), SLEEP("Sleep"), WATER("Water"), FLEX("Flexibility")
}

enum class CauseState { FOUND, NO_DIFFERENCE, WAITING }

/**
 * One line of the map.
 *
 * @param lead how much stronger, as a share, when [state] is found; 0 otherwise
 * @param daysLeft training days still needed before it can be judged; 0 once it can
 * @param open where the user can act on it, or keep the log it waits for
 */
data class Cause(
    val kind: CauseKind,
    val state: CauseState,
    val lead: Double,
    val title: String,
    val detail: String,
    val basis: String?,
    val open: String,
    val sure: Sure? = null,
    val daysLeft: Int = 0,
)

/** Two weeks of trying one thing, started on [start]. */
data class Trial(val kind: CauseKind, val start: Long)

enum class Verdict { WORKED, NO_DIFFERENCE, TOO_FEW }

/**
 * Where a trial stands.
 *
 * @param days each of its days so far: done, or not
 * @param verdict once the two weeks are over; [change] is the strength gained in them, as a share
 */
data class TrialState(val day: Int, val days: List<Boolean>, val verdict: Verdict?, val change: Double, val sessions: Int)

/** Something to try that the user would not think of, and the reason in their own log. */
data class Idea(val key: String, val title: String, val why: String, val open: String)

/** A number of today beside the same one eight weeks ago. */
data class ThenNow(val label: String, val then: String, val now: String, val better: Boolean?)

/** Reads what makes this user stronger, helps them test it, and thinks of things to try. */
object StrengthMap {
    const val TRIAL_DAYS = 14
    private const val TRIAL_SESSIONS = 3
    private const val WEEKS_BACK = 56

    /** The six causes, always in the same order, whatever is known about each. */
    fun causes(input: InsightInput): List<Cause> {
        val form = Analyst.form(input)
        val days = form.keys.sorted()
        return listOf(weekday(form, days), rest(form, days, input), protein(form, days, input), sleep(form, days, input), water(form, days, input), flex(form, days, input))
    }

    private class Row(val day: Long, val group: Int)

    /** Tests [rows] and turns the answer into a cause; [found] writes the words for the group that stood out. */
    private fun judge(
        kind: CauseKind, form: Map<Long, Double>, rows: List<Row>, only: Int?, open: String,
        waiting: Pair<String, String>, none: Pair<String, String>, found: (Int, String) -> Pair<String, String>,
    ): Cause {
        val counts = rows.groupingBy { it.group }.eachCount()
        val testable = counts.any { (g, n) -> (only == null || g == only) && n >= Analyst.PER_GROUP && rows.size - n >= Analyst.PER_GROUP }
        if (rows.size < Analyst.DAYS || !testable) {
            val most = counts.values.maxOrNull() ?: 0
            // The rarer side still needs its days, however long the log is.
            val other = if (only != null) counts[only] ?: 0 else rows.size - most
            val left = maxOf(Analyst.DAYS - rows.size, Analyst.PER_GROUP - minOf(other, rows.size - other), 1)
            return Cause(kind, CauseState.WAITING, 0.0, waiting.first, waiting.second, null, open, daysLeft = left)
        }
        val basis = "From ${rows.size} training days"
        val best = Analyst.standsOut(DoubleArray(rows.size) { form.getValue(rows[it].day) }, IntArray(rows.size) { rows[it].group }, only)
            ?: return Cause(kind, CauseState.NO_DIFFERENCE, 0.0, none.first, none.second, basis, open)
        val (title, detail) = found(best.group, Analyst.share(best.lead))
        return Cause(kind, CauseState.FOUND, best.lead, title, detail, basis, open, best.sure)
    }

    private fun weekday(form: Map<Long, Double>, days: List<Long>) = judge(
        CauseKind.WEEKDAY, form, days.map { Row(it, Analyst.weekday(it)) }, null, "train",
        "Your best weekday is still hidden" to "Log your sets with their weight, and the day you are strongest on shows here.",
        "No weekday is better than another" to "You are as strong on one day as on the next. Train on the days that suit your life.",
    ) { g, lead -> "${Analyst.NAMES[g]} are your strongest days" to "You lift about $lead% more than on other days. Put your hardest session there." }

    private fun rest(form: Map<Long, Double>, days: List<Long>, input: InsightInput): Cause {
        val trained = input.trainedDays.sorted()
        val rows = days.mapNotNull { day ->
            val before = trained.lastOrNull { it < day } ?: return@mapNotNull null
            (day - before - 1).toInt().takeIf { it <= 6 }?.let { Row(day, minOf(it, 3)) }
        }
        return judge(
            CauseKind.REST, form, rows, null, "train",
            "Your best rest is still hidden" to "Log sessions with different gaps between them, and the best one shows here.",
            "Rest days do not change your lifts" to "One day off or three, you come back the same. Plan your week as you like.",
        ) { g, lead ->
            when (g) {
                0 -> "Back to back days suit you"
                1 -> "You're strongest after one rest day"
                2 -> "You're strongest after two rest days"
                else -> "You're strongest after three rest days or more"
            } to "About $lead% more than with any other gap. Plan your big lifts around it."
        }
    }

    private fun protein(form: Map<Long, Double>, days: List<Long>, input: InsightInput): Cause {
        val target = input.proteinTarget
        val rows = if (target == null) emptyList() else days.mapNotNull { day ->
            val a = input.proteinByDay[day - 1] ?: return@mapNotNull null
            val b = input.proteinByDay[day - 2] ?: return@mapNotNull null
            Row(day, if (a + b >= target * 1.8) 1 else 0)
        }
        return judge(
            CauseKind.PROTEIN, form, rows, 1, "fuel",
            "Protein is waiting for your meals" to "Log what you eat on the two days before a session, and its effect on your lifts shows here.",
            "Protein does not show in your lifts yet" to "No clear difference between full days and short ones. It still builds muscle over months, so keep it up.",
        ) { _, lead -> "Protein shows up in your lifts" to "After two days on target you lift about $lead% more than after two days short." }
    }

    private fun sleep(form: Map<Long, Double>, days: List<Long>, input: InsightInput): Cause {
        val nights = days.mapNotNull { d -> input.sleepByDay[d]?.let { d to it } }
        // Good nights against the rest, or short ones against the rest: whichever splits them more evenly.
        val well = nights.count { it.second == Sleep.WELL }
        val short = nights.count { it.second == Sleep.SHORT }
        val byShort = minOf(short, nights.size - short) > minOf(well, nights.size - well)
        val rows = nights.map { (d, s) -> Row(d, if (if (byShort) s != Sleep.SHORT else s == Sleep.WELL) 1 else 0) }
        return judge(
            CauseKind.SLEEP, form, rows, 1, "insights",
            "Sleep is still a mystery" to "Answer the morning question below, and this shows whether your nights change your strength.",
            "Your nights do not change your lifts" to "You lift the same after a good night and a short one. Sleep still matters for the rest of you.",
        ) { _, lead ->
            if (byShort) "Short nights cost you weight" to "You lift about $lead% more when the night was not too short. Go lighter after a bad one."
            else "Good sleep lifts more" to "After a good night you lift about $lead% more. Put your hardest session after one."
        }
    }

    private fun water(form: Map<Long, Double>, days: List<Long>, input: InsightInput): Cause {
        // Against the user's own middle day; a day with nothing logged is unknown, not dry.
        val logged = days.mapNotNull { d -> input.waterByDay[d - 1]?.takeIf { it > 0 }?.let { d to it } }
        val usual = logged.map { it.second }.sorted().let { if (it.isEmpty()) 0 else it[(it.size - 1) / 2] }
        return judge(
            CauseKind.WATER, form, logged.map { (d, ml) -> Row(d, if (ml > usual) 1 else 0) }, 1, "fuel",
            "Water is waiting for your glasses" to "Tap your glasses in Fuel on the day before a session, and its effect shows here.",
            "Water makes no difference to your lifts" to "Days with more and days with less end the same. Drink when you are thirsty and put your effort elsewhere.",
        ) { _, lead -> "Water shows up in your lifts" to "After a day of drinking more than usual you lift about $lead% more." }
    }

    private fun flex(form: Map<Long, Double>, days: List<Long>, input: InsightInput): Cause {
        val first = input.flexDays.minOrNull()
        val rows = if (first == null) emptyList() else days.filter { it > first - 14 }.map { d -> Row(d, if ((1L..2L).any { d - it in input.flexDays }) 1 else 0) }
        return judge(
            CauseKind.FLEX, form, rows, 1, "flex",
            "Flexibility is waiting for you" to "Do a flexibility session the day before you lift now and then, and its effect shows here.",
            "Flexibility does not change your lifts" to "Your weights are the same with it and without. Keep it for how you move, not for how much you lift.",
        ) { _, lead -> "Flexibility helps you lift" to "Within two days of a flexibility session you lift about $lead% more." }
    }

    /** Whether [day] was a day of doing what [trial] tries; what is not known counts as not done. */
    private fun kept(input: InsightInput, trial: Trial, day: Long): Boolean = when (trial.kind) {
        CauseKind.WEEKDAY, CauseKind.REST -> day in input.trainedDays
        CauseKind.PROTEIN -> input.proteinTarget?.let { t -> (input.proteinByDay[day] ?: 0) >= t * .9 } ?: false
        CauseKind.SLEEP -> input.sleepByDay[day] == Sleep.WELL
        CauseKind.WATER -> {
            val before = input.waterByDay.filterKeys { it < trial.start }.values.filter { it > 0 }.sorted()
            (input.waterByDay[day] ?: 0) > (if (before.isEmpty()) 1_500 else before[(before.size - 1) / 2])
        }
        CauseKind.FLEX -> day in input.flexDays
    }

    /**
     * Two weeks against the four before them, each session on how strong it was for the user's own
     * trend. A difference that shuffled days often reach is called no difference.
     */
    fun trial(input: InsightInput, trial: Trial): TrialState {
        val end = trial.start + TRIAL_DAYS
        val day = (input.today - trial.start).toInt().coerceIn(0, TRIAL_DAYS)
        val days = (0 until minOf(TRIAL_DAYS, day + 1)).map { kept(input, trial, trial.start + it) }
        val form = Analyst.form(input)
        val during = form.filterKeys { it >= trial.start && it < end }.values.toList()
        if (day < TRIAL_DAYS) return TrialState(day, days, null, 0.0, during.size)
        val before = form.filterKeys { it >= trial.start - 28 && it < trial.start }.values.toList()
        if (during.size < TRIAL_SESSIONS || before.size < TRIAL_SESSIONS) return TrialState(day, days, Verdict.TOO_FEW, 0.0, during.size)
        val change = during.average() - before.average()
        val all = (during + before).toDoubleArray()
        val random = Random(all.size * 7919 + 5)
        var asGood = 0
        repeat(1_000) {
            all.shuffle(random)
            var a = 0.0
            for (i in during.indices) a += all[i]
            val b = all.sum() - a
            if (a / during.size - b / before.size >= change) asGood++
        }
        val worked = change >= Analyst.WORTH && asGood <= 100
        return TrialState(day, days, if (worked) Verdict.WORKED else Verdict.NO_DIFFERENCE, change, during.size)
    }

    /** Things to try, the best reasons first. There is always at least one. */
    fun ideas(input: InsightInput): List<Idea> {
        val out = ArrayList<Idea>()
        fun name(full: String) = full.substringAfter(": ")
        val live = input.lifts.filterValues { s -> s.size >= 5 && input.today - s.last().first <= 21 }

        // Stuck: the last four sessions never beat what came before them.
        live.filterValues { s -> s.takeLast(4).maxOf { it.second } <= s.dropLast(4).maxOf { it.second } * 1.002 }
            .maxByOrNull { it.value.size }?.let { (n, s) ->
                val less = max(2.5, (s.last().second * .1 / 2.5).roundToInt() * 2.5)
                out += Idea("lighter", "Leave ${number(less)} kg on the floor", "${name(n)} has not moved for 4 sessions. Two weeks lighter with slower reps, then go back to your weight.", "train")
            }
        // The one that grows slowest, when the others do grow.
        val pace = live.filterValues { it.size >= 8 }.mapValues { (_, s) -> s.takeLast(4).map { it.second }.average() / s.dropLast(4).takeLast(4).map { it.second }.average() - 1 }
        if (pace.size >= 3) {
            val slow = pace.minBy { it.value }
            if (slow.value < .01 && pace.values.max() > slow.value + .02) {
                out += Idea("first", "Start your session from its end", "${name(slow.key)} grows slowest of all your lifts. Do it first for two weeks, while you are fresh.", "train")
            }
        }
        val monday = input.today - Analyst.weekday(input.today)
        val firstDay = input.trainedDays.minOrNull() ?: input.today
        val weeks = minOf(6L, (monday - firstDay) / 7).toInt()
        if (weeks >= 4 && input.usualDays.isNotEmpty()) {
            fun came(d: Int) = (1..weeks).count { monday - 7L * it + d in input.trainedDays }
            val missed = input.usualDays.minBy(::came)
            val free = (0..6).filter { it !in input.usualDays }.maxByOrNull(::came)
            if (came(missed) <= weeks / 2 && free != null) {
                out += Idea(
                    "swap", "Move your ${DAYS[missed]} session to ${DAYS[free]}",
                    if (came(free) > came(missed)) "You missed ${DAYS[missed]} in ${weeks - came(missed)} of the last $weeks weeks, and trained more often on ${DAYS[free]}."
                    else "You missed ${DAYS[missed]} in ${weeks - came(missed)} of the last $weeks weeks. A day that keeps failing is the wrong day.",
                    "train",
                )
            }
        }
        // Six weeks of real work with no easy one among them.
        val sets = (0..5).map { w -> (0..6).sumOf { input.setsByDay[input.today - 7L * w - it] ?: 0 } }
        if (sets.min() >= 20 && sets.min() > sets.average() * .7) {
            out += Idea("easy", "Take an easy week on purpose", "Six full weeks in a row, about ${sets.average().roundToInt()} sets each. Half the sets for one week, then come back stronger.", "train")
        }
        // The first weeks of the log: the same session again shows how far they came.
        input.setsByDay.filter { it.key <= input.today - WEEKS_BACK && it.value >= 6 }.keys.minOrNull()?.let { d ->
            out += Idea("again", "Repeat a session from ${(input.today - d) / 7} weeks ago", "Same exercises, same weights. What was hard then will tell you more than any chart.", "progress")
        }
        val planned = max(1, input.plannedPerWeek)
        val lately = input.trainedDays.count { it > input.today - 28 }
        if (weeks >= 4 && lately < planned * 4 * .8) {
            out += Idea("short", "Do a 20 minute session", "You did $lately of ${planned * 4} sessions in four weeks. When time is short, two exercises beat a session you skip.", "train")
        }
        input.proteinTarget?.let { t ->
            val recent = input.proteinByDay.filterKeys { it > input.today - 28 }
            if (recent.size >= 10 && recent.count { it.value < t * .9 } * 2 > recent.size) {
                out += Idea("breakfast", "Eat dinner's protein at breakfast", "You ended short on ${recent.count { it.value < t * .9 }} of ${recent.size} logged days. Starting high is easier than catching up at night.", "fuel")
            }
        }
        out += Idea("slow", "Lower every rep for three seconds", "Keep your weight and slow the way down for one session. Light weights get heavy, and your form shows itself.", "train")
        out += Idea("film", "Film your last set, not your first", "Form breaks when you are tired. The last set shows what the first one hides.", "form")
        return out
    }

    /** The user against themselves eight weeks ago. Empty until the log goes back that far. */
    fun thenNow(input: InsightInput): List<ThenNow> {
        val first = listOfNotNull(input.trainedDays.minOrNull(), input.proteinByDay.keys.minOrNull()).minOrNull() ?: return emptyList()
        if (input.today - first < WEEKS_BACK + 14) return emptyList()
        val then = input.today - WEEKS_BACK
        val lift = input.lifts.mapNotNull { (n, s) ->
            val a = s.filter { it.first in then - 14..then + 14 }.maxOfOrNull { it.second } ?: return@mapNotNull null
            val b = s.filter { it.first > input.today - 28 }.maxOfOrNull { it.second } ?: return@mapNotNull null
            Triple(n.substringAfter(": "), a, b) to s.size
        }.maxByOrNull { it.second }?.first
        val old = (then - 27)..then
        val now = (input.today - 27)..input.today
        fun protein(range: LongRange) = input.proteinTarget?.let { t -> input.proteinByDay.count { it.key in range && it.value >= t * .9 } } ?: 0
        return listOfNotNull(
            lift?.let { (n, a, b) -> ThenNow(n, "${a.roundToInt()} kg", "${b.roundToInt()} kg", sign(b - a, .5)) },
            if (first <= old.first) row("Sessions in four weeks", input.trainedDays.count { it in old }, input.trainedDays.count { it in now }) else null,
            if (first <= old.first) row("Protein days", protein(old), protein(now)) else null,
            input.bodyFat.let { bf ->
                val a = bf.lastOrNull { it.first <= then } ?: return@let null
                val b = bf.last()
                // Down is better only for someone whose goal is down.
                val good = input.targetBodyFat?.let { t -> sign((a.second - b.second) * (if (t <= a.second) 1 else -1), .2) }
                if (then - a.first > 28 || b.first <= then) null else ThenNow("Body fat", "${number(a.second)}%", "${number(b.second)}%", good)
            },
        )
    }

    private fun row(label: String, a: Int, b: Int) = if (a == 0 && b == 0) null else ThenNow(label, "$a", "$b", sign((b - a).toDouble(), .5))
    private fun sign(v: Double, least: Double): Boolean? = if (v >= least) true else if (v <= -least) false else null
    private fun number(v: Double): String = ((v * 10).roundToInt() / 10.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }

    private val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
}
