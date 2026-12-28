package com.squeeze.app.ui.physique

import com.squeeze.app.ui.components.SqueezeShape
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.db.PhysiqueCheckDao
import com.squeeze.app.data.db.PhysiqueCheckEntity
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.ui.form.CoachGhost
import com.squeeze.app.ui.form.CoachPhoto
import com.squeeze.app.ui.form.CoachView
import com.squeeze.app.ui.form.LivePose
import com.squeeze.app.ui.form.CameraDown
import com.squeeze.app.ui.form.CameraStart
import com.squeeze.app.ui.form.uprightAndMirrored
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.core.form.Joint
import com.squeeze.core.physique.PhysiquePose
import com.squeeze.core.physique.PoseMatch
import com.squeeze.core.physique.PoseMatcher
import com.squeeze.core.physique.SteadyJoints
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import com.squeeze.app.ui.components.coachClip
import com.squeeze.app.ui.components.coachPoster
import javax.inject.Inject

/** Which coach picture leads each pose, and whether it is turned the other way. */
private fun PhysiquePose.coach(): Pair<CoachView, Boolean> = when (this) {
    PhysiquePose.FRONT -> CoachView.FRONT to false
    PhysiquePose.QUARTER -> CoachView.QUARTER to false
    PhysiquePose.SIDE -> CoachView.QUARTER to true
    PhysiquePose.BACK -> CoachView.BACK to false
}

data class PhysiqueState(
    val today: Map<PhysiquePose, Bitmap> = emptyMap(),
    val before: Map<PhysiquePose, Bitmap> = emptyMap(),
    val beforeDay: LocalDate? = null,
)

@HiltViewModel
class PhysiqueCheckViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val checks: PhysiqueCheckDao,
    private val photos: ScanPhotoStore,
    private val clip: com.squeeze.app.scan.ClipAppearance,
    private val coach: com.squeeze.app.data.CoachRepository,
    private val profiles: com.squeeze.app.data.db.ProfileDao,
    private val deferred: com.squeeze.app.data.DeferredDeletes,
    private val measurements: com.squeeze.app.data.db.MeasurementDao,
    private val detector: com.squeeze.app.scan.BodyDetector,
) : ViewModel() {

    private val _state = MutableStateFlow(PhysiqueState())
    val state: StateFlow<PhysiqueState> = _state.asStateFlow()

    /**
     * The live muscle read: the on-device model on the latest frame, every second or two, for
     * the groups the current pose shows. Empty until the first read lands, and for anyone the
     * muscle wordings were not calibrated on.
     */
    private val _live = MutableStateFlow<Map<com.squeeze.core.scan.MuscleGroup, Double>>(emptyMap())
    val live: StateFlow<Map<com.squeeze.core.scan.MuscleGroup, Double>> = _live.asStateFlow()

    /** Whether the muscle read runs at all; the wordings were calibrated on men's physiques. */
    private val _readsMuscles = MutableStateFlow(false)
    val readsMuscles: StateFlow<Boolean> = _readsMuscles.asStateFlow()

    @Volatile private var reading = false

    /** This pose's live reads so far: what is shown is all of them settled, not the last one. */
    private val liveReads = mutableListOf<com.squeeze.core.scan.MuscleRead>()

    /** Groups whose score has settled: another read would hardly move it. */
    private val _settled = MutableStateFlow<Set<com.squeeze.core.scan.MuscleGroup>>(emptySet())
    val settled: StateFlow<Set<com.squeeze.core.scan.MuscleGroup>> = _settled.asStateFlow()

    /** Groups under clothing in this pose, told from its first frame; null until then. */
    private val _covered = MutableStateFlow<Set<com.squeeze.core.scan.MuscleGroup>?>(null)
    val covered: StateFlow<Set<com.squeeze.core.scan.MuscleGroup>?> = _covered.asStateFlow()

    /** Counts up on every new pose, so a read that finishes late is dropped, not shown. */
    private var liveRound = 0

    init {
        viewModelScope.launch {
            _readsMuscles.value = withContext(Dispatchers.IO) { profiles.get()?.sex == "MALE" }
        }
    }

    /** One read of the frame; dropped when the last is still running, so reads never queue. */
    fun readLive(frame: Bitmap, joints: Map<Int, Joint>, pose: PhysiquePose) {
        if (reading || !_readsMuscles.value) return
        val groups = com.squeeze.core.physique.LiveRead.groupsFor(pose)
        if (groups.isEmpty()) return
        val geometry = com.squeeze.core.physique.LiveRead.geometry(joints) ?: return
        reading = true
        val round = liveRound
        viewModelScope.launch(com.squeeze.app.data.CrashNote.guard(context, "A live muscle read failed") {}) {
            try {
                // A smeared frame reads every muscle low: wait for the next one.
                if (withContext(Dispatchers.Default) { com.squeeze.app.scan.PhotoQuality.blurred(frame) }) return@launch
                val hidden = _covered.value ?: withContext(Dispatchers.Default) { hiddenIn(detector.look(frame)) }
                    .also { if (round == liveRound) _covered.value = it }
                val scores = withContext(Dispatchers.Default) {
                    val regions = com.squeeze.core.scan.PhysiqueRegions
                        .regions(geometry, frame.width.toDouble() / frame.height)
                        .filterKeys { it in groups && it !in hidden }
                    clip.readMuscles(frame, regions, augment = false)
                }
                if (scores.isNotEmpty() && round == liveRound) {
                    liveReads += com.squeeze.core.scan.MuscleRead(scores, looks = 1)
                    val fused = com.squeeze.core.scan.MuscleFusion.combine(liveReads)
                    _live.value = fused.mapValues { it.value.value }
                    _settled.value = fused.filterValues(com.squeeze.core.scan.MuscleFusion::settled).keys
                }
            } finally {
                reading = false
            }
        }
    }

    /** The groups [look] shows mostly clothing over: a sleeve is not an arm. */
    private fun hiddenIn(look: com.squeeze.app.scan.BodyLook?): Set<com.squeeze.core.scan.MuscleGroup> =
        look?.let { com.squeeze.core.scan.PhysiqueAnalysis.hiddenGroups(it.visibility, it.visibility.keys) }.orEmpty()

    /** A new pose starts with a clean read, so last pose's numbers never show under this one. */
    fun clearLive() {
        liveRound++
        liveReads.clear()
        _covered.value = null
        _live.value = emptyMap()
        _settled.value = emptySet()
    }

    /**
     * Keeps [scores] as today's physique read, so strengths and focus areas follow it. Only a
     * relaxed read is kept: flexing reads every group higher, and a week of flexed reads against
     * relaxed ones would show progress that is not there.
     */
    private suspend fun keepRead(
        goal: com.squeeze.core.model.Goal,
        scores: Map<com.squeeze.core.scan.MuscleGroup, Double>,
        hidden: Set<com.squeeze.core.scan.MuscleGroup>,
    ) {
        if (scores.isNotEmpty()) coach.savePhysique(today, goal, scores, hidden)
    }

    private val today get() = LocalDate.now().toEpochDay()

    /** One pose of this check as it was captured: its steady reading and the muscle read then. */
    private class PoseCapture(
        val metrics: com.squeeze.core.physique.LiveMetrics?,
        val live: List<com.squeeze.core.scan.MuscleRead>,
        val covered: Set<com.squeeze.core.scan.MuscleGroup>,
        val flexed: Boolean,
        /** The photo itself, once it has landed: sharper than a live frame, and read more closely. */
        val still: kotlinx.coroutines.CompletableDeferred<Bitmap?> = kotlinx.coroutines.CompletableDeferred(),
    ) {
        /** The photo's read, begun the moment it lands, so the report is ready when the last pose is. */
        var read: kotlinx.coroutines.Deferred<PoseRead?>? = null
    }

    /** One pose's muscles settled from its photo and its live frames, and what clothing hid. */
    private class PoseRead(
        val scores: Map<com.squeeze.core.scan.MuscleGroup, Double>,
        val hidden: Set<com.squeeze.core.scan.MuscleGroup>,
    )

    /** This check's readings while each pose was held, and each pose as it was captured. */
    private val heldFrames = mutableMapOf<PhysiquePose, MutableList<com.squeeze.core.physique.LiveMetrics>>()
    private val captured = mutableMapOf<PhysiquePose, PoseCapture>()
    private var finished = false

    /** The report of the check just finished; null until it is ready, or when nothing was captured. */
    private val _report = MutableStateFlow<com.squeeze.core.physique.PhysiqueCheckReport?>(null)
    val report: StateFlow<com.squeeze.core.physique.PhysiqueCheckReport?> = _report.asStateFlow()

    /** True while the photos are read for the report. */
    private val _building = MutableStateFlow(false)
    val building: StateFlow<Boolean> = _building.asStateFlow()

    /** Every saved report, newest first. */
    private val _reports = MutableStateFlow<List<SavedPhysiqueReport>?>(null)
    val reports: StateFlow<List<SavedPhysiqueReport>?> = _reports.asStateFlow()

    /** A new check starts with nothing read. */
    fun startSession() {
        heldFrames.clear()
        captured.clear()
        finished = false
        _report.value = null
    }

    /** One frame of [pose] held: its reading counts toward the pose's steady reading. */
    fun noteHeld(pose: PhysiquePose, metrics: com.squeeze.core.physique.LiveMetrics) {
        val frames = heldFrames.getOrPut(pose) { mutableListOf() }
        if (frames.size < MAX_HELD_FRAMES) frames += metrics
    }

    /** Whether any pose of this check has its photo. */
    val anyCaptured: Boolean get() = captured.isNotEmpty()

    /** The photo of [pose] took itself: the pose's reading and muscle read are kept for the report. */
    fun noteCaptured(pose: PhysiquePose, flexed: Boolean) {
        captured[pose] = PoseCapture(
            com.squeeze.core.physique.PhysiqueCheckReports.steady(heldFrames[pose].orEmpty()),
            liveReads.toList(),
            _covered.value.orEmpty(),
            flexed,
        )
        heldFrames.remove(pose)
    }

    /** The photo of [pose] has landed, or could not be taken. */
    fun noteStill(pose: PhysiquePose, photo: Bitmap?) {
        val shot = captured[pose] ?: return
        shot.still.complete(photo)
        if (shot.read == null) shot.read = viewModelScope.async { runCatching { readPose(pose, shot) }.getOrNull() }
    }

    /**
     * The muscles of one captured pose. The photo is read the way a saved scan is, four looks at
     * each group, and the live frames count beside it: the live camera's small frames alone moved
     * a score by 11 points against the full photo.
     */
    private suspend fun readPose(pose: PhysiquePose, shot: PoseCapture): PoseRead {
        val groups = com.squeeze.core.physique.LiveRead.groupsFor(pose)
        if (!_readsMuscles.value || groups.isEmpty()) return PoseRead(emptyMap(), emptySet())
        val photo = kotlinx.coroutines.withTimeoutOrNull(STILL_WAIT_MS) { shot.still.await() }
        return withContext(Dispatchers.Default) {
            val look = photo?.let { detector.look(it) }
            val hidden = (if (look != null && look.visibility.isNotEmpty()) hiddenIn(look) else shot.covered).intersect(groups)
            val still = if (photo == null || look == null || com.squeeze.app.scan.PhotoQuality.blurred(photo)) {
                null
            } else {
                val regions = com.squeeze.core.scan.PhysiqueRegions
                    .regions(look.geometry, photo.width.toDouble() / photo.height)
                    .filterKeys { it in groups && it !in hidden }
                com.squeeze.core.scan.MuscleRead(clip.readMuscles(photo, regions), looks = 4)
            }
            val scores = com.squeeze.core.scan.MuscleFusion.combine(listOfNotNull(still) + shot.live)
                .filterKeys { it !in hidden }
                .mapValues { it.value.value }
            PoseRead(scores, hidden)
        }
    }

    /**
     * The check is over: builds its report from every captured pose, compares it with the last
     * saved report, and saves it. Photos stay where they are, encrypted on this phone.
     */
    fun finish() {
        if (finished) return
        finished = true
        val shots = captured.toMap()
        if (shots.isEmpty()) {
            _report.value = null
            return
        }
        com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.PHYSIQUE_CHECKED)
        _report.value = null
        _building.value = true
        // Finishes even if the screen is left meanwhile: reading the photos takes a few seconds,
        // and the check is not lost to a quick tap on Done.
        viewModelScope.launch(kotlinx.coroutines.NonCancellable + com.squeeze.app.data.CrashNote.guard(context, "A physique report could not be made") {}) {
            try {
                buildReport(shots)
            } finally {
                _building.value = false
            }
        }
    }

    private suspend fun buildReport(shots: Map<PhysiquePose, PoseCapture>) {
        val (profile, bodyFat) = withContext(Dispatchers.IO) { profiles.get() to latestBodyFat() }
        val goal = profile?.goal?.let { runCatching { com.squeeze.core.model.Goal.valueOf(it) }.getOrNull() }
            ?: com.squeeze.core.model.Goal.HYPERTROPHY
        val front = shots[PhysiquePose.FRONT]
        val back = shots[PhysiquePose.BACK]
        val frontRead = front?.let { runCatching { it.read?.await() }.getOrNull() ?: readPose(PhysiquePose.FRONT, it) }
        val backRead = back?.let { runCatching { it.read?.await() }.getOrNull() ?: readPose(PhysiquePose.BACK, it) }
        val width = com.squeeze.core.scan.MuscleGroup.V_TAPER
        val scores = buildMap<com.squeeze.core.scan.MuscleGroup, Double> {
            backRead?.scores?.let { putAll(it) }
            // The front shows most groups best; back width is the back photo's call alone,
            // since from the front a raised arm or a loose shirt is as wide as a lat.
            frontRead?.scores?.let { putAll(it - width) }
        }
        val hidden = (frontRead?.hidden.orEmpty() + backRead?.hidden.orEmpty()) - scores.keys
        if (front != null && !front.flexed && back?.flexed != true) withContext(Dispatchers.IO) { keepRead(goal, scores, hidden) }
        val square = listOfNotNull(front?.metrics, back?.metrics)
        val result = com.squeeze.core.physique.PhysiqueCheckResult(
            recordedAt = System.currentTimeMillis(),
            goal = goal,
            female = profile?.sex == com.squeeze.core.model.Sex.FEMALE.name,
            flexed = (front ?: back ?: shots.values.first()).flexed,
            posesCaptured = shots.size,
            posesTotal = PhysiquePose.entries.size,
            scores = scores,
            hidden = hidden,
            symmetry = square.mapNotNull { it.symmetry }.takeIf { it.isNotEmpty() }?.average()?.let { kotlin.math.round(it).toInt() },
            // From the front only: seen from behind, left and right swap.
            shoulderTiltDegrees = front?.metrics?.shoulderTiltDegrees,
            shoulderToHip = front?.metrics?.shoulderToHip ?: back?.metrics?.shoulderToHip,
            poseMatch = shots.values.mapNotNull { it.metrics?.match }.takeIf { it.isNotEmpty() }?.average()?.let { kotlin.math.round(it).toInt() },
            bodyFatPercent = bodyFat,
        )
        val previous = withContext(Dispatchers.IO) {
            val before = runCatching {
                checks.withPose(PhysiqueCheckEntity.REPORT).firstNotNullOfOrNull { com.squeeze.core.physique.PhysiqueCheckReports.decode(it.photoId) }
            }.getOrNull()
            runCatching {
                checks.insert(
                    PhysiqueCheckEntity(
                        epochDay = today,
                        pose = PhysiqueCheckEntity.REPORT,
                        photoId = com.squeeze.core.physique.PhysiqueCheckReports.encode(result),
                    ),
                )
            }
            before
        }
        _report.value = com.squeeze.core.physique.PhysiqueCheckReports.build(result, previous)
    }

    /** The latest known body fat: a lab result first, else the photo estimates. */
    private suspend fun latestBodyFat(): Double? = runCatching {
        measurements.since(Long.MIN_VALUE)
            .sortedByDescending { it.epochDay }
            .firstNotNullOfOrNull { m ->
                m.referenceBodyFatPercent ?: listOfNotNull(m.visualBodyFatPercent, m.shapeBodyFatPercent)
                    .filter { it in 3.0..60.0 }
                    .takeIf { it.isNotEmpty() }
                    ?.average()
            }
    }.getOrNull()

    /** Loads every saved report, each compared with the one before it. */
    fun loadReports() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                val rows = runCatching { checks.withPose(PhysiqueCheckEntity.REPORT) }.getOrDefault(emptyList())
                val decoded = rows.mapNotNull { row -> com.squeeze.core.physique.PhysiqueCheckReports.decode(row.photoId)?.let { row to it } }
                val thumbs = mutableMapOf<Long, Bitmap?>()
                decoded.mapIndexed { i, (row, result) ->
                    val thumb = if (i < MAX_THUMBS) {
                        if (row.epochDay !in thumbs) {
                            thumbs[row.epochDay] = checks.forDay(row.epochDay)
                                .firstOrNull { it.pose == PhysiquePose.FRONT.name }
                                ?.let { photos.load(it.photoId, THUMB_EDGE) }
                        }
                        thumbs[row.epochDay]
                    } else {
                        null
                    }
                    SavedPhysiqueReport(
                        id = row.id,
                        report = com.squeeze.core.physique.PhysiqueCheckReports.build(result, decoded.getOrNull(i + 1)?.second),
                        thumb = thumb,
                    )
                }
            }
            _reports.value = list
        }
    }

    /** The report taken out by [deleteReport], kept for its Undo. */
    private var removedReport: PhysiqueCheckEntity? = null

    /** Deletes one saved report; its photos stay. */
    fun deleteReport(id: Long) {
        viewModelScope.launch {
            val row = withContext(Dispatchers.IO) {
                checks.withPose(PhysiqueCheckEntity.REPORT).firstOrNull { it.id == id }?.also { checks.removeById(id) }
            } ?: return@launch
            removedReport = row
            _reports.value = _reports.value?.filter { it.id != id }
        }
    }

    /** Undo for [deleteReport]. */
    fun undoDeleteReport() {
        val row = removedReport ?: return
        removedReport = null
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            runCatching { checks.insert(row) }
            withContext(Dispatchers.Main) { loadReports() }
        }
    }

    /** Saves one pose, replacing today's photo of the same pose if there is one. */
    fun save(pose: PhysiquePose, photo: Bitmap) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val id = photos.save(photo) ?: return@withContext
                checks.forDay(today).filter { it.pose == pose.name }.forEach { photos.delete(it.photoId) }
                checks.remove(today, pose.name)
                checks.insert(PhysiqueCheckEntity(epochDay = today, pose = pose.name, photoId = id))
            }
            _state.value = _state.value.copy(today = _state.value.today + (pose to photo))
        }
    }

    fun load() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val day = today
                val now = decode(checks.forDay(day))
                val beforeDay = checks.dayBefore(day)
                val before = beforeDay?.let { decode(checks.forDay(it)) }.orEmpty()
                PhysiqueState(now, before, beforeDay?.let(LocalDate::ofEpochDay))
            }
            _state.value = loaded
        }
    }

    /** Today's rows taken out by [deleteToday], kept for its Undo. */
    private var removed: List<PhysiqueCheckEntity> = emptyList()
    private var removedMarks: Set<String> = emptySet()

    /**
     * Deletes today's check: the rows go now, the encrypted photos are held for the Undo window
     * (see DeferredDeletes) and go in [finishDelete], or on the next start if the app stops first.
     */
    fun deleteToday() {
        viewModelScope.launch {
            // Today's report is numbers, not a photo: it stays.
            val rows = withContext(Dispatchers.IO) { checks.forDay(today).filter { it.pose != PhysiqueCheckEntity.REPORT } }
            val marks = rows.map { com.squeeze.app.data.DeferredDeletes.PHOTO_KEY + it.photoId }.toSet()
            deferred.hold(marks)
            withContext(Dispatchers.IO) { rows.forEach { checks.remove(it.epochDay, it.pose) } }
            removed = rows
            removedMarks = marks
            _state.value = _state.value.copy(today = emptyMap())
        }
    }

    /** Undo for [deleteToday]: the rows come back and the photos with them. */
    fun undoDelete() {
        val rows = removed
        val marks = removedMarks
        removed = emptyList()
        removedMarks = emptySet()
        deferred.release(marks)
        // Outside the screen's scope: an Undo tapped after leaving still puts the rows back, so
        // no photo is left on disk without its row.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            rows.forEach { row -> runCatching { checks.insert(row) } }
            withContext(Dispatchers.Main) { load() }
        }
    }

    /** The Undo window closed: the held photos go now. */
    fun finishDelete() {
        val marks = removedMarks
        removed = emptyList()
        removedMarks = emptySet()
        if (marks.isNotEmpty()) deferred.commit(marks)
    }

    private fun decode(rows: List<PhysiqueCheckEntity>): Map<PhysiquePose, Bitmap> =
        rows.mapNotNull { row ->
            val pose = runCatching { PhysiquePose.valueOf(row.pose) }.getOrNull() ?: return@mapNotNull null
            photos.load(row.photoId)?.let { pose to it }
        }.toMap()
}

/** One saved physique check report, with the day's front photo when it is still kept. */
data class SavedPhysiqueReport(
    val id: Long,
    val report: com.squeeze.core.physique.PhysiqueCheckReport,
    val thumb: Bitmap?,
)

/** Readings kept per pose while it is held: about ten seconds of frames. */
private const val MAX_HELD_FRAMES = 300

/** Saved reports that show the day's front photo in the list, and its size there. */
private const val MAX_THUMBS = 24
private const val THUMB_EDGE = 320

private enum class Stage { INTRO, LIVE, DONE, REPORTS }

/**
 * The weekly physique check: four set poses, each led by the coach figure standing in the camera
 * view. A voice talks the user into the pose, and the photo takes itself after a short hold, so
 * the phone can stay propped up across the room. The same poses at the same distance every week
 * is what makes the photos worth comparing.
 *
 * Photos are encrypted and kept on this phone only.
 */
@Composable
fun PhysiqueCheckScreen(onDone: () -> Unit = {}, viewModel: PhysiqueCheckViewModel = hiltViewModel()) {
    com.squeeze.app.ui.components.PhotoScreen()
    var stage by remember { mutableStateOf(Stage.INTRO) }
    // Where the saved reports go back to.
    var reportsFrom by remember { mutableStateOf(Stage.INTRO) }
    val context = LocalContext.current
    LaunchedEffect(stage) { if (stage != Stage.LIVE) viewModel.load() }
    // Back in the middle keeps what was captured: straight to its report, or to the start with none.
    androidx.activity.compose.BackHandler(enabled = stage == Stage.LIVE) {
        if (viewModel.anyCaptured) {
            viewModel.finish()
            stage = Stage.DONE
        } else {
            stage = Stage.INTRO
        }
    }
    when (stage) {
        Stage.INTRO -> IntroStep(
            onStart = {
                viewModel.startSession()
                stage = Stage.LIVE
            },
            onClose = onDone,
            onReports = {
                reportsFrom = Stage.INTRO
                stage = Stage.REPORTS
            },
        )
        Stage.LIVE -> LiveStep(
            viewModel = viewModel,
            onCaptured = { pose, photo ->
                viewModel.save(pose, photo)
                com.squeeze.app.notify.Reminders.notePhysiqueCheck(context)
            },
            onFinish = {
                viewModel.finish()
                stage = Stage.DONE
            },
        )
        Stage.DONE -> {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val report by viewModel.report.collectAsStateWithLifecycle()
            val buildingReport by viewModel.building.collectAsStateWithLifecycle()
            val notice = com.squeeze.app.ui.components.LocalNotice.current
            DoneStep(
                state = state,
                report = report,
                reading = buildingReport,
                onReports = {
                    reportsFrom = Stage.DONE
                    stage = Stage.REPORTS
                },
                onRetake = {
                    viewModel.startSession()
                    stage = Stage.LIVE
                },
                onDelete = {
                    viewModel.deleteToday()
                    notice.show(
                        "Today's photos deleted",
                        "Undo",
                        onAction = viewModel::undoDelete,
                        onExpire = viewModel::finishDelete,
                    )
                },
                onDone = onDone,
            )
        }
        Stage.REPORTS -> PhysiqueReportsStep(viewModel = viewModel, onBack = { stage = reportsFrom })
    }
}

/**
 * The pose's name on screen. "Back" alone is the app's word for going back, and in Arabic that
 * is a different word from the back of the body, so the pose gets a name of its own.
 */
private fun PhysiquePose.shown(): String = if (this == PhysiquePose.BACK) "Back view" else label

/**
 * What the check is, in the same dark glass as the live read it opens: the coach with a sample
 * of that read over him, the three things it does, the four poses and the one-time setup.
 */
@Composable
private fun IntroStep(onStart: () -> Unit, onClose: () -> Unit, onReports: () -> Unit) {
    val glass = Color(0x14FFFFFF)
    val line = Color(0x1FFFFFFF)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050B18))
            .background(Brush.radialGradient(listOf(Color(0x5236A0FF), Color.Transparent), radius = 900f)),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "● PHYSIQUE CHECK · LIVE",
                    color = Color(0xFF8DB3FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.weight(1f),
                )
                com.squeeze.app.ui.components.Mark(
                    com.squeeze.app.ui.components.Marks.Close,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp).clip(SqueezeShape.Pill).clickable(onClickLabel = com.squeeze.app.i18n.tr("Close"), onClick = onClose).padding(12.dp),
                )
            }
            Text("Your physique, read live", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
            Text(
                "Every muscle scored as you pose, with symmetry and posture. Hold, and the photo takes itself.",
                color = Color(0xFFC9D6F0),
                fontSize = 14.sp,
            )

            // The coach, with a sample of the live read laid over him.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(SqueezeShape.Sheet)
                    .background(Color(0xFF0B1A3E)),
            ) {
                com.squeeze.app.ui.components.CoachClip(
                    com.squeeze.app.R.raw.coach_pose_front,
                    Modifier.fillMaxSize(),
                    poster = com.squeeze.app.R.drawable.coach2_front,
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color(0xCC050B18)))))
                listOf(
                    Triple("Shoulders 72", Color(0xFF4ADE80), Alignment.TopStart),
                    Triple("Chest 64", Color(0xFF60A5FA), Alignment.TopEnd),
                    Triple("Arms 58", Color(0xFF60A5FA), Alignment.CenterStart),
                    Triple("Abs 41", Color(0xFFFDBA74), Alignment.CenterEnd),
                ).forEach { (label, colour, at) ->
                    Text(
                        label,
                        color = colour,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .align(at)
                            .padding(horizontal = 14.dp, vertical = 40.dp)
                            .clip(SqueezeShape.Chip)
                            .background(Color(0x99050B18))
                            .border(1.dp, line, SqueezeShape.Chip)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiveTile("94%", "pose match", Color(0xFF4ADE80), Modifier.weight(1f))
                    LiveTile("96%", "symmetry", Color.White, Modifier.weight(1f))
                    LiveTile(com.squeeze.app.i18n.tr("Level"), "posture", Color.White, Modifier.weight(1f))
                }
            }

            listOf(
                com.squeeze.app.ui.components.LineIcons.Insights to "Every muscle scored live, refreshed as you hold",
                com.squeeze.app.ui.components.LineIcons.Scale to "Left against right, and which shoulder sits higher",
                com.squeeze.app.ui.components.LineIcons.Camera to "Four photos that take themselves, same every week",
            ).forEach { (icon, line1) ->
                Row(
                    Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(glass).border(1.dp, line, SqueezeShape.Panel).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.squeeze.app.ui.components.PremiumIcon(icon, size = 36.dp)
                    Text(line1, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhysiquePose.entries.forEach { pose ->
                    Box(
                        Modifier.weight(1f).aspectRatio(0.66f).clip(SqueezeShape.Tile),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(pose.coachPoster()),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Text(
                            pose.shown(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().background(Color(0x99000000)).padding(vertical = 4.dp),
                        )
                    }
                }
            }

            Column(
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(glass).border(1.dp, line, SqueezeShape.Panel).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("SET UP ONCE, SAME EVERY WEEK", color = Color(0xFF7F8FB2), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Text("1. Phone at hip height, 2 to 3 metres away.", color = Color.White, fontSize = 14.sp)
                Text("2. Same spot, same light, fitted clothes.", color = Color.White, fontSize = 14.sp)
                Text("3. Sound up or earbuds in. Follow your coach.", color = Color.White, fontSize = 14.sp)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Panel)
                    .background(Color.White)
                    .clickable(onClick = onStart)
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Start", color = Color(0xFF0B1B3F), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Panel)
                    .border(1.dp, Color(0x33FFFFFF), SqueezeShape.Panel)
                    .clickable(onClick = onReports)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Past reports", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
            Text(
                "Photos are encrypted and stay on this phone.",
                color = Color(0xFF93A3C4),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun LiveStep(viewModel: PhysiqueCheckViewModel, onCaptured: (PhysiquePose, Bitmap) -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // After a permanent "Don't allow", the button opens the settings page instead.
    val camera = com.squeeze.app.ui.scan.rememberCameraAccess()
    val allowed = camera.granted
    LaunchedEffect(Unit) { if (!camera.granted) camera.request() }

    var index by remember { mutableIntStateOf(0) }
    val pose = PhysiquePose.entries[index.coerceAtMost(PhysiquePose.entries.lastIndex)]
    var joints by remember { mutableStateOf<Map<Int, Joint>>(emptyMap()) }
    var match by remember { mutableStateOf<PoseMatch?>(null) }
    var frameAspect by remember { mutableStateOf(3f / 4f) }
    var front by remember { mutableStateOf(true) }
    var holdFrom by remember { mutableStateOf<Long?>(null) }
    var count by remember { mutableIntStateOf(0) }
    var captured by remember { mutableStateOf(false) }
    // Matching waits until the instructions for a new pose have been said.
    var listenFrom by remember { mutableStateOf(0L) }
    // Relaxed or flexed: said on screen beside the read, and only a relaxed read is kept.
    var flexed by remember { mutableStateOf(false) }
    val live by viewModel.live.collectAsStateWithLifecycle()
    val readsMuscles by viewModel.readsMuscles.collectAsStateWithLifecycle()
    val covered by viewModel.covered.collectAsStateWithLifecycle()
    val settled by viewModel.settled.collectAsStateWithLifecycle()
    // The photo for this pose is in, or could not be taken.
    var landed by remember { mutableStateOf(false) }
    // The last few frames of the hold: the photo waits until the body is still.
    val recent = remember { ArrayDeque<Map<Int, Joint>>() }
    val lean = remember { com.squeeze.app.scan.PhoneLean(context) }
    DisposableEffect(Unit) {
        lean.start()
        onDispose { lean.stop() }
    }
    val currentPose by androidx.compose.runtime.rememberUpdatedState(pose)
    var lastRead by remember { mutableStateOf(0L) }

    val voice = remember { VoiceGuide(context) }
    // The fuller pose reader: shoulders and hips are measured from it, not only drawn.
    val detector = remember { LivePose(context, accurate = true) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val photoThread = remember { Dispatchers.IO.asExecutor() }
    // Capped near 3 MP: the photo is for comparing week to week on a phone screen.
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(
                androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        androidx.camera.core.resolutionselector.ResolutionStrategy(
                            android.util.Size(2048, 1536),
                            androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                        ),
                    )
                    .build(),
            )
            .build()
    }
    DisposableEffect(Unit) {
        onDispose {
            voice.shutdown()
            executor.execute { detector.close() }
            executor.shutdown()
        }
    }

    // Each new pose: say what it is, then start listening.
    LaunchedEffect(index) {
        if (index > PhysiquePose.entries.lastIndex) {
            voice.say("All done. Great work.", force = true)
            delay(1200)
            onFinish()
            return@LaunchedEffect
        }
        captured = false
        landed = false
        recent.clear()
        holdFrom = null
        count = 0
        viewModel.clearLive()
        delay(if (index == 0) 900 else 1500)
        voice.say("Pose ${index + 1}. ${pose.label}. ${pose.intro}", force = true)
        listenFrom = SystemClock.elapsedRealtime() + 3500
    }

    val shutterView = androidx.compose.ui.platform.LocalView.current
    // Up to three tries: a photo smeared by a sway is taken again, and the clearest one is kept.
    fun takePhoto(current: PhysiquePose = pose, mirror: Boolean = front, tries: Int = 1, kept: Pair<Bitmap, Double>? = null) {
        fun finish(photo: Bitmap?) {
            if (photo != null) {
                // One shutter, for a photo that was actually taken.
                com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.SHUTTER)
                com.squeeze.app.ui.components.Haptics.confirm(shutterView)
            }
            viewModel.noteStill(current, photo)
            if (photo != null) onCaptured(current, photo)
            landed = true
        }
        capture.takePicture(
            // Not the frames' thread: that one is shut when the screen is left, and a photo landing
            // after it was handed to a closed thread, which closes the app.
            photoThread,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = runCatching { image.toBitmap() }.getOrNull()
                    val rotation = image.imageInfo.rotationDegrees
                    image.close()
                    // Shrunk on this thread before it is turned, so only one small copy lives on.
                    val small = bitmap?.let { com.squeeze.app.scan.PhotoLoader.shrink(it, 1600) } ?: run {
                        ContextCompat.getMainExecutor(context).execute { finish(kept?.first) }
                        return
                    }
                    val upright = small.uprightAndMirrored(rotation, mirror)
                    if (upright !== small) small.recycle()
                    val blur = com.squeeze.app.scan.PhotoQuality.blur(upright) ?: 0.0
                    val best = if (kept != null && kept.second <= blur) kept.also { upright.recycle() } else (upright to blur).also { kept?.first?.recycle() }
                    ContextCompat.getMainExecutor(context).execute {
                        if (best.second > com.squeeze.core.scan.FrameQuality.SHARP && tries < PHOTO_TRIES && !executor.isShutdown) {
                            takePhoto(current, mirror, tries + 1, best)
                        } else {
                            finish(best.first)
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    ContextCompat.getMainExecutor(context).execute { finish(kept?.first) }
                }
            },
        )
    }

    // Level shoulders, whatever the phone leans against.
    fun levelled(found: Map<Int, Joint>): Map<Int, Joint> {
        val (x, y) = lean.slope ?: return found
        return SteadyJoints.level(found, SteadyJoints.sceneTurn(x, y, front = front, mirrored = front), frameAspect.toDouble())
    }

    // Judge each new set of landmarks: talk the user into the pose, then hold, then capture.
    LaunchedEffect(joints) {
        if (captured || index > PhysiquePose.entries.lastIndex) return@LaunchedEffect
        val now = SystemClock.elapsedRealtime()
        if (now < listenFrom) return@LaunchedEffect
        val m = PoseMatcher.match(pose, joints)
        match = m
        if (m.ok) viewModel.noteHeld(pose, com.squeeze.core.physique.LiveRead.metrics(levelled(joints), poseHeld = true, aspect = frameAspect.toDouble(), mirrored = front))
        recent.addLast(joints)
        while (recent.size > STILL_FRAMES) recent.removeFirst()
        if (!m.ok) {
            recent.clear()
            holdFrom = null
            count = 0
            // Out of the pose, the last read no longer describes what is in frame.
            viewModel.clearLive()
            m.cue?.let { voice.say(it) }
            return@LaunchedEffect
        }
        val start = holdFrom ?: now.also {
            holdFrom = it
            voice.say("Perfect. Hold still.", force = true)
        }
        val left = HOLD_SECONDS - ((now - start) / 1000).toInt()
        if (left in 1 until HOLD_SECONDS && left != count) {
            count = left
            voice.say(if (left == 2) "Two" else "One", force = true)
        }
        val held = now - start - HOLD_SECONDS * 1000L
        // The photo waits up to two seconds more for a still body, then is taken all the same.
        if (held >= 0 && (held >= STILL_EXTRA_MS || SteadyJoints.steadiness(recent.toList()) >= STILL_ENOUGH)) {
            captured = true
            // Noted first: the photo reports back to the pose it belongs to.
            viewModel.noteCaptured(pose, flexed)
            takePhoto()
            voice.say(if (index < PhysiquePose.entries.lastIndex) "Got it." else "Got it. That is all four.", force = true)
        }
    }

    // Move on a moment after the photo, outside the per frame effect so new frames don't cancel it.
    LaunchedEffect(captured) {
        if (captured) {
            delay(700)
            // The next pose waits for this one's photo, so nobody turns away during a second try.
            kotlinx.coroutines.withTimeoutOrNull(PHOTO_WAIT_MS) { androidx.compose.runtime.snapshotFlow { landed }.first { it } }
            index++
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0A1222))) {
        if (allowed) {
            val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
            // The camera is running: the screen stays awake.
            com.squeeze.app.ui.components.KeepScreenOn()
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

            val turned = androidx.compose.ui.platform.LocalConfiguration.current.orientation
            val cameraStart = remember { CameraStart() }
            LaunchedEffect(front, turned, cameraStart.tries) {
                previewView.display?.rotation?.let { capture.targetRotation = it }
                val provider = cameraStart.open(context) ?: return@LaunchedEffect
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val frame = runCatching { proxy.toBitmap() }.getOrNull()
                    val rotation = proxy.imageInfo.rotationDegrees
                    proxy.close()
                    if (frame == null) return@setAnalyzer
                    val upright = frame.uprightAndMirrored(rotation, mirror = front)
                    val found = detector.detect(upright, SystemClock.uptimeMillis())
                    ContextCompat.getMainExecutor(context).execute {
                        frameAspect = upright.width.toFloat() / upright.height
                        joints = found
                        // The muscle read, about every second on the latest frame.
                        val t = SystemClock.elapsedRealtime()
                        // Only once the pose matches: with half the body out of frame the crops
                        // land on the wall and the room, and read as muscles that are not there.
                        if (t - lastRead >= LIVE_READ_MS && found.isNotEmpty() && match?.ok == true) {
                            lastRead = t
                            viewModel.readLive(upright, found, currentPose)
                        }
                    }
                }
                provider.unbindAll()
                runCatching {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                        capture,
                    )
                }
            }

            // The coach figure: the pose to match.
            val (view, mirrored) = pose.coach()
            CoachGhost(
                view = view,
                matched = match?.ok == true,
                mirrored = mirrored,
                modifier = Modifier.align(Alignment.Center).fillMaxHeight(0.62f).aspectRatio(0.67f).padding(top = 40.dp),
            )

            // A pulsing marker on the part of the body to fix.
            val pulse = rememberInfiniteTransition(label = "fix pulse")
            val ring by pulse.animateFloat(1f, 2.2f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "ring")
            val fixJoint = match?.fix?.let { joints[it] }
            Canvas(Modifier.fillMaxSize()) {
                val p = fixJoint ?: return@Canvas
                val viewAspect = size.width / size.height
                val (w, h) = if (frameAspect > viewAspect) size.width to size.width / frameAspect else size.height * frameAspect to size.height
                val at = Offset((size.width - w) / 2 + p.x.toFloat() * w, (size.height - h) / 2 + p.y.toFloat() * h)
                drawCircle(Color(0xFFF59E0B), 14.dp.toPx(), at)
                drawCircle(Color(0xFFFBBF24).copy(alpha = (2.2f - ring) / 1.2f), 14.dp.toPx() * ring, at, style = Stroke(3.dp.toPx()))
            }

            // The coach showing this pose, beside the camera view.
            com.squeeze.app.ui.components.CoachClip(
                pose.coachClip(),
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .width(84.dp)
                    .height(150.dp)
                    .clip(SqueezeShape.Tile)
                    .border(1.dp, Color(0x40FFFFFF), SqueezeShape.Tile),
                poster = pose.coachPoster(),
            )
            CameraDown(cameraStart, Modifier.align(Alignment.Center))
        } else {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (camera.blocked) "Allow the camera in Settings for the physique check." else "The physique check needs the camera.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                // Fixed light blue: the theme primary is 3.9:1 on this fixed dark ground in light mode.
                TextButton(onClick = camera::request) { Text(if (camera.blocked) "Open settings" else "Allow camera", color = Color(0xFF8DB3FF)) }
            }
        }

        // Top: progress and the pose.
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "● PHYSIQUE CHECK",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(SqueezeShape.Pill).background(Color(0x99050B18)).padding(horizontal = 11.dp, vertical = 7.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Flip camera",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(Color(0x99050B18))
                        .clickable { front = !front }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                PhysiquePose.entries.forEachIndexed { i, _ ->
                    Box(
                        Modifier.width(30.dp).height(6.dp).clip(SqueezeShape.Pill).background(
                            when {
                                i < index -> Color(0xFF4ADE80)
                                i == index -> Color.White
                                else -> Color(0x33FFFFFF)
                            },
                        ),
                    )
                }
            }
            Text(
                "Pose ${(index + 1).coerceAtMost(PhysiquePose.entries.size)} of ${PhysiquePose.entries.size} · match the coach",
                color = Color(0xFFC9D6F0),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            Text(
                pose.shown(),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            val m = match
            val text = when {
                m == null -> pose.intro
                m.ok -> "Perfect. Hold still."
                else -> m.cue ?: pose.intro
            }
            Text(
                "“$text”",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(SqueezeShape.Panel)
                    .background(if (m?.ok == true) Color(0xE016A34A) else Color(0xEBD97706))
                    .padding(12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        // Bottom: hold ring and controls.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x400A1222), Color(0x800A1222))))
                .padding(18.dp),
        ) {
            val metrics = remember(joints, match) {
                com.squeeze.core.physique.LiveRead.metrics(levelled(joints), match?.ok == true, frameAspect.toDouble(), mirrored = front)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                listOf(false to "Relaxed", true to "Flexed").forEach { (isFlex, label) ->
                    val on = flexed == isFlex
                    Text(
                        label,
                        color = if (on) Color(0xFF050B18) else Color(0xFFC9D6F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(SqueezeShape.Pill)
                            .background(if (on) Color.White else Color(0x99050B18))
                            .border(1.dp, if (on) Color.Transparent else Color(0x33FFFFFF), SqueezeShape.Pill)
                            .clickable { flexed = isFlex }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    )
                }
            }
            LiveReadCard(metrics = metrics, live = live, covered = covered.orEmpty(), settled = settled, readsMuscles = readsMuscles, pose = pose)
            val start = holdFrom
            val progress = if (captured) 1f else if (start == null) 0f else ((SystemClock.elapsedRealtime() - start) / (HOLD_SECONDS * 1000f)).coerceIn(0f, 1f)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color(0x26FFFFFF), style = Stroke(6.dp.toPx()))
                        drawArc(Color(0xFF4ADE80), -90f, 360f * progress, useCenter = false, style = Stroke(6.dp.toPx()))
                    }
                    if (captured) com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, Color.White, 34.dp) else Text(
                        when {
                            start == null -> "·"
                            else -> "${count.takeIf { it > 0 } ?: HOLD_SECONDS}"
                        },
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Text(
                    if (start == null) "Strike the pose. The countdown starts itself." else "Hold still. The photo takes itself.",
                    color = Color(0xFFC9D6F0),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 14.dp).weight(1f),
                )
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { if (!captured) index++ }, modifier = Modifier.weight(1f)) { Text("Skip pose", color = Color.White) }
                OutlinedButton(onClick = onFinish, modifier = Modifier.weight(1f)) { Text("Finish", color = Color.White) }
            }
        }
    }
}

private const val HOLD_SECONDS = 3

/** Photos taken of one pose at most, and how long the next pose waits for the last of them. */
private const val PHOTO_TRIES = 3
private const val PHOTO_WAIT_MS = 3_500L

/** Frames the stillness is told from, how still is still, and how long the photo waits for it. */
private const val STILL_FRAMES = 8
private const val STILL_ENOUGH = 75
private const val STILL_EXTRA_MS = 2_000L

/** How long the report waits for a pose's photo to land before using the live frames alone. */
private const val STILL_WAIT_MS = 4_000L

/** How often the muscle read runs: often enough to feel live, rare enough to keep the phone cool. */
private const val LIVE_READ_MS = 1000L

/**
 * The live read: four numbers from the pose on every frame, and each muscle's score from the
 * on-device model as it lands.
 */
@Composable
private fun LiveReadCard(
    metrics: com.squeeze.core.physique.LiveMetrics,
    live: Map<com.squeeze.core.scan.MuscleGroup, Double>,
    covered: Set<com.squeeze.core.scan.MuscleGroup>,
    settled: Set<com.squeeze.core.scan.MuscleGroup>,
    readsMuscles: Boolean,
    pose: PhysiquePose,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            // Glass, not a wall: the body stays visible behind the read.
            .background(Color(0x590E1628))
            .border(1.dp, Color(0x1FFFFFFF), SqueezeShape.Card)
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LiveTile("${metrics.match}%", "pose match", if (metrics.match >= 90) Color(0xFF4ADE80) else Color(0xFFFDBA74), Modifier.weight(1f))
            LiveTile(metrics.symmetry?.let { "$it%" } ?: "·", "symmetry", Color.White, Modifier.weight(1f))
            LiveTile(metrics.shoulderToHip?.let { "%.2f".format(it) } ?: "·", "shoulder/hip", Color.White, Modifier.weight(1f))
            LiveTile(
                when (metrics.level) {
                    true -> com.squeeze.app.i18n.tr("Level")
                    false -> com.squeeze.app.i18n.tr(if ((metrics.shoulderTiltDegrees ?: 0.0) > 0) "Left high" else "Right high")
                    null -> "·"
                },
                "posture",
                if (metrics.level == false) Color(0xFFFDBA74) else Color.White,
                Modifier.weight(1f),
            )
        }
        val groups = com.squeeze.core.physique.LiveRead.groupsFor(pose)
        if (readsMuscles && groups.isNotEmpty()) {
            Text(
                "LIVE READ",
                color = Color(0xFF7F8FB2),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
            )
            if (live.isEmpty()) {
                Text(
                    "Step back until the coach matches you. The read starts then.",
                    color = Color(0xFFC9D6F0),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (live.isNotEmpty()) com.squeeze.core.scan.MuscleGroup.entries.filter { it in groups }.forEach { group ->
                val score = live[group]
                val value = ((score ?: 0.0) * 100).toInt()
                val colour = when {
                    score == null -> Color(0x33FFFFFF)
                    value >= 65 -> Color(0xFF4ADE80)
                    value >= 45 -> Color(0xFF60A5FA)
                    else -> Color(0xFFFDBA74)
                }
                val fill by androidx.compose.animation.core.animateFloatAsState((score ?: 0.0).toFloat(), tween(600), label = "live")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                    Text(group.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(84.dp))
                    if (group in covered) {
                        Text("Under clothing, not scored", color = Color(0xFF93A3C4), fontSize = 11.sp, maxLines = 1)
                        return@Row
                    }
                    Box(Modifier.weight(1f).height(7.dp).clip(SqueezeShape.Pill).background(Color(0x1AFFFFFF))) {
                        Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).fillMaxHeight().clip(SqueezeShape.Pill).background(colour))
                    }
                    androidx.compose.material3.Text(
                        score?.let { "$value" } ?: "…",
                        color = colour,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(30.dp),
                    )
                    // A tick once more reads would hardly move the number.
                    androidx.compose.material3.Text(
                        if (group in settled) "✓" else "",
                        color = Color(0xFF4ADE80),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(18.dp).semantics { if (group in settled) contentDescription = com.squeeze.app.i18n.tr("Settled") },
                    )
                }
            }
        } else if (readsMuscles) {
            Text(
                "Muscles are read from the front and back. This pose is for the photo.",
                color = Color(0xFF93A3C4),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun LiveTile(value: String, label: String, colour: Color, modifier: Modifier) {
    Column(
        modifier
            .clip(SqueezeShape.Tile)
            .background(Color(0x1FFFFFFF))
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        androidx.compose.material3.Text(value, color = colour, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = Color(0xFF93A3C4), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/**
 * Right after the check: its report on top, then the day's photos, side by side with the last
 * check's when asked.
 */
@Composable
private fun DoneStep(
    state: PhysiqueState,
    report: com.squeeze.core.physique.PhysiqueCheckReport?,
    reading: Boolean,
    onReports: () -> Unit,
    onRetake: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    var comparing by remember { mutableStateOf(false) }
    val format = remember { DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale()) }
    val muted = Color(0xFF93A3C4)

    Column(
        Modifier
            .fillMaxSize()
            .background(ReportInk)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("PHYSIQUE CHECK · TODAY", color = Color(0xFF8DB3FF), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        if (report != null) {
            PhysiqueReportBody(report)
        } else {
            Text(
                if (state.today.isEmpty()) "No poses saved" else if (state.today.size == 1) "1 pose captured" else "${state.today.size} poses captured",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                if (reading) "Reading your photos. Your report is on its way." else "Same poses, same distance, every week.",
                color = muted,
                fontSize = 13.sp,
            )
        }

        if (state.today.isNotEmpty()) {
            Text("TODAY'S PHOTOS", color = muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (state.beforeDay != null && state.today.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "Today", true to "Compare with ${state.beforeDay.format(format)}").forEach { (value, label) ->
                    val on = comparing == value
                    Text(
                        label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (on) ReportInk else Color.White,
                        modifier = Modifier
                            .clip(SqueezeShape.Pill)
                            .background(if (on) Color.White else Color(0x14FFFFFF))
                            .border(1.dp, Color(0x33FFFFFF), SqueezeShape.Pill)
                            .clickable { comparing = value }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
        }

        val shown = PhysiquePose.entries.filter { it in state.today }
        if (comparing) {
            shown.forEach { pose ->
                Text(pose.shown().uppercase(), color = muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoTile(state.before[pose], state.beforeDay?.format(format) ?: "Before", Modifier.weight(1f))
                    PhotoTile(state.today[pose], "Today", Modifier.weight(1f))
                }
            }
        } else {
            shown.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { pose -> PhotoTile(state.today[pose], pose.shown(), Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Tile)
                .background(Color(0x14FFFFFF))
                .border(1.dp, Color(0x1FFFFFFF), SqueezeShape.Tile)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(com.squeeze.app.ui.components.LineIcons.Lock, contentDescription = null, tint = Color(0xFF8DB3FF), modifier = Modifier.size(18.dp))
            Text("Photos are encrypted on this phone. Only you can see them.", color = Color.White, fontSize = 12.5.sp)
        }

        ReportButton("Done", onDone, filled = true)
        ReportButton("Past reports", onReports)
        ReportButton("Retake", onRetake)
        if (state.today.isNotEmpty()) {
            // One tap: Undo in the notice brings them back.
            TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text("Delete today's photos", color = Color(0xFFF87171))
            }
        }
    }
}

@Composable
private fun PhotoTile(photo: Bitmap?, label: String, modifier: Modifier = Modifier) {
    val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()
    Box(
        modifier
            .aspectRatio(0.75f)
            .clip(SqueezeShape.Tile)
            .background(Color(0xFF0B1A3E))
            .then(if (photo != null) Modifier.clickable { viewer.open = photo } else Modifier),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (photo != null) {
            Image(photo.asImageBitmap(), contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("No photo", color = Color(0xFF8FA6D1), fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
        }
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(6.dp).clip(CircleShape).background(Color(0x66000000)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
