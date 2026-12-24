package com.squeeze.app.ui.composition

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.CountUp
import com.squeeze.app.ui.motion.attentionPulse
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.motion.rememberSweep
import com.squeeze.core.bodycomp.GoalProgress
import com.squeeze.core.bodycomp.GoalVerdict
import com.squeeze.core.bodycomp.PersonalCalibration
import com.squeeze.core.trend.TrendPoint
import kotlin.math.abs

// The hero is a dark navy surface in both themes, so its words are always light.
private val HeroWhite = Color.White
private val HeroSub = Color(0xFFC9D6F0)
private val HeroMute = Color(0xFFA3B6DA)
private val HeroBlue = Color(0xFF1768FF)
private val HeroBlueLight = Color(0xFF36A0FF)
private val HeroIce = Color(0xFF9CCBFF)
private val HeroNavyInk = Color(0xFF0B1B3F)

/**
 * The living hero, first on the home and edge to edge: the coach read by a line of light, body fat
 * large below him, the way to the goal as a line of light, and the one next action as a white pill at the
 * foot. With no reading yet the pill starts the first scan.
 */
@Composable
internal fun LivingHero(
    latest: TrendPoint?,
    startLevel: Double?,
    target: Double?,
    goalProgress: GoalProgress?,
    weightKg: Double?,
    leanKg: Double?,
    daysSinceScan: Long?,
    calibration: PersonalCalibration,
    teen: Boolean,
    actions: HomeActions,
    onStartScan: () -> Unit,
    modifier: Modifier = Modifier,
    /** With no estimate yet: what is missing, when entries exist but none gives body fat. */
    emptyLine: String? = null,
    /** What today's call is decided from; without it the action follows the time of day. */
    facts: com.squeeze.core.brain.BrainFacts? = null,
    /** The last scan's strong muscles and the ones to build, coloured on the coach. */
    points: BodyPoints = BodyPoints(),
    /** How far the list has scrolled, read while drawing: the coach drifts slower than the page. */
    scrolled: () -> Int = { 0 },
    /** The user's own photo in place of the coach; null hides the button for it. */
    self: SelfControl? = null,
) {
    val goal = target?.takeIf { !teen }
    val pick = if (latest == null) {
        NextPick(
            com.squeeze.app.ui.components.LineIcons.Scan,
            "YOUR FIRST SCAN",
            "Your body fat in one minute",
            "One photo and your weight",
            if (emptyLine != null) "Scan now" else "Start your first scan",
            onStartScan,
        )
    } else {
        val now = facts?.now(androidx.compose.ui.platform.LocalContext.current)
        if (now == null) {
            nextPick(daysSinceScan, actions)
        } else {
            callPick(remember(now) { com.squeeze.core.brain.CoachBrain.call(now) }, actions)
        }
    }
    val (tapped, markTapped) = rememberNextActionTapped()
    val shape = RoundedCornerShape(32.dp)
    // Where the number's words begin, so no name is written over them.
    var wordsTop by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(
        modifier
            .bleed(PAGE_SIDE)
            .entrance(0)
            .clip(shape)
            .background(HeroNight),
    ) {
        Box(Modifier.fillMaxWidth().height(if (latest == null) 330.dp else 452.dp).clipToBounds()) {
            // The coach, read by a line of light when the home opens, drifting slower than the page
            // as it scrolls.
            ScanLineCoach(
                points = if (teen) BodyPoints() else points,
                reading = latest?.let { it.epochDay to it.level },
                clearBelow = wordsTop,
                side = PAGE_SIDE,
                self = self,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val y = scrolled()
                    translationY = y * 0.3f
                    val grow = 1f + (y / 5_000f).coerceIn(0f, 0.18f)
                    scaleX = grow
                    scaleY = grow
                },
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        0.85f to HeroNight.copy(alpha = 0.8f),
                        1f to HeroNight,
                    ),
                ),
            )
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .onGloballyPositioned { wordsTop = it.positionInParent().y.toInt() }
                    .padding(horizontal = PAGE_SIDE),
            ) {
                HeroNumber(latest)
                if (goal != null && latest != null) {
                    val fraction = if (startLevel != null && startLevel > goal) ((startLevel - latest.level) / (startLevel - goal)).toFloat() else 0f
                    GoalLight(fraction, Modifier.fillMaxWidth().padding(top = 6.dp).height(38.dp))
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(start = PAGE_SIDE, end = PAGE_SIDE, bottom = 20.dp)) {
            if (latest != null) {
                if (goal != null) {
                    androidx.compose.material3.Text(
                        goalLine(goal, goalProgress),
                        color = HeroWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                HeroMeta(latest, daysSinceScan, calibration, onScan = actions.onScan)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    HeroStat("Weight", weightKg, Modifier.weight(1f))
                    Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.12f)))
                    // Lean and fat from the same weight and body fat, so the three figures add up.
                    HeroStat("Lean", weightKg?.let { it * (1 - latest.level / 100.0) } ?: leanKg, Modifier.weight(1f).padding(start = 12.dp))
                    Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.12f)))
                    HeroStat("Fat", weightKg?.let { it * latest.level / 100.0 }, Modifier.weight(1f).padding(start = 12.dp))
                }
            } else {
                Text(
                    emptyLine ?: "Your first scan sets your number.",
                    color = HeroSub,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            // The coach's call and why, in the user's own numbers.
            if (latest != null && facts != null) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 14.dp).clip(SqueezeShape.Tile)
                        .background(Color.White.copy(alpha = 0.07f)).padding(12.dp),
                ) {
                    Text(pick.kicker, color = HeroBlueLight, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                    Text(pick.title, color = HeroWhite, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 3.dp))
                    if (pick.line.isNotEmpty()) {
                        Text(pick.line, color = HeroSub, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // The one next action, a white pill with a nudge now and then until tapped today.
            Row(
                Modifier
                    .fillMaxWidth()
                    .attentionPulse(enabled = !tapped, corner = 26.dp, color = HeroWhite)
                    .pressClickable(shape = SqueezeShape.Pill, role = Role.Button) {
                        markTapped()
                        pick.action()
                    }
                    .background(HeroWhite)
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(pick.icon, contentDescription = null, tint = HeroBlue, modifier = Modifier.size(20.dp))
                Text(
                    pick.cta,
                    color = HeroNavyInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/** "Goal 12% by 12 March · on pace", from the profile's target and the goal plan. */
private fun goalLine(goal: Double, progress: GoalProgress?): String {
    val pct = if (abs(goal - Math.round(goal)) < 0.05) "%.0f".format(goal) else "%.1f".format(goal)
    val days = progress?.daysRemaining?.takeIf { it > 0 }
    val base = if (days != null) {
        val date = java.time.LocalDate.now().plusDays(days)
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))
        tr("Goal {0}% by {1}").replace("{0}", "⁦$pct⁩").replace("{1}", date)
    } else {
        tr("Goal {0}%").replace("{0}", "⁦$pct⁩")
    }
    val pace = when (progress?.verdict) {
        GoalVerdict.ON_TRACK -> "on pace"
        GoalVerdict.BEHIND -> "a little behind"
        GoalVerdict.WRONG_DIRECTION -> "off course"
        GoalVerdict.UNREALISTIC -> "the date is tight"
        GoalVerdict.TOO_EARLY, null -> null
    }
    return if (pace != null) base + " · " + tr(pace) else base
}

/** The page's side margin, which the hero reaches past to the screen's edges. */
private val PAGE_SIDE = 22.dp

private val HeroNight = Color(0xFF050B18)

/** Widens this past the page's side margin of [side], to the edges of the screen. */
private fun Modifier.bleed(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx() * 2
    val wide = constraints.maxWidth + extra
    val placed = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, placed.height) { placed.place(-extra / 2, 0) }
}

/** Body fat, large over the coach; what to do instead while there is none. */
@Composable
private fun HeroNumber(latest: TrendPoint?) {
    Column(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = if (latest != null) {
                tr("Body fat") + " " + "%.1f".format(latest.level) + "%"
            } else {
                tr("Body fat") + ". " + tr("No scan yet")
            }
        },
    ) {
        Text("Body fat", color = HeroSub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        if (latest != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                CountUp(latest.level, { "⁦%.1f⁩".format(it) }) { shown ->
                    androidx.compose.material3.Text(shown, color = HeroWhite, fontFamily = com.squeeze.app.ui.theme.Outfit, fontSize = 84.sp, lineHeight = 88.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-2.5).sp, maxLines = 1)
                }
                androidx.compose.material3.Text("%", color = HeroIce, fontFamily = com.squeeze.app.ui.theme.Outfit, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
            }
        } else {
            Text("Your number starts here", color = HeroWhite, fontFamily = com.squeeze.app.ui.theme.Outfit, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))
        }
    }
}

/**
 * The way to the goal as a line of light: blue as far as the user has come, a spark running along
 * it, a ring breathing where they stand and an open ring at the goal.
 */
@Composable
private fun GoalLight(fraction: Float, modifier: Modifier) {
    val still = rememberReducedMotion()
    val shown = rememberSweep(fraction.coerceIn(0.03f, 0.97f), durationMillis = 1_500, delayMillis = 350)
    var seen by remember { mutableStateOf(true) }
    val seconds = com.squeeze.app.ui.motion.rememberSeconds(running = seen && !still)
    val whole = remember { Path() }
    val walked = remember { Path() }
    Canvas(modifier.onGloballyPositioned { c -> c.boundsInWindow().let { seen = it.width > 1f && it.height > 1f } }) {
        val t = seconds()
        val pad = 8.dp.toPx()
        fun at(f: Float): Offset {
            val x = pad + (size.width - pad * 2) * f
            return Offset(x, size.height * (0.32f + 0.12f * f) + kotlin.math.sin(f * 3.1f) * size.height * 0.26f)
        }
        fun Path.trace(to: Float) {
            rewind()
            val steps = (48 * to).toInt().coerceAtLeast(1)
            for (k in 0..steps) at(to * k / steps).let { if (k == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
        }
        whole.trace(1f)
        drawPath(whole, Color.White.copy(alpha = 0.2f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val f = shown.value
        walked.trace(f)
        drawPath(walked, Brush.horizontalGradient(listOf(HeroBlue, HeroIce), 0f, at(f).x.coerceAtLeast(1f)), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
        val me = at(f)
        if (!still) {
            val run = (t / 1.6f) % 1f
            for (k in 0..6) {
                val g = (run - k * 0.022f) * f
                if (g > 0f) drawCircle(Color.White.copy(alpha = 1f - k / 7f), (2.6f - k * 0.25f).dp.toPx(), at(g))
            }
            val b = (t / 1.7f) % 1f
            drawCircle(HeroIce.copy(alpha = 0.8f * (1f - b)), (6f + 11f * b).dp.toPx(), me, style = Stroke(1.5.dp.toPx()))
        }
        drawCircle(HeroWhite, 6.dp.toPx(), me)
        drawCircle(HeroNight, 5.dp.toPx(), at(1f))
        drawCircle(HeroWhite, 5.dp.toPx(), at(1f), style = Stroke(2.dp.toPx()))
    }
}

/** The week's change, when the last scan was, and the way to scan again. */
@Composable
private fun HeroMeta(latest: TrendPoint, daysSinceScan: Long?, calibration: PersonalCalibration, onScan: () -> Unit) {
    val down = latest.weeklyChange < 0
    val chipText = if (latest.isChangeSignificant) {
        (if (down) "−" else "+") + "⁦%.1f⁩ ".format(abs(latest.weeklyChange)) + tr("this week")
    } else {
        tr("Holding steady")
    }
    val whenText = when (daysSinceScan) {
        null -> tr("No photo scan yet")
        0L -> tr("Last scan today")
        1L -> tr("Last scan yesterday")
        else -> tr("Last scan") + " · ⁦$daysSinceScan⁩ " + tr("days ago")
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Text(
            chipText,
            color = if (latest.isChangeSignificant && down) Color(0xFF041431) else HeroWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier
                .clip(SqueezeShape.Pill)
                .background(if (latest.isChangeSignificant && down) HeroBlueLight else Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
        androidx.compose.material3.Text(
            if (calibration.isActive) whenText + " · " + tr("Tuned to your body.") else whenText,
            color = HeroMute,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
        )
        // The pill below already scans when one is due, so this shows only between scans.
        if (daysSinceScan != null && daysSinceScan < 7) {
            Text(
                "Scan again ›",
                color = HeroBlueLight,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(SqueezeShape.Pill)
                    .clickable(role = Role.Button, onClick = onScan)
                    .padding(start = 8.dp, top = 15.dp, bottom = 15.dp),
            )
        }
    }
}

@Composable
private fun HeroStat(label: String, kg: Double?, modifier: Modifier) {
    Column(modifier) {
        com.squeeze.app.ui.components.Eyebrow(label, color = HeroMute)
        Row(verticalAlignment = Alignment.Bottom) {
            if (kg != null) {
                CountUp(kg, { "⁦%.1f⁩".format(it) }) { shown ->
                    androidx.compose.material3.Text(shown, color = HeroWhite, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("kg", color = HeroMute, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, bottom = 3.dp))
            } else {
                androidx.compose.material3.Text("·", color = HeroWhite, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private val ProGold = Color(0xFFF5C55E)
private val ProGoldDeep = Color(0xFFD9A441)
private val ProGoldInk = Color(0xFF2A1C02)

/**
 * The member's gold PRO pill by the greeting, with a slow band of light crossing it every few
 * seconds. Still with reduced motion.
 */
@Composable
internal fun ProPill(modifier: Modifier = Modifier) {
    val reduce = rememberReducedMotion()
    val shine: State<Float> = if (reduce) {
        remember { mutableFloatStateOf(-1f) }
    } else {
        // One trip across in the first 1.6 s of every 5.6 s, then rest.
        rememberInfiniteTransition(label = "proShine").animateFloat(
            -0.4f, 3.2f,
            infiniteRepeatable(tween(5_600, easing = LinearEasing)),
            label = "shine",
        )
    }
    Row(
        modifier
            .clip(SqueezeShape.Pill)
            .background(Brush.linearGradient(listOf(Color(0xFFFDE68A), ProGold, ProGoldDeep)))
            .drawWithContent {
                drawContent()
                val p = shine.value
                if (p < -0.3f || p > 1.3f) return@drawWithContent
                val band = size.width * 0.45f
                val x = -band + (size.width + band * 2f) * p.coerceIn(0f, 1f)
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.5f to Color.White.copy(alpha = 0.55f),
                        1f to Color.Transparent,
                        start = Offset(x - band / 2f, 0f),
                        end = Offset(x + band / 2f, size.height),
                    ),
                )
            }
            .semantics(mergeDescendants = true) { contentDescription = tr("Pro member") }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(com.squeeze.app.ui.components.LineIcons.Crown, contentDescription = null, tint = ProGoldInk, modifier = Modifier.size(13.dp))
        androidx.compose.material3.Text("PRO", color = ProGoldInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp, modifier = Modifier.padding(start = 5.dp))
    }
}
