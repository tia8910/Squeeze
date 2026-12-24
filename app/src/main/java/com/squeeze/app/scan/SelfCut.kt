package com.squeeze.app.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.Matte
import com.squeeze.core.scan.SelfPicture
import com.squeeze.core.scan.SelfZones

private const val W = SelfPicture.WIDE
private const val H = SelfPicture.TALL
private const val SOFT_W = 192
private const val SOFT_H = 320
private const val SHEET_W = W * 2 + SOFT_W

/**
 * The user cut out of a photo of their own, laid out the way the coach's clip is so the same light
 * draws both: the picture, then the outline, then a small blurred outline at the top right.
 */
class SelfCut(
    val sheet: Bitmap,
    val pose: FrontPoseGeometry,
    val fadeFrom: Float,
    val fadeTo: Float,
    /** How far the arms reach to each side, as fractions of the picture. */
    val from: Float,
    val to: Float,
    /** The photo before the cut, in the same place; only for showing the cut being made. */
    val before: Bitmap? = null,
) {
    companion object {
        fun of(stage: Bitmap, rough: FloatArray, pose: FrontPoseGeometry, place: SelfPicture.Placement, photoWide: Int, photoTall: Int): SelfCut? {
            val pixels = IntArray(W * H)
            stage.getPixels(pixels, 0, W, 0, 0, W, H)
            val luma = FloatArray(W * H) { k ->
                val p = pixels[k]
                (0.3f * ((p shr 16) and 0xFF) + 0.59f * ((p shr 8) and 0xFF) + 0.11f * (p and 0xFF)) / 255f
            }
            val alpha = Matte.refine(luma, rough, W, H)
            // Nothing outside the photo itself.
            val left = place.dx + 1
            val right = place.dx + photoWide * place.scale - 1
            val top = place.dy + 1
            val bottom = place.dy + photoTall * place.scale - 1
            for (k in alpha.indices) if (k % W < left || k % W > right || k / W < top || k / W > bottom) alpha[k] = 0f
            Matte.largest(alpha, W, H)
            val sides = SelfPicture.extent(BooleanArray(W * H) { alpha[it] > 0.5f }, W, H) ?: return null
            Matte.clean(pixels, alpha, W, H)

            val soft = FloatArray(SOFT_W * SOFT_H) { k ->
                val x = (((k % SOFT_W + 0.5f) / SOFT_W * 1.2f - 0.1f) * W).toInt()
                val y = ((k / SOFT_W + 0.5f) / SOFT_H * H).toInt()
                if (x in 0 until W) alpha[y * W + x] else 0f
            }
            Matte.blur(soft, FloatArray(soft.size), SOFT_W, SOFT_H, 2)

            val sheet = Bitmap.createBitmap(SHEET_W, H, Bitmap.Config.ARGB_8888)
            sheet.eraseColor(android.graphics.Color.BLACK)
            sheet.setPixels(pixels, 0, W, 0, 0, W, H)
            sheet.setPixels(IntArray(W * H) { grey(alpha[it]) }, 0, W, W, 0, W, H)
            sheet.setPixels(IntArray(soft.size) { grey(soft[it]) }, 0, SOFT_W, W * 2, 0, SOFT_W, SOFT_H)
            return SelfCut(sheet, pose, place.fadeFrom, place.fadeTo, sides.left, sides.right, stage)
        }

        private fun grey(v: Float): Int {
            val g = (v * 255 + 0.5f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }

        const val SHEET_WIDE = SHEET_W
    }

    /** What the home draws, with the face covered when [hideFace]. Slow: off the main thread. */
    fun look(female: Boolean, hideFace: Boolean): SelfLook {
        val shown = if (hideFace) covered() else sheet
        val zones = Bitmap.createBitmap(SelfZones.paint(pose, female), SelfZones.HALF * 2, SelfZones.TALL, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(W * H)
        val matte = IntArray(W * H)
        shown.getPixels(pixels, 0, W, 0, 0, W, H)
        shown.getPixels(matte, 0, W, W, 0, W, H)
        for (k in pixels.indices) {
            val fade = 1f - ((k / W / H.toFloat() - fadeFrom) / (fadeTo - fadeFrom)).coerceIn(0f, 1f)
            pixels[k] = (((matte[k] and 0xFF) * fade).toInt() shl 24) or (pixels[k] and 0xFFFFFF)
        }
        return SelfLook(this, shown, zones, Bitmap.createBitmap(pixels, W, H, Bitmap.Config.ARGB_8888))
    }

    /** The sheet with the face made of a few soft patches, so it cannot be told who it is. */
    private fun covered(): Bitmap {
        val face = SelfPicture.face(pose) ?: return sheet
        val area = Rect((face.left * W).toInt(), (face.top * H).toInt(), (face.right * W).toInt(), (face.bottom * H).toInt())
        if (!area.intersect(0, 0, W, H) || area.width() < 8 || area.height() < 8) return sheet
        val out = sheet.copy(Bitmap.Config.ARGB_8888, true)
        val few = Bitmap.createBitmap(5, 6, Bitmap.Config.ARGB_8888)
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        // Halved step by step, so every patch is the average of what it covers.
        var small = Bitmap.createBitmap(sheet, area.left, area.top, area.width(), area.height())
        while (small.width > 20) small = Bitmap.createScaledBitmap(small, small.width / 2, (small.height / 2).coerceAtLeast(1), true)
        Canvas(few).drawBitmap(small, null, Rect(0, 0, 5, 6), smooth)
        Canvas(out).apply {
            clipPath(Path().apply { addOval(RectF(area), Path.Direction.CW) })
            drawBitmap(few, null, area, smooth)
        }
        return out
    }
}

/** [cut] ready to draw: [sheet] for the light, [zones] for the colours, [figure] on its own. */
class SelfLook(val cut: SelfCut, val sheet: Bitmap, val zones: Bitmap, val figure: Bitmap)
