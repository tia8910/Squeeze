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

/**
 * The answer, first and large, laid out like the Body home hero: an eyebrow, the thin number,
 * the band, the ruler and the likely range, with the photo beside it hidden until tapped.
 * Tapping it again opens it full size.
 */
@Composable
internal fun ResultHero(
    estimate: BodyFatEstimate,
    category: String?,
    source: String,
    photo: android.graphics.Bitmap? = null,
    female: Boolean = false,
) {
    val ink = com.squeeze.app.ui.components.Ink
    val low = (estimate.percent - estimate.standardErrorPercent)
        .coerceAtLeast(estimate.floorPercent ?: 3.0)
        .coerceAtMost(estimate.percent)
    val high = estimate.percent + estimate.standardErrorPercent
    Column(Modifier.fillMaxWidth()) {
        com.squeeze.app.ui.components.Eyebrow("Body fat today")
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                com.squeeze.app.ui.components.ThinNumber("%.1f".format(estimate.percent), "%", size = 88.dp)
                category?.let { com.squeeze.app.ui.components.BandChip(it, Modifier.padding(top = 6.dp)) }
            }
            photo?.let { PhotoVeil(it, Modifier.padding(start = 12.dp).height(150.dp).width(104.dp)) }
        }
        com.squeeze.app.ui.components.BodyFatRuler(estimate.percent, female, Modifier.padding(top = 16.dp))
        Text(
            "Likely between %.0f and %.0f%%".format(low, high),
            color = ink.sub,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(source, color = ink.mute, fontSize = 12.sp)
        com.squeeze.app.ui.components.Hairline(Modifier.padding(top = 14.dp))
    }
}

/**
 * A body photo hidden until tapped, then opened full size on a second tap.
 *
 * Below Android 12 a blur does nothing, so there the photo is not drawn at all until the tap:
 * an opaque card with the words stands in for it.
 */
@Composable
fun PhotoVeil(photo: android.graphics.Bitmap, modifier: Modifier = Modifier) {
    var shown by rememberSaveable { mutableStateOf(false) }
    val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()
    val blurWorks = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0B1A3E))
            .clickable(onClickLabel = com.squeeze.app.i18n.tr("Tap to view")) { if (shown) viewer.open = photo else shown = true },
        contentAlignment = Alignment.Center,
    ) {
        if (shown || blurWorks) {
            val image = remember(photo) { photo.asImageBitmap() }
            Image(
                image,
                contentDescription = com.squeeze.app.i18n.tr("Your photo"),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (shown) Modifier else Modifier.blur(16.dp)),
            )
        }
        if (!shown) {
            Box(Modifier.fillMaxSize().background(Color(0xCC081226)), contentAlignment = Alignment.Center) {
                Text("Tap to view", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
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
            Icon(com.squeeze.app.ui.components.LineIcons.Bulb, contentDescription = null, tint = com.squeeze.app.ui.components.Ink.accent, modifier = Modifier.size(18.dp))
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
        Icon(com.squeeze.app.ui.components.LineIcons.Camera, contentDescription = null, tint = blue, modifier = Modifier.size(18.dp))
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
                "This photo doesn't match the sex in your profile. Check it in You."
            } else {
                "This photo doesn't match the sex in your profile. Check it in You."
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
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
        com.squeeze.app.ui.components.Eyebrow("How it reads")
        readings.zip(weights).sortedByDescending { it.second }.forEach { (r, w) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.first, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))) {
                        Box(Modifier.fillMaxWidth((w / total).toFloat()).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF1768FF), Color(0xFF36A0FF)))))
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
