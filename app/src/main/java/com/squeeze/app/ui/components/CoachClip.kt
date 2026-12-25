package com.squeeze.app.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.squeeze.app.R
import com.squeeze.core.physique.PhysiquePose
import com.squeeze.core.physique.VideoCheck

/**
 * A coach clip, silent and looping, cropped to fill its box.
 *
 * The coach shows each pose and move rather than a still picture. Plain MediaPlayer on a
 * TextureView, like the landing video, so the app needs no video library and the box can be
 * clipped to any shape. A poster still shows until the first frame is ready, and stays if the
 * clip cannot play. Paused with the app and whenever it is scrolled out of sight, released with
 * the composable.
 */
/** True when the user is a woman: the presenting coach is then the female coach. */
val LocalFemaleCoach = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The female coach where the coach presents rather than demonstrates a pose. The pose and
 * turn demonstrations keep their own clips until female versions of them exist.
 */
private fun femaleClip(@RawRes clip: Int): Int? = when (clip) {
    R.raw.coach_welcome, R.raw.coach_pose_front_flexed -> R.raw.coach_f_welcome
    else -> null
}

@Composable
fun CoachClip(@RawRes clip: Int, modifier: Modifier = Modifier, @DrawableRes poster: Int? = null, loop: Boolean = true) {
    val swapped = if (LocalFemaleCoach.current) femaleClip(clip) else null
    if (swapped != null) {
        CoachClipFor(swapped, modifier, R.drawable.coachf_front, loop)
    } else {
        CoachClipFor(clip, modifier, poster, loop)
    }
}

@Composable
private fun CoachClipFor(@RawRes clip: Int, modifier: Modifier, @DrawableRes poster: Int?, loop: Boolean) {
    key(clip) {
        var visible by remember { mutableStateOf(true) }
        Box(
            // Clipped: the video is scaled to fill, and a TextureView draws past its box
            // otherwise, behind whatever sits below the clip.
            modifier.clipToBounds().onGloballyPositioned { coords ->
                val shown = coords.boundsInWindow()
                visible = shown.width > 1f && shown.height > 1f
            },
        ) {
            var playing by remember { mutableStateOf(false) }
            ClipPlayer(clip, Modifier.fillMaxSize(), visible, loop) { playing = true }
            if (!playing && poster != null) {
                Image(painterResource(poster), contentDescription = null, contentScale = ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, -0.76f), modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun ClipPlayer(@RawRes clip: Int, modifier: Modifier, visible: Boolean, loop: Boolean, onFirstFrame: () -> Unit) {
    val context = LocalContext.current
    val player = remember {
        runCatching {
            MediaPlayer().apply {
                context.resources.openRawResourceFd(clip).use { fd -> setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
                isLooping = loop
                setVolume(0f, 0f)
            }
        }.getOrNull()
    }
    var prepared by remember { mutableStateOf(false) }
    // A clip that plays once rests on its last frame, and does not start again on its own.
    var ended by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(true) }
    // The one Surface the player draws on, replaced (and the old one released) whenever the
    // view is attached again, and the player prepared only once across those re-attaches.
    val surfaceHolder = remember { arrayOfNulls<Surface>(1) }
    val prepareStarted = remember { booleanArrayOf(false) }

    // Plays only while the app is in front and the clip is on screen.
    androidx.compose.runtime.LaunchedEffect(prepared, visible, resumed) {
        if (!prepared || player == null) return@LaunchedEffect
        runCatching {
            if (visible && resumed) {
                if (!player.isPlaying && !ended) player.start()
            } else if (player.isPlaying) {
                player.pause()
            }
            Unit
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> resumed = false
                    Lifecycle.Event.ON_RESUME -> resumed = true
                    else -> Unit
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            runCatching { player?.stop() }
            runCatching { player?.release() }
            surfaceHolder[0]?.release()
            surfaceHolder[0] = null
        }
    }

    if (player == null) return
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        runCatching {
                            val surface = Surface(texture)
                            player.setSurface(surface)
                            surfaceHolder[0]?.release()
                            surfaceHolder[0] = surface
                            if (prepareStarted[0]) return@runCatching
                            prepareStarted[0] = true
                            player.setOnPreparedListener {
                                prepared = true
                                cover(this@apply, it.videoWidth, it.videoHeight)
                                it.start()
                            }
                            player.setOnCompletionListener { ended = !loop }
                            player.setOnInfoListener { _, what, _ ->
                                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) onFirstFrame()
                                false
                            }
                            player.prepareAsync()
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                        if (prepared) cover(this@apply, player.videoWidth, player.videoHeight)
                    }

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        runCatching { player.setSurface(null) }
                        surfaceHolder[0]?.release()
                        surfaceHolder[0] = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
    )
}

/** Where the crop pivots vertically: 0 keeps the very top, 0.5 the middle. */
private const val FACE_PIVOT = 0.12f

/** Scales the video to fill the view, cropping sideways evenly and from the bottom first. */
private fun cover(view: TextureView, videoWidth: Int, videoHeight: Int) {
    val w = view.width.toFloat()
    val h = view.height.toFloat()
    if (w == 0f || h == 0f || videoWidth == 0 || videoHeight == 0) return
    val scale = maxOf(w / videoWidth, h / videoHeight)
    val m = Matrix()
    // When the clip is taller than its box, keep the top in view: the coach's face matters
    // more than his feet. Sideways crops stay centred.
    m.setScale(videoWidth * scale / w, videoHeight * scale / h, w / 2, h * FACE_PIVOT)
    view.setTransform(m)
}

/** The clip and still for each physique check pose. */
fun PhysiquePose.coachClip(): Int = when (this) {
    PhysiquePose.FRONT -> R.raw.coach_pose_front
    PhysiquePose.QUARTER -> R.raw.coach_pose_quarter
    PhysiquePose.SIDE -> R.raw.coach_pose_side
    PhysiquePose.BACK -> R.raw.coach_pose_back_flexed
}

@DrawableRes
fun PhysiquePose.coachPoster(): Int = when (this) {
    PhysiquePose.FRONT -> R.drawable.coach2_front
    PhysiquePose.QUARTER -> R.drawable.coach2_quarter
    PhysiquePose.SIDE -> R.drawable.coach2_side
    PhysiquePose.BACK -> R.drawable.coach2_back
}

/** The clip for each step of the coached video check. */
fun VideoCheck.Step.coachClip(): Int = when (this) {
    VideoCheck.Step.FRONT -> R.raw.coach_pose_front
    VideoCheck.Step.RIGHT, VideoCheck.Step.LEFT -> R.raw.coach_pose_side
    VideoCheck.Step.BACK -> R.raw.coach_pose_back_flexed
    VideoCheck.Step.FRONT_DOUBLE_BICEPS, VideoCheck.Step.FRONT_LAT_SPREAD, VideoCheck.Step.ABS_AND_THIGH -> R.raw.coach_pose_front_flexed
    VideoCheck.Step.SIDE_CHEST -> R.raw.coach_pose_quarter
    VideoCheck.Step.BACK_DOUBLE_BICEPS, VideoCheck.Step.BACK_LAT_SPREAD -> R.raw.coach_pose_back_flexed
}

/** The coach holding each step of the video check: a still photo, the man or the woman. */
@DrawableRes
fun VideoCheck.Step.posePhoto(female: Boolean): Int = when (this) {
    VideoCheck.Step.FRONT -> if (female) R.drawable.pose_f_front else R.drawable.pose_m_front
    VideoCheck.Step.RIGHT -> if (female) R.drawable.pose_f_right else R.drawable.pose_m_right
    VideoCheck.Step.BACK -> if (female) R.drawable.pose_f_back else R.drawable.pose_m_back
    VideoCheck.Step.LEFT -> if (female) R.drawable.pose_f_left else R.drawable.pose_m_left
    VideoCheck.Step.FRONT_DOUBLE_BICEPS -> if (female) R.drawable.pose_f_front_double_biceps else R.drawable.pose_m_front_double_biceps
    VideoCheck.Step.FRONT_LAT_SPREAD -> if (female) R.drawable.pose_f_front_lat_spread else R.drawable.pose_m_front_lat_spread
    VideoCheck.Step.SIDE_CHEST -> if (female) R.drawable.pose_f_side_chest else R.drawable.pose_m_side_chest
    // The woman coach stays covered: her back and thighs are never shown, so the nearest covered
    // photo stands in for these two poses.
    VideoCheck.Step.BACK_DOUBLE_BICEPS -> if (female) R.drawable.pose_f_back_lat_spread else R.drawable.pose_m_back_double_biceps
    VideoCheck.Step.BACK_LAT_SPREAD -> if (female) R.drawable.pose_f_back_lat_spread else R.drawable.pose_m_back_lat_spread
    VideoCheck.Step.ABS_AND_THIGH -> if (female) R.drawable.pose_f_front_double_biceps else R.drawable.pose_m_abs_and_thigh
}
