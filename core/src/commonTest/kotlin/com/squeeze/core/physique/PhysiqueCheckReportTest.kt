package com.squeeze.core.physique

import com.squeeze.core.model.Goal
import com.squeeze.core.scan.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhysiqueCheckReportTest {

    private fun result(
        at: Long = 1_000L,
        flexed: Boolean = false,
        scores: Map<MuscleGroup, Double> = mapOf(
            MuscleGroup.SHOULDERS to 0.78,
            MuscleGroup.CHEST to 0.55,
            MuscleGroup.ARMS to 0.25,
            MuscleGroup.ABS to 0.4,
            MuscleGroup.V_TAPER to 0.6,
            MuscleGroup.LEGS to 0.5,
        ),
        symmetry: Int? = 93,
        tilt: Double? = 4.5,
        frame: Double? = 1.5,
    ) = PhysiqueCheckResult(
        recordedAt = at,
        goal = Goal.HYPERTROPHY,
        female = false,
        flexed = flexed,
        posesCaptured = 3,
        posesTotal = 4,
        scores = scores,
        symmetry = symmetry,
        shoulderTiltDegrees = tilt,
        shoulderToHip = frame,
        poseMatch = 92,
        bodyFatPercent = 14.0,
    )

    @Test
    fun `a result comes back the same after it is kept`() {
        val r = result()
        assertEquals(r, PhysiqueCheckReports.decode(PhysiqueCheckReports.encode(r)))
        val bare = result(scores = emptyMap(), symmetry = null, tilt = null, frame = null)
        assertEquals(bare, PhysiqueCheckReports.decode(PhysiqueCheckReports.encode(bare)))
        assertNull(PhysiqueCheckReports.decode("not a report"))
    }

    @Test
    fun `posture is full marks when level and drops with the tilt`() {
        assertEquals(100, PhysiqueCheckReports.postureScore(0.8))
        assertEquals(88, PhysiqueCheckReports.postureScore(-3.0))
        assertEquals(0, PhysiqueCheckReports.postureScore(40.0))
        assertNull(PhysiqueCheckReports.postureScore(null))
    }

    @Test
    fun `the report names strengths and weak points from every part`() {
        val report = PhysiqueCheckReports.build(result())
        assertTrue(report.overall in 1..100)
        assertNotNull(report.muscularity)
        assertEquals(75, report.presentation)
        val strong = report.strengths.map { it.title }
        val weak = report.weakPoints.map { it.title }
        assertTrue("Shoulders" in strong, "$strong")
        assertTrue("Symmetry" in strong)
        assertTrue("Frame" in strong)
        assertTrue("Arms" in weak, "$weak")
        assertTrue("Posture" in weak)
        assertTrue(report.weakPoints.first { it.title == "Posture" }.detail.contains("left"))
        assertNull(report.change)
    }

    @Test
    fun `without a muscle read the score comes from the frame and the poses`() {
        val report = PhysiqueCheckReports.build(result(scores = emptyMap(), symmetry = 70, tilt = 0.5))
        assertNull(report.muscles)
        assertNull(report.muscularity)
        // Symmetry 70, posture 100, poses 75, weighted 0.25, 0.2 and 0.15.
        assertEquals(((70 * 0.25 + 100 * 0.2 + 75 * 0.15) / 0.6).toInt(), report.overall)
        assertTrue(report.weakPoints.any { it.title == "Symmetry" })
    }

    @Test
    fun `the change since last time compares muscles only when held the same way`() {
        val before = result(at = 1L, scores = mapOf(MuscleGroup.SHOULDERS to 0.5, MuscleGroup.CHEST to 0.44), symmetry = 85, tilt = 4.0)
        val now = result(at = 2L, scores = mapOf(MuscleGroup.SHOULDERS to 0.7, MuscleGroup.CHEST to 0.5), symmetry = 90, tilt = 1.0)
        val change = assertNotNull(PhysiqueCheckReports.build(now, before).change)
        assertTrue(change.sameStance)
        assertEquals(20, change.muscles[MuscleGroup.SHOULDERS])
        // Six points is within what two photos of one body differ by.
        assertEquals(0, change.muscles[MuscleGroup.CHEST])
        assertEquals(5, change.symmetry)
        assertEquals(18, change.posture)
        assertTrue(change.overall > 0)
        assertEquals(1L, change.previousAt)

        val flexedBefore = before.copy(flexed = true)
        val mixed = assertNotNull(PhysiqueCheckReports.build(now, flexedBefore).change)
        assertFalse(mixed.sameStance)
        assertTrue(mixed.muscles.isEmpty())
        assertNull(mixed.muscularity)
    }

    @Test
    fun `a group under clothing is kept as such, and is no weak point`() {
        val r = result(scores = mapOf(MuscleGroup.SHOULDERS to 0.7, MuscleGroup.ARMS to 0.2)).copy(hidden = setOf(MuscleGroup.LEGS, MuscleGroup.ARMS))
        val back = assertNotNull(PhysiqueCheckReports.decode(PhysiqueCheckReports.encode(r)))
        assertEquals(r.hidden, back.hidden)
        val report = PhysiqueCheckReports.build(back)
        assertTrue(report.weakPoints.none { it.title == "Arms" || it.title == "Legs" })
    }

    @Test
    fun `a pose's reading is the middle of its frames`() {
        val frames = listOf(
            LiveMetrics(90, 95, 1.4, 1.0),
            LiveMetrics(92, 20, 1.5, 9.0),
            LiveMetrics(94, 96, 1.45, 1.2),
        )
        val steady = assertNotNull(PhysiqueCheckReports.steady(frames))
        assertEquals(92, steady.match)
        assertEquals(95, steady.symmetry)
        assertEquals(1.45, steady.shoulderToHip)
        assertEquals(1.2, steady.shoulderTiltDegrees)
        assertNull(PhysiqueCheckReports.steady(emptyList()))
    }
}
