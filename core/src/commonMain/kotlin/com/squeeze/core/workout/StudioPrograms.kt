package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.timer.IntervalPlan

/**
 * HIIT, CrossFit, Pilates and yoga, built for what the user wants from them and what they have.
 *
 * Workouts turn over from week to week so the body keeps answering, and one of them comes back
 * unchanged every block as a test, so progress is a number and not a feeling. Pilates and yoga
 * move up a level when the block does.
 */
internal object StudioPrograms {

    private fun level(age: TrainingAge) = when (age) {
        TrainingAge.NOVICE -> 0
        TrainingAge.INTERMEDIATE -> 1
        TrainingAge.ADVANCED -> 2
    }

    /** The first building week of each block carries the test. */
    fun testWeek(c: HybridPlanner.CaliInput) = !c.deload && c.weekInBlock != null && c.pos == 1

    private const val EASIER = "Lighter week: shorter and at an easier pace. Full effort returns next week."
    private const val TEST = "Your test workout. Write the score down: the same one comes back next block."

    // ── HIIT ─────────────────────────────────────────────────────────────────────────────

    private val BODY = listOf(
        listOf("Squat jumps", "Push-ups", "Reverse lunges", "Mountain climbers", "Plank shoulder taps", "Burpees"),
        listOf("Skater jumps", "Pike push-ups", "Single-leg glute bridge", "High knees", "Hollow body hold", "Plank to push-up"),
        listOf("Split squat jumps", "Close-grip push-ups", "Lateral lunges", "Bear crawl", "Side plank", "Fast feet"),
    )
    private val BODY_EASY = listOf(
        listOf("Bodyweight squats", "Incline push-ups", "Reverse lunges", "Fast marching", "Plank", "Glute bridge"),
        listOf("Step-ups", "Wall push-ups", "Lateral step-outs", "Punches on the spot", "Dead bug", "Sit to stand"),
    )
    private val WEIGHTS = listOf(
        listOf("Goblet squat", "Push press", "Kettlebell swings", "Bent-over row", "Dumbbell reverse lunge", "Dead bug"),
        listOf("Dumbbell thruster", "Renegade row", "Kettlebell swings", "Push-ups", "Suitcase carry", "Hollow body hold"),
        listOf("Dumbbell Romanian deadlift", "Floor press", "Lateral lunges", "Kettlebell high pull", "Farmer carry", "Side plank"),
    )
    private val WEIGHTS_EASY = listOf(
        listOf("Goblet squat to a chair", "Dumbbell shoulder press", "Dumbbell row", "Step-ups", "Suitcase carry", "Dead bug"),
        listOf("Dumbbell deadlift", "Incline push-ups", "Lateral step-outs", "Dumbbell curl to press", "Farmer carry", "Glute bridge"),
    )

    fun hiit(i: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput): PlannedSession {
        val d = Discipline.HIIT
        val step = c.sports.step(d, c.weekInBlock)
        val a = level(age)
        val g = minOf(step / 2, 3)
        val gentle = c.band > 0
        val kit = p["kit"] ?: "NONE"
        val goal = p["goal"] ?: "BURN"
        val intensity = if (c.deload) Intensity.MODERATE else Intensity.HARD
        val warm = PlannedItem("Warm-up", if (gentle) "8 min: march, squats to a chair, arm circles, each a little faster" else "6 min: easy movement, squats, arm circles, then 3 × 15 s building up")
        val cool = PlannedItem("Cool-down", "4 min slow walk, long breaths out")
        fun session(name: String, format: String, moves: List<PlannedItem>, plan: IntervalPlan, why: String) = PlannedSession(
            d, name, ((plan.totalMs!! / 60_000).toInt() + 14) / 5 * 5, intensity,
            listOf(warm, PlannedItem("Format", format)) + moves + cool, if (c.deload) EASIER else why, timer = plan,
        )
        val machine = when {
            kit == "MACHINE" -> "Bike or row"
            gentle -> "Step up or walk a hill"
            else -> "Run, step up or skip"
        }
        // The first session follows the goal; the second trains what the goal leaves out.
        val kind = if (i % 2 == 0) goal else if (goal == "ENGINE") "BURN" else "ENGINE"
        if (testWeek(c) && i == 0 && goal != "POWER") {
            return session(
                "HIIT test, 10 minutes", "10 min, as many rounds as you can at an even pace",
                listOf(PlannedItem("One round", if (gentle || a == 0) "10 step-ups · 8 incline push-ups · 10 bodyweight squats" else if (kit == "MACHINE") "10 calories on the machine · 10 push-ups · 10 squats" else "10 reverse lunges · 10 push-ups · 10 squats")),
                IntervalPlan(60, 0, 10), TEST,
            ).copy(plain = true)
        }
        return when (kind) {
            "ENGINE" -> {
                val long = step % 2 == 0
                val reps = (if (long) 3 + minOf(a, 1) else 5 + a) - (if (c.deload) 1 else 0) + if (g > 1) 1 else 0
                val work = if (long) 240 else 120
                val rest = if (long) 180 else 90
                session(
                    if (long) "HIIT, long intervals" else "HIIT, stamina", "$reps × ${work / 60} min, ${if (long) "3 min" else "90 s"} easy between",
                    listOf(
                        PlannedItem("How", "$machine at the hardest pace you could repeat every time"),
                        PlannedItem("Check", "The last one should match the first. If it cannot, start slower next week"),
                    ),
                    IntervalPlan(work, rest, reps), "Minutes near your top heart rate, which is what raises stamina fastest.",
                )
            }
            "POWER" -> {
                val reps = 6 + 2 * minOf(a, 1) + g - if (c.deload) 2 else 0
                val work = if (gentle) 20 else 15
                session(
                    "HIIT, sprints", "$reps × $work s all you have, 75 s easy between",
                    listOf(
                        PlannedItem("How", if (gentle) "$machine, fast but smooth. No jumping" else if (kit == "WEIGHTS") "Kettlebell swings or dumbbell push press, light enough to move fast" else "$machine, full speed from the first second"),
                        PlannedItem("Stop", "When you are clearly slower, you are done for today"),
                    ),
                    IntervalPlan(work, 75, reps), "Only real speed trains speed, and only real rest allows it.",
                )
            }
            else -> {
                val pool = when {
                    kit == "WEIGHTS" -> if (gentle || a == 0) WEIGHTS_EASY else WEIGHTS
                    else -> if (gentle || a == 0) BODY_EASY else BODY
                }
                val moves = pool[(step + i / 2).mod(pool.size)]
                val (work, rest) = if (c.band >= 2 || a == 0) 30 to 30 else if (a == 1) 40 to 20 else 45 to 15
                val rounds = (if (a == 0 || c.band >= 2) 2 else 3) + (if (c.late && a > 0) 1 else 0) - if (c.deload && a > 0) 1 else 0
                session(
                    "HIIT, whole body", "$rounds rounds of 6 moves · $work s work, $rest s rest",
                    moves.map { PlannedItem(it, "$work s") } + if (kit == "MACHINE") listOf(PlannedItem("Between rounds", "1 min easy on the machine")) else emptyList(),
                    IntervalPlan(work, rest, rounds * moves.size), "Legs, push, pull and trunk take turns, so your heart works while each muscle rests.",
                )
            }
        }
    }

    // ── CrossFit ─────────────────────────────────────────────────────────────────────────

    private class Wod(val name: String, val rx: String, val scaled: String, val home: String, val minutes: Int, val how: String)

    /** Short, middle and long, so no two weeks ask for the same engine. */
    private val WODS = listOf(
        Wod("21, 15, 9 for time", "thrusters, a weight you can do 15 times · pull-ups", "thrusters, light bar · ring rows", "dumbbell thrusters · dumbbell rows", 8, "Break the sets early, rest short. Aim for under 8 min"),
        Wod("As many rounds as you can, 12 min", "9 deadlifts at about your bodyweight · 12 push-ups · 15 box jumps", "9 deadlifts, light · 9 incline push-ups · 12 box step-ups", "9 dumbbell deadlifts · 12 push-ups · 15 squats", 12, "Find a pace in round 2 and hold it"),
        Wod("5 rounds for time", "400 m run · 15 wall balls · 10 toes to bar", "200 m run · 12 light wall balls · 10 knee raises", "2 min step-ups · 15 dumbbell thrusters · 10 sit-ups", 24, "Easy first round. The work starts in round 4"),
        Wod("Every minute, 10 min", "odd: 3 power cleans, heavy but clean · even: 12 burpees", "odd: 5 light power cleans · even: 6 step-back burpees", "odd: 8 dumbbell cleans · even: 8 burpees", 10, "Finish each minute with 20 s to spare"),
        Wod("3 rounds for time", "500 m row · 21 kettlebell swings · 12 pull-ups", "350 m row · 15 light swings · 10 ring rows", "1 min fast squats · 21 dumbbell swings · 12 dumbbell rows", 13, "Row hard enough to work, easy enough to swing straight away"),
        Wod("As many rounds as you can, 20 min", "5 pull-ups · 10 push-ups · 15 air squats", "5 ring rows · 8 incline push-ups · 12 squats to a box", "8 dumbbell rows · 10 push-ups · 15 air squats", 20, "Round one should feel too slow"),
    )

    private val LIFTS = listOf("back squat", "deadlift", "strict press", "power clean")
    private val HOME_LIFTS = listOf("goblet squat, slow down", "dumbbell Romanian deadlift", "dumbbell shoulder press", "dumbbell split squat")

    private fun skillWork(step: Int, a: Int, gentle: Boolean, home: Boolean): PlannedItem = when (step % 3) {
        0 -> PlannedItem("Skill: pulling", if (a == 0 || gentle) "10 min: 4 × 5 ring rows, then 3 × 15 s hang" else if (a == 1) "10 min: 5 × 3 strict pull-ups, then 5 × 5 hollow and arch swings" else "10 min: 5 × 5 strict pull-ups, then 5 × 3 chest to bar")
        1 -> PlannedItem("Skill: overhead balance", if (a == 0 || gentle) "10 min: 4 × 20 s pike hold, then 3 × 6 pike push-ups" else if (a == 1) "10 min: 5 × 30 s wall handstand, chest to wall" else "10 min: 5 × 3 to 5 handstand push-ups, then 5 m handstand walk practice")
        else -> PlannedItem("Skill: rope", if (gentle || home && a == 0) "10 min: easy skipping steps, 30 s on, 30 s off" else if (a == 0) "10 min: single skips, 30 s on, 30 s off" else "10 min: double-unders, small sets with a rest before you miss")
    }

    fun crossfit(i: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput, hard: Boolean): PlannedSession {
        val d = Discipline.CROSSFIT
        val step = c.sports.step(d, c.weekInBlock)
        val a = level(age)
        val gentle = c.band > 0
        val home = p["kit"] == "HOME"
        val goal = p["goal"] ?: "ENGINE"
        val warm = PlannedItem("Warm-up", "10 min: ${if (home) "marching, air squats, arm circles" else "row or bike, air squats, band pull-aparts"}, then the workout's moves with no weight")
        val skill = skillWork(step + i, a, gentle, home)
        if (!hard && !c.deload) {
            return PlannedSession(
                d, "CrossFit, skill and engine", 45, Intensity.MODERATE,
                listOf(warm, skill, PlannedItem("Engine", "20 min ${if (home) "of step-ups, skipping and easy carries" else "row, bike or run"} at a pace you can talk at")),
                "A steadier session: your week already has enough hard days.",
            )
        }
        if (testWeek(c) && i == 0) {
            val w = WODS.last()
            return PlannedSession(
                d, "CrossFit test, 20 minutes", 40, Intensity.HARD,
                listOf(warm, PlannedItem(w.name, if (home) w.home else if (gentle || a == 0) w.scaled else w.rx), PlannedItem("Pace", w.how), PlannedItem("Cool-down", "5 min easy, then hips and shoulders")),
                TEST, timer = IntervalPlan(60, 0, 20), plain = true,
            )
        }
        val reps = if (gentle || a == 0 || c.deload || c.teen) 5 else (6 - c.pos).coerceIn(3, 5)
        val sets = (if (c.deload) 3 else 5) - if (goal == "STRENGTH") 0 else 1
        // The same lifts for a whole block, so "heavier than last week" means the same lift.
        val block = ((c.weekInBlock ?: 1) - c.pos) / 3
        val lift = (if (home) HOME_LIFTS else LIFTS)[(block + i).mod(4)]
        val strength = PlannedItem(
            "Strength",
            if (home) "${sets.coerceAtMost(4)} × 10 $lift, 2 min rest" else "$sets × $reps $lift, ${if (reps < 5) "a little heavier than last week" else "2 to 3 reps left in the tank"}",
        )
        // Strength days keep the workout short; engine days go long.
        val pool = when (goal) {
            "STRENGTH" -> WODS.filter { it.minutes <= 13 }
            "ENGINE" -> WODS.filter { it.minutes >= 12 }
            else -> WODS
        }
        val wod = pool[(step + 2 * i).mod(pool.size)]
        val text = if (home) wod.home else if (gentle || a == 0) wod.scaled else wod.rx
        val first = when (goal) { "STRENGTH" -> strength; "SKILL" -> skill; else -> if (i % 2 == 0) skill else strength }
        val focus = when (goal) { "STRENGTH" -> "strength"; "SKILL" -> "skills"; else -> "engine" }
        return PlannedSession(
            d, "CrossFit, $focus", if (c.deload) 40 else 30 + wod.minutes + 5, if (c.deload) Intensity.MODERATE else Intensity.HARD,
            listOf(
                warm, first,
                PlannedItem(wod.name, text + if (c.deload) ". Two thirds of the reps, no clock" else ""),
                PlannedItem("Pace", if (gentle) "Smooth and steady. Rest before your form goes" else wod.how),
                PlannedItem("Cool-down", "5 min easy, then hips and shoulders"),
            ),
            if (c.deload) EASIER else when (goal) {
                "STRENGTH" -> "Heavy first, while you are fresh, then a short workout that does not steal from it."
                "SKILL" -> "Skills come first because a tired body learns the wrong movement."
                else -> "Longer workouts at a pace you can hold. The engine is what makes every other workout easier."
            },
        )
    }

    // ── Pilates ──────────────────────────────────────────────────────────────────────────

    /** Name, then the easier and harder way of doing it. */
    private class Mat(val name: String, val easy: String, val full: String)

    private val MATS: Map<String, List<Mat>> = mapOf(
        "CORE" to listOf(
            Mat("Single-leg stretch", "8 each side, head down", "12 each side"), Mat("Double-leg stretch", "6 reps, legs high", "10 reps, legs lower"),
            Mat("Criss-cross", "8 each side, slow", "12 each side"), Mat("Roll-up", "6 reps with bent knees", "10 slow reps"),
            Mat("Leg pull front", "Plank hold, 3 × 15 s", "8 each leg"), Mat("Teaser", "5 each leg, one foot down", "6 to 8 reps"),
        ),
        "BACK" to listOf(
            Mat("Cat and cow", "10 slow breaths", "10 slow breaths"), Mat("Pelvic curl", "10 reps, one bone at a time", "8 reps, then 4 each leg"),
            Mat("Bird dog", "8 each side, hold 3 s", "10 each side, elbow to knee"), Mat("Swan", "6 low lifts, ribs stay down", "8 reps, longer hold"),
            Mat("Swimming", "Opposite arm and leg, 8 each side", "3 × 40 s"), Mat("Side plank", "2 × 20 s on the knees", "3 × 30 s each side"),
        ),
        "HIPS" to listOf(
            Mat("Pelvic curl", "12 reps, squeeze at the top", "8 each leg"), Mat("Clam", "15 each side", "15 each side, feet lifted"),
            Mat("Side-kick series", "8 each leg", "12 each leg, three directions"), Mat("Single-leg circles", "5 each direction, small", "8 each direction"),
            Mat("Donkey kicks", "12 each side", "15 each side, slow down"), Mat("Side-lying leg lift", "12 each side", "15 each side, 5 pulses at the top"),
        ),
        "POSTURE" to listOf(
            Mat("Arm arcs", "8 slow reps, ribs heavy", "10 reps with light weights"), Mat("Spine stretch forward", "6 reps, sit on a cushion", "8 reps"),
            Mat("Saw", "5 each side", "8 each side"), Mat("Dart", "8 reps, slide the shoulders down", "10 reps, hold 5 s"),
            Mat("Spine twist", "5 each side, tall", "8 each side"), Mat("Wall roll down", "5 slow reps", "6 slow reps, then arms overhead"),
        ),
    )
    private val CONTROL = listOf(
        Mat("Single-leg circles", "5 each direction", "8 each direction"), Mat("Rolling like a ball", "6 reps", "8 reps"),
        Mat("Shoulder bridge", "8 reps", "6 each leg"), Mat("Side-kick series", "8 each leg", "12 each leg"),
    )

    fun pilates(i: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput): PlannedSession {
        val goal = p["goal"] ?: "CORE"
        val step = c.sports.step(Discipline.PILATES, c.weekInBlock)
        // A newcomer reaches the full versions after about two blocks.
        val full = !c.deload && c.band < 2 && (age == TrainingAge.ADVANCED || (level(age) * 3 + step >= 6))
        val list = MATS.getValue(goal)
        val turn = (step + i).mod(list.size)
        val main = (list.drop(turn) + list.take(turn)).take(5).sortedBy { list.indexOf(it) }
        val extra = CONTROL.filter { e -> main.none { it.name == e.name } }.let { it[(step + i).mod(it.size)] }
        val sets = if (c.late) "2 rounds of the next five" else if (c.deload) "One slow round" else "One round, then repeat your two weakest"
        return PlannedSession(
            Discipline.PILATES, "Pilates, ${SportSetup.label(Discipline.PILATES, p, "goal")!!.lowercase()}", if (c.late) 45 else if (c.deload) 30 else 40, Intensity.EASY,
            listOf(PlannedItem("Breath and center", "2 min: breathe into your ribs, find a neutral spine"), PlannedItem("The Hundred", if (full) "100 arm pumps, legs long" else "60 to 100 arm pumps, knees bent"), PlannedItem("How", sets)) +
                (main + extra).map { PlannedItem(it.name, if (full) it.full else it.easy) } +
                PlannedItem("Rest position", "1 min, long breaths"),
            when (goal) {
                "BACK" -> "Gentle movement of the spine, then the muscles that hold it. Stop anything that sends pain down a leg."
                "HIPS" -> "Side and back of the hips, the part sitting switches off and running needs most."
                "POSTURE" -> "Opens the front, wakes up the upper back. Small and precise beats big here."
                else -> if (full) "The full versions: slower is harder." else "Easier versions first. When they feel light, the full ones take their place."
            },
            plain = goal == "BACK",
        )
    }

    // ── Yoga ─────────────────────────────────────────────────────────────────────────────

    private class Pose(val name: String, val how: String)

    /** Poses done once on each side. */
    private val SIDED = setOf(
        "Low lunge", "Half split", "Pigeon", "Reclined twist", "Lizard", "Warrior II", "Warrior III", "Side plank", "Half moon",
        "Thread the needle", "Reclined figure four", "Reclined hamstring stretch",
    )

    private val FLOWS: Map<String, List<List<Pose>>> = mapOf(
        "FLEX" to listOf(
            listOf(Pose("Low lunge", "hip flexors"), Pose("Half split", "hamstrings"), Pose("Pigeon", "outer hips"), Pose("Seated forward fold", "back of the legs"), Pose("Reclined twist", "back")),
            listOf(Pose("Puppy pose", "shoulders and upper back"), Pose("Lizard", "deep hips"), Pose("Frog", "inner thighs"), Pose("Seated wide-leg fold", "inner thighs and hamstrings"), Pose("Sphinx", "front of the body")),
        ),
        "CALM" to listOf(
            listOf(Pose("Child's pose", "back"), Pose("Reclined butterfly", "hips, on a cushion"), Pose("Supported bridge", "a cushion under the hips"), Pose("Reclined twist", "back"), Pose("Legs up the wall", "tired legs")),
            listOf(Pose("Puppy pose", "shoulders and upper back"), Pose("Sphinx", "lower back"), Pose("Happy baby", "hips"), Pose("Seated forward fold", "head on a cushion"), Pose("Legs up the wall", "tired legs")),
        ),
        "STRONG" to listOf(
            listOf(Pose("Chair pose", "thighs"), Pose("Warrior III", "balance and glutes"), Pose("Plank to low push-up", "arms and trunk"), Pose("Side plank", "waist"), Pose("Boat", "trunk")),
            listOf(Pose("Warrior II", "thighs and shoulders"), Pose("Half moon", "balance"), Pose("Crow, or feet down squat hold", "arms"), Pose("Locust", "back of the body"), Pose("Dolphin", "shoulders")),
        ),
        "BACK" to listOf(
            listOf(Pose("Cat and cow", "slow, with the breath"), Pose("Sphinx", "lower back"), Pose("Thread the needle", "upper back"), Pose("Low lunge", "hip flexors that pull on the back"), Pose("Reclined figure four", "outer hips")),
            listOf(Pose("Child's pose", "back"), Pose("Bridge", "glutes"), Pose("Locust, low", "the muscles along the spine"), Pose("Reclined hamstring stretch", "with a strap or towel"), Pose("Reclined twist", "back")),
        ),
    )

    /** @param load the pose that serves the rest of the week, see [SportSessions.focus] */
    fun yoga(i: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput, load: PlannedItem?): PlannedSession {
        val goal = p["goal"] ?: "FLEX"
        val step = c.sports.step(Discipline.YOGA, c.weekInBlock)
        val a = level(age)
        val flow = FLOWS.getValue(goal).let { it[(step + i).mod(it.size)] }
        // Holds grow with the weeks: about 60 seconds a side is where flexibility answers.
        val hold = when (goal) {
            "STRONG" -> "${2 + minOf(a, 1)} × ${(20 + 5 * minOf(step, 4) + 5 * a).coerceAtMost(45)} s"
            "CALM" -> "${2 + minOf(step / 3, 1)} to 4 min, completely still"
            else -> "2 × ${(30 + 10 * minOf(step, 3) + 10 * minOf(a, 1)).coerceAtMost(60)} s"
        }
        val open = when (goal) {
            "STRONG" -> PlannedItem("Sun salutation B", "${3 + a} rounds, one breath a move")
            "CALM" -> PlannedItem("Slow breathing", "3 min: in for 4, out for 6")
            "BACK" -> PlannedItem("Pelvic tilts", "10 slow, lying down")
            else -> PlannedItem("Sun salutation A", "${3 + a} rounds, to get warm")
        }
        val poses = flow.map { PlannedItem(it.name, "$hold${if (goal != "CALM" && it.name in SIDED) " each side" else ""} · ${it.how}") }
        val extra = load?.takeIf { f -> poses.none { it.name == f.name } }
        return PlannedSession(
            Discipline.YOGA, "Yoga, ${SportSetup.label(Discipline.YOGA, p, "goal")!!.lowercase()}", if (goal == "CALM") 30 else if (c.deload) 30 else 40, Intensity.EASY,
            listOf(open) + poses + listOfNotNull(extra, PlannedItem("Savasana", if (goal == "CALM") "5 min" else "3 min")),
            when (goal) {
                "FLEX" -> "Warm first, then long holds at a stretch you can breathe through. Pain is a stop sign, not a target."
                "CALM" -> "Nothing to achieve here. Long breaths out slow the heart down, which makes this a good one before bed."
                "BACK" -> "Easy movement, then the hips that pull on your back. Stop anything that sends pain down a leg."
                else -> "Holds that shake a little. That is the strength part."
            },
            plain = goal == "CALM" || goal == "BACK",
        )
    }
}
