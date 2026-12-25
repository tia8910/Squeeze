package com.squeeze.core.games

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/** One square of the board. A [star] joins any chain. [id] stays with it while it falls. */
class PumpTile internal constructor(val muscle: Int, val id: Int, val star: Boolean = false)

/** @param out the moves are used up */
class PumpMove(val points: Int, val levelUp: Boolean, val star: Boolean, val out: Boolean)

/**
 * The muscle chain: a finger joins neighbours of one muscle, and the longer the chain the better.
 *
 * A muscle that just worked pays little, one move of rest brings it back and two make it pay
 * double, so the question is always which muscle now and which one next.
 */
class PumpBoard(private val random: Random = Random.Default) {
    private var made = 0
    private fun fresh() = PumpTile(random.nextInt(MUSCLES), ++made)

    var tiles: Array<PumpTile> = Array(CELLS) { fresh() }
        private set
    var level = 1
        private set
    var points = 0
        private set
    var total = 0
        private set
    var moves = FIRST_MOVES
        private set
    /** Moves each muscle has rested, up to two. */
    private val rest = IntArray(MUSCLES) { 2 }

    init {
        while (!canPlay()) tiles = Array(CELLS) { fresh() }
    }

    /** Points this level asks for. */
    val need: Int get() = (230 * 1.17.pow(level - 1) / 10).roundToInt() * 10

    fun multiplier(muscle: Int): Double = PAY[rest[muscle]]
    fun rested(muscle: Int): Int = rest[muscle]

    fun near(a: Int, b: Int) = a != b && abs(a % SIDE - b % SIDE) <= 1 && abs(a / SIDE - b / SIDE) <= 1

    /** The chain's muscle; null while it is only stars. */
    fun muscle(chain: List<Int>): Int? = chain.firstOrNull { !tiles[it].star }?.let { tiles[it].muscle }

    fun fits(chain: List<Int>, i: Int): Boolean {
        if (i in chain || chain.isNotEmpty() && !near(chain.last(), i)) return false
        val muscle = muscle(chain)
        return tiles[i].star || muscle == null || tiles[i].muscle == muscle
    }

    fun worth(chain: List<Int>): Int {
        if (chain.size < SHORTEST) return 0
        val pay = muscle(chain)?.let(::multiplier) ?: PAY.last()
        return (chain.size * (chain.size - 1) * 2 * pay).roundToInt()
    }

    /** Plays [chain], which must be one that [fits] allowed; null when it is too short to count. */
    fun play(chain: List<Int>): PumpMove? {
        if (chain.size < SHORTEST || moves <= 0) return null
        val muscle = muscle(chain)
        val worth = worth(chain)
        val star = if (chain.size >= STAR_AT) chain.last() else -1
        points += worth
        total += worth
        moves--
        for (m in rest.indices) rest[m] = if (m == muscle) 0 else min(2, rest[m] + 1)

        val board = arrayOfNulls<PumpTile>(CELLS)
        tiles.forEachIndexed { i, t -> if (i !in chain) board[i] = t }
        if (star >= 0) board[star] = PumpTile(random.nextInt(MUSCLES), ++made, star = true)
        for (x in 0 until SIDE) {
            val column = (SIDE - 1 downTo 0).mapNotNull { board[it * SIDE + x] }
            for (k in 0 until SIDE) board[(SIDE - 1 - k) * SIDE + x] = column.getOrNull(k) ?: fresh()
        }
        tiles = Array(CELLS) { board[it]!! }
        while (!canPlay()) tiles = Array(CELLS) { fresh() }

        val up = points >= need
        if (up) {
            points -= need
            level++
            moves = min(MOST_MOVES, moves + LEVEL_MOVES)
        }
        return PumpMove(worth, up, star >= 0, moves <= 0)
    }

    private fun canPlay(): Boolean = chains(SHORTEST, 1).isNotEmpty()

    /** Chains on the board of up to [longest] squares, no more than [limit] of them. */
    fun chains(longest: Int, limit: Int = 4_000): List<List<Int>> {
        val out = ArrayList<List<Int>>()
        fun grow(chain: List<Int>) {
            if (out.size >= limit) return
            if (chain.size >= SHORTEST) out += chain
            if (chain.size >= longest) return
            for (i in 0 until CELLS) if (fits(chain, i)) grow(chain + i)
        }
        for (i in 0 until CELLS) grow(listOf(i))
        return out
    }

    companion object {
        const val SIDE = 6
        const val CELLS = SIDE * SIDE
        const val MUSCLES = 5
        const val SHORTEST = 3
        const val STAR_AT = 6
        const val LEVEL_MOVES = 9
        private const val FIRST_MOVES = 12
        private const val MOST_MOVES = 18
        private val PAY = doubleArrayOf(.4, 1.0, 2.0)
    }
}
