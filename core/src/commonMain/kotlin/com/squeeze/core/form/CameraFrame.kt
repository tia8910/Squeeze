package com.squeeze.core.form

import kotlin.math.abs

/**
 * Where landmarks found in a camera frame sit on the preview shown on screen.
 *
 * The pose is found in a frame turned upright for how the phone is actually held, and never
 * mirrored, so the detector sees the person as they are and left stays left. That frame is
 * what the form is judged on. To draw the skeleton, the points are turned to the screen's own
 * orientation (they differ when the phone is turned but the screen is not) and, for the front
 * camera, mirrored like its preview.
 *
 * Positions are fractions of the frame, x across and y down, as the pose detector gives them.
 */
object CameraFrame {

    /** The points as they sit once the frame is turned [degrees] clockwise (a multiple of 90). */
    fun rotate(joints: Map<Int, Joint>, degrees: Int): Map<Int, Joint> = when (norm(degrees)) {
        90 -> joints.mapValues { (_, j) -> j.copy(x = 1.0 - j.y, y = j.x) }
        180 -> joints.mapValues { (_, j) -> j.copy(x = 1.0 - j.x, y = 1.0 - j.y) }
        270 -> joints.mapValues { (_, j) -> j.copy(x = j.y, y = 1.0 - j.x) }
        else -> joints
    }

    /** The points flipped left to right, as on a front camera preview. Names stay with the body. */
    fun mirror(joints: Map<Int, Joint>): Map<Int, Joint> = joints.mapValues { (_, j) -> j.copy(x = 1.0 - j.x) }

    /**
     * How far clockwise the analysed frame must still turn to match the screen.
     *
     * @param sensorDegrees the camera sensor's rotation from the phone's natural orientation
     * @param front the front (selfie) camera
     * @param displayDegrees how far the screen is turned from natural: 0, 90, 180 or 270
     * @param frameDegrees how far the analysed frame was turned to stand upright
     */
    fun screenTurn(sensorDegrees: Int, front: Boolean, displayDegrees: Int, frameDegrees: Int): Int {
        // The turn that would make the raw frame upright on this screen, as the camera library works it out.
        val forScreen = if (front) norm(sensorDegrees + displayDegrees) else norm(sensorDegrees - displayDegrees)
        return norm(forScreen - frameDegrees)
    }

    /** Points from the analysed frame to the preview on screen: turned, then mirrored for the front camera. */
    fun toScreen(joints: Map<Int, Joint>, turn: Int, mirror: Boolean): Map<Int, Joint> {
        val turned = rotate(joints, turn)
        return if (mirror) mirror(turned) else turned
    }

    /**
     * The points in equal units across and down, for judging angles. The detector gives x as a
     * fraction of the frame's width and y of its height, so on a 3:4 frame a step across reads
     * shorter than the same step down and every joint angle bends. Scaling x by the frame's
     * width over height ([aspect]) puts both in units of the frame's height.
     */
    fun toSquare(joints: Map<Int, Joint>, aspect: Double): Map<Int, Joint> =
        if (aspect <= 0.0 || abs(aspect - 1.0) < 1e-9) joints else joints.mapValues { (_, j) -> j.copy(x = j.x * aspect) }

    /** Width over height of a frame of [aspect] once turned [turn] degrees. */
    fun turnedAspect(aspect: Float, turn: Int): Float =
        if (norm(turn) % 180 == 0 || aspect <= 0f) aspect else 1f / aspect

    /**
     * How far the screen should count as turned for a phone held [orientation] degrees clockwise
     * from natural (as an orientation sensor reads it), in the screen rotation sense: held a
     * quarter turn clockwise is a screen turned 270.
     */
    fun rotationForOrientation(orientation: Int): Int = when (norm(orientation)) {
        in 45 until 135 -> 270
        in 135 until 225 -> 180
        in 225 until 315 -> 90
        else -> 0
    }

    /**
     * [rotationForOrientation] that holds on to [current] near the diagonals: the reading must
     * come within [HOLD_BAND] degrees of a new way of holding the phone before it changes, so a
     * phone propped at an angle does not flip between portrait and landscape.
     */
    fun heldRotation(orientation: Int, current: Int, firstReading: Boolean = false): Int {
        val next = rotationForOrientation(orientation)
        if (firstReading || next == norm(current)) return next
        // The orientation reading at the middle of that way of holding it.
        val middle = norm(360 - next)
        val off = abs(norm(orientation) - middle).let { minOf(it, 360 - it) }
        return if (off <= HOLD_BAND) next else norm(current)
    }

    const val HOLD_BAND = 30

    private fun norm(d: Int) = ((d % 360) + 360) % 360
}
