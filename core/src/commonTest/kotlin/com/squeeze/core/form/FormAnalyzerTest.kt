package com.squeeze.core.form

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Builds synthetic bodies and plays them through an analyzer at 10 frames a second. */
internal object Frames {
    /**
     * A side-on body. The knee bends to [knee] degrees between thigh and shin, the torso leans
     * [lean] degrees forward, and the elbow bends to [elbow] degrees. Left side only, clear.
     */
    fun body(knee: Double = 175.0, lean: Double = 5.0, elbow: Double = 170.0): Map<Int, Joint> {
        val ankle = Joint(0.5, 0.9)
        val kneeJ = Joint(0.5, 0.7)
        val t = (180.0 - knee) * PI / 180.0
        val hip = Joint(kneeJ.x - 0.2 * sin(t), kneeJ.y - 0.2 * cos(t))
        val l = lean * PI / 180.0
        val shoulder = Joint(hip.x + 0.25 * sin(l), hip.y - 0.25 * cos(l))
        val elbowJ = Joint(shoulder.x, shoulder.y + 0.13)
        val e = (180.0 - elbow) * PI / 180.0
        val wrist = Joint(elbowJ.x + 0.12 * sin(e), elbowJ.y + 0.12 * cos(e))
        return mapOf(11 to shoulder, 13 to elbowJ, 15 to wrist, 23 to hip, 25 to kneeJ, 27 to ankle)
    }

    /**
     * A push up or plank seen from the side: hands under the shoulder, elbows bent to [elbow]
     * degrees and tucked toward the hips, hips [sag] below the shoulder to ankle line (negative
     * is piked up).
     */
    fun plank(elbow: Double = 170.0, sag: Double = 0.0): Map<Int, Joint> {
        val wrist = Joint(0.3, 0.8)
        val half = elbow / 2.0 * PI / 180.0
        val shoulder = Joint(0.3, 0.8 - 2 * 0.12 * sin(half))
        val elbowJ = Joint(0.3 + 0.12 * cos(half), (shoulder.y + wrist.y) / 2)
        val ankle = Joint(0.8, 0.78)
        val hip = Joint((shoulder.x + ankle.x) / 2, (shoulder.y + ankle.y) / 2 + sag)
        val knee = Joint((hip.x + ankle.x) / 2, (hip.y + ankle.y) / 2)
        return mapOf(11 to shoulder, 13 to elbowJ, 15 to wrist, 23 to hip, 25 to knee, 27 to ankle)
    }

    /** Eases from each key body to the next over [steps] frames, so smoothing sees a real motion. */
    fun <T> ease(keys: List<T>, steps: Int = 8, make: (T, T, Double) -> Map<Int, Joint>): List<Map<Int, Joint>> = buildList {
        for (i in 0 until keys.size - 1) for (s in 0 until steps) add(make(keys[i], keys[i + 1], s.toDouble() / steps))
        add(make(keys.last(), keys.last(), 0.0))
        // Stay at the end a moment, as a person does between reps.
        repeat(6) { add(make(keys.last(), keys.last(), 0.0)) }
    }

    fun lerp(a: Double, b: Double, f: Double) = a + (b - a) * f

    /**
     * Every update of a run at [frameMs] a frame. A rep set first holds its opening pose for
     * [settleMs], as a person does before the first rep, so counting has started; those frames
     * are not returned.
     */
    fun run(
        a: FormAnalyzer,
        frames: List<Map<Int, Joint>>,
        startMs: Long = 0L,
        frameMs: Long = 100L,
        settleMs: Long = SETTLE_MS,
    ): List<FormUpdate> {
        var at = startMs
        if (!a.exercise.isHold && frames.isNotEmpty() && settleMs > 0) {
            val still = frames.first()
            val end = startMs + settleMs
            while (at < end) {
                a.update(still, at)
                at += frameMs
            }
        }
        val from = at
        return frames.mapIndexed { i, f -> a.update(f, from + i * frameMs) }
    }

    /** A little over the analyzer's start hold. */
    const val SETTLE_MS = 1200L

    fun completed(out: List<FormUpdate>) = out.mapNotNull { it.completed }
}

class FormAnalyzerTest {
    private fun knees(vararg k: Double) = Frames.ease(k.toList()) { a, b, f -> Frames.body(knee = Frames.lerp(a, b, f)) }

    @Test
    fun `angle reads a right angle`() {
        assertEquals(90.0, FormAnalyzer.angle(Joint(0.0, 0.0), Joint(0.0, 1.0), Joint(1.0, 1.0)), 0.001)
    }

    @Test
    fun `tilt reads upright, flat and upside down`() {
        assertEquals(0.0, FormAnalyzer.tilt(Joint(0.5, 0.6), Joint(0.5, 0.3)), 0.001)
        assertEquals(90.0, FormAnalyzer.tilt(Joint(0.6, 0.5), Joint(0.3, 0.5)), 0.001)
        assertEquals(180.0, FormAnalyzer.tilt(Joint(0.5, 0.3), Joint(0.5, 0.6)), 0.001)
    }

    @Test
    fun `a deep upright squat counts as a clean rep`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val out = Frames.run(a, knees(175.0, 140.0, 95.0, 85.0, 120.0, 170.0))
        val done = Frames.completed(out).single()
        assertEquals(1, done.number)
        assertTrue(done.clean)
        assertTrue(out.any { it.cue == "Good rep, 1." })
    }

    @Test
    fun `a shallow squat with a forward lean is counted and coached`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val frames = Frames.ease(listOf(175.0 to 5.0, 130.0 to 40.0, 112.0 to 60.0, 112.0 to 60.0, 170.0 to 5.0)) { x, y, f ->
            Frames.body(knee = Frames.lerp(x.first, y.first, f), lean = Frames.lerp(x.second, y.second, f))
        }
        val out = Frames.run(a, frames)
        val done = Frames.completed(out).single()
        assertEquals(listOf(FormLibrary.CUE_DEEPER, FormLibrary.CUE_CHEST_UP), done.issues)
        assertTrue(out.any { it.cue == FormLibrary.CUE_DEEPER })
    }

    @Test
    fun `a half squat does not count`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val out = Frames.run(a, knees(175.0, 140.0, 130.0, 170.0))
        assertTrue(Frames.completed(out).isEmpty())
        assertEquals(0, out.last().reps)
    }

    @Test
    fun `three squats in a row count three`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val out = Frames.run(a, knees(175.0, 90.0, 175.0, 90.0, 175.0, 90.0, 175.0))
        assertEquals(3, out.last().reps)
    }

    @Test
    fun `a rushed squat is called out for tempo`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val out = Frames.run(a, knees(175.0, 90.0, 175.0), frameMs = 40L)
        assertTrue(FormLibrary.CUE_TEMPO in Frames.completed(out).single().issues)
    }

    @Test
    fun `a single wild frame does not start a rep`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val frames = List(5) { Frames.body(knee = 175.0) } + Frames.body(knee = 80.0) + List(6) { Frames.body(knee = 175.0) }
        val out = Frames.run(a, frames)
        assertEquals(0, out.last().reps)
    }

    @Test
    fun `a full curl counts, a swinging one is called out`() {
        val a = FormAnalyzer(FormLibrary.BICEP_CURL)
        val clean = Frames.run(a, Frames.ease(listOf(170.0, 120.0, 45.0, 120.0, 165.0)) { x, y, f -> Frames.body(elbow = Frames.lerp(x, y, f)) })
        assertTrue(Frames.completed(clean).single().clean)
        val swing = Frames.run(
            a,
            Frames.ease(listOf(170.0 to 5.0, 120.0 to 10.0, 45.0 to 25.0, 165.0 to 5.0)) { x, y, f ->
                Frames.body(elbow = Frames.lerp(x.first, y.first, f), lean = Frames.lerp(x.second, y.second, f))
            },
            startMs = 10_000L,
        )
        val rep = Frames.completed(swing).single()
        assertFalse(rep.clean)
        assertTrue(FormLibrary.CUE_NO_SWING in rep.issues)
    }

    @Test
    fun `nobody in frame asks the user to step back once`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val first = a.update(emptyMap())
        val second = a.update(emptyMap())
        assertFalse(first.visible)
        assertEquals("Step back so I can see your whole body.", first.cue)
        assertNull(second.cue)
    }

    @Test
    fun `a brief dropout mid rep keeps the rep`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val down = knees(175.0, 90.0).dropLast(6)
        val up = knees(90.0, 175.0)
        val out = Frames.run(a, down + List(2) { emptyMap<Int, Joint>() } + up)
        assertTrue(out.all { it.visible })
        assertEquals(1, out.last().reps)
    }
}
