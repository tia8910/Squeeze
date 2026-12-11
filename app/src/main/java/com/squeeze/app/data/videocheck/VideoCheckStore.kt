package com.squeeze.app.data.videocheck

import android.content.Context
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.core.physique.VideoCheck
import com.squeeze.core.scan.BodySide
import com.squeeze.core.scan.MuscleBalance
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PostureFinding
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One coached video check as it is kept: the video, the photo of each pose, and the report.
 *
 * @param photos step name to photo id in [ScanPhotoStore]
 */
data class VideoCheckRecord(
    val id: String,
    val recordedAt: Long,
    val durationMs: Long,
    val hasVideo: Boolean,
    val photos: Map<String, String>,
    val bodyFat: Double?,
    val bodyFatError: Double?,
    val calibrated: Boolean,
    val goal: String,
    val scores: Map<MuscleGroup, Double>,
    val posture: List<PostureFinding>,
    val symmetry: List<MuscleBalance>,
)

/**
 * Coached video checks on this phone: each in its own folder in the app's private storage, with
 * the video, and a small report. The report (body fat, scores, posture) is encrypted with the
 * photo key, and the photos go through [ScanPhotoStore] like every other photo. The video stays
 * in private storage, out of the gallery and out of every backup; a recording that never became
 * a check (the app was closed mid-recording) is swept by [sweepOrphans].
 *
 * Videos are the heavy part. Only the newest few are kept (see [VideoCheck.videosToDrop]); an
 * older check keeps its photos and report.
 *
 * Nothing here is part of the app's backup, which carries numbers only.
 */
@Singleton
class VideoCheckStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val photos: ScanPhotoStore,
) {
    private val root: File get() = File(context.filesDir, DIRECTORY).apply { mkdirs() }
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun newId(): String = UUID.randomUUID().toString()

    /** Where the recording of check [id] is written. */
    fun videoFile(id: String): File = File(File(root, id).apply { mkdirs() }, VIDEO)

    fun video(id: String): File? = File(File(root, id), VIDEO).takeIf { it.exists() && it.length() > 0 }

    /** How many videos to keep; null keeps all. */
    var keep: Int?
        get() = prefs.getInt(KEY_KEEP, VideoCheck.DEFAULT_KEEP).takeIf { it >= 0 }
        set(value) {
            prefs.edit().putInt(KEY_KEEP, value ?: -1).apply()
            prune()
        }

    fun save(record: VideoCheckRecord) {
        val dir = File(root, record.id).apply { mkdirs() }
        writeReport(dir, record.toJson().toString())
        prune()
    }

    fun list(): List<VideoCheckRecord> = root.listFiles().orEmpty()
        .mapNotNull { dir -> reportText(dir)?.let { read(dir.name, it) } }
        .sortedByDescending { it.recordedAt }

    fun get(id: String): VideoCheckRecord? = reportText(File(root, id))?.let { read(id, it) }

    /**
     * Removes folders that hold a recording but no report: a recording the app was closed in
     * the middle of. Folders younger than [graceMs] are left, so a recording in progress is
     * never touched. Safe to call at any time, off the main thread.
     */
    fun sweepOrphans(graceMs: Long = ORPHAN_GRACE_MS) {
        val now = System.currentTimeMillis()
        root.listFiles().orEmpty().forEach { dir ->
            val hasReport = File(dir, REPORT_ENCRYPTED).exists() || File(dir, REPORT).exists()
            if (dir.isDirectory && !hasReport && now - dir.lastModified() > graceMs) {
                dir.deleteRecursively()
            }
        }
    }

    /** The report's text: the encrypted file, or an older plain one, which is encrypted now. */
    private fun reportText(dir: File): String? {
        val sealed = File(dir, REPORT_ENCRYPTED)
        if (sealed.exists()) {
            return runCatching { sealed.readBytes() }.getOrNull()
                ?.let { photos.decrypt(it) }
                ?.toString(Charsets.UTF_8)
        }
        val plain = File(dir, REPORT)
        val text = runCatching { plain.readText() }.getOrNull() ?: return null
        runCatching { writeReport(dir, text) }
        return text
    }

    private fun writeReport(dir: File, text: String) {
        val sealed = File(dir, REPORT_ENCRYPTED)
        val temp = File(dir, "$REPORT_ENCRYPTED.tmp")
        temp.writeBytes(photos.encrypt(text.toByteArray(Charsets.UTF_8)))
        if (!temp.renameTo(sealed)) {
            sealed.delete()
            temp.renameTo(sealed)
        }
        File(dir, REPORT).delete()
    }

    /** Deletes the check, its video and its photos. */
    fun delete(id: String) {
        get(id)?.photos?.values?.forEach { photos.delete(it) }
        File(root, id).deleteRecursively()
    }

    /** Removes a recording that was never turned into a check, such as one the user left. */
    fun discard(id: String) {
        if (get(id) == null) File(root, id).deleteRecursively()
    }

    private fun prune() {
        val withVideo = list().filter { video(it.id) != null }.map { it.id to it.recordedAt }
        VideoCheck.videosToDrop(withVideo, keep).forEach { id -> File(File(root, id), VIDEO).delete() }
    }

    private fun read(id: String, text: String): VideoCheckRecord? = runCatching {
        val o = JSONObject(text)
        val photoJson = o.optJSONObject("photos") ?: JSONObject()
        val scoreJson = o.optJSONObject("scores") ?: JSONObject()
        VideoCheckRecord(
            id = id,
            recordedAt = o.getLong("recordedAt"),
            durationMs = o.optLong("durationMs"),
            hasVideo = video(id) != null,
            photos = photoJson.keys().asSequence().associateWith { photoJson.getString(it) },
            bodyFat = o.optDouble("bodyFat").takeIf { it.isFinite() },
            bodyFatError = o.optDouble("bodyFatError").takeIf { it.isFinite() },
            calibrated = o.optBoolean("calibrated"),
            goal = o.optString("goal", "HYPERTROPHY"),
            scores = scoreJson.keys().asSequence().mapNotNull { k ->
                runCatching { MuscleGroup.valueOf(k) }.getOrNull()?.let { it to scoreJson.getDouble(k) }
            }.toMap(),
            posture = o.optJSONArray("posture").objects().map {
                PostureFinding(it.getString("name"), it.getDouble("degrees"), it.getString("interpretation"), it.getBoolean("notable"))
            },
            symmetry = o.optJSONArray("symmetry").objects().mapNotNull {
                val group = runCatching { MuscleGroup.valueOf(it.getString("group")) }.getOrNull() ?: return@mapNotNull null
                val side = runCatching { BodySide.valueOf(it.getString("weaker")) }.getOrNull() ?: return@mapNotNull null
                MuscleBalance(group, side, it.getDouble("gap"))
            },
        )
    }.getOrNull()

    private fun VideoCheckRecord.toJson(): JSONObject = JSONObject()
        .put("recordedAt", recordedAt)
        .put("durationMs", durationMs)
        .put("photos", JSONObject(photos))
        .put("bodyFat", bodyFat ?: JSONObject.NULL)
        .put("bodyFatError", bodyFatError ?: JSONObject.NULL)
        .put("calibrated", calibrated)
        .put("goal", goal)
        .put("scores", JSONObject(scores.mapKeys { it.key.name }))
        .put("posture", JSONArray(posture.map {
            JSONObject().put("name", it.name).put("degrees", it.degrees).put("interpretation", it.interpretation).put("notable", it.notable)
        }))
        .put("symmetry", JSONArray(symmetry.map {
            JSONObject().put("group", it.group.name).put("weaker", it.weaker.name).put("gap", it.gap)
        }))

    private fun JSONArray?.objects(): List<JSONObject> =
        this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    private companion object {
        const val DIRECTORY = "video_checks"
        const val VIDEO = "video.mp4"
        /** The old plain report, read once and replaced by [REPORT_ENCRYPTED]. */
        const val REPORT = "check.json"
        const val REPORT_ENCRYPTED = "check.bin"
        const val ORPHAN_GRACE_MS = 60L * 60L * 1000L
        const val PREFS = "squeeze_video_checks"
        const val KEY_KEEP = "keep_videos"
    }
}
