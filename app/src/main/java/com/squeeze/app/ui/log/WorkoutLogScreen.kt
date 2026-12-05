package com.squeeze.app.ui.log

import com.squeeze.core.text.latinDigits

import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.workout.Intensity
import com.squeeze.core.workout.Sport

/** Log any workout: strength set by set, or any other sport as a session. */
@Composable
fun WorkoutLogScreen(
    onScanMachine: () -> Unit,
    onDone: () -> Unit,
    onProgress: (() -> Unit)? = null,
    viewModel: WorkoutLogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val seconds = rememberSessionSeconds()
    // Minutes from the session clock once it has run a while; the plan's minutes when the
    // workout is logged afterwards.
    val minutes = if (seconds >= 300) seconds / 60 else state.minutes
    val showFinish = state.strength && state.message == null

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = if (showFinish) 96.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.strength, onClick = { viewModel.setStrength(true) }, label = { Text("Strength, sets & reps") })
            FilterChip(selected = !state.strength, onClick = { viewModel.setStrength(false) }, label = { Text("Any other sport") })
        }

        state.message?.let { message ->
            // The workout, summarised against last time, before leaving the screen.
            state.summary?.let { com.squeeze.app.ui.progress.WorkoutSummaryCard(it) }
            com.squeeze.app.ui.components.BrandCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    com.squeeze.app.ui.components.PrimaryButton("Done", onDone)
                    onProgress?.let { TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("See all my progress"); com.squeeze.app.ui.components.Chevron() } }
                }
            }
        }

        if (state.strength) StrengthLog(state, viewModel, onScanMachine, seconds) else SportLog(state, viewModel)

        if (state.recent.isNotEmpty()) {
            Text("Last two weeks", style = MaterialTheme.typography.titleSmall)
            state.recent.forEach { session ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${java.time.LocalDate.ofEpochDay(session.epochDay)} · ${session.title} · " +
                            "${session.minutes} min · ${session.netKcal} kcal",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.deleteSession(session) }) { Text("Delete") }
                }
            }
        }
    }
    if (showFinish) {
        val kcal = com.squeeze.core.workout.ActivityCalories.netKcal(Sport.STRENGTH, Intensity.MODERATE, minutes, state.weightKg)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)))
                .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 14.dp),
        ) {
            val ready = state.todaysSets.isNotEmpty()
            Text(
                com.squeeze.app.i18n.tr("Finish workout · ~{0} kcal").replace("{0}", "⁦$kcal⁩"),
                color = if (ready) androidx.compose.ui.graphics.Color(0xFF1A1408) else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .background(
                        if (ready) {
                            androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFFF5C55E), androidx.compose.ui.graphics.Color(0xFFE0A93A)))
                        } else {
                            androidx.compose.ui.graphics.Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant))
                        },
                    )
                    .clickable(enabled = ready) {
                        viewModel.setMinutes(minutes)
                        viewModel.finishStrength()
                    }
                    .padding(vertical = 16.dp),
            )
        }
    }
    }
}

@Composable
private fun StrengthLog(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel, onScanMachine: () -> Unit, seconds: Int) {
    val lighter = com.squeeze.app.ui.composition.ReadinessStore.lighter(androidx.compose.ui.platform.LocalContext.current)
    fun planned(e: ExerciseEntry) = if (lighter) (e.prescription.sets - 1).coerceAtLeast(1) else e.prescription.sets
    val setsPlanned = state.exercises.sumOf { planned(it) }
    val kcal = com.squeeze.core.workout.ActivityCalories.netKcal(Sport.STRENGTH, Intensity.MODERATE, (seconds / 60).coerceAtLeast(1), state.weightKg)
    SessionHero(state.title, seconds, if (seconds >= 60) kcal else 0, state.todaysSets.size, setsPlanned)
    if (lighter) Text("Recovery day: one set lighter", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

    // The rest ring after each set, timed by the exercise just logged.
    val lastLogged = state.todaysSets.lastOrNull()
    val restFor = state.exercises.firstOrNull { it.name == lastLogged?.exerciseName }?.prescription?.restSeconds ?: 90
    val (restLeft, skipRest) = rememberRest(state.todaysSets.size, if (lastLogged == null) 0 else restFor)
    if (lastLogged != null && restLeft > 0) RestRing(restFor, restLeft, skipRest)

    // One exercise open at a time: the first with sets still to do, unless the user opened another.
    val firstOpen = state.exercises.indexOfFirst { e -> state.todaysSets.count { it.exerciseName == e.name } < planned(e) }
    var chosen by remember { mutableStateOf<Int?>(null) }
    // After each logged set the card that still has work opens again.
    androidx.compose.runtime.LaunchedEffect(state.todaysSets.size) { chosen = null }
    val open = chosen ?: firstOpen
    state.exercises.forEachIndexed { i, exercise ->
        ExerciseAccordion(
            index = i,
            exercise = exercise,
            todays = state.todaysSets.filter { it.exerciseName == exercise.name },
            open = open == i,
            lighter = lighter,
            onToggle = { chosen = if (open == i) -1 else i },
            onLog = { kg, reps, rir -> viewModel.logSet(exercise, kg, reps, rir) },
            onDelete = viewModel::deleteSet,
        )
    }

    // Folded away once the session has exercises: the list is long, and mid-workout the
    // sets are what matter.
    var adding by remember { mutableStateOf(false) }
    val showAdd = adding || state.exercises.isEmpty()
    TextButton(onClick = { adding = !adding }, modifier = Modifier.fillMaxWidth()) {
        Text(if (showAdd && state.exercises.isNotEmpty()) "Hide exercise list" else "+ Add an exercise")
    }
    if (showAdd) AddExercise(state, viewModel, onScanMachine)

}

@Composable
private fun AddExercise(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel, onScanMachine: () -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Suggestions fit the session: bodyweight moves on a calisthenics day, gym lifts otherwise.
        val names = if (state.title.startsWith("Calisthenics")) {
            com.squeeze.core.workout.Calisthenics.tracks.values.flatten().map { it.name }.distinct()
        } else {
            ExerciseLibrary.ALL.map { it.name }
        }
        names.filter { n -> state.exercises.none { it.name == n } }.forEach { name ->
            com.squeeze.app.ui.components.FilterChip(selected = false, onClick = { viewModel.addExercise(name) }, label = { Text(name) })
        }
    }
    var custom by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = custom,
            onValueChange = { custom = it },
            label = { Text("Other exercise") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        Button(onClick = { if (custom.isNotBlank()) viewModel.addExercise(custom.trim()); custom = "" }) { Text("Add") }
    }
    com.squeeze.app.ui.components.SecondaryButton("Not sure what a machine is? Scan it", onScanMachine)
}

@Composable
private fun ExerciseCard(exercise: ExerciseEntry, state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    com.squeeze.app.ui.components.BrandCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                exercise.name + if (exercise.weakPoint) "  ★ priority" else "",
                style = MaterialTheme.typography.titleSmall,
            )
            // A tired morning makes today one set lighter per exercise.
            val lighter = com.squeeze.app.ui.composition.ReadinessStore.lighter(androidx.compose.ui.platform.LocalContext.current)
            if (lighter) {
                Text("Recovery day: one set lighter", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            com.squeeze.app.ui.progress.SetLogger(
                exercise = exercise.name,
                prescription = if (lighter) exercise.prescription.copy(sets = (exercise.prescription.sets - 1).coerceAtLeast(1)) else exercise.prescription,
                suggestion = exercise.suggestion,
                lastSets = exercise.lastSets,
                todaysSets = state.todaysSets.filter { it.exerciseName == exercise.name },
                compound = exercise.compound,
                lowerBody = exercise.lowerBody,
                onLog = { kg, reps, rir -> viewModel.logSet(exercise, kg, reps, rir) },
                onDelete = viewModel::deleteSet,
            )
        }
    }
}

@Composable
private fun SportLog(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    Text("Sport", style = MaterialTheme.typography.titleSmall)
    Sport.entries.filter { it != Sport.STRENGTH }.chunked(4).forEach { row ->
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { sport ->
                FilterChip(selected = state.sport == sport, onClick = { viewModel.setSport(sport) }, label = { Text(sport.label) })
            }
        }
    }
    var minutes by remember(state.minutes) { mutableStateOf(state.minutes.toString()) }
    NumberField("Duration (min)", minutes) { v -> minutes = v; v.latinDigits().toIntOrNull()?.let(viewModel::setMinutes) }
    Text("Intensity", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Intensity.entries.forEach { i ->
            FilterChip(selected = state.intensity == i, onClick = { viewModel.setIntensity(i) }, label = { Text(i.label) })
        }
    }
    if (state.sport.hasDistance) {
        var distance by remember { mutableStateOf(state.distanceKm?.toString() ?: "") }
        NumberField("Distance (km, optional)", distance) { v ->
            distance = v
            viewModel.setDistance(v.replace(',', '.').latinDigits().toDoubleOrNull())
        }
    }
    Text(
        "About ${state.estimatedKcal} kcal above rest at ${fmt(state.weightKg)} kg.",
        style = MaterialTheme.typography.bodyMedium,
    )
    com.squeeze.app.ui.components.PrimaryButton("Save session", viewModel::saveSport)
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

private fun fmt(kg: Double) = if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(kg)
