package com.squeeze.core.workout

/**
 * A session made to fit the time there is.
 *
 * @param pairs small lifts to do back to back, so one's rest is the other's set
 * @param dropped lifts left out for today, in the order they went
 */
data class FittedSession(
    val items: List<PlannedItem>,
    val minutes: Int,
    val pairs: Set<String> = emptySet(),
    val dropped: List<String> = emptyList(),
)

/**
 * Trims a strength session the way a coach does when time is short: pair the small lifts, take
 * sets off them, then off the second line lifts, and leave lifts out last of all. The first big
 * lift stays whatever the clock says. A session that already fits comes back as it was.
 */
object SessionFit {
    private const val WARM_UP_SECONDS = 6 * 60
    private const val SET_SECONDS = 42

    /** Of its own rest, what a lift done back to back with another still costs. */
    private const val PAIRED_REST = 0.45
    private const val MIN_SETS = 2
    private const val KEY_SETS = 3

    fun minutes(items: List<PlannedItem>, pairs: Set<String> = emptySet()): Int {
        val seconds = items.sumOf { i ->
            val p = i.prescription ?: return@sumOf 60.0 * i.minutes.coerceAtLeast(1)
            p.sets * (SET_SECONDS + p.restSeconds * if (i.name in pairs) PAIRED_REST else 1.0) + p.warmupSets * 60 + if (i.compound) 75 else 25
        }
        return ((WARM_UP_SECONDS + seconds) / 60).toInt()
    }

    fun fit(items: List<PlannedItem>, limit: Int): FittedSession {
        var now = items
        var pairs = emptySet<String>()
        val dropped = mutableListOf<String>()
        fun over() = minutes(now, pairs) > limit
        if (!over()) return FittedSession(items, minutes(items))

        val key = items.firstOrNull { it.compound && it.prescription != null }?.name ?: items.firstOrNull { it.prescription != null }?.name
        fun small() = now.filter { it.prescription != null && !it.compound && it.name != key }

        // Two lifts for different muscles; the same muscle twice in a row would only be harder.
        small().let { s ->
            val a = s.firstOrNull() ?: return@let
            val b = s.firstOrNull { it.name != a.name && it.group != a.group } ?: return@let
            pairs = setOf(a.name, b.name)
        }
        fun trim(names: List<String>, to: Int) {
            for (n in names) {
                if (!over()) return
                now = now.map { i -> i.prescription?.takeIf { i.name == n && it.sets > to }?.let { i.with(it.copy(sets = to)) } ?: i }
            }
        }
        fun drop(names: List<String>) {
            for (n in names) {
                if (!over()) return
                now = now.filter { it.name != n }
                dropped += n
            }
        }
        // From the end: what comes first in a session is what matters most in it.
        trim(small().map { it.name }.asReversed(), MIN_SETS)
        drop(now.filter { it.prescription == null }.map { it.name }.asReversed())
        drop(small().filter { !it.weakPoint }.map { it.name }.asReversed())
        val second = now.filter { it.prescription != null && it.name != key }
        trim(second.map { it.name }.asReversed(), MIN_SETS)
        trim(listOfNotNull(key), KEY_SETS)
        drop(second.sortedByDescending { it.weakPoint }.map { it.name }.asReversed())
        trim(listOfNotNull(key), MIN_SETS)

        if (pairs.any { p -> now.none { it.name == p } }) pairs = emptySet()
        return FittedSession(now, minutes(now, pairs), pairs, dropped)
    }

    /** An item with a new prescription, its words on the card kept in step. */
    private fun PlannedItem.with(p: Prescription): PlannedItem = copy(
        prescription = p,
        detail = when (detail) {
            prescription?.summary -> p.summary
            prescription?.shortText -> p.shortText
            else -> detail
        },
    )
}
