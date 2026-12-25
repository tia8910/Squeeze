package com.squeeze.app.ui.games

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Size as FrameSize
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.squeeze.app.R
import com.squeeze.app.ui.components.Haptics
import com.squeeze.app.ui.components.KeepScreenOn
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.form.CameraDenied
import com.squeeze.app.ui.form.CameraDown
import com.squeeze.app.ui.form.CameraStart
import com.squeeze.app.ui.form.LivePose
import com.squeeze.app.ui.form.rememberCameraAccess
import com.squeeze.app.ui.form.uprightAndMirrored
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.games.BodyMove
import com.squeeze.core.games.CoachRun
import com.squeeze.core.games.Count
import com.squeeze.core.games.MoveReader
import com.squeeze.core.games.RunNews
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.math.roundToInt

private enum class Drive { CAMERA, BUTTONS }

/** The stage in its own units, whatever the phone. */
private const val STAGE_W = 300f
private const val STAGE_H = 330f
private const val GROUND = 312f

/** Duck under the bars, jump over the boxes: with the whole body in front of the camera, or with two buttons. */
@Composable
internal fun RunGame(table: GameTable, onExit: () -> Unit) {
    var drive by remember { mutableStateOf<Drive?>(null) }
    val view = LocalView.current
    val context = LocalContext.current
    val woman = LocalFemaleCoach.current
    val run = remember(drive) { CoachRun(forgiving = drive == Drive.CAMERA) }
    /** With the camera the run waits until the whole body has been seen. */
    var ready by remember(drive) { mutableStateOf(drive == Drive.BUTTONS) }
    var frame by remember { mutableLongStateOf(0L) }

    LaunchedEffect(drive) {
        table.status = "${lives(CoachRun.LIVES)} · ${held(0)}"
        when (drive) {
            null -> {
                table.ask = "How do you want to play?"
                table.askMore = "Duck under the bar, jump over the box"
                table.say("")
            }
            Drive.CAMERA -> {
                table.ask = "Squat under the bar, jump over the box"
                table.askMore = ""
                table.say("Stand back until the camera sees you from head to feet, and stay still.")
            }
            Drive.BUTTONS -> {
                table.ask = "Duck under the bar, jump over the box"
                table.askMore = ""
                table.say("")
            }
        }
    }

    LaunchedEffect(drive, ready) {
        if (drive == null || !ready) return@LaunchedEffect
        if (drive == Drive.CAMERA) table.say("Go", true)
        var last = withFrameNanos { it }
        while (run.lives > 0) {
            val t = withFrameNanos { it }
            val news = run.step(((t - last) / 1e9f).coerceAtMost(.04f))
            last = t
            for (n in news) {
                when (n) {
                    RunNews.DUCKED -> table.say("Squat ${held(run.squats)}", true)
                    RunNews.JUMPED -> table.say("Jump ${held(run.jumps)}", true)
                    RunNews.HIT_HIGH -> table.say("Go down a little earlier", false)
                    RunNews.HIT_LOW -> table.say("Jump a little earlier", false)
                }
                if (n == RunNews.HIT_HIGH || n == RunNews.HIT_LOW) Haptics.confirm(view)
                table.count(Count.BEST, run.clean)
            }
            if (news.isNotEmpty()) table.status = "${lives(run.lives)} · ${held(run.clean)}"
            frame = t
        }
        table.over(
            GameOver(
                run.clean, "clean moves",
                "You did ${held(run.squats)} squats and ${held(run.jumps)} jumps." + if (drive == Drive.CAMERA) " Not bad for a game." else " Next time, let the camera follow your body.",
            ),
        )
    }

    GameFrame(
        table, onExit,
        controls = {
            when (drive) {
                null -> {
                    GameButton("With my body", more = "The camera follows you. Nothing is recorded.") { drive = Drive.CAMERA }
                    GameButton("With two buttons", more = "For now, sitting down", quiet = true) { drive = Drive.BUTTONS }
                }
                Drive.BUTTONS -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // The finger's touch counts, not its lift: a jump cannot wait for that.
                    Pad("Get down", Modifier.weight(1f)) { run.duck() }
                    Pad("Jump", Modifier.weight(1f)) { run.jump() }
                }
                Drive.CAMERA -> Unit
            }
        },
    ) {
        val sheet = if (woman) null else ImageBitmap.imageResource(R.drawable.game_run)
        Canvas(Modifier.fillMaxSize()) {
            if (frame < 0) return@Canvas
            val s = min(size.width / STAGE_W, size.height / STAGE_H)
            translate((size.width - STAGE_W * s) / 2, (size.height - STAGE_H * s) / 2) {
                scale(s, s, Offset.Zero) { stage(run, sheet, if (woman) rollers(context) else null) }
            }
        }
        if (drive == Drive.CAMERA) {
            KeepScreenOn()
            BodyCamera(
                Modifier.align(Alignment.TopEnd),
                onReady = { ready = true },
                onMove = { move ->
                    when (move) {
                        BodyMove.DUCK -> run.duck(.3f)
                        BodyMove.STAND -> run.stand()
                        BodyMove.JUMP -> run.jump()
                    }
                },
            )
        }
    }
}

/** A button that acts as the finger lands. */
@Composable
private fun Pad(text: String, modifier: Modifier, onDown: () -> Unit) {
    val act by rememberUpdatedState(onDown)
    Box(
        modifier.heightIn(min = 72.dp).clip(SqueezeShape.Panel).background(GameBlue)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    act()
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { act(); true }
            },
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
}

private var rolling: Discs? = null

private fun rollers(context: android.content.Context): Discs = rolling ?: Discs(context, 3f).also { rolling = it }

/** One frame. [sheet] is the running coach; for a woman a gym plate rolls instead, until she has her own run. */
private fun DrawScope.stage(run: CoachRun, sheet: ImageBitmap?, plate: Discs?) {
    drawLine(Color(0xFF6CB8FF).copy(alpha = .35f), Offset(10f, GROUND), Offset(290f, GROUND), 2f, StrokeCap.Round)
    for (h in run.hurdles) {
        if (h.high) {
            drawLine(GameSun, Offset(h.x, 106f), Offset(h.x, 10f), 4f)
            drawLine(GameSun, Offset(h.x - 26, 112f), Offset(h.x + 26, 112f), 14f, StrokeCap.Round)
        } else {
            drawRoundRect(Color(0xFF7FC0FF), Offset(h.x - 22, 276f), Size(44f, 34f), CornerRadius(6f))
            drawLine(Color(0xFF081C45), Offset(h.x - 14, 293f), Offset(h.x + 14, 293f), 4f)
        }
    }
    val shadow = maxOf(18f, 44 - run.height * .3f)
    drawOval(Color.Black.copy(alpha = .5f), Offset(CoachRun.BODY_X - shadow, 305f), Size(shadow * 2, 12f))
    val seen = if (run.safe) .45f else 1f
    if (sheet != null) {
        val cell = sheet.width / FRAMES
        val i = if (run.ducking) FRAMES - 1 else if (run.height > 0) 4 else (run.time * (9 + run.time * .06f)).toInt() % (FRAMES - 1)
        drawImage(sheet, IntOffset(i * cell, 0), IntSize(cell, sheet.height), IntOffset(20, (84 - run.height).roundToInt()), IntSize(160, 230), alpha = seen)
    } else if (plate != null) {
        // Tall enough to need the duck, low enough once it is down.
        val r = if (run.ducking) 70f else 100f
        val at = Offset(CoachRun.BODY_X, GROUND - r - run.height)
        rotate(run.time * run.speed / r * 57.3f, at) {
            drawImage(plate.of(5), dstOffset = IntOffset((at.x - r).roundToInt(), (at.y - r).roundToInt()), dstSize = IntSize((r * 2).roundToInt(), (r * 2).roundToInt()), alpha = seen)
        }
    }
}

private const val FRAMES = 9

/**
 * A small picture of the person, and their moves as the camera sees them. Frames are read one at a
 * time on the phone and dropped; none is kept.
 */
@Composable
private fun BodyCamera(modifier: Modifier, onReady: () -> Unit, onMove: (BodyMove) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val access = rememberCameraAccess()
    if (!access.allowed) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CameraDenied(access, "The game follows your body with the camera.") }
        return
    }
    val seen by rememberUpdatedState(onReady)
    val moved by rememberUpdatedState(onMove)
    // The light reader: here a quick answer matters more than an exact joint.
    val pose = remember { LivePose(context) }
    val reader = remember { MoveReader() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val preview = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val bound = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    val start = remember { CameraStart() }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { bound[0]?.unbindAll() }
            executor.execute { pose.close() }
            executor.shutdown()
        }
    }
    LaunchedEffect(start.tries) {
        val provider = start.open(context) ?: return@LaunchedEffect
        val turned = preview.display?.rotation ?: Surface.ROTATION_0
        val shape = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        val shown = Preview.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).build())
            .setTargetRotation(turned).build().also { it.setSurfaceProvider(preview.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setAspectRatioStrategy(shape)
                    .setResolutionStrategy(ResolutionStrategy(FrameSize(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build(),
            )
            .setTargetRotation(turned)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        val main = ContextCompat.getMainExecutor(context)
        analysis.setAnalyzer(executor) { proxy ->
            var picture: Bitmap? = null
            var degrees = 0
            try {
                picture = runCatching { proxy.toBitmap() }.getOrNull()
                degrees = proxy.imageInfo.rotationDegrees
            } finally {
                proxy.close()
            }
            val raw = picture ?: return@setAnalyzer
            val found = runCatching {
                val upright = raw.uprightAndMirrored(degrees, mirror = false)
                pose.detect(upright, SystemClock.uptimeMillis()).also { if (upright !== raw) upright.recycle() }
            }.getOrNull()
            raw.recycle()
            val was = reader.ready
            val move = reader.read(found ?: return@setAnalyzer)
            if (!was && reader.ready) main.execute { seen() }
            if (move != null) main.execute { moved(move) }
        }
        provider.unbindAll()
        bound[0] = provider
        runCatching { provider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, shown, analysis) }
            .recoverCatching { provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, shown, analysis) }
    }
    AndroidView(factory = { preview }, modifier = modifier.padding(4.dp).size(108.dp, 144.dp).clip(SqueezeShape.Panel))
    CameraDown(start, modifier)
}
