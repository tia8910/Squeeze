package com.squeeze.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class DigitsTest {
    @Test
    fun western_digits_are_left_alone() = assertEquals("72.5", "72.5".latinDigits())

    @Test
    fun arabic_indic_digits_and_separator_become_western() = assertEquals("72.5", "٧٢٫٥".latinDigits())

    @Test
    fun persian_digits_become_western() = assertEquals("1990", "۱۹۹۰".latinDigits())

    @Test
    fun arabic_thousands_separator_is_dropped() = assertEquals("2140", "٢٬١٤٠".latinDigits())
}
