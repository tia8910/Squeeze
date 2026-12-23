package com.squeeze.app.ui.videocheck

import com.squeeze.app.ui.components.posePhoto
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.scan.TurnFrameReader
import com.squeeze.app.ui.components.rememberPhotoViewer
import com.squeeze.app.ui.components.PoseGuideColors
import com.squeeze.app.ui.components.PoseGuideOverlay
import com.squeeze.app.ui.components.PoseMatchRing
import com.squeeze.app.ui.components.PoseTargets
import com.squeeze.app.ui.components.rememberPoseGuideState
import com.squeeze.app.ui.components.rememberPoseTarget
import com.squeeze.app.ui.form.LivePose
import com.squeeze.app.ui.form.CameraStart
import com.squeeze.app.ui.form.uprightAndMirrored
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.scan.PhysiqueCard
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.core.form.Joint
import com.squeeze.core.physique.CheckChange
import com.squeeze.core.physique.PoseFit
import com.squeeze.core.physique.PoseMark
import com.squeeze.core.physique.VideoCheck
import android.util.Size
import java.util.concurrent.Executors
import com.squeeze.app.ui.components.coachClip

internal val Ink = Color(0xFF050B18)
internal val Panel = Color(0xFF0E1628)
internal val Muted = Color(0xFF93A3C4)
internal val Blue = Color(0xFF36A0FF)
internal val Green = Color(0xFF4ADE80)

/** The gap between live frames read for the outline: about 12 a second. */
private const val FRAME_GAP_MS = 80L

/**
 * The coached video check: record, analyse, report, then into the user's records.
 */
@Composable
fun VideoCheckScreen(
    onSaved: () -> Unit,
    onClose: () -> Unit,
    onRecords: () -> Unit,
    weightKg: Double? = null,
    viewModel: VideoCheckViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(weightKg) { if (weightKg != null) viewModel.weightKg = weightKg }
    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    DisposableEffect(Unit) { onDispose { viewModel.discard() } }

    // After a permanent "Don't allow", the start button opens the settings page instead.
    val camera = com.squeeze.app.ui.scan.rememberCameraAccess(onGranted = viewModel::begin)

    val voice = remember { VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    LaunchedEffect(state.cue, state.stage) { if (state.stage == CheckStage.RECORDING) voice.say(state.cue) }
    LaunchedEffect(state.stage) {
        when (state.stage) {
            CheckStage.INTRO -> {
                kotlinx.coroutines.delay(600)
                voice.say("On stage. Quarter turns, then the mandatory poses. Follow my calls.", force = true)
            }
            CheckStage.ANALYSING -> voice.say("That's a wrap. Reading your video now.", force = true)
            else -> Unit
        }
    }

    val leave = com.squeeze.app.ui.components.rememberLeaveCheck(
        losing = !state.saved && !state.saving && (state.stage == CheckStage.RECORDING || state.stage == CheckStage.ANALYSING || state.stage == CheckStage.REPORT),
        title = if (state.stage == CheckStage.RECORDING) "Stop this check?" else "Leave without saving?",
        detail = if (state.stage == CheckStage.RECORDING) "The recording will be removed." else "The video and its report will be removed.",
        onLeave = onClose,
    )

    Box(Modifier.fillMaxSize().background(Ink)) {
        when (state.stage) {
            CheckStage.INTRO -> Intro(
                onStart = camera::request,
                onRecords = onRecords,
                cameraBlocked = camera.blocked,
            )
            CheckStage.RECORDING -> Recording(state, viewModel)
            CheckStage.ANALYSING -> Analysing(state)
            CheckStage.REPORT -> {
                // Pose photos on screen: kept out of screenshots and the recents preview.
                com.squeeze.app.ui.components.SecureScreen()
                Report(state, onSave = viewModel::save)
            }
            CheckStage.FAILED -> Failed(state.failure.orEmpty(), viewModel::again)
        }
        TopBar(state, leave)
    }
}

@Composable
private fun TopBar(state: VideoCheckUi, onClose: () -> Unit) {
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
        Text("Video check", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
        if (state.stage == CheckStage.RECORDING && state.recording) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEF4444)))
            val secs = state.elapsedMs / 1000
            androidx.compose.material3.Text(
                "REC %d:%02d".format(secs / 60, secs % 60),
                color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun Intro(onStart: () -> Unit, onRecords: () -> Unit, cameraBlocked: Boolean = false) {
    Column(
        // The title and the close button stay put, so the page scrolls below them, not under them.
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 60.dp).verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(VideoCheck.Step.FRONT_DOUBLE_BICEPS.posePhoto(com.squeeze.app.ui.components.LocalFemaleCoach.current)),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp)),
        )
        Text("On stage with your coach", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp))
        Text(
            "Your coach calls quarter turns and the mandatory poses while your phone records. Then you get a judges' card: muscularity, conditioning, symmetry and presentation.",
            color = Muted, fontSize = 13.5.sp, modifier = Modifier.padding(top = 6.dp),
        )
        Column(Modifier.padding(top = 16.dp)) {
            VideoCheck.steps.forEachIndexed { i, step ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        androidx.compose.ui.res.painterResource(step.posePhoto(com.squeeze.app.ui.components.LocalFemaleCoach.current)),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.size(width = 40.dp, height = 52.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    androidx.compose.material3.Text("${i + 1}", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 12.dp))
                    Text(step.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        Text(
            "Phone propped at waist height, 2 to 3 m away. Fitted shorts, midsection bare. About a minute.",
            color = Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 10.dp),
        )
        if (cameraBlocked) {
            Text(
                "Allow the camera in Settings to record.",
                color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
            )
        }
        WhiteButton(if (cameraBlocked) "Open settings" else "Start recording", onStart, Modifier.padding(top = 20.dp))
        Text(
            "Your records",
            color = Color(0xFFC9D6F0),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp)).clickable(onClick = onRecords).padding(vertical = 13.dp),
        )
        Text("Video and photos stay on your phone.", color = Color(0xFF7F8FB2), fontSize = 11.5.sp, modifier = Modifier.padding(top = 10.dp).fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun Recording(state: VideoCheckUi, viewModel: VideoCheckViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var recording by remember { mutableStateOf<Recording?>(null) }

    // Live joints while recording, read from the camera frames on this phone and dropped.
    // One reader both guides and judges; a phone too slow for it gets the light one, for the guide only.
    val reader = remember { lazy { TurnFrameReader(context) } }
    val pose = remember { lazy { LivePose(context) } }
    var joints by remember { mutableStateOf<Map<Int, Joint>>(emptyMap()) }
    var frameAspect by remember { mutableFloatStateOf(9f / 16f) }
    // Whether this phone runs the live frames beside the recording; if not, only the photo shows.
    var live by remember { mutableStateOf(false) }
    val analysisBound = remember { arrayOfNulls<ImageAnalysis>(1) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { recording?.stop() }
            runCatching { analysisBound[0]?.clearAnalyzer() }
            // Released on the frame thread, after any frame still being read.
            runCatching { executor.execute {
                if (reader.isInitialized()) reader.value.close()
                if (pose.isInitialized()) pose.value.close()
            } }
            executor.shutdown()
        }
    }

    val female = com.squeeze.app.ui.components.LocalFemaleCoach.current
    val photo = state.step.posePhoto(female)
    val target = rememberPoseTarget(photo)
    // Every pose's targets are read once, in order, so the next pose is ready when it is called.
    LaunchedEffect(female) { PoseTargets.loadAll(context, VideoCheck.steps.map { it.posePhoto(female) }) }
    val step = state.step
    val guide = rememberPoseGuideState(step, onLocked = { viewModel.onPoseLocked(step) })

    Box(Modifier.fillMaxSize()) {
        // The camera is running: the screen stays awake.
        com.squeeze.app.ui.components.KeepScreenOn()
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        LaunchedEffect(Unit) {
            val file = viewModel.videoFile
            val provider = CameraStart().open(context) ?: return@LaunchedEffect viewModel.noVideo()
            // Preview and frames in the same shape, so the outline sits on the body on screen.
            val wide = AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(wide).build())
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val recorder = Recorder.Builder()
                .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                .build()
            val video = VideoCapture.withOutput(recorder)
            // First at the video's own size, so a live frame can be a pose's photo and the video
            // need not be opened again; then smaller, which still guides and measures.
            val sizes = listOf(Size(1280, 720), Size(640, 360))
            fun analysis(size: Size) = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(wide)
                        .setResolutionStrategy(
                            ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                        )
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            val main = ContextCompat.getMainExecutor(context)
            val lastFrame = longArrayOf(0L)
            fun ImageAnalysis.follow() = setAnalyzer(executor) { proxy ->
                val now = SystemClock.uptimeMillis()
                var frame: Bitmap? = null
                var rotation = 0
                try {
                    // About 12 frames a second is plenty for the outline.
                    if (now - lastFrame[0] >= FRAME_GAP_MS) {
                        lastFrame[0] = now
                        frame = runCatching { proxy.toBitmap() }.getOrNull()
                        rotation = proxy.imageInfo.rotationDegrees
                    }
                } finally {
                    proxy.close()
                }
                val raw = frame ?: return@setAnalyzer
                // The front camera's preview is a mirror: the frame is mirrored the same way.
                val read = runCatching {
                    if (viewModel.harvesting) {
                        // Judged as the camera saw it, then turned round for the mirror on screen.
                        val upright = raw.uprightAndMirrored(rotation, mirror = false)
                        if (upright !== raw) raw.recycle()
                        val shape = upright.width.toFloat() / upright.height.coerceAtLeast(1)
                        PoseFit.mirrored(viewModel.onFrame(upright, reader.value)) to shape
                    } else {
                        val upright = raw.uprightAndMirrored(rotation, mirror = true)
                        val found = pose.value.detect(upright, now)
                        val shape = upright.width.toFloat() / upright.height.coerceAtLeast(1)
                        if (upright !== raw) upright.recycle()
                        raw.recycle()
                        found to shape
                    }
                }.getOrNull()
                val (found, aspect) = read ?: return@setAnalyzer
                main.execute {
                    joints = found
                    frameAspect = aspect
                }
            }
            provider.unbindAll()
            // The live outline needs a third stream, which many phones cannot run beside the
            // recording. Then the recording goes on without it: the video always comes first.
            val bound = sizes.firstNotNullOfOrNull { size ->
                val stream = analysis(size)
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, video, stream)
                    stream
                }.getOrNull()
            }
            bound?.follow()
            val withFrames = bound != null
            val withVideo = withFrames || runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, video)
            }.isSuccess
            analysisBound[0] = bound
            live = withFrames
            if (!withVideo || file == null) {
                viewModel.noVideo()
            } else {
                recording = runCatching {
                    recorder.prepareRecording(context, FileOutputOptions.Builder(file).build())
                        .start(ContextCompat.getMainExecutor(context)) { event ->
                            when (event) {
                                is VideoRecordEvent.Start -> viewModel.onRecording(true)
                                is VideoRecordEvent.Finalize -> viewModel.onRecording(false)
                                else -> Unit
                            }
                        }
                }.getOrNull()
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Ink.copy(alpha = 0.75f), 0.22f to Color.Transparent, 0.52f to Color.Transparent, 0.78f to Ink.copy(alpha = 0.96f)),
            ),
        )
        // The coach in this pose over the whole screen, with the joints to match and your outline.
        PoseGuideOverlay(
            photo = photo,
            targets = target,
            userJoints = joints,
            state = guide,
            mirrored = true,
            frameAspect = frameAspect,
            live = live,
            muscles = PoseFit.muscles(step),
        )
        Column(Modifier.statusBarsPadding().padding(top = 56.dp, start = 16.dp, end = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val at = VideoCheck.steps.indexOf(state.step)
                VideoCheck.steps.forEachIndexed { i, _ ->
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(99.dp)).background(
                            when {
                                VideoCheck.steps[i] in state.readSteps || i < at && !live -> Green
                                i < at -> Color(0xFFFFD58A)
                                i == at && guide.locked -> Green
                                i == at -> Color.White
                                else -> Color.White.copy(alpha = 0.25f)
                            },
                        ),
                    )
                }
            }
            Text(
                state.cue,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.5.sp,
                modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Color(0x4736A0FF)).padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).fillMaxWidth()
                .clip(RoundedCornerShape(24.dp)).background(Panel.copy(alpha = 0.6f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp)).padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // With live frames the match ring leads; without them, the pose's icon.
                if (live && guide.active) {
                    PoseMatchRing(guide, size = 54.dp)
                } else {
                    com.squeeze.app.ui.components.PremiumIcon(PoseIcons.of(state.step), size = 54.dp)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Pose %d of %d".format(VideoCheck.steps.indexOf(state.step) + 1, VideoCheck.steps.size), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Text(state.step.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    val nudge = if (live) guide.nudgeText else null
                    if (nudge != null) {
                        Text(
                            nudge,
                            color = if (guide.holding) PoseGuideColors.Green else Color(0xFFFFD58A),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            modifier = Modifier.padding(top = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                    val sweep = (state.holdProgress * 360).toFloat()
                    Canvas(Modifier.fillMaxSize()) {
                        drawArc(Color.White.copy(alpha = 0.12f), -90f, 360f, false, style = Stroke(10f))
                        // Beside the match ring, the pose's clock steps back to white.
                        drawArc(if (live) Color.White.copy(alpha = 0.7f) else Green, -90f, sweep, false, style = Stroke(10f, cap = StrokeCap.Round))
                    }
                    androidx.compose.material3.Text(
                        "${state.secondsLeft}",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            WhiteButton(
                if (state.step == VideoCheck.steps.last()) "Finish and analyse" else "Next pose",
                onClick = { viewModel.advance() },
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(if (live) "Green means seen. Your report builds while you pose." else "Follow the coach's calls. Your video is read when you finish.", color = Color(0xFF7F8FB2), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp).fillMaxWidth())
        }
    }
}

@Composable
private fun Analysing(state: VideoCheckUi) {
    val done = state.analysed
    val steps = listOf(
        "Reading each pose of your video",
        "Measuring neck, waist and hips from every angle",
        "Reading every muscle across the video",
        "Symmetry and posture",
        "Your judges' card",
    )
    Column(Modifier.fillMaxSize().padding(top = 110.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        com.squeeze.app.ui.components.OrbitLoader(size = 64.dp)
        Text("Analysing your video", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 22.dp))
        Text("It all stays on your phone", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        if (done == 0 && state.posesToRead > 0) {
            Text(
                com.squeeze.app.i18n.tr("Reading pose {0} of {1}")
                    .replace("{0}", "${state.poseRead.coerceIn(1, state.posesToRead)}")
                    .replace("{1}", "${state.posesToRead}"),
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            val share = if (state.framesTotal > 0) state.framesRead.toFloat() / state.framesTotal else 0f
            Box(
                Modifier.padding(top = 10.dp).fillMaxWidth(0.7f).height(6.dp).clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.1f)),
            ) {
                Box(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(Green))
            }
            state.secondsToGo?.let { left ->
                Text(
                    if (left <= 5) {
                        com.squeeze.app.i18n.tr("Almost done")
                    } else {
                        com.squeeze.app.i18n.tr("About {0} seconds left").replace("{0}", "$left")
                    },
                    color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Column(Modifier.padding(top = 22.dp).fillMaxWidth()) {
            steps.forEachIndexed { i, line ->
                val ok = i < done
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(if (ok) Green.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) { androidx.compose.material3.Text(if (ok) "✓" else "${i + 1}", color = if (ok) Green else Muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                    Text(line, color = if (ok) Color.White else Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun Report(state: VideoCheckUi, onSave: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
                .padding(top = 56.dp, start = 16.dp, end = 16.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ReportBody(
                bodyFat = state.estimate?.percent,
                error = state.estimate?.standardErrorPercent,
                calibrated = state.estimate?.calibrated == true,
                photos = VideoCheck.steps.mapNotNull { s -> state.photos[s]?.let { s to it } },
                video = null,
            )
            ChangesCard(state.changes)
            state.judges?.let { JudgesCardView(it) }
            PoseMarksCard(state.marks)
            state.report?.let { PhysiqueCard(it, posture = state.posture) }
        }
        WhiteButton(
            if (state.saving) "Saving" else "Save to my records",
            { if (!state.saving) onSave() },
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        )
    }
}

/** The top of a report, shared by the fresh result and a saved record. */
@Composable
internal fun ReportBody(
    bodyFat: Double?,
    error: Double?,
    calibrated: Boolean,
    photos: List<Pair<VideoCheck.Step, Bitmap>>,
    video: (@Composable () -> Unit)?,
) {
    val viewer = rememberPhotoViewer()
    if (bodyFat != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawArc(Color.White.copy(alpha = 0.08f), -90f, 360f, false, style = Stroke(16f))
                    drawArc(Blue, -90f, (bodyFat / 40.0 * 360.0).toFloat().coerceIn(4f, 360f), false, style = Stroke(16f, cap = StrokeCap.Round))
                }
                androidx.compose.material3.Text("%.1f%%".format(bodyFat), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(Modifier.padding(start = 14.dp)) {
                error?.let {
                    Text(
                        "Likely between %.0f and %.0f%%".format((bodyFat - it).coerceAtLeast(2.0), bodyFat + it),
                        color = Color(0xFFC9D6F0), fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    if (calibrated) "Tuned to your lab result" else "Read from your video",
                    color = Color(0xFF93C5FD), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(99.dp)).background(Blue.copy(alpha = 0.16f)).padding(horizontal = 11.dp, vertical = 6.dp),
                )
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp)),
    ) {
        video?.invoke()
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            photos.forEach { (step, bitmap) ->
                Box(Modifier.width(86.dp).height(118.dp).clip(RoundedCornerShape(14.dp)).clickable { viewer.open = bitmap }) {
                    Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Text(
                        step.label,
                        color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                        modifier = Modifier.align(Alignment.BottomStart).padding(5.dp).clip(RoundedCornerShape(99.dp))
                            .background(Ink.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text("The clearest frame of each pose, picked from the video.", color = Muted, fontSize = 11.5.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp))
    }
}

/** What moved since the last check, when more than two checks can differ by. */
@Composable
internal fun ChangesCard(changes: List<CheckChange>) {
    if (changes.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("SINCE YOUR LAST CHECK", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        changes.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (c.better) Green else Color(0xFFFFD58A)))
                Text(c.text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
            }
        }
        Text("Only changes bigger than the camera's own error are shown.", color = Muted, fontSize = 11.5.sp)
    }
}

/** Every pose as it was held, and the one thing to do better in it. */
@Composable
internal fun PoseMarksCard(marks: List<PoseMark>) {
    if (marks.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("POSE BY POSE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        marks.forEach { m ->
            val colour = if (m.score >= 85) Green else if (m.score >= 60) Blue else Color(0xFFFFD58A)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(m.step.label, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                    Text(m.note, color = Muted, fontSize = 12.sp)
                }
                Box(Modifier.width(64.dp).height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = 0.1f))) {
                    Box(Modifier.fillMaxWidth((m.score / 100f).coerceIn(0.03f, 1f)).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(colour))
                }
                androidx.compose.material3.Text(
                    "${m.score}", color = colour, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End,
                    modifier = Modifier.width(38.dp),
                )
            }
        }
    }
}

/** The judges' card: each line out of 10, and the overall score. */
@Composable
private fun JudgesCardView(card: com.squeeze.core.physique.JudgesCard) {
    val gold = Color(0xFFF5C55E)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2A1F06), Color(0xFF101A2C))))
            .border(1.5.dp, gold.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("JUDGES' CARD", color = gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                Text("Your stage score", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            }
            androidx.compose.material3.Text(
                "%.1f".format(card.overall),
                color = gold, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
            )
        }
        listOf(
            "Muscularity" to card.muscularity,
            "Conditioning" to card.conditioning,
            "Symmetry" to card.symmetry,
            "Presentation" to card.presentation,
        ).forEach { (name, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(118.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = 0.1f))) {
                    if (value != null) {
                        Box(
                            Modifier.fillMaxWidth((value / 10.0).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight()
                                .clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(Blue, gold))),
                        )
                    }
                }
                if (value != null) {
                    androidx.compose.material3.Text(
                        "%.1f".format(value),
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.width(64.dp).padding(start = 10.dp),
                    )
                } else {
                    // A line the video could not show is said plainly, not left as a dot.
                    Text(
                        "Not read",
                        color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.width(64.dp).padding(start = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Failed(why: String, onAgain: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        androidx.compose.material3.Icon(com.squeeze.app.ui.components.LineIcons.Film, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        Text(why, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
        WhiteButton("Try again", onAgain, Modifier.padding(top = 22.dp))
    }
}

@Composable
internal fun WhiteButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Ink,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(onClick = onClick).padding(vertical = 15.dp),
    )
}
