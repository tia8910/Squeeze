package com.squeeze.app.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.FoldArrow
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.Mark
import com.squeeze.app.ui.components.Marks
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.nutrition.Micronutrient
import com.squeeze.core.nutrition.NutritionPlan
import com.squeeze.core.nutrition.PickAdvice
import com.squeeze.core.nutrition.Supplement

/** The week covers everything, and what the plan put in to make it so. */
@Composable
internal fun CompleteCard(plan: NutritionPlan, teen: Boolean) {
    if (plan.micros.isEmpty() || plan.micros.any { it.short }) return
    var open by rememberSaveable { mutableStateOf(false) }
    val added = plan.additions.size + plan.supplements.size
    BrandCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(SqueezeShape.Tile)
                .clickable(enabled = added > 0, role = Role.Button) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(LineIcons.Shield, size = 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Your week is complete", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "All ${plan.micros.size} vitamins and minerals covered, at your calories and protein.",
                    color = Ink.sub, fontSize = 13.5.sp, lineHeight = 19.sp,
                )
                if (added > 0) Text(if (open) "Hide what was added" else "See what was added", color = Ink.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            }
            if (added > 0) FoldArrow(open, Ink.sub)
        }
        if (open) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // The same food at two meals is one thing to buy.
                plan.additions.groupBy { it.food }.forEach { (food, rows) ->
                    val days = rows.maxOf { it.daysAWeek }
                    val grams = rows.sumOf { it.grams }
                    val how = when {
                        grams == 0 -> "$days times a week, as the main food"
                        days == 7 -> "$grams g a day"
                        else -> "$grams g, $days days a week"
                    }
                    val helps = rows.flatMap { it.helps }.distinct().take(3)
                    AddedRow(food, how, if (helps.isEmpty()) "Brings you up to your calories and protein" else "For " + helps.joinToString(", ") { inside(it) })
                }
                plan.supplements.forEach { s ->
                    AddedRow(supplementName(s), "${s.amount} ${s.nutrient.unit} a day", "Your foods alone do not reach it")
                }
                if (plan.supplements.isNotEmpty()) {
                    Text(
                        if (teen) "Ask a parent or your doctor before taking a supplement." else "Taking medicine or pregnant? Ask your doctor before a supplement.",
                        color = Ink.sub, fontSize = 12.5.sp, lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddedRow(name: String, how: String, why: String) {
    Row(verticalAlignment = Alignment.Top) {
        Mark(Marks.Tick, Ink.good, 20.dp)
        Column(Modifier.padding(start = 10.dp)) {
            Text(name, color = Ink.text, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            Text(how, color = Ink.text, fontSize = 13.sp)
            Text(why, color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

private fun supplementName(s: Supplement) = when (s.nutrient) {
    Micronutrient.OMEGA_3 -> "Omega 3 supplement"
    Micronutrient.VITAMIN_D -> "Vitamin D supplement"
    else -> "Vitamin B12 supplement"
}

private fun inside(n: Micronutrient) = when (n) {
    Micronutrient.OMEGA_3 -> "omega 3"
    Micronutrient.VITAMIN_C, Micronutrient.VITAMIN_D, Micronutrient.VITAMIN_B12 -> n.label.replaceFirstChar { it.lowercase() }
    else -> n.label.lowercase()
}

/** The coach beside the food list: what the ticked foods cover, and what to tick next for the goal. */
@Composable
internal fun PickGuideCard(advice: PickAdvice, onPick: (String) -> Unit) {
    BrandCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { advice.percent / 100f },
                    modifier = Modifier.size(64.dp),
                    color = if (advice.missing.isEmpty() && advice.percent > 0) Brand.Success else Brand.BlueLight,
                    trackColor = Ink.chip,
                    strokeWidth = 6.dp,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                )
                androidx.compose.material3.Text("${advice.percent}%", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(advice.title, color = Ink.text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Text(advice.line, color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            advice.needs.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                    pair.forEach { n ->
                        Column(Modifier.weight(1f)) {
                            Text(n.label, color = Ink.sub, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Box(Modifier.padding(top = 5.dp).fillMaxWidth().height(7.dp).clip(SqueezeShape.Pill).background(Ink.chip)) {
                                Box(Modifier.fillMaxWidth().height(7.dp).animatedBar(n.percent / 100f, if (n.percent >= 95) Brand.Success else Brand.BlueLight))
                            }
                        }
                    }
                }
            }
        }
        if (advice.hints.isNotEmpty()) {
            Text("Best to add next", color = Ink.text, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                advice.hints.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Ink.chip)
                            .border(1.dp, Ink.line, SqueezeShape.Tile)
                            .clickable(role = Role.Button, onClickLabel = com.squeeze.app.i18n.tr("Add")) { onPick(h.food) }
                            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(h.food, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(h.why, color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        Text(
                            "Add", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(SqueezeShape.Pill).background(Brand.Blue).padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
