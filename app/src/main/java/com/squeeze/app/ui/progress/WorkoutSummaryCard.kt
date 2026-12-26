package com.squeeze.app.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.StatRow
import com.squeeze.app.ui.components.StatTile
import com.squeeze.core.workout.ExerciseSummary
import com.squeeze.core.workout.WorkoutSummary
import kotlin.math.roundToInt

/**
 * Today's workout at a glance: sets, calories burned, records, and every exercise against the
 * last time it was trained, with what to aim for next time.
 *
 * @param kcal calories the session burned, when known; otherwise the number of exercises shows
 * @param next next session's target on each exercise, by name
 */
@Composable
fun WorkoutSummaryCard(
    summary: WorkoutSummary,
    modifier: Modifier = Modifier,
    kcal: Int? = null,
    next: Map<String, String> = emptyMap(),
) {
    if (summary.exercises.isEmpty()) return
    BrandCard(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("TODAY'S WORKOUT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = com.squeeze.app.ui.components.Ink.accent)
            StatRow {
                StatTile("${summary.totalSets}", "Sets", Modifier.weight(1f))
                if (kcal != null) {
                    StatTile("$kcal", "kcal burned", Modifier.weight(1f), tinted = true)
                } else {
                    val n = summary.exercises.size
                    StatTile("$n", if (n == 1) "Exercise" else "Exercises", Modifier.weight(1f), tinted = true)
                }
                // A lift logged for the first time has nothing to beat yet: count it as new, not as no record.
                val firsts = summary.exercises.count { it.previous == null }
                if (summary.records.isEmpty() && firsts > 0) {
                    StatTile("$firsts", if (firsts == 1) "New lift" else "New lifts", Modifier.weight(1f))
                } else {
                    StatTile("${summary.records.size}", if (summary.records.size == 1) "Record" else "Records", Modifier.weight(1f))
                }
            }
            summary.exercises.forEachIndexed { i, ex ->
                if (i > 0) HorizontalDivider()
                ExerciseLine(ex, next[ex.exercise])
            }
        }
    }
}

@Composable
private fun ExerciseLine(ex: ExerciseSummary, next: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row {
            Text(ex.exercise, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (ex.personalRecord) {
                Text("★ New best", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = com.squeeze.app.ui.components.Ink.gold)
            }
        }
        val best = ex.today.bestSet
        Text(
            "${ex.today.sets.size} sets · best ${kg(best.weightKg)} kg × ${best.reps} · est. max ${ex.today.estimatedMax.roundToInt()} kg" +
                ex.maxChangePercent.signed(),
            style = MaterialTheme.typography.bodySmall,
        )
        if (next != null) {
            Text(
                "Next time: $next",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = com.squeeze.app.ui.components.Ink.accent,
            )
        } else {
            Text(
                if (ex.previous != null) "Compared with last time" else "First time logged",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Double?.signed(): String = this?.let { " (${if (it >= 0) "+" else ""}${it.roundToInt()}%)" }.orEmpty()

internal fun kg(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
