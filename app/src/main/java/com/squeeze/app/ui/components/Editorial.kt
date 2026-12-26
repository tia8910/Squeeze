package com.squeeze.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalArabic
import com.squeeze.app.ui.theme.LocalIsDarkTheme

/**
 * The editorial look: giant thin numbers, hairlines instead of boxes, small spaced labels.
 *
 * Every colour here comes from [Ink], which answers for the current theme, so nothing on these
 * pieces can end up light on light or dark on dark.
 */
object Ink {
    /** Main text. */
    val text: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.DarkInk else Brand.Navy
    /** Secondary text. */
    val sub: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.DarkSub else Brand.Sub
    /** Labels and units. */
    val mute: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted
    /** Hairlines. */
    val line: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line
    /** Links, figures, selection and the one highlight on a row. 5:1 or better on light grounds. */
    val accent: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.BlueLight else Color(0xFF0F5BE0)
    /** Gold for Pro and records only, readable on either ground. */
    val gold: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.Gold else Color(0xFF86590A)
    /** Good news: a number going the right way. */
    val good: Color @Composable get() = if (LocalIsDarkTheme.current) Color(0xFF3DDC97) else Color(0xFF0E7A4C)
    /** A quiet fill for chips. A step darker than the page, which is [Brand.Ice] itself, so a chip can be seen on it. */
    val chip: Color @Composable get() = if (LocalIsDarkTheme.current) Brand.DarkIce else Color(0xFFE8EFFC)
}

/** A small spaced label above a section or a number. */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = Ink.mute) {
    val arabic = LocalArabic.current
    Text(
        if (arabic) text else text.uppercase(),
        modifier = modifier,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        maxLines = 1,
    )
}

/** A full-width hairline. */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Ink.line))
}

/** One labelled figure in a row of figures: label above, value with a small unit beside it. */
@Composable
fun RowScope.Figure(label: String, value: String, unit: String = "") {
    Column(Modifier.weight(1f)) {
        Eyebrow(label, color = Ink.mute)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text("⁦$value⁩", color = Ink.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (unit.isNotEmpty()) {
                Text(unit, color = Ink.mute, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 3.dp, bottom = 2.dp))
            }
        }
    }
}

/**
 * The body-fat ruler: fine ticks across the healthy range, the named bands under it, and a dot
 * where you are. A picture of the number, so it reads without the chart.
 */
@Composable
fun BodyFatRuler(percent: Double, female: Boolean, modifier: Modifier = Modifier) {
    val from = if (female) 10.0 else 3.0
    val to = if (female) 40.0 else 30.0
    val bands = if (female) {
        listOf("14 · athlete" to 14.0, "21 · fit" to 21.0, "25 · average" to 25.0, "32+" to 32.0)
    } else {
        listOf("6 · athlete" to 6.0, "14 · fit" to 14.0, "18 · average" to 18.0, "25+" to 25.0)
    }
    val major = Ink.text
    val minor = Ink.mute
    val dot = Ink.accent
    val glow = dot.copy(alpha = 0.25f)
    val rtl = LocalArabic.current
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val ticks = 40
            val base = size.height - 4.dp.toPx()
            for (i in 0..ticks) {
                val x = size.width * i / ticks
                val big = i % 5 == 0
                val h = (if (big) 14 else 7).dp.toPx()
                drawLine(
                    color = if (big) major.copy(alpha = 0.7f) else minor.copy(alpha = 0.5f),
                    start = Offset(x, base),
                    end = Offset(x, base - h),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            val t = ((percent - from) / (to - from)).coerceIn(0.0, 1.0).toFloat()
            val x = size.width * (if (rtl) 1f - t else t)
            drawCircle(glow, radius = 9.dp.toPx(), center = Offset(x, base))
            drawCircle(dot, radius = 5.5.dp.toPx(), center = Offset(x, base))
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            bands.forEach { (label, _) -> Text(label, color = Ink.mute, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

/**
 * The hero number: giant and thin, with its unit small and blue beside it.
 *
 * [size] is the number's size; the unit is a quarter of it.
 */
@Composable
fun ThinNumber(value: String, unit: String, modifier: Modifier = Modifier, size: Dp = 120.dp) {
    val s = size.value
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            "⁦$value⁩",
            color = Ink.text,
            style = MaterialTheme.typography.displayLarge,
            fontSize = s.sp,
            lineHeight = (s * 0.95f).sp,
            fontWeight = FontWeight.ExtraLight,
            letterSpacing = (-s * 0.045f).sp,
            maxLines = 1,
        )
        Text(
            unit,
            color = Ink.accent,
            style = MaterialTheme.typography.displaySmall,
            fontSize = (s * 0.27f).sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(start = 6.dp, bottom = (s * 0.14f).dp),
        )
    }
}

/** A list row for one tool: line icon, name, a quiet detail and a chevron, hairline above. */
@Composable
fun ToolRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Column {
        Hairline()
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(icon, size = 36.dp)
            Text(title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 14.dp))
            Text(detail, color = Ink.mute, fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
            Chevron(Ink.mute, 18.dp)
        }
    }
}

/** A small rounded chip with coloured text on a quiet fill. */
@Composable
fun InkChip(text: String, color: Color = Ink.accent, fill: Color = Ink.chip, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier
            .background(fill, com.squeeze.app.ui.components.SqueezeShape.Pill)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** The machine is taken: what trains the same muscle instead, one tap each. */
@Composable
fun SwapRow(options: List<String>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text("Machine taken? Do this instead:", color = Ink.sub, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { name ->
                Text(
                    name,
                    color = Ink.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(Ink.chip)
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) { onPick(name) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
    }
}
