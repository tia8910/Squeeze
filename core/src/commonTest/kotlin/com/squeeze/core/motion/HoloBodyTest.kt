package com.squeeze.core.motion

import com.squeeze.core.brain.RoadPlan
import com.squeeze.core.brain.RoadStatus
import com.squeeze.core.brain.RoadUnit
import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PosePoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HoloBodyTest {
    private val w = 120
    private val h = 240

    /** A trunk with an arm hanging clear on each side. */
    private val mask = BooleanArray(w * h) { i ->
        val x = i % w
        val y = i / w
        y in 20..219 && (x in 40..79 || (y in 60..140 && (x in 22..31 || x in 88..97)))
    }
    private val luma = IntArray(w * h) { 60 + (it % w) }
    private val pose = FrontPoseGeometry(
        shoulderLeft = PosePoint(78.0 / w, 60.0 / h), shoulderRight = PosePoint(42.0 / w, 60.0 / h),
        hipLeft = PosePoint(72.0 / w, 130.0 / h), hipRight = PosePoint(48.0 / w, 130.0 / h),
        elbowLeft = PosePoint(92.0 / w, 100.0 / h), elbowRight = PosePoint(27.0 / w, 100.0 / h),
        wristLeft = PosePoint(92.0 / w, 138.0 / h), wristRight = PosePoint(27.0 / w, 138.0 / h),
    )
    private val body = HoloBody.fromPhoto(mask, luma, w, pose, wanted = 2000)!!

    private fun width(view: HoloView, y: ClosedFloatingPointRange<Float>): Float {
        val f = HoloFrame().apply { project(body, view, 0f, 0f, 1000f) }
        val xs = (0 until HoloFrame.LEVELS).flatMap { l -> (0 until f.count[l] step 2).filter { f.points[l][it + 1] in y }.map { f.points[l][it] } }
        return xs.max() - xs.min()
    }

    private fun drawn(view: HoloView) = HoloFrame().apply { project(body, view, 0f, 0f, 1000f) }.count.sum() / 2

    @Test
    fun `points stay on the body and cover it`() {
        assertTrue(body.size in 1500..2500, "${body.size}")
        for (i in 0 until body.size) {
            assertTrue(body.y[i] in 0f..1000f)
            assertTrue(abs(body.x[i]) < 220f)
            assertTrue(body.z[i] in 0f..100.01f)
            assertTrue(body.light[i] in 0..9)
        }
    }

    @Test
    fun `it knows where on the photo it stands`() {
        assertEquals(20f / h, body.frameTop, 1e-4f)
        assertEquals(200f / h, body.frameHeight, 1e-4f)
        assertEquals(0.5f, body.frameMiddle, 1e-4f)
    }

    @Test
    fun `muscles are named from the joints`() {
        val parts = (0 until body.size).groupBy { body.part[it].toInt() }
        listOf(MuscleGroup.ARMS, MuscleGroup.CHEST, MuscleGroup.ABS, MuscleGroup.LEGS).forEach { assertTrue(it.ordinal in parts, "$it") }
        // Everything out where only an arm hangs is an arm.
        assertTrue((0 until body.size).filter { abs(body.x[it]) > 140 && body.y[it] in 420f..540f }.all { body.part[it].toInt() == MuscleGroup.ARMS.ordinal })
        assertTrue((0 until body.size).filter { body.y[it] < 100 }.all { body.part[it] == HoloBody.NO_PART })
    }

    @Test
    fun `an empty or tiny outline makes no body, and no pose still makes one`() {
        assertNull(HoloBody.fromPhoto(BooleanArray(w * h), luma, w, pose))
        assertNull(HoloBody.fromPhoto(BooleanArray(100), IntArray(100), 10, null))
        assertNotNull(HoloBody.fromPhoto(mask, luma, w, null))
    }

    @Test
    fun `the middle of the body stands out furthest`() {
        val d = HoloBody.edgeDistance(mask, w, h)
        assertEquals(1f, d[100 * w + 40], 0.01f)
        assertEquals(20f, d[180 * w + 59], 0.5f)
        assertEquals(0f, d[0])
    }

    @Test
    fun `softness widens the waist more than the chest, build the other way`() {
        val lean = width(HoloView(), 440f..500f)
        val soft = width(HoloView(softness = 8f), 640f..700f) / width(HoloView(), 640f..700f)
        val legs = width(HoloView(softness = 8f), 820f..870f) / width(HoloView(), 820f..870f)
        assertTrue(soft > legs, "$soft $legs")
        assertTrue(width(HoloView(softness = 8f), 440f..500f) > lean)
        assertTrue(width(HoloView(build = 1f), 820f..870f) > width(HoloView(), 820f..870f))
    }

    @Test
    fun `side on he is narrower, and a cut hides what is below it`() {
        assertTrue(width(HoloView(angle = (PI / 2).toFloat()), 640f..700f) < width(HoloView(), 640f..700f) * 1.1f)
        assertTrue(drawn(HoloView(cut = 300f)) < drawn(HoloView()) / 2)
        assertEquals(0, drawn(HoloView(cut = -1f)))
    }

    @Test
    fun `a lit muscle is bright and the rest dim`() {
        val f = HoloFrame().apply { project(body, HoloView(lit = MuscleGroup.LEGS), 0f, 0f, 1000f) }
        val top = f.count.indices.last { f.count[it] > 0 }
        assertTrue((0 until f.count[top] step 2).all { f.points[top][it + 1] > 580f })
    }

    @Test
    fun `the packed coach unpacks`() {
        val b = HoloBody.decode(byteArrayOf(-1, -10, 1, 44, 50, 3, 7))
        assertEquals(1, b.size)
        assertEquals(-10f, b.x[0])
        assertEquals(300f, b.y[0])
        assertEquals(50f, b.z[0])
        assertEquals(3, b.part[0].toInt())
    }
}

class BarLoadTest {
    @Test
    fun `a bar is loaded heaviest first and adds up`() {
        assertEquals(listOf(25.0, 5.0), BarLoad.side(80.0))
        assertEquals(listOf(25.0, 5.0, 1.25), BarLoad.side(82.5))
        assertEquals(emptyList(), BarLoad.side(20.0))
        assertEquals(emptyList(), BarLoad.side(0.0))
        listOf(40.0, 62.5, 100.0, 142.5, 180.0).forEach { assertEquals(it, BarLoad.BAR_KG + 2 * BarLoad.side(it).sum(), 1e-9) }
    }

    @Test
    fun `odd and huge weights still draw`() {
        assertEquals(listOf(20.0), BarLoad.side(61.0))
        assertTrue(BarLoad.side(900.0).size <= 8)
        assertEquals(emptyList(), BarLoad.side(Double.NaN))
    }
}

class RoadLensTest {
    private fun road(unit: RoadUnit, origin: Double, current: Double, target: Double, progress: Double) = RoadPlan(
        unit = unit, origin = origin, target = target, current = current, deadline = 200, status = RoadStatus.ON_ROAD,
        headline = "", progress = progress, checkpoints = emptyList(), missions = emptyList(), reroutes = emptyList(), chance = null, arrival = null,
    )

    @Test
    fun `the ends and today are exact`() {
        val r = road(RoadUnit.BODY_FAT, 19.0, 16.0, 12.0, 3.0 / 7)
        assertEquals(19.0, RoadLens.at(r, 0f, 100).value, 1e-9)
        assertNull(RoadLens.at(r, 0f, 100).day)
        val now = RoadLens.at(r, RoadLens.today(r), 100)
        assertEquals(16.0, now.value, 1e-6)
        assertEquals(100, now.day)
        val end = RoadLens.at(r, 1f, 100)
        assertEquals(12.0, end.value, 1e-9)
        assertEquals(200, end.day)
        assertTrue(RoadLens.at(r, 0f, 100).softness > now.softness && now.softness > end.softness)
    }

    @Test
    fun `a road just begun can still be slid both ways`() {
        assertEquals(0.12f, RoadLens.today(road(RoadUnit.BODY_FAT, 19.0, 19.0, 12.0, 0.0)))
        assertEquals(0.88f, RoadLens.today(road(RoadUnit.BODY_FAT, 19.0, 12.0, 12.0, 1.0)))
    }

    @Test
    fun `gaining weight builds him instead of softening him`() {
        val r = road(RoadUnit.WEIGHT, 70.0, 73.0, 78.0, 3.0 / 8)
        val end = RoadLens.at(r, 1f, 100)
        assertEquals(1f, end.build)
        assertEquals(0f, end.softness)
        assertEquals(0f, RoadLens.at(r, 0f, 100).build)
    }

    @Test
    fun `losing weight slims him`() {
        val r = road(RoadUnit.WEIGHT, 95.0, 90.0, 80.0, 1.0 / 3)
        assertTrue(RoadLens.at(r, 0f, 100).softness > RoadLens.at(r, 1f, 100).softness)
        assertEquals(0f, RoadLens.at(r, 0f, 100).build)
    }
}
