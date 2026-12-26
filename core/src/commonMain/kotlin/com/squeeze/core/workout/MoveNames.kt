package com.squeeze.core.workout

import com.squeeze.core.form.FormLibrary
import com.squeeze.core.program.ExerciseLibrary

/**
 * The name of every exercise in the app, in one place. Exercise names stay in English in every
 * language: they are the names on the machines, in videos and in every gym.
 *
 * A name that is also the name of a sport ("Swimming" is a Pilates move too) is left out, so the
 * sport still reads in the user's language.
 */
object MoveNames {

    /** Mat moves, yoga poses and accessories that only live inside a session's own text. */
    private val INSIDE_SESSIONS = listOf(
        "Arm arcs", "Band external rotations", "Band pull-aparts", "Bird dog", "Boat", "Bridge", "Calf raises", "Cat and cow", "Cat cow",
        "Chair pose", "Child's pose", "Clam", "Copenhagen plank", "Crescent lunge", "Criss-cross", "Crow, or feet down squat hold", "Dart",
        "Deep squat hold", "Dolphin", "Donkey kicks", "Double-leg stretch", "Downward dog", "Frog", "Half moon", "Half roll-back", "Half split",
        "Happy baby", "Hip opener", "Hollow body hold", "Lateral lunges", "Leg pull front", "Legs up the wall", "Lizard", "Locust", "Locust, low", "Low lunge",
        "Neck holds", "Nordic curl negatives", "Pelvic curl", "Pelvic tilts", "Pigeon", "Plank", "Plank to low push-up", "Puppy pose",
        "Push-ups", "Push-ups with a reach", "Reclined butterfly", "Reclined figure four", "Reclined hamstring stretch", "Reclined twist",
        "Roll-up", "Rolling like a ball", "Rotational medicine-ball throws", "Savasana", "Saw", "Seal", "Seated forward fold", "Seated wide-leg fold",
        "Shoulder Y, T, W raises", "Shoulder bridge", "Side plank", "Side-kick series", "Side-lying leg lift", "Single-leg balance",
        "Single-leg circles", "Single-leg stretch", "Single-leg teaser", "Slow wrist curls (lowering)", "Sphinx", "Spine stretch forward",
        "Spine twist", "Stomach vacuum", "Sun salutation A", "Sun salutation B", "Supine twist", "Supported bridge", "Swan", "Teaser", "The Hundred",
        "Thread the needle", "Tree pose", "Wall roll down", "Wall sit", "Warrior II", "Warrior II → triangle → side angle", "Warrior III",
        "Wide-leg forward fold", "Wrist extensor curls",
    )

    /** Variations the plans, swaps and workouts name on their own. */
    private val VARIATIONS = listOf(
        "Assisted parallel-bar dip", "Australian chin-up row", "Bent-over row", "Belt / pendulum squat", "Chin-up (slow eccentric)",
        "Close-grip push-ups", "Dumbbell curl to press", "Dumbbell deadlift", "Dumbbell reverse lunge", "Dumbbell shoulder press",
        "Dumbbell split squat", "Dumbbell thruster", "Dumbbell high pulls", "Dumbbell swings", "Elevated pike push-up", "Farmer carry", "Floor press", "Handstand push-up negative",
        "Jump squats", "Kettlebell deadlifts", "Leg curl", "Kettlebell swings", "Medicine Ball Slam", "Negative chin-up", "Nordic curl (band)", "Nordic curl negative",
        "Plank shoulder taps", "Plank to push-up", "Power clean", "Renegade row", "Reverse lunges", "Ring dip",
        "Single-leg calf raise (deficit)", "Single-leg calf raise (weighted)", "Skater jumps", "Split squat jumps", "Squat jumps", "Step-ups",
        "Strict press", "Suitcase carry", "T-bar / chest-supported row", "Wall handstand hold", "Wall push-ups", "Weighted chin-up",
        "Weighted dip", "Weighted pull-up",
    )

    /** The eight stations of a HYROX race. "Rowing" is a sport too, so it is left to the sport. */
    private val STATIONS = listOf("SkiErg", "Sled push", "Sled pull", "Burpee broad jumps", "Sandbag lunges", "Wall balls")

    val ALL: Set<String> by lazy {
        val sports = Discipline.entries.map { it.label.lowercase() }.toSet()
        buildSet {
            ExerciseLibrary.ALL.forEach { add(it.name) }
            ExerciseLibrary.MORE.forEach { add(it.name) }
            addAll(ExerciseGuides.names)
            Calisthenics.tracks.values.flatten().forEach { add(it.name) }
            Calisthenics.skills.forEach { skill -> add(skill.name); skill.steps.forEach { add(it.name) } }
            addAll(PowerTraining.NAMES)
            Flexibility.moves.forEach { add(it.name) }
            FormLibrary.all.filter { it != FormLibrary.GENERIC && it != FormLibrary.GENERIC_HOLD }.forEach { add(it.label); add(it.logName) }
            EquipmentCatalog.ALL.filter { !it.cardio }.forEach { machine -> EquipmentCatalog.workouts(machine).forEach { add(it.name) } }
            addAll(INSIDE_SESSIONS)
            addAll(VARIATIONS)
            addAll(STATIONS)
        }.filterTo(LinkedHashSet()) { it.lowercase() !in sports }
    }

    private val known: Set<String> by lazy { ALL.flatMap { listOf(it.lowercase(), it.lowercase() + "s") }.toSet() }

    /** Whether [text] is an exercise's name, one or many of them ("Pull-ups"), in any capitals. */
    fun isName(text: String): Boolean = text.lowercase() in known
}
