package com.squeeze.app.ui.measurement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.model.MeasurementInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Manual measurement entry.
 *
 * This is the path that does not depend on a camera, a model, or good lighting, and it is
 * the most accurate one available: a tape read carefully has better repeatability than any
 * photo method. The scan exists for convenience; this exists for precision.
 */
@Composable
fun AddMeasurementScreen(
    onSaved: () -> Unit,
    viewModel: AddMeasurementViewModel = hiltViewModel(),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val female by viewModel.female.collectAsStateWithLifecycle()
    val last by viewModel.last.collectAsStateWithLifecycle()

    LaunchedEffect(saved) { if (saved) onSaved() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GuidanceCard(female)

        Section("Weight", LineIcons.Scale) {
            NumberField(
                value = form.weightKg,
                onValueChange = { v -> viewModel.update { it.copy(weightKg = v) } },
                label = "Bodyweight (kg)",
                input = MeasurementInput.WEIGHT,
                last = last[MeasurementInput.WEIGHT],
            )
        }

        Section("Tape measurements", LineIcons.Ruler) {
            // Neck and waist come first because they are the two the body-fat equation
            // actually needs; the rest are tracked for their own sake.
            NumberField(form.neckCm, { v -> viewModel.update { it.copy(neckCm = v) } }, "Neck (cm)", MeasurementInput.NECK, last = last[MeasurementInput.NECK])
            NumberField(form.waistCm, { v -> viewModel.update { it.copy(waistCm = v) } }, if (female) "Waist, at the narrowest (cm)" else "Waist, at the navel (cm)", MeasurementInput.WAIST, last = last[MeasurementInput.WAIST])
            NumberField(form.hipCm, { v -> viewModel.update { it.copy(hipCm = v) } }, "Hip (cm)", MeasurementInput.HIP, last = last[MeasurementInput.HIP])
            NumberField(form.chestCm, { v -> viewModel.update { it.copy(chestCm = v) } }, "Chest (cm)", MeasurementInput.CHEST, last = last[MeasurementInput.CHEST])
            NumberField(form.thighCm, { v -> viewModel.update { it.copy(thighCm = v) } }, "Thigh (cm)", MeasurementInput.THIGH, last = last[MeasurementInput.THIGH])
            NumberField(form.armCm, { v -> viewModel.update { it.copy(armCm = v) } }, "Arm (cm)", MeasurementInput.ARM, last = last[MeasurementInput.ARM])
            NumberField(form.calfCm, { v -> viewModel.update { it.copy(calfCm = v) } }, "Calf (cm)", MeasurementInput.CALF, last = last[MeasurementInput.CALF])

            if (!form.fullTape(female)) {
                Text(
                    text = when {
                        !form.canEstimateBodyFat -> "Your waist gives a body fat figure. It is the one that matters most."
                        female -> "Add neck and hips for a closer body fat figure."
                        else -> "Add your neck for a closer body fat figure."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Section("Reference scan", LineIcons.Scan) {
            NumberField(
                value = form.referenceBodyFat,
                onValueChange = { v -> viewModel.update { it.copy(referenceBodyFat = v) } },
                label = "DEXA / BodPod body fat (%)",
                input = MeasurementInput.BODY_FAT,
                last = last[MeasurementInput.BODY_FAT],
            )
            Text(
                // The single highest-value thing a user can enter, so it gets an explanation
                // rather than sitting unlabelled at the bottom of a form.
                text = "One DEXA result tunes every future reading to your body.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Section("Note", LineIcons.Notebook) {
            OutlinedTextField(
                value = form.note,
                onValueChange = { v -> viewModel.update { it.copy(note = v) } },
                label = { Text("Optional") },
                singleLine = true,
                shape = SqueezeShape.Tile,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        PrimaryButton(text = "Save measurement", onClick = viewModel::save, enabled = form.canSave)
        if (!form.canSave) {
            Text(
                if (form.hasMistake) "Fix the number marked in red to save." else "Type at least one number to save.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GuidanceCard(female: Boolean) {
    BrandCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIcon(LineIcons.Sun, size = 48.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Measure the same way every time", style = MaterialTheme.typography.titleSmall)
                Text(
                    // Protocol advice beats algorithm advice here: consistency is the single
                    // biggest lever the user controls over whether their trend is readable.
                    text = if (female) {
                        "Morning, before breakfast. Waist at its narrowest, hips at their widest, neck just under the larynx. Snug, not tight."
                    } else {
                        "Morning, before breakfast. Waist at the navel, neck below the Adam's apple. Snug, not tight."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Section(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PremiumIcon(icon, size = 40.dp)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            content()
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    input: MeasurementInput,
    last: Pair<Double, Long>? = null,
) {
    val error = input.error(value)
    // A question, not a refusal: the value can still be saved.
    val ask = if (error == null) input.unlikeLast(value, last?.first, last?.second ?: 0L) else null
    OutlinedTextField(
        value = value,
        // Filtering here rather than validating on submit means the field cannot hold
        // something unparseable in the first place. A comma becomes a point: dropping it
        // turned 80,5 into 805.
        onValueChange = { text -> onValueChange(MeasurementInput.clean(text)) },
        label = { Text(label) },
        isError = error != null,
        supportingText = (error ?: ask)?.let { { Text(it, color = if (error != null) MaterialTheme.colorScheme.error else com.squeeze.app.ui.theme.Brand.Warning) } },
        singleLine = true,
        shape = SqueezeShape.Tile,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            imeAction = ImeAction.Next,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

