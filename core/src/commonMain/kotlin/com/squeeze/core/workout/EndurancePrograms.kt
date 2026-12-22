package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.timer.IntervalPlan
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Running, cycling and swimming toward the user's own goal.
 *
 * [SportSessions.endurance] decides the shape of the week: how many sessions, which may be hard,
 * how it grows and when it eases. This fills that shape for the goal: hills, then long
 * intervals, then race pace on the way to a race; a long run that grows from what the user has
 * really done; a taper; and the race itself on its own day. Paces come from the log or a best
 * time, and from effort and breathing until there is either.
 */
internal object EndurancePrograms {

    private val RACE_KM = mapOf("K5" to 5.0, "K10" to 10.0, "HALF" to 21.1, "MARATHON" to 42.2)

    fun raceKm(goal: String?): Double? = RACE_KM[goal]

    private class Set(val title: String, val name: String, val detail: String, val why: String, val timer: IntervalPlan? = null, val minutes: Int = 0)

    /** One item of the general plan with the user's own pace added. */
    fun withPace(s: PlannedSession, fit: EnduranceFit?): PlannedSession {
        if (fit == null) return s
        val d = s.discipline
        return s.copy(
            items = s.items.map { i ->
                val pace = when {
                    i.name.startsWith("Easy") -> Pace.easy(d, fit)
                    i.name.startsWith("Long") -> Pace.easy(d, fit)
                    i.name == "Tempo" -> if (d == Discipline.CYCLING) Pace.watts(fit, 0.85, 0.95) else Pace.at(d, fit, 0.99)
                    else -> null
                }
                if (pace == null) i else i.copy(detail = "${i.detail}, about $pace")
            },
        )
    }

    /** The first week back after two weeks or more away: shorter, and nothing hard. */
    fun easeIn(week: List<PlannedSession>): List<PlannedSession> = week.map { s ->
        val minutes = (s.minutes * 0.7 / 5).roundToInt() * 5
        val noun = noun(s.discipline)
        val drill = s.items.filter { "drill" in it.name.lowercase() || it.name == "Kick set" }
        val title = if (s.title.startsWith("Long")) s.title else "Easy $noun"
        s.copy(
            title = title, minutes = minutes, intensity = Intensity.EASY, timer = null,
            items = drill + PlannedItem(title, "$minutes min at a pace you can talk in full sentences"),
            why = "Your first week back after a break. Easy now, and the plan picks up again next week.",
        )
    }

    private fun noun(d: Discipline) = when (d) {
        Discipline.RUNNING -> "run"
        Discipline.CYCLING -> "ride"
        else -> "swim"
    }

    /** [base], the general week, made into the user's own. */
    fun week(base: List<PlannedSession>, d: Discipline, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput): List<PlannedSession> {
        val ctx = c.sports
        val fit = ctx.fitness[d]
        val goal = p["goal"] ?: return base.map { withPace(it, fit) }
        if (d == Discipline.RUNNING && goal == "START") return runWalk(base.size, ctx.step(d, c.weekInBlock), c)
        val left = ctx.weeksLeft(d)
        val phase = ctx.phase(d, c.weekInBlock)
        val step = ctx.step(d, c.weekInBlock)
        // The taper: 85%, 75%, then 60% of the volume, and half in the week itself.
        val taper = when (phase) {
            ProgramPhase.EVENT -> 0.5
            ProgramPhase.TAPER -> when (left) { 1 -> 0.6; 2 -> 0.75; else -> 0.85 }
            else -> 1.0
        }.let { if (c.deload) minOf(1.0, it / Deload.EASY_WEEK) else it }
        var hardIndex = 0
        var easyIndex = 0
        val eventDay = ctx.eventDay(d)
        // The day itself takes the place of the long session.
        val event = if (eventDay == null) -1 else base.indexOfFirst { it.title.startsWith("Long") }
        return base.mapIndexed { i, s ->
            fun min(m: Int) = ((m * taper / 5).roundToInt() * 5).coerceAtLeast(15)
            when {
                i == event -> event(d, goal, fit, age).copy(day = eventDay)
                s.intensity == Intensity.HARD -> {
                    val q = hardIndex++
                    val set = when (d) {
                        Discipline.RUNNING -> run(goal, phase, step, q, age, c, fit)
                        Discipline.CYCLING -> ride(goal, step, q, age, c, fit)
                        else -> swim(goal, step, q, age, c, fit, p)
                    }
                    PlannedSession(
                        d, "${set.title}, ${d.label.lowercase()}", length(set, min(s.minutes).coerceAtLeast(25)), Intensity.HARD,
                        listOf(
                            PlannedItem("Warm-up", if (d == Discipline.SWIMMING) "${warmMetres(age)} m easy, then ${drillText(goal, step + i, p)}" else if (d == Discipline.RUNNING) "10 min easy, then 4 × 20 s quick with a walk between" else "10 min easy, then 3 × 1 min spinning fast"),
                            PlannedItem(set.name, set.detail),
                            PlannedItem("Cool-down", if (d == Discipline.SWIMMING) "200 m easy" else "5 to 10 min easy"),
                        ),
                        set.why, timer = set.timer,
                    )
                }
                s.title.startsWith("Long") -> long(s, d, goal, phase, step, age, c, fit, p, taper)
                else -> {
                    val first = easyIndex++ == 0
                    easy(s, d, goal, step + i, age, c, fit, p, min(s.minutes), first, phase == ProgramPhase.EVENT)
                }
            }
        }
    }

    /** Fifteen minutes to warm up and cool down, and the set as long as it really takes. */
    private fun length(set: Set, planned: Int): Int {
        val main = set.minutes.takeIf { it > 0 } ?: set.timer?.totalMs?.let { (it / 60_000.0).roundToInt() } ?: return planned
        return ((main + 15) / 5.0).roundToInt() * 5
    }

    // ── The day itself ───────────────────────────────────────────────────────────────────

    private fun event(d: Discipline, goal: String, fit: EnduranceFit?, age: TrainingAge): PlannedSession {
        val km = RACE_KM[goal]
        val minutes = km?.let { fit?.raceMinutes(it, age) } ?: when (goal) {
            "K5" -> 30.0; "K10" -> 60.0; "HALF" -> 125.0; "MARATHON" -> 260.0; "LONG" -> 270.0; "TRAIL" -> 120.0; "CLIMB" -> 150.0
            else -> if (d == Discipline.SWIMMING) 35.0 else 60.0
        }
        val pace = km?.let { fit?.raceSpeed(it, age) }?.let { "${Pace.of(d, it)} /km" }
        val name = when (d) { Discipline.RUNNING -> "Race day"; Discipline.CYCLING -> "Your big ride"; else -> "Your swim" }
        return PlannedSession(
            d, name, (minutes / 5).roundToInt() * 5, Intensity.HARD,
            listOfNotNull(
                PlannedItem("Warm-up", if (minutes > 100) "5 to 10 min easy, no more" else "10 to 15 min easy, then 4 short pick-ups"),
                PlannedItem("First third", if (pace != null) "Hold back. Start at $pace or a little slower" else "Hold back. It should feel too easy"),
                PlannedItem("Middle third", "Settle, and keep the effort even"),
                PlannedItem("Last third", "Now give what is left"),
                fuel(minutes.toInt()),
                PlannedItem("Swim with someone", "Bright cap and a tow float in open water").takeIf { goal == "OPEN" },
            ),
            "This is what the weeks were for. Nothing new today: the shoes, food and pace you have practiced.",
        )
    }

    private fun fuel(minutes: Int): PlannedItem? = when {
        minutes < 90 -> null
        minutes < 150 -> PlannedItem("Fuel", "30 to 60 g of carbohydrate an hour, and drink to thirst")
        else -> PlannedItem("Fuel", "60 g of carbohydrate an hour from the first half hour, and drink to thirst")
    }

    // ── Run and walk ─────────────────────────────────────────────────────────────────────

    /** Rounds, minutes running, minutes walking: from one minute at a time to thirty. */
    private val RUN_WALK = listOf(
        Triple(8, 1, 2), Triple(7, 2, 2), Triple(6, 3, 2), Triple(5, 4, 2), Triple(4, 6, 2),
        Triple(3, 8, 2), Triple(3, 10, 2), Triple(2, 13, 2), Triple(2, 15, 1), Triple(1, 30, 0),
    )

    private fun runWalk(n: Int, step: Int, c: HybridPlanner.CaliInput): List<PlannedSession> {
        val at = (if (c.deload) step - 1 else step).coerceIn(0, RUN_WALK.lastIndex)
        return (0 until n).map { i ->
            // Only the last run of the week takes the new step in full; the others lead to it.
            val (rounds, run, walk) = RUN_WALK[if (i == n - 1 || n == 1) at else (at - 1).coerceAtLeast(0)]
            val minutes = 10 + rounds * run + (rounds - 1) * walk
            PlannedSession(
                Discipline.RUNNING, if (i == n - 1) "Long run and walk" else "Run and walk", (minutes / 5.0).roundToInt() * 5,
                if (c.deload || i != n - 1) Intensity.EASY else Intensity.MODERATE,
                listOf(
                    PlannedItem("Warm-up", "5 min brisk walk"),
                    PlannedItem("Run and walk", if (rounds == 1) "$run min running, without stopping" else "$rounds × $run min running, $walk min walking"),
                    PlannedItem("How fast", "Slow enough to talk. If you cannot, slow down before you stop"),
                    PlannedItem("Cool-down", "5 min walk"),
                ),
                if (rounds == 1) "Thirty minutes nonstop. This is the one you started for." else "Step ${at + 1} of ${RUN_WALK.size}. Your heart is ready before your shins and tendons are, so the running grows slowly.",
                timer = if (rounds > 1) IntervalPlan(run * 60, walk * 60, rounds) else null, plain = true,
            )
        }
    }

    // ── Running ──────────────────────────────────────────────────────────────────────────

    private fun level(age: TrainingAge) = when (age) {
        TrainingAge.NOVICE -> 0
        TrainingAge.INTERMEDIATE -> 1
        TrainingAge.ADVANCED -> 2
    }

    private fun tail(pace: String?, feel: String) = if (pace != null) "at $pace" else feel

    private fun timed(reps: Int, work: Int, rest: Int) = IntervalPlan(work, rest, reps)

    private fun minutesText(s: Int) = if (s % 60 == 0) "${s / 60} min" else "$s s"

    private fun run(goal: String, phase: ProgramPhase, step: Int, q: Int, age: TrainingAge, c: HybridPlanner.CaliInput, fit: EnduranceFit?): Set {
        val d = Discipline.RUNNING
        val a = level(age)
        val g = step / 2
        val even = (step + q) % 2 == 0
        val km = RACE_KM[goal]
        val racePace = km?.let { fit?.raceSpeed(it, age) }?.let { "${Pace.of(d, it)} /km" }
        val threshold = Pace.at(d, fit, 0.99)
        val vo2 = Pace.at(d, fit, 1.08)
        // How long the race pace pieces take, at the user's own pace when it is known.
        val perKm = km?.let { fit?.raceSpeed(it, age) }?.let { 60 / it } ?: 6.0
        fun pieces(reps: Int, each: Int, rest: Int) = (reps * each * perKm + (reps - 1) * rest).roundToInt()
        fun hills(): Set {
            val work = if (goal == "TRAIL") 90 else 45 + 15 * minOf(a, 1)
            val reps = (6 + a + g).coerceAtMost(if (goal == "TRAIL") 9 else 12)
            return Set(
                "Hills", "Hill repeats", "$reps × ${minutesText(work)} uphill, hard but smooth. Walk back down",
                "Hills build the leg strength of fast running with less pounding than speed on the flat.", timed(reps, work, if (work > 60) 120 else 90),
            )
        }
        fun tempo(): Set {
            val reps = 3 + if (a == 2) 1 else 0
            val work = (4 + 2 * a + g).coerceAtMost(6 + 2 * a) * 60
            return Set("Tempo", "Tempo", "$reps × ${work / 60} min ${tail(threshold, "comfortably hard, a few words at a time")}, 90 s easy jog", "Just under the pace you could hold for an hour. It moves that pace.", timed(reps, work, 90))
        }
        fun intervals(): Set {
            val reps = (4 + a + g).coerceAtMost(7)
            val work = if (a == 0) 120 else 180
            return Set("Intervals", "Intervals", "$reps × ${work / 60} min ${tail(vo2, "hard, breathing deep")}, 2 min easy jog", "Minutes near your top oxygen use. The ceiling goes up, and every pace under it gets easier.", timed(reps, work, 120))
        }
        fun race(): Set = when (goal) {
            "K5" -> (4 + minOf(a, 1) + if (g > 2) 1 else 0).let { Set("Race pace", "5 km pace", "$it × 1 km ${tail(racePace, "at the pace you want to race")}, 2 min easy jog", "Your legs learn the exact pace, so the day itself holds no surprises.", minutes = pieces(it, 1, 2)) }
            "K10" -> (3 + minOf(a, 1)).let { Set("Race pace", "10 km pace", "$it × 2 km ${tail(racePace, "at the pace you want to race")}, 2 min easy jog", "Your legs learn the exact pace, so the day itself holds no surprises.", minutes = pieces(it, 2, 2)) }
            "HALF" -> (2 + a).let { Set("Race pace", "Half marathon pace", "$it × 3 km ${tail(racePace, "at the pace you want to race")}, 2 min easy jog", "Long pieces at the pace you will race, with only a short breather.", minutes = pieces(it, 3, 2)) }
            else -> (2 + if (a == 2) 1 else 0).let { Set("Race pace", "Marathon pace", "$it × 4 km ${tail(racePace, "at the pace you want to race")}, 3 min easy jog", "Marathon pace should feel easy today. That is how it survives the last ten kilometers.", minutes = pieces(it, 4, 3)) }
        }
        // From 65, and for a first hard session, tempo does the job with less strain.
        if (c.band >= 2) return tempo()
        if (phase == ProgramPhase.EVENT || phase == ProgramPhase.TAPER) {
            return Set("Sharpener", "Race pace, short", "${3 + a} × 2 min ${tail(racePace, "at race effort")}, 2 min easy jog", "Short and quick, to keep the speed while the rest wears off.", timed(3 + a, 120, 120))
        }
        return when (goal) {
            "TRAIL" -> if (even) hills() else tempo()
            "HEALTH" -> if (even) tempo() else intervals()
            "K5" -> when (phase) {
                ProgramPhase.BASE -> if (even) hills() else tempo()
                ProgramPhase.BUILD -> if (even) intervals() else tempo()
                else -> if (even) race() else intervals()
            }
            "K10" -> when (phase) {
                ProgramPhase.BASE -> if (even) hills() else tempo()
                ProgramPhase.BUILD -> if (even) tempo() else intervals()
                else -> if (even) race() else tempo()
            }
            else -> when (phase) {
                ProgramPhase.BASE -> if (even) tempo() else hills()
                ProgramPhase.BUILD -> if (even) tempo() else if (goal == "HALF") intervals() else race()
                else -> if (even) race() else tempo()
            }
        }
    }

    // ── Cycling ──────────────────────────────────────────────────────────────────────────

    private fun ride(goal: String, step: Int, q: Int, age: TrainingAge, c: HybridPlanner.CaliInput, fit: EnduranceFit?): Set {
        val a = level(age)
        val g = step / 2
        val even = (step + q) % 2 == 0
        fun sweet() = (2 + minOf(a, 1) + if (g > 2) 1 else 0).let { r ->
            val m = (8 + 2 * a + g).coerceAtMost(15)
            Set("Tempo", "Sweet spot", "$r × $m min ${tail(Pace.watts(fit, 0.88, 0.94), "strong but steady, just under your limit")}, 4 min easy", "The most fitness for the least fatigue: hard enough to work, easy enough to repeat.", timed(r, m * 60, 240))
        }
        fun vo2() = (4 + minOf(a, 1) + minOf(g, 2)).let { r ->
            val m = if (a == 0) 2 else 4
            Set("Intervals", "Intervals", "$r × $m min ${tail(Pace.watts(fit, 1.06, 1.15), "hard, breathing deep")}, ${m - m / 4} min easy", "Lifts your ceiling, so every pace under it costs less.", timed(r, m * 60, (m - m / 4) * 60))
        }
        fun climbing() = (4 + minOf(g, 2)).let { r ->
            val m = 4 + a
            Set("Climbs", "Seated climbing", "$r × $m min ${tail(Pace.watts(fit, 0.9, 1.0), "strong and seated")}, 60 to 70 turns a minute, 3 min easy", "Slow, heavy pedaling builds the leg strength a long climb asks for.", timed(r, m * 60, 180))
        }
        fun overUnder() = (2 + minOf(a, 1)).let { r ->
            Set("Over and under", "Over and under", "$r × 9 min: 2 min just under your limit, 1 min just over, three times. 5 min easy between", "Teaches your legs to clear the burn while you keep riding fast.", timed(r, 540, 300))
        }
        if (c.band >= 2) return sweet()
        return when (goal) {
            "LONG" -> if (even || a == 0) sweet() else climbing()
            "CLIMB" -> if (even) climbing() else sweet()
            "FAST" -> if (even) { if (a == 0) sweet() else overUnder() } else vo2()
            else -> if (even) sweet() else vo2()
        }
    }

    // ── Swimming ─────────────────────────────────────────────────────────────────────────

    private fun warmMetres(age: TrainingAge) = 200 + 100 * level(age)
    private fun long(p: SportProfile) = p["pool"] == "50"

    /** Technique in the order it pays: body line first, then the catch, then timing. */
    private val DRILLS = listOf(
        "side kick, head still, one goggle in the water",
        "catch-up, one hand waits for the other",
        "fingertip drag, elbow high",
        "closed fists, press with the forearm",
        "single arm, breathe to the other side",
        "six kicks, then switch sides",
    )
    private val OPEN_DRILLS = listOf(
        "lift your eyes every 6 strokes, then breathe",
        "three strokes each side, breathe both ways",
        "head up for 10 strokes, then swim on",
    )

    private fun drillText(goal: String, i: Int, p: SportProfile): String {
        val list = if (goal == "OPEN" && i % 2 == 1) OPEN_DRILLS else DRILLS
        return "4 × ${if (long(p)) 50 else 25} m drill: ${list[i.mod(list.size)]}"
    }

    private fun swim(goal: String, step: Int, q: Int, age: TrainingAge, c: HybridPlanner.CaliInput, fit: EnduranceFit?, p: SportProfile): Set {
        val d = Discipline.SWIMMING
        val a = level(age)
        val g = step / 2
        val even = (step + q) % 2 == 0
        val threshold = Pace.at(d, fit, 0.99)
        fun steady() = ((if (a == 0) 6 else 8) + g).coerceAtMost(12).let { Set("Tempo", "Threshold set", "$it × ${if (a == 0) 50 else 100} m ${tail(threshold, "at a pace you could just hold for 1 km")}, 15 s rest", "Short rests keep you at threshold for the whole set. This is what moves your cruising pace.") }
        fun sprint() = (if (long(p)) 6 + g else 10 + 2 * g).coerceAtMost(16).let { Set("Speed", "Sprints", "$it × ${if (long(p)) 50 else 25} m fast, 40 s rest. Stop when your stroke falls apart", "Speed is a skill. Fast lengths only count while they look good.") }
        fun change() = (3 + minOf(g, 2)).let { Set("Change of pace", "Change of pace", "$it × 200 m: 50 m fast, then 150 m steady, 20 s rest", "Open water starts fast and settles. This practices both.") }
        return when {
            c.band >= 2 -> steady()
            goal == "FAST" -> if (even) steady() else sprint()
            goal == "OPEN" -> if (even) steady() else change()
            goal == "TECHNIQUE" -> if (even) sprint() else steady()
            else -> steady()
        }
    }

    /** The way to a kilometer without a rest, one step a building week. */
    private val DISTANCE = listOf(
        "8 × 50 m, 30 s rest", "6 × 100 m, 30 s rest", "4 × 150 m, 30 s rest", "4 × 200 m, 30 s rest", "3 × 300 m, 40 s rest",
        "2 × 400 m, 45 s rest", "2 × 500 m, 45 s rest", "600 m nonstop, then 2 × 200 m", "800 m nonstop, then 200 m", "1,000 m nonstop",
    )

    fun distanceStep(step: Int, age: TrainingAge, deload: Boolean) =
        ((if (age == TrainingAge.NOVICE) 0 else 1 + level(age)) + step - if (deload) 1 else 0).coerceIn(0, DISTANCE.lastIndex)

    // ── Easy and long ────────────────────────────────────────────────────────────────────

    private fun easyFeel(d: Discipline, fit: EnduranceFit?, c: HybridPlanner.CaliInput): String {
        Pace.easy(d, fit)?.let { return ", about $it. If you cannot talk, slow down" }
        val heart = Pace.easyHeart(c.ageYears).takeIf { d != Discipline.SWIMMING }
        return " at a pace you can talk in full sentences" + (heart?.let { ", heart rate under about $it" } ?: "")
    }

    private fun easy(
        s: PlannedSession, d: Discipline, goal: String, i: Int, age: TrainingAge, c: HybridPlanner.CaliInput, fit: EnduranceFit?, p: SportProfile, minutes: Int, first: Boolean, fresh: Boolean,
    ): PlannedSession {
        val noun = noun(d)
        val items = when (d) {
            Discipline.SWIMMING -> listOfNotNull(
                PlannedItem("Technique drill", drillText(goal, i, p) + ", 20 s rest"),
                PlannedItem("Kick set", "${if (long(p)) "4 × 50" else "6 × 25"} m with a kickboard, 30 s rest").takeIf { age == TrainingAge.NOVICE },
                if (goal == "TECHNIQUE") {
                    PlannedItem("Count your strokes", "${6 + level(age) * 2} × 50 m, 20 s rest. Take one stroke fewer each length, without gliding to a stop")
                } else {
                    PlannedItem("Easy swim", "The rest of $minutes min${easyFeel(d, fit, c)}")
                },
            )
            else -> listOfNotNull(
                PlannedItem("Easy $noun", "$minutes min${easyFeel(d, fit, c)}"),
                PlannedItem("Strides", "6 × 20 s quick and relaxed, walk back between").takeIf { d == Discipline.RUNNING && first && age != TrainingAge.NOVICE && !c.deload },
                PlannedItem("Fast legs", "6 × 30 s spinning fast in a light gear, 90 s easy").takeIf { d == Discipline.CYCLING && first && !c.deload },
                PlannedItem("Leg strength", "2 × 12 single-leg calf raises and 2 × 10 step-ups each side").takeIf { d == Discipline.RUNNING && !first && !c.deload && !fresh },
            )
        }
        return s.copy(
            minutes = minutes, items = items,
            // The week of the race adds nothing the legs would have to recover from.
            plain = fresh,
            why = when {
                c.deload -> s.why
                d == Discipline.SWIMMING -> if (goal == "TECHNIQUE") "Water is thick: a better shape saves more than a stronger pull." else "Drills first, then easy laps."
                else -> "Easy on purpose. It builds the engine and leaves you fresh for the days that matter."
            },
        )
    }

    private fun long(
        s: PlannedSession, d: Discipline, goal: String, phase: ProgramPhase, step: Int, age: TrainingAge, c: HybridPlanner.CaliInput, fit: EnduranceFit?, p: SportProfile, taper: Double,
    ): PlannedSession {
        val a = level(age)
        if (d == Discipline.SWIMMING) {
            val main = when (goal) {
                "DISTANCE" -> PlannedItem("Main set", DISTANCE[distanceStep(step, age, c.deload)] + ". Easy, even pace")
                "OPEN" -> PlannedItem("Main set", "${2 + a} × ${200 + 100 * minOf(step / 2, 3)} m steady, 30 s rest. Look up every 6 strokes")
                "TECHNIQUE" -> PlannedItem("Main set", "${6 + 2 * a} × 100 m, 20 s rest. Hold the same stroke count on every one")
                else -> PlannedItem("Main set", "${3 + a} × 300 m steady, 30 s rest" + (Pace.easy(d, fit)?.let { ", about $it" } ?: ""))
            }
            val minutes = (s.minutes * taper / 5).roundToInt() * 5
            return s.copy(
                minutes = minutes.coerceAtLeast(20),
                items = listOfNotNull(
                    PlannedItem("Warm-up", "${warmMetres(age)} m easy"),
                    PlannedItem("Technique drill", drillText(goal, step, p) + ", 20 s rest"),
                    main,
                    PlannedItem("Cool-down", "100 m easy, any stroke"),
                    PlannedItem("Swim with someone", "Outside, always with company, a bright cap and a tow float").takeIf { goal == "OPEN" },
                ),
                why = if (goal == "DISTANCE" && !c.deload) "Step ${distanceStep(step, age, false) + 1} of ${DISTANCE.size} on the way to 1 km nonstop." else s.why,
            )
        }
        val minutes = longMinutes(s.minutes, d, goal, step, age, c, fit, p, taper)
        val noun = noun(d)
        val finish = if (c.deload || taper < 1.0 || step % 2 == 0) null else when (goal) {
            "MARATHON" -> if (phase == ProgramPhase.BASE) null else (20 + 10 * a) to "marathon pace"
            "HALF" -> if (phase == ProgramPhase.BASE) null else (15 + 5 * a) to "half marathon pace"
            "K10", "K5" -> if (phase == ProgramPhase.BASE || a == 0) null else 10 to "a steady, stronger pace"
            else -> null
        }
        val hilly = goal == "TRAIL" || goal == "CLIMB"
        return s.copy(
            minutes = minutes,
            items = listOfNotNull(
                PlannedItem("Long $noun", (if (finish == null) "$minutes min" else "${minutes - finish.first} min") + easyFeel(d, fit, c)),
                finish?.let { (m, pace) -> PlannedItem("Strong finish", "The last $m min at $pace") },
                PlannedItem("The way there", if (d == Discipline.RUNNING) "Pick hills. Walk the steep ones with your hands on your thighs, and run down with short, quick steps" else "Pick a route with climbs. Stay seated and keep your breathing under control").takeIf { hilly },
                fuel(minutes),
            ),
            why = when {
                c.deload -> s.why
                taper < 1.0 -> "Shorter than last week, on purpose. You are getting fresh."
                fit != null && fit.longest >= 30 && fit.sessions >= 3 -> "Your longest $noun in the last month was ${fit.longest} min. This builds on it."
                else -> "The session your goal leans on most. It grows about 10% a week."
            },
        )
    }

    /** The longest session the goal needs, in minutes, for an intermediate. */
    private fun peak(d: Discipline, goal: String, p: SportProfile): Int = when (d) {
        Discipline.CYCLING -> when (goal) { "LONG" -> 240; "CLIMB" -> 180; "FAST" -> 150; else -> 120 }.let { if (p["place"] == "INDOOR") minOf(it, 105) else it }
        else -> when (goal) { "K5" -> 70; "K10" -> 90; "HALF" -> 120; "MARATHON" -> 170; "TRAIL" -> 120; else -> 60 }
    }

    /** The long session: up about 10% a week to what the goal needs, and near what the user has really done. */
    fun longMinutes(base: Int, d: Discipline, goal: String, step: Int, age: TrainingAge, c: HybridPlanner.CaliInput, fit: EnduranceFit?, p: SportProfile, taper: Double): Int {
        val scale = when (age) { TrainingAge.NOVICE -> 0.7; TrainingAge.INTERMEDIATE -> 1.0; TrainingAge.ADVANCED -> 1.2 }
        val peak = peak(d, goal, p) * when (age) { TrainingAge.NOVICE -> if (goal == "MARATHON" || goal == "LONG") 0.95 else 0.85; TrainingAge.INTERMEDIATE -> 1.0; TrainingAge.ADVANCED -> 1.08 }
        val start = (if (d == Discipline.CYCLING) 90 else 60) * scale
        var plan = start * Deload.ENDURANCE_GROWTH.pow(step)
        if (fit != null && fit.sessions >= 3 && fit.longest > 0) {
            // Starts from what the last month really held: no jump past it, no step back from it.
            plan = plan.coerceIn(minOf(fit.longest * 1.0, peak), maxOf(fit.longest * 1.2, 30.0))
        }
        // A teen's bones and tendons are still growing: 75 minutes on foot is plenty.
        val cap = if (c.teen) minOf(peak, if (d == Discipline.RUNNING) 75.0 else 120.0) else peak
        val eased = minOf(plan, cap) * if (c.deload) Deload.EASY_WEEK else 1.0
        return ((eased * taper / 5).roundToInt() * 5).coerceAtLeast(minOf(base, 20))
    }
}
