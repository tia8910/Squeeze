package com.squeeze.app.ui.composition

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.ui.components.entrance
import androidx.compose.foundation.shape.RoundedCornerShape
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.BandChip
import com.squeeze.app.ui.components.BrandRow
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.SectionHeader
import com.squeeze.app.ui.components.Sparkline
import com.squeeze.app.ui.components.StatRow
import com.squeeze.app.ui.components.StatTile
import com.squeeze.app.ui.components.NoticePill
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
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val latest = trend.lastOrNull()

        Greeting()

        // Where the body is, first — then the one next step and a line from every feature.
        // The dashboard is the way into everything, and each finished step knocks over the next.
        if (latest != null) {
            HeroCard(latest, calibration, trend, leanMassTrend.lastOrNull()?.level)
        }

        // A free user with a scan has the one thing Pro builds on, so this is where it pays.
        if (!pro && latest != null) {
            com.squeeze.app.ui.pro.ProTeaserCard(
                headline = "Turn your scan into a plan",
                detail = "A training week and meals built around your body and goal, " +
                    "with coaching set by set.",
                onOpenPro = onOpenPro,
            )
        }

        if (trialDaysLeft != null && trialDaysLeft <= 1) {
            InfoCard(
                if (trialDaysLeft == 0) {
                    "Your free trial ends today. Your plan continues automatically; you can cancel in Google Play."
                } else {
                    "Your free trial ends tomorrow. Your plan continues automatically; you can cancel in Google Play."
                },
            )
        }

        summary?.let {
            com.squeeze.app.ui.components.JourneyCard(
                summary = it,
                onStep = onStep,
                onOpenTraining = onOpenTraining,
                onOpenNutrition = onOpenNutrition,
                onOpenScan = onStartScan,
            )
        }

        if (latest == null) {
            EmptyState(
                onStartScan = onStartScan,
                onAddMeasurement = onAddMeasurement,
                measurements = measurements,
                showScan = summary?.journey?.next?.id != com.squeeze.core.coach.StepId.AI_SCAN,
            )
            if (measurements.isNotEmpty()) {
                // Entries exist but none carries enough sites for an estimate — show them,
                // so the user can see their data went somewhere and fix what is missing.
                HistorySection(measurements, profile, loadPhoto, analysisFor, onDelete, physiqueFor)
            }
            return@Column
        }

        // Directly under the hero, above everything else. It is the only card here that
        // answers "so what": the number says where you are, this says whether that is
        // enough and what to change if it is not.
        goalProgress?.let { GoalCard(it, onEditGoal) }

        // Body fat alone answers half the question. A percentage can fall because fat went
        // or because muscle did, and those want opposite responses — so the two masses sit
        // beside it rather than behind a scroll.
        StatRow {
            StatTile(
                value = weightTrend.lastOrNull()?.let { "%.1f".format(it.level) }
                    ?: latestWeight(measurements)?.let { "%.1f".format(it) }
                    ?: "--",
                label = "Weight (kg)",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = leanMassTrend.lastOrNull()?.let { "%.1f".format(it.level) } ?: "--",
                label = "Muscle (kg)",
                modifier = Modifier.weight(1f),
            )
            // The hero already carries body fat; the third tile is how often you check in.
            StatTile(
                value = measurements.size.toString(),
                label = "Check-ins",
                modifier = Modifier.weight(1f),
            )
        }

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

        // Scanning lives in the centre of the tab bar; tape measurements stay a quiet link.
        androidx.compose.material3.TextButton(onClick = onAddMeasurement, modifier = Modifier.fillMaxWidth()) {
            com.squeeze.app.ui.i18n.Text(
                "Enter tape measurements instead · ${measurements.size} " +
                    (if (measurements.size == 1) "entry" else "entries") + " so far",
            )
        }

        // The full analysis lives inside each history entry rather than here. On the
        // dashboard it described whichever fields happened to be newest across different
        // sessions, which is a fine answer to "where am I now" and a poor thing to call an
        // analysis, because no single measurement ever produced that combination.
        HistorySection(measurements, profile, loadPhoto, analysisFor, onDelete, physiqueFor)

        repeatability?.let { RepeatabilityCard(it) }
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
            "Scan or weigh in once more and the trend appears here. One reading is a " +
                "point, the direction only exists once there are two.",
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
            InfoCard(
                "Only one ${factor.label.lowercase()} reading so far. One reading is a " +
                    "point, the direction only exists once there are two.",
            )
        }
    }
}

/**
 * The hero: current estimate, its interval, its calibration status, and the trend line.
 *
 * The interval is never omitted. An estimate shown without it is the central dishonesty of
 * this app category, and it is what destroys trust the first time the app disagrees with a
 * scan the user has paid for.
 */
@Composable
private fun HeroCard(
    latest: TrendPoint,
    calibration: PersonalCalibration,
    trend: List<TrendPoint>,
    leanMassKg: Double?,
) {
    val dark = LocalIsDarkTheme.current
    val subColour = if (dark) Brand.DarkSub else Brand.Sub
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    BrandCard(Modifier.fillMaxWidth().entrance(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The ring is the body-fat scale from 0 to 40%: a picture of where the number sits.
            com.squeeze.app.ui.components.ProgressRing(
                progress = (latest.level / 40.0).toFloat(),
                size = 118.dp,
                stroke = 10.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Absolute.Left) {
                        com.squeeze.app.ui.components.AnimatedNumber(
                            value = latest.level,
                            decimals = 1,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text("%", style = MaterialTheme.typography.labelLarge, color = muted, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Text("body fat", style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("BODY", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(
                    "± %.1f points".format(latest.levelConfidence95) +
                        (leanMassKg?.let { " · lean %.1f kg".format(it) } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = subColour,
                )
                if (trend.size >= 2) {
                    Sparkline(values = trend.map { it.level }, modifier = Modifier.padding(vertical = 2.dp), height = 40.dp, strokeWidth = 2.5.dp, dotRadius = 3.5.dp)
                }
                val chip = if (latest.isChangeSignificant) {
                    "%s%.2f pts / week".format(if (latest.weeklyChange < 0) "−" else "+", abs(latest.weeklyChange))
                } else {
                    "No confirmed change yet"
                }
                Text(
                    chip,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
        Text(
            text = if (calibration.isActive) {
                "Calibrated to your own scan results."
            } else {
                "Uncalibrated, add a DEXA or BodPod result to anchor it to your body."
            },
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** "Good evening" and today's date — the dashboard greets before it reports. */
@Composable
private fun Greeting() {
    val now = java.time.LocalDateTime.now()
    val hello = when (now.hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val date = now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))
    Column(Modifier.padding(top = 6.dp).entrance(0)) {
        Text(
            date,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
        )
        Text(hello, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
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
            eyebrow = "Every entry, oldest kept",
            title = "History",
            caption = if (measurements.size == 1) {
                "One measurement so far. A trend needs three before it will say anything."
            } else {
                "${measurements.size} measurements. Tap one to see what it was made of."
            },
        )

        measurements.take(HISTORY_LIMIT).forEach { entry ->
            BrandRow(onClick = { selected = entry }) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatDate(entry.epochDay),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        // How the row was measured, lifted out of the summary line and given
                        // a chip. It is the single most important thing about an entry after
                        // its date — a tape reading and a front-only photo estimate are not
                        // the same claim, and buried mid-sentence between a waist and a
                        // weight it read as one more measurement rather than as their
                        // provenance.
                        BandChip(sourceLabel(entry))
                    }
                    entryFigures(entry)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = com.squeeze.app.i18n.tr("Open this measurement"),
                    tint = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
                )
            }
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
private fun sourceLabel(entry: MeasurementEntity): String = when (entry.source) {
    "PHOTO" -> "Scan"
    "PHOTO_FRONT_ONLY" -> "Front only"
    "REFERENCE_SCAN" -> "Reference"
    else -> "Tape"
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
 * What a new user sees.
 *
 * Two concrete actions rather than an explanation of why the screen is blank. The tape
 * option is described as the more precise one because it is — the scan is the convenient
 * path, not the accurate one, and saying so up front sets an honest expectation.
 */
@Composable
private fun EmptyState(
    onStartScan: () -> Unit,
    onAddMeasurement: () -> Unit,
    measurements: List<MeasurementEntity>,
    /** False when the journey card above already offers the scan, so it is not asked twice. */
    showScan: Boolean = true,
) {
    // Entries can exist while no estimate does, when a scan saved some sites but not the
    // ones the equation needs. Saying "no measurements yet" then is simply false, and it
    // hides the one thing worth telling the user: which field is missing.
    val blocked = measurements.isNotEmpty()
    val hasNeck = measurements.any { it.neckCm != null }
    val hasWaist = measurements.any { it.waistCm != null }

    val subColour = if (LocalIsDarkTheme.current) Brand.DarkSub else Brand.Sub

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BrandCard(Modifier.fillMaxWidth().entrance(1)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    text = "Body fat",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            if (!blocked) {
                com.squeeze.app.ui.components.ScanPulse(
                    size = 160.dp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp),
                )
            }

            if (blocked) Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Absolute.Left,
            ) {
                Text(
                    text = "--",
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "%",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp, start = 3.dp),
                )
            }

            Text(
                text = when {
                    !blocked -> "Take your first measurement and this becomes your number."
                    !hasNeck && !hasWaist ->
                        "Your entry is saved, but it has neither a neck nor a waist " +
                            "measurement, and the equation needs both."
                    !hasNeck ->
                        "Your entry is saved and has a waist, but no neck. The equation " +
                            "works on the gap between the two, so it cannot run without it. " +
                            "A tape around the narrowest part of your neck is all it takes."
                    !hasWaist ->
                        "Your entry is saved and has a neck, but no waist. The equation " +
                            "works on the gap between the two, so it cannot run without it."
                    else ->
                        "Your entry is saved, but the values it holds are outside the range " +
                            "the equation is defined for. Open it from History to check them."
                },
                style = MaterialTheme.typography.bodySmall,
                color = subColour,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(14.dp))

            NoticePill(
                text = if (blocked) "Missing a measurement" else "No measurements yet",
            )
        }

        if (showScan) {
            PrimaryButton(
                text = "Scan with camera or photos",
                onClick = onStartScan,
                leading = {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, Modifier.size(18.dp))
                },
            )
        }
        androidx.compose.material3.TextButton(onClick = onAddMeasurement, modifier = Modifier.fillMaxWidth()) {
            Text("Prefer a tape measure? Enter measurements instead")
        }
    }
}

@Composable
private fun RepeatabilityCard(score: RepeatabilityScore) {
    val subColour = if (LocalIsDarkTheme.current) Brand.DarkSub else Brand.Sub

    BrandCard(Modifier.fillMaxWidth()) {
        Text(
            text = "Your measurement precision",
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
                "Repeat measurements vary by ±%.2f points. Two readings must differ by more " +
                    "than %.2f points before the difference is real."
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
                text = "Measure at the same time of day, before eating, with the tape at the " +
                    "same tension. This is the fastest way to make your trend readable.",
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
