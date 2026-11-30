package com.squeeze.app.scan

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteOrder
import kotlin.coroutines.resume

/**
 * The phone's depth camera, on phones that have one: how far away the body is, in centimetres.
 *
 * Used for one thing, the scan's scale. A pixel at a known distance spans a known size, so the
 * girths no longer rest on the user's height and on where the outline's top and bottom rows
 * fell. Read once, for a second and a half while the user stands facing the camera, then the
 * depth camera is closed and the ordinary camera takes over for the turn.
 *
 * Nothing is kept. Never throws: any failure is "no depth", and the scan scales from height.
 */
object DepthProbe {

    /** @param facing CameraCharacteristics.LENS_FACING_FRONT or _BACK */
    data class DepthCamera(val id: String, val facing: Int)

    fun find(context: Context): DepthCamera? = runCatching {
        val manager = context.getSystemService(CameraManager::class.java) ?: return null
        manager.cameraIdList.firstNotNullOfOrNull { id ->
            val c = manager.getCameraCharacteristics(id)
            val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: return@firstNotNullOfOrNull null
            val depth = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT in caps
            val sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.DEPTH16)
            val facing = c.get(CameraCharacteristics.LENS_FACING) ?: return@firstNotNullOfOrNull null
            if (depth && !sizes.isNullOrEmpty()) DepthCamera(id, facing) else null
        }
    }.getOrNull()

    /**
     * The ordinary camera's focal length in pixels for an upright frame [frameHeightPx] tall,
     * from its lens and sensor size. The frame's long side runs along the sensor's long side.
     */
    fun focalPx(context: Context, facing: Int, frameHeightPx: Int): Double? = runCatching {
        val manager = context.getSystemService(CameraManager::class.java) ?: return null
        val c = manager.cameraIdList.asSequence()
            .map { manager.getCameraCharacteristics(it) }
            .firstOrNull {
                it.get(CameraCharacteristics.LENS_FACING) == facing &&
                    it.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                        ?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) == true
            } ?: return null
        val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return null
        val sensor = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        val longMm = maxOf(sensor.width, sensor.height).toDouble()
        if (focal <= 0f || longMm <= 0.0) return null
        focal / longMm * frameHeightPx
    }.getOrNull()

    /**
     * Distance to the body in the middle of the depth camera's view, in centimetres, or null.
     *
     * The nearest quarter of the readings in the centre patch is taken, because the patch is
     * wider than a torso and the wall behind it is further away.
     */
    @SuppressLint("MissingPermission")
    suspend fun distanceCm(context: Context, camera: DepthCamera, millis: Long = 1500): Double? {
        val manager = context.getSystemService(CameraManager::class.java) ?: return null
        val thread = HandlerThread("depth").apply { start() }
        val handler = Handler(thread.looper)
        val readings = mutableListOf<Double>()
        var device: CameraDevice? = null
        var reader: ImageReader? = null
        try {
            val size = manager.getCameraCharacteristics(camera.id)
                .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                ?.getOutputSizes(ImageFormat.DEPTH16)
                ?.maxByOrNull { it.width * it.height } ?: return null
            val depthReader = ImageReader.newInstance(size.width, size.height, ImageFormat.DEPTH16, 4).apply {
                setOnImageAvailableListener({ r ->
                    val image = runCatching { r.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                    runCatching { centreDistanceMm(image) }.getOrNull()?.let { synchronized(readings) { readings += it } }
                    image.close()
                }, handler)
            }
            reader = depthReader
            val opened = withTimeoutOrNull(2000) {
                suspendCancellableCoroutine<CameraDevice?> { cont ->
                    manager.openCamera(camera.id, object : CameraDevice.StateCallback() {
                        override fun onOpened(d: CameraDevice) { if (cont.isActive) cont.resume(d) else d.close() }
                        override fun onDisconnected(d: CameraDevice) { d.close(); if (cont.isActive) cont.resume(null) }
                        override fun onError(d: CameraDevice, error: Int) { d.close(); if (cont.isActive) cont.resume(null) }
                    }, handler)
                }
            } ?: return null
            device = opened
            val surface = depthReader.surface
            val session = withTimeoutOrNull(2000) {
                suspendCancellableCoroutine<CameraCaptureSession?> { cont ->
                    @Suppress("DEPRECATION")
                    opened.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(s: CameraCaptureSession) { if (cont.isActive) cont.resume(s) }
                        override fun onConfigureFailed(s: CameraCaptureSession) { if (cont.isActive) cont.resume(null) }
                    }, handler)
                }
            } ?: return null
            val request = opened.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }.build()
            session.setRepeatingRequest(request, null, handler)
            kotlinx.coroutines.delay(millis)
            runCatching { session.stopRepeating() }
            session.close()
        } catch (_: Throwable) {
            return null
        } finally {
            runCatching { device?.close() }
            runCatching { reader?.close() }
            thread.quitSafely()
        }
        val all = synchronized(readings) { readings.sorted() }
        if (all.size < 3) return null
        return all[all.size / 2] / 10.0
    }

    /** DEPTH16: 13 bits of millimetres and 3 of confidence, where 0 means certain and 1 means none. */
    private fun centreDistanceMm(image: android.media.Image): Double? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer.order(ByteOrder.nativeOrder())
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride.coerceAtLeast(2)
        val w = image.width
        val h = image.height
        val values = mutableListOf<Int>()
        for (y in (h * 4 / 10) until (h * 6 / 10)) {
            for (x in (w * 4 / 10) until (w * 6 / 10)) {
                val index = y * rowStride + x * pixelStride
                if (index + 1 >= buffer.limit()) continue
                val raw = buffer.getShort(index).toInt() and 0xFFFF
                val mm = raw and 0x1FFF
                val confidence = (raw shr 13) and 0x7
                if (confidence == 1) continue
                if (mm in 600..5000) values += mm
            }
        }
        if (values.size < 20) return null
        values.sort()
        return values[values.size / 4].toDouble()
    }
}
