package com.squeeze.app.ui.landing

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.provider.Settings
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.squeeze.app.R
import com.squeeze.app.ui.brand.SqueezeMark
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.ThemeToggle
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.app.ui.theme.SqueezeTheme
import com.squeeze.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Night = Color(0xFF050B18)
private val SkyBright = Color(0xFF7DB4FF)
private val Mist = Color(0xFFD6E2F7)
private val Glow = Color(0xFF1B4FC4)
private val Safe = Color(0xFF4ADE80)

/** Music volume when the user has turned sound on. Loud enough to feel, never startling. */
private const val MUSIC_VOLUME = 0.7f

/**
 * A scene of the welcome film and the feature it shows.
 *
 * @param at when it starts, in milliseconds. These follow the cuts in res/raw/intro.mp4.
 */
private class Scene(val at: Int, val line: String, val move: String, val muscles: String, val icon: Int, val feature: String, val detail: String)

private val Scenes = listOf(
    Scene(0, "See it.", "First scan", "Head to toe", R.drawable.steel_scan_still, "Body scan", "Your body fat from one photo."),
    Scene(4_767, "Build it.", "Dumbbell Curl", "Biceps", R.drawable.steel_train_still, "Your plan", "A training week built for your goal."),
    Scene(8_967, "Pull for it.", "Pull-Up", "Back and arms", R.drawable.steel_mic_still, "Form coach", "Counts your reps. Fixes your form."),
    Scene(13_367, "Hold for it.", "Plank", "Core", R.drawable.steel_target_still, "Your progress", "Scan again. See what changed."),
    Scene(17_967, "Own it.", "Your coach", "With you every set", R.drawable.steel_fuel_still, "Fuel", "Meals built from food you like."),
)
private const val FILM_MS = 22_000

/** The still for people who turn animations off is a frame of this scene. */
private const val POSTER_SCENE = 2

private fun sceneEnd(i: Int) = Scenes.getOrNull(i + 1)?.at ?: FILM_MS

/** Where the film is, and a way to jump in it. */
private class FilmClock(startMs: Int) {
    var ms by mutableIntStateOf(startMs)
    var seek: (Int) -> Unit = { ms = it }
}

/**
 * First-run welcome: the coach trains, scene by scene, and each scene shows one thing the app does.
 *
 * Always drawn dark, whatever the theme, because it sits on video. The video starts silent;
 * "Tap for sound" turns the music on and the choice is remembered. It also stays silent while
 * the phone is on silent or vibrate, until the user taps. People who turn animations off in
 * system settings get a still frame instead of video, and step through the features with a tap.
 *
 * The film starts under the header, so nothing darkens the coach's cap. On a wide screen, such as
 * an open foldable, it stands on the end side and the words take the other half.
 */
@Composable
fun LandingScreen(
    onGetStarted: () -> Unit,
    onToggleTheme: () -> Unit = {},
    soundOn: Boolean = false,
    onSoundChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val reduceMotion = remember { animationsOff(context) }
    val ringerSilent = remember { ringerSilent(context) }
    // Silent or vibrate wins over the remembered choice, until the user taps on this visit.
    var tappedThisVisit by remember { mutableStateOf(false) }
    val audible = soundOn && (!ringerSilent || tappedThisVisit)
    val clock = remember { FilmClock(if (reduceMotion) sceneEnd(POSTER_SCENE) - 1 else 0) }

    val fade = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    val start: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch {
                // Music fades out with the screen instead of cutting off mid beat.
                if (audible) fade.animateTo(0f, tween(450))
                onGetStarted()
            }
        }
    }

    SqueezeTheme(themeMode = ThemeMode.DARK) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
            val wide = maxWidth >= 600.dp && maxWidth > maxHeight * 0.7f
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 54.dp
            val film = if (wide) Modifier.align(Alignment.BottomEnd).fillMaxHeight().padding(top = top).aspectRatio(9f / 16f, matchHeightConstraintsFirst = true) else Modifier.fillMaxSize().padding(top = top)
            Box(film) {
                if (reduceMotion) {
                    Image(
                        painter = painterResource(R.drawable.intro_poster),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    IntroVideo(volume = if (audible) MUSIC_VOLUME * fade.value else 0f, clock = clock, modifier = Modifier.fillMaxSize())
                }
                // The film has no hard edge: it comes out of the dark under the header, and on a
                // wide screen out of the dark beside the words.
                Box(Modifier.fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(Night, Night.copy(alpha = 0f)))))
                if (wide) Box(Modifier.fillMaxHeight().fillMaxWidth(0.42f).background(startToEnd(0f to Night, 1f to Night.copy(alpha = 0f))))
            }
            if (wide) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.7f to Color.Transparent, 1f to Night.copy(alpha = 0.69f))))
                Box(Modifier.fillMaxSize().background(startToEnd(0f to Glow.copy(alpha = 0.34f), 0.5f to Glow.copy(alpha = 0.1f), 0.72f to Color.Transparent, 1f to Color.Transparent)))
            } else {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0.38f to Color.Transparent,
                            0.54f to Night.copy(alpha = 0.65f),
                            0.66f to Night.copy(alpha = 0.85f),
                            0.86f to Night.copy(alpha = 0.96f),
                            1f to Night,
                        ),
                    ),
                )
            }

            LandingContent(
                clock = clock,
                wide = wide,
                still = reduceMotion,
                audible = audible,
                onSound = {
                    tappedThisVisit = true
                    onSoundChange(!audible)
                },
                onToggleTheme = onToggleTheme,
                onGetStarted = start,
            )
        }
    }
}

/** A gradient from the side reading starts on. */
@Composable
private fun startToEnd(vararg stops: Pair<Float, Color>): Brush {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val list = if (rtl) stops.map { (at, c) -> 1f - at to c }.reversed() else stops.toList()
    return Brush.horizontalGradient(*list.toTypedArray())
}

@Composable
private fun LandingContent(
    clock: FilmClock,
    wide: Boolean,
    still: Boolean,
    audible: Boolean,
    onSound: () -> Unit,
    onToggleTheme: () -> Unit,
    onGetStarted: () -> Unit,
) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val scene by remember(clock) { derivedStateOf { Scenes.indexOfLast { clock.ms >= it.at }.coerceAtLeast(0) } }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = if (wide) 30.dp else 22.dp, end = if (wide) 30.dp else 22.dp, top = 12.dp, bottom = 22.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().alpha(reveal.value),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SqueezeMark(size = 36.dp, onDark = true)
            Text(
                "Squeeze.fit",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 10.dp),
            )
            Spacer(Modifier.weight(1f))
            if (!still) SoundButton(audible = audible, onClick = onSound)
            ThemeToggle(onToggle = onToggleTheme)
        }

        // Large text on a short phone scrolls instead of being cut off.
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = if (wide) Alignment.CenterStart else Alignment.BottomStart) {
            Column((if (wide) Modifier.width(372.dp) else Modifier.fillMaxWidth()).verticalScroll(rememberScrollState()).alpha(reveal.value)) {
                SceneBars(clock, still)
                Swap(scene) { i ->
                    val s = Scenes[i]
                    // The still shows one move, so the others are not named under it.
                    if (!still || i == POSTER_SCENE) {
                        Row(Modifier.heightIn(min = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.move, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(s.muscles, color = Mist, fontSize = 14.sp)
                        }
                    } else {
                        Spacer(Modifier.height(22.dp))
                    }
                }
                val size = if (wide) 50.sp else 43.sp
                val line = if (wide) 53.sp else 46.sp
                Text(
                    "Know your body.", color = Color.White, fontSize = size, lineHeight = line,
                    fontFamily = Outfit, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, modifier = Modifier.padding(top = 8.dp),
                )
                Swap(scene) { i ->
                    Text(Scenes[i].line, color = SkyBright, fontSize = size, lineHeight = line, fontFamily = Outfit, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
                }
                val card = RoundedCornerShape(18.dp)
                Box(
                    Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 74.dp).clip(card)
                        .background(Color(0xFF0D2250).copy(alpha = 0.6f)).border(1.dp, Color.White.copy(alpha = 0.14f), card)
                        .padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Swap(scene) { i ->
                        val s = Scenes[i]
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(s.icon), contentDescription = null, modifier = Modifier.size(52.dp).scale(1.45f))
                            Column(Modifier.padding(start = 13.dp)) {
                                Text(s.feature, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text(s.detail, color = Mist, fontSize = 14.sp, lineHeight = 20.sp)
                            }
                        }
                    }
                }
                ShiningButton(Modifier.padding(top = 20.dp), onClick = onGetStarted)
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = Safe, modifier = Modifier.size(14.dp))
                    Text(
                        "Photos stay on your phone",
                        color = Color(0xFFC9D6F0),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

/** What belongs to a scene, rising in as the scene changes. */
@Composable
private fun Swap(scene: Int, content: @Composable (Int) -> Unit) {
    AnimatedContent(
        targetState = scene,
        transitionSpec = {
            (slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(420))) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false)
        },
        label = "scene",
    ) { content(it) }
}

/** One bar a scene, filling as the film plays. A tap jumps to that scene. */
@Composable
private fun SceneBars(clock: FilmClock, still: Boolean) {
    val origin = TransformOrigin(if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else 0f, 0.5f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Scenes.forEachIndexed { i, s ->
            Box(
                Modifier.weight(1f).height(34.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { clock.seek(if (still) sceneEnd(i) - 1 else s.at) }
                    .semantics { contentDescription = com.squeeze.app.i18n.tr(s.feature) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(4.dp).clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.22f))) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            scaleX = ((clock.ms - s.at).toFloat() / (sceneEnd(i) - s.at)).coerceIn(0f, 1f)
                            transformOrigin = origin
                        }.background(startToEnd(0f to Color(0xFF36A0FF), 1f to Color.White)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundButton(audible: Boolean, onClick: () -> Unit) {
    val shape = SqueezeShape.Tile
    Row(
        Modifier
            .padding(end = 4.dp)
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(Night.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = com.squeeze.app.i18n.tr(if (audible) "Turn music off" else "Turn music on") }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (audible) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
        if (!audible) {
            Text(
                "Tap for sound",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/** The main button. PrimaryButton carries its own short sweep of light, then rests. */
@Composable
private fun ShiningButton(modifier: Modifier, onClick: () -> Unit) {
    PrimaryButton(text = "Get started", onClick = onClick, modifier = modifier.fillMaxWidth())
}

/**
 * The intro clip, looping and cropped to fill the screen like `object-fit: cover`.
 *
 * Plain MediaPlayer on a TextureView: one short looping file needs nothing more, and it keeps
 * the app free of a video library. Paused with the app, released with the screen.
 */
@Composable
private fun IntroVideo(volume: Float, clock: FilmClock, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember {
        MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            context.resources.openRawResourceFd(R.raw.intro).use { fd ->
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            isLooping = true
            setVolume(0f, 0f)
        }
    }
    var prepared by remember { mutableStateOf(false) }
    val currentVolume by rememberUpdatedState(volume)

    LaunchedEffect(volume, prepared) {
        if (prepared) player.setVolume(volume, volume)
    }
    // The words follow the film itself, so they stay together after a pause or a jump.
    LaunchedEffect(prepared) {
        if (!prepared) return@LaunchedEffect
        clock.seek = { ms -> runCatching { player.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST) } }
        while (true) {
            runCatching { if (player.isPlaying) clock.ms = player.currentPosition }
            delay(33)
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> if (prepared && player.isPlaying) player.pause()
                Lifecycle.Event.ON_RESUME -> if (prepared && !player.isPlaying) player.start()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            runCatching { player.stop() }
            player.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        player.setSurface(Surface(texture))
                        player.setOnVideoSizeChangedListener { _, vw, vh -> cover(this@apply, vw, vh) }
                        player.setOnPreparedListener {
                            prepared = true
                            cover(this@apply, it.videoWidth, it.videoHeight)
                            it.setVolume(currentVolume, currentVolume)
                            it.start()
                        }
                        runCatching { player.prepareAsync() }
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                        if (prepared) cover(this@apply, player.videoWidth, player.videoHeight)
                    }

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean = true

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
    )
}

/** Scales the video to fill the view, cropping the overflow evenly on both sides. */
private fun cover(view: TextureView, videoWidth: Int, videoHeight: Int) {
    val w = view.width.toFloat()
    val h = view.height.toFloat()
    if (w == 0f || h == 0f || videoWidth == 0 || videoHeight == 0) return
    val scale = maxOf(w / videoWidth, h / videoHeight)
    val m = Matrix()
    m.setScale(videoWidth * scale / w, videoHeight * scale / h, w / 2, h / 2)
    view.setTransform(m)
}

private fun animationsOff(context: Context): Boolean =
    runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

private fun ringerSilent(context: Context): Boolean {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
}
