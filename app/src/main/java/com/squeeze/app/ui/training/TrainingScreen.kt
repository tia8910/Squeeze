package com.squeeze.app.ui.training

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.WeakPoint
import com.squeeze.core.program.WeakPointAnalysis
import com.squeeze.core.program.Session
import com.squeeze.app.data.VolumeRow
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.HybridWeek
import com.squeeze.core.workout.PlannedSession
import com.squeeze.core.workout.focus
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.SectionHeader
import androidx.compose.runtime.setValue
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.width
import com.squeeze.core.program.TrainingWeek
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.WbSunny
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.components.entrance

@Composable
fun TrainingScreen(
    viewModel: TrainingViewModel = hiltViewModel(),
    onOpenNutrition: () -> Unit = {},
    onLog: () -> Unit = {},
    onScanMachine: () -> Unit = {},
    onFormCoach: () -> Unit = {},
    onPhysiqueCheck: () -> Unit = {},
    onMorningRoutine: () -> Unit = {},
    onStopwatch: () -> Unit = {},
    onGames: () -> Unit = {},
    onFlex: (Discipline, com.squeeze.core.workout.FlexKind) -> Unit = { _, _ -> },
    onProgress: () -> Unit = {},
    nextStep: com.squeeze.core.coach.JourneyStep? = null,
    onNextStep: () -> Unit = {},
    onPlanChanged: () -> Unit = {},
    /** Opens You, where the goal is set; without it the goal line is plain text. */
    onOpenYou: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A new week changes nutrition, the dashboard and the next step.
    androidx.compose.runtime.LaunchedEffect(state.week) { onPlanChanged() }
    // Back from the log: this week's volume has changed.
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.refreshWeek() }

    var editing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val week = state.week
    val notice = com.squeeze.app.ui.components.LocalNotice.current
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val context = androidx.compose.ui.platform.LocalContext.current

    // Until the stored week is read: a quiet loader, not the setup a returning user already did.
    if (!state.loaded && !state.profileMissing) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            com.squeeze.app.ui.components.OrbitLoader()
        }
        return
    }

    if (state.profileMissing) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            InfoCard(
                title = "Complete your profile first",
                body = "Volume is matched to your experience and goal.",
            )
        }
        return
    }

    // Back while editing drops the edit and shows the week, as Cancel does.
    androidx.activity.compose.BackHandler(enabled = editing && week != null) {
        viewModel.dropSportEdits()
        editing = false
    }

    if (week == null || editing) {
        // ── Setup: sports, days, experience, time. One violet button builds the week. ──
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 110.dp),
            ) {
                Text("TRAIN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = TrainViolet, letterSpacing = 1.4.sp)
                Text(
                    if (week == null) "Build your week" else "Edit your week",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    "Choose your sport and days. Your coach does the rest.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )

                SectionKey("YOUR SPORTS")
                SportGrid(state.disciplines, viewModel::toggleDiscipline)

                // A few questions per sport, so its program is the user's own. All of them can wait.
                state.disciplines.sortedBy { it.ordinal }.filter { com.squeeze.core.workout.SportSetup.questions(it).isNotEmpty() }.forEach { d ->
                    SectionKey(d.label.uppercase())
                    SportQuestions(d, state.sports[d] ?: com.squeeze.core.workout.SportProfile(), state.teen) { viewModel.setSport(d, it, now = false) }
                }

                SectionKey("DAYS PER WEEK")
                DaysPicker(state.daysPerWeek, viewModel::setDaysPerWeek)

                if (Discipline.GYM in state.disciplines || state.disciplines.isEmpty()) {
                    SectionKey("TRAINING SPLIT")
                    // With calisthenics in the week the gym days are planned round it, so the plain gym week would mislead.
                    SplitPicker(state.split, state.daysPerWeek, showWeek = Discipline.CALISTHENICS !in state.disciplines, viewModel::setSplit)
                }

                if (Discipline.CALISTHENICS in state.disciplines) {
                    val withGym = Discipline.GYM in state.disciplines
                    SectionKey(if (withGym) "GYM AND CALISTHENICS" else "CALISTHENICS SPLIT")
                    CaliSplitPicker(state.caliSplit, withGym, viewModel::setCaliSplit)
                }

                SectionKey("EXPERIENCE")
                ExperiencePicker(state.trainingAge, viewModel::setTrainingAge)

                SectionKey("WHEN DO YOU TRAIN?")
                TimePicker(state.trainingTime, viewModel::setTrainingTime)

                if (Discipline.GYM in state.disciplines) {
                    SectionKey("EQUIPMENT")
                    EquipmentPicker(state.equipment, viewModel::toggleEquipment)
                }

                if (onOpenYou != null) {
                    androidx.compose.material3.TextButton(onClick = onOpenYou, modifier = Modifier.padding(top = 10.dp)) {
                        Text(
                            com.squeeze.app.i18n.tr("Goal: {0}. Change it in You.").replace("{0}", com.squeeze.app.i18n.tr(state.goal.label())),
                            style = MaterialTheme.typography.bodySmall,
                            color = com.squeeze.app.ui.components.Ink.accent,
                        )
                        com.squeeze.app.ui.components.Chevron()
                    }
                } else {
                    Text(
                        "Goal: ${state.goal.label()}. Change it in You.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }
                if (week != null) {
                    androidx.compose.material3.TextButton(onClick = { viewModel.dropSportEdits(); editing = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Cancel")
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background),
                        ),
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp),
            ) {
                val creating = week == null
                PrimaryButton(
                    enabled = !state.building,
                    text = when {
                        state.building -> "Building your week…"
                        creating -> "Create my week"
                        else -> "Save changes"
                    },
                    onClick = {
                        if (!state.building) {
                            haptics.confirm()
                            // The setup stays, with the button saying so, until the week is back.
                            viewModel.createWeek(onReady = {
                                editing = false
                                notice.show(if (creating) "Your week is ready" else "Week updated")
                            })
                        }
                    },
                )
            }
        }
        return
    }

    // ── The week in four parts: today's session, the plan, progress and the tools. ───────
    val todayIndex = java.time.LocalDate.now().dayOfWeek.value - 1
    var selected by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(todayIndex) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(TrainTab.TODAY) }
    val startSession: (PlannedSession) -> Unit = { session ->
        // A tap: no sound. The log's own moments carry the sounds.
        viewModel.startLog(session)
        onLog()
    }
    var guide by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    guide?.let { ExerciseGuide(it) { guide = null } }
    // Back from another part of the page goes to today's session first.
    androidx.activity.compose.BackHandler(enabled = tab != TrainTab.TODAY) { tab = TrainTab.TODAY }

    // The flexibility that goes with the chosen day: moving before its sport, holding after it,
    // going deep on a rest day.
    val flexStore = androidx.compose.runtime.remember { com.squeeze.app.data.FlexStore(context) }
    val flex = androidx.compose.runtime.remember(selected, state.flex, week, state.doneDays) {
        val flexDay = week.days[selected]
        val mine = week.disciplines.ifEmpty { listOf(Discipline.GYM) }
        val sport = flexDay.sessions.firstOrNull()?.discipline ?: mine[(selected + flexStore.turn).mod(mine.size)]
        val kind = when {
            flexDay.rest -> com.squeeze.core.workout.FlexKind.DEEP
            selected == todayIndex -> com.squeeze.core.workout.Flexibility.suggest(trainsToday = true, trained = selected in state.doneDays)
            else -> com.squeeze.core.workout.FlexKind.AFTER
        }
        com.squeeze.core.workout.Flexibility.session(sport, kind, state.flex.trainingAge, state.flex.teen, state.flex.ageYears, flexStore.tight, flexStore.turn)
    }

    // The one button at the foot of the page is about the day on screen, and says which.
    val shown = week.days[selected].sessions.firstOrNull()?.takeIf { selected !in state.doneDays }
    val action: Pair<String, () -> Unit>? = when {
        tab != TrainTab.TODAY -> null
        shown != null && selected == todayIndex -> "Start ${shown.focus}" to { startSession(shown) }
        shown != null -> "Do ${FULL_DAYS[selected]}'s session today" to { startSession(shown) }
        selected != todayIndex -> "Back to today" to { selected = todayIndex }
        else -> null
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp)) { TrainTabs(tab) { haptics.tick(); tab = it } }
            // Each part keeps its own place on the page.
            androidx.compose.runtime.key(tab) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = if (action != null) 104.dp else 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (tab) {
                        TrainTab.TODAY -> {
                            nextStep?.let { Box(Modifier.padding(horizontal = 20.dp)) { com.squeeze.app.ui.components.NextStepBanner(it, onNextStep) } }
                            WeekBar(week, selected, todayIndex, state.doneDays) { selected = it }
                            // A missed session is offered back here; every other change is under Plan.
                            state.weekView?.takeIf { it.missed.isNotEmpty() && !it.edits.move }?.let { view ->
                                Box(Modifier.padding(horizontal = 20.dp)) { WeekRepairCard(view, todayIndex, state.doneDays, onMove = viewModel::moveMissed, onEdit = viewModel::editWeek) }
                            }
                            androidx.compose.animation.AnimatedContent(targetState = selected, label = "day") { index ->
                                DaySessions(
                                    week = week,
                                    index = index,
                                    todayIndex = todayIndex,
                                    state = state,
                                    viewModel = viewModel,
                                    onStart = startSession,
                                    onOpen = { guide = it },
                                    onTimer = { plan ->
                                        val timer = com.squeeze.app.timer.WorkoutTimer
                                        timer.setMode(context, com.squeeze.app.timer.TimerMode.INTERVALS)
                                        timer.setPlan(context, plan)
                                        onStopwatch()
                                    },
                                )
                            }
                            Box(Modifier.padding(horizontal = 20.dp)) { com.squeeze.app.ui.flex.FlexCard(flex, flexStore.thisWeek()) { onFlex(flex.discipline, flex.kind) } }
                        }

                        TrainTab.PLAN -> {
                            WeekBar(week, selected, todayIndex, state.doneDays) { selected = it; tab = TrainTab.TODAY }
                            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                PlanPart(week, todayIndex, state, viewModel, onOpenNutrition, onEdit = { editing = true }, onOpenDay = { selected = it; tab = TrainTab.TODAY })
                            }
                        }

                        TrainTab.PROGRESS -> Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (state.volume.isNotEmpty()) VolumeBars(state.volume) else {
                                Text("Your weekly sets show here once a strength session is in your week.", style = MaterialTheme.typography.bodyMedium, color = com.squeeze.app.ui.components.Ink.sub)
                            }
                            SetsThatSuit(state.answers, state.volume)
                            state.cali?.takeIf { Discipline.CALISTHENICS in state.disciplines }?.let { cali ->
                                CoachLine(coachLineFor(cali))
                                SkillPathCard(cali, onPickSkill = viewModel::chooseSkill, onOpen = { guide = it })
                            }
                            PageRow("Every lift, session by session", "Records and strength lines", onProgress)
                        }

                        TrainTab.TOOLS -> Column(Modifier.padding(horizontal = 20.dp)) {
                            val icons = com.squeeze.app.ui.components.LineIcons
                            com.squeeze.app.ui.components.ToolRow(icons.Notebook, "Log a workout", "Any sport", onLog)
                            com.squeeze.app.ui.components.ToolRow(icons.Mic, "Form coach", "Counts every rep", onFormCoach)
                            com.squeeze.app.ui.components.ToolRow(icons.Person, "Physique check", "Live read, four poses", onPhysiqueCheck)
                            com.squeeze.app.ui.components.ToolRow(icons.Camera, "Scan a machine", "Learn any machine", onScanMachine)
                            com.squeeze.app.ui.components.ToolRow(icons.Clock, "Stopwatch", "Laps, intervals, a coach", onStopwatch)
                            com.squeeze.app.ui.components.ToolRow(com.squeeze.app.ui.training.SportIcons.Ball, "Games", "A break between sets", onGames)
                            com.squeeze.app.ui.components.ToolRow(icons.Moon, "Flexibility", "Before, after, rest days") { onFlex(flex.discipline, flex.kind) }
                            com.squeeze.app.ui.components.ToolRow(icons.Sun, "Morning activation", "Five minutes", onMorningRoutine)
                            com.squeeze.app.ui.components.ToolRow(icons.Steps, "Your progress", "Every lift", onProgress)
                            com.squeeze.app.ui.components.Hairline()
                        }
                    }
                }
            }
        }
        action?.let { (label, run) ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background),
                        ),
                    )
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
            ) {
                PrimaryButton(text = label, onClick = { haptics.confirm(); run() })
            }
        }
    }
}

/** The chosen day: its title, today's choices, and the moves of each session in their parts. */
@Composable
private fun DaySessions(
    week: HybridWeek,
    index: Int,
    todayIndex: Int,
    state: TrainingUiState,
    viewModel: TrainingViewModel,
    onStart: (PlannedSession) -> Unit,
    onOpen: (String) -> Unit,
    onTimer: (com.squeeze.core.timer.IntervalPlan) -> Unit,
) {
    val sessions = week.days[index].sessions
    val done = index in state.doneDays
    val isToday = index == todayIndex
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (sessions.isEmpty()) {
            DayTitle(null, index, isToday, done, null, 0, state.sessionsDone to week.trainingDays)
            return@Column
        }
        sessions.forEachIndexed { k, session ->
            // Today's session as the time, the day and the machines make it.
            val smart = state.today?.takeIf { isToday && !done && it.session == session }
            val lifts = smart?.lifts.orEmpty().associateBy { it.lift.name }
            val items = smart?.fitted?.items ?: session.items
            val sets = items.sumOf { i -> (lifts[i.name]?.lift?.prescription ?: i.prescription)?.sets ?: 0 }
            val minutes = smart?.takeIf { it.minutes != null }?.fitted?.minutes
            if (k == 0) {
                DayTitle(session, index, isToday, done, minutes, sets, state.sessionsDone to week.trainingDays)
            } else {
                com.squeeze.app.ui.components.Hairline()
                Text(session.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${session.sportName}, ${session.minutes} min", style = MaterialTheme.typography.bodyMedium, color = com.squeeze.app.ui.components.Ink.sub)
            }
            smart?.let { AdjustToday(it, onFeel = viewModel::setFeel, onMinutes = viewModel::setMinutes) }
            SessionMoves(items, session.discipline, lifts, onOpen, viewModel::swap)
            // Why a sport session is in the week. A strength day says it with its moves.
            if (session.role.kind != com.squeeze.core.workout.DisciplineKind.STRENGTH && session.why.isNotBlank()) {
                Text(session.why, style = MaterialTheme.typography.bodyMedium, color = com.squeeze.app.ui.components.Ink.sub)
            }
            session.timer?.let { plan ->
                val words = com.squeeze.core.timer.IntervalWords
                SecondaryButton(
                    "Run the timer: ${plan.rounds} × ${words.short(plan.workS)}" + if (plan.breakS > 0) ", ${words.short(plan.breakS)} rest" else "",
                    { onTimer(plan) }, Modifier.fillMaxWidth(),
                )
            }
            val muscles = items.mapNotNull { it.group }
            if (muscles.isNotEmpty()) Expandable("Muscles this trains") { MusclesLit(muscles) }
            if (k > 0) SecondaryButton("Start ${session.focus}", { onStart(session) }, Modifier.fillMaxWidth())
        }
    }
}

/** How the week is built, and every way to change it. */
@Composable
private fun PlanPart(
    week: HybridWeek,
    todayIndex: Int,
    state: TrainingUiState,
    viewModel: TrainingViewModel,
    onOpenNutrition: () -> Unit,
    onEdit: () -> Unit,
    onOpenDay: (Int) -> Unit,
) {
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    Column {
        Text("Your week", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        WeekList(week, todayIndex, state.doneDays, onOpenDay)
    }
    if (Discipline.CALISTHENICS in state.disciplines) {
        val withGym = Discipline.GYM in state.disciplines
        val options = com.squeeze.core.workout.CaliSplit.options(withGym)
        val chosen = state.caliSplit.takeIf { it in options } ?: com.squeeze.core.workout.CaliSplit.AUTO
        // Each choice drawn as the week it makes, worked out off the main thread.
        val previews by androidx.compose.runtime.produceState(emptyMap<com.squeeze.core.workout.CaliSplit, HybridWeek>(), state.disciplines, state.daysPerWeek, state.goal, state.trainingAge, state.split) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                options.associateWith { style ->
                    com.squeeze.core.workout.HybridPlanner.plan(
                        state.disciplines, state.daysPerWeek, state.goal, state.trainingAge,
                        equipment = state.equipment, teen = state.teen, split = state.split, caliSplit = style,
                        trainingWeekdays = week.days.filter { !it.rest }.map { it.index },
                        cardio = state.goalCardio,
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (withGym) "How gym and calisthenics combine" else "How calisthenics is split", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            options.forEach { style ->
                val on = style == chosen
                val ink = com.squeeze.app.ui.components.Ink
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(SqueezeShape.Card)
                        .background(if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card)
                        .border(if (on) 2.dp else 1.dp, if (on) Brand.Blue else ink.line, SqueezeShape.Card)
                        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { if (!on) { haptics.confirm(); viewModel.applyCaliSplit(style) } }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniBar(previews[style])
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(style.label, color = ink.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(style.blurb, color = ink.sub, style = MaterialTheme.typography.bodySmall)
                        if (on) Text("Your choice", color = ink.accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
    if (com.squeeze.core.workout.GoalCardio.fits(state.disciplines)) {
        val ink = com.squeeze.app.ui.components.Ink
        Row(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.Card)
                .background(if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card)
                .border(1.dp, ink.line, SqueezeShape.Card)
                .toggleable(state.goalCardio, role = androidx.compose.ui.semantics.Role.Switch) { haptics.tick(); viewModel.setGoalCardio(it) }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Steps, size = 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Cardio for your goal", color = ink.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (state.goalCardio) "The coach adds easy cardio after your weights, as much as your goal needs." else "Off. Your week is weights only.",
                    color = ink.sub, style = MaterialTheme.typography.bodySmall,
                )
            }
            androidx.compose.material3.Switch(checked = state.goalCardio, onCheckedChange = null)
        }
    }
    state.weekView?.let { view -> WeekRepairCard(view, todayIndex, state.doneDays, onMove = viewModel::moveMissed, onEdit = viewModel::editWeek) }
    PageRow("Edit sports, days and split", week.disciplines.joinToString(", ") { com.squeeze.app.i18n.tr(it.label) } + ". " + com.squeeze.app.i18n.tr("${week.trainingDays} days"), onEdit)
    SportPrograms(state) { d, p -> viewModel.setSport(d, p, now = true) }
    Expandable("Your week, explained") { WeekExplained(week.notes, state.plannedKcalPerDay, onOpenNutrition) }

    // The optional multi-week gym block, folded away: most people never need it, and
    // the week above already covers the gym days.
    if (Discipline.GYM in state.disciplines) {
        Expandable("Advanced: 6-week progression block") {
            if (state.mesocycle == null) {
                Text(
                    "Volume builds week by week, then a lighter week to recover.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SecondaryButton("Build my block", viewModel::generate, Modifier.fillMaxWidth())
            } else {
                MesocycleView(state, viewModel)
                state.adjustmentRationale?.let { InfoCard(title = "Tailored to your body", body = it) }
                if (state.weakPoints.isNotEmpty()) WeakPointCard(state.weakPoints)
                state.mesocycle.notes.takeIf { it.isNotEmpty() }?.let { HowToRun(it) }
                androidx.compose.material3.TextButton(onClick = viewModel::generate, modifier = Modifier.fillMaxWidth()) {
                    Text("Rebuild my block")
                }
            }
        }
    }
}

/** A row that leads to another page. */
@Composable
private fun PageRow(title: String, detail: String, onClick: () -> Unit) {
    com.squeeze.app.ui.components.BrandRow(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = com.squeeze.app.ui.components.Ink.sub)
        }
        com.squeeze.app.ui.components.Chevron()
    }
}

@Composable
private fun MesocycleView(state: TrainingUiState, viewModel: TrainingViewModel) {
        state.mesocycle?.let { mesocycle ->
            val deload = mesocycle.weeks.indexOfFirst { it.isDeload }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(mesocycle.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${mesocycle.weeks.size} weeks" + (if (deload >= 0) " · week ${deload + 1} is lighter" else "") +
                        " · volume builds week by week",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mesocycle.weeks.forEachIndexed { index, week ->
                    FilterChip(
                        selected = state.selectedWeek == index,
                        onClick = { viewModel.selectWeek(index) },
                        label = { Text(if (week.isDeload) "Deload" else "Week ${index + 1}") },
                    )
                }
            }

            mesocycle.weeks.getOrNull(state.selectedWeek)?.let { WeekDetail(it) }
        }
}

@Composable
private fun WeekDetail(week: TrainingWeek) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (week.isDeload) {
            InfoCard(
                title = "Lighter week",
                body = "A planned lighter week.",
            )
        }

        week.sessions.forEach { SessionCard(it) }
    }
}

@Composable
private fun SessionCard(session: Session) {
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(session.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${session.totalSets} sets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            session.prescriptions.forEachIndexed { i, prescription ->
                if (i > 0) com.squeeze.app.ui.components.Hairline()
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = prescription.exerciseName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            // Reps and reps in reserve. The load is deliberately absent: the
                            // programme prescribes proximity to failure and the lifter picks the
                            // weight, which is both safer and more accurate than a percentage table.
                            text = com.squeeze.app.i18n.tr("{1} to {2} reps · {3} in the tank")
                                .replace("{1}", "${prescription.repRangeLow}")
                                .replace("{2}", "${prescription.repRangeHigh}")
                                .replace("{3}", "${prescription.targetRir}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "${prescription.sets} " + if (prescription.sets == 1) "set" else "sets",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .clip(com.squeeze.app.ui.components.SqueezeShape.Chip)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.82f),
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun Goal.label(): String = when (this) {
    Goal.HYPERTROPHY -> "Muscle"
    Goal.STRENGTH -> "Strength"
    Goal.CUT -> "Cut"
    Goal.RECOMP -> "Recomposition"
    Goal.MAKE_WEIGHT -> "Make weight"
}

/**
 * What the scan says is lagging, and what the programme did about it.
 *
 * Every ratio behind this comes from a single photograph at a single scale, so the scale
 * error that troubles the absolute centimetres divides out — which is what makes it
 * defensible to prescribe from measurements that may themselves be a few per cent off.
 *
 * Framed as a training decision rather than a judgement. The user did not ask to be graded
 * against an ideal physique, and the useful content is which of their own parts is furthest
 * from where the rest of their body sits.
 */
@Composable
private fun WeakPointCard(weakPoints: List<WeakPoint>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Prioritised for your body",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "Measured against the rest of you. Your block gives the top ${WeakPointAnalysis.MAX_PRIORITIES} extra sets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            weakPoints.forEachIndexed { index, point ->
                Column(Modifier.padding(top = 10.dp)) {
                    Text(
                        text = point.group.name.lowercase().replaceFirstChar { it.uppercase() } +
                            if (index < WeakPointAnalysis.MAX_PRIORITIES) " · prioritised" else "",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = point.finding,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = point.prescription,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** A titled section that stays folded until asked for. */
@Composable
private fun Expandable(title: String, content: @Composable () -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    com.squeeze.app.ui.components.BrandRow(onClick = { open = !open }) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        com.squeeze.app.ui.components.FoldArrow(open)
    }
    if (open) {
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/**
 * The gym split the user likes: chips for each style, what it means, and how the gym days of the
 * week will read with it, so the choice is clear before the week is built.
 */
@Composable
private fun SplitPicker(
    selected: com.squeeze.core.program.SplitStyle,
    days: Int,
    showWeek: Boolean,
    onSelect: (com.squeeze.core.program.SplitStyle) -> Unit,
) {
    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.squeeze.core.program.SplitStyle.entries.forEach { style ->
                FilterChip(
                    selected = style == selected,
                    onClick = { onSelect(style) },
                    label = { Text(style.label) },
                )
            }
        }
        Text(selected.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!showWeek) return@Column
        val week = com.squeeze.core.program.SplitPlanner.plan(days.coerceIn(2, 6), selected).map { it.name }
        Text(
            week.joinToString("  ·  "),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** How calisthenics sits in the week: its own push and pull days, or inside the gym days. */
@Composable
private fun CaliSplitPicker(
    selected: com.squeeze.core.workout.CaliSplit,
    withGym: Boolean,
    onSelect: (com.squeeze.core.workout.CaliSplit) -> Unit,
) {
    val options = com.squeeze.core.workout.CaliSplit.options(withGym)
    val shown = selected.takeIf { it in options } ?: com.squeeze.core.workout.CaliSplit.AUTO
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { style ->
                FilterChip(selected = style == shown, onClick = { onSelect(style) }, label = { Text(style.label) })
            }
        }
        Text(shown.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The week's reasoning as rows, each with an icon for what it is about, and its calories. */
@Composable
private fun WeekExplained(notes: List<String>, kcalPerDay: Int?, onOpenNutrition: () -> Unit) {
    val icons = com.squeeze.app.ui.components.LineIcons
    fun iconFor(note: String) = when {
        "weak point" in note -> icons.Target
        "Week " in note && " of " in note -> icons.Calendar
        "Power" in note || "fast" in note -> icons.Bolt
        "recover" in note || "spread" in note -> icons.Moon
        "lighter" in note || "deload" in note -> icons.Moon
        else -> icons.Train
    }
    BrandCard(Modifier.fillMaxWidth()) {
        Column {
            notes.forEachIndexed { i, note ->
                if (i > 0) com.squeeze.app.ui.components.Hairline()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.squeeze.app.ui.components.PremiumIcon(iconFor(note), size = 36.dp)
                    Text(note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                }
            }
            kcalPerDay?.let {
                com.squeeze.app.ui.components.Hairline()
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenNutrition).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Icon(icons.Flame, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Burns about $it kcal a day", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Already in your meals", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Open Fuel", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    com.squeeze.app.ui.components.Chevron()
                }
            }
        }
    }
}

/** How to run the block, as numbered steps. */
@Composable
private fun HowToRun(notes: List<String>) {
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How to run it", style = MaterialTheme.typography.titleSmall)
            notes.forEachIndexed { i, note ->
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(20.dp),
                    )
                    Text(note, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
