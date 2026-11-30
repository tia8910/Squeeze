package com.squeeze.app.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.AppLanguage
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.settings.GoalOption
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

private val Ink = Color(0xFF050B18)
private val Soft = Color(0xFFC9D6F0)
private val Muted = Color(0xFF93A3C4)

/** Each goal's colour, which the whole screen takes on once it is chosen. */
private fun accent(option: GoalOption): Color = when (option) {
    GoalOption.LOSE_FAT -> Color(0xFFFF7A45)
    GoalOption.BUILD_MUSCLE -> Color(0xFF2F8CFF)
    GoalOption.RECOMP -> Color(0xFF22C55E)
    else -> Color(0xFFA855F7)
}

private fun emoji(option: GoalOption): String = when (option) {
    GoalOption.LOSE_FAT -> "🔥"
    GoalOption.BUILD_MUSCLE -> "💪"
    GoalOption.RECOMP -> "⚖️"
    else -> "🎯"
}

/**
 * First launch, five calm steps on a dark stage: the language and the coach, the goal, the
 * body, the training week, and the plan assembling itself from those answers.
 *
 * Height, year of birth and sex stay required: every equation in the app needs them. The goal
 * and the training days have sensible defaults, so nothing here can trap the user.
 */
@Composable
fun NewOnboardingScreen(
    onComplete: (heightCm: Double, birthYear: Int, sex: Sex, goal: Goal, trainingDays: Int) -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var option by remember { mutableStateOf(GoalOption.BUILD_MUSCLE) }
    var sex by remember { mutableStateOf<Sex?>(null) }
    var height by remember { mutableStateOf(175f) }
    var birthYear by remember { mutableStateOf(1995f) }
    val days = remember { mutableStateOf(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) }

    val glow by animateColorAsState(accent(option), tween(600), label = "glow")

    Box(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .background(Brush.radialGradient(listOf(glow.copy(alpha = 0.32f), Color.Transparent), radius = 900f)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
        ) {
            if (step > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..STEP_COUNT) {
                        val width by animateFloatAsState(if (i == step) 26f else 10f, label = "dot")
                        Box(
                            Modifier
                                .padding(end = 6.dp)
                                .height(6.dp)
                                .width(width.dp)
                                .clip(CircleShape)
                                .background(if (i <= step) Color.White else Color.White.copy(alpha = 0.25f)),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Step $step of $STEP_COUNT", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 12 }) togetherWith fadeOut(tween(200))
                },
                modifier = Modifier.weight(1f),
                label = "step",
            ) { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (s) {
                        0 -> WelcomeStep()
                        1 -> GoalStep(option) { option = it }
                        2 -> BodyStep(sex, { sex = it }, height, { height = it }, birthYear, { birthYear = it })
                        3 -> WeekStep(days.value) { days.value = it }
                        else -> PlanStep(option, days.value.size)
                    }
                }
            }

            val ready = when (step) {
                2 -> sex != null
                3 -> days.value.isNotEmpty()
                else -> true
            }
            Text(
                text = when (step) {
                    0 -> "Let's begin"
                    3 -> "Build my plan"
                    STEP_COUNT -> "Let's go"
                    else -> "Continue"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (step == 0 || step == STEP_COUNT) Color.White else Ink,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (step == 0 || step == STEP_COUNT) {
                            Brush.horizontalGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF)))
                        } else {
                            Brush.horizontalGradient(listOf(Color.White, Color.White))
                        },
                    )
                    .graphicsLayer { alpha = if (ready) 1f else 0.4f }
                    .clickable(enabled = ready) {
                        if (step < STEP_COUNT) {
                            step++
                        } else {
                            onComplete(height.toDouble(), birthYear.toInt(), sex ?: Sex.MALE, option.goal, days.value.size)
                        }
                    }
                    .padding(vertical = 17.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (step > 0) {
                Text(
                    "Back",
                    style = MaterialTheme.typography.labelLarge,
                    color = Muted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable { step-- }.padding(vertical = 10.dp),
                )
            }
        }
    }
}

private const val STEP_COUNT = 4

@Composable
private fun Title(eyebrow: String?, title: String, sub: String) {
    eyebrow?.let {
        Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = Color(0xFF8DB3FF), modifier = Modifier.padding(top = 20.dp))
    }
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(top = 8.dp))
    Text(sub, style = MaterialTheme.typography.bodyMedium, color = Soft, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
}

/** The coach, a headline that turns over, and the language the whole app and voice will use. */
@Composable
private fun WelcomeStep() {
    val lines = listOf("Your real coach in your pocket", "He watches every rep", "And talks you through it")
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(2800); i = (i + 1) % lines.size } }
    val zoom by animateFloatAsState(1f, tween(9000), label = "zoom")

    Box(Modifier.fillMaxWidth().height(330.dp)) {
        Image(
            painter = painterResource(R.drawable.coach_front_ghost),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.08f * zoom; scaleY = 1.08f * zoom },
        )
    }
    AnimatedContent(targetState = i, label = "headline") { n ->
        Text(lines[n], style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
    }
    Text(
        "Training, meals and progress photos that take themselves. All on your phone.",
        style = MaterialTheme.typography.bodyMedium,
        color = Soft,
        modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
    )

    Text("HOW SHOULD YOUR COACH SPEAK?", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF8DB3FF))
    val context = LocalContext.current
    val current = remember { if (Translator.arabic) AppLanguage.ARABIC else AppLanguage.ENGLISH }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(AppLanguage.ENGLISH to "English", AppLanguage.ARABIC to "العربية المصري").forEach { (language, label) ->
            val on = language == current
            androidx.compose.material3.Text(
                label,
                fontWeight = FontWeight.ExtraBold,
                color = if (on) Ink else Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (on) Color.White else Color.White.copy(alpha = 0.06f))
                    .border(1.dp, if (on) Color.White else Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                    .clickable {
                        if (!on) {
                            Translator.setLanguage(context, language)
                            var c = context
                            while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
                            (c as? android.app.Activity)?.recreate()
                        }
                    }
                    .padding(vertical = 15.dp),
            )
        }
    }

    Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.ic_google_drive), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            "Already a member? Restore from Google Drive below.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    Box(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White)
            .padding(12.dp),
    ) {
        com.squeeze.app.ui.backup.GoogleBackupCard(compact = true)
    }
}

@Composable
private fun GoalStep(selected: GoalOption, onSelect: (GoalOption) -> Unit) {
    Title(null, "What do you want to change?", "Choose one goal. Everything is built around it.")
    GoalOption.entries.forEach { option ->
        val on = option == selected
        val bg by animateColorAsState(if (on) accent(option) else Color.White.copy(alpha = 0.06f), label = "goal")
        Row(
            Modifier
                .padding(bottom = 10.dp)
                .fillMaxWidth()
                .graphicsLayer { val s = if (on) 1.02f else 1f; scaleX = s; scaleY = s }
                .clip(RoundedCornerShape(20.dp))
                .background(bg)
                .border(1.dp, if (on) Color.Transparent else Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                .clickable { onSelect(option) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text(emoji(option), fontSize = 24.sp)
            Column(Modifier.padding(start = 12.dp)) {
                Text(option.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(option.blurb, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            }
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
    Title(null, "Tell us about your body", "Be exact. Every measurement is built on it.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Sex.MALE to "Man", Sex.FEMALE to "Woman").forEach { (value, label) ->
            val on = sex == value
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (on) Ink else Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) Color.White else Color.White.copy(alpha = 0.06f))
                    .border(1.dp, if (on) Color.White else Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .clickable { onSex(value) }
                    .padding(vertical = 12.dp),
            )
        }
    }

    Row(Modifier.padding(top = 16.dp)) {
        Box(Modifier.width(96.dp).height(200.dp), contentAlignment = Alignment.BottomCenter) {
            val scale by animateFloatAsState(height / 210f, label = "height")
            Image(
                painterResource(R.drawable.coach_front_ghost),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleY = scale; scaleX = scale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) },
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            ValueSlider("Height", "${height.toInt()}", "cm", height, 140f..210f, onHeight)
            ValueSlider("Year of birth", "${year.toInt()}", "", year, 1940f..(LocalDate.now().year - 13).toFloat(), onYear)
        }
    }
}

@Composable
private fun ValueSlider(label: String, value: String, unit: String, current: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Soft, modifier = Modifier.weight(1f))
        androidx.compose.material3.Text(value, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        if (unit.isNotEmpty()) Text(" $unit", style = MaterialTheme.typography.labelMedium, color = Color(0xFF8DB3FF), modifier = Modifier.padding(bottom = 4.dp))
    }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Slider(
            value = current,
            onValueChange = { onChange(kotlin.math.round(it)) },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF36A0FF), inactiveTrackColor = Color.White.copy(alpha = 0.15f)),
        )
    }
}

@Composable
private fun WeekStep(days: Set<DayOfWeek>, onDays: (Set<DayOfWeek>) -> Unit) {
    Title(null, "What does your week look like?", "Tap the days you can train.")
    // The week follows the language: Monday first on the right in Arabic, as it is read.
    run {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            DayOfWeek.entries.forEach { day ->
                val on = day in days
                val bg by animateColorAsState(if (on) Color(0xFFA855F7) else Color.White.copy(alpha = 0.06f), label = "day")
                Box(
                    Modifier
                        .size(44.dp, 54.dp)
                        .graphicsLayer { translationY = if (on) -6f else 0f }
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .border(1.dp, if (on) Color.Transparent else Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                        .clickable { onDays(if (on) days - day else days + day) },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text(
                        // Whole short names: Arabic weekday names cut to three letters were the
                        // article and a letter, and five of the seven looked the same.
                        com.squeeze.app.ui.training.dayShort(day.value - 1),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        color = Color.White,
                    )
                }
            }
        }
    }
    Text(
        if (days.size == 1) "1 day a week" else "${days.size} days a week",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        color = Color(0xFFC4A3FF),
        modifier = Modifier.padding(top = 14.dp),
    )

    // A real line from the coach, in the language chosen on the first step.
    val context = LocalContext.current
    val voice = remember { com.squeeze.app.ui.scan.VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    Row(
        Modifier
            .padding(top = 26.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0x47A855F7), Color(0x2E2F8CFF))))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
            .clickable { voice.say("Go a little deeper.", force = true) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.coach_quarter),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Hear your coach", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text("Tap to play a cue", style = MaterialTheme.typography.bodySmall, color = Soft)
        }
        androidx.compose.material3.Text("▶", fontSize = 22.sp, color = Color.White)
    }
}

/** The plan, assembling itself line by line from the answers. */
@Composable
private fun PlanStep(option: GoalOption, days: Int) {
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (shown < 3) { delay(700); shown++ } }
    Title(null, if (shown < 3) "Tailoring your plan…" else "Your plan is ready", "Built from your goal, your body and your week.")
    val rows = listOf(
        "Training week" to if (days == 1) "1 day" else "$days days",
        "Your goal" to option.label,
        "Coach voice" to if (Translator.arabic) "العربية المصري" else "English",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        rows.forEachIndexed { i, (label, value) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                if (i < shown) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0xFF22C55E)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Text("✓", color = Color(0xFF04210F), fontWeight = FontWeight.Black)
                    }
                } else {
                    CircularProgressIndicator(Modifier.size(24.dp), color = Color(0xFF36A0FF), strokeWidth = 3.dp)
                }
                Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.weight(1f).padding(start = 12.dp))
                if (i < shown) Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
    }
    if (shown >= 3) {
        Row(
            Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1F5BFF), Color(0xFF0B1A3E))))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(R.drawable.coach_front_ghost),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.size(64.dp, 84.dp).clip(RoundedCornerShape(14.dp)),
            )
            Column(Modifier.padding(start = 14.dp)) {
                Text("FIRST UP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB9D3FF))
                Text("A 30 second photo sets your starting point", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
    }
}
