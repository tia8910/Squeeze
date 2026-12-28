package com.squeeze.app.ui.videocheck

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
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
import com.squeeze.core.model.Goal
import com.squeeze.core.model.MeasurementSource
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.physique.CheckChange
import com.squeeze.core.physique.CheckChanges
import com.squeeze.core.physique.LiveRead
import com.squeeze.core.physique.PoseHarvest
import com.squeeze.core.physique.PoseMark
import com.squeeze.core.physique.SteadyJoints
import com.squeeze.core.physique.JudgesCard
import com.squeeze.core.physique.StageJudging
import com.squeeze.core.physique.VideoCheck
import com.squeeze.app.scan.DepthProbe
import com.squeeze.app.scan.PhoneLean
import com.squeeze.app.scan.PhotoQuality
import com.squeeze.core.scan.MuscleFusion
import com.squeeze.core.scan.MuscleRead
import com.squeeze.core.scan.AppearanceEstimator
import com.squeeze.core.scan.MuscleBalanceAnalysis
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PhysiqueAnalysis
import com.squeeze.core.scan.PhysiqueRegions
import com.squeeze.core.scan.PhysiqueReport
import com.squeeze.core.scan.PostureAnalysis
import com.squeeze.core.scan.PostureFinding
import com.squeeze.core.scan.TurnCamera
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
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
    /** Poses seen well enough by the live camera that the video is not needed for them. */
    val readSteps: Set<VideoCheck.Step> = emptySet(),
    val marks: List<PoseMark> = emptyList(),
    val changes: List<CheckChange> = emptyList(),
    /** Poses the live outline locked in during the recording, when the phone could show it. */
    val lockedSteps: Set<VideoCheck.Step> = emptySet(),
    val saved: Boolean = false,
    /** Photos and the report are being written; leaving now must not delete the folder. */
    val saving: Boolean = false,
    val failure: String? = null,
)

/**
 * The video check, run like a stage: the coach calls the quarter turns and the mandatory poses
 * while the phone records. The live frames that guide each pose are judged as they come, so by
 * the last pose most of the report is already known: the best frame of every pose, girths from
 * every angle the body passed through, and body fat and muscles from several front frames, read
 * while the later poses are held. Only what the live camera did not see well is read from the
 * video afterwards, and a phone that cannot run live frames beside the recording reads all of it
 * from the video.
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

    /** What the frames have shown so far. Replaced for every check, so a late frame of the last one goes nowhere. */
    @Volatile private var harvest = CheckHarvest()

    /** The pose being called and when, in video time, for the camera's thread. */
    @Volatile private var calling: Pair<VideoCheck.Step, Long>? = null

    /** Whether live frames are judged. Off on a phone too slow for it, which then reads the video. */
    @Volatile var harvesting = true
        private set
    private var liveFrames = 0
    private var liveNanos = 0L

    /** The front and back reads, begun while the later poses are still held. */
    private var frontRead: Deferred<FrontRead?>? = null
    private var backRead: Deferred<BackRead?>? = null

    /** The user is waiting: reads stop as soon as they agree. */
    @Volatile private var waiting = false

    /** How the phone stands, for level shoulders and the girths. */
    private val lean = PhoneLean(context)
    private var tilt: Double? = null
    private var slope: Pair<Double, Double>? = null

    @Volatile private var recordStart = 0L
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
        harvest = CheckHarvest()
        calling = null
        recordStart = 0L
        harvesting = true
        liveFrames = 0
        liveNanos = 0L
        frontRead?.cancel()
        backRead?.cancel()
        frontRead = null
        backRead = null
        waiting = false
        tilt = null
        slope = null
        lean.start()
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
            val from = System.currentTimeMillis() - recordStart
            stepStarts += step to from
            calling = step to from
            readAhead(step)
            skip = false
            _state.value = _state.value.copy(step = step, cue = step.cue, holdProgress = 0.0)
            val start = System.currentTimeMillis()
            while (true) {
                val now = System.currentTimeMillis()
                val spent = now - start
                if (skip) break
                if (spent >= VideoCheck.POSE_MS) {
                    // Someone is there and the pose has not been seen yet: a few seconds more now
                    // are worth more than a guess from the video later.
                    val late = harvesting && !harvest.covered(step) && harvest.someone(step)
                    if (!late || spent >= VideoCheck.POSE_MS + EXTRA_MS) break
                    val cue = harvest.cue(step) ?: HOLD_CUE
                    if (_state.value.cue == step.cue) _state.value = _state.value.copy(cue = cue)
                }
                _state.value = _state.value.copy(
                    holdProgress = (spent.toDouble() / VideoCheck.POSE_MS).coerceAtMost(1.0),
                    secondsLeft = ((VideoCheck.POSE_MS - spent + 999) / 1000).toInt().coerceAtLeast(0),
                    readSteps = harvest.coveredSteps(),
                    elapsedMs = now - recordStart,
                )
                delay(200)
            }
        }
        finishRecording()
    }

    /**
     * One live frame, upright and not mirrored, on the camera's thread. Takes the frame over.
     *
     * @return the joints, for the outline on screen
     */
    fun onFrame(frame: Bitmap, reader: TurnFrameReader): Map<Int, Joint> {
        val called = calling
        val began = recordStart
        val ms = System.currentTimeMillis() - began
        val started = System.nanoTime()
        val read = runCatching { reader.read(frame, ms.coerceAtLeast(0), heightCm, null, female = profile?.sex == Sex.FEMALE, both = true) }.getOrNull()
        liveFrames++
        // The first frames load the reader and say nothing about its speed.
        if (liveFrames > WARM_FRAMES) liveNanos += System.nanoTime() - started
        val timed = liveFrames - WARM_FRAMES
        if (!reader.available || (timed == TIMED_FRAMES && liveNanos / timed > SLOW_FRAME_NANOS)) harvesting = false
        if (read == null || called == null || began == 0L || _state.value.stage != CheckStage.RECORDING) {
            frame.recycle()
            return read?.joints.orEmpty()
        }
        val sharp = maxOf(frame.width, frame.height) >= PHOTO_EDGE
        harvest.add(called.first, called.second, VideoCheck.POSE_MS, ms, frame, read, PhotoQuality.blur(frame), sharp, live = true)
        return read.joints
    }

    /**
     * Starts the slow reads as soon as their frames are in: body fat and the front muscles once
     * the quarter turns are over, back width once the back poses are.
     */
    private fun readAhead(step: VideoCheck.Step) {
        val known = harvest
        if (step == VideoCheck.Step.RIGHT) lean.let { tilt = it.tilt; slope = it.slope }
        if (step == VideoCheck.Step.FRONT_DOUBLE_BICEPS && frontRead == null && known.ready(VideoCheck.Step.FRONT)) {
            clip.gentle = true
            known.settle(VideoCheck.Step.FRONT)
            frontRead = viewModelScope.async(Dispatchers.Default) { runCatching { readFront(known.frontShots()) }.getOrNull() }
        }
        if (step == VideoCheck.Step.ABS_AND_THIGH && backRead == null && known.ready(VideoCheck.Step.BACK_LAT_SPREAD)) {
            clip.gentle = true
            known.settle(VideoCheck.Step.BACK_LAT_SPREAD)
            backRead = viewModelScope.async(Dispatchers.Default) { runCatching { readBack(known) }.getOrNull() }
        }
    }

    /**
     * The live outline locked [step] in. The coach keeps the usual time for each pose; this only
     * marks it on screen.
     */
    fun onPoseLocked(step: VideoCheck.Step) {
        val s = _state.value
        if (s.stage != CheckStage.RECORDING || step in s.lockedSteps) return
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
        if (tilt == null) lean.let { tilt = it.tilt; slope = it.slope }
        lean.stop()
        harvest.endLive()
        calling = null
        clip.gentle = false
        waiting = true
        viewModelScope.launch(unread()) {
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

    /** The report could not be made: said on screen, and the check can be filmed again. */
    private fun unread() = com.squeeze.app.data.CrashNote.guard(context, "A video check could not be read") {
        _state.value = _state.value.copy(stage = CheckStage.FAILED, failure = "Something went wrong reading that video. Please try again.")
    }

    /** One frame decoded from the video, waiting for the pose reader. */
    private class Sample(val index: Int, val ms: Long, val frame: Bitmap?)

    /** One pose's stretch of the video and the moments of it to read. */
    private class PosePlan(val step: VideoCheck.Step, val from: Long, val to: Long, val reads: List<VideoCheck.VideoRead>)

    /**
     * Reads what is still missing from the finished video, pose by pose. A pose the live camera
     * saw well has its photo already. One it saw in small frames only needs the moments it was
     * best in. One it did not see is read in full (see [VideoCheck.reads]), and is left when
     * nobody is found in its first frames.
     *
     * Frames are decoded on one thread while the pose reader works on the last one, so the two
     * overlap.
     */
    private suspend fun readVideo(): Boolean {
        val known = harvest
        val missing = stepStarts.map { it.first }.filter { it.pose != null && !known.ready(it) }
        if (missing.isEmpty()) {
            Log.i(TAG, "Every pose was read live")
            _state.value = _state.value.copy(photos = known.photos())
            return true
        }
        withTimeoutOrNull(FINALIZE_WAIT_MS) { finalized.await() }
        val file = videoFile?.takeIf { it.exists() && it.length() > 0 }
            ?: return known.shot(VideoCheck.Step.FRONT) != null
        val retriever = MediaMetadataRetriever()
        val reader = TurnFrameReader(context)
        try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return false
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val plans = VideoCheck.windows(stepStarts.toList(), duration)
                .filter { (step, _, _) -> step in missing }
                .map { (step, from, to) ->
                    val front = step == VideoCheck.Step.FRONT
                    val moments = if (known.covered(step)) known.moments(step, if (front) FRONT_MOMENTS else POSE_MOMENTS) else emptyList()
                    val reads = if (moments.isNotEmpty()) {
                        // The very frame the live camera judged, for the front; the nearest whole one is as good elsewhere.
                        moments.map { VideoCheck.VideoRead(it.coerceIn(from, (to - 1).coerceAtLeast(from)), whole = !front) }
                    } else {
                        // The turn itself was seen live even when the pose after it was not.
                        VideoCheck.reads(step, from, to).filter { it.whole || known.looked(step) < SEEN_TURN }
                    }
                    PosePlan(step, from, to, reads)
                }
                .filter { it.reads.isNotEmpty() }
            val total = plans.sumOf { it.reads.size }
            if (total == 0) return known.shot(VideoCheck.Step.FRONT) != null
            _state.value = _state.value.copy(framesRead = 0, framesTotal = total, poseRead = 1, posesToRead = plans.size, secondsToGo = null)

            // Poses with nobody in view: the decoder stops on them, and their frames are counted as read.
            val empty = java.util.concurrent.ConcurrentHashMap.newKeySet<VideoCheck.Step>()
            val seen = mutableMapOf<VideoCheck.Step, Int>()
            var done = 0
            var skipped = 0
            val started = System.currentTimeMillis()

            coroutineScope {
                val frames = Channel<Sample>(capacity = 2)
                launch(Dispatchers.IO) {
                    try {
                        for ((i, plan) in plans.withIndex()) {
                            for (at in plan.reads) {
                                if (plan.step in empty) break
                                frames.send(Sample(i, at.ms, frameAt(retriever, at, rotation)))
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
                        val read = reader.read(frame, sample.ms, heightCm, null, female = profile?.sex == Sex.FEMALE, both = true)
                        known.add(plan.step, plan.from, plan.to - plan.from, sample.ms, frame, read, PhotoQuality.blur(frame), sharp = true, live = false)
                    }
                    if (n == EMPTY_PROBE && !known.someone(plan.step)) {
                        empty += plan.step
                        skipped += plan.reads.size - n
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
            val photos = known.photos()
            _state.value = _state.value.copy(photos = photos, framesRead = total, framesTotal = total, poseRead = plans.size)
            Log.i(TAG, "Video read: $done frames of $total planned, $skipped skipped, ${System.currentTimeMillis() - started} ms")
            return photos[VideoCheck.Step.FRONT] != null
        } finally {
            runCatching { retriever.release() }
            runCatching { reader.close() }
        }
    }

    /** One frame of the video, upright and in a size the readers handle quickly. */
    private fun frameAt(retriever: MediaMetadataRetriever, at: VideoCheck.VideoRead, rotation: Int): Bitmap? {
        val us = at.ms * 1000
        val option = if (at.whole) MediaMetadataRetriever.OPTION_CLOSEST_SYNC else MediaMetadataRetriever.OPTION_CLOSEST
        val raw = runCatching {
            if (Build.VERSION.SDK_INT >= 27) {
                retriever.getScaledFrameAtTime(us, option, FRAME_EDGE, FRAME_EDGE)
            } else {
                retriever.getFrameAtTime(us, option)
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

    /** Body fat and muscles from the front frames. */
    private class FrontRead(val bodyFat: Double?, val muscles: List<MuscleRead>, val arms: List<Pair<List<Double>, Int>>, val hidden: Set<MuscleGroup>)

    /** Back width from the pose that shows it most, or that clothing covered it. */
    private class BackRead(val scores: Map<MuscleGroup, Double>, val covered: Boolean)

    /**
     * Body fat and every muscle from several front frames, not one: the median and the average
     * are steadier than any single frame. While the later poses are held there is time for all
     * of them; once the user waits, reading stops when the frames agree. Men only: the wordings
     * were written for men's physiques.
     */
    private suspend fun readFront(shots: List<Shot>): FrontRead? {
        val lead = shots.firstOrNull() ?: return null
        if (profile?.sex != Sex.MALE) return null
        val hidden = mutableSetOf<MuscleGroup>()
        // A sleeve is not an arm: groups mostly under clothing are not scored.
        detector.look(lead.photo)?.let { hidden += PhysiqueAnalysis.hiddenGroups(it.visibility, it.visibility.keys) - MuscleGroup.V_TAPER }
        val percents = mutableListOf<Double>()
        val muscles = mutableListOf<MuscleRead>()
        val arms = mutableListOf<Pair<List<Double>, Int>>()
        for ((i, shot) in shots.withIndex()) {
            val geometry = LiveRead.geometry(shot.joints)
            if (!waiting || !VideoCheck.percentsAgree(percents)) {
                val belly = geometry?.let { PhysiqueRegions.regions(it, shot.photo.width.toDouble() / shot.photo.height)[MuscleGroup.ABS] }
                clip.read(shot.photo, geometry?.let(AppearanceEstimator::region), belly = belly)?.percent?.let { percents += it }
            }
            val enough = waiting && (MuscleFusion.agree(muscles) || muscles.size >= MUSCLE_FRAMES)
            if (geometry == null || enough || i >= MOST_MUSCLE_FRAMES) continue
            val regions = PhysiqueRegions.regions(geometry, shot.photo.width.toDouble() / shot.photo.height) - MuscleGroup.V_TAPER - hidden
            val sides = mutableMapOf<MuscleGroup, List<Double>>()
            val read = clip.readMuscles(shot.photo, regions, perCrop = sides)
            arms += sides[MuscleGroup.ARMS].orEmpty() to MUSCLE_LOOKS
            muscles += MuscleRead(read, MUSCLE_LOOKS)
        }
        return FrontRead(VideoCheck.median(percents), muscles, arms, hidden)
    }

    /** Back width from the back lat spread, where it shows most. */
    private suspend fun readBack(known: CheckHarvest): BackRead? {
        if (profile?.sex != Sex.MALE) return null
        val shot = listOf(VideoCheck.Step.BACK_LAT_SPREAD, VideoCheck.Step.BACK).firstNotNullOfOrNull(known::shot) ?: return null
        val geometry = LiveRead.geometry(shot.joints) ?: return null
        val covered = detector.look(shot.photo)?.visibility?.get(MuscleGroup.V_TAPER)?.let { it < PhysiqueAnalysis.MIN_VISIBLE } ?: false
        if (covered) return BackRead(emptyMap(), true)
        val width = PhysiqueRegions.regions(geometry, shot.photo.width.toDouble() / shot.photo.height).filterKeys { it == MuscleGroup.V_TAPER }
        return BackRead(clip.readMuscles(shot.photo, width), false)
    }

    /** The front camera as it stood, for frames [height] pixels tall. */
    private fun camera(height: Int): TurnCamera {
        val focal = DepthProbe.focalPx(context, CameraCharacteristics.LENS_FACING_FRONT, height)?.takeIf { it / height in 0.5..1.4 }
        return TurnCamera(focal ?: TurnCamera.typical(height).focalPx, height, (tilt ?: 0.0).coerceIn(-25.0, 25.0))
    }

    private fun analyse() {
        val s = _state.value
        val photos = s.photos
        val known = harvest
        val posesHit = known.posesHit()
        viewModelScope.launch(unread()) {
            val p = profile ?: profileDao.get()?.let { Profile(it.heightCm, it.birthYear, Sex.valueOf(it.sex)) }
            if (p == null || photos[VideoCheck.Step.FRONT] == null) {
                _state.value = _state.value.copy(stage = CheckStage.FAILED, failure = "Your front pose was not clear in the video. Try again, head to feet in view and in good light.")
                return@launch
            }
            // A video filmed close up, or held in the hand, shows a face and a ceiling: there is
            // nothing to judge, and a card full of zeros would only mislead. Ask for a real one.
            if (known.shot(VideoCheck.Step.FRONT)?.full != true || posesHit < MIN_POSES) {
                _state.value = _state.value.copy(
                    stage = CheckStage.FAILED,
                    failure = "I could not see your whole body. Prop your phone up at waist height with the back " +
                        "camera, step back until your head and feet are in view, then try again.",
                )
                return@launch
            }
            mark(1)

            // Girths from every angle the body passed through on the way round the poses.
            val c = withContext(Dispatchers.Default) { known.girths(p.heightCm, p.sex == Sex.FEMALE, ::camera) }
            mark(2)

            if (profile == null) profile = p
            val front = frontRead?.await() ?: withContext(Dispatchers.Default) { readFront(known.frontShots()) }
            val back = backRead?.await() ?: withContext(Dispatchers.Default) { readBack(known) }
            val visual = front?.bodyFat
            val hidden = front?.hidden.orEmpty() + if (back?.covered == true) setOf(MuscleGroup.V_TAPER) else emptySet()
            val scores = MuscleFusion.combine(front?.muscles.orEmpty()).mapValues { it.value.value } + back?.scores.orEmpty()
            mark(3)

            // Shoulders and hips from every frame that held the front pose, and against the
            // true level: a phone that slopes two degrees would tilt them two degrees.
            val photo = photos.getValue(VideoCheck.Step.FRONT)
            val frontAspect = photo.width.toDouble() / photo.height
            val turned = slope?.let { (x, y) -> SteadyJoints.sceneTurn(x, y, front = true, mirrored = false) } ?: 0.0
            val posture = known.joints(VideoCheck.Step.FRONT)
                ?.let { LiveRead.geometry(SteadyJoints.level(it, turned, frontAspect)) }
                ?.let { PostureAnalysis.analyse(it, aspect = frontAspect) }.orEmpty()
            val armPair = MuscleFusion.sides(front?.arms.orEmpty())
            val symmetry = listOfNotNull(
                armPair?.let { (l, r) -> MuscleBalanceAnalysis.pair(MuscleGroup.ARMS, l, r) },
            )
            val marks = known.marks()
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
                // Only when the live camera watched the routine; a few frames of video say little about stillness.
                held = marks.takeIf { it.size * 2 >= VideoCheck.steps.size }?.let { PoseHarvest.presentation(it, VideoCheck.steps.size) },
            )
            // The camera has closed the file long before this on most phones.
            withTimeoutOrNull(FINALIZE_WAIT_MS) { finalized.await() }
            val before = withContext(Dispatchers.IO) { runCatching { store.list().maxByOrNull { it.recordedAt } }.getOrNull() }
            // A lab result moves every later reading at once: that is not the body changing.
            val sameScale = before?.calibrated == (estimate?.calibrated == true)
            val changes = before?.let {
                CheckChanges.between(estimate?.percent, it.bodyFat.takeIf { sameScale }, scores, it.scores)
            }.orEmpty()
            val id = s.recordId ?: store.newId()
            val record = VideoCheckRecord(
                id = id,
                recordedAt = System.currentTimeMillis(),
                durationMs = _state.value.elapsedMs,
                hasVideo = store.video(id) != null,
                marks = marks,
                changes = changes,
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
            _state.value = _state.value.copy(stage = CheckStage.REPORT, estimate = estimate, report = report, posture = posture, judges = judges, marks = marks, changes = changes)
        }
    }

    fun save() {
        val p = pending ?: return
        pending = null
        // Marked first, so a Back pressed during the writes does not discard the folder.
        _state.value = _state.value.copy(saving = true)
        // Finishes even if the screen is left meanwhile, so no half-written check remains.
        val failed = com.squeeze.app.data.CrashNote.guard(context, "A video check could not be saved") {
            pending = p
            _state.value = _state.value.copy(saving = false)
        }
        viewModelScope.launch(kotlinx.coroutines.NonCancellable + failed) {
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
            com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.CHECK_IN_SAVED, "method" to "video")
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
        lean.stop()
        clip.gentle = false
    }

    private companion object {
        /** How long to wait for the camera to finish writing the video. */
        const val FINALIZE_WAIT_MS = 8_000L

        /** The longer edge of a frame read from the video. */
        const val FRAME_EDGE = 1280

        /** Moments read from the video for a pose the live camera saw well in small frames. */
        const val FRONT_MOMENTS = 5
        const val POSE_MOMENTS = 2

        /** Live frames of a turn that make reading it again from the video pointless. */
        const val SEEN_TURN = 12

        /** A frame this long on its longer edge is as good a photo as one from the video. */
        const val PHOTO_EDGE = 1000

        /** Time a pose is given past its own when it has not been seen well yet. */
        const val EXTRA_MS = 3_000L
        const val HOLD_CUE = "Hold it"

        /** Live frames before the speed is judged, how many judge it, and what is too slow. */
        const val WARM_FRAMES = 3
        const val TIMED_FRAMES = 6
        const val SLOW_FRAME_NANOS = 260_000_000L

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
        const val MOST_MUSCLE_FRAMES = 5

        /** Framings of each group read on every one of them. */
        const val MUSCLE_LOOKS = 4
    }
}
