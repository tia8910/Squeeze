package com.squeeze.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.i18n.Text
import kotlin.math.cos
import kotlin.math.sin

/** The app's brand blues. Selection is blue; gold stays for Pro and records. */
private val IconBlueLight = Color(0xFF36A0FF)
private val BrandBlue = Color(0xFF1768FF)
private val IconBlueDeep = Color(0xFF0757EA)
private val Navy = Color(0xFF081C45)
private val Accent = Color(0xFF36A0FF)
/** Light blue for the hint over the navy scrim. */
private val Hint = Color(0xFFB9D3FF)
private val Soft = Color(0xFFB4C0D6)

/**
 * Line icons for the navigation: one stroke weight, rounded caps, drawn for this app rather
 * than taken from a stock set.
 */
object LineIcons {
    private fun icon(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = null,
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = 1.7f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0"

    val Today = icon("today", "M3.5 10.5 12 4l8.5 6.5", "M5.5 9v10.5h4.5v-5.5h4v5.5h4.5V9")
    val Train = icon("train", "M6.5 8v8M17.5 8v8M3.5 10v4M20.5 10v4M6.5 12h11")
    val Scan = icon(
        "scan",
        "M4 8V5.5A1.5 1.5 0 0 1 5.5 4H8M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8M20 16v2.5a1.5 1.5 0 0 1-1.5 1.5H16M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16",
        circle(12f, 9f, 2f),
        "M8.5 17c.6-2.2 1.9-3.3 3.5-3.3s2.9 1.1 3.5 3.3",
    )
    val Fuel = icon("fuel", "M7 3.5v6.5a2 2 0 0 1-4 0V3.5M5 10v10.5", "M17.5 20.5V3.5c-2.2 1-3.5 3.6-3.5 7v2.5h3.5")
    val You = icon("you", circle(12f, 8f, 3.8f), "M4.5 20.5c1-3.8 4-5.8 7.5-5.8s6.5 2 7.5 5.8")
    val Plus = icon("plus", "M12 5v14M5 12h14")
    val Insights = icon("insights", "M4.5 19.5v-7M10 19.5V5M15.5 19.5v-9.5M21 19.5H3")
    val Mic = icon("mic", "M12 3.5a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3z", "M6 11.5a6 6 0 0 0 12 0M12 17.5v3M9 20.5h6")
    val Steps = icon("steps", "M4 19.5h4v-4h4v-4h4v-4h4", "M15.5 3.5h4.5V8")
    val Clock = icon("clock", circle(12f, 12f, 8.5f), "M12 7.5V12l3 2")
    val Check = icon("check", circle(12f, 12f, 8.5f), "M8.5 12.2l2.4 2.4 4.8-5")
    val Crown = icon("crown", "M4 17.5 3 7.5l5 4 4-6.5 4 6.5 5-4-1 10z", "M5 20.5h14")
    val Flame = icon("flame", "M12 21c-3.9 0-6.5-2.6-6.5-6.2 0-3.4 2.6-5.4 3.8-8.3.4 1.9 1.4 3 2.6 3.6.2-2.6 1.3-5 3.3-6.6-.2 3.2 3.3 5.6 3.3 10.6 0 4.1-2.7 6.9-6.5 6.9z")
    val Calendar = icon("calendar", "M4.5 6.5h15v13h-15z", "M4.5 10.5h15M8.5 4v4M15.5 4v4")
    val Plate = icon("plate", circle(12f, 12f, 8.5f), circle(12f, 12f, 4.5f))
    val Bolt = icon("bolt", "M13 3 5.5 13.5H12l-1 7.5 7.5-10.5H12z")
    val Shield = icon("shield", "M12 3.5 5 6v5.5c0 4.4 3 7.6 7 9 4-1.4 7-4.6 7-9V6z", "M9 12l2 2 4-4")
    val Cloud = icon("cloud", "M7.5 18.5a4 4 0 0 1-.6-8 5.5 5.5 0 0 1 10.6-1.4 4.6 4.6 0 0 1-.5 9.4z")
    val Bell = icon("bell", "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 2h-15z", "M10 21h4")
    val Target = icon("target", circle(12f, 12f, 8.5f), circle(12f, 12f, 4.5f), "M12 12h.01")
    val Ruler = icon("ruler", "M3.5 15.5 15.5 3.5l5 5-12 12z", "M7.5 11.5l2 2M10.5 8.5l2 2M13.5 5.5l2 2")
    val Moon = icon("moon", "M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z")
    val Sun = icon("sun", circle(12f, 12f, 4f), "M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8")
    val Globe = icon("globe", circle(12f, 12f, 8.5f), "M3.5 12h17M12 3.5c2.5 2.6 3.5 5.5 3.5 8.5s-1 5.9-3.5 8.5c-2.5-2.6-3.5-5.5-3.5-8.5s1-5.9 3.5-8.5z")
    val Music = icon("music", "M9 18V5.5l10-2V16", circle(6.5f, 18f, 2.5f), circle(16.5f, 16f, 2.5f))
    val Compare = icon("compare", "M8 4v16M16 4v16", "M4.5 8 8 4.5 11.5 8M12.5 16l3.5 3.5 3.5-3.5")
    val Award = icon("award", circle(12f, 9f, 5.5f), "M8.5 13.5 7 21l5-2.5 5 2.5-1.5-7.5")
    val Film = icon("film", "M4 5.5h16v13H4z", "M8 5.5v13M16 5.5v13M4 9.5h4M4 14.5h4M16 9.5h4M16 14.5h4")
    val Drop = icon("drop", "M12 3.5c3 4 5.5 7 5.5 10.2a5.5 5.5 0 0 1-11 0C6.5 10.5 9 7.5 12 3.5z")
    val Lock = icon("lock", "M6 10.5h12v10H6z", "M8.5 10.5V7.5a3.5 3.5 0 0 1 7 0v3")
    val Notebook = icon("notebook", "M6 3.5h11.5v17H6z", "M9.5 3.5v17M12.5 8h3M12.5 11.5h3")
    /** A cable machine: frame, pulley cable, weight stack and bench. */
    val Machine = icon("machine", "M5 20.5V3.5h14v17", "M12 3.5v4", "M10 7.5h4v6.5h-4z", "M10 10.5h4", "M3 20.5h18", "M8 17h8")
    val Camera = icon("camera", "M3.5 7.5h4l1.5-2.5h6l1.5 2.5h4v12h-17z", circle(12f, 13f, 3.5f))
    val Bulb = icon("bulb", "M9 17.5h6M10 20.5h4", "M12 3.5a6 6 0 0 0-3.5 10.9V16h7v-1.6A6 6 0 0 0 12 3.5z")
    val Bed = icon("bed", "M3.5 18.5V6.5M3.5 14.5h17v4M20.5 14.5v-2.5a3 3 0 0 0-3-3h-7v5.5", circle(7f, 11.5f, 1.8f))
    val Person = icon("person", circle(12f, 5.5f, 2.2f), "M12 8.5v6.5M8 11h8M10 21l2-6 2 6")
    val Scale = icon("scale", "M12 4v16M6 20h12", "M4 8h16M4 8l-2 6h4zM20 8l-2 6h4z")
    val Share = icon("share", circle(17.5f, 5.5f, 2.5f), circle(6.5f, 12f, 2.5f), circle(17.5f, 18.5f, 2.5f), "M8.7 10.8l6.6-3.9M8.7 13.2l6.6 3.9")
}

/** One place the orbit can take you. */
data class OrbitItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val scan: Boolean,
    val onClick: () -> Unit,
)

/**
 * Room for the floating orb at the foot of every tab: no bar, only a fade into the page so
 * content stops above the orb and slides under it softly. Goes in the Scaffold's bottom bar.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun OrbitDock(currentLabel: String, currentIcon: ImageVector, scanLabel: String, onScan: () -> Unit) {
    val ground = androidx.compose.material3.MaterialTheme.colorScheme.background
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground.copy(alpha = 0.92f), ground)))
            .navigationBarsPadding()
            .height(96.dp),
    )
}

/**
 * The orb, and the sections that fan out of it in an arc. Drawn over the whole app so the
 * fan has room and the scrim can cover the screen; only the orb takes touches while closed.
 *
 * Closed, a tap opens the fan and the tab you are on is named under the orb. Open, the orb is
 * the scan: it shows the scan glyph and says so; the scrim and Back close the fan.
 *
 * Nothing here animates at rest: the fan and the glow move only while opening or closing.
 *
 * @param items in fan order, start to end; Scan in the middle sits highest
 * @param currentLabel the name of the tab on screen, shown under the closed orb
 */
@Composable
fun BoxScope.OrbitOverlay(
    open: Boolean,
    items: List<OrbitItem>,
    currentIcon: ImageVector,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
    currentLabel: String? = null,
) {
    BackHandler(enabled = open, onBack = onDismiss)
    val reduce = rememberReduceMotion()
    val progress by animateFloatAsState(
        if (open) 1f else 0f,
        if (reduce) androidx.compose.animation.core.snap<Float>() else spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "orbit",
    )
    val scrim by animateFloatAsState(if (open) 1f else 0f, if (reduce) androidx.compose.animation.core.snap<Float>() else tween(260), label = "scrim")
    // Labels follow the system font size, up to one and a half times, so they still fit a tile.
    val labelSize = with(LocalDensity.current) { (11f * fontScale.coerceAtMost(1.5f) / fontScale).sp }

    if (scrim > 0.01f) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrim }
                .background(Brush.verticalGradient(listOf(Color(0x8C050B18), Color(0xEB081C45))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
    }

    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.padding(bottom = 22.dp), contentAlignment = Alignment.Center) {
            // The fan: each section flies out on its own angle. Not composed at all while shut.
            if (open || progress > 0.001f) {
                val n = items.size
                items.forEachIndexed { i, item ->
                    // Offset already mirrors in Arabic, so the first tab sits on the reading side.
                    val deg = 172.0 - i * (164.0 / (n - 1).coerceAtLeast(1))
                    val rad = Math.toRadians(deg)
                    val r = 146f
                    val x = (cos(rad) * r).toFloat()
                    val y = (-sin(rad) * r).toFloat()
                    val shape = SqueezeShape.Card
                    val on = item.selected || item.scan
                    Column(
                        Modifier
                            .offset(x = (x * progress).dp, y = (y * progress).dp)
                            .graphicsLayer {
                                alpha = progress.coerceIn(0f, 1f)
                                val s = 0.3f + 0.7f * progress
                                scaleX = s
                                scaleY = s
                            }
                            .width(72.dp)
                            .heightIn(min = 78.dp)
                            .clip(shape)
                            .clickable(enabled = open, role = Role.Tab, onClick = item.onClick)
                            .semantics { selected = item.selected },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // Each tab is a steel tile; the one you are on wears a blue ring.
                        PremiumIcon(item.icon, size = 44.dp, ring = if (on) Accent else null)
                        Text(
                            item.label,
                            color = if (on) Color.White else Soft,
                            fontSize = labelSize,
                            lineHeight = labelSize * 1.1f,
                            fontWeight = FontWeight.ExtraBold,
                            // Two short lines when a label needs them.
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 3.dp, start = 2.dp, end = 2.dp),
                        )
                    }
                }

                Text(
                    com.squeeze.app.i18n.tr("Tap the orb to scan"),
                    color = Hint,
                    fontSize = labelSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.offset(y = (-92).dp).graphicsLayer { alpha = progress.coerceIn(0f, 1f) },
                )
            }

            // The orb: a knurled steel plate that turns as the fan opens and closes, with a blue
            // glow that swells while it is open.
            val interaction = remember { MutableInteractionSource() }
            val orbLabel = com.squeeze.app.i18n.tr(if (open) "Scan" else "Open menu")
            Box(
                Modifier
                    .size(72.dp)
                    .graphicsLayer {
                        shadowElevation = (14 + 8 * progress).dp.toPx()
                        shape = CircleShape
                        clip = false
                        ambientShadowColor = BrandBlue
                        spotShadowColor = BrandBlue
                    }
                    .pressScale(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onToggle)
                    .semantics { contentDescription = orbLabel },
                contentAlignment = Alignment.Center,
            ) {
                // Open, the hub keeps the scan glyph: a tap there scans.
                PlateOrb(open = open, glyph = LineIcons.Scan, size = 72.dp, closeGlyph = false)
            }
        }

        // Where you are, under the closed orb.
        if (currentLabel != null) {
            Text(
                currentLabel.uppercase(),
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = labelSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 3.dp).graphicsLayer { alpha = 1f - progress.coerceIn(0f, 1f) },
            )
        }
    }
}
