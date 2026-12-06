package com.squeeze.app.ui.composition

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.bodycomp.CompositionPanel
import com.squeeze.core.bodycomp.RecordHeadline
import com.squeeze.core.model.Profile
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Everything stored for one measurement, including the photograph it came from.
 *
 * A full-screen dialog rather than the small alert this replaced. The alert showed a date
 * and two of the seven circumferences, which made the chevron beside each history row a
 * promise the app did not keep — and it had nowhere to put an image.
 *
 * The photograph is decrypted on demand and only while this is open. It is never held in the
 * list, so scrolling history does not decrypt every image the user has ever taken.
 */
@Composable
fun MeasurementDetailDialog(
    entry: MeasurementEntity,
    profile: Profile?,
    loadPhoto: suspend (String) -> Bitmap?,
    panel: CompositionPanel?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    physiqueFor: suspend (MeasurementEntity) -> com.squeeze.core.scan.PhysiqueReport? = { null },
) {
    // The AI physique read saved with this scan, merged with this record's measurements.
    // When there is one it replaces the separate strengths and weak points: one verdict per
    // body part, not two lists that disagree about the same back.
    var physique by remember(entry.id) { mutableStateOf<com.squeeze.core.scan.PhysiqueReport?>(null) }
    LaunchedEffect(entry.id) { physique = physiqueFor(entry) }
    var photo by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    var photoLoading by remember(entry.id) { mutableStateOf(entry.photoId != null) }

    LaunchedEffect(entry.id) {
        entry.photoId?.let {
            photo = loadPhoto(it)
            photoLoading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = com.squeeze.app.i18n.tr("Close"))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = LocalDate.ofEpochDay(entry.epochDay)
                            .format(DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale())),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = sourceLabel(entry.source),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                // Deleting takes the scan and its photo: the first tap asks, the second deletes.
                var confirmDelete by remember(entry.id) { mutableStateOf(false) }
                if (confirmDelete) {
                    com.squeeze.app.ui.i18n.Text(
                        "Tap again to delete",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                IconButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = com.squeeze.app.i18n.tr("Delete this measurement"),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val bodyFat = panel?.composition?.firstOrNull { it.name == "Body fat" }
                HeroCard(
                    bodyFatPercent = bodyFat?.value,
                    band = bodyFat?.band?.label,
                    photo = photo,
                    photoLoading = photoLoading,
                )

                val tiles = listOfNotNull(
                    panel?.composition?.firstOrNull { it.name == "Fat-free mass" }?.let { "Lean mass" to it },
                    panel?.composition?.firstOrNull { it.name == "Fat mass" }?.let { "Fat mass" to it },
                    panel?.composition?.firstOrNull { it.name == "FFMI" }?.let { "FFMI" to it },
                )
                if (tiles.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tiles.forEach { (label, metric) -> StatTile(label, metric, Modifier.weight(1f)) }
                    }
                }

                physique?.let { report ->
                    if (report.strengths.isNotEmpty() || report.weaknesses.isNotEmpty()) {
                        BrandCard(Modifier.fillMaxWidth()) {
                            PartsRow("Strong", report.strengths.take(3).map { it.label }, Color(0xFF16A34A))
                            if (report.strengths.isNotEmpty() && report.weaknesses.isNotEmpty()) Spacer(Modifier.height(10.dp))
                            PartsRow("Focus", report.weaknesses.map { it.label }, Color(0xFFF97316))
                        }
                    }
                }

                if (entry.source.startsWith("PHOTO")) {
                    BrandCard(Modifier.fillMaxWidth()) {
                        Text(
                            text = if (entry.source == "PHOTO_FRONT_ONLY") {
                                "Next time, arms a hand's width from your sides, and add a side photo."
                            } else {
                                "Next time, arms a hand's width from your sides."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    // A tape's own numbers are exact, so they are shown.
                    DetailGroup(
                        title = "Circumferences",
                        rows = listOfNotNull(
                            entry.neckCm?.let { "Neck" to "%.1f cm".format(it) },
                            entry.chestCm?.let { "Chest" to "%.1f cm".format(it) },
                            entry.waistCm?.let { "Waist" to "%.1f cm".format(it) },
                            entry.hipCm?.let { "Hip" to "%.1f cm".format(it) },
                            entry.thighCm?.let { "Thigh" to "%.1f cm".format(it) },
                            entry.armCm?.let { "Arm" to "%.1f cm".format(it) },
                            entry.calfCm?.let { "Calf" to "%.1f cm".format(it) },
                        ),
                    )
                }
            }
        }
    }
}

/** Body fat on a ring, beside the scan's own photo, which opens blurred until tapped. */
@Composable
private fun HeroCard(bodyFatPercent: Double?, band: String?, photo: Bitmap?, photoLoading: Boolean) {
    var shown by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(230.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0F2A5C), Color(0xFF081226)))),
    ) {
        Column(Modifier.padding(18.dp).fillMaxHeight()) {
            Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                val sweep by animateFloatAsState(
                    targetValue = ((bodyFatPercent ?: 0.0) / 40.0).coerceIn(0.0, 1.0).toFloat(),
                    animationSpec = tween(1200),
                    label = "ring",
                )
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(Color.White.copy(alpha = 0.1f), 0f, 360f, false, style = stroke)
                    drawArc(Color(0xFF22C55E), -90f, 360f * sweep, false, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Absolute.Left) {
                        androidx.compose.material3.Text(
                            text = bodyFatPercent?.let { "%.1f".format(it) } ?: "--",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                        )
                        androidx.compose.material3.Text("%", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Text("body fat", style = MaterialTheme.typography.labelSmall, color = Color(0xFF93A3C4))
                }
            }
            Spacer(Modifier.weight(1f))
            band?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF86EFAC),
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF22C55E).copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()
        if (photo != null || photoLoading) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(12.dp)
                    .fillMaxHeight()
                    .width(140.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0B1A3E))
                    .clickable { shown = true; photo?.let { viewer.open = it } },
                contentAlignment = Alignment.Center,
            ) {
                photo?.let {
                    Image(
                        bitmap = it.asImageBitmap(),
                        contentDescription = com.squeeze.app.i18n.tr("The photograph this scan was measured from"),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().then(if (shown) Modifier else Modifier.blur(18.dp)),
                    )
                }
                if (photoLoading) CircularProgressIndicator(color = Color.White)
                if (photo != null && !shown) {
                    // Blur needs Android 12; the veil keeps the photo private on every phone.
                    Box(Modifier.fillMaxSize().background(Color(0xCC081226)), contentAlignment = Alignment.Center) {
                        Text("Tap to view", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, metric: com.squeeze.core.bodycomp.Metric, modifier: Modifier) {
    val muted = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted
    BrandCard(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = muted)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Absolute.Left, modifier = Modifier.padding(top = 4.dp)) {
            androidx.compose.material3.Text(
                text = RecordHeadline.format(metric.value, ""),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (metric.unit.isNotEmpty()) {
                Text(" " + metric.unit, style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}

@Composable
private fun PartsRow(title: String, parts: List<String>, accent: Color) {
    if (parts.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = accent,
            modifier = Modifier.width(64.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            parts.forEach { part ->
                Text(
                    part,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

/**
 * One labelled block.
 *
 * A group with nothing in it is dropped rather than shown empty, unless [emptyNote] gives a
 * reason worth stating — an entry with no circumferences is unusual enough to explain.
 */
@Composable
private fun DetailGroup(
    title: String,
    rows: List<Pair<String, String>>,
    emptyNote: String? = null,
) {
    if (rows.isEmpty() && emptyNote == null) return

    val muted = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted

    BrandCard(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = muted,
        )

        if (rows.isEmpty()) {
            Text(
                text = emptyNote.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(top = 10.dp),
            )
            return@BrandCard
        }

        rows.forEachIndexed { index, (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (index == 0) 12.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "PHOTO" -> "Photo scan"
    "PHOTO_FRONT_ONLY" -> "Photo scan, front only"
    // Without this it fell through to "Tape measurement", which is the one label it must
    // never carry: its scale was inferred rather than measured.
    "PHOTO_TRUNK_SCALED" -> "Photo scan, trunk framing"
    "REFERENCE_SCAN" -> "Reference scan"
    "BIA_SCALE" -> "Bioimpedance scale"
    else -> "Tape measurement"
}
