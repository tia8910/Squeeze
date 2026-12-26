package com.squeeze.core.program

import com.squeeze.core.model.TrainingAge

/**
 * @param compound compound lifts are placed first in a session, while the lifter is fresh,
 *   and are the ones whose load progression drives the strength picture
 * @param level the training age a lifter needs before the move is planned for them; below it
 *   an easier option of the same muscle is used, or the muscle waits for another day
 * @param reps a rep range of the move's own, for hard bodyweight moves that cannot be done
 *   for the usual range
 */
data class Exercise(
    val name: String,
    val primary: MuscleGroup,
    val compound: Boolean,
    val equipment: Equipment,
    val level: TrainingAge = TrainingAge.NOVICE,
    val reps: IntRange? = null,
)

enum class Equipment { BARBELL, DUMBBELL, MACHINE, CABLE, BODYWEIGHT }

/**
 * The default exercises, in the order a coach would reach for them.
 *
 * For each muscle the list runs from the first choice down: the lift that carries the
 * progression, then the movement that trains it from another angle, then the alternatives for
 * other equipment. Selection keeps this order after filtering by equipment, so a full gym gets
 * a barbell lift and a cable or dumbbell partner, and a home setup falls through to dumbbell and
 * bodyweight versions of the same patterns. Every name here has a demo in the app.
 *
 * Breadth is not the point: every option is one the planner can load progressively. Users can
 * add their own; these are the defaults.
 */
object ExerciseLibrary {

    val ALL: List<Exercise> = listOf(
        // Chest
        Exercise("Barbell Bench Press", MuscleGroup.CHEST, true, Equipment.BARBELL),
        Exercise("Incline Dumbbell Press", MuscleGroup.CHEST, true, Equipment.DUMBBELL),
        Exercise("Cable Fly", MuscleGroup.CHEST, false, Equipment.CABLE),
        Exercise("Dumbbell Bench Press", MuscleGroup.CHEST, true, Equipment.DUMBBELL),
        Exercise("Smith Machine Bench Press", MuscleGroup.CHEST, true, Equipment.MACHINE),
        Exercise("Push-Up", MuscleGroup.CHEST, true, Equipment.BODYWEIGHT),
        // Back
        Exercise("Barbell Row", MuscleGroup.BACK, true, Equipment.BARBELL),
        Exercise("Lat Pulldown", MuscleGroup.BACK, true, Equipment.MACHINE),
        Exercise("Seated Cable Row", MuscleGroup.BACK, true, Equipment.CABLE),
        Exercise("Pull-Up", MuscleGroup.BACK, true, Equipment.BODYWEIGHT, TrainingAge.INTERMEDIATE, 4..8),
        Exercise("One-Arm Dumbbell Row", MuscleGroup.BACK, true, Equipment.DUMBBELL),
        Exercise("Close-Grip Pulldown", MuscleGroup.BACK, true, Equipment.CABLE),
        Exercise("Straight-Arm Pulldown", MuscleGroup.BACK, false, Equipment.CABLE),
        Exercise("Australian Row", MuscleGroup.BACK, true, Equipment.BODYWEIGHT),
        // Quads
        Exercise("Back Squat", MuscleGroup.QUADS, true, Equipment.BARBELL),
        Exercise("Leg Press", MuscleGroup.QUADS, true, Equipment.MACHINE),
        Exercise("Bulgarian Split Squat", MuscleGroup.QUADS, true, Equipment.DUMBBELL),
        Exercise("Front Squat", MuscleGroup.QUADS, true, Equipment.BARBELL),
        Exercise("Goblet Squat", MuscleGroup.QUADS, true, Equipment.DUMBBELL),
        Exercise("Split Squat", MuscleGroup.QUADS, true, Equipment.BODYWEIGHT),
        // Hamstrings
        Exercise("Romanian Deadlift", MuscleGroup.HAMSTRINGS, true, Equipment.BARBELL),
        Exercise("Lying Leg Curl", MuscleGroup.HAMSTRINGS, false, Equipment.MACHINE),
        Exercise("Dumbbell Romanian Deadlift", MuscleGroup.HAMSTRINGS, true, Equipment.DUMBBELL),
        Exercise("Nordic Curl", MuscleGroup.HAMSTRINGS, false, Equipment.BODYWEIGHT, TrainingAge.ADVANCED, 3..6),
        // Glutes
        Exercise("Hip Thrust", MuscleGroup.GLUTES, true, Equipment.BARBELL),
        Exercise("Smith Machine Hip Thrust", MuscleGroup.GLUTES, true, Equipment.MACHINE),
        Exercise("Glute Bridge", MuscleGroup.GLUTES, true, Equipment.BODYWEIGHT),
        Exercise("Single-Leg Glute Bridge", MuscleGroup.GLUTES, false, Equipment.BODYWEIGHT),
        // Shoulders
        Exercise("Overhead Press", MuscleGroup.SHOULDERS, true, Equipment.BARBELL),
        Exercise("Dumbbell Lateral Raise", MuscleGroup.SHOULDERS, false, Equipment.DUMBBELL),
        Exercise("Seated Dumbbell Shoulder Press", MuscleGroup.SHOULDERS, true, Equipment.DUMBBELL),
        Exercise("Cable Lateral Raise", MuscleGroup.SHOULDERS, false, Equipment.CABLE),
        Exercise("Face Pull", MuscleGroup.SHOULDERS, false, Equipment.CABLE),
        Exercise("Reverse Pec Deck", MuscleGroup.SHOULDERS, false, Equipment.MACHINE),
        Exercise("Pike Push-Up", MuscleGroup.SHOULDERS, true, Equipment.BODYWEIGHT),
        // Biceps
        Exercise("Barbell Curl", MuscleGroup.BICEPS, false, Equipment.BARBELL),
        Exercise("Incline Dumbbell Curl", MuscleGroup.BICEPS, false, Equipment.DUMBBELL),
        Exercise("Cable Curl", MuscleGroup.BICEPS, false, Equipment.CABLE),
        Exercise("Dumbbell Curl", MuscleGroup.BICEPS, false, Equipment.DUMBBELL),
        Exercise("Preacher Hammer Curl", MuscleGroup.BICEPS, false, Equipment.DUMBBELL),
        // Triceps
        Exercise("Triceps Pushdown", MuscleGroup.TRICEPS, false, Equipment.CABLE),
        Exercise("Overhead Cable Extension", MuscleGroup.TRICEPS, false, Equipment.CABLE),
        Exercise("EZ Bar Skull Crusher", MuscleGroup.TRICEPS, false, Equipment.BARBELL),
        Exercise("Parallel-Bar Dip", MuscleGroup.TRICEPS, true, Equipment.BODYWEIGHT, TrainingAge.INTERMEDIATE, 5..10),
        Exercise("Bench Dip", MuscleGroup.TRICEPS, false, Equipment.BODYWEIGHT),
        // Calves
        Exercise("Standing Calf Raise", MuscleGroup.CALVES, false, Equipment.MACHINE),
        Exercise("Leg Press Calf Raise", MuscleGroup.CALVES, false, Equipment.MACHINE),
        Exercise("Single-Leg Calf Raise", MuscleGroup.CALVES, false, Equipment.BODYWEIGHT),
        // Core
        Exercise("Cable Crunch", MuscleGroup.ABS, false, Equipment.CABLE),
        Exercise("Hanging Knee Raise", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Dead Bug", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Hanging Leg Raise", MuscleGroup.ABS, false, Equipment.BODYWEIGHT, TrainingAge.INTERMEDIATE),
    )

    /**
     * More moves to log by hand. The planner does not choose from these, so a week stays built on
     * the lifts above; someone who trains them finds them by name, with the right muscle.
     */
    val MORE: List<Exercise> = listOf(
        // Chest
        Exercise("Incline Barbell Bench Press", MuscleGroup.CHEST, true, Equipment.BARBELL),
        Exercise("Decline Bench Press", MuscleGroup.CHEST, true, Equipment.BARBELL),
        Exercise("Dumbbell Fly", MuscleGroup.CHEST, false, Equipment.DUMBBELL),
        Exercise("Machine Chest Press", MuscleGroup.CHEST, true, Equipment.MACHINE),
        Exercise("Pec Deck Fly", MuscleGroup.CHEST, false, Equipment.MACHINE),
        // Back
        Exercise("Barbell Deadlift", MuscleGroup.BACK, true, Equipment.BARBELL),
        Exercise("T-Bar Row", MuscleGroup.BACK, true, Equipment.BARBELL),
        Exercise("Machine Row", MuscleGroup.BACK, true, Equipment.MACHINE),
        Exercise("Barbell Shrug", MuscleGroup.BACK, false, Equipment.BARBELL),
        Exercise("Dumbbell Shrug", MuscleGroup.BACK, false, Equipment.DUMBBELL),
        Exercise("Dead hang", MuscleGroup.BACK, false, Equipment.BODYWEIGHT),
        Exercise("Superman hold", MuscleGroup.BACK, false, Equipment.BODYWEIGHT),
        // Legs
        Exercise("Leg Extension", MuscleGroup.QUADS, false, Equipment.MACHINE),
        Exercise("Hack Squat", MuscleGroup.QUADS, true, Equipment.MACHINE),
        Exercise("Walking Lunge", MuscleGroup.QUADS, true, Equipment.DUMBBELL),
        Exercise("Dumbbell Step-Up", MuscleGroup.QUADS, true, Equipment.DUMBBELL),
        Exercise("Bodyweight Squat", MuscleGroup.QUADS, true, Equipment.BODYWEIGHT),
        Exercise("Wall sit", MuscleGroup.QUADS, false, Equipment.BODYWEIGHT),
        Exercise("Seated Leg Curl", MuscleGroup.HAMSTRINGS, false, Equipment.MACHINE),
        Exercise("Barbell Good Morning", MuscleGroup.HAMSTRINGS, true, Equipment.BARBELL),
        Exercise("Sumo Deadlift", MuscleGroup.GLUTES, true, Equipment.BARBELL),
        Exercise("Cable Kickback", MuscleGroup.GLUTES, false, Equipment.CABLE),
        Exercise("Hip Abduction Machine", MuscleGroup.GLUTES, false, Equipment.MACHINE),
        Exercise("Seated Calf Raise", MuscleGroup.CALVES, false, Equipment.MACHINE),
        // Shoulders
        Exercise("Arnold Press", MuscleGroup.SHOULDERS, true, Equipment.DUMBBELL),
        Exercise("Machine Shoulder Press", MuscleGroup.SHOULDERS, true, Equipment.MACHINE),
        Exercise("Dumbbell Front Raise", MuscleGroup.SHOULDERS, false, Equipment.DUMBBELL),
        Exercise("Dumbbell Rear Delt Fly", MuscleGroup.SHOULDERS, false, Equipment.DUMBBELL),
        Exercise("Upright Row", MuscleGroup.SHOULDERS, true, Equipment.BARBELL),
        // Arms
        Exercise("Hammer Curl", MuscleGroup.BICEPS, false, Equipment.DUMBBELL),
        Exercise("Concentration Curl", MuscleGroup.BICEPS, false, Equipment.DUMBBELL),
        Exercise("EZ Bar Curl", MuscleGroup.BICEPS, false, Equipment.BARBELL),
        Exercise("Close-Grip Bench Press", MuscleGroup.TRICEPS, true, Equipment.BARBELL),
        Exercise("Dumbbell Triceps Kickback", MuscleGroup.TRICEPS, false, Equipment.DUMBBELL),
        Exercise("Dumbbell Overhead Extension", MuscleGroup.TRICEPS, false, Equipment.DUMBBELL),
        // Core
        Exercise("Copenhagen plank", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Plank shoulder taps", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Crunch", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Sit-Up", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Bicycle Crunch", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Reverse Crunch", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Russian Twist", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Mountain Climber", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Flutter Kicks", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Bird dog", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Ab Wheel Rollout", MuscleGroup.ABS, false, Equipment.BODYWEIGHT),
        Exercise("Pallof Press", MuscleGroup.ABS, false, Equipment.CABLE),
        Exercise("Cable Woodchop", MuscleGroup.ABS, false, Equipment.CABLE),
        Exercise("Machine Crunch", MuscleGroup.ABS, false, Equipment.MACHINE),
    )

    /** The move called [name], from either list. */
    fun named(name: String): Exercise? =
        ALL.firstOrNull { it.name.equals(name, true) } ?: MORE.firstOrNull { it.name.equals(name, true) }

    /** Exercises for [group] that the user can actually perform with [available] equipment, best first. */
    fun forGroup(group: MuscleGroup, available: Set<Equipment>): List<Exercise> =
        ALL.filter { it.primary == group && it.equipment in available }

    /**
     * [forGroup] for a lifter of [trainingAge]: moves that need more experience are left
     * out, so a novice gets the Australian row and the knee raise, not the pull-up, the dip or
     * the Nordic curl. Can be empty.
     */
    fun forGroup(group: MuscleGroup, available: Set<Equipment>, trainingAge: TrainingAge): List<Exercise> =
        forGroup(group, available).filter { it.level <= trainingAge }
}
