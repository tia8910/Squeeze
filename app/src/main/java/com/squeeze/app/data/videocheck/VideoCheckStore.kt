package com.squeeze.app.data.videocheck

import android.content.Context
import com.squeeze.app.data.crypto.ChunkedFileCipher
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.core.physique.CheckChange
import com.squeeze.core.physique.PoseMark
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
    /** How each pose was held; empty for checks from before it was read. */
    val marks: List<PoseMark> = emptyList(),
    /** What moved since the check before, when it was more than two checks can differ by. */
    val changes: List<CheckChange> = emptyList(),
)

/**
 * Coached video checks on this phone: each in its own folder in the app's private storage, with
 * the video, and a small report. The report (body fat, scores, posture) is encrypted with the
 * photo key, and the photos go through [ScanPhotoStore] like every other photo.
 *
 * The video is encrypted at rest too, once the check is saved: [ChunkedFileCipher] streams it
 * through AES-GCM in chunks under a per-file key, and that key is wrapped by the photo store's
 * hardware-backed Keystore key. To play one, [playable] decrypts it into a temporary file in the
 * app's no-backup folder; the screen deletes it when it closes, and [sweepPlayback] removes any
 * left behind. Plain recordings from older versions are sealed by [sealPlainVideos].
 *
 * The video stays in private storage, out of the gallery and out of every backup; a recording
 * that never became a check (the app was closed mid-recording) is swept by [sweepOrphans].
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

    /** The stored video of check [id], sealed or (until it is sealed) plain; null when none. */
    fun video(id: String): File? = File(File(root, id), VIDEO_ENCRYPTED).takeIf { it.exists() && it.length() > 0 }
        ?: File(File(root, id), VIDEO).takeIf { it.exists() && it.length() > 0 }

    private val playRoot: File get() = File(context.noBackupFilesDir, PLAY_DIRECTORY).apply { mkdirs() }

    /**
     * Encrypts the plain recording of check [id] and removes the plain file. Streams through a
     * small buffer, so the size of the video does not matter. Call off the main thread.
     *
     * @return true when the check now has a sealed video (or had one already)
     */
    @Synchronized
    fun sealVideo(id: String): Boolean {
        val dir = File(root, id)
        val plain = File(dir, VIDEO)
        val sealed = File(dir, VIDEO_ENCRYPTED)
        if (!plain.exists() || plain.length() == 0L) {
            plain.delete()
            return sealed.exists()
        }
        return runCatching {
            ChunkedFileCipher.encryptFile(plain, sealed, wrapKey = { photos.encrypt(it) })
            plain.delete()
            true
        }.getOrDefault(false)
    }

    /**
     * Seals every plain video kept by an older version. Only folders that already hold a report
     * are touched, so a recording in progress is left alone. Call off the main thread.
     */
    fun sealPlainVideos() {
        root.listFiles().orEmpty().forEach { dir ->
            val hasReport = File(dir, REPORT_ENCRYPTED).exists() || File(dir, REPORT).exists()
            if (dir.isDirectory && hasReport && File(dir, VIDEO).exists()) sealVideo(dir.name)
        }
    }

    /**
     * Decrypts the video of check [id] into a temporary file for playback, or null when there is
     * none or it cannot be opened. The caller deletes the file with [releasePlayable] when the
     * player closes. Call off the main thread.
     */
    fun playable(id: String): File? {
        if (File(File(root, id), VIDEO).exists()) sealVideo(id)
        val sealed = File(File(root, id), VIDEO_ENCRYPTED).takeIf { it.exists() && it.length() > 0 } ?: return null
        val out = File(playRoot, "${UUID.randomUUID()}.mp4")
        return runCatching {
            ChunkedFileCipher.decryptFile(sealed, out, unwrapKey = { photos.decrypt(it) })
            out
        }.getOrElse {
            out.delete()
            null
        }
    }

    /** Deletes a file handed out by [playable]. */
    fun releasePlayable(file: File?) {
        if (file != null && file.parentFile == playRoot) file.delete()
    }

    /** Removes every decrypted playback file left behind (the app was closed mid-playback). */
    fun sweepPlayback() {
        File(context.noBackupFilesDir, PLAY_DIRECTORY).listFiles().orEmpty().forEach { it.delete() }
    }

    /** How many videos to keep; null keeps all. */
    var keep: Int?
        get() = prefs.getInt(KEY_KEEP, VideoCheck.DEFAULT_KEEP).takeIf { it >= 0 }
        set(value) {
            prefs.edit().putInt(KEY_KEEP, value ?: -1).apply()
            prune()
        }

    fun save(record: VideoCheckRecord) {
        val dir = File(root, record.id).apply { mkdirs() }
        // The video is sealed before the report is written. Should that fail (a full disk), the
        // report still saves and [sealPlainVideos] tries again the next time checks are opened.
        sealVideo(record.id)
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
        VideoCheck.videosToDrop(withVideo, keep).forEach { id ->
            File(File(root, id), VIDEO).delete()
            File(File(root, id), VIDEO_ENCRYPTED).delete()
        }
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
            }.filter(com.squeeze.core.scan.PostureAnalysis::believable),
            symmetry = o.optJSONArray("symmetry").objects().mapNotNull {
                val group = runCatching { MuscleGroup.valueOf(it.getString("group")) }.getOrNull() ?: return@mapNotNull null
                val side = runCatching { BodySide.valueOf(it.getString("weaker")) }.getOrNull() ?: return@mapNotNull null
                MuscleBalance(group, side, it.getDouble("gap"))
            },
            marks = o.optJSONArray("marks").objects().mapNotNull {
                val step = runCatching { VideoCheck.Step.valueOf(it.getString("step")) }.getOrNull() ?: return@mapNotNull null
                PoseMark(step, it.getInt("score"), it.getString("note"))
            },
            changes = o.optJSONArray("changes").objects().map { CheckChange(it.getString("text"), it.getBoolean("better")) },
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
        .put("marks", JSONArray(marks.map { JSONObject().put("step", it.step.name).put("score", it.score).put("note", it.note) }))
        .put("changes", JSONArray(changes.map { JSONObject().put("text", it.text).put("better", it.better) }))

    private fun JSONArray?.objects(): List<JSONObject> =
        this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()

    private companion object {
        const val DIRECTORY = "video_checks"
        /** The plain recording, written by the camera and sealed when the check is saved. */
        const val VIDEO = "video.mp4"
        const val VIDEO_ENCRYPTED = "video.bin"
        const val PLAY_DIRECTORY = "video_play"
        /** The old plain report, read once and replaced by [REPORT_ENCRYPTED]. */
        const val REPORT = "check.json"
        const val REPORT_ENCRYPTED = "check.bin"
        const val ORPHAN_GRACE_MS = 60L * 60L * 1000L
        const val PREFS = "squeeze_video_checks"
        const val KEY_KEEP = "keep_videos"
    }
}
