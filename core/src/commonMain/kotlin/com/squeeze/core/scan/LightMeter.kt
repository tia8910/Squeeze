package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * What the light is like before the photo is taken.
 *
 * @param label for the chip on the camera screen
 * @param advice what to do about it, or null when it is not worth stopping a photo for. A ceiling
 *   light is all many rooms have, so it is shown and not asked about.
 */
enum class LightKind(val label: String, val advice: String?) {
    DARK("Too dark", "It is too dark for a sharp photo. Turn on more light."),
    BEHIND("Light is behind you", "The light is behind you. Put it behind the phone."),
    GLARE("Light is too strong", "The light on you is too strong. Step out of it."),
    ONE_SIDE("Light from one side", "The light hits one side of you. Put it behind the phone."),
    ABOVE("Light from above", null),
    DIM("Could be brighter", null),
    GOOD("Good light", null),
}

/** @param bars how much light there is, 1 to 4 */
data class LightReading(val kind: LightKind, val bars: Int) {
    val good: Boolean get() = kind == LightKind.GOOD
}

/**
 * Reads the light live, from two things.
 *
 * How much there is comes from the camera's own exposure. The picture cannot say: a phone
 * brightens a dim room until it looks normal, and pays for it with grain and blur. The shutter
 * time and sensitivity it had to use tell how dim the room really is.
 *
 * Where it comes from is read on the trunk, between the shoulders and the hips, because the light
 * on the wall is not the light on the body. The clothes there may be any colour, so the trunk is
 * compared with itself, side against side, and with the room behind it.
 */
object LightMeter {

    /** Exposure value at ISO 100. About 28 lux: a long shutter and a grainy picture. */
    const val DARK_EV = 3.5

    /** About 56 lux: a living room in the evening with one lamp. */
    const val DIM_EV = 4.5

    /** About 110 lux: a well lit room. */
    const val BRIGHT_EV = 5.5

    /** Above it a pixel holds no detail. */
    private const val BLOWN = 248
    private const val BLOWN_ROOM = 0.22
    private const val BLOWN_BODY = 0.14

    /** The brighter part of the trunk is still below this when the light is behind the body. */
    private const val SHADOWED = 80

    /**
     * Higher than [LightingQuality]'s limits, which judge the finished photo of bare skin: here
     * clothes and a slight turn are in it too, and the person is asked to move.
     */
    private const val SIDE = 0.32
    private const val ABOVE = 0.50

    /** Fewest pixels across the trunk that can tell one side from the other. */
    private const val MIN_ACROSS = 8

    /**
     * The scene's exposure value at ISO 100, or null when the camera did not say.
     *
     * @param shutterNs exposure time in nanoseconds
     * @param iso sensitivity, any extra gain included
     * @param aperture the lens's f number
     */
    fun exposureValue(shutterNs: Long?, iso: Int?, aperture: Double?): Double? {
        if (shutterNs == null || iso == null || shutterNs <= 0 || iso <= 0) return null
        val f = aperture?.takeIf { it > 0.5 && it < 32.0 } ?: 1.8
        return ln(f * f / (shutterNs / 1e9) * 100.0 / iso) / ln(2.0)
    }

    /**
     * @param luma row-major brightness of the whole upright frame, 0 to 255
     * @param pose where the body is, or null when no one has been found yet
     * @param ev from [exposureValue]
     * @param sideOn the body is meant to stand side on, so one side being darker means nothing
     */
    fun read(luma: IntArray, width: Int, pose: FrontPoseGeometry?, ev: Double?, sideOn: Boolean = false): LightReading? {
        if (width < 16 || luma.size < width * 16) return null
        val height = luma.size / width
        val bars = when {
            ev == null -> if (FrameQuality.tooDark(luma)) 1 else 3
            ev < DARK_EV -> 1
            ev < DIM_EV -> 2
            ev < BRIGHT_EV -> 3
            else -> 4
        }
        val body = pose?.let { trunk(it, width, height) }
        val where = body?.let { direction(luma, width, height, it, sideOn) }
        val kind = when {
            FrameQuality.tooDark(luma) || (ev != null && ev < DARK_EV) -> LightKind.DARK
            where != null -> where
            bars <= 2 -> LightKind.DIM
            else -> LightKind.GOOD
        }
        return LightReading(kind, if (kind == LightKind.DARK) 1 else bars)
    }

    private class Box(val x0: Int, val x1: Int, val y0: Int, val y1: Int)

    /** The trunk, inside its own outline: the edges fall away from any light. */
    private fun trunk(p: FrontPoseGeometry, width: Int, height: Int): Box? {
        val left = min(p.shoulderLeft.x, p.shoulderRight.x)
        val right = max(p.shoulderLeft.x, p.shoulderRight.x)
        val top = (p.shoulderLeft.y + p.shoulderRight.y) / 2
        val bottom = (p.hipLeft.y + p.hipRight.y) / 2
        val inset = (right - left) * 0.15
        val drop = (bottom - top) * 0.10
        val x0 = ((left + inset) * width).toInt().coerceIn(0, width - 1)
        val x1 = ((right - inset) * width).toInt().coerceIn(0, width)
        val y0 = ((top + drop) * height).toInt().coerceIn(0, height - 1)
        val y1 = ((bottom - drop) * height).toInt().coerceIn(0, height)
        return if (x1 - x0 < 2 || y1 - y0 < MIN_ACROSS) null else Box(x0, x1, y0, y1)
    }

    private fun direction(luma: IntArray, width: Int, height: Int, b: Box, sideOn: Boolean): LightKind? {
        val room = IntArray(256)
        val trunk = IntArray(256)
        val halves = Array(4) { IntArray(256) }
        val midX = (b.x0 + b.x1) / 2
        val midY = (b.y0 + b.y1) / 2
        for (y in 0 until height) for (x in 0 until width) {
            val v = luma[y * width + x].coerceIn(0, 255)
            if (x in b.x0 until b.x1 && y in b.y0 until b.y1) {
                trunk[v]++
                halves[if (x < midX) 0 else 1][v]++
                halves[if (y < midY) 2 else 3][v]++
            } else {
                room[v]++
            }
        }
        if (blown(room) > BLOWN_ROOM && level(trunk, 0.8) < SHADOWED) return LightKind.BEHIND
        if (blown(trunk) > BLOWN_BODY) return LightKind.GLARE
        // Medians, so a print on a shirt or a waistband does not pass for a shadow.
        val (left, right, top, bottom) = halves.map { level(it, 0.5).toDouble() }
        if (!sideOn && b.x1 - b.x0 >= MIN_ACROSS && gap(left, right) > SIDE) return LightKind.ONE_SIDE
        if (top > bottom && gap(top, bottom) > ABOVE) return LightKind.ABOVE
        return null
    }

    private fun gap(a: Double, b: Double): Double = abs(a - b) / max((a + b) / 2, 1.0)

    private fun blown(counts: IntArray): Double {
        val all = counts.sum()
        return if (all == 0) 0.0 else (BLOWN..255).sumOf { counts[it] }.toDouble() / all
    }

    /** The brightness that [share] of the pixels are at or below. */
    private fun level(counts: IntArray, share: Double): Int {
        val want = counts.sum() * share
        var seen = 0
        for (v in 0..255) {
            seen += counts[v]
            if (seen >= want) return v
        }
        return 255
    }
}

/** Holds the reading still: a new kind of light has to be seen twice before it is shown. */
class SteadyLight {
    private var shown: LightReading? = null
    private var waiting: LightKind? = null

    fun next(reading: LightReading?): LightReading? {
        if (reading == null) return shown
        val current = shown
        if (current == null || current.kind == reading.kind || waiting == reading.kind) {
            shown = reading
            waiting = null
        } else {
            waiting = reading.kind
        }
        return shown
    }

    fun reset() {
        shown = null
        waiting = null
    }
}
