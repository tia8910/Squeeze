package com.squeeze.app.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.squeeze.app.scan.SelfCut
import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.PosePoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/**
 * The user's own picture for the home, encrypted with the same key as the scan photos and only on
 * this phone: what stands there now, and the first scan to compare it with.
 */
@Singleton
class MyPictureStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val photos: ScanPhotoStore,
) {
    private val prefs = context.getSharedPreferences("squeeze_my_picture", Context.MODE_PRIVATE)
    private val directory: File get() = File(context.filesDir, "my_picture").apply { mkdirs() }

    /** Whether the user stands on the home, rather than the coach. */
    var showing: Boolean
        get() = prefs.getBoolean("showing", false)
        set(v) = prefs.edit().putBoolean("showing", v).apply()

    var hideFace: Boolean
        get() = prefs.getBoolean("hide_face", false)
        set(v) = prefs.edit().putBoolean("hide_face", v).apply()

    /** The scan photo each picture was cut from; null for a photo the user chose. */
    fun source(slot: Slot): String? = prefs.getString(slot.name, null)
    fun has(slot: Slot): Boolean = file(slot).exists()

    /** Changes whenever the picture does. */
    fun version(slot: Slot): Long = file(slot).lastModified()

    fun save(slot: Slot, cut: SelfCut, source: String?): Boolean = runCatching {
        val head = JSONObject()
            .put("fade", JSONArray(listOf(cut.fadeFrom.toDouble(), cut.fadeTo.toDouble(), cut.from.toDouble(), cut.to.toDouble())))
            .put("pose", JSONArray(cut.pose.points().map { p -> p?.let { JSONArray(listOf(it.x, it.y)) } ?: JSONObject.NULL }))
            .toString().toByteArray()
        val picture = ByteArrayOutputStream().use {
            cut.sheet.compress(Bitmap.CompressFormat.JPEG, 92, it)
            it.toByteArray()
        }
        val plain = ByteBuffer.allocate(4 + head.size + picture.size).putInt(head.size).put(head).put(picture).array()
        // Beside the old one first, so a full phone does not lose it.
        val next = File(directory, slot.name + ".next")
        next.writeBytes(photos.encrypt(plain))
        check(next.renameTo(file(slot)))
        prefs.edit().putString(slot.name, source).commit()
        true
    }.getOrDefault(false)

    fun load(slot: Slot): SelfCut? = runCatching {
        val plain = photos.decrypt(file(slot).takeIf { it.exists() }?.readBytes() ?: return null) ?: return null
        val long = ByteBuffer.wrap(plain).int
        val head = JSONObject(String(plain, 4, long))
        val sheet = BitmapFactory.decodeByteArray(plain, 4 + long, plain.size - 4 - long) ?: return null
        if (sheet.width != SelfCut.SHEET_WIDE) return null
        val points = head.getJSONArray("pose").let { a ->
            List(a.length()) { i -> a.optJSONArray(i)?.let { PosePoint(it.getDouble(0), it.getDouble(1)) } }
        }
        val fade = head.getJSONArray("fade")
        fun f(i: Int) = fade.getDouble(i).toFloat()
        SelfCut(sheet, pose(points) ?: return null, f(0), f(1), f(2), f(3))
    }.getOrNull()

    fun delete(slot: Slot) {
        runCatching { file(slot).delete() }
        prefs.edit().remove(slot.name).commit()
    }

    /** Everything about the user's picture leaves the phone. */
    fun deleteAll() {
        Slot.entries.forEach(::delete)
        showing = false
    }

    private fun file(slot: Slot) = File(directory, slot.name)

    enum class Slot { NOW, FIRST }

    private fun FrontPoseGeometry.points() =
        listOf(shoulderLeft, shoulderRight, hipLeft, hipRight, nose, mouth, elbowLeft, elbowRight, wristLeft, wristRight, kneeLeft, kneeRight)

    private fun pose(p: List<PosePoint?>): FrontPoseGeometry? {
        if (p.size < 12) return null
        return FrontPoseGeometry(
            shoulderLeft = p[0] ?: return null, shoulderRight = p[1] ?: return null, hipLeft = p[2] ?: return null, hipRight = p[3] ?: return null,
            nose = p[4], mouth = p[5], elbowLeft = p[6], elbowRight = p[7], wristLeft = p[8], wristRight = p[9], kneeLeft = p[10], kneeRight = p[11],
        )
    }
}
