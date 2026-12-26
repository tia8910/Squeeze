package com.squeeze.app.data

import com.squeeze.core.brain.Feel
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Teen
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.workout.Coaching
import com.squeeze.core.workout.EquipmentCatalog
import com.squeeze.core.workout.ExerciseSession
import com.squeeze.core.workout.Prescription
import com.squeeze.core.workout.SmartCall
import com.squeeze.core.workout.SmartLoad
import com.squeeze.core.workout.Suggestion
import kotlin.math.roundToInt

/** Today's call on one lift: the sets, the load and why. */
data class LiftCall(
    val name: String,
    val group: MuscleGroup?,
    val compound: Boolean,
    val lowerBody: Boolean,
    val prescription: Prescription,
    val suggestion: Suggestion,
    /** Estimated best single of each recent session, oldest first, for the strength line. */
    val strength: List<Double> = emptyList(),
    /** A stalled lift, worked heavier until it moves again. */
    val unstuck: Boolean = false,
    /** The load the last session alone would have given, when the longer history says otherwise. */
    val lastOnly: Double? = null,
)

/**
 * Everything the log knows, for deciding today's loads. Train and the log both ask here, so the
 * weight on Train is the weight the log opens with.
 *
 * @param sessions each exercise's sessions before today, oldest first
 * @param lighter a tired morning: a set fewer, a lighter load and one more rep in the tank
 * @param easeIn a week or more since the last strength session: loads come down about 10%
 */
class LiftBook(
    private val sessions: Map<String, List<ExerciseSession>>,
    private val goal: Goal,
    private val age: TrainingAge,
    private val weak: Set<MuscleGroup>,
    private val teen: Boolean,
    private val ageYears: Int?,
    private val lighter: Boolean,
    private val great: Boolean,
    private val easeIn: Boolean,
) {
    /** Dumbbells the user has really lifted: the rack their gym has. Other loads differ by machine. */
    private val dumbbells: Set<Double> = sessions.filterKeys(::isDumbbell).values
        .flatMap { list -> list.flatMap { s -> s.sets.map { it.weightKg } } }.filter { it > 0 }.toSet()

    private fun isDumbbell(name: String) = ExerciseLibrary.named(name)?.equipment == Equipment.DUMBBELL

    /** @param planned what the week prescribes for it; null works it out from the coaching rules */
    /** A hold is asked for in seconds, not in the reps its muscle would get. */
    private fun held(name: String, base: Prescription): Prescription =
        if (!Coaching.isHold(name)) base
        else base.copy(reps = com.squeeze.core.workout.Calisthenics.find(name)?.reps ?: 20..40, restSeconds = 60, hold = true)

    fun call(name: String, knownGroup: MuscleGroup?, planned: Prescription?): LiftCall {
        val library = ExerciseLibrary.named(name)
        val machine = EquipmentCatalog.ALL.firstOrNull { it.exercise == name }
        val group = knownGroup ?: library?.primary ?: machine?.group
        val compound = library?.compound ?: machine?.compound ?: false
        // Lower body load steps only for a whole bar, stack or sled: a dumbbell is logged as one
        // dumbbell, so a dumbbell leg move goes up by a dumbbell step, not five kilos a hand.
        val lowerBody = Coaching.usesLowerBodySteps(group in LOWER, name)
        val base = planned ?: held(name, Coaching.prescribe(goal, age, compound, group in weak, teen = teen, ageYears = ageYears))
        // Teens leave at least two reps in the tank on every set: no sets to failure.
        val prescription = if (teen) base.copy(rir = base.rir.coerceAtLeast(Teen.MIN_RIR)) else base
        val history = sessions[name].orEmpty()
        val last = history.lastOrNull()?.sets.orEmpty()
        val step = Coaching.increment(compound, lowerBody)
        val strength = history.takeLast(8).map { it.estimatedMax }

        val plain = Coaching.next(last, prescription, compound, lowerBody)
        val smart = SmartLoad.call(
            history, prescription, compound, lowerBody,
            feel = if (great) Feel.GREAT else null,
            owned = if (isDumbbell(name)) dumbbells else emptyList(),
            teen = teen, ageYears = ageYears,
        )
        // Tired, or back after a break: the usual sets, brought down. No heavier range today.
        val call = if (easeIn || (lighter && smart.prescription != prescription)) SmartCall(plain, prescription) else smart

        // Back after a week or more away: about 10% off the last load, so "we ease in" is true.
        val next = if (easeIn && !lighter) {
            val top = last.filter { it.reps > 0 }.maxOfOrNull { it.weightKg }?.takeIf { it > 0.0 }
            if (top == null) {
                call.suggestion
            } else {
                val eased = Coaching.backOff(top, step).coerceAtLeast(step)
                // English here; the screen translates it sentence by sentence.
                call.suggestion.copy(weightKg = eased, reps = prescription.reps, reason = "Back after a break: ${fmtKg(eased)} kg today, then build up.")
            }
        } else {
            call.suggestion
        }
        if (!lighter) return LiftCall(
            name, group, compound, lowerBody, call.prescription, next, strength, call.unstuck,
            lastOnly = call.lastOnly?.weightKg?.takeIf { it != next.weightKg },
        )

        // A tired morning: one set fewer, one more rep in the tank and about 7.5% less load.
        val p = prescription.copy(sets = (prescription.sets - 1).coerceAtLeast(1), rir = prescription.rir + 1)
        val easier = next.weightKg?.takeIf { it > 0.0 }?.let { kg -> tiredLoad(kg, step) }
        val suggestion = if (easier == null) {
            next
        } else {
            // English here; the screen translates it sentence by sentence.
            next.copy(weightKg = easier, reason = next.reason + " Tired today: ${fmtKg(easier)} kg, ${p.rir} in the tank.")
        }
        return LiftCall(name, group, compound, lowerBody, p, suggestion, strength)
    }

    companion object {
        private val LOWER = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES)

        /** Days away after which the loads ease in. */
        const val EASE_IN_DAYS = 8

        /** About 7.5% under [kg], on the plates the exercise moves in, and always below it. */
        private fun tiredLoad(kg: Double, step: Double): Double {
            val down = ((kg * 0.925) / step).roundToInt() * step
            return (if (down >= kg) kg - step else down).coerceAtLeast(0.0)
        }

        fun fmtKg(kg: Double): String =
            if (kg % 1.0 == 0.0) kg.toInt().toString() else ((kg * 10).roundToInt() / 10.0).toString()
    }
}

/**
 * What the user chose for today's session on Train.
 *
 * @param minutes the time there is; null for the whole session
 * @param swaps an exercise in the plan, by name, and what is done instead
 */
data class DayChoices(val minutes: Int? = null, val swaps: Map<String, String> = emptyMap())

/** Something eaten outside the plan, logged from what was typed. [key] is its row's name. */
data class LoggedFood(val key: String, val name: String, val grams: Int, val macros: com.squeeze.core.nutrition.Macros)
