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
        /** The frame's whole outline, for [com.squeeze.core.scan.TurnSolver]; only when asked for. */
        val view: com.squeeze.core.scan.TurnView? = null,
        /** The body's height as a share of the picture's. */
        val size: Double = 0.0,
        /** An elbow or a hand hangs in front of the waist. */
        val armsLow: Boolean = false,
        /** A hanging arm touches the waist here, so [frame]'s waist holds an arm as well. */
        val armInWaist: Boolean = false,
    )

    /** The outline's certainty for the frame being read, used again for the next one. */
    private var certain = FloatArray(0)

    /**
     * @param heightCm the user's height, the scale's reference
     * @param female her waist is read at its narrowest, his at the navel, as each tape equation needs
     * @param depthCmPerPx a depth camera's scale for a frame this size, when there is one
     * @param outline the whole outline and nothing measured from it, for the 360 scan
     * @param both the outline and this frame's own widths, for a body whose arms hang: rows where
     *   an arm has joined the trunk are left out of the outline
     */
    fun read(bitmap: Bitmap, timestampMs: Long, heightCm: Double, depthCmPerPx: ((Int) -> Double?)?, female: Boolean = false, outline: Boolean = false, both: Boolean = false): Read {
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
            if (certain.size != w * h) certain = FloatArray(w * h)
            floats.get(certain)
            BooleanArray(w * h) { certain[it] > MASK_THRESHOLD }
        }.getOrNull() ?: return Read(joints, facing, null, false, null)

        fun rowHasBody(y: Int): Boolean {
            var n = 0
            for (x in 0 until w) if (body[y * w + x]) { n++; if (n >= MIN_ROW_PIXELS) return true }
            return false
        }
        val top = (0 until h).firstOrNull(::rowHasBody)
        val bottom = (h - 1 downTo 0).firstOrNull(::rowHasBody)
        val fullBody = top != null && bottom != null && top > 1 && bottom < h - 2
        val size = if (top != null && bottom != null) (bottom - top).toDouble() / h else 0.0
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
        // Arms crossed on the chest keep the elbows above the waist; a hanging arm joins its outline.
        val armsLow = shoulderY != null && hipY != null &&
            listOf(ELBOW_L, ELBOW_R, WRIST_L, WRIST_R).any { i -> joints[i]?.let { it.visibility > 0.5 && it.y > shoulderY + ARM_LINE * (hipY - shoulderY) } == true }
        val base = Read(joints, facing, null, fullBody, span, size = size, armsLow = armsLow)
        val seen = if (outline || both) {
            if (fullBody && facing != null && centreX != null && mouthY != null && shoulderY != null && hipY != null && hipY > shoulderY) {
                view(ts, w, h, facing, top!!, bottom!!, mouthY * h, shoulderY * h, hipY * h, (span ?: 0.0) * w, joints, clear = both)
            } else {
                null
            }
        } else {
            null
        }
        val read = base.copy(view = seen)
        if (outline) return read
        if (rows == null || centreX == null || scale == null || facing == null || !fullBody) {
            return read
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
        if (TurnScan.Level.WAIST !in widths) return read
        val waistRow = (rows.waist * h).toInt()
        val armIn = both && com.squeeze.core.scan.TurnSolver.armInside(certain, w, waistRow, cx, armsAt(waistRow, w, h, joints), (hipY!! - shoulderY!!) * h)
        return read.copy(frame = TurnScan.Frame(facing, widths, scale), armInWaist = armIn)
    }

    /** The outline from the crown to below the seat, to a fraction of a pixel, every few rows. */
    private fun view(
        ts: Long, w: Int, h: Int, facing: Double, top: Int, bottom: Int, mouth: Double, shoulder: Double, hip: Double, span: Double, joints: Map<Int, Joint>, clear: Boolean,
    ): com.squeeze.core.scan.TurnView {
        fun mid(a: Int, b: Int) = ((joints[a]?.x ?: 0.5) + (joints[b]?.x ?: 0.5)) / 2 * w
        val chest = mid(SHOULDER_L, SHOULDER_R)
        val seat = mid(HIP_L, HIP_R)
        val step = (h / 320).coerceAtLeast(2)
        val reach = (w * 0.02).toInt().coerceAtLeast(3)
        val at = (top + step..(hip + 0.25 * (hip - shoulder)).toInt().coerceAtMost(h - 1) step step).toList()
        // The body's own middle at each row, since people lean a little as they turn.
        val widths = DoubleArray(at.size) { i ->
            val along = ((at[i] - shoulder) / (hip - shoulder)).coerceIn(0.0, 1.0)
            val middle = (chest + (seat - chest) * along).toInt()
            if (clear && com.squeeze.core.scan.TurnSolver.armInside(certain, w, at[i], middle, armsAt(at[i], w, h, joints), hip - shoulder)) {
                Double.NaN
            } else {
                com.squeeze.core.scan.TurnSolver.width(certain, w, at[i], middle, reach)
            }
        }
        return com.squeeze.core.scan.TurnView(
            ts, facing, DoubleArray(at.size) { at[it].toDouble() }, widths, edge(w, top, -1), edge(w, bottom, 1), mouth, shoulder, hip, span,
        )
    }

    /** Where the middle of each arm is at [row], in pixels, for the arms seen to reach it. */
    private fun armsAt(row: Int, w: Int, h: Int, joints: Map<Int, Joint>): List<Double> =
        listOf(Triple(SHOULDER_L, ELBOW_L, WRIST_L), Triple(SHOULDER_R, ELBOW_R, WRIST_R)).mapNotNull { (s, e, r) ->
            fun p(i: Int) = joints[i]?.takeIf { it.visibility > 0.5 }?.let { it.x * w to it.y * h }
            val shoulder = p(s)
            val elbow = p(e) ?: return@mapNotNull null
            val wrist = p(r)
            // The hand goes on past the wrist, about a third of a forearm.
            val hand = wrist?.let { (x, y) -> x + (x - elbow.first) * 0.35 to y + (y - elbow.second) * 0.35 }
            listOfNotNull(shoulder, elbow, hand).zipWithNext().firstNotNullOfOrNull { (a, b) ->
                val (top, low) = if (a.second <= b.second) a to b else b to a
                if (row < top.second || row > low.second || low.second - top.second < 1) null else top.first + (low.first - top.first) * (row - top.second) / (low.second - top.second)
            }
        }

    /** The outline's end at [row], to a fraction of a row, looking [way] for where the body stops. */
    private fun edge(w: Int, row: Int, way: Int): Double {
        fun most(r: Int): Float {
            var m = 0f
            val o = r * w
            if (r < 0 || o + w > certain.size) return 0f
            for (x in 0 until w) if (certain[o + x] > m) m = certain[o + x]
            return m
        }
        val a = most(row)
        val b = most(row + way)
        return row + way * if (a - b > 1e-3f) ((a - MASK_THRESHOLD) / (a - b)).toDouble().coerceIn(0.0, 1.0) else 0.0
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
        const val ELBOW_L = 13
        const val ELBOW_R = 14
        const val WRIST_L = 15
        const val WRIST_R = 16
        /** How far down the trunk an elbow may be before it is in the waist's way. */
        const val ARM_LINE = 0.5
        const val HIP_L = 23
        const val HIP_R = 24
        const val MASK_THRESHOLD = 0.5f
        const val MIN_ROW_PIXELS = 3
    }
}
