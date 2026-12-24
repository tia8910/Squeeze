package com.squeeze.core.story

import com.squeeze.core.text.Decimals
import kotlin.math.abs
import kotlin.math.floor

/** One saved scan or measurement: its day and its encrypted photo, if one was kept. */
data class StoryScan(val epochDay: Long, val photoId: String? = null)

/** One logged set, for finding personal records. */
data class StorySet(val epochDay: Long, val exercise: String, val weightKg: Double, val reps: Int)

/** A lift's new best: the day and the exercise. */
data class StoryRecord(val epochDay: Long, val exercise: String)

/**
 * Everything the story is built from: dates and numbers the app already stores.
 *
 * @param bodyFat the smoothed body fat trend as (epoch day, percent), the line Body shows
 * @param weight the smoothed weight trend as (epoch day, kg)
 * @param lean the smoothed lean mass trend as (epoch day, kg)
 * @param workoutDays the day of every logged session, one entry per session
 * @param records every new best, see [YourStory.records]
 * @param streakWeeks the app's one streak: weeks in a row trained as planned
 * @param teen ages 13 to 17: no body fat, weight or targets anywhere in the story
 */
data class StoryInput(
    val today: Long,
    val scans: List<StoryScan>,
    val bodyFat: List<Pair<Long, Double>> = emptyList(),
    val weight: List<Pair<Long, Double>> = emptyList(),
    val lean: List<Pair<Long, Double>> = emptyList(),
    val workoutDays: List<Long> = emptyList(),
    val records: List<StoryRecord> = emptyList(),
    val streakWeeks: Int = 0,
    val targetBodyFat: Double? = null,
    val targetEpochDay: Long? = null,
    val teen: Boolean = false,
)

enum class ChapterKind { DAY_ONE, FIRST_WORKOUT, MONTH, FAT_MILESTONE, WORKOUT_MILESTONE, STREAK, RECORD, LOWEST, TODAY, AHEAD }

/**
 * One figure on a chapter.
 *
 * @param delta the change against day one, null when there is nothing to compare
 * @param good the direction that counts as progress: -1 down, 1 up, 0 neither
 */
data class StoryStat(
    val label: String,
    val value: Double,
    val unit: String,
    val decimals: Int,
    val delta: Double? = null,
    val good: Int = 0,
) {
    val text: String get() = Decimals.fixed(value, decimals) + unit
    val deltaText: String? get() = delta?.let { YourStory.signed(it, decimals) + unit }

    /** True when the change is big enough to count and goes the welcome way. */
    val improved: Boolean get() = delta != null && good != 0 && abs(delta) >= 0.05 && delta * good > 0
}

/**
 * One chapter of the story.
 *
 * @param big the number the story mode counts up to, with [bigUnit] and [bigDecimals]
 * @param caption the few words under the big number
 * @param photoId the chapter's own photo (the later one of a pair)
 * @param beforePhotoId day one's photo, when the chapter shows a pair
 * @param bodyFat the body fat on the chapter's day, for its pin on the chart
 * @param record a personal best or the lowest body fat yet: drawn in gold
 */
data class StoryChapter(
    val kind: ChapterKind,
    val epochDay: Long,
    val title: String,
    val stats: List<StoryStat>,
    val badges: List<String>,
    val coachLine: String,
    val big: Double?,
    val bigUnit: String,
    val bigDecimals: Int,
    val caption: String,
    val photoId: String? = null,
    val beforePhotoId: String? = null,
    val bodyFat: Double? = null,
    val record: Boolean = false,
    /** Weeks left to the goal date, on the Ahead chapter. */
    val weeksLeft: Int? = null,
)

/**
 * The whole story: the chapters oldest first, and the numbers for its header.
 *
 * @param projection a straight line from today's body fat to the goal, when there is a dated goal
 */
data class Story(
    val chapters: List<StoryChapter>,
    val subtitle: String,
    val startBodyFat: Double?,
    val nowBodyFat: Double?,
    val startWeight: Double?,
    val nowWeight: Double?,
    val startLean: Double?,
    val nowLean: Double?,
    val workouts: Int,
    val records: Int,
    val checkIns: Int,
    val projection: List<Pair<Long, Double>>,
    val firstPhotoId: String?,
    val latestPhotoId: String?,
) {
    val empty: Boolean get() = chapters.isEmpty()
}

/**
 * Builds the progress story from the record: day one, the first workout, a chapter a month,
 * milestones and records, today, and the goal ahead. Worked out fresh each time, so it always
 * agrees with the history; nothing about it is stored.
 *
 * Every coach line is a template filled from the chapter's own numbers.
 */
object YourStory {

    /** A month in the story: thirty days from day one, so every chapter covers the same span. */
    const val MONTH_DAYS = 30

    /** Changes smaller than this are measurement noise, not a story. */
    const val NOISE = 0.3

    val WORKOUT_MILESTONES = listOf(10, 25, 50, 100, 150, 200, 300, 500)

    /** Record counts that get their own chapter, besides the first and the latest. */
    val RECORD_MILESTONES = listOf(5, 10, 25, 50, 100)

    /** At most this many whole points of body fat get a chapter each. */
    const val MAX_FAT_MILESTONES = 20

    private val ORDER = ChapterKind.entries

    /**
     * Every new best: a lift sets one on a day its best estimated one rep max beats every
     * earlier day. The same rule the awards use.
     */
    fun records(sets: List<StorySet>): List<StoryRecord> =
        sets.filter { it.reps > 0 && it.weightKg > 0.0 }
            .groupBy { it.exercise }
            .flatMap { (exercise, rows) ->
                var best = 0.0
                rows.groupBy { it.epochDay }.entries.sortedBy { it.key }.mapNotNull { (day, daySets) ->
                    // The one estimate every screen uses (a single is its weight, reps capped
                    // at twelve), so the story names the same records as Progress and the log.
                    val top = daySets.maxOf {
                        com.squeeze.core.workout.Coaching.strengthOf(exercise, com.squeeze.core.workout.LoggedSet(it.weightKg, it.reps))
                    }
                    val beat = best > 0.0 && top > best + 1e-9
                    if (top > best) best = top
                    if (beat) StoryRecord(day, exercise) else null
                }
            }
            .sortedWith(compareBy({ it.epochDay }, { it.exercise }))

    fun build(input: StoryInput): Story {
        val scans = input.scans.sortedBy { it.epochDay }
        val workouts = input.workoutDays.sorted()
        val records = input.records.sortedBy { it.epochDay }
        val teen = input.teen
        val fat = if (teen) emptyList() else input.bodyFat.sortedBy { it.first }
        val weight = if (teen) emptyList() else input.weight.sortedBy { it.first }
        val lean = input.lean.sortedBy { it.first }.takeIf { !teen }.orEmpty()

        if (scans.isEmpty()) {
            return Story(
                chapters = emptyList(),
                subtitle = "",
                startBodyFat = null, nowBodyFat = null, startWeight = null, nowWeight = null,
                startLean = null, nowLean = null,
                workouts = workouts.size, records = records.size, checkIns = 0,
                projection = emptyList(), firstPhotoId = null, latestPhotoId = null,
            )
        }

        val start = scans.first().epochDay
        val today = maxOf(input.today, scans.last().epochDay)
        val fat0 = fat.firstOrNull()?.second
        val weight0 = weight.firstOrNull()?.second
        val lean0 = lean.firstOrNull()?.second
        val fatNow = fat.lastOrNull()?.second
        val weightNow = weight.lastOrNull()?.second
        val leanNow = lean.lastOrNull()?.second
        val photos = scans.filter { it.photoId != null }
        val firstPhoto = photos.firstOrNull()?.photoId
        val latestPhoto = photos.lastOrNull()?.photoId

        fun bodyStats(day: Long, vsStart: Boolean): List<StoryStat> = buildList {
            at(fat, day)?.let { add(StoryStat("Body fat", it, "%", 1, if (vsStart) fat0?.let { s -> it - s } else null, -1)) }
            at(weight, day)?.let { add(StoryStat("Weight", it, " kg", 1, if (vsStart) weight0?.let { s -> it - s } else null, 0)) }
            at(lean, day)?.let { add(StoryStat("Lean mass", it, " kg", 1, if (vsStart) lean0?.let { s -> it - s } else null, 1)) }
        }

        fun countStats(day: Long): List<StoryStat> = listOf(
            StoryStat("Check-ins", scans.count { it.epochDay <= day }.toDouble(), "", 0),
            StoryStat("Workouts", workouts.count { it <= day }.toDouble(), "", 0),
        )

        val chapters = mutableListOf<StoryChapter>()

        // Day one.
        val firstPhotoOnDayOne = scans.firstOrNull { it.epochDay == start && it.photoId != null }?.photoId
        chapters += StoryChapter(
            kind = ChapterKind.DAY_ONE,
            epochDay = start,
            title = "Day one",
            stats = if (teen) {
                countStats(start)
            } else {
                listOfNotNull(
                    fat0?.let { StoryStat("Body fat", it, "%", 1, good = -1) },
                    weight0?.let { StoryStat("Weight", it, " kg", 1) },
                    lean0?.let { StoryStat("Lean mass", it, " kg", 1, good = 1) },
                )
            },
            badges = listOf("First scan"),
            coachLine = if (teen) "Day one. Same spot and light every week from here." else "Day one. Every number from here is measured against this.",
            big = fat0.takeIf { !teen },
            bigUnit = if (fat0 != null && !teen) "%" else "",
            bigDecimals = 1,
            caption = if (fat0 != null && !teen) "body fat on day one" else "where it starts",
            photoId = firstPhotoOnDayOne,
            bodyFat = fat0,
        )

        // The first workout.
        workouts.firstOrNull()?.let { day ->
            chapters += StoryChapter(
                kind = ChapterKind.FIRST_WORKOUT,
                epochDay = day,
                title = "First workout",
                stats = listOf(StoryStat("Workouts", 1.0, "", 0)),
                badges = listOf("First"),
                coachLine = "The first session is the hardest to start. Done.",
                big = 1.0, bigUnit = "", bigDecimals = 0,
                caption = "workout logged",
                bodyFat = at(fat, day),
            )
        }

        // A chapter for each full month, at the month's last check-in.
        var month = 1
        while (start + month.toLong() * MONTH_DAYS <= today) {
            val from = start + (month - 1).toLong() * MONTH_DAYS
            val to = start + month.toLong() * MONTH_DAYS
            val inMonth = scans.filter { it.epochDay > from && it.epochDay <= to }
            val last = inMonth.lastOrNull()
            if (last != null) {
                val day = last.epochDay
                val fatDelta = fat0?.let { s -> at(fat, day)?.let { it - s } }
                val leanDelta = lean0?.let { s -> at(lean, day)?.let { it - s } }
                val monthPhoto = inMonth.lastOrNull { it.photoId != null }?.photoId
                val pair = monthPhoto != null && firstPhoto != null && monthPhoto != firstPhoto
                chapters += StoryChapter(
                    kind = ChapterKind.MONTH,
                    epochDay = day,
                    title = "Month $month",
                    stats = if (teen) countStats(day) else bodyStats(day, vsStart = true),
                    badges = buildList {
                        add("Month $month")
                        if (pair) add("Photo pair")
                    },
                    coachLine = if (teen) teenLine(workouts.count { it in (from + 1)..to }) else monthLine(fatDelta, leanDelta),
                    big = if (teen) null else fatDelta,
                    bigUnit = if (teen || fatDelta == null) "" else "%",
                    bigDecimals = 1,
                    caption = if (teen || fatDelta == null) "month $month" else "body fat since day one",
                    photoId = if (pair) monthPhoto else null,
                    beforePhotoId = if (pair) firstPhoto else null,
                    bodyFat = at(fat, day),
                )
            }
            month++
        }

        // Each whole point of body fat lost.
        if (fat0 != null && fat.size >= 2) {
            val lowest = fat.minOf { it.second }
            val points = floor(fat0 - lowest + 1e-9).toInt().coerceAtMost(MAX_FAT_MILESTONES)
            for (k in 1..points) {
                val hit = fat.firstOrNull { it.first > start && it.second <= fat0 - k } ?: continue
                chapters += StoryChapter(
                    kind = ChapterKind.FAT_MILESTONE,
                    epochDay = hit.first,
                    title = if (k == 1) "1% body fat down" else "$k% body fat down",
                    stats = bodyStats(hit.first, vsStart = true),
                    badges = listOf("Milestone"),
                    coachLine = if (k == 1) "A full point down. That is real, measured change." else "$k full points down since day one. Each one earned.",
                    big = -k.toDouble(), bigUnit = "%", bigDecimals = 0,
                    caption = "body fat since day one",
                    bodyFat = hit.second,
                )
            }
        }

        // Workout counts.
        WORKOUT_MILESTONES.forEach { n ->
            val day = workouts.getOrNull(n - 1) ?: return@forEach
            chapters += StoryChapter(
                kind = ChapterKind.WORKOUT_MILESTONE,
                epochDay = day,
                title = "$n workouts",
                stats = listOf(StoryStat("Workouts", n.toDouble(), "", 0)),
                badges = listOf("Milestone"),
                coachLine = when {
                    n <= 10 -> "Ten sessions in. This is becoming a habit."
                    n <= 50 -> "$n sessions logged. Showing up is the whole game."
                    else -> "$n sessions. Few people get this far."
                },
                big = n.toDouble(), bigUnit = "", bigDecimals = 0,
                caption = "workouts logged",
                bodyFat = at(fat, day),
            )
        }

        // Records: the first, every count milestone, and the latest.
        if (records.isNotEmpty()) {
            val shown = mutableSetOf<Int>()
            fun addRecord(index: Int) {
                if (!shown.add(index)) return
                val r = records[index]
                val n = index + 1
                chapters += StoryChapter(
                    kind = ChapterKind.RECORD,
                    epochDay = r.epochDay,
                    title = when {
                        n == 1 -> "First record"
                        index == records.lastIndex && n !in RECORD_MILESTONES -> "New record"
                        else -> "$n records"
                    },
                    stats = listOf(StoryStat("Records", n.toDouble(), "", 0)),
                    badges = listOf("Record", r.exercise),
                    coachLine = if (n == 1) "Your first best on ${r.exercise}. Stronger than ever." else "A new best on ${r.exercise}. $n records so far.",
                    big = n.toDouble(), bigUnit = "", bigDecimals = 0,
                    caption = if (n == 1) "record" else "records",
                    bodyFat = at(fat, r.epochDay),
                    record = true,
                )
            }
            addRecord(0)
            RECORD_MILESTONES.forEach { n -> if (n <= records.size) addRecord(n - 1) }
            addRecord(records.lastIndex)
        }

        // The lowest body fat, when it is a real drop and not day one itself.
        if (fat0 != null && fat.size >= 2) {
            val low = fat.minByOrNull { it.second }!!
            if (low.first > start && fat0 - low.second >= NOISE) {
                chapters += StoryChapter(
                    kind = ChapterKind.LOWEST,
                    epochDay = low.first,
                    title = "Lowest body fat yet",
                    stats = bodyStats(low.first, vsStart = true),
                    badges = listOf("Record"),
                    coachLine = "Your leanest reading so far. ${Decimals.fixed(fat0 - low.second, 1)}% under day one.",
                    big = low.second, bigUnit = "%", bigDecimals = 1,
                    caption = "body fat, your lowest",
                    bodyFat = low.second,
                    record = true,
                )
            }
        }

        // The streak, as it stands today.
        if (input.streakWeeks >= 2) {
            chapters += StoryChapter(
                kind = ChapterKind.STREAK,
                epochDay = today,
                title = "${input.streakWeeks} weeks in a row",
                stats = listOf(StoryStat("Week streak", input.streakWeeks.toDouble(), "", 0)),
                badges = listOf("Streak"),
                coachLine = "${input.streakWeeks} weeks of training as planned. Keep it alive.",
                big = input.streakWeeks.toDouble(), bigUnit = "", bigDecimals = 0,
                caption = "weeks in a row",
                bodyFat = fatNow,
            )
        }

        // Today.
        val fatChange = if (fat0 != null && fatNow != null) fatNow - fat0 else null
        val leanChange = if (lean0 != null && leanNow != null) leanNow - lean0 else null
        val todayPair = latestPhoto != null && firstPhoto != null && latestPhoto != firstPhoto
        chapters += StoryChapter(
            kind = ChapterKind.TODAY,
            epochDay = today,
            title = "Today",
            stats = if (teen) countStats(today) else bodyStats(today, vsStart = true) + StoryStat("Workouts", workouts.size.toDouble(), "", 0),
            badges = buildList {
                add("Now")
                if (todayPair) add("Photo pair")
            },
            coachLine = when {
                teen -> todayTeenLine(scans.size, workouts.size)
                scans.size == 1 -> "One scan in. Next week, same spot and light, shows the first change."
                else -> monthLine(fatChange, leanChange, today = true)
            },
            big = if (teen) workouts.size.toDouble() else fatNow,
            bigUnit = if (!teen && fatNow != null) "%" else "",
            bigDecimals = if (teen || fatNow == null) 0 else 1,
            caption = if (!teen && fatNow != null) "body fat today" else "workouts so far",
            photoId = if (todayPair) latestPhoto else null,
            beforePhotoId = if (todayPair) firstPhoto else null,
            bodyFat = fatNow,
        )

        // Ahead: the goal. Never for a teen.
        val target = input.targetBodyFat
        var projection = emptyList<Pair<Long, Double>>()
        if (!teen && target != null && fatNow != null) {
            val by = input.targetEpochDay?.takeIf { it > today }
            val toGo = fatNow - target
            val weeks = by?.let { ((it - today + 6) / 7).toInt() }
            if (by != null && toGo > 0) projection = listOf(today to fatNow, by to target)
            chapters += StoryChapter(
                kind = ChapterKind.AHEAD,
                epochDay = by ?: today,
                title = "Ahead",
                stats = buildList {
                    add(StoryStat("Goal", target, "%", 1))
                    if (toGo > 0) add(StoryStat("To go", toGo, "%", 1))
                    weeks?.let { add(StoryStat("Weeks left", it.toDouble(), "", 0)) }
                },
                badges = listOf("Goal"),
                coachLine = when {
                    toGo <= 0 -> "Goal reached. Now hold it."
                    weeks != null && weeks > 0 -> "${Decimals.fixed(toGo, 1)}% to go in $weeks ${if (weeks == 1) "week" else "weeks"}. About ${Decimals.fixed(toGo / weeks, 2)}% a week."
                    else -> "${Decimals.fixed(toGo, 1)}% to go. One week at a time."
                },
                big = if (toGo > 0) toGo else target,
                bigUnit = "%",
                bigDecimals = 1,
                caption = if (toGo > 0) "to your goal" else "goal reached",
                bodyFat = target.takeIf { by != null },
                weeksLeft = weeks,
            )
        }

        val sorted = chapters.sortedWith(compareBy({ it.epochDay }, { ORDER.indexOf(it.kind) }))

        return Story(
            chapters = sorted,
            subtitle = subtitle(teen, fat0, fatNow, scans.size, workouts.size, records.size),
            startBodyFat = fat0, nowBodyFat = fatNow,
            startWeight = weight0, nowWeight = weightNow,
            startLean = lean0, nowLean = leanNow,
            workouts = workouts.size, records = records.size, checkIns = scans.size,
            projection = projection,
            firstPhotoId = firstPhoto, latestPhotoId = latestPhoto,
        )
    }

    /** "From 24.1% to 19.8% body fat, 32 workouts, 6 records". What has not happened yet is left out. */
    fun subtitle(teen: Boolean, fat0: Double?, fatNow: Double?, checkIns: Int, workouts: Int, records: Int): String {
        val start = when {
            teen || fat0 == null || fatNow == null -> count(checkIns, "check-in", "check-ins")
            checkIns < 2 -> "Starting at ${Decimals.fixed(fat0, 1)}% body fat"
            else -> "From ${Decimals.fixed(fat0, 1)}% to ${Decimals.fixed(fatNow, 1)}% body fat"
        }
        return listOfNotNull(
            start,
            count(workouts, "workout", "workouts").takeIf { workouts > 0 },
            count(records, "record", "records").takeIf { records > 0 },
        ).joinToString(", ")
    }

    /** A change with its sign, using a true minus sign. */
    fun signed(value: Double, decimals: Int): String {
        val text = Decimals.fixed(abs(value), decimals)
        val zero = text.all { it == '0' || it == '.' }
        return when {
            zero -> text
            value > 0 -> "+$text"
            else -> "\u2212$text"
        }
    }

    /** The trend's level on [day]: the last point on or before it, null before the first. */
    fun at(points: List<Pair<Long, Double>>, day: Long): Double? =
        points.lastOrNull { it.first <= day }?.second

    private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

    private fun monthLine(fatDelta: Double?, leanDelta: Double?, today: Boolean = false): String {
        val since = if (today) "since day one" else "than day one"
        return when {
            fatDelta == null -> if (today) "Every check-in adds a page. Keep going." else "Another month on the record. Keep going."
            fatDelta <= -NOISE && leanDelta != null && leanDelta >= NOISE ->
                "${Decimals.fixed(-fatDelta, 1)}% less body fat and ${Decimals.fixed(leanDelta, 1)} kg more lean mass $since."
            fatDelta <= -NOISE -> if (today) "Down ${Decimals.fixed(-fatDelta, 1)}% body fat since day one. The work shows." else "${Decimals.fixed(-fatDelta, 1)}% less body fat than day one. Keep the rhythm."
            fatDelta >= NOISE -> "Up ${Decimals.fixed(fatDelta, 1)}% $since. One month is one page. Same light next scan."
            else -> "Holding steady against day one. Consistency sets up the next drop."
        }
    }

    private fun teenLine(workoutsInMonth: Int): String = when (workoutsInMonth) {
        0 -> "A quiet month. The next session starts the next chapter."
        1 -> "1 workout this month. Build on it."
        else -> "$workoutsInMonth workouts this month. Strong habits."
    }

    private fun todayTeenLine(checkIns: Int, workouts: Int): String =
        "${count(checkIns, "check-in", "check-ins")} and ${count(workouts, "workout", "workouts")} so far. Keep showing up."
}
