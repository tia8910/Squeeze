package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * One read of the muscle groups from one photo or camera frame.
 *
 * @param looks how many framings of each group were averaged into it
 */
data class MuscleRead(val scores: Map<MuscleGroup, Double>, val looks: Int)

/** A score settled from several reads, and how far it may be off, both on the 0 to 1 scale. */
data class SettledScore(val value: Double, val error: Double)

/**
 * Several reads of the same body, moments apart, settled into one.
 *
 * Measured on the shipped model: nudging where a crop lands by a few per cent moves a single
 * look at a muscle by 9 points and the average of four looks by 6.6. Two photos taken a second
 * apart are nudged separately, so averaging across them removes what averaging within one
 * cannot. Each read counts by how steady it is, and one that disagrees with the rest is left out.
 */
object MuscleFusion {

    // From the two measurements above: 0.089² for one look and 0.066² for four.
    private const val PER_SHOT = 0.0032
    private const val PER_LOOK = 0.0047

    /** What every shot of one moment shares, light and clothing, which no averaging removes. */
    private const val SHARED = 0.03

    /** With three reads or more, one this far from the middle is a bad crop, not a muscle. */
    private const val OUTLIER = 0.2

    /** How uncertain one read of [looks] looks is. */
    fun lookVariance(looks: Int): Double = PER_SHOT + PER_LOOK / looks.coerceAtLeast(1)

    /** @param reads each value with how many looks went into it */
    fun settle(reads: List<Pair<Double, Int>>): SettledScore? {
        val known = reads.filter { it.first.isFinite() }
        if (known.isEmpty()) return null
        val kept = if (known.size < 3) {
            known
        } else {
            val middle = known.map { it.first }.sorted().let { v ->
                if (v.size % 2 == 1) v[v.size / 2] else (v[v.size / 2 - 1] + v[v.size / 2]) / 2
            }
            known.filter { abs(it.first - middle) <= OUTLIER }.ifEmpty { known }
        }
        val weights = kept.map { 1.0 / lookVariance(it.second) }
        val total = weights.sum()
        val value = kept.indices.sumOf { kept[it].first * weights[it] } / total
        return SettledScore(value.coerceIn(0.0, 1.0), sqrt(1.0 / total + SHARED * SHARED))
    }

    /** Every group any of [reads] saw, settled. */
    fun combine(reads: List<MuscleRead>): Map<MuscleGroup, SettledScore> =
        reads.flatMap { it.scores.keys }.toSet().mapNotNull { group ->
            settle(reads.mapNotNull { r -> r.scores[group]?.let { it to r.looks } })?.let { group to it }
        }.toMap()

    /** How far two close reads may differ and still say the same. */
    private const val AGREE = 0.06

    /** Three live looks or one full photo reach this; after it another read moves the score a few points at most. */
    private const val SETTLED = 0.062

    /** The last two reads say the same about every group, so another would change nothing. */
    fun agree(reads: List<MuscleRead>): Boolean {
        if (reads.size < 2) return false
        val (a, b) = reads.takeLast(2)
        val shared = a.scores.keys.intersect(b.scores.keys)
        return shared.isNotEmpty() && shared == a.scores.keys.union(b.scores.keys) && shared.all { abs(a.scores.getValue(it) - b.scores.getValue(it)) <= AGREE }
    }

    fun settled(s: SettledScore): Boolean = s.error <= SETTLED

    /** Left and right of a pair, each settled over [reads]; null unless a read saw both. */
    fun sides(reads: List<Pair<List<Double>, Int>>): Pair<Double, Double>? {
        val both = reads.filter { it.first.size == 2 }
        val left = settle(both.map { it.first[0] to it.second }) ?: return null
        val right = settle(both.map { it.first[1] to it.second }) ?: return null
        return left.value to right.value
    }
}
