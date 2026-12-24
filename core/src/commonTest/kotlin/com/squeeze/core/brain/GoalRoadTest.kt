package com.squeeze.core.brain

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalRoadTest {

    private val today = 20_005L

    /** 20% to 14% over twelve weeks, four weeks in and exactly on the line at 18%. */
    private fun input(current: Double = 18.0, pace: Double? = -0.5, sd: Double = 0.05, significant: Boolean = true) = RoadInput(
        today = today, unit = RoadUnit.BODY_FAT,
        originValue = 20.0, anchorDay = today - 28, anchorValue = 20.0,
        current = current, currentStdDev = 0.3, target = 14.0, deadline = today + 56,
        readings = listOf(today - 28 to 20.0, today - 21 to 19.5, today - 14 to 19.0, today - 7 to 18.5, today to current),
        pace = pace?.let { Pace(it, sd, significant, 5, 28) },
        safePerWeek = 0.6, healthyTarget = 14.0,
        week = RoadWeek(sessionsDone = 1, sessionsPlanned = 4, proteinDays = 3),
    )

    @Test
    fun onTheLineIsOnTheRoad() {
        val p = GoalRoad.plan(input())
        assertEquals(RoadStatus.ON_ROAD, p.status)
        assertTrue(p.reroutes.isEmpty())
        assertEquals(1 / 3.0, p.progress, 0.01)
        assertTrue(assertNotNull(p.chance) >= 50)
    }

    @Test
    fun theRoadEndsAtTheTargetOnTheDate() {
        val last = GoalRoad.plan(input()).checkpoints.last()
        assertTrue(last.finish)
        assertEquals(14.0, last.value, 1e-9)
        assertEquals(today + 56, last.day)
    }

    @Test
    fun passedStopsAreReachedAndExactlyOneIsNext() {
        val c = GoalRoad.plan(input()).checkpoints
        assertEquals(8, c.size)
        assertTrue(c.filter { it.day < today }.all { it.state == CheckpointState.REACHED })
        assertEquals(1, c.count { it.state == CheckpointState.NEXT })
    }

    @Test
    fun aMissedStopIsSaidAndOneWithNoReadingIsNotCalledMissed() {
        val late = GoalRoad.plan(input(current = 19.8).copy(readings = listOf(today - 28 to 20.0, today - 18 to 19.9, today - 4 to 19.8)))
        assertTrue(late.checkpoints.any { it.state == CheckpointState.MISSED })
        val none = GoalRoad.plan(input(current = 19.8).copy(readings = emptyList()))
        assertTrue(none.checkpoints.filter { it.day < today }.all { it.state == CheckpointState.UNREAD })
    }

    @Test
    fun tooSlowOffersADateItsOwnPaceKeeps() {
        val p = GoalRoad.plan(input(pace = -0.25))
        assertEquals(RoadStatus.SLIPPING, p.status)
        val r = p.reroutes.first()
        assertEquals(14.0, r.target)
        assertEquals(today + 16 * 7, r.deadline)
        assertTrue(assertNotNull(p.chance) <= 10)
    }

    @Test
    fun everyRerouteIsHealthyAndPutsTheUserBackOnTheRoad() {
        val cases = listOf(
            input(pace = -0.25), input(pace = 0.3), input(pace = -0.05), input(pace = -0.02, significant = false),
            input().copy(deadline = today + 14), input().copy(deadline = today - 3), input(pace = null).copy(deadline = today + 20),
            input().copy(target = 6.0, healthyTarget = 10.0),
        )
        cases.forEachIndexed { n, i ->
            val p = GoalRoad.plan(i)
            assertTrue(p.status.needsRoute, "case $n is ${p.status}")
            assertTrue(p.reroutes.isNotEmpty(), "case $n has no way back")
            p.reroutes.forEach { r ->
                val perWeek = abs(r.target - i.current) / ((r.deadline - today) / 7.0)
                assertTrue(perWeek <= i.safePerWeek + 1e-9, "case $n: ${r.title} needs $perWeek")
                val after = GoalRoad.plan(i.copy(target = r.target, healthyTarget = r.target, deadline = r.deadline, anchorDay = today, anchorValue = i.current, pace = null))
                assertEquals(RoadStatus.STARTING, after.status, "case $n: ${r.title}")
            }
        }
    }

    @Test
    fun theOwnPaceRouteIsOnTheRoadOnceTaken() {
        val i = input(pace = -0.25)
        val r = GoalRoad.plan(i).reroutes.first()
        val after = GoalRoad.plan(i.copy(deadline = r.deadline, anchorDay = today, anchorValue = i.current))
        assertEquals(RoadStatus.ON_ROAD, after.status)
        // The journey so far is kept: only the date moved.
        assertEquals(1 / 3.0, after.progress, 0.01)
    }

    @Test
    fun movingAwayIsOffTheRoad() = assertEquals(RoadStatus.OFF_ROAD, GoalRoad.plan(input(pace = 0.3)).status)

    @Test
    fun aFlatLineIsNotCalledTooEarly() {
        assertEquals(RoadStatus.SLIPPING, GoalRoad.plan(input(pace = -0.02, significant = false)).status)
        assertEquals(RoadStatus.STARTING, GoalRoad.plan(input(pace = null)).status)
        assertNull(GoalRoad.plan(input(pace = null)).chance)
    }

    @Test
    fun atTheTargetTheRoadIsDone() {
        val p = GoalRoad.plan(input(current = 14.2))
        assertEquals(RoadStatus.ARRIVED, p.status)
        assertEquals(1.0, p.progress)
        assertTrue(p.checkpoints.all { it.state == CheckpointState.REACHED })
        assertEquals(RoadStatus.ARRIVED, GoalRoad.plan(input(current = 13.0)).status)
    }

    @Test
    fun aWeightGainWorksTheSameWay() {
        val p = GoalRoad.plan(
            RoadInput(
                today, RoadUnit.WEIGHT, 70.0, today - 28, 70.0, 70.8, 0.3, 74.0, today + 112,
                listOf(today - 28 to 70.0, today to 70.8), Pace(0.2, 0.03, true, 5, 28), 0.3, 74.0, RoadWeek(2, 3),
            ),
        )
        assertEquals(RoadStatus.ON_ROAD, p.status)
        assertEquals(0.2, p.progress, 0.01)
        assertTrue(p.headline.contains(" kg"))
    }

    @Test
    fun theKeyMissionIsTheOneFurthestBehind() {
        val m = GoalRoad.plan(input()).missions
        assertEquals(MissionKind.SESSIONS, m.single { it.key }.kind)
        val done = GoalRoad.plan(input().copy(week = RoadWeek(4, 4, 5, true))).missions
        assertTrue(done.all { it.complete && !it.key })
    }

    @Test
    fun aTargetSetWhileStandingOnItStartsAgainOnceTheBodyMovedOff() {
        val fat = RoadUnit.BODY_FAT
        assertTrue(GoalRoad.outgrown(fat, origin = 8.9, target = 9.0, current = 11.1))
        assertTrue(GoalRoad.outgrown(fat, origin = 8.0, target = 9.0, current = 11.1))
        assertTrue(GoalRoad.outgrown(RoadUnit.WEIGHT, origin = 75.0, target = 75.0, current = 78.0))
        // There, on the way, or past it from the side the user came from: the same road.
        assertTrue(!GoalRoad.outgrown(fat, origin = 8.9, target = 9.0, current = 9.2))
        assertTrue(!GoalRoad.outgrown(fat, origin = 20.0, target = 14.0, current = 18.0))
        assertTrue(!GoalRoad.outgrown(fat, origin = 20.0, target = 14.0, current = 12.0))
        assertTrue(!GoalRoad.outgrown(RoadUnit.WEIGHT, origin = 70.0, target = 75.0, current = 77.0))
        val again = GoalRoad.plan(input(current = 11.1).copy(originValue = 11.1, anchorValue = 11.1, anchorDay = today, target = 9.0, healthyTarget = 9.0, deadline = today + 84))
        assertTrue(again.status != RoadStatus.ARRIVED)
    }
}
