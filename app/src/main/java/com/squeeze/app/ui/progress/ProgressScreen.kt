package com.squeeze.app.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SectionHeader
import com.squeeze.app.ui.components.Sparkline
import com.squeeze.core.workout.ExerciseProgress
import com.squeeze.core.workout.Trend
import com.squeeze.core.workout.WorkoutSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.roundToInt

data class ProgressUiState(
    val loading: Boolean = true,
    val today: WorkoutSummary? = null,
    val exercises: List<ExerciseProgress> = emptyList(),
)

@HiltViewModel
class ProgressViewModel @Inject constructor(private val coach: CoachRepository) : ViewModel() {
    private val _state = MutableStateFlow(ProgressUiState())
    val state: StateFlow<ProgressUiState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _state.value = ProgressUiState(loading = false, today = coach.workoutSummary(), exercises = coach.progress())
        }
    }
}

/**
 * Progressive overload, exercise by exercise: the estimated max over every session, whether it
 * is still climbing, and what to do when it is not. Today's workout sits on top.
 */
@Composable
fun ProgressScreen(onLog: () -> Unit, viewModel: ProgressViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.loading) {
            // A quiet loader, not a blank page, while every lift is read.
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxWidth().padding(top = 96.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) { com.squeeze.app.ui.components.OrbitLoader() }
            return@Column
        }
        state.today?.let { WorkoutSummaryCard(it) }

        if (state.exercises.isEmpty()) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Train, Modifier.padding(top = 12.dp), size = 88.dp)
            SectionHeader(
                title = "No lifts logged yet",
                eyebrow = "Progress",
                caption = "Log a strength workout and every exercise gets its own progress line.",
            )
            PrimaryButton(text = "Log a workout", onClick = onLog)
            return@Column
        }

        PersonalRecords(state.exercises)

        val stalled = state.exercises.count { it.trend == Trend.STALLED || it.trend == Trend.REGRESSING }
        SectionHeader(
            title = "Progressive overload",
            eyebrow = "Progress",
            caption = "${state.exercises.size} exercises · " +
                if (stalled == 0) "all moving" else if (stalled == 1) "1 needs a change" else "$stalled need a change",
        )
        state.exercises.forEach { ExerciseCard(it) }
    }
}

@Composable
private fun ExerciseCard(p: ExerciseProgress) {
    var open by rememberSaveable(p.exercise) { mutableStateOf(false) }
    val colour = when (p.trend) {
        Trend.PROGRESSING -> MaterialTheme.colorScheme.primary
        Trend.NEW -> MaterialTheme.colorScheme.onSurfaceVariant
        Trend.STALLED, Trend.REGRESSING -> MaterialTheme.colorScheme.error
    }
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Plate, size = 40.dp)
                Text(p.exercise, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Text(
                    p.trend.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colour,
                    modifier = Modifier.clip(com.squeeze.app.ui.components.SqueezeShape.Pill).background(colour.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
            Text(
                "Est. max ${p.latest.estimatedMax.roundToInt()} kg" +
                    (p.changePercent?.let { " · ${if (it >= 0) "+" else ""}${it.roundToInt()}% since you started" } ?: "") +
                    " · best ${kg(p.best.bestSet.weightKg)} × ${p.best.bestSet.reps}",
                style = MaterialTheme.typography.bodySmall,
            )
            if (p.sessions.size >= 2) {
                Sparkline(values = p.sessions.map { it.estimatedMax }, height = 56.dp, color = colour)
            }
            Text(p.advice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.TextButton(onClick = { open = !open }) {
                Text(if (open) "Hide sessions" else "All ${p.sessions.size} sessions")
                com.squeeze.app.ui.components.FoldArrow(open, size = 20.dp)
            }
            if (open) {
                p.sessions.asReversed().forEach { s ->
                    Text(
                        LocalDate.ofEpochDay(s.epochDay).format(DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale())) + " · " +
                            s.sets.joinToString(", ") { "${kg(it.weightKg)}×${it.reps}" } +
                            " · %,d kg".format(s.volume.roundToInt()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/**
 * Personal records, in the app's record style: how many there are, how many this month and the
 * average strength gain, then the newest on top in a dark card and the rest as rows. A lift's
 * first session is its starting point, not a record: a record has to beat it.
 */
@Composable
private fun PersonalRecords(exercises: List<ExerciseProgress>) {
    // Bodyweight lifts are judged by reps, loaded ones by estimated max.
    fun bodyweight(p: ExerciseProgress) = p.sessions.all { it.bestSet.weightKg <= 0.0 }
    fun score(p: ExerciseProgress, s: com.squeeze.core.workout.ExerciseSession) =
        if (bodyweight(p)) s.bestSet.reps.toDouble() else s.estimatedMax
    val records = exercises.mapNotNull { p ->
        if (p.sessions.size < 2) return@mapNotNull null
        val best = p.sessions.maxBy { score(p, it) }
        if (best === p.sessions.first() || score(p, best) <= score(p, p.sessions.first())) null else p to best
    }.sortedByDescending { it.second.epochDay }
    if (records.isEmpty()) return
    val monthStart = LocalDate.now().withDayOfMonth(1).toEpochDay()
    val gains = exercises.mapNotNull { it.changePercent }
    com.squeeze.app.ui.components.Eyebrow("Your records")
    Text("Personal records", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
    com.squeeze.app.ui.components.SummaryTiles(
        listOf(
            "${records.size}" to "Records",
            "${records.count { it.second.epochDay >= monthStart }}" to "This month",
            (gains.takeIf { it.isNotEmpty() }?.average()?.let { (if (it >= 0) "+" else "") + "${it.roundToInt()}%" } ?: "0%") to "Strength",
        ),
        highlight = 2,
    )
    records.forEachIndexed { i, (p, best) ->
        val bw = bodyweight(p)
        val record = if (bw) "★ ${best.bestSet.reps} reps" else "★ est. max ${best.estimatedMax.roundToInt()} kg"
        val set = if (bw) "bodyweight" else "${kg(best.bestSet.weightKg)} kg × ${best.bestSet.reps}"
        val gain = p.changePercent?.let { (if (it >= 0) "+" else "") + "${it.roundToInt()}%" }
        if (i == 0) {
            // The newest record, on navy, with its star tile in gold.
            Row(
                Modifier
                    .fillMaxWidth()
                    .navyCard()
                    .padding(12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Award, size = 52.dp, gold = true)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(p.exercise, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        com.squeeze.app.ui.components.RecordChipView(com.squeeze.app.ui.components.RecordChip(record.removePrefix("★ "), com.squeeze.app.ui.components.ChipKind.GOLD))
                        Text(set, color = androidx.compose.ui.graphics.Color(0xFFD6E4FF), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                gain?.let { Text(it, color = androidx.compose.ui.graphics.Color(0xFF7CF0A8), fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelLarge) }
            }
        } else {
            com.squeeze.app.ui.components.RecordRow(
                epochDay = best.epochDay,
                title = p.exercise,
                chips = listOf(
                    com.squeeze.app.ui.components.RecordChip(record, com.squeeze.app.ui.components.ChipKind.GOLD),
                    com.squeeze.app.ui.components.RecordChip(set),
                ),
                trailing = gain?.let { g -> { Text(g, color = com.squeeze.app.ui.theme.Brand.Success, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelLarge) } },
            )
        }
    }
}

/** The navy card behind the newest record. */
private fun Modifier.navyCard(): Modifier = this
    .clip(com.squeeze.app.ui.components.SqueezeShape.Card)
    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.Color(0xFF0B1F4D), androidx.compose.ui.graphics.Color(0xFF081C45))))
