package com.squeeze.app.ui.nutrition

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.nutrition.FoodGroup
import com.squeeze.core.nutrition.Macros
import com.squeeze.core.nutrition.Meal

@Composable
private fun fuelMuted() = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted

@Composable
private fun fuelCard() = if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card

@Composable
private fun fuelLine() = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line

/** Goal and pace as two pills under the screen title. */
@Composable
internal fun FuelPills(goal: String, pace: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.clip(SqueezeShape.Pill).background(Brand.Success.copy(alpha = 0.14f)).padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(
                com.squeeze.app.ui.components.LineIcons.Target,
                contentDescription = null,
                tint = Brand.Success,
                modifier = Modifier.size(14.dp),
            )
            Text(
                goal,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                // Brand.Success is 3.1:1 on the light ground; Ink.good reads in both themes.
                color = com.squeeze.app.ui.components.Ink.good,
                modifier = Modifier.padding(start = 5.dp),
            )
        }
        Text(
            pace,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = fuelMuted(),
            modifier = Modifier.clip(SqueezeShape.Pill).background(fuelCard()).border(1.dp, fuelLine(), SqueezeShape.Pill).padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

/**
 * The day at a glance: the shaker filling with what was eaten, calories left on it, eaten against
 * the target, and water a glass at a time. The water figure is the same store as the glasses card
 * below it.
 */
@Composable
internal fun FuelHero(
    target: Int,
    eaten: Int,
    training: Boolean,
    isToday: Boolean,
    waterLitres: Double,
    waterMl: Int = 0,
    onAddWater: () -> Unit = {},
    /** Grams of protein, carbs and fat eaten so far. */
    grams: Triple<Int, Int, Int> = Triple(0, 0, 0),
    /** Meals ticked today: one more pours into the shaker. */
    meals: Int = 0,
) {
    val left = (target - eaten).coerceAtLeast(0)
    val kcal = listOf(grams.first * 4, grams.second * 4, grams.third * 9)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Sheet)
            .background(Brush.verticalGradient(listOf(Color(0xFF12306A), Brand.Navy)))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (training) "TRAINING DAY" else "REST DAY",
            color = Color(0xFFB9D3FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp,
        )
        com.squeeze.app.ui.motion.Shaker(
            kcal = kcal,
            target = target,
            number = if (isToday) left else target,
            caption = tr(if (isToday) "kcal left" else "kcal target"),
            pours = meals,
            describe = tr("{0} of {1} kcal eaten").replace("{0}", "$eaten").replace("{1}", "$target"),
            modifier = Modifier.fillMaxWidth().height(252.dp),
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                com.squeeze.app.ui.motion.CountUp(eaten.toDouble(), { kotlin.math.round(it).toLong().toString() }) { shown ->
                    androidx.compose.material3.Text(shown, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                androidx.compose.material3.Text(tr(" / $target kcal"), color = Color(0xFFB9D3FF), fontSize = 13.sp)
            }
        }
        if (isToday) WaterRow(waterLitres, waterMl, onAddWater)
    }
}

@Composable
private fun WaterRow(waterLitres: Double, ml: Int, onAdd: () -> Unit) {
    val goal = (waterLitres * 1000).toInt().coerceAtLeast(1000)
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.clip(SqueezeShape.Chip).background(Color(0x4D050B18)).padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(
                com.squeeze.app.ui.components.LineIcons.Drop,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                com.squeeze.app.ui.motion.CountUp(ml / 1000.0, { "%.1f".format(it) }, durationMillis = 700) { shown ->
                    androidx.compose.material3.Text(
                        "\u2066$shown / ${"%.1f".format(goal / 1000.0)}\u2069 " + tr("L"),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
        androidx.compose.material3.Text(
            "+",
            color = Brand.Navy,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .pressClickable(shape = SqueezeShape.Chip, pressedScale = 0.92f, onClick = onAdd)
                .background(Color.White)
                .semantics { contentDescription = com.squeeze.app.i18n.tr("Add a glass of water") }
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

/** Protein, carbs and fat: eaten against the day's target when it is today, else the target. */
@Composable
internal fun MacroTriple(target: Macros, eaten: Triple<Int, Int, Int>?) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(fuelCard())
            .border(1.dp, fuelLine(), SqueezeShape.Card)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        listOf(
            Triple("Protein", target.proteinG to (eaten?.first), Color(0xFF1768FF)),
            Triple("Carbs", target.carbsG to (eaten?.second), Color(0xFF64B6FF)),
            Triple("Fat", target.fatG to (eaten?.third), Color(0xFF7C8DB5)),
        ).forEach { (label, values, colour) ->
            val (goal, got) = values
            val fill = ((got ?: goal).toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f)
            Column(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        com.squeeze.app.ui.motion.CountUp((got ?: goal).toDouble(), { kotlin.math.round(it).toLong().toString() }) { shown ->
                            androidx.compose.material3.Text(shown, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        if (got != null) androidx.compose.material3.Text(" /${goal}${tr("g")}", fontSize = 11.sp, color = fuelMuted())
                        else androidx.compose.material3.Text(" ${tr("g")}", fontSize = 11.sp, color = fuelMuted())
                    }
                }
                Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = fuelMuted())
                Box(
                    Modifier.padding(top = 6.dp).fillMaxWidth().height(7.dp).clip(SqueezeShape.Pill)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
                ) {
                    // Fills to today's total in the draw phase: no relayout per frame.
                    Box(Modifier.fillMaxWidth().height(7.dp).animatedBar(fill, colour, minFraction = 0.02f))
                }
            }
        }
    }
}

/** Monday to Sunday with each day's kind; today is where the strip opens. */
@Composable
internal fun FuelDays(trainingDays: List<Boolean>, selected: Int, todayIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        trainingDays.forEachIndexed { i, training ->
            val on = i == selected
            Column(
                Modifier
                    .weight(1f)
                    .clip(SqueezeShape.Tile)
                    .background(if (on) MaterialTheme.colorScheme.onBackground else fuelCard())
                    .border(1.dp, if (on) Color.Transparent else fuelLine(), SqueezeShape.Tile)
                    .clickable { onSelect(i) }
                    .padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.material3.Text(
                    com.squeeze.app.ui.training.dayShort(i),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    color = when {
                        on -> MaterialTheme.colorScheme.background
                        i == todayIndex -> MaterialTheme.colorScheme.primary
                        else -> fuelMuted()
                    },
                )
                androidx.compose.material3.Icon(if (training) com.squeeze.app.ui.components.LineIcons.Train else com.squeeze.app.ui.components.LineIcons.Bed, contentDescription = null, tint = if (on) MaterialTheme.colorScheme.background else fuelMuted(), modifier = Modifier.padding(top = 3.dp).size(18.dp))
            }
        }
    }
}

private fun mealIcon(name: String): androidx.compose.ui.graphics.vector.ImageVector = when (name) {
    "Breakfast" -> com.squeeze.app.ui.components.LineIcons.Sun
    "Lunch" -> com.squeeze.app.ui.components.LineIcons.Fuel
    "Around training" -> com.squeeze.app.ui.components.LineIcons.Bolt
    else -> com.squeeze.app.ui.components.LineIcons.Moon
}

/** One meal: a header with its icon and tick, each food on its own line, then kcal and protein. */
@Composable
internal fun FuelMealCard(
    meal: Meal,
    done: Boolean?,
    /** The meal as planned, when today has changed its amounts. */
    was: Meal? = null,
    skipped: Boolean = false,
    /** Skips the meal, or takes the skip back; null on days that are not today. */
    onSkip: (() -> Unit)? = null,
    onToggle: () -> Unit,
) {
    val training = meal.name == "Around training"
    val icon = mealIcon(meal.name)
    val shape = SqueezeShape.Card
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (done == true) 0.7f else if (skipped) 0.5f else 1f)
            // A tappable meal sinks under the finger; the whole card, ripple inside its corners.
            .then(if (done != null) Modifier.pressClickable(shape = shape, onClick = onToggle) else Modifier.clip(shape))
            .background(
                if (training) Brush.linearGradient(listOf(Color(0x381F5BFF), Color(0x0F1F5BFF)))
                else Brush.linearGradient(listOf(fuelCard(), fuelCard())),
            )
            // A tap on a meal stays silent: sounds are for moments, not buttons.
            .border(1.dp, if (training) Color(0x5960A5FA) else fuelLine(), shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.PremiumIcon(icon, size = 46.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(meal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                if (training) {
                    Text(
                        "Before and after training",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        // #36A0FF is 2.7:1 on the white card; the theme accent reads in both.
                        color = com.squeeze.app.ui.components.Ink.accent,
                    )
                }
            }
            if (done != null) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (done) Brand.Success else Color.Transparent)
                        .border(2.dp, if (done) Brand.Success else fuelLine(), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (done) com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, Color.White, 18.dp) }
            }
        }

        // Each food on its own line, the amount lined up on the far side.
        Column(Modifier.padding(top = 10.dp)) {
            meal.items.forEachIndexed { i, item ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(fuelLine().copy(alpha = 0.6f)))
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Brand.BlueLight))
                    Text(
                        if (item.food.startsWith("Vegetables")) "Vegetables" else item.food,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        maxLines = 1,
                    )
                    androidx.compose.material3.Text(
                        (was?.items?.firstOrNull { it.food == item.food }?.grams?.takeIf { it != item.grams }?.let { tr("was {0}").replace("{0}", "$it") + "   " } ?: "") + "⁦${item.grams} ${tr("g")}⁩",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = fuelMuted(),
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MacroPill("⁦${meal.macros.calories}⁩ " + tr("kcal"), com.squeeze.app.ui.components.Ink.accent)
            MacroPill("⁦${meal.macros.proteinG} ${tr("g")}⁩ " + tr("protein"), com.squeeze.app.ui.components.Ink.accent)
            if (onSkip != null && done != true) {
                Box(Modifier.weight(1f))
                Text(
                    if (skipped) "Eat it after all" else "Skip",
                    color = com.squeeze.app.ui.components.Ink.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.clip(SqueezeShape.Pill).clickable(onClick = onSkip).padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun MacroPill(text: String, colour: Color) {
    androidx.compose.material3.Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        color = colour,
        maxLines = 1,
        modifier = Modifier.clip(SqueezeShape.Pill).background(colour.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** Food groups as pills; the chosen group's foods as a cloud of chips beneath. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FoodPicker(
    group: FoodGroup,
    onGroup: (FoodGroup) -> Unit,
    foods: List<String>,
    picked: Set<String>,
    /** What a food is good for here, under its name. */
    tags: Map<String, String> = emptyMap(),
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FoodGroup.entries.forEach { g ->
            val on = g == group
            Text(
                g.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                color = if (on) MaterialTheme.colorScheme.background else fuelMuted(),
                modifier = Modifier
                    .clip(SqueezeShape.Tile)
                    .background(if (on) MaterialTheme.colorScheme.onBackground else fuelCard())
                    .border(1.dp, if (on) Color.Transparent else fuelLine(), SqueezeShape.Tile)
                    .clickable { onGroup(g) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(fuelCard())
            .border(1.dp, fuelLine(), SqueezeShape.Card)
            .padding(16.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            foods.forEach { name ->
                val on = name in picked
                Row(
                    Modifier
                        .clip(SqueezeShape.Pill)
                        .background(if (on) Brand.Success.copy(alpha = 0.16f) else Color.Transparent)
                        .border(1.dp, if (on) Brand.Success.copy(alpha = 0.5f) else fuelLine(), SqueezeShape.Pill)
                        .toggleable(value = on, role = androidx.compose.ui.semantics.Role.Checkbox) { onToggle(name) }
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (on) com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, com.squeeze.app.ui.components.Ink.good, 18.dp, Modifier.padding(end = 6.dp))
                    Column {
                        Text(
                            name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            // Ink.good: Brand.Success on its own 16% tint is 2.9:1 in light theme.
                            color = if (on) com.squeeze.app.ui.components.Ink.good else com.squeeze.app.ui.components.Ink.text,
                        )
                        tags[name]?.let { Text(it, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = com.squeeze.app.ui.components.Ink.accent) }
                    }
                }
            }
        }
        Text(
            if (foods.isNotEmpty() && foods.all { it in picked }) "Clear" else "All",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 10.dp).clip(SqueezeShape.Pill).clickable(onClick = onToggleAll).padding(vertical = 4.dp),
        )
    }
    if (picked.isNotEmpty()) Row(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Panel)
            .background(Brand.Success.copy(alpha = 0.1f))
            .border(1.dp, Brand.Success.copy(alpha = 0.25f), SqueezeShape.Panel)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Check, size = 36.dp)
        Text(
            (if (picked.size == 1) "1 food picked" else "${picked.size} foods picked") + " · meals tuned to " + (if (picked.size == 1) "it" else "them"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = com.squeeze.app.ui.components.Ink.good,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** A number and what it is, in a tile. */
@Composable
internal fun PlanTile(value: String, label: String, modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, accent: Color? = null) {
    Column(
        modifier
            .clip(SqueezeShape.Panel)
            .background(fuelCard())
            .border(1.dp, fuelLine(), SqueezeShape.Panel)
            .padding(13.dp),
    ) {
        icon?.let { com.squeeze.app.ui.components.PremiumIcon(it, Modifier.padding(bottom = 8.dp), size = 38.dp) }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            androidx.compose.material3.Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = accent ?: MaterialTheme.colorScheme.onBackground)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = fuelMuted())
    }
}

/** The reasons behind the plan, one line each with an icon. */
@Composable
internal fun ReasonList(lines: List<String>) {
    val icons = with(com.squeeze.app.ui.components.LineIcons) { listOf(Scale, Flame, Train, Fuel, Target, Steps, Plate, Drop) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(fuelCard())
            .border(1.dp, fuelLine(), SqueezeShape.Card)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        lines.forEachIndexed { i, line ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(fuelLine()))
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(icons[i % icons.size], size = 38.dp)
                Text(line, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 14.dp))
            }
        }
    }
}
