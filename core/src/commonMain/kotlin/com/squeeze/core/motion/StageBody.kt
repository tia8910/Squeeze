package com.squeeze.core.motion

import com.squeeze.core.model.Sex

/**
 * Which body the coach on the stage has, for a person with these numbers.
 *
 * His fat picks one of the pictures made of him at every body fat, so his face, arms, belly and the
 * lines of his muscles all follow it. Muscle is lean mass over height squared, set against the
 * coach's own: 90 kg at 15% is a big lean man and 90 kg at 30% a soft one. It is a picture to aim
 * by, not a measurement.
 *
 * @param fatPercent body fat, as the person's own number
 * @param build muscle next to the coach's, for [StageFrame.across]
 */
data class StageBody(val fatPercent: Float, val build: Float) {
    companion object {
        /** The coach as he is before anything is known. */
        fun coach(sex: Sex) = StageBody(if (sex == Sex.MALE) 11f else 21f, 0f)

        fun of(sex: Sex, weightKg: Double, heightCm: Double, bodyFatPercent: Double): StageBody {
            if (weightKg <= 0 || heightCm <= 0) return coach(sex)
            val metres = heightCm / 100
            val lean = weightKg * (1 - bodyFatPercent / 100) / (metres * metres)
            val build = if (sex == Sex.MALE) (lean - 21) / 4 else (lean - 16.5) / 4
            return StageBody(bodyFatPercent.toFloat(), build.toFloat().coerceIn(-1f, 1.3f))
        }
    }
}

/**
 * The coach's pictures, one for every few percent of body fat, in one file made by
 * design/coach/bodies.py: how many, the first percent and the step between them, each picture's
 * size, then the pictures.
 */
class BodyPack(private val bytes: ByteArray) {
    private fun u(i: Int) = bytes[i].toInt() and 0xFF

    val count = u(0)
    val first = u(1)
    val step = u(2)
    private val sizes = IntArray(count) { i -> (0..3).fold(0) { n, k -> (n shl 8) or u(3 + i * 4 + k) } }

    /** Which picture is nearest to [percent]. */
    fun nearest(percent: Float): Int = ((percent - first) / step + 0.5f).toInt().coerceIn(0, count - 1)

    /** How far along the pictures [percent] is, 0 at the leanest and 1 at the last. */
    fun along(percent: Float): Float = ((percent - first) / ((count - 1) * step)).coerceIn(0f, 1f)

    /** Where picture [i] is in the file: from, and how long. */
    fun place(i: Int): Pair<Int, Int> = (3 + count * 4 + sizes.take(i).sum()) to sizes[i]

    /** Whether the file is whole. */
    val whole: Boolean get() = count > 1 && step > 0 && 3 + count * 4 + sizes.sum() == bytes.size
}
