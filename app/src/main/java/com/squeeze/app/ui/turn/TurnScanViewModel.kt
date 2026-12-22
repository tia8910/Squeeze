package com.squeeze.app.ui.turn

import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.BodyCompositionRepository
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.scan.ClipAppearance
import com.squeeze.app.scan.DepthProbe
import com.squeeze.app.scan.TurnFrameReader
import com.squeeze.core.bodycomp.BodyFatCalculator
import com.squeeze.core.bodycomp.ScanConsistency
import com.squeeze.core.form.Joint
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.EstimationMethod
import com.squeeze.core.model.MeasurementSource
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.physique.LiveRead
import com.squeeze.core.scan.AppearanceEstimator
import com.squeeze.core.scan.PlausibleRanges
import com.squeeze.core.scan.ScanSite
import com.squeeze.core.scan.TurnScan
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

/** The weight typed on the scan's first step, carried into the 360° scan. */
object TurnScanHandoff {
    var weightKg: Double? = null
}

enum class TurnStep { INTRO, HOLD, TURNING, READING, RESULT, FAILED }

/** One level's outline from above: how wide facing the camera, how deep side-on. */
data class TurnShape(val level: TurnScan.Level, val front: Double, val side: Double)

data class TurnUiState(
    val step: TurnStep = TurnStep.INTRO,
    val depthCamera: DepthProbe.DepthCamera? = null,
    val useDepth: Boolean = false,
    /** The depth camera answered and its scale agreed with height. */
    val depthUsed: Boolean = false,
    val degrees: Int = 0,
    val frames: Int = 0,
    val cue: String = "Face the camera, then turn slowly to your right",
    val done: Boolean = false,
    val joints: Map<Int, Joint> = emptyMap(),
    val frameAspect: Float = 0.75f,
    val estimate: BodyFatEstimate? = null,
    val shapes: List<TurnShape> = emptyList(),
    val jump: ScanConsistency.Jump? = null,
    val failure: String? = null,
    val saved: Boolean = false,
    val sex: Sex? = null,
    val age: Int = 30,
)

/**
 * The 360° scan: the user turns once in front of the camera and the neck, waist and hips are
 * measured all the way round. See [TurnScan].
 *
 * Frames are read on the camera's own thread through [onFrame] and dropped at once. Only the
 * frame that faced the camera most squarely is held, for the appearance read and the record's
 * photo, and it stays on the phone.
 */
@HiltViewModel
class TurnScanViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clip: ClipAppearance,
    private val measurementDao: MeasurementDao,
    private val profileDao: ProfileDao,
    private val photoStore: ScanPhotoStore,
    private val composition: BodyCompositionRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TurnUiState())
    val state: StateFlow<TurnUiState> = _state.asStateFlow()

    private var reader: TurnFrameReader? = null
    private val frames = mutableListOf<TurnScan.Frame>()
    private var heightCm = 175.0
    private var profile: Profile? = null
    private var distanceCm: Double? = null
    private var focalPx: Double? = null
    private var startedAt = 0L

    private var bestFront: Bitmap? = null
    private var bestFrontJoints: Map<Int, Joint> = emptyMap()
    private var bestSpan = 0.0

    private var pending: Pending? = null
    var weightKg: Double? = null

    /**
     * Held while the camera thread reads a frame, and while the reader is closed. Without it
     * `onCleared` could close the pose reader, or recycle the kept frame, in the middle of a
     * native read on the camera thread.
     */
    private val frameLock = Any()
    private var closed = false

    private class Pending(val entity: MeasurementEntity, val photo: Bitmap?)

    init {
        viewModelScope.launch {
            val camera = withContext(Dispatchers.IO) { DepthProbe.find(context) }
            profileDao.get()?.let { p ->
                heightCm = p.heightCm
                profile = Profile(heightCm = p.heightCm, birthYear = p.birthYear, sex = Sex.valueOf(p.sex))
            }
            if (weightKg == null) weightKg = measurementDao.latestWeightKg()
            _state.update {
                it.copy(
                    depthCamera = camera,
                    // On by default only when the depth camera faces the user, who can then
                    // watch the dial; a back depth camera is offered, guided by voice alone.
                    useDepth = camera?.facing == CameraCharacteristics.LENS_FACING_FRONT,
                    sex = profile?.sex,
                    age = profile?.let { LocalDate.now().year - it.birthYear } ?: 30,
                )
            }
        }
    }

    fun toggleDepth() {
        if (_state.value.depthCamera != null) _state.update { it.copy(useDepth = !it.useDepth) }
    }

    /** Which camera the turn is filmed with: the depth camera's side when depth is on. */
    val lensFacing: Int
        get() = _state.value.depthCamera?.takeIf { _state.value.useDepth }?.facing
            ?: CameraCharacteristics.LENS_FACING_FRONT

    fun start() {
        synchronized(frameLock) {
            frames.clear()
            bestFront?.recycle()
            bestFront = null
            bestSpan = 0.0
        }
        distanceCm = null
        focalPx = null
        val depth = _state.value.depthCamera?.takeIf { _state.value.useDepth }
        if (depth == null) {
            begin()
            return
        }
        _state.update { it.copy(step = TurnStep.HOLD, cue = "Face the camera and hold", degrees = 0, frames = 0) }
        viewModelScope.launch {
            distanceCm = DepthProbe.distanceCm(context, depth)
            begin()
        }
    }

    private fun begin() {
        if (reader == null) reader = TurnFrameReader(context)
        startedAt = System.currentTimeMillis()
        _state.update {
            it.copy(
                step = TurnStep.TURNING,
                cue = "Face the camera, then turn slowly to your right",
                degrees = 0,
                frames = 0,
                done = false,
                failure = null,
            )
        }
    }

    /** One upright camera frame. Called on the camera's thread, one at a time. */
    fun onFrame(frame: Bitmap, timestampMs: Long) {
        synchronized(frameLock) {
            if (!closed) readFrame(frame, timestampMs)
        }
    }

    private fun readFrame(frame: Bitmap, timestampMs: Long) {
        val s = _state.value
        if (s.step != TurnStep.TURNING || s.done) return
        val r = reader ?: return
        val depthScale: ((Int) -> Double?)? = distanceCm?.let { d ->
            { h ->
                val f = focalPx ?: DepthProbe.focalPx(context, lensFacing, h).also { focalPx = it }
                f?.let { TurnScan.cmPerPxFromDepth(d, it) }
            }
        }
        val read = r.read(frame, timestampMs, heightCm, depthScale, female = profile?.sex == Sex.FEMALE)
        read.frame?.let { frames += it }

        // The frame that faced the camera most squarely, kept for the appearance read.
        // Turning smears a frame, and a smeared one reads softer than the body is, so sharpness
        // counts against width. Only frames wide enough to win are looked at.
        val wide = read.shoulderSpan ?: 0.0
        val span = if (read.frame != null && read.fullBody && wide > bestSpan) {
            wide * (1.0 - com.squeeze.core.scan.FrameQuality.penalty(com.squeeze.app.scan.PhotoQuality.blur(frame)) / 2).coerceAtLeast(0.0)
        } else {
            0.0
        }
        if (span > bestSpan) {
            bestSpan = span
            bestFront?.recycle()
            bestFront = frame.copy(Bitmap.Config.ARGB_8888, false)
            bestFrontJoints = read.joints
        }

        val seen = frames.map { TurnScan.binOf(it.angleDegrees) }.toSet().size
        val degrees = TurnScan.progressDegrees(seen)
        val elapsed = System.currentTimeMillis() - startedAt
        val complete = seen >= TurnScan.BINS || (seen >= TurnScan.MIN_BINS && elapsed > SLOW_MS)
        val cue = when {
            read.joints.isEmpty() -> "Step into view, head to feet"
            !read.fullBody -> "Step back until your head and feet are in view"
            complete -> "Done, hold still"
            seen < 3 -> "Turn slowly to your right"
            seen < 6 -> "Keep going, nice and slow"
            seen < 9 -> "Halfway, keep turning"
            else -> "Almost there"
        }
        // Written onto the state as it is now: a main-thread change made while this frame was
        // read (a restart, a failure) must not be overwritten with the copy taken before it.
        var applied = false
        _state.update { cur ->
            if (cur.step != TurnStep.TURNING || cur.done) {
                applied = false
                cur
            } else {
                applied = true
                cur.copy(
                    degrees = degrees,
                    frames = frames.size,
                    cue = cue,
                    joints = read.joints,
                    frameAspect = frame.width.toFloat() / frame.height,
                    done = complete,
                )
            }
        }
        if (!applied) return
        if (complete) finish()
        else if (elapsed > GIVE_UP_MS) fail("Missed part of the turn. Go slower, all the way round.")
    }

    private fun fail(why: String) {
        _state.update { it.copy(step = TurnStep.FAILED, failure = why, done = true) }
    }

    private fun finish() {
        val taken = synchronized(frameLock) { frames.toList() }
        _state.update { it.copy(step = TurnStep.READING) }
        viewModelScope.launch {
            val p = profile ?: profileDao.get()?.let { Profile(it.heightCm, it.birthYear, Sex.valueOf(it.sex)) }
            val result = TurnScan.read(taken)
            if (p == null || result == null) {
                fail("Missed part of the turn. Go slower, all the way round.")
                return@launch
            }
            fun cm(level: TurnScan.Level, site: ScanSite) = result.girths[level]?.centimetres
                ?.takeIf { PlausibleRanges.isPlausibleForHeight(site, it, p.heightCm) }
            val c = Circumferences(
                neckCm = cm(TurnScan.Level.NECK, ScanSite.NECK),
                waistCm = cm(TurnScan.Level.WAIST, ScanSite.WAIST),
                hipCm = cm(TurnScan.Level.HIP, ScanSite.HIP),
            )

            // How the body looks, read on the frame that faced the camera, for men only: the
            // reference bodies the model compares against are men's.
            val photo = synchronized(frameLock) { bestFront }
            val visual = if (p.sex == Sex.MALE && photo != null) {
                val region = LiveRead.geometry(bestFrontJoints)?.let(AppearanceEstimator::region)
                withContext(Dispatchers.Default) { clip.read(photo, region) }?.percent
            } else {
                null
            }

            val entity = MeasurementEntity(
                epochDay = LocalDate.now().toEpochDay(),
                source = MeasurementSource.PHOTO_TURN.name,
                weightKg = weightKg,
                neckCm = c.neckCm,
                waistCm = c.waistCm,
                hipCm = c.hipCm,
                chestCm = null, thighCm = null, armCm = null, calfCm = null,
                chestMm = null, abdomenMm = null, thighMm = null, tricepsMm = null, suprailiacMm = null,
                referenceBodyFatPercent = null,
                note = "360° scan",
                visualBodyFatPercent = visual,
            )
            val estimate = runCatching { composition.preview(p, entity) }.getOrNull()
                ?: BodyFatCalculator.navy(p, c)
            if (estimate == null) {
                fail("Waist and neck weren't clear all the way round. Arms high on your chest, and turn slower.")
                return@launch
            }
            val history = runCatching { composition.scanContext(p) }.getOrNull()
            val jump = ScanConsistency.check(
                LocalDate.now().toEpochDay(),
                estimate.percent,
                history?.readings.orEmpty(),
                EstimationMethod.PHOTO_TURN_SCAN.repeatabilityPercent,
            )
            pending = Pending(entity, photo)
            _state.update {
                it.copy(
                    step = TurnStep.RESULT,
                    estimate = estimate,
                    depthUsed = depthAgreed(taken),
                    shapes = result.girths.map { (level, g) -> TurnShape(level, g.frontCm, g.sideCm) },
                    jump = jump,
                    frames = taken.size,
                )
            }
        }
    }

    /** Whether the frames were scaled by depth: the depth scale for their size matched theirs. */
    private fun depthAgreed(taken: List<TurnScan.Frame>): Boolean {
        val d = distanceCm ?: return false
        val f = focalPx ?: return false
        val depth = TurnScan.cmPerPxFromDepth(d, f) ?: return false
        return taken.count { kotlin.math.abs(it.cmPerPx - depth) < 1e-9 } > taken.size / 2
    }

    fun save() {
        val p = pending ?: return
        viewModelScope.launch {
            val photoId = p.photo?.let { withContext(Dispatchers.IO) { photoStore.save(it) } }
            measurementDao.insert(p.entity.copy(photoId = photoId))
            pending = null
            _state.update { it.copy(saved = true) }
        }
    }

    fun again() {
        pending = null
        _state.update { it.copy(step = TurnStep.INTRO, estimate = null, failure = null, done = false, saved = false) }
    }

    override fun onCleared() {
        // Waits for a frame in flight on the camera thread, then closes; later frames see
        // `closed` and are dropped.
        synchronized(frameLock) {
            closed = true
            reader?.close()
            reader = null
            bestFront?.recycle()
            bestFront = null
        }
    }

    private companion object {
        /** After this long, nine sectors of twelve are enough. */
        const val SLOW_MS = 20_000L
        const val GIVE_UP_MS = 45_000L
    }
}
