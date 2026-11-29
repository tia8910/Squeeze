package com.squeeze.app.ui.composition

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.bodycomp.CompositionPanel
import com.squeeze.app.data.toCircumferences
import com.squeeze.core.bodycomp.BodyFindings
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
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted

    var photo by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    var photoLoading by remember(entry.id) { mutableStateOf(entry.photoId != null) }

    LaunchedEffect(entry.id) {
        entry.photoId?.let {
            photo = loadPhoto(it)
            photoLoading = false
        }
    }

    val figures = remember(entry.id, panel) { RecordHeadline.from(panel, entry.weightKg) }

    val bodyFatPercent = panel?.composition?.firstOrNull { it.name == "Body fat" }?.value

    // What this record is good and bad at, read off the figures already in the panel. Derived
    // here rather than in the view model because it is a pure function of the panel — nothing
    // to load, and nothing worth keeping once the dialog closes.
    val findings = remember(entry.id, panel, profile?.sex) {
        profile?.let { BodyFindings.from(panel, it.sex, entry.toCircumferences()) }.orEmpty()
    }

    val reference = rememberReferencePhysique(bodyFatPercent, profile?.sex)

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
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = com.squeeze.app.i18n.tr("Close"))
                }
                Text(
                    text = LocalDate.ofEpochDay(entry.epochDay)
                        .format(DateTimeFormatter.ofPattern("d MMMM yyyy", com.squeeze.app.i18n.Translator.formatLocale())),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDelete) {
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
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The record's own numbers, over the body they describe. First, because it
                // is the one thing on this screen a user can check against themselves: if
                // the figure is not their shape, the scan is wrong, and no amount of detail
                // below would have told them that.
                RecordSummary(
                    figures = figures,
                    findings = if (physique != null) emptyList() else findings,
                    reference = reference,
                )
                physique?.let { report ->
                    com.squeeze.app.ui.scan.PhysiqueCard(
                        report = report,
                        measured = findings.filterNot { it.part },
                    )
                }

                when {
                    photoLoading -> Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (dark) Brand.DarkSunken else Brand.Sunken),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }

                    photo != null -> Image(
                        bitmap = photo!!.asImageBitmap(),
                        contentDescription = com.squeeze.app.i18n.tr("The photograph this scan was measured from"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (dark) Brand.DarkSunken else Brand.Sunken),
                    )

                    entry.photoId != null -> Text(
                        text = "The photograph for this scan could not be opened.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }

                DetailGroup(
                    title = "Source",
                    rows = listOfNotNull(
                        "Method" to sourceLabel(entry.source),
                        entry.note?.let { "Note" to it },
                        if (entry.photoId != null) {
                            "Photograph" to "Stored, encrypted on this device"
                        } else {
                            null
                        },
                    ),
                )

                // Girths a photo estimated are not shown as figures: an arm resting against
                // the body reads as waist, and a centimetre number looks more certain than it
                // is. Only a tape's own numbers are printed.
                if (!entry.source.startsWith("PHOTO")) DetailGroup(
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
                    emptyNote = "No circumferences recorded for this entry.",
                )

                DetailGroup(
                    title = "Skinfolds",
                    rows = listOfNotNull(
                        entry.chestMm?.let { "Chest" to "%.1f mm".format(it) },
                        entry.abdomenMm?.let { "Abdomen" to "%.1f mm".format(it) },
                        entry.thighMm?.let { "Thigh" to "%.1f mm".format(it) },
                        entry.tricepsMm?.let { "Triceps" to "%.1f mm".format(it) },
                        entry.suprailiacMm?.let { "Suprailiac" to "%.1f mm".format(it) },
                    ),
                )

                DetailGroup(
                    title = "Other",
                    rows = listOfNotNull(
                        entry.weightKg?.let { "Weight" to "%.1f kg".format(it) },
                        entry.referenceBodyFatPercent?.let {
                            "Reference scan" to "%.1f%%".format(it)
                        },
                    ),
                )

                // Below the stored values, not above them. Everything here is derived from
                // the numbers printed above, and a reader who wants to check a figure should
                // meet its inputs first.
                panel?.let {
                    Text(
                        text = "Full analysis",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        text = "Worked out from this entry alone, so it says what this " +
                            "session said rather than what the trend believes today.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                    AnalysisBody(it)
                }

                Spacer(Modifier.height(4.dp))

                SecondaryButton(
                    text = "Close",
                    onClick = onDismiss,
                    leading = {
                        Icon(Icons.Default.Close, contentDescription = null, Modifier.size(18.dp))
                    },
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
