package com.squeeze.app.ui.videocheck

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.BodyCompositionRepository
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.data.videocheck.VideoCheckRecord
import com.squeeze.app.data.videocheck.VideoCheckStore
import com.squeeze.app.scan.ClipAppearance
import com.squeeze.app.scan.TurnFrameReader
import com.squeeze.core.bodycomp.BodyFatCalculator
import com.squeeze.core.form.Joint
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.Goal
import com.squeeze.core.model.MeasurementSource
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.physique.LiveRead
import com.squeeze.core.physique.PoseMatcher
import com.squeeze.core.physique.VideoCheck
import com.squeeze.core.scan.AppearanceEstimator
import com.squeeze.core.scan.MuscleBalanceAnalysis
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PhysiqueAnalysis
import com.squeeze.core.scan.PhysiqueRegions
import com.squeeze.core.scan.PhysiqueReport
import com.squeeze.core.scan.PlausibleRanges
import com.squeeze.core.scan.PostureAnalysis
import com.squeeze.core.scan.PostureFinding
import com.squeeze.core.scan.ScanSite
import com.squeeze.core.scan.TurnScan
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

enum class CheckStage { INTRO, RECORDING, ANALYSING, REPORT, FAILED }

data class VideoCheckUi(
    val stage: CheckStage = CheckStage.INTRO,
    val step: VideoCheck.Step = VideoCheck.Step.FRONT,
    val cue: String = VideoCheck.Step.FRONT.cue,
    val held: Boolean = false,
    val holdProgress: Double = 0.0,
    val secondsLeft: Int = 3,
    val turnDegrees: Int = 0,
    val elapsedMs: Long = 0,
    /** Which analysis steps are done, 0 to 5. */
    val analysed: Int = 0,
    val photos: Map<VideoCheck.Step, Bitmap> = emptyMap(),
    val estimate: BodyFatEstimate? = null,
    val report: PhysiqueReport? = null,
    val posture: List<PostureFinding> = emptyList(),
    val recordId: String? = null,
    val recording: Boolean = false,
    val saved: Boolean = false,
    val failure: String? = null,
)

/**
 * The coached video check. The coach leads six poses while the camera records; each pose locks
 * in after a three second hold and the frame at that moment is kept as its photo. The last step
 * is one slow turn, measured all the way round. Then it is read on the phone into one report,
 * and the video, photos and report are kept together in the user's records.
 */
@HiltViewModel
class VideoCheckViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: VideoCheckStore,
    private val clip: ClipAppearance,
    private val photoStore: ScanPhotoStore,
    private val measurementDao: MeasurementDao,
    private val profileDao: ProfileDao,
    private val composition: BodyCompositionRepository,
    private val coach: CoachRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(VideoCheckUi())
    val state: StateFlow<VideoCheckUi> = _state.asStateFlow()

    private var reader: TurnFrameReader? = null
    private val hold = VideoCheck.Hold()
    private val turnFrames = mutableListOf<TurnScan.Frame>()
    private val stepJoints = mutableMapOf<VideoCheck.Step, Map<Int, Joint>>()
    private var startedAt = 0L
    private var turnStartedAt = 0L
    private var heightCm = 175.0
    private var profile: Profile? = null
    private var goal = Goal.HYPERTROPHY
    private var pending: Pending? = null
    var weightKg: Double? = null

    private class Pending(val record: VideoCheckRecord, val entity: MeasurementEntity?, val photos: Map<VideoCheck.Step, Bitmap>, val scores: Map<MuscleGroup, Double>)

    init {
        viewModelScope.launch {
            profileDao.get()?.let { p ->
                heightCm = p.heightCm
                profile = Profile(heightCm = p.heightCm, birthYear = p.birthYear, sex = Sex.valueOf(p.sex))
                goal = runCatching { Goal.valueOf(p.goal) }.getOrDefault(Goal.HYPERTROPHY)
            }
            if (weightKg == null) weightKg = measurementDao.latestWeightKg()
        }
    }

    /** The file the camera records the current check into. */
    var videoFile: File? = null
        private set

    /** Starts a new check. */
    fun begin() {
        val id = store.newId()
        if (reader == null) reader = TurnFrameReader(context)
        hold.reset()
        turnFrames.clear()
        stepJoints.clear()
        startedAt = System.currentTimeMillis()
        videoFile = store.videoFile(id)
        _state.value = VideoCheckUi(stage = CheckStage.RECORDING, recordId = id)
    }

    fun onRecording(on: Boolean) {
        _state.value = _state.value.copy(recording = on)
    }

    /** One upright camera frame, on the camera's thread. */
    fun onFrame(frame: Bitmap, timestampMs: Long) {
        val s = _state.value
        if (s.stage != CheckStage.RECORDING) return
        val r = reader ?: return
        val now = System.currentTimeMillis()
        val read = r.read(frame, timestampMs, heightCm, null)
        val step = s.step

        if (step == VideoCheck.Step.TURN) {
            read.frame?.let { turnFrames += it }
            val seen = turnFrames.map { TurnScan.binOf(it.angleDegrees) }.toSet().size
            val elapsed = now - turnStartedAt
            val complete = seen >= TurnScan.BINS || (seen >= TurnScan.MIN_BINS && elapsed > TURN_SLOW_MS)
            _state.value = s.copy(
                turnDegrees = TurnScan.progressDegrees(seen),
                elapsedMs = now - startedAt,
                cue = when {
                    !read.fullBody -> "Step back until your head and feet are in view"
                    complete -> "Done, hold still"
                    seen < 6 -> step.cue
                    else -> "Halfway, keep turning"
                },
                held = complete,
            )
            if (complete || elapsed > TURN_GIVE_UP_MS) finishRecording()
            return
        }

        val pose = step.pose ?: return
        val match = PoseMatcher.match(pose, read.joints)
        val locked = hold.update(match.ok, now)
        _state.value = s.copy(
            cue = when {
                locked -> "That is it, hold"
                match.ok -> "Hold it"
                else -> match.cue ?: step.cue
            },
            held = locked,
            holdProgress = hold.progress(now),
            secondsLeft = hold.secondsLeft(now),
            elapsedMs = now - startedAt,
        )
        if (locked) {
            stepJoints[step] = read.joints
            val photo = frame.copy(Bitmap.Config.ARGB_8888, false)
            advance(step, photo)
        }
    }

    /** Moves on: from a held pose with its photo, or when the user taps past a pose. */
    fun advance(step: VideoCheck.Step = _state.value.step, photo: Bitmap? = null) {
        val s = _state.value
        if (s.stage != CheckStage.RECORDING || s.step != step) return
        val photos = if (photo != null) s.photos + (step to photo) else s.photos
        val next = VideoCheck.next(step)
        hold.reset()
        if (next == null) {
            _state.value = s.copy(photos = photos)
            finishRecording()
            return
        }
        if (next == VideoCheck.Step.TURN) turnStartedAt = System.currentTimeMillis()
        _state.value = s.copy(step = next, photos = photos, cue = next.cue, held = false, holdProgress = 0.0, secondsLeft = 3)
    }

    /** The screen stops the camera when the stage leaves RECORDING, then calls [analyse]. */
    private fun finishRecording() {
        val s = _state.value
        if (s.stage != CheckStage.RECORDING) return
        _state.value = s.copy(stage = CheckStage.ANALYSING, analysed = 0, elapsedMs = System.currentTimeMillis() - startedAt)
        analyse()
    }

    private fun mark(n: Int) {
        _state.value = _state.value.copy(analysed = n)
    }

    private fun analyse() {
        val s = _state.value
        val photos = s.photos
        val turn = turnFrames.toList()
        viewModelScope.launch {
            val p = profile ?: profileDao.get()?.let { Profile(it.heightCm, it.birthYear, Sex.valueOf(it.sex)) }
            if (p == null || photos[VideoCheck.Step.FRONT] == null) {
                _state.value = _state.value.copy(stage = CheckStage.FAILED, failure = "The front pose was not caught. Try again, and hold each pose for three seconds.")
                return@launch
            }
            mark(1)

            // The turn: neck, waist and hips all the way round.
            val girths = TurnScan.read(turn)
            fun cm(level: TurnScan.Level, site: ScanSite) = girths?.girths?.get(level)?.centimetres
                ?.takeIf { PlausibleRanges.isPlausibleForHeight(site, it, p.heightCm) }
            val c = Circumferences(
                neckCm = cm(TurnScan.Level.NECK, ScanSite.NECK),
                waistCm = cm(TurnScan.Level.WAIST, ScanSite.WAIST),
                hipCm = cm(TurnScan.Level.HIP, ScanSite.HIP),
            )
            mark(2)

            // Every muscle, men only: the model's wordings were written for men's physiques.
            val front = photos.getValue(VideoCheck.Step.FRONT)
            val frontGeometry = stepJoints[VideoCheck.Step.FRONT]?.let(LiveRead::geometry)
            val male = p.sex == Sex.MALE
            val visual = if (male) withContext(Dispatchers.Default) {
                clip.read(front, frontGeometry?.let(AppearanceEstimator::region))?.percent
            } else null
            val perCrop = mutableMapOf<MuscleGroup, List<Double>>()
            val scores = mutableMapOf<MuscleGroup, Double>()
            if (male && frontGeometry != null) {
                // Relaxed front for every group. Back width only from behind, where it shows;
                // that pose is flexed, so it is the one group taken from a flexed read.
                val regions = PhysiqueRegions.regions(frontGeometry, front.width.toDouble() / front.height) - MuscleGroup.V_TAPER
                scores += withContext(Dispatchers.Default) { clip.readMuscles(front, regions, perCrop = perCrop) }
                val back = photos[VideoCheck.Step.BACK]
                val backGeometry = stepJoints[VideoCheck.Step.BACK]?.let(LiveRead::geometry)
                if (back != null && backGeometry != null) {
                    val width = PhysiqueRegions.regions(backGeometry, back.width.toDouble() / back.height)
                        .filterKeys { it == MuscleGroup.V_TAPER }
                    scores += withContext(Dispatchers.Default) { clip.readMuscles(back, width) }
                }
            }
            mark(3)

            val posture = frontGeometry?.let { PostureAnalysis.analyse(it) }.orEmpty()
            val symmetry = listOfNotNull(
                perCrop[MuscleGroup.ARMS]?.takeIf { it.size == 2 }?.let { (l, r) -> MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, l, r) },
            )
            mark(4)

            val entity = MeasurementEntity(
                epochDay = LocalDate.now().toEpochDay(),
                source = MeasurementSource.PHOTO_TURN.name,
                weightKg = weightKg,
                neckCm = c.neckCm, waistCm = c.waistCm, hipCm = c.hipCm,
                chestCm = null, thighCm = null, armCm = null, calfCm = null,
                chestMm = null, abdomenMm = null, thighMm = null, tricepsMm = null, suprailiacMm = null,
                referenceBodyFatPercent = null,
                note = "Video check",
                visualBodyFatPercent = visual,
            )
            val estimate = runCatching { composition.preview(p, entity) }.getOrNull()
                ?: BodyFatCalculator.navy(p, c)
            val report = PhysiqueAnalysis.report(
                scores, goal,
                bodyFatPercent = estimate?.percent,
                female = p.sex == Sex.FEMALE,
                measuredFromPhoto = true,
                symmetry = symmetry,
            )
            val id = s.recordId ?: store.newId()
            val record = VideoCheckRecord(
                id = id,
                recordedAt = System.currentTimeMillis(),
                durationMs = _state.value.elapsedMs,
                hasVideo = store.video(id) != null,
                photos = emptyMap(),
                bodyFat = estimate?.percent,
                bodyFatError = estimate?.standardErrorPercent,
                calibrated = estimate?.calibrated == true,
                goal = goal.name,
                scores = scores,
                posture = posture,
                symmetry = symmetry,
            )
            pending = Pending(record, entity.takeIf { estimate != null }, photos, scores)
            mark(5)
            _state.value = _state.value.copy(stage = CheckStage.REPORT, estimate = estimate, report = report, posture = posture)
        }
    }

    fun save() {
        val p = pending ?: return
        pending = null
        viewModelScope.launch {
            val ids = withContext(Dispatchers.IO) {
                p.photos.mapNotNull { (step, bitmap) -> photoStore.save(bitmap)?.let { step.name to it } }.toMap()
            }
            store.save(p.record.copy(photos = ids))
            // The measurement keeps a photo of its own, so deleting the check later does not
            // leave its row in the history pointing at nothing.
            p.entity?.let { entity ->
                val own = p.photos[VideoCheck.Step.FRONT]?.let { withContext(Dispatchers.IO) { photoStore.save(it) } }
                measurementDao.insert(entity.copy(photoId = own))
            }
            if (p.scores.isNotEmpty()) coach.savePhysique(LocalDate.now().toEpochDay(), goal, p.scores)
            _state.value = _state.value.copy(saved = true)
        }
    }

    /** Leaves without saving: the recording is removed. */
    fun discard() {
        _state.value.recordId?.let { id -> if (!_state.value.saved) store.discard(id) }
    }

    fun again() {
        discard()
        pending = null
        _state.value = VideoCheckUi()
    }

    override fun onCleared() {
        reader?.close()
    }

    private companion object {
        const val TURN_SLOW_MS = 20_000L
        const val TURN_GIVE_UP_MS = 45_000L
    }
}
