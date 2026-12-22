package com.squeeze.core.timer

import kotlin.math.abs

enum class CountdownCueKind {
    /** Three, two, one before the clock starts; [CountdownCue.count] says which. */
    COUNT,
    GO,
    HALF,

    /** One minute left. */
    MINUTE,

    /** Ten seconds left, then a pip on each of the last three. */
    TEN,
    PIP,
    DONE,
}

data class CountdownCue(val kind: CountdownCueKind, val atMs: Long, val count: Int = 0)

/**
 * A set length that runs down to nothing, for as many rounds as the user can do in it. Like
 * [IntervalPlan] it is asked where it is, and never counts ticks itself.
 */
data class CountdownPlan(val lengthS: Int, val leadInMs: Long = INTERVAL_LEAD_IN_MS) {
    val lengthMs: Long get() = lengthS.coerceIn(MIN_S, MAX_S) * 1000L
    val totalMs: Long get() = leadInMs + lengthMs

    /** Time left on the clock [ms] after the start; the whole length during the get ready. */
    fun leftMs(ms: Long): Long = (totalMs - ms).coerceIn(0L, lengthMs)

    /** Time worked so far, the get ready left out. */
    fun workedMs(ms: Long): Long = (ms - leadInMs).coerceIn(0L, lengthMs)

    fun phaseAt(ms: Long): IntervalPhase = when {
        ms < leadInMs -> IntervalPhase(PhaseKind.READY, 1, 0, leadInMs, leadInMs - ms.coerceAtLeast(0L))
        ms >= totalMs -> IntervalPhase(PhaseKind.DONE, 1, Int.MAX_VALUE, 1L, 0L)
        else -> IntervalPhase(PhaseKind.WORK, 1, 1, lengthMs, totalMs - ms)
    }

    private val cues: List<CountdownCue> = buildList {
        for (k in 3 downTo 1) if (k * 1000L < leadInMs) add(CountdownCue(CountdownCueKind.COUNT, leadInMs - k * 1000L, k))
        add(CountdownCue(CountdownCueKind.GO, leadInMs))
        // Short clocks have no middle worth calling; the calls never crowd each other.
        if (lengthMs >= 120_000L) add(CountdownCue(CountdownCueKind.HALF, leadInMs + lengthMs / 2))
        if (lengthMs > 180_000L) add(CountdownCue(CountdownCueKind.MINUTE, totalMs - 60_000L))
        if (lengthMs >= 30_000L) add(CountdownCue(CountdownCueKind.TEN, totalMs - 10_000L))
        for (k in 3 downTo 1) if (k * 1000L < lengthMs) add(CountdownCue(CountdownCueKind.PIP, totalMs - k * 1000L, k))
        add(CountdownCue(CountdownCueKind.DONE, totalMs))
    }.sortedBy { it.atMs }

    /** The cues after [fromMs] up to and including [toMs], in time order. */
    fun cuesBetween(fromMs: Long, toMs: Long): List<CountdownCue> = cues.filter { it.atMs > fromMs && it.atMs <= toMs }

    companion object {
        const val MIN_S = 10
        const val MAX_S = 3_600
        val PRESETS_S = listOf(60, 300, 600, 720, 900, 1200)

        fun stepUp(s: Int): Int = (s + stepAt(s)).coerceAtMost(MAX_S)
        fun stepDown(s: Int): Int = (s - stepAt(s - 1)).coerceAtLeast(MIN_S)
        private fun stepAt(s: Int) = if (s < 60) 10 else if (s < 300) 30 else 60
    }
}

/** A well known way to train by the clock: its name and its work, break and rounds. */
data class TimerRecipe(val name: String, val detail: String, val plan: IntervalPlan) {
    companion object {
        val ALL = listOf(
            TimerRecipe("Tabata", "20 on, 10 off, 8 rounds", IntervalPlan(20, 10, 8)),
            TimerRecipe("Every minute", "A set at the top of each minute, 10 rounds", IntervalPlan(60, 0, 10)),
            TimerRecipe("HIIT", "40 on, 20 off, 10 rounds", IntervalPlan(40, 20, 10)),
            TimerRecipe("Boxing", "3 minutes on, 1 off, 5 rounds", IntervalPlan(180, 60, 5)),
            TimerRecipe("Circuit", "45 on, 15 off, 12 rounds", IntervalPlan(45, 15, 12)),
            TimerRecipe("Plank", "30 on, 30 off, 4 rounds", IntervalPlan(30, 30, 4)),
        )
    }
}

/**
 * What a stopwatch's laps say.
 *
 * @param steady 0 to 100, how even the laps were
 * @param fade how much slower the second half was than the first, as a share; below 0 is faster
 */
data class LapStats(val average: Long, val best: Int, val slowest: Int, val steady: Int, val fade: Double) {
    /** One line on the pacing; null when it is too early to say. */
    val line: String?
        get() = when {
            fade > 0.06 -> "You slowed down in the second half. Start a little easier."
            fade < -0.03 -> "You finished faster than you started. Strong."
            steady >= 95 -> "Very even pace. Well judged."
            else -> null
        }

    companion object {
        /** Null under three laps. */
        fun of(laps: List<Long>): LapStats? {
            if (laps.size < 3) return null
            val mean = laps.average()
            if (mean <= 0) return null
            val off = laps.sumOf { abs(it - mean) } / laps.size / mean
            val half = laps.size / 2
            val first = laps.take(half).average()
            val second = laps.takeLast(half).average()
            return LapStats(
                average = mean.toLong(),
                best = laps.indices.minBy { laps[it] },
                slowest = laps.indices.maxBy { laps[it] },
                steady = ((1 - off) * 100).toInt().coerceIn(0, 100),
                fade = if (first > 0) second / first - 1 else 0.0,
            )
        }
    }
}
