package com.squeeze.core.workout

import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import kotlin.test.Test
import kotlin.test.assertEquals

/** Load steps follow how the weight is entered: the whole bar, or one dumbbell. */
class LoadStepTest {

    private val p = Prescription(3, 8..12, 2, 120)

    private fun topped(kg: Double) = List(3) { LoggedSet(kg, 12, 2) }

    @Test
    fun `a barbell squat goes up by the big lower body step`() {
        val squat = ExerciseLibrary.ALL.first { it.name == "Back Squat" }
        val lower = Coaching.usesLowerBodySteps(true, squat.equipment)
        assertEquals(105.0, Coaching.next(topped(100.0), p, compound = true, lowerBody = lower).weightKg)
    }

    @Test
    fun `a dumbbell leg move goes up one dumbbell step, not five kilos a hand`() {
        // Bulgarian split squats with two 20 kg dumbbells, logged as one dumbbell: five more
        // kilos a hand would be ten more on the body, 25% in one jump.
        val split = ExerciseLibrary.ALL.first { it.name == "Bulgarian Split Squat" }
        assertEquals(Equipment.DUMBBELL, split.equipment)
        val lower = Coaching.usesLowerBodySteps(true, split.equipment)
        assertEquals(22.5, Coaching.next(topped(20.0), p, compound = true, lowerBody = lower).weightKg)
        assertEquals(2.5, Coaching.increment(compound = true, lowerBody = lower))
    }

    @Test
    fun `unknown equipment keeps the lower body step`() {
        assertEquals(true, Coaching.usesLowerBodySteps(true, null))
        assertEquals(false, Coaching.usesLowerBodySteps(false, Equipment.BARBELL))
    }

    @Test
    fun `the step is found by name for the log and the machine scanner`() {
        assertEquals(false, Coaching.usesLowerBodySteps(true, "Goblet Squat"))
        assertEquals(false, Coaching.usesLowerBodySteps(true, "Dumbbell Romanian Deadlift"))
        assertEquals(true, Coaching.usesLowerBodySteps(true, "Back Squat"))
        assertEquals(true, Coaching.usesLowerBodySteps(true, "Leg Press"))
    }
}
