package com.squeeze.app.ui.turn

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.ui.form.awaitProvider
import com.squeeze.app.ui.form.uprightAndMirrored
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.core.scan.TurnScan
import java.util.concurrent.Executors

private val Ink = Color(0xFF050B18)
private val Panel = Color(0xFF0E1628)
private val Muted = Color(0xFF93A3C4)
private val Blue = Color(0xFF36A0FF)
private val Green = Color(0xFF4ADE80)

/**
 * The 360° scan: one slow turn in place, girths measured all the way round.
 */
@Composable
fun TurnScanScreen(
    onFinished: () -> Unit,
    onClose: () -> Unit,
    weightKg: Double? = null,
    viewModel: TurnScanViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(weightKg) { if (weightKg != null) viewModel.weightKg = weightKg }
    LaunchedEffect(state.saved) { if (state.saved) onFinished() }

    // After a permanent "Don't allow", the start button opens the settings page instead.
    val camera = com.squeeze.app.ui.scan.rememberCameraAccess(onGranted = viewModel::start)

    val voice = remember { VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    LaunchedEffect(state.step) {
        if (state.step == TurnStep.INTRO) {
            kotlinx.coroutines.delay(600)
            voice.say(TURN_INTRO, force = true)
        }
    }
    LaunchedEffect(state.cue, state.step) {
        if (state.step == TurnStep.HOLD || state.step == TurnStep.TURNING) voice.say(state.cue)
    }

    Box(Modifier.fillMaxSize().background(Ink)) {
        when (state.step) {
            TurnStep.INTRO -> Intro(
                state = state,
                onStart = camera::request,
                onToggleDepth = viewModel::toggleDepth,
                cameraBlocked = camera.blocked,
            )
            TurnStep.HOLD -> Waiting(state.cue)
            TurnStep.TURNING -> Turning(state, viewModel)
            TurnStep.READING -> Waiting("Measuring all the way round")
            TurnStep.RESULT -> Result(state, onSave = viewModel::save, onAgain = viewModel::again)
            TurnStep.FAILED -> Failed(state.failure ?: "", onAgain = viewModel::again)
        }
        Row(
            Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text(
                "✕",
                color = Color.White,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClickLabel = com.squeeze.app.i18n.tr("Close"), onClick = onClose)
                    .padding(top = 10.dp)
                    .semantics { contentDescription = com.squeeze.app.i18n.tr("Close") },
            )
            Text("360° scan", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
            if (state.depthCamera != null && state.step == TurnStep.INTRO) DepthChip(state.useDepth, viewModel::toggleDepth)
        }
    }
}

@Composable
private fun DepthChip(on: Boolean, onClick: () -> Unit) {
    Text(
        if (on) "Depth camera ✓" else "Depth camera off",
        color = if (on) Green else Muted,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.5.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (on) Green.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

@Composable
private fun Intro(state: TurnUiState, onStart: () -> Unit, onToggleDepth: () -> Unit, cameraBlocked: Boolean = false) {
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "angle")
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 56.dp, start = 20.dp, end = 20.dp, bottom = 20.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().rotate(angle)) {
                drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, style = Stroke(12f))
                drawArc(
                    Brush.sweepGradient(listOf(Blue.copy(alpha = 0f), Blue)),
                    0f, 120f, false, style = Stroke(12f, cap = StrokeCap.Round),
                )
            }
            Box(Modifier.size(150.dp).clip(CircleShape).background(Panel), contentAlignment = Alignment.Center) {
                com.squeeze.app.ui.components.CoachClip(
                    com.squeeze.app.R.raw.coach_turn_360,
                    Modifier.fillMaxSize(),
                    poster = com.squeeze.app.R.drawable.coach2_front,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Turn once, in place", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text(
            "Your phone sees you from every side and reads your waist and hips all the way round.",
            color = Muted, fontSize = 13.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
        )
        Spacer(Modifier.height(14.dp))
        IntroRow(com.squeeze.app.ui.components.LineIcons.Compare, "Turn slowly in place", "About 10 seconds, one full turn")
        IntroRow(com.squeeze.app.ui.components.LineIcons.Camera, "Phone at waist height", "Propped up, 2 to 3 m away")
        IntroRow(com.squeeze.app.ui.components.LineIcons.Person, "Fitted shorts, midsection bare", "Arms crossed high on your chest")
        if (state.depthCamera != null) {
            val back = state.depthCamera.facing == CameraCharacteristics.LENS_FACING_BACK
            IntroRow(
                com.squeeze.app.ui.components.LineIcons.Target,
                if (state.useDepth) "Depth camera on" else "Depth camera off",
                if (state.useDepth && back) "Uses the back camera. The voice guides you." else "Tap to switch",
                onClick = onToggleDepth,
            )
        }
        if (cameraBlocked) {
            Text(
                "Allow the camera in Settings to start.",
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp),
            )
        }
        Text(
            if (cameraBlocked) "Open settings" else "Start the turn",
            color = Ink,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                .clickable(onClick = onStart).padding(vertical = 15.dp),
        )
        Text("Your photo stays on your phone.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun IntroRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Blue.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
            Text(sub, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Waiting(text: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        com.squeeze.app.ui.components.ScanPulse(size = 160.dp)
        Text(text, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun Turning(state: TurnUiState, viewModel: TurnScanViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    val front = viewModel.lensFacing == CameraCharacteristics.LENS_FACING_FRONT
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    Box(Modifier.fillMaxSize()) {
        // The camera is running: the screen stays awake.
        com.squeeze.app.ui.components.KeepScreenOn()
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        LaunchedEffect(front) {
            val provider = awaitProvider(context)
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                android.util.Size(1280, 960),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                            ),
                        )
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(executor) { proxy ->
                val frame = runCatching { proxy.toBitmap() }.getOrNull()
                val rotation = proxy.imageInfo.rotationDegrees
                proxy.close()
                if (frame == null) return@setAnalyzer
                val upright = frame.uprightAndMirrored(rotation, mirror = false)
                viewModel.onFrame(upright, SystemClock.uptimeMillis())
            }
            provider.unbindAll()
            runCatching {
                provider.bindToLifecycle(
                    lifecycleOwner,
                    if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Ink.copy(alpha = 0.7f), 0.2f to Color.Transparent, 0.6f to Color.Transparent, 0.85f to Ink.copy(alpha = 0.95f),
                ),
            ),
        )
        Text(
            state.cue,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            modifier = Modifier.statusBarsPadding().padding(top = 56.dp, start = 16.dp, end = 16.dp).fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (state.done) Color(0x4D22C55E) else Color(0x4736A0FF))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 18f
                    drawCircle(Ink.copy(alpha = 0.6f))
                    drawArc(Color.White.copy(alpha = 0.12f), -90f, 360f, false, style = Stroke(stroke))
                    drawArc(Green, -90f, state.degrees.toFloat(), false, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text("${state.degrees}°", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text("degrees", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun Result(state: TurnUiState, onSave: () -> Unit, onAgain: () -> Unit) {
    val e = state.estimate ?: return
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(top = 60.dp, start = 16.dp, end = 16.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawArc(Color.White.copy(alpha = 0.08f), -90f, 360f, false, style = Stroke(22f))
                drawArc(Blue, -90f, (e.percent / 40.0 * 360.0).toFloat().coerceIn(4f, 360f), false, style = Stroke(22f, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%.1f%%".format(e.percent), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                val sex = state.sex
                if (sex != null) {
                    val band = runCatching { com.squeeze.core.bodycomp.ReferenceBands.bodyFat(e.percent, sex, state.age).label }.getOrNull()
                    band?.let { Text(it, color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
        val low = (e.percent - e.standardErrorPercent).coerceAtLeast(2.0)
        val high = e.percent + e.standardErrorPercent
        Text("Likely between %.0f and %.0f%%".format(low, high), color = Color(0xFFC9D6F0), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        Text(
            when {
                e.calibrated -> "Tuned to your lab result"
                state.depthUsed -> "360° scan with depth camera"
                else -> "360° scan"
            },
            color = Color(0xFF93C5FD),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = 10.dp).clip(RoundedCornerShape(99.dp)).background(Blue.copy(alpha = 0.16f))
                .padding(horizontal = 11.dp, vertical = 6.dp),
        )

        state.jump?.let {
            Text(
                "Very different from your last %.1f%%. Retake in the same spot and light to confirm.".format(it.lastPercent),
                color = Color(0xFFFDBA74),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Color(0x1AF97316)).border(1.dp, Color(0x40F97316), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
            )
        }

        if (state.shapes.isNotEmpty()) {
            Column(
                Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp)).padding(14.dp),
            ) {
                Text("YOUR SHAPE, ALL THE WAY ROUND", color = Color(0xFF7F8FB2), fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TurnScan.Level.NECK to "Neck", TurnScan.Level.WAIST to "Waist", TurnScan.Level.HIP to "Hips").forEach { (level, name) ->
                        val shape = state.shapes.firstOrNull { it.level == level }
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.06f)).padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Canvas(Modifier.width(70.dp).height(46.dp)) {
                                if (shape != null && shape.front > 0) {
                                    // Drawn to the same scale across the three, so the waist and
                                    // hips compare as they are.
                                    val widest = state.shapes.maxOf { maxOf(it.front, it.side) }
                                    val k = size.width * 0.9f / widest.toFloat()
                                    val w = shape.front.toFloat() * k
                                    val h = (shape.side.toFloat() * k).coerceAtMost(size.height * 0.95f)
                                    val c = if (level == TurnScan.Level.WAIST) Green else Blue
                                    val tl = Offset((size.width - w) / 2, (size.height - h) / 2)
                                    drawOval(c.copy(alpha = 0.18f), tl, Size(w, h))
                                    drawOval(c, tl, Size(w, h), style = Stroke(4f))
                                }
                            }
                            Text(name, color = Color(0xFFC9D6F0), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                Text("Read all the way round, not from one photo.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 11.dp))
            }
        }

        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("${state.frames}", "angles read", Modifier.weight(1f))
            Tile("±%.1f".format(e.standardErrorPercent), "read margin", Modifier.weight(1f))
        }

        Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Save",
                color = Ink,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(onClick = onSave).padding(vertical = 15.dp),
            )
            androidx.compose.material3.Text(
                "↺",
                color = Color(0xFFC9D6F0),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(56.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                    .clickable(onClickLabel = com.squeeze.app.i18n.tr("Scan again"), onClick = onAgain).padding(vertical = 14.dp)
                    .semantics { contentDescription = com.squeeze.app.i18n.tr("Scan again") },
            )
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        androidx.compose.material3.Text(value, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun Failed(why: String, onAgain: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Text("↻", color = Color.White, fontSize = 48.sp)
        Text(why, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        Text(
            "Try again",
            color = Ink,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 22.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)
                .clickable(onClick = onAgain).padding(vertical = 15.dp),
        )
    }
}

/** Spoken when the 360° scan opens; recorded as turn_intro. */
private const val TURN_INTRO =
    "Prop your phone at waist height and step back. Cross your arms high on your chest, then turn slowly, all the way round."
