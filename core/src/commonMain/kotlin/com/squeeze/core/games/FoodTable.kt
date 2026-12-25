package com.squeeze.core.games

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** A food in the plate game, for the portion written on it. */
class GameFood(val name: String, val portion: String, val protein: Int, val kcal: Int, val meat: Boolean = false)

/** Six foods and what the plate has to reach: at least [protein] grams within [kcal] calories. */
class FoodRound(val foods: List<GameFood>, val protein: Int, val kcal: Int, val meatless: Boolean) {
    fun solvedBy(picked: List<GameFood>) = picked.isNotEmpty() && picked.sumOf { it.protein } >= protein && picked.sumOf { it.kcal } <= kcal
}

/** Deals plates that can always be solved: the goal is taken from foods that are on the table. */
object FoodTable {
    const val MOST = 3

    val FOODS = listOf(
        GameFood("Chicken breast", "150 g", 46, 248, meat = true),
        GameFood("Two eggs", "Boiled", 12, 143),
        GameFood("Greek yogurt", "200 g, fat free", 20, 120),
        GameFood("Tuna", "A drained can, 120 g", 30, 140, meat = true),
        GameFood("Cooked lentils", "200 g", 18, 230),
        GameFood("Cooked rice", "160 g", 4, 205),
        GameFood("Fava beans", "170 g", 13, 187),
        GameFood("Peanut butter", "Two spoons", 7, 190),
        GameFood("Banana", "Medium", 1, 105),
        GameFood("Cottage cheese", "100 g", 11, 98),
        GameFood("Salmon", "150 g", 33, 310, meat = true),
        GameFood("Lean beef", "150 g", 39, 320, meat = true),
        GameFood("Shrimp", "150 g", 36, 150, meat = true),
        GameFood("Cooked chickpeas", "160 g", 14, 265),
        GameFood("Boiled potatoes", "200 g", 4, 174),
        GameFood("Dry oats", "50 g", 7, 190),
        GameFood("Almonds", "30 g", 6, 174),
        GameFood("Low fat milk", "A cup, 250 ml", 8, 105),
        GameFood("Brown bread", "Two slices", 7, 160),
        GameFood("Apple", "Medium", 0, 95),
    )

    /** Every plate of one to three of [foods]. */
    fun plates(foods: List<GameFood>): List<List<GameFood>> = buildList {
        for (a in foods.indices) {
            add(listOf(foods[a]))
            for (b in a + 1 until foods.size) {
                add(listOf(foods[a], foods[b]))
                for (c in b + 1 until foods.size) add(listOf(foods[a], foods[b], foods[c]))
            }
        }
    }

    /** The higher the [level], the fewer plates that make it. */
    fun deal(level: Int, random: Random = Random.Default): FoodRound {
        while (true) {
            val meatless = level > 2 && random.nextFloat() < .3f
            val six = FOODS.filter { !meatless || !it.meat }.shuffled(random).take(6)
            val all = plates(six)
            val pick = all.filter { p -> p.sumOf { it.protein } in 25..75 && p.sumOf { it.kcal } <= 750 }.randomOrNull(random) ?: continue
            val protein = (floor(pick.sumOf { it.protein } * min(.98, .82 + level * .02) / 5) * 5).toInt()
            val kcal = (ceil(pick.sumOf { it.kcal } * max(1.05, 1.4 - level * .04) / 10) * 10).toInt()
            val round = FoodRound(six, protein, kcal, meatless)
            // Too many right answers and any guess will do.
            if (all.count(round::solvedBy).toDouble() / all.size <= max(.08, .3 - level * .03)) return round
        }
    }
}
