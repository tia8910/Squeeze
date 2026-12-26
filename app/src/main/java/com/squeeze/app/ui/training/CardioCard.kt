package com.squeeze.app.ui.training

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.workout.GoalCardio
import com.squeeze.core.workout.PlannedItem
import com.squeeze.core.workout.Sport

/** How to do it, in one line. */
private fun tipFor(item: PlannedItem): String = when (item.name) {
    "Incline walk" -> "Incline 4 to 8, at a pace you can hold. Hands off the rails."
    "Easy bike" -> "A light gear and smooth legs. Sit tall."
    else -> "Quick steps, arms moving, shoulders loose."
}

/**
 * The cardio that ends a strength session: what it is, how long, how hard, and [action] to start
 * it or to say it is done. The same card on Train and in the log.
 */
@Composable
internal fun CardioCard(item: PlannedItem, modifier: Modifier = Modifier, action: @Composable () -> Unit) {
    val bike = GoalCardio.logAs(item).first == Sport.CYCLING
    Column(
        modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card)
            .border(1.dp, Ink.line, SqueezeShape.Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIcon(if (bike) SportIcons.Bike else SportIcons.Run, size = 64.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.name, color = Ink.text, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
                Text(tipFor(item), color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Text("${item.minutes}", color = Ink.text, fontSize = 38.sp, lineHeight = 40.sp, fontFamily = Outfit, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("min", color = Ink.sub, fontSize = 13.sp)
            }
        }
        Effort()
        action()
    }
}

/** How hard it should feel: the first of three steps, and the way to tell without a watch. */
@Composable
private fun Effort() {
    val said = tr("Easy effort. You can still talk in full sentences.")
    Column(Modifier.clearAndSetSemantics { contentDescription = said }) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Easy", "Steady", "Hard").forEachIndexed { i, word ->
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(SqueezeShape.Pill).background(if (i == 0) Brand.Blue else Ink.line))
                    Text(
                        word,
                        color = if (i == 0) Ink.accent else Ink.sub, fontSize = 13.sp,
                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
            }
        }
        Text("You can still talk in full sentences.", color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
    }
}
