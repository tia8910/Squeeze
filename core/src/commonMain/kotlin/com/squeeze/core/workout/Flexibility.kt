package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge

/** When a flexibility session is done, which decides what it is made of. */
enum class FlexKind(val label: String, val detail: String) {
    BEFORE("Before", "Moving, to get warm"),
    AFTER("After", "Short holds"),
    DEEP("Rest day", "Long holds"),
}

/** Where a stretch is felt, and where a person can say they are tight. */
enum class FlexArea(val label: String) {
    NECK("Neck"),
    SHOULDERS("Shoulders"),
    CHEST("Chest"),
    BACK("Back"),
    WRISTS("Wrists"),
    HIPS("Hips"),
    GLUTES("Glutes"),
    HAMSTRINGS("Hamstrings"),
    QUADS("Quads"),
    GROIN("Inner thighs"),
    CALVES("Calves and ankles"),
}

/**
 * One stretch or one warm-up move.
 *
 * @param cue what the coach says as it begins
 * @param sided done on one side, then the other
 * @param moving a warm-up move, not a held stretch
 */
class FlexMove(
    val id: String,
    val name: String,
    val area: FlexArea,
    val cue: String,
    val sided: Boolean = false,
    val moving: Boolean = false,
)

/** @param seconds on each side for a sided move, in all for the others */
data class FlexStep(val move: FlexMove, val seconds: Int)

/** One timed part of a session: getting into place, or the stretch itself. */
data class FlexPart(val step: Int, val seconds: Int, val ready: Boolean, val second: Boolean)

data class FlexSession(
    val discipline: Discipline,
    val kind: FlexKind,
    val title: String,
    val why: String,
    val steps: List<FlexStep>,
) {
    /** The whole session in order, with time to get into each position. */
    val parts: List<FlexPart> = steps.flatMapIndexed { i, s ->
        listOf(FlexPart(i, Flexibility.READY, ready = true, second = false), FlexPart(i, s.seconds, ready = false, second = false)) +
            if (s.move.sided) {
                listOf(FlexPart(i, Flexibility.SWITCH, ready = true, second = true), FlexPart(i, s.seconds, ready = false, second = true))
            } else {
                emptyList()
            }
    }
    val minutes: Int get() = ((parts.sumOf { it.seconds } + 30) / 60).coerceAtLeast(1)
}

/**
 * Flexibility for each sport.
 *
 * Three sessions a sport. **Before** is movement only: holding a stretch for a minute just before
 * lifting or sprinting takes a little strength away, so nothing is held. **After** is five short
 * holds for what the sport tightens. **Rest day** goes deeper, eight holds of up to a minute, and
 * its last moves change from one time to the next.
 *
 * What a person calls tight comes first. Beginners and people from 65 get the easier version of
 * the hard positions, and teens hold for less time.
 */
object Flexibility {

    /** Seconds to get into a position, and to change sides. */
    const val READY = 8
    const val SWITCH = 5

    /** Sessions a week worth aiming for: range answers to being asked often, not to being asked hard. */
    const val WEEKLY = 3

    const val SWITCH_CUE = "Switch sides."
    const val HALF_CUE = "Halfway. Keep breathing."
    const val DONE_CUE = "Done. Nice and loose."

    val moves: List<FlexMove> = listOf(
        FlexMove("hip_flexor", "Kneeling hip stretch", FlexArea.HIPS, "Kneel on one knee, the other foot in front. Squeeze your glutes and push your hips forward.", sided = true),
        FlexMove("ham_lying", "Lying hamstring stretch", FlexArea.HAMSTRINGS, "Lie on your back. Lift one leg and pull it gently toward you.", sided = true),
        FlexMove("figure_four", "Figure four", FlexArea.GLUTES, "On your back, cross one ankle over the other knee and pull that thigh toward you.", sided = true),
        FlexMove("pigeon", "Pigeon", FlexArea.GLUTES, "Bring one shin in front, the other leg long behind you. Lean forward slowly.", sided = true),
        FlexMove("calf_wall", "Wall calf stretch", FlexArea.CALVES, "Hands on the wall, one leg back and straight. Press that heel into the floor.", sided = true),
        FlexMove("calf_bent", "Bent knee calf stretch", FlexArea.CALVES, "Stay at the wall, bend both knees and keep the back heel down.", sided = true),
        FlexMove("quad_stand", "Standing quad stretch", FlexArea.QUADS, "Stand tall, pull one heel toward your glutes and keep your knees together.", sided = true),
        FlexMove("butterfly", "Butterfly", FlexArea.GROIN, "Sit tall, soles of your feet together. Let your knees drop toward the floor."),
        FlexMove("wide_fold", "Wide leg fold", FlexArea.GROIN, "Sit with your legs wide. Walk your hands forward with a long back."),
        FlexMove("childs", "Child's pose", FlexArea.BACK, "Sit back on your heels, reach your arms long and let your chest sink."),
        FlexMove("chest_door", "Doorway chest stretch", FlexArea.CHEST, "Put one forearm on a door frame and turn your chest away from it.", sided = true),
        FlexMove("cross_body", "Cross body shoulder stretch", FlexArea.SHOULDERS, "Bring one arm across your chest and hold it there with the other.", sided = true),
        FlexMove("triceps", "Overhead arm stretch", FlexArea.SHOULDERS, "Drop one hand behind your head and pull that elbow gently with the other hand.", sided = true),
        FlexMove("open_book", "Open book", FlexArea.BACK, "Lie on your side, knees bent. Open your top arm to the other side and follow it with your eyes.", sided = true),
        FlexMove("cobra", "Low cobra", FlexArea.BACK, "Lie on your front, press up a little and keep your hips on the floor."),
        FlexMove("wrist", "Wrist stretch", FlexArea.WRISTS, "On hands and knees, lean slowly forward over your flat hands."),
        FlexMove("squat_hold", "Deep squat hold", FlexArea.CALVES, "Sit down into a deep squat, heels on the floor and chest up."),
        FlexMove("side_bend", "Standing side bend", FlexArea.BACK, "Reach one arm up and over, and feel your whole side get long.", sided = true),
        FlexMove("twist", "Lying twist", FlexArea.BACK, "On your back, let both knees fall to one side and keep your shoulders down.", sided = true),
        FlexMove("fold", "Seated forward fold", FlexArea.HAMSTRINGS, "Sit with your legs long. Reach toward your feet and breathe out."),
        FlexMove("neck", "Neck stretch", FlexArea.NECK, "Let one ear drop toward your shoulder. Rest your hand there, do not pull.", sided = true),
        FlexMove("puppy", "Puppy pose", FlexArea.SHOULDERS, "From your knees, walk your hands forward and let your chest sink to the floor."),
        FlexMove("knee_wall", "Knee to wall", FlexArea.CALVES, "Put your front foot near a wall and push that knee toward it. Keep the heel down.", sided = true),
        FlexMove("leg_swing", "Leg swings", FlexArea.HIPS, "Hold a wall and swing one leg forward and back, loose and easy.", sided = true, moving = true),
        FlexMove("arm_circle", "Arm circles", FlexArea.SHOULDERS, "Big slow circles with both arms. Change direction halfway.", moving = true),
        FlexMove("lunge_twist", "Lunge and twist", FlexArea.HIPS, "Step into a long lunge, hands down. Reach one arm to the ceiling and back, again and again.", sided = true, moving = true),
        FlexMove("cat_cow", "Cat and cow", FlexArea.BACK, "On hands and knees. Round your back, then let it sink, with your breath.", moving = true),
        FlexMove("hip_circle", "Hip circles", FlexArea.HIPS, "Stand on one leg, lift the other knee and draw big circles with it.", sided = true, moving = true),
        FlexMove("ankle_bounce", "Ankle bounces", FlexArea.CALVES, "Small quick bounces on your toes, knees almost straight.", moving = true),
        FlexMove("walk_out", "Walk out", FlexArea.HAMSTRINGS, "Fold forward, walk your hands out to a plank and walk them back.", moving = true),
        FlexMove("trunk_turn", "Trunk turns", FlexArea.BACK, "Feet still, turn your chest side to side. Let your arms follow.", moving = true),
        FlexMove("squat_reach", "Squat and reach", FlexArea.HIPS, "Sit into a squat, stand up and reach for the ceiling.", moving = true),
        FlexMove("march", "High knee march", FlexArea.HIPS, "March on the spot and bring your knees up high.", moving = true),
    )

    private val byId = moves.associateBy { it.id }

    /**
     * @param noun what was done: "Before your run"
     * @param people who does it: "Deep stretch for runners"
     * @param after five holds, the most useful first
     * @param more what the rest day adds, three at a time
     */
    private class Need(val noun: String, val people: String, val why: String, val before: String, val after: String, val more: String)

    private val needs: Map<Discipline, Need> = mapOf(
        Discipline.GYM to Need(
            "lifting", "lifters", "Hips and shoulders that move let you squat deeper and press without your back helping.",
            "cat_cow squat_reach lunge_twist arm_circle", "hip_flexor chest_door ham_lying triceps childs", "squat_hold pigeon open_book calf_wall",
        ),
        Discipline.CALISTHENICS to Need(
            "calisthenics", "bodyweight athletes", "Open shoulders and wrists that bend are what handstands, dips and levers stand on.",
            "cat_cow arm_circle walk_out lunge_twist", "puppy wrist chest_door ham_lying hip_flexor", "fold cobra wide_fold triceps",
        ),
        Discipline.PILATES to Need(
            "Pilates", "Pilates", "Long backs of the legs and a spine that rolls make every mat move cleaner.",
            "cat_cow trunk_turn squat_reach walk_out", "fold hip_flexor open_book figure_four cobra", "wide_fold side_bend puppy ham_lying",
        ),
        Discipline.YOGA to Need(
            "yoga", "yogis", "The hips, shoulders and backs of the legs decide how far most poses go.",
            "cat_cow lunge_twist squat_reach arm_circle", "pigeon wide_fold puppy fold twist", "hip_flexor butterfly squat_hold cobra",
        ),
        Discipline.RUNNING to Need(
            "run", "runners", "Running shortens the calves and the front of the hips. Free them and your stride stays long.",
            "leg_swing march lunge_twist ankle_bounce", "calf_wall hip_flexor ham_lying figure_four quad_stand", "calf_bent knee_wall pigeon butterfly",
        ),
        Discipline.CYCLING to Need(
            "ride", "riders", "Hours bent over the bars close the hips and round the back. This opens both again.",
            "hip_circle cat_cow leg_swing squat_reach", "hip_flexor quad_stand cobra chest_door figure_four", "ham_lying neck open_book pigeon",
        ),
        Discipline.SWIMMING to Need(
            "swim", "swimmers", "A long reach needs free shoulders and upper back, and a good kick needs loose ankles.",
            "arm_circle trunk_turn cat_cow leg_swing", "triceps chest_door puppy cross_body quad_stand", "side_bend open_book hip_flexor knee_wall",
        ),
        Discipline.HIIT to Need(
            "HIIT", "HIIT", "Jumps and squats land better on ankles and hips that bend all the way.",
            "march squat_reach leg_swing ankle_bounce", "hip_flexor calf_wall quad_stand ham_lying childs", "squat_hold pigeon chest_door twist",
        ),
        Discipline.CROSSFIT to Need(
            "CrossFit", "CrossFit", "Overhead squats and cleans ask for ankles, hips, wrists and shoulders all at once.",
            "squat_reach lunge_twist arm_circle walk_out", "squat_hold puppy hip_flexor wrist ham_lying", "knee_wall triceps pigeon open_book",
        ),
        Discipline.HYBRID to Need(
            "session", "hybrid athletes", "Lifting and endurance both tighten the hips. Free them and your squat and your stride both gain.",
            "leg_swing squat_reach lunge_twist cat_cow", "hip_flexor ham_lying calf_wall chest_door figure_four", "squat_hold pigeon open_book quad_stand",
        ),
        Discipline.HYROX to Need(
            "HYROX session", "HYROX athletes", "Sleds, lunges and running all load the calves and hips. Loose ones keep you moving late in the race.",
            "march squat_reach lunge_twist ankle_bounce", "calf_wall hip_flexor quad_stand figure_four puppy", "squat_hold ham_lying calf_bent open_book",
        ),
        Discipline.MARTIAL_ARTS to Need(
            "boxing or martial arts", "fighters", "High kicks come from the hips and inner thighs, and loose shoulders keep your punches quick.",
            "leg_swing trunk_turn arm_circle hip_circle", "butterfly hip_flexor cross_body ham_lying figure_four", "wide_fold neck pigeon chest_door",
        ),
        Discipline.TEAM_SPORTS to Need(
            "game", "players", "Sprints and kicks pull hardest on the hamstrings and inner thighs, where most of these injuries happen.",
            "leg_swing lunge_twist march ankle_bounce", "ham_lying butterfly hip_flexor calf_wall quad_stand", "wide_fold figure_four calf_bent twist",
        ),
        Discipline.CLIMBING to Need(
            "climb", "climbers", "Open hips bring you close to the wall, and stretched forearms let go of the pump.",
            "arm_circle hip_circle cat_cow squat_reach", "wrist chest_door triceps butterfly pigeon", "wide_fold puppy hip_flexor open_book",
        ),
        Discipline.RACKET to Need(
            "match", "racket players", "Serves need a free shoulder and a back that turns. Low balls need the hips.",
            "trunk_turn arm_circle leg_swing lunge_twist", "cross_body chest_door hip_flexor calf_wall twist", "wrist open_book butterfly triceps",
        ),
    )

    /** The easier version of a hard position, for beginners and from 65. */
    private val easier = mapOf("pigeon" to "figure_four", "squat_hold" to "knee_wall", "puppy" to "childs", "wide_fold" to "butterfly")

    /** Warm-up moves without a jump, a long lunge or a plank. */
    private val gentler = mapOf("ankle_bounce" to "march", "lunge_twist" to "hip_circle", "walk_out" to "cat_cow")

    /** What suits the moment: move before today's session, hold after it, go deep on a rest day. */
    fun suggest(trainsToday: Boolean, trained: Boolean): FlexKind = when {
        trained -> FlexKind.AFTER
        trainsToday -> FlexKind.BEFORE
        else -> FlexKind.DEEP
    }

    /**
     * @param tight where the user says they are tight; those stretches come first
     * @param turn how many sessions they have done, which changes the last moves of a rest day session
     */
    fun session(
        discipline: Discipline,
        kind: FlexKind,
        trainingAge: TrainingAge = TrainingAge.NOVICE,
        teen: Boolean = false,
        ageYears: Int? = null,
        tight: Set<FlexArea> = emptySet(),
        turn: Int = 0,
    ): FlexSession {
        val need = needs.getValue(discipline)
        val older = !teen && (ageYears ?: 0) >= 65
        val soft = older || trainingAge == TrainingAge.NOVICE
        val moving = kind == FlexKind.BEFORE
        val more = need.more.split(' ')
        val usual = when (kind) {
            FlexKind.BEFORE -> need.before.split(' ')
            FlexKind.AFTER -> need.after.split(' ')
            FlexKind.DEEP -> need.after.split(' ') + List(3) { more[(turn + it).mod(more.size)] }
        }
        fun fit(id: String) = when {
            moving && older -> gentler[id] ?: id
            !moving && soft -> easier[id] ?: id
            else -> id
        }
        // What the user asked for comes first and takes the place of the least useful moves. Every
        // area gets one before any gets a second.
        val wanted = tight.sortedBy { it.ordinal }
            .mapNotNull { area -> (usual + moves.map { it.id }).map(::fit).firstOrNull { byId.getValue(it).let { m -> m.area == area && m.moving == moving } } }
            .take(if (kind == FlexKind.DEEP) 4 else 2)
        val filler = needs.getValue(discipline).let { it.after.split(' ') + more } + listOf("twist", "ham_lying", "side_bend", "cross_body")
        val ids = (wanted + usual.map(::fit) + if (moving) listOf("cat_cow", "arm_circle", "trunk_turn") else filler.map(::fit)).distinct().take(usual.size)
        val seconds = when (kind) {
            FlexKind.BEFORE -> 30
            FlexKind.AFTER -> 30
            FlexKind.DEEP -> if (teen) 30 else if (trainingAge == TrainingAge.NOVICE) 45 else 60
        }
        return FlexSession(
            discipline, kind,
            when (kind) {
                FlexKind.BEFORE -> "Before your ${need.noun}"
                FlexKind.AFTER -> "After your ${need.noun}"
                FlexKind.DEEP -> "Deep stretch for ${need.people}"
            },
            when (kind) {
                FlexKind.BEFORE -> "Movement only. Long holds right before training take a little strength away."
                else -> need.why
            },
            ids.map { id ->
                val m = byId.getValue(id)
                FlexStep(m, if (moving && m.sided) 20 else seconds)
            },
        )
    }
}
