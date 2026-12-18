package com.squeeze.app.ui.components

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.form.Joint
import com.squeeze.core.physique.PoseFit
import com.squeeze.core.physique.PoseLock
import com.squeeze.core.physique.VideoCheck
import kotlin.math.max
import kotlin.math.roundToInt

/** The colours of the pose guide. */
object PoseGuideColors {
    val Blue = Color(0xFF36A0FF)
    val Amber = Color(0xFFF5A524)
    val Green = Color(0xFF4ADE80)
    val Gold = Color(0xFFF5C55E)

    /** Blue under 60, amber to 84, green from 85. */
    fun forPercent(percent: Int): Color = when (PoseFit.band(percent)) {
        PoseFit.Band.MATCHED -> Green
        PoseFit.Band.CLOSE -> Amber
        PoseFit.Band.FAR -> Blue
    }
}

/**
 * The live state of one pose being copied: the latest match, the hold that locks it in, and
 * the one nudge on show. Fed by [PoseGuideOverlay] on every new set of joints; screens read
 * it for their own panels ([PoseMatchRing], [nudgeText]).
 *
 * One state per pose: [rememberPoseGuideState] makes a new one when its key changes.
 */
@Stable
class PoseGuideState internal constructor(holdMs: Long) {
    private val lock = PoseLock(holdMs)

    /** The latest comparison. */
    var fit by mutableStateOf(PoseFit.Fit.NONE)
        private set

    /** 0 to 1, how much of the hold is done. */
    var holdProgress by mutableFloatStateOf(0f)
        private set

    /** Seconds left on the hold: 3, 2, 1. */
    var secondsLeft by mutableIntStateOf(((holdMs + 999) / 1000).toInt())
        private set

    /** Whether the hold is counting. */
    var holding by mutableStateOf(false)
        private set

    /** Whether the pose is locked in. */
    var locked by mutableStateOf(false)
        private set

    /** Rises by one each time a pose locks, for effects keyed on it. */
    var lockCount by mutableIntStateOf(0)
        private set

    /** Whether there is anything to match against: the coach's joints and a live camera. */
    var active by mutableStateOf(false)
        private set

    /** The last joints that showed a body, for the glows when a frame comes back empty. */
    var lastJoints by mutableStateOf<Map<Int, Joint>>(emptyMap())
        private set

    /** The screen shows a mirror image (the front camera): sides in nudges are swapped. */
    var mirrored by mutableStateOf(false)
        internal set

    private var nudge by mutableStateOf<PoseFit.Nudge?>(null)
    private var candidate: PoseFit.Nudge? = null
    private var candidateSince = 0L

    /** Called once, on the update that locks the pose in. */
    internal var onLocked: () -> Unit = {}

    val percent: Int get() = fit.percent

    /** Matched now, or already locked in. */
    val matched: Boolean get() = locked || (active && fit.matched)

    /** The one short line for the user right now, or null. */
    val nudgeText: String?
        get() = when {
            !active -> null
            locked -> null
            holding -> "Hold it there"
            else -> nudge?.text(mirrored)
        }

    /**
     * Compares [user] with [target] and moves the hold on.
     *
     * @param user joints as the screen shows them (see [PoseGuideOverlay])
     * @param userAspect the user's frame, width over height
     */
    fun update(user: Map<Int, Joint>, userAspect: Double, target: PoseTarget?, nowMs: Long = SystemClock.uptimeMillis()) {
        val t = target?.takeIf { it.joints.isNotEmpty() }
        active = t != null
        if (user.isNotEmpty()) lastJoints = user
        if (t == null) {
            fit = PoseFit.Fit.NONE
            return
        }
        val f = PoseFit.compare(user, userAspect, t.joints, t.aspect)
        fit = f
        val justLocked = lock.update(f.percent, nowMs)
        holdProgress = lock.progress(nowMs).toFloat()
        secondsLeft = lock.secondsLeft(nowMs)
        holding = lock.holding
        // A nudge changes only once the new one has stood for a moment, so it does not flicker.
        val next = f.nudge
        if (next != candidate) {
            candidate = next
            candidateSince = nowMs
        }
        if (nudge == null || nowMs - candidateSince >= NUDGE_SETTLE_MS) nudge = candidate
        if (justLocked) {
            locked = true
            holding = false
            lockCount++
            onLocked()
        }
    }

    /** Starts the pose again: not matched, not locked. */
    fun reset() {
        lock.reset()
        fit = PoseFit.Fit.NONE
        holdProgress = 0f
        holding = false
        locked = false
        nudge = null
        candidate = null
    }

    private companion object {
        const val NUDGE_SETTLE_MS = 700L
    }
}

/**
 * A [PoseGuideState] for one pose; a new one each time [key] changes (the step, the photo).
 * [onLocked] runs once when the pose locks in.
 */
@Composable
fun rememberPoseGuideState(
    key: Any?,
    holdMs: Long = VideoCheck.Hold.HOLD_MS,
    onLocked: () -> Unit = {},
): PoseGuideState {
    val state = remember(key) { PoseGuideState(holdMs) }
    SideEffect { state.onLocked = onLocked }
    return state
}

/** Where a picture of [aspect] (width over height) lands in [box] when cropped to fill it. */
internal class CropMap(val left: Float, val top: Float, val width: Float, val height: Float) {
    fun at(x: Double, y: Double) = Offset(left + x.toFloat() * width, top + y.toFloat() * height)
    fun at(j: Joint) = at(j.x, j.y)
}

internal fun cropMap(box: Size, aspect: Float, alignment: Alignment, direction: LayoutDirection): CropMap {
    val a = if (aspect > 0f) aspect else 9f / 16f
    // ContentScale.Crop: the larger of the two scales, so the picture covers the box.
    val scale = max(box.width / a, box.height)
    val w = a * scale
    val h = scale
    val offset = alignment.align(
        IntSize(w.roundToInt(), h.roundToInt()),
        IntSize(box.width.roundToInt(), box.height.roundToInt()),
        direction,
    )
    return CropMap(offset.x.toFloat(), offset.y.toFloat(), w, h)
}

/**
 * The pose guide, drawn over a full screen camera preview:
 *
 * 1. the coach's [photo] filling the screen (cropped like the preview) at 40%, fading to 12%
 *    once the user matches it;
 * 2. pulsing dashed rings on the coach's wrists, elbows, shoulders, hips, knees and ankles,
 *    each turning solid green when the user's joint is in place;
 * 3. the user's own outline, blue, each bone green once both its ends are in place;
 * 4. (the match and nudge are read from [state] by the screen's own panel);
 * 5. at the lock, a green flash, a "Locked in" pill, a click and a buzz;
 * 6. after the lock, soft gold glows on [muscles], placed from the user's joints.
 *
 * With [live] false (no live camera frames on this phone) only the photo is drawn, at 40%.
 * Reduced motion (animations off on the phone) stills the pulses and drops the flash.
 *
 * @param targets the coach's joints in [photo], from [rememberPoseTarget]; null draws no rings
 * @param userJoints the user's joints in the camera frame as the screen shows it: for the
 *   front camera, read from the mirrored frame (or passed through [PoseFit.mirrored])
 * @param mirrored whether the screen shows a mirror image, so nudges name the user's own side
 * @param frameAspect the camera frame's width over height, upright
 * @param photoAlignment where the crop keeps the photo; match the preview (centre for
 *   PreviewView FILL_CENTER)
 * @param pillTop how far below the status bar the "Locked in" pill sits
 * @param sound whether the lock clicks (gym sounds still follow the user's settings)
 */
@Composable
fun PoseGuideOverlay(
    @DrawableRes photo: Int,
    targets: PoseTarget?,
    userJoints: Map<Int, Joint>,
    state: PoseGuideState,
    mirrored: Boolean,
    modifier: Modifier = Modifier,
    frameAspect: Float = 9f / 16f,
    live: Boolean = true,
    muscles: Set<PoseFit.Muscle> = emptySet(),
    photoAlignment: Alignment = Alignment.Center,
    pillTop: Dp = 140.dp,
    sound: Boolean = true,
) {
    val context = LocalContext.current
    val direction = LocalLayoutDirection.current
    val reduce = rememberReduceMotion()
    val haptics = rememberHaptics()
    val target = targets?.takeIf { it.photo == photo && it.joints.isNotEmpty() }

    SideEffect { state.mirrored = mirrored }
    LaunchedEffect(userJoints, target, live) {
        if (live) state.update(userJoints, frameAspect.toDouble(), target)
    }
    LaunchedEffect(state, state.lockCount) {
        if (state.lockCount == 0) return@LaunchedEffect
        if (sound) GymSounds.play(context, GymSound.SHUTTER)
        haptics.confirm()
    }

    val photoAlpha by animateFloatAsState(
        targetValue = if (live && state.matched) MATCHED_ALPHA else PHOTO_ALPHA,
        animationSpec = tween(if (reduce) 0 else 500),
        label = "photoAlpha",
    )
    // Read only while drawing, so the pulse redraws the canvas without recomposing.
    val pulseState: State<Float>? = if (reduce) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "poseGuide")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
            label = "pulse",
        )
    }
    val flash = remember(state) { Animatable(0f) }
    LaunchedEffect(state, state.lockCount) {
        if (state.lockCount == 0 || reduce) return@LaunchedEffect
        flash.snapTo(0.42f)
        flash.animateTo(0f, tween(700))
    }

    Box(modifier.fillMaxSize()) {
        Image(
            painterResource(photo),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = photoAlignment,
            alpha = photoAlpha,
            modifier = Modifier.fillMaxSize(),
        )
        if (live) {
            val fit = state.fit
            val locked = state.locked
            val shown = userJoints.ifEmpty { if (locked) state.lastJoints else emptyMap() }
            Canvas(Modifier.fillMaxSize()) {
                val pulse = pulseState?.value ?: 0.5f
                val user = cropMap(size, frameAspect, Alignment.Center, direction)

                // 6. Muscle glow, under the outline.
                if (locked && muscles.isNotEmpty()) {
                    val glowAlpha = 0.32f + 0.28f * pulse
                    PoseFit.glows(muscles, shown, frameAspect.toDouble()).forEach { g ->
                        val c = user.at(g.x, g.y)
                        val r = (g.radius * user.height).toFloat().coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to PoseGuideColors.Gold.copy(alpha = glowAlpha),
                                0.55f to PoseGuideColors.Gold.copy(alpha = glowAlpha * 0.4f),
                                1f to Color.Transparent,
                                center = c,
                                radius = r,
                            ),
                            radius = r,
                            center = c,
                        )
                    }
                }

                // 2. The coach's joints.
                if (target != null) {
                    val photoMap = cropMap(size, target.aspect.toFloat(), photoAlignment, direction)
                    val base = 13.dp.toPx()
                    val dash = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()), 0f)
                    PoseFit.TARGETS.forEach { i ->
                        val j = target.joints[i] ?: return@forEach
                        if (j.visibility < PoseFit.TARGET_VISIBILITY) return@forEach
                        val c = photoMap.at(j)
                        if (i in fit.inPlace) {
                            drawCircle(PoseGuideColors.Green.copy(alpha = 0.22f), base, c)
                            drawCircle(PoseGuideColors.Green, base, c, style = Stroke(width = 3.dp.toPx()))
                        } else {
                            val r = base + 4.dp.toPx() * pulse
                            drawCircle(
                                Color.White.copy(alpha = 0.55f + 0.35f * pulse),
                                r,
                                c,
                                style = Stroke(width = 2.5.dp.toPx(), pathEffect = dash),
                            )
                        }
                    }
                }

                // 3. The user's outline.
                val stroke = 5.dp.toPx()
                fun seen(j: Joint?) = j != null && j.visibility >= OUTLINE_VISIBILITY
                PoseFit.BONES.forEach { (a, b) ->
                    val ja = shown[a]
                    val jb = shown[b]
                    if (!seen(ja) || !seen(jb)) return@forEach
                    val good = a in fit.inPlace && b in fit.inPlace
                    drawLine(
                        if (good) PoseGuideColors.Green else PoseGuideColors.Blue,
                        user.at(ja!!),
                        user.at(jb!!),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
                PoseFit.TARGETS.forEach { i ->
                    val j = shown[i]
                    if (seen(j)) drawCircle(Color.White, 4.dp.toPx(), user.at(j!!))
                }

                // 5. The flash at the lock.
                if (flash.value > 0f) drawRect(PoseGuideColors.Green.copy(alpha = flash.value))
            }

            AnimatedVisibility(
                visible = locked,
                enter = if (reduce) EnterTransition.None else fadeIn(tween(250)) + scaleIn(tween(250), initialScale = 0.8f),
                exit = if (reduce) ExitTransition.None else fadeOut(tween(200)),
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = pillTop),
            ) {
                Text(
                    "Locked in",
                    color = Color(0xFF052E16),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(PoseGuideColors.Green)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

/**
 * The match ring for a screen's panel: the match percent in its colour, then while the pose is
 * held a green ring that fills over the hold with 3, 2, 1, and a tick once locked in.
 */
@Composable
fun PoseMatchRing(state: PoseGuideState, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val reduce = rememberReduceMotion()
    val shownPercent by animateFloatAsState(
        targetValue = state.percent.toFloat(),
        animationSpec = tween(if (reduce) 0 else 160),
        label = "matchPercent",
    )
    val hold by animateFloatAsState(
        targetValue = state.holdProgress,
        animationSpec = tween(if (reduce) 0 else 110, easing = LinearEasing),
        label = "holdProgress",
    )
    val colour = if (state.locked) PoseGuideColors.Green else PoseGuideColors.forPercent(state.percent)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 5.dp.toPx()
            val inset = w / 2
            val arcSize = Size(this.size.width - w, this.size.height - w)
            val topLeft = Offset(inset, inset)
            drawArc(Color.White.copy(alpha = 0.12f), -90f, 360f, false, topLeft, arcSize, style = Stroke(w))
            val sweep = when {
                state.locked -> 360f
                state.holding -> 360f * hold
                else -> 360f * (shownPercent / 100f)
            }
            drawArc(colour, -90f, sweep, false, topLeft, arcSize, style = Stroke(w, cap = StrokeCap.Round))
        }
        val label = when {
            state.locked -> "✓"
            state.holding -> "${state.secondsLeft}"
            else -> "${state.percent}%"
        }
        androidx.compose.material3.Text(
            label,
            color = if (state.holding || state.locked) PoseGuideColors.Green else Color.White,
            fontSize = if (state.holding || state.locked) 17.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

private const val PHOTO_ALPHA = 0.40f
private const val MATCHED_ALPHA = 0.12f

/** Joints this clear are drawn in the user's outline. */
private const val OUTLINE_VISIBILITY = 0.5
