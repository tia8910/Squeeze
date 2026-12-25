package com.squeeze.core.workout

/**
 * What the user told the coach about one sport: what they want from it, how they play it, and
 * the day it has to come together. Everything is optional. A sport with no answers gets the
 * general plan.
 *
 * @param answers question id to option id, see [SportSetup]
 * @param targetDay the race or competition, as an epoch day
 * @param matchDay the weekday of the weekly match, Monday 0
 * @param mark a recent best: seconds for 5 km (running) or 400 m (swimming), watts held for an
 *   hour (cycling)
 * @param since the epoch day the program began, so a first program starts at its first week
 */
data class SportProfile(
    val answers: Map<String, String> = emptyMap(),
    val targetDay: Long? = null,
    val matchDay: Int? = null,
    val mark: Int? = null,
    val since: Long? = null,
) {
    /** True once there is anything to build a program from. */
    val set: Boolean get() = answers.isNotEmpty()

    operator fun get(question: String): String? = answers[question]

    fun encode(): String = (
        answers.entries.sortedBy { it.key }.map { "${it.key}=${it.value}" } + listOfNotNull(
            targetDay?.let { "$TARGET=$it" },
            matchDay?.let { "$MATCH=$it" },
            mark?.let { "$MARK=$it" },
            since?.let { "$SINCE=$it" },
        )
        ).joinToString(";")

    companion object {
        private const val TARGET = "@target"
        private const val MATCH = "@match"
        private const val MARK = "@mark"
        private const val SINCE = "@since"

        /** Reads what [encode] wrote; anything it does not know is left out. */
        fun decode(text: String?): SportProfile {
            val rows = text.orEmpty().split(';').mapNotNull { r -> r.split('=').takeIf { it.size == 2 && it[1].isNotEmpty() }?.let { it[0] to it[1] } }.toMap()
            return SportProfile(
                answers = rows.filterKeys { !it.startsWith("@") && it.isNotEmpty() },
                targetDay = rows[TARGET]?.toLongOrNull(),
                matchDay = rows[MATCH]?.toIntOrNull()?.takeIf { it in 0..6 },
                mark = rows[MARK]?.toIntOrNull()?.takeIf { it > 0 },
                since = rows[SINCE]?.toLongOrNull(),
            )
        }
    }
}

data class SportOption(val id: String, val label: String, val blurb: String = "")
data class SportQuestion(val id: String, val title: String, val options: List<SportOption>)

/** The recent best a sport can start from. */
enum class MarkKind(val title: String, val range: IntRange, val step: Int) {
    RUN_5K("Recent 5 km time", 960..2700, 15),
    SWIM_400("Recent 400 m time", 270..960, 5),
    CYCLE_WATTS("Power you can hold for an hour", 80..400, 5),
    ;

    fun show(v: Int): String = if (this == CYCLE_WATTS) "$v W" else clock(v)
}

internal fun clock(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = (seconds % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
}

/** The few questions each sport asks. They follow the answers: a goalkeeper is only asked for in football. */
object SportSetup {

    private fun o(id: String, label: String, blurb: String = "") = SportOption(id, label, blurb)

    private val PLACE = SportQuestion(
        "place", "Where do you train?",
        listOf(
            o("CLUB", "With a club", "Your club session stays the main work. Each one gets a theme and the add-on it needs."),
            o("SOLO", "On my own", "Full sessions you can run alone, drill by drill."),
        ),
    )

    fun questions(d: Discipline, answers: Map<String, String> = emptyMap(), teen: Boolean = false): List<SportQuestion> = when (d) {
        Discipline.GYM, Discipline.CALISTHENICS -> emptyList()
        Discipline.RUNNING -> listOf(
            SportQuestion(
                "goal", "What are you running for?",
                listOfNotNull(
                    o("START", "Run 30 min nonstop", "Run and walk, a little more running each week."),
                    o("HEALTH", "Fitness", "Mostly easy running, with one faster day."),
                    o("K5", "Faster 5 km", "Hills first, then hard intervals, then race pace."),
                    o("K10", "Faster 10 km", "Tempo running and long intervals."),
                    o("HALF", "Half marathon", "A longer long run and work at race pace.").takeIf { !teen },
                    o("MARATHON", "Marathon", "The long run leads, with race pace inside it.").takeIf { !teen },
                    o("TRAIL", "Hills and trails", "Climbing strength and time on your feet."),
                ),
            ),
        )
        Discipline.CYCLING -> listOf(
            SportQuestion(
                "goal", "What are you riding for?",
                listOf(
                    o("HEALTH", "Fitness", "Mostly easy riding, with one harder day."),
                    o("LONG", "Ride 100 km", "The long ride grows week by week."),
                    o("CLIMB", "Climb better", "Long steady climbs and strength on the pedals."),
                    o("FAST", "Ride faster", "Time near your limit, so your cruising speed goes up."),
                ),
            ),
            SportQuestion("place", "Where do you ride?", listOf(o("ROAD", "Outside"), o("INDOOR", "Indoor bike", "Shorter long rides: there is no rolling downhill indoors."))),
        )
        Discipline.SWIMMING -> listOf(
            SportQuestion(
                "goal", "What are you swimming for?",
                listOf(
                    o("TECHNIQUE", "Better technique", "Short repeats and drills, so every length is a good one."),
                    o("DISTANCE", "Swim 1 km nonstop", "Repeats that grow until you do not need the rests."),
                    o("FAST", "Swim faster", "Sets at your threshold pace, and sprints."),
                    o("OPEN", "Open water", "Long repeats, sighting and changes of pace."),
                ),
            ),
            SportQuestion("pool", "Your pool", listOf(o("25", "25 m"), o("50", "50 m"))),
        )
        Discipline.HIIT -> listOf(
            SportQuestion(
                "goal", "What should it build?",
                listOf(
                    o("BURN", "Whole body", "Circuits that train every muscle."),
                    o("ENGINE", "Stamina", "Longer intervals for your heart and lungs."),
                    o("POWER", "Speed and power", "Very short efforts, long rests."),
                ),
            ),
            SportQuestion("kit", "What do you have?", listOf(o("NONE", "No equipment"), o("WEIGHTS", "Dumbbells or kettlebell"), o("MACHINE", "Bike or rower"))),
        )
        Discipline.CROSSFIT -> listOf(
            SportQuestion(
                "goal", "What should improve first?",
                listOf(
                    o("ENGINE", "Engine", "Longer workouts at a pace you can hold."),
                    o("STRENGTH", "Strength", "A heavier lift before a short workout."),
                    o("SKILL", "Gymnastics skills", "Pull-ups, handstands and rope skills while fresh."),
                ),
            ),
            SportQuestion("kit", "What do you have?", listOf(o("BOX", "A full box"), o("HOME", "Dumbbells at home"))),
        )
        Discipline.HYBRID -> listOf(
            SportQuestion(
                "goal", "What kind of hybrid athlete?",
                listOf(
                    o("BOTH", "Strong and fit", "Lifting and endurance share the week. Neither one waits for the other."),
                    o("STRONG", "Stronger, keep my engine", "Lifting leads. Just enough endurance to hold what you have."),
                    o("FAST", "Faster, keep my muscle", "Endurance leads. Heavy lifting in small doses keeps your strength."),
                ),
            ),
            SportQuestion("engine", "Your endurance sport", listOf(o("RUN", "Running"), o("BIKE", "Cycling"), o("SWIM", "Swimming"))),
            SportQuestion(
                "need", "What holds you back?",
                listOf(
                    o("STRENGTH", "Not strong enough", "A second lifting day comes in sooner."),
                    o("ENGINE", "I run out of breath", "More easy endurance, the part most lifters skip."),
                    o("LEGS", "My legs die when I do both", "Strength on tired legs, every week."),
                ),
            ),
        )
        Discipline.HYROX -> listOfNotNull(
            SportQuestion(
                "goal", "What are you training for?",
                listOf(
                    o("FIRST", "Finish my first race", "Learn every station, then run between them."),
                    o("FASTER", "Beat my time", "Race pace running and stations at race weight."),
                    o("FIT", "Train like it, no race", "The same mix of running and strength, all year."),
                ),
            ),
            SportQuestion(
                "weights", "Your race weights",
                listOf(o("WO", "Women, Open"), o("MO", "Men, Open or Women, Pro"), o("MP", "Men, Pro")),
            ).takeIf { !teen },
            SportQuestion(
                "need", "What costs you most time?",
                listOf(
                    o("RUN", "The running", "Running takes the extra days."),
                    o("STATIONS", "The stations", "From four days a week, stations come up twice."),
                    o("LEGS", "Running after the stations", "Leg stations first, then straight into a run."),
                ),
            ),
            SportQuestion(
                "kit", "What do you have?",
                listOf(
                    o("RACE", "Sleds, SkiErg and rower"),
                    o("GYM", "A normal gym", "Each station gets the closest move your gym has."),
                    o("HOME", "Dumbbells at home", "Each station gets a dumbbell or bodyweight version."),
                ),
            ),
        )
        Discipline.MARTIAL_ARTS -> listOf(
            SportQuestion(
                "style", "Your style",
                listOf(o("BOXING", "Boxing"), o("KICK", "Kickboxing / Muay Thai"), o("GRAPPLING", "Judo / jiu-jitsu / wrestling"), o("MMA", "MMA"), o("POINT", "Karate / taekwondo")),
            ),
            PLACE,
        )
        Discipline.TEAM_SPORTS -> listOfNotNull(
            SportQuestion(
                "game", "Your game",
                listOf(o("FOOTBALL", "Football"), o("BASKETBALL", "Basketball"), o("HANDBALL", "Handball"), o("VOLLEYBALL", "Volleyball")),
            ),
            when (answers["game"]) {
                "FOOTBALL" -> listOf(o("KEEPER", "Goalkeeper"), o("DEFENDER", "Defender"), o("MIDFIELD", "Midfielder"), o("FORWARD", "Forward"))
                "BASKETBALL" -> listOf(o("GUARD", "Guard"), o("WING", "Wing"), o("BIG", "Big"))
                "HANDBALL" -> listOf(o("KEEPER", "Goalkeeper"), o("BACK", "Back"), o("WING", "Wing"), o("PIVOT", "Pivot"))
                "VOLLEYBALL" -> listOf(o("SETTER", "Setter"), o("HITTER", "Hitter"), o("LIBERO", "Libero"))
                else -> null
            }?.let { SportQuestion("position", "Your position", it) },
            PLACE,
        )
        Discipline.CLIMBING -> listOf(
            SportQuestion("style", "What do you climb?", listOf(o("BOULDER", "Boulders"), o("ROPE", "Routes on a rope"))),
            SportQuestion(
                "need", "What stops you most?",
                listOf(
                    o("STRENGTH", "Not strong enough", "Limit moves with long rests."),
                    o("STAMINA", "I get pumped", "Time on the wall and repeats with short rests."),
                    o("TECHNIQUE", "Footwork and technique", "Slow, precise climbing below your limit."),
                    o("HEAD", "Fear of falling", "Small, safe steps toward committing to moves."),
                ),
            ),
        )
        Discipline.RACKET -> listOf(
            SportQuestion("game", "Your game", listOf(o("TENNIS", "Tennis"), o("PADEL", "Padel"), o("SQUASH", "Squash"), o("BADMINTON", "Badminton"))),
            SportQuestion(
                "need", "What do you want most?",
                listOf(o("SPEED", "Get to more balls"), o("POWER", "Hit harder"), o("CONTROL", "Miss less"), o("STAMINA", "Last the whole match")),
            ),
            PLACE,
        )
        Discipline.PILATES -> listOf(
            SportQuestion(
                "goal", "What is it for?",
                listOf(o("CORE", "Stronger core"), o("BACK", "A back that feels good"), o("HIPS", "Hips and glutes"), o("POSTURE", "Better posture")),
            ),
        )
        Discipline.YOGA -> listOf(
            SportQuestion(
                "goal", "What is it for?",
                listOf(o("FLEX", "More flexibility"), o("CALM", "Recovery and sleep"), o("STRONG", "Strength and balance"), o("BACK", "A back that feels good")),
            ),
        )
    }

    /** [p] with the answers that no longer fit left out: a new game drops the old position. */
    fun clean(d: Discipline, p: SportProfile, teen: Boolean = false): SportProfile {
        var answers = p.answers
        // Twice, since dropping one answer can take another question with it.
        repeat(2) {
            val asked = questions(d, answers, teen).associate { q -> q.id to q.options.map { it.id }.toSet() }
            answers = answers.filter { (q, a) -> a in asked[q].orEmpty() }
        }
        return p.copy(
            answers = answers,
            targetDay = p.targetDay.takeIf { hasTarget(d, answers) },
            matchDay = p.matchDay.takeIf { hasMatch(d) },
            mark = p.mark?.takeIf { m -> mark(d, answers)?.let { m in it.range } == true },
        )
    }

    fun label(d: Discipline, p: SportProfile, question: String): String? =
        questions(d, p.answers).firstOrNull { it.id == question }?.options?.firstOrNull { it.id == p[question] }?.label

    /** Sports that work toward a day: a race, an event, a competition. */
    fun hasTarget(d: Discipline, answers: Map<String, String>): Boolean = when (d) {
        Discipline.HYROX -> answers["goal"] == "FIRST" || answers["goal"] == "FASTER"
        Discipline.RUNNING -> answers["goal"] in setOf("K5", "K10", "HALF", "MARATHON", "TRAIL")
        Discipline.CYCLING -> answers["goal"] in setOf("LONG", "CLIMB", "FAST")
        Discipline.SWIMMING -> answers["goal"] in setOf("FAST", "OPEN")
        Discipline.MARTIAL_ARTS -> answers["style"] != null
        else -> false
    }

    /** Sports with a match every week. */
    fun hasMatch(d: Discipline): Boolean = d == Discipline.TEAM_SPORTS || d == Discipline.RACKET

    /** The endurance sport inside a sport: itself, or the engine a hybrid athlete trains. */
    fun engine(d: Discipline, answers: Map<String, String> = emptyMap()): Discipline? = when {
        d.kind == DisciplineKind.ENDURANCE -> d
        d == Discipline.HYROX -> Discipline.RUNNING
        d == Discipline.HYBRID -> when (answers["engine"]) { "BIKE" -> Discipline.CYCLING; "SWIM" -> Discipline.SWIMMING; else -> Discipline.RUNNING }
        else -> null
    }

    fun mark(d: Discipline, answers: Map<String, String> = emptyMap()): MarkKind? = when (engine(d, answers)) {
        Discipline.RUNNING -> MarkKind.RUN_5K
        Discipline.SWIMMING -> MarkKind.SWIM_400
        Discipline.CYCLING -> MarkKind.CYCLE_WATTS
        else -> null
    }
}

/** Where a program is on the way to its day, or in its own cycle when there is none. */
enum class ProgramPhase(val label: String, val blurb: String) {
    BASE("Base", "Easy volume and strength. The work that everything later stands on."),
    BUILD("Build", "The hard sessions get longer. This is where fitness jumps."),
    SHARPEN("Sharpen", "Practice at the pace and effort of the day itself."),
    TAPER("Taper", "Less volume, the same speed. You get fresh and keep the fitness."),
    EVENT("The week", "Short and light until the day. The work is done."),
}

/**
 * Everything the planner needs to make each sport the user's own.
 *
 * @param monday the first day of the planned week, as an epoch day
 */
data class SportContext(
    val profiles: Map<Discipline, SportProfile> = emptyMap(),
    val fitness: Map<Discipline, EnduranceFit> = emptyMap(),
    val monday: Long? = null,
) {
    fun of(d: Discipline): SportProfile? = profiles[d]?.takeIf { it.set }

    /** Whole weeks until the day, 0 in its own week; null without one or once it has passed. */
    fun weeksLeft(d: Discipline): Int? {
        val day = of(d)?.targetDay ?: return null
        val from = monday ?: return null
        return if (day < from) null else ((day - from) / 7).toInt()
    }

    /** The weekday of the event when it is this week. */
    fun eventDay(d: Discipline): Int? = if (weeksLeft(d) == 0) (of(d)!!.targetDay!! - monday!!).toInt() else null

    /** Weeks since the program began, 0 first; null when that is not known. */
    fun weeksIn(d: Discipline): Int? {
        val since = of(d)?.since ?: return null
        val from = monday ?: return null
        return ((from - since + 6).coerceAtLeast(0) / 7).toInt()
    }

    /**
     * How far along the program is, in building weeks, 0 first. A program that began after the
     * training block did starts at its own beginning.
     */
    fun step(d: Discipline, weekInBlock: Int?): Int {
        val block = SportSessions.enduranceStep(weekInBlock)
        val own = weeksIn(d) ?: return block
        // Every fourth week is an easy one and adds no step.
        return minOf(block, own - own / Deload.ENDURANCE_INTERVAL)
    }

    fun phase(d: Discipline, weekInBlock: Int?): ProgramPhase {
        val left = weeksLeft(d)
        if (left == null) return ProgramPhase.entries[step(d, weekInBlock) / 3 % 3]
        val goal = of(d)?.get("goal")
        val taper = when {
            goal == "MARATHON" -> 3
            goal == "HALF" || goal == "LONG" -> 2
            else -> 1
        }
        val sharpen = if (goal == "MARATHON") 4 else 3
        val build = if (goal == "MARATHON" || goal == "HALF") 6 else 4
        return when {
            left == 0 -> ProgramPhase.EVENT
            left <= taper -> ProgramPhase.TAPER
            left <= taper + sharpen -> ProgramPhase.SHARPEN
            left <= taper + sharpen + build -> ProgramPhase.BUILD
            else -> ProgramPhase.BASE
        }
    }
}
