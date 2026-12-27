package com.squeeze.core.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SportSessionTest {

    @Test
    fun theSportsYouDoComeFirst() {
        val o = SportSession.order(listOf(Sport.YOGA, Sport.STRENGTH, Sport.PADEL, Sport.PADEL, Sport.HYROX))
        assertEquals(listOf(Sport.PADEL, Sport.YOGA, Sport.HYROX, Sport.RUNNING), o.take(4))
        assertFalse(Sport.STRENGTH in o)
        assertEquals(Sport.entries.size - 1, o.distinct().size)
        assertEquals(o.size, o.distinct().size)
    }

    @Test
    fun paceReadsTheWayTheSportDoes() {
        assertEquals("5:24 / km", SportSession.pace(Sport.RUNNING, 5.0, 27))
        assertEquals("24.5 km/h", SportSession.pace(Sport.CYCLING, 24.5, 60))
        assertEquals("2:00 / 100 m", SportSession.pace(Sport.SWIMMING, 1.5, 30))
        assertEquals("2:00 / 500 m", SportSession.pace(Sport.ROWING, 5.0, 20))
    }

    @Test
    fun noDistanceNoPace() {
        assertNull(SportSession.pace(Sport.RUNNING, null, 30))
        assertNull(SportSession.pace(Sport.RUNNING, 0.0, 30))
        assertNull(SportSession.pace(Sport.FOOTBALL, 5.0, 30))
    }
}
