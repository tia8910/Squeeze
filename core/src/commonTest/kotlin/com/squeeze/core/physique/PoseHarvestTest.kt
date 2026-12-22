package com.squeeze.core.physique

import com.squeeze.core.form.Joint
import com.squeeze.core.scan.MuscleFusion
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.MuscleRead
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PoseHarvestTest {

    private val body = mapOf(
        11 to (0.58 to 0.25), 12 to (0.42 to 0.25), 13 to (0.63 to 0.38), 14 to (0.37 to 0.38), 15 to (0.66 to 0.5), 16 to (0.34 to 0.5),
        23 to (0.54 to 0.52), 24 to (0.46 to 0.52), 25 to (0.55 to 0.7), 26 to (0.45 to 0.7), 27 to (0.55 to 0.9), 28 to (0.45 to 0.9),
    )
    private fun joints(dx: Double = 0.0, dy: Double = 0.0) = body.mapValues { (_, p) -> Joint(p.first + dx, p.second + dy, 0.95) }
    private fun frame(ms: Long, ok: Boolean = true, full: Boolean = true, blur: Double = 0.1, move: Double = 0.0, cue: String? = null) =
        HeldFrame(ms, ok, full, blur, joints(dx = move), cue)

    @Test
    fun `a pose seen well needs nothing from the video`() {
        val h = PoseHarvest()
        repeat(3) { h.add(VideoCheck.Step.FRONT, frame(it * 200L)) }
        assertFalse(h.covered(VideoCheck.Step.FRONT))
        h.add(VideoCheck.Step.FRONT, frame(600, blur = 0.9))
        assertFalse(h.covered(VideoCheck.Step.FRONT), "a smeared frame does not count")
        h.add(VideoCheck.Step.FRONT, frame(800))
        assertTrue(h.covered(VideoCheck.Step.FRONT))
        assertFalse(h.covered(VideoCheck.Step.BACK))
        assertTrue(h.moments(VideoCheck.Step.BACK, 3).isEmpty())
    }

    @Test
    fun `the best moments are still, sharp and apart`() {
        val h = PoseHarvest()
        for (i in 0 until 30) h.add(VideoCheck.Step.SIDE_CHEST, frame(i * 200L, move = if (i < 10) i * 0.02 else 0.2, blur = if (i == 20) 0.02 else 0.2))
        val m = h.moments(VideoCheck.Step.SIDE_CHEST, 3)
        assertEquals(3, m.size)
        assertTrue(4000L in m && m.all { it >= 2000 }, "$m")
        assertTrue(m.zipWithNext().all { (a, b) -> b - a >= 400 })
    }

    @Test
    fun `one bad frame does not move the joints that are judged`() {
        val good = List(9) { joints(dx = (it % 3 - 1) * 0.002) }
        val wild = joints().toMutableMap().also { it[11] = Joint(0.9, 0.05, 0.9) }
        val m = assertNotNull(SteadyJoints.median(good + wild))
        assertEquals(0.58, m.getValue(11).x, 0.003)
        assertEquals(0.25, m.getValue(11).y, 0.003)
        assertNull(SteadyJoints.median(emptyList()))
    }

    @Test
    fun `a still hold scores high, a wobble low, and the note says which`() {
        fun mark(ok: (Int) -> Boolean = { true }, sway: Double = 0.0, full: Boolean = true) = PoseHarvest().run {
            for (i in 0 until 30) add(VideoCheck.Step.FRONT_DOUBLE_BICEPS, frame(i * 200L, ok(i), full, move = sway * sin(i * 0.9), cue = "Turn to face the camera."))
            assertNotNull(mark(VideoCheck.Step.FRONT_DOUBLE_BICEPS))
        }
        val held = mark()
        assertTrue(held.score >= 95 && held.note == "Held well", "$held")
        val wobble = mark(sway = 0.03)
        assertTrue(wobble.score < held.score - 15 && wobble.note == "Hold it stiller", "$wobble")
        // Getting into the pose is not counted against it.
        assertTrue(mark(ok = { it > 12 }).score >= 95)
        assertEquals("Turn to face the camera", mark(ok = { it > 25 }).note)
        assertEquals("Not seen head to feet", mark(full = false).note)
        assertEquals(9.0, assertNotNull(PoseHarvest.presentation(List(10) { PoseMark(VideoCheck.Step.FRONT, 90, "") }, 10)), 1e-9)
        assertTrue(assertNotNull(PoseHarvest.presentation(List(5) { PoseMark(VideoCheck.Step.FRONT, 90, "") }, 10)) < 5, "poses left out cost")
    }

    @Test
    fun `a sloping phone does not make a level shoulder line crooked`() {
        val aspect = 9.0 / 16
        // The phone leans 3 degrees clockwise as its user sees it: gravity's reading moves to minus x.
        val x = -9.81 * sin(3 * kotlin.math.PI / 180)
        val y = 9.81 * cos(3 * kotlin.math.PI / 180)
        for ((front, mirrored) in listOf(true to true, true to false, false to false)) {
            val turn = SteadyJoints.sceneTurn(x, y, front, mirrored)
            assertEquals(if (front && !mirrored) 3.0 else -3.0, turn, 1e-6)
            // The picture shows the world turned by that much; undone, the shoulders are level again.
            val seen = SteadyJoints.level(joints(), -turn, aspect)
            assertTrue(abs(LiveRead.tilt(seen.getValue(11).let { it.copy(x = it.x * aspect) }, seen.getValue(12).let { it.copy(x = it.x * aspect) })) > 2.5)
            val back = SteadyJoints.level(seen, turn, aspect)
            assertEquals(0.0, LiveRead.tilt(back.getValue(11), back.getValue(12)), 0.05)
        }
        assertEquals(0.0, SteadyJoints.sceneTurn(9.81, 0.0, true, true), 1e-6)
        assertEquals(0.0, SteadyJoints.sceneTurn(0.1, 0.2, true, true), 1e-6)
    }

    @Test
    fun `turns are read closely and held poses from whole frames`() {
        val turn = VideoCheck.reads(VideoCheck.Step.RIGHT, 6000, 12000)
        assertTrue(turn.count { !it.whole } in 12..16 && turn.any { it.whole })
        val held = VideoCheck.reads(VideoCheck.Step.BACK_DOUBLE_BICEPS, 30000, 36000)
        assertTrue(held.all { it.whole } && held.size in 3..4, "$held")
        val all = VideoCheck.steps.mapIndexed { i, s -> VideoCheck.reads(s, i * 6000L, (i + 1) * 6000L) }.flatten()
        val before = VideoCheck.steps.mapIndexed { i, s -> VideoCheck.readTimes(s, i * 6000L, (i + 1) * 6000L) }.flatten()
        assertTrue(all.count { !it.whole } * 2 < before.size, "${all.count { !it.whole }} slow reads, ${before.size} before")
        assertEquals(all.map { it.ms }.sorted(), all.map { it.ms })
    }

    @Test
    fun `reading stops once the frames agree`() {
        fun read(v: Double) = MuscleRead(mapOf(MuscleGroup.ARMS to v, MuscleGroup.CHEST to v + 0.1), 4)
        assertFalse(MuscleFusion.agree(listOf(read(0.5))))
        assertTrue(MuscleFusion.agree(listOf(read(0.5), read(0.53))))
        assertFalse(MuscleFusion.agree(listOf(read(0.5), read(0.62))))
        assertTrue(MuscleFusion.settled(MuscleFusion.settle(List(4) { 0.5 to 1 })!!) && !MuscleFusion.settled(MuscleFusion.settle(listOf(0.5 to 1))!!))
    }

    @Test
    fun `only a change bigger than two checks can differ by is said`() {
        val before = mapOf(MuscleGroup.ARMS to 0.5, MuscleGroup.CHEST to 0.5)
        assertTrue(CheckChanges.between(17.0, 18.0, before.mapValues { it.value + 0.06 }, before).isEmpty())
        val c = CheckChanges.between(15.2, 18.0, mapOf(MuscleGroup.ARMS to 0.7, MuscleGroup.CHEST to 0.35), before)
        assertEquals(listOf("Body fat down 2.8 points", "${MuscleGroup.ARMS.label} up 20", "${MuscleGroup.CHEST.label} down 15"), c.map { it.text })
        assertEquals(listOf(true, true, false), c.map { it.better })
        assertTrue(CheckChanges.between(null, 18.0, before, emptyMap()).isEmpty())
        assertTrue(VideoCheck.percentsAgree(listOf(14.0, 14.8, 15.1)) && !VideoCheck.percentsAgree(listOf(14.0, 14.1)) && !VideoCheck.percentsAgree(listOf(14.0, 14.8, 16.1)))
    }
}
