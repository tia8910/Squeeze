package com.squeeze.core.brain

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WhatIfTest {
    /** 18% to 14% at 80 kg, losing 0.25 points a week: 16 weeks away. */
    private val cut = WhatIfBase(RoadUnit.BODY_FAT, 1000, 18.0, 14.0, -0.25, true, 0.57, 82.0 / 80.0, 350)

    @Test
    fun noChangeIsThePresentPace() = assertEquals(WhatIfResult(1000L + 112, 0, -0.25, false), WhatIf.arrival(cut, 0, 0))

    @Test
    fun bothLeversBringTheDayCloser() {
        val session = WhatIf.arrival(cut, 1, 0)
        val food = WhatIf.arrival(cut, 0, 150)
        assertTrue(assertNotNull(session.daysSooner) > 0)
        assertTrue(assertNotNull(food.daysSooner) > session.daysSooner!!)
        assertTrue(WhatIf.arrival(cut, 1, 150).day!! < food.day!!)
    }

    @Test
    fun nothingGoesPastTheHealthyPace() {
        val r = WhatIf.arrival(cut, 3, 300)
        assertTrue(r.capped)
        assertEquals(0.57, abs(r.perWeek), 1e-9)
    }

    @Test
    fun aFlatPaceHasNoDateUntilSomethingChanges() {
        val flat = cut.copy(perWeek = 0.0)
        assertNull(WhatIf.arrival(flat, 0, 0).day)
        val r = WhatIf.arrival(flat, 0, 250)
        assertNotNull(r.day)
        assertNull(r.daysSooner)
    }

    @Test
    fun aGainIsMovedByFoodAndNotByExtraSessions() {
        val gain = WhatIfBase(RoadUnit.WEIGHT, 1000, 70.0, 74.0, 0.15, true, 0.25, 1.0, 350)
        assertEquals(0, WhatIf.arrival(gain, 3, 0).daysSooner)
        assertTrue(WhatIf.arrival(gain, 0, 50).daysSooner!! > 0)
    }
}
