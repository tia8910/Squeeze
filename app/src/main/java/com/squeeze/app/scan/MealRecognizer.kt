package com.squeeze.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.squeeze.core.nutrition.MealReader
import com.squeeze.core.nutrition.PlateCut
import com.squeeze.core.nutrition.PlateCutter
import com.squeeze.core.nutrition.PlateRing
import com.squeeze.core.nutrition.ScanFood
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * A plate as the phone sees it, before names are settled.
 *
 * @param picture the plate, cut out of the photo; kept only while the screen is open
 * @param patches how each patch looks to the model, in the order of [cut]'s patches
 */
class PlateLook(val picture: Bitmap, val cut: PlateCut, val patches: List<DoubleArray?>, val whole: DoubleArray?)

/**
 * Looks at a meal on the phone, with the image model the body and machine scans already use: no
 * new model and no upload. The deciding is in [PlateCutter] and [MealReader].
 */
@Singleton
class MealRecognizer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clip: ClipAppearance,
) {
    /** The foods it can name. */
    val foods: List<ScanFood> by lazy { runCatching(::load).getOrDefault(emptyList()) }

    /**
     * @param ring where the plate is in [photo], in its pixels, or null to look for it
     * @param onProgress from 0 to 1
     * @return null when the model cannot run on this phone
     */
    fun look(photo: Bitmap, ring: PlateRing?, onProgress: (Float) -> Unit = {}): PlateLook? {
        val at = ring ?: find(photo)
        // The plate and a little of the table, so the picture is always at the same scale.
        val half = at.r * 1.14
        val left = (at.x - half).toInt().coerceIn(0, photo.width - 2)
        val top = (at.y - half).toInt().coerceIn(0, photo.height - 2)
        val side = (half * 2).toInt()
        val w = side.coerceAtMost(photo.width - left).coerceAtLeast(2)
        val h = side.coerceAtMost(photo.height - top).coerceAtLeast(2)
        val picture = Bitmap.createBitmap(photo, left, top, w, h).let { if (it === photo) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        val k = PlateCutter.WIDTH.toDouble() / w
        val cut = PlateCutter.cut(pixels(picture), PlateRing((at.x - left) * k, (at.y - top) * k, at.r * k))
        onProgress(0.1f)
        val total = 1 + cut.patches.size
        val whole = embed(picture, cut.ring.x, cut.ring.y, cut.ring.r * 1.03) ?: return null
        onProgress(0.1f + 0.9f / total)
        val patches = cut.patches.mapIndexed { i, p ->
            val cx = (p.left + p.right) / 2.0
            val cy = (p.top + p.bottom) / 2.0
            val reach = max(max(p.right - p.left, p.bottom - p.top).toDouble(), PlateCutter.WIDTH * 0.12) / 2
            // Seen twice, close and with a little around it: the two together are right more often.
            MealReader.together(embed(picture, cx, cy, reach * 1.36), embed(picture, cx, cy, reach * 1.04))
                .also { onProgress(0.1f + 0.9f * (i + 2) / total) }
        }
        return PlateLook(picture, cut, patches, whole)
    }

    /** The plate in a photo from the gallery, with no ring to go by. */
    private fun find(photo: Bitmap): PlateRing {
        val r = PlateCutter.cut(pixels(photo)).ring
        val k = photo.width.toDouble() / PlateCutter.WIDTH
        return PlateRing(r.x * k, r.y * k, r.r * k)
    }

    private fun embed(picture: Bitmap, x: Double, y: Double, reach: Double): DoubleArray? {
        val k = picture.width.toDouble() / PlateCutter.WIDTH
        val left = ((x - reach) * k).toInt().coerceIn(0, picture.width - 2)
        val top = ((y - reach) * k).toInt().coerceIn(0, picture.height - 2)
        val right = ((x + reach) * k).toInt().coerceIn(left + 1, picture.width)
        val bottom = ((y + reach) * k).toInt().coerceIn(top + 1, picture.height)
        val crop = Bitmap.createBitmap(picture, left, top, right - left, bottom - top)
        return clip.embedImage(crop).also { if (crop !== picture) crop.recycle() }
    }

    /** [PlateCutter.WIDTH] wide. Halved on the way down, so every pixel counts and none is skipped. */
    private fun pixels(photo: Bitmap): IntArray {
        var image = photo
        while (image.width > PlateCutter.WIDTH * 2) {
            val next = Bitmap.createScaledBitmap(image, image.width / 2, (image.height / 2).coerceAtLeast(1), true)
            if (image !== photo) image.recycle()
            image = next
        }
        val h = (photo.height.toDouble() * PlateCutter.WIDTH / photo.width).toInt().coerceIn(40, PlateCutter.WIDTH * 3)
        val small = Bitmap.createScaledBitmap(image, PlateCutter.WIDTH, h, true)
        if (image !== photo && image !== small) image.recycle()
        val out = IntArray(PlateCutter.WIDTH * h)
        small.getPixels(out, 0, PlateCutter.WIDTH, 0, 0, PlateCutter.WIDTH, h)
        if (small !== photo) small.recycle()
        return out
    }

    private fun load(): List<ScanFood> {
        val json = JSONObject(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        val scale = json.getJSONArray("scale")
        val bytes = Base64.decode(json.getString("vectors"), Base64.DEFAULT)
        val size = bytes.size / scale.length()
        val rows = json.getJSONArray("foods")
        var at = 0
        return (0 until rows.length()).map { i ->
            val f = rows.getJSONObject(i)
            val vectors = List(f.getInt("words")) {
                val s = scale.getDouble(at) / 127
                DoubleArray(size) { d -> bytes[at * size + d] * s }.also { at++ }
            }
            ScanFood(f.getString("name"), vectors, f.optDouble("load").takeIf { !it.isNaN() }, f.optBoolean("poured"), f.optBoolean("dish"))
        }
    }

    private companion object {
        const val ASSET = "clip_food.json"
    }
}
