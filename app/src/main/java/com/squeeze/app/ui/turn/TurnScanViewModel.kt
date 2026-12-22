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
import com.squeeze.core.scan.TurnCamera
import com.squeeze.core.scan.TurnChange
import com.squeeze.core.scan.TurnMemory
import com.squeeze.core.scan.TurnReading
import com.squeeze.core.scan.TurnScan
import com.squeeze.core.scan.TurnSolver
import com.squeeze.core.scan.TurnTracker
import com.squeeze.core.scan.TurnView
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

/**
 * One level seen from above: its real outline, in centimetres round the middle.
 *
 * @param cm its girth, as the body fat equation gets it
 */
data class TurnShape(val level: TurnScan.Level, val cm: Double, val outline: List<Pair<Double, Double>>)

/** One slice of the trunk, for the turning picture of it. */
data class TurnRing(val height: Double, val outline: List<Pair<Double, Double>>)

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
    /** How much light the camera has to work with; null until read. */
    val light: com.squeeze.core.scan.LightReading? = null,
    val joints: Map<Int, Joint> = emptyMap(),
    val frameAspect: Float = 0.75f,
    val estimate: BodyFatEstimate? = null,
    val shapes: List<TurnShape> = emptyList(),
    val jump: ScanConsistency.Jump? = null,
    val failure: String? = null,
    val saved: Boolean = false,
    val sex: Sex? = null,
    val age: Int = 30,
    /** The dial's slices, true where the body has been read. */
    val seen: List<Boolean> = List(TurnTracker.PARTS) { false },
    val torso: List<TurnRing> = emptyList(),
    /** How far the waist could be off for this turn, in centimetres. */
    val marginCm: Double = 0.0,
    val quality: Int = 0,
    val tip: String? = null,
    val change: TurnChange? = null,
    /** The user's own tape has corrected these girths. */
    val tapeTuned: Boolean = false,
    /** Scans of today averaged into this one, itself included. */
    val together: Int = 1,
    val saving: Boolean = false,
    /** Usually a full phone. The result stays, so it can be saved again. */
    val saveFailed: Boolean = false,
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
    private val views = mutableListOf<TurnView>()
    private var tracker = TurnTracker()
    private val lean = com.squeeze.app.scan.PhoneLean(context)
    private val tilts = mutableListOf<Double>()
    private var frameHeight = 0
    private var heightCm = 175.0
    private var profile: Profile? = null
    private var distanceCm: Double? = null
    private var startedAt = 0L
    private val steadyLight = com.squeeze.core.scan.SteadyLight()
    private var lightAt = 0L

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

    private class Pending(val entity: MeasurementEntity, val photo: Bitmap?, val reading: TurnReading)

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
            views.clear()
            tilts.clear()
            tracker = TurnTracker()
            bestFront?.recycle()
            bestFront = null
            bestSpan = 0.0
        }
        distanceCm = null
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
        lean.start()
        _state.update {
            it.copy(
                step = TurnStep.TURNING,
                cue = "Face the camera and hold",
                degrees = 0,
                frames = 0,
                seen = List(TurnTracker.PARTS) { false },
                done = false,
                failure = null,
            )
        }
    }

    /** One upright camera frame. Called on the camera's thread, one at a time. */
    fun onFrame(frame: Bitmap, timestampMs: Long, ev: Double? = null) {
        // The body turns, so where the light falls keeps changing: only how much there is matters.
        if (timestampMs - lightAt > LIGHT_EVERY_MS && _state.value.step == TurnStep.TURNING) {
            lightAt = timestampMs
            val light = steadyLight.next(com.squeeze.app.scan.CameraLight.read(frame, null, ev))
            _state.update { it.copy(light = light) }
        }
        synchronized(frameLock) {
            // One bad frame of hundreds is dropped; it must not take the app with it.
            if (!closed) runCatching { readFrame(frame, timestampMs) }.onFailure { note(it) }
        }
    }

    private fun readFrame(frame: Bitmap, timestampMs: Long) {
        val s = _state.value
        if (s.step != TurnStep.TURNING || s.done) return
        val r = reader ?: return
        val read = r.read(frame, timestampMs, heightCm, null, outline = true)
        val live = tracker.add(timestampMs, read.joints.isNotEmpty(), read.fullBody, read.facing, read.size, read.armsLow)
        frameHeight = frame.height
        if (live.record) {
            read.view?.let { views += it }
            lean.tilt?.let { tilts += it }
        }

        // The frame that faced the camera most squarely, kept for the appearance read.
        // Turning smears a frame, and a smeared one reads softer than the body is, so sharpness
        // counts against width. Only frames wide enough to win are looked at.
        val wide = read.shoulderSpan ?: 0.0
        // The back is as wide as the front: only a frame that faces the phone will do.
        val front = read.facing?.let { kotlin.math.cos(it * Math.PI / 180) > 0.85 } == true
        val span = if (read.view != null && live.record && front && wide > bestSpan) {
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

        val elapsed = System.currentTimeMillis() - startedAt
        val complete = live.done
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
                    degrees = live.degrees,
                    seen = live.seen,
                    frames = views.size,
                    cue = live.cue,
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

    /** Only the first of a turn: the same frame trouble tends to repeat. */
    private var noted = false
    private fun note(e: Throwable) {
        if (noted) return
        noted = true
        com.squeeze.app.data.CrashNote.write(context, "A 360 scan could not finish", e)
    }

    /** Runs a step after the turn; whatever goes wrong is said on screen and the turn can be taken again. */
    private fun attempt(otherwise: () -> Unit, step: suspend () -> Unit) {
        viewModelScope.launch(com.squeeze.app.data.CrashNote.guard(context, "A 360 scan could not finish", otherwise)) { step() }
    }

    private fun fail(why: String) {
        lean.stop()
        _state.update { it.copy(step = TurnStep.FAILED, failure = why, done = true) }
    }

    private fun finish() {
        lean.stop()
        val taken = synchronized(frameLock) { views.toList() }
        val tilt = synchronized(frameLock) { tilts.sorted().getOrNull(tilts.size / 2) }
        _state.update { it.copy(step = TurnStep.READING) }
        attempt(otherwise = { fail("Something went wrong reading that turn. Please try again.") }) {
            val p = profile ?: profileDao.get()?.let { Profile(it.heightCm, it.birthYear, Sex.valueOf(it.sex)) }
            val result = p?.let { who -> withContext(Dispatchers.Default) { TurnSolver.solve(taken, camera(tilt), who.heightCm, who.sex == Sex.FEMALE, distanceCm) } }
            if (p == null || result == null) {
                fail("Missed part of the turn. Go slower, all the way round.")
                return@attempt
            }
            fun cm(level: TurnScan.Level, site: ScanSite) = result.sections[level]?.girthCm
                ?.takeIf { PlausibleRanges.isPlausibleForHeight(site, it, p.heightCm) }
            val waist = cm(TurnScan.Level.WAIST, ScanSite.WAIST)
            if (waist == null) {
                fail("Waist and neck weren't clear all the way round. Arms high on your chest, and turn slower.")
                return@attempt
            }
            // Earlier scans as the camera gave them, and what the user's tape says about them.
            val today = LocalDate.now().toEpochDay()
            val earlier = readings()
            val own = TurnReading(today, waist, cm(TurnScan.Level.NECK, ScanSite.NECK), cm(TurnScan.Level.HIP, ScanSite.HIP), result.marginCm)
            val steady = TurnMemory.together(own, earlier)
            val tape = runCatching { measurementDao.since(today - TAPE_DAYS) }.getOrDefault(emptyList()).filter { it.source == MeasurementSource.TAPE.name }
            fun tune(scan: (TurnReading) -> Double?, by: (MeasurementEntity) -> Double?) = TurnMemory.tune(
                (earlier + own).mapNotNull { r -> scan(r)?.let { TurnReading(r.day, it, null, null, r.margin) } },
                tape.mapNotNull { t -> by(t)?.let { t.epochDay to it } },
            )
            val waistTune = tune({ it.waist }, { it.waistCm })
            val c = Circumferences(
                neckCm = steady.neck?.times(tune({ it.neck }, { it.neckCm })),
                waistCm = steady.waist * waistTune,
                hipCm = steady.hip?.times(tune({ it.hip }, { it.hipCm })),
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
                return@attempt
            }
            val history = runCatching { composition.scanContext(p) }.getOrNull()
            val jump = ScanConsistency.check(
                LocalDate.now().toEpochDay(),
                estimate.percent,
                history?.readings.orEmpty(),
                EstimationMethod.PHOTO_TURN_SCAN.repeatabilityPercent,
            )
            pending = Pending(entity, photo, own)
            _state.update {
                it.copy(
                    step = TurnStep.RESULT,
                    estimate = estimate,
                    depthUsed = result.depthUsed,
                    shapes = result.sections.mapNotNull { (level, section) ->
                        val girth = when (level) {
                            TurnScan.Level.NECK -> c.neckCm
                            TurnScan.Level.WAIST -> c.waistCm
                            TurnScan.Level.HIP -> c.hipCm
                        }
                        girth?.let { TurnShape(level, it, section.outline()) }
                    },
                    torso = result.torso.map { TurnRing(it.heightCm, it.outline()) },
                    marginCm = steady.margin,
                    quality = result.quality,
                    tip = result.tips.firstOrNull()?.text,
                    change = TurnMemory.change(steady, earlier),
                    tapeTuned = waistTune != 1.0,
                    together = earlier.count { it.day == today } + 1,
                    jump = jump,
                    frames = result.views,
                )
            }
        }
    }

    /** The lens and lean the turn was filmed with. A lens the phone reports wrongly is not believed. */
    private fun camera(tilt: Double?): TurnCamera {
        val h = frameHeight.coerceAtLeast(1)
        val focal = DepthProbe.focalPx(context, lensFacing, h)?.takeIf { it / h in 0.5..1.4 }
        // The back camera looks down when the screen looks up.
        val up = (tilt ?: 0.0) * if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) 1 else -1
        return TurnCamera(focal ?: TurnCamera.typical(h).focalPx, h, up.coerceIn(-25.0, 25.0))
    }

    private val memory get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readings(): List<TurnReading> =
        memory.getString(KEY_READINGS, null).orEmpty().split('|').mapNotNull(TurnReading::decode)

    private fun remember(r: TurnReading) {
        memory.edit().putString(KEY_READINGS, (readings() + r).takeLast(KEPT).joinToString("|") { it.encode() }).apply()
    }

    fun save() {
        val p = pending ?: return
        // One save per turn, however often the button is pressed.
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, saveFailed = false) }
        attempt(otherwise = { _state.update { it.copy(saving = false, saveFailed = true) } }) {
            val photoId = p.photo?.let { withContext(Dispatchers.IO) { photoStore.save(it) } }
            measurementDao.insert(p.entity.copy(photoId = photoId))
            remember(p.reading)
            pending = null
            _state.update { it.copy(saved = true, saving = false) }
        }
    }

    fun again() {
        pending = null
        _state.update { it.copy(step = TurnStep.INTRO, estimate = null, failure = null, done = false, saved = false, saving = false, saveFailed = false) }
    }

    override fun onCleared() {
        lean.stop()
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
        const val GIVE_UP_MS = 75_000L

        /** How often the light is read. */
        const val LIGHT_EVERY_MS = 1_200L
        const val PREFS = "squeeze_turn"
        const val KEY_READINGS = "readings"
        const val KEPT = 24
        /** Tapes older than this no longer say anything about the camera. */
        const val TAPE_DAYS = 400L
    }
}
