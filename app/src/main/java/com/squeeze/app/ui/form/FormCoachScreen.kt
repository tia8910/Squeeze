package com.squeeze.app.ui.form

import com.squeeze.app.ui.components.SqueezeShape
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.squeeze.core.form.FormLibrary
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

/**
 * What the coach is set up for: the exercise that judges it, and the name its sets are logged
 * under. A move picked from the plan keeps the plan's own name, so its sets count there.
 *
 * @param muscle the training group to log to, when the plan names one
 * @param target the top of the plan's range: reps, or seconds for a hold
 */
data class CoachPick(
    val exercise: FormExercise,
    val name: String = exercise.logName,
    val muscle: String? = null,
    val target: Int? = null,
    val fromPlan: Boolean = false,
) {
    /** What the screens call it: the plan's name, or the coach's own label. */
    val title: String get() = if (fromPlan) name else exercise.label
}

@HiltViewModel
class FormCoachViewModel @Inject constructor(
    private val coach: CoachRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
) : ViewModel() {

    /** The teen program: every set stops with reps left in the tank. */
    var teen by mutableStateOf(false)
        private set

    /** This week's planned moves, each with the coach exercise that judges it. */
    var planned by mutableStateOf<List<CoachPick>>(emptyList())
        private set

    init {
        viewModelScope.launch { teen = runCatching { coach.isTeen() }.getOrDefault(false) }
        viewModelScope.launch { planned = loadPlan() }
    }

    /**
     * Every distinct move in this week's plan that can be coached: anything with sets and reps
     * or seconds, and any named move the coach knows. Names are matched without regard to case.
     */
    private suspend fun loadPlan(): List<CoachPick> = runCatching {
        coach.week()?.days.orEmpty().asSequence().flatMap { it.sessions }.flatMap { it.items }
            .filter { it.prescription != null || FormLibrary.matchOrNull(it.name) != null }
            .distinctBy { it.name.lowercase() }
            .map { item ->
                val hold = item.prescription?.hold == true
                CoachPick(
                    exercise = FormLibrary.match(item.name, hold),
                    name = item.name,
                    muscle = item.group?.name,
                    target = item.prescription?.reps?.last,
                    fromPlan = true,
                )
            }
            .toList()
    }.getOrDefault(emptyList())

    /**
     * The goal for the set: the top of the plan's range for this move, else for any planned move
     * the same exercise judges. Ten reps or thirty seconds when the plan has none.
     */
    fun target(pick: CoachPick): Int {
        val planTarget = pick.target ?: planned.firstOrNull { it.exercise == pick.exercise && it.target != null }?.target
        return if (pick.exercise.isHold) {
            planTarget?.takeIf { it in 5..600 } ?: 30
        } else {
            planTarget?.takeIf { it in 3..50 } ?: 10
        }
    }

    /** Reps in the tank to log: the teen minimum for teens, unknown otherwise. */
    private fun rir(): Int? = if (teen) com.squeeze.core.model.Teen.MIN_RIR else null

    private fun group(pick: CoachPick) = runCatching {
        com.squeeze.core.program.MuscleGroup.valueOf(pick.muscle ?: pick.exercise.muscleGroup)
    }.getOrNull()

    /** Saves the set to today's workout log: reps, or seconds for a hold. Bodyweight moves are logged at 0 kg. */
    fun save(pick: CoachPick, reps: Int, weightKg: Double) {
        if (reps <= 0) return
        viewModelScope.launch {
            coach.logSet(pick.name, group(pick), LoggedSet(weightKg, reps, rir()))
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
    fun finish(pick: CoachPick, reps: Int, weightKg: Double, onSaved: () -> Unit) {
        if (finishing) return
        finishing = true
        viewModelScope.launch {
            if (reps > 0) {
                coach.logSet(pick.name, group(pick), LoggedSet(weightKg, reps, rir()))
            }
            val minutes = ((SystemClock.elapsedRealtime() - startedAt) / 60_000L).toInt().coerceIn(1, 180)
            coach.logSession(
                com.squeeze.core.workout.Sport.STRENGTH,
                pick.title,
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

/** What a set adds up to: reps, or whole seconds held. */
private fun amount(exercise: FormExercise, analyzer: FormAnalyzer): Int =
    if (exercise.isHold) analyzer.heldSeconds else analyzer.history.size

/**
 * Live form coaching: the camera tracks the body on this phone, counts reps or times a hold,
 * and a voice gives one short cue per rep. Frames are read and dropped.
 */
@Composable
fun FormCoachScreen(onDone: () -> Unit = {}, viewModel: FormCoachViewModel = hiltViewModel()) {
    var stage by remember { mutableStateOf(Stage.PICK) }
    var pick by remember { mutableStateOf(CoachPick(FormLibrary.SQUAT)) }
    // Until the user picks, the first move in this week's plan is the one set up.
    var userPicked by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel.planned) {
        if (!userPicked && stage == Stage.PICK) viewModel.planned.firstOrNull()?.let { pick = it }
    }
    // The weight stays filled in from one set to the next.
    var weight by rememberSaveable { mutableStateOf("") }
    val exercise = pick.exercise
    var analyzer by remember { mutableStateOf(FormAnalyzer(FormLibrary.SQUAT)) }
    var set by remember { mutableIntStateOf(1) }
    val target = viewModel.target(pick)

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
        Stage.PICK -> PickStep(pick, viewModel.planned, teen = viewModel.teen, onPick = { pick = it; userPicked = true }, onStart = {
            analyzer = FormAnalyzer(exercise)
            stage = Stage.LIVE
        })
        Stage.LIVE -> LiveStep(pick, analyzer, set, target, onFinish = { stage = Stage.DONE })
        Stage.DONE -> DoneStep(
            pick = pick,
            set = set,
            results = analyzer.history,
            seconds = analyzer.heldSeconds,
            weight = weight,
            onWeight = { weight = it },
            onNextSet = { weight ->
                viewModel.save(pick, amount(exercise, analyzer), weight)
                analyzer = FormAnalyzer(exercise)
                set++
                stage = Stage.LIVE
            },
            onFinish = { weight ->
                // Saving takes a moment: leave only if the screen is still the one showing.
                viewModel.finish(pick, amount(exercise, analyzer), weight) {
                    if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) onDone()
                }
            },
        )
    }
}

/** How to stand for an exercise, with a note when it is timed. */
private fun viewLabel(ex: FormExercise): String = when {
    ex.isHold && ex.sideOn -> "Side on, timed"
    ex.isHold -> "Facing, timed"
    ex.sideOn -> "Side on"
    else -> "Facing"
}

@Composable
private fun ExerciseTile(ex: FormExercise, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .heightIn(min = 104.dp)
            .clip(SqueezeShape.Panel)
            .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
            .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, SqueezeShape.Panel)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        CoachPhoto(
            coachFor(ex),
            Modifier.fillMaxWidth().height(64.dp).clip(SqueezeShape.Tile),
        )
        Text(ex.label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(viewLabel(ex), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PickStep(selected: CoachPick, planned: List<CoachPick>, teen: Boolean, onPick: (CoachPick) -> Unit, onStart: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ex = selected.exercise
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("TRAIN · FORM COACH", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Choose your exercise", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text("Counts your reps and checks your form.", style = MaterialTheme.typography.bodyMedium, color = muted)

            if (planned.isNotEmpty()) {
                Text("FROM YOUR PLAN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    planned.forEach { p ->
                        val on = selected.fromPlan && p.name == selected.name
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(SqueezeShape.Tile)
                                .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
                                .border(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, SqueezeShape.Tile)
                                .clickable { onPick(p) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                p.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (p.exercise.isGeneric) "Counts reps" else viewLabel(p.exercise),
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            }

            // The catch-all moves only stand in for plan items the coach does not know.
            FormLibrary.byGroup.forEach { (group, all) ->
                val list = all.filter { it != FormLibrary.GENERIC && it != FormLibrary.GENERIC_HOLD }
                if (list.isNotEmpty()) {
                    Text(group.label.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        list.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { item ->
                                    ExerciseTile(
                                        item,
                                        on = !selected.fromPlan && item == ex,
                                        onClick = { onPick(CoachPick(item)) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }

        // Pinned below the list: how to set up, then start.
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(SqueezeShape.Panel)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Panel)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("SET UP FOR ${selected.title.uppercase()}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
                if (ex.isGeneric) {
                    Text("Counts a rep each time you move and come back.", style = MaterialTheme.typography.bodyMedium, color = muted)
                } else if (ex.isHold) {
                    Text("The timer runs while you hold the position.", style = MaterialTheme.typography.bodyMedium, color = muted)
                }
                Text("1. Phone at hip height, 2 to 3 metres away.", style = MaterialTheme.typography.bodyMedium)
                Text("2. ${if (ex.sideOn) "Stand side on to the camera" else "Face the camera"}, whole body in the picture.", style = MaterialTheme.typography.bodyMedium)
                Text("3. Start on \"Ready\". Earbuds help.", style = MaterialTheme.typography.bodyMedium)
                if (teen) {
                    Text(
                        com.squeeze.app.i18n.tr("4. End each set with {0} reps left in the tank.").replace("{0}", "${com.squeeze.core.model.Teen.MIN_RIR}"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            PrimaryButton(text = "Start ${selected.title}", onClick = onStart)
            Text(
                "Video stays on your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A rep faster than this, start to start, is rushed: the coach asks for control. */
private const val FAST_REP_MS = 1_100L

/** Seconds as the clock reads them: 0:42, 1:05. */
private fun clock(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** The coach picture that shows how to stand for each exercise. */
internal fun coachFor(ex: FormExercise) = if (ex.sideOn) CoachView.QUARTER else CoachView.FRONT

/** Lines between landmarks that make the skeleton. */
private val Bones = listOf(
    11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16, 11 to 23, 12 to 24, 23 to 24,
    23 to 25, 25 to 27, 24 to 26, 26 to 28,
)

@Composable
private fun LiveStep(pick: CoachPick, analyzer: FormAnalyzer, set: Int, target: Int, onFinish: () -> Unit) {
    val exercise = pick.exercise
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
    // A hold calls its target once, when the clock reaches it.
    var holdTargetSaid by remember { mutableStateOf(false) }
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
    LaunchedEffect(allowed) {
        // Nothing to get ready for until the camera is on.
        if (!allowed) return@LaunchedEffect
        kotlinx.coroutines.delay(800)
        voice.say(
            if (exercise.isHold) "Ready. Get into position and the timer starts." else "Ready. Start your first rep when you are in position.",
            force = true,
        )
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
                    val at = SystemClock.uptimeMillis()
                    val found = pose.detect(upright, at)
                    val result = analyzer.update(found, at)
                    ContextCompat.getMainExecutor(context).execute {
                        frameAspect = upright.width.toFloat() / upright.height
                        joints = found
                        update = result
                        if (exercise.isHold && !holdTargetSaid && result.seconds >= target) {
                            // The hold reached the plan's time: say so once, over any other cue.
                            holdTargetSaid = true
                            val line = lines.pick(com.squeeze.app.ui.scan.CoachLines.Moment.FORM_TARGET)
                            banner = line to true
                            voice.say(line, force = true)
                        } else if (exercise.isHold) result.cue?.let { cue ->
                            // A hold: a slip is said as it happens, the clock every ten seconds.
                            banner = cue to (result.holding && result.slipping.isEmpty())
                            voice.say(cue, force = true)
                        } else result.cue?.let { cue ->
                            banner = cue to (result.completed?.clean ?: false)
                            val rep = result.completed
                            if (rep == null || !rep.clean) {
                                // A correction comes first, always in its own words.
                                voice.say(cue, force = rep != null)
                            } else {
                                // A clean rep: count down to the target, or ask for control when
                                // reps come too fast, else the usual praise and count.
                                val now = SystemClock.elapsedRealtime()
                                // Moves meant to be quick, like jumping jacks, are not slowed down.
                                val rushed = exercise.tempoMs > 0 && lastRepAt > 0 && now - lastRepAt < FAST_REP_MS && now - slowSaidAt > 8_000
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
                        modifier = Modifier.padding(top = 8.dp).clip(SqueezeShape.Pill).background(Color(0x99050B18)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        } else {
            CameraDenied(camera, "The form coach needs the camera.", Modifier.align(Alignment.Center))
        }

        // Top bar and rep counter.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "● LIVE · ${pick.title.uppercase()}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).clip(SqueezeShape.Pill).background(Color(0x99050B18)).padding(horizontal = 11.dp, vertical = 7.dp),
            )
            // The tap area is at least 48dp tall; the pill inside stays small.
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .heightIn(min = 48.dp)
                    .clip(SqueezeShape.Pill)
                    .clickable { front = !front },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Flip camera",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(Color(0x99050B18))
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 64.dp, end = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0x99050B18))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (exercise.isHold) {
                // A hold shows its clock instead of reps.
                Text(clock(update?.seconds ?: 0), color = Color.White, fontSize = 88.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light, lineHeight = 88.sp)
                Text("held · set $set", color = Color(0xFFC9D6F0), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (update?.visible == true && update?.holding == false) {
                    Text("Get into position", color = Color(0xFFF8B84A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text("${update?.reps ?: 0}", color = Color.White, fontSize = 88.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light, lineHeight = 88.sp)
                Text("reps · set $set", color = Color(0xFFC9D6F0), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        // The cue sits just above the bottom panel, so it never covers the counter.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            banner?.let { (text, good) ->
                Text(
                    "“$text”",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        .fillMaxWidth()
                        .clip(SqueezeShape.Panel)
                        .background(if (good) Color(0xF215803D) else Color(0xF2B45309))
                        .padding(14.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            // Score and finish, once the camera is on.
            if (allowed) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEB050B18), Color(0xFF050B18))))
                        .padding(18.dp),
                ) {
                    // No score until a rep or a second has counted.
                    val counted = (update?.reps ?: 0) > 0 || (update?.seconds ?: 0) > 0
                    if (counted) {
                        val score = update?.score ?: 100
                        Row(Modifier.fillMaxWidth()) {
                            Text("FORM SCORE", color = Color(0xFF8DB3FF), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                            Text("$score%", color = Color.White, fontWeight = FontWeight.ExtraBold)
                        }
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(SqueezeShape.Pill).background(Color(0x24FFFFFF))) {
                            Box(Modifier.fillMaxWidth(score / 100f).height(10.dp).clip(SqueezeShape.Pill).background(Color(0xFF4ADE80)))
                        }
                    }
                    if (update?.visible == false) {
                        Text("Step back so your whole body is in the picture.", color = Color(0xFFF8B84A), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                    PrimaryButton(text = "Finish set", onClick = onFinish, modifier = Modifier.padding(top = 14.dp))
                }
            }
        }
    }
}

@Composable
private fun DoneStep(
    pick: CoachPick,
    set: Int,
    results: List<RepResult>,
    seconds: Int,
    weight: String,
    onWeight: (String) -> Unit,
    onNextSet: (Double) -> Unit,
    onFinish: (Double) -> Unit,
) {
    val exercise = pick.exercise
    val hold = exercise.isHold
    val reps = results.size
    val clean = results.count { it.clean }
    val score = if (reps == 0) 0 else clean * 100 / reps
    // The most common slip is the one tip for the next set.
    val tip = results.flatMap { it.issues }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Card)
                .background(Brush.linearGradient(listOf(com.squeeze.app.ui.theme.Brand.Blue, com.squeeze.app.ui.theme.Brand.Navy)))
                .padding(18.dp),
        ) {
            Text("SET $set DONE · ${pick.title.uppercase()}", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(if (hold) clock(seconds) else "$reps", color = Color.White, fontSize = 60.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.ExtraLight)
                Text(if (hold) " held" else " reps", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp).weight(1f))
                // A score only once a rep, or five seconds of a hold, has counted.
                if (reps > 0) {
                    Text("$score%", color = Color.White, fontSize = 34.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light)
                    Text(" form", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            Text(
                if (hold) {
                    when {
                        seconds < 5 -> "No hold yet. Get into position with your whole body in frame."
                        reps > clean -> "Form slipped for part of the hold."
                        else -> "Steady form the whole hold."
                    }
                } else if (reps == 0) "No full reps yet. Keep your whole body in frame."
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
            Text(if (hold) "EVERY 5 SECONDS" else "EVERY REP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
            // Long sets wrap onto more rows so each bar stays readable.
            results.chunked(15).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { r ->
                        Box(
                            Modifier.weight(1f).height(34.dp).clip(SqueezeShape.Small)
                                .background(if (r.clean) Color(0xFF16A34A) else Color(0xFFF59E0B)),
                            contentAlignment = Alignment.BottomCenter,
                        ) { Text("${r.number}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                    }
                    if (results.size > 15) repeat(15 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Text("FOR THE NEXT SET", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
        Text(
            tip ?: if (hold) "Clean hold. Try a few more seconds next time." else "Clean set. Same tempo next time.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Tile)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Tile)
                .padding(14.dp),
        )

        if (exercise.weighted) {
            androidx.compose.material3.OutlinedTextField(
                value = weight,
                onValueChange = { onWeight(it.filter { c -> c.isDigit() || c == '.' || c == '٫' }.take(5)) },
                label = { Text(if (exercise == FormLibrary.BICEP_CURL) "Dumbbell weight (kg), optional" else "Weight (kg), optional") },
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
