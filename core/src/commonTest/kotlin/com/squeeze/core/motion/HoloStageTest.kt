package com.squeeze.core.motion

import com.squeeze.core.scan.MuscleGroup
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HoloStageTest {
    private val n = 3000

    /** A plain column of points, 300 wide, with arms outside it. */
    private val body = HoloBody(
        FloatArray(n) { (it * 37 % 400 - 200).toFloat() },
        FloatArray(n) { (it * 53 % 870).toFloat() },
        FloatArray(n) { 40f },
        ByteArray(n) { if (abs(it * 37 % 400 - 200) > 150) MuscleGroup.ARMS.ordinal.toByte() else MuscleGroup.CHEST.ordinal.toByte() },
        ByteArray(n) { 5 },
    )

    private fun frame(set: StageLook.() -> Unit = {}) =
        StageFrame().apply { project(body, StageLook().apply(set), 500f, 0f, 1000f, 1000f, 0f) }

    private fun StageFrame.all(levels: IntRange = points.indices): List<Pair<Float, Float>> =
        levels.flatMap { l -> (0 until count[l] step 2).map { points[l][it] to points[l][it + 1] } }

    private fun StageFrame.width() = all().map { it.first }.let { it.max() - it.min() }

    @Test
    fun musclesWidenHim() {
        val plain = frame().width()
        assertTrue(frame { build = 1f }.width() > plain + 20)
        assertTrue(frame { build = -1f }.width() < plain)
    }

    @Test
    fun fatMovesThePointsToTheHeavierBody() {
        val two = HoloBody.decode(
            byteArrayOf(0, 100, 1, 0, 40, 9, 9),
            byteArrayOf(0, 0, 9, 50, -10, 1),
        )
        // The only point is the first, which is on the far side, and still goes the whole way across.
        val lean = StageFrame().apply { project(two, StageLook().apply { flash = 3f }, 500f, 0f, 1000f, 1000f, 0f) }.all().single()
        val heavy = StageFrame().apply { project(two, StageLook().apply { flash = 3f; fat = 1f }, 500f, 0f, 1000f, 1000f, 0f) }.all().single()
        val half = StageFrame().apply { project(two, StageLook().apply { flash = 3f; fat = 0.5f }, 500f, 0f, 1000f, 1000f, 0f) }.all().single()
        assertTrue(heavy.first > lean.first + 40 && heavy.second < lean.second - 5)
        assertTrue(abs(half.first - (lean.first + heavy.first) / 2) < 2f)
    }

    @Test
    fun thePointsEndInTheShape() {
        val spots = floatArrayOf(10f, 20f, 30f, 40f, 50f, 60f, 70f, 80f)
        val shape = StageFrame.scatter(spots, n)!!
        val places = spots.toList().chunked(2).map { it[0] to it[1] }.toSet()
        val got = frame { form = 1f; this.shape = shape }.all()
        assertEquals(n, got.size)
        assertTrue(got.all { (x, y) -> places.any { abs(it.first - x) < 0.5f && abs(it.second - y) < 0.5f } })
        assertEquals(places, shape.toList().chunked(2).map { it[0] to it[1] }.toSet())
        assertNull(StageFrame.scatter(FloatArray(0), 10))
    }

    @Test
    fun theSunLightsTheSideItIsOn() {
        val lit = frame { light = 1f; lightX = 950f; lightY = 300f }.all(StageFrame.LEVELS until StageFrame.LEVELS + StageFrame.GLINTS)
        assertTrue(lit.isNotEmpty())
        assertTrue(lit.count { it.first > 500 } > lit.count { it.first < 500 } * 3 / 2)
        assertTrue(frame().all(StageFrame.LEVELS until StageFrame.LEVELS + StageFrame.GLINTS).isEmpty())
    }

    @Test
    fun onlyThePickedMusclesStayBright() {
        val f = frame { litShare = 1f; lit[MuscleGroup.ARMS.ordinal] = 1f }
        val bright = f.all(6 until StageFrame.LEVELS)
        assertTrue(bright.isNotEmpty() && bright.all { abs(it.first - 500) > 140 })
    }

    @Test
    fun aboveTheLineOnlyPickedMusclesKeepTheirPoints() {
        val below = frame { cut = 400f }.all()
        assertTrue(below.isNotEmpty() && below.all { it.second >= 399f })
        val picked = frame { cut = 400f; litShare = 1f; lit[MuscleGroup.ARMS.ordinal] = 1f }.all().filter { it.second < 399f }
        assertTrue(picked.isNotEmpty() && picked.all { abs(it.first - 500) > 140 })
    }

    @Test
    fun hisPictureNeverFoldsOverItself() {
        for (build in listOf(-1f, 0f, 1f, 1.3f)) for (breath in listOf(-1f, 1f)) for (y in 0..1000 step 20) {
            var last = -1f
            for (x in 5..300 step 5) {
                val to = StageFrame.across(x.toFloat(), y.toFloat(), build, breath)
                assertTrue(to > last, "folds at $x, $y for $build, $breath")
                last = to
            }
        }
        assertEquals(120f, StageFrame.across(120f, 500f, 0f))
    }
}
