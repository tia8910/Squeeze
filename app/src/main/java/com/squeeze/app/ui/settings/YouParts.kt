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
