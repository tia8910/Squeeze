package com.squeeze.app.ui.log

import com.squeeze.app.ui.components.SqueezeShape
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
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
    // Hidden from the tap on Finish: a second tap cannot log the session twice.
    val showFinish = state.strength && state.message == null && !state.finishing
    val scroll = rememberScrollState()
    // The summary renders at the top of the log: brought into view once the workout is saved.
    LaunchedEffect(state.message) { if (state.message != null) scroll.animateScrollTo(0) }

    // The celebration plays when a workout is saved here and now, not when a saved log reopens.
    var celebrate by remember { mutableStateOf(false) }
    var hadMessage by remember { mutableStateOf(state.message != null) }
    LaunchedEffect(state.message) {
        val has = state.message != null
        if (has && !hadMessage) celebrate = true
        hadMessage = has
    }

    // Back from the machine scan, its exercise joins this session.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onResume()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp)
            .padding(bottom = if (showFinish) 96.dp else 0.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.strength, onClick = { viewModel.setStrength(true) }, label = { Text("Strength, sets and reps") })
            FilterChip(selected = !state.strength, onClick = { viewModel.setStrength(false) }, label = { Text("Any other sport") })
        }

        state.message?.let { message ->
            // The workout, summarised against last time, before leaving the screen.
            state.summary?.let { com.squeeze.app.ui.progress.WorkoutSummaryCard(it, kcal = state.kcal, next = state.nextTargets) }
            com.squeeze.app.ui.components.BrandCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    com.squeeze.app.ui.components.PrimaryButton("Done", onDone)
                    onProgress?.let { TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("See all my progress"); com.squeeze.app.ui.components.Chevron() } }
                }
            }
        }

        if (state.strength) StrengthLog(state, viewModel, onScanMachine) else SportLog(state, viewModel)

        if (state.recent.isNotEmpty()) {
            Text("Last two weeks", style = MaterialTheme.typography.titleSmall)
            // Delete is one tap, with Undo in the notice that follows.
            val notice = com.squeeze.app.ui.components.LocalNotice.current
            val haptics = com.squeeze.app.ui.components.rememberHaptics()
            val dateFormat = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale()) }
            state.recent.forEach { session ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${java.time.LocalDate.ofEpochDay(session.epochDay).format(dateFormat)} · ${session.title} · " +
                            "${session.minutes} min · ${session.netKcal} kcal",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            haptics.reject()
                            viewModel.deleteSession(session)
                            notice.show("Session deleted", "Undo", onAction = { viewModel.restoreSession(session) })
                        },
                    ) {
                        Text("Delete")
                    }
                }
            }
        }
    }
    if (showFinish) FinishBar(state, viewModel, Modifier.align(Alignment.BottomCenter))
    WorkoutFinishedOverlay(visible = celebrate, onDismiss = { celebrate = false })
    }
}

/** The finish bar: the only part of the screen, with the hero's clock, that ticks each second. */
@Composable
private fun FinishBar(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel, modifier: Modifier) {
    val seconds = rememberSessionSeconds(viewModel.sessionStartedAt)
    // The same minutes Finish will save: from the sets logged here, capped. Read each second.
    val minutes = remember(seconds, state.todaysSets.size, state.minutes) { viewModel.finishMinutes() }
    val kcal = com.squeeze.core.workout.ActivityCalories.netKcal(Sport.STRENGTH, Intensity.MODERATE, minutes, state.weightKg)
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    Column(
        modifier.fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)))
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 14.dp),
    ) {
        // Live only for sets a Finish has not saved yet: a reopened log cannot save them twice.
        val ready = state.unsavedSets > 0
        Text(
            com.squeeze.app.i18n.tr("Finish workout · ~{0} kcal").replace("{0}", "⁦$kcal⁩"),
            color = if (ready) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(com.squeeze.app.ui.components.SqueezeShape.Panel)
                .background(
                    if (ready) {
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(com.squeeze.app.ui.theme.Brand.Blue, com.squeeze.app.ui.theme.Brand.BlueDeep))
                    } else {
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.surfaceVariant))
                    },
                )
                .clickable(enabled = ready, role = androidx.compose.ui.semantics.Role.Button) { haptics.confirm(); viewModel.finishStrength() }
                .padding(vertical = 16.dp),
        )
    }
}

@Composable
private fun StrengthLog(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel, onScanMachine: () -> Unit) {
    // A tired morning is already in each prescription: one set fewer, lighter, one more in the tank.
    fun planned(e: ExerciseEntry) = e.prescription.sets
    val setsPlanned = state.exercises.sumOf { planned(it) }
    SessionHero(state.title, viewModel.sessionStartedAt, state.weightKg, state.todaysSets.size, setsPlanned)
    if (state.plan.isNotEmpty()) PlanPicker(state, viewModel)
    if (state.lighter) Text("Recovery day: one set fewer, a lighter load", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

    // The rest ring after a set logged in this session, timed by its exercise.
    val restSet = state.restSetId?.let { id -> state.todaysSets.firstOrNull { it.id == id } }
    // What comes after the rest: the first exercise with sets still to do, and which set.
    val upNext = state.exercises.firstOrNull { e -> state.todaysSets.count { it.exerciseName == e.name } < e.prescription.sets }
    if (restSet != null && upNext == null && state.exercises.isNotEmpty() && state.unsavedSets > 0) {
        // The last planned set is done: no rest to count and no call for a next set.
        Text(
            "That's the plan done. Tap Finish.",
            style = MaterialTheme.typography.titleSmall,
            color = com.squeeze.app.ui.components.Ink.accent,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        )
    } else if (restSet != null && upNext != null) {
        val restFor = state.exercises.firstOrNull { it.name == restSet.exerciseName }?.prescription?.restSeconds ?: 90
        val next = "${upNext.name}, " + com.squeeze.app.i18n.tr("set {0}").replace("{0}", "${state.todaysSets.count { it.exerciseName == upNext.name } + 1}")
        androidx.compose.runtime.key(restSet.id) {
            RestTimer(restFor, state.restStartedAt, next, viewModel::skipRest, viewModel::restOver, viewModel::restTen)
        }
    }

    // One exercise open at a time: the first with sets still to do, unless the user opened another.
    val firstOpen = state.exercises.indexOfFirst { e -> state.todaysSets.count { it.exerciseName == e.name } < planned(e) }
    var chosen by remember { mutableStateOf<Int?>(null) }
    // After each logged set the card that still has work opens again.
    androidx.compose.runtime.LaunchedEffect(state.todaysSets.size) { chosen = null }
    val open = chosen ?: firstOpen
    val notice = com.squeeze.app.ui.components.LocalNotice.current
    state.exercises.forEachIndexed { i, exercise ->
        ExerciseAccordion(
            index = i,
            exercise = exercise,
            todays = state.todaysSets.filter { it.exerciseName == exercise.name },
            open = open == i,
            teen = state.teen,
            onToggle = { chosen = if (open == i) -1 else i },
            onLog = { kg, reps, rir -> viewModel.logSet(exercise, kg, reps, rir) },
            onDelete = { set ->
                viewModel.deleteSet(set)
                notice.show("Set removed", "Undo", onAction = { viewModel.restoreSet(set) })
            },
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

/**
 * This week's strength sessions as a row to pick from, today's first: a session missed on its
 * day can be done on another, and the log fills with its exercises and sets.
 */
@Composable
private fun PlanPicker(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.squeeze.app.ui.components.Eyebrow("From your plan")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.plan.forEach { pick ->
                val on = pick.session.title == state.title
                val ink = if (on) androidx.compose.ui.graphics.Color.White else com.squeeze.app.ui.components.Ink.text
                Column(
                    Modifier
                        .clip(com.squeeze.app.ui.components.SqueezeShape.Tile)
                        .background(if (on) com.squeeze.app.ui.theme.Brand.Blue else com.squeeze.app.ui.components.Ink.chip)
                        .clickable(enabled = !on) { viewModel.startPlanned(pick.session) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        if (pick.today) "Today" else pick.day,
                        color = ink.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        pick.session.title.substringAfter(", "),
                        color = ink,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        "${pick.session.items.size} exercises · ${pick.session.minutes} min",
                        color = ink.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Adding an exercise: one box to search the library or type a new name, and a muscle filter,
 * instead of a long sideways list.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddExercise(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel, onScanMachine: () -> Unit) {
    val groups = listOf(
        "Chest" to setOf(MuscleGroup.CHEST),
        "Back" to setOf(MuscleGroup.BACK),
        "Legs" to setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES),
        "Shoulders" to setOf(MuscleGroup.SHOULDERS),
        "Arms" to setOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS),
        "Core" to setOf(MuscleGroup.ABS),
    )
    // Suggestions fit the session: bodyweight moves on a calisthenics day, gym lifts otherwise.
    val calisthenics = state.title.startsWith("Calisthenics")
    val pool: List<Pair<String, MuscleGroup?>> = if (calisthenics) {
        com.squeeze.core.workout.Calisthenics.tracks.values.flatten().map { it.name to null }.distinctBy { it.first }
    } else {
        ExerciseLibrary.ALL.map { it.name to it.primary }
    }
    var query by remember { mutableStateOf("") }
    var muscle by remember { mutableStateOf<String?>(null) }
    val wanted = groups.firstOrNull { it.first == muscle }?.second
    val shown = pool
        .filter { (name, _) -> state.exercises.none { it.name == name } }
        .filter { (_, g) -> wanted == null || g in wanted }
        .filter { (name, _) -> query.isBlank() || name.contains(query.trim(), ignoreCase = true) }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        label = { Text("Search or type an exercise") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!calisthenics) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = muscle == null, onClick = { muscle = null }, label = { Text("All") })
            groups.forEach { (label, _) ->
                FilterChip(selected = muscle == label, onClick = { muscle = if (muscle == label) null else label }, label = { Text(label) })
            }
        }
    }
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shown.forEach { (name, group) ->
            FilterChip(selected = false, onClick = { viewModel.addExercise(name, group); query = "" }, label = { Text(name) })
        }
    }
    val typed = query.trim()
    if (typed.isNotEmpty() && pool.none { it.first.equals(typed, ignoreCase = true) }) {
        Button(onClick = { viewModel.addExercise(typed); query = "" }, modifier = Modifier.fillMaxWidth()) {
            Text(com.squeeze.app.i18n.tr("Add {0}").replace("{0}", "\"$typed\""))
        }
    }
    com.squeeze.app.ui.components.SecondaryButton("Not sure about a machine? Scan it", onScanMachine)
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
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    com.squeeze.app.ui.components.PrimaryButton("Save session", { haptics.confirm(); viewModel.saveSport() }, enabled = !state.finishing && state.message == null)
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
