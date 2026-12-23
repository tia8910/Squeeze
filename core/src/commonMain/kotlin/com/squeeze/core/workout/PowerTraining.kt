package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.MuscleGroup
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Explosive power in every week, the way a strength and power coach doses it.
 *
 * **Where.** A short block early in the session, after the warm-up and before anything heavy or
 * tiring: a few fast reps, full rest, and the set stops when the speed drops. Leg days take the
 * jumps, upper days the throws and fast pushes and pulls, and the other sports get a short block
 * shaped for them. Long runs and quality sessions only get a small, easy primer when nothing
 * else in the week can carry it.
 *
 * **How much.** Foot contacts per full jump block: about 40 to 60 for a novice, 60 to 100 for
 * an intermediate and 100 to 140 for an advanced athlete, rising through a block. A lighter week
 * halves it, from 50 it is about 40% less, and short blocks in other sports carry less.
 *
 * **What.** Novices learn to land first: snap downs, pogo hops, low box jumps stepping down,
 * med-ball throws and swings. Intermediates add countermovement and broad jumps, bounds, lateral
 * bounds, rotational throws, light jump squats, push press and clap push-ups. Advanced athletes
 * add low depth jumps, single-leg bounds and the hang power clean or high pull. The user's sports
 * shape the picks: bounds and lateral work for running, team and racket sports, rotational throws
 * and clap push-ups for fighters, upper body power without a campus board for climbers (explosive
 * pull-ups for the advanced only), overhead throws and pool jump outs for swimmers, short sprints
 * and jumps for cyclists, fast push and pull progressions for calisthenics, and a gentle primer
 * for yoga and Pilates.
 *
 * **Safety.** Teens get only low, technique-first jumps and throws: no depth jumps and nothing
 * loaded. From 50 the volume comes down and the hardest jumps stay out; from 65 power is low
 * impact only (fast sit-to-stands, fast step-ups, throws). A high-intensity jump on an otherwise
 * easy day uses one of the week's hard days, or is swapped for an easier one when none is left.
 */
internal object PowerTraining {

    /** One power drill. [contacts] counts foot contacts per rep, per side for [side] drills. */
    data class Drill(
        val name: String,
        val contacts: Int,
        val sets: IntRange,
        val reps: IntRange,
        val restSeconds: Int,
        val cue: String,
        val side: String? = null,
        val high: Boolean = false,
        val loaded: Boolean = false,
        val unit: String = "",
    ) {
        val perRep: Int get() = contacts * if (side != null) 2 else 1
    }

    // ── Lower body ───────────────────────────────────────────────────────────────────────
    val SNAP_DOWN = Drill("Snap down", 1, 2..5, 3..6, 60, "drop fast, land quiet and balanced")
    val POGO = Drill("Pogo hops", 1, 2..4, 6..20, 60, "quick and springy, stiff ankles")
    val BOX_JUMP = Drill("Box jump", 1, 2..5, 3..6, 60, "low box, step down")
    val BALANCE_JUMP = Drill("Squat jump to balance", 1, 2..5, 3..6, 60, "small jump, land softly and hold 2 s")
    val CMJ = Drill("Countermovement jump", 1, 2..6, 3..5, 90, "jump tall, land soft")
    val BROAD = Drill("Broad jump", 1, 2..6, 3..5, 90, "stick each landing")
    val BOUNDS = Drill("Bounds", 1, 2..6, 4..12, 90, "long and springy, walk back")
    val LATERAL = Drill("Lateral bound", 1, 2..6, 3..5, 90, "stick each landing", side = "each side")
    val JUMP_SQUAT = Drill("Jump squat (light)", 1, 2..4, 3..5, 120, "light dumbbells, jump fast", loaded = true)
    val DEPTH = Drill("Depth jump", 1, 2..5, 3..5, 120, "step off a box about 30 cm high, jump straight up", high = true)
    val SL_BOUNDS = Drill("Single-leg bounds", 1, 2..4, 3..6, 120, "quick and tall", side = "each leg", high = true)

    // ── Upper body and whole body ────────────────────────────────────────────────────────
    val CHEST_THROW = Drill("Med-ball chest throw", 0, 2..4, 4..6, 60, "throw hard into a wall")
    val OVERHEAD_THROW = Drill("Med-ball overhead throw", 0, 2..4, 4..6, 60, "throw hard, reach long")
    val ROTATIONAL_THROW = Drill("Med-ball rotational throw", 0, 2..4, 4..6, 60, "turn from the hips", side = "each side")
    val KB_SWING = Drill("Kettlebell swing", 0, 2..4, 6..10, 90, "snap the hips, a kettlebell or one dumbbell", loaded = true)
    val PUSH_PRESS = Drill("Push press", 0, 3..4, 3..3, 120, "dip and drive, moderate weight", loaded = true)
    val CLAP = Drill("Clap push-up", 0, 2..4, 3..5, 90, "push hard, land soft")
    val INCLINE = Drill("Explosive incline push-up", 0, 2..4, 4..6, 60, "hands on a bench, push away fast")
    val ROW = Drill("Explosive Australian row", 0, 2..4, 4..6, 60, "pull fast, lower slow")
    val PULL = Drill("Explosive pull-up", 0, 3..4, 2..4, 120, "pull fast to chest height, lower slow")
    val CLEAN = Drill("Hang power clean", 0, 3..5, 2..3, 120, "light to moderate bar, fast elbows", loaded = true)
    val HIGH_PULL = Drill("Dumbbell high pull", 0, 3..4, 3..5, 90, "drive with the legs, pull high", loaded = true)
    val PUNCHES = Drill("Power punches", 0, 3..4, 5..8, 60, "fast, turn from the hips", side = "each side")
    val STREAMLINE = Drill("Squat jump to streamline", 1, 2..4, 3..5, 60, "arms overhead, land soft")
    val JUMP_OUTS = Drill("Pool jump outs", 0, 3..4, 3..4, 60, "hands on the deck, push up and out fast")
    val BIKE_SPRINT = Drill("Standing start sprints", 0, 4..6, 8..8, 180, "from slow rolling, full recovery", unit = " s")

    // ── Low impact, from 65 ──────────────────────────────────────────────────────────────
    val SIT_STAND = Drill("Fast sit-to-stand", 0, 2..3, 5..6, 60, "stand up fast, sit down slow")
    val STEP_UP = Drill("Fast step-up", 0, 2..3, 4..6, 60, "drive up fast, step down slow", side = "each leg")
    val WALL_PUSH = Drill("Explosive wall push-off", 0, 2..3, 5..6, 60, "push away fast, catch softly")

    private val ALL = listOf(
        SNAP_DOWN, POGO, BOX_JUMP, BALANCE_JUMP, CMJ, BROAD, BOUNDS, LATERAL, JUMP_SQUAT, DEPTH, SL_BOUNDS,
        CHEST_THROW, OVERHEAD_THROW, ROTATIONAL_THROW, KB_SWING, PUSH_PRESS, CLAP, INCLINE, ROW, PULL, CLEAN,
        HIGH_PULL, PUNCHES, STREAMLINE, JUMP_OUTS, BIKE_SPRINT, SIT_STAND, STEP_UP, WALL_PUSH,
    )
    private val BY_NAME = ALL.associateBy { it.name }

    /** Every drill name the planner can use, for demo images. */
    val NAMES: Set<String> get() = BY_NAME.keys

    /** The drills allowed from 65. */
    val LOW_IMPACT: Set<String> = setOf(CHEST_THROW, OVERHEAD_THROW, SIT_STAND, STEP_UP, WALL_PUSH).map { it.name }.toSet()

    fun drill(item: PlannedItem): Drill? = BY_NAME[item.name]

    fun isPower(item: PlannedItem): Boolean = item.name in BY_NAME

    /** A high-intensity jump: depth jumps and single-leg bounds. */
    fun isHigh(item: PlannedItem): Boolean = drill(item)?.high == true

    /** The session has high-intensity jumps. */
    fun heavy(s: PlannedSession): Boolean = s.items.any(::isHigh)

    /** Foot contacts of one planned drill, read from its "sets × reps" card. */
    fun contacts(item: PlannedItem): Int {
        val d = drill(item) ?: return 0
        if (d.perRep == 0) return 0
        val m = Regex("""^(\d+) × (\d+)""").find(item.detail) ?: return 0
        return m.groupValues[1].toInt() * m.groupValues[2].toInt() * d.perRep
    }

    fun contacts(s: PlannedSession): Int = s.items.sumOf(::contacts)

    fun contacts(week: HybridWeek): Int = week.days.sumOf { d -> d.sessions.sumOf(::contacts) }

    // ── Dosing ───────────────────────────────────────────────────────────────────────────

    enum class Tier { SENIOR, NOVICE, INTERMEDIATE, ADVANCED }

    fun tier(age: TrainingAge, teen: Boolean, band: Int): Tier = when {
        band >= 2 -> Tier.SENIOR
        teen || age == TrainingAge.NOVICE -> Tier.NOVICE
        band == 1 || age == TrainingAge.INTERMEDIATE -> Tier.INTERMEDIATE
        else -> Tier.ADVANCED
    }

    /** Foot contacts a full jump block is planned within, by tier. */
    fun range(tier: Tier): IntRange = when (tier) {
        Tier.SENIOR -> 0..0
        Tier.NOVICE -> 40..60
        Tier.INTERMEDIATE -> 60..100
        Tier.ADVANCED -> 100..140
    }

    /** Everything about the user that shapes the week's power work. */
    data class Ctx(
        val tier: Tier,
        val teen: Boolean,
        val band: Int,
        val deload: Boolean,
        /** Building weeks done in this block, 0 to 1; 0 when the week is unknown, like week 1. */
        val progress: Double,
        val equipment: Set<Equipment>,
        val chosen: Collection<Discipline>,
    ) {
        val gymKit: Boolean get() = Equipment.MACHINE in equipment || Equipment.CABLE in equipment
        val dumbbell: Boolean get() = Equipment.DUMBBELL in equipment
        val barbell: Boolean get() = Equipment.BARBELL in equipment
        val loadOk: Boolean get() = !teen && band == 0 && !deload
        val reactive: Boolean get() = chosen.any { it == Discipline.RUNNING || it == Discipline.TEAM_SPORTS || it == Discipline.RACKET }
        val combat: Boolean get() = Discipline.MARTIAL_ARTS in chosen
        val climb: Boolean get() = Discipline.CLIMBING in chosen
        val swim: Boolean get() = Discipline.SWIMMING in chosen
        val novice: Boolean get() = tier == Tier.NOVICE
    }

    /** Foot contacts for a full jump block this week. */
    fun fullTarget(c: Ctx): Int {
        val r = range(c.tier)
        if (r.last == 0) return 0
        val base = if (c.deload) r.first * 0.5 else r.first + (r.last - r.first) * 0.75 * c.progress
        return (base * if (c.band == 1) 0.6 else 1.0).roundToInt()
    }

    /** Sets and reps nearest [share] contacts for [d]; the fewest it allows when [share] is small. */
    private fun dose(d: Drill, share: Int): Pair<Int, Int> {
        var best = d.sets.first to d.reps.first
        var diff = Int.MAX_VALUE
        for (s in d.sets) for (r in d.reps) {
            val x = abs(s * r * d.perRep - share)
            if (x < diff) {
                diff = x
                best = s to r
            }
        }
        return best
    }

    /** The plain dose for a drill without contacts, or with few. */
    private fun plain(d: Drill, c: Ctx): Pair<Int, Int> {
        val easy = c.deload || c.novice || c.tier == Tier.SENIOR
        val sets = if (easy) d.sets.first.coerceAtLeast(2) else (d.sets.first + d.sets.last + 1) / 2
        val reps = (d.reps.first + d.reps.last) / 2
        return sets to reps
    }

    private fun rest(sec: Int) = if (sec % 60 == 0) "rest ${sec / 60} min" else "rest $sec s"

    private fun item(d: Drill, sets: Int, reps: Int, first: Boolean): PlannedItem {
        val side = d.side?.let { " $it" } ?: ""
        val stop = if (first) " · stop when you slow down" else ""
        return PlannedItem(d.name, "$sets × $reps${d.unit}$side · ${rest(d.restSeconds)} · ${d.cue}$stop")
    }

    /** Jumps sharing [target] contacts, in order; a later drill takes up what an earlier one could not. */
    private fun jumps(drills: List<Drill>, target: Int): List<Triple<Drill, Int, Int>> {
        var left = target
        return drills.mapIndexed { i, d ->
            val share = if (i == drills.lastIndex) left else left / (drills.size - i)
            val (s, r) = dose(d, share)
            left -= s * r * d.perRep
            Triple(d, s, r)
        }
    }

    // ── Picks ────────────────────────────────────────────────────────────────────────────

    /** Swaps for a lighter week, a teen or from 50: no high-intensity or loaded jumps. */
    private fun safe(d: Drill, c: Ctx): Drill = when {
        d.high && (c.deload || c.tier != Tier.ADVANCED) -> if (d == DEPTH) BROAD else BOUNDS
        d.loaded && d.contacts > 0 && !c.loadOk -> CMJ
        else -> d
    }

    private fun boxJump(c: Ctx) = if (c.gymKit) BOX_JUMP else BALANCE_JUMP
    private fun chest(c: Ctx) = if (c.gymKit) CHEST_THROW else INCLINE
    private fun overhead(c: Ctx) = if (c.gymKit) OVERHEAD_THROW else STREAMLINE
    private fun rotational(c: Ctx) = if (c.gymKit) ROTATIONAL_THROW else PUNCHES

    /** A fast push: incline for novices, teens and from 50, then clap push-ups or the push press. */
    private fun push(c: Ctx, i: Int, bodyweight: Boolean = false): Drill = when {
        c.novice || c.teen || c.band > 0 -> if (bodyweight || !c.gymKit) INCLINE else CHEST_THROW
        !bodyweight && c.loadOk && (c.barbell || c.dumbbell) && i % 2 == 1 -> PUSH_PRESS
        else -> CLAP
    }

    /** Pulling power without a campus board: explosive pull-ups for the advanced only. */
    private fun climbPull(c: Ctx) = if (c.tier == Tier.ADVANCED && c.loadOk) PULL else ROW

    /** The whole-body drill after the jumps on a leg day. */
    private fun ballistic(c: Ctx, i: Int): Drill = when {
        c.tier == Tier.ADVANCED && c.loadOk && c.barbell -> CLEAN
        c.tier == Tier.ADVANCED && c.loadOk && c.dumbbell -> HIGH_PULL
        c.combat -> rotational(c)
        c.swim -> overhead(c)
        c.climb -> climbPull(c)
        c.novice && !c.teen && c.dumbbell && c.band == 0 -> KB_SWING
        c.novice -> chest(c)
        c.tier == Tier.INTERMEDIATE && c.loadOk && (c.barbell || c.dumbbell) && i % 2 == 0 -> PUSH_PRESS
        else -> rotational(c)
    }

    private fun lowerDrills(c: Ctx, i: Int): List<Drill> {
        val even = i % 2 == 0
        val early = c.progress < 0.5
        val older = c.band > 0
        return when (c.tier) {
            Tier.SENIOR -> listOf(if (even) SIT_STAND else STEP_UP)
            Tier.NOVICE -> listOf(if (early && even || c.deload) SNAP_DOWN else boxJump(c), POGO)
            Tier.INTERMEDIATE -> if (c.reactive) {
                listOf(if (even && !older) BOUNDS else BROAD, LATERAL, POGO)
            } else {
                listOf(CMJ, if (!even && c.loadOk && (c.dumbbell || c.barbell)) JUMP_SQUAT else BROAD, POGO)
            }
            Tier.ADVANCED -> if (c.reactive) {
                listOf(if (even) DEPTH else SL_BOUNDS, LATERAL, BOUNDS)
            } else {
                listOf(if (even) DEPTH else if (c.dumbbell || c.barbell) JUMP_SQUAT else CMJ, BROAD, BOUNDS)
            }
        }.map { safe(it, c) }.distinct()
    }

    /** One jump for a short block in another sport. */
    private fun oneJump(c: Ctx, d: Discipline, i: Int): Drill = safe(
        when (c.tier) {
            Tier.SENIOR -> STEP_UP
            Tier.NOVICE -> if (d == Discipline.CYCLING || d.kind == DisciplineKind.CONDITIONING) boxJump(c) else POGO
            Tier.INTERMEDIATE -> when (d) {
                Discipline.RUNNING -> if (i % 2 == 0 && c.band == 0) BOUNDS else LATERAL
                Discipline.TEAM_SPORTS, Discipline.RACKET -> LATERAL
                else -> CMJ
            }
            Tier.ADVANCED -> when (d) {
                Discipline.RUNNING -> if (i % 2 == 0) SL_BOUNDS else BOUNDS
                Discipline.TEAM_SPORTS, Discipline.RACKET -> if (i % 2 == 0) LATERAL else SL_BOUNDS
                else -> BROAD
            }
        },
        c,
    )

    /** What kind of block a session carries. */
    enum class Kind { LOWER, UPPER, SHORT, GENTLE, MINI }

    private fun longOrQuality(s: PlannedSession) =
        s.discipline.kind == DisciplineKind.ENDURANCE && (s.intensity == Intensity.HARD || s.title.startsWith("Long"))

    /** Which sessions suit a power block best: leg days, then upper days, then easier sport days. */
    private fun rank(s: PlannedSession): Int = when {
        WeekScheduler.legDay(s) -> 100
        s.discipline.kind == DisciplineKind.STRENGTH -> 80
        s.discipline.kind == DisciplineKind.SKILL && s.intensity != Intensity.HARD -> 70
        s.discipline.kind == DisciplineKind.ENDURANCE && !longOrQuality(s) -> 65
        s.discipline.kind == DisciplineKind.SKILL -> 60
        s.discipline.kind == DisciplineKind.CONDITIONING -> if (s.intensity == Intensity.HARD) 40 else 50
        s.discipline.kind == DisciplineKind.MOBILITY -> 30
        else -> 10
    }

    /** Power sessions a week: two for novices, teens, from 50 and yoga or Pilates alone; three otherwise. */
    fun perWeek(c: Ctx, sessions: Int): Int {
        val mobilityOnly = c.chosen.all { it.kind == DisciplineKind.MOBILITY }
        val n = if (mobilityOnly || c.novice || c.band > 0 || c.teen) 2 else 3
        return n.coerceAtMost(sessions)
    }

    /**
     * The week's sessions with a power block added to the best of them.
     *
     * @param hardLeft hard days the week's budget has left: a high-intensity jump on an otherwise
     *   easy session uses one, and is swapped for an easier jump when none is left
     */
    fun apply(sessions: List<PlannedSession>, c: Ctx, hardLeft: Int): Pair<List<PlannedSession>, List<String>> {
        if (sessions.isEmpty()) return sessions to emptyList()
        val n = perWeek(c, sessions.size)
        // Long runs and quality sessions only carry power when nothing else in the week can.
        // A match or a race day carries nothing extra.
        val ranked = sessions.indices.filter { sessions[it].day == null && !sessions[it].plain }.sortedByDescending { rank(sessions[it]) }
        val picks = ranked.filter { rank(sessions[it]) >= 30 }.ifEmpty { ranked }.take(n).sorted()
        if (picks.isEmpty()) return sessions to emptyList()
        var left = hardLeft
        var lowerBlocks = 0
        val out = sessions.toMutableList()
        picks.forEachIndexed { k, idx ->
            val s = sessions[idx]
            val kind = when {
                s.discipline.kind == DisciplineKind.STRENGTH ->
                    if (WeekScheduler.legDay(s) && lowerBlocks < 2) Kind.LOWER.also { lowerBlocks++ } else Kind.UPPER
                s.discipline.kind == DisciplineKind.MOBILITY -> Kind.GENTLE
                longOrQuality(s) -> Kind.MINI
                else -> Kind.SHORT
            }
            var block = block(s, kind, if (kind == Kind.LOWER) lowerBlocks - 1 else k, c)
            if (block.any(::isHigh) && s.intensity == Intensity.EASY) {
                if (left > 0) left-- else block = block.map { b -> drill(b)?.takeIf { it.high }?.let { relabel(b, it) } ?: b }
            }
            out[idx] = insert(s, block, kind)
        }
        val notes = buildList {
            add(
                if (c.tier == Tier.SENIOR) {
                    "Power, low impact: fast sit-to-stands, step-ups and throws early in ${picks.size} ${if (picks.size == 1) "session" else "sessions"}."
                } else {
                    "Power first in ${picks.size} ${if (picks.size == 1) "session" else "sessions"} this week: a few fast reps with full rest. Stop a set when you slow down."
                },
            )
            if (c.teen) add("Teen jumps stay low and technical: land softly and stick each one.")
            if (c.deload) add("Lighter week: fewer jumps and throws.")
        }
        return out to notes
    }

    /** [item]'s high-intensity drill swapped for the easier one, same contacts. */
    private fun relabel(old: PlannedItem, d: Drill): PlannedItem {
        val easier = if (d == DEPTH) BROAD else BOUNDS
        val (s, r) = dose(easier, contacts(old))
        return item(easier, s, r, old.detail.endsWith("stop when you slow down"))
    }

    /** The block's items for [s]. */
    fun block(s: PlannedSession, kind: Kind, i: Int, c: Ctx): List<PlannedItem> {
        val full = fullTarget(c)
        val d = s.discipline
        val planned: List<Pair<Drill, Pair<Int, Int>>> = when {
            c.tier == Tier.SENIOR -> {
                val move = if (i % 2 == 0) SIT_STAND else STEP_UP
                val drills = when (kind) {
                    Kind.LOWER, Kind.GENTLE -> listOf(move, if (c.gymKit) CHEST_THROW else WALL_PUSH)
                    Kind.UPPER -> listOf(if (c.gymKit) CHEST_THROW else WALL_PUSH, if (c.gymKit) OVERHEAD_THROW else SIT_STAND)
                    else -> listOf(move)
                }
                drills.map { it to plain(it, c) }
            }
            kind == Kind.LOWER -> {
                val lower = jumps(lowerDrills(c, i), full).map { (dr, a, b) -> dr to (a to b) }
                val extra = if (d == Discipline.CALISTHENICS) push(c, i, bodyweight = true) else ballistic(c, i)
                lower + (extra to plain(extra, c))
            }
            kind == Kind.UPPER -> {
                val drills = when {
                    d == Discipline.CALISTHENICS -> {
                        // A push day gets the push and a pull day the pull.
                        val chest = s.items.any { it.group == MuscleGroup.CHEST }
                        val back = s.items.any { it.group == MuscleGroup.BACK }
                        listOfNotNull(
                            push(c, i, bodyweight = true).takeIf { chest || !back },
                            (if (c.novice || c.teen || c.band > 0) ROW else PULL).takeIf { back || !chest },
                        )
                    }
                    c.combat -> listOf(rotational(c), push(c, i, bodyweight = true))
                    c.climb -> listOf(climbPull(c), overhead(c))
                    c.swim -> listOf(overhead(c), push(c, i))
                    c.novice -> listOf(chest(c), overhead(c))
                    else -> listOf(push(c, i), if (c.tier == Tier.ADVANCED && c.loadOk && c.barbell) CLEAN else rotational(c))
                }
                drills.distinct().map { it to plain(it, c) }
            }
            kind == Kind.GENTLE -> {
                val target = if (c.deload) 8 else 15
                listOf(BALANCE_JUMP to dose(BALANCE_JUMP, target), chest(c) to plain(chest(c), c))
            }
            kind == Kind.MINI -> {
                val drill = when (d) {
                    Discipline.SWIMMING -> JUMP_OUTS
                    Discipline.CYCLING -> BALANCE_JUMP
                    else -> POGO
                }
                listOf(drill to (if (drill.perRep > 0) dose(drill, (full * 0.25).roundToInt()) else plain(drill, c)))
            }
            else -> {
                val short = (full * 0.4).roundToInt()
                fun jump(dr: Drill) = dr to dose(dr, short)
                when (d) {
                    Discipline.MARTIAL_ARTS -> listOf(rotational(c), push(c, i, bodyweight = true)).map { it to plain(it, c) }
                    Discipline.CLIMBING -> listOf(climbPull(c), overhead(c)).map { it to plain(it, c) }
                    Discipline.SWIMMING -> listOf(overhead(c), JUMP_OUTS).map { it to plain(it, c) }
                    Discipline.CYCLING -> listOf(BIKE_SPRINT to plain(BIKE_SPRINT, c), jump(oneJump(c, d, i)))
                    Discipline.RACKET -> listOf(jump(oneJump(c, d, i))) +
                        (if (c.novice) emptyList() else listOf(rotational(c) to plain(rotational(c), c)))
                    Discipline.RUNNING, Discipline.TEAM_SPORTS -> listOf(jump(oneJump(c, d, i)))
                    else -> listOf(jump(oneJump(c, d, i)), chest(c) to plain(chest(c), c))
                }
            }
        }
        return planned.distinctBy { it.first.name }.mapIndexed { k, (dr, sr) -> item(dr, sr.first, sr.second, k == 0) }
    }

    /** Minutes a block adds to its session. */
    private fun minutes(kind: Kind) = when (kind) {
        Kind.LOWER -> 10
        Kind.UPPER, Kind.SHORT -> 8
        Kind.GENTLE, Kind.MINI -> 5
    }

    /**
     * [s] with [block] after its warm-up: after the warm-up item, after the opening flow of yoga
     * and Pilates, first on strength days, and after a short warm-up of its own elsewhere.
     */
    private fun insert(s: PlannedSession, block: List<PlannedItem>, kind: Kind): PlannedSession {
        if (block.isEmpty()) return s
        // A fighter's rotational throws in the block replace the add-on's lighter ones.
        val names = block.map { it.name }.toSet()
        val items = s.items.filterNot { ROTATIONAL_THROW.name in names && it.name == "Rotational medicine-ball throws" }
        val warm = items.indexOfFirst { it.name == "Warm-up" }
        val newItems = when {
            warm >= 0 -> items.take(warm + 1) + block + items.drop(warm + 1)
            s.discipline.kind == DisciplineKind.MOBILITY -> items.take(1) + block + items.drop(1)
            s.discipline.kind == DisciplineKind.STRENGTH -> block + items
            else -> listOf(PlannedItem("Warm-up", "10 min easy")) + block + items
        }
        return s.copy(items = newItems, minutes = s.minutes + minutes(kind))
    }
}
