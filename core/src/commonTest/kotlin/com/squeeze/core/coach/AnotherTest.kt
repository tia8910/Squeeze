package com.squeeze.core.coach

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class AnotherTest {

    @Test
    fun `a line with one wording can be said again and again`() {
        var last: String? = null
        repeat(5) {
            last = another(listOf("The light is behind you."), last)
            assertEquals("The light is behind you.", last)
        }
    }

    @Test
    fun `a line with more wordings is not said the same way twice running`() {
        val pool = listOf("Got it.", "Nice one.", "That's it.")
        var last: String? = null
        repeat(200) {
            val next = another(pool, last)
            assertNotEquals(last, next)
            last = next
        }
    }

    @Test
    fun `nothing to say is null and not an error`() = assertNull(another(emptyList(), "x"))
}
