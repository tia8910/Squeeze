package com.squeeze.app.ui.onboarding

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate

private val Night = Color(0xFF07101F)
private val Card = Color(0xFF101A2C)
private val Line = Color(0xFF22304A)
private val Soft = Color(0xFFC9D6F0)
private val Muted = Color(0xFF93A0BA)
private val Gold = Color(0xFFF5C55E)
private val Action = Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA)))

private const val STEPS = 5

/**
 * First launch: the coach on video full screen, then five short steps, each with the coach
 * saying one line: the goal, the body, the week and its usual time, keeping progress safe with
 * Google, and the plan putting itself together.
 *
 * Height, year of birth and sex stay required: every equation in the app needs them. The rest
 * has sensible defaults, so nothing here can trap the user. Always dark, like the coach videos.
 */
@Composable
fun NewOnboardingScreen(
    onComplete: (heightCm: Double, birthYear: Int, sex: Sex, goal: Goal, trainingDays: Int, time: TrainingTime?) -> Unit,
    themeMode: com.squeeze.app.ui.theme.ThemeMode = com.squeeze.app.ui.theme.ThemeMode.DARK,
    onThemeChange: (com.squeeze.app.ui.theme.ThemeMode) -> Unit = {},
) {
    var step by remember { mutableIntStateOf(0) }
    var option by remember { mutableStateOf(GoalOption.BUILD_MUSCLE) }
    var sex by remember { mutableStateOf<Sex?>(null) }
    var height by remember { mutableStateOf(175f) }
    var birthYear by remember { mutableStateOf(1995f) }
    var time by remember { mutableStateOf<TrainingTime?>(TrainingTime.EVENING) }
    val days = remember { mutableStateOf(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) }
    LightStatusIcons()
    androidx.activity.compose.BackHandler(enabled = step > 0) { step-- }

    com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
      androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.components.LocalFemaleCoach provides (sex == Sex.FEMALE)) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF0E2C6B), Night), radius = 1400f))) {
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
                            1 -> GoalStep(option) { option = it }
                            2 -> BodyStep(sex, { sex = it }, height, { height = it }, birthYear, { birthYear = it })
                            3 -> WeekStep(days.value, { days.value = it }, time) { time = it }
                            4 -> AccountStep(themeMode, onThemeChange)
                            else -> PlanStep(option, days.value.size)
                        }
                    }
                }
                val ready = when (step) {
                    2 -> sex != null
                    3 -> days.value.isNotEmpty()
                    else -> true
                }
                val signedIn = step == 4 && backupSignedIn()
                Cta(
                    text = when (step) {
                        3 -> "Build my plan"
                        4 -> if (signedIn) "Continue" else "Not now"
                        STEPS -> "Let's go"
                        else -> "Continue"
                    },
                    enabled = ready,
                    quiet = step == 4 && !signedIn,
                ) {
                    if (step < STEPS) step++ else onComplete(height.toDouble(), birthYear.toInt(), sex ?: Sex.MALE, option.goal, days.value.size, time)
                }
            }
        }
      }
    }
}

/** White status bar icons while onboarding is on screen; the app's own choice comes back after. */
@Composable
private fun LightStatusIcons() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}

@Composable
private fun backupSignedIn(): Boolean {
    val vm: com.squeeze.app.ui.backup.BackupViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val status by vm.status.collectAsStateWithLifecycle()
    return status.email != null
}

@Composable
private fun Cta(text: String, enabled: Boolean, quiet: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (quiet) Brush.linearGradient(listOf(Card, Card)) else Action)
            .border(if (quiet) 1.dp else 1.5.dp, if (quiet) Line else Gold.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 17.dp),
    )
}

/** The coach full screen, the brand, one clear headline, and the way in. */
@Composable
private fun Welcome(onBegin: () -> Unit) {
    var restore by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        CoachClip(R.raw.coach_welcome, Modifier.fillMaxSize(), poster = R.drawable.coach2_front)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Night.copy(alpha = 0.7f), 0.22f to Color.Transparent, 0.42f to Color.Transparent,
                    0.64f to Color(0xC7081C45), 0.84f to Night,
                ),
            ),
        )
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.brand.SqueezeWordmark(markSize = 30.dp, fontSize = 17.sp)
            Spacer(Modifier.weight(1f))
            LanguageSwitch()
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 22.dp, vertical = 18.dp)) {
            StoryBars()
            Text("Your coach, in your pocket", color = Color.White, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 16.dp))
            Text(
                "He watches every rep, talks you through it, and builds your training and meals around your body.",
                color = Soft,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 10.dp),
            )
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(com.squeeze.app.ui.components.LineIcons.Mic to "Coach voice", com.squeeze.app.ui.components.LineIcons.Lock to "Private", com.squeeze.app.ui.components.LineIcons.Clock to "One minute").forEach { (icon, label) ->
                    Row(
                        Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(14.dp))
                        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 5.dp))
                    }
                }
            }
            Cta("Let's begin", enabled = true, onClick = onBegin)
            Text(
                "Already a member? Restore",
                color = Soft,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { restore = true }.padding(vertical = 12.dp),
            )
        }
        if (restore) RestoreSheet { restore = false }
    }
}

/** Three bars that fill one after another, like stories: the screen is alive, not a poster. */
@Composable
private fun StoryBars() {
    var at by remember { mutableIntStateOf(0) }
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(at) {
        fill.snapTo(0f)
        fill.animateTo(1f, tween(3200, easing = androidx.compose.animation.core.LinearEasing))
        delay(150)
        at = (at + 1) % 3
    }
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f))) {
                val f = when {
                    i < at -> 1f
                    i == at -> fill.value
                    else -> 0f
                }
                Box(Modifier.fillMaxWidth(f).height(3.dp).background(Color.White))
            }
        }
    }
}

/** EN or عربي, small, in the corner: the whole app and the coach's voice switch at once. */
@Composable
private fun LanguageSwitch() {
    val context = LocalContext.current
    val current = remember { if (Translator.arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Row(
            Modifier.clip(RoundedCornerShape(99.dp)).background(Night.copy(alpha = 0.55f)).border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(99.dp)).padding(3.dp),
        ) {
            listOf(AppLanguage.ENGLISH to "EN", AppLanguage.ARABIC to "عربي").forEach { (language, label) ->
                val on = language == current
                androidx.compose.material3.Text(
                    label,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    color = if (on) Color(0xFF0B1B3F) else Soft,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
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
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(Card)
                .border(1.dp, Line, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .padding(20.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(4.dp).clip(CircleShape).background(Color(0xFF3A4B6B)))
            Text("Restore your data", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Text(
                "Sign in with Google and your numbers and logs come back from your own Drive. Photos stay on the phone.",
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
            )
            com.squeeze.app.ui.backup.GoogleBackupCard(compact = true)
        }
    }
}

/** Progress, a way back, and the coach saying one line for the step. */
@Composable
private fun Header(step: Int, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(12.dp)).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Translator.tr("Back"), tint = Color.White) }
        val progress by animateFloatAsState(step / STEPS.toFloat(), tween(500), label = "progress")
        Box(Modifier.weight(1f).padding(horizontal = 12.dp).height(6.dp).clip(CircleShape).background(Line)) {
            Box(Modifier.fillMaxWidth(progress).height(6.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFF36A0FF), Gold))))
        }
        androidx.compose.material3.Text("$step/$STEPS", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
    }
    Row(
        Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x1F1768FF)).border(1.dp, Color(0x338DB3FF), RoundedCornerShape(18.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).border(1.5.dp, Gold, CircleShape)) {
            CoachClip(R.raw.coach_pose_front_flexed, Modifier.fillMaxSize().clip(CircleShape), poster = R.drawable.coach2_front)
        }
        Text(
            "“" + Translator.tr(
                when (step) {
                    1 -> "Tell me where you want to get, I will handle the rest."
                    2 -> "I need these to get your meals and training right."
                    3 -> "Pick the days you can really keep."
                    4 -> "Pick your look, and keep your progress safe."
                    else -> "Done, your plan is ready!"
                },
            ) + "”",
            color = Color(0xFFE9EFFB),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, color = Color.White, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 14.dp))
}

private fun GoalOption.icon() = when (this) {
    GoalOption.LOSE_FAT -> LineIcons.Flame
    GoalOption.BUILD_MUSCLE -> LineIcons.Train
    GoalOption.RECOMP -> LineIcons.Compare
    else -> LineIcons.Target
}

@Composable
private fun GoalStep(selected: GoalOption, onSelect: (GoalOption) -> Unit) {
    StepTitle("What do you want to change?")
    GoalOption.entries.forEach { option ->
        val on = option == selected
        Row(
            Modifier
                .padding(bottom = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (on) Brush.linearGradient(listOf(Color(0xFF13213D), Color(0xFF0B1B3F))) else Brush.linearGradient(listOf(Card, Card)))
                .border(if (on) 1.5.dp else 1.dp, if (on) Gold else Line, RoundedCornerShape(20.dp))
                .clickable { onSelect(option) }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(option.icon(), size = 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(option.label, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(option.blurb, color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (on) androidx.compose.material3.Text("✓", color = Gold, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }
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
) {
    StepTitle("Tell me about you")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Sex.MALE to "Male", Sex.FEMALE to "Female").forEach { (value, label) ->
            val on = sex == value
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (on) Color(0xFF0B1B3F) else Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) Color.White else Card)
                    .border(1.dp, if (on) Color.White else Line, RoundedCornerShape(16.dp))
                    .clickable { onSex(value) }
                    .padding(vertical = 15.dp),
            )
        }
    }
    Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(16.dp)) {
        NumberPicker("HEIGHT", height, "cm", 140f..210f, onHeight)
        Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(Line))
        NumberPicker("YEAR OF BIRTH", year, "", 1940f..(LocalDate.now().year - 13).toFloat(), onYear)
    }
    Text("🔒  " + Translator.tr("Your details stay on this phone"), color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
}

/** A big number with minus and plus, and a slider under it for big jumps. */
@Composable
private fun NumberPicker(label: String, value: Float, unit: String, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text(label, color = Color(0xFF8DB3FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Step("−") { onChange((value - 1).coerceIn(range)) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                androidx.compose.material3.Text("${value.toInt()}", color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
                if (unit.isNotEmpty()) androidx.compose.material3.Text(" $unit", color = Muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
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

@Composable
private fun Step(symbol: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF16223A)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun WeekStep(days: Set<DayOfWeek>, onDays: (Set<DayOfWeek>) -> Unit, time: TrainingTime?, onTime: (TrainingTime) -> Unit) {
    StepTitle("When will you train?")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { day ->
            val on = day in days
            Box(
                Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (on) Action else Brush.linearGradient(listOf(Card, Card)))
                    .border(if (on) 1.5.dp else 1.dp, if (on) Gold.copy(alpha = 0.8f) else Line, CircleShape)
                    .clickable { onDays(if (on) days - day else days + day) },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    com.squeeze.app.ui.training.dayShort(day.value - 1),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    color = if (on) Color.White else Muted,
                )
            }
        }
    }
    Text(
        if (days.size == 1) "1 day a week" else "${days.size} days a week",
        color = Gold,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(top = 12.dp),
    )
    Text("WHAT TIME, USUALLY?", color = Color(0xFF8DB3FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp))
    listOf(
        TrainingTime.EARLY_MORNING to "🌅  Early morning",
        TrainingTime.AFTERNOON to "☀️  Midday",
        TrainingTime.EVENING to "🌇  Evening",
        TrainingTime.NIGHT to "🌙  Late",
    ).chunked(2).forEach { row ->
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (value, label) ->
                val on = value == time
                Text(
                    label,
                    color = if (on) Color(0xFF0B1B3F) else Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(99.dp)).background(if (on) Color.White else Card)
                        .border(1.dp, if (on) Color.White else Line, RoundedCornerShape(99.dp)).clickable { onTime(value) }.padding(vertical = 12.dp),
                )
            }
        }
    }

    // A real line from the coach, in the language chosen on the first screen.
    val context = LocalContext.current
    val voice = remember { com.squeeze.app.ui.scan.VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    Row(
        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(20.dp))
            .clickable { voice.say("Go a little deeper.", force = true) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(LineIcons.Mic, size = 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Hear your coach", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text("Tap to play a cue", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        androidx.compose.material3.Text("▶", fontSize = 18.sp, color = Gold)
    }
}

/** The app's look, dark or light, then Continue with Google for a backup in the user's own Drive. */
@Composable
private fun AccountStep(themeMode: com.squeeze.app.ui.theme.ThemeMode, onThemeChange: (com.squeeze.app.ui.theme.ThemeMode) -> Unit) {
    StepTitle("Make it yours")
    Text("YOUR LOOK", color = Color(0xFF8DB3FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 10.dp))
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
                    .clip(RoundedCornerShape(18.dp))
                    .border(if (on) 1.5.dp else 1.dp, if (on) Gold else Line, RoundedCornerShape(18.dp))
                    .clickable { onThemeChange(mode) }
                    .padding(8.dp),
            ) {
                // A tiny preview of the app in that look.
                Column(
                    Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (lightLook) Color(0xFFF4F7FC) else Night).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF081C45)))))
                    Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(if (lightLook) Color.White else Card))
                    Box(Modifier.fillMaxWidth(0.6f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(if (lightLook) Color.White else Card))
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (lightLook) "☀️  $label" else "🌙  $label", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    if (on) androidx.compose.material3.Text("✓", color = Gold, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
    PremiumIcon(LineIcons.Cloud, size = 48.dp, modifier = Modifier.padding(top = 24.dp))
    Text("Keep your progress safe", color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
    Text(
        "Sign in with Google and your numbers and logs back up to your own Google Drive, so a new phone gets everything back.",
        color = Soft,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(14.dp)) {
        com.squeeze.app.ui.backup.GoogleBackupCard(compact = true)
    }
    Column(Modifier.padding(top = 14.dp)) {
        listOf("✓  Backs up by itself every day", "✓  Restore on any phone", "🔒  Photos stay on this phone").forEach {
            Text(it, color = Soft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
    LockChoice()
}

/** Lock the app with a fingerprint or face: the user's choice, off unless turned on here or in You. */
@Composable
private fun LockChoice() {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!com.squeeze.app.data.settings.SecuritySettings.canLock(context)) return
    var on by remember { mutableStateOf(com.squeeze.app.data.settings.SecuritySettings.lockEnabled(context)) }
    Row(
        Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card)
            .border(1.dp, if (on) Gold else Line, RoundedCornerShape(20.dp))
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

/** The plan, assembling itself line by line from the answers, then the first scan on video. */
@Composable
private fun PlanStep(option: GoalOption, days: Int) {
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (shown < 4) { delay(550); shown++ } }
    StepTitle(if (shown < 4) "Building your plan…" else "Your plan is ready")
    val rows = listOf(
        "Training week" to if (days == 1) "1 day" else "$days days",
        "Your goal" to option.label,
        "Coach voice" to if (Translator.arabic) "مصري" else "English",
        "First scan" to "30 s",
    )
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 4.dp)) {
        rows.forEachIndexed { i, (label, value) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1C2840)))
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                if (i < shown) PremiumIcon(LineIcons.Check, size = 32.dp) else CircularProgressIndicator(Modifier.size(28.dp), color = Color(0xFF36A0FF), strokeWidth = 3.dp)
                Text(label, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 12.dp))
                if (i < shown) Text(value, color = Gold, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
    if (shown >= 4) {
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(160.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(20.dp))) {
            CoachClip(R.raw.coach_scan_setup, Modifier.fillMaxSize(), poster = R.drawable.coach2_quarter)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF2081C45), Color(0xBF081C45), Color(0x1A081C45)))))
            Column(Modifier.align(Alignment.CenterStart).padding(start = 16.dp, end = 120.dp)) {
                Text("FIRST UP", color = Gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                Text("A 30 second photo sets your starting point", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
                Text("The coach talks you through it.", color = Soft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
