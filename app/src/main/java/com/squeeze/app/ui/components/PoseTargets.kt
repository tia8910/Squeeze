package com.squeeze.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.squeeze.app.BuildConfig
import com.squeeze.core.form.Joint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Where the coach's joints are in one pose photo: the targets the live outline is matched on.
 *
 * @param photo the drawable these came from
 * @param joints the 33 pose landmarks, x and y as fractions of the photo; empty when the photo
 *   showed no body the pose reader could find
 * @param width the photo's width in pixels
 * @param height the photo's height in pixels
 */
data class PoseTarget(
    @DrawableRes val photo: Int,
    val joints: Map<Int, Joint>,
    val width: Int,
    val height: Int,
) {
    /** Width over height. */
    val aspect: Double get() = if (height > 0) width.toDouble() / height else 9.0 / 16.0
}

/**
 * Reads the coach's joints from the pose photos, on the phone, once.
 *
 * The pose reader runs on each photo in still image mode the first time it is needed. The
 * result is kept in memory and in a small preferences file keyed by the photo and the app's
 * version, so later checks start at once and a new version with new photos reads them again.
 * Nothing leaves the phone.
 */
object PoseTargets {

    private const val PREFS = "pose_targets"
    private const val VERSION_KEY = "version"
    private const val NONE = "none"
    private const val MODEL = "pose_landmarker_full.task"

    private val memory = HashMap<Int, PoseTarget>()
    private val mutex = Mutex()

    /** The targets already read for [photo], or null. */
    fun cached(@DrawableRes photo: Int): PoseTarget? = synchronized(memory) { memory[photo] }

    /** The targets for [photo], reading the photo the first time. Null when no body was found. */
    suspend fun load(context: Context, @DrawableRes photo: Int): PoseTarget? =
        loadAll(context, listOf(photo))[photo]

    /**
     * Reads every photo in [photos] that is not read yet, one pose reader for all of them, and
     * returns what was found for each.
     */
    suspend fun loadAll(context: Context, photos: List<Int>): Map<Int, PoseTarget?> = withContext(Dispatchers.Default) {
        mutex.withLock {
            val app = context.applicationContext
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // A new version may ship new photos: what the last one read is dropped.
            if (prefs.getInt(VERSION_KEY, -1) != BuildConfig.VERSION_CODE) {
                prefs.edit().clear().putInt(VERSION_KEY, BuildConfig.VERSION_CODE).apply()
            }
            val out = HashMap<Int, PoseTarget?>()
            var landmarker: PoseLandmarker? = null
            var triedLandmarker = false
            try {
                for (photo in photos.distinct()) {
                    val known = cached(photo)
                    if (known != null) {
                        out[photo] = known.takeIf { it.joints.isNotEmpty() }
                        continue
                    }
                    val key = key(app, photo)
                    val stored = prefs.getString(key, null)?.let { decode(photo, it) }
                    val target = stored ?: run {
                        if (!triedLandmarker) {
                            triedLandmarker = true
                            landmarker = create(app)
                        }
                        val lm = landmarker ?: return@run null
                        read(app, lm, photo)?.also { found ->
                            runCatching { prefs.edit().putString(key, encode(found)).apply() }
                        }
                    }
                    if (target != null) synchronized(memory) { memory[photo] = target }
                    out[photo] = target?.takeIf { it.joints.isNotEmpty() }
                }
            } finally {
                runCatching { landmarker?.close() }
            }
            out
        }
    }

    private fun key(context: Context, photo: Int): String {
        val name = runCatching { context.resources.getResourceEntryName(photo) }.getOrDefault("res")
        return "${name}_${photo}_${BuildConfig.VERSION_CODE}"
    }

    private fun create(context: Context): PoseLandmarker? = runCatching {
        PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(MODEL).build())
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(1)
                .build(),
        )
    }.getOrNull()

    /** The photo's joints; a target with no joints when no body was found, null when it could not be read. */
    private fun read(context: Context, landmarker: PoseLandmarker, photo: Int): PoseTarget? {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = runCatching { BitmapFactory.decodeResource(context.resources, photo, options) }.getOrNull() ?: return null
        return try {
            val result = runCatching { landmarker.detect(BitmapImageBuilder(bitmap).build()) }.getOrNull() ?: return null
            val points = result.landmarks().firstOrNull().orEmpty()
            val joints = points.mapIndexed { i, p ->
                i to Joint(p.x().toDouble(), p.y().toDouble(), p.visibility().orElse(0f).toDouble())
            }.toMap()
            PoseTarget(photo, joints, bitmap.width, bitmap.height)
        } finally {
            bitmap.recycle()
        }
    }

    private fun encode(t: PoseTarget): String {
        if (t.joints.isEmpty()) return "$NONE:${t.width}:${t.height}"
        val list = JSONArray()
        (0 until 33).forEach { i ->
            val j = t.joints[i]
            val row = JSONArray()
            if (j != null && j.x.isFinite() && j.y.isFinite() && j.visibility.isFinite()) {
                row.put(j.x).put(j.y).put(j.visibility)
            }
            list.put(row)
        }
        return JSONObject().put("w", t.width).put("h", t.height).put("j", list).toString()
    }

    private fun decode(photo: Int, text: String): PoseTarget? = runCatching {
        if (text.startsWith(NONE)) {
            val parts = text.split(':')
            return@runCatching PoseTarget(photo, emptyMap(), parts.getOrNull(1)?.toIntOrNull() ?: 0, parts.getOrNull(2)?.toIntOrNull() ?: 0)
        }
        val o = JSONObject(text)
        val list = o.getJSONArray("j")
        val joints = HashMap<Int, Joint>()
        for (i in 0 until list.length()) {
            val row = list.getJSONArray(i)
            if (row.length() == 3) joints[i] = Joint(row.getDouble(0), row.getDouble(1), row.getDouble(2))
        }
        PoseTarget(photo, joints, o.getInt("w"), o.getInt("h"))
    }.getOrNull()
}

/**
 * The coach's joints for [photo], read on the phone the first time. Null until they are ready,
 * and when the photo shows no body that could be read.
 */
@Composable
fun rememberPoseTarget(@DrawableRes photo: Int): PoseTarget? {
    val context = LocalContext.current
    val target by produceState<PoseTarget?>(initialValue = PoseTargets.cached(photo), photo) {
        value = PoseTargets.cached(photo)
        value = PoseTargets.load(context, photo)
    }
    return target?.takeIf { it.photo == photo && it.joints.isNotEmpty() }
}
