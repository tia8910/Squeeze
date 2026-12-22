package com.squeeze.app.ui.composition

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.CountUp
import com.squeeze.app.ui.motion.attentionPulse
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.refreshSweep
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
 * The living hero, first on the home: body fat in a breathing ring on the left, the coach on
 * the right fading into the card, the goal line under the number, and the one next action as a
 * white pill at the foot. With no reading yet the ring waits empty and the pill starts the scan.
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
) {
    val reduce = rememberReducedMotion()
    val female = LocalFemaleCoach.current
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
    val shape = SqueezeShape.Card
    // The coach floats a few dp up and down, about six seconds a breath.
    val float: State<Float> = if (reduce) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "coachFloat").animateFloat(
            -1f, 1f,
            infiniteRepeatable(tween(3_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "float",
        )
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier
            .fillMaxWidth()
            .entrance(0)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF12306A), Color(0xFF0B1E47), Color(0xFF071430))))
            .border(1.dp, HeroBlueLight.copy(alpha = 0.38f), shape)
            .refreshSweep(),
    ) {
        // The coach, top right, fading into the card on the side that faces the ring.
        val photo = rememberPoseImage(if (female) R.drawable.pose_f_front_double_biceps else R.drawable.pose_m_front_double_biceps, sample = 1)
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(168.dp)
                    .height(228.dp)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        translationY = float.value * 4.dp.toPx()
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.horizontalGradient(
                                if (rtl) listOf(Color.Black, Color.Black, Color.Transparent) else listOf(Color.Transparent, Color.Black, Color.Black),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                        drawRect(
                            Brush.verticalGradient(0f to Color.Black, 0.62f to Color.Black, 1f to Color.Transparent),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
        }
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 18.dp)) {
            Box(Modifier.size(172.dp), contentAlignment = Alignment.Center) {
                val fraction = latest?.let {
                    if (goal != null && startLevel != null && startLevel > goal) {
                        ((startLevel - it.level) / (startLevel - goal)).toFloat()
                    } else {
                        (it.level / 40.0).toFloat()
                    }
                }
                HeroRing(fraction, ring = 148.dp, stroke = 10.dp, reduce = reduce, modifier = Modifier.size(172.dp))
                HeroRingCentre(latest)
            }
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

/** The number in the ring, a smaller %, and BODY FAT under it; a scan mark when empty. */
@Composable
private fun HeroRingCentre(latest: TrendPoint?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = if (latest != null) {
                tr("Body fat") + " " + "%.1f".format(latest.level) + "%"
            } else {
                tr("Body fat") + ". " + tr("No scan yet")
            }
        },
    ) {
        if (latest != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                CountUp(latest.level, { "⁦%.1f⁩".format(it) }) { shown ->
                    androidx.compose.material3.Text(shown, color = HeroWhite, fontSize = 38.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
                }
                androidx.compose.material3.Text("%", color = HeroSub, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp, start = 1.dp))
            }
        } else {
            Icon(com.squeeze.app.ui.components.LineIcons.Scan, contentDescription = null, tint = HeroBlueLight, modifier = Modifier.size(30.dp))
        }
        com.squeeze.app.ui.components.Eyebrow("Body fat", color = HeroSub, modifier = Modifier.padding(top = 2.dp))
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

/**
 * The hero ring: a soft blue glow breathing behind it, a faint track, and a gradient arc that
 * sweeps to [fraction] with a bright tip. With [fraction] null the track is dashed and waits.
 * Everything that moves is read in draw, so the ring never recomposes per frame.
 */
@Composable
private fun HeroRing(fraction: Float?, ring: Dp, stroke: Dp, reduce: Boolean, modifier: Modifier = Modifier) {
    val shown = rememberSweep(fraction ?: 0f)
    val breath: State<Float> = if (reduce) {
        remember { mutableFloatStateOf(0.5f) }
    } else {
        rememberInfiniteTransition(label = "heroBreath").animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(2_200, easing = LinearEasing), RepeatMode.Reverse),
            label = "breath",
        )
    }
    Canvas(modifier) {
        val w = stroke.toPx()
        val r = (ring.toPx() - w) / 2f
        val c = center
        val b = breath.value
        // The glow: a soft blue light round the ring, swelling and easing about every 4 s.
        val reach = size.minDimension / 2f
        drawCircle(
            Brush.radialGradient(
                0f to HeroBlue.copy(alpha = 0.10f + 0.08f * b),
                (r / reach).coerceIn(0f, 1f) to HeroBlue.copy(alpha = 0.26f + 0.16f * b),
                1f to Color.Transparent,
                center = c,
                radius = reach,
            ),
            radius = reach,
            center = c,
        )
        val topLeft = Offset(c.x - r, c.y - r)
        val arcSize = Size(r * 2, r * 2)
        if (fraction == null) {
            drawCircle(
                HeroIce.copy(alpha = 0.35f + 0.2f * b),
                radius = r,
                center = c,
                style = Stroke(w * 0.5f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.2f, w * 1.3f))),
            )
            return@Canvas
        }
        drawCircle(Color.White.copy(alpha = 0.10f), radius = r, center = c, style = Stroke(w))
        val sweep = 360f * shown.value
        if (sweep > 0.5f) {
            rotate(-90f, c) {
                drawArc(
                    Brush.sweepGradient(0f to HeroBlue, 0.6f to HeroBlueLight, 1f to HeroIce, center = c),
                    0f, sweep, false, topLeft, arcSize,
                    style = Stroke(w, cap = StrokeCap.Round),
                )
            }
            val a = Math.toRadians((sweep - 90f).toDouble())
            val end = Offset(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat())
            drawCircle(Color.White.copy(alpha = 0.22f + 0.2f * b), radius = w * (0.85f + 0.25f * b), center = end)
            drawCircle(Color.White, radius = w * 0.3f, center = end)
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
