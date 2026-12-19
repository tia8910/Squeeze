package com.squeeze.core.form

import com.squeeze.core.form.Check.BODY_LINE
import com.squeeze.core.form.Check.CHIN_OVER_BAR
import com.squeeze.core.form.Check.DEPTH
import com.squeeze.core.form.Check.ELBOW_DRIFT
import com.squeeze.core.form.Check.ELBOW_FLARE
import com.squeeze.core.form.Check.HIPS_LOW
import com.squeeze.core.form.Check.HIP_PIKE
import com.squeeze.core.form.Check.HIP_SAG
import com.squeeze.core.form.Check.KNEE_BEND
import com.squeeze.core.form.Check.KNEE_VALGUS
import com.squeeze.core.form.Check.LOCKOUT
import com.squeeze.core.form.Check.OVERSHOOT
import com.squeeze.core.form.Check.SWING
import com.squeeze.core.form.Check.SYMMETRY
import com.squeeze.core.form.Check.TEMPO
import com.squeeze.core.form.Check.TORSO_LEAN

/**
 * Every exercise the form coach knows, and how plan names map onto them.
 *
 * Thresholds are where a coach would draw the line watching from the phone's angle, a little
 * forgiving because landmarks wobble: a rep counts a few degrees short of ideal, and the form
 * rule asks for the ideal.
 */
object FormLibrary {

    // The lines the coach says. Kept in one place so each one is said the same way everywhere.
    const val CUE_DEEPER = "Go a little deeper."
    const val CUE_CHEST_UP = "Chest up."
    const val CUE_LOWER_CHEST = "Lower your chest a little more."
    const val CUE_HIPS_LINE = "Keep your hips in line with your body."
    const val CUE_CURL_UP = "Curl all the way up."
    const val CUE_NO_SWING = "Keep your body still, no swinging."
    const val CUE_ELBOWS_SIDES = "Keep your elbows by your sides."
    const val CUE_KNEES_OUT = "Push your knees out."
    const val CUE_TEMPO = "Slow down, control every rep."
    const val CUE_ARMS_STRAIGHT = "Straighten your arms at the top."
    const val CUE_HIPS_DOWN = "Lower your hips a little."
    const val CUE_TUCK_ELBOWS = "Tuck your elbows in a little."
    const val CUE_STAND_TALL = "Stand tall at the top."
    const val CUE_HINGE = "Push your hips back, less knee bend."
    const val CUE_HIPS_UP = "Squeeze your hips all the way up."

    private const val KNEE_OUT = 0.75

    val SQUAT = FormExercise(
        "squat", "Bodyweight squat", "Bodyweight squat", FormGroup.LEGS, "QUADS", FormView.SIDE,
        Signal.KNEE_DEPTH, rest = 160.0, count = 120.0,
        rules = listOf(
            FormRule(DEPTH, 100.0, CUE_DEEPER),
            FormRule(TORSO_LEAN, 50.0, CUE_CHEST_UP),
            FormRule(KNEE_VALGUS, KNEE_OUT, CUE_KNEES_OUT),
            FormRule(TEMPO, 900.0, CUE_TEMPO),
        ),
    )
    val GOBLET_SQUAT = FormExercise(
        "goblet_squat", "Goblet squat", "Goblet Squat", FormGroup.LEGS, "QUADS", FormView.SIDE,
        Signal.KNEE_DEPTH, rest = 160.0, count = 120.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 100.0, CUE_DEEPER),
            FormRule(TORSO_LEAN, 40.0, CUE_CHEST_UP),
            FormRule(KNEE_VALGUS, KNEE_OUT, CUE_KNEES_OUT),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val BACK_SQUAT = FormExercise(
        "back_squat", "Back squat", "Back Squat", FormGroup.LEGS, "QUADS", FormView.SIDE,
        Signal.KNEE_DEPTH, rest = 160.0, count = 120.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 100.0, CUE_DEEPER),
            FormRule(TORSO_LEAN, 55.0, CUE_CHEST_UP),
            FormRule(KNEE_VALGUS, KNEE_OUT, CUE_KNEES_OUT),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val FRONT_SQUAT = FormExercise(
        "front_squat", "Front squat", "Front Squat", FormGroup.LEGS, "QUADS", FormView.SIDE,
        Signal.KNEE_DEPTH, rest = 160.0, count = 120.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 100.0, CUE_DEEPER),
            FormRule(TORSO_LEAN, 40.0, "Keep your elbows high and chest up."),
            FormRule(KNEE_VALGUS, KNEE_OUT, CUE_KNEES_OUT),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val LUNGE = FormExercise(
        "lunge", "Lunge or split squat", "Split Squat", FormGroup.LEGS, "QUADS", FormView.SIDE,
        Signal.KNEE, rest = 155.0, count = 120.0, pick = SidePick.MOST, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 100.0, "Lower your back knee closer to the floor."),
            FormRule(TORSO_LEAN, 30.0, CUE_CHEST_UP),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val DEADLIFT = FormExercise(
        "deadlift", "Deadlift", "Barbell Deadlift", FormGroup.LEGS, "HAMSTRINGS", FormView.SIDE,
        Signal.HIP, rest = 160.0, count = 120.0, weighted = true,
        rules = listOf(
            FormRule(LOCKOUT, 168.0, CUE_STAND_TALL),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val ROMANIAN_DEADLIFT = FormExercise(
        "romanian_deadlift", "Romanian deadlift or hip hinge", "Romanian Deadlift", FormGroup.LEGS, "HAMSTRINGS", FormView.SIDE,
        Signal.HIP, rest = 160.0, count = 125.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 110.0, "Push your hips back a little further."),
            FormRule(KNEE_BEND, 130.0, CUE_HINGE),
            FormRule(LOCKOUT, 165.0, CUE_STAND_TALL),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val HIP_THRUST = FormExercise(
        "hip_thrust", "Hip thrust", "Hip Thrust", FormGroup.LEGS, "GLUTES", FormView.SIDE,
        Signal.HIP, rest = 125.0, count = 160.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 170.0, CUE_HIPS_UP),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val GLUTE_BRIDGE = FormExercise(
        "glute_bridge", "Glute bridge", "Glute Bridge", FormGroup.LEGS, "GLUTES", FormView.SIDE,
        Signal.HIP, rest = 145.0, count = 162.0,
        rules = listOf(
            FormRule(DEPTH, 170.0, CUE_HIPS_UP),
            FormRule(TEMPO, 900.0, CUE_TEMPO),
        ),
    )
    val CALF_RAISE = FormExercise(
        "calf_raise", "Calf raise", "Standing Calf Raise", FormGroup.LEGS, "CALVES", FormView.SIDE,
        Signal.ANKLE, rest = 122.0, count = 135.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 140.0, "Rise all the way onto your toes."),
            FormRule(TEMPO, 800.0, CUE_TEMPO),
        ),
    )

    val PUSH_UP = FormExercise(
        "push_up", "Push up", "Push-Up", FormGroup.PUSH, "CHEST", FormView.SIDE,
        Signal.ELBOW, rest = 155.0, count = 120.0, reachFallback = true,
        rules = listOf(
            FormRule(DEPTH, 100.0, CUE_LOWER_CHEST),
            FormRule(HIP_SAG, 158.0, CUE_HIPS_LINE),
            FormRule(HIP_PIKE, 152.0, CUE_HIPS_DOWN),
            FormRule(ELBOW_FLARE, 80.0, CUE_TUCK_ELBOWS),
            FormRule(LOCKOUT, 160.0, CUE_ARMS_STRAIGHT),
            FormRule(TEMPO, 700.0, CUE_TEMPO),
        ),
    )
    val BENCH_PRESS = FormExercise(
        "bench_press", "Bench press", "Barbell Bench Press", FormGroup.PUSH, "CHEST", FormView.SIDE,
        Signal.ELBOW, rest = 150.0, count = 110.0, weighted = true, reachFallback = true,
        rules = listOf(
            FormRule(DEPTH, 95.0, "Lower the weight to your chest."),
            FormRule(ELBOW_FLARE, 75.0, CUE_TUCK_ELBOWS),
            FormRule(LOCKOUT, 160.0, "Press to straight arms."),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val DUMBBELL_PRESS = FormExercise(
        "dumbbell_press", "Dumbbell press", "Dumbbell Bench Press", FormGroup.PUSH, "CHEST", FormView.SIDE,
        Signal.ELBOW, rest = 150.0, count = 110.0, weighted = true, reachFallback = true,
        rules = listOf(
            FormRule(DEPTH, 95.0, "Lower the weight to your chest."),
            FormRule(ELBOW_FLARE, 75.0, CUE_TUCK_ELBOWS),
            FormRule(LOCKOUT, 160.0, "Press to straight arms."),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val OVERHEAD_PRESS = FormExercise(
        "overhead_press", "Overhead press", "Overhead Press", FormGroup.PUSH, "SHOULDERS", FormView.SIDE,
        Signal.ELBOW, rest = 100.0, count = 145.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 160.0, "Press all the way overhead."),
            FormRule(SWING, 12.0, "Squeeze your glutes, no leaning back."),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val DIPS = FormExercise(
        "dips", "Dips", "Parallel-Bar Dip", FormGroup.PUSH, "TRICEPS", FormView.SIDE,
        Signal.ELBOW, rest = 150.0, count = 110.0, reachFallback = true,
        rules = listOf(
            FormRule(DEPTH, 95.0, "Lower until your elbows reach 90 degrees."),
            FormRule(LOCKOUT, 160.0, CUE_ARMS_STRAIGHT),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val PIKE_PUSH_UP = FormExercise(
        "pike_push_up", "Pike push up", "Pike Push-Up", FormGroup.PUSH, "SHOULDERS", FormView.SIDE,
        Signal.ELBOW, rest = 155.0, count = 115.0, reachFallback = true,
        rules = listOf(
            FormRule(DEPTH, 100.0, "Lower your head closer to the floor."),
            FormRule(HIPS_LOW, 130.0, "Keep your hips high."),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val HANDSTAND = FormExercise(
        "handstand", "Handstand hold", "Handstand", FormGroup.PUSH, "SHOULDERS", FormView.SIDE,
        Signal.TILT, mode = FormMode.HOLD, holdMin = 145.0, holdMax = 180.0,
        rules = listOf(FormRule(BODY_LINE, 160.0, "Squeeze into one straight line.")),
    )

    val PULL_UP = FormExercise(
        "pull_up", "Pull up", "Pull-Up", FormGroup.PULL, "BACK", FormView.FRONT,
        Signal.ELBOW, rest = 145.0, count = 100.0,
        rules = listOf(
            FormRule(CHIN_OVER_BAR, 0.0, "Pull until your chin clears the bar."),
            FormRule(LOCKOUT, 155.0, "Hang with straight arms at the bottom."),
            FormRule(SYMMETRY, 25.0, "Pull evenly with both arms."),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val CHIN_UP = FormExercise(
        "chin_up", "Chin up", "Chin-up", FormGroup.PULL, "BACK", FormView.FRONT,
        Signal.ELBOW, rest = 145.0, count = 100.0,
        rules = listOf(
            FormRule(CHIN_OVER_BAR, 0.0, "Pull until your chin clears the bar."),
            FormRule(LOCKOUT, 155.0, "Hang with straight arms at the bottom."),
            FormRule(SYMMETRY, 25.0, "Pull evenly with both arms."),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )
    val BENT_OVER_ROW = FormExercise(
        "bent_over_row", "Bent over row", "Barbell Row", FormGroup.PULL, "BACK", FormView.SIDE,
        Signal.ELBOW, rest = 145.0, count = 100.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 90.0, "Pull your elbows back to your ribs."),
            FormRule(SWING, 15.0, "Keep your back still, no heaving."),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val DUMBBELL_ROW = FormExercise(
        "dumbbell_row", "Dumbbell row", "One-Arm Dumbbell Row", FormGroup.PULL, "BACK", FormView.SIDE,
        Signal.ELBOW, rest = 145.0, count = 100.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 90.0, "Pull your elbows back to your ribs."),
            FormRule(SWING, 15.0, "Keep your back still, no heaving."),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )

    val BICEP_CURL = FormExercise(
        "bicep_curl", "Bicep curl", "Dumbbell Curl", FormGroup.ARMS, "BICEPS", FormView.FRONT,
        Signal.ELBOW, rest = 150.0, count = 75.0, pick = SidePick.MOST, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 60.0, CUE_CURL_UP),
            FormRule(SWING, 15.0, CUE_NO_SWING),
            FormRule(ELBOW_DRIFT, 0.35, CUE_ELBOWS_SIDES),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val TRICEP_EXTENSION = FormExercise(
        "tricep_extension", "Tricep extension or pushdown", "Triceps Pushdown", FormGroup.ARMS, "TRICEPS", FormView.SIDE,
        Signal.ELBOW, rest = 105.0, count = 145.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 160.0, "Straighten your arms all the way."),
            FormRule(ELBOW_DRIFT, 0.4, "Keep your upper arms still."),
            FormRule(SWING, 12.0, CUE_NO_SWING),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )
    val LATERAL_RAISE = FormExercise(
        "lateral_raise", "Lateral raise", "Dumbbell Lateral Raise", FormGroup.ARMS, "SHOULDERS", FormView.FRONT,
        Signal.SHOULDER, rest = 35.0, count = 70.0, weighted = true,
        rules = listOf(
            FormRule(DEPTH, 80.0, "Raise your arms to shoulder height."),
            FormRule(OVERSHOOT, 110.0, "Stop at shoulder height."),
            FormRule(SWING, 12.0, CUE_NO_SWING),
            FormRule(SYMMETRY, 20.0, "Lift both arms evenly."),
            FormRule(TEMPO, 1200.0, CUE_TEMPO),
        ),
    )

    val PLANK = FormExercise(
        "plank", "Plank", "Plank", FormGroup.CORE, "ABS", FormView.SIDE,
        Signal.TILT, mode = FormMode.HOLD, holdMin = 50.0, holdMax = 125.0,
        rules = listOf(
            FormRule(HIP_SAG, 165.0, CUE_HIPS_LINE),
            FormRule(HIP_PIKE, 160.0, CUE_HIPS_DOWN),
        ),
    )
    val SIDE_PLANK = FormExercise(
        "side_plank", "Side plank", "Side plank", FormGroup.CORE, "ABS", FormView.FRONT,
        Signal.TILT, mode = FormMode.HOLD, holdMin = 45.0, holdMax = 120.0,
        rules = listOf(FormRule(HIP_SAG, 165.0, "Lift your hips a little.")),
    )
    val SIT_UP = FormExercise(
        "sit_up", "Sit up", "Sit up", FormGroup.CORE, "ABS", FormView.SIDE,
        Signal.TILT, rest = 75.0, count = 45.0,
        rules = listOf(
            FormRule(DEPTH, 35.0, "Sit all the way up."),
            FormRule(TEMPO, 900.0, CUE_TEMPO),
        ),
    )
    val CRUNCH = FormExercise(
        "crunch", "Crunch", "Crunch", FormGroup.CORE, "ABS", FormView.SIDE,
        Signal.TILT, rest = 82.0, count = 70.0,
        rules = listOf(FormRule(TEMPO, 800.0, CUE_TEMPO)),
    )
    val LEG_RAISE = FormExercise(
        "leg_raise", "Leg raise", "Leg raise", FormGroup.CORE, "ABS", FormView.SIDE,
        Signal.HIP, rest = 155.0, count = 115.0,
        rules = listOf(
            FormRule(DEPTH, 100.0, "Raise your legs a little higher."),
            FormRule(SWING, 15.0, CUE_NO_SWING),
            FormRule(TEMPO, 1000.0, CUE_TEMPO),
        ),
    )

    val BURPEE = FormExercise(
        "burpee", "Burpees", "Burpees", FormGroup.FULL_BODY, "", FormView.SIDE,
        Signal.TILT, rest = 30.0, count = 65.0,
        rules = listOf(FormRule(DEPTH, 75.0, "Kick back into a full plank.")),
    )
    val JUMPING_JACKS = FormExercise(
        "jumping_jacks", "Jumping jacks", "Jumping jacks", FormGroup.FULL_BODY, "", FormView.FRONT,
        Signal.SHOULDER, rest = 50.0, count = 120.0,
        rules = listOf(FormRule(DEPTH, 140.0, "Bring your arms all the way overhead.")),
    )
    val HIGH_KNEES = FormExercise(
        "high_knees", "High knees", "High knees", FormGroup.FULL_BODY, "", FormView.FRONT,
        Signal.HIP_LIFT, rest = 150.0, count = 115.0, alternating = true,
        rules = listOf(FormRule(DEPTH, 105.0, "Lift your knees to hip height.")),
    )
    val MOUNTAIN_CLIMBERS = FormExercise(
        "mountain_climbers", "Mountain climbers", "Mountain climbers", FormGroup.FULL_BODY, "ABS", FormView.SIDE,
        Signal.HIP, rest = 145.0, count = 110.0, alternating = true,
        rules = listOf(FormRule(DEPTH, 100.0, "Drive your knee closer to your chest.")),
    )
    val KETTLEBELL_SWING = FormExercise(
        "kettlebell_swing", "Kettlebell swing", "Kettlebell Swing", FormGroup.FULL_BODY, "GLUTES", FormView.SIDE,
        Signal.HIP, rest = 160.0, count = 125.0, weighted = true,
        rules = listOf(
            FormRule(LOCKOUT, 168.0, "Snap your hips through at the top."),
            FormRule(KNEE_BEND, 110.0, CUE_HINGE),
        ),
    )
    val GENERIC = FormExercise(
        "generic", "Any exercise", "Other exercise", FormGroup.FULL_BODY, "", FormView.SIDE,
        signal = null, weighted = true,
    )
    val GENERIC_HOLD = FormExercise(
        "generic_hold", "Any hold", "Other hold", FormGroup.FULL_BODY, "", FormView.SIDE,
        Signal.TILT, mode = FormMode.HOLD, holdMin = 0.0, holdMax = 180.0,
    )

    /** Every exercise, in picker order within each group. */
    val all: List<FormExercise> = listOf(
        SQUAT, GOBLET_SQUAT, BACK_SQUAT, FRONT_SQUAT, LUNGE, DEADLIFT, ROMANIAN_DEADLIFT, HIP_THRUST, GLUTE_BRIDGE, CALF_RAISE,
        PUSH_UP, BENCH_PRESS, DUMBBELL_PRESS, OVERHEAD_PRESS, DIPS, PIKE_PUSH_UP, HANDSTAND,
        PULL_UP, CHIN_UP, BENT_OVER_ROW, DUMBBELL_ROW,
        BICEP_CURL, TRICEP_EXTENSION, LATERAL_RAISE,
        PLANK, SIDE_PLANK, SIT_UP, CRUNCH, LEG_RAISE,
        BURPEE, JUMPING_JACKS, HIGH_KNEES, MOUNTAIN_CLIMBERS, KETTLEBELL_SWING, GENERIC, GENERIC_HOLD,
    )

    /** The exercises of each group, groups in picker order. */
    val byGroup: List<Pair<FormGroup, List<FormExercise>>> =
        FormGroup.entries.map { g -> g to all.filter { it.group == g } }

    fun byId(id: String): FormExercise? = all.firstOrNull { it.id == id }

    /** Names the coach cannot judge as one of its moves: counted on the joint that moves most. */
    private val counted = listOf(
        "leg curl", "hamstring curl", "nordic", "leg extension", "leg press", "wrist curl", "glute kickback",
        "fly", "flye", "pec deck", "face pull", "front raise", "rear delt", "pullover", "shrug",
        "jump squat", "jump lunge", "box jump", "broad jump", "tuck jump", "skater", "straight arm",
        "cable crunch", "crunch machine",
    )

    /** Keyword phrases to exercises, the more specific first. */
    private val keywords: List<Pair<List<String>, FormExercise>> = listOf(
        listOf("side plank", "copenhagen") to SIDE_PLANK,
        listOf("plank") to PLANK,
        listOf("mountain climber") to MOUNTAIN_CLIMBERS,
        listOf("burpee") to BURPEE,
        listOf("jumping jack", "star jump", "jack") to JUMPING_JACKS,
        listOf("high knee", "fast feet", "march", "running in place") to HIGH_KNEES,
        listOf("swing") to KETTLEBELL_SWING,
        listOf("pike push up", "pike pushup", "handstand push up", "handstand pushup", "hspu", "pike press") to PIKE_PUSH_UP,
        listOf("handstand") to HANDSTAND,
        listOf("push up", "pushup", "press up") to PUSH_UP,
        listOf("romanian", "rdl", "stiff leg", "good morning", "hinge", "back extension", "hyperextension") to ROMANIAN_DEADLIFT,
        listOf("deadlift") to DEADLIFT,
        listOf("hip thrust") to HIP_THRUST,
        listOf("bridge") to GLUTE_BRIDGE,
        listOf("front squat") to FRONT_SQUAT,
        listOf("goblet") to GOBLET_SQUAT,
        listOf("lunge", "split squat", "bulgarian", "step up") to LUNGE,
        listOf("back squat", "barbell squat", "hack squat", "smith squat", "belt squat", "high bar", "low bar") to BACK_SQUAT,
        listOf("squat") to SQUAT,
        listOf("australian", "inverted row") to BENT_OVER_ROW,
        listOf("chin up", "chinup") to CHIN_UP,
        listOf("pull up", "pullup", "pulldown", "muscle up") to PULL_UP,
        listOf("dip") to DIPS,
        listOf("dumbbell row", "one arm row", "single arm row", "kettlebell row") to DUMBBELL_ROW,
        listOf("row") to BENT_OVER_ROW,
        listOf("tricep", "triceps", "skull crusher", "pushdown", "kickback", "overhead extension", "french press", "extension") to TRICEP_EXTENSION,
        listOf("curl") to BICEP_CURL,
        listOf("lateral raise", "side raise", "lat raise") to LATERAL_RAISE,
        listOf("calf") to CALF_RAISE,
        listOf("overhead press", "shoulder press", "military press", "push press", "arnold press", "ohp", "landmine press") to OVERHEAD_PRESS,
        listOf("dumbbell bench", "dumbbell press", "incline dumbbell", "dumbbell chest press", "floor press") to DUMBBELL_PRESS,
        listOf("bench press", "chest press", "bench") to BENCH_PRESS,
        listOf("sit up", "situp", "v up") to SIT_UP,
        listOf("crunch") to CRUNCH,
        listOf("leg raise", "knee raise", "toes to bar", "knee tuck") to LEG_RAISE,
    )

    /** The exercise a plan name names, or null when the coach has no move of its own for it. */
    fun matchOrNull(name: String): FormExercise? {
        val words = words(name)
        if (words.isEmpty()) return null
        if (counted.any { contains(words, it) }) return null
        return keywords.firstOrNull { (phrases, _) -> phrases.any { contains(words, it) } }?.second
    }

    /**
     * The exercise for a plan name, matched on keywords without regard to case. A name the coach
     * has no move for still gets one: reps on the joint that moves most, or a timer for a hold.
     * A hold the plan prescribes in seconds is timed even when the move usually goes in reps.
     */
    fun match(name: String, hold: Boolean = false): FormExercise {
        val found = matchOrNull(name)
        return when {
            found == null -> if (hold) GENERIC_HOLD else GENERIC
            hold && !found.isHold -> GENERIC_HOLD
            else -> found
        }
    }

    private fun words(text: String): List<String> {
        val sb = StringBuilder()
        for (c in text.lowercase()) sb.append(if (c in 'a'..'z' || c in '0'..'9') c else ' ')
        return sb.split(' ').filter { it.isNotEmpty() }
    }

    /** Whether [phrase] appears in [words] as whole words in a row, plurals allowed. */
    private fun contains(words: List<String>, phrase: String): Boolean {
        val p = phrase.split(' ')
        if (p.size > words.size) return false
        for (i in 0..words.size - p.size) {
            if (p.indices.all { k -> same(words[i + k], p[k]) }) return true
        }
        return false
    }

    private fun same(word: String, key: String) = word == key || word == key + "s" || word == key + "es"
}
