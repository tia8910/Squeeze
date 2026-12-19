package com.squeeze.core.timer

/*
 * The interval timer's clock: work, break and rounds, worked out from the time since the
 * session started. Nothing here counts ticks. Whatever keeps time (a service, a screen, a
 * process brought back after it was stopped) asks where the session is at a moment, and which
 * cues fell between two moments, so a late or skipped check never shifts the plan.
 *
 * Plain Kotlin, no platform types, so it runs in the app and in tests alike.
 */

/** The get ready before the first round: one quiet second, then three, two, one, go. */
const val INTERVAL_LEAD_IN_MS: Long = 4_000L

/** Rounds of 0: the session runs until it is stopped. */
const val UNLIMITED_ROUNDS: Int = 0

/** How long before a round the coach calls it, when the break is long enough. */
const val CALL_AHEAD_MS: Long = 7_000L

/** The shortest break that still has room for "Get ready for round 3" before the count. */
const val CALL_MIN_BREAK_MS: Long = 10_000L

enum class PhaseKind { READY, WORK, BREAK, DONE }

/**
 * Where a session is at one moment. [index] is unique per phase and rises as the session goes
 * on (0 for the get ready, then 1, 2, 3 for work, break, work...), so a change of phase is a
 * change of index. [lengthMs] and [leftMs] are for this phase alone.
 */
data class IntervalPhase(
    val kind: PhaseKind,
    val round: Int,
    val index: Int,
    val lengthMs: Long,
    val leftMs: Long,
) {
    val doneMs: Long get() = lengthMs - leftMs

    /** How far through this phase, 0 to 1. */
    val progress: Float get() = if (lengthMs <= 0L) 1f else (doneMs.toFloat() / lengthMs).coerceIn(0f, 1f)
}

enum class CueKind {
    /** A work phase starts: the bell, and "Go". */
    WORK,

    /** A break starts after [Cue.round]: "Break. One minute." */
    BREAK,

    /** The coach calls the next round during a break: "Get ready for round 3". */
    CALL,

    /** Three, two, one before a work phase; [Cue.count] says which. */
    COUNT,

    /** The last three seconds of a work phase, a pip each; [Cue.count] says which. */
    WARN,

    /** The last round is over. */
    DONE,
}

/** Something to say or ring at [atMs] into the session. */
data class Cue(val kind: CueKind, val round: Int, val atMs: Long, val count: Int = 0)

/** Work, break and rounds for an interval session. [rounds] of 0 runs until stopped. */
data class IntervalPlan(
    val workS: Int,
    val breakS: Int,
    val rounds: Int = UNLIMITED_ROUNDS,
    val leadInMs: Long = INTERVAL_LEAD_IN_MS,
) {
    val unlimited: Boolean get() = rounds <= 0

    val workMs: Long get() = workS.coerceAtLeast(1) * 1000L
    val breakMs: Long get() = breakS.coerceAtLeast(0) * 1000L
    private val cycleMs: Long get() = workMs + breakMs

    /** The whole session from the first second of the get ready, or null when it has no end. */
    val totalMs: Long?
        get() = if (unlimited) null else leadInMs + rounds * workMs + (rounds - 1) * breakMs

    /** When round [round]'s work starts. */
    fun workStartMs(round: Int): Long = leadInMs + (round - 1).toLong() * cycleMs

    /** When round [round]'s work ends (and its break, if any, starts). */
    fun workEndMs(round: Int): Long = workStartMs(round) + workMs

    private fun hasRound(round: Int) = round >= 1 && (unlimited || round <= rounds)

    /** Where the session is [ms] after it started. */
    fun phaseAt(ms: Long): IntervalPhase {
        val at = ms.coerceAtLeast(0L)
        if (at < leadInMs) return IntervalPhase(PhaseKind.READY, 1, 0, leadInMs, leadInMs - at)
        val total = totalMs
        if (total != null && at >= total) return IntervalPhase(PhaseKind.DONE, rounds, Int.MAX_VALUE, 1L, 0L)
        val t = at - leadInMs
        val roundIndex = t / cycleMs
        val within = t - roundIndex * cycleMs
        val round = (roundIndex + 1).coerceAtMost(Int.MAX_VALUE / 2L).toInt()
        return if (within < workMs) {
            IntervalPhase(PhaseKind.WORK, round, 2 * round - 1, workMs, workMs - within)
        } else {
            IntervalPhase(PhaseKind.BREAK, round, 2 * round, breakMs, cycleMs - within)
        }
    }

    /** The round under way (or coming up, in a break or the get ready) at [ms]. */
    private fun roundNear(ms: Long): Int {
        if (ms < leadInMs) return 1
        return ((ms - leadInMs) / cycleMs + 1).coerceAtMost(Int.MAX_VALUE / 2L).toInt()
    }

    /** Every cue that belongs to round [round], in time order. */
    private fun cuesOf(round: Int): List<Cue> {
        if (!hasRound(round)) return emptyList()
        val start = workStartMs(round)
        val end = workEndMs(round)
        // The gap before this round's work: the get ready, or the break after the round before.
        val gap = if (round == 1) leadInMs else breakMs
        val last = !unlimited && round == rounds
        return buildList {
            if (round > 1 && gap >= CALL_MIN_BREAK_MS) add(Cue(CueKind.CALL, round, start - CALL_AHEAD_MS))
            for (k in 3 downTo 1) {
                if (k * 1000L < gap) add(Cue(CueKind.COUNT, round, start - k * 1000L, k))
            }
            add(Cue(CueKind.WORK, round, start))
            for (k in 3 downTo 1) {
                if (k * 1000L < workMs) add(Cue(CueKind.WARN, round, end - k * 1000L, k))
            }
            when {
                last -> add(Cue(CueKind.DONE, round, end))
                breakMs > 0L -> add(Cue(CueKind.BREAK, round, end))
            }
        }
    }

    /**
     * The cues after [fromMs] and up to and including [toMs], in time order. A keeper of time
     * calls this with the last moment it looked and the moment now; a cue is never in two
     * answers, and none is lost however unevenly it looks.
     */
    fun cuesBetween(fromMs: Long, toMs: Long): List<Cue> {
        if (toMs <= fromMs) return emptyList()
        val first = roundNear(fromMs)
        // A round's call and count come before its work starts, so look one round further.
        var lastRound = roundNear(toMs + CALL_AHEAD_MS) + 1
        if (!unlimited) lastRound = lastRound.coerceAtMost(rounds)
        // A huge jump is a caller's mistake; keep the work bounded.
        lastRound = lastRound.coerceAtMost(first + MAX_ROUNDS_PER_CALL)
        val out = ArrayList<Cue>()
        for (r in first..lastRound) {
            for (cue in cuesOf(r)) if (cue.atMs > fromMs && cue.atMs <= toMs) out += cue
        }
        out.sortBy { it.atMs }
        return out
    }

    /** Rounds whose work is over at [ms]. */
    fun roundsDone(ms: Long): Int {
        if (ms < leadInMs + workMs) return 0
        val done = ((ms - leadInMs - workMs) / cycleMs + 1).coerceAtMost(Int.MAX_VALUE / 2L).toInt()
        return if (unlimited) done else done.coerceAtMost(rounds)
    }

    companion object {
        private const val MAX_ROUNDS_PER_CALL = 200

        /** The quick picks: work and break in seconds. */
        val PRESETS: List<IntervalPlan> = listOf(
            IntervalPlan(30, 30),
            IntervalPlan(60, 60),
            IntervalPlan(120, 60),
            IntervalPlan(180, 60),
        )

        const val MIN_WORK_S = 5
        const val MAX_WORK_S = 1_800
        const val MAX_BREAK_S = 600
        const val MAX_ROUNDS = 99

        /** The next work or break length up from [s]: fine steps for short times, wider for long. */
        fun stepUp(s: Int): Int = s + stepAt(s)

        /** The next length down from [s]. */
        fun stepDown(s: Int): Int = (s - stepAt(s - 1)).coerceAtLeast(0)

        private fun stepAt(s: Int): Int = when {
            s < 60 -> 5
            s < 300 -> 15
            else -> 30
        }
    }
}

/** The words the coach says around a round. English, no digits in durations, plain to read. */
object IntervalWords {
    private val small = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val tens = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    /** 0 to 99 in words: 45 is "forty five". */
    fun number(n: Int): String {
        if (n < 0 || n > 99) return n.toString()
        if (n < 20) return small[n]
        val t = tens[n / 10]
        return if (n % 10 == 0) t else t + " " + small[n % 10]
    }

    private fun capital(s: String) = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)

    /** 60 is "One minute", 90 "One minute thirty", 45 "Forty five seconds". */
    fun duration(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        val m = s / 60
        val r = s % 60
        val text = when {
            m == 0 -> number(r) + if (r == 1) " second" else " seconds"
            r == 0 -> number(m) + if (m == 1) " minute" else " minutes"
            else -> number(m) + (if (m == 1) " minute " else " minutes ") + number(r)
        }
        return capital(text)
    }

    /** What the coach says as a break starts: "Break. One minute." */
    fun breakLine(breakS: Int): String = "Break. " + duration(breakS) + "."

    /** What the coach says near the end of a break: "Get ready for round 3." */
    fun callLine(round: Int): String = "Get ready for round $round."

    /** 83 seconds as "1:23"; a countdown rounds up so a phase does not show 0:00 before it ends. */
    fun clock(ms: Long, roundUp: Boolean = true): String {
        val total = if (roundUp) (ms.coerceAtLeast(0L) + 999) / 1000 else ms.coerceAtLeast(0L) / 1000
        val h = total / 3600
        val m = (total / 60) % 60
        val s = total % 60
        val ss = if (s < 10) "0$s" else "$s"
        return if (h > 0) {
            val mm = if (m < 10) "0$m" else "$m"
            "$h:$mm:$ss"
        } else {
            "$m:$ss"
        }
    }

    /** A length picked in the editor: 45 as "45s", 60 as "1m", 90 as "1:30". */
    fun short(seconds: Int): String {
        val m = seconds / 60
        val r = seconds % 60
        return when {
            m == 0 -> "${r}s"
            r == 0 -> "${m}m"
            else -> "$m:" + (if (r < 10) "0$r" else "$r")
        }
    }
}
