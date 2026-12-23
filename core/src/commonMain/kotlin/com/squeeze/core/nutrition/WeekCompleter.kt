package com.squeeze.core.nutrition

import com.squeeze.core.coach.TrainingTime
import kotlin.math.abs
import kotlin.math.max

/** A food the plan put in to cover the week: how much, how often and what it is there for. */
data class Addition(val food: String, val grams: Int, val daysAWeek: Int, val meal: String, val helps: List<Micronutrient>)

/**
 * A daily supplement for what food alone does not cover for this user.
 *
 * Only for vitamin D, omega 3 and B12. Iron is left to food: taking it without a blood test can do harm.
 */
data class Supplement(val nutrient: Micronutrient, val amount: Int)

/** The week with every tracked nutrient covered, and what it took. [supplied] is the average day, supplements included. */
data class CompleteWeek(
    val week: List<DayPlan>,
    val supplied: Map<Micronutrient, Double>,
    val additions: List<Addition>,
    val supplements: List<Supplement>,
)

/** What goes into a week's meals besides the foods that carry its macros. */
internal class Boosts(
    /** By day, Monday first, then meal: foods with a set amount. The meal's other portions shrink to make room. */
    val extras: List<Map<MealSlot, List<Pair<Food, Int>>>>,
    /** By day, then meal: the food that carries the protein, in place of the usual one. */
    val mains: List<Map<MealSlot, Food>>,
)

/**
 * Fills the week's nutrient gaps with food, at the same calories and protein.
 *
 * It starts from the meals as planned and puts in one change at a time, always the one that closes
 * the most of what is still missing, until nothing is. Whatever turns out not to be needed is taken
 * out again. Nutrients the body does not store are covered every day; vitamin D, omega 3 and B12 are
 * stored, so they are covered over the week.
 *
 * It only reaches for foods the user would eat: fish, meat, dairy, eggs, nuts and soy come in only
 * for someone who picked some of that kind, or picked nothing at all. What such a week cannot reach
 * is finished with a [Supplement].
 */
object WeekCompleter {

    private val Food.drink get() = name == "Milk (semi skimmed)" || name == "Oat drink (fortified)"

    /** Kept by the body for weeks, so they are counted over the week. */
    val STORED = setOf(Micronutrient.VITAMIN_D, Micronutrient.OMEGA_3, Micronutrient.VITAMIN_B12)

    private const val MAX_ROUNDS = 14

    /** Aimed for a little over the target, so rounding a portion does not open the gap again. */
    private const val AIM = 1.02
    private const val STORED_WEIGHT = 0.35

    /** Days this far off their calories or protein are worth another change, even with no nutrient missing. */
    private const val FAR_OFF = 0.1

    /** What one more thing to buy and prepare has to be worth. */
    private const val EFFORT = 0.004

    private class Move(val food: Food, val grams: Int, val slot: MealSlot, val days: List<Int>, val main: Boolean)

    private val EVERY_DAY = (0..6).toList()
    private val TWICE = listOf(1, 4)
    private val THREE = listOf(1, 3, 5)
    private val OTHER_DAYS = listOf(0, 2, 4, 6)

    private class Key(
        val training: Macros, val rest: Macros, val days: Int, val liked: Set<String>, val time: TrainingTime?,
        val flags: List<Boolean>?, val targets: Map<Micronutrient, Double>, val custom: List<Food>,
    ) {
        fun same(o: Key) = training == o.training && rest == o.rest && days == o.days && liked == o.liked && time == o.time &&
            flags == o.flags && targets == o.targets && custom === o.custom
    }

    /** The last week worked out: the app asks for the same one many times between changes. */
    private var last: Pair<Key, CompleteWeek>? = null

    fun complete(
        training: Macros,
        rest: Macros,
        trainingDays: Int,
        favourites: Set<String>,
        trainingTime: TrainingTime?,
        dayFlags: List<Boolean>?,
        targets: Map<Micronutrient, Double>,
    ): CompleteWeek {
        val key = Key(training, rest, trainingDays, favourites, trainingTime, dayFlags, targets, FoodLibrary.custom)
        last?.let { (k, week) -> if (k.same(key)) return week }

        fun build(moves: List<Move>) = MealBuilder.week(training, rest, trainingDays, favourites, trainingTime, dayFlags, boosts(moves))
        fun target(d: DayPlan) = if ("training" in d.name) training else rest

        fun total(d: DayPlan, n: Micronutrient) = d.meals.sumOf { it.micros[n] ?: 0.0 }
        fun missing(week: List<DayPlan>): Double = targets.entries.sumOf { (n, t) ->
            if (t <= 0) 0.0
            else if (n in STORED) STORED_WEIGHT * max(0.0, AIM - week.sumOf { total(it, n) } / 7 / t)
            else week.sumOf { max(0.0, AIM - total(it, n) / t) } / 7
        }
        // How far the days are off their calories and protein, with the worst day counted again:
        // one poor day should not hide behind six good ones.
        fun off(week: List<DayPlan>): Double {
            val days = week.map { d ->
                val t = target(d)
                val m = d.macros
                max(0.0, abs(m.calories - t.calories) / t.calories.toDouble() - 0.02) +
                    max(0.0, (t.proteinG - m.proteinG) / t.proteinG.toDouble().coerceAtLeast(1.0) - 0.03) * 1.5
            }
            return days.average() * 12 + days.max() * 3
        }
        fun effort(moves: List<Move>) = moves.sumOf { EFFORT * it.days.size / 7 * (1 + it.grams / 200.0) }

        val candidates = candidates(favourites)
        val before = build(emptyList())

        /** One change at a time, the best first. [keen] is how much a missing nutrient counts against a portion that is off. */
        fun search(keen: Double): List<Move> {
            val chosen = mutableListOf<Move>()
            fun rate(w: List<DayPlan>, moves: List<Move>) = missing(w) * keen + off(w) + effort(moves)
            repeat(2) {
                var week = build(chosen)
                var score = rate(week, chosen)
                var rounds = 0
                while ((missing(week) > 1e-6 || off(week) > FAR_OFF) && rounds++ < MAX_ROUNDS) {
                    var best: Move? = null
                    var bestScore = score - 1e-4
                    for (move in candidates) {
                        if (chosen.any { clash(it, move) }) continue
                        val tried = chosen + move
                        val s = rate(build(tried), tried)
                        if (s < bestScore) { best = move; bestScore = s }
                    }
                    chosen += best ?: break
                    week = build(chosen)
                    score = bestScore
                }
                // Something put in early may have been made unnecessary by what came after it, and
                // taking it out can make room for something better.
                for (move in chosen.toList()) {
                    val w = build(chosen - move)
                    if (missing(w) * keen + off(w) <= missing(week) * keen + off(week) + 1e-6) {
                        chosen.remove(move)
                        week = w
                    }
                }
            }
            return chosen
        }

        // The gentle search first. When it settles with a daily nutrient still missing, a keener one.
        fun daily(w: List<DayPlan>) = targets.entries.sumOf { (n, t) -> if (n in STORED || t <= 0) 0.0 else w.sumOf { max(0.0, 1 - total(it, n) / t) } / 7 }
        var chosen = emptyList<Move>()
        var week = before
        var left = Double.MAX_VALUE
        for (keen in listOf(1.0, 4.0, 15.0)) {
            val moves = search(keen)
            val w = build(moves)
            val rest = daily(w) * 20 + off(w)
            if (rest < left) { chosen = moves; week = w; left = rest }
            if (daily(w) < 0.005) break
        }

        val fromFood = targets.keys.associateWith { n -> week.sumOf { total(it, n) } / 7 }
        val supplements = STORED.mapNotNull { n ->
            val need = (targets[n] ?: 0.0) - fromFood.getOrElse(n) { 0.0 }
            if (need <= 0) null else Supplement(n, sizes(n).let { all -> all.firstOrNull { it >= need } ?: all.last() })
        }
        val supplied = fromFood.mapValues { (n, v) -> v + (supplements.firstOrNull { it.nutrient == n }?.amount ?: 0) }

        val were = targets.filter { (n, t) -> before.any { total(it, n) < t } }.keys
        // Their own favourite moved to another meal is not something added.
        val additions = chosen.filter { !(it.main && it.food.name in favourites) }.map { m ->
            Addition(
                m.food.name,
                if (m.main) 0 else m.grams,
                m.days.size,
                m.slot.label,
                were.map { n -> n to (m.food.micros[n] ?: 0.0) * m.grams / 100 / targets.getValue(n) }
                    .filter { it.second >= 0.08 }.sortedByDescending { it.second }.take(3).map { it.first },
            )
        }
        return CompleteWeek(week, supplied, additions, supplements).also { last = key to it }
    }

    /** Everyday strengths sold in any pharmacy. */
    private fun sizes(n: Micronutrient): List<Int> = when (n) {
        Micronutrient.VITAMIN_D -> listOf(10, 15, 20)
        Micronutrient.OMEGA_3 -> listOf(250, 500)
        else -> listOf(10)
    }

    private fun clash(a: Move, b: Move): Boolean {
        val shared = a.days.any { it in b.days }
        // One change of main a meal, and the same food once a day; a drink can come twice.
        return shared && ((a.food === b.food && (a.slot == b.slot || !a.food.drink)) || (a.main && b.main && a.slot == b.slot))
    }

    private fun boosts(moves: List<Move>): Boosts? {
        if (moves.isEmpty()) return null
        return Boosts(
            extras = EVERY_DAY.map { d -> moves.filter { !it.main && d in it.days }.groupBy({ it.slot }, { it.food to it.grams }) },
            mains = EVERY_DAY.map { d -> moves.filter { it.main && d in it.days }.associate { it.slot to it.food } },
        )
    }

    private fun candidates(liked: Set<String>): List<Move> = buildList {
        val open = liked.isEmpty()
        fun likes(vararg names: String) = open || names.any { it in liked }
        fun add(name: String, slots: List<MealSlot>, grams: List<Int>, days: List<List<Int>> = listOf(EVERY_DAY)) {
            val food = FoodLibrary.byName(name) ?: return
            for (s in slots) for (g in grams) for (d in days) add(Move(food, g, s, d, main = false))
        }
        fun main(name: String, slots: List<MealSlot>, days: List<List<Int>>) {
            val food = FoodLibrary.byName(name) ?: return
            for (s in slots) for (d in days) add(Move(food, 150, s, d, main = true))
        }
        val lunchDinner = listOf(MealSlot.LUNCH, MealSlot.DINNER)
        val light = listOf(MealSlot.BREAKFAST, MealSlot.AROUND_TRAINING)
        add("Spinach (cooked)", lunchDinner, listOf(80, 150))
        add("Kidney beans (cooked)", lunchDinner, listOf(100, 150))
        add("Lentils (cooked)", lunchDinner, listOf(100, 150))
        add("Potatoes", lunchDinner, listOf(200, 400))
        add("Pumpkin seeds", light, listOf(15, 30))
        add("Chia seeds", listOf(MealSlot.BREAKFAST), listOf(15, 30))
        add("Oats", listOf(MealSlot.BREAKFAST), listOf(40, 100))
        // Energy for a big appetite whose own carb foods run out at a plateful.
        add("Rice (cooked)", lunchDinner + MealSlot.AROUND_TRAINING, listOf(200, 400))
        add("Wholegrain bread", light, listOf(60, 120))
        add("Orange", light, listOf(150))
        add("Berries", light, listOf(100))
        add("Banana", light, listOf(120))
        if (likes("Greek yogurt (0%)", "Cottage cheese", "Whey protein", "Cheese (cheddar)")) {
            add("Milk (semi skimmed)", light, listOf(250, 400))
            add("Whey protein", light, listOf(25, 40))
            add("Greek yogurt (0%)", light + lunchDinner, listOf(150, 300))
        } else {
            add("Oat drink (fortified)", light, listOf(250, 400))
            // Beans and tofu bring carbs and fat with their protein; a hard cut has no room for them.
            if (!likes("Chicken breast", "Turkey breast", "Lean beef", "Eggs", "Tuna (canned)", "Shrimp", "White fish (cod)", "Salmon")) {
                add("Pea protein powder", light, listOf(25, 50))
            }
        }
        if (likes("Eggs")) add("Eggs", listOf(MealSlot.BREAKFAST), listOf(60, 120))
        if (likes("Salmon", "Tuna (canned)", "White fish (cod)")) main("Salmon", lunchDinner, listOf(TWICE, THREE))
        if (likes("Lean beef")) main("Lean beef", lunchDinner, listOf(TWICE, THREE))
        // Someone's lentils bring twice the carbs a high protein day has room for: another of their own
        // protein foods can take that meal.
        val mine = FoodLibrary.everything.filter { it.name in liked && it.role == FoodRole.PROTEIN }
        val (dense, starchy) = mine.partition { it.protein > it.carbs * 1.5 }
        if (starchy.isNotEmpty()) dense.forEach { main(it.name, lunchDinner, listOf(THREE, OTHER_DAYS)) }
        if (likes("Tofu (firm)", "Tempeh") && !open) main("Tofu (firm)", lunchDinner, listOf(TWICE, THREE))
    }
}
