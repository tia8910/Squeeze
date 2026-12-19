package com.squeeze.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.DashboardSummary
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.composition.homeCard
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.coach.Journey
import com.squeeze.core.coach.JourneyStep
import com.squeeze.core.coach.StepId

/**
 * The setup, while it is still open: "YOUR SETUP · 1 OF 3" and the three steps as connected
 * nodes, Scan to Sports to Foods. The current step glows blue, a finished one turns green with
 * a check, and light runs along the link toward the step to do next. Tapping a node runs that
 * step, as the old step card's button did. Nothing once all three are done.
 */
@Composable
fun SetupJourneyCard(journey: Journey, onStep: (StepId) -> Unit, modifier: Modifier = Modifier) {
    if (journey.setupComplete) return
    val current = journey.setup.firstOrNull { !it.done } ?: return
    val reduce = rememberReducedMotion()
    val motion: Pair<State<Float>, State<Float>> = if (reduce) {
        remember { mutableFloatStateOf(0.6f) } to remember { mutableFloatStateOf(0.5f) }
    } else {
        val t = rememberInfiniteTransition(label = "setup")
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "flow") to
            t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    }
    val (flow, glow) = motion
    Column(modifier.homeCard().padding(16.dp)) {
        androidx.compose.material3.Text(
            tr("YOUR SETUP · {0} OF {1}").replace("{0}", "⁦${journey.setupDone + 1}⁩").replace("{1}", "⁦${journey.setup.size}⁩"),
            color = Ink.accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(current.title, color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(current.detail, color = Ink.sub, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                current.action,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .heightIn(min = 48.dp)
                    .pressClickable(shape = SqueezeShape.Pill, role = Role.Button) { onStep(current.id) }
                    .background(Brush.linearGradient(listOf(Brand.Blue, Brand.IconBlueDeep)))
                    .padding(horizontal = 16.dp, vertical = 15.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.Top) {
            journey.setup.forEachIndexed { i, step ->
                SetupNode(i + 1, step, isCurrent = step.id == current.id, glow = glow, onClick = { onStep(step.id) })
                if (i < journey.setup.lastIndex) {
                    val nextStep = journey.setup[i + 1]
                    SetupLink(
                        done = step.done,
                        lit = step.id == current.id || nextStep.id == current.id,
                        flow = flow,
                        modifier = Modifier.weight(1f).padding(top = 23.dp).height(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupNode(number: Int, step: JourneyStep, isCurrent: Boolean, glow: State<Float>, onClick: () -> Unit) {
    val dark = LocalIsDarkTheme.current
    val good = Ink.good
    val blue = Brand.IconBlueLight
    val label = shortLabel(step.id)
    Column(
        Modifier
            .width(64.dp)
            .clip(SqueezeShape.Tile)
            .clickable(role = Role.Button, onClickLabel = tr(step.action), onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = tr(label) + ". " + if (step.done) tr("Done") else tr(step.title)
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val circle = Modifier
            .size(36.dp)
            .then(
                if (isCurrent) {
                    Modifier.drawBehind {
                        val g = glow.value
                        val reach = size.minDimension / 2f + 9.dp.toPx() * (0.6f + 0.4f * g)
                        drawCircle(
                            Brush.radialGradient(listOf(blue.copy(alpha = 0.45f * (0.5f + 0.5f * g)), Color.Transparent), center, reach),
                            radius = reach,
                        )
                    }
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
        Box(
            when {
                step.done -> circle.background(good)
                isCurrent -> circle.background(Brush.linearGradient(listOf(Brand.Blue, Brand.IconBlueDeep)))
                else -> circle.border(1.5.dp, Ink.line, CircleShape)
            },
            contentAlignment = Alignment.Center,
        ) {
            when {
                step.done -> Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (dark) Color(0xFF04261A) else Color.White,
                    modifier = Modifier.size(20.dp),
                )
                else -> androidx.compose.material3.Text(
                    "$number",
                    color = if (isCurrent) Color.White else Ink.mute,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            label,
            color = if (isCurrent || step.done) Ink.text else Ink.mute,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** The link between two nodes; [lit] runs a light along it toward the next step. */
@Composable
private fun SetupLink(done: Boolean, lit: Boolean, flow: State<Float>, modifier: Modifier) {
    val base = if (done) Ink.good.copy(alpha = 0.75f) else Ink.line
    val light = Brand.IconBlueLight
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier) {
        val y = size.height / 2f
        val w = 2.dp.toPx()
        drawLine(base, Offset(0f, y), Offset(size.width, y), w, StrokeCap.Round)
        if (!lit) return@Canvas
        val p = flow.value
        val x = if (rtl) size.width * (1f - p) else size.width * p
        val tail = size.width * 0.35f
        val from = if (rtl) x + tail else x - tail
        val fade = (1f - kotlin.math.abs(p - 0.5f) * 2f).coerceIn(0f, 1f) * 0.6f + 0.4f
        drawLine(
            Brush.linearGradient(listOf(Color.Transparent, light.copy(alpha = 0.9f * fade)), start = Offset(from, y), end = Offset(x, y)),
            Offset(from.coerceIn(0f, size.width), y),
            Offset(x, y),
            w * 1.4f,
            StrokeCap.Round,
        )
        drawCircle(light.copy(alpha = 0.35f * fade), radius = 3.dp.toPx(), center = Offset(x, y))
        drawCircle(Color.White.copy(alpha = fade), radius = 1.4.dp.toPx(), center = Offset(x, y))
    }
}

/**
 * What the latest body read says to work on, and what is already strong; a door to the scan.
 * Nothing until a read names either.
 */
@Composable
fun FocusCard(summary: DashboardSummary, onOpenScan: () -> Unit, modifier: Modifier = Modifier) {
    if (summary.weakPoints.isEmpty() && summary.strengths.isEmpty()) return
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    BrandCard(modifier.fillMaxWidth().pressClickable(onClick = onOpenScan), contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.CenterFocusStrong)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text("FOCUS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = muted)
                Text(
                    summary.weakPoints.takeIf { it.isNotEmpty() }?.joinToString(" · ") ?: "Balanced",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (summary.strengths.isNotEmpty()) {
                    Text("Strong: ${summary.strengths.joinToString()}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun IconBadge(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier
            .size(40.dp)
            .clip(SqueezeShape.Chip)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

/**
 * One coach tip at a time, crossfading to the next every seven seconds or on a tap, timed by a
 * hairline under it. With reduced motion the tips still change, without the fade or the line.
 */
@Composable
fun CoachTipCard(tips: List<String>, modifier: Modifier = Modifier) {
    if (tips.isEmpty()) return
    var index by remember(tips) { androidx.compose.runtime.mutableIntStateOf(0) }
    // The hairline is drawn from an Animatable, so it costs only draw passes.
    val clock = remember(tips) { androidx.compose.animation.core.Animatable(0f) }
    val reduce = rememberReducedMotion()
    androidx.compose.runtime.LaunchedEffect(tips, index) {
        if (tips.size <= 1) return@LaunchedEffect
        clock.snapTo(0f)
        if (reduce) {
            kotlinx.coroutines.delay(TIP_MILLIS.toLong())
        } else {
            clock.animateTo(1f, tween(TIP_MILLIS, easing = LinearEasing))
        }
        index = (index + 1) % tips.size
    }
    val accent = Ink.accent
    Row(
        modifier
            .homeCard()
            .clickable(role = Role.Button, onClickLabel = tr("Next tip")) { index = (index + 1) % tips.size }
            .heightIn(min = 48.dp)
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(SqueezeShape.Chip)
                .background(Brush.linearGradient(listOf(Brand.Blue, Brand.IconBlueDeep))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("Coach tip", color = accent)
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    if (reduce) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        fadeIn(tween(500, delayMillis = 120)) togetherWith fadeOut(tween(320))
                    }
                },
                label = "tip",
            ) { i ->
                Text(tips[i.coerceIn(0, tips.lastIndex)], color = Ink.text, style = MaterialTheme.typography.bodyMedium)
            }
            if (tips.size > 1 && !reduce) {
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .drawBehind {
                            drawRect(accent.copy(alpha = 0.16f))
                            drawRect(accent.copy(alpha = 0.6f), size = androidx.compose.ui.geometry.Size(size.width * clock.value, size.height))
                        },
                )
            }
        }
    }
}

private const val TIP_MILLIS = 7_000

/**
 * The hand-off at the end of a flow: what to do next, one tap away. Shown wherever a step
 * finishes so the user is left knowing where to go.
 */
@Composable
fun NextStepBanner(step: JourneyStep, onGo: () -> Unit, modifier: Modifier = Modifier) {
    BrandRow(modifier = modifier.fillMaxWidth(), onClick = onGo) {
        Column(Modifier.weight(1f)) {
            Text("Next step", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(step.title, style = MaterialTheme.typography.titleSmall)
        }
        Text(
            step.action,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp),
        )
        Chevron(MaterialTheme.colorScheme.primary)
    }
}

private fun shortLabel(id: StepId) = when (id) {
    StepId.AI_SCAN -> "Scan"
    StepId.CHOOSE_SPORTS -> "Sports"
    StepId.PICK_FOODS -> "Foods"
    StepId.TODAYS_SESSION -> "Train"
    StepId.WEEKLY_CHECK_IN -> "Check-in"
}
