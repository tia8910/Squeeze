package com.squeeze.core.games

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** One gym plate in the bowl. [kind] is its place in [PlateBowl.KG]. */
class BowlPlate internal constructor(var x: Float, var y: Float, val kind: Int) {
    val radius = PlateBowl.RADIUS[kind]
    var age = 0f
        internal set
    internal var vx = 0f
    internal var vy = 0f
    internal var px = x
    internal var py = y
    internal var gone = false
}

/** Two plates became one: where, which, what it scored and how many merges in a row it was. */
class Merge(val x: Float, val y: Float, val kind: Int, val points: Int, val combo: Int)

/**
 * The plate game: plates fall into a bowl, and two equal ones that touch become the next weight.
 *
 * The plates are circles that push each other apart, a heavy one giving way less than a light one.
 * Time only moves through [step], so a game plays the same whatever draws it.
 */
class PlateBowl(private val random: Random = Random.Default) {
    val plates = ArrayList<BowlPlate>()
    var score = 0
        private set
    var heaviest = 0
        private set
    var merges = 0
        private set
    /** Merges not yet shown. The screen takes them with [take]. */
    private val news = ArrayList<Merge>()
    private var combo = 0
    private var since = 9f
    private var over = 0f

    /** How close the bowl is to being lost, 0 to 1. */
    val danger: Float get() = (over / LOST_AFTER).coerceIn(0f, 1f)

    /** The next plate to drop: the light ones, the lightest most often. */
    fun next(): Int {
        val r = random.nextFloat()
        return if (r < .30f) 0 else if (r < .58f) 1 else if (r < .82f) 2 else if (r < .95f) 3 else 4
    }

    fun drop(x: Float, kind: Int) {
        val r = RADIUS[kind]
        // A hair off centre, so plates dropped on one spot do not balance on each other.
        val at = x + (random.nextFloat() - .5f) * .4f
        plates += BowlPlate(at.coerceIn(r, WIDE - r), LINE - 22f, kind).also { it.vy = 60f }
    }

    fun take(): List<Merge> = news.toList().also { news.clear() }

    /** Moves everything on by [dt] seconds. True once plates have stood over the line too long. */
    fun step(dt: Float): Boolean {
        val h = dt / SLICES
        since += dt
        if (since > COMBO_S) combo = 0
        repeat(SLICES) { slice(h) }
        val high = plates.any { it.age > 1f && it.y - it.radius < LINE && abs(it.vy) < 120f }
        over = if (high) over + dt else max(0f, over - dt * 2)
        return over > LOST_AFTER
    }

    private fun slice(h: Float) {
        for (p in plates) {
            p.age += h
            p.vy += 1500f * h
            p.vx *= .995f
            p.px = p.x
            p.py = p.y
            p.x += p.vx * h
            p.y += p.vy * h
        }
        repeat(ROUNDS) {
            var i = 0
            while (i < plates.size) {
                val a = plates[i]
                var j = i + 1
                while (j < plates.size && !a.gone) {
                    val c = plates[j]
                    if (!c.gone) touch(a, c)
                    j++
                }
                i++
            }
            plates.removeAll { it.gone }
            for (p in plates) {
                p.x = p.x.coerceIn(p.radius, WIDE - p.radius)
                if (p.y > TALL - p.radius) p.y = TALL - p.radius
            }
        }
        for (p in plates) {
            p.vx = ((p.x - p.px) / h * .985f).coerceIn(-900f, 900f).let { if (abs(it) < 3f) 0f else it }
            p.vy = ((p.y - p.py) / h * .985f).coerceIn(-700f, 900f)
        }
    }

    private fun touch(a: BowlPlate, c: BowlPlate) {
        val dx = c.x - a.x
        val dy = c.y - a.y
        val reach = a.radius + c.radius
        val d2 = dx * dx + dy * dy
        if (d2 >= (reach + .6f) * (reach + .6f)) return
        if (a.kind == c.kind && a.kind < KG.lastIndex) return join(a, c)
        val d = max(.01f, sqrt(d2))
        if (d >= reach) return
        val give = c.radius * c.radius / (a.radius * a.radius + c.radius * c.radius)
        val push = (reach - d) * .9f / d
        a.x -= dx * push * give
        a.y -= dy * push * give
        c.x += dx * push * (1 - give)
        c.y += dy * push * (1 - give)
    }

    private fun join(a: BowlPlate, c: BowlPlate) {
        a.gone = true
        c.gone = true
        combo = if (since < COMBO_S) combo + 1 else 1
        since = 0f
        val kind = a.kind + 1
        val r = RADIUS[kind]
        val made = BowlPlate(((a.x + c.x) / 2).coerceIn(r, WIDE - r), min(TALL - r, (a.y + c.y) / 2), kind)
        made.age = JOINED_AGE
        val points = (KG[kind] * (1 + (combo - 1) * .5)).roundToInt()
        score += points
        merges++
        heaviest = max(heaviest, kind)
        plates += made
        news += Merge(made.x, made.y, kind, points, combo)
    }

    /** The squeeze: the two lightest weights in the bowl are crushed. Returns what went. */
    fun squeeze(): List<BowlPlate> {
        val lightest = plates.minOfOrNull { it.kind } ?: return emptyList()
        val crushed = plates.filter { it.kind <= lightest + 1 }
        plates.removeAll(crushed.toSet())
        return crushed
    }

    companion object {
        /** Each one is two of the one before it. */
        val KG = doubleArrayOf(1.25, 2.5, 5.0, 10.0, 20.0, 40.0, 80.0, 160.0, 320.0, 640.0)
        val RADIUS = floatArrayOf(15f, 20f, 26f, 33f, 41f, 50f, 60f, 71f, 83f, 96f)
        const val WIDE = 300f
        const val TALL = 400f
        /** Plates resting above this height lose the game. */
        const val LINE = 58f
        /** A plate made by a merge starts at this age, for the screen to show it grow. */
        const val JOINED_AGE = .5f
        /** Merges for one more squeeze. */
        const val SQUEEZE_EVERY = 14
        private const val COMBO_S = 1.1f
        private const val LOST_AFTER = 1.6f
        private const val SLICES = 4
        private const val ROUNDS = 4

        fun label(kind: Int): String = KG[kind].let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
    }
}
