package com.squeeze.app.ui.form

import com.squeeze.core.text.latinDigits

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.lifecycle.viewModelScope
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.core.form.FormAnalyzer
import com.squeeze.core.form.FormExercise
import com.squeeze.core.form.FormUpdate
import com.squeeze.core.form.Joint
import com.squeeze.core.form.RepResult
import com.squeeze.core.workout.LoggedSet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/** The names the plan, the ladders and the gym library use for each form coach exercise. */
private fun aliases(exercise: FormExercise): List<String> = when (exercise) {
    FormExercise.SQUAT -> listOf("Squat", "Bodyweight squat", "Box squat", "Air squat")
    FormExercise.PUSH_UP -> listOf("Push-up", "Push-Up")
    FormExercise.BICEP_CURL -> listOf("Dumbbell Curl", "Bicep curl", "Biceps curl")
}

@HiltViewModel
class FormCoachViewModel @Inject constructor(
    private val coach: CoachRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
) : ViewModel() {
    /** The name each exercise is logged under: the one this week's plan uses, so sets count there. */
    private val logNames = mutableMapOf<FormExercise, String>()

    /** The teen program: every set stops with reps left in the tank. */
    var teen by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch { teen = runCatching { coach.isTeen() }.getOrDefault(false) }
    }

    private fun logName(exercise: FormExercise): String = logNames[exercise] ?: aliases(exercise).first()

    /**
     * The top of the rep range this week's plan gives the exercise, or ten when it has none.
     * The plan's own name for it is matched without regard to case, and remembered for logging.
     */
    suspend fun targetReps(exercise: FormExercise): Int = runCatching {
        val names = aliases(exercise).map { it.lowercase() }
        val item = coach.week()?.days.orEmpty().asSequence().flatMap { it.sessions }.flatMap { it.items }
            .firstOrNull { it.name.lowercase() in names && it.prescription != null }
        item?.let { logNames[exercise] = it.name }
        item?.prescription?.reps?.last
    }.getOrNull()?.takeIf { it in 3..20 } ?: 10

    /** Reps in the tank to log: the teen minimum for teens, unknown otherwise. */
    private fun rir(): Int? = if (teen) com.squeeze.core.model.Teen.MIN_RIR else null

    /** Saves the set to today's workout log. Bodyweight moves are logged at 0 kg. */
    fun save(exercise: FormExercise, reps: Int, weightKg: Double) {
        if (reps <= 0) return
        viewModelScope.launch {
            val group = runCatching { com.squeeze.core.program.MuscleGroup.valueOf(exercise.muscleGroup) }.getOrNull()
            coach.logSet(logName(exercise), group, LoggedSet(weightKg, reps, rir()))
        }
    }

    /** When the coached session began, for its minutes in the activity log. */
    private val startedAt = SystemClock.elapsedRealtime()
    private var finishing = false

    /**
     * Saves the last set, then logs the whole session as a strength workout and checks it for
     * personal records, so it counts toward the week like any logged workout. [onSaved] runs
     * once everything is stored; a second tap meanwhile is ignored.
     */
    fun finish(exercise: FormExercise, reps: Int, weightKg: Double, onSaved: () -> Unit) {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            if (reps > 0) {
                val group = runCatching { com.squeeze.core.program.MuscleGroup.valueOf(exercise.muscleGroup) }.getOrNull()
                coach.logSet(logName(exercise), group, LoggedSet(weightKg, reps, rir()))
            }
            val minutes = ((SystemClock.elapsedRealtime() - startedAt) / 60_000L).toInt().coerceIn(1, 180)
            coach.logSession(
                com.squeeze.core.workout.Sport.STRENGTH,
                exercise.label,
                minutes,
                com.squeeze.core.workout.Intensity.MODERATE,
                null,
            )
            // The log will not offer to save these sets again as another session.
            com.squeeze.app.ui.log.FinishMarks.mark(context, coach.todaysSets().maxOfOrNull { it.id } ?: 0L)
            coach.celebrateRecords(coach.workoutSummary().records)
            onSaved()
        }
    }
}

private enum class Stage { PICK, LIVE, DONE }

/**
 * Live form coaching: the camera tracks the body on this phone, counts reps and a voice gives
 * one short cue per rep. Frames are read and dropped.
 */
@Composable
fun FormCoachScreen(onDone: () -> Unit = {}, viewModel: FormCoachViewModel = hiltViewModel()) {
    var stage by remember { mutableStateOf(Stage.PICK) }
    var exercise by remember { mutableStateOf(FormExercise.SQUAT) }
    var analyzer by remember { mutableStateOf(FormAnalyzer(FormExercise.SQUAT)) }
    var set by remember { mutableIntStateOf(1) }
    var target by remember { mutableIntStateOf(10) }
    LaunchedEffect(exercise) { target = viewModel.targetReps(exercise) }

    // At the end of each set the coach sums it up: how clean the reps were.
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val summaryVoice = remember { VoiceGuide(context) }
    val summaryLines = remember { com.squeeze.app.ui.scan.CoachLines.Picker(context) }
    DisposableEffect(Unit) { onDispose { summaryVoice.shutdown() } }
    LaunchedEffect(stage) {
        val reps = analyzer.history
        if (stage != Stage.DONE || reps.isEmpty()) return@LaunchedEffect
        val clean = reps.count { it.clean }.toDouble() / reps.size
        val moment = when {
            clean >= 1.0 -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_SUM_CLEAN
            clean >= 0.7 -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_SUM_MOST
            else -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_SUM_WORK
        }
        kotlinx.coroutines.delay(400)
        summaryVoice.say(summaryLines.pick(moment), force = true)
    }

    when (stage) {
        Stage.PICK -> PickStep(exercise, teen = viewModel.teen, onPick = { exercise = it }, onStart = {
            analyzer = FormAnalyzer(exercise)
            stage = Stage.LIVE
        })
        Stage.LIVE -> LiveStep(exercise, analyzer, set, target, onFinish = { stage = Stage.DONE })
        Stage.DONE -> DoneStep(
            exercise = exercise,
            set = set,
            results = analyzer.history,
            onNextSet = { weight ->
                viewModel.save(exercise, analyzer.history.size, weight)
                analyzer = FormAnalyzer(exercise)
                set++
                stage = Stage.LIVE
            },
            onFinish = { weight ->
                // Saving takes a moment: leave only if the screen is still the one showing.
                viewModel.finish(exercise, analyzer.history.size, weight) {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) onDone()
                }
            },
        )
    }
}

@Composable
private fun PickStep(selected: FormExercise, teen: Boolean, onPick: (FormExercise) -> Unit, onStart: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("TRAIN · FORM COACH", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Choose your exercise", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text("Your coach counts every rep and corrects your form.", style = MaterialTheme.typography.bodyMedium, color = muted)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormExercise.entries.forEach { ex ->
                val on = ex == selected
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 104.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
                        .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                        .clickable { onPick(ex) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                ) {
                    CoachPhoto(
                        coachFor(ex),
                        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)),
                    )
                    Text(ex.label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                    Text(if (ex.sideOn) "Side on" else "Facing", style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("SET UP FOR ${selected.label.uppercase()}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
            Text("1. Phone at hip height, 2 to 3 metres away.", style = MaterialTheme.typography.bodyMedium)
            Text("2. ${if (selected.sideOn) "Stand side on to the camera" else "Face the camera"}, whole body in the picture.", style = MaterialTheme.typography.bodyMedium)
            Text("3. Begin on \"Ready\". Earbuds recommended.", style = MaterialTheme.typography.bodyMedium)
            if (teen) {
                Text(
                    com.squeeze.app.i18n.tr("4. End each set with {0} reps left in the tank.").replace("{0}", "${com.squeeze.core.model.Teen.MIN_RIR}"),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        PrimaryButton(text = "Start camera", onClick = onStart)
        Text(
            "Runs on your phone and stays on it.",
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The coach picture that shows how to stand for each exercise. */
/** A rep faster than this, start to start, is rushed: the coach asks for control. */
private const val FAST_REP_MS = 1_100L

internal fun coachFor(ex: FormExercise) = if (ex.sideOn) CoachView.QUARTER else CoachView.FRONT

/** Lines between landmarks that make the skeleton. */
private val Bones = listOf(
    11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16, 11 to 23, 12 to 24, 23 to 24,
    23 to 25, 25 to 27, 24 to 26, 26 to 28,
)

@Composable
private fun LiveStep(exercise: FormExercise, analyzer: FormAnalyzer, set: Int, target: Int, onFinish: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = rememberCameraAccess()
    val allowed = camera.allowed

    var joints by remember { mutableStateOf<Map<Int, Joint>>(emptyMap()) }
    var update by remember { mutableStateOf<FormUpdate?>(null) }
    var banner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var frameAspect by remember { mutableStateOf(3f / 4f) }
    var front by remember { mutableStateOf(false) }

    val voice = remember { VoiceGuide(context) }
    val lines = remember { com.squeeze.app.ui.scan.CoachLines.Picker(context) }
    // When the last rep finished and when the coach last asked to slow down, for the pace cue.
    var lastRepAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var slowSaidAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val pose = remember { LivePose(context) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    // The camera bound for this set, released as soon as the set ends, not when the screen closes.
    val bound = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { bound[0]?.unbindAll() }
            bound[0] = null
            voice.shutdown()
            executor.execute { pose.close() }
            executor.shutdown()
        }
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(800)
        voice.say("Ready. Start your first rep when you are in position.", force = true)
    }

    Box(Modifier.fillMaxSize().background(com.squeeze.app.ui.theme.Brand.DarkGround)) {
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
                    val found = pose.detect(upright, SystemClock.uptimeMillis())
                    val result = analyzer.update(found)
                    ContextCompat.getMainExecutor(context).execute {
                        frameAspect = upright.width.toFloat() / upright.height
                        joints = found
                        update = result
                        result.cue?.let { cue ->
                            banner = cue to (result.completed?.clean ?: false)
                            val rep = result.completed
                            if (rep == null || !rep.clean) {
                                // A correction comes first, always in its own words.
                                voice.say(cue, force = rep != null)
                            } else {
                                // A clean rep: count down to the target, or ask for control when
                                // reps come too fast, else the usual praise and count.
                                val now = SystemClock.elapsedRealtime()
                                val rushed = lastRepAt > 0 && now - lastRepAt < FAST_REP_MS && now - slowSaidAt > 8_000
                                val moment = when {
                                    target >= 3 && rep.number == target - 2 -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_TWO
                                    target >= 2 && rep.number == target - 1 -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_LAST
                                    rep.number == target -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_TARGET
                                    rushed -> com.squeeze.app.ui.scan.CoachLines.Moment.FORM_SLOW
                                    else -> null
                                }
                                if (moment == com.squeeze.app.ui.scan.CoachLines.Moment.FORM_SLOW) slowSaidAt = now
                                voice.say(moment?.let(lines::pick) ?: cue, force = true)
                            }
                            if (rep != null) lastRepAt = SystemClock.elapsedRealtime()
                        }
                    }
                }
                provider.unbindAll()
                bound[0] = provider
                runCatching {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                }
            }

            // The skeleton, drawn where the fitted preview sits on screen.
            Box(Modifier.fillMaxSize()) {
                val slipping = update?.slipping.orEmpty()
                Canvas(Modifier.fillMaxSize()) {
                    val viewAspect = size.width / size.height
                    val (w, h) = if (frameAspect > viewAspect) size.width to size.width / frameAspect else size.height * frameAspect to size.height
                    val left = (size.width - w) / 2
                    val top = (size.height - h) / 2
                    fun at(j: Joint) = Offset(left + j.x.toFloat() * w, top + j.y.toFloat() * h)
                    Bones.forEach { (a, b) ->
                        val ja = joints[a] ?: return@forEach
                        val jb = joints[b] ?: return@forEach
                        if (ja.visibility < 0.5 || jb.visibility < 0.5) return@forEach
                        val bad = a in slipping || b in slipping
                        drawLine(if (bad) Color(0xFFF59E0B) else Color(0xFF4ADE80), at(ja), at(jb), strokeWidth = 7f, cap = StrokeCap.Round)
                    }
                    joints.filterKeys { it in 11..28 }.forEach { (i, j) ->
                        if (j.visibility >= 0.5) drawCircle(if (i in slipping) Color(0xFFF59E0B) else Color.White, 9f, at(j))
                    }
                }
            }
            // Until the camera finds a body, the coach shows how to stand.
            if (update?.visible != true) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CoachGhost(coachFor(exercise), matched = false, modifier = Modifier.fillMaxHeight(0.5f).aspectRatio(0.67f))
                    Text(
                        if (exercise.sideOn) "Stand side on, like this" else "Face the camera, like this",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(Color(0x99050B18)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        } else {
            CameraDenied(camera, "The form coach needs the camera.", Modifier.align(Alignment.Center))
        }

        // Top bar and rep counter.
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "● LIVE · ${exercise.label.uppercase()}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0x99050B18)).padding(horizontal = 11.dp, vertical = 7.dp),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Text(
                "Flip camera",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99050B18))
                    .clickable { front = !front }
                    .padding(horizontal = 11.dp, vertical = 7.dp),
            )
        }
        Column(Modifier.align(Alignment.TopEnd).padding(top = 64.dp, end = 16.dp), horizontalAlignment = Alignment.End) {
            Text("${update?.reps ?: 0}", color = Color.White, fontSize = 88.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.ExtraLight, lineHeight = 88.sp)
            Text("reps · set $set", color = Color(0xFFC9D6F0), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        banner?.let { (text, good) ->
            Text(
                "“$text”",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 190.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (good) Color(0xD916A34A) else Color(0xE6D97706))
                    .padding(14.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        // Score and finish.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEB050B18), Color(0xFF050B18))))
                .padding(18.dp),
        ) {
            val score = update?.score ?: 100
            Row(Modifier.fillMaxWidth()) {
                Text("FORM SCORE", color = Color(0xFF8DB3FF), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("$score%", color = Color.White, fontWeight = FontWeight.ExtraBold)
            }
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Color(0x24FFFFFF))) {
                Box(Modifier.fillMaxWidth(score / 100f).height(10.dp).clip(RoundedCornerShape(50)).background(Color(0xFF4ADE80)))
            }
            if (update?.visible == false) {
                Text("Step back so your whole body is in the picture.", color = Color(0xFFF8B84A), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
            PrimaryButton(text = "Finish set", onClick = onFinish, modifier = Modifier.padding(top = 14.dp))
        }
    }
}

@Composable
private fun DoneStep(
    exercise: FormExercise,
    set: Int,
    results: List<RepResult>,
    onNextSet: (Double) -> Unit,
    onFinish: (Double) -> Unit,
) {
    val reps = results.size
    val clean = results.count { it.clean }
    val score = if (reps == 0) 0 else clean * 100 / reps
    // The most common slip is the one tip for the next set.
    val tip = results.flatMap { it.issues }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    var weight by remember { mutableStateOf("") }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(com.squeeze.app.ui.theme.Brand.Blue, com.squeeze.app.ui.theme.Brand.Navy)))
                .padding(18.dp),
        ) {
            Text("SET $set DONE · ${exercise.label.uppercase()}", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$reps", color = Color.White, fontSize = 60.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.ExtraLight)
                Text(" reps", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp).weight(1f))
                Text("$score%", color = Color.White, fontSize = 34.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light)
                Text(" form", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            Text(
                if (reps == 0) "No full reps yet. Keep your whole body in frame."
                else when {
                    reps > clean && clean == 1 -> "1 clean rep, ${reps - clean} with a slip."
                    reps > clean -> "$clean clean reps, ${reps - clean} with a slip."
                    clean == 1 -> "1 clean rep."
                    else -> "$clean clean reps."
                },
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
            )
        }

        if (reps > 0) {
            Text("EVERY REP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                results.forEach { r ->
                    Box(
                        Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (r.clean) Color(0xFF16A34A) else Color(0xFFF59E0B)),
                        contentAlignment = Alignment.BottomCenter,
                    ) { Text("${r.number}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }
        }

        Text("FOR THE NEXT SET", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
        Text(
            tip ?: "Clean set. Same tempo next time.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                .padding(14.dp),
        )

        if (exercise == FormExercise.BICEP_CURL) {
            androidx.compose.material3.OutlinedTextField(
                value = weight,
                onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' || c == '٫' }.take(5) },
                label = { Text("Dumbbell weight (kg), optional") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val kg = weight.latinDigits().toDoubleOrNull() ?: 0.0
        PrimaryButton(text = "Start set ${set + 1}", onClick = { onNextSet(kg) })
        OutlinedButton(onClick = { onFinish(kg) }, modifier = Modifier.fillMaxWidth()) { Text("Save and finish") }
        Text("Every set is saved to your log.", style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/** The pose model in video mode: one frame at a time, in order, on the caller's thread. */
internal class LivePose(context: Context) {
    private val landmarker: PoseLandmarker? = runCatching {
        PoseLandmarker.createFromOptions(
            context,
            PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
                .setRunningMode(RunningMode.VIDEO)
                .setNumPoses(1)
                .build(),
        )
    }.getOrNull()
    private var lastTs = 0L

    fun detect(bitmap: Bitmap, timestampMs: Long): Map<Int, Joint> {
        val lm = landmarker ?: return emptyMap()
        val ts = maxOf(timestampMs, lastTs + 1).also { lastTs = it }
        val result = runCatching { lm.detectForVideo(BitmapImageBuilder(bitmap).build(), ts) }.getOrNull() ?: return emptyMap()
        val points = result.landmarks().firstOrNull() ?: return emptyMap()
        return points.mapIndexed { i, p -> i to Joint(p.x().toDouble(), p.y().toDouble(), p.visibility().orElse(0f).toDouble()) }.toMap()
    }

    fun close() = runCatching { landmarker?.close() }
}

internal fun Bitmap.uprightAndMirrored(degrees: Int, mirror: Boolean): Bitmap {
    if (degrees == 0 && !mirror) return this
    val m = Matrix().apply {
        postRotate(degrees.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, m, true)
}

internal suspend fun awaitProvider(context: Context): ProcessCameraProvider = suspendCoroutine { cont ->
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(context))
}
