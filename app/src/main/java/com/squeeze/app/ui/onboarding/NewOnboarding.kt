package com.squeeze.app.ui.onboarding

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.data.StartGuess
import com.squeeze.app.data.settings.Nickname
import com.squeeze.app.data.settings.SecuritySettings
import com.squeeze.app.data.settings.WeightMemory
import com.squeeze.app.i18n.AppLanguage
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.settings.GoalOption
import com.squeeze.app.ui.settings.HORIZONS
import com.squeeze.app.ui.settings.TeenUi
import com.squeeze.app.ui.settings.TrainingDays
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.app.ui.theme.ThemeMode
import com.squeeze.app.ui.training.CaliSplitPicker
import com.squeeze.app.ui.training.ExperiencePicker
import com.squeeze.app.ui.training.SplitPicker
import com.squeeze.app.ui.training.WeekChips
import com.squeeze.app.ui.training.dayShort
import com.squeeze.app.ui.training.short
import com.squeeze.core.bodycomp.StartingTarget
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.nutrition.Macros
import com.squeeze.core.nutrition.NutritionInputs
import com.squeeze.core.nutrition.NutritionPlanner
import com.squeeze.core.program.SplitStyle
import com.squeeze.core.workout.CaliSplit
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.HybridPlanner
import com.squeeze.core.workout.HybridWeek
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How far the first launch is toward its light look: 0 dark, 1 light, and between them while it changes. */
private val LocalLightness = compositionLocalOf { 0f }

@Composable
private fun shade(dark: Long, light: Long): Color = lerp(Color(dark), Color(light), LocalLightness.current)

// The same names in both looks: the ground, what is written on it, and the cards that stand on it.
private val Night: Color @Composable get() = shade(0xFF050B18, 0xFFF4F7FF)
private val Ink: Color @Composable get() = shade(0xFFFFFFFF, 0xFF0B1B3F)
private val Card: Color @Composable get() = shade(0xFF081C45, 0xFFDFE9FB)
private val Line: Color @Composable get() = shade(0xFF233457, 0xFFC3D3EE)
private val Soft: Color @Composable get() = shade(0xFFB9C7E3, 0xFF43557A)
private val Muted: Color @Composable get() = shade(0xFFA9BAD9, 0xFF43557A)
private val Ice: Color @Composable get() = shade(0xFF9CCBFF, 0xFF0B4FC4)
private val Blue = Color(0xFF1768FF)
private val Sky = Color(0xFF36A0FF)

/** The goal's numbers, asked once in onboarding and editable later in You. */
data class OnboardingTarget(val bodyFatPercent: Double, val weightKg: Double, val epochDay: Long)

/** How long the user has trained and how they like the week divided, asked in onboarding and changed on Train. */
data class OnboardingProgram(val age: TrainingAge, val split: SplitStyle, val caliSplit: CaliSplit)

/**
 * First launch: one body of light stands on screen from the first tap to the plan, and each
 * answer changes him ([IntroStage]). The questions come up from the bottom, one short step at a
 * time.
 *
 * Height, year of birth and sex stay required: every equation in the app needs them. The rest
 * has sensible defaults, so nothing here can trap the user. It stands in the look the user picks,
 * dark or light, and changes with it at once.
 */
@Composable
fun NewOnboardingScreen(
    onComplete: (heightCm: Double, birthYear: Int, sex: Sex, goal: Goal, trainingDays: Int, time: TrainingTime?, target: OnboardingTarget?, sports: Set<Discipline>, program: OnboardingProgram) -> Unit,
    themeMode: ThemeMode = ThemeMode.DARK,
    onThemeChange: (ThemeMode) -> Unit = {},
) {
    val context = LocalContext.current
    // Saved across a process death: a user who leaves midway comes back to the same step with
    // the same answers, not to the welcome.
    var step by rememberSaveable { mutableStateOf(IntroStep.entries.first()) }
    var option by rememberSaveable { mutableStateOf(GoalOption.BUILD_MUSCLE) }
    var sex by rememberSaveable { mutableStateOf<Sex?>(null) }
    var height by rememberSaveable { mutableIntStateOf(175) }
    // Today's weight: kept so the first scan opens with it and the plans start from it.
    var weight by rememberSaveable { mutableIntStateOf(75) }
    var birthYear by rememberSaveable { mutableIntStateOf(1995) }
    var time by rememberSaveable { mutableStateOf<TrainingTime?>(TrainingTime.EVENING) }
    // Null until the user says so, and then the targets follow from it.
    var knownFat by rememberSaveable { mutableStateOf<Int?>(null) }
    var chosenWeight by rememberSaveable { mutableStateOf<Int?>(null) }
    var chosenFat by rememberSaveable { mutableStateOf<Int?>(null) }
    var weeks by rememberSaveable { mutableIntStateOf(12) }
    val days = rememberSaveable(
        saver = listSaver<MutableState<Set<DayOfWeek>>, Int>(
            save = { state -> state.value.map { it.value } },
            restore = { saved -> mutableStateOf(saved.map { DayOfWeek.of(it) }.toSet()) },
        ),
    ) { mutableStateOf(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) }
    // The sports the week is built from; the gym is picked to start with.
    val sports = rememberSaveable(
        saver = listSaver<MutableState<Set<Discipline>>, String>(
            save = { state -> state.value.map { it.name } },
            restore = { saved -> mutableStateOf(saved.mapNotNull { n -> runCatching { Discipline.valueOf(n) }.getOrNull() }.toSet()) },
        ),
    ) { mutableStateOf(setOf(Discipline.GYM)) }
    var level by rememberSaveable { mutableStateOf(TrainingAge.NOVICE) }
    var split by rememberSaveable { mutableStateOf(SplitStyle.AUTO) }
    var caliSplit by rememberSaveable { mutableStateOf(CaliSplit.AUTO) }
    val savedName by Nickname.flow(context).collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(savedName.orEmpty()) }
    var locked by remember { mutableStateOf(SecuritySettings.lockEnabled(context)) }
    var restore by remember { mutableStateOf(false) }
    var pulse by remember { mutableIntStateOf(0) }
    var planReady by remember { mutableStateOf(false) }

    val age = LocalDate.now().year - birthYear
    val teen = TeenUi.isTeen(birthYear)
    val tooYoung = TeenUi.tooYoung(birthYear)
    // The teen program has no fat loss or making weight: a goal picked before the age was known
    // falls back to a teen one.
    LaunchedEffect(teen) { if (teen) option = TeenUi.safe(option) }

    val body = sex ?: Sex.MALE
    val fat = knownFat ?: StartingTarget.guessBodyFat(body, height.toDouble(), weight.toDouble(), age.coerceAtLeast(13)).toInt()
    val suggested = StartingTarget.suggest(option.goal, body, height.toDouble(), weight.toDouble(), fat.toDouble(), weeks)
    val floor = StartingTarget.floor(body).toInt()
    // Someone already under the floor can hold where they are, and no lower.
    val lowestFat = minOf(floor, fat)
    val target = StartingTarget.Target(
        (chosenWeight ?: suggested.weightKg.toInt()).toDouble(),
        (chosenFat ?: suggested.bodyFatPercent.toInt()).coerceAtLeast(lowestFat).toDouble(),
    )
    fun followToday() {
        chosenWeight = null
        chosenFat = null
    }

    fun move(by: Int) {
        var to = step.ordinal + by
        // Ages 13 to 17 get no body fat or weight target and no date.
        if (teen && to == IntroStep.TARGET.ordinal) to += by
        step = IntroStep.entries[to.coerceIn(0, IntroStep.entries.lastIndex)]
    }

    val still = rememberReducedMotion()
    val leaving = remember { Animatable(0f) }
    val coroutines = rememberCoroutineScope()
    fun finish() {
        // The days themselves, not only how many, so the week trains on them.
        TrainingDays.save(context, days.value)
        WeightMemory.remember(context, weight.toDouble())
        val aim = if (teen) null else OnboardingTarget(target.bodyFatPercent, target.weightKg, LocalDate.now().plusWeeks(weeks.toLong()).toEpochDay())
        // A target worked out from a guessed body fat is corrected by the first real reading.
        if (aim != null && knownFat == null && chosenFat == null && chosenWeight == null) {
            StartGuess.remember(context, aim.bodyFatPercent, aim.weightKg)
        } else {
            StartGuess.clear(context)
        }
        onComplete(height.toDouble(), birthYear, sex ?: Sex.MALE, option.goal, days.value.size, time, aim, sports.value, OnboardingProgram(level, split, caliSplit))
    }

    // The look picked on the way shows here at once: the ground, the words and the light he is made of.
    val light = themeMode == ThemeMode.LIGHT || (themeMode == ThemeMode.SYSTEM && !androidx.compose.foundation.isSystemInDarkTheme())
    val lightness by animateFloatAsState(if (light) 1f else 0f, if (still) snap() else tween(420), label = "look")
    com.squeeze.app.ui.theme.SystemBarIcons(darkGround = !light)
    BackHandler(enabled = step.ordinal > 0 && !restore) { move(-1) }

    // The body on the stage follows the numbers: weight, height and body fat together. A teen's stays
    // the coach's own, as nothing here is about their fat.
    val measured = step >= IntroStep.BODY && !teen && !tooYoung
    fun shaped(kg: Double, percent: Double) = com.squeeze.core.motion.StageBody.of(body, kg, height.toDouble(), percent)
    val coach = com.squeeze.core.motion.StageBody.coach(body)
    val today = when {
        measured -> shaped(weight.toDouble(), fat.toDouble())
        step != IntroStep.GOAL -> coach
        else -> when (option) {
            GoalOption.LOSE_FAT -> coach
            GoalOption.BUILD_MUSCLE -> coach.copy(fatPercent = coach.fatPercent + 2, build = 1f)
            GoalOption.RECOMP -> coach.copy(build = 0.5f)
            GoalOption.REACH_WEIGHT -> coach.copy(fatPercent = coach.fatPercent + 4, build = 0.2f)
        }
    }
    val scene = IntroScene(
        step = step,
        name = name,
        sports = sports.value,
        heightCm = height,
        today = today,
        goal = if (measured) shaped(target.weightKg, target.bodyFatPercent) else today,
        days = DayOfWeek.entries.map { it in days.value },
        time = time,
        locked = locked,
        pulse = pulse,
        female = sex == Sex.FEMALE,
    )
    fun lockOn(sound: Boolean = true) {
        pulse++
        if (sound) GymSounds.play(context, GymSound.SCAN_LOCK)
    }

    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = if (light) ThemeMode.LIGHT else ThemeMode.DARK) { CompositionLocalProvider(LocalLightness provides lightness) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Night)) {
            var panelTop by remember { mutableFloatStateOf(0f) }
            val density = LocalDensity.current
            val head = with(density) { WindowInsets.statusBars.getTop(this) + 62.dp.toPx() }
            IntroStage(scene, head, { panelTop }, lightness, Modifier.fillMaxSize())

            val tallest = maxHeight * 0.62f
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onGloballyPositioned { panelTop = it.positionInParent().y }
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent, 0.46f to Night.copy(alpha = 0.9f), 1f to Night,
                            startY = 0f, endY = with(density) { 96.dp.toPx() },
                        ),
                    )
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, top = 44.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                key(step) {
                    val arrive = remember { Animatable(if (still) 1f else 0f) }
                    LaunchedEffect(Unit) { arrive.animateTo(1f, tween(480, easing = Glide)) }
                    Column(
                        Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .graphicsLayer { alpha = arrive.value; translationY = (1 - arrive.value) * 20.dp.toPx() }
                            .heightIn(max = tallest)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        when (step) {
                            IntroStep.LANGUAGE -> LanguageStep()
                            IntroStep.WELCOME -> {
                                Text("Your body, read in light.", color = Ink, fontFamily = Outfit, fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.Medium)
                                Note("One photo becomes your body fat, your muscles and your plan. It all stays on your phone.")
                            }
                            IntroStep.NAME -> NameStep(name, onDone = { move(1) }) {
                                val first = name.isBlank() && it.isNotBlank()
                                name = it
                                Nickname.set(context, it)
                                if (first) pulse++
                            }
                            IntroStep.GOAL -> GoalStep(option, if (teen) TeenUi.options else GoalOption.entries) {
                                option = it
                                followToday()
                                lockOn()
                            }
                            IntroStep.SPORTS -> SportStep(sports.value) { d ->
                                val adding = d !in sports.value
                                sports.value = if (adding) sports.value + d else sports.value - d
                                if (adding) GymSounds.play(context, GymSound.SCAN_LOCK)
                            }
                            IntroStep.BODY -> {
                                Title("Your body today")
                                Segments(listOf(Sex.MALE to "Man", Sex.FEMALE to "Woman"), sex) {
                                    sex = it
                                    knownFat = null
                                    followToday()
                                    lockOn()
                                }
                                TickDial("Height", height, "cm", 120..230) { height = it; followToday() }
                                TickDial("Weight", weight, "kg", 30..200) { weight = it; followToday() }
                                TickDial(if (tooYoung) "Born" else "Born, age {0}".let { Translator.tr(it).replace("{0}", "$age") }, birthYear, "", 1940..LocalDate.now().year - 8) { birthYear = it; followToday() }
                                if (tooYoung) {
                                    AgeNote("Squeeze is for ages 13 and up.", "See you on your 13th birthday. Until then, play outside and move every day.")
                                } else if (teen) {
                                    AgeNote("Your teen program", "Built for a growing body: skill, strength and good habits first, with food for growth.")
                                }
                            }
                            IntroStep.TARGET -> {
                                Title("Where are we going?")
                                TickDial(if (knownFat == null) "Body fat today, our guess" else "Body fat today", fat, "%", (if (body == Sex.FEMALE) 12 else 5)..45) {
                                    knownFat = it
                                    followToday()
                                }
                                val lightest = ceil(NutritionPlanner.minSafeWeightKg(height.toDouble())).toInt()
                                TickDial(
                                    "Target weight", target.weightKg.toInt(), "kg",
                                    minOf(maxOf((weight * 0.75).toInt(), lightest), weight)..(weight * 1.2).toInt(),
                                ) { chosenWeight = it }
                                val atFloor = target.bodyFatPercent.toInt() <= lowestFat
                                TickDial(
                                    when {
                                        !atFloor -> "Target body fat"
                                        fat < floor -> "Target body fat, no lower than today"
                                        else -> Translator.tr("Target body fat, {0}% is the lowest").replace("{0}", "$lowestFat")
                                    },
                                    target.bodyFatPercent.toInt(), "%", lowestFat..maxOf(40, fat),
                                ) { chosenFat = it }
                                Segments(HORIZONS.map { it to Translator.tr("{0} wk").replace("{0}", "$it") }, weeks) { weeks = it }
                                PaceNote(body, weight, fat, target, weeks) {
                                    option = GoalOption.BUILD_MUSCLE
                                    followToday()
                                    lockOn()
                                }
                            }
                            IntroStep.WEEK -> WeekStep(days.value, { day ->
                                val adding = day !in days.value
                                days.value = if (adding) days.value + day else days.value - day
                                if (adding) GymSounds.play(context, GymSound.PLATE_ON, delayMs = 150)
                            }, time) { time = it }
                            IntroStep.PROGRAM -> ProgramStep(
                                program = OnboardingProgram(level, split, caliSplit),
                                sports = sports.value,
                                days = days.value,
                                goal = option.goal,
                                teen = teen,
                                ageYears = age,
                                onLevel = { level = it; pulse++ },
                                onSplit = { split = it; pulse++ },
                                onCaliSplit = { caliSplit = it; pulse++ },
                            )
                            IntroStep.SAFETY -> SafetyStep(locked, {
                                locked = it
                                SecuritySettings.setLockEnabled(context, it)
                                lockOn()
                            }, onThemeChange)
                            IntroStep.PLAN -> PlanStep(
                                name = name,
                                days = days.value,
                                target = target.takeIf { !teen },
                                day = LocalDate.now().plusWeeks(weeks.toLong()),
                                inputs = NutritionInputs(
                                    sex = body, ageYears = age, heightCm = height.toDouble(), weightKg = weight.toDouble(),
                                    bodyFatPercent = knownFat?.toDouble(), goal = option.goal, trainingAge = level,
                                    trainingDaysPerWeek = days.value.size,
                                    targetWeightKg = target.weightKg.takeIf { !teen }, targetBodyFatPercent = target.bodyFatPercent.takeIf { !teen },
                                    daysToDeadline = if (teen) null else weeks * 7L,
                                    trainingTime = time, trainingDays = DayOfWeek.entries.map { it in days.value },
                                ),
                                sports = sports.value,
                                program = OnboardingProgram(level, split, caliSplit),
                                teen = teen,
                                onLine = { pulse++; GymSounds.play(context, GymSound.SCAN_LOCK) },
                            ) {
                                planReady = true
                                pulse++
                                GymSounds.play(context, GymSound.SCAN_REVEAL)
                            }
                        }
                    }
                }
                val enabled = when (step) {
                    IntroStep.SPORTS -> sports.value.isNotEmpty()
                    IntroStep.BODY -> sex != null && !tooYoung
                    IntroStep.WEEK -> days.value.isNotEmpty()
                    IntroStep.PLAN -> planReady && !leaving.isRunning && leaving.value == 0f
                    else -> true
                }
                Cta(
                    when (step) {
                        IntroStep.WELCOME -> "Let's begin"
                        IntroStep.NAME -> if (name.isBlank()) "Skip" else Translator.tr("Nice to meet you, {0}").replace("{0}", name.trim())
                        IntroStep.TARGET -> "That is my goal"
                        IntroStep.WEEK -> if (days.value.size == 1) "Train 1 day a week" else Translator.tr("Train {0} days a week").replace("{0}", "${days.value.size}")
                        IntroStep.SAFETY -> "Show me my plan"
                        IntroStep.PLAN -> "See my plan"
                        else -> "Continue"
                    },
                    enabled,
                ) {
                    when (step) {
                        IntroStep.PLAN -> coroutines.launch {
                            GymSounds.play(context, GymSound.WHOOSH)
                            if (still) leaving.snapTo(1f) else leaving.animateTo(1f, tween(620, easing = Glide))
                            finish()
                        }
                        else -> {
                            if (step == IntroStep.WELCOME) GymSounds.play(context, GymSound.SCAN_LASER)
                            planReady = false
                            move(1)
                        }
                    }
                }
                if (step == IntroStep.WELCOME) {
                    Text(
                        "Coming back? Restore your data",
                        color = Ice,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 4.dp).clip(CircleShape).clickable(role = Role.Button) { restore = true }.padding(horizontal = 18.dp, vertical = 13.dp),
                    )
                }
            }

            TopBar(step, onBack = { move(-1) })
            if (restore) RestoreSheet { restore = false }

            // Home opens as a circle out of the button, in the ground it stands on.
            if (leaving.value > 0f) {
                val ground = if (light) Brand.Ground else Brand.DarkGround
                Canvas(Modifier.fillMaxSize().clickable(enabled = false) {}) {
                    val from = Offset(size.width / 2, size.height * 0.92f)
                    drawCircle(Blue, hypot(size.width / 2, from.y) * (leaving.value * 1.35f).coerceAtMost(1.05f), from)
                    drawCircle(ground, hypot(size.width / 2, from.y) * 1.05f * ((leaving.value - 0.25f) / 0.75f).coerceIn(0f, 1f), from)
                }
            }
        }
    } }
}

private val Glide = CubicBezierEasing(0.22f, 0.9f, 0.24f, 1f)

/** Back and how far along, or the name of the app on the first screen. */
@Composable
private fun TopBar(step: IntroStep, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(62.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (step <= IntroStep.WELCOME) {
            Box(Modifier.padding(start = 8.dp)) { com.squeeze.app.ui.brand.SqueezeWordmark(markSize = 28.dp, fontSize = 17.sp) }
            Spacer(Modifier.weight(1f))
            if (Translator.ARABIC_AVAILABLE && step == IntroStep.WELCOME) LanguageSwitch()
        } else {
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Translator.tr("Go back"), tint = Ink)
            }
            val last = IntroStep.entries.lastIndex
            val share by animateFloatAsState(step.ordinal / last.toFloat(), tween(700, easing = Glide), label = "progress")
            val ink = Ink
            val tip = shade(0xFFD6EAFF, 0xFF36A0FF)
            Canvas(
                Modifier.weight(1f).padding(start = 4.dp, end = 14.dp).height(4.dp).clip(CircleShape)
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo(step.ordinal.toFloat(), 0f..last.toFloat()) },
            ) {
                drawRect(ink.copy(alpha = 0.15f))
                val wide = size.width * share
                drawRect(
                    Brush.horizontalGradient(listOf(Blue, tip), startX = 0f, endX = wide.coerceAtLeast(1f)),
                    Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - wide else 0f, 0f), Size(wide, size.height),
                )
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, color = Ink, fontFamily = Outfit, fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Soft, fontSize = 15.5.sp, lineHeight = 22.sp, modifier = modifier.padding(top = 8.dp))
}

@Composable
private fun Cta(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(top = 18.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(CircleShape)
            .background(if (enabled) Blue else shade(0xFF1C2B4A, 0xFFCBD8EE))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Disabled reads as disabled but stays legible: white at 60% on a muted navy fill.
        Text(text, color = if (enabled) Color.White else Ink.copy(alpha = 0.6f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** One choice out of a few, side by side. */
@Composable
private fun <T> Segments(options: List<Pair<T, String>>, picked: T?, onPick: (T) -> Unit) {
    Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(CircleShape).background(Card)) {
        options.forEach { (value, label) ->
            val on = value == picked
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).background(if (on) Blue else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onPick(value) }.padding(horizontal = 4.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) Color.White else Soft, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/**
 * A number on a ruler: slide along it for big moves, minus and plus for one at a time. Each step
 * ticks under the finger.
 */
@Composable
private fun TickDial(label: String, value: Int, unit: String, range: IntRange, onChange: (Int) -> Unit) {
    val view = LocalView.current
    val now by rememberUpdatedState(value)
    val limits by rememberUpdatedState(range)
    val change by rememberUpdatedState(onChange)
    fun set(to: Int) {
        val v = to.coerceIn(limits.first, limits.last)
        if (v == now) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        change(v)
    }
    val words = Translator.tr(label)
    val ink = Ink
    // Numbers and rulers read left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Soft, fontSize = 15.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                Nudge("\u2212", words) { set(now - 1) }
                com.squeeze.app.ui.i18n.NumberAndUnit { Row(Modifier.widthIn(min = 82.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    androidx.compose.material3.Text("$value", color = Ink, fontFamily = Outfit, fontSize = 28.sp, fontWeight = FontWeight.Medium)
                    if (unit.isNotEmpty()) androidx.compose.material3.Text(Translator.tr(unit), color = Ice, fontSize = 15.sp, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                } }
                Nudge("+", words) { set(now + 1) }
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .semantics {
                        contentDescription = words
                        stateDescription = Translator.tr("$value $unit")
                        progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), range.first.toFloat()..range.last.toFloat(), (range.last - range.first - 1).coerceAtLeast(0))
                        setProgress { set(it.roundToInt()); true }
                    }
                    .pointerInput(Unit) { detectTapGestures { set(at(it.x, size.width, limits)) } }
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            set(at(change.position.x, size.width, limits))
                        }
                    },
            ) {
                val gap = 10.dp.toPx()
                val line = 2.dp.toPx()
                val share = if (range.last == range.first) 0f else ((value - range.first).toFloat() / (range.last - range.first)).coerceIn(0f, 1f)
                val here = (size.width - line) * share
                var x = 0f
                while (x <= size.width - line) {
                    drawRect(if (x <= here) Sky else ink.copy(alpha = 0.28f), Offset(x, size.height * 0.25f), Size(line, size.height * 0.5f))
                    x += gap
                }
                drawRect(ink, Offset(here, size.height * 0.1f), Size(3.dp.toPx(), size.height * 0.8f))
            }
        }
    }
}

private fun at(x: Float, width: Int, range: IntRange): Int =
    range.first + ((x / width.coerceAtLeast(1)).coerceIn(0f, 1f) * (range.last - range.first)).roundToInt()

@Composable
private fun Nudge(sign: String, label: String, onClick: () -> Unit) {
    val words = (if (sign == "+") Translator.tr("More") else Translator.tr("Less")) + ", " + label
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Text(sign, color = Ice, fontSize = 24.sp) }
}

/** The first question: the name the coach greets the user by. His points spell it as it is typed. */
@Composable
private fun ColumnScope.NameStep(name: String, onDone: () -> Unit, onName: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Title("What should I call you?")
    val hint = Translator.tr("Your nickname")
    BasicTextField(
        value = name,
        onValueChange = { onName(it.take(Nickname.MAX_LENGTH)) },
        singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 30.sp, fontFamily = Outfit, fontWeight = FontWeight.Medium),
        cursorBrush = SolidColor(Sky),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); onDone() }),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                if (name.isEmpty()) Text("Your nickname", color = shade(0xFF8296BD, 0xFF5E7096), fontFamily = Outfit, fontSize = 30.sp, fontWeight = FontWeight.Medium)
                inner()
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = hint },
    )
    Box(Modifier.fillMaxWidth().height(2.dp).background(Sky))
    Note("Your coach uses it to cheer you on. You can skip it.")
}

private fun GoalOption.line() = when (this) {
    GoalOption.LOSE_FAT -> "Heavy lifts, a little less food."
    GoalOption.BUILD_MUSCLE -> "Heavier sets, a small surplus."
    GoalOption.RECOMP -> "Less fat, more muscle, same weight."
    GoalOption.REACH_WEIGHT -> "Your number, by your date."
}

@Composable
private fun ColumnScope.GoalStep(selected: GoalOption, options: List<GoalOption>, onSelect: (GoalOption) -> Unit) {
    Title("What do you want to change?")
    Spacer(Modifier.height(6.dp))
    options.chunked(2).forEach { row ->
        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { option ->
                val on = option == selected
                Column(
                    Modifier.weight(1f).heightIn(min = 92.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Blue else Card)
                        .selectable(selected = on, role = Role.RadioButton) { onSelect(option) }.padding(14.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(option.label, color = if (on) Color.White else Ink, fontFamily = Outfit, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Text(option.line(), color = if (on) Color(0xFFE2EDFF) else Soft, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
}

/** The sports the week is built from: as many as the user trains, at least one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.SportStep(selected: Set<Discipline>, onToggle: (Discipline) -> Unit) {
    Title("What do you train?")
    FlowRow(
        Modifier.padding(top = 16.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Discipline.entries.forEach { d ->
            val on = d in selected
            Row(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (on) Blue else Card)
                    .toggleable(value = on, role = Role.Checkbox) { onToggle(d) }.padding(horizontal = 15.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(com.squeeze.app.ui.training.SportIcons.of(d), contentDescription = null, tint = if (on) Color.White else Ink, modifier = Modifier.size(18.dp))
                Text(d.short(), color = if (on) Color.White else Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 7.dp))
            }
        }
    }
}

/** What the target and its date ask of this body, in a line, and a way out when it is too much. */
@Composable
private fun PaceNote(sex: Sex, weight: Int, fat: Int, target: StartingTarget.Target, weeks: Int, onBuild: () -> Unit) {
    val pace = StartingTarget.pace(sex, weight.toDouble(), fat.toDouble(), target, weeks)
    val perWeek = (target.weightKg - weight) / weeks
    val date = LocalDate.now().plusWeeks(weeks.toLong()).format(DateTimeFormatter.ofPattern("d MMMM", Translator.formatLocale()))
    val rate = String.format(java.util.Locale.US, "%.1f", abs(perWeek))
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (pace == StartingTarget.Pace.ALREADY_LEAN) {
            Text(Translator.tr("{0}% is already lean.").replace("{0}", "$fat"), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Cutting from here costs muscle. Building is the better road.", color = Soft, fontSize = 15.sp, lineHeight = 20.sp)
            Text(
                "Switch my goal to Build muscle",
                color = Ice, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onBuild).padding(vertical = 13.dp),
            )
        } else {
            Text(
                when {
                    abs(perWeek) < 0.05 -> Translator.tr("{0}, at the same weight").replace("{0}", date)
                    perWeek < 0 -> Translator.tr("{0}, about {1} kg a week down").replace("{0}", date).replace("{1}", rate)
                    else -> Translator.tr("{0}, about {1} kg a week up").replace("{0}", date).replace("{1}", rate)
                },
                color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(
                when (pace) {
                    StartingTarget.Pace.LOSS_TOO_FAST -> "That is fast enough to cost muscle. Give it more weeks."
                    StartingTarget.Pace.GAIN_TOO_FAST -> "Muscle is built slower than that. Give it more weeks."
                    StartingTarget.Pace.CONTEST_LEAN -> Translator.tr("{0}% is contest lean: reach it, then ease back up.").replace("{0}", "${target.bodyFatPercent.toInt()}")
                    else -> "A pace you can hold."
                },
                color = Soft, fontSize = 15.sp, lineHeight = 20.sp,
            )
        }
    }
}

/** A short note under the year of birth: the teen program, or the minimum age. */
@Composable
private fun AgeNote(title: String, body: String) {
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Card).padding(14.dp)) {
        Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(body, color = Soft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** Each day is a plate on the bar he holds; the time of day sets the light he stands in. */
@Composable
private fun ColumnScope.WeekStep(days: Set<DayOfWeek>, onDay: (DayOfWeek) -> Unit, time: TrainingTime?, onTime: (TrainingTime) -> Unit) {
    Title("Load your week")
    Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            val on = day in days
            val lift by animateFloatAsState(if (on) -6f else 0f, tween(260, easing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)), label = "day")
            Box(
                Modifier.weight(1f).height(62.dp).offset(y = lift.dp).clip(RoundedCornerShape(18.dp)).background(if (on) shade(0xFFFFFFFF, 0xFF1768FF) else Card)
                    .toggleable(value = on, role = Role.Checkbox) { onDay(day) },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    dayShort(day.value - 1), color = if (on) shade(0xFF0B1B3F, 0xFFFFFFFF) else Ink, fontFamily = Outfit, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                )
            }
        }
    }
    Segments(
        listOf(TrainingTime.EARLY_MORNING to "Morning", TrainingTime.AFTERNOON to "Midday", TrainingTime.EVENING to "Evening", TrainingTime.NIGHT to "Late"),
        time,
        onTime,
    )
}

/** How long they have trained, and how the week is divided, with the days it makes underneath. */
@Composable
private fun ColumnScope.ProgramStep(
    program: OnboardingProgram,
    sports: Set<Discipline>,
    days: Set<DayOfWeek>,
    goal: Goal,
    teen: Boolean,
    ageYears: Int,
    onLevel: (TrainingAge) -> Unit,
    onSplit: (SplitStyle) -> Unit,
    onCaliSplit: (CaliSplit) -> Unit,
) {
    val gym = Discipline.GYM in sports
    val cali = Discipline.CALISTHENICS in sports
    val week by produceState<HybridWeek?>(null, program, sports, days, goal) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                HybridPlanner.plan(
                    sports, days.size, goal, program.age, teen = teen, ageYears = ageYears,
                    trainingWeekdays = days.map { it.value - 1 },
                    split = program.split, caliSplit = program.caliSplit, cardio = true,
                )
            }.getOrNull()
        }
    }
    Title("Shape your program")
    Ask("How long have you trained?")
    ExperiencePicker(program.age, onLevel)
    if (gym) {
        Ask("How do you like to split your gym days?")
        SplitPicker(program.split, if (cali) null else week?.days?.count { d -> d.sessions.any { it.discipline == Discipline.GYM } } ?: days.size, onSplit)
    }
    if (cali) {
        Ask(if (gym) "How should gym and calisthenics combine?" else "How do you like to split calisthenics?")
        CaliSplitPicker(program.caliSplit, gym, onCaliSplit)
    }
    week?.let {
        Ask("Your week")
        WeekChips(it)
    }
    Note("You can change this any time in Train.", Modifier.padding(top = 4.dp))
}

/** A question inside a step that asks more than one. */
@Composable
private fun Ask(text: String) {
    Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
}

/** The fingerprint lock, a backup to the user's own Drive, and the app's look. */
@Composable
private fun ColumnScope.SafetyStep(locked: Boolean, onLock: (Boolean) -> Unit, onThemeChange: (ThemeMode) -> Unit) {
    val light = !com.squeeze.app.ui.theme.LocalIsDarkTheme.current
    val context = LocalContext.current
    Title("Keep it safe")
    if (SecuritySettings.canLock(context)) {
        Row(
            Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 66.dp).toggleable(value = locked, role = Role.Switch, onValueChange = onLock),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Text("Lock with your fingerprint", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Asked each time you open the app.", color = Soft, fontSize = 13.5.sp)
            }
            Switch(checked = locked, onCheckedChange = null)
        }
    }
    Text("Back up to your Google Drive", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
    com.squeeze.app.ui.backup.GoogleBackupCard(compact = true)
    Segments(listOf(ThemeMode.DARK to "Dark app", ThemeMode.LIGHT to "Light app"), if (light) ThemeMode.LIGHT else ThemeMode.DARK, onThemeChange)
}

/** The plan, a line at a time, in the numbers the app itself will use. */
@Composable
private fun ColumnScope.PlanStep(
    name: String,
    days: Set<DayOfWeek>,
    target: StartingTarget.Target?,
    day: LocalDate,
    inputs: NutritionInputs,
    sports: Set<Discipline>,
    program: OnboardingProgram,
    teen: Boolean,
    onLine: () -> Unit,
    onReady: () -> Unit,
) {
    val still = rememberReducedMotion()
    var macros by remember { mutableStateOf<Macros?>(null) }
    var shown by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    val date = day.format(DateTimeFormatter.ofPattern("d MMMM", Translator.formatLocale()))
    val picked = DayOfWeek.entries.filter { it in days }
    val rows = listOfNotNull(
        Translator.tr("Training") to if (picked.size > 4) Translator.tr("{0} days a week").replace("{0}", "${picked.size}") else picked.joinToString(" ") { dayShort(it.value - 1) },
        macros?.let { Translator.tr("Each day") to String.format(java.util.Locale.US, "%,d kcal", it.calories) },
        macros?.let { Translator.tr("Protein") to Translator.tr("${it.proteinG} g") },
        target?.let { Translator.tr("Goal by {0}").replace("{0}", date) to "${it.weightKg.toInt()} kg" },
        Translator.tr("First up") to Translator.tr("A 30 second scan"),
    )
    LaunchedEffect(Unit) {
        macros = withContext(Dispatchers.Default) {
            runCatching {
                val week = HybridPlanner.plan(
                    sports, days.size, inputs.goal, inputs.trainingAge, teen = teen, ageYears = inputs.ageYears,
                    trainingWeekdays = days.map { it.value - 1 },
                    split = program.split,
                    caliSplit = program.caliSplit,
                    cardio = true,
                )
                NutritionPlanner.plan(inputs.copy(plannedExerciseKcalPerDay = week.netKcalPerDay(inputs.weightKg)), teen).average
            }.getOrNull()
        }
        val lines = if (macros == null) 2 else 4
        val total = lines + if (target != null) 1 else 0
        if (!still) delay(850)
        while (shown < total) {
            shown++
            onLine()
            if (!still) delay(440)
        }
        ready = true
        onReady()
    }
    Title(
        when {
            !ready -> "Building your plan"
            name.isBlank() -> "Your plan is ready"
            else -> Translator.tr("Ready when you are, {0}").replace("{0}", name.trim())
        },
    )
    Spacer(Modifier.height(8.dp))
    rows.forEachIndexed { i, (label, value) ->
        val seen by animateFloatAsState(if (i < shown) 1f else 0f, tween(600, easing = Glide), label = "line")
        Column(Modifier.graphicsLayer { alpha = seen; translationY = (1 - seen) * 14.dp.toPx() }) {
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = Soft, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
                Text(value, color = Ink, fontFamily = Outfit, fontSize = 20.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ice.copy(alpha = 0.17f)))
        }
    }
}

/** Every word in the app changes at once; the answers given so far stay. */
private fun switchTo(context: android.content.Context, language: AppLanguage) {
    Translator.setLanguage(context, language)
    var c = context
    while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
    (c as? android.app.Activity)?.recreate()
}

/**
 * The first step: the language the app is written in, each named in its own words so it can be
 * found by someone who cannot read the other. The phone's language is picked to start with.
 */
@Composable
private fun ColumnScope.LanguageStep() {
    val context = LocalContext.current
    val current = if (Translator.arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH
    Title("Choose your language")
    Note("You can change it later in You.")
    Spacer(Modifier.height(8.dp))
    listOf(
        AppLanguage.ARABIC to "العربية",
        AppLanguage.ENGLISH to "English",
    ).forEach { (language, name) ->
        val on = language == current
        val arabic = language == AppLanguage.ARABIC
        // Each card reads the way its own language does.
        CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Blue else Card)
                    .selectable(selected = on, role = Role.RadioButton) { if (!on) switchTo(context, language) }.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val face = if (arabic) com.squeeze.app.ui.theme.ArabicFont else Outfit
                androidx.compose.material3.Text(name, color = if (on) Color.White else Ink, fontFamily = face, fontSize = 21.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(end = 12.dp))
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent).border(2.dp, if (on) Color.White else Soft, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (on) Box(Modifier.size(12.dp).clip(CircleShape).background(Blue)) }
            }
        }
    }
}

/** EN or عربي, small, in the corner: every word in the app switches at once. The coach's voice stays as it is. */
@Composable
private fun LanguageSwitch() {
    val context = LocalContext.current
    val current = remember { if (Translator.arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier.clip(SqueezeShape.Pill).background(Night.copy(alpha = 0.55f)).border(1.dp, Ink.copy(alpha = 0.18f), SqueezeShape.Pill).padding(3.dp),
        ) {
            listOf(AppLanguage.ENGLISH to "EN", AppLanguage.ARABIC to "عربي").forEach { (language, label) ->
                val on = language == current
                androidx.compose.material3.Text(
                    label,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = if (on) shade(0xFF0B1B3F, 0xFFFFFFFF) else Soft,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(if (on) shade(0xFFFFFFFF, 0xFF1768FF) else Color.Transparent)
                        .clickable {
                            if (!on) switchTo(context, language)
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

/** Restoring an earlier backup, kept out of the way of a new user. */
@Composable
private fun RestoreSheet(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().background(Night.copy(alpha = 0.6f)).clickable(onClick = onDismiss)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(SqueezeShape.SheetTop)
                .background(Card)
                .border(1.dp, Line, SqueezeShape.SheetTop)
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(20.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(CircleShape).background(shade(0xFF3A4B6B, 0xFFB4C4E2)))
            Text("Restore your data", color = Ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Text(
                "Sign in with Google to bring back your numbers and logs from your Drive. Photos are not in the backup.",
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
            )
            com.squeeze.app.ui.backup.GoogleBackupCard(compact = true)
        }
    }
}
