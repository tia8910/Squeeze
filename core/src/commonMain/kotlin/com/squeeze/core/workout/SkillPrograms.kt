package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.timer.IntervalPlan

/**
 * Fighting, field and court sports and climbing, built for how the user plays: the style, the
 * position, what holds them back, and whether there is a club behind them or not.
 *
 * On their own, a session is complete: warm-up, the skill of the week, the work, and what keeps
 * the body in one piece. With a club, the club session stays the session, with a theme to bring
 * to it and the add-on the sport and position need. The theme moves on every week. A week with
 * a match is built around it: the match counts as one of the two hard days, and what comes
 * before it stays light.
 */
internal object SkillPrograms {

    private fun level(age: TrainingAge) = when (age) {
        TrainingAge.NOVICE -> 0
        TrainingAge.INTERMEDIATE -> 1
        TrainingAge.ADVANCED -> 2
    }

    /** The [n] sessions of the week, the match first when there is one. */
    fun week(d: Discipline, n: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput): List<PlannedSession> {
        val match = p.matchDay
        val step = c.sports.step(d, c.weekInBlock)
        return (0 until n).map { i ->
            if (match != null && i == 0) return@map match(d, p).copy(day = match)
            val event = c.sports.eventDay(d)
            if (event != null && i == 0) return@map competition(d).copy(day = event)
            val index = if (match != null) i - 1 else i
            // Two hard practices a week, one when a match takes the other place.
            val easier = i >= SportSessions.HARD_PRACTICES || c.deload
            val s = when (d) {
                Discipline.MARTIAL_ARTS -> fight(index, step, p, age, c, easier)
                Discipline.TEAM_SPORTS -> team(index, step, p, age, c, easier)
                Discipline.CLIMBING -> climb(index, step, p, age, c, easier)
                else -> racket(index, step, p, age, c, easier)
            }
            if (c.deload) s.copy(why = "Lighter week: less volume, clean technique. Full training returns next week.") else s
        }
    }

    private fun match(d: Discipline, p: SportProfile) = PlannedSession(
        d, "Match day", if (d == Discipline.TEAM_SPORTS) 90 else 80, Intensity.HARD,
        listOf(
            PlannedItem("Eat", "A carbohydrate meal about 3 hours before, and water through the day"),
            PlannedItem("Warm-up", "15 min: jog, leg swings, side shuffles, then 4 sprints that build to full speed"),
            PlannedItem("Match", matchCue(d, p)),
            PlannedItem("After", "5 min walk, then a meal with protein within 2 hours"),
        ),
        "The hardest session of your week. The days around it are planned to leave you fresh for it.",
    )

    private fun competition(d: Discipline) = PlannedSession(
        d, "Competition day", 60, Intensity.HARD,
        listOf(
            PlannedItem("Eat", "Foods you know, about 3 hours before, and water through the day"),
            PlannedItem("Warm-up", "15 min: get a light sweat, then 2 rounds of your theme at rising speed"),
            PlannedItem("Compete", "Do the first thing you planned. The rest follows from it"),
            PlannedItem("After", "Walk, eat, and write down one thing that worked"),
        ),
        "This is what the weeks were for. Nothing new today.",
    )

    private fun matchCue(d: Discipline, p: SportProfile): String = when {
        d == Discipline.RACKET -> "Between points: turn away, one slow breath, choose the next serve or return"
        p["position"] == "KEEPER" -> "Set your feet before every shot. Talk to your defense early"
        p["position"] in setOf("DEFENDER", "LIBERO") -> "Look over your shoulder before the ball comes, not after"
        p["position"] in setOf("FORWARD", "WING", "HITTER") -> "Sprint fully, then walk. Quality runs beat constant jogging"
        p["position"] in setOf("MIDFIELD", "GUARD", "SETTER", "BACK") -> "Look before you receive. Know the next pass early"
        else -> "Go hard when it counts, and recover on purpose in between"
    }

    // ── Fighting ─────────────────────────────────────────────────────────────────────────

    /** A theme a week: what it is called, and what to work on in the rounds. */
    private val THEMES: Map<String, List<Pair<String, String>>> = mapOf(
        "BOXING" to listOf(
            "Jab and stance" to "single and double jab, hand back to your chin every time",
            "Straight punches" to "jab, cross. Then jab, cross, step out to the side",
            "Hooks" to "jab, cross, lead hook. Turn the hip, elbow level with the fist",
            "Slip and answer" to "slip outside the jab, cross back. Then slip, cross, hook",
            "Body and head" to "jab high, cross to the body, hook high. Bend the knees, not the back",
            "Angles" to "jab, cross, pivot on the lead foot, cross again",
            "Uppercuts up close" to "short uppercut, hook, cross, then step out behind a jab",
            "Counters" to "let the first punch go by, then answer with two and leave",
        ),
        "KICK" to listOf(
            "Stance and teep" to "jab, front kick to hold the distance. Foot back under you fast",
            "Low kick" to "jab, cross, rear low kick. Turn the hip through",
            "Check and answer" to "lift the shin to check, then cross and low kick",
            "Body kick" to "jab, hook, rear body kick. Hand swings down as the hip opens",
            "Knees" to "jab, cross, step in, straight knee. Pull the elbows down",
            "Switch kick" to "cross, switch, lead body kick",
            "Mix the levels" to "low kick, cross, body kick. Change height every time",
            "Counters" to "lean back from the kick, then low kick on the way in",
        ),
        "GRAPPLING" to listOf(
            "Base and hips" to "shrimps, bridges and technical stand-ups, 10 each side, slow and exact",
            "Escapes" to "bridge and roll, then elbow and knee escape, from the bottom position",
            "Guard or hold" to "keep your knees and elbows connected, turn your hips to face the pressure",
            "Entries" to "level change, step in deep, head up. No reaching with straight arms",
            "Passing and pinning" to "win the hips first, then the shoulders, then settle your weight",
            "Back control" to "chest to back, seat belt grip, follow the hips",
            "Finishes" to "position, then control, then the finish. Slow hands",
            "Chains" to "one attack that sets up a second one when it is defended",
        ),
        "MMA" to listOf(
            "Stance and distance" to "jab, sprawl, back to stance. Hips low, hands home",
            "Hands to entry" to "jab, cross, level change, step in",
            "Kicks without falling" to "low kick, then hands. Always land in stance",
            "Get up" to "technical stand-up against a wall, then circle away",
            "Clinch" to "pummel for inside position, knee, then break and leave",
            "Ground strikes and base" to "posture, short strikes, knees wide",
            "Counter the entry" to "sprawl, hip pressure, go behind",
            "Everything together" to "strike, clinch, take down, stand up. One flowing round",
        ),
        "POINT" to listOf(
            "Stance and bounce" to "light on both feet, in and out, reverse punch",
            "Front leg" to "lead leg side kick, knee up first, back to stance",
            "Roundhouse" to "lead and rear roundhouse, pivot the standing foot fully",
            "Blitz" to "two fast steps and three hand strikes in a straight line",
            "Counter" to "step back, reverse punch as they arrive",
            "Double kicks" to "low then high without putting the foot down",
            "Angles" to "side step, then kick from the new line",
            "Forms and balance" to "one form slowly, then at full speed. Hold each kick 2 seconds",
        ),
    )

    fun theme(style: String, step: Int, age: TrainingAge): Pair<String, String> {
        val list = THEMES[style] ?: THEMES.getValue("BOXING")
        // A newer fighter goes round the first five; the rest wait for a base.
        val span = if (age == TrainingAge.NOVICE) 5 else list.size
        return list[(step + if (age == TrainingAge.ADVANCED) 3 else 0).mod(span)]
    }

    private fun fight(i: Int, step: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput, easier: Boolean): PlannedSession {
        val d = Discipline.MARTIAL_ARTS
        val style = p["style"] ?: "BOXING"
        // The second session of the week goes back over last week's theme, so it stays learned.
        val review = i % 2 == 1 && step > 0
        val (name, cue) = theme(style, if (review) step - 1 else step, age)
        val left = c.sports.weeksLeft(d)
        val near = left != null && left <= 1
        val grappling = style == "GRAPPLING"
        val a = level(age)
        // Two-minute rounds until there is a base, and from 50.
        val work = if (a == 0 || c.band > 0 || style == "POINT") 120 else 180
        val rounds = (listOf(4, 6, 8)[a] + (if (c.late) 1 else 0) - (if (easier) 2 else 0) - (if (near) 2 else 0) - c.band).coerceIn(3, 9)
        val event = c.sports.eventDay(d)
        val guard = when (style) {
            "BOXING" -> listOf(PlannedItem("Band pull-aparts", "3 × 15, shoulder balance for punching"), PlannedItem("Neck holds", "4 directions × 15 s"))
            "GRAPPLING" -> listOf(PlannedItem("Neck holds", "4 directions × 20 s"), PlannedItem("Hip mobility", "5 min: hip circles and deep squat holds"))
            "MMA" -> listOf(PlannedItem("Neck holds", "4 directions × 20 s"), PlannedItem("Hip mobility", "5 min: hip circles and deep squat holds"))
            else -> listOf(PlannedItem("Hip mobility", "5 min: leg swings, hip circles, deep squat holds"), PlannedItem("Single-leg balance", "3 × 30 s each leg, knee slightly bent"))
        }
        val why = when {
            event != null -> "Competition week. Sharp and short: you cannot get fitter now, only tired."
            near -> "One week out: fewer rounds at full speed."
            easier -> "From your third hard day in a week, sessions are technique at an easier effort."
            review -> "Back to last week's theme, ${name.lowercase()}. What you repeat is what you keep."
            else -> "This week's theme is ${name.lowercase()}. One thing a week, until it happens without thinking."
        }
        val intensity = if (easier || event != null) Intensity.MODERATE else Intensity.HARD
        val label = if (easier) "technique" else name.lowercase()
        if (p["place"] != "SOLO") {
            return PlannedSession(
                d, "${styleLabel(style)}, $label", if (easier) 60 else 75, intensity,
                listOf(
                    PlannedItem("Club session", if (easier) "60 min of drills at an easy effort" else "60 to 90 min"),
                    PlannedItem("Bring this theme", "$name: $cue"),
                    PlannedItem(if (easier) "Light rounds" else "In sparring", if (easier) "Flow at half speed. The aim is clean, not winning" else "Try the theme three times in every round, even when it fails. Control beats force"),
                ) + if (i % 2 == 0) guard else guard.reversed() + PlannedItem("Hollow body hold", "3 × 20 to 30 s, a trunk that passes power on"),
                why,
            )
        }
        val main = if (grappling) {
            listOf(
                PlannedItem("Movement", "2 rounds: shrimps, bridges, sprawls and shots without a partner"),
                PlannedItem("Theme: $name", "$rounds rounds of ${work / 60} min, 1 min rest: $cue"),
                if (i % 2 == 0) PlannedItem("Grip and pull", "3 × 8 towel rows, then 3 × 20 s towel hangs") else PlannedItem("Sprawl and stand", "${4 + a} × 20 s fast, 40 s rest"),
            )
        } else {
            listOf(
                PlannedItem("Shadow", "2 rounds of ${work / 60} min in front of a mirror, half speed: $cue"),
                PlannedItem("Theme: $name", "$rounds rounds of ${work / 60} min, 1 min rest, on a bag or in the air. $cue"),
                if (i % 2 == 0) PlannedItem("Footwork", "3 × 2 min: in, out, left, right. Feet stay apart") else PlannedItem("Fast finish", "${3 + a} × 20 s as fast as you can, 40 s rest"),
            )
        }
        return PlannedSession(
            d, "${styleLabel(style)}, $label", 20 + (rounds + 2) * (work / 60 + 1) + 5, intensity,
            listOf(PlannedItem("Warm-up", if (grappling) "8 min: jog, hip circles, rolls over each shoulder" else "8 min: skipping rope or light bouncing, shoulders, hips")) + main + guard,
            why, timer = IntervalPlan(work, 60, rounds),
        )
    }

    private fun styleLabel(style: String) = when (style) {
        "KICK" -> "Kickboxing"; "GRAPPLING" -> "Grappling"; "MMA" -> "MMA"; "POINT" -> "Karate and taekwondo"; else -> "Boxing"
    }

    // ── Team sports ──────────────────────────────────────────────────────────────────────

    /** The skill work of a position: with the ball, and the runs it lives on. */
    private fun position(game: String, pos: String?): Pair<PlannedItem, PlannedItem> = when (game) {
        "BASKETBALL" -> when (pos) {
            "BIG" -> PlannedItem("Around the rim", "5 × 1 min: drop step, up and under, both hands") to PlannedItem("Rim to rim", "8 runs the length of the court, 45 s rest. First three steps count")
            "WING" -> PlannedItem("Catch and shoot", "50 shots from 5 spots, feet set before the ball") to PlannedItem("Close out and recover", "8 × sprint, short choppy steps, slide 3 m each way")
            else -> PlannedItem("Ball handling", "6 × 40 s: crossover, between, behind, eyes up") to PlannedItem("Change of pace", "8 × slow, explode past the cone, finish")
        }
        "HANDBALL" -> when (pos) {
            "KEEPER" -> PlannedItem("Reactions", "6 × 30 s: low, high, low saves against a wall ball") to PlannedItem("Side steps", "8 × post to post and back, full rest")
            "PIVOT" -> PlannedItem("Turn and shoot", "5 × 6 turns each side, one step, low center") to PlannedItem("Hold your place", "5 × 20 s pushing against a partner or wall, hips low")
            "WING" -> PlannedItem("Jump shot from the angle", "5 × 6, land on one foot under control") to PlannedItem("Fast break", "8 × 30 m sprints, 60 s rest")
            else -> PlannedItem("Three-step shot", "6 × 5: plant, hip, shoulder, arm, in that order") to PlannedItem("Feint and go", "8 × feint, two fast steps, stop")
        }
        "VOLLEYBALL" -> when (pos) {
            "SETTER" -> PlannedItem("Setting", "6 × 20 sets to a target on the wall, hands above the forehead") to PlannedItem("Get under it", "8 × sprint 4 m, stop, set position")
            "LIBERO" -> PlannedItem("Passing", "6 × 15 passes off a wall, platform still") to PlannedItem("Low movement", "8 × 10 s shuffle and dig, full rest")
            else -> PlannedItem("Approach", "4 × 5 approaches: slow, fast, jump. Land on two feet") to PlannedItem("Transition", "8 × block step, open, approach. 45 s rest")
        }
        else -> when (pos) {
            "KEEPER" -> PlannedItem("Handling and dives", "6 × 8: catches, low dives each side, up fast") to PlannedItem("Off your line", "8 × 8 m sprint, set your feet, 45 s rest")
            "DEFENDER" -> PlannedItem("Long and short passing", "5 min against a wall, then 20 long balls to a target") to PlannedItem("Turn and run", "8 × 5 m backward, turn, 15 m sprint. Turn to both sides")
            "MIDFIELD" -> PlannedItem("Receive on the half turn", "6 × 1 min: look over your shoulder, first touch forward, pass") to PlannedItem("Box to box", "6 × 60 m out and back, 60 s rest")
            "FORWARD" -> PlannedItem("Finishing", "30 shots: first touch out of your feet, low to the far corner") to PlannedItem("Curved runs", "8 × 20 m bending run to a finish, walk back")
            else -> PlannedItem("First touch", "6 × 1 min against a wall, both feet") to PlannedItem("Repeat runs", "8 × 30 m, 40 s rest")
        }
    }

    private fun protect(game: String, i: Int, age: TrainingAge, c: HybridPlanner.CaliInput): List<PlannedItem> {
        val gentle = age == TrainingAge.NOVICE || c.teen || c.band > 0
        return when (game) {
            "BASKETBALL", "VOLLEYBALL" -> if (i % 2 == 0) {
                listOf(PlannedItem("Wall sit", "4 × 30 to 40 s, quiets jumper's knee"), PlannedItem("Calf raises", "3 × 12 slow, straight knee then bent"))
            } else {
                listOf(PlannedItem("Landing practice", "3 × 5: land softly, knees over toes, hold 2 s"), PlannedItem("Single-leg balance", "3 × 30 s each leg, ankles"))
            }
            "HANDBALL" -> if (i % 2 == 0) {
                listOf(PlannedItem("Band external rotations", "3 × 15, for a throwing shoulder"), PlannedItem("Nordic curl negatives", "3 × ${if (gentle) 3 else 5}, protects your hamstrings"))
            } else {
                listOf(PlannedItem("Push-ups with a reach", "3 × 10, shoulder blades that move well"), PlannedItem("Single-leg balance", "3 × 30 s each leg, ankles"))
            }
            else -> if (i % 2 == 0) {
                listOf(PlannedItem("Nordic curl negatives", "3 × ${if (gentle) 3 else if (c.late) 6 else 5}, protects your hamstrings"), PlannedItem("Copenhagen plank", "3 × 20 s each side, groin"))
            } else {
                listOf(PlannedItem("Single-leg balance", "3 × 30 s each leg, ankles"), PlannedItem("Side plank", "2 × 30 s each side"))
            }
        }
    }

    private fun team(i: Int, step: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput, easier: Boolean): PlannedSession {
        val d = Discipline.TEAM_SPORTS
        val game = p["game"] ?: "FOOTBALL"
        val a = level(age)
        val g = minOf(step / 2, 3)
        val (ball, runs) = position(game, p["position"])
        val speed = i % 2 == 0
        val where = SportSetup.label(d, p, "position") ?: SportSetup.label(d, p, "game") ?: "Team sport"
        val sprints = PlannedItem("Sprints and cuts", "${5 + a + g} × 20 m sprints, then ${3 + minOf(a, 1)} × 5-10-5 shuttles, full rest")
        val reps = 2 + minOf(a, 1) + if (g > 1) 1 else 0
        val engine = PlannedItem("Match engine", "$reps × 4 min: 15 s fast, 15 s easy. 2 min rest between")
        val primer = p.matchDay != null
        val why = when {
            easier && primer -> "Your match is the priority, so this one stays light: touch, rhythm and a few quick steps."
            easier -> "From your third practice in a week, sessions are technique at an easier effort."
            speed -> "Speed first, while you are fresh. Most deciding moments in a match are won in the first five meters."
            else -> "Matches are won late by the legs that still repeat a sprint. This trains exactly that."
        }
        val title = if (easier) "$where, technique" else if (speed) "$where, speed" else "$where, engine"
        if (p["place"] != "SOLO") {
            return PlannedSession(
                d, title, if (easier) 60 else 75, if (easier) Intensity.MODERATE else Intensity.HARD,
                listOf(
                    PlannedItem("Club session", if (easier) "60 min, or on your own: easy ball work" else "60 to 90 min"),
                    // Speed work before a club session, while fresh; the engine is trained by the session itself.
                    if (speed && !easier) PlannedItem("Before it starts", "${3 + g} × 20 m at full speed, full rest, after the warm-up") else ball,
                ) + (if (!easier) listOf(runs) else emptyList()) + protect(game, i, age, c),
                why,
            )
        }
        return PlannedSession(
            d, title, if (easier) 45 else 60 + 5 * minOf(a, 1), if (easier) Intensity.MODERATE else Intensity.HARD,
            listOfNotNull(
                PlannedItem("Warm-up", "12 min: jog, side shuffles, lunges with a turn, single-leg hops, 3 runs that build up"),
                ball,
                when { easier -> PlannedItem("Easy small runs", "4 × 20 m at three quarters speed, walk back"); speed -> sprints; else -> engine },
                runs.takeIf { !easier },
            ) + protect(game, i, age, c),
            why, timer = if (!speed && !easier) IntervalPlan(15, 15, 8 * reps) else null,
        )
    }

    // ── Climbing ─────────────────────────────────────────────────────────────────────────

    private fun climb(i: Int, step: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput, easier: Boolean): PlannedSession {
        val d = Discipline.CLIMBING
        val rope = p["style"] == "ROPE"
        val a = level(age)
        val g = minOf(step / 2, 3)
        val need = p["need"]
        // The need leads the week; every second session trains the other side of climbing.
        val kind = when {
            easier -> "TECHNIQUE"
            i % 2 == 0 -> need ?: if (rope) "STAMINA" else "STRENGTH"
            else -> if (need == "STRENGTH") "STAMINA" else if (need == "TECHNIQUE" || need == "HEAD") (if (rope) "STAMINA" else "STRENGTH") else "STRENGTH"
        }
        val boards = SportSessions.hangboardReady(age, c)
        val main = when (kind) {
            "STRENGTH" -> listOfNotNull(
                PlannedItem(if (rope) "Hard moves" else "Limit boulders", "${4 + a + minOf(g, 1)} problems at your limit, 3 to 4 tries each. Rest 3 min between tries"),
                PlannedItem("Hangboard", "${if (c.late) 6 else 5} × 10 s hangs on a 20 mm edge, 3 min rest. Open hand, stop with 2 to 3 s left").takeIf { boards },
                PlannedItem("Steep and easy", "3 × 6 moves on big holds, body tight, feet on").takeIf { !boards },
                PlannedItem("Pull and hold", if (a == 0) "3 × 6 slow rows" else "3 × 5 pull-ups, hold the top 2 s"),
            )
            "STAMINA" -> if (rope) {
                listOf(
                    PlannedItem("Time on the wall", "${2 + minOf(g, 2)} × ${10 + 2 * a} min nonstop on easy ground, ${8 - minOf(g, 2)} min rest. Lightly pumped, still in control"),
                    PlannedItem("Laps", "${2 + minOf(a, 1)} × one route twice, two grades under your best, 5 min rest"),
                )
            } else {
                listOf(
                    PlannedItem("Four by four", "${3 + minOf(g, 1)} rounds: 4 easy boulders in a row, 4 min rest. Three grades under your best"),
                    PlannedItem("Shake out", "On the last hold of each one, shake each arm for 10 s"),
                )
            }
            "HEAD" -> listOf(
                PlannedItem(if (rope) "Fall practice" else "Down climb and drop", if (rope) "10 small falls with a partner you trust: first at the clip, then a little higher only while it feels calm" else "10 drops from low, bend and roll. Then one move higher only while it feels calm"),
                PlannedItem("Commit", "5 problems two grades under your best. Decide on the ground, breathe out, go"),
                PlannedItem("One hard one", "3 tries at something that scares you a little. Trying counts"),
            )
            else -> listOf(
                PlannedItem("Silent feet drill", "10 min on easy routes, place each foot without a sound"),
                PlannedItem(listOf("Straight arms", "Hips to the wall", "Look, place, trust")[step % 3], listOf("6 easy problems. Hang from the skeleton, push with the legs", "6 easy problems. Turn a hip in on every reach", "6 easy problems. Look at the foothold until the foot is on it")[step % 3]),
                PlannedItem("Repeat perfectly", "4 problems you know, three times each, smoother every time"),
            )
        }
        val prehab = if (i % 2 == 0) {
            listOf(PlannedItem("Push-ups", "3 × 12, to balance the pulling"), PlannedItem("Wrist extensor curls", "2 × 15"))
        } else {
            listOf(PlannedItem("Shoulder Y, T, W raises", "2 × 10 each"))
        }
        val label = when (kind) { "STRENGTH" -> "strength"; "STAMINA" -> "stamina"; "HEAD" -> "confidence"; else -> "technique" }
        return PlannedSession(
            d, "${if (rope) "Rope climbing" else "Bouldering"}, $label", if (easier) 60 else 80, if (easier) Intensity.MODERATE else Intensity.HARD,
            listOf(PlannedItem("Warm-up", "15 min: pulse up, shoulders and fingers, then 5 easy problems that get a little harder")) + main + prehab,
            when (kind) {
                "STRENGTH" -> "Few hard tries with long rests. Fresh fingers learn to pull harder, tired ones only get sore."
                "STAMINA" -> "Your forearms learn to recover while you are still climbing."
                "HEAD" -> "Fear is trained like strength: small steps, often, and always in control."
                else -> "Climb below your limit and climb it beautifully. This is what makes hard grades feel easier."
            },
        )
    }

    // ── Racket ───────────────────────────────────────────────────────────────────────────

    private fun racket(i: Int, step: Int, p: SportProfile, age: TrainingAge, c: HybridPlanner.CaliInput, easier: Boolean): PlannedSession {
        val d = Discipline.RACKET
        val game = p["game"] ?: "TENNIS"
        val need = p["need"] ?: "SPEED"
        val a = level(age)
        val g = minOf(step / 2, 3)
        val stroke = when (game) {
            "PADEL" -> listOf("Bandeja" to "4 × 10: side on, contact in front, land the ball deep near the side wall", "Off the back wall" to "4 × 10: let it come, low knees, lift it back slowly", "Volley at the net" to "4 × 12: short swing, racket up, step in", "Lob" to "4 × 10 deep lobs, then take the net")
            "SQUASH" -> listOf("Length" to "4 × 20 straight drives that die in the back corner", "Volley" to "4 × 15 straight volleys, racket up early", "Drop" to "4 × 10 drops, soft hands, then back to the T", "Boast and recover" to "4 × 10 boasts, back to the T each time")
            "BADMINTON" -> listOf("Clear" to "4 × 12 high clears from the back line, elbow leads", "Net shot" to "4 × 12 tight net shots, lunge and push back", "Smash" to "4 × 8 smashes, contact high in front", "Drop" to "4 × 12 drops that look like clears")
            else -> listOf("Serve" to "40 serves: 20 to each side, same toss every time. Second serves too", "Forehand" to "5 × 15 cross court, then 15 down the line", "Return" to "4 × 10 returns, split step as they hit", "Backhand" to "5 × 15 cross court, finish high")
        }[(2 * step + i) % 4]
        val court = PlannedItem("Court speed", "${6 + a + g} × 15 s: split step, two sides, back to the middle. 45 s rest")
        val block = when (need) {
            "POWER" -> PlannedItem("Swing fast", "4 × 6 each side: rotational throws, or shadow swings at full speed. Full rest")
            "CONTROL" -> PlannedItem("Ten in a row", "Ten clean ${if (game == "TENNIS") "balls past the service line" else "balls to a target"}. A miss starts the count again. 15 min")
            "STAMINA" -> PlannedItem("Long rallies", "${4 + minOf(g, 2)} × 3 min of steady moving and hitting, 1 min rest")
            else -> PlannedItem("First step", "${8 + g} × react to a drop or a call, 3 fast steps, full rest")
        }
        val guard = if (i % 2 == 0) {
            listOf(PlannedItem("Band external rotations", "3 × 15, shoulder health"), PlannedItem("Lateral lunges", "3 × 10 each side"))
        } else {
            listOf(PlannedItem("Slow wrist curls (lowering)", "3 × 15, looks after your elbow"), PlannedItem("Calf raises", "3 × 12 slow"))
        }
        val solo = p["place"] == "SOLO"
        val name = SportSetup.label(d, p, "game") ?: "Racket"
        val timed = !easier && need == "STAMINA"
        return PlannedSession(
            d, "$name, ${if (easier) "technique" else stroke.first.lowercase()}", if (easier) 60 else 75, if (easier) Intensity.MODERATE else Intensity.HARD,
            listOfNotNull(
                PlannedItem("Warm-up", "10 min: skipping or jog, arm circles, side shuffles, easy hitting"),
                PlannedItem("Club session", if (easier) "60 min of drills at an easy effort" else "60 to 90 min").takeIf { !solo },
                PlannedItem(stroke.first, stroke.second + if (solo) ". Alone: a wall, a basket of balls or shadow swings" else ""),
                block.takeIf { !easier },
                court.takeIf { !easier && (solo || i % 2 == 1) && need != "STAMINA" },
            ) + guard,
            when {
                easier && p.matchDay != null -> "Your match is the priority, so this one stays light."
                easier -> "From your third practice in a week, sessions are technique at an easier effort."
                else -> "One stroke at a time, then what you asked for: ${SportSetup.label(d, p, "need")?.lowercase() ?: "speed around the court"}."
            },
            timer = if (timed) IntervalPlan(180, 60, 4 + minOf(g, 2)) else null,
        )
    }
}
