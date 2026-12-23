package com.squeeze.app.ui.settings

import com.squeeze.core.text.latinDigits

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.model.Goal
import java.time.LocalDate

/** Preset horizons, in weeks. */
internal val HORIZONS = listOf(8, 12, 16, 24)

/**
 * The goals the app can actually judge, and what each one needs to be judged against.
 *
 * A goal is only useful here if the app can tell the user whether it is working, and that
 * takes a target it can measure the distance to. So each option below names the fields it
 * requires rather than offering every field to everyone: someone building muscle has no
 * reason to type a body fat figure, and asking for one produces a number they invented and
 * the app then reports on.
 *
 * Recomposition is the case that motivated all of this. It cannot be stated as one number in
 * either direction — the whole point is holding weight while the percentage falls, or holding
 * the percentage while weight rises — so it is the one goal that needs both fields, and the
 * old body-fat-only form could not express it at all.
 */
enum class GoalOption(
    val goal: Goal,
    val label: String,
    val blurb: String,
    val wantsBodyFat: Boolean,
    val wantsWeight: Boolean,
) {
    LOSE_FAT(
        Goal.CUT,
        "Lose fat",
        "Lose fat, keep your muscle.",
        wantsBodyFat = true,
        wantsWeight = false,
    ),
    BUILD_MUSCLE(
        Goal.HYPERTROPHY,
        "Build muscle",
        "Add size and strength.",
        wantsBodyFat = false,
        wantsWeight = true,
    ),
    RECOMP(
        Goal.RECOMP,
        "Recomposition",
        "Same weight, less fat, more muscle.",
        wantsBodyFat = true,
        wantsWeight = true,
    ),
    REACH_WEIGHT(
        Goal.MAKE_WEIGHT,
        "Reach a weight",
        "A target weight by a date.",
        wantsBodyFat = false,
        wantsWeight = true,
    ),
    ;

    companion object {
        val DEFAULT = LOSE_FAT

        fun of(goal: Goal): GoalOption = entries.firstOrNull { it.goal == goal } ?: LOSE_FAT
    }
}

/**
 * The user's target and its deadline.
 *
 * Both are collected together and neither is optional once the section is used, because
 * separately they are useless. A target with no date cannot be behind schedule, so the app
 * can never tell the user anything about it; a date with no target is a deadline for
 * nothing. Together they produce a required rate, which is the only thing the measured rate
 * can honestly be compared against.
 *
 * The horizon is offered as presets rather than a date picker. Nobody's real goal is "17
 * September"; it is "before the summer" or "in three months", and a picker turns a choice
 * of pace into a calendar puzzle. The resulting date is shown so the abstraction stays
 * visible.
 */
@Composable
fun GoalSection(
    goal: Goal,
    targetBodyFatPercent: Double?,
    targetWeightKg: Double?,
    targetEpochDay: Long?,
    onGoalChange: (Goal, Double?, Double?, Long?) -> Unit,
    modifier: Modifier = Modifier,
    teen: Boolean = false,
    /** The lowest body fat, and the lightest healthy weight for the height, that may be aimed for. */
    lowestFat: Int = 8,
    lightestKg: Double? = null,
) {
    val muted = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted
    val today = LocalDate.now()

    // The teen program offers growth or maintenance only, with no body fat or weight loss target.
    val offered = if (teen) TeenUi.options else GoalOption.entries
    var option by remember(goal, teen) { mutableStateOf(GoalOption.of(goal).let { if (teen) TeenUi.safe(it) else it }) }
    // Both targets for every adult goal, the same as onboarding asks them. A teen gets neither
    // a body fat target nor a weight to lose.
    val askFat = !teen
    val askWeight = !teen
    var fatText by remember(targetBodyFatPercent) {
        mutableStateOf(targetBodyFatPercent?.let { com.squeeze.core.model.MeasurementInput.show(it) } ?: "")
    }
    var weightText by remember(targetWeightKg) {
        mutableStateOf(targetWeightKg?.let { com.squeeze.core.model.MeasurementInput.show(it) } ?: "")
    }
    var weeks by remember(targetEpochDay) {
        mutableStateOf(
            targetEpochDay
                ?.let { ((it - today.toEpochDay()) / 7.0).toInt() }
                ?.takeIf { it > 0 }
                ?: 12,
        )
    }
    // Null until a length is picked: saving another change keeps the date that was already set.
    var picked by remember(targetEpochDay) { mutableStateOf<Int?>(null) }
    var justSaved by remember { mutableStateOf(false) }

    val fat = fatText.trim().replace(',', '.').latinDigits().toDoubleOrNull()
    val weight = weightText.trim().replace(',', '.').latinDigits().toDoubleOrNull()
    val fatValid = fat != null && fat in lowestFat.toDouble()..60.0
    val lightest = kotlin.math.ceil(lightestKg ?: 30.0).toInt().coerceAtLeast(30)
    val weightValid = weight != null && weight in lightest.toDouble()..300.0

    // At least one target, and nothing typed that cannot be read. A teen has no targets to
    // give: the choice of goal alone is saved.
    val valid = teen || (
        ((askFat && fatValid) || (askWeight && weightValid)) &&
            (fatText.isBlank() || fatValid) && (weightText.isBlank() || weightValid)
        )
    val deadline = targetEpochDay?.takeIf { picked == null && it > today.toEpochDay() }?.let(LocalDate::ofEpochDay) ?: today.plusWeeks(weeks.toLong())
    val hasGoal = targetBodyFatPercent != null || targetWeightKg != null

    BrandCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Target, size = 44.dp)
            Text("Your goal", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
        }

        Text(
            text = if (teen) {
                "Teen program: skill, strength and good habits first. Pick what to build."
            } else {
                "Set a target and a date to track your pace."
            },
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
        )

        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            offered.forEach { candidate ->
                FilterChip(
                    selected = option == candidate,
                    onClick = { justSaved = false; option = candidate },
                    label = { Text(candidate.label) },
                )
            }
        }

        Text(
            text = if (teen && option == GoalOption.RECOMP) "Eat what you burn and get stronger." else option.blurb,
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
        )

        if (askFat) {
            OutlinedTextField(
                value = fatText,
                onValueChange = { justSaved = false; fatText = it.take(4) },
                label = { Text("Target body fat (%)") },
                isError = fatText.isNotBlank() && !fatValid,
                supportingText = if (fatText.isNotBlank() && !fatValid) {
                    { Text("Enter a percentage between $lowestFat and 60.") }
                } else {
                    null
                },
                singleLine = true,
                shape = com.squeeze.app.ui.components.SqueezeShape.Tile,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        if (askWeight) {
            OutlinedTextField(
                value = weightText,
                onValueChange = { justSaved = false; weightText = it.take(5) },
                label = { Text("Target weight (kg)") },
                isError = weightText.isNotBlank() && !weightValid,
                supportingText = if (weightText.isNotBlank() && !weightValid) {
                    { Text(if (lightest > 30) "The lightest healthy weight for your height is $lightest kg." else "Enter a weight between 30 and 300 kg.") }
                } else {
                    null
                },
                singleLine = true,
                shape = com.squeeze.app.ui.components.SqueezeShape.Tile,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }

        // No date for a teen: there is no target to reach by one.
        if (!teen) {
        Text(
            text = "By when",
            style = MaterialTheme.typography.labelLarge,
            color = muted,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HORIZONS.forEach { horizon ->
                FilterChip(
                    selected = weeks == horizon,
                    onClick = { justSaved = false; weeks = horizon; picked = horizon },
                    label = { Text("${horizon}w") },
                )
            }
        }

        Text(
            text = "That is ${deadline.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", com.squeeze.app.i18n.Translator.formatLocale()))}.",
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.padding(top = 8.dp),
        )
        }

        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PrimaryButton(
                text = if (justSaved) "Saved" else "Save goal",
                onClick = {
                    if (valid) {
                        onGoalChange(
                            option.goal,
                            fat.takeIf { askFat && fatValid },
                            weight.takeIf { askWeight && weightValid },
                            deadline.toEpochDay().takeIf { !teen },
                        )
                        justSaved = true
                    }
                },
                enabled = valid,
            )

            if (hasGoal) {
                TextButton(onClick = { justSaved = false; onGoalChange(option.goal, null, null, null) }) {
                    Text("Remove goal")
                }
            }
        }
    }
}
