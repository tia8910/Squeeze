package com.squeeze.core.form

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The live coach's camera math, start, calibration, partial bodies and fault persistence. */
class FormCoachTest {

    private fun pushUps(keys: List<Double>, steps: Int = 8, sag: Double = 0.0) =
        Frames.ease(keys, steps) { a, b, f -> Frames.plank(elbow = Frames.lerp(a, b, f), sag = sag) }

    private fun near(a: Joint, b: Joint) = abs(a.x - b.x) < 1e-9 && abs(a.y - b.y) < 1e-9

    // ---- Front camera and turned phones ----

    @Test
    fun `mirroring flips across and keeps each landmark's name`() {
        val joints = mapOf(11 to Joint(0.3, 0.4, 0.9), 12 to Joint(0.6, 0.4, 0.8))
        val m = CameraFrame.mirror(joints)
        assertTrue(near(Joint(0.7, 0.4), m.getValue(11)))
        assertTrue(near(Joint(0.4, 0.4), m.getValue(12)))
        assertEquals(0.9, m.getValue(11).visibility)
        assertTrue(near(joints.getValue(11), CameraFrame.mirror(m).getValue(11)))
    }

    @Test
    fun `in portrait the frame already matches the screen on both cameras`() {
        // Usual sensors: back at 90, front at 270. The frame is turned by what the camera reports.
        assertEquals(0, CameraFrame.screenTurn(sensorDegrees = 90, front = false, displayDegrees = 0, frameDegrees = 90))
        assertEquals(0, CameraFrame.screenTurn(sensorDegrees = 270, front = true, displayDegrees = 0, frameDegrees = 270))
        val joints = mapOf(11 to Joint(0.2, 0.3))
        // The front preview is a mirror, so the skeleton is mirrored to sit on it.
        assertTrue(near(Joint(0.8, 0.3), CameraFrame.toScreen(joints, 0, mirror = true).getValue(11)))
        assertTrue(near(Joint(0.2, 0.3), CameraFrame.toScreen(joints, 0, mirror = false).getValue(11)))
    }

    @Test
    fun `a phone turned on its side with the screen upright still draws the head at the top of the world`() {
        // Held a quarter turn clockwise: the frame is turned for the phone, the screen is not.
        val surface = CameraFrame.rotationForOrientation(90)
        assertEquals(270, surface)
        val backFrame = (90 - surface + 360) % 360
        val frontFrame = (270 + surface) % 360
        val backTurn = CameraFrame.screenTurn(90, front = false, displayDegrees = 0, frameDegrees = backFrame)
        val frontTurn = CameraFrame.screenTurn(270, front = true, displayDegrees = 0, frameDegrees = frontFrame)
        // The top of the world is to the screen's left, for either camera once mirrored.
        val head = mapOf(0 to Joint(0.5, 0.0))
        assertTrue(near(Joint(0.0, 0.5), CameraFrame.toScreen(head, backTurn, mirror = false).getValue(0)))
        assertTrue(near(Joint(0.0, 0.5), CameraFrame.toScreen(head, frontTurn, mirror = true).getValue(0)))
        assertEquals(0.75f, CameraFrame.turnedAspect(4f / 3f, backTurn), 1e-6f)
    }

    @Test
    fun `a phone propped near the diagonal does not flip back and forth`() {
        assertEquals(0, CameraFrame.heldRotation(50, current = 0))
        assertEquals(270, CameraFrame.heldRotation(75, current = 0))
        assertEquals(270, CameraFrame.heldRotation(40, current = 270))
        assertEquals(90, CameraFrame.heldRotation(280, current = 0))
        assertEquals(270, CameraFrame.heldRotation(50, current = 0, firstReading = true))
    }

    @Test
    fun `a right angle on a 3 by 4 frame reads as a right angle once squared`() {
        // A true right angle filmed upright: 0.1 across is 48 pixels on a 480 wide frame, 0.075 down is 48 of 640.
        val a = Joint(0.5, 0.4)
        val b = Joint(0.5, 0.475)
        val c = Joint(0.6, 0.475)
        assertTrue(abs(FormAnalyzer.angle(a, b, c) - 90.0) < 1e-9)
        val raw = mapOf(0 to Joint(0.5, 0.4), 1 to Joint(0.5, 0.475), 2 to Joint(0.6, 0.475))
        // A 45 degree line in pixels: 0.1 across and 0.075 down.
        val slope = mapOf(0 to Joint(0.4, 0.4), 1 to Joint(0.5, 0.475))
        val sq = CameraFrame.toSquare(slope, 0.75)
        val dx = sq.getValue(1).x - sq.getValue(0).x
        val dy = sq.getValue(1).y - sq.getValue(0).y
        assertTrue(abs(dx - dy) < 1e-9)
        assertEquals(raw, CameraFrame.toSquare(raw, 1.0))
    }

    @Test
    fun `quarter turns come back to where they started`() {
        val joints = mapOf(13 to Joint(0.21, 0.77))
        val round = CameraFrame.rotate(CameraFrame.rotate(CameraFrame.rotate(CameraFrame.rotate(joints, 90), 90), 90), 90)
        assertTrue(near(joints.getValue(13), round.getValue(13)))
        assertTrue(near(joints.getValue(13), CameraFrame.rotate(CameraFrame.rotate(joints, 90), 270).getValue(13)))
    }

    @Test
    fun `a mirrored front camera body counts and judges exactly like the back camera`() {
        val keys = listOf(175.0, 90.0, 175.0, 112.0, 175.0)
        val frames = Frames.ease(keys) { a, b, f -> Frames.body(knee = Frames.lerp(a, b, f), lean = Frames.lerp(5.0, 20.0, f)) }
        val back = Frames.run(FormAnalyzer(FormLibrary.SQUAT), frames)
        val front = Frames.run(FormAnalyzer(FormLibrary.SQUAT), frames.map(CameraFrame::mirror))
        assertEquals(2, back.last().reps)
        assertEquals(Frames.completed(back), Frames.completed(front))
    }

    // ---- Starting ----

    @Test
    fun `counting waits for the start position held a moment`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val keys = listOf(175.0, 90.0, 175.0, 90.0, 175.0)
        val rushed = Frames.run(a, Frames.ease(keys) { x, y, f -> Frames.body(knee = Frames.lerp(x, y, f)) }, settleMs = 0)
        assertEquals(0, rushed.last().reps)
        assertFalse(rushed.last().started)
        // Standing still for a second and a bit starts the count, with a word to go.
        val still = Frames.run(a, List(13) { Frames.body(knee = 175.0) }, startMs = 10_000L, settleMs = 0)
        assertTrue(still.any { it.cue == FormAnalyzer.CUE_GO })
        assertTrue(still.last().started)
        val rep = Frames.run(a, Frames.ease(listOf(175.0, 90.0, 175.0)) { x, y, f -> Frames.body(knee = Frames.lerp(x, y, f)) }, startMs = 12_000L, settleMs = 0)
        assertEquals(1, rep.last().reps)
    }

    // ---- Only the joints the exercise uses ----

    @Test
    fun `a push up counts with only the arms in view`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        // A short pause at the top between reps, as people do.
        val arms = pushUps(listOf(170.0, 85.0, 170.0, 170.0, 85.0, 170.0)).map { f -> f.filterKeys { it in setOf(11, 13, 15) } }
        val out = Frames.run(a, arms)
        assertEquals(2, out.last().reps)
        assertTrue(out.all { it.visible })
        assertTrue(Frames.completed(out).all { it.clean }, "${Frames.completed(out)}")
    }

    @Test
    fun `a push up with the elbows hidden counts from the shoulder to wrist reach`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        // Seen from the front or from above: elbows tucked out of sight, ankles off the bottom.
        val frames = pushUps(listOf(170.0, 85.0, 170.0, 85.0, 170.0, 85.0, 170.0)).map { f -> f.filterKeys { it in setOf(11, 15, 23) } }
        val out = Frames.run(a, frames)
        assertEquals(3, out.last().reps)
        assertTrue(out.all { it.visible })
    }

    @Test
    fun `the reach stands for the elbow angle`() {
        assertEquals(180.0, FormAnalyzer.reachAngle(1.0, 1.0), 1e-9)
        assertEquals(90.0, FormAnalyzer.reachAngle(kotlin.math.sqrt(0.5), 1.0), 1e-6)
    }

    @Test
    fun `missing joints are named only after a moment out of view`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        Frames.run(a, List(5) { Frames.body() })
        val legsGone = Frames.body().filterKeys { it !in setOf(25, 27) }
        // Under a second and a half: still tracking, nothing said.
        val brief = Frames.run(a, List(12) { legsGone }, startMs = 2000L, settleMs = 0)
        assertTrue(brief.all { it.visible && it.cue == null })
        val longer = Frames.run(a, List(8) { legsGone }, startMs = 3200L, settleMs = 0)
        assertFalse(longer.last().visible)
        assertEquals(listOf("Show your knees and feet."), longer.mapNotNull { it.cue })
        assertEquals("Show your knees and feet.", longer.last().missing)
    }

    @Test
    fun `parts are named top to bottom, each once`() {
        assertEquals("shoulders, elbows and hands", FormAnalyzer.neededParts(FormLibrary.PUSH_UP))
        assertEquals("hips, knees and feet", FormAnalyzer.neededParts(FormLibrary.SQUAT))
        assertEquals("knees and feet", FormAnalyzer.partsList(listOf(26, 28, 32)))
        assertEquals("Show your hips.", FormAnalyzer.showLine(listOf(24)))
        assertEquals(FormAnalyzer.CUE_STEP_BACK, FormAnalyzer.showLine(emptyList()))
    }

    // ---- Each person's own range ----

    @Test
    fun `two alike push ups short of the line calibrate the range and both count`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        // The phone looks down at an angle: the elbow never reads past 128 degrees.
        val first = Frames.run(a, pushUps(listOf(170.0, 128.0, 170.0)))
        assertEquals(0, first.last().reps)
        val second = Frames.run(a, pushUps(listOf(170.0, 128.0, 170.0)), startMs = 10_000L, settleMs = 0)
        assertEquals(2, second.last().reps)
        val third = Frames.run(a, pushUps(listOf(170.0, 130.0, 170.0)), startMs = 20_000L, settleMs = 0)
        assertEquals(3, third.last().reps)
        // They count, and the textbook depth is still coached.
        assertTrue(a.history.all { FormLibrary.CUE_LOWER_CHEST in it.issues })
    }

    @Test
    fun `a single short rep still does not count`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(listOf(170.0, 128.0, 170.0, 150.0, 170.0)))
        assertEquals(0, out.last().reps)
    }

    @Test
    fun `after a full rep a much shorter one does not count`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(listOf(170.0, 85.0, 170.0, 135.0, 170.0)))
        assertEquals(1, out.last().reps)
    }

    // ---- Faults must hold ----

    @Test
    fun `one wobbly frame of sagging hips does not cost the rep`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val frames = pushUps(listOf(170.0, 85.0, 170.0), steps = 24).toMutableList()
        val bottom = 24
        frames[bottom] = Frames.plank(elbow = 85.0, sag = 0.08)
        val out = Frames.run(a, frames, frameMs = 33L)
        val rep = Frames.completed(out).single()
        assertTrue(rep.clean, "issues: ${rep.issues}")
    }

    @Test
    fun `sagging hips through the rep are called out`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(listOf(170.0, 85.0, 170.0), steps = 24, sag = 0.08), frameMs = 33L)
        val rep = Frames.completed(out).single()
        assertEquals(listOf(FormLibrary.CUE_HIPS_LINE), rep.issues)
    }

    @Test
    fun `steady decent push ups at phone speed score clean`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val keys = listOf(170.0, 90.0, 168.0, 92.0, 170.0, 88.0, 169.0, 91.0, 170.0)
        val out = Frames.run(a, pushUps(keys, steps = 24, sag = 0.01), frameMs = 33L)
        assertEquals(4, out.last().reps)
        assertEquals(100, out.last().score)
    }

    // ---- Smoothing ----

    @Test
    fun `the smoother steadies a shivering joint and follows a real move`() {
        val s = LandmarkSmoother()
        var last = Joint(0.0, 0.0)
        for (i in 0 until 60) {
            val x = if (i % 2 == 0) 0.51 else 0.49
            last = s.smooth(mapOf(11 to Joint(x, 0.5, 0.9)), i * 33L).getValue(11)
        }
        assertTrue(abs(last.x - 0.5) < 0.004, "x ${last.x}")
        for (i in 60 until 75) last = s.smooth(mapOf(11 to Joint(0.7, 0.5, 0.9)), i * 33L).getValue(11)
        assertTrue(last.x > 0.68, "x ${last.x}")
        // After a long gap the joint starts fresh where it is.
        val fresh = s.smooth(mapOf(11 to Joint(0.2, 0.3, 0.9)), 75 * 33L + 2000L).getValue(11)
        assertEquals(0.2, fresh.x)
        assertNull(s.smooth(emptyMap(), 80 * 33L + 2000L)[11])
    }
}
