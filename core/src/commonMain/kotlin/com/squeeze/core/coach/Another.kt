package com.squeeze.core.coach

import kotlin.random.Random

/**
 * One of [pool], other than [last] when there is another. A pool of one gives that one again:
 * asking for "a different one" there has no answer, and asking anyway closed the app in the
 * middle of a scan, the second time the coach had to say a line he knows only one way.
 *
 * @return null only when [pool] is empty
 */
fun <T> another(pool: List<T>, last: T?, random: Random = Random): T? =
    pool.filter { it != last }.randomOrNull(random) ?: pool.randomOrNull(random)
