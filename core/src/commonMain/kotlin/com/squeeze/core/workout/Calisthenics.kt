package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.MuscleGroup

/** The four strength tracks of calisthenics. Each is one ladder, easiest first. */
enum class CaliTrack(val label: String) { PULL("Pull"), PUSH("Push"), LEGS("Legs"), CORE("Core") }

/**
 * One step on a ladder.
 *
 * @param reps the range to work in; for a hold, seconds
 * @param how three short steps for the guide
 * @param mistakes the two errors that matter most
 */
data class CaliStep(
    val name: String,
    val reps: IntRange,
    val hold: Boolean = false,
    val how: List<String> = emptyList(),
    val mistakes: List<String> = emptyList(),
)

/**
 * A skill and the steps that build it.
 *
 * @param ready what the user should manage first, in words
 * @param about a rough time from the first step to the skill
 */
data class CaliSkill(val id: String, val name: String, val ready: String, val about: String, val steps: List<CaliStep>)

/**
 * The calisthenics library: four strength ladders and eight skills, and the rule that moves a
 * user up a ladder.
 *
 * **The rule.** Every step has a rep range. Hit the top of it on every set, in two separate
 * sessions, and the next step is due. Nothing is stored: the level is worked out again from the
 * log each time, so a missed week or a deleted set can never leave someone on a step they did not
 * earn, and a user who logs the harder move on their own is placed by what they did.
 */
object Calisthenics {

    private fun r(name: String, reps: IntRange, how: List<String>, mistakes: List<String>) = CaliStep(name, reps, false, how, mistakes)
    private fun h(name: String, secs: IntRange, how: List<String>, mistakes: List<String>) = CaliStep(name, secs, true, how, mistakes)

    val tracks: Map<CaliTrack, List<CaliStep>> = mapOf(
        CaliTrack.PULL to listOf(
            r("Australian row", 8..12, listOf("Hang under a low bar, body straight, heels down.", "Pull your chest to the bar.", "Lower slowly to straight arms."), listOf("Hips sagging.", "Shrugging the shoulders up.")),
            r("Negative pull-up", 4..6, listOf("Jump or step to the top, chin over the bar.", "Lower for 4 to 5 seconds.", "Reset and repeat."), listOf("Dropping fast at the bottom.", "Letting the shoulders go loose.")),
            r("Chin-up", 6..8, listOf("Palms facing you, shoulder width.", "Pull until the chin clears the bar.", "Lower for 3 seconds to straight arms."), listOf("Swinging the legs.", "Half reps at the bottom.")),
            r("Pull-up", 6..10, listOf("Palms away, a little wider than the shoulders.", "Pull the shoulders down first, then the chest up.", "Lower under control to a dead hang."), listOf("Kipping.", "Stopping short of the bar.")),
            r("L pull-up", 5..8, listOf("Lift the legs straight out in front.", "Pull with the legs held level.", "Lower without dropping the legs."), listOf("Bending the knees.", "Leaning back to cheat.")),
            r("Archer pull-up", 4..6, listOf("Wide grip.", "Pull toward one hand, the other arm straightens.", "Lower, then the other side."), listOf("Bending the straight arm.", "Rushing the switch.")),
            r("High pull-up", 5..8, listOf("Pull hard and fast.", "Bring the bar to the lower chest.", "Lower under control."), listOf("Swinging for height.", "Losing tension at the top.")),
            r("Muscle-up", 2..5, listOf("Pull explosively to the chest.", "Lean the chest over the bar and turn the wrists.", "Press to straight arms on top."), listOf("Chicken-winging one arm.", "Too much swing.")),
        ),
        CaliTrack.PUSH to listOf(
            r("Incline push-up", 10..15, listOf("Hands on a bench, body straight.", "Lower the chest to the edge.", "Press back to straight arms."), listOf("Hips sagging.", "Elbows flared wide.")),
            r("Knee push-up", 10..15, listOf("Knees down, hips in line.", "Lower the chest to the floor.", "Press up."), listOf("Hips piking up.", "Head dropping.")),
            r("Push-up", 8..15, listOf("Hands under the shoulders, body straight.", "Lower until the chest nearly touches.", "Press up, elbows at about 45 degrees."), listOf("Hips sagging.", "Half reps.")),
            r("Diamond push-up", 8..12, listOf("Hands together under the chest.", "Lower with the elbows close.", "Press up."), listOf("Elbows flaring.", "Shoulders shrugging.")),
            r("Dips", 6..10, listOf("Support on straight arms on parallel bars.", "Lower until the shoulders are below the elbows.", "Press back up."), listOf("Going too shallow.", "Shoulders rolling forward.")),
            r("Pike push-up", 6..10, listOf("Hips high, body an upside down V.", "Lower the head toward the floor between the hands.", "Press back up."), listOf("Hips dropping.", "Elbows flared.")),
            r("Archer push-up", 5..8, listOf("Hands wide.", "Lower toward one hand, the other arm straight.", "Press up, then the other side."), listOf("Bending the straight arm.", "Twisting the hips.")),
            r("Pseudo-planche push-up", 5..8, listOf("Hands by the hips, fingers turned out.", "Lean the shoulders well past the hands.", "Lower and press, keeping the lean."), listOf("Losing the lean at the top.", "Hips piking.")),
            r("Handstand push-up", 3..6, listOf("Kick up to a handstand against the wall.", "Lower the head to the floor under control.", "Press back to straight arms."), listOf("Arching the lower back.", "Dropping fast.")),
        ),
        CaliTrack.LEGS to listOf(
            r("Box squat", 10..15, listOf("Stand in front of a box or chair.", "Sit back until you touch it.", "Stand up through the heels."), listOf("Knees caving in.", "Dropping onto the box.")),
            r("Squat", 12..20, listOf("Feet shoulder width.", "Sit down below parallel, chest up.", "Stand up through the heels."), listOf("Heels lifting.", "Knees caving.")),
            r("Lunge", 10..12, listOf("Step forward.", "Lower the back knee toward the floor.", "Push back to standing."), listOf("Front knee caving.", "Leaning forward.")),
            r("Bulgarian split squat", 8..12, listOf("Back foot on a bench.", "Lower straight down.", "Drive up through the front heel."), listOf("Front heel lifting.", "Bouncing.")),
            r("Nordic curl negative", 4..6, listOf("Kneel with the heels held.", "Lower the body forward as slowly as you can.", "Catch with the hands, push back up."), listOf("Bending at the hips.", "Dropping fast.")),
            r("Shrimp squat", 5..8, listOf("Hold one foot behind you.", "Lower the back knee to the floor.", "Stand up on one leg."), listOf("Losing balance forward.", "Bouncing off the knee.")),
            r("Pistol squat", 3..6, listOf("One leg straight out in front.", "Sit all the way down on the other.", "Stand up without the hands."), listOf("Heel lifting.", "Knee caving.")),
        ),
        CaliTrack.CORE to listOf(
            r("Dead bug", 8..12, listOf("Lie on your back, arms and knees up.", "Lower the opposite arm and leg, lower back flat.", "Return and switch."), listOf("Lower back lifting.", "Rushing.")),
            h("Plank", 30..60, listOf("Forearms down, body straight.", "Squeeze the glutes and abs.", "Breathe and hold."), listOf("Hips sagging.", "Hips too high.")),
            h("Hollow body hold", 20..40, listOf("Lie on your back, arms overhead.", "Lift shoulders and legs, lower back pressed down.", "Hold the banana shape."), listOf("Lower back lifting.", "Bending the knees.")),
            h("Arch hold", 20..40, listOf("Lie on your front.", "Lift arms, chest and legs.", "Hold, squeezing the glutes."), listOf("Cranking the neck.", "Bending the knees.")),
            r("Hollow rocks", 10..20, listOf("Get into the hollow hold.", "Rock back and forth as one piece.", "Keep the shape the whole time."), listOf("Breaking at the hips.", "Lower back lifting.")),
            h("Side plank", 30..45, listOf("On one forearm, feet stacked.", "Lift the hips into a straight line.", "Hold, then the other side."), listOf("Hips dropping.", "Rolling forward.")),
            r("V-ups", 8..12, listOf("Lie flat, arms overhead.", "Lift legs and chest to meet in the middle.", "Lower slowly."), listOf("Bending the knees.", "Using momentum.")),
            h("Tuck L-sit", 10..20, listOf("Hands on the floor or parallettes.", "Press up and tuck the knees to the chest.", "Hold with straight arms."), listOf("Shoulders shrugging.", "Bent arms.")),
            h("L-sit", 10..20, listOf("Press up on straight arms.", "Hold the legs straight out, level with the floor.", "Push the shoulders down."), listOf("Legs dropping.", "Bent knees.")),
            r("Toes to bar", 6..10, listOf("Hang from the bar.", "Lift straight legs to touch the bar.", "Lower under control."), listOf("Swinging.", "Bending the knees.")),
            r("Windshield wipers", 6..10, listOf("Hang with the legs up at the bar.", "Rotate the legs side to side.", "Keep the shoulders still."), listOf("Dropping the legs.", "Swinging the body.")),
            r("Dragon flag", 3..6, listOf("Lie on a bench, hold behind the head.", "Lift the body straight from the shoulders.", "Lower as one straight piece."), listOf("Bending at the hips.", "Dropping fast.")),
        ),
    )

    val skills: List<CaliSkill> = listOf(
        CaliSkill("handstand", "Handstand", "Plank 60 s, pike push-up 3×8", "8–12 weeks", listOf(
            h("Wall plank", 20..40, listOf("Feet on the wall, hands on the floor.", "Walk the feet up to a 45 degree line.", "Hold with straight arms."), listOf("Bent arms.", "Sagging hips.")),
            r("Wall walk", 3..5, listOf("Start in a push-up, feet at the wall.", "Walk the hands in and the feet up.", "Walk back down with control."), listOf("Rushing.", "Arching the back.")),
            h("Chest-to-wall handstand", 20..40, listOf("Walk up facing the wall.", "Stack wrists, shoulders, hips.", "Hold, pushing tall."), listOf("Banana back.", "Bent arms.")),
            h("Toe and heel pulls", 10..20, listOf("Back-to-wall handstand.", "Pull the toes off the wall.", "Find balance, then touch back."), listOf("Kicking off too hard.", "Looking at the feet.")),
            r("Kick-up to balance", 5..10, listOf("Kick up with control.", "Stop at the balance point.", "Step down and repeat."), listOf("Kicking too hard.", "Bent arms.")),
            h("Freestanding handstand", 10..30, listOf("Kick up.", "Balance with the fingers.", "Hold tall and straight."), listOf("Looking at the feet.", "Arched back.")),
        )),
        CaliSkill("planche", "Planche", "Pseudo-planche push-up 3×8", "6–12 months", listOf(
            h("Planche lean", 15..30, listOf("Push-up position, fingers turned out.", "Lean the shoulders past the hands.", "Hold with straight arms."), listOf("Bent elbows.", "Shoulders shrugging.")),
            h("Frog stand", 15..30, listOf("Squat, hands down.", "Knees on the elbows, tip forward.", "Lift the feet and hold."), listOf("Looking down.", "Falling forward.")),
            h("Tuck planche", 8..15, listOf("Hands down, knees tucked.", "Lean and lift the feet.", "Hold with straight arms."), listOf("Bent arms.", "Rounded too little.")),
            h("Advanced tuck planche", 8..15, listOf("From the tuck, flatten the back.", "Hips level with the shoulders.", "Hold."), listOf("Hips dropping.", "Bent arms.")),
            h("Straddle planche", 5..10, listOf("Legs wide and straight.", "Lean and lift.", "Hold level."), listOf("Hips sagging.", "Bent knees.")),
            h("Full planche", 3..8, listOf("Legs together.", "Body level, arms straight.", "Hold."), listOf("Piking.", "Bent arms.")),
        )),
        CaliSkill("front_lever", "Front lever", "Pull-up 3×8, hollow 45 s", "4–8 months", listOf(
            h("Active hang", 20..40, listOf("Hang from the bar.", "Pull the shoulders down.", "Hold."), listOf("Shrugging.", "Swinging.")),
            r("Scapula pulls", 8..12, listOf("Dead hang.", "Pull the shoulder blades down and back.", "Release slowly."), listOf("Bending the arms.", "Using the legs.")),
            h("Tuck front lever", 10..20, listOf("Hang, tuck the knees.", "Pull the body level.", "Hold with straight arms."), listOf("Bent arms.", "Hips low.")),
            h("Advanced tuck front lever", 8..15, listOf("From the tuck, flatten the back.", "Hips level.", "Hold."), listOf("Rounded back.", "Bent arms.")),
            h("One-leg front lever", 6..12, listOf("One leg straight, one tucked.", "Body level.", "Hold, then switch."), listOf("Hips dropping.", "Bent arms.")),
            h("Straddle front lever", 5..10, listOf("Legs wide and straight.", "Body level.", "Hold."), listOf("Hips dropping.", "Bent knees.")),
            h("Full front lever", 3..8, listOf("Legs together.", "Body level under the bar.", "Hold."), listOf("Piking.", "Bent arms.")),
        )),
        CaliSkill("muscle_up", "Muscle-up", "Pull-up 10, dips 10", "2–4 months", listOf(
            r("Pull-up", 8..10, listOf("Strict pull-ups.", "Chin over the bar.", "Full hang at the bottom."), listOf("Kipping.", "Half reps.")),
            r("Explosive chest-to-bar", 4..6, listOf("Pull as fast as you can.", "Touch the bar with the lower chest.", "Lower under control."), listOf("Swinging.", "Slow pull.")),
            r("Straight bar dip", 6..10, listOf("Support on top of the bar.", "Lower the chest to the bar.", "Press up."), listOf("Elbows flared.", "Shallow reps.")),
            r("Band-assisted muscle-up", 3..5, listOf("Band on the bar, knees in it.", "Pull and turn over the bar.", "Press out."), listOf("Chicken wing.", "Too much swing.")),
            r("Muscle-up negative", 3..5, listOf("Start on top of the bar.", "Lower slowly through the transition.", "Finish in a hang."), listOf("Dropping through.", "Loose shoulders.")),
            r("Strict muscle-up", 1..3, listOf("Pull explosively.", "Turn the wrists over the bar.", "Press out."), listOf("Kipping.", "One arm first.")),
        )),
        CaliSkill("back_lever", "Back lever", "Pull-up 3×6, shoulder mobility", "3–6 months", listOf(
            h("German hang", 10..20, listOf("From the rings or bar, rotate through.", "Hang with the arms behind.", "Breathe and hold."), listOf("Forcing the stretch.", "Bent arms.")),
            r("Skin the cat", 3..5, listOf("Hang, tuck the knees.", "Rotate back through the arms.", "Return slowly."), listOf("Rushing.", "Dropping into the hang.")),
            h("Tuck back lever", 10..20, listOf("From inverted, lower the body.", "Hold level, knees tucked.", "Arms straight."), listOf("Bent arms.", "Hips high.")),
            h("Advanced tuck back lever", 8..15, listOf("Flatten the back.", "Hips level.", "Hold."), listOf("Rounded back.", "Bent arms.")),
            h("Straddle back lever", 5..10, listOf("Legs wide.", "Body level.", "Hold."), listOf("Piking.", "Hips dropping.")),
            h("Full back lever", 3..8, listOf("Legs together.", "Body level.", "Hold."), listOf("Arching.", "Bent arms.")),
        )),
        CaliSkill("human_flag", "Human flag", "Side plank 60 s, pull-up 3×8", "6–10 months", listOf(
            h("Side plank", 45..60, listOf("Forearm down, feet stacked.", "Hips up.", "Hold."), listOf("Hips dropping.", "Rolling.")),
            h("Vertical flag", 10..20, listOf("Grip the pole, top hand pulling, bottom pushing.", "Lift the body vertical.", "Hold."), listOf("Bent bottom arm.", "Loose core.")),
            h("Tuck flag", 5..10, listOf("From vertical, tuck the knees.", "Lower toward level.", "Hold."), listOf("Bottom arm bending.", "Hips sagging.")),
            h("Straddle flag", 3..8, listOf("Legs wide.", "Body level.", "Hold."), listOf("Hips dropping.", "Bent arms.")),
            h("Full flag", 3..8, listOf("Legs together.", "Body level.", "Hold."), listOf("Sagging.", "Bent bottom arm.")),
        )),
        CaliSkill("l_sit", "L-sit to V-sit", "Hollow 30 s", "2–6 months", listOf(
            h("Foot-supported L-sit", 15..30, listOf("Hands down, heels on the floor.", "Press up through the arms.", "Hold."), listOf("Shrugging.", "Bent arms.")),
            h("Tuck L-sit", 10..20, listOf("Press up.", "Knees to the chest.", "Hold."), listOf("Shrugging.", "Bent arms.")),
            h("One-leg L-sit", 8..15, listOf("From the tuck, straighten one leg.", "Hold.", "Switch."), listOf("Leg dropping.", "Bent arms.")),
            h("L-sit", 15..20, listOf("Both legs straight.", "Level with the floor.", "Hold."), listOf("Legs dropping.", "Bent knees.")),
            h("V-sit", 3..8, listOf("From the L-sit, lift the legs higher.", "Lean the shoulders back.", "Hold."), listOf("Bent arms.", "Bent knees.")),
        )),
        CaliSkill("one_arm_pushup", "One-arm push-up", "Push-up 3×20", "3–6 months", listOf(
            r("Archer push-up", 6..8, listOf("Hands wide.", "Lower toward one hand.", "Press up."), listOf("Bent straight arm.", "Twisting.")),
            r("Uneven push-up", 6..8, listOf("One hand on a block.", "Lower and press.", "Switch sides."), listOf("Twisting.", "Hips sagging.")),
            r("One-arm push-up on a box", 4..6, listOf("One hand on a box, feet wide.", "Lower and press.", "Switch."), listOf("Twisting.", "Hips sagging.")),
            r("One-arm push-up negative", 3..5, listOf("Start at the top on one arm.", "Lower in 4 seconds.", "Reset."), listOf("Dropping.", "Twisting.")),
            r("One-arm push-up", 1..5, listOf("Feet wide, one hand under the chest.", "Lower and press.", "Switch."), listOf("Twisting the hips.", "Half reps.")),
        )),
    )

    /** The track that trains a muscle group, where there is one. */
    fun trackFor(group: MuscleGroup): CaliTrack? = when (group) {
        MuscleGroup.CHEST -> CaliTrack.PUSH
        MuscleGroup.BACK -> CaliTrack.PULL
        MuscleGroup.QUADS -> CaliTrack.LEGS
        MuscleGroup.ABS -> CaliTrack.CORE
        else -> null
    }

    /** Where a user starts on each track before their log says otherwise. */
    fun placement(track: CaliTrack, age: TrainingAge): Int = when (age) {
        TrainingAge.NOVICE -> when (track) { CaliTrack.LEGS -> 1; else -> 0 }
        TrainingAge.INTERMEDIATE -> when (track) { CaliTrack.PULL -> 2; CaliTrack.PUSH -> 3; CaliTrack.LEGS -> 3; CaliTrack.CORE -> 2 }
        TrainingAge.ADVANCED -> when (track) { CaliTrack.PULL -> 3; CaliTrack.PUSH -> 6; CaliTrack.LEGS -> 5; CaliTrack.CORE -> 5 }
    }

    /** Sessions in a row that must hit the top of the range before moving up. */
    const val SESSIONS_TO_CLIMB = 2

    /** Working sets a session needs to count. */
    const val SETS_TO_COUNT = 3

    /**
     * Whether a session's sets reached the top of [step]'s range: at least [SETS_TO_COUNT]
     * sets, every one at the top. For a hold the numbers are seconds.
     */
    fun topped(step: CaliStep, sets: List<Int>): Boolean =
        sets.size >= SETS_TO_COUNT && sets.all { it >= step.reps.last }

    /**
     * The step the user is on: start at [start], and climb while the last [SESSIONS_TO_CLIMB]
     * sessions of the current step topped its range. A step logged without being prescribed
     * counts too, so the level follows what the user can do.
     *
     * @param sessions exercise name to its sessions, oldest first, each a list of reps per set
     */
    fun level(steps: List<CaliStep>, start: Int, sessions: Map<String, List<List<Int>>>): Int {
        var at = start.coerceIn(0, steps.lastIndex)
        // Jump to the hardest step the user has already done a full session of.
        val done = steps.indices.filter { i -> sessions[steps[i].name].orEmpty().any { it.size >= SETS_TO_COUNT } }
        done.maxOrNull()?.let { at = maxOf(at, it) }
        while (at < steps.lastIndex) {
            val recent = sessions[steps[at].name].orEmpty().takeLast(SESSIONS_TO_CLIMB)
            if (recent.size == SESSIONS_TO_CLIMB && recent.all { topped(steps[at], it) }) at++ else break
        }
        return at
    }

    /** True when the step at [level] was reached by climbing in the most recent session. */
    fun justClimbed(steps: List<CaliStep>, level: Int, sessions: Map<String, List<List<Int>>>): Boolean {
        if (level == 0) return false
        val below = steps[level - 1]
        return sessions[steps[level].name].isNullOrEmpty() &&
            sessions[below.name].orEmpty().takeLast(SESSIONS_TO_CLIMB).let { it.size == SESSIONS_TO_CLIMB && it.all { s -> topped(below, s) } }
    }

    /** Any step by name, from the tracks or the skills, for the guide sheet. */
    fun find(name: String): CaliStep? =
        tracks.values.flatten().firstOrNull { it.name.equals(name, true) }
            ?: skills.flatMap { it.steps }.firstOrNull { it.name.equals(name, true) }

    /** The track a step belongs to, or null for a skill step. */
    fun trackOf(name: String): CaliTrack? = tracks.entries.firstOrNull { (_, s) -> s.any { it.name.equals(name, true) } }?.key
}
