package com.squeeze.app.ui.settings

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex

/** Gold: only the Pro tile here. */
private val Gold = Color(0xFFF5C55E)
/** Selection and progress. */
private val Blue = Color(0xFF36A0FF)
// Lifted from B9D3FF and C9D6F0: the passport's small labels sit near the bright 1F5FD6
// centre of its gradient, where those were 3.8 to 3.9:1. These are 4.6:1 or better there.
private val Ice = Color(0xFFDCE8FF)
private val Soft = Color(0xFFE1E8F7)

/**
 * The body passport: the level earned by showing up, and the three numbers the plan is built
 * on. Each number changes with one tap and saves itself.
 */
@Composable
internal fun Passport(
    level: Int,
    levelName: String,
    sessions: Int,
    levelLine: String,
    fraction: Float,
    streakWeeks: Int,
    heightCm: Double?,
    birthYear: Int?,
    sex: Sex?,
    onHeight: () -> Unit,
    onBirthYear: () -> Unit,
    onSex: () -> Unit,
    saved: Boolean,
) {
    val shape = com.squeeze.app.ui.components.SqueezeShape.Card
    // Still: the card is read, not watched.
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.radialGradient(listOf(Color(0xFF1F5FD6), Color(0xFF0B2A6B), Color(0xFF081C45)), radius = 900f))
            .border(1.dp, Blue.copy(alpha = 0.5f), shape)
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.size(74.dp)) {
                        val w = 6.dp.toPx()
                        drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                        drawArc(Blue, -90f, 360f * fraction, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                    Box(
                        Modifier.size(58.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF081C45)))),
                        contentAlignment = Alignment.Center,
                    ) { androidx.compose.material3.Text("$level", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold) }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(com.squeeze.app.i18n.tr("Level {0}").replace("{0}", "⁦$level⁩") + " · " + com.squeeze.app.i18n.tr(levelName), color = Ice, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        when {
                            streakWeeks == 1 -> com.squeeze.app.i18n.tr("1 week in a row")
                            streakWeeks > 1 -> com.squeeze.app.i18n.tr("{0} weeks in a row").replace("{0}", "⁦$streakWeeks⁩")
                            else -> com.squeeze.app.i18n.tr("Sessions logged here: {0}").replace("{0}", "⁦$sessions⁩")
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.16f))) {
                        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(6.dp).clip(SqueezeShape.Pill).background(Brush.horizontalGradient(listOf(Color(0xFF7CC8FF), Blue))))
                    }
                    Text(levelLine, color = Soft, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 5.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PassportStat("HEIGHT", heightCm?.let { "⁦${it.toInt()} cm⁩" } ?: "·", onHeight, Modifier.weight(1f))
                PassportStat("AGE", birthYear?.let { "${java.time.LocalDate.now().year - it}" } ?: "·", onBirthYear, Modifier.weight(1f))
                PassportStat("SEX", when (sex) { Sex.MALE -> com.squeeze.app.i18n.tr("Man"); Sex.FEMALE -> com.squeeze.app.i18n.tr("Woman"); null -> "·" }, onSex, Modifier.weight(1f))
            }
            Text(
                if (saved) "✓ Saved" else "Tap any number to change it",
                // A pale mint: #34D399 is 3:1 on the card's bright blue centre.
                color = if (saved) Color(0xFFA7F3D0) else Soft,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (saved) FontWeight.ExtraBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun PassportStat(label: String, value: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(SqueezeShape.Panel)
            .background(Color(0x6107101F))
            .border(1.dp, Color.White.copy(alpha = 0.14f), SqueezeShape.Panel)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Soft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
        androidx.compose.material3.Text(com.squeeze.app.i18n.tr(value), color = Color.White, fontSize = 20.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light, maxLines = 1)
    }
}

/** A number picked with − and +, or by tapping one of its neighbours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NumberSheet(title: String, start: Int, range: IntRange, suffix: String, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by remember(start) { mutableIntStateOf(start.coerceIn(range)) }
    val ink = com.squeeze.app.ui.components.Ink.text
    val mute = com.squeeze.app.ui.components.Ink.mute
    ModalBottomSheet(onDismissRequest = { onDone(value) }, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SheetRound("−") { value = (value - 1).coerceIn(range) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        (-2..2).forEach { d ->
                            val v = value + d
                            val shown = v in range
                            androidx.compose.material3.Text(
                                if (shown) (if (d == 0) com.squeeze.app.i18n.tr("\u2066$v$suffix\u2069") else "$v") else " ",
                                color = when (kotlin.math.abs(d)) { 0 -> ink; 1 -> mute; else -> mute.copy(alpha = 0.75f) },
                                fontSize = when (kotlin.math.abs(d)) { 0 -> 40.sp; 1 -> 22.sp; else -> 16.sp },
                                fontFamily = com.squeeze.app.ui.theme.Outfit,
                                fontWeight = if (d == 0) FontWeight.Light else FontWeight.Normal,
                                modifier = Modifier.clickable(enabled = shown && d != 0) { value = v }.padding(vertical = 2.dp),
                            )
                        }
                    }
                    SheetRound("+") { value = (value + 1).coerceIn(range) }
                }
            }
            Text(
                "Done",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(SqueezeShape.Tile)
                    .background(Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA))))
                    .clickable { onDone(value) }.padding(vertical = 14.dp),
            )
        }
    }
}

/**
 * Man or woman, picked on purpose. Body fat is read with different equations for each, so
 * this is a sheet with two clear choices rather than a tap that flips it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SexSheet(current: Sex?, onPick: (Sex) -> Unit, onDismiss: () -> Unit) {
    val ink = com.squeeze.app.ui.components.Ink.text
    val sunk = if (LocalIsDarkTheme.current) Brand.DarkSunken else Brand.Sunken
    val line = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Sex", color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            listOf(Sex.MALE to "Man", Sex.FEMALE to "Woman").forEach { (s, label) ->
                val on = current == s
                Row(
                    Modifier.fillMaxWidth().clip(SqueezeShape.Tile)
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(sunk, sunk)))
                        .border(1.5.dp, if (on) Blue else line, SqueezeShape.Tile)
                        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(s) }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, color = if (on) Color.White else ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    if (on) Icon(LineIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun SheetRound(symbol: String, onClick: () -> Unit) {
    val sunk = if (LocalIsDarkTheme.current) Brand.DarkSunken else Brand.Sunken
    val line = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line
    Box(Modifier.size(48.dp).clip(CircleShape).background(sunk).border(1.dp, line, CircleShape).clickable(onClickLabel = com.squeeze.app.i18n.tr(if (symbol == "+") "More" else "Less"), onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, color = com.squeeze.app.ui.components.Ink.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/**
 * The goal as a track: Cut, Recomp or Build, then a target body fat dragged along a line that
 * starts where the body is now. It saves as it moves.
 */
@Composable
internal fun GoalTrack(
    goal: Goal,
    target: Double?,
    current: Double?,
    targetEpochDay: Long?,
    onGoal: (Goal) -> Unit,
    onTarget: (Double) -> Unit,
    onMore: () -> Unit,
    teen: Boolean = false,
    /** The lowest target offered, the same as the first questions allow. */
    lowest: Int = 8,
) {
    val dark = LocalIsDarkTheme.current
    val card = if (dark) Brand.DarkCard else Brand.Card
    val line = if (dark) Brand.DarkLine else Brand.Line
    var t by remember(target) { mutableStateOf((target ?: (lowest + 7.0)).toFloat()) }
    val highest = 40
    Column(
        Modifier.fillMaxWidth().clip(com.squeeze.app.ui.components.SqueezeShape.Panel).background(card).border(1.dp, line, com.squeeze.app.ui.components.SqueezeShape.Panel).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("YOUR GOAL", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text("More", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(SqueezeShape.Pill).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onMore).padding(horizontal = 12.dp, vertical = 12.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // The teen program: grow or hold, no cut.
            val shownGoal = if (teen) TeenUi.safe(goal) else goal
            (if (teen) listOf(Goal.RECOMP to "Maintain", Goal.HYPERTROPHY to "Build") else listOf(Goal.CUT to "Cut", Goal.RECOMP to "Recomp", Goal.HYPERTROPHY to "Build")).forEach { (g, label) ->
                val on = shownGoal == g
                Text(
                    label,
                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(SqueezeShape.Pill)
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(line.copy(alpha = 0.5f), line.copy(alpha = 0.5f))))
                        .clickable(role = androidx.compose.ui.semantics.Role.Tab) { onGoal(g) }.padding(vertical = 12.dp),
                )
            }
        }
        if (teen) {
            Text(
                "Teen program: skill, strength and good habits. No body fat target.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            return@Column
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(Modifier.padding(top = 12.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    current?.let { now ->
                        val f = ((now - lowest) / (highest - lowest)).toFloat().coerceIn(0f, 1f)
                        Row(Modifier.fillMaxWidth()) {
                            if (f > 0f) Spacer(Modifier.weight(f))
                            Text(com.squeeze.app.i18n.tr("Now") + " ⁦%.0f%%⁩".format(now), color = com.squeeze.app.ui.components.Ink.accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                            if (f < 1f) Spacer(Modifier.weight(1f - f))
                        }
                    }
                }
                Slider(
                    value = t,
                    onValueChange = { t = Math.round(it).toFloat() },
                    onValueChangeFinished = { onTarget(t.toDouble()) },
                    valueRange = lowest.toFloat()..highest.toFloat(),
                    steps = highest - lowest - 1,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary, inactiveTrackColor = line, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                )
            }
        }
        val by = targetEpochDay?.let {
            java.time.LocalDate.ofEpochDay(it).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))
        }
        Text(
            if (target == null) {
                com.squeeze.app.i18n.tr("Slide to set your target")
            } else if (by != null) {
                com.squeeze.app.i18n.tr("Reach {0}% by {1}").replace("{0}", "⁦${t.toInt()}⁩").replace("{1}", by)
            } else {
                com.squeeze.app.i18n.tr("Reach {0}%").replace("{0}", "⁦${t.toInt()}⁩")
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

/** One square tile in the You grid: icon, title, one line, and an optional switch. */
@Composable
internal fun YouTile(
    icon: ImageVector?,
    title: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gold: Boolean = false,
    detailColor: Color? = null,
    top: (@Composable () -> Unit)? = null,
) {
    val dark = LocalIsDarkTheme.current
    val card = if (dark) Brand.DarkCard else Brand.Card
    val line = if (dark) Brand.DarkLine else Brand.Line
    val shape = com.squeeze.app.ui.components.SqueezeShape.Panel
    Column(
        modifier
            .heightIn(min = 132.dp)
            .clip(shape)
            .background(if (gold) Brush.linearGradient(listOf(Color(0xFF2A1F06), card)) else Brush.linearGradient(listOf(card, card)))
            .border(1.dp, if (gold) Gold.copy(alpha = 0.55f) else line, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        if (top != null) top() else if (icon != null) PremiumIcon(icon, size = 40.dp)
        Spacer(Modifier.weight(1f))
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = detailColor ?: MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

/** The look as a sun and moon switch. */
@Composable
internal fun SunMoonSwitch(dark: Boolean, onToggle: () -> Unit) {
    val x by androidx.compose.animation.core.animateDpAsState(if (dark) 4.dp else 42.dp, label = "knob")
    Box(
        Modifier.width(76.dp).height(38.dp).clip(SqueezeShape.Pill)
            .background(if (dark) Brush.horizontalGradient(listOf(Color(0xFF0B2A6B), Color(0xFF1768FF))) else Brush.horizontalGradient(listOf(Color(0xFFDCEBFF), Color(0xFF8DB3FF))))
            .toggleable(value = dark, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = { onToggle() })
            .semantics { contentDescription = com.squeeze.app.i18n.tr("Dark look") },
    ) {
        Box(
            Modifier.padding(start = x, top = 4.dp).size(30.dp).clip(CircleShape).background(if (dark) Color(0xFF081C45) else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (dark) LineIcons.Moon else LineIcons.Sun, contentDescription = null, tint = if (dark) Color.White else Color(0xFF0757EA), modifier = Modifier.size(17.dp))
        }
    }
}

/** A sheet holding one group of settings, opened from a tile. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TileSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

/** Shows "Saved" for a moment after [key] changes. */
@Composable
internal fun rememberSavedFlash(key: Any?): Boolean {
    var shown by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first) { first = false; return@LaunchedEffect }
        shown = true
        kotlinx.coroutines.delay(1400)
        shown = false
    }
    return shown
}
