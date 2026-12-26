package com.squeeze.app.ui.log

import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.core.text.latinDigits

import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
        // With large text the second choice goes to its own line instead of a column of letters.
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        if (state.recent.isNotEmpty()) SessionHistory(state, viewModel)
    }
    if (showFinish) FinishBar(state, viewModel, Modifier.align(Alignment.BottomCenter))
    WorkoutFinishedOverlay(visible = celebrate, onDismiss = { celebrate = false })
    RecordOverlay(state.record, viewModel::recordSeen)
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
        // Saved already, with nothing new since: say so plainly rather than a faded button.
        val saved = !ready && state.todaysSets.isNotEmpty()
        Text(
            if (!ready && !saved) {
                // Greyed out with no reason reads as broken: say what it waits for.
                com.squeeze.app.i18n.tr("Log your first set to finish")
            } else if (saved) {
                com.squeeze.app.i18n.tr("Workout saved ✓ · log a set to add more")
            } else {
                com.squeeze.app.i18n.tr("Finish workout · ~{0} kcal").replace("{0}", "⁦$kcal⁩")
            },
            color = when {
                ready -> androidx.compose.ui.graphics.Color.White
                saved -> com.squeeze.app.ui.theme.Brand.Success
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().clip(com.squeeze.app.ui.components.SqueezeShape.Panel)
                .background(
                    if (ready) {
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(com.squeeze.app.ui.theme.Brand.Blue, com.squeeze.app.ui.theme.Brand.BlueDeep))
                    } else {
                        val c = if (saved) com.squeeze.app.ui.theme.Brand.Success.copy(alpha = 0.12f) else com.squeeze.app.ui.components.Ink.chip
                        androidx.compose.ui.graphics.Brush.linearGradient(listOf(c, c))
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
    // Each move as a step: filled when its sets are in.
    if (state.exercises.size > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            state.exercises.forEach { e ->
                val part = state.todaysSets.count { it.exerciseName == e.name }.toFloat() / planned(e).coerceAtLeast(1)
                Box(Modifier.weight(1f).height(5.dp).clip(com.squeeze.app.ui.components.SqueezeShape.Pill).background(com.squeeze.app.ui.components.Ink.line)) {
                    if (part > 0f) Box(Modifier.fillMaxWidth(part.coerceAtMost(1f)).height(5.dp).background(com.squeeze.app.ui.theme.Brand.Blue))
                }
            }
        }
    }
    // Nothing to do yet: the plan's sessions come first. With moves in, they wait under them.
    if (state.plan.isNotEmpty() && state.exercises.isEmpty()) PlanPicker(state, viewModel)
    if (state.lighter) Text("Recovery day: one set fewer, a lighter load", style = MaterialTheme.typography.labelLarge, color = com.squeeze.app.ui.components.Ink.accent)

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
            onSwap = { to -> viewModel.swapExercise(exercise, to) },
            onHoldStart = viewModel::skipRest,
        )
    }

    // The cardio the goal adds to this session, logged with one tap.
    if (state.exercises.isNotEmpty()) {
        state.plan.firstOrNull { it.session.title == state.title }?.session?.items?.firstOrNull { it.minutes > 0 }?.let { cardio ->
            val today = java.time.LocalDate.now().toEpochDay()
            val done = state.recent.any { it.epochDay == today && it.title == cardio.name }
            CardioFinish(cardio, done, enabled = !state.cardioSaving) { viewModel.logCardio(cardio) }
        }
    }

    // Folded away once the session has exercises: the list is long, and mid-workout the
    // sets are what matter.
    var adding by remember { mutableStateOf(false) }
    val showAdd = adding || state.exercises.isEmpty()
    com.squeeze.app.ui.components.SecondaryButton(
        if (showAdd && state.exercises.isNotEmpty()) "Hide exercise list" else "+ Add an exercise",
        { adding = !adding }, Modifier.fillMaxWidth(),
    )
    if (showAdd) AddExercise(state, viewModel, onScanMachine)
    if (state.plan.isNotEmpty() && state.exercises.isNotEmpty()) PlanPicker(state, viewModel)

}

/** The easy cardio that ends the session: what, how long, and a tap when it is done. */
@Composable
private fun CardioFinish(item: com.squeeze.core.workout.PlannedItem, done: Boolean, enabled: Boolean, onDone: () -> Unit) {
    val ink = com.squeeze.app.ui.components.Ink
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cardio for your goal", color = ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        com.squeeze.app.ui.training.CardioCard(item) {
            if (done) {
                Text("Cardio done", color = ink.good, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            } else {
                com.squeeze.app.ui.components.SecondaryButton("I did it", { if (enabled) { haptics.confirm(); onDone() } }, Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * This week's strength sessions as a row to pick from, today's first: a session missed on its
 * day can be done on another, and the log fills with its exercises and sets.
 */
@Composable
private fun PlanPicker(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    val ink = com.squeeze.app.ui.components.Ink
    val brand = com.squeeze.app.ui.theme.Brand
    val white = androidx.compose.ui.graphics.Color.White
    val card = if (com.squeeze.app.ui.theme.LocalIsDarkTheme.current) brand.DarkCard else brand.Card
    val shape = com.squeeze.app.ui.components.SqueezeShape.Tile
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (state.exercises.isEmpty()) "From your plan" else "Switch to another session",
            color = ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        )
        // Two across, every card the same size, so the week reads as a grid.
        state.plan.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { pick ->
                    val on = pick.session.title == state.title
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(if (on) brand.Blue else card)
                            .border(1.dp, if (on) brand.Blue else if (pick.today) brand.BlueLight else ink.line, shape)
                            .clickable(enabled = !on, role = androidx.compose.ui.semantics.Role.Button) { viewModel.startPlanned(pick.session) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            if (pick.today) "Today" else pick.day,
                            color = if (on) white else if (pick.today) ink.accent else ink.sub,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            pick.session.title.substringAfter(", "),
                            color = if (on) white else ink.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            maxLines = 2,
                        )
                        Text(
                            "${pick.session.items.count { it.prescription != null }} exercises · ${pick.session.minutes} min",
                            color = if (on) white else ink.sub,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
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
        com.squeeze.core.workout.MoveSearch.ALL.map { it.name to it.group }
    }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var muscle by remember { mutableStateOf<String?>(null) }
    val wanted = groups.firstOrNull { it.first == muscle }?.second
    val shown = pool
        .filter { (name, _) -> state.exercises.none { it.name == name } }
        .filter { (_, g) -> wanted == null || g in wanted }
    // A search looks in everything there is; the chosen muscle only narrows it while it finds something.
    val found = remember(query, muscle, state.exercises.size) {
        if (query.isBlank()) return@remember null
        val all = com.squeeze.core.workout.MoveSearch.ALL
            .filter { m -> state.exercises.none { it.name == m.name } }
            .map { it.copy(also = com.squeeze.app.i18n.Translator.arabicMove(it.name)) }
        com.squeeze.core.workout.MoveSearch.find(query, all.filter { wanted == null || it.group in wanted }).takeIf { it.moves.isNotEmpty() && it.sure }
            ?: com.squeeze.core.workout.MoveSearch.find(query, all)
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search or type an exercise") },
        leadingIcon = {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Search, contentDescription = null)
        },
        singleLine = true,
        shape = com.squeeze.app.ui.components.SqueezeShape.Tile,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!calisthenics) {
        androidx.compose.foundation.layout.FlowRow(Modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            val available = pool.filter { (name, _) -> state.exercises.none { it.name == name } }
            FilterChip(selected = muscle == null, onClick = { muscle = null }, label = { Text(com.squeeze.app.i18n.tr("All") + " ${available.size}") })
            groups.forEach { (label, set) ->
                val n = available.count { it.second in set }
                FilterChip(selected = muscle == label, onClick = { muscle = if (muscle == label) null else label }, label = { Text(com.squeeze.app.i18n.tr(label) + " $n") })
            }
        }
    }
    // In today's plan and not added yet: photo cards up top, one tap to add.
    val planned = state.plan.firstOrNull { it.session.title == state.title }?.session?.items.orEmpty()
        .map { it.name }.filter { n -> state.exercises.none { it.name == n } && pool.any { it.first == n } }
    if (planned.isNotEmpty() && query.isBlank() && muscle == null) {
        com.squeeze.app.ui.components.Eyebrow("In your plan")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            planned.forEach { name ->
                val group = pool.firstOrNull { it.first == name }?.second
                PickCard(name) { viewModel.addExercise(name, group) }
            }
        }
    }
    // Every other exercise as a row, under its muscle: photo, what it trains and with what, and +.
    val byGroup = if (found != null) {
        listOf((if (found.sure || found.moves.isEmpty()) "" else "Did you mean") to found.moves.map { it.name to it.group })
    } else if (calisthenics || muscle != null) {
        listOf("" to shown)
    } else {
        groups.map { (label, set) -> label to shown.filter { it.second in set } }.filter { it.second.isNotEmpty() } +
            listOf("Other" to shown.filter { s -> groups.none { s.second in it.second } }).filter { it.second.isNotEmpty() }
    }
    byGroup.forEach { (label, list) ->
        if (label.isNotEmpty()) com.squeeze.app.ui.components.RecordGroup(label)
        list.forEach { (name, group) ->
            PickRow(name, group) { viewModel.addExercise(name, group); query = "" }
        }
    }
    val typed = query.trim()
    if (typed.isNotEmpty() && com.squeeze.core.workout.MoveSearch.ALL.none { it.name.equals(typed, ignoreCase = true) || com.squeeze.app.i18n.Translator.arabicMove(it.name) == typed }) {
        val label = com.squeeze.app.i18n.tr("Add {0}").replace("{0}", "\"$typed\"")
        val add = { viewModel.addExercise(typed); query = "" }
        // With matches above it, the user's own name is the second choice.
        if (found?.moves.isNullOrEmpty()) com.squeeze.app.ui.components.PrimaryButton(text = label, onClick = add)
        else com.squeeze.app.ui.components.SecondaryButton(label, add)
    }
    com.squeeze.app.ui.components.SecondaryButton("Not sure about a machine? Scan it", onScanMachine)
}

@Composable
private fun SportLog(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    Text("Sport", style = MaterialTheme.typography.titleSmall)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sport.entries.filter { it != Sport.STRENGTH }.forEach { sport ->
            FilterChip(selected = state.sport == sport, onClick = { viewModel.setSport(sport) }, label = { Text(sport.label) })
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


/**
 * The last two weeks of sessions, in the app's record style: a summary, the last seven days as
 * bars, then each session with its date tile and chips, grouped by today, this week and earlier.
 * Swipe a session left, or use its ⋯ menu, to delete it; Undo follows.
 */
@Composable
private fun SessionHistory(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    val notice = com.squeeze.app.ui.components.LocalNotice.current
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val today = java.time.LocalDate.now().toEpochDay()
    val monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
    val sessions = state.recent.sortedByDescending { it.epochDay }
    val minutes = sessions.sumOf { it.minutes }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.squeeze.app.ui.components.Eyebrow("Your sessions")
        Text("Last two weeks", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
        com.squeeze.app.ui.components.SummaryTiles(
            listOf(
                "${sessions.size}" to "Sessions",
                (if (minutes >= 60) "${minutes / 60} h ${minutes % 60}" else "$minutes min") to "Trained",
                "%,d".format(sessions.sumOf { it.netKcal }) to "kcal",
            ),
        )
        val week = (6 downTo 0).map { back -> today - back }
        com.squeeze.app.ui.components.WeekBars(
            values = week.map { d -> sessions.filter { it.epochDay == d }.sumOf { it.minutes }.toFloat() },
            labels = week.map { d -> java.time.LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, com.squeeze.app.i18n.Translator.formatLocale()) },
        )
        val groups = sessions.groupBy {
            when {
                it.epochDay == today -> "Today"
                it.epochDay >= monday -> "This week"
                else -> "Earlier"
            }
        }
        listOf("Today", "This week", "Earlier").forEach { g ->
            val list = groups[g] ?: return@forEach
            com.squeeze.app.ui.components.RecordGroup(g)
            list.forEach { session ->
                androidx.compose.runtime.key(session.id) {
                    com.squeeze.app.ui.components.RecordRow(
                        epochDay = session.epochDay,
                        title = session.title,
                        chips = listOf(
                            com.squeeze.app.ui.components.RecordChip("${session.minutes} min"),
                            com.squeeze.app.ui.components.RecordChip("${session.netKcal} kcal"),
                        ) + (session.distanceKm?.let { listOf(com.squeeze.app.ui.components.RecordChip("%.1f km".format(it))) } ?: emptyList()),
                        onDelete = {
                            haptics.reject()
                            viewModel.deleteSession(session)
                            notice.show("Session deleted", "Undo", onAction = { viewModel.restoreSession(session) })
                        },
                    )
                }
            }
        }
        Text(
            "Swipe a session left to delete it, or tap ⋯.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An exercise's photo, from its demo, or a steel icon when it has none. */
@Composable
private fun ExerciseThumb(name: String, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val frame = com.squeeze.app.ui.components.DemoFrames.forName(name)?.first
    if (frame != null) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(frame),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.size(size).clip(com.squeeze.app.ui.components.SqueezeShape.Tile),
        )
    } else {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Train, modifier, size = size)
    }
}

/** What an exercise trains and with what, from the library: "Chest", "Dumbbells". */
private fun exerciseChips(name: String, group: MuscleGroup?): List<com.squeeze.app.ui.components.RecordChip> {
    val e = ExerciseLibrary.named(name)
    val muscle = (e?.primary ?: group)?.name?.lowercase()?.replaceFirstChar { it.uppercase() }
    val kit = when (e?.equipment) {
        com.squeeze.core.program.Equipment.BARBELL -> "Barbell"
        com.squeeze.core.program.Equipment.DUMBBELL -> "Dumbbells"
        com.squeeze.core.program.Equipment.MACHINE -> "Machine"
        com.squeeze.core.program.Equipment.CABLE -> "Cable"
        com.squeeze.core.program.Equipment.BODYWEIGHT -> "Bodyweight"
        null -> null
    }
    return listOfNotNull(muscle, kit).map { com.squeeze.app.ui.components.RecordChip(it) }
}

/** One exercise to add: its photo, its chips and a blue + that adds it to today. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PickRow(name: String, group: MuscleGroup?, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(com.squeeze.app.ui.components.SqueezeShape.Card)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = com.squeeze.app.i18n.tr("Add"), onClick = onAdd)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExerciseThumb(name, 54.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, maxLines = 2)
            androidx.compose.foundation.layout.FlowRow(
                Modifier.padding(top = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) { exerciseChips(name, group).forEach { com.squeeze.app.ui.components.RecordChipView(it) } }
        }
        androidx.compose.material3.Text(
            "+",
            color = androidx.compose.ui.graphics.Color.White,
            fontSize = 22.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(com.squeeze.app.ui.components.SqueezeShape.Tile)
                .background(com.squeeze.app.ui.theme.Brand.Blue)
                .padding(top = 2.dp),
        )
    }
}

/** A planned exercise as a photo card, tapped to add it. */
@Composable
private fun PickCard(name: String, onAdd: () -> Unit) {
    Column(
        Modifier
            .width(120.dp)
            .clip(com.squeeze.app.ui.components.SqueezeShape.Tile)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClickLabel = com.squeeze.app.i18n.tr("Add"), onClick = onAdd),
    ) {
        Box {
            ExerciseThumb(name, 120.dp, Modifier.height(86.dp))
            androidx.compose.material3.Text(
                "+",
                color = androidx.compose.ui.graphics.Color.White,
                fontSize = 18.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp)
                    .clip(com.squeeze.app.ui.components.SqueezeShape.Pill).background(com.squeeze.app.ui.theme.Brand.Blue),
            )
        }
        Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, maxLines = 2, modifier = Modifier.padding(8.dp))
    }
}
