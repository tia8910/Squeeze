package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.OlderAdult
import com.squeeze.core.model.Teen
import com.squeeze.core.model.TrainingAge
import kotlin.math.roundToInt

enum class Intensity(val label: String) { EASY("Easy"), MODERATE("Moderate"), HARD("Hard") }

/**
 * Every sport the log accepts, with its energy cost at three intensities.
 *
 * METs — multiples of resting burn — from the Compendium of Physical Activities (Ainsworth
 * et al., 2011 update), the reference every activity tracker's estimate traces back to.
 *
 * @param hasDistance whether the log asks for a distance
 */
enum class Sport(
    val label: String,
    private val easy: Double,
    private val moderate: Double,
    private val hard: Double,
    val hasDistance: Boolean = false,
) {
    // Compendium 02054 (multiple exercises, 8 to 15 reps) is 3.5 over a whole session with
    // its rests; 6.0 is a hard, short-rest session.
    STRENGTH("Strength training", 3.0, 3.5, 6.0),
    RUNNING("Running", 7.0, 9.8, 11.5, hasDistance = true),
    CYCLING("Cycling", 5.8, 8.0, 10.0, hasDistance = true),
    SWIMMING("Swimming", 6.0, 8.3, 10.0, hasDistance = true),
    WALKING("Walking", 3.0, 3.8, 5.0, hasDistance = true),
    HIKING("Hiking", 5.3, 6.0, 7.8, hasDistance = true),
    ROWING("Rowing", 4.8, 7.0, 8.5, hasDistance = true),
    FOOTBALL("Football", 7.0, 8.0, 10.0),
    BASKETBALL("Basketball", 6.0, 6.5, 8.0),
    TENNIS("Tennis", 5.0, 7.3, 8.0),
    PADEL("Padel / squash", 5.0, 6.0, 7.3),
    VOLLEYBALL("Volleyball", 3.0, 4.0, 6.0),
    MARTIAL_ARTS("Boxing / martial arts", 5.5, 7.8, 10.3),
    HIIT("HIIT / circuits", 6.0, 8.0, 10.0),
    CROSSFIT("CrossFit", 5.5, 8.0, 10.0),
    HYBRID("Hybrid training", 5.5, 8.0, 10.0),
    HYROX("HYROX", 6.0, 8.5, 10.5),
    YOGA("Yoga / Pilates", 2.5, 3.0, 4.0),
    CLIMBING("Climbing", 5.8, 7.5, 8.0),
    DANCE("Dance", 4.5, 5.5, 7.8),
    SKIING("Skiing / snowboarding", 5.3, 7.0, 9.0),
    OTHER("Other sport", 4.0, 6.0, 8.0),
    ;

    fun met(intensity: Intensity): Double = when (intensity) {
        Intensity.EASY -> easy
        Intensity.MODERATE -> moderate
        Intensity.HARD -> hard
    }
}

object ActivityCalories {

    /**
     * Calories burned above rest — the extra a session costs, which is what a nutrition plan
     * that already counts resting burn must add. (MET − 1) × kg × hours.
     */
    fun netKcal(sport: Sport, intensity: Intensity, minutes: Int, weightKg: Double): Int =
        ((sport.met(intensity) - 1.0) * weightKg * minutes / 60.0).roundToInt().coerceAtLeast(0)
}

/** One logged strength set. */
data class LoggedSet(val weightKg: Double, val reps: Int, val rir: Int? = null)

/**
 * How to train one exercise for this user.
 *
 * @param restSeconds between sets; longer for heavy compounds, where it is strength that
 *   recovers slowly, not breath
 * @param hold the move is a hold: [reps] are seconds, and the screens say "s", not "reps"
 * @param warmupSets light ramp up sets before the working sets; planned for older adults
 */
data class Prescription(
    val sets: Int,
    val reps: IntRange,
    val rir: Int,
    val restSeconds: Int,
    val hold: Boolean = false,
    val warmupSets: Int = 0,
) {
    /** The range as people read it: "8 to 12 reps", or "20 to 40 s" for a hold. */
    val rangeText: String
        get() = "${reps.first} to ${reps.last}" + if (hold) " s" else " reps"

    /** Sets and range for a card: "3 × 8 to 12", or "3 × 20 to 40 s" for a hold. */
    val shortText: String
        get() = "$sets × ${reps.first} to ${reps.last}" + if (hold) " s" else ""

    /** The word for one unit of [reps]: "reps", or "s" for a hold. */
    val unit: String get() = if (hold) "s" else "reps"

    val summary: String
        get() = (
            if (hold) {
                "$sets × ${reps.first} to ${reps.last} s holds · rest ${formatRest(restSeconds)}"
            } else {
                "$sets × ${reps.first} to ${reps.last} reps · leave $rir in the tank · rest ${formatRest(restSeconds)}"
            }
            ) + warmupText

    private val warmupText: String
        get() = when {
            warmupSets <= 0 -> ""
            warmupSets == 1 -> " · 1 warm-up set first"
            else -> " · $warmupSets warm-up sets first"
        }

    private fun formatRest(seconds: Int) = if (seconds % 60 == 0) "${seconds / 60} min" else "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')} min"
}

/**
 * What to do on the very next set.
 *
 * @param weightKg the weight to load; null when the user should pick (first set)
 * @param finished true once the planned sets are done
 */
data class SetAdvice(val weightKg: Double?, val reps: Int, val text: String, val finished: Boolean)

/** What to do on the next set or session, and why. */
data class Suggestion(val weightKg: Double?, val reps: IntRange, val reason: String)

/**
 * Sets, reps and loading from the user's goal, experience and what they have logged.
 *
 * **Double progression.** Work inside a rep range; once every set reaches the top of it, add
 * the smallest load the equipment allows and start again at the bottom. It needs nothing but
 * the log, it never asks for a max test, and it is how most lifters who keep progressing
 * for years actually train.
 */
object Coaching {

    /**
     * @param teen the teen program: no sets to failure (at least [Teen.MIN_RIR] in the tank),
     *   one set fewer to start at the low end of the volume, and no heavy low-rep work.
     * @param ageYears the user's age, from the birth year. From [OlderAdult.OLDER_AGE]: longer
     *   rests, warm up sets, fewer sets at most and no one to three rep max work; more so from
     *   [OlderAdult.SENIOR_AGE]. Null keeps the adult prescription.
     */
    fun prescribe(
        goal: Goal,
        trainingAge: TrainingAge,
        compound: Boolean,
        weakPoint: Boolean,
        teen: Boolean = false,
        ageYears: Int? = null,
    ): Prescription {
        val base = when (if (teen) Teen.safeGoal(goal) else goal) {
            Goal.STRENGTH -> if (compound) Prescription(4, 3..6, 2, 180) else Prescription(3, 8..10, 2, 90)
            Goal.HYPERTROPHY, Goal.RECOMP ->
                if (compound) Prescription(3, 6..10, 2, 120) else Prescription(3, 10..15, 1, 75)
            // In a deficit the job is keeping the load on the bar: fewer, heavier sets.
            Goal.CUT, Goal.MAKE_WEIGHT ->
                if (compound) Prescription(3, 5..8, 2, 150) else Prescription(2, 8..12, 1, 75)
        }
        val experience = when (trainingAge) {
            TrainingAge.NOVICE -> -1
            TrainingAge.INTERMEDIATE -> 0
            TrainingAge.ADVANCED -> 1
        }
        // A weak point the AI scan found gets one more set: the cheapest way to add volume
        // exactly where it is needed.
        val sets = (base.sets + experience + if (weakPoint) 1 else 0).coerceIn(2, 6)
        val adult = base.copy(sets = sets, rir = (base.rir + if (trainingAge == TrainingAge.NOVICE) 1 else 0))
        if (!teen) return older(adult, OlderAdult.band(ageYears), compound)
        // Teens: technique and strength without grinding. Reps start at 6, every set ends
        // with two or three in the tank, and volume starts a set lower.
        val reps = if (adult.reps.first < 6) 6..maxOf(adult.reps.last, 10) else adult.reps
        return adult.copy(
            sets = (adult.sets - 1).coerceIn(2, 5),
            reps = reps,
            rir = adult.rir.coerceIn(Teen.MIN_RIR, Teen.MIN_RIR + 1),
            restSeconds = adult.restSeconds.coerceAtMost(150),
        )
    }

    /**
     * Older adults: reps start at five (six from 65), rests are 30 seconds longer on compounds
     * (60 from 65), at most four sets (three from 65), two warm up sets before a compound
     * (three from 65) and one before an isolation, and from 65 two reps always stay in the tank.
     */
    private fun older(p: Prescription, band: Int, compound: Boolean): Prescription {
        if (band <= 0) return p
        val minReps = OlderAdult.minReps(band)
        val reps = if (p.reps.first < minReps) minReps..maxOf(p.reps.last, minReps + 3) else p.reps
        return p.copy(
            sets = p.sets.coerceAtMost(if (band >= 2) 3 else 4),
            reps = reps,
            rir = if (band >= 2) maxOf(p.rir, 2) else p.rir,
            restSeconds = p.restSeconds + band * (if (compound) 30 else 15),
            warmupSets = if (compound) band + 1 else 1,
        )
    }

    /**
     * True when a move's load goes up in the big lower body steps of [increment]: a lower body
     * move loaded as a whole bar, a stack or a sled. A dumbbell is logged as one dumbbell, so a
     * dumbbell leg move steps like any other dumbbell: five kilos a hand on a 20 kg split squat
     * is ten more on the body, a 25% jump. Unknown equipment keeps the lower body step.
     */
    fun usesLowerBodySteps(lowerBody: Boolean, equipment: com.squeeze.core.program.Equipment?): Boolean =
        lowerBody && equipment != com.squeeze.core.program.Equipment.DUMBBELL

    /** [usesLowerBodySteps] by exercise name: the library's equipment, or a dumbbell by name. */
    fun usesLowerBodySteps(lowerBody: Boolean, exerciseName: String): Boolean =
        usesLowerBodySteps(
            lowerBody,
            com.squeeze.core.program.ExerciseLibrary.ALL.firstOrNull { it.name == exerciseName }?.equipment
                ?: com.squeeze.core.program.Equipment.DUMBBELL.takeIf { "dumbbell" in exerciseName.lowercase() },
        )

    /** Load step for the next jump: bigger for lower-body compounds, the smallest plate otherwise. */
    fun increment(compound: Boolean, lowerBody: Boolean): Double = when {
        compound && lowerBody -> 5.0
        compound -> 2.5
        else -> 1.0
    }

    /**
     * The next session from the last one.
     *
     * @param last the sets of this exercise from the most recent session it was logged in
     */
    fun next(last: List<LoggedSet>, prescription: Prescription, compound: Boolean, lowerBody: Boolean): Suggestion {
        val working = last.filter { it.reps > 0 }
        if (working.isEmpty()) {
            return Suggestion(
                weightKg = null,
                reps = prescription.reps,
                reason = "First time: pick a weight you could lift ${prescription.reps.last + prescription.rir} times, do ${prescription.reps.last} and log it. Your coach takes it from there.",
            )
        }
        val top = working.maxOf { it.weightKg }
        // Bodyweight moves (logged at 0 kg) progress by reps, then by the next step on the
        // ladder, never by suggesting a first plate.
        if (top <= 0.0) {
            val reps = working.map { it.reps }
            val allTop = reps.size >= prescription.sets && reps.all { it >= prescription.reps.last }
            return if (allTop) {
                Suggestion(
                    null,
                    prescription.reps,
                    if (prescription.hold) {
                        "Every hold reached ${prescription.reps.last} s. Do it once more, then move to the next step."
                    } else {
                        "Every set hit ${prescription.reps.last}. Do it once more, then move to the next step, " +
                            "or add a slow three-second lowering."
                    },
                )
            } else {
                val best = reps.max()
                Suggestion(
                    null,
                    (best + 1).coerceAtMost(prescription.reps.last)..prescription.reps.last,
                    if (prescription.hold) {
                        "Beat last time (${reps.joinToString(", ")} s). A few more seconds on any hold counts."
                    } else {
                        "Bodyweight: beat last time (${reps.joinToString(", ")}). One more rep on any set counts."
                    },
                )
            }
        }
        val atTop = working.filter { it.weightKg == top }
        // Every planned set at the top of the range, with no more effort than planned: one
        // good set, or a range reached by grinding to failure, is not yet a reason to add load.
        val allAtTop = atTop.size >= prescription.sets &&
            atTop.all { it.reps >= prescription.reps.last } &&
            atTop.all { it.rir == null || it.rir >= prescription.rir - 1 }
        val anyBelow = atTop.any { it.reps < prescription.reps.first }

        return when {
            allAtTop -> {
                val next = top + increment(compound, lowerBody)
                Suggestion(
                    next,
                    prescription.reps.first..prescription.reps.last,
                    "Every set hit ${prescription.reps.last} at ${fmt(top)} kg. Go up to ${fmt(next)} kg " +
                        "and aim for ${prescription.reps.first} or more reps.",
                )
            }
            anyBelow && top > 0 -> {
                val back = backOff(top, increment(compound, lowerBody))
                Suggestion(
                    back,
                    prescription.reps,
                    "Last time fell below ${prescription.reps.first} reps at ${fmt(top)} kg. Drop to " +
                        "${fmt(back)} kg and build back up through the range.",
                )
            }
            else -> {
                val best = atTop.maxOf { it.reps }
                Suggestion(
                    top,
                    (best + 1).coerceAtMost(prescription.reps.last)..prescription.reps.last,
                    "Stay at ${fmt(top)} kg and beat last time: ${atTop.joinToString(", ") { it.reps.toString() }} " +
                        "reps. Aim for ${(best + 1).coerceAtMost(prescription.reps.last)} or more on each set.",
                )
            }
        }
    }

    /**
     * What to do on the next set, from the sets already done today — the call a coach makes
     * standing next to you.
     *
     * Reads the last set against the prescription: reps against the range, and — when the
     * user logged it — reps in reserve against the target. Too easy (the top of the range with
     * more than a rep to spare) means more weight now, not next week; too hard (below the
     * range, or failure on an early set) means less, so the remaining sets stay productive;
     * in range means same weight, one more rep. After the last planned set it says so, and
     * what next session's target is.
     */
    fun nextSet(
        done: List<LoggedSet>,
        prescription: Prescription,
        compound: Boolean,
        lowerBody: Boolean,
    ): SetAdvice {
        val last = done.lastOrNull { it.reps > 0 }
            ?: return SetAdvice(
                null, prescription.reps.first,
                if (prescription.hold) {
                    "Set 1: hold for ${prescription.reps.first} to ${prescription.reps.last} seconds."
                } else {
                    "Set 1: warm up with a light set first, then aim for " +
                        "${prescription.reps.first} to ${prescription.reps.last} reps, leaving ${prescription.rir} in the tank."
                },
                finished = false,
            )
        val setNumber = done.size + 1
        val range = prescription.reps
        val seconds = prescription.restSeconds
        val rest = if (seconds % 60 == 0) {
            "Rest ${seconds / 60} min"
        } else {
            "Rest ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')} min"
        }
        val step = increment(compound, lowerBody)

        if (done.size >= prescription.sets) {
            val nextSession = next(done, prescription, compound, lowerBody)
            return SetAdvice(
                null, range.first,
                "That's your ${prescription.sets} sets, done. Next session: ${nextSession.reason}",
                finished = true,
            )
        }

        val spare = last.rir
        // Bodyweight moves (logged at 0 kg) progress by reps and by the variation, never by a
        // first plate: no weight is suggested for them.
        if (last.weightKg <= 0.0 && prescription.hold) {
            return when {
                last.reps > range.last ->
                    SetAdvice(null, range.last, "Too easy, ${last.reps} s. Set $setNumber: hold longer or take a harder variation. $rest.", finished = false)
                last.reps < range.first ->
                    SetAdvice(null, range.first, "Too hard, ${last.reps} s. Set $setNumber: take an easier variation and aim for ${range.first} s. $rest.", finished = false)
                else -> {
                    val target = (last.reps + 5).coerceAtMost(range.last)
                    SetAdvice(null, target, "Good hold. Set $setNumber: aim for $target s. $rest.", finished = false)
                }
            }
        }
        if (last.weightKg <= 0.0) {
            return when {
                last.reps > range.last || (last.reps >= range.last && spare != null && spare > prescription.rir + 1) ->
                    SetAdvice(null, range.last, "Too easy, ${last.reps} reps. Set $setNumber: add reps or take a harder variation. $rest.", finished = false)
                last.reps < range.first || (spare == 0 && done.size < prescription.sets - 1) ->
                    SetAdvice(null, range.first, "Too hard, ${last.reps} reps. Set $setNumber: take an easier variation and aim for ${range.first} reps. $rest.", finished = false)
                else -> {
                    val target = (last.reps + 1).coerceAtMost(range.last)
                    SetAdvice(null, target, "Good set. Set $setNumber: aim for $target reps. $rest.", finished = false)
                }
            }
        }
        return when {
            last.reps > range.last || (last.reps >= range.last && spare != null && spare > prescription.rir + 1) -> {
                val up = last.weightKg + step
                SetAdvice(up, range.first, "Too light, ${last.reps} reps${spare?.let { " with $it to spare" }.orEmpty()}. " +
                    "Set $setNumber: go up to ${fmt(up)} kg for ${range.first} to ${range.last}. $rest.", finished = false)
            }
            last.reps < range.first || (spare == 0 && done.size < prescription.sets - 1) -> {
                val down = backOff(last.weightKg, step)
                SetAdvice(down, range.first, "Too heavy, ${last.reps} reps${if (spare == 0) " to failure" else ""}. " +
                    "Set $setNumber: drop to ${fmt(down)} kg so the rest of your sets count. $rest.", finished = false)
            }
            else -> {
                val target = (last.reps + 1).coerceAtMost(range.last)
                SetAdvice(last.weightKg, target, "Good set. Set $setNumber: stay at ${fmt(last.weightKg)} kg and aim for " +
                    "$target reps. $rest.", finished = false)
            }
        }
    }

    /**
     * About 10% under [kg], on the steps the exercise moves in, and always a real drop: rounding
     * 10 kg on a 1 kg step, or 20 kg on a 5 kg step, must not land back on the same weight.
     */
    fun backOff(kg: Double, step: Double): Double {
        if (kg <= 0.0) return 0.0
        val down = ((kg * 0.9) / step).roundToInt() * step
        val dropped = if (down >= kg) kg - step else down
        // Never to nothing: a loaded move stays loaded, at least one step or half the load.
        return dropped.coerceAtLeast(minOf(step, kg / 2))
    }

    /**
     * Epley: an estimate of the one-rep max, for tracking strength across rep ranges. Past
     * about twelve reps the formula overshoots, so reps count up to [EPLEY_MAX_REPS].
     */
    fun estimatedOneRepMax(set: LoggedSet): Double =
        if (set.reps <= 1) set.weightKg else set.weightKg * (1 + set.reps.coerceAtMost(EPLEY_MAX_REPS) / 30.0)

    /** The most reps the one-rep max estimate reads. */
    const val EPLEY_MAX_REPS = 12

    /** True for a move held for time, whose "reps" are seconds: a plank, an L-sit, a hang. */
    fun isHold(exercise: String): Boolean {
        // A skill is planned with its step after it: "Front lever: Tuck front lever".
        val move = exercise.substringAfter(": ")
        return Calisthenics.find(move)?.hold == true || HOLD_WORD.containsMatchIn(move)
    }

    /** Moves held for time that no calisthenics ladder has. "Threshold" is not one. */
    private val HOLD_WORD = Regex("\\bhold\\b|^(copenhagen plank|wall sit|dead hang)$", RegexOption.IGNORE_CASE)

    /**
     * The strength a set shows, for records and strength lines: the estimated one-rep max of
     * a lift. A weighted hold's seconds are not reps, so it is read by its load, with the
     * seconds only breaking a tie: 20 kg for 30 s is not a 40 kg max.
     */
    fun strengthOf(exercise: String, set: LoggedSet): Double =
        if (isHold(exercise)) set.weightKg + set.reps.coerceAtLeast(0) / HOLD_SECONDS_TIEBREAK else estimatedOneRepMax(set)

    private const val HOLD_SECONDS_TIEBREAK = 100_000.0

    private fun fmt(kg: Double) = if (kg % 1.0 == 0.0) kg.toInt().toString() else ((kg * 10).roundToInt() / 10.0).toString()
}
