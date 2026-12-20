package com.squeeze.app.ui.composition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.DashboardSummary
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text

/**
 * Today in one card: training (today's session or rest), meals eaten against the day's
 * calories, water against its target, each with a small ring and each a door to its tab, and
 * a shortcut to the nutrition plan itself.
 */
@Composable
internal fun TodayList(
    summary: DashboardSummary,
    onTraining: () -> Unit,
    onMeals: () -> Unit,
    modifier: Modifier = Modifier,
    onPlan: (() -> Unit)? = null,
) {
    val fuel = summary.fuel
    val training = summary.todaysTraining
    val water = summary.waterLitres?.takeIf { it > 0.0 }
    if (training == null && fuel == null && water == null && onPlan == null) return

    Column(modifier.homeCard().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.Eyebrow("Today", modifier = Modifier.weight(1f))
            if (summary.journey.next == null) {
                Text("All done today ✓", color = Ink.good, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        var first = true
        if (training != null) {
            val planned = summary.sessionsPlanned?.takeIf { it > 0 }
            TodayRow(
                icon = LineIcons.Train,
                label = "Training",
                value = training,
                detail = planned?.let {
                    tr("{0} of {1} sessions this week").replace("{0}", "⁦${summary.sessionsDone}⁩").replace("{1}", "⁦$it⁩")
                },
                fraction = planned?.let { summary.sessionsDone / it.toFloat() },
                onClick = onTraining,
                divider = !first,
            )
            first = false
        }
        if (fuel != null) {
            val eaten = summary.eatenKcal ?: 0
            val target = fuel.calories
            TodayRow(
                icon = LineIcons.Fuel,
                label = if (summary.trainingToday) "Meals · training day" else "Meals",
                value = tr("{0} of {1} kcal").replace("{0}", "⁦%,d⁩".format(eaten)).replace("{1}", "⁦%,d⁩".format(target)),
                detail = tr("Protein {0} g · carbs {1} g · fat {2} g")
                    .replace("{0}", "⁦${fuel.proteinG}⁩").replace("{1}", "⁦${fuel.carbsG}⁩").replace("{2}", "⁦${fuel.fatG}⁩"),
                fraction = if (target > 0) eaten / target.toFloat() else 0f,
                onClick = onMeals,
                divider = !first,
            )
            first = false
        }
        if (water != null) {
            val drunk = summary.waterMl / 1000.0
            TodayRow(
                icon = LineIcons.Drop,
                label = "Water",
                value = tr("{0} of {1} L").replace("{0}", "⁦%.1f⁩".format(drunk)).replace("{1}", "⁦%.1f⁩".format(water)),
                detail = null,
                fraction = (drunk / water).toFloat(),
                onClick = onMeals,
                divider = !first,
            )
            first = false
        }
        if (onPlan != null) {
            TodayRow(
                icon = LineIcons.Target,
                label = "Nutrition plan",
                value = fuel?.let { tr("{0} kcal a day for your goal").replace("{0}", "⁦%,d⁩".format(it.calories)) }
                    ?: tr("Calories and macros for your goal"),
                detail = tr("How it is worked out, your foods and shopping list"),
                fraction = null,
                onClick = onPlan,
                divider = !first,
            )
        }
    }
}

@Composable
private fun TodayRow(
    icon: ImageVector,
    label: String,
    value: String,
    detail: String?,
    fraction: Float?,
    onClick: () -> Unit,
    divider: Boolean,
) {
    if (divider) com.squeeze.app.ui.components.Hairline()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(SqueezeShape.Tile)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = tr(label) + ". " + value + (detail?.let { ". $it" } ?: "")
            }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(icon, size = 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            com.squeeze.app.ui.components.Eyebrow(label)
            Text(
                value,
                color = Ink.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (detail != null) {
                Text(detail, color = Ink.sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (fraction != null) {
            ProgressRing(fraction.coerceIn(0f, 1f), 40.dp, 4.dp)
        }
    }
}
