package com.squeeze.app.scan

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.squeeze.core.form.Joint
import com.squeeze.core.scan.Point3
import com.squeeze.core.scan.TurnScan
import java.io.Closeable
import java.nio.ByteOrder

/**
 * Reads one camera frame of a 360° scan: where the body faces, and how wide it is at the neck,
 * the waist and the hips.
 *
 * One model does all of it. The pose model in video mode places the joints in the picture and
 * in 3D, and also returns the body's outline, so the widths are measured on the same frame the
 * joints came from. Nothing is kept: the frame is read and dropped.
 *
 * Never throws; a frame that cannot be read comes back with no measurement.
 */
class TurnFrameReader(context: Context) : Closeable {

    private val landmarker: PoseLandmarker? = runCatching {
        PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_full.task").build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(1)
                .setOutputSegmentationMasks(true)
                .build(),
        )
    }.getOrNull()

    private var lastTs = 0L

    val available: Boolean get() = landmarker != null

    /**
     * @param joints the 2D joints, for drawing and for the cues
     * @param facing which way the body faced, degrees, or null when it could not be told
     * @param frame the measured frame, or null when part of the body was out of view
     * @param fullBody whether head and feet were both inside the picture
     */
    data class Read(
        val joints: Map<Int, Joint>,
        val facing: Double?,
        val frame: TurnScan.Frame?,
        val fullBody: Boolean,
        val shoulderSpan: Double?,
    )

    /**
     * @param heightCm the user's height, the scale's reference
     * @param female her waist is read at its narrowest, his at the navel, as each tape equation needs
     * @param depthCmPerPx a depth camera's scale for a frame this size, when there is one
     */
    fun read(bitmap: Bitmap, timestampMs: Long, heightCm: Double, depthCmPerPx: ((Int) -> Double?)?, female: Boolean = false): Read {
        val empty = Read(emptyMap(), null, null, false, null)
        val lm = landmarker ?: return empty
        val ts = maxOf(timestampMs, lastTs + 1).also { lastTs = it }
        val result = runCatching { lm.detectForVideo(BitmapImageBuilder(bitmap).build(), ts) }.getOrNull() ?: return empty
        val points = result.landmarks().firstOrNull() ?: return empty
        val joints = points.mapIndexed { i, p ->
            i to Joint(p.x().toDouble(), p.y().toDouble(), p.visibility().orElse(0f).toDouble())
        }.toMap()

        val world = result.worldLandmarks().firstOrNull()
        val facing = world?.let { w ->
            fun p(i: Int) = w.getOrNull(i)?.let { Point3(it.x().toDouble(), it.y().toDouble(), it.z().toDouble()) }
            val sl = p(SHOULDER_L) ?: return@let null
            val sr = p(SHOULDER_R) ?: return@let null
            val hl = p(HIP_L) ?: return@let null
            val hr = p(HIP_R) ?: return@let null
            TurnScan.facing(sl, sr, hl, hr)
        }

        val mpMask = runCatching { result.segmentationMasks().orElse(null)?.firstOrNull() }.getOrNull()
        val w = mpMask?.width ?: 0
        val h = mpMask?.height ?: 0
        if (mpMask == null || w < 16 || h < 16) return Read(joints, facing, null, false, null)

        // Copied out at once: the model reuses this memory for the next frame.
        val body = runCatching {
            val floats = ByteBufferExtractor.extract(mpMask).order(ByteOrder.nativeOrder()).asFloatBuffer()
            BooleanArray(w * h) { floats.get(it) > MASK_THRESHOLD }
        }.getOrNull() ?: return Read(joints, facing, null, false, null)

        fun rowHasBody(y: Int): Boolean {
            var n = 0
            for (x in 0 until w) if (body[y * w + x]) { n++; if (n >= MIN_ROW_PIXELS) return true }
            return false
        }
        val top = (0 until h).firstOrNull(::rowHasBody)
        val bottom = (h - 1 downTo 0).firstOrNull(::rowHasBody)
        val fullBody = top != null && bottom != null && top > 1 && bottom < h - 2
        val stature = if (top != null && bottom != null) TurnScan.cmPerPxFromStature(heightCm, top, bottom, h) else null
        val scale = TurnScan.chooseScale(stature, depthCmPerPx?.invoke(h))?.first

        fun y(i: Int) = joints[i]?.y
        fun x(i: Int) = joints[i]?.x
        val mouthY = listOfNotNull(y(MOUTH_L), y(MOUTH_R)).takeIf { it.isNotEmpty() }?.average()
        val shoulderY = listOfNotNull(y(SHOULDER_L), y(SHOULDER_R)).takeIf { it.size == 2 }?.average()
        val hipY = listOfNotNull(y(HIP_L), y(HIP_R)).takeIf { it.size == 2 }?.average()
        val centreX = listOfNotNull(x(SHOULDER_L), x(SHOULDER_R), x(HIP_L), x(HIP_R)).takeIf { it.size == 4 }?.average()
        val span = if (x(SHOULDER_L) != null && x(SHOULDER_R) != null) kotlin.math.abs(x(SHOULDER_L)!! - x(SHOULDER_R)!!) else null
        val rows = if (mouthY != null && shoulderY != null && hipY != null) TurnScan.rows(mouthY, shoulderY, hipY) else null
        if (rows == null || centreX == null || scale == null || facing == null || !fullBody) {
            return Read(joints, facing, null, fullBody, span)
        }

        val cx = (centreX * w).toInt()
        val reach = (w * 0.02).toInt().coerceAtLeast(3)
        fun widthAt(rowFraction: Double): Double? {
            val r = (rowFraction * h).toInt()
            // Three rows either side, and the middle value, so one ragged row of the outline
            // does not set the width.
            val ws = (r - 3..r + 3).filter { it in 0 until h }.mapNotNull { row ->
                TurnScan.runWidth(BooleanArray(w) { body[row * w + it] }, cx, reach)
            }.sorted()
            return ws.getOrNull(ws.size / 2)?.toDouble()
        }

        val hip = ((rows.hipFrom * h).toInt()..(rows.hipTo * h).toInt())
            .filter { it in 0 until h }
            .mapNotNull { row -> TurnScan.runWidth(BooleanArray(w) { body[row * w + it] }, cx, reach) }
            .maxOrNull()?.toDouble()
        val widths = buildMap {
            widthAt(rows.neck)?.let { put(TurnScan.Level.NECK, it) }
            val waist = if (female) {
                (0..NARROW_STEPS).mapNotNull { widthAt(rows.narrowFrom + (rows.waist - rows.narrowFrom) * it / NARROW_STEPS) }.minOrNull()
            } else {
                widthAt(rows.waist)
            }
            waist?.let { put(TurnScan.Level.WAIST, it) }
            hip?.let { put(TurnScan.Level.HIP, it) }
        }
        if (TurnScan.Level.WAIST !in widths) return Read(joints, facing, null, fullBody, span)
        return Read(joints, facing, TurnScan.Frame(facing, widths, scale), fullBody, span)
    }

    override fun close() {
        runCatching { landmarker?.close() }
    }

    private companion object {
        const val MOUTH_L = 9
        const val NARROW_STEPS = 16
        const val MOUTH_R = 10
        const val SHOULDER_L = 11
        const val SHOULDER_R = 12
        const val HIP_L = 23
        const val HIP_R = 24
        const val MASK_THRESHOLD = 0.5f
        const val MIN_ROW_PIXELS = 3
    }
}
