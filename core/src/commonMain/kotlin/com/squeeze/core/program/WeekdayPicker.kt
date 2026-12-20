package com.squeeze.core.program

/**
 * Keeps the weekdays the user trains on in step with how many days a week they train.
 *
 * Days are 0 (Monday) to 6 (Sunday). Changing the count on Train reshapes the picked days
 * instead of leaving two answers that disagree: days are added where the week has the
 * longest stretch without training, and removed where they sit closest to another day, so
 * the week stays spread out. Days the user kept are never moved.
 */
object WeekdayPicker {

    fun resize(chosen: Collection<Int>, count: Int): List<Int> {
        val target = count.coerceIn(0, 7)
        val days = chosen.filter { it in 0..6 }.toMutableSet()
        if (days.isEmpty()) return spread(target)
        while (days.size > target) {
            // Drop the day whose removal leaves the most even week; the later day on a tie.
            val drop = days.maxWith(compareBy<Int>({ d -> minGap(days - d) }, { it }))
            days -= drop
        }
        while (days.size < target) {
            // Add a day in the middle of the longest stretch without training; the earlier
            // stretch on a tie.
            val s = days.sorted()
            val start = s.indices.maxWith(compareBy<Int>({ i -> gapAfter(s, i) }, { -it }))
            days += (s[start] + gapAfter(s, start) / 2) % 7
        }
        return days.sorted()
    }

    /** An even spread of [count] days from Monday, for a week with nothing picked yet. */
    fun spread(count: Int): List<Int> {
        val n = count.coerceIn(0, 7)
        return (0 until n).map { i -> (i * 7) / n }.distinct()
    }

    /** The shortest gap between two training days, round the week; 7 for one day or none. */
    private fun minGap(days: Set<Int>): Int {
        if (days.size < 2) return 7
        val s = days.sorted()
        return s.indices.minOf { i -> ((s[(i + 1) % s.size] - s[i]) + 7) % 7 }
    }

    /** Days from the [i]th training day to the next one, round the week; 7 for a single day. */
    private fun gapAfter(sorted: List<Int>, i: Int): Int =
        if (sorted.size == 1) 7 else ((sorted[(i + 1) % sorted.size] - sorted[i]) + 7) % 7
}
