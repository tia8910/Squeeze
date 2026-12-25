package com.squeeze.core.workout

/** The parts a session is read in, in the order they are done. */
enum class MoveBlock(val title: String, val hint: String) {
    FAST("Fast start", "Short and explosive, while you are fresh"),
    SKILL("Skill practice", "Clean reps, long rests"),
    CALISTHENICS("Calisthenics", "Bodyweight at your level"),
    WEIGHTS("Weights", "The heavy lifts first"),
    CARDIO("Cardio for your goal", "After the weights, so your lifts stay strong"),
    /** Every other sport: its warm up, main set and cool down. */
    SESSION("The session", "In this order"),
}

/** Which part of a [discipline] session [item] belongs to. */
fun blockOf(item: PlannedItem, discipline: Discipline): MoveBlock = when {
    PowerTraining.isPower(item) -> MoveBlock.FAST
    item.minutes > 0 -> MoveBlock.CARDIO
    (discipline.kind != DisciplineKind.STRENGTH && !discipline.whole) || item.prescription == null -> MoveBlock.SESSION
    Calisthenics.skills.any { item.name.startsWith(it.name + ": ") } -> MoveBlock.SKILL
    discipline == Discipline.CALISTHENICS -> MoveBlock.CALISTHENICS
    // The gym's own list writes its names in capitals: a match by letter is a calisthenics step.
    Calisthenics.tracks.values.any { steps -> steps.any { it.name == item.name } } -> MoveBlock.CALISTHENICS
    else -> MoveBlock.WEIGHTS
}

/** [items] in their parts, each in its own order, nothing left out. */
fun blocksOf(items: List<PlannedItem>, discipline: Discipline): List<Pair<MoveBlock, List<PlannedItem>>> =
    items.groupBy { blockOf(it, discipline) }.toList().sortedBy { it.first.ordinal }
