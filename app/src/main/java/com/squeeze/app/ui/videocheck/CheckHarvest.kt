package com.squeeze.app.ui.videocheck

import android.graphics.Bitmap
import com.squeeze.app.scan.TurnFrameReader
import com.squeeze.core.form.Joint
import com.squeeze.core.model.Circumferences
import com.squeeze.core.physique.HeldFrame
import com.squeeze.core.physique.PoseHarvest
import com.squeeze.core.physique.PoseMark
import com.squeeze.core.physique.PoseMatcher
import com.squeeze.core.physique.VideoCheck
import com.squeeze.core.scan.FrameQuality
import com.squeeze.core.scan.PlausibleRanges
import com.squeeze.core.scan.ScanSite
import com.squeeze.core.scan.TurnCamera
import com.squeeze.core.scan.TurnScan
import com.squeeze.core.scan.TurnSolver
import com.squeeze.core.scan.TurnView

/** One kept frame of a pose, with its own joints: a crop cut by another frame's lands beside the muscle. */
internal class Shot(val photo: Bitmap, val joints: Map<Int, Joint>, val ms: Long, val blur: Double, val ok: Boolean, val full: Boolean)

/**
 * Everything a video check knows so far, from whichever frames it is given: the live camera's as
 * they come, and afterwards the video's for the poses the live camera did not see well.
 *
 * Frames arrive on the camera's thread and are asked about on others, so every call takes the lock.
 */
internal class CheckHarvest {

    private class Best(val shot: Shot, val score: Double)

    private val held = PoseHarvest()
    private val best = mutableMapOf<VideoCheck.Step, Best>()

    /** The sharpest front frames, each a photo of its own. */
    private val fronts = mutableListOf<Shot>()

    /** Outlines of the quarter turns, by the height of the frames they came from: live frames and video frames can differ. */
    private val views = mutableMapOf<Int, MutableList<TurnView>>()
    private val clean = mutableListOf<TurnScan.Frame>()
    private val all = mutableListOf<TurnScan.Frame>()

    /** Live frames seen of each pose, and the poses whose photos are being read and must stay as they are. */
    private val watched = mutableMapOf<VideoCheck.Step, Int>()
    private val settled = mutableSetOf<VideoCheck.Step>()
    private var liveOver = false

    /** [step]'s photos are about to be read: a frame still on its way no longer replaces them. */
    @Synchronized
    fun settle(step: VideoCheck.Step) {
        settled += step
    }

    /** The recording is over: a live frame still on its way comes too late. */
    @Synchronized
    fun endLive() {
        liveOver = true
    }

    /**
     * Takes [frame] over: it is kept as a photo, or recycled.
     *
     * @param from when the pose was called and [length] how long it is held, in video time
     * @param sharp the frame is as good as the video's own, so it may be the pose's photo
     * @param blur 0 sharp to 1
     * @param live from the camera during the recording, not from the video after it
     */
    @Synchronized
    fun add(step: VideoCheck.Step, from: Long, length: Long, ms: Long, frame: Bitmap, read: TurnFrameReader.Read, blur: Double?, sharp: Boolean, live: Boolean) {
        val pose = step.pose
        if (pose == null || step in settled || (live && liveOver)) {
            frame.recycle()
            return
        }
        if (live) watched[step] = (watched[step] ?: 0) + 1
        val match = PoseMatcher.match(pose, read.joints)
        // A pose the live camera watched is judged on that alone; a few frames of video would jumble its order.
        if (live || step !in watched) held.add(step, HeldFrame(ms, match.ok, read.fullBody, blur, read.joints, match.cue))
        // Fists on the waist hide it: the lat spreads measure nothing.
        if (step != VideoCheck.Step.FRONT_LAT_SPREAD && step != VideoCheck.Step.BACK_LAT_SPREAD) {
            read.frame?.let {
                all += it
                if (!read.armInWaist) clean += it
            }
        }
        if (step in TURNING) read.view?.let { views.getOrPut(frame.height) { mutableListOf() } += it }
        if (!sharp || read.joints.isEmpty()) {
            frame.recycle()
            return
        }

        // The pose is held in the second half of its time; the first is the turn into it.
        val mid = from + length * 0.65
        val score = (if (match.ok) 2.0 else 0.0) + (if (read.fullBody) 1.0 else 0.0) -
            kotlin.math.abs(ms - mid) / (length + 1) - FrameQuality.penalty(blur)
        val shot = Shot(frame, read.joints, ms, blur ?: FrameQuality.SHARP, match.ok, read.fullBody)
        val top = best[step]
        val wins = top == null || score > top.score
        if (wins) best[step] = Best(shot, score)
        if (step == VideoCheck.Step.FRONT) {
            // Every front frame that is kept anywhere stays whole; the rest go.
            if (shot.ok && shot.full) {
                fronts += shot
                if (fronts.size > FRONT_FRAMES) {
                    val worst = fronts.maxBy { it.blur }
                    fronts -= worst
                    if (best[step]?.shot !== worst) worst.photo.recycle()
                }
            } else if (!wins) {
                frame.recycle()
            }
            if (wins && top != null && top.shot !in fronts) top.shot.photo.recycle()
        } else if (wins) {
            top?.shot?.photo?.recycle()
        } else {
            frame.recycle()
        }
    }

    /** Seen well, and with a photo as good as the video's: nothing more is needed. */
    @Synchronized
    fun ready(step: VideoCheck.Step): Boolean = held.covered(step) && best[step]?.shot?.let { it.ok && it.full } == true

    @Synchronized
    fun covered(step: VideoCheck.Step): Boolean = held.covered(step)

    @Synchronized
    fun coveredSteps(): Set<VideoCheck.Step> = VideoCheck.steps.filter { held.covered(it) }.toSet()

    @Synchronized
    fun moments(step: VideoCheck.Step, n: Int): List<Long> = held.moments(step, n)

    /** Frames of [step] looked at so far, and whether anyone was in them. */
    @Synchronized
    fun looked(step: VideoCheck.Step): Int = held.of(step).size

    @Synchronized
    fun someone(step: VideoCheck.Step): Boolean = step in best || held.of(step).any { it.joints.isNotEmpty() }

    /** What the pose still needs, from the last frame that missed it. */
    @Synchronized
    fun cue(step: VideoCheck.Step): String? = held.of(step).lastOrNull { !it.ok }?.cue

    @Synchronized
    fun shot(step: VideoCheck.Step): Shot? = best[step]?.shot

    @Synchronized
    fun photos(): Map<VideoCheck.Step, Bitmap> = best.mapValues { it.value.shot.photo }

    /** The front frames to judge the body on: the pose's best first, then the sharpest. */
    @Synchronized
    fun frontShots(): List<Shot> {
        val lead = best[VideoCheck.Step.FRONT]?.shot ?: return emptyList()
        return listOf(lead) + fronts.filter { it !== lead }.sortedBy { it.blur }
    }

    /** The joints of the pose over all the frames that held it. */
    @Synchronized
    fun joints(step: VideoCheck.Step): Map<Int, Joint>? = held.joints(step) ?: best[step]?.shot?.joints

    @Synchronized
    fun posesHit(): Int = VideoCheck.steps.count { held.covered(it) || best[it]?.shot?.ok == true }

    /** How each pose was held. Only the live camera sees enough of a pose to say; a few frames of video do not. */
    @Synchronized
    fun marks(): List<PoseMark> = VideoCheck.steps.filter { (watched[it] ?: 0) >= WATCHED }.mapNotNull(held::mark)

    /**
     * Neck, waist and hips. The whole turn is solved at once when it was seen well enough, and
     * what that cannot tell comes from the frame by frame measurement: first from the frames
     * whose arms hang clear of the waist, then from all of them.
     */
    fun girths(heightCm: Double, female: Boolean, camera: (Int) -> TurnCamera): Circumferences {
        val (turn, free, every) = synchronized(this) { Triple(views.mapValues { it.value.toList() }, clean.toList(), all.toList()) }
        val solved = turn.entries.sortedByDescending { it.value.size }.firstNotNullOfOrNull { (h, v) ->
            runCatching { TurnSolver.solve(TurnSolver.thin(v), camera(h), heightCm, female) }.getOrNull()
                ?.takeIf { it.turned >= HALF_TURN && it.marginCm <= MOST_MARGIN_CM }
        }
        val steps = listOf(free, every).map { f -> lazy(LazyThreadSafetyMode.NONE) { TurnScan.read(f) } }
        fun cm(level: TurnScan.Level, site: ScanSite): Double? {
            fun real(v: Double?) = v?.takeIf { PlausibleRanges.isPlausibleForHeight(site, it, heightCm) }
            return real(solved?.sections?.get(level)?.girthCm)
                ?: steps.firstNotNullOfOrNull { real(it.value?.girths?.get(level)?.centimetres) }
        }
        return Circumferences(
            neckCm = cm(TurnScan.Level.NECK, ScanSite.NECK),
            waistCm = cm(TurnScan.Level.WAIST, ScanSite.WAIST),
            hipCm = cm(TurnScan.Level.HIP, ScanSite.HIP),
        )
    }

    private companion object {
        /** The steps the body turns all the way round in; the front double biceps closes the circle. */
        val TURNING = setOf(VideoCheck.Step.FRONT, VideoCheck.Step.RIGHT, VideoCheck.Step.BACK, VideoCheck.Step.LEFT, VideoCheck.Step.FRONT_DOUBLE_BICEPS)

        /** Front frames kept for body fat and the muscles. */
        const val FRONT_FRAMES = 5
        const val WATCHED = 8
        const val HALF_TURN = 160.0
        const val MOST_MARGIN_CM = 3.0
    }
}
