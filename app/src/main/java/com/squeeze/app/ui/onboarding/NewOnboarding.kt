package com.squeeze.app.ui.onboarding

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.R
import com.squeeze.app.i18n.AppLanguage
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.components.CoachClip
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.settings.GoalOption
import com.squeeze.app.ui.training.short
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate

private val Night = Color(0xFF07101F)
private val Card = Color(0xFF101A2C)
private val Line = Color(0xFF233457)
private val Soft = Color(0xFFD3DDF2)
private val Muted = Color(0xFFA9BAD9)
/** Gold is for Pro alone here; the PRO tag. */
private val Gold = Color(0xFFF5C55E)
/** Selection and accents. */
private val Blue = Color(0xFF36A0FF)
/** The coach's spoken line, light blue on night. */
private val Spoken = Color(0xFFB9D3FF)
private val Action = Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA)))

private const val STEPS = 7

/**
 * First launch: the coach on video full screen, then six short steps, each with the coach
 * saying one line: the name, the goal, the body, the week and its usual time, keeping progress safe with
 * Google, and the plan putting itself together.
 *
 * Height, year of birth and sex stay required: every equation in the app needs them. The rest
 * has sensible defaults, so nothing here can trap the user. Always dark, like the coach videos.
 */
@Composable
fun NewOnboardingScreen(
    onComplete: (heightCm: Double, birthYear: Int, sex: Sex, goal: Goal, trainingDays: Int, time: TrainingTime?, target: OnboardingTarget?, sports: Set<com.squeeze.core.workout.Discipline>) -> Unit,
    themeMode: com.squeeze.app.ui.theme.ThemeMode = com.squeeze.app.ui.theme.ThemeMode.DARK,
    onThemeChange: (com.squeeze.app.ui.theme.ThemeMode) -> Unit = {},
) {
    // Saved across a process death: a user who leaves mid-onboarding comes back to the same step
    // with the same answers, not to the welcome video.
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var option by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(GoalOption.BUILD_MUSCLE) }
    var sex by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Sex?>(null) }
    var height by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(175f) }
    // Today's weight: kept so the first scan opens with it and the plans start from it.
    var weight by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(75f) }
    var birthYear by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(1995f) }
    var time by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<TrainingTime?>(TrainingTime.EVENING) }
    // The target: null until the user moves it, so it follows today's weight and the goal.
    var targetWeight by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Float?>(null) }
    var targetFat by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Float?>(null) }
    var targetWeeks by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(12) }
    val days = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.MutableState<Set<DayOfWeek>>, Int>(
            save = { state -> state.value.map { it.value } },
            restore = { saved -> mutableStateOf(saved.map { DayOfWeek.of(it) }.toSet()) },
        ),
    ) { mutableStateOf(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) }
    // The sports the week is built from; the gym is picked to start with.
    val sports = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.MutableState<Set<com.squeeze.core.workout.Discipline>>, String>(
            save = { state -> state.value.map { it.name } },
            restore = { saved -> mutableStateOf(saved.mapNotNull { n -> runCatching { com.squeeze.core.workout.Discipline.valueOf(n) }.getOrNull() }.toSet()) },
        ),
    ) { mutableStateOf(setOf(com.squeeze.core.workout.Discipline.GYM)) }
    com.squeeze.app.ui.theme.SystemBarIcons(darkGround = true)
    androidx.activity.compose.BackHandler(enabled = step > 0) { step-- }
    val context = LocalContext.current
    val teen = com.squeeze.app.ui.settings.TeenUi.isTeen(birthYear.toInt())
    val tooYoung = com.squeeze.app.ui.settings.TeenUi.tooYoung(birthYear.toInt())
    // The teen program has no fat loss or making weight: a goal picked before the age was known
    // falls back to a teen one.
    LaunchedEffect(teen) { if (teen) option = com.squeeze.app.ui.settings.TeenUi.safe(option) }

    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
      androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.components.LocalFemaleCoach provides false) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1F4A), Night, Night)))) {
            if (step == 0) {
                Welcome(onBegin = { step = 1 })
                return@Box
            }
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Header(step, onBack = { step-- })
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 14 }) togetherWith fadeOut(tween(180)) },
                    modifier = Modifier.weight(1f),
                    label = "step",
                ) { s ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 18.dp)) {
                        when (s) {
                            1 -> NameStep()
                            2 -> GoalStep(option, teen) { option = it }
                            3 -> SportStep(sports.value) { d -> sports.value = if (d in sports.value) sports.value - d else sports.value + d }
                            4 -> {
                                BodyStep(sex, { sex = it }, height, { height = it }, birthYear, { birthYear = it }, teen, tooYoung, weight = weight, onWeight = { weight = it })
                                // Ages 13 to 17 get no body fat or weight target and no date.
                                if (!teen && !tooYoung) {
                                    TargetSection(
                                        weight = targetWeight ?: suggestedWeight(option, weight),
                                        onWeight = { targetWeight = it },
                                        fat = targetFat ?: suggestedFat(option, sex),
                                        onFat = { targetFat = it },
                                        weeks = targetWeeks,
                                        onWeeks = { targetWeeks = it },
                                    )
                                }
                            }
                            5 -> WeekStep(days.value, { days.value = it }, time) { time = it }
                            6 -> AccountStep(themeMode, onThemeChange)
                            else -> PlanStep(option, days.value)
                        }
                    }
                }
                val ready = when (step) {
                    3 -> sports.value.isNotEmpty()
                    4 -> sex != null && !tooYoung
                    5 -> days.value.isNotEmpty()
                    else -> true
                }
                Cta(
                    text = when (step) {
                        5 -> "Build my plan"
                        STEPS -> "See my plan"
                        else -> "Continue"
                    },
                    enabled = ready,
                ) {
                    if (step < STEPS) {
                        step++
                    } else {
                        // The days themselves, not only how many, so the week trains on them.
                        com.squeeze.app.ui.settings.TrainingDays.save(context, days.value)
                        com.squeeze.app.data.settings.WeightMemory.remember(context, weight.toDouble())
                        val target = if (teen) {
                            null
                        } else {
                            OnboardingTarget(
                                bodyFatPercent = (targetFat ?: suggestedFat(option, sex)).toDouble(),
                                weightKg = (targetWeight ?: suggestedWeight(option, weight)).toDouble(),
                                epochDay = LocalDate.now().plusWeeks(targetWeeks.toLong()).toEpochDay(),
                            )
                        }
                        onComplete(height.toDouble(), birthYear.toInt(), sex ?: Sex.MALE, option.goal, days.value.size, time, target, sports.value)
                    }
                }
            }
        }
      }
    }
}

@Composable
private fun Cta(text: String, enabled: Boolean, quiet: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        // Disabled reads as disabled but stays legible: white at 60% on a muted navy fill
        // (6:1), not 40% white left on the blue (1.9:1).
        color = if (enabled) Color.White else Color.White.copy(alpha = 0.6f),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(SqueezeShape.Tile)
            .background(if (quiet) Card else if (enabled) Color(0xFF1768FF) else Color(0xFF1C2B4A))
            .border(1.dp, if (quiet || !enabled) Line else Color(0xFF36A0FF), SqueezeShape.Tile)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 17.dp),
    )
}

/**
 * The first screens: the coach live with a scan running over him, the form coach counting a
 * rep, then every feature at a glance. Swipe or wait; "Let's begin" works from any of them.
 */
@Composable
private fun Welcome(onBegin: () -> Unit) {
    var restore by remember { mutableStateOf(false) }
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 3 })
    // Advance only from a settled page. Keyed on currentPage, the effect restarted halfway
    // through each slide (currentPage flips at the midpoint), cancelled its own animation and
    // left the pager frozen between two slides.
    LaunchedEffect(pager.settledPage) {
        delay(5200)
        if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.settledPage + 1) % 3)
    }
    Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.pager.HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> ScanSlide()
                1 -> CoachSlide()
                else -> FeaturesSlide()
            }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.brand.SqueezeWordmark(markSize = 28.dp, fontSize = 17.sp)
            Spacer(Modifier.weight(1f))
            if (Translator.ARABIC_AVAILABLE) LanguageSwitch()
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    val on = i == pager.currentPage
                    val w by androidx.compose.animation.core.animateDpAsState(if (on) 22.dp else 6.dp, label = "dot")
                    Box(Modifier.width(w).height(6.dp).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.3f)))
                }
            }
            val (title, body) = when (pager.currentPage) {
                0 -> "Your body, read in 30 seconds." to "One photo. Body fat, lean mass and every muscle, read. It stays on your phone."
                1 -> "A coach who counts every rep." to "Prop up your phone. Your coach counts, checks depth and calls the fix out loud."
                else -> "Scan. Train. Eat. One coach." to "Body scans, training and meals, all coached, all in one place."
            }
            Text(title, color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 14.dp))
            Text(body, color = Soft, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
            Cta("Let's begin", enabled = true, onClick = onBegin)
            Text(
                "Coming back? Restore your data",
                color = Soft,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { restore = true }.padding(vertical = 12.dp),
            )
        }
        if (restore) RestoreSheet { restore = false }
    }
}

/** The coach on video with a scan line sweeping him and the numbers it reads. */
@Composable
private fun ScanSlide() {
    Box(Modifier.fillMaxSize()) {
        CoachClip(R.raw.coach_welcome, Modifier.fillMaxWidth().fillMaxHeight(0.72f), poster = R.drawable.coach2_front)
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.72f).background(
                Brush.verticalGradient(0f to Night.copy(alpha = 0.6f), 0.2f to Color.Transparent, 0.55f to Color.Transparent, 1f to Night),
            ),
        )
        val sweep = androidx.compose.animation.core.rememberInfiniteTransition(label = "scan")
        val y by sweep.animateFloat(
            0.12f, 0.62f,
            androidx.compose.animation.core.infiniteRepeatable(tween(2200), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "line",
        )
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val yy = size.height * y
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0x5536A0FF), Color.Transparent), startY = yy - 40f, endY = yy + 40f),
                topLeft = androidx.compose.ui.geometry.Offset(0f, yy - 40f),
                size = androidx.compose.ui.geometry.Size(size.width, 80f),
            )
            drawLine(Color(0xFF7CC8FF), androidx.compose.ui.geometry.Offset(0f, yy), androidx.compose.ui.geometry.Offset(size.width, yy), strokeWidth = 3f)
        }
        Column(Modifier.statusBarsPadding().padding(start = 18.dp, top = 64.dp)) {
            LiveBadge()
        }
        // Placed by share of the screen, so the chips stay on the photo above the headline on
        // short phones too.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            ReadChip("Shoulders", "Strong", Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = maxHeight * 0.26f))
            ReadChip("Lean mass", "64.2 kg", Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = maxHeight * 0.38f))
            ReadChip("Body fat", "14.8%", Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = maxHeight * 0.50f), strong = true)
        }
    }
}

@Composable
private fun LiveBadge() {
    Row(
        Modifier.clip(CircleShape).background(Night.copy(alpha = 0.75f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFEF4444)))
        Text("Coach live", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
    }
}

/** A reading on a solid chip, so it stays legible over any part of the video. */
@Composable
private fun ReadChip(label: String, value: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    Row(
        modifier.clip(CircleShape).background(Night.copy(alpha = 0.88f)).border(if (strong) 1.5.dp else 1.dp, if (strong) Blue else Color(0x8036A0FF), CircleShape).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text("⁦$value⁩", color = Color(0xFF7CC8FF), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
    }
}

/** The coach mid squat in the camera frame: the rep count, the depth, and his spoken cue. */
@Composable
private fun CoachSlide() {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 64.dp).fillMaxWidth().fillMaxHeight(0.6f)
                .clip(SqueezeShape.Sheet).border(1.dp, Line, SqueezeShape.Sheet),
        ) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(R.drawable.demo_back_squat_b),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.6f to Color.Transparent, 1f to Night.copy(alpha = 0.8f))))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReadChip("Depth", "92°")
                ReadChip("Tempo", "3 1 1")
            }
            val reps by androidx.compose.animation.core.rememberInfiniteTransition(label = "reps").animateFloat(
                0.5f, 0.8f,
                androidx.compose.animation.core.infiniteRepeatable(tween(2600), androidx.compose.animation.core.RepeatMode.Reverse),
                label = "ring",
            )
            Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(104.dp).clip(CircleShape).background(Night.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                    drawArc(Color.White.copy(alpha = 0.12f), 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(7.dp.toPx()))
                    drawArc(Color(0xFF36A0FF), -90f, 360f * reps, false, style = androidx.compose.ui.graphics.drawscope.Stroke(7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text("⁦${(reps * 10).toInt()}/10⁩", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Light)
                    Text("Reps", color = Soft, style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(
                Modifier.align(Alignment.BottomStart).padding(14.dp).clip(SqueezeShape.Tile).background(Night.copy(alpha = 0.9f))
                    .border(1.dp, Color(0x803DDC97), SqueezeShape.Tile).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(LineIcons.Mic, contentDescription = null, tint = Color(0xFF3DDC97), modifier = Modifier.size(18.dp))
                Text("“Chest up, good depth”", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

/** Every feature, named, with what it does and whether it is free. */
@Composable
private fun FeaturesSlide() {
    val features = listOf(
        Triple(LineIcons.Scan, "Body scan", "Fat and muscle") to true,
        Triple(LineIcons.Insights, "Trend", "Every scan on a line") to true,
        Triple(LineIcons.Steps, "360 turn scan", "One slow turn") to true,
        Triple(LineIcons.Bell, "Coach alarm", "Wakes you to train") to true,
        Triple(LineIcons.Mic, "Form coach", "Counts reps by voice") to false,
        Triple(LineIcons.Person, "Physique check", "Muscles read live") to false,
        Triple(LineIcons.Film, "Video check", "Ten stage poses") to false,
        Triple(LineIcons.Train, "Your week", "Plan for your body") to false,
        Triple(LineIcons.Fuel, "Meals", "Foods you like") to false,
        Triple(LineIcons.Machine, "Machine scan", "Learn any machine") to false,
        Triple(LineIcons.Sun, "Morning", "Five coached minutes") to false,
    )
    // Three across and compact, so all eleven fit above the headline even on short phones.
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 64.dp)) {
        features.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (f, free) ->
                    Column(Modifier.weight(1f).clip(SqueezeShape.Tile).background(Card).border(1.dp, Line, SqueezeShape.Tile).padding(horizontal = 9.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Icon(f.first, contentDescription = null, tint = if (free) Color(0xFF3DDC97) else Color(0xFF7CC8FF), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (free) "FREE" else "PRO",
                                color = if (free) Color(0xFF3DDC97) else Gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            )
                        }
                        Text(f.second, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 5.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // A short last row keeps the same tile width as the rows above it.
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Back, the six steps by name, and the coach saying one line for the step. */
@Composable
private fun Header(step: Int, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Translator.tr("Back"), tint = Color.White)
        }
        listOf("Name", "Goal", "Sport", "Body", "Week", "You", "Plan").forEachIndexed { i, name ->
            val state = when {
                i + 1 < step -> 0
                i + 1 == step -> 1
                else -> 2
            }
            Column(Modifier.weight(1f).padding(start = 6.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(
                        when (state) {
                            0 -> Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF36A0FF)))
                            1 -> Brush.horizontalGradient(listOf(Color(0xFF36A0FF), Color(0xFF7CC8FF)))
                            else -> Brush.linearGradient(listOf(Line, Line))
                        },
                    ),
                )
                Text(
                    name,
                    color = if (state == 2) Muted else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
        }
    }
    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(R.drawable.pose_m_front_double_biceps),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.size(32.dp).clip(CircleShape).border(1.5.dp, Blue, CircleShape),
        )
        Text(
            "“" + Translator.tr(
                when (step) {
                    1 -> "I'm your coach. What do I call you?"
                    2 -> "Tell me your goal. I'll handle the rest."
                    3 -> "What do you train? Pick all that apply."
                    4 -> "A few details, then we get to work."
                    5 -> "Pick the days you'll actually keep."
                    6 -> "Make it yours. Keep your progress safe."
                    else -> "Done. Built on your body."
                },
            ) + "”",
            color = Spoken,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, color = Color.White, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Light, modifier = Modifier.padding(bottom = 18.dp))
}

/** A photo card that can be picked: the picture, a dark fade, the words on it, a tick when chosen. */
@Composable
private fun PhotoChoice(photo: Int, title: String, detail: String?, on: Boolean, height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(height).clip(SqueezeShape.Panel)
            .border(if (on) 2.dp else 1.dp, if (on) Color(0xFF36A0FF) else Line, SqueezeShape.Panel)
            .clickable(onClick = onClick),
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(photo),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (on) 1f else 0.7f },
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Transparent, 0.75f to Night.copy(alpha = 0.97f))))
        if (on) {
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(24.dp).clip(CircleShape).background(Color(0xFF36A0FF)), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(LineIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            detail?.let { Text(it, color = Soft, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun GoalOption.photo() = when (this) {
    // Onboarding shows the male coach only.
    GoalOption.LOSE_FAT -> R.drawable.pose_m_front_lat_spread
    GoalOption.BUILD_MUSCLE -> R.drawable.pose_m_front_double_biceps
    GoalOption.RECOMP -> R.drawable.pose_m_side_chest
    else -> R.drawable.pose_m_back_double_biceps
}

private fun GoalOption.week() = when (this) {
    GoalOption.LOSE_FAT -> "Heavy lifts. A little less food than you burn."
    GoalOption.BUILD_MUSCLE -> "Heavier sets. A small calorie surplus."
    GoalOption.RECOMP -> "Hard training. Eat exactly what you burn."
    else -> "Your number, by the date you pick."
}

@Composable
private fun GoalStep(selected: GoalOption, teen: Boolean, onSelect: (GoalOption) -> Unit) {
    StepTitle("What do you want to change?")
    (if (teen) com.squeeze.app.ui.settings.TeenUi.options else GoalOption.entries).chunked(2).forEach { row ->
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { option ->
                PhotoChoice(option.photo(), option.label, option.blurb, option == selected, 190.dp, Modifier.weight(1f)) { onSelect(option) }
            }
        }
    }
    Row(
        Modifier.padding(top = 4.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0x241768FF)).border(1.dp, Color(0x4D36A0FF), SqueezeShape.Tile).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(LineIcons.Train, contentDescription = null, tint = Color(0xFF7CC8FF), modifier = Modifier.size(18.dp))
        Text(selected.week(), color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun BodyStep(
    sex: Sex?,
    onSex: (Sex) -> Unit,
    height: Float,
    onHeight: (Float) -> Unit,
    year: Float,
    onYear: (Float) -> Unit,
    teen: Boolean = false,
    tooYoung: Boolean = false,
    weight: Float = 75f,
    onWeight: (Float) -> Unit = {},
) {
    StepTitle("Tell me about your body")
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PhotoChoice(R.drawable.pose_m_front, "Man", null, sex == Sex.MALE, 180.dp, Modifier.weight(1f)) { onSex(Sex.MALE) }
        PhotoChoice(R.drawable.pose_f_front, "Woman", null, sex == Sex.FEMALE, 180.dp, Modifier.weight(1f)) { onSex(Sex.FEMALE) }
    }
    NumberPicker("Height", height, "cm", 120f..230f, onHeight, Modifier.padding(top = 20.dp))
    NumberPicker("Weight", weight, "kg", 30f..250f, onWeight, Modifier.padding(top = 14.dp))
    NumberPicker(
        "Born",
        year,
        "",
        1940f..(LocalDate.now().year - 8).toFloat(),
        onYear,
        Modifier.padding(top = 14.dp),
        note = "${LocalDate.now().year - year.toInt()} " + Translator.tr("years"),
    )
    if (tooYoung) {
        AgeNote(
            "Squeeze is for ages 13 and up.",
            "See you on your 13th birthday. Until then, play outside and move every day.",
        )
    } else if (teen) {
        AgeNote(
            "Your teen program",
            "Built for a growing body: skill, strength and good habits first, with food for growth.",
        )
    }
    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(LineIcons.Lock, contentDescription = null, tint = Blue, modifier = Modifier.size(14.dp))
        Text("Your details stay on this phone", color = Soft, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
    }
}

/** The goal's numbers, asked once in onboarding and editable later in You. */
data class OnboardingTarget(val bodyFatPercent: Double, val weightKg: Double, val epochDay: Long)

/** A starting target from today's weight: down for fat loss, up for muscle, level for a recomp. */
private fun suggestedWeight(option: GoalOption, weight: Float): Float = kotlin.math.round(
    when (option) {
        GoalOption.LOSE_FAT -> weight * 0.93f
        GoalOption.BUILD_MUSCLE -> weight * 1.04f
        GoalOption.RECOMP -> weight
        GoalOption.REACH_WEIGHT -> weight * 0.95f
    },
).coerceIn(30f, 250f)

private fun suggestedFat(option: GoalOption, sex: Sex?): Float {
    val woman = sex == Sex.FEMALE
    return when (option) {
        GoalOption.LOSE_FAT, GoalOption.RECOMP -> if (woman) 24f else 15f
        else -> if (woman) 26f else 17f
    }
}

/** Target weight, target body fat and how many weeks to get there. */
@Composable
private fun TargetSection(
    weight: Float,
    onWeight: (Float) -> Unit,
    fat: Float,
    onFat: (Float) -> Unit,
    weeks: Int,
    onWeeks: (Int) -> Unit,
) {
    Text(
        "Your target",
        color = Color.White,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 28.dp),
    )
    NumberPicker("Target weight", weight, "kg", 30f..250f, onWeight, Modifier.padding(top = 14.dp))
    NumberPicker("Target body fat", fat, "%", 5f..45f, onFat, Modifier.padding(top = 14.dp))
    com.squeeze.app.ui.components.Eyebrow("By when", Modifier.padding(top = 14.dp), color = Muted)
    Row(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.squeeze.app.ui.settings.HORIZONS.forEach { w ->
            val on = w == weeks
            Box(
                Modifier.weight(1f).height(44.dp).clip(CircleShape)
                    .background(if (on) Action else Brush.linearGradient(listOf(Card, Card)))
                    .border(1.dp, if (on) Blue else Line, CircleShape)
                    .clickable { onWeeks(w) },
                contentAlignment = Alignment.Center,
            ) {
                Text("$w " + Translator.tr("weeks"), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
    val date = LocalDate.now().plusWeeks(weeks.toLong())
        .format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", Translator.formatLocale()))
    Text(
        Translator.tr("That is") + " " + date,
        color = Soft,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** A short note under the year of birth: the teen program, or the minimum age. */
@Composable
private fun AgeNote(title: String, body: String) {
    Column(
        Modifier.padding(top = 14.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0x241768FF))
            .border(1.dp, Color(0x4D36A0FF), SqueezeShape.Tile).padding(12.dp),
    ) {
        Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(body, color = Soft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
    }
}

/** The sports the week is built from: as many as the user trains, at least one. */
@Composable
private fun SportStep(selected: Set<com.squeeze.core.workout.Discipline>, onToggle: (com.squeeze.core.workout.Discipline) -> Unit) {
    StepTitle("Choose your sports")
    com.squeeze.core.workout.Discipline.entries.chunked(3).forEach { row ->
        Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { d ->
                val on = d in selected
                Column(
                    Modifier.weight(1f).height(108.dp).clip(SqueezeShape.Tile)
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFF1768FF), Color(0xFF0B3FB8))) else Brush.linearGradient(listOf(Card, Card)))
                        .border(if (on) 2.dp else 1.dp, if (on) Blue else Line, SqueezeShape.Tile)
                        .clickable { onToggle(d) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    androidx.compose.material3.Icon(
                        com.squeeze.app.ui.training.SportIcons.of(d),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        d.short(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
    Text(
        "Your week mixes every sport you pick. Change it any time in Train.",
        color = Soft,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/** The first question: the name the coach greets the user by. */
@Composable
private fun NameStep() {
    StepTitle("What should I call you?")
    NicknameField(big = true)
    Text(
        "Your coach uses it to greet you and cheer you on. You can skip it.",
        color = Soft,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 14.dp),
    )
}

/** "What should I call you?": optional, saved as typed, used by the coach to greet the user. */
@Composable
private fun NicknameField(big: Boolean = false) {
    val context = LocalContext.current
    val saved by com.squeeze.app.data.settings.Nickname.flow(context).collectAsStateWithLifecycle()
    var nick by remember { mutableStateOf(saved.orEmpty()) }
    if (!big) com.squeeze.app.ui.components.Eyebrow("What should I call you?", color = Muted)
    androidx.compose.foundation.text.BasicTextField(
        value = nick,
        onValueChange = {
            nick = it.take(com.squeeze.app.data.settings.Nickname.MAX_LENGTH)
            com.squeeze.app.data.settings.Nickname.set(context, nick)
        },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = if (big) 28.sp else 22.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Color(0xFF36A0FF)),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                if (nick.isEmpty()) Text("Your nickname (optional)", color = Muted, fontSize = if (big) 28.sp else 22.sp, fontWeight = FontWeight.Light)
                inner()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(if (nick.isEmpty()) Line else Color(0xFF36A0FF)))
}

/** A label, a big thin number with minus and plus, and a slider under it for big jumps. */
@Composable
private fun NumberPicker(
    label: String,
    value: Float,
    unit: String,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.Eyebrow(label, Modifier.weight(1f), color = Muted)
            note?.let { Text(it, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        }
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Step("−") { onChange((value - 1).coerceIn(range)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                    androidx.compose.material3.Text("${value.toInt()}", color = Color.White, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraLight)
                    if (unit.isNotEmpty()) androidx.compose.material3.Text(" $unit", color = Color(0xFF7CC8FF), fontSize = 16.sp, modifier = Modifier.padding(bottom = 10.dp))
                }
                Step("+") { onChange((value + 1).coerceIn(range)) }
            }
            Slider(
                value = value,
                onValueChange = { onChange(kotlin.math.round(it)) },
                valueRange = range,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF36A0FF), inactiveTrackColor = Line),
            )
        }
    }
}

@Composable
private fun Step(symbol: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).border(1.dp, Line, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light)
    }
}

/** The seven days on a ring around how many were picked, then the usual time along a sun path. */
@Composable
private fun WeekStep(days: Set<DayOfWeek>, onDays: (Set<DayOfWeek>) -> Unit, time: TrainingTime?, onTime: (TrainingTime) -> Unit) {
    StepTitle("When will you train?")
    Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
        val share by animateFloatAsState(days.size / 7f, tween(400), label = "ring")
        androidx.compose.foundation.Canvas(Modifier.size(200.dp)) {
            drawCircle(Line, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            drawArc(Color(0xFF36A0FF), -90f, 360f * share, false, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Text("${days.size}", color = Color.White, fontSize = 60.sp, style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.ExtraLight)
            Text(if (days.size == 1) "day a week" else "days a week", color = Soft, style = MaterialTheme.typography.bodyMedium)
        }
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        DayOfWeek.entries.forEachIndexed { i, day ->
            val angle = Math.toRadians(-90.0 + i * 360.0 / 7)
            val x = (100 * kotlin.math.cos(angle) * if (rtl) -1 else 1).toFloat()
            val y = (100 * kotlin.math.sin(angle)).toFloat()
            val on = day in days
            Box(
                Modifier
                    .graphicsLayer { translationX = x.dp.toPx(); translationY = y.dp.toPx() }
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (on) Color(0xFF1768FF) else Card)
                    .border(1.dp, if (on) Color(0xFF36A0FF) else Line, CircleShape)
                    .clickable { onDays(if (on) days - day else days + day) },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    com.squeeze.app.ui.training.dayShort(day.value - 1),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    maxLines = 1,
                    color = if (on) Color.White else Soft,
                )
            }
        }
    }
    com.squeeze.app.ui.components.Eyebrow("Usual time", Modifier.padding(top = 10.dp, bottom = 10.dp), color = Muted)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(
            Triple(TrainingTime.EARLY_MORNING, LineIcons.Sun, "Morning"),
            Triple(TrainingTime.AFTERNOON, LineIcons.Sun, "Midday"),
            Triple(TrainingTime.EVENING, LineIcons.Moon, "Evening"),
            Triple(TrainingTime.NIGHT, LineIcons.Moon, "Late"),
        ).forEachIndexed { i, (value, icon, label) ->
            val on = value == time
            Column(
                Modifier.weight(1f).padding(top = if (i == 1 || i == 2) 0.dp else 18.dp).clickable { onTime(value) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(if (on) 46.dp else 38.dp).clip(CircleShape).background(if (on) Color(0xFF1768FF) else Card).border(1.dp, if (on) Blue else Line, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { androidx.compose.material3.Icon(icon, contentDescription = null, tint = if (on) Color.White else Soft, modifier = Modifier.size(18.dp)) }
                Text(label, color = if (on) Color.White else Soft, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }

    // A real line from the coach, in the language chosen on the first screen.
    val context = LocalContext.current
    val voice = remember { com.squeeze.app.ui.scan.VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    Row(
        Modifier.padding(top = 18.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Card).border(1.dp, Line, SqueezeShape.Tile)
            .clickable { voice.say("Go a little deeper.", force = true) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Blue.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Rounded.PlayArrow, contentDescription = Translator.tr("Play"), tint = Blue, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Hear your coach", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Tap to hear a cue", color = Soft, style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.Icon(LineIcons.Mic, contentDescription = null, tint = Color(0xFF7CC8FF), modifier = Modifier.size(20.dp))
    }
}

/** The app's look, dark or light, then a backup to the user's own Drive and the fingerprint lock. */
@Composable
private fun AccountStep(themeMode: com.squeeze.app.ui.theme.ThemeMode, onThemeChange: (com.squeeze.app.ui.theme.ThemeMode) -> Unit) {
    StepTitle("Make it yours")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            com.squeeze.app.ui.theme.ThemeMode.DARK to "Dark",
            com.squeeze.app.ui.theme.ThemeMode.LIGHT to "Light",
        ).forEach { (mode, label) ->
            val on = themeMode == mode || (mode == com.squeeze.app.ui.theme.ThemeMode.DARK && themeMode == com.squeeze.app.ui.theme.ThemeMode.SYSTEM)
            val lightLook = mode == com.squeeze.app.ui.theme.ThemeMode.LIGHT
            Column(
                Modifier
                    .weight(1f)
                    .clip(SqueezeShape.Panel)
                    .background(if (on) Color(0x261768FF) else Card)
                    .border(if (on) 2.dp else 1.dp, if (on) Color(0xFF36A0FF) else Line, SqueezeShape.Panel)
                    .clickable { onThemeChange(mode) }
                    .padding(8.dp),
            ) {
                // A real preview: the hero number in that look.
                Column(
                    Modifier.fillMaxWidth().height(100.dp).clip(SqueezeShape.Chip)
                        .background(if (lightLook) Color(0xFFF4F7FF) else Night).padding(10.dp),
                ) {
                    androidx.compose.material3.Text("BODY FAT", color = if (lightLook) Color(0xFF4E5A72) else Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    androidx.compose.material3.Text("14.8", color = if (lightLook) Color(0xFF081C45) else Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraLight, fontFamily = com.squeeze.app.ui.theme.Outfit)
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(2.dp).background(if (lightLook) Color(0xFFE2E8F4) else Line)) {
                        Box(Modifier.fillMaxWidth(0.44f).height(2.dp).background(if (lightLook) Color(0xFF1768FF) else Color(0xFF36A0FF)))
                    }
                }
                Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(if (lightLook) LineIcons.Sun else LineIcons.Moon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Text(label, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 6.dp))
                    if (on) androidx.compose.material3.Icon(LineIcons.Check, contentDescription = null, tint = Color(0xFF36A0FF), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
    com.squeeze.app.ui.components.Eyebrow("Safety", Modifier.padding(top = 22.dp, bottom = 10.dp), color = Muted)
    Column(Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Card).border(1.dp, Line, SqueezeShape.Panel).padding(14.dp)) {
        Text("Back up to your Google Drive", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text("Automatic every day with Pro. Photos stay on this phone.", color = Soft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        com.squeeze.app.ui.backup.GoogleBackupCard(compact = true)
    }
    LockChoice()
}

/** The plan, assembling itself from the answers, then what comes first. */
@Composable
private fun PlanStep(option: GoalOption, days: Set<DayOfWeek>) {
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (shown < 4) { delay(450); shown++ } }
    Row(Modifier.fillMaxWidth().height(120.dp).clip(SqueezeShape.Panel)) {
        listOf(R.drawable.pose_m_back_lat_spread, R.drawable.pose_m_back_double_biceps).forEach {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(it),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.weight(1f).fillMaxSize(),
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    StepTitle(if (shown < 4) "Building your plan…" else "Your plan is ready.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        PlanRing(shown > 0, days.size / 7f, Color(0xFF36A0FF), "${days.size}", if (days.size == 1) "day" else "days", "Training")
        PlanRing(shown > 1, 1f, Color(0xFF7CC8FF), "✓", "", option.label)
        PlanRing(shown > 2, 1f, Color(0xFF7CC8FF), if (Translator.arabic) "مصري" else "EN", "", "Coach voice")
        PlanRing(shown > 3, 0.5f, Color(0xFF3DDC97), "30", "sec", "First scan")
    }
    Row(Modifier.padding(top = 18.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Card).border(1.dp, Line, SqueezeShape.Tile).padding(12.dp)) {
        DayOfWeek.entries.forEach { day ->
            val on = day in days
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(40.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.width(10.dp).height(if (on) 40.dp else 8.dp).clip(CircleShape).background(if (on) Color(0xFF36A0FF) else Line))
                }
                androidx.compose.material3.Text(com.squeeze.app.ui.training.dayShort(day.value - 1), color = if (on) Color.White else Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(SqueezeShape.Tile)
            .background(Brush.horizontalGradient(listOf(Blue.copy(alpha = 0.16f), Card))).border(1.dp, Blue.copy(alpha = 0.45f), SqueezeShape.Tile).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(LineIcons.Scan, contentDescription = null, tint = Blue, modifier = Modifier.size(22.dp))
        Column(Modifier.padding(start = 12.dp)) {
            com.squeeze.app.ui.components.Eyebrow("First up", color = Spoken)
            Text("30 seconds to your starting line", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PlanRing(ready: Boolean, share: Float, colour: Color, big: String, small: String, label: String) {
    val p by animateFloatAsState(if (ready) share else 0f, tween(700), label = "plan ring")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawArc(Color.White.copy(alpha = 0.1f), 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()))
                drawArc(colour, -90f, 360f * p, false, style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(big, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal, maxLines = 1)
                if (small.isNotEmpty()) Text(small, color = Soft, fontSize = 11.sp)
            }
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    }
}

/** EN or عربي, small, in the corner: the whole app and the coach's voice switch at once. */
@Composable
private fun LanguageSwitch() {
    val context = LocalContext.current
    val current = remember { if (Translator.arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Row(
            Modifier.clip(SqueezeShape.Pill).background(Night.copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.18f), SqueezeShape.Pill).padding(3.dp),
        ) {
            listOf(AppLanguage.ENGLISH to "EN", AppLanguage.ARABIC to "عربي").forEach { (language, label) ->
                val on = language == current
                androidx.compose.material3.Text(
                    label,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = if (on) Color(0xFF0B1B3F) else Soft,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(if (on) Color.White else Color.Transparent)
                        .clickable {
                            if (!on) {
                                Translator.setLanguage(context, language)
                                var c = context
                                while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
                                (c as? android.app.Activity)?.recreate()
                            }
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
    androidx.activity.compose.BackHandler(onBack = onDismiss)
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
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(CircleShape).background(Color(0xFF3A4B6B)))
            Text("Restore your data", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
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

/** Lock the app with a fingerprint or face: the user's choice, off unless turned on here or in You. */
@Composable
private fun LockChoice() {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!com.squeeze.app.data.settings.SecuritySettings.canLock(context)) return
    var on by remember { mutableStateOf(com.squeeze.app.data.settings.SecuritySettings.lockEnabled(context)) }
    Row(
        Modifier.padding(top = 18.dp).fillMaxWidth().clip(SqueezeShape.Panel).background(Card)
            .border(if (on) 2.dp else 1.dp, if (on) Blue else Line, SqueezeShape.Panel)
            .clickable {
                on = !on
                com.squeeze.app.data.settings.SecuritySettings.setLockEnabled(context, on)
            }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(LineIcons.Lock, size = 42.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Lock with your fingerprint", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text("Asked each time you open the app. Change it any time in You.", color = Soft, style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.Switch(
            checked = on,
            onCheckedChange = {
                on = it
                com.squeeze.app.data.settings.SecuritySettings.setLockEnabled(context, it)
            },
        )
    }
}
