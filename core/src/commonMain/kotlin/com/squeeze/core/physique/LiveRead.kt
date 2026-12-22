package com.squeeze.core.physique

import com.squeeze.core.form.CameraFrame
import com.squeeze.core.form.Joint
import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PosePoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * What the physique check can say about a body on every camera frame, before any photo is
 * taken: how closely the pose is held, how even the two sides are, the shoulder line, and the
 * frame's width at the shoulders against the hips.
 *
 * All of it comes from the pose landmarks alone, so it is cheap enough to update with every
 * frame. The muscle read, which needs the on-device vision model, runs beside it at a slower
 * pace and is not part of this.
 *
 * @param match 0 to 100: how much of the body the pose needs is in view and held
 * @param symmetry 0 to 100, or null when a side is out of view
 * @param shoulderToHip shoulder width over hip width from the joints, or null in profile
 * @param shoulderTiltDegrees the shoulder line against level; positive is the person's left high
 */
data class LiveMetrics(
    val match: Int,
    val symmetry: Int?,
    val shoulderToHip: Double?,
    val shoulderTiltDegrees: Double?,
) {
    /** A tilt the eye would notice; smaller ones are the camera and the stance. */
    val level: Boolean? get() = shoulderTiltDegrees?.let { abs(it) < LiveRead.LEVEL_DEGREES }
}

object LiveRead {

    // MediaPipe pose landmark indices.
    const val NOSE = 0
    const val MOUTH_LEFT = 9
    const val MOUTH_RIGHT = 10
    const val SHOULDER_LEFT = 11
    const val SHOULDER_RIGHT = 12
    const val ELBOW_LEFT = 13
    const val ELBOW_RIGHT = 14
    const val WRIST_LEFT = 15
    const val WRIST_RIGHT = 16
    const val HIP_LEFT = 23
    const val HIP_RIGHT = 24
    const val KNEE_LEFT = 25
    const val KNEE_RIGHT = 26
    const val ANKLE_LEFT = 27
    const val ANKLE_RIGHT = 28

    const val LEVEL_DEGREES = 3.0
    private const val MIN_VISIBILITY = 0.5

    private val KEY = listOf(SHOULDER_LEFT, SHOULDER_RIGHT, ELBOW_LEFT, ELBOW_RIGHT, HIP_LEFT, HIP_RIGHT, KNEE_LEFT, KNEE_RIGHT)

    /**
     * The groups worth reading in each pose. The muscle wordings were written for a front view:
     * from behind there is no chest or abs to judge, and side-on views are left to the photo.
     */
    fun groupsFor(pose: PhysiquePose): Set<MuscleGroup> = when (pose) {
        PhysiquePose.FRONT -> MuscleGroup.entries.toSet()
        PhysiquePose.BACK -> setOf(MuscleGroup.SHOULDERS, MuscleGroup.V_TAPER, MuscleGroup.ARMS, MuscleGroup.LEGS)
        PhysiquePose.QUARTER, PhysiquePose.SIDE -> emptySet()
    }

    /**
     * @param aspect the frame's width over its height, so angles are the body's and not the frame's
     * @param mirrored true when the joints were found in a mirror image, as on a selfie preview:
     *   the model then calls the person's right side their left, and the tilt is turned back
     */
    fun metrics(raw: Map<Int, Joint>, poseHeld: Boolean, aspect: Double = 1.0, mirrored: Boolean = false): LiveMetrics {
        val joints = CameraFrame.toSquare(raw, aspect)
        fun seen(i: Int) = joints[i]?.takeIf { it.visibility >= MIN_VISIBILITY }
        val inView = KEY.count { seen(it) != null }.toDouble() / KEY.size
        // Held is the coach's call; until then the score cannot pass the line it means.
        val match = (inView * 100).roundToInt().let { if (poseHeld) it.coerceAtLeast(90) else it.coerceAtMost(85) }

        val ls = seen(SHOULDER_LEFT)
        val rs = seen(SHOULDER_RIGHT)
        val lh = seen(HIP_LEFT)
        val rh = seen(HIP_RIGHT)
        val tilt = if (ls != null && rs != null) tilt(ls, rs).let { if (mirrored) -it else it } else null

        val shoulderWidth = if (ls != null && rs != null) hypot(ls.x - rs.x, ls.y - rs.y) else null
        val hipWidth = if (lh != null && rh != null) hypot(lh.x - rh.x, lh.y - rh.y) else null
        // In profile both shoulders stack on one point and the ratio means nothing.
        val ratio = if (shoulderWidth != null && hipWidth != null && hipWidth > 0.02 && shoulderWidth > 0.04) {
            (shoulderWidth / hipWidth * 100).roundToInt() / 100.0
        } else {
            null
        }

        val symmetry = if (ls != null && rs != null && lh != null && rh != null && shoulderWidth != null && shoulderWidth > 0.04) {
            val hipTilt = tilt(lh, rh)
            // How far each elbow sits out from its own shoulder, against the shoulder width:
            // one arm tucked and the other flared reads as a lopsided frame.
            val le = seen(ELBOW_LEFT)
            val re = seen(ELBOW_RIGHT)
            val spread = if (le != null && re != null) {
                abs(abs(le.x - ls.x) - abs(re.x - rs.x)) / shoulderWidth
            } else {
                0.0
            }
            (100 - abs(tilt ?: 0.0) * 3 - abs(hipTilt) * 3 - spread * 60).roundToInt().coerceIn(0, 100)
        } else {
            null
        }
        return LiveMetrics(match, symmetry, ratio, tilt)
    }

    /**
     * Degrees the line from the right point to the left point is off level, positive when
     * the left (the person's own) sits higher. Image y grows downward.
     */
    fun tilt(left: Joint, right: Joint): Double {
        val dx = abs(left.x - right.x).coerceAtLeast(1e-6)
        return atan2(right.y - left.y, dx) * 180.0 / kotlin.math.PI
    }

    /** The joints as the scan's front-pose geometry, so the muscle crops are cut the same way. */
    fun geometry(joints: Map<Int, Joint>): FrontPoseGeometry? {
        fun p(i: Int): PosePoint? = joints[i]?.takeIf { it.visibility >= MIN_VISIBILITY }?.let { PosePoint(it.x, it.y) }
        val mouth = listOfNotNull(p(MOUTH_LEFT), p(MOUTH_RIGHT)).takeIf { it.isNotEmpty() }
            ?.let { pts -> PosePoint(pts.sumOf { it.x } / pts.size, pts.sumOf { it.y } / pts.size) }
        return FrontPoseGeometry(
            shoulderLeft = p(SHOULDER_LEFT) ?: return null,
            shoulderRight = p(SHOULDER_RIGHT) ?: return null,
            hipLeft = p(HIP_LEFT) ?: return null,
            hipRight = p(HIP_RIGHT) ?: return null,
            ankleLeft = p(ANKLE_LEFT),
            ankleRight = p(ANKLE_RIGHT),
            nose = p(NOSE),
            elbowLeft = p(ELBOW_LEFT),
            elbowRight = p(ELBOW_RIGHT),
            wristLeft = p(WRIST_LEFT),
            wristRight = p(WRIST_RIGHT),
            kneeLeft = p(KNEE_LEFT),
            kneeRight = p(KNEE_RIGHT),
            mouth = mouth,
        )
    }
}
