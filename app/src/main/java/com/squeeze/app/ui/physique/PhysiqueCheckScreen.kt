package com.squeeze.app.ui.physique

import com.squeeze.app.ui.components.SqueezeShape
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.db.PhysiqueCheckDao
import com.squeeze.app.data.db.PhysiqueCheckEntity
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.form.CoachGhost
import com.squeeze.app.ui.form.CoachPhoto
import com.squeeze.app.ui.form.CoachView
import com.squeeze.app.ui.form.LivePose
import com.squeeze.app.ui.form.awaitProvider
import com.squeeze.app.ui.form.uprightAndMirrored
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.core.form.Joint
import com.squeeze.core.physique.PhysiquePose
import com.squeeze.core.physique.PoseMatch
import com.squeeze.core.physique.PoseMatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import com.squeeze.app.ui.components.coachClip
import com.squeeze.app.ui.components.coachPoster
import javax.inject.Inject

/** Which coach picture leads each pose, and whether it is turned the other way. */
private fun PhysiquePose.coach(): Pair<CoachView, Boolean> = when (this) {
    PhysiquePose.FRONT -> CoachView.FRONT to false
    PhysiquePose.QUARTER -> CoachView.QUARTER to false
    PhysiquePose.SIDE -> CoachView.QUARTER to true
    PhysiquePose.BACK -> CoachView.BACK to false
}

data class PhysiqueState(
    val today: Map<PhysiquePose, Bitmap> = emptyMap(),
    val before: Map<PhysiquePose, Bitmap> = emptyMap(),
    val beforeDay: LocalDate? = null,
)

@HiltViewModel
class PhysiqueCheckViewModel @Inject constructor(
    private val checks: PhysiqueCheckDao,
    private val photos: ScanPhotoStore,
    private val clip: com.squeeze.app.scan.ClipAppearance,
    private val coach: com.squeeze.app.data.CoachRepository,
    private val profiles: com.squeeze.app.data.db.ProfileDao,
    private val deferred: com.squeeze.app.data.DeferredDeletes,
) : ViewModel() {

    private val _state = MutableStateFlow(PhysiqueState())
    val state: StateFlow<PhysiqueState> = _state.asStateFlow()

    /**
     * The live muscle read: the on-device model on the latest frame, every second or two, for
     * the groups the current pose shows. Empty until the first read lands, and for anyone the
     * muscle wordings were not calibrated on.
     */
    private val _live = MutableStateFlow<Map<com.squeeze.core.scan.MuscleGroup, Double>>(emptyMap())
    val live: StateFlow<Map<com.squeeze.core.scan.MuscleGroup, Double>> = _live.asStateFlow()

    /** Whether the muscle read runs at all; the wordings were calibrated on men's physiques. */
    private val _readsMuscles = MutableStateFlow(false)
    val readsMuscles: StateFlow<Boolean> = _readsMuscles.asStateFlow()

    @Volatile private var reading = false

    init {
        viewModelScope.launch {
            _readsMuscles.value = withContext(Dispatchers.IO) { profiles.get()?.sex == "MALE" }
        }
    }

    /** One read of the frame; dropped when the last is still running, so reads never queue. */
    fun readLive(frame: Bitmap, joints: Map<Int, Joint>, pose: PhysiquePose) {
        if (reading || !_readsMuscles.value) return
        val groups = com.squeeze.core.physique.LiveRead.groupsFor(pose)
        if (groups.isEmpty()) return
        val geometry = com.squeeze.core.physique.LiveRead.geometry(joints) ?: return
        reading = true
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val regions = com.squeeze.core.scan.PhysiqueRegions
                    .regions(geometry, frame.width.toDouble() / frame.height)
                    .filterKeys { it in groups }
                val scores = clip.readMuscles(frame, regions, augment = false)
                if (scores.isNotEmpty()) _live.value = _live.value.filterKeys { it in groups } + scores
            } finally {
                reading = false
            }
        }
    }

    /** A new pose starts with a clean read, so last pose's numbers never show under this one. */
    fun clearLive() {
        _live.value = emptyMap()
    }

    /**
     * Keeps the front pose's live read as today's physique read, so strengths and focus areas
     * follow it. Only a relaxed read is kept: flexing reads every group higher, and a week of
     * flexed reads against relaxed ones would show progress that is not there.
     */
    fun keepFrontRead() {
        val scores = _live.value
        if (scores.isEmpty()) return
        viewModelScope.launch {
            val goal = withContext(Dispatchers.IO) { profiles.get()?.goal }
                ?.let { runCatching { com.squeeze.core.model.Goal.valueOf(it) }.getOrNull() }
                ?: com.squeeze.core.model.Goal.HYPERTROPHY
            coach.savePhysique(today, goal, scores)
        }
    }

    private val today get() = LocalDate.now().toEpochDay()

    /** Saves one pose, replacing today's photo of the same pose if there is one. */
    fun save(pose: PhysiquePose, photo: Bitmap) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val id = photos.save(photo) ?: return@withContext
                checks.forDay(today).filter { it.pose == pose.name }.forEach { photos.delete(it.photoId) }
                checks.remove(today, pose.name)
                checks.insert(PhysiqueCheckEntity(epochDay = today, pose = pose.name, photoId = id))
            }
            _state.value = _state.value.copy(today = _state.value.today + (pose to photo))
        }
    }

    fun load() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val day = today
                val now = decode(checks.forDay(day))
                val beforeDay = checks.dayBefore(day)
                val before = beforeDay?.let { decode(checks.forDay(it)) }.orEmpty()
                PhysiqueState(now, before, beforeDay?.let(LocalDate::ofEpochDay))
            }
            _state.value = loaded
        }
    }

    /** Today's rows taken out by [deleteToday], kept for its Undo. */
    private var removed: List<PhysiqueCheckEntity> = emptyList()
    private var removedMarks: Set<String> = emptySet()

    /**
     * Deletes today's check: the rows go now, the encrypted photos are held for the Undo window
     * (see DeferredDeletes) and go in [finishDelete], or on the next start if the app stops first.
     */
    fun deleteToday() {
        viewModelScope.launch {
            val rows = withContext(Dispatchers.IO) { checks.forDay(today) }
            val marks = rows.map { com.squeeze.app.data.DeferredDeletes.PHOTO_KEY + it.photoId }.toSet()
            deferred.hold(marks)
            withContext(Dispatchers.IO) { rows.forEach { checks.remove(it.epochDay, it.pose) } }
            removed = rows
            removedMarks = marks
            _state.value = _state.value.copy(today = emptyMap())
        }
    }

    /** Undo for [deleteToday]: the rows come back and the photos with them. */
    fun undoDelete() {
        val rows = removed
        val marks = removedMarks
        removed = emptyList()
        removedMarks = emptySet()
        deferred.release(marks)
        // Outside the screen's scope: an Undo tapped after leaving still puts the rows back, so
        // no photo is left on disk without its row.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO).launch {
            rows.forEach { row -> runCatching { checks.insert(row) } }
            withContext(Dispatchers.Main) { load() }
        }
    }

    /** The Undo window closed: the held photos go now. */
    fun finishDelete() {
        val marks = removedMarks
        removed = emptyList()
        removedMarks = emptySet()
        if (marks.isNotEmpty()) deferred.commit(marks)
    }

    private fun decode(rows: List<PhysiqueCheckEntity>): Map<PhysiquePose, Bitmap> =
        rows.mapNotNull { row ->
            val pose = runCatching { PhysiquePose.valueOf(row.pose) }.getOrNull() ?: return@mapNotNull null
            photos.load(row.photoId)?.let { pose to it }
        }.toMap()
}

private enum class Stage { INTRO, LIVE, DONE }

/**
 * The weekly physique check: four set poses, each led by the coach figure standing in the camera
 * view. A voice talks the user into the pose, and the photo takes itself after a short hold, so
 * the phone can stay propped up across the room. The same poses at the same distance every week
 * is what makes the photos worth comparing.
 *
 * Photos are encrypted and kept on this phone only.
 */
@Composable
fun PhysiqueCheckScreen(onDone: () -> Unit = {}, viewModel: PhysiqueCheckViewModel = hiltViewModel()) {
    com.squeeze.app.ui.components.SecureScreen()
    var stage by remember { mutableStateOf(Stage.INTRO) }
    val context = LocalContext.current
    LaunchedEffect(stage) { if (stage != Stage.LIVE) viewModel.load() }
    when (stage) {
        Stage.INTRO -> IntroStep(onStart = { stage = Stage.LIVE }, onClose = onDone)
        Stage.LIVE -> LiveStep(
            viewModel = viewModel,
            onCaptured = { pose, photo ->
                viewModel.save(pose, photo)
                com.squeeze.app.notify.Reminders.notePhysiqueCheck(context)
            },
            onFinish = { stage = Stage.DONE },
        )
        Stage.DONE -> {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val notice = com.squeeze.app.ui.components.LocalNotice.current
            DoneStep(
                state = state,
                onRetake = { stage = Stage.LIVE },
                onDelete = {
                    viewModel.deleteToday()
                    notice.show(
                        "Today's photos deleted",
                        "Undo",
                        onAction = viewModel::undoDelete,
                        onExpire = viewModel::finishDelete,
                    )
                },
                onDone = onDone,
            )
        }
    }
}

/**
 * The pose's name on screen. "Back" alone is the app's word for going back, and in Arabic that
 * is a different word from the back of the body, so the pose gets a name of its own.
 */
private fun PhysiquePose.shown(): String = if (this == PhysiquePose.BACK) "Back view" else label

/**
 * What the check is, in the same dark glass as the live read it opens: the coach with a sample
 * of that read over him, the three things it does, the four poses and the one-time setup.
 */
@Composable
private fun IntroStep(onStart: () -> Unit, onClose: () -> Unit) {
    val glass = Color(0x14FFFFFF)
    val line = Color(0x1FFFFFFF)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF050B18))
            .background(Brush.radialGradient(listOf(Color(0x5236A0FF), Color.Transparent), radius = 900f)),
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "● PHYSIQUE CHECK · LIVE",
                    color = Color(0xFF8DB3FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.Text(
                    "✕",
                    color = Color.White,
                    fontSize = 18.sp,
                    modifier = Modifier.clip(SqueezeShape.Pill).clickable(onClick = onClose).padding(8.dp),
                )
            }
            Text("Your physique, read live", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
            Text(
                "Every muscle scored as you pose, with symmetry and posture. Hold, and the photo takes itself.",
                color = Color(0xFFC9D6F0),
                fontSize = 14.sp,
            )

            // The coach, with a sample of the live read laid over him.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(SqueezeShape.Sheet)
                    .background(Color(0xFF0B1A3E)),
            ) {
                com.squeeze.app.ui.components.CoachClip(
                    com.squeeze.app.R.raw.coach_pose_front,
                    Modifier.fillMaxSize(),
                    poster = com.squeeze.app.R.drawable.coach2_front,
                )
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color(0xCC050B18)))))
                listOf(
                    Triple("Shoulders 72", Color(0xFF4ADE80), Alignment.TopStart),
                    Triple("Chest 64", Color(0xFF60A5FA), Alignment.TopEnd),
                    Triple("Arms 58", Color(0xFF60A5FA), Alignment.CenterStart),
                    Triple("Abs 41", Color(0xFFFDBA74), Alignment.CenterEnd),
                ).forEach { (label, colour, at) ->
                    Text(
                        label,
                        color = colour,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .align(at)
                            .padding(horizontal = 14.dp, vertical = 40.dp)
                            .clip(SqueezeShape.Chip)
                            .background(Color(0x99050B18))
                            .border(1.dp, line, SqueezeShape.Chip)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LiveTile("94%", "pose match", Color(0xFF4ADE80), Modifier.weight(1f))
                    LiveTile("96%", "symmetry", Color.White, Modifier.weight(1f))
                    LiveTile(com.squeeze.app.i18n.tr("Level"), "posture", Color.White, Modifier.weight(1f))
                }
            }

            listOf(
                com.squeeze.app.ui.components.LineIcons.Insights to "Every muscle scored live, refreshed as you hold",
                com.squeeze.app.ui.components.LineIcons.Scale to "Left against right, and which shoulder sits higher",
                com.squeeze.app.ui.components.LineIcons.Camera to "Four photos that take themselves, same every week",
            ).forEach { (icon, line1) ->
                Row(
                    Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(glass).border(1.dp, line, SqueezeShape.Panel).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.squeeze.app.ui.components.PremiumIcon(icon, size = 36.dp)
                    Text(line1, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhysiquePose.entries.forEach { pose ->
                    Box(
                        Modifier.weight(1f).aspectRatio(0.66f).clip(SqueezeShape.Tile),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        androidx.compose.foundation.Image(
                            androidx.compose.ui.res.painterResource(pose.coachPoster()),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Text(
                            pose.shown(),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth().background(Color(0x99000000)).padding(vertical = 4.dp),
                        )
                    }
                }
            }

            Column(
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(glass).border(1.dp, line, SqueezeShape.Panel).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("SET UP ONCE, SAME EVERY WEEK", color = Color(0xFF7F8FB2), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                Text("1. Phone at hip height, 2 to 3 metres away.", color = Color.White, fontSize = 14.sp)
                Text("2. Same spot, same light, fitted clothes.", color = Color.White, fontSize = 14.sp)
                Text("3. Sound up or earbuds in. Follow your coach.", color = Color.White, fontSize = 14.sp)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Panel)
                    .background(Color.White)
                    .clickable(onClick = onStart)
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Start", color = Color(0xFF0B1B3F), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
            Text(
                "Photos are encrypted and stay on this phone.",
                color = Color(0xFF93A3C4),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun LiveStep(viewModel: PhysiqueCheckViewModel, onCaptured: (PhysiquePose, Bitmap) -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // After a permanent "Don't allow", the button opens the settings page instead.
    val camera = com.squeeze.app.ui.scan.rememberCameraAccess()
    val allowed = camera.granted
    LaunchedEffect(Unit) { if (!camera.granted) camera.request() }

    var index by remember { mutableIntStateOf(0) }
    val pose = PhysiquePose.entries[index.coerceAtMost(PhysiquePose.entries.lastIndex)]
    var joints by remember { mutableStateOf<Map<Int, Joint>>(emptyMap()) }
    var match by remember { mutableStateOf<PoseMatch?>(null) }
    var frameAspect by remember { mutableStateOf(3f / 4f) }
    var front by remember { mutableStateOf(true) }
    var holdFrom by remember { mutableStateOf<Long?>(null) }
    var count by remember { mutableIntStateOf(0) }
    var captured by remember { mutableStateOf(false) }
    // Matching waits until the instructions for a new pose have been said.
    var listenFrom by remember { mutableStateOf(0L) }
    // Relaxed or flexed: said on screen beside the read, and only a relaxed read is kept.
    var flexed by remember { mutableStateOf(false) }
    val live by viewModel.live.collectAsStateWithLifecycle()
    val readsMuscles by viewModel.readsMuscles.collectAsStateWithLifecycle()
    val currentPose by androidx.compose.runtime.rememberUpdatedState(pose)
    var lastRead by remember { mutableStateOf(0L) }

    val voice = remember { VoiceGuide(context) }
    val detector = remember { LivePose(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    // Capped near 3 MP: the photo is for comparing week to week on a phone screen.
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(
                androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        androidx.camera.core.resolutionselector.ResolutionStrategy(
                            android.util.Size(2048, 1536),
                            androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                        ),
                    )
                    .build(),
            )
            .build()
    }
    DisposableEffect(Unit) {
        onDispose {
            voice.shutdown()
            executor.execute { detector.close() }
            executor.shutdown()
        }
    }

    // Each new pose: say what it is, then start listening.
    LaunchedEffect(index) {
        if (index > PhysiquePose.entries.lastIndex) {
            voice.say("All done. Great work.", force = true)
            delay(1200)
            onFinish()
            return@LaunchedEffect
        }
        captured = false
        holdFrom = null
        count = 0
        viewModel.clearLive()
        delay(if (index == 0) 900 else 1500)
        voice.say("Pose ${index + 1}. ${pose.label}. ${pose.intro}", force = true)
        listenFrom = SystemClock.elapsedRealtime() + 3500
    }

    val shutterView = androidx.compose.ui.platform.LocalView.current
    fun takePhoto() {
        val current = pose
        val mirror = front
        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = runCatching { image.toBitmap() }.getOrNull()
                    val rotation = image.imageInfo.rotationDegrees
                    image.close()
                    // Shrunk on this thread before it is turned, so only one small copy lives on.
                    val small = bitmap?.let { com.squeeze.app.scan.PhotoLoader.shrink(it, 1600) } ?: return
                    val upright = small.uprightAndMirrored(rotation, mirror)
                    if (upright !== small) small.recycle()
                    ContextCompat.getMainExecutor(context).execute {
                        // One shutter, for a photo that was actually taken.
                        com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.SHUTTER)
                        com.squeeze.app.ui.components.Haptics.confirm(shutterView)
                        onCaptured(current, upright)
                    }
                }

                override fun onError(exception: ImageCaptureException) = Unit
            },
        )
    }

    // Judge each new set of landmarks: talk the user into the pose, then hold, then capture.
    LaunchedEffect(joints) {
        if (captured || index > PhysiquePose.entries.lastIndex) return@LaunchedEffect
        val now = SystemClock.elapsedRealtime()
        if (now < listenFrom) return@LaunchedEffect
        val m = PoseMatcher.match(pose, joints)
        match = m
        if (!m.ok) {
            holdFrom = null
            count = 0
            // Out of the pose, the last read no longer describes what is in frame.
            viewModel.clearLive()
            m.cue?.let { voice.say(it) }
            return@LaunchedEffect
        }
        val start = holdFrom ?: now.also {
            holdFrom = it
            voice.say("Perfect. Hold still.", force = true)
        }
        val left = HOLD_SECONDS - ((now - start) / 1000).toInt()
        if (left in 1 until HOLD_SECONDS && left != count) {
            count = left
            voice.say(if (left == 2) "Two" else "One", force = true)
        }
        if (now - start >= HOLD_SECONDS * 1000L) {
            captured = true
            takePhoto()
            if (pose == PhysiquePose.FRONT && !flexed) viewModel.keepFrontRead()
            voice.say(if (index < PhysiquePose.entries.lastIndex) "Got it." else "Got it. That is all four.", force = true)
        }
    }

    // Move on a moment after the photo, outside the per frame effect so new frames don't cancel it.
    LaunchedEffect(captured) {
        if (captured) {
            delay(700)
            index++
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0A1222))) {
        if (allowed) {
            val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
            // The camera is running: the screen stays awake.
            com.squeeze.app.ui.components.KeepScreenOn()
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

            LaunchedEffect(front) {
                val provider = awaitProvider(context)
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val frame = runCatching { proxy.toBitmap() }.getOrNull()
                    val rotation = proxy.imageInfo.rotationDegrees
                    proxy.close()
                    if (frame == null) return@setAnalyzer
                    val upright = frame.uprightAndMirrored(rotation, mirror = front)
                    val found = detector.detect(upright, SystemClock.uptimeMillis())
                    ContextCompat.getMainExecutor(context).execute {
                        frameAspect = upright.width.toFloat() / upright.height
                        joints = found
                        // The muscle read, every second and a half on the latest frame.
                        val t = SystemClock.elapsedRealtime()
                        // Only once the pose matches: with half the body out of frame the crops
                        // land on the wall and the room, and read as muscles that are not there.
                        if (t - lastRead >= LIVE_READ_MS && found.isNotEmpty() && match?.ok == true) {
                            lastRead = t
                            viewModel.readLive(upright, found, currentPose)
                        }
                    }
                }
                provider.unbindAll()
                runCatching {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                        capture,
                    )
                }
            }

            // The coach figure: the pose to match.
            val (view, mirrored) = pose.coach()
            CoachGhost(
                view = view,
                matched = match?.ok == true,
                mirrored = mirrored,
                modifier = Modifier.align(Alignment.Center).fillMaxHeight(0.62f).aspectRatio(0.67f).padding(top = 40.dp),
            )

            // A pulsing marker on the part of the body to fix.
            val pulse = rememberInfiniteTransition(label = "fix pulse")
            val ring by pulse.animateFloat(1f, 2.2f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "ring")
            val fixJoint = match?.fix?.let { joints[it] }
            Canvas(Modifier.fillMaxSize()) {
                val p = fixJoint ?: return@Canvas
                val viewAspect = size.width / size.height
                val (w, h) = if (frameAspect > viewAspect) size.width to size.width / frameAspect else size.height * frameAspect to size.height
                val at = Offset((size.width - w) / 2 + p.x.toFloat() * w, (size.height - h) / 2 + p.y.toFloat() * h)
                drawCircle(Color(0xFFF59E0B), 14.dp.toPx(), at)
                drawCircle(Color(0xFFFBBF24).copy(alpha = (2.2f - ring) / 1.2f), 14.dp.toPx() * ring, at, style = Stroke(3.dp.toPx()))
            }

            // The coach showing this pose, beside the camera view.
            com.squeeze.app.ui.components.CoachClip(
                pose.coachClip(),
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp)
                    .width(84.dp)
                    .height(150.dp)
                    .clip(SqueezeShape.Tile)
                    .border(1.dp, Color(0x40FFFFFF), SqueezeShape.Tile),
                poster = pose.coachPoster(),
            )
        } else {
            Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (camera.blocked) "Allow the camera in Settings for the physique check." else "The physique check needs the camera.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                TextButton(onClick = camera::request) { Text(if (camera.blocked) "Open settings" else "Allow camera") }
            }
        }

        // Top: progress and the pose.
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "● PHYSIQUE CHECK",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(SqueezeShape.Pill).background(Color(0x99050B18)).padding(horizontal = 11.dp, vertical = 7.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Flip camera",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(Color(0x99050B18))
                        .clickable { front = !front }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                PhysiquePose.entries.forEachIndexed { i, _ ->
                    Box(
                        Modifier.width(30.dp).height(6.dp).clip(SqueezeShape.Pill).background(
                            when {
                                i < index -> Color(0xFF4ADE80)
                                i == index -> Color.White
                                else -> Color(0x33FFFFFF)
                            },
                        ),
                    )
                }
            }
            Text(
                "Pose ${(index + 1).coerceAtMost(PhysiquePose.entries.size)} of ${PhysiquePose.entries.size} · match the coach",
                color = Color(0xFFC9D6F0),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
            Text(
                pose.shown(),
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            val m = match
            val text = when {
                m == null -> pose.intro
                m.ok -> "Perfect. Hold still."
                else -> m.cue ?: pose.intro
            }
            Text(
                "“$text”",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(SqueezeShape.Panel)
                    .background(if (m?.ok == true) Color(0xE016A34A) else Color(0xEBD97706))
                    .padding(12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        // Bottom: hold ring and controls.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x400A1222), Color(0x800A1222))))
                .padding(18.dp),
        ) {
            val metrics = remember(joints, match) {
                com.squeeze.core.physique.LiveRead.metrics(joints, match?.ok == true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                listOf(false to "Relaxed", true to "Flexed").forEach { (isFlex, label) ->
                    val on = flexed == isFlex
                    Text(
                        label,
                        color = if (on) Color(0xFF050B18) else Color(0xFFC9D6F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(SqueezeShape.Pill)
                            .background(if (on) Color.White else Color(0x99050B18))
                            .border(1.dp, if (on) Color.Transparent else Color(0x33FFFFFF), SqueezeShape.Pill)
                            .clickable { flexed = isFlex }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    )
                }
            }
            LiveReadCard(metrics = metrics, live = live, readsMuscles = readsMuscles, pose = pose)
            val start = holdFrom
            val progress = if (captured) 1f else if (start == null) 0f else ((SystemClock.elapsedRealtime() - start) / (HOLD_SECONDS * 1000f)).coerceIn(0f, 1f)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color(0x26FFFFFF), style = Stroke(6.dp.toPx()))
                        drawArc(Color(0xFF4ADE80), -90f, 360f * progress, useCenter = false, style = Stroke(6.dp.toPx()))
                    }
                    Text(
                        when {
                            captured -> "✓"
                            start == null -> "·"
                            else -> "${count.takeIf { it > 0 } ?: HOLD_SECONDS}"
                        },
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Text(
                    if (start == null) "Strike the pose. The countdown starts itself." else "Hold still. The photo takes itself.",
                    color = Color(0xFFC9D6F0),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 14.dp).weight(1f),
                )
            }
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { if (!captured) index++ }, modifier = Modifier.weight(1f)) { Text("Skip pose", color = Color.White) }
                OutlinedButton(onClick = onFinish, modifier = Modifier.weight(1f)) { Text("Finish", color = Color.White) }
            }
        }
    }
}

private const val HOLD_SECONDS = 3

/** How often the muscle read runs: often enough to feel live, rare enough to keep the phone cool. */
private const val LIVE_READ_MS = 1500L

/**
 * The live read: four numbers from the pose on every frame, and each muscle's score from the
 * on-device model as it lands.
 */
@Composable
private fun LiveReadCard(
    metrics: com.squeeze.core.physique.LiveMetrics,
    live: Map<com.squeeze.core.scan.MuscleGroup, Double>,
    readsMuscles: Boolean,
    pose: PhysiquePose,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            // Glass, not a wall: the body stays visible behind the read.
            .background(Color(0x590E1628))
            .border(1.dp, Color(0x1FFFFFFF), SqueezeShape.Card)
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LiveTile("${metrics.match}%", "pose match", if (metrics.match >= 90) Color(0xFF4ADE80) else Color(0xFFFDBA74), Modifier.weight(1f))
            LiveTile(metrics.symmetry?.let { "$it%" } ?: "·", "symmetry", Color.White, Modifier.weight(1f))
            LiveTile(metrics.shoulderToHip?.let { "%.2f".format(it) } ?: "·", "shoulder/hip", Color.White, Modifier.weight(1f))
            LiveTile(
                when (metrics.level) {
                    true -> com.squeeze.app.i18n.tr("Level")
                    false -> com.squeeze.app.i18n.tr(if ((metrics.shoulderTiltDegrees ?: 0.0) > 0) "Left high" else "Right high")
                    null -> "·"
                },
                "posture",
                if (metrics.level == false) Color(0xFFFDBA74) else Color.White,
                Modifier.weight(1f),
            )
        }
        val groups = com.squeeze.core.physique.LiveRead.groupsFor(pose)
        if (readsMuscles && groups.isNotEmpty()) {
            Text(
                "LIVE READ",
                color = Color(0xFF7F8FB2),
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
            )
            if (live.isEmpty()) {
                Text(
                    "Step back until the coach matches you. The read starts then.",
                    color = Color(0xFFC9D6F0),
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (live.isNotEmpty()) com.squeeze.core.scan.MuscleGroup.entries.filter { it in groups }.forEach { group ->
                val score = live[group]
                val value = ((score ?: 0.0) * 100).toInt()
                val colour = when {
                    score == null -> Color(0x33FFFFFF)
                    value >= 65 -> Color(0xFF4ADE80)
                    value >= 45 -> Color(0xFF60A5FA)
                    else -> Color(0xFFFDBA74)
                }
                val fill by androidx.compose.animation.core.animateFloatAsState((score ?: 0.0).toFloat(), tween(600), label = "live")
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                    Text(group.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(84.dp))
                    Box(Modifier.weight(1f).height(7.dp).clip(SqueezeShape.Pill).background(Color(0x1AFFFFFF))) {
                        Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).fillMaxHeight().clip(SqueezeShape.Pill).background(colour))
                    }
                    androidx.compose.material3.Text(
                        score?.let { "$value" } ?: "…",
                        color = colour,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(30.dp),
                    )
                }
            }
        } else if (readsMuscles) {
            Text(
                "Muscles are read from the front and back. This pose is for the photo.",
                color = Color(0xFF93A3C4),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun LiveTile(value: String, label: String, colour: Color, modifier: Modifier) {
    Column(
        modifier
            .clip(SqueezeShape.Tile)
            .background(Color(0x1FFFFFFF))
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        androidx.compose.material3.Text(value, color = colour, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, color = Color(0xFF93A3C4), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun DoneStep(state: PhysiqueState, onRetake: () -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var comparing by remember { mutableStateOf(false) }
    val format = remember { DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale()) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Card)
                .background(Brush.linearGradient(listOf(Color(0xFF2F8CFF), Color(0xFF0E4BD8), Color(0xFF081C45))))
                .padding(18.dp),
        ) {
            Text("PHYSIQUE CHECK · TODAY", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (state.today.isEmpty()) "No poses saved" else if (state.today.size == 1) "1 pose captured" else "${state.today.size} poses captured",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "Same poses, same distance, every week.",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 13.sp,
            )
        }

        if (state.beforeDay != null && state.today.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "Today", true to "Compare with ${state.beforeDay.format(format)}").forEach { (value, label) ->
                    val on = comparing == value
                    Text(
                        label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (on) Color.White else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(SqueezeShape.Pill)
                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Pill)
                            .clickable { comparing = value }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        val shown = PhysiquePose.entries.filter { it in state.today }
        if (comparing) {
            shown.forEach { pose ->
                Text(pose.shown().uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoTile(state.before[pose], state.beforeDay?.format(format) ?: "Before", Modifier.weight(1f))
                    PhotoTile(state.today[pose], "Today", Modifier.weight(1f))
                }
            }
        } else {
            shown.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { pose -> PhotoTile(state.today[pose], pose.shown(), Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Tile)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Tile)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(com.squeeze.app.ui.components.LineIcons.Lock, contentDescription = null, tint = com.squeeze.app.ui.components.Ink.accent, modifier = Modifier.size(18.dp))
            Text("Encrypted on this phone. Only you can see them.", style = MaterialTheme.typography.bodySmall)
        }

        PrimaryButton(text = "Done", onClick = onDone)
        OutlinedButton(onClick = onRetake, modifier = Modifier.fillMaxWidth()) { Text("Retake") }
        if (state.today.isNotEmpty()) {
            // One tap: Undo in the notice brings them back.
            TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text("Delete today's photos", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun PhotoTile(photo: Bitmap?, label: String, modifier: Modifier = Modifier) {
    val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()
    Box(
        modifier
            .aspectRatio(0.75f)
            .clip(SqueezeShape.Tile)
            .background(Color(0xFF0B1A3E))
            .then(if (photo != null) Modifier.clickable { viewer.open = photo } else Modifier),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (photo != null) {
            Image(photo.asImageBitmap(), contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("No photo", color = Color(0xFF8FA6D1), fontSize = 12.sp, modifier = Modifier.align(Alignment.Center))
        }
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(6.dp).clip(CircleShape).background(Color(0x66000000)).padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
