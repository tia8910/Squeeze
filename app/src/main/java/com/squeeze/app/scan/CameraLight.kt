package com.squeeze.app.scan

import android.graphics.Bitmap
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Preview
import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.LightMeter
import com.squeeze.core.scan.LightReading

/**
 * How much light the camera is working with, from the exposure it chose for the preview. Every
 * decision is in [LightMeter]; nothing here throws.
 */
class CameraLight {

    /** Exposure value at ISO 100; null until the camera reports, or on one that does not. */
    @Volatile
    var ev: Double? = null
        private set

    private val listener = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            val boost = result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)?.let { it * boost / 100 }
            val now = LightMeter.exposureValue(
                result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                iso,
                result.get(CaptureResult.LENS_APERTURE)?.toDouble(),
            ) ?: return
            ev = ev?.let { it + 0.1 * (now - it) } ?: now
        }
    }

    /** Listens to the exposure of the preview being built. */
    @OptIn(ExperimentalCamera2Interop::class)
    fun listenTo(preview: Preview.Builder): Preview.Builder {
        ev = null
        runCatching { Camera2Interop.Extender(preview).setSessionCaptureCallback(listener) }
        return preview
    }

    companion object {
        private const val ROWS = 160

        /** The light in [frame], which is upright; null when it cannot be read. */
        fun read(frame: Bitmap, pose: FrontPoseGeometry?, ev: Double?, sideOn: Boolean = false): LightReading? = runCatching {
            val width = (frame.width * ROWS / frame.height).coerceAtLeast(16)
            val sized = Bitmap.createScaledBitmap(frame, width, ROWS, true)
            val pixels = IntArray(width * ROWS)
            sized.getPixels(pixels, 0, width, 0, 0, width, ROWS)
            if (sized !== frame) sized.recycle()
            for (i in pixels.indices) {
                val p = pixels[i]
                pixels[i] = (299 * ((p shr 16) and 0xFF) + 587 * ((p shr 8) and 0xFF) + 114 * (p and 0xFF)) / 1000
            }
            LightMeter.read(pixels, width, pose, ev, sideOn)
        }.getOrNull()
    }
}
