package com.squeeze.core.workout

/** One line of the coach's: the clip that says it (`vo_<id>`) and its words. */
data class HoldLine(val id: String, val text: String)

/**
 * What the coach says while a move is held. Each kind of hold fails in its own way, a plank at
 * the hips and a handstand at the shoulders, so each has its own words.
 */
enum class HoldTalk(val ready: HoldLine, val cues: List<HoldLine>) {
    PLANK(
        HoldLine("hold_plank_ready", "Forearms down, one straight line."),
        listOf(
            HoldLine("hold_plank_1", "Squeeze your glutes. Hips level."),
            HoldLine("hold_plank_2", "Push the floor away. Brace your belly."),
            HoldLine("hold_plank_3", "Don't let the hips sag. Breathe."),
        ),
    ),
    SIDE_PLANK(
        HoldLine("hold_side_ready", "On your side, elbow under the shoulder."),
        listOf(
            HoldLine("hold_side_1", "Lift your hips. Long, straight line."),
            HoldLine("hold_side_2", "Top hip over the bottom one."),
            HoldLine("hold_side_3", "Push through the elbow. Keep breathing."),
        ),
    ),
    HOLLOW(
        HoldLine("hold_hollow_ready", "On your back, lower back pressed down."),
        listOf(
            HoldLine("hold_hollow_1", "Lower back stays on the floor."),
            HoldLine("hold_hollow_2", "Ribs down. Short, easy breaths."),
            HoldLine("hold_hollow_3", "Too hard? Bend the knees and stay tight."),
        ),
    ),
    ARCH(
        HoldLine("hold_arch_ready", "Face down, arms long."),
        listOf(
            HoldLine("hold_arch_1", "Squeeze your glutes. Legs together."),
            HoldLine("hold_arch_2", "Eyes on the floor. Long neck."),
        ),
    ),
    HANG(
        HoldLine("hold_hang_ready", "Take the bar. Full grip."),
        listOf(
            HoldLine("hold_hang_1", "Shoulders away from your ears."),
            HoldLine("hold_hang_2", "Grip hard. Body still."),
            HoldLine("hold_hang_3", "Straight arms. Slow breaths."),
        ),
    ),
    L_SIT(
        HoldLine("hold_lsit_ready", "Hands down, arms locked."),
        listOf(
            HoldLine("hold_lsit_1", "Push down. Shoulders low."),
            HoldLine("hold_lsit_2", "Legs up, toes pointed."),
        ),
    ),
    LEVER(
        HoldLine("hold_lever_ready", "Take the bar. Arms straight."),
        listOf(
            HoldLine("hold_lever_1", "Arms locked. Hips level with your shoulders."),
            HoldLine("hold_lever_2", "Squeeze everything. Stay flat."),
        ),
    ),
    PLANCHE(
        HoldLine("hold_planche_ready", "Hands down, fingers spread."),
        listOf(
            HoldLine("hold_planche_1", "Lean forward. Elbows locked."),
            HoldLine("hold_planche_2", "Push the floor away. Round your upper back."),
        ),
    ),
    HANDSTAND(
        HoldLine("hold_handstand_ready", "Hands shoulder width. Kick up with control."),
        listOf(
            HoldLine("hold_handstand_1", "Push tall through your shoulders."),
            HoldLine("hold_handstand_2", "Ribs in, glutes tight."),
            HoldLine("hold_handstand_3", "Balance with your fingers. Breathe."),
        ),
    ),
    LEGS(
        HoldLine("hold_legs_ready", "Back flat, thighs level."),
        listOf(
            HoldLine("hold_legs_1", "Weight in your heels. Chest up."),
            HoldLine("hold_legs_2", "Hands off your legs. Let them work."),
        ),
    ),
    OTHER(
        HoldLine("hold_other_ready", "Get into place."),
        listOf(
            HoldLine("hold_other_1", "Hold still and keep breathing."),
            HoldLine("hold_other_2", "Stay tight. Own the position."),
        ),
    ),
    ;

    /**
     * The seconds the coach speaks at, for a hold of [range] seconds: a cue early on, then one
     * about every ten seconds, the call for the last ten, and a word a second after each bell.
     * Past the range he keeps an eye on the form until it stops.
     */
    fun lineAt(second: Int, range: IntRange): HoldLine? {
        val top = range.last + 1
        val target = (range.first + 1).takeIf { range.last - range.first >= GAP }
        val ten = (range.last - 10).takeIf { it >= 15 && (target == null || it - target >= GAP || target - it >= GAP) }
        when (second) {
            top -> return TOP
            target -> return TARGET
            ten -> return TEN_MORE
        }
        // Every ten seconds from the fourth, unless another call is that close.
        if (second < FIRST_CUE || (second - FIRST_CUE) % 10 != 0) return null
        if (listOfNotNull(top, target, ten).any { kotlin.math.abs(it - second) < GAP }) return null
        return cues[(second - FIRST_CUE) / 10 % cues.size]
    }

    companion object {
        val TARGET = HoldLine("hold_target", "That's your target. Stay if your form is good.")
        val TEN_MORE = HoldLine("hold_ten", "Ten more seconds. Stay with me.")
        val TOP = HoldLine("hold_top", "Top of your range. Strong work.")
        val DONE = HoldLine("hold_done", "Good hold. Log it and rest.")

        /** Seconds a line needs to itself. */
        private const val GAP = 4
        private const val FIRST_CUE = 4

        val all: List<HoldLine> get() = entries.flatMap { it.cues + it.ready } + listOf(TARGET, TEN_MORE, TOP, DONE)

        /** The kind of hold a move is, by its name; a skill's step stands after its colon. */
        fun of(exercise: String): HoldTalk {
            val n = exercise.substringAfter(": ").lowercase()
            return when {
                "handstand" in n || "wall" in n && "plank" in n || "toe" in n && "heel" in n -> HANDSTAND
                "copenhagen" in n || "side plank" in n || "flag" in n -> SIDE_PLANK
                "planche" in n || "frog" in n || "crow" in n -> PLANCHE
                "lever" in n -> LEVER
                "plank" in n -> PLANK
                "hollow" in n -> HOLLOW
                "arch" in n || "superman" in n -> ARCH
                "hang" in n -> HANG
                "l-sit" in n || "v-sit" in n -> L_SIT
                "wall" in n && "sit" in n || "squat" in n -> LEGS
                else -> OTHER
            }
        }
    }
}
