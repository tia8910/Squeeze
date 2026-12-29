package com.squeeze.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.backup.AccountAvatar
import com.squeeze.app.ui.backup.BackupViewModel
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme

/** One tab of the bar. [label] is already in the user's language. */
data class NavTab(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

/** The whole bar above the system's own navigation, the plate that stands over it included. */
private val BAR_HEIGHT = 98.dp

/** From the top of the plate down to the top edge of the bar. */
private val BAR_TOP = 26.dp
private val PLATE_SIZE = 66.dp

/**
 * The main navigation, always in sight: a full bar with a notch cut in its middle, and the steel
 * plate standing in the notch. The tabs sit two on each side with their names; the plate scans.
 * Nothing in it moves at rest.
 *
 * @param tabs four of them, start to end
 */
@Composable
fun NotchBar(tabs: List<NavTab>, scanLabel: String, onScan: () -> Unit, modifier: Modifier = Modifier) {
    val fill = if (LocalIsDarkTheme.current) Color(0xFF121E38) else Brand.Card
    val edge = Ink.line
    // Labels follow the system font size, up to one and a half times, so they still fit the bar.
    val labelSize = with(LocalDensity.current) { (12f * fontScale.coerceAtMost(1.5f) / fontScale).sp }
    Box(
        modifier
            .fillMaxWidth()
            .drawWithCache {
                val top = BAR_TOP.toPx()
                val corner = 22.dp.toPx()
                val cx = size.width / 2
                val cy = PLATE_SIZE.toPx() / 2
                val r = cy + 5.dp.toPx()
                // The edge runs flat, turns down at each shoulder, and goes round under the plate.
                fun Path.edge() {
                    moveTo(0f, top + corner)
                    quadraticTo(0f, top, corner, top)
                    lineTo(cx - r - 16.dp.toPx(), top)
                    cubicTo(cx - r - 5.dp.toPx(), top, cx - r - 1.dp.toPx(), top + 3.dp.toPx(), cx - r * 0.9945f, cy + r * 0.1045f)
                    arcTo(Rect(Offset(cx, cy), r), startAngleDegrees = 174f, sweepAngleDegrees = -168f, forceMoveTo = false)
                    cubicTo(cx + r + 1.dp.toPx(), top + 3.dp.toPx(), cx + r + 5.dp.toPx(), top, cx + r + 16.dp.toPx(), top)
                    lineTo(size.width - corner, top)
                    quadraticTo(size.width, top, size.width, top + corner)
                }
                val line = Path().apply { edge() }
                val body = Path().apply {
                    edge()
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                val shade = Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0xFF0B2A66).copy(alpha = 0.10f)),
                    startY = 0f, endY = top + corner,
                )
                onDrawBehind {
                    // A soft shade lifts the bar off the page above it.
                    drawRect(shade)
                    drawPath(body, fill)
                    drawPath(line, edge, style = Stroke(1.dp.toPx()))
                }
            }
            .navigationBarsPadding()
            .height(BAR_HEIGHT),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = BAR_TOP, start = 6.dp, end = 6.dp).fillMaxHeight().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.take(2).forEach { Tab(it, labelSize) }
            Spacer(Modifier.width(92.dp))
            tabs.drop(2).forEach { Tab(it, labelSize) }
        }
        val interaction = remember { MutableInteractionSource() }
        // The plate and its name are one button.
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .width(84.dp)
                .fillMaxHeight()
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onScan)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.pressScale(interaction)) { PlateOrb(open = false, size = PLATE_SIZE) }
            Spacer(Modifier.weight(1f))
            Text(
                scanLabel,
                color = Ink.accent,
                fontSize = labelSize,
                lineHeight = labelSize * 1.15f,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun RowScope.Tab(tab: NavTab, labelSize: androidx.compose.ui.unit.TextUnit) {
    val color = if (tab.selected) Ink.accent else Ink.sub
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(SqueezeShape.Card)
            .selectable(selected = tab.selected, role = Role.Tab, onClick = tab.onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(25.dp))
        Text(
            tab.label,
            color = color,
            fontSize = labelSize,
            lineHeight = labelSize * 1.15f,
            fontWeight = if (tab.selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 3.dp),
        )
        Box(
            Modifier.padding(top = 4.dp).size(width = 20.dp, height = 3.dp).clip(CircleShape)
                .background(if (tab.selected) color else Color.Transparent),
        )
    }
}

/**
 * The way to You, at the top of every tab: the signed in Google account's picture or initial, or
 * the steel figure when there is none.
 */
@Composable
fun YouButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val backup: BackupViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val account by backup.status.collectAsState()
    val label = com.squeeze.app.i18n.tr("You")
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (account.email != null) {
            AccountAvatar(account, size = 40.dp)
        } else {
            Box(Modifier.size(42.dp).background(Ink.chip, CircleShape), contentAlignment = Alignment.Center) {
                PremiumIcon(LineIcons.You, size = 32.dp)
            }
        }
    }
}
