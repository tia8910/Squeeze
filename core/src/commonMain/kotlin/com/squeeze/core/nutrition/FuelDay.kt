package com.squeeze.core.nutrition

import com.squeeze.core.coach.TrainingTime
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Where a meal sits against the day's training. */
enum class TrainingSlot { NORMAL, BEFORE_TRAINING, AFTER_TRAINING }

/** A meal's time of day, in minutes after midnight, and its place around training. */
data class MealTime(val minutes: Int, val slot: TrainingSlot) {
    val clock: String get() = "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"
}

/** One food to buy for the week, with the total amount. */
data class ShoppingItem(val food: String, val grams: Int)

/**
 * The practical side of a Fuel day: when to eat around training, how much water, and what to
 * buy for the week.
 */
object FuelDay {

    /** The middle of each training window, in minutes after midnight. */
    fun trainingMinute(time: TrainingTime): Int = when (time) {
        TrainingTime.EARLY_MORNING -> 6 * 60 + 30
        TrainingTime.MORNING -> 10 * 60
        TrainingTime.AFTERNOON -> 15 * 60
        TrainingTime.EVENING -> 18 * 60
        TrainingTime.NIGHT -> 21 * 60
    }

    private const val FIRST = 8 * 60
    private const val LAST = 21 * 60
    private const val GAP = 2 * 60
    private const val BEFORE = 90
    private const val AFTER = 60

    /**
     * Times for [count] meals. On a training day with a known [time], the meal before the
     * session moves to an hour and a half before it and the next one to an hour after, and the
     * rest keep at least two hours apart.
     */
    fun mealTimes(count: Int, training: Boolean, time: TrainingTime?): List<MealTime> {
        if (count <= 0) return emptyList()
        val even = if (count == 1) listOf(13 * 60) else List(count) { i -> FIRST + i * (LAST - FIRST) / (count - 1) }
        if (!training || time == null || count < 2) return even.map { MealTime(round(it), TrainingSlot.NORMAL) }

        val session = trainingMinute(time)
        val pre = session - BEFORE
        val post = session + AFTER
        val slots = MutableList(count) { TrainingSlot.NORMAL }
        val minutes = even.toMutableList()

        // Training before breakfast: the first meal is the one after it.
        if (pre < FIRST - 60) {
            minutes[0] = post
            slots[0] = TrainingSlot.AFTER_TRAINING
            for (i in 1 until count) minutes[i] = maxOf(minutes[i], minutes[i - 1] + GAP)
        } else {
            // The meal closest to the pre-training time takes it; the next one comes after.
            val p = minutes.indices.minBy { kotlin.math.abs(minutes[it] - pre) }.coerceAtMost(count - 2)
            minutes[p] = pre
            slots[p] = TrainingSlot.BEFORE_TRAINING
            minutes[p + 1] = post
            slots[p + 1] = TrainingSlot.AFTER_TRAINING
            for (i in p - 1 downTo 0) minutes[i] = minOf(minutes[i], minutes[i + 1] - GAP)
            for (i in p + 2 until count) minutes[i] = maxOf(minutes[i], minutes[i - 1] + GAP)
        }
        return minutes.zip(slots).map { (m, s) -> MealTime(round(m.coerceIn(6 * 60, 23 * 60 + 30)), s) }
    }

    /** Glasses of 250 ml for [litres] of water. */
    fun glasses(litres: Double): Int = ceil(litres * 4).toInt().coerceIn(4, 20)

    /** Water drunk and the day's goal: "0 / 3 L", "1.25 / 2.8 L". */
    fun waterLine(glasses: Int, litres: Double): String {
        fun short(hundredths: Int): String {
            val rest = hundredths % 100
            val tail = if (rest == 0) "" else if (rest % 10 == 0) ".${rest / 10}" else "." + rest.toString().padStart(2, '0')
            return "${hundredths / 100}$tail"
        }
        return "${short(glasses * 25)} / ${short((litres * 10).roundToInt() * 10)} L"
    }

    /** Everything the [days] ask for, summed by food and grouped the way a shop is. */
    fun shoppingList(days: List<DayPlan>): Map<FoodGroup?, List<ShoppingItem>> =
        days.flatMap { it.meals }.flatMap { it.items }
            .groupBy { it.food }
            .map { (food, portions) -> ShoppingItem(food, nice(portions.sumOf { it.grams })) }
            .sortedBy { it.food }
            .groupBy { FoodLibrary.byName(it.food)?.group }
            .toList()
            .sortedBy { (group, _) -> group?.ordinal ?: Int.MAX_VALUE }
            .toMap()

    /** A shop amount: to the nearest 50 g, or 100 g past a kilo. */
    private fun nice(grams: Int): Int = if (grams >= 1000) ((grams / 100.0).roundToInt() * 100) else maxOf(50, (grams / 50.0).roundToInt() * 50)

    /** To the nearest quarter hour, so times read like a plan. */
    private fun round(minutes: Int): Int = (minutes / 15.0).roundToInt() * 15
}
