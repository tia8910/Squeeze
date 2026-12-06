package com.squeeze.app.ui.settings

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

private val Gold = Color(0xFFF5C55E)
private val Soft = Color(0xFFC9D6F0)
private val Green = Color(0xFF34D399)

/**
 * The body passport: the level earned by showing up, and the three numbers the plan is built
 * on. Each number changes with one tap and saves itself.
 */
@Composable
internal fun Passport(
    level: Int,
    levelName: String,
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
    val shape = RoundedCornerShape(28.dp)
    val shine = rememberInfiniteTransition(label = "passport")
    val angle by shine.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "shine")
    val bob by shine.animateFloat(0f, -4f, infiniteRepeatable(tween(2000), RepeatMode.Reverse), label = "bob")
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.radialGradient(listOf(Color(0xFF2F7BFF), Color(0xFF0B2A6B), Color(0xFF081C45)), radius = 900f))
            .drawBehind {
                // A slow gold sweep turning behind the card.
                rotate(angle) {
                    drawCircle(
                        Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, Gold.copy(alpha = 0.2f), Color.Transparent)),
                        radius = size.maxDimension,
                    )
                }
            }
            .border(1.dp, Gold.copy(alpha = 0.6f), shape)
            .padding(18.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(78.dp).offset(y = bob.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.Canvas(Modifier.size(74.dp)) {
                        val w = 6.dp.toPx()
                        drawArc(Color.White.copy(alpha = 0.16f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                        drawArc(Gold, -90f, 360f * fraction, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                    Box(
                        Modifier.size(58.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF081C45)))),
                        contentAlignment = Alignment.Center,
                    ) { androidx.compose.material3.Text("$level", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold) }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(com.squeeze.app.i18n.tr("Level {0}").replace("{0}", "⁦$level⁩") + " · " + com.squeeze.app.i18n.tr(levelName), color = Gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (streakWeeks > 0) com.squeeze.app.i18n.tr("{0} weeks in a row").replace("{0}", "⁦$streakWeeks⁩") else com.squeeze.app.i18n.tr(levelName),
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f))) {
                        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(6.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(Color(0xFF36A0FF), Gold))))
                    }
                    Text(levelLine, color = Soft, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 5.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PassportStat("HEIGHT", heightCm?.let { "⁦${it.toInt()} cm⁩" } ?: "--", onHeight, Modifier.weight(1f))
                PassportStat("AGE", birthYear?.let { "${java.time.LocalDate.now().year - it}" } ?: "--", onBirthYear, Modifier.weight(1f))
                PassportStat("SEX", when (sex) { Sex.MALE -> "♂"; Sex.FEMALE -> "♀"; null -> "--" }, onSex, Modifier.weight(1f))
            }
            Text(
                if (saved) "✓ Saved" else "Tap any number to change it",
                color = if (saved) Green else Soft,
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
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x6107101F))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Soft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
        androidx.compose.material3.Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    }
}

/** A number picked with − and +, or by tapping one of its neighbours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NumberSheet(title: String, start: Int, range: IntRange, suffix: String, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    var value by remember(start) { mutableIntStateOf(start.coerceIn(range)) }
    ModalBottomSheet(onDismissRequest = { onDone(value) }, containerColor = Color(0xFF0E1728)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SheetRound("−") { value = (value - 1).coerceIn(range) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        (-2..2).forEach { d ->
                            val v = value + d
                            val shown = v in range
                            androidx.compose.material3.Text(
                                if (shown) (if (d == 0) "$v$suffix" else "$v") else " ",
                                color = when (kotlin.math.abs(d)) { 0 -> Color.White; 1 -> Color(0xFF5B6B88); else -> Color(0xFF3A4A68) },
                                fontSize = when (kotlin.math.abs(d)) { 0 -> 40.sp; 1 -> 22.sp; else -> 16.sp },
                                fontWeight = FontWeight.ExtraBold,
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
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA))))
                    .border(1.5.dp, Gold.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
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
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF0E1728)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Sex", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            listOf(Sex.MALE to "Man", Sex.FEMALE to "Woman").forEach { (s, label) ->
                val on = current == s
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(Color(0xFF16223A), Color(0xFF16223A))))
                        .border(1.5.dp, if (on) Gold.copy(alpha = 0.85f) else Color(0xFF22304A), RoundedCornerShape(16.dp))
                        .clickable { onPick(s) }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Text(if (s == Sex.MALE) "♂" else "♀", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(label, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 14.dp))
                    if (on) androidx.compose.material3.Text("✓", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun SheetRound(symbol: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF16223A)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(symbol, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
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
) {
    val dark = LocalIsDarkTheme.current
    val card = if (dark) Brand.DarkCard else Brand.Card
    val line = if (dark) Brand.DarkLine else Brand.Line
    var t by remember(target) { mutableStateOf((target ?: 15.0).toFloat()) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card).border(1.dp, line, RoundedCornerShape(22.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("YOUR GOAL", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text("More", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clickable(onClick = onMore).padding(4.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(Goal.CUT to "Cut", Goal.RECOMP to "Recomp", Goal.HYPERTROPHY to "Build").forEach { (g, label) ->
                val on = goal == g
                Text(
                    label,
                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(line.copy(alpha = 0.5f), line.copy(alpha = 0.5f))))
                        .clickable { onGoal(g) }.padding(vertical = 9.dp),
                )
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(Modifier.padding(top = 12.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    current?.let { now ->
                        val f = ((now - 6) / 24).toFloat().coerceIn(0f, 1f)
                        Row(Modifier.fillMaxWidth()) {
                            if (f > 0f) Spacer(Modifier.weight(f))
                            Text(com.squeeze.app.i18n.tr("Now") + " ⁦%.0f%%⁩".format(now), color = Color(0xFF36A0FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                            if (f < 1f) Spacer(Modifier.weight(1f - f))
                        }
                    }
                }
                Slider(
                    value = t,
                    onValueChange = { t = Math.round(it).toFloat() },
                    onValueChangeFinished = { onTarget(t.toDouble()) },
                    valueRange = 6f..30f,
                    steps = 23,
                    colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold, inactiveTrackColor = line, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                )
            }
        }
        val by = targetEpochDay?.let {
            java.time.LocalDate.ofEpochDay(it).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))
        }
        Text(
            if (by != null) {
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
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .height(132.dp)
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
        Modifier.width(76.dp).height(38.dp).clip(RoundedCornerShape(50))
            .background(if (dark) Brush.horizontalGradient(listOf(Color(0xFF0B2A6B), Color(0xFF1768FF))) else Brush.horizontalGradient(listOf(Color(0xFFFFE7A8), Gold)))
            .clickable(onClick = onToggle),
    ) {
        Box(
            Modifier.padding(start = x, top = 4.dp).size(30.dp).clip(CircleShape).background(if (dark) Color(0xFF081C45) else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (dark) LineIcons.Moon else LineIcons.Sun, contentDescription = null, tint = if (dark) Color.White else Color(0xFF9C6B12), modifier = Modifier.size(17.dp))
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
