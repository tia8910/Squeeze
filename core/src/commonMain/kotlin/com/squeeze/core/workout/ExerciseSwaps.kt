package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup

/** What to do instead when a machine is taken: the same muscle, with something else in the gym. */
object ExerciseSwaps {
    private const val MOST = 3

    /**
     * Up to three, best first: the same kind of lift, and on other equipment, since the thing
     * that is taken is the thing to stay away from.
     *
     * @param taken what the session already has
     */
    fun of(
        name: String,
        group: MuscleGroup?,
        equipment: Set<Equipment>,
        level: TrainingAge,
        taken: Set<String> = emptySet(),
    ): List<String> {
        val old = ExerciseLibrary.ALL.firstOrNull { it.name == name }
        val muscle = group ?: old?.primary ?: return emptyList()
        val compound = old?.compound ?: true
        return ExerciseLibrary.ALL
            .filter { it.primary == muscle && it.name != name && it.name !in taken && it.equipment in equipment && it.level <= level }
            .sortedWith(
                compareBy(
                    { it.compound != compound },
                    { it.equipment == old?.equipment },
                    { it.equipment == Equipment.BODYWEIGHT },
                    // The same move on something else, "Dumbbell Bench Press" for the barbell's.
                    { -words(it.name).count { w -> w in words(name) } },
                ),
            )
            .take(MOST)
            .map { it.name }
    }

    private fun words(name: String) = name.lowercase().split(' ', '-').toSet() - setOf("barbell", "dumbbell", "cable", "machine")
}
