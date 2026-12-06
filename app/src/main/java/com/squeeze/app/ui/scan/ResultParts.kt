package com.squeeze.app.ui.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.scan.PhotoIssue

private val HeroGradient = Brush.linearGradient(listOf(Color(0xFF2F8CFF), Color(0xFF0E4BD8), Color(0xFF081C45)))

/**
 * The answer, first and large: body fat as a ring, its category, the likely range, and the
 * photo beside it behind a veil until tapped. Tapping it again opens it full size.
 */
@Composable
internal fun ResultHero(
    estimate: BodyFatEstimate,
    category: String?,
    source: String,
    photo: android.graphics.Bitmap? = null,
) {
    val low = (estimate.percent - estimate.standardErrorPercent)
        .coerceAtLeast(estimate.floorPercent ?: 3.0)
        .coerceAtMost(estimate.percent)
    val high = estimate.percent + estimate.standardErrorPercent
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(estimate.percent) {
        sweep.animateTo(((estimate.percent - SCALE_MIN) / (SCALE_MAX - SCALE_MIN)).coerceIn(0.03, 1.0).toFloat(), tween(1200))
    }
    var shown by rememberSaveable { mutableStateOf(false) }
    val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 206.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(HeroGradient),
    ) {
        photo?.let { bmp ->
            val image = remember(bmp) { bmp.asImageBitmap() }
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(12.dp)
                    .height(182.dp)
                    .width(124.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0B1A3E))
                    .clickable { if (shown) viewer.open = bmp else shown = true },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    image,
                    contentDescription = com.squeeze.app.i18n.tr("Your photo"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().then(if (shown) Modifier else Modifier.blur(16.dp)),
                )
                if (!shown) {
                    Box(Modifier.fillMaxSize().background(Color(0xCC081226)), contentAlignment = Alignment.Center) {
                        Text("Tap to view", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }
        Column(Modifier.padding(end = if (photo != null) 136.dp else 0.dp).padding(18.dp)) {
            Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(108.dp)) {
                    val stroke = 10.dp.toPx()
                    val inset = stroke / 2
                    val arc = Size(size.width - stroke, size.height - stroke)
                    drawArc(Color.White.copy(alpha = 0.14f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                    drawArc(Color.White, -90f, 360f * sweep.value, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text(
                        "%.1f%%".format(estimate.percent),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text("body fat", color = Color(0xFFC9D6F0), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            category?.let {
                Text(
                    it,
                    color = Color(0xFF86EFAC),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0x2E4ADE80))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
            Text(
                "Likely between %.0f and %.0f%%".format(low, high),
                color = Color(0xFFC9D6F0),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(source, color = Color(0xFFC9D6F0).copy(alpha = 0.8f), fontSize = 11.sp)
        }
    }
}

/** The first tip for the next photo in one amber line; tap to see the rest. */
@Composable
internal fun TipLine(tips: List<String>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val dark = LocalIsDarkTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (dark) Color(0x1AF97316) else Color(0xFFFFF7ED))
            .border(1.dp, Color(0x40F97316), RoundedCornerShape(18.dp))
            .clickable(enabled = tips.size > 1, role = Role.Button) { open = !open }
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text("💡", fontSize = 16.sp)
            Text(
                tips.first(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (dark) Color(0xFFFDBA74) else Color(0xFF9A3412),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
            )
            if (tips.size > 1) androidx.compose.material3.Text(if (open) "−" else "+", fontWeight = FontWeight.ExtraBold, color = Color(0xFFF97316))
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                tips.drop(1).forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Areas this photo could not read, as quiet tags: they are what the next photo adds. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun NextPhotoTags(sites: List<String>) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            "Next photo:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = muted,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        sites.forEach { site ->
            Text(
                site,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, muted.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

/** Weight, a lab number and the look picker, folded into one row until wanted. */
@Composable
internal fun FineTune(summary: String?, openAtStart: Boolean, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(openAtStart) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(22.dp)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Fine tune", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (!open) summary?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 8.dp))
            }
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (open) "Hide" else "Show",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        }
    }
}

/** A dashed invitation to add the side view. */
@Composable
internal fun SidePhotoChip(onClick: () -> Unit) {
    val blue = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, blue.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text("📷", fontSize = 16.sp)
        Text(
            "Add a side photo for a sharper read",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = blue,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        androidx.compose.material3.Text("+", fontWeight = FontWeight.ExtraBold, color = blue)
    }
}

private const val SCALE_MIN = 3.0
private const val SCALE_MAX = 40.0

/** What about the photo left areas out, in one amber line, with how to fix it. */
@Composable
internal fun PhotoIssueBanner(issues: Set<PhotoIssue>) {
    if (issues.isEmpty()) return
    val dark = LocalIsDarkTheme.current
    val raised = PhotoIssue.ARM_RAISED in issues || PhotoIssue.ARM_ACROSS_BODY in issues
    val legs = PhotoIssue.LEGS_COVERED in issues
    val title = when {
        raised && legs -> "Arm flexed and loose trousers"
        raised -> if (PhotoIssue.ARM_RAISED in issues) "Arm raised or flexed" else "Arm in front of your body"
        else -> "Loose trousers"
    }
    val parts = buildList {
        if (raised) add("arms, chest")
        if (legs) add("legs")
    }.joinToString(" and ")
    val fix = when {
        raised && legs -> "Stand relaxed in shorts to score them."
        raised -> "Stand relaxed with arms slightly out to score them."
        else -> "Wear shorts to score them."
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (dark) Color(0xFF2A2110) else Color(0xFFFFFBF2))
            .border(1.dp, if (dark) Color(0xFF5C4515) else Color(0xFFF6DEB8), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                "${parts.replaceFirstChar { it.uppercase() }} were left out instead of guessed. $fix",
                style = MaterialTheme.typography.bodySmall,
                color = if (dark) Color(0xFFE8C98F) else Color(0xFF6B4A1A),
            )
        }
    }
}

/** The one next step when the photo held the read back. */
@Composable
internal fun RetakeCard(onRetake: () -> Unit) {
    val dark = LocalIsDarkTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (dark) Color(0xFF2A2110) else Color(0xFFFFFBF2))
            .border(1.dp, if (dark) Color(0xFF5C4515) else Color(0xFFF6DEB8), RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onRetake)
            .padding(16.dp),
    ) {
        Text("FOR A FULL READ", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = Color(0xFFB45309))
        Text("Retake relaxed, in shorts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
        Text(
            "Phone on a shelf with the timer, arms slightly out. Then every area gets a score and your focus is picked for you.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** A closed card that opens to show the long explanations, so the screen leads with answers. */
@Composable
internal fun ExpandableSection(title: String, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (open) "Hide" else "Show",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content()
            }
        }
    }
}


/** Shown when the photo plainly looks like the other sex from the one set at the start. */
@Composable
internal fun SexMismatchCard(looksLike: com.squeeze.core.model.Sex) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color(0x1AF97316))
            .border(1.dp, Color(0x66F97316), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color(0xFFF97316), modifier = Modifier.size(24.dp))
        Text(
            if (looksLike == com.squeeze.core.model.Sex.MALE) {
                "This photo looks like a man, and you set up the app as a woman."
            } else {
                "This photo looks like a woman, and you set up the app as a man."
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
    }
}

/** The reading on the population scale for this sex and age: Athletic to Above. */
@Composable
internal fun BandScale(percent: Double, sex: com.squeeze.core.model.Sex, age: Int) {
    val b = com.squeeze.core.bodycomp.ReferenceBands.bodyFatBounds(sex, age)
    val lo = b[0]
    val hi = b[3] + 9.0
    val dark = LocalIsDarkTheme.current
    val colors = listOf(Color(0xFF36A0FF), Color(0xFF34D399), Color(0xFFF5C55E), Color(0xFFF97316))
    val edges = listOf(lo, b[1], b[2], b[3], hi)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (dark) com.squeeze.app.ui.theme.Brand.DarkCard else com.squeeze.app.ui.theme.Brand.Card)
            .border(1.dp, if (dark) com.squeeze.app.ui.theme.Brand.DarkLine else com.squeeze.app.ui.theme.Brand.Line, RoundedCornerShape(20.dp))
            .padding(14.dp),
    ) {
        Text("WHERE YOU SIT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp).height(24.dp)) {
                Row(Modifier.fillMaxWidth().height(12.dp).align(Alignment.Center).clip(RoundedCornerShape(99.dp))) {
                    colors.forEachIndexed { i, c ->
                        Box(Modifier.weight(((edges[i + 1] - edges[i]) / (hi - lo)).toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(c))
                    }
                }
                val x = (((percent - lo) / (hi - lo)).coerceIn(0.0, 1.0) * maxWidth.value).dp
                Box(
                    Modifier.offset(x = (x - 2.dp).coerceAtLeast(0.dp)).width(4.dp).fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp)).background(if (dark) Color.White else Color(0xFF0B1B3F)),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("Athletic", "Fitness", "Average", "Above").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** A woman's readings, each with how much it counted in her number. */
@Composable
internal fun HowItReads(readings: List<Pair<String, BodyFatEstimate>>) {
    if (readings.size < 2) return
    val weights = readings.map { 1.0 / (it.second.standardErrorPercent * it.second.standardErrorPercent) }
    val total = weights.sum()
    val dark = LocalIsDarkTheme.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (dark) com.squeeze.app.ui.theme.Brand.DarkCard else com.squeeze.app.ui.theme.Brand.Card)
            .border(1.dp, if (dark) com.squeeze.app.ui.theme.Brand.DarkLine else com.squeeze.app.ui.theme.Brand.Line, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("HOW IT READS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
        readings.zip(weights).sortedByDescending { it.second }.forEach { (r, w) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.first, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))) {
                        Box(Modifier.fillMaxWidth((w / total).toFloat()).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF36A0FF), Color(0xFFF5C55E)))))
                    }
                }
                androidx.compose.material3.Text(
                    "%.1f%%".format(r.second.percent),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 14.dp),
                )
            }
        }
    }
}
