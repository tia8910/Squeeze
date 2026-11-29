package com.squeeze.core.nutrition

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FoodFinderTest {

    @AfterTest
    fun reset() {
        FoodLibrary.custom = emptyList()
    }

    @Test
    fun `egyptian arabic names are found, with or without the article`() {
        assertEquals("Falafel (taameya)", assertNotNull(FoodFinder.find("طعمية")).reference.name)
        assertEquals("Ful medames", assertNotNull(FoodFinder.find("الفول")).reference.name)
        assertEquals("Tilapia", assertNotNull(FoodFinder.find("سمك بلطي")).reference.name)
        assertEquals("Baladi bread", assertNotNull(FoodFinder.find("عيش بلدى")).reference.name)
    }

    @Test
    fun `english names survive case and small typos`() {
        assertEquals("Koshary", assertNotNull(FoodFinder.find("Koshari")).reference.name)
        assertEquals("Halloumi", assertNotNull(FoodFinder.find("haloumi")).reference.name)
    }

    @Test
    fun `nonsense finds nothing`() {
        assertNull(FoodFinder.find("xqzt"))
        assertNull(FoodFinder.find("a"))
    }

    @Test
    fun `role follows where the calories come from`() {
        assertEquals(FoodRole.PROTEIN, FoodFinder.build("Tilapia", FoodGroup.FISH_SEAFOOD, 26.0, 0.0, 2.7).role)
        assertEquals(FoodRole.CARB, FoodFinder.build("Dates", FoodGroup.FRUIT, 2.5, 75.0, 0.4).role)
        assertEquals(FoodRole.FAT, FoodFinder.build("Tahini", FoodGroup.NUTS_SEEDS, 17.0, 21.0, 54.0).role)
    }

    @Test
    fun `a label that cannot be a food is refused`() {
        assertNull(FoodFinder.fromLabel("Bar", FoodGroup.GRAINS, 30.0, 60.0, 20.0))
        assertNull(FoodFinder.fromLabel("Bar", FoodGroup.GRAINS, -1.0, 60.0, 20.0))
        assertNull(FoodFinder.fromLabel(" ", FoodGroup.GRAINS, 10.0, 60.0, 20.0))
        assertNotNull(FoodFinder.fromLabel("Protein bar", FoodGroup.GRAINS, 20.0, 40.0, 10.0))
    }

    @Test
    fun `an added favourite is built into the week`() {
        val ful = FoodFinder.toFood(assertNotNull(FoodFinder.find("فول")).reference)
        FoodLibrary.custom = listOf(ful)
        val day = Macros(calories = 2500, proteinG = 160, carbsG = 300, fatG = 70)
        val meals = MealBuilder.build(day, favourites = setOf(ful.name))
        assertTrue(meals.any { meal -> meal.items.any { it.food == ful.name } })
    }
}
