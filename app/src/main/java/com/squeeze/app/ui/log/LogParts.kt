package com.squeeze.app.ui.log

import com.squeeze.app.ui.components.SqueezeShape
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.focusRequester
import com.squeeze.app.ui.components.repeatPress
import com.squeeze.core.text.latinDigits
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import com.squeeze.app.ui.motion.goldShimmer
import com.squeeze.app.ui.motion.particles

/** The log's accent: the brand's light blue. Gold is kept for a real record. */
private val Accent = Brand.BlueLight
private val Soft = Color(0xFFC9D6F0)

/** The session's header: the coach on video, the title, a live clock and calories, sets done. */
@Composable
internal fun SessionHero(title: String, startedAt: Long, weightKg: Double, setsDone: Int, setsPlanned: Int) {
    Box(Modifier.fillMaxWidth().height(150.dp).clip(SqueezeShape.Sheet)) {
        com.squeeze.app.ui.components.CoachClip(
            com.squeeze.app.R.raw.coach_pose_front_flexed,
            Modifier.fillMaxSize(),
            poster = com.squeeze.app.R.drawable.coach2_front,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x6607101F), 0.35f to Color.Transparent, 0.65f to Color(0x99081C45), 1f to Color(0xF207101F))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                // A soft shadow keeps the label readable over any part of the photo.
                Text(
                    "TODAY'S SESSION", color = Soft, fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.labelSmall.copy(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(0f, 1.5f), 6f)),
                )
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 2.dp))
                ClockPills(startedAt, weightKg)
            }
            // The session's progress sweeps forward with each set logged.
            if (setsPlanned > 0) Ring(setsDone.toFloat() / setsPlanned, 66.dp, 7.dp, animate = true) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    com.squeeze.app.ui.motion.CountUpInt(setsDone, durationMillis = 600) { shown ->
                        androidx.compose.material3.Text("$shown/$setsPlanned", color = Color.White, fontSize = 17.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light)
                    }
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
internal fun GlassPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        Modifier.clip(SqueezeShape.Pill).background(Color(0x8C07101F)).border(1.dp, Color(0x29FFFFFF), SqueezeShape.Pill).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(14.dp))
        androidx.compose.material3.Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 5.dp))
    }
}

@Composable
private fun Ring(fraction: Float, size: androidx.compose.ui.unit.Dp, stroke: androidx.compose.ui.unit.Dp, animate: Boolean = false, content: @Composable () -> Unit) {
    // Only the session ring animates; the rest ring already moves once a second by itself.
    val swept = if (animate) com.squeeze.app.ui.motion.rememberSweep(fraction, durationMillis = 800) else null
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val f = swept?.value ?: fraction.coerceIn(0f, 1f)
            drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, style = Stroke(w))
            drawArc(Accent, -90f, 360f * f, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** The rest between sets: a panel of light that drains as the time runs out, with Skip. */
@Composable
internal fun RestRing(total: Int, left: Int, next: String?, onSkip: () -> Unit) {
    val still = com.squeeze.app.ui.motion.rememberReducedMotion()
    // Glides from second to second, so the light drains instead of stepping.
    val level by androidx.compose.animation.core.animateFloatAsState(
        left.toFloat() / total.coerceAtLeast(1),
        if (still) androidx.compose.animation.core.snap<Float>() else androidx.compose.animation.core.tween<Float>(1_000, easing = androidx.compose.animation.core.LinearEasing),
        label = "rest level",
    )
    val seconds = com.squeeze.app.ui.motion.rememberSeconds(running = !still)
    val wave = remember { androidx.compose.ui.graphics.Path() }
    // Night blue in both themes, so the rest stands out from the white exercise cards.
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Brand.Navy)
            .drawBehind {
                val edge = size.width * level
                val t = seconds()
                wave.rewind()
                wave.moveTo(0f, 0f)
                var y = 0f
                while (y <= size.height + 8f) {
                    wave.lineTo(edge + if (still) 0f else kotlin.math.sin(y / 26f + t * 4.4f) * 5.dp.toPx(), y)
                    y += 8f
                }
                wave.lineTo(0f, size.height)
                wave.close()
                drawPath(wave, Brush.horizontalGradient(listOf(Brand.BlueDeep, Brand.Blue), 0f, size.width))
            }
            .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Text(
            "${left / 60}:${(left % 60).toString().padStart(2, '0')}",
            color = Color.White, fontSize = 34.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Rest", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                next?.let { com.squeeze.app.i18n.tr("Next: {0}").replace("{0}", it) } ?: com.squeeze.app.i18n.tr("Your next set is ready when the light runs out"),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
            )
        }
        Box(
            Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(SqueezeShape.Pill).clickable(onClick = onSkip).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Skip", color = Color.White, fontWeight = FontWeight.ExtraBold)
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
    val fx = com.squeeze.app.ui.motion.LocalScreenFx.current
    LaunchedEffect(startedAt, total) {
        val counted = secondsLeft > 0
        var beat = secondsLeft <= 3
        var ten = secondsLeft <= 10
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft = left()
            // Called on ten itself, not late: back on the screen at five, it stays quiet.
            if (!ten && secondsLeft in 9..10) {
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
            // Seen from across the gym floor: the screen's edges light up.
            fx.play(com.squeeze.app.ui.motion.Fx.EDGE)
            onDone()
        }
    }
    if (secondsLeft > 0) RestRing(total, secondsLeft, next, onSkip)
}

/** The move being done, moving, and a bar that takes a plate for each set. Without a demo, the bar alone. */
@Composable
private fun MoveStage(name: String, done: Int, planned: Int) {
    val move = name.substringAfter(": ")
    val pictured = com.squeeze.app.ui.components.hasDemo(move)
    Box(Modifier.fillMaxWidth().height(if (pictured) 210.dp else 76.dp).clip(SqueezeShape.Panel).background(Brush.verticalGradient(listOf(Color(0xFF12306A), Color(0xFF050B18))))) {
        if (pictured) {
            com.squeeze.app.ui.components.ExerciseDemo(move, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color(0xF2050B18))))
        }
        SetPlates(done, planned, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp))
    }
}

/** Sets as plates on a bar: solid once logged, an outline while still to do. */
@Composable
private fun SetPlates(done: Int, planned: Int, modifier: Modifier) {
    val count = maxOf(done, planned).coerceIn(1, 10)
    val slide by androidx.compose.animation.core.animateFloatAsState(done.toFloat(), androidx.compose.animation.core.tween(420), label = "plates")
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = com.squeeze.app.i18n.tr("$done of $planned sets done") }) {
        val mid = size.height / 2
        drawRect(Brush.verticalGradient(listOf(Color(0xFFF4F7FC), Color(0xFF5D6880)), mid - 4.dp.toPx(), mid + 4.dp.toPx()), androidx.compose.ui.geometry.Offset(0f, mid - 4.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 8.dp.toPx()))
        val w = 20.dp.toPx()
        val h = 48.dp.toPx()
        val round = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
        repeat(count) { i ->
            val home = 18.dp.toPx() + i * (w + 5.dp.toPx())
            // The newest plate slides in from the end of the bar.
            val on = (slide - i).coerceIn(0f, 1f)
            drawRoundRect(Color(0x99FFFFFF), androidx.compose.ui.geometry.Offset(home, mid - h / 2), androidx.compose.ui.geometry.Size(w, h), round, style = Stroke(1.5.dp.toPx()))
            if (on > 0f) {
                val x = home + (size.width - home) * (1f - on)
                drawRoundRect(
                    Brush.horizontalGradient(listOf(Color(0xFF0B3FA8), Color(0xFF4C8CFF), Color(0xFF1768FF), Color(0xFF0A3690)), x, x + w),
                    androidx.compose.ui.geometry.Offset(x, mid - h / 2), androidx.compose.ui.geometry.Size(w, h), round,
                )
            }
        }
    }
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
    teen: Boolean = false,
    onToggle: () -> Unit,
    onLog: (Double, Int, Int?) -> Unit,
    onDelete: (LoggedSetEntity) -> Unit,
    /** Does another exercise instead, when the machine is taken. */
    onSwap: (String) -> Unit = {},
    /** The stopwatch of a hold started: a rest still counting is over. */
    onHoldStart: () -> Unit = {},
) {
    val dark = LocalIsDarkTheme.current
    val card = if (dark) Brand.DarkCard else Brand.Card
    val line = if (dark) Brand.DarkLine else Brand.Line
    // A tired morning is already in the prescription: one set fewer, one more rep in the tank.
    val p = exercise.prescription
    val done = todays.map { LoggedSet(it.weightKg, it.reps, it.rir) }
    val advice = Coaching.nextSet(done, p, exercise.compound, exercise.lowerBody)
    val finished = todays.size >= p.sets
    // A record against every session before today, not only the last one.
    val newBest = todays.any { exercise.isRecord(it.weightKg, it.reps) }
    val hold = exercise.hold
    val unit = if (hold) com.squeeze.app.i18n.tr("s") else ""
    // Teens leave reps in the tank on every set: the choices start at the teen minimum.
    val minRir = if (teen) com.squeeze.core.model.Teen.MIN_RIR else 0
    val shape = SqueezeShape.Card
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    // Set done burst: when a set is logged here, sparks fly from the exercise's set chip, the
    // chip pops and its ring fills a step. Not when the log reopens with sets already in.
    val sparks = com.squeeze.app.ui.motion.rememberParticleSystem()
    val chipPop = remember { androidx.compose.animation.core.Animatable(1f) }
    val seen = remember(exercise.name) { intArrayOf(todays.size) }
    LaunchedEffect(exercise.name, todays.size) {
        val grew = todays.size > seen[0]
        seen[0] = todays.size
        if (!grew) return@LaunchedEffect
        sparks.burst(count = 26, speed = 560f, radius = 4.5f, gravity = 520f, lifeSeconds = 0.75f)
        chipPop.snapTo(1.28f)
        chipPop.animateTo(1f, com.squeeze.app.ui.motion.MotionSpec.popSpring())
    }
    val chipFill = com.squeeze.app.ui.motion.rememberSweep(todays.size.toFloat() / p.sets.coerceAtLeast(1), durationMillis = 700)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(card)
            .border(if (open) 1.5.dp else 1.dp, if (open) Accent.copy(alpha = 0.7f) else line, shape),
    ) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .particles(sparks)
                    .size(28.dp)
                    .graphicsLayer {
                        scaleX = chipPop.value
                        scaleY = chipPop.value
                    }
                    // The chip's ring fills one step per set, before the chip turns done.
                    .drawBehind {
                        val f = chipFill.value
                        if (f > 0f && !finished) {
                            val w = 2.5.dp.toPx()
                            drawArc(
                                Accent,
                                -90f,
                                360f * f,
                                false,
                                topLeft = androidx.compose.ui.geometry.Offset(-w * 1.4f, -w * 1.4f),
                                size = androidx.compose.ui.geometry.Size(size.width + w * 2.8f, size.height + w * 2.8f),
                                style = Stroke(w, cap = StrokeCap.Round),
                            )
                        }
                    }
                    .clip(CircleShape)
                    .background(
                        when {
                            finished -> Brand.Success
                            open -> Accent
                            else -> line
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (finished) com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, Color(0xFF07101F), 18.dp) else androidx.compose.material3.Text(
                    "${index + 1}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (finished || open) Color(0xFF07101F) else MaterialTheme.colorScheme.onSurface,
                )
            }
            // Closed, the move's photo: the open card already shows it moving.
            if (!open) com.squeeze.app.ui.training.MoveThumb(exercise.name, 56.dp, Modifier.padding(start = 12.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(exercise.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    if (todays.isNotEmpty()) {
                        // Beyond the plan reads as extra sets, not "3 of 2".
                        val extra = todays.size - p.sets
                        if (extra > 0) {
                            com.squeeze.app.i18n.tr("{0} sets · {1} extra").replace("{0}", "⁦${todays.size}⁩").replace("{1}", "⁦$extra⁩")
                        } else {
                            com.squeeze.app.i18n.tr("{0} of {1} sets").replace("{0}", "⁦${todays.size}⁩").replace("{1}", "⁦${p.sets}⁩")
                        } + (todays.maxByOrNull { it.weightKg * (1 + it.reps / 30.0) }?.takeIf { it.weightKg > 0 }?.let { b ->
                            " · " + com.squeeze.app.i18n.tr("best") + " ⁦${if (b.weightKg % 1.0 == 0.0) b.weightKg.toInt() else b.weightKg} kg × ${b.reps}⁩"
                        } ?: "")
                    } else {
                        "⁦${p.sets} × ${p.reps.first} " + com.squeeze.app.i18n.tr("to") + " ${p.reps.last}$unit⁩" + (exercise.lastSets.takeIf { it.isNotEmpty() }?.let { " · " + com.squeeze.app.i18n.tr("last") + " ⁦" + it.joinToString(", ") { s -> "${s.reps}$unit" } + "⁩" } ?: "")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (newBest) {
                // Gold for a real record, in the ink that reads on a white card too.
                val gold = com.squeeze.app.ui.components.Ink.gold
                // A gold light runs across the badge and a few gold sparks fly, once, as it lands.
                val goldSparks = com.squeeze.app.ui.motion.rememberParticleSystem(cap = 30)
                LaunchedEffect(Unit) {
                    delay(250)
                    goldSparks.burst(count = 16, colors = com.squeeze.app.ui.motion.MotionColors.GoldSparks, speed = 340f, radius = 3.5f, gravity = 300f, lifeSeconds = 0.9f)
                }
                Text(
                    "★ New best",
                    color = gold,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier
                        .particles(goldSparks)
                        .clip(SqueezeShape.Pill)
                        .goldShimmer(sweeps = 2)
                        .border(1.dp, gold, SqueezeShape.Pill)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        if (!open) return@Column

        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MoveStage(exercise.name, todays.size, p.sets)
            // The coach's call for this set.
            Row(
                Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Color(0x241768FF)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(LineIcons.Bolt, contentDescription = null, tint = com.squeeze.app.ui.components.Ink.accent, modifier = Modifier.size(16.dp))
                Text(
                    when {
                        // A hold is timed: the call is in seconds, not reps.
                        hold && finished -> com.squeeze.app.i18n.tr("That's your {0} holds, done.").replace("{0}", "${p.sets}")
                        hold -> com.squeeze.app.i18n.tr("Hold for {0} to {1} seconds, then rest.").replace("{0}", "${p.reps.first}").replace("{1}", "${p.reps.last}")
                        todays.isEmpty() -> exercise.suggestion.reason
                        else -> advice.text
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            // Before the first set only: a card with sets on it keeps its exercise.
            if (todays.isEmpty() && exercise.swaps.isNotEmpty()) {
                com.squeeze.app.ui.components.SwapRow(exercise.swaps, onSwap)
            }
            val startKg = advice.weightKg ?: exercise.suggestion.weightKg ?: exercise.lastSets.maxOfOrNull { it.weightKg } ?: 0.0
            // The first set ever is done at the top of the range, as the coach's line above asks.
            val firstTime = todays.isEmpty() && exercise.lastSets.isEmpty()
            var kg by remember(exercise.name, todays.size) { mutableDoubleStateOf(startKg) }
            var reps by remember(exercise.name, todays.size) { mutableIntStateOf(if (hold) p.reps.first.coerceAtLeast(5) else if (firstTime) p.reps.last else advice.reps.coerceAtLeast(1)) }
            var rir by remember(exercise.name, todays.size, teen) { mutableIntStateOf(p.rir.coerceIn(minRir, 3)) }
            val repStep = if (hold) 5 else 1
            // A hold is timed right here, and its seconds fill in below.
            if (hold) HoldTimer(exercise.name, "${exercise.name} ${todays.size}", p.reps, onStart = onHoldStart) { reps = it.coerceIn(1, MOST_REPS) }
            val step = Coaching.increment(exercise.compound, exercise.lowerBody)
            // A barbell lift shows its bar, loaded with the plates to put on it.
            if (!hold && weightHint(exercise.name) == WHOLE_BAR) {
                com.squeeze.app.ui.motion.Barbell(kg, todays.size, Modifier.fillMaxWidth().height(104.dp))
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!hold) Stepper(com.squeeze.app.i18n.tr("KG"), if (kg % 1.0 == 0.0) kg.toInt().toString() else "%.1f".format(java.util.Locale.ENGLISH, kg), Modifier.weight(1f), { haptics.tick(); kg = (kg - step).coerceAtLeast(0.0) }, { haptics.tick(); kg = (kg + step).coerceAtMost(MOST_KG) }, decimals = true) { kg = it.coerceIn(0.0, MOST_KG) }
                    Stepper(com.squeeze.app.i18n.tr(if (hold) "SECONDS" else "REPS"), reps.toString(), Modifier.weight(1f), { haptics.tick(); reps = (reps - repStep).coerceAtLeast(1) }, { haptics.tick(); reps = (reps + repStep).coerceAtMost(MOST_REPS) }, decimals = false) { reps = it.toInt().coerceIn(1, MOST_REPS) }
                }
            }
            // What the number under KG means for this move, so it is entered the same way every time.
            if (!hold) weightHint(exercise.name)?.let { hint ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
            }
            Text("REPS LEFT IN THE TANK", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (minRir..3).forEach { r ->
                    val on = rir == r
                    androidx.compose.material3.Text(
                        if (r == 3) "3+" else "$r",
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        // 48dp tall: an easy target mid-workout, the number centred in it.
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).clip(SqueezeShape.Chip)
                            .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(line.copy(alpha = 0.5f), line.copy(alpha = 0.5f))))
                            .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { if (rir != r) haptics.tick(); rir = r }
                            .wrapContentHeight(Alignment.CenterVertically),
                    )
                }
            }
            com.squeeze.app.ui.components.PrimaryButton(
                text = if (finished) com.squeeze.app.i18n.tr("Log an extra set") else com.squeeze.app.i18n.tr("Log set {0}").replace("{0}", "⁦${todays.size + 1}/${p.sets}⁩"),
                // A firm buzz: the set is in, without looking at the screen.
                onClick = { haptics.confirm(); onLog(if (hold) 0.0 else kg, reps, rir) },
            )
            todays.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Text(
                        "${i + 1}.  " + when {
                            s.weightKg > 0 -> "⁦${if (s.weightKg % 1.0 == 0.0) s.weightKg.toInt() else s.weightKg} kg × ${s.reps}⁩"
                            hold -> "⁦${s.reps}⁩ " + com.squeeze.app.i18n.tr("seconds")
                            else -> "⁦${s.reps}⁩ " + com.squeeze.app.i18n.tr("reps")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(SqueezeShape.Pill).clickable { haptics.reject(); onDelete(s) }.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Remove", color = com.squeeze.app.ui.components.Ink.accent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Stepper(label: String, value: String, modifier: Modifier, onMinus: () -> Unit, onPlus: () -> Unit, decimals: Boolean, onType: (Double) -> Unit) {
    var typing by remember { mutableStateOf(false) }
    if (typing) TypeNumber(label, value, decimals, onDone = { typing = false; onType(it) }, onDismiss = { typing = false })
    val dark = LocalIsDarkTheme.current
    val line = if (dark) Brand.DarkLine else Brand.Line
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.material3.Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // The value sits above its buttons, so two 48dp buttons and a long weight like 102.5
        // all fit in half the card's width.
        Column(
            Modifier.padding(top = 6.dp).fillMaxWidth().clip(SqueezeShape.Panel).border(1.dp, line, SqueezeShape.Panel).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.material3.Text(value, fontSize = 32.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light, textAlign = TextAlign.Center, maxLines = 1,
                // Tapped, the number is typed: the first set of a new lift is one tap, not forty.
                modifier = Modifier.fillMaxWidth().clip(SqueezeShape.Tile).clickable(onClickLabel = com.squeeze.app.i18n.tr("Type it"), role = androidx.compose.ui.semantics.Role.Button) { typing = true })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StepButton("−", com.squeeze.app.i18n.tr("Less") + ", $label", onMinus)
                StepButton("+", com.squeeze.app.i18n.tr("More") + ", $label", onPlus)
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)).repeatPress(label, onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** A weight or a rep count typed in, with the number already selected so typing replaces it. */
@Composable
private fun TypeNumber(label: String, value: String, decimals: Boolean, onDone: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(0, value.length))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val number = text.text.replace(',', '.').latinDigits().toDoubleOrNull()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { androidx.compose.material3.Text(label) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { t -> if (t.text.length <= 5 && t.text.all { it.isDigit() || (decimals && (it == '.' || it == ',')) }) text = t },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = if (decimals) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Number,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { number?.let(onDone) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { number?.let(onDone) }, enabled = number != null) { Text("Done") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val MOST_KG = 500.0
private const val MOST_REPS = 600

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

private const val WHOLE_BAR = "Whole bar with plates"

/**
 * How the weight is entered for [name]: the whole bar with plates, one dumbbell, the stack, or
 * the extra weight on a bodyweight move. Null when the kind of equipment is not known.
 */
internal fun weightHint(name: String): String? {
    val equipment = com.squeeze.core.program.ExerciseLibrary.named(name)?.equipment
        ?: if (com.squeeze.core.workout.EquipmentCatalog.ALL.any { it.exercise == name }) com.squeeze.core.program.Equipment.MACHINE else null
    val n = name.lowercase()
    val kind = equipment ?: when {
        "dumbbell" in n -> com.squeeze.core.program.Equipment.DUMBBELL
        "barbell" in n || "bench press" in n || "deadlift" in n || "squat" in n -> com.squeeze.core.program.Equipment.BARBELL
        "cable" in n || "machine" in n || "pulldown" in n || "pushdown" in n -> com.squeeze.core.program.Equipment.MACHINE
        else -> return null
    }
    return when (kind) {
        com.squeeze.core.program.Equipment.BARBELL -> WHOLE_BAR
        com.squeeze.core.program.Equipment.DUMBBELL -> "One dumbbell"
        com.squeeze.core.program.Equipment.MACHINE, com.squeeze.core.program.Equipment.CABLE -> "Stack weight"
        com.squeeze.core.program.Equipment.BODYWEIGHT -> "Extra weight only, 0 for none"
    }
}
