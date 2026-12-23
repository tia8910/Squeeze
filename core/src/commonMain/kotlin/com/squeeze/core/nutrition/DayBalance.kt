package com.squeeze.core.nutrition

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class MealState { OPEN, EATEN, SKIPPED }

/** One of today's meals as it stands now. [planned] is what the week had for it. */
data class DayMeal(val meal: Meal, val planned: Meal, val state: MealState) {
    val changed: Boolean get() = state == MealState.OPEN && abs(meal.macros.calories - planned.macros.calories) >= 30
}

/**
 * @param leftKcal still to eat today against the target; negative when over
 * @param endsOverKcal where the day ends if the open meals are eaten as shown
 * @param proteinShortG protein the day ends short of
 * @param resized the open meals are not the planned ones any more
 */
data class BalancedDay(
    val meals: List<DayMeal>,
    val leftKcal: Int,
    val endsOverKcal: Int,
    val proteinShortG: Int,
    val resized: Boolean,
)

/**
 * Keeps the day on target after real life has happened to it.
 *
 * What was eaten outside the plan, eaten differently, or skipped is taken off the day's target,
 * and what is left is shared over the meals still open, in the same foods and whole portions.
 * Protein is kept first, then carbs and fat take what remains. Meals do not shrink to nothing or
 * grow past a plate: a big lunch makes dinner lighter, not a punishment. Teens' meals can grow
 * but hardly shrink. A day that is going to plan comes back exactly as planned.
 */
object DayBalance {

    /** A difference this small in calories is not worth changing a dinner for. */
    private const val QUIET_KCAL = 60

    /** How far a meal's protein, carbs and fat may move from the plan. */
    private class Room(val protein: ClosedFloatingPointRange<Double>, val carbs: ClosedFloatingPointRange<Double>, val fat: ClosedFloatingPointRange<Double>)
    private val ADULT = Room(0.7..1.7, 0.35..2.0, 0.3..1.8)
    private val TEEN = Room(0.9..1.7, 0.85..2.0, 0.8..1.8)

    /**
     * @param target the day's macros
     * @param eaten today's plan meals already eaten, by name, with what was in them
     * @param others everything else eaten today
     */
    fun balance(
        plan: List<Meal>,
        target: Macros,
        eaten: Map<String, Macros> = emptyMap(),
        others: List<Macros> = emptyList(),
        skipped: Set<String> = emptySet(),
        teen: Boolean = false,
    ): BalancedDay {
        fun state(m: Meal) = when (m.name) {
            in eaten -> MealState.EATEN
            in skipped -> MealState.SKIPPED
            else -> MealState.OPEN
        }
        val had = eaten.values + others
        val kcal = had.sumOf { it.calories }
        val protein = had.sumOf { it.proteinG }
        val open = plan.filter { state(it) == MealState.OPEN }
        val off = kcal + open.sumOf { it.macros.calories } - target.calories
        val resize = open.isNotEmpty() && abs(off) > QUIET_KCAL && (others.isNotEmpty() || skipped.isNotEmpty() || eaten.isNotEmpty())

        val now: Map<String, Meal> = if (!resize) emptyMap() else {
            var fat = (target.fatG - had.sumOf { it.fatG }).toDouble()
            var carbs = (target.carbsG - had.sumOf { it.carbsG }).toDouble()
            // Over on one side, the other gives way by the same energy, so calories still fit.
            if (fat < 0) { carbs += fat * 9 / 4; fat = 0.0 }
            if (carbs < 0) { fat = max(0.0, fat + carbs * 4 / 9); carbs = 0.0 }
            val prot = max(0.0, (target.proteinG - protein).toDouble())
            val room = if (teen) TEEN else ADULT
            val p = open.sumOf { it.macros.proteinG }.coerceAtLeast(1)
            val c = open.sumOf { it.macros.carbsG }.coerceAtLeast(1)
            val f = open.sumOf { it.macros.fatG }.coerceAtLeast(1)
            open.associate { m ->
                m.name to resized(
                    m,
                    m.macros.proteinG * (prot / p).coerceIn(room.protein),
                    m.macros.carbsG * (carbs / c).coerceIn(room.carbs),
                    m.macros.fatG * (fat / f).coerceIn(room.fat),
                )
            }
        }
        // An eaten meal shows what was eaten, which may have been a resized one.
        fun had(m: Meal): Meal? = eaten[m.name]?.takeIf { abs(it.calories - m.macros.calories) >= 30 }
            ?.let { resized(m, it.proteinG.toDouble(), it.carbsG.toDouble(), it.fatG.toDouble()).copy(macros = it) }
        val meals = plan.map { DayMeal(now[it.name] ?: had(it) ?: it, it, state(it)) }
        val ends = meals.filter { it.state == MealState.OPEN }.map { it.meal.macros }
        return BalancedDay(
            meals = meals,
            leftKcal = target.calories - kcal,
            endsOverKcal = kcal + ends.sumOf { it.calories } - target.calories,
            proteinShortG = max(0, target.proteinG - protein - ends.sumOf { it.proteinG }),
            resized = meals.any { it.changed },
        )
    }

    /** [meal] in the same foods, in portions that make these macros. */
    internal fun resized(meal: Meal, protein: Double, carbs: Double, fat: Double): Meal {
        val foods = meal.items.filter { it.food != MealBuilder.VEGETABLES }
        val known = foods.mapNotNull { i -> FoodLibrary.byName(i.food)?.let { it to i.grams } }
        val vegetables = foods.size != meal.items.size
        val want = protein * 4 + carbs * 4 + fat * 9
        if (known.size != foods.size || known.isEmpty()) {
            // A food the library does not know: everything moves together.
            val k = if (meal.macros.calories <= 0) 1.0 else want / meal.macros.calories
            val m = meal.macros
            return meal.copy(
                items = meal.items.map { if (it.food == MealBuilder.VEGETABLES) it else it.copy(grams = five(it.grams * k)) },
                macros = Macros((m.calories * k).roundToInt(), (m.proteinG * k).roundToInt(), (m.carbsG * k).roundToInt(), (m.fatG * k).roundToInt()),
                micros = meal.micros.mapValues { it.value * k },
            )
        }
        val p = known.firstOrNull { it.first.role == FoodRole.PROTEIN }?.first
        val c = known.firstOrNull { it.first.role == FoodRole.CARB }?.first
        val f = known.firstOrNull { it.first.role == FoodRole.FAT }?.first
        // Foods beside the main three keep their amount, and what they bring comes off the meal first.
        val rest = known.filter { (food, _) -> food != p && food != c && food != f }
        val (gp, gc) = MealBuilder.solve(
            max(0.0, protein - rest.sumOf { (food, g) -> food.protein * g / 100 }),
            max(0.0, carbs - rest.sumOf { (food, g) -> food.carbs * g / 100 }),
            p, c,
        )
        val pg = p?.let { gp.coerceIn(0.0, it.maxGrams.toDouble()) } ?: 0.0
        val cg = c?.let { gc.coerceIn(0.0, it.maxGrams.toDouble()) } ?: 0.0
        val inThem = (pg * (p?.fat ?: 0.0) + cg * (c?.fat ?: 0.0)) / 100 + rest.sumOf { (food, g) -> food.fat * g / 100 }
        val fg = f?.let { (max(0.0, fat - inThem) / it.fat * 100).coerceAtMost(it.maxGrams.toDouble()) } ?: 0.0
        val grams = mapOf(p to pg, c to cg, f to fg)
        return MealBuilder.assemble(
            meal.name,
            known.map { (food, was) -> food to (grams[food]?.let(::five) ?: was) }.filter { it.second >= MealBuilder.leastOf(it.first) },
            vegetables,
        )
    }

    /** [meal] with one food traded for another, at the meal's own macros. Null when either is unknown. */
    fun trade(meal: Meal, from: String, to: String): Meal? {
        val new = FoodLibrary.byName(to) ?: return null
        if (meal.items.none { it.food == from } || meal.items.any { it.food == to }) return null
        val m = meal.macros
        return resized(
            meal.copy(items = meal.items.map { if (it.food == from) FoodPortion(new.name, it.grams) else it }),
            m.proteinG.toDouble(), m.carbsG.toDouble(), m.fatG.toDouble(),
        )
    }

    private fun five(g: Double) = (g / 5).roundToInt() * 5
}

/**
 * One food for another in one of today's meals, for the nutrient the day is short of.
 *
 * @param before / [after] what the day supplies of [nutrient], against [target]
 */
data class FoodSwap(
    val meal: String,
    val from: String,
    val to: String,
    val nutrient: Micronutrient,
    val before: Double,
    val after: Double,
    val target: Double,
)

/** Finds the one trade that helps the day most, among foods the user likes. */
object FoodSwaps {
    /** Fewer favourites than this leave nothing to choose from, so the whole library is used. */
    private const val ENOUGH = 8
    private const val WORTH_IT = 0.1
    private const val SAME_KCAL = 0.12
    private const val PROTEIN_SLACK = 6

    fun best(day: BalancedDay, targets: Map<Micronutrient, Double>, liked: Set<String>): FoodSwap? {
        val supply = day.meals.filter { it.state != MealState.SKIPPED }.map { it.meal }
        fun total(meals: List<Meal>, n: Micronutrient) = meals.sumOf { it.micros[n] ?: 0.0 }
        val now = targets.mapValues { (n, _) -> total(supply, n) }
        fun part(have: Double, want: Double) = if (want <= 0) 1.0 else minOf(1.0, have / want)
        if (targets.all { (n, t) -> part(now.getValue(n), t) >= MicroCoverage.SHORT_BELOW / 100.0 }) return null
        val pool = FoodLibrary.everything.filter { it.name in liked }.takeIf { it.size >= ENOUGH }
            ?: FoodLibrary.everything.filter { f -> liked.none { FoodLibrary.byName(it)?.role == f.role } || f.name in liked }

        var best: FoodSwap? = null
        var bestGain = 0.0
        for (d in day.meals) {
            if (d.state != MealState.OPEN) continue
            val slot = MealSlot.entries.firstOrNull { it.label == d.meal.name } ?: continue
            for (item in d.meal.items) {
                val old = FoodLibrary.byName(item.food) ?: continue
                for (new in pool) {
                    if (new.role != old.role || slot !in new.slots) continue
                    val meal = DayBalance.trade(d.meal, old.name, new.name) ?: continue
                    if (abs(meal.macros.calories - d.meal.macros.calories) > d.meal.macros.calories * SAME_KCAL) continue
                    if (meal.macros.proteinG < d.meal.macros.proteinG - PROTEIN_SLACK) continue
                    var gain = 0.0
                    var most = WORTH_IT
                    var helped: Micronutrient? = null
                    for ((n, t) in targets) {
                        val after = now.getValue(n) - (d.meal.micros[n] ?: 0.0) + (meal.micros[n] ?: 0.0)
                        val up = part(after, t) - part(now.getValue(n), t)
                        gain += up
                        // Named for a real gap only, not for topping up what is fine already.
                        if (up > most && part(now.getValue(n), t) < MicroCoverage.SHORT_BELOW / 100.0) {
                            most = up
                            helped = n
                        }
                    }
                    if (helped != null && gain > WORTH_IT / 2 && gain > bestGain) {
                        bestGain = gain
                        val after = now.getValue(helped) - (d.meal.micros[helped] ?: 0.0) + (meal.micros[helped] ?: 0.0)
                        best = FoodSwap(d.meal.name, old.name, new.name, helped, now.getValue(helped), after, targets.getValue(helped))
                    }
                }
            }
        }
        return best
    }
}
