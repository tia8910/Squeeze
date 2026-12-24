package com.squeeze.app.ui.composition

import com.squeeze.app.ui.components.SqueezeShape
import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.motion.recordGlow
import androidx.compose.ui.graphics.drawscope.rotate
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.SectionHeader
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.chartPalette
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.bodycomp.CompositionPanel
import com.squeeze.core.bodycomp.GoalProgress
import com.squeeze.core.bodycomp.PersonalCalibration
import com.squeeze.core.model.Profile
import com.squeeze.core.trend.RepeatabilityScore
import com.squeeze.core.trend.TrendFactor
import com.squeeze.core.trend.TrendFactors
import com.squeeze.core.trend.TrendPoint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * The body composition dashboard.
 *
 * Laid out in the brand sheet's order, which is also the right order by importance: the
 * estimate and its uncertainty first, the verdict on whether it is moving directly beneath,
 * then momentum, then the two actions, then the log. A user glancing at this for two seconds
 * should get "34.8%, nothing confirmed yet" without reading a chart.
 *
 * The deeper charts sit below the log rather than competing with the hero card. They are
 * evidence for the number above, not the headline.
 */
@Composable
fun CompositionScreen(
    trend: List<TrendPoint>,
    weightTrend: List<TrendPoint>,
    leanMassTrend: List<TrendPoint>,
    repeatability: RepeatabilityScore?,
    calibration: PersonalCalibration,
    measurements: List<MeasurementEntity>,
    /** Needed to draw a record's figure: stature sets the scale, sex sets the proportions. */
    profile: Profile?,
    loadPhoto: suspend (String) -> Bitmap?,
    analysisFor: (MeasurementEntity) -> CompositionPanel?,
    goalProgress: GoalProgress?,
    onEditGoal: () -> Unit,
    onStartScan: () -> Unit,
    onAddMeasurement: () -> Unit,
    onDelete: (MeasurementEntity) -> Unit,
    modifier: Modifier = Modifier,
    /** The journey's next step and a line from every feature; null until first loaded. */
    summary: com.squeeze.app.data.DashboardSummary? = null,
    physiqueFor: suspend (MeasurementEntity) -> com.squeeze.core.scan.PhysiqueReport? = { null },
    onStep: (com.squeeze.core.coach.StepId) -> Unit = {},
    onOpenNutrition: () -> Unit = {},
    onOpenTraining: () -> Unit = {},
    /** Free users see one Pro card under their numbers; Pro users never do. */
    pro: Boolean = true,
    onOpenPro: () -> Unit = {},
    /** Days left in a Google Play free trial; a reminder shows on the last day or two. */
    trialDaysLeft: Int? = null,
    /** The smart cards' destinations. */
    actions: HomeActions = HomeActions(),
    /** True when this user had Pro and it has ended. */
    lapsedPro: Boolean = false,
    /** What the Pro offer and the trial are built from; null hides both. */
    offerFacts: com.squeeze.core.pro.ProFacts? = null,
    /** Opens a place by its link name, and one of the app's screens by its route. */
    onOpenLink: (String) -> Unit = {},
    onOpenRoute: (String) -> Unit = {},
) {
    // Coming back to the home replays one soft sweep of light across its cards.
    val resumes by com.squeeze.app.ui.motion.rememberResumeCount()
    val scroll = rememberScrollState()
    androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.motion.LocalRefreshSweep provides resumes) {
    Box(modifier.fillMaxSize()) {
    HomeGlow()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
            .padding(top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val latest = trend.lastOrNull()
        // Teens (13 to 17) see no body fat or weight targets, goal ETAs or lowest body fat
        // records: their program is about skill, strength and habits.
        val teen = isTeenAge(profile?.birthYear)
        val daysSinceScan = measurements.filter { it.source.startsWith("PHOTO") }.maxOfOrNull { it.epochDay }?.let { LocalDate.now().toEpochDay() - it }

        Greeting(pro, actions.onAccount)

        // The user's own photo where the coach stands, for Pro. Not for teens: the app shows them no
        // read of their body.
        val self = if (latest == null || teen || profile == null) null else rememberSelfControl(
            measurements = measurements, female = profile.sex == com.squeeze.core.model.Sex.FEMALE, pro = pro,
            level = latest.level, levelOf = { m -> trend.lastOrNull { it.epochDay <= m.epochDay }?.level }, onOpenPro = onOpenPro,
        )

        // The living hero first: the number in its ring, the coach, and the one thing worth
        // doing now. Before the first reading the ring waits empty and the button starts it.
        LivingHero(
            latest = latest,
            startLevel = trend.firstOrNull()?.level,
            target = profile?.targetBodyFatPercent,
            goalProgress = goalProgress,
            weightKg = weightTrend.lastOrNull()?.level ?: latestWeight(measurements),
            leanKg = leanMassTrend.lastOrNull()?.level,
            daysSinceScan = daysSinceScan,
            calibration = calibration,
            teen = teen,
            actions = actions,
            onStartScan = onStartScan,
            emptyLine = if (latest == null) emptyHeroLine(measurements) else null,
            facts = summary?.facts,
            points = remember(summary) { BodyPoints.of(summary?.strengths.orEmpty(), summary?.weakPoints.orEmpty()) },
            // The coach drifts slower than the list. Read in the layer only, so scrolling never
            // recomposes it.
            scrolled = { scroll.value },
            self = self,
        )

        // The shortcuts this user opens most, then the road to their target.
        summary?.facts?.takeIf { latest != null }?.let { facts ->
            val context = androidx.compose.ui.platform.LocalContext.current
            val now = facts.now(context)
            val picks = remember(now, pro, summary?.road != null, resumes) {
                com.squeeze.core.brain.SmartShortcuts.pick(
                    com.squeeze.app.shortcuts.ShortcutHabits.uses(context, now.hour), now,
                    com.squeeze.core.brain.CoachBrain.call(now), pro, summary?.road != null, limit = 4,
                )
            }
            QuickRow(picks, actions.onShortcut, Modifier.entrance(1))
        }
        if (latest != null && !teen && summary != null) {
            com.squeeze.app.ui.road.RoadCard(summary?.road, onOpen = actions.onRoad, onSetGoal = onEditGoal, modifier = Modifier.entrance(1))
        }

        // From the first day: someone new has the most to ask.
        summary?.facts?.let { AskCoachBar(it, pro, actions.onAskCoach, Modifier.entrance(1)) }

        // A trial is short: the parts that help this user most, ticked off as they are tried.
        if (trialDaysLeft != null && offerFacts != null) {
            com.squeeze.app.ui.pro.TrialCard(offerFacts, trialDaysLeft, onOpenRoute, Modifier.entrance(1))
        }

        // The part of the app that would help most and is not being used, with the reason.
        if (trialDaysLeft == null) {
            summary?.facts?.takeIf { latest != null }?.let { facts ->
                RecommendedCard(facts, pro, scans = measurements.size, onOpen = onOpenLink, modifier = Modifier.entrance(1))
            }
        }

        // The setup, while it is open: three connected steps in place of the old step card.
        summary?.let {
            com.squeeze.app.ui.components.SetupJourneyCard(it.journey, onStep, Modifier.entrance(1))
        }

        // Every Pro tool, live. Members open the tool; everyone else opens Pro.
        CoachCarousel(actions, pro = pro, onOpenPro = onOpenPro, modifier = Modifier.entrance(2))

        summary?.let {
            // Today's session starts from here when the journey has one waiting.
            TodayList(
                summary = it,
                onTraining = {
                    if (it.journey.next?.id == com.squeeze.core.coach.StepId.TODAYS_SESSION) {
                        onStep(com.squeeze.core.coach.StepId.TODAYS_SESSION)
                    } else {
                        onOpenTraining()
                    }
                },
                onMeals = onOpenNutrition,
                onPlan = {
                    com.squeeze.app.ui.nutrition.NutritionTabs.request(com.squeeze.app.ui.nutrition.NutritionTabs.PLAN)
                    onOpenNutrition()
                },
                modifier = Modifier.entrance(3),
            )
            com.squeeze.app.ui.components.FocusCard(it, onOpenScan = onStartScan, modifier = Modifier.entrance(3))
            com.squeeze.app.ui.components.CoachTipCard(it.tips, Modifier.entrance(4))
        }

        // The morning check, the week's story and, for a lapsed member, the way back.
        if (latest != null) {
            RecoveryCheck()
            WeeklyStoryCard(actions.onStory)
        }
        if (!pro && lapsedPro) {
            WinBackCard(trend.takeIf { it.size >= 2 && !teen }?.let { it.last().level - it.first().level }, actions.onPro)
        }

        if (latest != null) {
            RecordsStrip(trend, leanMassTrend, measurements, teen = teen)
        }

        // A free user with a scan has the one thing Pro builds on, so this is where it pays.
        if (!pro && latest != null && !lapsedPro) {
            val cardContext = androidx.compose.ui.platform.LocalContext.current
            if (com.squeeze.app.data.FeatureStore.mayShowCard(cardContext)) {
                val offer = offerFacts?.let { com.squeeze.core.pro.ProPitch.offer(it) }
                com.squeeze.app.ui.pro.ProTeaserCard(
                    headline = offer?.headline ?: "Turn your scan into a plan",
                    detail = offer?.reasons?.firstOrNull()?.why ?: "Your week of training and meals, shaped around your body.",
                    onOpenPro = onOpenPro,
                    onClose = { com.squeeze.app.data.FeatureStore.closeCard(cardContext) },
                )
            }
        }

        if (trialDaysLeft != null && trialDaysLeft <= 1) {
            InfoCard(
                if (trialDaysLeft == 0) {
                    "Your free trial ends today."
                } else {
                    "Your free trial ends tomorrow."
                },
            )
        }

        if (latest == null) {
            // The hero above starts the scan; the tape stays one tap away.
            androidx.compose.material3.TextButton(onClick = onAddMeasurement, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Prefer a tape? Enter it here")
            }
            if (measurements.isNotEmpty()) {
                // Entries exist but none carries enough sites for an estimate: show them,
                // so the user can see their data went somewhere and fix what is missing.
                HistorySection(measurements, profile, loadPhoto, analysisFor, onDelete, physiqueFor)
            }
            return@Column
        }

        // Weight, muscle and check-ins are already in the hero's figures and the records, so
        // they are not repeated here as tiles.

        // On the dashboard, not below the history. The hero says where you are; this says
        // how you got there, and that is the second question almost everyone asks.
        //
        // One chart with a filter rather than three stacked charts. Stacked, the second and
        // third are below the fold and effectively never seen; filtered, all three occupy the
        // same well-placed slot and switching between them is a tap. It also puts the three
        // series at the same size in the same position, which is the only way a user can
        // compare their shapes by eye.
        FilteredTrend(
            bodyFat = trend,
            weight = weightTrend,
            muscle = leanMassTrend,
        )

        // Scanning lives in the centre of the tab bar and owns this screen; every other tool,
        // tape measurements included, waits folded under one row.
        MoreTools(actions, onAddMeasurement)

        // The full analysis lives inside each history entry rather than here. On the
        // dashboard it described whichever fields happened to be newest across different
        // sessions, which is a fine answer to "where am I now" and a poor thing to call an
        // analysis, because no single measurement ever produced that combination.
        HistorySection(measurements, profile, loadPhoto, analysisFor, onDelete, physiqueFor)

        repeatability?.let { RepeatabilityCard(it) }
    }
    }
    }
}

/**
 * The trend chart with a factor filter above it.
 *
 * The three chips are the three things a body does independently, and the reason to switch
 * between them is diagnostic rather than decorative: body fat falling with muscle holding is
 * a cut working, body fat falling with muscle falling too is a cut going wrong, and the
 * percentage on its own reads identically in both cases.
 *
 * A chip appears only when its series has data. Someone who has never entered a bodyweight
 * has neither a weight series nor a muscle series — muscle is derived from the two together —
 * and a chip leading to an empty chart is worse than no chip.
 */
@Composable
private fun FilteredTrend(
    bodyFat: List<TrendPoint>,
    weight: List<TrendPoint>,
    muscle: List<TrendPoint>,
) {
    val available = TrendFactors.available(bodyFat, weight, muscle)
    var chosen by remember { mutableStateOf<TrendFactor?>(null) }

    // Resolved every recomposition rather than stored. Deleting the entry that carried the
    // only weight while Weight is selected must not leave the chart on an empty series.
    val factor = TrendFactors.resolve(chosen, available)

    if (factor == null) {
        InfoCard(
            "One more scan or weigh-in and your trend appears.",
        )
        return
    }

    val points = when (factor) {
        TrendFactor.BODY_FAT -> bodyFat
        TrendFactor.WEIGHT -> weight
        TrendFactor.MUSCLE -> muscle
    }
    val palette = chartPalette
    val colour = when (factor) {
        TrendFactor.BODY_FAT -> palette.bodyFat
        TrendFactor.WEIGHT -> palette.weight
        TrendFactor.MUSCLE -> palette.leanMass
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Shown even when there is only one factor. A row that appears the day a second
        // series arrives moves everything below it and reads as the layout having shifted;
        // a stable single chip reads as a label.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            available.forEach { option ->
                FilterChip(
                    selected = option == factor,
                    onClick = { chosen = option },
                    label = { Text(option.label) },
            )
            }
        }

        if (points.size >= 2) {
            TrendChart(
                title = factor.label,
                unitSuffix = factor.unitSuffix,
                points = points,
                lineColor = colour,
            )
        } else {
            // Said rather than left blank. An empty space where a chart belongs reads as a
            // broken feature; naming what is missing turns it into an instruction.
            FirstReading(points.lastOrNull(), factor.unitSuffix, colour)
        }
    }
}

/** One reading so far: its point, and where the next one joins it. */
@Composable
private fun FirstReading(point: TrendPoint?, unit: String, colour: androidx.compose.ui.graphics.Color) {
    val ink = com.squeeze.app.ui.components.Ink
    val line = ink.line
    BrandCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(point?.let { "⁦%.1f⁩".format(it.level) + unit } ?: "First reading", color = ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text("Next reading", color = ink.sub, style = MaterialTheme.typography.labelLarge)
        }
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val mid = size.height / 2
            val r = 7.dp.toPx()
            val from = androidx.compose.ui.geometry.Offset(r * 2.4f, mid)
            val to = androidx.compose.ui.geometry.Offset(size.width - r * 2.4f, mid)
            drawLine(line, androidx.compose.ui.geometry.Offset(0f, size.height - 1f), androidx.compose.ui.geometry.Offset(size.width, size.height - 1f), 1.dp.toPx())
            // Level, not rising or falling: nothing is known yet about which way it goes.
            drawLine(
                colour.copy(alpha = 0.55f), from, to, 3.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round,
                androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 9.dp.toPx())),
            )
            drawCircle(colour.copy(alpha = 0.2f), r * 2.1f, from)
            drawCircle(colour, r, from)
            drawCircle(colour, r, to, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
        }
        Text("One more reading and your line appears.", color = ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Every coached tool in one quiet list, right under the numbers they work on. */
@Composable
private fun MoreTools(actions: HomeActions, onAddMeasurement: () -> Unit) {
    val icons = com.squeeze.app.ui.components.LineIcons
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        com.squeeze.app.ui.components.Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = androidx.compose.ui.semantics.Role.Button) { open = !open }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                com.squeeze.app.ui.components.Eyebrow("More tools")
                com.squeeze.app.ui.i18n.Text(
                    "Video check, form coach, compare, awards, tape",
                    style = MaterialTheme.typography.bodySmall,
                    color = com.squeeze.app.ui.components.Ink.sub,
                    maxLines = 2,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            com.squeeze.app.ui.components.Chevron(
                com.squeeze.app.ui.components.Ink.mute,
                18.dp,
                androidx.compose.ui.Modifier.graphicsLayer { rotationZ = if (open) 270f else 90f },
            )
        }
        androidx.compose.animation.AnimatedVisibility(visible = open) {
            Column {
                com.squeeze.app.ui.components.ToolRow(icons.Film, "Video check", "Stage routine", actions.onVideoCheck)
                com.squeeze.app.ui.components.ToolRow(icons.Person, "Form coach", "Live reps", actions.onFormCoach)
                com.squeeze.app.ui.components.ToolRow(icons.Compare, "Compare", "Then and now", actions.onCompare)
                com.squeeze.app.ui.components.ToolRow(icons.Award, "Awards", "Your records", actions.onAwards)
                com.squeeze.app.ui.components.ToolRow(icons.Steps, "Add tape measurements", "Waist, hips, more", onAddMeasurement)
            }
        }
        com.squeeze.app.ui.components.Hairline()
    }
}

private val HeroGold = androidx.compose.ui.graphics.Color(0xFFF5C55E)
private val HeroSoft = androidx.compose.ui.graphics.Color(0xFFC9D6F0)

/** One record: what it is, the value, and whether the latest check-in set it. */
private data class BodyRecord(val label: String, val value: String, val isNew: Boolean, val icon: androidx.compose.ui.graphics.vector.ImageVector = com.squeeze.app.ui.components.LineIcons.Award)

/**
 * Your records, side by side under the hero: the lowest body fat, the most muscle, how many
 * check-ins and how many days. A record set by the latest check-in glows gold.
 */
@Composable
private fun RecordsStrip(fat: List<TrendPoint>, lean: List<TrendPoint>, measurements: List<MeasurementEntity>, teen: Boolean = false) {
    val records = buildList {
        if (!teen) fat.minByOrNull { it.level }?.let { add(BodyRecord("Lowest body fat", "⁦%.1f%%⁩".format(it.level), fat.size >= 2 && it.epochDay == fat.last().epochDay)) }
        lean.maxByOrNull { it.level }?.let { add(BodyRecord("Most muscle", "⁦%.1f kg⁩".format(it.level), lean.size >= 2 && it.epochDay == lean.last().epochDay)) }
        add(BodyRecord("Check-ins", measurements.size.toString(), false, com.squeeze.app.ui.components.LineIcons.Check))
        if (measurements.isNotEmpty()) {
            val days = maxOf(measurements.maxOf { it.epochDay }, LocalDate.now().toEpochDay()) - measurements.minOf { it.epochDay } + 1
            add(BodyRecord("Days tracked", days.toString(), false, com.squeeze.app.ui.components.LineIcons.Calendar))
        }
    }
    Column(Modifier.entrance(1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.squeeze.app.ui.components.Eyebrow("Your records")
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            records.forEach { RecordTile(it) }
        }
    }
}

@Composable
private fun RecordTile(record: BodyRecord) {
    val dark = LocalIsDarkTheme.current
    val shape = SqueezeShape.Panel
    val reduce = com.squeeze.app.ui.motion.rememberReducedMotion()
    val glow = if (record.isNew && !reduce) {
        val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "record")
        pulse.animateFloat(0.45f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1400), androidx.compose.animation.core.RepeatMode.Reverse), label = "glow").value
    } else if (record.isNew) {
        1f
    } else {
        0f
    }
    Column(
        Modifier
            .width(136.dp)
            .clip(shape)
            // Gold light sweeps a new record (with a few sparks, once); other tiles stay blue.
            .then(if (record.isNew) Modifier.recordGlow(isNew = true, key = record.value) else Modifier)
            .background(
                if (dark) {
                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF13213D), androidx.compose.ui.graphics.Color(0xFF0B1B3F)))
                } else {
                    androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFFF4F7FD), androidx.compose.ui.graphics.Color(0xFFE6EEFC)))
                },
            )
            .border(
                if (record.isNew) 1.5.dp else 1.dp,
                if (record.isNew) HeroGold.copy(alpha = glow) else if (dark) androidx.compose.ui.graphics.Color(0xFF22304A) else androidx.compose.ui.graphics.Color(0xFFD9E1EE),
                shape,
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Gold metal for a record the latest check-in set, steel for the rest.
        com.squeeze.app.ui.components.PremiumIcon(record.icon, size = 44.dp, gold = record.isNew)
        if (record.isNew) {
            Text("NEW RECORD", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = HeroGold)
        }
        Text(record.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (dark) Brand.DarkSub else Brand.Sub, maxLines = 1)
        Text(record.value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
    }
}

/**
 * A 14dp sun (rays turning once a minute) or moon (a slow glow), for the greeting. Drawn in
 * the draw phase only; still with reduced motion.
 */
@Composable
private fun TimeOfDayGlyph(day: Boolean, modifier: Modifier = Modifier) {
    val reduce = com.squeeze.app.ui.motion.rememberReducedMotion()
    val turn: androidx.compose.runtime.State<Float>
    val glow: androidx.compose.runtime.State<Float>
    if (reduce) {
        turn = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        glow = remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    } else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "glyph")
        turn = t.animateFloat(
            0f, 360f,
            androidx.compose.animation.core.infiniteRepeatable(tween(60_000, easing = androidx.compose.animation.core.LinearEasing)),
            label = "turn",
        )
        glow = t.animateFloat(
            0f, 1f,
            androidx.compose.animation.core.infiniteRepeatable(tween(2_600), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "glow",
        )
    }
    val sun = androidx.compose.ui.graphics.Color(0xFF36A0FF)
    val moon = androidx.compose.ui.graphics.Color(0xFFB9D3FF)
    androidx.compose.foundation.Canvas(modifier.size(14.dp)) {
        val c = center
        val r = size.minDimension / 2f
        val g = glow.value
        if (day) {
            val rot = turn.value
            drawCircle(sun.copy(alpha = 0.18f + 0.12f * g), radius = r, center = c)
            drawCircle(sun, radius = r * 0.36f, center = c)
            rotate(rot, c) {
                repeat(8) { i ->
                    val a = Math.toRadians(i * 45.0)
                    val dx = kotlin.math.cos(a).toFloat()
                    val dy = kotlin.math.sin(a).toFloat()
                    drawLine(
                        sun,
                        androidx.compose.ui.geometry.Offset(c.x + dx * r * 0.55f, c.y + dy * r * 0.55f),
                        androidx.compose.ui.geometry.Offset(c.x + dx * r * 0.85f, c.y + dy * r * 0.85f),
                        strokeWidth = r * 0.14f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        } else {
            drawCircle(moon.copy(alpha = 0.10f + 0.18f * g), radius = r, center = c)
            val crescent = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(c, r * 0.6f))
            }
            val bite = androidx.compose.ui.graphics.Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset(c.x + r * 0.32f, c.y - r * 0.22f), r * 0.5f))
            }
            val shape = androidx.compose.ui.graphics.Path().apply {
                op(crescent, bite, androidx.compose.ui.graphics.PathOperation.Difference)
            }
            drawPath(shape, moon)
        }
    }
}

/** "Good evening" and today's date — the dashboard greets before it reports. */
@Composable
private fun Greeting(pro: Boolean = false, onAccount: () -> Unit = {}) {
    val now = java.time.LocalDateTime.now()
    val hello = when (now.hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val date = now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))
    Column(Modifier.padding(top = 6.dp).entrance(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A small sun by day, a moon by night, alive but quiet beside the date.
            TimeOfDayGlyph(day = now.hour in 5..17, modifier = Modifier.padding(end = 6.dp))
            androidx.compose.material3.Text(
                if (com.squeeze.app.ui.theme.LocalArabic.current) date else date.uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.6.sp,
                color = com.squeeze.app.ui.components.Ink.mute,
            )
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        val nick by com.squeeze.app.data.settings.Nickname.flow(context).collectAsState()
        val arabic = com.squeeze.app.ui.theme.LocalArabic.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                com.squeeze.app.i18n.tr(hello) + (nick?.let { (if (arabic) " يا " else ", ") + it } ?: ""),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(top = 2.dp),
            )
            if (pro) ProPill()
            // The signed in Google account, top right: its picture or initial; opens You.
            val backup: com.squeeze.app.ui.backup.BackupViewModel = androidx.hilt.navigation.compose.hiltViewModel()
            val account by backup.status.collectAsState()
            if (account.email != null) {
                com.squeeze.app.ui.backup.AccountAvatar(
                    account,
                    size = 40.dp,
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .clip(CircleShape)
                        .clickable(onClickLabel = com.squeeze.app.i18n.tr("Account"), onClick = onAccount),
                )
            }
        }
    }
}

/**
 * The raw log, newest first.
 *
 * Tapping a row opens its detail, which is where delete lives. Delete is reachable because a
 * single mis-entered reading — a waist typed as 850 instead of 85.0 — visibly bends the
 * trend, and the fix has to be available where the damage shows.
 */
@Composable
private fun HistorySection(
    measurements: List<MeasurementEntity>,
    profile: Profile?,
    loadPhoto: suspend (String) -> Bitmap?,
    analysisFor: (MeasurementEntity) -> CompositionPanel?,
    onDelete: (MeasurementEntity) -> Unit,
    physiqueFor: suspend (MeasurementEntity) -> com.squeeze.core.scan.PhysiqueReport? = { null },
) {
    if (measurements.isEmpty()) return

    var selected by remember { mutableStateOf<MeasurementEntity?>(null) }

    Column(
        modifier = Modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionHeader(
            eyebrow = "Every scan, every weigh-in",
            title = "History",
            caption = if (measurements.size == 1) {
                "Two more scans and your trend appears."
            } else {
                "${measurements.size} measurements. Tap one for the details."
            },
        )

        // One record style across the app: the date tile, how it was measured, its numbers and
        // the change in weight against the entry before it, grouped by month.
        val shown = measurements.take(HISTORY_LIMIT)
        val monthFormat = remember { java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", com.squeeze.app.i18n.Translator.formatLocale()) }
        var lastMonth: String? = null
        shown.forEachIndexed { i, entry ->
            val month = java.time.LocalDate.ofEpochDay(entry.epochDay).format(monthFormat)
            if (month != lastMonth) {
                com.squeeze.app.ui.components.RecordGroup(month)
                lastMonth = month
            }
            // The next older entry that has a weight, for the change.
            val before = measurements.drop(i + 1).firstOrNull { it.weightKg != null }?.weightKg
            val change = entry.weightKg?.let { w -> before?.let { w - it } }
            val photo = entry.source.startsWith("PHOTO")
            com.squeeze.app.ui.components.RecordRow(
                epochDay = entry.epochDay,
                title = entry.weightKg?.let { "%.1f kg".format(it) } ?: sourceLabel(entry),
                icon = if (photo) com.squeeze.app.ui.components.LineIcons.Camera else com.squeeze.app.ui.components.LineIcons.Ruler,
                chips = buildList {
                    add(com.squeeze.app.ui.components.RecordChip(sourceLabel(entry), com.squeeze.app.ui.components.ChipKind.BLUE))
                    entry.referenceBodyFatPercent?.let { add(com.squeeze.app.ui.components.RecordChip("DEXA %.1f%%".format(it))) }
                    if (!photo) {
                        entry.waistCm?.let { add(com.squeeze.app.ui.components.RecordChip("waist %.1f cm".format(it))) }
                        entry.neckCm?.let { add(com.squeeze.app.ui.components.RecordChip("neck %.1f cm".format(it))) }
                    }
                    // The lowest weight on record, in gold: a real best.
                    val low = measurements.mapNotNull { it.weightKg }.minOrNull()
                    if (entry.weightKg != null && entry.weightKg == low && measurements.count { it.weightKg != null } > 2) {
                        add(com.squeeze.app.ui.components.RecordChip("★ Lowest yet", com.squeeze.app.ui.components.ChipKind.GOLD))
                    }
                },
                trailing = change?.takeIf { kotlin.math.abs(it) >= 0.05 }?.let { c ->
                    {
                        androidx.compose.material3.Text(
                            (if (c < 0) "▼" else "▲") + "%.1f".format(kotlin.math.abs(c)),
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.labelLarge,
                            color = com.squeeze.app.ui.components.Ink.sub,
                        )
                    }
                },
                onClick = { selected = entry },
            )
        }

        if (measurements.size > HISTORY_LIMIT) {
            Text(
                text = "${measurements.size - HISTORY_LIMIT} older entries not shown",
                style = MaterialTheme.typography.bodySmall,
                color = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
            )
        }
    }

    selected?.let { entry ->
        MeasurementDetailDialog(
            entry = entry,
            profile = profile,
            loadPhoto = loadPhoto,
            panel = analysisFor(entry),
            onDelete = {
                onDelete(entry)
                selected = null
            },
            onDismiss = { selected = null },
            physiqueFor = physiqueFor,
        )
    }
}

private fun formatDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", com.squeeze.app.i18n.Translator.formatLocale()))

private fun daysTracked(measurements: List<MeasurementEntity>): Long =
    (measurements.maxOf { it.epochDay } - measurements.minOf { it.epochDay }) + 1

private fun lastEntryLabel(measurements: List<MeasurementEntity>): String =
    when (val days = LocalDate.now().toEpochDay() - measurements.maxOf { it.epochDay }) {
        0L -> "Today"
        1L -> "1 day"
        else -> "$days days"
    }

/** How this row was measured. Shown as a chip, because it qualifies everything beside it. */
internal fun sourceLabel(entry: MeasurementEntity): String = when (entry.source) {
    "PHOTO" -> "Scan"
    "PHOTO_FRONT_ONLY" -> "Front only"
    "PHOTO_TRUNK_SCALED" -> "Scan, trunk"
    // The 360° scan and the video check both save as PHOTO_TURN; the note tells them apart.
    "PHOTO_TURN" -> if (entry.note == "Video check") "Video check" else "360° scan"
    "REFERENCE_SCAN" -> "Reference"
    else -> if (entry.source.startsWith("PHOTO")) "Scan" else "Tape"
}

/** The figures in this row, or null when it holds none worth a second line. */
private fun entryFigures(entry: MeasurementEntity): String? {
    val parts = buildList {
        entry.referenceBodyFatPercent?.let { add("DEXA %.1f%%".format(it)) }
        entry.weightKg?.let { add("%.1f kg".format(it)) }
        if (!entry.source.startsWith("PHOTO")) {
            entry.waistCm?.let { add("waist %.1f".format(it)) }
            entry.neckCm?.let { add("neck %.1f".format(it)) }
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private const val HISTORY_LIMIT = 14

/**
 * The empty hero's line when entries exist but none gives body fat: a scan saved some sites
 * but not the ones the equation needs. It names the missing field instead of saying nothing
 * is there. Null before any entry, when the hero's own first scan line stands.
 */
private fun emptyHeroLine(measurements: List<MeasurementEntity>): String? {
    if (measurements.isEmpty()) return null
    val hasNeck = measurements.any { it.neckCm != null }
    val hasWaist = measurements.any { it.waistCm != null }
    return when {
        !hasNeck && !hasWaist -> "Saved. Add your waist and neck to see body fat."
        !hasNeck -> "Saved. Add your neck to see body fat."
        !hasWaist -> "Saved. Add your waist to see body fat."
        else -> "Saved. One value looks off. Check it in History."
    }
}

@Composable
private fun RepeatabilityCard(score: RepeatabilityScore) {
    val subColour = if (LocalIsDarkTheme.current) Brand.DarkSub else Brand.Sub

    BrandCard(Modifier.fillMaxWidth()) {
        Text(
            text = "Precision",
            style = MaterialTheme.typography.labelLarge,
            color = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
        )

        Text(
            text = when (score.grade) {
                RepeatabilityScore.Grade.EXCELLENT -> "Excellent"
                RepeatabilityScore.Grade.GOOD -> "Good"
                RepeatabilityScore.Grade.FAIR -> "Fair"
                RepeatabilityScore.Grade.POOR -> "Poor"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 4.dp),
        )

        Text(
            text = (
                "Your readings vary by ±%.2f points. A change bigger than %.2f points is real."
                ).format(score.withinSessionStdDev, score.repeatabilityCoefficient),
            style = MaterialTheme.typography.bodySmall,
            color = subColour,
            modifier = Modifier.padding(top = 6.dp),
        )

        if (score.grade == RepeatabilityScore.Grade.FAIR ||
            score.grade == RepeatabilityScore.Grade.POOR
        ) {
            // Precision is the one error source the user directly controls, so coaching
            // protocol improves every future reading more than any algorithm change would.
            Text(
                text = "Same time, same tape, before breakfast.",
                style = MaterialTheme.typography.bodySmall,
                color = subColour,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** Most recent recorded bodyweight, or null when none has been entered. */
private fun latestWeight(measurements: List<MeasurementEntity>): Double? =
    measurements.firstNotNullOfOrNull { it.weightKg }

/**
 * A short, quiet notice.
 *
 * Used where a section would otherwise be empty. Blank space where a chart belongs reads as
 * something broken; a sentence saying what is missing reads as a next step.
 */
@Composable
private fun InfoCard(text: String) {
    BrandCard(Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
        )
    }
}
