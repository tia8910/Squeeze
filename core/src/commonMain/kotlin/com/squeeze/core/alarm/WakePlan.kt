package com.squeeze.core.alarm

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * When the alarm rings: a time, the days, and days with a time of their own.
 *
 * @param minutes after midnight, on every day without its own
 * @param days Monday is 1
 * @param skip one day, as an epoch day, that is let off
 */
data class WakePlan(
    val minutes: Int,
    val days: Set<Int>,
    val own: Map<Int, Int> = emptyMap(),
    val skip: Long? = null,
) {
    fun minutesOn(weekday: Int): Int = own[weekday] ?: minutes

    /**
     * The next ring after [minuteNow] on [today], as an epoch day and minutes after midnight.
     * Looks two weeks ahead, so a skipped weekly alarm still finds the next one.
     */
    fun next(today: Long, minuteNow: Int): Pair<Long, Int>? {
        for (d in 0..14) {
            val day = today + d
            val weekday = weekday(day)
            if (weekday !in days || day == skip) continue
            val at = minutesOn(weekday)
            if (d > 0 || at > minuteNow) return day to at
        }
        return null
    }

    companion object {
        /** Monday 1 to Sunday 7. Epoch day 0 was a Thursday. */
        fun weekday(epochDay: Long): Int = ((epochDay + 3) % 7 + 7).toInt() % 7 + 1

        /** When to be in bed for [sleepMinutes] before [wake], with a quarter of an hour to fall asleep. */
        fun bedtime(wake: Int, sleepMinutes: Int): Int = ((wake - sleepMinutes - FALL_ASLEEP) % DAY + DAY) % DAY

        private const val FALL_ASLEEP = 15
        private const val DAY = 24 * 60
    }
}

/**
 * Counts squats from the phone in the hand: down is a drop in the pull on the phone, up is a
 * push. A shake is far too quick to pass for one, and standing still counts nothing.
 */
class SquatCounter {
    var count = 0
        private set

    private var gravity = 9.81
    private var smooth = 0.0
    private var lastMs = -1L
    private var downAt = -1L
    private var lastRep = -10_000L

    /** One reading of the accelerometer, m/s². True when it completes a squat. */
    fun add(x: Double, y: Double, z: Double, ms: Long): Boolean {
        val pull = sqrt(x * x + y * y + z * z)
        val dt = if (lastMs < 0) 0.02 else ((ms - lastMs) / 1000.0).coerceIn(0.001, 0.1)
        lastMs = ms
        gravity += (pull - gravity) * (dt / GRAVITY_S)
        smooth += (pull - gravity - smooth) * (dt / (SMOOTH_S + dt))
        if (smooth < -PUSH) {
            if (downAt < 0) downAt = ms
        }
        if (downAt >= 0 && ms - downAt > LONGEST_MS) downAt = -1
        if (downAt >= 0 && smooth > PUSH) {
            val took = ms - downAt
            downAt = -1
            if (took >= SHORTEST_MS && ms - lastRep >= APART_MS) {
                lastRep = ms
                count++
                return true
            }
        }
        return false
    }

    private companion object {
        const val GRAVITY_S = 6.0
        const val SMOOTH_S = 0.16
        const val PUSH = 0.7
        const val SHORTEST_MS = 250L
        const val LONGEST_MS = 2_600L
        const val APART_MS = 900L
    }
}

/** A sum to show the user is awake, worked out from [seed] so it can be tested. */
data class WakeSum(val question: String, val answer: Int) {
    companion object {
        fun of(seed: Int): WakeSum {
            val s = abs(seed)
            val a = 12 + s % 27
            val b = 6 + s / 27 % 33
            return if (s % 3 == 0) WakeSum("${a + b} − $b", a) else WakeSum("$a + $b", a + b)
        }
    }
}
