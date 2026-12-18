package com.squeeze.core.form

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FormLibraryTest {

    private fun pushUps(vararg keys: Pair<Double, Double>) =
        Frames.ease(keys.toList()) { a, b, f -> Frames.plank(elbow = Frames.lerp(a.first, b.first, f), sag = Frames.lerp(a.second, b.second, f)) }

    @Test
    fun `a clean push up counts`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(170.0 to 0.0, 130.0 to 0.0, 85.0 to 0.0, 130.0 to 0.0, 170.0 to 0.0))
        val rep = Frames.completed(out).single()
        assertTrue(rep.clean, "issues: ${rep.issues}")
    }

    @Test
    fun `a push up with sagging hips is called out`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(170.0 to 0.0, 130.0 to 0.05, 85.0 to 0.07, 130.0 to 0.05, 170.0 to 0.0))
        val rep = Frames.completed(out).single()
        assertEquals(FormLibrary.CUE_HIPS_LINE, rep.issues.first())
    }

    @Test
    fun `a push up with piked hips is told to lower them`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(170.0 to -0.07, 85.0 to -0.07, 170.0 to -0.07))
        assertTrue(FormLibrary.CUE_HIPS_DOWN in Frames.completed(out).single().issues)
    }

    @Test
    fun `a push up that does not lock out is called out after it counts`() {
        val a = FormAnalyzer(FormLibrary.PUSH_UP)
        val out = Frames.run(a, pushUps(170.0 to 0.0, 85.0 to 0.0, 157.0 to 0.0))
        val rep = Frames.completed(out).single()
        assertTrue(FormLibrary.CUE_ARMS_STRAIGHT in rep.issues)
    }

    @Test
    fun `a straight plank is timed and judged clean`() {
        val a = FormAnalyzer(FormLibrary.PLANK)
        // Twelve seconds at ten frames a second.
        val out = Frames.run(a, List(121) { Frames.plank() })
        val last = out.last()
        assertEquals(12, last.seconds)
        assertTrue(last.holding)
        assertEquals(2, a.history.size)
        assertTrue(a.history.all { it.clean })
        assertTrue(out.any { it.cue == "10 seconds." })
        assertEquals(100, last.score)
    }

    @Test
    fun `a sagging plank is cued while it happens`() {
        val a = FormAnalyzer(FormLibrary.PLANK)
        val out = Frames.run(a, List(61) { Frames.plank(sag = 0.07) })
        assertTrue(out.any { it.cue == FormLibrary.CUE_HIPS_LINE })
        assertTrue(out.any { 23 in it.slipping })
        assertFalse(a.history.first().clean)
    }

    @Test
    fun `standing up stops the plank timer`() {
        val a = FormAnalyzer(FormLibrary.PLANK)
        Frames.run(a, List(31) { Frames.plank() })
        val standing = Frames.run(a, List(20) { Frames.body() }, startMs = 3100L)
        assertEquals(3, standing.last().seconds)
        assertFalse(standing.last().holding)
        assertTrue(standing.any { it.cue == "Get back into position." })
    }

    @Test
    fun `the fallback counts reps on whatever joint moves most`() {
        val ex = FormLibrary.match("Battle Rope Intervals")
        assertEquals(FormLibrary.GENERIC, ex)
        val a = FormAnalyzer(ex)
        val keys = listOf(175.0, 90.0, 175.0, 90.0, 175.0, 90.0, 175.0)
        val out = Frames.run(a, Frames.ease(keys) { x, y, f -> Frames.body(knee = Frames.lerp(x, y, f)) })
        assertEquals(3, out.last().reps)
    }

    @Test
    fun `the fallback counts arm reps too`() {
        val a = FormAnalyzer(FormLibrary.GENERIC)
        val keys = listOf(170.0, 60.0, 170.0, 60.0, 170.0)
        val out = Frames.run(a, Frames.ease(keys) { x, y, f -> Frames.body(elbow = Frames.lerp(x, y, f)) })
        assertEquals(2, out.last().reps)
    }

    @Test
    fun `knees caving in on a squat facing the camera are called out`() {
        fun front(drop: Double, cave: Double): Map<Int, Joint> {
            val hipY = 0.5 + 0.2 * drop
            return mapOf(
                11 to Joint(0.4, hipY - 0.2), 12 to Joint(0.6, hipY - 0.2),
                23 to Joint(0.42, hipY), 24 to Joint(0.58, hipY),
                25 to Joint(0.4 + cave, 0.7), 26 to Joint(0.6 - cave, 0.7),
                27 to Joint(0.4, 0.9), 28 to Joint(0.6, 0.9),
            )
        }
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val out = Frames.run(a, Frames.ease(listOf(0.0 to 0.0, 0.6 to 0.03, 1.0 to 0.06, 0.6 to 0.03, 0.0 to 0.0)) { x, y, f ->
            front(Frames.lerp(x.first, y.first, f), Frames.lerp(x.second, y.second, f))
        })
        assertEquals(listOf(FormLibrary.CUE_KNEES_OUT), Frames.completed(out).single().issues)
    }

    @Test
    fun `high knees count each leg`() {
        fun knees(left: Double, right: Double): Map<Int, Joint> = mapOf(
            11 to Joint(0.4, 0.3), 12 to Joint(0.6, 0.3),
            23 to Joint(0.42, 0.55), 24 to Joint(0.58, 0.55),
            25 to Joint(0.42, 0.55 + 0.22 * left), 26 to Joint(0.58, 0.55 + 0.22 * right),
        )
        val a = FormAnalyzer(FormLibrary.HIGH_KNEES)
        val keys = listOf(1.0 to 1.0, 0.0 to 1.0, 1.0 to 1.0, 1.0 to 0.0, 1.0 to 1.0, 0.0 to 1.0, 1.0 to 1.0, 1.0 to 0.0, 1.0 to 1.0)
        val out = Frames.run(a, Frames.ease(keys) { x, y, f -> knees(Frames.lerp(x.first, y.first, f), Frames.lerp(x.second, y.second, f)) })
        assertEquals(4, out.last().reps)
    }

    @Test
    fun `a half rep is not counted but is called out`() {
        val a = FormAnalyzer(FormLibrary.SQUAT)
        val out = Frames.run(a, Frames.ease(listOf(175.0, 128.0, 175.0)) { x, y, f -> Frames.body(knee = Frames.lerp(x, y, f)) })
        assertEquals(0, out.last().reps)
        assertTrue(out.any { it.cue == "Use your full range so it counts." })
    }

    @Test
    fun `plan names map to the right exercise`() {
        val expected = mapOf(
            "Push-Up" to FormLibrary.PUSH_UP,
            "Knee push-up" to FormLibrary.PUSH_UP,
            "Pike Push-Up" to FormLibrary.PIKE_PUSH_UP,
            "Bodyweight squats" to FormLibrary.SQUAT,
            "Goblet Squat" to FormLibrary.GOBLET_SQUAT,
            "Back Squat" to FormLibrary.BACK_SQUAT,
            "FRONT SQUAT" to FormLibrary.FRONT_SQUAT,
            "Bulgarian Split Squat" to FormLibrary.LUNGE,
            "Lateral lunges" to FormLibrary.LUNGE,
            "Barbell Deadlift" to FormLibrary.DEADLIFT,
            "Dumbbell Romanian Deadlift" to FormLibrary.ROMANIAN_DEADLIFT,
            "Hip Thrust" to FormLibrary.HIP_THRUST,
            "Single-Leg Glute Bridge" to FormLibrary.GLUTE_BRIDGE,
            "Standing Calf Raise" to FormLibrary.CALF_RAISE,
            "Barbell Bench Press" to FormLibrary.BENCH_PRESS,
            "Incline Dumbbell Press" to FormLibrary.DUMBBELL_PRESS,
            "Seated Dumbbell Shoulder Press" to FormLibrary.OVERHEAD_PRESS,
            "Overhead Press" to FormLibrary.OVERHEAD_PRESS,
            "Parallel-Bar Dip" to FormLibrary.DIPS,
            "Bench Dip" to FormLibrary.DIPS,
            "Pull-Up" to FormLibrary.PULL_UP,
            "Lat Pulldown" to FormLibrary.PULL_UP,
            "Chin-up" to FormLibrary.CHIN_UP,
            "Australian chin-up row" to FormLibrary.BENT_OVER_ROW,
            "Barbell Row" to FormLibrary.BENT_OVER_ROW,
            "One-Arm Dumbbell Row" to FormLibrary.DUMBBELL_ROW,
            "Dumbbell Curl" to FormLibrary.BICEP_CURL,
            "Incline Dumbbell Curl" to FormLibrary.BICEP_CURL,
            "Triceps Pushdown" to FormLibrary.TRICEP_EXTENSION,
            "EZ Bar Skull Crusher" to FormLibrary.TRICEP_EXTENSION,
            "Overhead Cable Extension" to FormLibrary.TRICEP_EXTENSION,
            "Dumbbell Lateral Raise" to FormLibrary.LATERAL_RAISE,
            "Plank" to FormLibrary.PLANK,
            "Copenhagen plank" to FormLibrary.SIDE_PLANK,
            "Side Plank" to FormLibrary.SIDE_PLANK,
            "Sit-ups" to FormLibrary.SIT_UP,
            "Crunches" to FormLibrary.CRUNCH,
            "Hanging Knee Raise" to FormLibrary.LEG_RAISE,
            "Mountain climbers" to FormLibrary.MOUNTAIN_CLIMBERS,
            "Burpees" to FormLibrary.BURPEE,
            "Jumping Jacks" to FormLibrary.JUMPING_JACKS,
            "High knees" to FormLibrary.HIGH_KNEES,
            "Kettlebell swings" to FormLibrary.KETTLEBELL_SWING,
            "Chest-to-wall handstand" to FormLibrary.HANDSTAND,
            "Leg Press" to FormLibrary.GENERIC,
            "Lying Leg Curl" to FormLibrary.GENERIC,
            "Cable Crunch" to FormLibrary.GENERIC,
            "Straight-Arm Pulldown" to FormLibrary.GENERIC,
            "Jump squats" to FormLibrary.GENERIC,
            "Face Pull" to FormLibrary.GENERIC,
        )
        for ((name, ex) in expected) assertEquals(ex, FormLibrary.match(name), name)
        assertEquals(FormLibrary.GENERIC_HOLD, FormLibrary.match("Hollow body hold", hold = true))
        assertEquals(FormLibrary.GENERIC_HOLD, FormLibrary.match("Deep squat", hold = true))
        assertEquals(FormLibrary.PLANK, FormLibrary.match("Plank", hold = true))
    }

    @Test
    fun `every exercise is set up sensibly`() {
        val ids = FormLibrary.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (ex in FormLibrary.all) {
            assertTrue(ex.label.isNotBlank() && '-' !in ex.label, ex.id)
            if (ex.isHold) assertTrue(ex.holdMin < ex.holdMax, ex.id)
            else if (!ex.isGeneric) assertTrue(ex.rest != ex.count, ex.id)
            assertNotNull(FormLibrary.byId(ex.id))
        }
        for ((group, list) in FormLibrary.byGroup) assertTrue(list.isNotEmpty(), group.label)
        assertEquals(FormLibrary.all.size, FormLibrary.byGroup.sumOf { it.second.size })
    }
}
