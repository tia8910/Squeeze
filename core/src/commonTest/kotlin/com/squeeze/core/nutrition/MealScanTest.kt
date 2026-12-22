package com.squeeze.core.nutrition

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MealScanTest {

    private val w = PlateCutter.WIDTH

    /** A round white plate of radius [r] on a wooden table, with food painted on it. */
    private fun plate(r: Double = 66.0, china: Int = 0xE8E8EA, food: (Int, Int) -> Int? = { _, _ -> null }): IntArray {
        val rnd = Random(4)
        return IntArray(w * w) { i ->
            val x = i % w; val y = i / w
            val d = hypot(x - 80.0, y - 80.0)
            val grain = rnd.nextInt(-5, 6)
            fun shade(c: Int, by: Int) = (0..2).fold(0) { out, k -> out or (((c shr (8 * k) and 255) + by).coerceIn(0, 255) shl (8 * k)) }
            when {
                d < r - 6 -> food(x, y)?.let { shade(it, rnd.nextInt(-14, 15)) } ?: china
                d < r -> china
                else -> shade(0x7A5230, grain)
            }
        }
    }

    private fun disc(x: Int, y: Int, cx: Int, cy: Int, r: Int) = hypot((x - cx).toDouble(), (y - cy).toDouble()) < r
    private val ring = PlateRing(80.0, 80.0, 66.0)

    @Test
    fun `an empty plate has nothing on it`() = assertTrue(PlateCutter.cut(plate(), ring).patches.isEmpty())

    @Test
    fun `two foods come apart with their own areas`() {
        val cut = PlateCutter.cut(plate { x, y -> if (disc(x, y, 58, 80, 18)) 0xB5642A else if (disc(x, y, 105, 80, 14)) 0x3E8A34 else null }, ring)
        assertEquals(2, cut.patches.size)
        val (big, small) = cut.patches.sortedByDescending { it.area }
        assertTrue(abs(big.area / (PI * 18 * 18) - 1) < 0.2, "${big.area}")
        assertTrue(abs(small.area / (PI * 14 * 14) - 1) < 0.25, "${small.area}")
        assertTrue(big.right < small.left)
        assertEquals(0.0, cut.overEdge)
    }

    @Test
    fun `white rice on white china is found by its grain`() {
        val rnd = Random(9)
        val cut = PlateCutter.cut(plate { x, y -> if (disc(x, y, 80, 80, 22)) (190 + rnd.nextInt(60)).let { it shl 16 or (it shl 8) or it } else null }, ring)
        assertTrue(cut.patches.isNotEmpty() && cut.patches.sumOf { it.area } > 900, "${cut.patches.map { it.area }}")
    }

    @Test
    fun `the plate is found without a ring and a loose ring settles on it`() {
        val picture = plate { x, y -> if (disc(x, y, 80, 80, 20)) 0xB5642A else null }
        for (start in listOf(null, PlateRing(84.0, 77.0, 61.0))) {
            val r = PlateCutter.cut(picture, start).ring
            assertTrue(abs(r.r - 66) < 4 && hypot(r.x - 80, r.y - 80) < 4, "$start gave $r")
        }
    }

    @Test
    fun `food past the edge of the plate is noticed`() {
        val cut = PlateCutter.cut(IntArray(w * w) { i -> if (i % w > 80) 0xB5642A + (i * 7919 % 40) else 0xE8E8EA }, ring)
        assertTrue(cut.overEdge > 0.2, "${cut.overEdge}")
    }

    // ── Names and weights ────────────────────────────────────────────────────────────────

    private fun v(vararg on: Pair<Int, Double>) = DoubleArray(16).also { d -> on.forEach { (i, x) -> d[i] = x } }
    private val foods = listOf(
        ScanFood("Chicken breast", listOf(v(0 to 1.0)), 45.0, poured = false, dish = false),
        ScanFood("Broccoli", listOf(v(1 to 1.0)), 25.0, poured = false, dish = false),
        ScanFood("Pizza", listOf(v(2 to 1.0)), 36.0, poured = false, dish = true),
        ScanFood("Soup", listOf(v(3 to 1.0)), null, poured = true, dish = true),
        ScanFood(MealReader.NONE, listOf(v(4 to 1.0)), null, poured = false, dish = false),
    )
    private fun twoFoods() = PlateCutter.cut(plate { x, y -> if (disc(x, y, 58, 80, 18)) 0xB5642A else if (disc(x, y, 105, 80, 14)) 0x3E8A34 else null }, ring).let { c ->
        PlateCut(c.ring, c.patches.sortedByDescending { it.area }, c.covered, c.overEdge)
    }

    @Test
    fun `a plate is named and weighed at the plate's scale`() {
        val cut = twoFoods()
        val meal = MealReader.read(cut, listOf(v(0 to 1.0), v(1 to 1.0)), null, PlateSize.DINNER, foods)
        assertEquals(listOf("Chicken breast", "Broccoli"), meal.map { it.name })
        assertTrue(meal.all { it.sure })
        // A disc of 18 pixels on a plate of 66 that is 26 cm across: 39.5 cm2.
        assertTrue(abs(meal[0].areaCm2 - 39.5) < 7, "${meal[0].areaCm2}")
        assertTrue(meal[0].grams in 28..45, "${meal[0].grams}")
        // The same picture on a larger plate is more food.
        assertTrue(MealReader.read(cut, listOf(v(0 to 1.0), v(1 to 1.0)), null, PlateSize.LARGE, foods)[0].grams > meal[0].grams)
    }

    @Test
    fun `pieces of one food are one entry and a dish is not taken apart`() {
        val cut = twoFoods()
        assertEquals(1, MealReader.read(cut, listOf(v(0 to 1.0), v(0 to 1.0)), null, PlateSize.DINNER, foods).size)
        val unsure = v(0 to 0.708, 1 to 0.706)
        assertEquals(listOf("Pizza"), MealReader.read(cut, listOf(unsure, unsure), v(2 to 1.0), PlateSize.DINNER, foods).map { it.name })
        // Pieces that are surely something else win over the look of the whole.
        assertEquals(2, MealReader.read(cut, listOf(v(0 to 1.0), v(1 to 1.0)), v(2 to 1.0), PlateSize.DINNER, foods).size)
        val soup = MealReader.read(cut, listOf(v(0 to 1.0), v(1 to 1.0)), v(3 to 1.0), PlateSize.BOWL, foods).single()
        assertTrue(soup.poured && soup.grams == FoodReader.named("Soup")!!.portion)
    }

    @Test
    fun `nothing is never offered as a food`() {
        assertTrue(MealReader.names(v(4 to 1.0), foods).none { it.name == MealReader.NONE })
        assertTrue(MealReader.names(DoubleArray(16), foods).isEmpty())
    }

    @Test
    fun `a correction is remembered for the same food and not for another`() {
        val mine = v(0 to 0.8, 5 to 0.6)
        val memory = MealMemory().named("Grandma's kofta", mine)
        val again = MealReader.names(v(0 to 0.82, 5 to 0.58), foods, memory)
        assertEquals("Grandma's kofta", again.first().name)
        assertTrue(again.first().mine)
        assertEquals("Broccoli", MealReader.names(v(1 to 1.0), foods, memory).first().name)
        // The last word on a picture counts.
        assertEquals("Turkey", MealReader.names(mine, foods, memory.named("Turkey", mine)).first().name)
        assertEquals(MealMemory.MOST, (0..400).fold(MealMemory()) { m, i -> m.named("f$i", DoubleArray(500) { if (it == i) 1.0 else 0.0 }) }.seen.size)
    }

    @Test
    fun `it learns how much this user serves, a step at a time`() {
        var m = MealMemory()
        val food = foods[0]
        val first = MealReader.grams(food, 50.0, 0.2, m)
        repeat(6) { m = m.weighed(food.name, MealReader.grams(food, 50.0, 0.2, m), 90) }
        assertEquals(45, first)
        assertTrue(abs(MealReader.grams(food, 50.0, 0.2, m) - 90) <= 5)
        val one = MealMemory().weighed(food.name, 45, 90)
        assertTrue(MealReader.grams(food, 50.0, 0.2, one) in 60..70)
        assertEquals(1.0, m.portion("Broccoli"))
        assertFalse(m.weighed("Broccoli", 10, 100000).portion("Broccoli") > 2.5)
    }
}
