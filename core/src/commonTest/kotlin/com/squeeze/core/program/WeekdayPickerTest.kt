package com.squeeze.core.program

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WeekdayPickerTest {
    @Test
    fun sameCountKeepsTheDays() {
        assertEquals(listOf(0, 2, 4), WeekdayPicker.resize(listOf(4, 0, 2), 3))
    }

    @Test
    fun addingADayFillsTheLongestGap() {
        // Mon, Wed, Fri: the weekend is the longest stretch without training.
        val four = WeekdayPicker.resize(listOf(0, 2, 4), 4)
        assertEquals(4, four.size)
        assertTrue(four.containsAll(listOf(0, 2, 4)))
        assertTrue(four.single { it !in listOf(0, 2, 4) } in 5..6)
    }

    @Test
    fun removingADayKeepsTheWeekSpread() {
        // Mon, Tue, Thu, Sat down to three: Mon and Tue are back to back, so one of them goes.
        val three = WeekdayPicker.resize(listOf(0, 1, 3, 5), 3)
        assertEquals(3, three.size)
        assertTrue(3 in three && 5 in three)
    }

    @Test
    fun countMatchesWhateverIsAsked() {
        for (n in 0..7) {
            assertEquals(n, WeekdayPicker.resize(listOf(1, 3), n).size)
            assertEquals(n, WeekdayPicker.resize(emptyList(), n).size)
        }
    }

    @Test
    fun spreadIsEven() {
        assertEquals(listOf(0, 2, 4), WeekdayPicker.spread(3))
        assertEquals(listOf(0, 1, 3, 5), WeekdayPicker.spread(4))
    }
}
