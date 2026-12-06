package com.squeeze.core.scan

import com.squeeze.core.model.Sex
import kotlin.math.abs

/**
 * Whether a front photo plainly shows the other sex from the one in the profile.
 *
 * Read from the pose model's joints: shoulder joints against hip joints, across the photo.
 * Men run wider at the shoulder for the same hips. The bounds sit far out on each side, so
 * only a clear mismatch is reported; anything in between says nothing.
 */
object SexCheck {

    /** At or above this, the photo reads as a man's. */
    const val MAN_FROM = 1.65

    /** At or below this, the photo reads as a woman's. */
    const val WOMAN_UP_TO = 1.18

    /** Shoulder span over hip span, or null when either is too small to measure. */
    fun ratio(geometry: FrontPoseGeometry): Double? {
        val shoulders = abs(geometry.shoulderLeft.x - geometry.shoulderRight.x)
        val hips = abs(geometry.hipLeft.x - geometry.hipRight.x)
        if (shoulders < 0.02 || hips < 0.02) return null
        return shoulders / hips
    }

    /**
     * The sex the photo looks like when it clearly differs from [profile], else null.
     */
    fun mismatch(profile: Sex, geometry: FrontPoseGeometry): Sex? {
        val r = ratio(geometry) ?: return null
        return when {
            profile == Sex.FEMALE && r >= MAN_FROM -> Sex.MALE
            profile == Sex.MALE && r <= WOMAN_UP_TO -> Sex.FEMALE
            else -> null
        }
    }
}
