package com.squeeze.core.brain

import com.squeeze.core.model.Goal
import com.squeeze.core.workout.Coaching
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** How the user said they feel today. */
enum class Feel { GREAT, OKAY, TIRED }

/** One planned meal still to eat today. */
data class MealLeft(val name: String, val foods: List<String>, val proteinG: Int, val calories: Int)

/**
 * Everything the coach weighs, all from the user's own log on this phone. A null or empty field
 * means the app does not know, and the coach then says nothing about it.
 *
 * @param hour the hour now, 0 to 23
 * @param session today's planned session, null on a rest day
 * @param nextSession the next planned session after today, as (day name, title)
 * @param trainedDays every day with a logged workout
 * @param mealsLeft today's planned meals not ticked yet, in the order they are eaten
 * @param bodyFatPerWeek the body fat pace, only once the trend can tell it from noise
 * @param weightPerWeek the weight pace in kg, only once the trend can tell it from noise
 * @param lifts each lift's estimated max per session, oldest first, as (day, kg)
 */
data class BrainFacts(
    val today: Long,
    val hour: Int,
    val goal: Goal,
    val teen: Boolean = false,
    val hasWeek: Boolean = false,
    val session: String? = null,
    val sessionMinutes: Int? = null,
    val nextSession: Pair<String, String>? = null,
    val feel: Feel? = null,
    val trainedDays: Set<Long> = emptySet(),
    val plannedPerWeek: Int = 3,
    val proteinEaten: Int = 0,
    val proteinTarget: Int? = null,
    val caloriesEaten: Int = 0,
    val caloriesTarget: Int? = null,
    val mealsLeft: List<MealLeft> = emptyList(),
    val waterMl: Int = 0,
    val waterTargetMl: Int? = null,
    val daysSinceScan: Long? = null,
    val bodyFat: Double? = null,
    val targetBodyFat: Double? = null,
    val bodyFatPerWeek: Double? = null,
    val weightPerWeek: Double? = null,
    val intendedPerWeek: Double? = null,
    val lifts: Map<String, List<Pair<Long, Double>>> = emptyMap(),
    val weakPoints: List<String> = emptyList(),
    /** The next stop on the road to the goal, in one line. */
    val roadNote: String? = null,
    /** Percent chance of reaching the goal by its date at the present pace. */
    val roadChance: Int? = null,
    /** The sports the user trains. */
    val sports: Set<com.squeeze.core.workout.Discipline> = emptySet(),
    val level: com.squeeze.core.model.TrainingAge = com.squeeze.core.model.TrainingAge.NOVICE,
    val equipment: Set<com.squeeze.core.program.Equipment> = com.squeeze.core.program.Equipment.entries.toSet(),
    /** This week's sessions by weekday, 0 for Monday. A day not in it is a rest day. */
    val week: Map<Int, String> = emptyMap(),
) {
    val trainedToday: Boolean get() = today in trainedDays
}

/** Where a call or an answer leads. */
enum class BrainAction(val label: String) {
    SCAN("Scan now"),
    TRAIN("Open today's training"),
    FUEL("See your next meal"),
    MORNING("Start morning activation"),
    INSIGHTS("Open Insights"),

    /** A short session made for coming back: three moves, two sets each. */
    COMEBACK("Start the short session"),
}

enum class CallKind { SCAN, TRAIN, COMEBACK, EASY, PROTEIN, WATER, MORNING, REST, DONE }

/** The one thing worth doing now, and the facts from the log that make it so. */
data class CoachCall(
    val kind: CallKind,
    val title: String,
    val reasons: List<String>,
    val action: BrainAction,
)

/** What the coach says to a question. [understood] is false when he has no answer for it. */
data class CoachAnswer(
    val title: String,
    val detail: String,
    val reasons: List<String> = emptyList(),
    val action: BrainAction? = null,
    val understood: Boolean = true,
    /** A place in the app that goes with the answer, when no [action] does. */
    val link: CoachLink? = null,
)

/** A button to a screen: [open] is a link as [com.squeeze.core.link.AppLinks] reads it. */
data class CoachLink(val label: String, val open: String)

/** Where a lift is heading: the next round number and about when, from its own sessions. */
data class LiftForecast(val name: String, val now: Double, val milestone: Int, val perWeek: Double, val inDays: Int)

/**
 * The coach's judgement: one decision for now, and answers to questions, both worked out from the
 * user's own numbers with plain rules. Nothing is guessed: a pattern needs enough days behind it,
 * and a question it cannot answer is said to be one.
 */
object CoachBrain {

    private const val MIN_WEEKDAYS = 4
    private const val LIFT_WINDOW_DAYS = 120
    private const val SCAN_EVERY_DAYS = 7
    private val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    // ── Patterns ─────────────────────────────────────────────────────────────────────────

    /** 0 = Monday. Epoch day 0 was a Thursday. */
    fun weekday(day: Long): Int = ((day % 7 + 7 + 3) % 7).toInt()

    private fun monday(day: Long): Long = day - weekday(day)

    /** Days in a row trained, ending today or yesterday. */
    fun daysInARow(f: BrainFacts): Int {
        var day = if (f.trainedToday) f.today else f.today - 1
        var n = 0
        while (day in f.trainedDays) { n++; day-- }
        return n
    }

    fun sessionsThisWeek(f: BrainFacts): Int = f.trainedDays.count { it in monday(f.today)..f.today }

    private fun daysSinceTrained(f: BrainFacts): Long? = f.trainedDays.filter { it <= f.today }.maxOrNull()?.let { f.today - it }

    /**
     * How often this weekday was trained over the last eight weeks, as (times, weeks). Null until
     * there are four such weekdays to judge by.
     */
    fun weekdayHabit(f: BrainFacts, day: Long = f.today): Pair<Int, Int>? {
        val first = f.trainedDays.minOrNull() ?: return null
        val past = (1..8).map { day - it * 7L }.filter { it >= first && it < f.today }
        if (past.size < MIN_WEEKDAYS) return null
        return past.count { it in f.trainedDays } to past.size
    }

    /**
     * The next round number a lift reaches at its present pace: a straight line through its
     * sessions of the last four months. Only when there are four sessions over three weeks, the
     * line is climbing and fits them well, and the number is under four months away.
     */
    fun liftForecast(name: String, series: List<Pair<Long, Double>>, today: Long): LiftForecast? {
        if (Coaching.isHold(name)) return null
        val s = series.filter { today - it.first in 0..LIFT_WINDOW_DAYS && it.second > 0 }
        if (s.size < 4 || s.last().first - s.first().first < 21) return null
        val mx = s.sumOf { it.first.toDouble() } / s.size
        val my = s.sumOf { it.second } / s.size
        val sxx = s.sumOf { (it.first - mx) * (it.first - mx) }
        val sxy = s.sumOf { (it.first - mx) * (it.second - my) }
        val syy = s.sumOf { (it.second - my) * (it.second - my) }
        if (sxx <= 0.0 || syy <= 0.0) return null
        val slope = sxy / sxx
        val fit = sxy * sxy / (sxx * syy)
        if (slope * 7 < 0.1 || fit < 0.4) return null
        val best = s.maxOf { it.second }
        val milestone = (floor(best / 5.0) * 5 + 5).toInt()
        val level = my + slope * (today - mx)
        val days = ((milestone - level) / slope).roundToInt()
        if (days !in 1..LIFT_WINDOW_DAYS) return null
        return LiftForecast(short(name), best, milestone, slope * 7, days)
    }

    /** Every lift with a forecast, the soonest first. */
    fun liftForecasts(f: BrainFacts): List<LiftForecast> =
        f.lifts.mapNotNull { (name, s) -> liftForecast(name, s, f.today) }.sortedBy { it.inDays }

    /** Three sessions or more without beating the best before them, most recently trained first. */
    fun stalled(f: BrainFacts): List<String> = f.lifts
        .filterKeys { !Coaching.isHold(it) }
        .filterValues { s -> s.size >= 4 && f.today - s.last().first <= 28 && isStalled(s) }
        .entries.sortedByDescending { it.value.last().first }.map { it.key }

    private fun isStalled(s: List<Pair<Long, Double>>): Boolean =
        s.takeLast(3).maxOf { it.second } <= s.dropLast(3).maxOf { it.second }

    // ── The call ─────────────────────────────────────────────────────────────────────────

    /** The single most useful thing to do now. Every option is scored and the highest wins. */
    fun call(f: BrainFacts): CoachCall {
        val options = mutableListOf<Pair<Int, CoachCall>>()

        // Everything else is sized from the first scan.
        if (f.daysSinceScan == null) {
            options += 100 to CoachCall(CallKind.SCAN, "Start with your first scan", listOf("One photo and your weight size your whole plan."), BrainAction.SCAN)
        } else if (f.daysSinceScan >= SCAN_EVERY_DAYS) {
            // Mornings read best: same light, before food.
            val base = if (f.hour in 5..11) 74 else 58
            options += (base + (f.daysSinceScan - SCAN_EVERY_DAYS).coerceAtMost(12).toInt()) to CoachCall(
                CallKind.SCAN, "Check in with a scan",
                listOf("Your last scan was ${f.daysSinceScan} days ago.", "A fresh read keeps your calories and focus right."),
                BrainAction.SCAN,
            )
        }

        if (f.session != null && !f.trainedToday && f.hour in 4..21) options += trainOption(f)
        rescue(f)?.let { options += 84 to it }

        proteinOption(f)?.let { options += it }

        val water = f.waterTargetMl
        if (water != null && f.hour in 15..21 && f.waterMl < water / 2) {
            options += 36 to CoachCall(
                CallKind.WATER, "Drink a big glass of water",
                listOf("${litres(f.waterMl)} of ${litres(water)} litres so far today."), BrainAction.FUEL,
            )
        }

        if (f.hour in 5..9 && !f.trainedToday) {
            options += 45 to CoachCall(
                CallKind.MORNING, "Wake your body up", listOf("Five coached minutes before the day starts."), BrainAction.MORNING,
            )
        }

        return options.maxByOrNull { it.first }?.second ?: quiet(f)
    }

    /** Days without training after which the way back is made short on purpose. */
    private const val AWAY_DAYS = 4L

    /**
     * Missed sessions pile up into a reason to stop. After a few days away the coach stops asking
     * for the full session and asks for twelve minutes instead, on a rest day too.
     */
    private fun rescue(f: BrainFacts): CoachCall? {
        val away = daysSinceTrained(f) ?: return null
        if (!f.hasWeek || away < AWAY_DAYS || f.hour !in 5..21 || f.feel == Feel.TIRED) return null
        // One planned session a week leaves a week between them: that is not being away.
        if (away < 7.0 / f.plannedPerWeek.coerceAtLeast(1) + 2) return null
        return CoachCall(
            CallKind.COMEBACK, "Twelve minutes gets you back",
            listOfNotNull(
                "Your last session was $away days ago.",
                "Three moves, two sets each. The loads are eased in for you.",
                f.trainedDays.size.takeIf { it >= 10 }?.let { "You have trained on $it days so far. This keeps them counting." },
            ),
            BrainAction.COMEBACK,
        )
    }

    private fun trainOption(f: BrainFacts): Pair<Int, CoachCall> {
        val row = daysInARow(f)
        val title = f.session.orEmpty()
        if (f.feel == Feel.TIRED || row >= 6) {
            val reasons = buildList {
                if (f.feel == Feel.TIRED) add("You said you feel tired or sore today.")
                if (row >= 3) add("You have trained $row days in a row.")
                add("One set fewer and a lighter load still counts.")
            }
            return 62 to CoachCall(CallKind.EASY, "Go lighter: $title", reasons, BrainAction.TRAIN)
        }
        val habit = weekdayHabit(f)
        val done = sessionsThisWeek(f)
        val left = f.plannedPerWeek - done
        val daysLeft = 7 - weekday(f.today)
        val slipping = habit != null && habit.first * 2 < habit.second
        val reasons = buildList {
            if (f.feel == Feel.GREAT) add("You feel great today. A good day to beat a record.")
            if (slipping) add("${DAYS[weekday(f.today)]} is a day you often miss: trained ${habit!!.first} of the last ${habit.second}.")
            if (left in 1..7 && left >= daysLeft) {
                add("You need every day left to finish this week's plan.")
            } else if (left == 1) {
                add("This one completes your week.")
            } else if (left > 1) {
                add("$done of ${f.plannedPerWeek} sessions done this week.")
            }
            f.roadNote?.let { add(it) }
            liftForecasts(f).firstOrNull()?.let { add("${it.name} is on pace for ${it.milestone} kg ${inTime(it.inDays)}.") }
            f.weakPoints.firstOrNull()?.let { if (size < 3) add("Your focus from the last scan: ${it.lowercase()}.") }
            if (isEmpty()) f.sessionMinutes?.let { add("About $it minutes, ready to start.") }
        }.take(3)
        val score = 68 + (if (slipping) 6 else 0) + (if (left >= daysLeft) 6 else 0) - (if (f.hour < 8) 12 else 0) - (if (f.hour >= 21) 30 else 0)
        return score to CoachCall(CallKind.TRAIN, "Train: $title", reasons, BrainAction.TRAIN)
    }

    private fun proteinOption(f: BrainFacts): Pair<Int, CoachCall>? {
        val target = f.proteinTarget ?: return null
        val gap = target - f.proteinEaten
        // A share of the day's protein is still to come in the morning: only a real gap counts.
        val due = ((f.hour - 7).coerceIn(0, 13) / 13.0 * target).roundToInt()
        if (f.hour < 12 || gap < target * 0.15 || f.proteinEaten >= due) return null
        val meal = f.mealsLeft.firstOrNull()
        val reasons = buildList {
            add("${f.proteinEaten} of $target g protein so far.")
            if (f.trainedToday) add("You trained today, so this meal does the most.")
            meal?.let { add("Next: ${it.name.lowercase()}, ${it.proteinG} g. ${it.foods.take(3).joinToString(", ")}.") }
        }
        val score = 40 + (f.hour - 12) * 2 + (if (f.trainedToday) 14 else 0)
        return score to CoachCall(CallKind.PROTEIN, "Eat ${gap} g more protein", reasons, BrainAction.FUEL)
    }

    /** Nothing is waiting: say so, and what comes next. */
    private fun quiet(f: BrainFacts): CoachCall {
        val next = f.nextSession?.let { (day, title) -> "Next up: $title on $day." }
        return if (f.trainedToday) {
            CoachCall(CallKind.DONE, "Today's work is done", listOfNotNull("You trained today. Sleep is where it pays off.", next), BrainAction.INSIGHTS)
        } else {
            CoachCall(
                CallKind.REST, if (f.hour >= 20) "Wind down for tonight" else "Rest and recover",
                listOfNotNull(if (f.hour >= 20) "Seven to nine hours of sleep sets up tomorrow." else "No session planned today. A walk helps you recover.", next),
                BrainAction.INSIGHTS,
            )
        }
    }

    // ── Questions ────────────────────────────────────────────────────────────────────────

    private enum class Topic { PAIN, TRAIN, FOOD, WATER, GOAL, LIFT, STALL, WEAK, SCAN, SLEEP, PROGRESS, WEIGHT }

    /** Whole words that point at a topic, and how strongly. */
    private val WORDS: Map<Topic, Map<String, Int>> = mapOf(
        Topic.PAIN to words(9, "pain", "injury", "injured", "hurt", "hurts", "dizzy", "faint", "bleeding", "numb"),
        Topic.TRAIN to words(3, "train", "training", "workout", "session", "gym", "exercise", "rest", "today", "skip", "lift"),
        Topic.FOOD to words(4, "eat", "food", "meal", "protein", "calories", "carbs", "hungry", "dinner", "lunch", "breakfast", "snack", "diet", "macros"),
        Topic.WATER to words(5, "water", "drink", "hydrated", "thirsty"),
        Topic.GOAL to words(4, "goal", "target", "reach", "when", "date", "deadline", "track", "road", "checkpoint"),
        Topic.STALL to words(6, "stuck", "stall", "stalled", "plateau", "plateaued"),
        Topic.WEAK to words(5, "weak", "weakest", "weakness", "focus", "lagging", "muscle", "muscles"),
        Topic.SCAN to words(5, "scan", "photo", "check", "measure"),
        Topic.SLEEP to words(5, "sleep", "tired", "sore", "recover", "recovery", "exhausted"),
        Topic.PROGRESS to words(4, "progress", "doing", "improving", "better", "results", "working", "week"),
        Topic.WEIGHT to words(4, "weight", "scale", "fat", "lose", "losing", "gain", "gaining", "bulk", "cut"),
    )

    private fun words(weight: Int, vararg w: String) = w.associateWith { weight }

    /** What people call the big lifts. */
    private val NICKNAMES = mapOf("ohp" to "overhead", "bench" to "bench", "squat" to "squat", "squats" to "squat", "deadlift" to "deadlift", "deadlifts" to "deadlift", "rows" to "row", "curls" to "curl")

    /** Answers [question] from [f]. */
    fun answer(question: String, f: BrainFacts): CoachAnswer {
        val asked = question.lowercase().map { if (it.isLetter() || it == '\'') it else ' ' }.joinToString("").split(' ').filter { it.isNotBlank() }
        if (asked.isEmpty()) return unknown()
        val scores = WORDS.mapValues { (_, w) -> asked.sumOf { w[it] ?: 0 } }.toMutableMap()
        val lift = liftNamed(asked, f)
        if (lift != null) scores[Topic.LIFT] = 7 + (scores[Topic.STALL] ?: 0)
        val (topic, score) = scores.entries.maxByOrNull { it.value }?.let { it.key to it.value } ?: return unknown()
        if (score < 3) return unknown()
        return when (topic) {
            Topic.PAIN -> CoachAnswer(
                "Stop and get it checked",
                "Do not train through pain. If it is sharp, does not ease, or comes with dizziness or chest pain, see a doctor now.",
                listOf("I read your log. I cannot examine you."),
            )
            Topic.TRAIN -> train(f)
            Topic.FOOD -> food(f)
            Topic.WATER -> water(f)
            Topic.GOAL -> goal(f)
            Topic.LIFT -> lift(lift!!, f)
            Topic.STALL -> stall(f)
            Topic.WEAK -> weak(f)
            Topic.SCAN -> scan(f)
            Topic.SLEEP -> recovery(f)
            Topic.PROGRESS -> progress(f)
            Topic.WEIGHT -> weight(f)
        }
    }

    /** Four questions worth asking now, given what the log holds. */
    fun suggestions(f: BrainFacts): List<String> = buildList {
        if (!f.trainedToday) add("Should I train today?")
        if (f.proteinTarget != null) add("What should I eat next?")
        stalled(f).firstOrNull()?.let { add("Why is my ${short(it)} stuck?") }
            ?: liftForecasts(f).firstOrNull()?.let { add("How is my ${it.name} going?") }
        if (!f.teen && f.targetBodyFat != null) add("When do I reach my goal?")
        add("How am I doing this week?")
        if (f.weakPoints.isNotEmpty()) add("What should I focus on?")
        add("Do I need more recovery?")
    }.distinct().take(5)

    private fun unknown() = CoachAnswer(
        "I don't have an answer for that yet",
        "I answer from your own log: training, food, water, scans, your goal and your lifts. Try one of the questions below.",
        understood = false,
    )

    private fun train(f: BrainFacts): CoachAnswer {
        val row = daysInARow(f)
        return when {
            f.trainedToday -> CoachAnswer("You already trained today", "That is today's work done. Eat, sleep and let it build.", listOfNotNull(weekLine(f), nextLine(f)))
            rescue(f) != null -> rescue(f)!!.let { CoachAnswer("Yes, a short one", it.title + ".", it.reasons, it.action) }
            !f.hasWeek -> CoachAnswer("Build your week first", "Choose your sports in Train and I will plan each day around your goal.", action = BrainAction.TRAIN)
            f.session == null -> CoachAnswer(
                "Today is a rest day", "Nothing is planned. A walk or some mobility helps you recover.", listOfNotNull(weekLine(f), nextLine(f)),
            )
            else -> trainOption(f).second.let { c ->
                CoachAnswer(
                    if (c.kind == CallKind.EASY) "Yes, but go lighter" else "Yes, train today",
                    "Today is ${f.session}" + (f.sessionMinutes?.let { ", about $it minutes." } ?: "."), c.reasons, BrainAction.TRAIN,
                )
            }
        }
    }

    private fun food(f: BrainFacts): CoachAnswer {
        val target = f.proteinTarget ?: return CoachAnswer(
            "I need your weight first", "One scan with your weight sizes your calories and protein.", action = BrainAction.SCAN,
        )
        val gap = target - f.proteinEaten
        val kcalLeft = f.caloriesTarget?.minus(f.caloriesEaten)
        val meal = f.mealsLeft.firstOrNull()
        val counts = listOfNotNull(
            "${f.proteinEaten} of $target g protein so far.",
            kcalLeft?.takeIf { it > 0 }?.let { "About $it calories left today." },
        )
        return when {
            meal != null -> CoachAnswer("Next is ${meal.name.lowercase()}", meal.foods.joinToString(", ") + ". ${meal.proteinG} g protein, ${meal.calories} calories.", counts, BrainAction.FUEL)
            gap > target * 0.15 -> CoachAnswer("$gap g of protein to go", "Your planned meals are ticked. Greek yogurt, eggs or chicken closes the gap.", counts, BrainAction.FUEL)
            else -> CoachAnswer("You have eaten what you need", "Protein is where it should be for today.", counts)
        }
    }

    private fun water(f: BrainFacts): CoachAnswer {
        val target = f.waterTargetMl ?: return CoachAnswer("I need your weight first", "One scan with your weight sets your water target.", action = BrainAction.SCAN)
        val left = target - f.waterMl
        return if (left <= 0) {
            CoachAnswer("You have hit your water for today", "${litres(f.waterMl)} litres of a ${litres(target)} litre target.")
        } else {
            CoachAnswer("${litres(left)} ${if (litres(left) == "1") "litre" else "litres"} to go", "That is about ${(left + 249) / 250} glasses. Spread them through the day.", listOf("${litres(f.waterMl)} of ${litres(target)} litres so far."), BrainAction.FUEL)
        }
    }

    private fun goal(f: BrainFacts): CoachAnswer {
        if (f.teen) return progress(f)
        val target = f.targetBodyFat ?: return CoachAnswer("You have no body fat goal yet", "Set one in You, under Your goal, and I will track your pace to it.")
        val now = f.bodyFat ?: return CoachAnswer("I need a scan first", "Two scans draw your trend and your pace.", action = BrainAction.SCAN)
        val gap = now - target
        val pace = f.bodyFatPerWeek
        val at = "You are at ${one(now)}% and your goal is ${one(target)}%."
        if (abs(gap) < 0.1) return CoachAnswer("You are there", at)
        if (pace == null) {
            return CoachAnswer("Too early to put a date on it", "Your trend has no clear pace yet. A scan each week, in the same light, shows it soonest.", listOf(at), if ((f.daysSinceScan ?: 99) >= SCAN_EVERY_DAYS) BrainAction.SCAN else null)
        }
        if (abs(pace) < 0.02 || (gap > 0) == (pace > 0)) {
            return CoachAnswer("Not at this pace", "Body fat is moving ${signed(pace)}% a week, away from your goal. Protein and calories in Fuel are the first thing to fix.", listOf(at), BrainAction.FUEL)
        }
        val days = (abs(gap) / abs(pace) * 7).roundToInt()
        return if (days > 730) {
            CoachAnswer("More than two years at this pace", "Your trend is moving the right way but slowly.", listOf(at, "Pace: ${signed(pace)}% a week."), BrainAction.FUEL)
        } else {
            CoachAnswer("You get there ${inTime(days)}", "If your trend keeps its pace.", listOfNotNull(at, "Pace: ${signed(pace)}% a week.", f.roadChance?.let { "Chance of making your date: about $it%." }, f.roadNote), BrainAction.INSIGHTS)
        }
    }

    private fun liftNamed(asked: List<String>, f: BrainFacts): String? {
        val said = asked.map { NICKNAMES[it] ?: it }.filter { it.length > 2 }.toSet()
        return f.lifts.entries
            .map { (name, s) -> Triple(name, short(name).lowercase().split(' ', '-').count { it in said && it !in GENERIC }, s.size) }
            .filter { it.second > 0 }
            .maxWithOrNull(compareBy({ it.second }, { it.third }))?.first
    }

    /** Words in lift names that people also use in other questions. */
    private val GENERIC = setOf("press", "up", "and", "the", "with", "one", "raise", "hold", "back", "front", "side", "leg", "arm")

    private fun lift(name: String, f: BrainFacts): CoachAnswer {
        val s = f.lifts.getValue(name)
        val n = short(name)
        val best = s.maxOf { it.second }
        val sessions = "Read from ${s.size} ${if (s.size == 1) "session" else "sessions"}."
        val bestLine = "Best estimated max: ${one(best)} kg."
        if (s.size >= 4 && isStalled(s)) return stuck(n, listOf(bestLine, sessions, "No new best in the last 3 sessions."), f)
        liftForecast(name, s, f.today)?.let {
            return CoachAnswer("$n is climbing", "On pace for ${it.milestone} kg ${inTime(it.inDays)}.", listOf(bestLine, "Up ${one(it.perWeek)} kg a week lately.", sessions), BrainAction.TRAIN)
        }
        val change = s.last().second - s.first().second
        return CoachAnswer(
            if (s.size < 4) "$n: still early" else "$n: up and down",
            if (s.size < 4) "Log four sessions over three weeks and I can say where it is heading." else "No steady line yet. The same day and rep range each week makes it readable.",
            listOfNotNull(bestLine, if (s.size >= 2) "Changed ${signed(change)} kg since the first session." else null, sessions),
        )
    }

    /** The likely cause first, from the log; then the change to make. */
    private fun stuck(n: String, facts: List<String>, f: BrainFacts): CoachAnswer {
        val cutting = f.goal == Goal.CUT || (f.weightPerWeek ?: 0.0) < -0.2
        val row = daysInARow(f)
        val detail = when {
            f.feel == Feel.TIRED || row >= 5 -> "You look short on recovery. Take a lighter week on it, then build again."
            cutting -> "You are losing weight, so holding your strength is a win. Keep the load and cut one set."
            else -> "Swap the rep range for two weeks: if you do 8 to 12, go to 5 to 8 with more weight."
        }
        return CoachAnswer("$n has stalled", detail, facts, BrainAction.TRAIN)
    }

    private fun stall(f: BrainFacts): CoachAnswer {
        val name = stalled(f).firstOrNull() ?: return CoachAnswer(
            if (f.lifts.any { it.value.size >= 4 }) "Nothing is stuck right now" else "Not enough logged yet",
            if (f.lifts.any { it.value.size >= 4 }) "Every lift you train often has a recent best." else "Four sessions of a lift tell me if it has stalled.",
        )
        return lift(name, f)
    }

    private fun weak(f: BrainFacts): CoachAnswer {
        if (f.weakPoints.isEmpty()) {
            return CoachAnswer("I need a scan to say", "A body scan reads each muscle group and sets your focus.", action = BrainAction.SCAN)
        }
        val first = f.weakPoints.first().lowercase()
        return CoachAnswer(
            "Focus on your $first", "Train it first in the session, while you are fresh. Your week already gives it extra sets.",
            listOfNotNull("From your latest scan.", f.weakPoints.drop(1).takeIf { it.isNotEmpty() }?.let { "After that: ${it.joinToString(", ") { w -> w.lowercase() }}." }), BrainAction.TRAIN,
        )
    }

    private fun scan(f: BrainFacts): CoachAnswer {
        val days = f.daysSinceScan ?: return CoachAnswer("Yes, take your first scan", "One photo and your weight size your whole plan.", action = BrainAction.SCAN)
        return if (days >= SCAN_EVERY_DAYS) {
            CoachAnswer("Yes, a scan is due", "Same spot, same light, before breakfast if you can.", listOf("Your last one was $days days ago."), BrainAction.SCAN)
        } else {
            CoachAnswer("Not yet", "Once a week is right. Your body changes too little in a few days to read.", listOf(if (days == 0L) "You scanned today." else "Your last one was $days ${if (days == 1L) "day" else "days"} ago."))
        }
    }

    private fun recovery(f: BrainFacts): CoachAnswer {
        val row = daysInARow(f)
        val facts = listOfNotNull(
            if (row >= 2) "You have trained $row days in a row." else null,
            when (f.feel) {
                Feel.TIRED -> "You said you feel tired or sore today."
                Feel.GREAT -> "You said you feel great today."
                else -> null
            },
            daysSinceTrained(f)?.takeIf { it >= 2 }?.let { "Your last session was $it days ago." },
        )
        return if (f.feel == Feel.TIRED || row >= 5) {
            CoachAnswer("Yes, ease off", "Go lighter today or rest. Aim for seven to nine hours of sleep tonight.", facts)
        } else {
            CoachAnswer("You look recovered", "Nothing in your log says to hold back. How you feel still has the last word.", facts)
        }
    }

    private fun progress(f: BrainFacts): CoachAnswer {
        val done = sessionsThisWeek(f)
        val best = liftForecasts(f).firstOrNull()
        val facts = buildList {
            if (!f.teen) f.bodyFatPerWeek?.let { add("Body fat: ${signed(it)}% a week.") }
            best?.let { add("${it.name}: up ${one(it.perWeek)} kg a week.") }
            f.proteinTarget?.let { add("Protein today: ${f.proteinEaten} of $it g.") }
        }
        val left = f.plannedPerWeek - done
        return CoachAnswer(
            when {
                left <= 0 -> "Your week is complete"
                done == 0 -> "Your week is still open"
                else -> "$done of ${f.plannedPerWeek} sessions done"
            },
            when {
                left <= 0 -> "Every planned session is done."
                left > 7 - weekday(f.today) - (if (f.trainedToday) 1 else 0) -> "You can't fit them all in now. One good session still moves you forward."
                else -> "$left more ${if (left == 1) "finishes" else "finish"} the plan."
            },
            facts, BrainAction.INSIGHTS,
        )
    }

    private fun weight(f: BrainFacts): CoachAnswer {
        if (f.teen) return CoachAnswer("Train, eat well, sleep", "At your age the plan is strength and good habits, not the scale.", action = BrainAction.TRAIN)
        val pace = f.weightPerWeek
        val want = f.intendedPerWeek
        if (pace == null) return CoachAnswer("No clear weight trend yet", "Weigh in at each scan for two or three weeks and I can read your pace.", action = if ((f.daysSinceScan ?: 99) >= SCAN_EVERY_DAYS) BrainAction.SCAN else null)
        val facts = listOfNotNull("Your weight: ${signed(pace)} kg a week.", want?.let { "Your plan: ${signed(it)} kg a week." })
        if (want == null) return CoachAnswer("Your weight is moving ${signed(pace)} kg a week", "That is the trend, not one day on the scale.", facts)
        val off = pace - want
        return when {
            abs(off) < 0.15 -> CoachAnswer("Right on plan", "Keep the calories where they are.", facts)
            off > 0 -> CoachAnswer("A little above plan", "Fuel moves your calories down at the next check-in. Until then, weigh your portions for a few days.", facts, BrainAction.FUEL)
            else -> CoachAnswer("A little below plan", "Eat your full target. Losing faster than planned costs muscle.", facts, BrainAction.FUEL)
        }
    }

    // ── Words ────────────────────────────────────────────────────────────────────────────

    private fun weekLine(f: BrainFacts) = "${sessionsThisWeek(f)} of ${f.plannedPerWeek} sessions done this week."

    private fun nextLine(f: BrainFacts) = f.nextSession?.let { (day, title) -> "Next up: $title on $day." }

    /** "Bench: Paused press" as "Paused press". */
    private fun short(name: String) = name.substringAfter(": ")

    private fun inTime(days: Int): String = when {
        days < 11 -> "in about a week"
        days < 70 -> "in about ${(days / 7.0).roundToInt()} weeks"
        else -> "in about ${(days / 30.4).roundToInt()} months"
    }

    private fun litres(ml: Int) = one(ml / 1000.0)

    /** The app's minus sign, not a hyphen. Small paces keep two decimals. */
    private fun signed(v: Double): String {
        val r = (abs(v) * 100).roundToInt()
        val text = if (r % 10 == 0) one(r / 100.0) else "${r / 100}.${(r % 100).toString().padStart(2, '0')}"
        return (if (r == 0) "" else if (v < 0) "−" else "+") + text
    }

    private fun one(v: Double): String {
        val r = (v * 10).roundToInt()
        return if (r % 10 == 0) "${r / 10}" else "${r / 10}.${abs(r % 10)}"
    }
}
