package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.SplitDay
import kotlin.math.roundToInt

/**
 * Two sports that are a whole week by themselves: hybrid training (lifting and endurance
 * together) and HYROX (eight runs of 1 km with a station after each).
 *
 * **Sharing the days.** A week holds lifting days, endurance sessions and mixed sessions that put
 * strength on tired legs. The user's goal sets the order they come in as days are added, and what
 * holds them back moves up. When the user also trains the gym or the same endurance sport on its
 * own, those sessions are already in the week and this one brings what is missing.
 *
 * **Nothing new where the app already knows how.** Lifting days come from [GymSessions], so the
 * equipment, the age rules, the scan's weak points and the log all work as on any gym day.
 * Endurance sessions come from [SportSessions] and [EndurancePrograms], with the user's own paces,
 * the 10% build and the taper. Each session says what it really is in [PlannedSession.role], so
 * [WeekScheduler] keeps hard runs off the day after leg day.
 *
 * **Phases.** Lifting starts with more reps and moves to heavier sets, while mixed sessions grow
 * from station practice to long rounds to half a race. With a race date the phases count back from
 * it; without one they repeat.
 */
internal object HybridAthlete {

    private class Shape(val strength: Int, val engine: Int, val mixed: Int)

    private fun level(age: TrainingAge) = age.ordinal

    private fun engineOf(d: Discipline, p: SportProfile?): Discipline = SportSetup.engine(d, p?.answers.orEmpty()) ?: Discipline.RUNNING

    // ── The week's shape ─────────────────────────────────────────────────────────────────

    /** S lifting, E endurance, X both together: the order sessions join the week in. */
    private fun order(d: Discipline, p: SportProfile?): String {
        if (d == Discipline.HYROX) return when (p?.get("need")) {
            "RUN" -> "SXEEES"
            "STATIONS", "LEGS" -> "SXEXES"
            else -> "SXEESE"
        }
        val base = when (p?.get("goal")) {
            "STRONG" -> "SESSEX"
            "FAST" -> "SEEESX"
            else -> "SEESXE"
        }
        val first = when (p?.get("need")) { "STRENGTH" -> 'S'; "ENGINE" -> 'E'; "LEGS" -> 'X'; else -> return base }
        val at = base.lastIndexOf(first)
        return base.removeRange(at, at + 1).let { it.take(2) + first + it.drop(2) }
    }

    private fun shape(d: Discipline, n: Int, p: SportProfile?, chosen: Collection<Discipline>): Shape {
        val lifts = Discipline.GYM in chosen || Discipline.CALISTHENICS in chosen
        val runs = engineOf(d, p) in chosen
        val order = when (n) { 1 -> "X"; 2 -> "SX"; else -> order(d, p) }
        var seq = order.filterNot { it == 'S' && lifts || it == 'E' && runs }
        while (seq.length < n) seq += if (runs || 'X' !in seq) 'X' else 'E'
        val week = seq.take(n)
        return Shape(week.count { it == 'S' }, week.count { it == 'E' }, week.count { it == 'X' })
    }

    /** Hard sessions the week asks for, before the budget has its say. */
    fun hardWanted(d: Discipline, n: Int, p: SportProfile?, age: TrainingAge, chosen: Collection<Discipline>): Int =
        shape(d, n, p, chosen).let { it.mixed + SportSessions.qualityWanted(it.engine, age) }

    /** How the week is shared, in a line. */
    fun note(d: Discipline, sessions: List<PlannedSession>): String {
        val lifting = sessions.count { it.role == Discipline.GYM }
        val both = sessions.count { it.role == d }
        return "${d.label} this week: lifting ×$lifting, endurance ×${sessions.size - lifting - both}, both together ×$both."
    }

    fun week(
        d: Discipline, n: Int, goal: Goal, age: TrainingAge, weak: List<MuscleGroup>, equipment: Set<Equipment>,
        c: HybridPlanner.CaliInput, chosen: Collection<Discipline>, hardAllowed: Int,
    ): List<PlannedSession> {
        val p = c.sports.of(d)
        val shape = shape(d, n, p, chosen)
        val phase = if (c.sports.weeksLeft(d) == null) ProgramPhase.entries[c.sports.step(d, c.weekInBlock) / 3 % 3] else c.sports.phase(d, c.weekInBlock)
        val hardMixed = minOf(shape.mixed, hardAllowed)
        // The week of the race keeps one short lifting day; easy runs take the place of the rest.
        val racing = c.sports.eventDay(d) != null
        val lifts = if (racing) minOf(shape.strength, 1) else shape.strength
        val lifting = strength(d, lifts, goal, age, weak, equipment, c, p, phase)
        val endurance = endurance(d, shape.engine + shape.strength - lifts, age, c, p, phase, hardAllowed - hardMixed)
        val mixed = (0 until shape.mixed).map { i ->
            if (d == Discipline.HYROX) stations(i, p, age, c, phase, i < hardMixed) else together(i, p, age, c, phase, i < hardMixed)
        }
        val all = lifting + endurance + mixed
        val day = c.sports.eventDay(d)
        if (day != null) return all.dropLast(1) + race(p, age, c, day)
        // The test needs a hard slot. Without a mixed session it takes the hard endurance one.
        if (d == Discipline.HYBRID && p != null && shape.mixed == 0 && StudioPrograms.testWeek(c)) {
            val at = all.indexOfFirst { it.intensity == Intensity.HARD }
            if (at >= 0) return all.toMutableList().also { it[at] = test(p, age, c) }
        }
        return all
    }

    // ── Lifting ──────────────────────────────────────────────────────────────────────────

    private val FULL = SplitDay("whole body", listOf(MuscleGroup.QUADS, MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS, MuscleGroup.ABS))
    private val LOWER = SplitDay("legs and core", listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ABS))
    private val UPPER = SplitDay("upper body", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.BICEPS))

    private fun strength(
        d: Discipline, n: Int, goal: Goal, age: TrainingAge, weak: List<MuscleGroup>, equipment: Set<Equipment>,
        c: HybridPlanner.CaliInput, p: SportProfile?, phase: ProgramPhase,
    ): List<PlannedSession> {
        if (n == 0) return emptyList()
        val split = when (n) { 1 -> listOf(FULL); 2 -> listOf(LOWER, UPPER); else -> listOf(LOWER, UPPER, FULL) }
        val leads = d == Discipline.HYBRID && p?.get("goal") == "STRONG"
        // More reps first, then heavier: strong legs cost less at every pace, and few heavy sets
        // leave the least tiredness for the endurance work.
        val aim = when {
            goal == Goal.CUT || goal == Goal.MAKE_WEIGHT -> goal
            leads -> Goal.STRENGTH
            phase == ProgramPhase.BASE || age == TrainingAge.NOVICE -> goal
            else -> Goal.STRENGTH
        }
        val fresh = phase >= ProgramPhase.TAPER
        val growth = if (leads) HybridPlanner.volumeGrowth(goal, c) else 1.0
        val weekly = GymSessions.weeklyTargets(aim, age, weak, days = n, teen = c.teen, ageYears = c.ageYears, growth = growth, answers = c.answers)
        return split.mapIndexed { i, day ->
            val lifts = trim(GymSessions.session(split, i, weekly, aim, age, weak, equipment, c.teen, c.ageYears), if (leads) 7 else 6, if (leads) 20 else 15)
                .map { if (c.deload || fresh) Deload.item(it) else HybridPlanner.ramped(it, c, age) }
            val carry = PlannedItem("Farmer carry", "4 × 40 m, tall and fast, 90 s rest").takeIf { d == Discipline.HYROX && !c.deload && !fresh }
            PlannedSession(
                d, "Strength, ${day.name}", GymSessions.minutes(lifts) + if (carry != null) 5 else 0,
                if (c.deload || fresh) Intensity.EASY else Intensity.MODERATE, lifts + listOfNotNull(carry),
                when {
                    c.deload -> HybridPlanner.DELOAD_NOTE
                    fresh -> "Half the sets, the same weights. You keep your strength and lose the tiredness."
                    leads -> "Lifting leads your week. Do it fresh, before any endurance on the same day."
                    d == Discipline.HYROX -> "Sleds, lunges and wall balls all get easier when your legs are simply stronger."
                    else -> "Few sets, done well. Enough to get stronger and still have legs for your endurance."
                },
                plain = phase == ProgramPhase.EVENT, role = Discipline.GYM,
            )
        }
    }

    /**
     * A gym day fills its hour and a half with one muscle after another. Here the legs have running
     * to do as well: every muscle keeps its first lift, second lifts join while there is room, and
     * the sets come down to [sets].
     */
    private fun trim(items: List<PlannedItem>, moves: Int, sets: Int): List<PlannedItem> {
        val order = items.sortedBy { x -> items.filter { it.group == x.group }.indexOf(x) }
        val kept = items.filter { it in order.take(moves) }.toMutableList()
        while (kept.sumOf { it.prescription?.sets ?: 0 } > sets) {
            // Off the biggest dose, and the last of those in the session.
            val most = kept.maxOf { it.prescription?.sets ?: 0 }
            if (most <= 2) break
            val at = kept.indexOfLast { it.prescription?.sets == most }
            kept[at] = HybridPlanner.withPrescription(kept[at], kept[at].prescription!!.copy(sets = most - 1))
        }
        return kept
    }

    // ── Endurance ────────────────────────────────────────────────────────────────────────

    private fun endurance(d: Discipline, n: Int, age: TrainingAge, c: HybridPlanner.CaliInput, p: SportProfile?, phase: ProgramPhase, hard: Int): List<PlannedSession> {
        if (n == 0) return emptyList()
        val e = engineOf(d, p)
        if (phase == ProgramPhase.EVENT) {
            return List(n) {
                PlannedSession(
                    d, "Easy run, race week", 25, Intensity.EASY,
                    listOf(PlannedItem("Easy run", "20 min at a pace you can talk in full sentences"), PlannedItem("Wake up the legs", "Before the race only: 3 × 1 min at race effort, 1 min easy between")),
                    "Before the race it keeps you sharp. After it, it shakes the legs out.", plain = true, role = e,
                )
            }
        }
        val fast = d == Discipline.HYBRID && p?.get("goal") == "FAST"
        val goal = when (e) {
            Discipline.RUNNING -> if (fast) "K5" else "HEALTH"
            Discipline.CYCLING -> if (fast) "FAST" else "HEALTH"
            else -> "FAST"
        }
        // The endurance programs plan these sessions as the sport they are.
        val own = p?.let { SportProfile(mapOf("goal" to goal), targetDay = it.targetDay.takeIf { c.sports.weeksLeft(d) != null }, since = it.since) }
        val ctx = SportContext(own?.let { mapOf(e to it) }.orEmpty(), c.sports.fitness[d]?.let { mapOf(e to it) }.orEmpty(), c.sports.monday)
        return HybridPlanner.endurance(e, n, age, c.copy(sports = ctx), hard).map { it.copy(discipline = d, role = e) }
    }

    // ── Hybrid: strength on tired legs ───────────────────────────────────────────────────

    private class Circuit(val moves: List<Pair<String, String>>)

    private val CIRCUITS = listOf(
        Circuit(listOf("Goblet squat" to "12 reps", "Push-ups" to "10 reps", "Bent-over row" to "12 reps")),
        Circuit(listOf("Dumbbell reverse lunge" to "8 each side", "Dumbbell shoulder press" to "10 reps", "Kettlebell swings" to "15 reps")),
        Circuit(listOf("Step-ups" to "10 each side", "Floor press" to "12 reps", "Farmer carry" to "40 m")),
    )

    private fun engineBout(e: Discipline, metres: Int): Pair<String, Int> = when (e) {
        Discipline.CYCLING -> (metres / 200).let { "$it min on the bike" to it }
        Discipline.SWIMMING -> (metres / 200).let { "$it min on a rower, or a brisk run" to it }
        else -> "$metres m run" to (metres / 160.0).roundToInt()
    }

    private fun together(i: Int, p: SportProfile?, age: TrainingAge, c: HybridPlanner.CaliInput, phase: ProgramPhase, hard: Boolean): PlannedSession {
        if (hard && i == 0 && p != null && StudioPrograms.testWeek(c)) return test(p, age, c)
        val step = c.sports.step(Discipline.HYBRID, c.weekInBlock)
        val metres = when (phase) { ProgramPhase.BASE -> 400; ProgramPhase.BUILD -> 600; else -> 800 }
        val (bout, minutes) = engineBout(engineOf(Discipline.HYBRID, p), metres)
        val steady = !hard || c.deload
        val rounds = if (c.deload) 2 else (3 + minOf(level(age), 1) + (if (c.late) 1 else 0) - (if (c.band > 0) 1 else 0) - (if (steady) 1 else 0)).coerceIn(2, 3 + level(age))
        val moves = CIRCUITS[(step + i).mod(CIRCUITS.size)].moves
        return PlannedSession(
            Discipline.HYBRID, if (steady) "Strength and engine, steady" else "Strength on tired legs", ((15 + rounds * (minutes + 6)) / 5.0).roundToInt() * 5,
            if (steady) Intensity.MODERATE else Intensity.HARD,
            listOf(
                PlannedItem("Warm-up", "8 min easy, then one round of the moves with no weight"),
                PlannedItem("Rounds", "$rounds rounds, 90 s rest after each"),
                PlannedItem("Start each round", if (steady) "$bout at a pace you can talk at" else "$bout at a strong pace you can repeat"),
            ) + moves.map { PlannedItem(it.first, it.second) } + listOf(
                PlannedItem("The rule", if (steady) "Smooth all the way. You should finish with plenty left" else "The last round matches the first. Pick weights you could lift 5 more times"),
                PlannedItem("Cool-down", "5 min easy"),
            ),
            when {
                c.deload -> "Lighter week: shorter and at an easier pace. Full effort returns next week."
                steady -> "A steadier session: your week already has enough hard days."
                else -> "Good form while your heart is racing. This is the skill that makes a hybrid athlete."
            },
        )
    }

    /** The same test at the start of every block: an engine trial, then strength against the clock. */
    private fun test(p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput): PlannedSession {
        val short = c.band > 0 || age == TrainingAge.NOVICE
        val trial = when (engineOf(Discipline.HYBRID, p)) {
            Discipline.CYCLING -> if (short) "10 min on the bike, as far as you can" else "20 min on the bike, as far as you can"
            Discipline.SWIMMING -> if (short) "200 m, as fast as you can hold evenly" else "400 m, as fast as you can hold evenly"
            else -> if (short) "1 km, as fast as you can hold evenly" else "2 km, as fast as you can hold evenly"
        }
        return PlannedSession(
            Discipline.HYBRID, "Hybrid test, engine and strength", 50, Intensity.HARD,
            listOf(
                PlannedItem("Warm-up", "10 min easy, then 3 × 20 s quick"),
                PlannedItem("Part 1: engine", trial),
                PlannedItem("Between", "8 min easy walk"),
                PlannedItem("Part 2: strength", "8 min, as many rounds as you can: 8 goblet squats · 8 push-ups · 8 dumbbell rows each side"),
                PlannedItem("Write down", "Your time or distance, your rounds, and the weight you used"),
                PlannedItem("Cool-down", "5 min easy"),
            ),
            "Your test workout. When both numbers move, the plan is working. The same one comes back next block.", plain = true,
        )
    }

    // ── HYROX: the stations ──────────────────────────────────────────────────────────────

    /** A move that stands in for a station, and how many reps of it match the full one. */
    private class Swap(val full: Int, val text: (Int) -> String)

    /**
     * @param size metres, or reps for the wall balls
     * @param gym what a normal gym has in its place, and [home] what dumbbells can do
     */
    private class Station(val name: String, val size: Int, val unit: String, val gym: Swap? = null, val home: Swap? = null)

    private val STATIONS = listOf(
        Station("SkiErg", 1000, "m", Swap(100) { "$it fast straight arm cable pulldowns" }, Swap(100) { "$it dumbbell swings" }),
        Station("Sled push", 50, "m", Swap(50) { "$it leg presses, no rest at the top" }, Swap(60) { "$it goblet squats" }),
        Station("Sled pull", 50, "m", Swap(60) { "$it seated cable rows, legs working too" }, Swap(60) { "$it bent-over dumbbell rows" }),
        Station("Burpee broad jumps", 80, "m"),
        Station("Rowing", 1000, "m", home = Swap(120) { "$it dumbbell high pulls" }),
        Station("Farmer carry", 200, "m"),
        Station("Sandbag lunges", 100, "m"),
        Station("Wall balls", 100, "reps", home = Swap(80) { "$it light dumbbell thrusters" }),
    )

    /** Race loads in kg by division: sled push and pull with the sled, each kettlebell, sandbag, ball. */
    private val LOADS = mapOf(
        "WO" to listOf(102, 78, 16, 10, 4),
        "MO" to listOf(152, 103, 24, 20, 6),
        "MP" to listOf(202, 153, 32, 30, 9),
    )

    private fun load(k: Int, weights: String?): String? {
        val l = LOADS[weights] ?: return null
        return when (k) {
            1 -> "${l[0]} kg with the sled"
            2 -> "${l[1]} kg with the sled"
            5 -> "2 × ${l[2]} kg"
            6 -> "${l[3]} kg sandbag"
            7 -> "${l[4]} kg ball"
            else -> null
        }
    }

    /** Station [k] at a [share] of its race size. */
    private fun station(k: Int, share: Double, p: SportProfile?, c: HybridPlanner.CaliInput, building: Boolean): PlannedItem {
        val s = STATIONS[k]
        val swap = when (p?.get("kit")) { "GYM" -> s.gym; "HOME" -> s.home; else -> null }
        fun part(full: Int) = (full * share / 5).roundToInt() * 5
        if (swap != null) return PlannedItem(s.name, swap.text(part(swap.full)))
        val size = "${part(s.size)} ${s.unit}"
        if (k == 3 && (c.band > 0 || c.teen)) return PlannedItem(s.name, "$size, stepping back and forward instead of jumping")
        val home = p?.get("kit") == "HOME"
        val load = if (c.teen || home) null else load(k, p?.get("weights"))
        val loaded = k in listOf(1, 2, 5, 6, 7)
        return PlannedItem(
            s.name,
            when {
                !loaded -> size
                home -> "$size with your dumbbells"
                load == null -> "$size, a weight you can keep moving with"
                building -> "$size, building toward $load"
                else -> "$size, $load"
            },
        )
    }

    /** Rotations that meet all eight stations every two sessions. */
    private val EVEN = listOf(listOf(0, 1, 4, 6), listOf(2, 3, 5, 7))
    private val LEGS_FIRST = listOf(listOf(1, 3, 6, 7), listOf(0, 1, 4, 6), listOf(1, 6, 3, 7), listOf(2, 3, 5, 7))

    private fun racePace(d: Discipline, c: HybridPlanner.CaliInput, age: TrainingAge): Double? =
        c.sports.fitness[d]?.threshold?.let { it * raceShare(age) }

    /** Runs between stations are slower than a plain run: about 90% of the pace you hold for an hour. */
    fun raceShare(age: TrainingAge) = when (age) { TrainingAge.NOVICE -> 0.84; TrainingAge.INTERMEDIATE -> 0.88; TrainingAge.ADVANCED -> 0.92 }

    /** What a race takes today, in minutes: the runs at the user's own pace, and the stations by experience. */
    fun raceMinutes(threshold: Double, age: TrainingAge): Int {
        val stations = when (age) { TrainingAge.NOVICE -> 54; TrainingAge.INTERMEDIATE -> 44; TrainingAge.ADVANCED -> 36 }
        return (8 / (threshold * raceShare(age)) * 60 + stations).roundToInt()
    }

    private fun stations(i: Int, p: SportProfile?, age: TrainingAge, c: HybridPlanner.CaliInput, phase: ProgramPhase, hard: Boolean): PlannedSession {
        val d = Discipline.HYROX
        val step = c.sports.step(d, c.weekInBlock)
        val steady = !hard || c.deload
        val pace = racePace(d, c, age)?.let { "${Pace.of(Discipline.RUNNING, it)} /km" }
        val gentle = c.band > 0 || c.teen || age == TrainingAge.NOVICE
        val fresh = phase >= ProgramPhase.TAPER
        val testing = !steady && i == 0 && p != null && !fresh && StudioPrograms.testWeek(c)
        val pool = if (p?.get("need") == "LEGS") LEGS_FIRST else EVEN
        val turn = pool[(step + i).mod(pool.size)]
        val half = !steady && !testing && phase == ProgramPhase.SHARPEN && (step + i) % 2 == 0 && c.band < 2
        val picks = when {
            testing -> listOf(0, 3, 6, 7)
            half -> STATIONS.indices.toList()
            fresh || steady || c.band >= 2 -> turn.take(3)
            else -> turn
        }
        // How far to run before each station, and how much of it to do.
        val (metres, share) = when {
            testing -> (if (gentle) 500 else 1000) to 0.5
            half || fresh -> 500 to 0.5
            steady || phase == ProgramPhase.BASE -> 400 to 0.5
            phase == ProgramPhase.BUILD -> (if (gentle) 600 else 800) to if (gentle) 0.5 else 0.75
            else -> (if (gentle) 800 else 1000) to if (gentle) 0.75 else 1.0
        }
        val runs = when {
            steady -> "$metres m easy before each station"
            pace != null -> "$metres m before each station, at $pace"
            else -> "$metres m before each station, at a pace you can repeat"
        }
        val minutes = 15 + picks.size * (metres * 0.0065 + share * 5.5)
        return PlannedSession(
            d,
            when {
                testing -> "HYROX test, four stations"
                half -> "HYROX, half race"
                steady -> "HYROX, station skills"
                fresh -> "HYROX, race sharpener"
                else -> "HYROX, run and stations"
            },
            (minutes / 5).roundToInt() * 5, if (steady) Intensity.MODERATE else Intensity.HARD,
            listOf(
                PlannedItem("Warm-up", "10 min easy, then a few reps at each station"),
                PlannedItem("Run", runs),
            ) + picks.map { station(it, share, p, c, building = gentle || phase == ProgramPhase.BASE) } + listOf(
                PlannedItem(
                    "Focus",
                    when {
                        testing -> "Time the whole thing, start to finish, and write it down"
                        steady -> "Clean and unhurried. Learn the movement that saves you the most energy"
                        half -> "Walk nothing, sprint nothing. Practice moving straight from the station into the run"
                        p?.get("need") == "LEGS" -> "Count the first 100 m after each station. Short quick steps until your legs come back"
                        else -> "Break the reps up before you have to. Short breaks beat one long one"
                    },
                ),
                PlannedItem("Cool-down", "5 min easy, then calves and hips"),
            ),
            when {
                c.deload -> "Lighter week: shorter and at an easier pace. Full effort returns next week."
                steady -> "A steadier session: your week already has enough hard days."
                testing -> "Your test workout. Write the score down: the same one comes back next block."
                fresh -> "Short and quick, to keep the speed while the rest wears off."
                half -> "All eight stations in race order at half size. Nothing on the day will be a surprise."
                else -> "Half of your race is running, and all of it is on legs a station just used. This trains exactly that."
            },
            plain = testing || fresh,
        )
    }

    // ── The race ─────────────────────────────────────────────────────────────────────────

    private fun race(p: SportProfile?, age: TrainingAge, c: HybridPlanner.CaliInput, day: Int): PlannedSession {
        val d = Discipline.HYROX
        val fit = c.sports.fitness[d]?.threshold
        val pace = racePace(d, c, age)?.let { "${Pace.of(Discipline.RUNNING, it)} /km" }
        val minutes = fit?.let { raceMinutes(it, age) } ?: when (age) { TrainingAge.NOVICE -> 105; TrainingAge.INTERMEDIATE -> 90; TrainingAge.ADVANCED -> 75 }
        val l = LOADS[p?.get("weights")].takeIf { !c.teen }
        return PlannedSession(
            d, "HYROX race day", (minutes / 5.0).roundToInt() * 5, Intensity.HARD,
            listOfNotNull(
                PlannedItem("Warm-up", "10 to 15 min easy, then 4 short pick-ups"),
                PlannedItem("The runs", if (pace != null) "8 × 1 km. Start at $pace or a little slower" else "8 × 1 km. The first two should feel too easy"),
                l?.let { PlannedItem("Your weights", "Push ${it[0]} kg · pull ${it[1]} kg · carry 2 × ${it[2]} kg · lunge ${it[3]} kg · ball ${it[4]} kg") },
                PlannedItem("Sleds", "Small quick steps, low hips. Stop for one breath before you get stuck"),
                PlannedItem("Second half", "From the rower on, now give what is left"),
                PlannedItem("Last station", "Break the wall balls into small sets from the very first rep"),
                PlannedItem("Fuel", "A carb meal 3 hours before, and a few sips at every water station"),
            ),
            "This is what the weeks were for. Nothing new today: the shoes, food and pace you have practiced.",
            day = day,
        )
    }
}
