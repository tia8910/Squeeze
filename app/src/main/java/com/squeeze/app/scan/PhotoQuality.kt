package com.squeeze.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.squeeze.core.scan.CropRegion
import com.squeeze.core.scan.FrameQuality
import com.squeeze.core.scan.PhoneLevel

/**
 * Hands a photo's brightness to [FrameQuality] at the size its thresholds were set at. Every
 * decision lives there; nothing here throws.
 */
object PhotoQuality {

    /** How blurred [photo] is where a centred body stands, 0 sharp to 1; null when it cannot be told. */
    fun blur(photo: Bitmap, region: CropRegion = FrameQuality.CENTRE): Double? =
        runCatching { luma(photo, region)?.let { (l, w) -> FrameQuality.blur(l, w) } }.getOrNull()

    fun blurred(photo: Bitmap): Boolean = (blur(photo) ?: 0.0) >= FrameQuality.BLURRED

    fun tooDark(photo: Bitmap): Boolean =
        runCatching { luma(photo, FrameQuality.CENTRE)?.let { FrameQuality.tooDark(it.first) } }.getOrNull() ?: false

    private fun luma(photo: Bitmap, region: CropRegion): Pair<IntArray, Int>? {
        // Halved until close, then resized once: a single long jump skips pixels, and skipped
        // pixels look like sharpness that is not there.
        var image = photo
        while (image.height > FrameQuality.ROWS * 2) {
            val next = Bitmap.createScaledBitmap(image, (image.width / 2).coerceAtLeast(1), (image.height / 2).coerceAtLeast(1), true)
            if (image !== photo && image !== next) image.recycle()
            image = next
        }
        val width = (image.width.toDouble() * FrameQuality.ROWS / image.height).toInt().coerceAtLeast(1)
        val sized = Bitmap.createScaledBitmap(image, width, FrameQuality.ROWS, true)
        if (image !== photo && image !== sized) image.recycle()
        val x0 = (region.left * sized.width).toInt().coerceIn(0, sized.width - 1)
        val y0 = (region.top * sized.height).toInt().coerceIn(0, sized.height - 1)
        val w = (region.right * sized.width).toInt().coerceIn(x0 + 1, sized.width) - x0
        val h = (region.bottom * sized.height).toInt().coerceIn(y0 + 1, sized.height) - y0
        val pixels = IntArray(w * h)
        sized.getPixels(pixels, 0, w, x0, y0, w, h)
        if (sized !== photo) sized.recycle()
        for (i in pixels.indices) {
            val p = pixels[i]
            pixels[i] = (299 * ((p shr 16) and 0xFF) + 587 * ((p shr 8) and 0xFF) + 114 * (p and 0xFF)) / 1000
        }
        return pixels to w
    }
}

/** How far the phone leans from upright, read while a camera screen is open. */
class PhoneLean(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    /** Degrees from upright, smoothed; null on a phone without the sensor. */
    @Volatile
    var degrees: Double? = null
        private set

    /** Degrees the screen looks up from level, smoothed, positive when the phone leans back. */
    @Volatile
    var tilt: Double? = null
        private set

    /** Gravity along the screen's short side and its long side, smoothed: how the phone slopes. */
    @Volatile
    var slope: Pair<Double, Double>? = null
        private set

    fun start() {
        sensor?.let { manager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        manager?.unregisterListener(this)
        degrees = null
        tilt = null
        slope = null
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0].toDouble()
        val y = event.values[1].toDouble()
        slope = slope?.let { it.first + 0.3 * (x - it.first) to it.second + 0.3 * (y - it.second) } ?: (x to y)
        val lean = PhoneLevel.lean(event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble()) ?: return
        degrees = degrees?.let { it + 0.3 * (lean - it) } ?: lean
        PhoneLevel.tilt(event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble())?.let { t -> tilt = tilt?.let { it + 0.3 * (t - it) } ?: t }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
