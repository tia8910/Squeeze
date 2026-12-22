package com.squeeze.app.ui.videocheck

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.os.Build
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
import com.squeeze.core.physique.JudgesCard
import com.squeeze.core.physique.PoseMatcher
import com.squeeze.core.physique.StageJudging
import com.squeeze.core.physique.VideoCheck
import com.squeeze.app.scan.PhotoQuality
import com.squeeze.core.scan.FrameQuality
import com.squeeze.core.scan.MuscleFusion
import com.squeeze.core.scan.MuscleRead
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
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

enum class CheckStage { INTRO, RECORDING, ANALYSING, REPORT, FAILED }

data class VideoCheckUi(
    val stage: CheckStage = CheckStage.INTRO,
    val step: VideoCheck.Step = VideoCheck.Step.FRONT,
    val cue: String = VideoCheck.Step.FRONT.cue,
    /** How far through the current pose's time, 0 to 1. */
    val holdProgress: Double = 0.0,
    val secondsLeft: Int = (VideoCheck.POSE_MS / 1000).toInt(),
    val elapsedMs: Long = 0,
    /** Which analysis steps are done, 0 to 5. */
    val analysed: Int = 0,
    /** Frames of the video read so far, and in all. */
    val framesRead: Int = 0,
    val framesTotal: Int = 0,
    /** The pose being read from the video, 1 based, and how many there are. */
    val poseRead: Int = 0,
    val posesToRead: Int = 0,
    /** About how many seconds the reading has left, once it can be told. */
    val secondsToGo: Int? = null,
    val photos: Map<VideoCheck.Step, Bitmap> = emptyMap(),
    val estimate: BodyFatEstimate? = null,
    val report: PhysiqueReport? = null,
    val posture: List<PostureFinding> = emptyList(),
    val judges: JudgesCard? = null,
    val recordId: String? = null,
    val recording: Boolean = false,
    /** Poses the live outline locked in during the recording, when the phone could show it. */
    val lockedSteps: Set<VideoCheck.Step> = emptySet(),
    val saved: Boolean = false,
    /** Photos and the report are being written; leaving now must not delete the folder. */
    val saving: Boolean = false,
    val failure: String? = null,
)

/**
 * The video check, run like a stage: the coach calls the quarter turns and the mandatory poses
 * while the phone records. During the recording only the live outline is read, frame by frame,
 * to guide each pose on screen; those frames are dropped and judge nothing. When it ends, the video
 * itself is read frame by frame: the best frame of every pose, girths from every angle the body
 * passed through, body fat from many front frames rather than one, and a judges' card.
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
    private val detector: com.squeeze.app.scan.BodyDetector,
) : ViewModel() {

    private val _state = MutableStateFlow(VideoCheckUi())
    val state: StateFlow<VideoCheckUi> = _state.asStateFlow()

    private val stepStarts = mutableListOf<Pair<VideoCheck.Step, Long>>()

    /** When the live outline locked each pose in, in video time: the pose was held just before. */
    private val lockedAt = mutableMapOf<VideoCheck.Step, Long>()
    private val stepJoints = mutableMapOf<VideoCheck.Step, Map<Int, Joint>>()
    private val allFrames = mutableListOf<TurnScan.Frame>()
    private val frontExtras = mutableListOf<FrontFrame>()

    /** One more front frame, with its own joints: a crop cut by another frame's lands beside the muscle. */
    private class FrontFrame(val photo: Bitmap, val joints: Map<Int, Joint>, val ms: Long, val blur: Double)
    private var posesHit = 0

    /** Whether the best frame of each pose showed the whole body, head to feet. */
    private val stepFull = mutableMapOf<VideoCheck.Step, Boolean>()
    private var recordStart = 0L
    private var timeline: Job? = null
    private var skip = false
    private var finalized = CompletableDeferred<Unit>()
    private var heightCm = 175.0
    private var profile: Profile? = null
    private var goal = Goal.HYPERTROPHY
    private var pending: Pending? = null
    var weightKg: Double? = null

    private class Pending(val record: VideoCheckRecord, val entity: MeasurementEntity?, val photos: Map<VideoCheck.Step, Bitmap>, val scores: Map<MuscleGroup, Double>, val hidden: Set<MuscleGroup>)

    init {
        // A recording cut off by the app closing left a folder with no report: remove it.
        // Decrypted playback copies left by a closed app are removed, and plain videos from
        // older versions are sealed.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { store.sweepOrphans() }
            runCatching { store.sweepPlayback() }
            runCatching { store.sealPlainVideos() }
        }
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
        timeline?.cancel()
        timeline = null
        stepStarts.clear()
        lockedAt.clear()
        stepJoints.clear()
        allFrames.clear()
        frontExtras.clear()
        posesHit = 0
        stepFull.clear()
        skip = false
        finalized = CompletableDeferred()
        videoFile = store.videoFile(id)
        _state.value = VideoCheckUi(stage = CheckStage.RECORDING, recordId = id)
    }

    /** From the camera: recording started, or the file was finished. */
    fun onRecording(on: Boolean) {
        _state.value = _state.value.copy(recording = on)
        if (on && timeline == null && _state.value.stage == CheckStage.RECORDING) {
            recordStart = System.currentTimeMillis()
            timeline = viewModelScope.launch { runTimeline() }
        }
        if (!on) finalized.complete(Unit)
    }

    /** The phone could not record: the check needs the video. */
    fun noVideo() {
        _state.value = _state.value.copy(stage = CheckStage.FAILED, failure = "This phone could not record the video. Try again.")
    }

    /** The coach calls each pose in turn, on the clock. */
    private suspend fun runTimeline() {
        for (step in VideoCheck.steps) {
            if (_state.value.stage != CheckStage.RECORDING) return
            stepStarts += step to (System.currentTimeMillis() - recordStart)
            skip = false
            _state.value = _state.value.copy(step = step, cue = step.cue, holdProgress = 0.0)
            val start = System.currentTimeMillis()
            while (true) {
                val now = System.currentTimeMillis()
                val spent = now - start
                if (skip || spent >= VideoCheck.POSE_MS) break
                _state.value = _state.value.copy(
                    holdProgress = spent.toDouble() / VideoCheck.POSE_MS,
                    secondsLeft = ((VideoCheck.POSE_MS - spent + 999) / 1000).toInt(),
                    elapsedMs = now - recordStart,
                )
                delay(200)
            }
        }
        finishRecording()
    }

    /**
     * The live outline locked [step] in. The coach keeps the usual time for each pose, so the
     * video still holds every pose for the read afterwards; this only marks it on screen.
     */
    fun onPoseLocked(step: VideoCheck.Step) {
        val s = _state.value
        if (s.stage != CheckStage.RECORDING || step in s.lockedSteps) return
        // Only a lock for the pose being called: a late one for the last pose is not this one.
        if (step == s.step && recordStart > 0) lockedAt[step] = System.currentTimeMillis() - recordStart
        _state.value = s.copy(lockedSteps = s.lockedSteps + step)
    }

    /** Moves on to the next pose now, or finishes after the last. */
    fun advance() {
        if (_state.value.stage == CheckStage.RECORDING) skip = true
    }

    /** The screen stops the camera when the stage leaves RECORDING; the video is then read. */
    private fun finishRecording() {
        val s = _state.value
        if (s.stage != CheckStage.RECORDING) return
        _state.value = s.copy(stage = CheckStage.ANALYSING, analysed = 0, elapsedMs = System.currentTimeMillis() - recordStart)
        viewModelScope.launch {
            withTimeoutOrNull(FINALIZE_WAIT_MS) { finalized.await() }
            val read = withContext(Dispatchers.Default) {
                try {
                    readVideo()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
            }
            if (!read) {
                _state.value = _state.value.copy(stage = CheckStage.FAILED, failure = "The video could not be read. Try again, head to feet in view and in good light.")
                return@launch
            }
            analyse()
        }
    }

    /** One frame decoded from the video, waiting for the pose reader. */
    private class Sample(val step: VideoCheck.Step, val index: Int, val ms: Long, val frame: Bitmap?)

    /**
     * Reads the finished video, pose by pose. Only a few moments of each pose are read: the
     * held part of its stretch, or the seconds before the live outline locked it in, and for
     * the quarter turns the turn itself, for the girths (see [VideoCheck.readTimes]). A pose
     * where nobody is found in its first frames is skipped.
     *
     * Frames are decoded on one thread while the pose reader works on the last one, so the two
     * overlap. Keeps the best frame of each pose, a few more front frames, and every frame's
     * outline for the girths.
     */
    private suspend fun readVideo(): Boolean {
        val file = videoFile?.takeIf { it.exists() && it.length() > 0 } ?: return false
        val retriever = MediaMetadataRetriever()
        val reader = TurnFrameReader(context)
        try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return false
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val locks = lockedAt.toMap()
            val plans = VideoCheck.windows(stepStarts.toList(), duration)
                .filter { (step, _, _) -> step.pose != null }
                .map { (step, from, to) -> PosePlan(step, from, to, VideoCheck.readTimes(step, from, to, locks[step])) }
                .filter { it.times.isNotEmpty() }
            val total = plans.sumOf { it.times.size }
            if (total == 0) return false
            _state.value = _state.value.copy(framesRead = 0, framesTotal = total, poseRead = 1, posesToRead = plans.size, secondsToGo = null)

            // Poses with nobody in view: the decoder stops on them, and their frames are counted as read.
            val empty = java.util.concurrent.ConcurrentHashMap.newKeySet<VideoCheck.Step>()
            val photos = mutableMapOf<VideoCheck.Step, Bitmap>()
            val best = plans.associate { it.step to Best() }
            val seen = mutableMapOf<VideoCheck.Step, Int>()
            val found = mutableMapOf<VideoCheck.Step, Int>()
            var done = 0
            var skipped = 0
            val started = System.currentTimeMillis()

            coroutineScope {
                val frames = Channel<Sample>(capacity = 2)
                launch(Dispatchers.IO) {
                    try {
                        for ((i, plan) in plans.withIndex()) {
                            for (t in plan.times) {
                                if (plan.step in empty) break
                                frames.send(Sample(plan.step, i, t, frameAt(retriever, t, rotation)))
                            }
                        }
                    } finally {
                        frames.close()
                    }
                }
                for (sample in frames) {
                    val plan = plans[sample.index]
                    val frame = sample.frame
                    if (plan.step in empty) {
                        frame?.recycle()
                        continue
                    }
                    done++
                    val n = (seen[plan.step] ?: 0) + 1
                    seen[plan.step] = n
                    if (frame != null) {
                        readFrame(plan, sample.ms, frame, reader, best.getValue(plan.step))?.let { found[plan.step] = (found[plan.step] ?: 0) + 1 }
                    }
                    // Nobody in the first frames of a pose the live outline did not lock in:
                    // the rest of it is not read.
                    if (n == EMPTY_PROBE && (found[plan.step] ?: 0) == 0 && plan.step !in locks) {
                        empty += plan.step
                        skipped += plan.times.size - n
                    }
                    val read = done + skipped
                    val perFrame = (System.currentTimeMillis() - started).toDouble() / done
                    _state.value = _state.value.copy(
                        framesRead = read,
                        poseRead = sample.index + 1,
                        // The reads after the frames take a few seconds more.
                        secondsToGo = if (done >= ETA_AFTER) (((total - read) * perFrame) / 1000.0 + AFTER_READ_S).toInt() else null,
                    )
                }
            }

            for (plan in plans) {
                val b = best.getValue(plan.step)
                b.frame?.let { photos[plan.step] = it }
                stepFull[plan.step] = b.full
                b.joints?.let { stepJoints[plan.step] = it }
                // The best front frame leads the read, so its copy among the extras would count twice.
                if (plan.step == VideoCheck.Step.FRONT) frontExtras.removeAll { it.ms == b.ms }
                if (b.ok) posesHit++
            }
            _state.value = _state.value.copy(photos = photos, framesRead = total, framesTotal = total, poseRead = plans.size)
            Log.i(TAG, "Video read: $done frames of $total planned, ${skipped} skipped, ${System.currentTimeMillis() - started} ms")
            return photos[VideoCheck.Step.FRONT] != null
        } finally {
            runCatching { retriever.release() }
            runCatching { reader.close() }
        }
    }

    /** One pose's stretch of the video and the moments of it to read. */
    private class PosePlan(val step: VideoCheck.Step, val from: Long, val to: Long, val times: List<Long>)

    /** The best frame of a pose so far. */
    private class Best {
        var frame: Bitmap? = null
        var score = Double.NEGATIVE_INFINITY
        var ok = false
        var full = false
        var joints: Map<Int, Joint>? = null
        var ms = -1L
    }

    /**
     * Reads one frame: its outline for the girths, and whether it beats the pose's best frame.
     * Takes the frame over: it is kept as the best, or recycled.
     *
     * @return the joints, or null when nobody was found
     */
    private fun readFrame(plan: PosePlan, t: Long, frame: Bitmap, reader: TurnFrameReader, best: Best): Map<Int, Joint>? {
        val pose = plan.step.pose ?: run { frame.recycle(); return null }
        val read = reader.read(frame, t, heightCm, null, female = profile?.sex == Sex.FEMALE)
        read.frame?.let { allFrames += it }
        if (read.joints.isEmpty()) {
            frame.recycle()
            return null
        }
        val ok = PoseMatcher.match(pose, read.joints).ok
        // Between poses the body is moving, and a smeared frame reads every muscle low.
        val blur = PhotoQuality.blur(frame)
        if (plan.step == VideoCheck.Step.FRONT && ok && read.fullBody) {
            val b = blur ?: FrameQuality.SHARP
            // The sharpest few are kept, not the first few.
            val worst = frontExtras.maxByOrNull { it.blur }
            if (frontExtras.size < FRONT_FRAMES || (worst != null && b < worst.blur)) {
                if (frontExtras.size >= FRONT_FRAMES && worst != null) {
                    frontExtras -= worst
                    worst.photo.recycle()
                }
                frontExtras += FrontFrame(frame.copy(Bitmap.Config.ARGB_8888, false), read.joints, t, b)
            }
        }
        // The pose is held in the second half of its time; the first is the turn into it.
        val mid = lockedAt[plan.step]?.takeIf { it > plan.from && it <= plan.to }?.let { it - VideoCheck.Hold.HOLD_MS / 2 }
            ?: (plan.from + (plan.to - plan.from) * 0.65).toLong()
        val score = (if (ok) 2.0 else 0.0) + (if (read.fullBody) 1.0 else 0.0) -
            kotlin.math.abs(t - mid) / (plan.to - plan.from + 1).toDouble() - FrameQuality.penalty(blur)
        if (score > best.score) {
            best.frame?.recycle()
            best.frame = frame
            best.score = score
            best.ok = ok
            best.full = read.fullBody
            best.joints = read.joints
            best.ms = t
        } else {
            frame.recycle()
        }
        return read.joints
    }

    /** One frame of the video, upright and in a size the readers handle quickly. */
    private fun frameAt(retriever: MediaMetadataRetriever, ms: Long, rotation: Int): Bitmap? {
        val us = ms * 1000
        val raw = runCatching {
            if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, FRAME_EDGE, FRAME_EDGE)
            } else {
                retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
            }
        }.getOrNull() ?: return null
        // Some phones hand frames back in the sensor's orientation; stand them up.
        val upright = if ((rotation == 90 || rotation == 270) && raw.width > raw.height) {
            val turned = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
            if (turned !== raw) raw.recycle()
            turned
        } else {
            raw
        }
        if (upright.config == Bitmap.Config.ARGB_8888) return upright
        val copy = upright.copy(Bitmap.Config.ARGB_8888, false)
        upright.recycle()
        return copy
    }

    private fun mark(n: Int) {
        _state.value = _state.value.copy(analysed = n)
    }

    private fun analyse() {
        val s = _state.value
        val photos = s.photos
        val frames = allFrames.toList()
        viewModelScope.launch {
            val p = profile ?: profileDao.get()?.let { Profile(it.heightCm, it.birthYear, Sex.valueOf(it.sex)) }
            if (p == null || photos[VideoCheck.Step.FRONT] == null) {
                _state.value = _state.value.copy(stage = CheckStage.FAILED, failure = "Your front pose was not clear in the video. Try again, head to feet in view and in good light.")
                return@launch
            }
            // A video filmed close up, or held in the hand, shows a face and a ceiling: there is
            // nothing to judge, and a card full of zeros would only mislead. Ask for a real one.
            if (stepFull[VideoCheck.Step.FRONT] != true || posesHit < MIN_POSES) {
                _state.value = _state.value.copy(
                    stage = CheckStage.FAILED,
                    failure = "I could not see your whole body. Prop your phone up at waist height with the back " +
                        "camera, step back until your head and feet are in view, then try again.",
                )
                return@launch
            }
            mark(1)

            // Girths from every angle the body passed through on the way round the poses.
            val girths = TurnScan.read(frames)
            fun cm(level: TurnScan.Level, site: ScanSite) = girths?.girths?.get(level)?.centimetres
                ?.takeIf { PlausibleRanges.isPlausibleForHeight(site, it, p.heightCm) }
            val c = Circumferences(
                neckCm = cm(TurnScan.Level.NECK, ScanSite.NECK),
                waistCm = cm(TurnScan.Level.WAIST, ScanSite.WAIST),
                hipCm = cm(TurnScan.Level.HIP, ScanSite.HIP),
            )
            mark(2)

            // Body fat and every muscle from several front frames, not one: the median and
            // the average are steadier than any single frame. Men only: the model's wordings
            // were written for men's physiques.
            val front = photos.getValue(VideoCheck.Step.FRONT)
            val frontGeometry = stepJoints[VideoCheck.Step.FRONT]?.let(LiveRead::geometry)
            val frontAspect = front.width.toDouble() / front.height
            val male = p.sex == Sex.MALE
            // Every frame with its own joints, the pose's best first and then the sharpest.
            val fronts = listOf(front to frontGeometry) +
                frontExtras.sortedBy { it.blur }.map { it.photo to LiveRead.geometry(it.joints) }
            val visual = if (male) withContext(Dispatchers.Default) {
                VideoCheck.median(fronts.mapNotNull { (photo, g) -> clip.read(photo, g?.let(AppearanceEstimator::region))?.percent })
            } else null
            val scores = mutableMapOf<MuscleGroup, Double>()
            val armReads = mutableListOf<Pair<List<Double>, Int>>()
            val hidden = mutableSetOf<MuscleGroup>()
            if (male && frontGeometry != null) {
                // A sleeve is not an arm: groups mostly under clothing are not scored.
                val look = withContext(Dispatchers.Default) { detector.look(front) }
                look?.let { hidden += PhysiqueAnalysis.hiddenGroups(it.visibility, it.visibility.keys) - MuscleGroup.V_TAPER }
                val reads = withContext(Dispatchers.Default) {
                    fronts.take(MUSCLE_FRAMES).mapNotNull { (photo, g) ->
                        val geometry = g ?: return@mapNotNull null
                        val regions = PhysiqueRegions.regions(geometry, photo.width.toDouble() / photo.height) - MuscleGroup.V_TAPER - hidden
                        val sides = mutableMapOf<MuscleGroup, List<Double>>()
                        val read = clip.readMuscles(photo, regions, perCrop = sides)
                        armReads += sides[MuscleGroup.ARMS].orEmpty() to MUSCLE_LOOKS
                        MuscleRead(read, MUSCLE_LOOKS)
                    }
                }
                scores += MuscleFusion.combine(reads).mapValues { it.value.value }
                // Back width from the back lat spread, where it shows most.
                val backStep = listOf(VideoCheck.Step.BACK_LAT_SPREAD, VideoCheck.Step.BACK).firstOrNull { photos[it] != null && stepJoints[it] != null }
                if (backStep != null) {
                    val back = photos.getValue(backStep)
                    val backGeometry = stepJoints[backStep]?.let(LiveRead::geometry)
                    if (backGeometry != null) {
                        val covered = withContext(Dispatchers.Default) { detector.look(back) }
                            ?.visibility?.get(MuscleGroup.V_TAPER)?.let { it < PhysiqueAnalysis.MIN_VISIBLE } ?: false
                        if (covered) {
                            hidden += MuscleGroup.V_TAPER
                        } else {
                            val width = PhysiqueRegions.regions(backGeometry, back.width.toDouble() / back.height)
                                .filterKeys { it == MuscleGroup.V_TAPER }
                            scores += withContext(Dispatchers.Default) { clip.readMuscles(back, width) }
                        }
                    }
                }
            }
            mark(3)

            val posture = frontGeometry?.let { PostureAnalysis.analyse(it, aspect = frontAspect) }.orEmpty()
            val armPair = MuscleFusion.sides(armReads)
            val symmetry = listOfNotNull(
                armPair?.let { (l, r) -> MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, l, r) },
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
                scores, goal, hidden,
                bodyFatPercent = estimate?.percent,
                female = p.sex == Sex.FEMALE,
                measuredFromPhoto = true,
                symmetry = symmetry,
            )
            val judges = StageJudging.card(
                muscleScores = scores.values,
                bodyFatPercent = estimate?.percent,
                female = p.sex == Sex.FEMALE,
                pairs = listOfNotNull(armPair),
                posesHit = posesHit,
                posesTotal = VideoCheck.steps.size,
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
            pending = Pending(record, entity.takeIf { estimate != null }, photos, scores, hidden)
            mark(5)
            _state.value = _state.value.copy(stage = CheckStage.REPORT, estimate = estimate, report = report, posture = posture, judges = judges)
        }
    }

    fun save() {
        val p = pending ?: return
        pending = null
        // Marked first, so a Back pressed during the writes does not discard the folder.
        _state.value = _state.value.copy(saving = true)
        // Finishes even if the screen is left meanwhile, so no half-written check remains.
        viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
            val ids = withContext(Dispatchers.IO) {
                p.photos.mapNotNull { (step, bitmap) -> photoStore.save(bitmap)?.let { step.name to it } }.toMap()
            }
            val stored = withContext(Dispatchers.IO) { runCatching { store.save(p.record.copy(photos = ids)) }.isSuccess }
            if (!stored) {
                ids.values.forEach { photoStore.delete(it) }
                pending = p
                _state.value = _state.value.copy(saving = false)
                return@launch
            }
            // The measurement keeps a photo of its own, so deleting the check later does not
            // leave its row in the history pointing at nothing.
            p.entity?.let { entity ->
                val own = p.photos[VideoCheck.Step.FRONT]?.let { withContext(Dispatchers.IO) { photoStore.save(it) } }
                measurementDao.insert(entity.copy(photoId = own))
            }
            if (p.scores.isNotEmpty()) coach.savePhysique(LocalDate.now().toEpochDay(), goal, p.scores, p.hidden)
            _state.value = _state.value.copy(saved = true, saving = false)
        }
    }

    /** Leaves without saving: the recording is removed. */
    fun discard() {
        val s = _state.value
        if (s.saved || s.saving) return
        s.recordId?.let { id -> runCatching { store.discard(id) } }
    }

    fun again() {
        discard()
        pending = null
        _state.value = VideoCheckUi()
    }

    override fun onCleared() {
        timeline?.cancel()
    }

    private companion object {
        /** How long to wait for the camera to finish writing the video. */
        const val FINALIZE_WAIT_MS = 8_000L

        /** The longer edge of a frame read from the video. */
        const val FRAME_EDGE = 1280

        /** Front frames kept for body fat, and how many of them read the muscles. */
        const val FRONT_FRAMES = 5

        /** Frames of a pose read before it is skipped when nobody is in them. */
        const val EMPTY_PROBE = 2

        /** Frames read before the time left is shown, so the first slow frame does not set it. */
        const val ETA_AFTER = 4

        /** About how long the reads after the frames take: girths, body fat and muscles. */
        const val AFTER_READ_S = 4.0

        const val TAG = "VideoCheck"

        /** Poses that must be clearly hit before the video is judged at all. */
        const val MIN_POSES = 3
        const val MUSCLE_FRAMES = 3

        /** Framings of each group read on every one of them. */
        const val MUSCLE_LOOKS = 4
    }
}
