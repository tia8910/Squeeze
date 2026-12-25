package com.squeeze.core.games

import com.squeeze.core.form.Joint
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GamesTest {
    private fun List<Int>.middle() = sorted()[size / 2]

    @Test
    fun `equal plates join and the weight adds up`() {
        val b = PlateBowl(Random(1))
        b.drop(150f, 4)
        repeat(90) { b.step(1 / 60f) }
        b.drop(150f, 4)
        repeat(90) { b.step(1 / 60f) }
        assertEquals(1, b.plates.size)
        assertEquals("40", PlateBowl.label(b.plates.single().kind))
        assertEquals(40, b.score)
        assertEquals(1, b.take().size)
        assertTrue(b.take().isEmpty())
        for (i in 1 until PlateBowl.KG.size) assertEquals(PlateBowl.KG[i - 1] * 2, PlateBowl.KG[i])
    }

    /** Plays to the end and returns plates dropped and score. */
    private fun bowl(seed: Int, aim: (PlateBowl, Int) -> Float): Pair<Int, Int> {
        val b = PlateBowl(Random(seed))
        var dropped = 0
        while (dropped < 900) {
            val kind = b.next()
            b.drop(aim(b, kind), kind)
            dropped++
            repeat(32) { if (b.step(1 / 60f)) return dropped to b.score }
            for (p in b.plates) {
                assertTrue(p.x in 0f..PlateBowl.WIDE && p.y <= PlateBowl.TALL, "a plate left the bowl at ${p.x}, ${p.y}")
            }
        }
        return dropped to b.score
    }

    @Test
    fun `every plate game ends and aiming beats luck`() {
        val r = Random(3)
        val luck = (1..7).map { bowl(it) { _, _ -> r.nextFloat() * PlateBowl.WIDE } }
        val aimed = (1..7).map { s ->
            bowl(s) { b, kind ->
                b.plates.filter { it.kind == kind }.minByOrNull { it.y }?.x
                    ?: (20..280 step 20).maxBy { x -> b.plates.filter { kotlin.math.abs(it.x - x) < it.radius + 15 }.minOfOrNull { it.y - it.radius } ?: 400f }.toFloat()
            }
        }
        assertTrue((luck + aimed).all { it.first in 30..899 }, "$luck $aimed")
        assertTrue(aimed.map { it.second }.middle() > luck.map { it.second }.middle(), "$luck $aimed")
    }

    @Test
    fun `the squeeze takes the two lightest weights`() {
        val b = PlateBowl(Random(1))
        listOf(40f to 0, 100f to 1, 180f to 3, 260f to 4).forEach { (x, k) -> b.drop(x, k) }
        assertEquals(listOf(0, 1), b.squeeze().map { it.kind }.sorted())
        assertEquals(listOf(3, 4), b.plates.map { it.kind }.sorted())
        assertTrue(PlateBowl().squeeze().isEmpty())
    }

    private fun pump(seed: Int, pick: (PumpBoard, List<List<Int>>) -> List<Int>): Int {
        val g = PumpBoard(Random(seed))
        repeat(400) { if (assertNotNull(g.play(pick(g, g.chains(6, 1_500)))).out) return g.level }
        return g.level
    }

    @Test
    fun `choosing the chain matters and every pump game ends`() {
        val r = Random(9)
        val any = (1..9).map { pump(it) { _, c -> c[r.nextInt(c.size)] } }
        val best = (1..9).map { pump(it) { g, c -> c.maxBy(g::worth) } }
        assertTrue(best.middle() > any.middle() + 2, "$any $best")
        assertTrue(best.max() < 60, "$best")
    }

    @Test
    fun `a rested muscle pays more than a tired one`() {
        val g = PumpBoard(Random(4))
        val chain = g.chains(3).first()
        val muscle = assertNotNull(g.muscle(chain))
        assertEquals(12 * 2, g.worth(chain))
        g.play(chain)
        assertEquals(.4, g.multiplier(muscle))
        assertEquals(36, g.tiles.size)
        assertEquals(36, g.tiles.map { it.id }.toSet().size)
        assertNull(g.play(listOf(0, 1)))
    }

    @Test
    fun `every plate of food can be solved and few guesses do`() {
        for (level in listOf(1, 3, 8, 20)) repeat(40) { s ->
            val d = FoodTable.deal(level, Random(s * 31 + level))
            val all = FoodTable.plates(d.foods)
            val right = all.count(d::solvedBy)
            assertTrue(right in 1..all.size / 3, "level $level: $right of ${all.size}")
            if (d.meatless) assertTrue(d.foods.none { it.meat })
        }
    }

    private fun weeks(seed: Int, pick: (WeekRun, WeekCard) -> WeekOption): Int {
        val g = WeekRun(random = Random(seed))
        while (g.week < 400) {
            val c = g.ask()
            g.choose(pick(g, c))
            assertTrue(g.fat >= WeekRun.LEANEST && g.muscle <= 100 && g.energy <= 100 && g.drive <= 100)
            if (g.over) return g.week
            if (g.next()) g.learn(g.skills().let { s -> s.firstOrNull { it == WeekSkill.RECOVERY && g.energy < 40 } ?: s.first() })
        }
        return g.week
    }

    @Test
    fun `the fastest way seldom lasts and watching yourself does`() {
        val fastest = (1..200).map { weeks(it) { _, c -> if (c.first.fat <= c.second.fat) c.first else c.second } }.middle()
        val watching = (1..200).map {
            weeks(it) { g, c ->
                fun worth(o: WeekOption) = -o.fat * 7 + o.muscle * .7 + o.energy * (if (g.energy < 34) 1.0 else .15) +
                    o.drive * (if (g.drive < 30) 1.0 else .15) - if (o.later != null) 12 else 0
                if (worth(c.first) >= worth(c.second)) c.first else c.second
            }
        }.middle()
        assertTrue(watching > fastest * 2, "$fastest $watching")
        assertTrue(watching < 120, "$watching")
    }

    @Test
    fun `a hard choice comes back two weeks later`() {
        val g = WeekRun(random = Random(2))
        g.choose(WeekRun.CARDS.first { it.second.later == Later.CRASH }.second)
        g.next()
        assertTrue(g.ask() !== WeekRun.CRASH)
        g.next()
        assertTrue(g.ask() === WeekRun.CRASH)
        assertTrue(WeekRun(woman = true, random = Random(1), role = WeekRole.THIN).fat >= 27)
    }

    @Test
    fun `the runner loses three lives standing still and none to a perfect player`() {
        val still = CoachRun(Random(5))
        var t = 0
        while (still.lives > 0 && t++ < 20_000) still.step(1 / 60f)
        assertEquals(0, still.lives)
        assertEquals(0, still.clean)
        val good = CoachRun(Random(5))
        repeat(60 * 90) {
            good.hurdles.firstOrNull { it.x in 60f..CoachRun.BODY_X + 28 + good.speed * .13f }?.let { if (it.high) good.duck(.3f) else good.jump() }
            good.step(1 / 60f)
        }
        assertTrue(good.lives >= 2 && good.clean > 40, "${good.lives} ${good.clean}")
    }

    private fun body(shoulders: Double, hips: Double = shoulders + .25, feet: Double = .9) =
        mapOf(11 to Joint(.4, shoulders), 12 to Joint(.6, shoulders), 23 to Joint(.4, hips), 24 to Joint(.6, hips), 27 to Joint(.4, feet), 28 to Joint(.6, feet))

    @Test
    fun `a squat ducks and a jump jumps`() {
        val m = MoveReader()
        assertFalse(m.ready)
        repeat(25) { assertNull(m.read(body(.25))) }
        assertTrue(m.ready)
        assertEquals(BodyMove.DUCK, m.read(body(.42)))
        assertEquals(BodyMove.DUCK, m.read(body(.35)))
        assertEquals(BodyMove.STAND, m.read(body(.26)))
        assertEquals(BodyMove.JUMP, m.read(body(.16, feet = .81)))
        assertNull(m.read(body(.15, feet = .80)), "one jump is said once")
        assertNull(m.read(body(.25)))
        assertNull(m.read(body(.205, feet = .9)), "tiptoe is not a jump")
        assertNull(m.read(emptyMap()))
    }

    @Test
    fun `the challenge turns with the day and keeps to the games there are`() {
        val week = (0L..6L).map { DailyChallenge.of(20_000 + it) }
        assertEquals(DailyChallenge.ALL.size, week.toSet().size)
        val some = setOf(Game.PLATES, Game.PUMP)
        assertTrue((0L..20L).all { DailyChallenge.of(it, some).game in some })
        val c = DailyChallenge.ALL.first()
        assertTrue(c.met(Game.PLATES, Count.BEST, 160))
        assertFalse(c.met(Game.PLATES, Count.COMBO, 160))
    }
}
