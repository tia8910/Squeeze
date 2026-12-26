package com.squeeze.core.workout

import com.squeeze.core.nutrition.FoodFinder
import com.squeeze.core.program.Exercise
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import kotlin.math.min

/**
 * Finds an exercise by what people really type: part of a name, a gym short form ("rdl"), a muscle
 * ("abs"), a hyphen left out ("pushup") or a letter wrong ("blank" for Plank).
 */
object MoveSearch {

    /** @param also the name in the user's own language, when it has one */
    data class Move(val name: String, val group: MuscleGroup?, val also: String? = null)

    /** @param sure false when nothing matched as typed and these are the closest names */
    data class Found(val moves: List<Move>, val sure: Boolean)

    /** Every move the log offers: the plan's own library first, then the wider list, machines and calisthenics. */
    val ALL: List<Move> by lazy {
        val library = (ExerciseLibrary.ALL + ExerciseLibrary.MORE).map { Move(it.name, it.primary) }
        val machines = EquipmentCatalog.ALL.filter { !it.cardio }
            .flatMap { m -> EquipmentCatalog.workouts(m).map { Move(it.name, it.group) } }
        val cali = Calisthenics.tracks.flatMap { (track, steps) -> steps.map { Move(it.name, groupOf(track)) } }
        (library + machines + cali).distinctBy { squash(it.name) }
    }

    private fun groupOf(track: CaliTrack): MuscleGroup = when (track) {
        CaliTrack.PULL -> MuscleGroup.BACK
        CaliTrack.PUSH -> MuscleGroup.CHEST
        CaliTrack.LEGS -> MuscleGroup.QUADS
        CaliTrack.CORE -> MuscleGroup.ABS
    }

    private val SHORT = mapOf(
        "rdl" to "romanian deadlift", "ohp" to "overhead press", "db" to "dumbbell", "bb" to "barbell", "kb" to "kettlebell",
        "bss" to "bulgarian split squat", "skullcrusher" to "skull crusher", "skullcrushers" to "skull crusher", "situps" to "sit up", "pec" to "pec",
        "بلانك" to "plank", "سكوات" to "squat", "سكوت" to "squat", "ديدليفت" to "deadlift",
    )

    private val MUSCLES = mapOf(
        "chest" to setOf(MuscleGroup.CHEST), "pecs" to setOf(MuscleGroup.CHEST),
        "back" to setOf(MuscleGroup.BACK), "lats" to setOf(MuscleGroup.BACK),
        "shoulder" to setOf(MuscleGroup.SHOULDERS), "shoulders" to setOf(MuscleGroup.SHOULDERS), "delts" to setOf(MuscleGroup.SHOULDERS),
        "arms" to setOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS), "biceps" to setOf(MuscleGroup.BICEPS), "triceps" to setOf(MuscleGroup.TRICEPS),
        "legs" to setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES),
        "quads" to setOf(MuscleGroup.QUADS), "hamstrings" to setOf(MuscleGroup.HAMSTRINGS), "hamstring" to setOf(MuscleGroup.HAMSTRINGS),
        "glutes" to setOf(MuscleGroup.GLUTES), "calves" to setOf(MuscleGroup.CALVES), "calf" to setOf(MuscleGroup.CALVES),
        "abs" to setOf(MuscleGroup.ABS), "core" to setOf(MuscleGroup.ABS),
    )

    fun find(query: String, moves: List<Move> = ALL): Found {
        val typed = FoodFinder.normalise(query)
        if (typed.isEmpty()) return Found(moves, sure = true)
        val words = typed.split(' ').flatMap { (SHORT[it] ?: it).split(' ') }
        val whole = words.joinToString("")
        val muscle = MUSCLES[typed]

        val ranked = moves.mapNotNull { move ->
            val rank = listOfNotNull(move.name, move.also).minOf { rank(words, whole, it) }
            when {
                rank < NONE -> move to rank
                muscle != null && move.group in muscle -> move to BY_MUSCLE
                else -> null
            }
        }
        if (ranked.isNotEmpty()) return Found(ranked.sortedBy { it.second }.map { it.first }, sure = true)

        // Nothing as typed: the closest names, if they are close enough to be a slip of the finger.
        val near = moves.mapNotNull { move ->
            val far = listOfNotNull(move.name, move.also).minOf { slips(words, it) }
            if (far <= words.size * 2 && far < NONE) move to far else null
        }
        val best = near.minOfOrNull { it.second } ?: return Found(emptyList(), sure = false)
        return Found(near.filter { it.second == best }.map { it.first }.take(MOST_NEAR), sure = false)
    }

    /** 0 the name itself, then it starts with it, then every word starts a word of it, then it is inside it. */
    private fun rank(words: List<String>, whole: String, name: String): Int {
        val clean = FoodFinder.normalise(name)
        val parts = clean.split(' ')
        val joined = parts.joinToString("")
        return when {
            joined == whole -> 0
            joined.startsWith(whole) -> 1
            words.all { w -> parts.any { it.startsWith(w) } } -> 2
            // "pushups", "planks": the plural of a name.
            whole.length > 3 && whole.endsWith("s") && joined.contains(whole.dropLast(1)) -> 3
            whole.length >= 3 && joined.contains(whole) || words.all { w -> clean.contains(w) } -> 3
            else -> NONE
        }
    }

    /** How many letters are wrong between what was typed and [name], or [NONE] when a word is nowhere near. */
    private fun slips(words: List<String>, name: String): Int {
        val parts = FoodFinder.normalise(name).split(' ')
        return words.sumOf { w ->
            // One wrong letter in a short word, two in a long one. Three letters have to be right.
            val allowed = when (w.length) { in 0..3 -> 0; in 4..6 -> 1; else -> 2 }
            val far = parts.minOf { p -> min(distance(w, p), if (p.length > w.length) distance(w, p.take(w.length)) else NONE) }
            if (far <= allowed) far else return NONE
        }
    }

    /** Letters added, dropped, changed or swapped with the next one. */
    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            val same = if (a[i - 1] == b[j - 1]) 0 else 1
            var best = min(min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + same)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) best = min(best, d[i - 2][j - 2] + 1)
            d[i][j] = best
        }
        return d[a.length][b.length]
    }

    /** One name for "Pull-Up", "Pull up" and "pull-up". */
    fun squash(name: String): String = FoodFinder.normalise(name).replace(" ", "")

    private const val BY_MUSCLE = 4
    private const val NONE = 1_000
    private const val MOST_NEAR = 6
}
