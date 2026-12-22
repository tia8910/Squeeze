package com.squeeze.app.ui.form

import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.core.text.latinDigits

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import android.view.OrientationEventListener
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.semantics.selected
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
import com.squeeze.core.form.CameraFrame
import com.squeeze.core.form.FormAnalyzer
import com.squeeze.core.form.FormExercise
import com.squeeze.core.form.FormLibrary
import com.squeeze.core.form.FormUpdate
import com.squeeze.core.form.Joint
import com.squeeze.core.form.LandmarkSmoother
import com.squeeze.core.form.RepResult
import com.squeeze.core.workout.LoggedSet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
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
 * and the coach calls out every rep's number, with a form cue after a slip and a short cheer
 * now and then. Either camera works; the choice is kept for next time. Frames are read and
 * dropped.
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

    // Front or back camera, chosen before the set and kept for next time.
    var front by remember { mutableStateOf(CameraChoice.front(context)) }
    val chooseCamera: (Boolean) -> Unit = { useFront ->
        front = useFront
        CameraChoice.save(context, useFront)
    }

    // Back during a set ends it: what was counted is still there to save.
    androidx.activity.compose.BackHandler(enabled = stage == Stage.LIVE) {
        stage = if (analyzer.history.isNotEmpty() || analyzer.heldSeconds > 0) Stage.DONE else Stage.PICK
    }
    com.squeeze.app.ui.components.rememberLeaveCheck(
        losing = stage == Stage.DONE,
        title = "Leave without saving?",
        detail = "This set is not in your log yet.",
        onLeave = onDone,
    )

    when (stage) {
        Stage.PICK -> PickStep(
            pick,
            viewModel.planned,
            teen = viewModel.teen,
            front = front,
            onFront = chooseCamera,
            onPick = { pick = it; userPicked = true },
            onStart = {
                analyzer = FormAnalyzer(exercise)
                stage = Stage.LIVE
            },
        )
        Stage.LIVE -> LiveStep(pick, analyzer, set, target, front = front, onFront = chooseCamera, onFinish = { stage = Stage.DONE })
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

/** The camera the coach opens with, remembered on this phone between sessions. */
private object CameraChoice {
    private const val PREFS = "form_coach"
    private const val KEY = "front_camera"

    fun front(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun save(context: Context, front: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, front).apply()
    }
}

/** What the camera must see for an exercise, for the setup steps. */
private fun inView(ex: FormExercise): String = FormAnalyzer.neededParts(ex) ?: "whole body"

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
        ExercisePhoto(ex, Modifier.fillMaxWidth().height(84.dp).clip(SqueezeShape.Tile))
        Text(ex.label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(viewLabel(ex), style = MaterialTheme.typography.labelSmall, color = muted, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PickStep(
    selected: CoachPick,
    planned: List<CoachPick>,
    teen: Boolean,
    front: Boolean,
    onFront: (Boolean) -> Unit,
    onPick: (CoachPick) -> Unit,
    onStart: () -> Unit,
) {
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
                Text(
                    if (front) "1. Prop your phone up facing you, 2 to 3 metres away." else "1. Prop your phone up, 2 to 3 metres away.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "2. ${if (ex.sideOn) "Stand side on to the camera" else "Face the camera"}, your ${inView(ex)} in the picture.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    if (ex.isHold || ex.isGeneric) "3. Start when you hear \"Ready\". Earbuds help."
                    else "3. Hold your start position for a second, then go. Every rep is counted out loud.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (teen) {
                    Text(
                        com.squeeze.app.i18n.tr("4. End each set with {0} reps left in the tank.").replace("{0}", "${com.squeeze.core.model.Teen.MIN_RIR}"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            CameraPicker(front = front, onFront = onFront)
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

/** Back or front camera, side by side, the chosen one filled in. */
@Composable
private fun CameraPicker(front: Boolean, onFront: (Boolean) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("CAMERA", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
            listOf(false to "Back", true to "Front").forEach { (useFront, label) ->
                val on = front == useFront
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(SqueezeShape.Pill)
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                        .border(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, SqueezeShape.Pill)
                        .clickable { onFront(useFront) }
                        .semantics { selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Text(
            if (front) "You see yourself on screen while you train." else "Sharper picture. The screen faces away from you.",
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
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

/** No other guidance is said this soon after a rep count, so it never talks over a number. */
private const val REP_CALL_MS = 2_500L

/** The screen rotation constant for a turn in degrees. */
private fun surfaceRotation(degrees: Int): Int = when (degrees) {
    90 -> Surface.ROTATION_90
    180 -> Surface.ROTATION_180
    270 -> Surface.ROTATION_270
    else -> Surface.ROTATION_0
}

@Composable
private fun LiveStep(
    pick: CoachPick,
    analyzer: FormAnalyzer,
    set: Int,
    target: Int,
    front: Boolean,
    onFront: (Boolean) -> Unit,
    onFinish: () -> Unit,
) {
    val exercise = pick.exercise
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val camera = rememberCameraAccess()
    val allowed = camera.allowed
    val currentAnalyzer by rememberUpdatedState(analyzer)
    val currentTarget by rememberUpdatedState(target)

    var joints by remember { mutableStateOf<Map<Int, Joint>>(emptyMap()) }
    var update by remember { mutableStateOf<FormUpdate?>(null) }
    var banner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var frameAspect by remember { mutableStateOf(3f / 4f) }

    val voice = remember { VoiceGuide(context) }
    val lines = remember { com.squeeze.app.ui.scan.CoachLines.Picker(context) }
    val caller = remember { RepCaller(lines) }
    // When the last rep finished and when the coach last asked to slow down, for the pace cue.
    var lastRepAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var slowSaidAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    // The reps already called out, and when the last call began.
    var spokenReps by remember { mutableIntStateOf(0) }
    var repCallAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    // A hold calls its target once, when the clock reaches it.
    var holdTargetSaid by remember { mutableStateOf(false) }
    // The more exact pose model where the phone has it, for every frame.
    val pose = remember { LivePose(context, accurate = true) }
    val smoother = remember { LandmarkSmoother() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    // The camera bound for this set, released as soon as the set ends, not when the screen closes.
    val bound = remember { arrayOfNulls<ProcessCameraProvider>(1) }
    val analysisRef = remember { arrayOfNulls<ImageAnalysis>(1) }
    val previewRef = remember { arrayOfNulls<Preview>(1) }
    // How the phone is held and how the screen is turned (screen rotation constants), and the
    // bound camera's sensor rotation in degrees (-1 until bound). Read on the camera thread.
    val heldRotation = remember { AtomicInteger(Surface.ROTATION_0) }
    val screenRotation = remember { AtomicInteger(Surface.ROTATION_0) }
    val sensorDegrees = remember { AtomicInteger(-1) }
    val heldKnown = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { bound[0]?.unbindAll() }
            bound[0] = null
            analysisRef[0] = null
            previewRef[0] = null
            voice.shutdown()
            executor.execute { pose.close() }
            executor.shutdown()
        }
    }

    // Frames are turned upright for how the phone is actually held, so a phone propped on its side
    // or turned to landscape reads the body the right way up. The preview follows the screen.
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == OrientationEventListener.ORIENTATION_UNKNOWN) return
                // Slow to change near the diagonals, so a phone propped at an angle does not flip back and forth.
                val turned = CameraFrame.heldRotation(orientation, heldRotation.get() * 90, firstReading = !heldKnown.getAndSet(true))
                val held = surfaceRotation(turned)
                if (heldRotation.getAndSet(held) != held) analysisRef[0]?.let { runCatching { it.targetRotation = held } }
                val shown = previewView.display?.rotation ?: return
                if (screenRotation.getAndSet(shown) != shown) previewRef[0]?.let { runCatching { it.targetRotation = shown } }
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }

    LaunchedEffect(allowed) {
        // Nothing to get ready for until the camera is on.
        if (!allowed) return@LaunchedEffect
        kotlinx.coroutines.delay(800)
        voice.say(
            when {
                exercise.isHold -> "Ready. Get into position and the timer starts."
                exercise.isGeneric -> "Ready. Start your first rep when you are in position."
                else -> "Get in your start position and hold still."
            },
            force = true,
        )
    }

    /** One analysed frame, on the main thread: the screen, the count and the voice. */
    fun show(shown: Map<Int, Joint>, aspect: Float, result: FormUpdate) {
        frameAspect = aspect
        joints = shown
        update = result
        val now = SystemClock.elapsedRealtime()
        val cue = result.cue
        if (exercise.isHold) {
            if (!holdTargetSaid && result.seconds >= currentTarget) {
                // The hold reached the plan's time: say so once, over any other cue.
                holdTargetSaid = true
                val line = lines.pick(com.squeeze.app.ui.scan.CoachLines.Moment.FORM_TARGET)
                banner = line to true
                voice.say(line, force = true)
            } else if (cue != null) {
                // A hold: a slip is said as it happens, the clock every ten seconds.
                banner = cue to (result.holding && result.slipping.isEmpty())
                voice.say(cue, force = true)
            }
            return
        }
        if (result.reps > spokenReps) {
            // A rep counted: its number at once, then a cue for a slip or now and then a cheer.
            val rep = result.completed
            val issue = rep?.issues?.firstOrNull()
            // Moves meant to be quick, like jumping jacks, are not slowed down.
            val rushed = issue == null && exercise.tempoMs > 0 && lastRepAt > 0 && now - lastRepAt < FAST_REP_MS && now - slowSaidAt > 8_000
            val call = caller.call(result.reps, currentTarget, issue, rushed, com.squeeze.app.audio.SoundPrefs.talk(context))
            if (rushed && call.tail != null) slowSaidAt = now
            spokenReps = result.reps
            repCallAt = now
            lastRepAt = now
            banner = (issue ?: call.text) to (issue == null)
            voice.say(call.text, force = true, ids = call.ids)
            return
        }
        if (cue == null) return
        if (cue == FormAnalyzer.CUE_GO) {
            banner = cue to true
            voice.say(cue, force = true)
        } else if (now - repCallAt > REP_CALL_MS) {
            // Other guidance waits until the last number has been said.
            banner = cue to false
            voice.say(cue)
        }
    }

    Box(Modifier.fillMaxSize().background(com.squeeze.app.ui.theme.Brand.DarkGround)) {
        if (allowed) {
            // The camera is running: the screen stays awake.
            com.squeeze.app.ui.components.KeepScreenOn()
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

            LaunchedEffect(front) {
                val useFront = front
                val provider = awaitProvider(context)
                previewView.display?.rotation?.let { screenRotation.set(it) }
                // Until the motion sensor has spoken, the phone is taken to be held like the screen.
                if (!heldKnown.get()) heldRotation.set(screenRotation.get())
                // Preview and frames in the same 4:3 shape, so the skeleton sits on the body.
                val shape = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                val preview = Preview.Builder()
                    .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).build())
                    .setTargetRotation(screenRotation.get())
                    .build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(shape)
                            .setResolutionStrategy(
                                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
                            )
                            .build(),
                    )
                    .setTargetRotation(heldRotation.get())
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                // A new camera: the steadied landmarks start over.
                executor.execute { smoother.reset() }
                val main = ContextCompat.getMainExecutor(context)
                analysis.setAnalyzer(executor) { proxy ->
                    val at = SystemClock.uptimeMillis()
                    var frame: Bitmap? = null
                    var rotation = 0
                    try {
                        frame = runCatching { proxy.toBitmap() }.getOrNull()
                        rotation = proxy.imageInfo.rotationDegrees
                    } finally {
                        proxy.close()
                    }
                    val raw = frame ?: return@setAnalyzer
                    // The pose is found in the frame as the camera saw it, turned upright and not
                    // mirrored, on either camera; only the drawing is mirrored for the front one.
                    val read = runCatching {
                        val upright = raw.uprightAndMirrored(rotation, mirror = false)
                        val found = pose.detect(upright, at)
                        val aspect = upright.width.toFloat() / upright.height.coerceAtLeast(1)
                        if (upright !== raw) upright.recycle()
                        found to aspect
                    }.getOrNull()
                    raw.recycle()
                    val (found, aspect) = read ?: return@setAnalyzer
                    val steady = smoother.smooth(found, at)
                    // Angles are judged in equal units across and down, not frame fractions.
                    val result = currentAnalyzer.update(CameraFrame.toSquare(steady, aspect.toDouble()), at)
                    val sensor = sensorDegrees.get()
                    val turn = if (sensor < 0) 0 else CameraFrame.screenTurn(sensor, useFront, screenRotation.get() * 90, rotation)
                    val shown = CameraFrame.toScreen(steady, turn, mirror = useFront)
                    val shownAspect = CameraFrame.turnedAspect(aspect, turn)
                    main.execute { show(shown, shownAspect, result) }
                }
                provider.unbindAll()
                bound[0] = provider
                analysisRef[0] = analysis
                previewRef[0] = preview
                val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val boundCamera = runCatching {
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                }.getOrNull()
                if (boundCamera == null) {
                    sensorDegrees.set(-1)
                    // No such camera on this phone: use the other one.
                    if (useFront) onFront(false)
                } else {
                    sensorDegrees.set(boundCamera.cameraInfo.sensorRotationDegrees)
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
            // Until the camera finds the body, the exercise's start position shows how to set up,
            // see through over the camera, and fades away once the body is tracked.
            val tracked = update?.visible == true
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                ExerciseGuide(
                    exercise,
                    tracked = tracked,
                    modifier = Modifier.fillMaxWidth(0.82f).widthIn(max = 340.dp).aspectRatio(1f).clip(SqueezeShape.Panel),
                )
                if (!tracked) {
                    Text(
                        if (exercise.sideOn) "Stand side on, like this" else "Face the camera, like this",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp).clip(SqueezeShape.Pill).background(Color(0x99050B18)).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            // Tracked, but the count waits for a still start position.
            if (tracked && update?.started == false) {
                Text(
                    "Hold your start position",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(SqueezeShape.Pill)
                        .background(Color(0xCC1D4ED8))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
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
                    .clickable { onFront(!front) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (front) "Flip to back camera" else "Flip to front camera",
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
                    // Exactly what the camera cannot see, once it has been out of view a moment.
                    val missing = update?.missing
                    if (update?.visible == false && missing != null) {
                        Text(missing, color = Color(0xFFF8B84A), fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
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
                } else if (reps == 0) "No full reps yet. Keep your ${inView(exercise)} in the picture and hold your start position for a second."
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

/**
 * The pose tracker in video mode: one frame at a time, in order, on the caller's thread.
 *
 * @param accurate use the full pose model, which places joints more exactly from unusual angles
 *   (a phone looking down at a floor exercise), falling back to the lite one if it cannot load
 */
internal class LivePose(context: Context, accurate: Boolean = false) {
    private val landmarker: PoseLandmarker? =
        (if (accurate) listOf(FULL_MODEL, LITE_MODEL) else listOf(LITE_MODEL)).firstNotNullOfOrNull { model ->
            runCatching {
                PoseLandmarker.createFromOptions(
                    context,
                    PoseLandmarker.PoseLandmarkerOptions.builder()
                        .setBaseOptions(BaseOptions.builder().setModelAssetPath(model).build())
                        .setRunningMode(RunningMode.VIDEO)
                        .setNumPoses(1)
                        .setMinPoseDetectionConfidence(MIN_CONFIDENCE)
                        .setMinPosePresenceConfidence(MIN_CONFIDENCE)
                        .setMinTrackingConfidence(MIN_CONFIDENCE)
                        .build(),
                )
            }.getOrNull()
        }
    private var lastTs = 0L

    fun detect(bitmap: Bitmap, timestampMs: Long): Map<Int, Joint> {
        val lm = landmarker ?: return emptyMap()
        val ts = maxOf(timestampMs, lastTs + 1).also { lastTs = it }
        val result = runCatching { lm.detectForVideo(BitmapImageBuilder(bitmap).build(), ts) }.getOrNull() ?: return emptyMap()
        val points = result.landmarks().firstOrNull() ?: return emptyMap()
        return points.mapIndexed { i, p -> i to Joint(p.x().toDouble(), p.y().toDouble(), p.visibility().orElse(0f).toDouble()) }.toMap()
    }

    fun close() = runCatching { landmarker?.close() }

    private companion object {
        const val LITE_MODEL = "pose_landmarker_lite.task"
        const val FULL_MODEL = "pose_landmarker_full.task"
        const val MIN_CONFIDENCE = 0.5f
    }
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
