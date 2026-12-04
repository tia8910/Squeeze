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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.i18n.Text
import kotlin.math.cos
import kotlin.math.sin

/** The app's brand blues, with gold kept to a thin accent ring. */
private val IconBlueLight = Color(0xFF36A0FF)
private val BrandBlue = Color(0xFF1768FF)
private val IconBlueDeep = Color(0xFF0757EA)
private val Navy = Color(0xFF081C45)
private val Accent = Color(0xFFF5C55E)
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
 * The resting bar: where you are on one side, a Scan shortcut on the other, and a gap in the
 * middle where the orb sits. Goes in the Scaffold's bottom bar, so content stops above it.
 */
@Composable
fun OrbitDock(currentLabel: String, currentIcon: ImageVector, scanLabel: String, onScan: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)
            .height(58.dp)
            .shadow(16.dp, RoundedCornerShape(22.dp), ambientColor = Navy, spotColor = Navy)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xF2101A2C), Color(0xF2081C45))))
            .border(1.dp, Color(0x388DB3FF), RoundedCornerShape(22.dp)),
    ) {
        Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(BrandBlue.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) { Icon(currentIcon, contentDescription = null, tint = Color(0xFF8DB3FF), modifier = Modifier.size(20.dp)) }
            Text(currentLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.padding(start = 8.dp).width(84.dp))
        }
        Row(
            Modifier
                .align(Alignment.CenterEnd)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onScan)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(scanLabel, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Icon(LineIcons.Scan, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * The orb, and the sections that fan out of it in an arc. Drawn over the whole app so the
 * fan has room and the scrim can cover the screen; only the orb takes touches while closed.
 *
 * @param items in fan order, start to end; Scan in the middle sits highest
 */
@Composable
fun BoxScope.OrbitOverlay(
    open: Boolean,
    items: List<OrbitItem>,
    currentIcon: ImageVector,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = open, onBack = onDismiss)
    val progress by animateFloatAsState(
        if (open) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "orbit",
    )
    val scrim by animateFloatAsState(if (open) 1f else 0f, tween(260), label = "scrim")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    if (scrim > 0.01f) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = scrim }
                .background(Brush.verticalGradient(listOf(Color(0x8C07101F), Color(0xEB081C45))))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
    }

    val glow = rememberInfiniteTransition(label = "orb glow")
    val pulse by glow.animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "pulse")

    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 6.dp), contentAlignment = Alignment.Center) {
        // The fan: each section flies out on its own angle, Scan highest in the middle.
        val n = items.size
        items.forEachIndexed { i, item ->
            val deg = 168.0 - i * (156.0 / (n - 1).coerceAtLeast(1))
            val rad = Math.toRadians(deg)
            val r = if (item.scan) 132f else 120f
            val x = (cos(rad) * r).toFloat() * (if (rtl) -1 else 1)
            val y = (-sin(rad) * r).toFloat()
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier
                    .offset(x = (x * progress).dp, y = (y * progress).dp)
                    .graphicsLayer {
                        alpha = progress.coerceIn(0f, 1f)
                        val s = 0.3f + 0.7f * progress * (if (item.scan) 1.1f else 1f)
                        scaleX = s
                        scaleY = s
                    }
                    .size(64.dp)
                    .shadow(if (item.selected || item.scan) 12.dp else 0.dp, shape, ambientColor = BrandBlue, spotColor = BrandBlue)
                    .clip(shape)
                    .background(
                        when {
                            item.selected -> Brush.linearGradient(listOf(IconBlueLight, IconBlueDeep))
                            item.scan -> Brush.linearGradient(listOf(BrandBlue, Navy))
                            else -> Brush.linearGradient(listOf(Color(0xEB101A2C), Color(0xEB101A2C)))
                        },
                    )
                    .border(
                        if (item.selected || item.scan) 1.5.dp else 1.dp,
                        if (item.selected || item.scan) Accent.copy(alpha = 0.85f) else Color(0x478DB3FF),
                        shape,
                    )
                    .clickable(enabled = open, role = Role.Tab, onClick = item.onClick),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, contentDescription = null, tint = if (item.selected || item.scan) Color.White else Soft, modifier = Modifier.size(24.dp))
                Text(item.label, color = if (item.selected || item.scan) Color.White else Soft, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
            }
        }

        // The orb: brand blue, a soft breathing glow, a thin gold ring.
        val interaction = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(74.dp)
                .shadow((14 + 8 * pulse).dp, CircleShape, ambientColor = BrandBlue, spotColor = BrandBlue)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF5BB4FF), BrandBlue, IconBlueDeep, Navy)))
                .border(1.5.dp, Accent.copy(alpha = 0.85f), CircleShape)
                .pressScale(interaction)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (open || progress > 0.5f) LineIcons.Plus else currentIcon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = 135f * progress },
            )
        }
    }
}
