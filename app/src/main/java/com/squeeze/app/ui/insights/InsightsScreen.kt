package com.squeeze.app.ui.insights

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.squeeze.app.data.BalanceRow
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.insights.Finding
import com.squeeze.core.insights.FindingKind
import com.squeeze.core.insights.Forecast
import com.squeeze.core.insights.InsightInput
import com.squeeze.core.insights.Insights
import com.squeeze.core.insights.Span
import com.squeeze.core.trend.TrendPoint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// Surfaces follow the app's light or dark theme; the score card stays brand blue in both.
private val dark: Boolean @Composable get() = com.squeeze.app.ui.theme.LocalIsDarkTheme.current
private val Card: Color @Composable get() = if (dark) com.squeeze.app.ui.theme.Brand.DarkCard else com.squeeze.app.ui.theme.Brand.Card
private val Line: Color @Composable get() = if (dark) com.squeeze.app.ui.theme.Brand.DarkLine else com.squeeze.app.ui.theme.Brand.Line
private val Sunk: Color @Composable get() = if (dark) com.squeeze.app.ui.theme.Brand.DarkIce else com.squeeze.app.ui.theme.Brand.Ice
private val Soft: Color @Composable get() = if (dark) Color(0xFF93A0BA) else Color(0xFF5B6479)
private val Ice: Color @Composable get() = if (dark) Color(0xFF8DB3FF) else Color(0xFF0F5BE0)
private val Ink: Color @Composable get() = if (dark) Color.White else Color(0xFF0B1B3F)
private val Gold = Color(0xFFF5C55E)
private val Green = Color(0xFF34D399)
private val BlueLight = Color(0xFF36A0FF)

/**
 * Insights: what the user's own log says, worked out on the phone. A score and one headline
 * for the span, the date the trend reaches the goal, patterns worth knowing, strength, the
 * consistency of the last twelve weeks, and how each muscle moved between body reads.
 */
@Composable
fun InsightsScreen(
    bodyFat: List<TrendPoint>,
    lean: List<TrendPoint>,
    targetBodyFat: Double?,
    pro: Boolean,
    onOpenPro: () -> Unit,
    onOpenBody: () -> Unit,
    onOpenTraining: () -> Unit,
    onScan: () -> Unit,
    onSetGoal: () -> Unit,
    onOpenFuel: () -> Unit = {},
    onOpenStory: (() -> Unit)? = null,
    /** Opens a place by its link name, such as "train". */
    onOpen: (String) -> Unit = {},
    viewModel: InsightsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val log by viewModel.log.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    // A teen's Insights keep to training, food and habits: no body fat trend, target or date.
    val teen by viewModel.teen.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    var span by rememberSaveable { mutableStateOf(Span.WEEK) }
    val today = LocalDate.now().toEpochDay()
    val input = InsightInput(
        today = today,
        trainedDays = log?.trainedDays.orEmpty(),
        plannedPerWeek = log?.plannedPerWeek ?: 3,
        proteinByDay = log?.proteinByDay.orEmpty(),
        proteinTarget = log?.proteinTarget,
        bodyFat = if (teen) emptyList() else bodyFat.map { it.epochDay to it.level },
        // Only a pace the trend can tell from noise, the same rule as the goal card on Body:
        // otherwise Insights dated the goal while Body said the pace had not appeared yet.
        bodyFatPerWeek = if (teen) null else bodyFat.lastOrNull()?.takeIf { it.isChangeSignificant }?.weeklyChange,
        lean = lean.map { it.epochDay to it.level },
        targetBodyFat = if (teen) null else targetBodyFat,
        lifts = log?.lifts.orEmpty(),
        climbs = log?.climbs.orEmpty(),
        setsByDay = log?.setsByDay.orEmpty(),
        sleepByDay = log?.sleepByDay.orEmpty(),
        waterByDay = log?.waterByDay.orEmpty(),
        flexDays = log?.flexDays.orEmpty(),
        usualDays = log?.usualDays.orEmpty(),
    )
    val trial by viewModel.trial.collectAsStateWithLifecycle()
    val kept by viewModel.kept.collectAsStateWithLifecycle()
    val whatIf by viewModel.whatIf.collectAsStateWithLifecycle()
    val strength by androidx.compose.runtime.produceState<Strength?>(null, input, trial, loaded) {
        if (loaded) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { strength(input, trial) }.getOrNull() }
    }
    val notice = com.squeeze.app.ui.components.LocalNotice.current
    // Why the user gets stronger, what to try next, and the answers that feed both.
    val smart: @Composable () -> Unit = {
        strength?.let { s ->
            StrengthMapCard(
                s.causes, trial?.kind, kept,
                onTry = {
                    viewModel.startTrial(it)
                    notice.show("Your two weeks start today")
                },
                onOpen = onOpen,
            )
            TrialCard(trial, s.trial, onKeep = viewModel::keepTrial, onEnd = viewModel::endTrial)
            IdeaCard(s.ideas, onOpen)
            SleepCard(input.sleepByDay[today], s.causes.firstOrNull { it.kind == com.squeeze.core.insights.CauseKind.SLEEP }, viewModel::slept)
            if (!teen) whatIf?.let { WhatIfWeekCard(it, input) }
            if (s.thenNow.isNotEmpty()) ThenNowCard(s.thenNow)
        }
    }
    // Shuffling the log a few thousand times takes a moment, so it is done off the screen.
    val analysis by androidx.compose.runtime.produceState<Analysis?>(null, input) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { Analysis(com.squeeze.core.insights.Analyst.discoveries(input), com.squeeze.core.insights.Analyst.weekOdds(input), com.squeeze.core.insights.Analyst.changes(input)) }.getOrNull()
        }
    }
    val report = Insights.report(input, span)
    val findings = Insights.findings(input, log?.usualDays.orEmpty(), log?.planSince)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // A new user has nothing to read yet: show the three things that fill this screen in.
        // Not before the log is read, or every returning user would see it flash first.
        val fresh = input.trainedDays.isEmpty() && input.proteinByDay.isEmpty() && bodyFat.size < 2
        if (loaded && !fresh) smart()

        // Week, month, all time.
        Row(
            Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Card).border(1.dp, Line, SqueezeShape.Tile).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(Span.WEEK to "Week", Span.MONTH to "Month", Span.ALL to "All time").forEach { (s, label) ->
                val on = s == span
                Text(
                    label,
                    color = if (on) Color.White else Soft,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(SqueezeShape.Chip)
                        .background(if (on) Brush.linearGradient(listOf(BlueLight, Color(0xFF0757EA))) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable(role = androidx.compose.ui.semantics.Role.Tab) { span = s }
                        .wrapContentHeight(Alignment.CenterVertically),
                )
            }
        }

        if (!loaded) {
            Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) {
                com.squeeze.app.ui.components.OrbitLoader()
            }
        } else if (fresh) {
            StarterCard(
                scanned = bodyFat.isNotEmpty(),
                teen = teen,
                onScan = onScan,
                onTrain = onOpenTraining,
                onFuel = onOpenFuel,
                modifier = Modifier.entrance(0),
            )
            smart()
        } else {
            ScoreCard(report, span, teen, Modifier.entrance(0))
        }
        if (!teen) ForecastCard(Insights.forecast(input), bodyFat, onScan, onSetGoal, Modifier.entrance(1))
        analysis?.let { a ->
            a.odds?.let { WeekOddsCard(it, onOpen) }
            if (a.discoveries.isNotEmpty()) DiscoveriesCard(a.discoveries, onOpen)
            if (a.changes.isNotEmpty()) ChangesCard(a.changes)
        }
        FindingsCard(findings, onOpenTraining, onOpen)
        StrengthCard(input)
        ConsistencyCard(input)
        BalanceCard(log?.balance.orEmpty(), progress, pro, onOpenPro, onScan)

        Row(
            Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Card).border(1.dp, Line, SqueezeShape.Panel).clickable { onOpen("games") }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(com.squeeze.app.ui.training.SportIcons.Ball, size = 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Games", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text("Know your body better between sets", color = Soft, fontSize = 12.sp)
            }
            com.squeeze.app.ui.components.Chevron(Soft)
        }

        if (onOpenStory != null) {
            Row(
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Card).border(1.dp, Line, SqueezeShape.Panel).clickable(onClick = onOpenStory).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PremiumIcon(LineIcons.Steps, size = 36.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Your story", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Every chapter from day one, ready to play and share", color = Soft, fontSize = 12.sp)
                }
                com.squeeze.app.ui.components.Chevron(Soft)
            }
        }

        Row(
            Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Card).border(1.dp, Line, SqueezeShape.Panel).clickable(onClick = onOpenBody).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(LineIcons.Scan, size = 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Your body in detail", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text("Every scan, the trend and your history", color = Soft, fontSize = 12.sp)
            }
            com.squeeze.app.ui.components.Chevron(Soft)
        }
        Text(
            "Every insight is worked out on this phone",
            color = com.squeeze.app.ui.components.Ink.sub, fontSize = 11.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }
}

/** The first week: three steps, each ticked once done, and each one tap away. */
@Composable
private fun StarterCard(scanned: Boolean, teen: Boolean, onScan: () -> Unit, onTrain: () -> Unit, onFuel: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(Brush.linearGradient(listOf(Color(0xFF0757EA), Color(0xFF081C45))))
            .border(1.dp, Color(0x408DB3FF), SqueezeShape.Card).padding(16.dp),
    ) {
        Text("YOUR FIRST WEEK", color = Gold, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
        Text(
            if (teen) "Three steps unlock your score and what we notice." else "Three steps unlock your score, your forecast and what we notice.",
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 21.sp, modifier = Modifier.padding(top = 6.dp),
        )
        listOf(
            Triple(LineIcons.Scan, "Take your first scan", scanned) to onScan,
            Triple(LineIcons.Train, "Do your first session", false) to onTrain,
            Triple(LineIcons.Plate, "Tick a meal in Fuel", false) to onFuel,
        ).forEach { (step, action) ->
            val (icon, title, done) = step
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0x5907101F))
                    .clickable(enabled = !done, onClick = action).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PremiumIcon(if (done) LineIcons.Check else icon, size = 34.dp)
                Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                if (done) com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, Green, 22.dp) else com.squeeze.app.ui.components.Chevron(Color.White)
            }
        }
    }
}

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Card).border(1.dp, Line, SqueezeShape.Card).padding(14.dp),
    ) { content() }
}

@Composable
private fun Eyebrow(text: String, color: Color = Ice) {
    Text(text, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
}

@Composable
private fun ScoreCard(report: com.squeeze.core.insights.Report, span: Span, teen: Boolean, modifier: Modifier) {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(report.score) { sweep.animateTo(report.score / 100f, tween(900)) }
    Column(
        modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(Brush.linearGradient(listOf(Color(0xFF0757EA), Color(0xFF081C45))))
            .border(1.dp, Color(0x408DB3FF), SqueezeShape.Card).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val stroke = 10.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.12f), -90f, 360f, false, style = Stroke(stroke))
                    drawArc(Gold, -90f, 360f * sweep.value, false, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text("${report.score}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    // Sits on the light end of the gradient: B9D3FF was 3.9:1 on 0757EA.
                    Text("OF 100", color = Color(0xFFDCE8FF), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Eyebrow(
                    when (span) {
                        Span.WEEK -> "WEEKLY REPORT"
                        Span.MONTH -> "MONTHLY REPORT"
                        Span.ALL -> "YOUR JOURNEY"
                    },
                    Gold,
                )
                Text(report.headline, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Metric("${report.sessions}/${report.sessionsPlanned}", "sessions", Modifier.weight(1f))
            Metric("${report.proteinDays}/${report.days}", "protein", Modifier.weight(1f))
            Metric("${report.loggedDays}/${report.days}", "meals logged", Modifier.weight(1f))
            if (!teen) {
                Metric(
                    report.bodyFatChange?.let { "%+.1f%%".format(it).replace("-", "−") } ?: "·",
                    "body fat",
                    Modifier.weight(1f),
                    color = report.bodyFatChange?.let { if (it <= 0) Green else Gold } ?: Color.White,
                )
            }
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier, color: Color = Color.White) {
    Column(
        modifier.clip(SqueezeShape.Chip).background(Color(0x7307101F)).padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            androidx.compose.material3.Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Text(label, color = Color(0xFFB9D3FF), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun dateLabel(epochDay: Long): String {
    val locale = if (Translator.arabic) Locale.forLanguageTag("ar-EG-u-nu-latn") else Locale.ENGLISH
    return LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMMM", locale))
}

@Composable
private fun ForecastCard(forecast: Forecast?, bodyFat: List<TrendPoint>, onScan: () -> Unit, onSetGoal: () -> Unit, modifier: Modifier) {
    SectionCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Eyebrow("FORECAST") }
            if (forecast?.reachDay != null) Text("On track ✓", color = Green, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
        }
        when {
            bodyFat.size < 2 -> {
                Text("Two scans draw your trend and the date you reach your goal.", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                ActionChip("Scan now", onScan)
            }
            forecast == null -> {
                Text("Set a body fat goal to see the day you reach it.", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                ActionChip("Set my goal", onSetGoal)
            }
            else -> {
                val reach = forecast.reachDay
                Text(
                    if (reach != null) "At this pace you reach %.0f%% on %s".format(forecast.target, dateLabel(reach))
                    else "Your trend is flat for now. A steady week starts it moving.",
                    color = Ink, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp),
                )
                ForecastChart(bodyFat, forecast, Modifier.fillMaxWidth().height(130.dp).padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun ActionChip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(top = 10.dp).clip(SqueezeShape.Pill)
            .background(Brush.linearGradient(listOf(BlueLight, Color(0xFF0757EA))))
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).heightIn(min = 48.dp)
            .wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 16.dp),
    )
}

/** The trend so far in blue, its path to the goal dashed, the goal as a gold line. */
@Composable
private fun ForecastChart(points: List<TrendPoint>, forecast: Forecast, modifier: Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(points.size) { progress.animateTo(1f, tween(1200)) }
    Canvas(modifier) {
        val recent = points.takeLast(16)
        val first = recent.first().epochDay
        val reach = forecast.reachDay
        val last = reach ?: (recent.last().epochDay + 28)
        val values = recent.map { it.level } + forecast.target
        val hi = values.max() + 0.5
        val lo = values.min() - 0.5
        fun x(day: Long) = ((day - first).toFloat() / (last - first).coerceAtLeast(1)) * size.width
        fun y(v: Double) = ((hi - v) / (hi - lo)).toFloat() * size.height
        val goalY = y(forecast.target)
        drawLine(Gold.copy(alpha = 0.6f), Offset(0f, goalY), Offset(size.width, goalY), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        val path = Path()
        val shown = (recent.size * progress.value).roundToInt().coerceIn(1, recent.size)
        recent.take(shown).forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.epochDay), y(p.level)) else path.lineTo(x(p.epochDay), y(p.level)) }
        drawPath(path, BlueLight, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val end = Offset(x(recent.last().epochDay), y(recent.last().level))
        if (reach != null && progress.value > 0.95f) {
            drawLine(BlueLight, end, Offset(x(reach), goalY), 2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f)))
            drawCircle(Gold, 5.dp.toPx(), Offset(x(reach), goalY))
        }
        drawCircle(Color.White, 6.dp.toPx(), end)
        drawCircle(Color(0xFF1768FF), 6.dp.toPx(), end, style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun FindingsCard(findings: List<Finding>, onOpenTraining: () -> Unit, onOpen: (String) -> Unit) {
    SectionCard {
        Eyebrow("WHAT WE NOTICED")
        if (findings.isEmpty()) {
            Text("Keep logging. Patterns show up after a couple of weeks.", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
        findings.take(4).forEach { f ->
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(SqueezeShape.Panel).background(Sunk)
                    .clickable { onOpen(f.open) }
                    .then(if (f.kind == FindingKind.MISSED_DAY) Modifier.border(1.dp, Gold.copy(alpha = 0.35f), SqueezeShape.Panel) else Modifier)
                    .padding(12.dp),
            ) {
                PremiumIcon(
                    when (f.kind) {
                        FindingKind.PROTEIN -> LineIcons.Plate
                        FindingKind.STRENGTH -> LineIcons.Insights
                        FindingKind.SKILL -> LineIcons.Steps
                        FindingKind.MISSED_DAY -> LineIcons.Calendar
                        FindingKind.STREAK -> LineIcons.Flame
                        FindingKind.STALL -> LineIcons.Bolt
                    },
                    size = 38.dp,
                    gold = f.kind == FindingKind.STREAK,
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(f.title, color = Ink, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                    Text(f.detail, color = Soft, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 3.dp))
                    if (f.kind == FindingKind.MISSED_DAY) ActionChip("Adjust my week", onOpenTraining)
                }
            }
        }
    }
}

@Composable
private fun StrengthCard(input: InsightInput) {
    val lines = Insights.lifts(input)
    if (lines.isEmpty()) return
    SectionCard {
        Eyebrow("STRENGTH")
        lines.forEachIndexed { i, l ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(l.name.substringAfter(": "), color = Ink, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.weight(1f))
                val up = l.changeKg >= 0.5
                Canvas(Modifier.width(70.dp).height(24.dp)) {
                    val hi = l.series.max()
                    val lo = l.series.min()
                    val span = (hi - lo).takeIf { it > 0 } ?: 1.0
                    val path = Path()
                    l.series.forEachIndexed { j, v ->
                        val px = j / (l.series.size - 1).toFloat() * size.width
                        val py = ((hi - v) / span).toFloat() * (size.height - 4.dp.toPx()) + 2.dp.toPx()
                        if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    drawPath(path, if (up) BlueLight else Gold, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                }
                androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        if (up) "+%.1f kg".format(l.changeKg) else if (l.changeKg <= -0.5) "%.1f kg".format(l.changeKg).replace("-", "−") else "=",
                        color = if (up) Green else Gold, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.End, modifier = Modifier.width(72.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsistencyCard(input: InsightInput) {
    if (input.trainedDays.isEmpty()) return
    val grid = Insights.consistency(input)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Eyebrow("CONSISTENCY · 12 WEEKS") }
            androidx.compose.material3.Text("${Insights.consistencyPercent(input)}%", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { d ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        grid.forEachIndexed { w, week ->
                            val streak = week[d] && grid.getOrNull(w - 1)?.getOrNull(d) == true && grid.getOrNull(w - 2)?.getOrNull(d) == true
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(SqueezeShape.Tiny).background(
                                    when {
                                        !week[d] -> Sunk
                                        streak -> Gold
                                        week.count { it } >= input.plannedPerWeek -> Color(0xFF1768FF)
                                        else -> Color(0xFF0E3A8A)
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceCard(rows: List<BalanceRow>, progress: com.squeeze.core.scan.ProgressReport?, pro: Boolean, onOpenPro: () -> Unit, onScan: () -> Unit) {
    SectionCard {
        Eyebrow("BODY BALANCE")
        if (rows.isEmpty()) {
            Text("Your first physique check fills this in, muscle by muscle.", color = Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            ActionChip("Scan now", onScan)
            return@SectionCard
        }
        Box {
            // Blur does nothing below Android 12, so there the preview is faded out instead.
            Column(
                Modifier.then(
                    when {
                        pro -> Modifier
                        android.os.Build.VERSION.SDK_INT >= 31 -> Modifier.blur(6.dp).alpha(0.6f)
                        else -> Modifier.alpha(0.06f)
                    },
                ),
            ) {
                rows.sortedBy { it.score }.forEach { r ->
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.group.label, color = Ink, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.width(92.dp))
                        Box(Modifier.weight(1f).height(8.dp).clip(SqueezeShape.Pill).background(Line)) {
                            Box(
                                Modifier.fillMaxWidth(r.score.toFloat().coerceIn(0.05f, 1f)).height(8.dp).clip(SqueezeShape.Pill)
                                    .background(if (r.score < 0.45) Color(0xFFF59E0B) else if (r.score < 0.7) BlueLight else Green),
                            )
                        }
                        val c = progress?.changes?.firstOrNull { it.group == r.group }
                        androidx.compose.material3.Text(
                            when { c == null || c.verdict == com.squeeze.core.scan.MuscleVerdict.TOO_EARLY -> ""; c.up -> "↑"; c.down -> "↓"; else -> "=" },
                            color = if (c?.up == true) Green else if (c?.down == true) Gold else Soft,
                            fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, modifier = Modifier.width(22.dp),
                        )
                    }
                }
                // Why each arrow points where it does.
                progress?.changes?.filter { it.up || it.down }?.forEach { c ->
                    Text(c.group.label, color = Ink, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
                    c.reasons.forEach { Text(it, color = Soft, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp)) }
                }
            }
            if (!pro) {
                Column(
                    Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Card.copy(alpha = 0.2f), Card.copy(alpha = 0.85f)))),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    PremiumIcon(LineIcons.Crown, size = 34.dp, gold = true)
                    Text("See how each muscle improves scan to scan", color = Ink, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp))
                    ActionChip("Unlock with Pro", onOpenPro)
                }
            }
        }
    }
}
