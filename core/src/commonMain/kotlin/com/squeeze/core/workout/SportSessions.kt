package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import kotlin.math.roundToInt

/**
 * The sessions of every sport that is not lifting: endurance, conditioning, the skill sports
 * and mobility. [HybridPlanner] decides how many of each the week holds and how many may be
 * hard; this builds them.
 *
 * **Endurance.** About 80% of the time is easy. One quality session a week from two sessions
 * (three for a novice, whose first weeks are all easy), two for an advanced athlete on five.
 * The quality session alternates week to week between tempo work (just under threshold) and
 * intervals (VO₂max), and each one grows a little every two building weeks. Easy and long
 * sessions grow about 10% a week (see [Deload.enduranceFactor]). Every swim starts with a
 * technique drill, and novice swimmers get a kick set.
 *
 * **Conditioning.** Work to rest follows experience (30:30 for a novice, 40:20, then 45:15),
 * a round is added in the second half of a block, and the CrossFit strength piece waves from
 * five reps to three as it gets heavier. A session past the week's hard day budget runs at a
 * steady pace instead.
 *
 * **Skill sports.** The sport is the session; the add on protects what it loads most, and
 * changes between sessions. From the third practice of a week the session is technique at an
 * easier effort. Hangboard work is for climbers with experience, adults only.
 *
 * **Mobility.** Pilates moves follow experience. Yoga adds a pose for what the rest of the
 * week loads most: hips and hamstrings for runners and field sports, shoulders for climbers,
 * swimmers and fighters, ankles and hips for lifters.
 */
internal object SportSessions {

    private const val STEADY_NOTE = "A steadier session: your week already has enough hard days."

    // ── Endurance ────────────────────────────────────────────────────────────────────────

    /** Quality (tempo or interval) sessions an endurance sport asks for in a week of [n] sessions. */
    fun qualityWanted(n: Int, age: TrainingAge): Int = when {
        n >= 5 && age == TrainingAge.ADVANCED -> 2
        n >= 3 -> 1
        n == 2 && age != TrainingAge.NOVICE -> 1
        else -> 0
    }

    /**
     * Building weeks since the first block began, 0 first: three per block, the easy week
     * adds none. 0 when the week is unknown.
     */
    fun enduranceStep(weekInBlock: Int?): Int {
        if (weekInBlock == null) return 0
        val w = weekInBlock.coerceAtLeast(1) - 1
        val block = w / Deload.ENDURANCE_INTERVAL
        val pos = (w % Deload.ENDURANCE_INTERVAL).coerceAtMost(Deload.ENDURANCE_INTERVAL - 2)
        return (block * (Deload.ENDURANCE_INTERVAL - 1) + pos).coerceAtMost(9)
    }

    private enum class Kind { EASY, QUALITY, LONG }

    /**
     * One week of [d].
     *
     * @param hardAllowed the most quality sessions the week's hard day budget leaves this sport
     */
    fun endurance(d: Discipline, n: Int, age: TrainingAge, c: HybridPlanner.CaliInput, hardAllowed: Int): List<PlannedSession> {
        val scale = when (age) {
            TrainingAge.NOVICE -> 0.7
            TrainingAge.INTERMEDIATE -> 1.0
            TrainingAge.ADVANCED -> 1.3
        }
        val easyWeek = c.deload
        val factor = Deload.enduranceFactor(c.weekInBlock, easyWeek)
        fun min(base: Int) = (base * scale / 5).roundToInt() * 5
        // Never past the cap for the experience, unless the plain week already starts there.
        fun grown(base: Int, cap: Int) = ((base * scale * factor / 5).roundToInt() * 5).coerceIn(10, maxOf(cap, min(base)))
        // A cycling hour goes further than a running one, and a swim is shorter.
        val sportScale = when (d) {
            Discipline.CYCLING -> 2.0
            Discipline.SWIMMING -> 0.6
            else -> 1.0
        }
        val longCap = (when (age) {
            TrainingAge.NOVICE -> 90
            TrainingAge.INTERMEDIATE -> 120
            TrainingAge.ADVANCED -> 150
        } * sportScale / 5).roundToInt() * 5
        val easyCap = (when (age) {
            TrainingAge.NOVICE -> 45
            TrainingAge.INTERMEDIATE -> 60
            TrainingAge.ADVANCED -> 75
        } * sportScale / 5).roundToInt() * 5
        // A ride takes longer than a run for the same work.
        val cycling = d == Discipline.CYCLING
        val longMin = grown(if (cycling) 90 else 70, longCap)
        val easyMin = grown(if (cycling) 45 else 35, easyCap)
        val qualityMin = ((min(40) * when (d) {
            Discipline.CYCLING -> 1.25
            Discipline.SWIMMING -> 0.9
            else -> 1.0
        }) / 5).roundToInt() * 5
        val easyNote = "Easy week: shorter sessions, all at an easy pace. The build continues next week."
        val noun = when (d) {
            Discipline.RUNNING -> "run"
            Discipline.CYCLING -> "ride"
            else -> "swim"
        }
        val step = enduranceStep(c.weekInBlock)
        val quality = if (easyWeek) 0 else minOf(qualityWanted(n, age), hardAllowed)
        val kinds = when (n) {
            1 -> listOf(Kind.LONG)
            2 -> listOf(if (quality >= 1) Kind.QUALITY else Kind.EASY, Kind.LONG)
            else -> (0 until n).map { i ->
                when (i) {
                    1 -> if (quality >= 1) Kind.QUALITY else Kind.EASY
                    2 -> Kind.LONG
                    4 -> if (quality >= 2) Kind.QUALITY else Kind.EASY
                    else -> Kind.EASY
                }
            }
        }
        val swim = d == Discipline.SWIMMING
        var qualityIndex = 0
        var easyIndex = 0
        return kinds.mapIndexed { i, kind ->
            when (kind) {
                Kind.QUALITY -> {
                    // Two quality sessions in a week are one of each; from 65 it is tempo only.
                    val tempo = c.band >= 2 || (step + qualityIndex) % 2 == 0
                    qualityIndex++
                    PlannedSession(
                        d, "${if (tempo) "Tempo" else "Intervals"}, ${d.label.lowercase()}", qualityMin, Intensity.HARD,
                        listOf(
                            PlannedItem("Warm-up", if (swim) "10 min easy, with 4 × 25 m drill" else "10 min easy"),
                            PlannedItem(if (tempo) "Tempo" else "Intervals", mainSet(d, age, tempo, step)),
                            PlannedItem("Cool-down", "5 to 10 min easy"),
                        ),
                        if (tempo) {
                            "Comfortably hard, with steady breathing. Tempo work lifts the pace you can hold for a long time."
                        } else {
                            "Hard efforts raise your ceiling, VO₂max, and burn the most per minute."
                        },
                    )
                }
                Kind.LONG -> PlannedSession(
                    d, "Long $noun", longMin, if (easyWeek) Intensity.EASY else Intensity.MODERATE,
                    (if (swim) listOf(drill(i + step)) else emptyList()) +
                        PlannedItem("Long $noun", "$longMin min steady, conversational pace"),
                    if (easyWeek) easyNote else "Your longest session of the week: endurance is built here.",
                )
                Kind.EASY -> {
                    val first = easyIndex == 0
                    easyIndex++
                    val extras = buildList {
                        if (swim) add(drill(i + step))
                        if (swim && age == TrainingAge.NOVICE) add(PlannedItem("Kick set", "6 × 25 m with a kickboard, 30 s rest"))
                    }
                    val strides = d == Discipline.RUNNING && first && age != TrainingAge.NOVICE && !easyWeek
                    PlannedSession(
                        d, "Easy $noun", easyMin, Intensity.EASY,
                        extras + PlannedItem("Easy $noun", "$easyMin min at a pace you can talk in full sentences") +
                            (if (strides) listOf(PlannedItem("Strides", "6 × 20 s quick and relaxed, walk back between")) else emptyList()),
                        when {
                            easyWeek -> easyNote
                            swim -> "Drills first, while you are fresh. In the water, technique buys more speed than fitness."
                            else -> "Easy volume builds the aerobic base without stealing recovery from strength work."
                        },
                    )
                }
            }
        }
    }

    /** The main set of a quality session. It grows by one rep every two building weeks, to a cap. */
    private fun mainSet(d: Discipline, age: TrainingAge, tempo: Boolean, step: Int): String {
        val g = step / 2
        fun k(base: Int, max: Int) = (base + g).coerceAtMost(max)
        return when (d) {
            Discipline.RUNNING -> when (age) {
                TrainingAge.NOVICE -> if (tempo) "${k(4, 8)} × 2 min brisk / 2 min easy" else "${k(6, 10)} × 1 min fast / 2 min walk"
                TrainingAge.INTERMEDIATE -> if (tempo) "3 × ${k(5, 9)} min at tempo pace / 2 min easy jog" else "${k(4, 7)} × 3 min hard / 2 min easy jog"
                TrainingAge.ADVANCED -> if (tempo) "3 × ${k(8, 12)} min at threshold pace / 2 min easy jog" else "${k(5, 8)} × 800 m at 5 km pace, 2 min jog between"
            }
            Discipline.CYCLING -> when (age) {
                TrainingAge.NOVICE -> if (tempo) "${k(3, 5)} × 5 min brisk / 3 min easy" else "${k(6, 10)} × 1 min hard / 2 min easy"
                TrainingAge.INTERMEDIATE -> if (tempo) "${k(2, 4)} × 8 min at tempo effort / 4 min easy" else "${k(4, 6)} × 4 min hard / 3 min easy"
                TrainingAge.ADVANCED -> if (tempo) "${k(3, 4)} × 10 min at threshold / 5 min easy" else "${k(5, 7)} × 4 min at VO₂max effort / 4 min easy"
            }
            else -> when (age) {
                TrainingAge.NOVICE -> if (tempo) "${k(6, 10)} × 50 m steady / 30 s rest" else "${k(8, 12)} × 25 m fast / 30 s rest"
                TrainingAge.INTERMEDIATE -> if (tempo) "${k(6, 10)} × 100 m at threshold pace / 20 s rest" else "${k(8, 12)} × 50 m hard / 30 s rest"
                TrainingAge.ADVANCED -> if (tempo) "${k(5, 8)} × 200 m at threshold pace / 20 s rest" else "${k(10, 14)} × 100 m at race pace / 20 s rest"
            }
        }
    }

    private val DRILLS = listOf(
        "4 × 25 m catch-up, 20 s rest",
        "4 × 25 m side kick, 20 s rest",
        "4 × 25 m fingertip drag, 20 s rest",
        "4 × 25 m single-arm freestyle, 20 s rest",
    )

    private fun drill(i: Int) = PlannedItem("Technique drill", DRILLS[i.mod(DRILLS.size)])

    // ── Conditioning ─────────────────────────────────────────────────────────────────────

    /**
     * HIIT and CrossFit. Older adults get the same structure with no jumps: squats, step ups and
     * swings in place of jump squats, burpees, skater jumps and box jumps, and from 65 longer
     * rests between efforts. A deload week has a round fewer and a shorter WOD.
     *
     * @param hard false when the week's hard day budget is spent: a steady version instead
     */
    fun conditioning(d: Discipline, i: Int, age: TrainingAge, c: HybridPlanner.CaliInput, hard: Boolean): PlannedSession {
        val band = c.band
        val deload = c.deload
        if (!hard && !deload) return steady(d, band)
        val rounds = (
            when (age) {
                TrainingAge.NOVICE -> 3
                TrainingAge.INTERMEDIATE -> 4
                TrainingAge.ADVANCED -> 5
            } - (if (deload) 1 else 0) - (if (band >= 2) 1 else 0) + (if (c.late) 1 else 0)
            ).coerceIn(2, 6)
        val note = if (deload) "Deload week: shorter and at an easier pace. Full effort returns next week." else null
        return if (d == Discipline.HIIT) {
            val (work, rest, between) = when {
                band >= 2 -> Triple(30, 30, 2)
                age == TrainingAge.NOVICE || band == 1 -> Triple(30, 30, 1)
                age == TrainingAge.INTERMEDIATE -> Triple(40, 20, 1)
                else -> Triple(45, 15, 1)
            }
            val format = "$rounds rounds · $work s work / $rest s rest · $between min between rounds"
            val moves = if (band > 0) lowImpact(i, band) else listOf(
                if (i % 2 == 0) "Jump squats" else "Kettlebell swings",
                "Push-ups",
                "Mountain climbers",
                if (i % 2 == 0) "Burpees" else "Skater jumps",
                "Plank",
            )
            PlannedSession(
                d, "HIIT circuit ${if (i % 2 == 0) "A" else "B"}", if (deload) 25 else 30, if (deload) Intensity.MODERATE else Intensity.HARD,
                listOf(
                    PlannedItem("Warm-up", if (band > 0) "10 min: easy march on the spot, squats to a chair, arm circles" else "5 min: easy jog on the spot, squats, arm circles"),
                    PlannedItem("Format", format),
                ) + moves.map { PlannedItem(it, "$work s") },
                note ?: "Short and hard: conditioning that fits between strength days.",
            )
        } else {
            val amrap = if (deload) 10 else if (c.late) 18 else 15
            val emom = if (deload) 10 else if (c.late) 20 else 16
            // Scaled for a novice and an older adult: rows for pull-ups, step-ups for box jumps.
            val scaled = band > 0 || age == TrainingAge.NOVICE
            // The strength piece waves heavier through the block: 5, then 4, then 3 reps.
            val reps = if (band > 0 || age == TrainingAge.NOVICE || deload) 5 else (6 - c.pos).coerceIn(3, 5)
            val lift = if (band > 0) "dumbbell deadlift" else "deadlift"
            PlannedSession(
                d, "CrossFit WOD ${if (i % 2 == 0) ", AMRAP" else ", EMOM"}", if (deload) 35 else 45, if (deload) Intensity.MODERATE else Intensity.HARD,
                if (i % 2 == 0) {
                    listOf(
                        PlannedItem("Warm-up", "10 min: row, air squats, band pull-aparts"),
                        PlannedItem(
                            "AMRAP $amrap min",
                            if (scaled) "5 ring rows · 10 push-ups · 15 air squats" else "5 pull-ups · 10 push-ups · 15 air squats",
                        ),
                        PlannedItem("Finisher", if (deload) "25 kettlebell swings, steady" else "50 kettlebell swings for time"),
                    )
                } else {
                    listOf(
                        PlannedItem("Warm-up", "10 min: bike, lunges, shoulder circles"),
                        PlannedItem(
                            "EMOM $emom min",
                            if (scaled) "odd: 12 wall balls · even: 10 box step-ups" else "odd: 12 wall balls · even: 10 box jumps",
                        ),
                        PlannedItem(
                            "Strength",
                            if (reps == 5) "5 × 5 $lift, moderate weight" else "5 × $reps $lift, a little heavier than last week",
                        ),
                    )
                },
                note ?: "Mixed-modal conditioning, keep strength sessions heavy and let this be the fast work.",
            )
        }
    }

    private fun lowImpact(i: Int, band: Int) = listOf(
        if (i % 2 == 0) "Bodyweight squats" else if (band >= 2) "Kettlebell deadlifts" else "Kettlebell swings",
        if (band >= 2) "Incline push-ups" else "Push-ups",
        "Step-ups",
        if (i % 2 == 0) "Fast feet march" else "Lateral step-outs",
        "Plank",
    )

    /** A conditioning session past the hard day budget: the same sport at a pace you can talk at. */
    private fun steady(d: Discipline, band: Int): PlannedSession = if (d == Discipline.HIIT) {
        PlannedSession(
            d, "HIIT circuit, steady", 30, Intensity.MODERATE,
            listOf(
                PlannedItem("Warm-up", "5 min: easy march on the spot, squats, arm circles"),
                PlannedItem("Format", "4 rounds · 30 s work / 30 s rest · steady pace, you can still talk"),
            ) + lowImpact(1, band).map { PlannedItem(it, "30 s") },
            STEADY_NOTE,
        )
    } else {
        PlannedSession(
            d, "CrossFit, skill and engine", 40, Intensity.MODERATE,
            listOf(
                PlannedItem("Warm-up", "10 min: row, air squats, band pull-aparts"),
                PlannedItem("Skill practice", "10 min: light technique work on a lift or a gymnastics move"),
                PlannedItem("Engine", "20 min row, bike or run at an easy, steady pace"),
            ),
            STEADY_NOTE,
        )
    }

    // ── Skill sports ─────────────────────────────────────────────────────────────────────

    /** Practices a week that stay hard; from the next one on they are technique sessions. */
    const val HARD_PRACTICES = 2

    /** True when this climber is ready for hangboard work: experience, an adult, under 50. */
    fun hangboardReady(age: TrainingAge, c: HybridPlanner.CaliInput) = age != TrainingAge.NOVICE && !c.teen && c.band == 0

    fun skill(d: Discipline, i: Int, age: TrainingAge, c: HybridPlanner.CaliInput): PlannedSession {
        val technique = i >= HARD_PRACTICES
        val second = i % 2 == 1
        val prehab = when (d) {
            Discipline.CLIMBING -> when {
                !second -> listOf(
                    PlannedItem("Antagonist push-ups", "3 × 12, balances all that pulling"),
                    PlannedItem("Wrist extensor curls", "2 × 15"),
                )
                hangboardReady(age, c) -> listOf(
                    PlannedItem("Hangboard", "${if (c.late) 6 else 5} × 10 s hangs on a 20 mm edge, 3 min rest. Open hand, stop with 2 to 3 s left"),
                    PlannedItem("Shoulder Y, T, W raises", "2 × 10 each"),
                )
                else -> listOf(
                    PlannedItem("Shoulder Y, T, W raises", "2 × 10 each"),
                    PlannedItem("Silent feet drill", "10 min on easy routes, place each foot without a sound"),
                )
            }
            Discipline.TEAM_SPORTS -> if (!second) {
                listOf(
                    PlannedItem("Nordic curl negatives", "3 × ${if (age == TrainingAge.NOVICE || c.teen) 3 else if (c.late) 6 else 5}, the best-evidenced hamstring-injury prevention"),
                    PlannedItem("Copenhagen plank", "3 × 20 s each side, groin"),
                )
            } else {
                listOf(
                    PlannedItem("Sprints and cuts", "6 × 20 m sprints, then 4 × 5-10-5 shuttles, full rest"),
                    PlannedItem("Single-leg balance", "3 × 30 s each leg, ankles"),
                )
            }
            Discipline.MARTIAL_ARTS -> if (!second) {
                listOf(
                    PlannedItem("Neck isometrics", "4 directions × 15 s"),
                    PlannedItem("Rotational medicine-ball throws", "3 × 8 each side"),
                )
            } else {
                listOf(
                    PlannedItem("Band pull-aparts", "3 × 15, shoulder balance for punching"),
                    PlannedItem("Hip mobility", "5 min: hip circles and deep squat holds"),
                )
            }
            else -> if (!second) {
                listOf(
                    PlannedItem("Band external rotations", "3 × 15, shoulder health"),
                    PlannedItem("Lateral lunges", "3 × 10 each side"),
                )
            } else {
                listOf(
                    PlannedItem("Wrist extensor eccentrics", "3 × 15, slow lowering, protects the elbow"),
                    PlannedItem("Split step and lateral shuffles", "6 × 20 s, full rest"),
                )
            }
        }
        return if (technique) {
            PlannedSession(
                d, "${d.label}, technique", 60, Intensity.MODERATE,
                listOf(PlannedItem("Technique session", "60 min of drills and skill work at an easy effort")) + prehab,
                "From your third practice in a week, sessions are technique at an easier effort, so the hard days stay few.",
            )
        } else {
            PlannedSession(
                d, "${d.label}, practice", 75, Intensity.HARD,
                listOf(PlannedItem("Your session / club training", "60 to 90 min")) + prehab,
                "Your sport comes first; the 10-minute add-on protects what it loads most.",
            )
        }
    }

    // ── Mobility ─────────────────────────────────────────────────────────────────────────

    fun pilates(i: Int, age: TrainingAge, late: Boolean): PlannedSession {
        val novice = age == TrainingAge.NOVICE
        val advanced = age == TrainingAge.ADVANCED
        val a = listOf(
            PlannedItem("The Hundred", "100 arm pumps, legs tabletop"),
            if (novice) PlannedItem("Half roll-back", "8 slow reps") else PlannedItem("Roll-up", "8 slow reps"),
            PlannedItem("Single-leg circles", "6 each direction, each leg"),
            PlannedItem("Single-leg stretch", "10 each side"),
            PlannedItem("Criss-cross", "10 each side"),
            PlannedItem("Swimming", if (late) "3 × 40 s" else "3 × 30 s"),
            PlannedItem("Side-kick series", "10 each leg"),
            if (novice) PlannedItem("Single-leg teaser", "5 each leg") else PlannedItem("Teaser", if (advanced) "8 reps" else "5 reps"),
        )
        val b = listOf(
            PlannedItem("Pelvic curl", "10 slow reps"),
            PlannedItem("Spine stretch forward", "6 reps"),
            PlannedItem("Saw", "6 each side"),
            PlannedItem("Double-leg stretch", "8 reps"),
            PlannedItem(if (novice) "Swan prep" else "Swan", "6 reps"),
            PlannedItem("Side plank", if (advanced || late) "3 × 30 to 45 s each side" else "2 × 20 to 30 s each side"),
            PlannedItem("Leg pull front", "6 reps"),
            PlannedItem("Seal", "8 reps"),
        )
        return PlannedSession(
            Discipline.PILATES, "Pilates, mat ${if (i % 2 == 0) "A" else "B"}", 40, Intensity.EASY,
            if (i % 2 == 0) a else b,
            "Core control and posture, the trunk strength that holds heavy lifts and long runs together.",
        )
    }

    /** The pose that serves the rest of the week best, or null when yoga is the only sport. */
    private fun focus(chosen: Collection<Discipline>): PlannedItem? {
        val hips = setOf(Discipline.RUNNING, Discipline.CYCLING, Discipline.TEAM_SPORTS, Discipline.RACKET)
        val shoulders = setOf(Discipline.CLIMBING, Discipline.SWIMMING, Discipline.MARTIAL_ARTS, Discipline.CALISTHENICS)
        return when {
            chosen.any { it in hips } -> PlannedItem("Wide-leg forward fold", "1 min, hamstrings and calves")
            chosen.any { it in shoulders } -> PlannedItem("Thread the needle", "1 min each side, upper back and shoulders")
            Discipline.GYM in chosen || Discipline.CROSSFIT in chosen || Discipline.HIIT in chosen ->
                PlannedItem("Deep squat hold", "1 min, ankles and hips")
            else -> null
        }
    }

    fun yoga(i: Int, chosen: Collection<Discipline>): PlannedSession {
        val a = listOf(
            PlannedItem("Sun salutation A", "5 rounds"),
            PlannedItem("Warrior II → triangle → side angle", "5 breaths each, both sides"),
            PlannedItem("Low lunge", "1 min each side, hip flexors"),
            PlannedItem("Pigeon", "1 min each side"),
            PlannedItem("Seated forward fold", "1 min"),
            PlannedItem("Supine twist", "1 min each side"),
            PlannedItem("Savasana", "3 min"),
        )
        val b = listOf(
            PlannedItem("Cat and cow", "10 breaths"),
            PlannedItem("Downward dog", "1 min"),
            PlannedItem("Crescent lunge", "5 breaths each side"),
            PlannedItem("Chair pose", "5 breaths × 3"),
            PlannedItem("Tree pose", "30 s each side"),
            PlannedItem("Bridge", "5 breaths × 3"),
            PlannedItem("Happy baby", "1 min"),
        )
        val base = if (i % 2 == 0) a else b
        val extra = focus(chosen)?.takeIf { f -> base.none { it.name == f.name } }
        // The extra pose goes before the last one, so the session still ends lying down.
        val items = if (extra == null) base else base.dropLast(1) + extra + base.last()
        return PlannedSession(
            Discipline.YOGA, "Yoga, flow ${if (i % 2 == 0) "A" else "B"}", 35, Intensity.EASY,
            items,
            if (extra == null) {
                "Mobility and recovery: range you can load in the gym and breath you can use in hard efforts."
            } else {
                "Mobility and recovery, with extra time on what the rest of your week loads most."
            },
        )
    }
}
