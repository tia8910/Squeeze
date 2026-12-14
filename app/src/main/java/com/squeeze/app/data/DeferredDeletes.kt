package com.squeeze.app.data

import android.content.Context
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.data.videocheck.VideoCheckStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deletes held back for the length of an Undo notice.
 *
 * A delete marks its files here first (written to disk at once), and the files go only when the
 * notice ends without Undo. Undo releases the marks and nothing is lost. If the app is killed
 * inside the window, [sweep] on the next start finishes every delete still marked, so no photo
 * or video outlives the delete the user asked for.
 *
 * Marks are plain strings: `photo:<id>` (an encrypted scan or physique photo), `video:<id>` (a
 * whole video check), `physique:<epochDay>` (the body read of a scan day, kept only while a scan
 * that day exists).
 */
@Singleton
class DeferredDeletes @Inject constructor(
    @ApplicationContext context: Context,
    private val photos: ScanPhotoStore,
    private val videos: VideoCheckStore,
    private val coach: CoachRepository,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var swept = false

    private val _held = MutableStateFlow(stored())
    /** Every mark held right now, for screens that hide what is waiting to go. */
    val held: StateFlow<Set<String>> = _held.asStateFlow()

    /** Video check ids waiting to be deleted: the records list leaves them out. */
    fun hiddenVideos(marks: Set<String>): Set<String> =
        marks.filter { it.startsWith(VIDEO_KEY) }.map { it.removePrefix(VIDEO_KEY) }.toSet()

    @Synchronized
    fun hold(marks: Set<String>) {
        val next = stored() + marks
        prefs.edit().putStringSet(HELD_KEY, next).commit()
        _held.value = next
    }

    /** Undo: the marks go and every file stays. */
    @Synchronized
    fun release(marks: Set<String>) {
        val next = stored() - marks
        prefs.edit().putStringSet(HELD_KEY, next).commit()
        _held.value = next
    }

    /** The window ended without Undo: the files go now. */
    fun commit(marks: Set<String>) {
        scope.launch { finish(marks) }
    }

    /** Once per process, at start: finishes deletes left marked by a process that died. */
    fun sweep() {
        synchronized(this) {
            if (swept) return
            swept = true
        }
        val left = stored()
        if (left.isNotEmpty()) scope.launch { finish(left) }
    }

    private suspend fun finish(marks: Set<String>) {
        marks.forEach { mark ->
            runCatching {
                when {
                    mark.startsWith(PHOTO_KEY) -> photos.delete(mark.removePrefix(PHOTO_KEY))
                    mark.startsWith(VIDEO_KEY) -> videos.delete(mark.removePrefix(VIDEO_KEY))
                    mark.startsWith(PHYSIQUE_KEY) -> mark.removePrefix(PHYSIQUE_KEY).toLongOrNull()?.let { coach.deletePhysique(it) }
                    else -> Unit
                }
            }
        }
        release(marks)
    }

    private fun stored(): Set<String> = prefs.getStringSet(HELD_KEY, emptySet())?.toSet().orEmpty()

    companion object {
        private const val PREFS = "squeeze_pending_deletes"
        private const val HELD_KEY = "held"
        const val PHOTO_KEY = "photo:"
        const val VIDEO_KEY = "video:"
        const val PHYSIQUE_KEY = "physique:"
    }
}
