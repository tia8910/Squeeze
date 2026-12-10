package com.squeeze.app.ui.log

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.db.LoggedSetEntity
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.workout.Coaching
import com.squeeze.core.workout.LoggedSet
import kotlinx.coroutines.delay

private val Gold = Color(0xFFF5C55E)
private val Soft = Color(0xFFC9D6F0)

/** The session's header: the coach on video, the title, a live clock and calories, sets done. */
@Composable
internal fun SessionHero(title: String, startedAt: Long, weightKg: Double, setsDone: Int, setsPlanned: Int) {
    Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(26.dp))) {
        com.squeeze.app.ui.components.CoachClip(
            com.squeeze.app.R.raw.coach_pose_front_flexed,
            Modifier.fillMaxSize(),
            poster = com.squeeze.app.R.drawable.coach2_front,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x6607101F), 0.35f to Color.Transparent, 0.65f to Color(0x99081C45), 1f to Color(0xF207101F))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                // A soft shadow keeps the gold label readable over any part of the photo.
                Text(
                    "TODAY'S SESSION", color = Gold, fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.labelSmall.copy(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(0f, 1.5f), 6f)),
                )
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 2.dp))
                ClockPills(startedAt, weightKg)
            }
            if (setsPlanned > 0) Ring(setsDone.toFloat() / setsPlanned, 66.dp, 7.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text("$setsDone/$setsPlanned", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("sets", color = Soft, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** The live clock and calories: the only part of the hero that redraws every second. */
@Composable
private fun ClockPills(startedAt: Long, weightKg: Double) {
    val seconds = rememberSessionSeconds(startedAt)
    val kcal = if (seconds >= 60) {
        com.squeeze.core.workout.ActivityCalories.netKcal(
            com.squeeze.core.workout.Sport.STRENGTH,
            com.squeeze.core.workout.Intensity.MODERATE,
            seconds / 60,
            weightKg,
        )
    } else {
        0
    }
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GlassPill(LineIcons.Clock, "⁦%d:%02d⁩".format(java.util.Locale.ENGLISH, seconds / 60, seconds % 60))
        GlassPill(LineIcons.Flame, "⁦$kcal⁩ " + com.squeeze.app.i18n.tr("kcal"))
    }
}

@Composable
private fun GlassPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color(0x8C07101F)).border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Gold, modifier = Modifier.size(14.dp))
        androidx.compose.material3.Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 5.dp))
    }
}

@Composable
private fun Ring(fraction: Float, size: androidx.compose.ui.unit.Dp, stroke: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, style = Stroke(w))
            drawArc(Gold, -90f, 360f * fraction.coerceIn(0f, 1f), false, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** The rest between sets: a gold ring counting down, with Skip. */
@Composable
internal fun RestRing(total: Int, left: Int, next: String?, onSkip: () -> Unit) {
    // Night blue in both themes, so the rest stands out from the white exercise cards.
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.Navy).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(left.toFloat() / total.coerceAtLeast(1), 48.dp, 5.dp) {
            androidx.compose.material3.Text(
                "${left / 60}:${(left % 60).toString().padStart(2, '0')}",
                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Rest", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                next?.let { com.squeeze.app.i18n.tr("Next: {0}").replace("{0}", it) } ?: com.squeeze.app.i18n.tr("Your next set is ready when the ring closes"),
                color = Soft,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
            )
        }
        Box(
            Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(50)).clickable(onClick = onSkip).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Skip", color = Brand.BlueLight, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/**
 * The rest after a set, counted from [startedAt] ([android.os.SystemClock.elapsedRealtime]
 * milliseconds) so a rotation or a trip away keeps the time left. Gone once it reaches 0.
 */
@Composable
internal fun RestTimer(total: Int, startedAt: Long, next: String?, onSkip: () -> Unit, onDone: () -> Unit = {}, onTen: () -> Unit = {}) {
    fun left() = (total - ((android.os.SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()).coerceIn(0, total)
    var secondsLeft by remember(startedAt, total) { mutableIntStateOf(left()) }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(startedAt, total) {
        val counted = secondsLeft > 0
        var beat = secondsLeft <= 3
        var ten = secondsLeft <= 10
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft = left()
            if (!ten && secondsLeft in 4..10) {
                ten = true
                onTen()
            }
            // Three seconds out: three heartbeats lead into the bell.
            if (!beat && secondsLeft in 1..3) {
                beat = true
                com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.COUNTDOWN)
            }
        }
        // Rest ran out while it was on screen: one ring of the bell. Skipping it is quiet.
        if (counted) {
            com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.BELL)
            onDone()
        }
    }
    if (secondsLeft > 0) RestRing(total, secondsLeft, next, onSkip)
}

/**
 * One exercise as a card: closed it shows its number, name and plan; open it shows the coach's
 * call for the next set, big steppers for weight and reps, reps in the tank, and Log set.
 */
@Composable
internal fun ExerciseAccordion(
    index: Int,
    exercise: ExerciseEntry,
    todays: List<LoggedSetEntity>,
    open: Boolean,
    onToggle: () -> Unit,
    onLog: (Double, Int, Int?) -> Unit,
    onDelete: (LoggedSetEntity) -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val card = if (dark) Brand.DarkCard else Brand.Card
    val line = if (dark) Brand.DarkLine else Brand.Line
    // A tired morning is already in the prescription: one set fewer, one more rep in the tank.
    val p = exercise.prescription
    val done = todays.map { LoggedSet(it.weightKg, it.reps, it.rir) }
    val advice = Coaching.nextSet(done, p, exercise.compound, exercise.lowerBody)
    val finished = todays.size >= p.sets
    val best = exercise.lastSets.maxOfOrNull { it.weightKg * 100 + it.reps } ?: Double.MAX_VALUE
    val newBest = exercise.lastSets.isNotEmpty() && todays.any { it.weightKg * 100 + it.reps > best }
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(card)
            .border(if (open) 1.5.dp else 1.dp, if (open) Gold.copy(alpha = 0.6f) else line, shape),
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(
                    when {
                        finished -> Brand.Success
                        open -> Gold
                        else -> line
                    },
                ),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    if (finished) "✓" else "${index + 1}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (finished || open) Color(0xFF07101F) else MaterialTheme.colorScheme.onSurface,
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(exercise.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                Text(
                    if (todays.isNotEmpty()) {
                        com.squeeze.app.i18n.tr("{0} of {1} sets").replace("{0}", "⁦${todays.size}⁩").replace("{1}", "⁦${p.sets}⁩")
                    } else {
                        "⁦${p.sets} × ${p.reps.first}–${p.reps.last}⁩" + (exercise.lastSets.takeIf { it.isNotEmpty() }?.let { " · " + com.squeeze.app.i18n.tr("last") + " ⁦" + it.joinToString(", ") { s -> s.reps.toString() } + "⁩" } ?: "")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (newBest) {
                Text(
                    "★ New best",
                    color = Gold,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Gold.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        if (!open) return@Column

        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // The coach's call for this set.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x241768FF)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(LineIcons.Bolt, contentDescription = null, tint = Gold, modifier = Modifier.size(16.dp))
                Text(
                    if (todays.isEmpty()) exercise.suggestion.reason else advice.text,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            val startKg = advice.weightKg ?: exercise.suggestion.weightKg ?: exercise.lastSets.maxOfOrNull { it.weightKg } ?: 0.0
            var kg by remember(exercise.name, todays.size) { mutableDoubleStateOf(startKg) }
            var reps by remember(exercise.name, todays.size) { mutableIntStateOf(advice.reps.coerceAtLeast(1)) }
            var rir by remember(exercise.name, todays.size) { mutableIntStateOf(p.rir.coerceIn(0, 3)) }
            val step = Coaching.increment(exercise.compound, exercise.lowerBody)
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stepper(com.squeeze.app.i18n.tr("KG"), if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(java.util.Locale.ENGLISH, kg), Modifier.weight(1f), { kg = (kg - step).coerceAtLeast(0.0) }, { kg += step })
                    Stepper(com.squeeze.app.i18n.tr("REPS"), reps.toString(), Modifier.weight(1f), { reps = (reps - 1).coerceAtLeast(1) }, { reps += 1 })
                }
            }
            Text("REPS LEFT IN THE TANK", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..3).forEach { r ->
                    val on = rir == r
                    androidx.compose.material3.Text(
                        if (r == 3) "3+" else "$r",
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(line.copy(alpha = 0.5f), line.copy(alpha = 0.5f))))
                            .clickable { rir = r }.padding(vertical = 9.dp),
                    )
                }
            }
            com.squeeze.app.ui.components.PrimaryButton(
                text = if (finished) com.squeeze.app.i18n.tr("Log an extra set") else com.squeeze.app.i18n.tr("Log set {0}").replace("{0}", "⁦${todays.size + 1}/${p.sets}⁩"),
                onClick = { onLog(kg, reps, rir) },
            )
            todays.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Text(
                        "${i + 1}.  " + (if (s.weightKg > 0) "⁦${if (s.weightKg % 1.0 == 0.0) s.weightKg.toInt() else s.weightKg} kg × ${s.reps}⁩" else "⁦${s.reps}⁩ " + com.squeeze.app.i18n.tr("reps")),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Undo", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onDelete(s) }.padding(6.dp))
                }
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, modifier: Modifier, onMinus: () -> Unit, onPlus: () -> Unit) {
    val dark = LocalIsDarkTheme.current
    val line = if (dark) Brand.DarkLine else Brand.Line
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // The value sits above its buttons, so two 48dp buttons and a long weight like 102.5
        // all fit in half the card's width.
        Column(
            Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, line, RoundedCornerShape(18.dp)).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.material3.Text(value, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StepButton("−", onMinus)
                StepButton("+", onPlus)
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** Seconds since [startedAt] ([android.os.SystemClock.elapsedRealtime] milliseconds), ticking. */
@Composable
internal fun rememberSessionSeconds(startedAt: Long): Int {
    fun now() = ((android.os.SystemClock.elapsedRealtime() - startedAt) / 1000).toInt().coerceAtLeast(0)
    var secs by remember(startedAt) { mutableIntStateOf(now()) }
    LaunchedEffect(startedAt) {
        while (true) {
            secs = now()
            delay(1000)
        }
    }
    return secs
}
