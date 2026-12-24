package com.squeeze.app.ui.physique

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.physique.PhysiqueCheckReport
import com.squeeze.core.physique.PhysiqueFinding
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val ReportInk = Color(0xFF050B18)
private val ReportPanel = Color(0xFF0E1628)
private val ReportMuted = Color(0xFF93A3C4)
private val ReportBlue = Color(0xFF36A0FF)
private val ReportGreen = Color(0xFF4ADE80)
private val ReportAmber = Color(0xFFFDBA74)
private val ReportGold = Color(0xFFF5C55E)

private fun whenLabel(millis: Long): String {
    val at = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return at.format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", com.squeeze.app.i18n.Translator.formatLocale()))
}

private fun dayLabel(millis: Long): String {
    val at = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return at.format(DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale()))
}

/** A change in points, signed, with a true minus sign. */
private fun signed(points: Int): String = "%+d".format(points).replace("-", "−")

private fun changeColour(points: Int): Color = when {
    points > 0 -> ReportGreen
    points < 0 -> ReportAmber
    else -> ReportMuted
}

/**
 * A physique check's report: the overall score, the four parts it is made of, every muscle
 * read, strengths and weak points, and what moved since the check before. Shared by the report
 * right after a check and a saved one.
 */
@Composable
internal fun PhysiqueReportBody(report: PhysiqueCheckReport) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScoreCard(report)
        PartsRow(report)
        MusclesCard(report)
        if (report.strengths.isNotEmpty()) FindingsCard("STRENGTHS", report.strengths, ReportGreen)
        if (report.weakPoints.isNotEmpty()) FindingsCard("WEAK POINTS", report.weakPoints, ReportAmber)
        ChangeCard(report)
    }
}

@Composable
private fun ScoreCard(report: PhysiqueCheckReport) {
    val r = report.result
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(Brush.linearGradient(listOf(Color(0xFF2A1F06), Color(0xFF101A2C))))
            .border(1.5.dp, ReportGold.copy(alpha = 0.7f), SqueezeShape.Card)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawArc(Color.White.copy(alpha = 0.08f), -90f, 360f, false, style = Stroke(14f))
                drawArc(
                    Brush.sweepGradient(listOf(ReportBlue, ReportGold, ReportBlue)),
                    -90f,
                    (report.overall / 100f * 360f).coerceIn(4f, 360f),
                    false,
                    style = Stroke(14f, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Text("${report.overall}", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Text("of 100", color = ReportMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("PHYSIQUE REPORT", color = ReportGold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
            androidx.compose.material3.Text(whenLabel(r.recordedAt), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 2.dp))
            Text(
                listOf(
                    com.squeeze.app.i18n.tr("{0} of {1} poses").replace("{0}", "${r.posesCaptured}").replace("{1}", "${r.posesTotal}"),
                    com.squeeze.app.i18n.tr(if (r.flexed) "Flexed" else "Relaxed"),
                ).joinToString(" · "),
                color = ReportMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            report.change?.let { c ->
                androidx.compose.material3.Text(
                    com.squeeze.app.i18n.tr("{0} since {1}").replace("{0}", signed(c.overall)).replace("{1}", dayLabel(c.previousAt)),
                    color = changeColour(c.overall),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(SqueezeShape.Pill)
                        .background(changeColour(c.overall).copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun PartsRow(report: PhysiqueCheckReport) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PartTile(report.muscularity, "Muscles", Modifier.weight(1f))
        PartTile(report.symmetry, "Symmetry", Modifier.weight(1f))
        PartTile(report.posture, "Posture", Modifier.weight(1f))
        PartTile(report.presentation, "Poses", Modifier.weight(1f))
    }
}

@Composable
private fun PartTile(value: Int?, label: String, modifier: Modifier) {
    Column(
        modifier
            .clip(SqueezeShape.Tile)
            .background(ReportPanel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), SqueezeShape.Tile)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        if (value != null) {
            androidx.compose.material3.Text("$value", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        } else {
            Text("Not read", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(vertical = 3.dp))
        }
        Text(label, color = ReportMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun MusclesCard(report: PhysiqueCheckReport) {
    val scores = report.muscles?.scores.orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(ReportPanel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), SqueezeShape.Card)
            .padding(14.dp),
    ) {
        Text("EVERY MUSCLE", color = ReportMuted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        if (scores.isEmpty()) {
            Text(
                "Muscles were not read this time. Hold the front pose until the live read shows.",
                color = Color.White,
                fontSize = 12.5.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        // In body order, so two reports read the same way down the page.
        scores.sortedBy { it.group.ordinal }.forEach { s ->
            val value = (s.score * 100).toInt()
            val colour = when {
                value >= 65 -> ReportGreen
                value >= 45 -> ReportBlue
                else -> ReportAmber
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Text(s.group.label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(96.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.1f))) {
                    Box(Modifier.fillMaxWidth(s.score.toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().clip(SqueezeShape.Pill).background(colour))
                }
                androidx.compose.material3.Text(
                    "$value",
                    color = colour,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp),
                )
                val delta = report.change?.muscles?.get(s.group)
                androidx.compose.material3.Text(
                    delta?.let(::signed) ?: "",
                    color = delta?.let(::changeColour) ?: ReportMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(34.dp),
                )
            }
        }
    }
}

@Composable
private fun FindingsCard(title: String, findings: List<PhysiqueFinding>, colour: Color) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(colour.copy(alpha = 0.08f))
            .border(1.dp, colour.copy(alpha = 0.35f), SqueezeShape.Card)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = colour, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        findings.forEach { f ->
            Column {
                Text(f.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                Text(f.detail, color = Color(0xFFC9D6F0), fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun ChangeCard(report: PhysiqueCheckReport) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(ReportPanel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), SqueezeShape.Card)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("SINCE YOUR LAST CHECK", color = ReportMuted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
        val c = report.change
        if (c == null) {
            Text("Your first saved report. The next one shows what moved.", color = Color.White, fontSize = 12.5.sp)
        } else {
            ChangeLines(c)
        }
    }
}

@Composable
private fun ChangeLines(c: com.squeeze.core.physique.PhysiqueCheckChange) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.Text(whenLabel(c.previousAt), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        listOf(
            "Overall" to c.overall,
            "Muscles" to c.muscularity,
            "Symmetry" to c.symmetry,
            "Posture" to c.posture,
        ).forEach { (label, delta) ->
            if (delta != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Text(signed(delta), color = changeColour(delta), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        if (!c.sameStance) {
            Text("Muscles compare when both checks are held the same way.", color = ReportMuted, fontSize = 12.sp)
        }
    }
}

/** A full width button in the report's dark look. */
@Composable
internal fun ReportButton(text: String, onClick: () -> Unit, filled: Boolean = false) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(SqueezeShape.Panel)
            .background(if (filled) Color.White else Color.Transparent)
            .border(1.dp, if (filled) Color.Transparent else Color(0x33FFFFFF), SqueezeShape.Panel)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (filled) ReportInk else Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Every saved physique check report, newest first; one opens in full. */
@Composable
internal fun PhysiqueReportsStep(viewModel: PhysiqueCheckViewModel, onBack: () -> Unit) {
    val reports by viewModel.reports.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { viewModel.loadReports() }
    BackHandler { if (open != null) open = null else onBack() }
    val notice = com.squeeze.app.ui.components.LocalNotice.current
    val list = reports
    val opened = open?.let { id -> list?.firstOrNull { it.id == id } }

    Box(Modifier.fillMaxSize().background(ReportInk)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(top = 60.dp, start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (opened != null) {
                PhysiqueReportBody(opened.report)
                Text(
                    "Delete this report",
                    color = Color(0xFFF87171),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .clip(SqueezeShape.Panel)
                        .border(1.dp, Color(0x40F87171), SqueezeShape.Panel)
                        .clickable {
                            open = null
                            viewModel.deleteReport(opened.id)
                            notice.show("Report deleted", "Undo", onAction = viewModel::undoDeleteReport)
                        }
                        .padding(vertical = 14.dp),
                )
            } else {
                Text("Your physique reports", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("Every finished check, newest first", color = ReportMuted, fontSize = 12.5.sp)
                if (list != null && list.isEmpty()) {
                    Text("No reports yet. Finish a physique check to see one here.", color = ReportMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp))
                }
                list.orEmpty().forEach { saved -> ReportRow(saved) { open = saved.id } }
                Text(
                    "Reports and photos stay on this phone.",
                    color = Color(0xFF7F8FB2),
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
                )
            }
        }
        val backLabel = com.squeeze.app.i18n.tr("Go back")
        Box(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .size(48.dp)
                .clip(SqueezeShape.Pill)
                .clickable { if (open != null) open = null else onBack() }
                .semantics { contentDescription = backLabel },
            contentAlignment = Alignment.Center,
        ) {
            com.squeeze.app.ui.components.BackArrow(Color.White)
        }
    }
}

@Composable
private fun ReportRow(saved: SavedPhysiqueReport, onClick: () -> Unit) {
    val report = saved.report
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(ReportPanel)
            .border(1.dp, Color.White.copy(alpha = 0.1f), SqueezeShape.Card)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(64.dp).height(84.dp).clip(SqueezeShape.Tile).background(Color.White.copy(alpha = 0.06f))) {
            saved.thumb?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            androidx.compose.material3.Text(whenLabel(report.result.recordedAt), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                listOf(
                    com.squeeze.app.i18n.tr("{0} of {1} poses").replace("{0}", "${report.result.posesCaptured}").replace("{1}", "${report.result.posesTotal}"),
                    com.squeeze.app.i18n.tr(if (report.result.flexed) "Flexed" else "Relaxed"),
                ).joinToString(" · "),
                color = ReportMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                androidx.compose.material3.Text("${report.overall}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("of 100", color = ReportMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp))
                report.change?.let { c ->
                    androidx.compose.material3.Text(
                        signed(c.overall),
                        color = changeColour(c.overall),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                    )
                }
            }
        }
    }
}
