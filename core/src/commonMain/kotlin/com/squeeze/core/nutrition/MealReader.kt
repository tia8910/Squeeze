package com.squeeze.core.nutrition

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * One food the scan can name.
 *
 * @param load grams that cover 50 cm² of plate, seen from above; null for what comes in a bowl or glass
 * @param poured in a bowl or a glass: the picture shows its surface, so the size is asked for
 * @param dish a whole dish, which can fill a plate by itself
 */
class ScanFood(val name: String, val vectors: List<DoubleArray>, val load: Double?, val poured: Boolean, val dish: Boolean)

/** A name and how likely it is, 0 to 1. [mine] when it is known from the user's own corrections. */
data class FoodGuess(val name: String, val chance: Double, val mine: Boolean = false)

/** @param patches which of the plate's patches this food is, for showing where it was seen */
data class ScannedFood(
    val guesses: List<FoodGuess>,
    val areaCm2: Double,
    val grams: Int,
    val patches: List<Int>,
    val poured: Boolean = false,
) {
    val name: String get() = guesses.first().name

    /** Sure enough not to ask. On the test plates such a name was right about nine times in ten. */
    val sure: Boolean get() = guesses.first().let { it.mine || it.chance >= MealReader.SURE }
}

/** The plates and bowls the ring can stand for. The size of the plate is the scale of the scan. */
enum class PlateSize(val label: String, val cm: Double) {
    BOWL("Bowl", 16.0),
    SMALL("Small plate", 20.0),
    DINNER("Dinner plate", 26.0),
    LARGE("Large plate", 30.0),
}

/**
 * Names the foods on a plate and works out what they weigh.
 *
 * A name comes from the on-device image model: each food has a few vectors, and a patch gets the
 * food whose closest vector fits best. Weight comes from the area the food covers, at the scale
 * the plate gives, and from how heavy that food lies on a plate, measured on weighed plates.
 *
 * What the user corrects is remembered on the phone (see [MealMemory]) and outranks both.
 */
object MealReader {

    const val NONE = "__none__"
    const val SURE = 0.80

    /** The model's own temperature. */
    private const val SCALE = 100.0
    private const val EXPONENT = 1.1

    /** A whole-plate name has to be this likely before the pieces are taken as one dish. */
    private const val WHOLE = 0.8

    /** What [vector] looks like most, likeliest first. "Nothing" is left out: food was found there. */
    fun names(vector: DoubleArray, foods: List<ScanFood>, memory: MealMemory = MealMemory()): List<FoodGuess> {
        val unit = unit(vector) ?: return emptyList()
        val scores = foods.filter { it.name != NONE }.map { f -> f to f.vectors.maxOf { dot(it, unit) } }
        if (scores.isEmpty()) return emptyList()
        val top = scores.maxOf { it.second }
        val weights = scores.map { (f, s) -> f.name to exp(SCALE * (s - top)) }
        val sum = weights.sumOf { it.second }
        val seen = weights.map { FoodGuess(it.first, it.second / sum) }.sortedByDescending { it.chance }.take(6)
        val known = memory.recall(unit) ?: return seen
        return listOf(FoodGuess(known, 1.0, mine = true)) + seen.filter { it.name != known }.take(5)
    }

    /** Two looks at one food, close and a little wider, as one vector. */
    fun together(a: DoubleArray?, b: DoubleArray?): DoubleArray? {
        val x = a?.let(::unit)
        val y = b?.let(::unit)
        if (x == null || y == null) return x ?: y
        return unit(DoubleArray(x.size) { x[it] + y[it] })
    }

    /**
     * Grams of a food that covers [areaCm2].
     *
     * @param covered the share of the plate under food: a full plate is also a higher one
     */
    fun grams(food: ScanFood?, areaCm2: Double, covered: Double, memory: MealMemory = MealMemory()): Int {
        val load = food?.load ?: USUAL
        val g = load * (areaCm2 / 50).pow(EXPONENT) * (1 + 0.6 * max(covered - 0.25, 0.0)) * memory.portion(food?.name)
        return ((g / 5).roundToInt() * 5).coerceIn(5, 1500)
    }

    /** For a food the user added: about what most cooked food weighs. */
    private const val USUAL = 40.0

    /**
     * The meal: one entry for each food, its patches put together.
     *
     * @param patches a vector for each of the plate's patches, null where the model gave none
     * @param whole the vector of the whole plate
     */
    fun read(cut: PlateCut, patches: List<DoubleArray?>, whole: DoubleArray?, size: PlateSize, foods: List<ScanFood>, memory: MealMemory = MealMemory()): List<ScannedFood> {
        val byName = foods.associateBy { it.name }
        val scale = (size.cm / 2 / cut.ring.r).pow(2)
        val all = cut.patches.sumOf { it.area } * scale
        fun entry(guesses: List<FoodGuess>, area: Double, at: List<Int>): ScannedFood {
            val f = byName[guesses.first().name]
            return ScannedFood(guesses, area, if (f?.poured == true) FoodReader.named(f.name)?.portion ?: 250 else grams(f, area, cut.covered, memory), at, f?.poured == true)
        }
        val plate = whole?.let { names(it, foods, memory) }.orEmpty()
        val named = cut.patches.indices.mapNotNull { i -> patches.getOrNull(i)?.let { v -> names(v, foods, memory).takeIf { it.isNotEmpty() }?.let { i to it } } }
        val first = plate.firstOrNull()
        val f = first?.let { byName[it.name] }
        // A pizza is not cheese beside tomato: when the plate as a whole is surely one dish, and its
        // pieces do not surely say otherwise, it is one dish. A soup is always the whole bowl.
        if (first != null && (first.mine || f?.dish == true && first.chance >= WHOLE)) {
            val against = named.filter { (_, g) -> g.first().name != first.name && g.first().chance >= SURE && (g.firstOrNull { it.name == first.name }?.chance ?: 0.0) < 0.05 }.sumOf { (i, _) -> cut.patches[i].area }
            if (f?.poured == true || against < 0.35 * max(cut.patches.sumOf { it.area }, 1)) return listOf(entry(plate, all, cut.patches.indices.toList()))
        }
        if (named.isEmpty()) return if (plate.isEmpty()) emptyList() else listOf(entry(plate, all, cut.patches.indices.toList()))
        return named.groupBy { it.second.first().name }.values.map { same ->
            val area = same.sumOf { (i, _) -> cut.patches[i].area }
            entry(same.maxByOrNull { (i, g) -> g.first().chance * cut.patches[i].area }!!.second, area * scale, same.map { it.first })
        }.sortedByDescending { it.grams }
    }

    /** The share of the picture's plate [ring] takes, in cm², for a [size] of plate. */
    fun plateCm2(size: PlateSize): Double = PI * (size.cm / 2).pow(2)

    internal fun unit(v: DoubleArray): DoubleArray? {
        val n = sqrt(v.sumOf { it * it })
        return if (n <= 0.0 || !n.isFinite()) null else DoubleArray(v.size) { v[it] / n }
    }

    internal fun dot(a: DoubleArray, b: DoubleArray): Double {
        var s = 0.0
        for (i in 0 until minOf(a.size, b.size)) s += a[i] * b[i]
        return s
    }
}

/**
 * What the user has taught the scan.
 *
 * @param seen foods the user named, with how each looked: a new picture this close to one is that
 *   food, whatever the model thinks. On test plates a match this strict was right 96% of the time.
 * @param portions how much of a food this user really serves against the estimate, as a factor
 */
data class MealMemory(val seen: List<Pair<String, DoubleArray>> = emptyList(), val portions: Map<String, Double> = emptyMap()) {

    fun recall(unit: DoubleArray): String? = seen.maxByOrNull { MealReader.dot(it.second, unit) }?.takeIf { MealReader.dot(it.second, unit) >= SAME }?.first

    fun portion(name: String?): Double = portions[name] ?: 1.0

    /** The user says this picture is [name]. The newest are kept, and a new word on the same picture replaces the old. */
    fun named(name: String, vector: DoubleArray): MealMemory {
        val u = MealReader.unit(vector) ?: return this
        return copy(seen = (seen.filter { MealReader.dot(it.second, u) < SAME } + (name to u)).takeLast(MOST))
    }

    /**
     * The scan said [guessed] grams (with the present factor in it) and the user set [real]. Half
     * of the difference is learnt each time, so one odd helping does not bend the rest.
     */
    fun weighed(name: String, guessed: Int, real: Int): MealMemory {
        if (guessed <= 0 || real <= 0) return this
        val now = portion(name)
        val next = exp(ln(now) + 0.5 * ln((real.toDouble() / guessed).coerceIn(0.25, 4.0)))
        return copy(portions = portions + (name to next.coerceIn(0.4, 2.5)))
    }

    companion object {
        const val SAME = 0.92
        const val MOST = 150
    }
}
