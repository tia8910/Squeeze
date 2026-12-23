package com.squeeze.app.ui.training

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.motion.pressClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.VolumeRow
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.DisciplineKind
import com.squeeze.core.workout.HybridWeek
import com.squeeze.core.workout.PlannedDay
import com.squeeze.core.workout.PlannedSession

/** Train's accent: the brand blues, so every tab reads as one product. */
internal val TrainViolet = Color(0xFF36A0FF)
internal val TrainVioletDeep = Color(0xFF0757EA)

private val AR_DAYS = listOf("اتنين", "تلات", "أربع", "خميس", "جمعة", "سبت", "حد")
private val EN_DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

internal fun dayShort(index: Int): String = if (Translator.arabic) AR_DAYS[index] else EN_DAYS[index]

/** The sport's line glyph, in place of an emoji. */
internal fun Discipline.icon(): androidx.compose.ui.graphics.vector.ImageVector = SportIcons.of(this)

/** "3 × 8 to 12", or "3 × 20 to 40 s" for a hold. */
internal fun prescriptionLabel(name: String, p: com.squeeze.core.workout.Prescription): String {
    val unit = if (p.hold || com.squeeze.app.ui.log.isHold(name)) " " + com.squeeze.app.i18n.tr("s") else ""
    return "${p.sets} × ${p.reps.first} " + com.squeeze.app.i18n.tr("to") + " ${p.reps.last}$unit"
}

/** Short names for the tiles; the full label stays in the catalogue for everywhere else. */
internal fun Discipline.short(): String = when (this) {
    Discipline.MARTIAL_ARTS -> "Boxing"
    Discipline.TEAM_SPORTS -> "Football"
    Discipline.RACKET -> "Padel"
    else -> label
}

@Composable
private fun muted() = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted

@Composable
private fun cardFill() = if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card

@Composable
private fun cardLine() = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line

@Composable
internal fun SectionKey(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.4.sp,
        color = muted(),
        modifier = modifier.padding(top = 18.dp, bottom = 10.dp),
    )
}

/** Selected look shared by every choice on the setup screen. */
@Composable
private fun Modifier.choice(selected: Boolean, shape: RoundedCornerShape, onClick: () -> Unit): Modifier {
    val lift by animateFloatAsState(if (selected) 1.03f else 1f, label = "lift")
    return this
        .scale(lift)
        .clip(shape)
        .background(
            if (selected) Brush.linearGradient(listOf(TrainViolet.copy(alpha = 0.55f), TrainVioletDeep.copy(alpha = 0.35f)))
            else Brush.linearGradient(listOf(cardFill(), cardFill())),
        )
        .border(1.dp, if (selected) TrainViolet.copy(alpha = 0.8f) else cardLine(), shape)
        .clickable(onClick = onClick)
}

/** Every sport as a tile, four to a row. */
@Composable
internal fun SportGrid(selected: Set<Discipline>, onToggle: (Discipline) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Discipline.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { d ->
                    Column(
                        Modifier
                            .weight(1f)
                            .choice(d in selected, SqueezeShape.Panel) { onToggle(d) }
                            .padding(vertical = 10.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        androidx.compose.material3.Icon(d.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(24.dp))
                        Text(
                            d.short(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                repeat(4 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** One to seven, as circles; the chosen number grows, the ones below it fill in. */
@Composable
internal fun DaysPicker(days: Int, onPick: (Int) -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            (1..7).forEach { d ->
                val bg by animateColorAsState(
                    when {
                        d == days -> MaterialTheme.colorScheme.onBackground
                        d < days -> TrainViolet.copy(alpha = 0.35f)
                        else -> cardFill()
                    },
                    label = "day",
                )
                Box(
                    Modifier
                        .size(42.dp)
                        .scale(if (d == days) 1.12f else 1f)
                        .clip(CircleShape)
                        .background(bg)
                        .border(1.dp, if (d > days) cardLine() else Color.Transparent, CircleShape)
                        .clickable { onPick(d) },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text(
                        "$d",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = if (d == days) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
    }
}

/** Experience as three cards with a rising bar each. */
@Composable
internal fun ExperiencePicker(age: TrainingAge, onPick: (TrainingAge) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TrainingAge.entries.forEachIndexed { i, a ->
            Column(
                Modifier
                    .weight(1f)
                    .choice(a == age, SqueezeShape.Panel) { onPick(a) }
                    .padding(12.dp),
            ) {
                Row(Modifier.height(18.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(8, 13, 18).forEachIndexed { b, h ->
                        Box(
                            Modifier
                                .width(6.dp)
                                .height(h.dp)
                                .clip(SqueezeShape.Tiny)
                                .background(MaterialTheme.colorScheme.onBackground.copy(alpha = if (b <= i) 1f else 0.2f)),
                        )
                    }
                }
                Text(
                    when (a) {
                        TrainingAge.NOVICE -> "Novice"
                        TrainingAge.INTERMEDIATE -> "Intermediate"
                        TrainingAge.ADVANCED -> "Advanced"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    when (a) {
                        TrainingAge.NOVICE -> "Under a year"
                        TrainingAge.INTERMEDIATE -> "1 to 3 years"
                        TrainingAge.ADVANCED -> "3+ years"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = muted(),
                )
            }
        }
    }
}

/** When they train, as tiles with the hours beneath. */
@Composable
internal fun TimePicker(time: com.squeeze.core.coach.TrainingTime?, onPick: (com.squeeze.core.coach.TrainingTime) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        com.squeeze.core.coach.TrainingTime.entries.forEach { t ->
            val on = t == time
            Column(
                Modifier
                    .width(92.dp)
                    .clip(SqueezeShape.Tile)
                    .background(if (on) MaterialTheme.colorScheme.onBackground else cardFill())
                    .border(1.dp, if (on) Color.Transparent else cardLine(), SqueezeShape.Tile)
                    .clickable { onPick(t) }
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.material3.Icon(
                    SportIcons.of(t),
                    contentDescription = null,
                    tint = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    t.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    t.window,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (on) MaterialTheme.colorScheme.background.copy(alpha = 0.7f) else muted(),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Sets done this week against the plan, priorities in the deeper blue. */
@Composable
internal fun VolumeBars(rows: List<VolumeRow>) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(cardFill())
            .border(1.dp, cardLine(), SqueezeShape.Card)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("This week's sets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
        rows.forEach { row ->
            val target = row.planned.coerceAtLeast(1)
            val frac = (row.done.toFloat() / target).coerceIn(0f, 1f)
            val full = row.done >= row.planned && row.planned > 0
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    muscleLabel(row.group) + if (row.weakPoint) " · " + com.squeeze.app.i18n.tr("priority") else "",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.width(128.dp),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(SqueezeShape.Pill)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
                ) {
                    // Fills to the week's sets in the draw phase, no relayout per frame.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .animatedBar(
                                frac,
                                when {
                                    full -> Brush.horizontalGradient(listOf(Brand.Success, Brand.Success))
                                    row.weakPoint -> Brush.horizontalGradient(listOf(Brand.Blue, Brand.BlueLight))
                                    else -> Brush.horizontalGradient(listOf(Brand.IconBlueLight, Brand.IconBlueLight))
                                },
                            ),
                    )
                }
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    com.squeeze.app.ui.motion.CountUpInt(row.done) { shown ->
                        androidx.compose.material3.Text(
                            "$shown/${row.planned}" + if (full) " ✓" else "",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A muscle group's name in the app's language. Written out per group rather than looked up,
 * because "Back" alone translates as the word for going back.
 */
internal fun muscleLabel(group: com.squeeze.core.program.MuscleGroup): String {
    val ar = com.squeeze.app.i18n.Translator.arabic
    return when (group) {
        com.squeeze.core.program.MuscleGroup.CHEST -> if (ar) "صدر" else "Chest"
        com.squeeze.core.program.MuscleGroup.BACK -> if (ar) "ضهر" else "Back"
        com.squeeze.core.program.MuscleGroup.QUADS -> if (ar) "فخد أمامي" else "Quads"
        com.squeeze.core.program.MuscleGroup.HAMSTRINGS -> if (ar) "فخد خلفي" else "Hamstrings"
        com.squeeze.core.program.MuscleGroup.GLUTES -> if (ar) "مؤخرة" else "Glutes"
        com.squeeze.core.program.MuscleGroup.SHOULDERS -> if (ar) "كتف" else "Shoulders"
        com.squeeze.core.program.MuscleGroup.BICEPS -> if (ar) "باي" else "Biceps"
        com.squeeze.core.program.MuscleGroup.TRICEPS -> if (ar) "تراي" else "Triceps"
        com.squeeze.core.program.MuscleGroup.CALVES -> if (ar) "سمانة" else "Calves"
        com.squeeze.core.program.MuscleGroup.ABS -> if (ar) "بطن" else "Abs"
    }
}
