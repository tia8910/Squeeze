package com.squeeze.core.motion

import com.squeeze.core.model.Sex

/**
 * How the coach on the stage is shaped to stand for a body with these numbers.
 *
 * Fat and muscle are each taken over height squared and set against the coach's own, so 90 kg at 15%
 * is a big lean man and 90 kg at 30% a soft one. It is a picture to aim by, not a measurement.
 *
 * @param softness fat next to the coach's, for [StageFrame.across]
 * @param build muscle next to the coach's, for [StageFrame.across]
 * @param cover how far fat covers the lines of the muscles: 0 every one shows, 1 none does
 */
data class StageBody(val softness: Float, val build: Float, val cover: Float) {
    companion object {
        /** The coach as he stands in his picture. */
        val COACH = StageBody(0f, 0f, 0f)

        fun of(sex: Sex, weightKg: Double, heightCm: Double, bodyFatPercent: Double): StageBody {
            if (weightKg <= 0 || heightCm <= 0) return COACH
            val man = sex == Sex.MALE
            val square = (heightCm / 100) * (heightCm / 100)
            val fat = weightKg * bodyFatPercent / 100 / square
            val lean = weightKg / square - fat
            return StageBody(
                softness = ((fat - if (man) 2.7 else 4.9) / 4.0).toFloat().coerceIn(-0.6f, 2f),
                build = ((lean - if (man) 21.5 else 16.5) / 3.5).toFloat().coerceIn(-1f, 1.4f),
                cover = cover(if (man) bodyFatPercent else bodyFatPercent - 8),
            )
        }

        /** On a man the lines are all there to 11%, half gone by 16% and gone at 21%. */
        private fun cover(percent: Double): Float = StageFrame.ease(((percent - 11) / 10).toFloat())
    }
}
