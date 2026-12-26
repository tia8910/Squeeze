package com.squeeze.core.program

/** One day of a weekly split. */
data class SplitDay(val name: String, val groups: List<MuscleGroup>)

/**
 * The way the user likes to split the gym week. [AUTO] lets the coach choose from the number of
 * days, the evidence based default; the others are built for any number of days.
 */
enum class SplitStyle(val label: String, val blurb: String) {
    AUTO("Coach picks", "The best fit for your days, every muscle at least twice a week."),
    FULL_BODY("Full body", "Every session trains the whole body."),
    UPPER_LOWER("Upper and lower", "Upper body one day, legs the next."),
    PUSH_PULL_LEGS("Push pull legs", "Chest, shoulders and triceps; back and biceps; legs."),
    ARNOLD("Arnold split", "Chest and back; shoulders and arms; legs."),
    BODY_PART("Body part", "One or two muscles a day, the classic bodybuilding week."),
}

/**
 * Chooses a weekly split for a given training frequency.
 *
 * Frequency drives structure, not preference: at two and three days a week only full-body
 * training hits each muscle twice, while at five or six days a body-part split is the only
 * way to fit the volume without stacking overlapping fatigue on consecutive days.
 */
object SplitPlanner {

    /** The week in [style] for [daysPerWeek] gym days (2 to 6). */
    fun plan(daysPerWeek: Int, style: SplitStyle): List<SplitDay> {
        val days = daysPerWeek.coerceIn(2, 6)
        return when (style) {
            SplitStyle.AUTO -> plan(days)
            SplitStyle.FULL_BODY -> if (days == 2) plan(2) else cycle(plan(3), days)
            // The four day upper and lower days, in turn.
            SplitStyle.UPPER_LOWER -> cycle(plan(4).map { it.copy(name = it.name.substringBefore(' ')) }, days)
            SplitStyle.PUSH_PULL_LEGS -> if (days == 2) listOf(UPPER, LEGS) else cycle(listOf(PUSH, PULL, LEGS), days)
            SplitStyle.ARNOLD -> if (days == 2) listOf(UPPER_ALL, LEGS_ALL) else cycle(listOf(CHEST_BACK, SHOULDERS_ARMS, LEGS_ALL), days)
            SplitStyle.BODY_PART -> when (days) {
                2 -> listOf(UPPER_ALL, LEGS_ALL)
                3 -> listOf(CHEST_TRI, BACK_BI, LEGS_SHOULDERS)
                4 -> listOf(CHEST_TRI, BACK_BI, LEGS_ALL, SHOULDERS_ABS)
                5 -> listOf(CHEST, BACK, LEGS_ALL, SHOULDERS_ABS, ARMS)
                else -> listOf(CHEST, BACK, LEGS_ALL, SHOULDERS_ABS, ARMS, LEGS_B)
            }
        }
    }

    /** How many days of [week] train the big muscle that comes up least: chest, back, shoulders or legs. */
    fun timesTrained(week: List<SplitDay>): Int = listOf(
        setOf(MuscleGroup.CHEST),
        setOf(MuscleGroup.BACK),
        setOf(MuscleGroup.SHOULDERS),
        setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS),
    ).minOf { big -> week.count { day -> day.groups.any { it in big } } }

    /**
     * [templates] in turn for [days] days. A day name that comes round more than once is
     * lettered A, B, C, so each session has its own name.
     */
    private fun cycle(templates: List<SplitDay>, days: Int): List<SplitDay> {
        val picked = (0 until days).map { templates[it % templates.size] }
            .map { it.copy(name = it.name.removeSuffix(" A").removeSuffix(" B").removeSuffix(" C")) }
        val repeats = picked.groupingBy { it.name }.eachCount()
        val seen = HashMap<String, Int>()
        return picked.map { d ->
            if ((repeats[d.name] ?: 0) < 2) return@map d
            val n = seen.getOrElse(d.name) { 0 }
            seen[d.name] = n + 1
            d.copy(name = "${d.name} ${'A' + n}")
        }
    }
    private val PUSH = SplitDay("Push", listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS))
    private val PULL = SplitDay("Pull", listOf(MuscleGroup.BACK, MuscleGroup.BICEPS, MuscleGroup.ABS))
    private val LEGS = SplitDay("Legs", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES))
    private val UPPER = SplitDay("Upper", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS))
    private val UPPER_ALL = SplitDay("Upper", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.ABS))
    private val LEGS_ALL = SplitDay("Legs", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABS))
    private val CHEST_BACK = SplitDay("Chest and back", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.ABS))
    private val SHOULDERS_ARMS = SplitDay("Shoulders and arms", listOf(MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS))
    private val CHEST_TRI = SplitDay("Chest and triceps", listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS))
    private val BACK_BI = SplitDay("Back and biceps", listOf(MuscleGroup.BACK, MuscleGroup.BICEPS))
    private val LEGS_SHOULDERS = SplitDay("Legs and shoulders", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.SHOULDERS, MuscleGroup.CALVES))
    private val SHOULDERS_ABS = SplitDay("Shoulders and abs", listOf(MuscleGroup.SHOULDERS, MuscleGroup.ABS))
    private val CHEST = SplitDay("Chest", listOf(MuscleGroup.CHEST, MuscleGroup.ABS))
    private val BACK = SplitDay("Back", listOf(MuscleGroup.BACK))
    private val ARMS = SplitDay("Arms", listOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS))
    private val LEGS_B = SplitDay("Legs B", listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABS))

    fun plan(daysPerWeek: Int): List<SplitDay> = when (daysPerWeek) {
        // Two days: both full body, so every muscle is trained twice a week.
        2 -> listOf(
            SplitDay("Full Body A", listOf(MuscleGroup.QUADS, MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES, MuscleGroup.TRICEPS, MuscleGroup.BICEPS, MuscleGroup.CALVES, MuscleGroup.ABS)),
            SplitDay("Full Body B", listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.BACK, MuscleGroup.CHEST, MuscleGroup.QUADS, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES, MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.CALVES, MuscleGroup.ABS)),
        )

        // Three days: three full body days, each muscle on two of them.
        3 -> listOf(
            SplitDay("Full Body A", listOf(MuscleGroup.QUADS, MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.ABS)),
            SplitDay("Full Body B", listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.BACK, MuscleGroup.CHEST, MuscleGroup.GLUTES, MuscleGroup.BICEPS, MuscleGroup.CALVES, MuscleGroup.ABS)),
            SplitDay("Full Body C", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS, MuscleGroup.GLUTES, MuscleGroup.TRICEPS, MuscleGroup.BICEPS, MuscleGroup.CALVES)),
        )

        4 -> listOf(
            SplitDay("Upper A", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS)),
            SplitDay("Lower A", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES)),
            SplitDay("Upper B", listOf(MuscleGroup.BACK, MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS)),
            SplitDay("Lower B", listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.QUADS, MuscleGroup.ABS)),
        )

        5 -> listOf(
            SplitDay("Push", listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)),
            SplitDay("Pull", listOf(MuscleGroup.BACK, MuscleGroup.BICEPS)),
            SplitDay("Legs", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES)),
            SplitDay("Upper", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS)),
            SplitDay("Lower", listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.QUADS, MuscleGroup.ABS)),
        )

        else -> listOf(
            SplitDay("Push A", listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)),
            SplitDay("Pull A", listOf(MuscleGroup.BACK, MuscleGroup.BICEPS)),
            SplitDay("Legs A", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES)),
            SplitDay("Push B", listOf(MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.TRICEPS)),
            SplitDay("Pull B", listOf(MuscleGroup.BACK, MuscleGroup.BICEPS, MuscleGroup.ABS)),
            SplitDay("Legs B", listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.QUADS, MuscleGroup.CALVES)),
        )
    }
}
