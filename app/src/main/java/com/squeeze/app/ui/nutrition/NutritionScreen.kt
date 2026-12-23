package com.squeeze.app.ui.nutrition

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.motion.liquidFill
import com.squeeze.app.ui.motion.pressClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.squeeze.app.ui.components.FilterChip
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.squeeze.app.ui.components.entrance
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import com.squeeze.core.text.latinDigits
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.data.NutritionContext
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.HeroMetric
import com.squeeze.app.ui.components.NoticePill
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.SectionHeader
import com.squeeze.app.ui.components.StatRow
import com.squeeze.app.ui.components.StatTile
import com.squeeze.core.model.Goal
import com.squeeze.core.nutrition.FoodGroup
import com.squeeze.core.nutrition.FoodLibrary
import com.squeeze.core.nutrition.Macros
import com.squeeze.core.nutrition.Meal
import com.squeeze.core.nutrition.MicroCoverage
import com.squeeze.core.nutrition.Micronutrient
import com.squeeze.core.text.fixed

/**
 * Nutrition, in three places instead of one long page:
 *
 *  - **Today** — calories left, the macros, the days of the week and the meals to tick off.
 *  - **Your foods** — the favourite foods the meals are built from, and the user's own.
 *  - **Your plan** — the numbers, how they are worked out, micronutrients, and the links to
 *    change the inputs.
 *
 * Weight and body fat come from the scan, activity from the week of sports, and the meals from
 * the favourite foods. The only thing typed here is a food the app does not list.
 */
@Composable
fun NutritionScreen(
    onScan: () -> Unit,
    onOpenTraining: () -> Unit,
    onEditGoal: () -> Unit,
    nextStep: com.squeeze.core.coach.JourneyStep? = null,
    onNextStep: () -> Unit = {},
    onPlanChanged: () -> Unit = {},
    onScanMeal: () -> Unit = {},
    viewModel: NutritionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(state.context?.favourites) { onPlanChanged() }
    var tab by rememberSaveable { mutableIntStateOf(NutritionTabs.take() ?: 0) }
    // A link with a meal in it: typed in and read, for the user to check and log.
    LaunchedEffect(com.squeeze.app.data.LinkInbox.food) {
        com.squeeze.app.data.LinkInbox.food?.let {
            com.squeeze.app.data.LinkInbox.food = null
            tab = 0
            viewModel.type(it)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val context = state.context
        when {
            // A quiet loader, not a blank page, while today's plan is read.
            state.loading -> Box(Modifier.fillMaxWidth().padding(top = 96.dp), contentAlignment = Alignment.Center) {
                com.squeeze.app.ui.components.OrbitLoader()
            }
            context == null -> NeedsScan(onScan)
            else -> {
                val plan = context.plan
                FuelPills(
                    goal = if (context.teen) "Fuel to grow" else goalLabel(context.goal),
                    pace = when {
                        // Teens see no weight pace: the plan is for growth and training.
                        context.teen -> "Eat for training"
                        plan.intendedKgPerWeek < -0.01 -> "−${(-plan.intendedKgPerWeek).fixed(2)} kg/week"
                        plan.intendedKgPerWeek > 0.01 -> "+${plan.intendedKgPerWeek.fixed(2)} kg/week"
                        else -> "Same weight, leaner"
                    },
                )
                nextStep?.let { com.squeeze.app.ui.components.NextStepBanner(it, onNextStep) }

                com.squeeze.app.ui.components.SegmentedControl(
                    options = listOf("Today", "Your foods", "Your plan"),
                    selected = tab,
                    onSelect = { tab = it },
                )

                when (tab) {
                    0 -> TodayTab(context, state, viewModel, onScanMeal)
                    1 -> FavouritesSection(state, viewModel)
                    else -> DetailsTab(context, onScan, onOpenTraining, onEditGoal, state.bought, viewModel::toggleBought)
                }
            }
        }
    }
}

@Composable
private fun NeedsScan(onScan: () -> Unit) {
    com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Fuel, Modifier.padding(top = 8.dp), size = 88.dp)
    SectionHeader(
        title = "Your nutrition plan",
        eyebrow = "Nutrition",
        caption = "Built from your body. It starts with one photo.",
    )
    BrandCard(Modifier.fillMaxWidth()) {
        Text(
            "One photo and your weight. Every number here is built from them.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    PrimaryButton(text = "Start body scan", onClick = onScan)
}

private fun goalLabel(goal: Goal) = when (goal) {
    Goal.HYPERTROPHY -> "Build muscle"
    Goal.STRENGTH -> "Get stronger"
    Goal.CUT -> "Lose fat"
    Goal.RECOMP -> "Recomposition"
    Goal.MAKE_WEIGHT -> "Make weight"
}

/**
 * Today, or any day of the week: what is left to eat, the macros, the days, and the meals
 * to tick off. Other days show their targets and meals, with nothing to tick.
 */
@Composable
private fun TodayTab(context: NutritionContext, state: NutritionUiState, viewModel: NutritionViewModel, onScanMeal: () -> Unit) {
    val plan = context.plan
    val todayIndex = java.time.LocalDate.now().dayOfWeek.value - 1
    val selected = state.selectedDay ?: todayIndex
    val isToday = selected == todayIndex
    val dayPlan = context.dayPlan(selected, isToday) ?: return
    // Training days follow the planned week, so Fuel and the week agree on which days train.
    val trainingDays = context.trainingDays?.takeIf { it.size == plan.week.size } ?: plan.week.map { "training" in it.name }
    val training = "training" in dayPlan.name || trainingDays.getOrElse(selected) { false }
    val eaten = if (isToday) state.eaten else emptyList()
    // The target itself, the one Home shows, not what the day's foods happen to add up to.
    val target = if ("training" in dayPlan.name) plan.trainingDay else plan.restDay
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val fx = com.squeeze.app.ui.motion.LocalScreenFx.current
    val soundContext = androidx.compose.ui.platform.LocalContext.current

    Box(Modifier.entrance(0)) {
        FuelHero(
            target = target.calories,
            eaten = eaten.sumOf { it.calories },
            training = training,
            isToday = isToday,
            waterLitres = plan.waterLitres,
            waterMl = state.waterMl,
            onAddWater = { haptics.tick(); viewModel.addGlass() },
            grams = Triple(eaten.sumOf { it.proteinG }, eaten.sumOf { it.carbsG }, eaten.sumOf { it.fatG }),
            meals = eaten.size,
        )
    }
    Box(Modifier.entrance(1)) {
        MacroTriple(
            target,
            if (isToday) Triple(eaten.sumOf { it.proteinG }, eaten.sumOf { it.carbsG }, eaten.sumOf { it.fatG }) else null,
        )
    }
    FuelDays(
        trainingDays = trainingDays,
        selected = selected,
        todayIndex = todayIndex,
        onSelect = viewModel::selectDay,
    )
    val ticked = eaten.map { it.mealName }.toSet()
    // Today as it is going: trades made, and the open meals resized around what really happened.
    val planned = remember(dayPlan, state.foodSwaps, isToday) {
        if (!isToday) dayPlan.meals else dayPlan.meals.map { m ->
            state.foodSwaps.filter { it.first == m.name }.fold(m) { now, (_, from, to) -> com.squeeze.core.nutrition.DayBalance.trade(now, from, to) ?: now }
        }
    }
    val day = remember(planned, eaten, state.skipped, isToday) {
        val names = planned.map { it.name }.toSet()
        fun macros(e: com.squeeze.app.data.db.MealLogEntity) = Macros(e.calories, e.proteinG, e.carbsG, e.fatG)
        com.squeeze.core.nutrition.DayBalance.balance(
            plan = planned,
            target = target,
            eaten = eaten.filter { it.mealName in names }.associate { it.mealName to macros(it) },
            others = eaten.filter { it.mealName !in names }.map(::macros),
            skipped = if (isToday) state.skipped else emptySet(),
            teen = context.teen,
        )
    }
    if (isToday) {
        FoodComposer(state, viewModel, onScanMeal)
        val next = day.meals.firstOrNull { it.state == com.squeeze.core.nutrition.MealState.OPEN }?.meal
        val proteinLeft = (target.proteinG - eaten.sumOf { it.proteinG }).toInt()
        com.squeeze.app.ui.training.CoachLine(
            balanceNote(day, state, context.teen) ?: when {
                next == null -> "Every meal logged. Finish your water and sleep well."
                proteinLeft > 0 -> "%d g of protein left today. %s covers a good part of it.".format(proteinLeft, next.name)
                else -> "Protein is done for today. Keep %s light and easy.".format(next.name)
            },
        )
    }
    // What the week is short of, up top where it is seen, with the foods that fix it.
    MicroGapsCard(plan.micros.filter { it.short })
    CompleteCard(plan, context.teen)
    if (isToday) {
        // Said before the meals, where the tap happens.
        Text(
            "Tap a meal when you've eaten it.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
    // Times follow the day's training: a meal before the session and one after it.
    val times = com.squeeze.core.nutrition.FuelDay.mealTimes(dayPlan.meals.size, training, state.trainingTime)
    val timeColor = if (com.squeeze.app.ui.theme.LocalIsDarkTheme.current) androidx.compose.ui.graphics.Color(0xFF8DB3FF) else androidx.compose.ui.graphics.Color(0xFF1768FF)
    day.meals.forEachIndexed { i, dayMeal ->
        val meal = dayMeal.meal
        val skipped = dayMeal.state == com.squeeze.core.nutrition.MealState.SKIPPED
        val slot = times.getOrNull(i)
        Column {
            if (slot != null && slot.slot != com.squeeze.core.nutrition.TrainingSlot.NORMAL) {
                Row(Modifier.padding(start = 54.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(
                        com.squeeze.app.ui.components.LineIcons.Bolt,
                        contentDescription = null,
                        tint = timeColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        if (slot.slot == com.squeeze.core.nutrition.TrainingSlot.BEFORE_TRAINING) "Before training" else "After training",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        color = timeColor,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
                ) {
                    androidx.compose.material3.Text(
                        slot?.clock ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        color = timeColor,
                        modifier = Modifier.padding(top = 16.dp, end = 10.dp).width(44.dp),
                    )
                }
                Box(Modifier.weight(1f)) {
                    FuelMealCard(
                        meal,
                        done = if (isToday) meal.name in ticked else null,
                        was = dayMeal.planned.takeIf { dayMeal.changed },
                        skipped = skipped,
                        onSkip = if (isToday) ({ haptics.tick(); viewModel.skip(meal.name, !skipped) }) else null,
                    ) {
                        // A firm buzz for a meal ticked, a light one for a tick taken back.
                        if (meal.name in ticked) {
                            haptics.tick()
                        } else {
                            haptics.confirm()
                            // A meal is a moment, not a tap: it pours, and the screen splashes.
                            com.squeeze.app.audio.GymSounds.play(soundContext, com.squeeze.app.audio.GymSound.POUR)
                            fx.play(com.squeeze.app.ui.motion.Fx.SPLASH)
                        }
                        viewModel.toggleEaten(meal)
                    }
                }
            }
        }
    }
    if (isToday) {
        GapSwapCard(day, context, state, viewModel)
        // No sound: a tap on a button stays silent.
        WaterCard(plan.waterLitres, state.waterMl / 250) { glasses -> viewModel.setWater(glasses) }
    }

    if (isToday && !context.teen) RealBurnCard(plan)

    if (plan.adjustmentKcal != 0 && !context.teen) {
        NoticePill(
            "Adjusted ${if (plan.adjustmentKcal > 0) "+" else ""}${plan.adjustmentKcal} kcal from your weight trend",
        )
    }
    plan.warnings.take(2).forEach { warning ->
        // Something to know, not something that went wrong.
        Text(warning, style = MaterialTheme.typography.bodySmall, color = com.squeeze.app.ui.components.Ink.sub)
    }

}

/**
 * Water for today as glasses of 250 ml: tap the next glass to fill it, the last filled one to
 * empty it.
 */
@Composable
private fun WaterCard(litres: Double, filled: Int, onSet: (Int) -> Unit) {
    val total = com.squeeze.core.nutrition.FuelDay.glasses(litres)
    val dark = com.squeeze.app.ui.theme.LocalIsDarkTheme.current
    val water = androidx.compose.ui.graphics.Color(0xFF36A0FF)
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    com.squeeze.app.ui.components.BrandCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("WATER", style = MaterialTheme.typography.labelSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, letterSpacing = 1.4.sp, color = com.squeeze.app.ui.components.Ink.accent, modifier = Modifier.weight(1f))
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) {
                androidx.compose.material3.Text(
                    com.squeeze.core.nutrition.FuelDay.waterLine(filled, litres),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                )
            }
        }
        // Two rows of glasses at most, so a big day still fits.
        total.let { n -> (0 until n).chunked(if (n > 10) (n + 1) / 2 else n) }.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { i ->
                    val full = i < filled
                    val glass = RoundedCornerShape(topStart = SqueezeShape.SmallRadius, topEnd = SqueezeShape.SmallRadius, bottomStart = SqueezeShape.ChipRadius, bottomEnd = SqueezeShape.ChipRadius)
                    Box(
                        Modifier
                            .weight(1f)
                            // 48dp: a glass is an easy tap with a wet hand.
                            .height(48.dp)
                            .pressClickable(shape = glass, pressedScale = 0.93f) {
                                val next = if (full && i == filled - 1) filled - 1 else i + 1
                                // The glass that finishes the day's water gets the firm buzz.
                                if (next >= total && filled < total) haptics.confirm() else haptics.tick()
                                onSet(next)
                            }
                            .semantics { contentDescription = com.squeeze.app.i18n.tr(if (full) "Glass {0}, full" else "Glass {0}, empty").replace("{0}", "${i + 1}") }
                            .background(if (dark) androidx.compose.ui.graphics.Color(0xFF16223A) else androidx.compose.ui.graphics.Color(0xFFEAF1FB))
                            // Water rises into a glass as it is ticked, with a moving surface
                            // that settles; it drains back out when a glass is taken away.
                            .liquidFill(
                                level = if (full) 0.9f else 0f,
                                color = water,
                                deep = androidx.compose.ui.graphics.Color(0xFF0757EA),
                                waveHeight = 2.5.dp,
                            ),
                    )
                }
            }
        }
        Text(
            if (filled >= total) "Water done for today. Nice." else "Tap a glass each time you drink one.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/**
 * Everything the week's meals need, grouped the way a shop is, with a tick for what is in the
 * basket and a button to send the list.
 */
@Composable
private fun ShoppingCard(context: NutritionContext, bought: Set<String>, onToggle: (String) -> Unit) {
    val list = remember(context.plan) { com.squeeze.core.nutrition.FuelDay.shoppingList(context.plan.week) }
    if (list.isEmpty()) return
    var open by rememberSaveable { mutableStateOf(false) }
    val items = list.values.sumOf { it.size }
    val left = list.values.flatten().count { it.food !in bought }
    val share = androidx.compose.ui.platform.LocalContext.current
    com.squeeze.app.ui.components.BrandCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Basket, size = 46.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Shopping list", style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                Text(
                    if (left == 0) "Everything for the week is in." else "$left of $items to buy for the week",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            com.squeeze.app.ui.components.FoldArrow(open)
        }
        if (open) {
            list.forEach { (group, foods) ->
                Text(
                    (group?.label ?: "Other").uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
                )
                foods.forEach { item ->
                    val got = item.food in bought
                    Row(
                        Modifier.fillMaxWidth().clip(SqueezeShape.Chip).clickable { onToggle(item.food) }.padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(22.dp).clip(SqueezeShape.Small)
                                .background(if (got) com.squeeze.app.ui.theme.Brand.Success else androidx.compose.ui.graphics.Color.Transparent)
                                .border(1.5.dp, if (got) com.squeeze.app.ui.theme.Brand.Success else MaterialTheme.colorScheme.outline, SqueezeShape.Small),
                            contentAlignment = Alignment.Center,
                        ) { if (got) com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, androidx.compose.ui.graphics.Color.White, 16.dp) }
                        Text(
                            item.food,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (got) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                        )
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
                        ) {
                            androidx.compose.material3.Text(amountLabel(item.grams), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            SecondaryButton(
                text = "Share list",
                onClick = {
                    val body = list.entries.joinToString("\n\n") { (group, foods) ->
                        com.squeeze.app.i18n.tr(group?.label ?: "Other") + "\n" +
                            foods.joinToString("\n") { "• " + com.squeeze.app.i18n.tr(it.food) + "  " + amountLabel(it.grams) }
                    }
                    runCatching {
                        share.startActivity(
                            android.content.Intent.createChooser(
                                android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(android.content.Intent.EXTRA_TEXT, body),
                                null,
                            ),
                        )
                    }
                },
            )
        }
    }
}

private fun amountLabel(grams: Int): String =
    if (grams >= 1000) "%.1f kg".format(grams / 1000.0).replace(".0 ", " ") else "$grams g"

@Composable
private fun DetailsTab(
    context: NutritionContext,
    onScan: () -> Unit,
    onOpenTraining: () -> Unit,
    onEditGoal: () -> Unit,
    bought: Set<String> = emptySet(),
    onToggleBought: (String) -> Unit = {},
) {
    val plan = context.plan
    ShoppingCard(context, bought, onToggleBought)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanTile("%,d".format(plan.maintenanceCalories), "Daily burn", Modifier.weight(1f), icon = com.squeeze.app.ui.components.LineIcons.Flame)
        PlanTile("%,d".format(plan.trainingDay.calories), "Training day", Modifier.weight(1f), icon = com.squeeze.app.ui.components.LineIcons.Train, accent = com.squeeze.app.ui.theme.Brand.Success)
        PlanTile("%,d".format(plan.restDay.calories), "Rest day", Modifier.weight(1f), icon = com.squeeze.app.ui.components.LineIcons.Bed)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanTile(plan.leanMassKg?.let { "${it.fixed(1)} kg" } ?: "--", "Lean mass", Modifier.weight(1f), icon = com.squeeze.app.ui.components.LineIcons.Person)
        if (context.teen) {
            PlanTile("${plan.trainingDay.proteinG} g", "Protein a day", Modifier.weight(1f), icon = com.squeeze.app.ui.components.LineIcons.Fuel)
        } else {
            PlanTile(
                (if (plan.intendedKgPerWeek > 0) "+" else "") + plan.intendedKgPerWeek.fixed(2),
                "kg per week",
                Modifier.weight(1f),
                icon = com.squeeze.app.ui.components.LineIcons.Scale,
            )
        }
    }
    Text(
        "HOW IT IS WORKED OUT",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 1.4.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
    ReasonList(plan.reasoning)

    SectionHeader(title = "Micronutrients", caption = "Your average day against your targets")
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            plan.micros.forEach { MicroRow(it) }
            plan.microAdvice.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
    }

    SectionHeader(title = "Change the plan", caption = "Update these and your plan follows")
    SecondaryButton(text = if (context.hasPhysique) "Scan check-in (weight + photo)" else "Body scan (weight + photo)", onClick = onScan)
    SecondaryButton(text = "Training · ${context.trainingDaysPerWeek} days a week", onClick = onOpenTraining)
    if (!context.teen) SecondaryButton(text = "Goal & deadline", onClick = onEditGoal)

    Text(
        if (context.teen) {
            "General guidance for healthy teens who train. Eat enough to grow, and talk to a parent or your doctor before changing how you eat."
        } else {
            "General guidance, not medical advice. If you have a medical condition or are pregnant, check with your doctor first."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun amount(nutrient: Micronutrient, value: Double): String = when {
    value >= 100 -> "%,d".format(value.toInt())
    value >= 10 -> value.fixed(0)
    else -> value.fixed(1)
} + " " + nutrient.unit

@Composable
private fun MicroRow(coverage: MicroCoverage) {
    val fraction = (coverage.supplied / coverage.target).toFloat().coerceIn(0f, 1f)
    val colour = if (coverage.short) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(coverage.nutrient.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                "${amount(coverage.nutrient, coverage.supplied)} / ${amount(coverage.nutrient, coverage.target)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(SqueezeShape.Tiny)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(Modifier.fillMaxSize().animatedBar(fraction, colour))
        }
    }
}

/** Favourite foods by group, as a cloud of chips; the week of meals is built from these. */
@Composable
private fun FavouritesSection(state: NutritionUiState, viewModel: NutritionViewModel) {
    var group by rememberSaveable { mutableStateOf(FoodGroup.MEAT_POULTRY) }
    Text(
        "Pick what you love. Your meals are built from it.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // What the list does for the body and the goal, worked out again after every tick, off the main thread.
    val advice by androidx.compose.runtime.produceState<com.squeeze.core.nutrition.PickAdvice?>(null, state.favourites, state.context) {
        val context = state.context ?: return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            com.squeeze.core.nutrition.PickGuide.advise(state.favourites, context.plan, context.goal, context.teen)
        }
    }
    advice?.let { PickGuideCard(it, onPick = { food ->
        viewModel.toggleFood(food)
        FoodLibrary.byName(food)?.let { group = it.group }
    }) }
    val foods = FoodLibrary.everything.filter { it.group == group }.map { it.name }
    FoodPicker(
        group = group,
        onGroup = { group = it },
        foods = foods,
        picked = state.favourites,
        tags = advice?.tags.orEmpty(),
        onToggle = viewModel::toggleFood,
        onToggleAll = { viewModel.toggleGroup(foods) },
    )
    if (state.favouritesDirty) {
        PrimaryButton(
            text = "Build my meals from these (${state.favourites.size})",
            onClick = viewModel::buildMeals,
        )
    }
    AddFoodCard(state, viewModel)
}

/**
 * A favourite the app does not list: typed in English or Arabic, found on the phone, and
 * built straight into the meals. What the finder does not know is added from its label.
 */
@Composable
private fun AddFoodCard(state: NutritionUiState, viewModel: NutritionViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Add your own food", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text("Type it in English or Arabic. It goes straight into your meals.", style = MaterialTheme.typography.bodySmall, color = muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("e.g. Taameya, mango, halloumi") },
                    singleLine = true,
                    shape = SqueezeShape.Tile,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { viewModel.findFood(query) }),
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.Button(
                    onClick = { viewModel.findFood(query) },
                    enabled = query.isNotBlank(),
                    shape = SqueezeShape.Tile,
                ) { Text("Find") }
            }

            state.foodAdded?.let { added ->
                Text("✓ $added is in your meals now.", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = com.squeeze.app.ui.theme.Brand.Success)
            }

            state.foodBuiltIn?.let { name ->
                FoodResultRow(
                    title = name,
                    detail = "Already in the app",
                    action = "Add",
                    onClick = { viewModel.tickBuiltIn(name); query = "" },
                )
            }

            state.foodMatches.forEach { match ->
                val r = match.reference
                FoodResultRow(
                    title = r.name,
                    detail = "Per 100 g: ${r.protein.fmt()} g protein · ${r.carbs.fmt()} g carbs · ${r.fat.fmt()} g fat",
                    good = state.context?.let { c ->
                        remember(r.name, c) { com.squeeze.core.nutrition.PickGuide.about(com.squeeze.core.nutrition.FoodFinder.toFood(r), c.plan, c.goal) }
                    },
                    action = "Add",
                    onClick = { viewModel.addMatch(r); query = "" },
                )
            }

            if (state.foodNotFound) LabelForm(state.foodQuery) { name, group, p, c, f ->
                val ok = viewModel.addFromLabel(name, group, p, c, f)
                if (ok) query = ""
                ok
            }

            if (state.customFoods.isNotEmpty()) {
                Text("Your own foods", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.padding(top = 4.dp))
                androidx.compose.foundation.layout.FlowRow(Modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    state.customFoods.forEach { name ->
                        // Its numbers were typed from a label: gone by one slip of a finger is not fair.
                        var removing by remember(name) { mutableStateOf(false) }
                        if (removing) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { removing = false },
                                title = { Text("Remove $name?") },
                                text = { Text("It leaves your foods and your meals.") },
                                confirmButton = { androidx.compose.material3.TextButton(onClick = { removing = false; viewModel.removeCustomFood(name) }) { Text("Remove") } },
                                dismissButton = { androidx.compose.material3.TextButton(onClick = { removing = false }) { Text("Keep it") } },
                            )
                        }
                        androidx.compose.material3.InputChip(
                            selected = name in state.favourites,
                            onClick = { viewModel.toggleFood(name) },
                            label = { Text(name) },
                            trailingIcon = {
                                com.squeeze.app.ui.components.Mark(
                                    com.squeeze.app.ui.components.Marks.Close,
                                    size = 18.dp,
                                    modifier = Modifier.clip(SqueezeShape.Pill).clickable(onClickLabel = com.squeeze.app.i18n.tr("Remove")) { removing = true }.size(38.dp).padding(10.dp),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FoodResultRow(title: String, detail: String, action: String, good: String? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Tile)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            good?.let { Text("For your goal: $it", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = com.squeeze.app.ui.components.Ink.good) }
        }
        androidx.compose.material3.Button(onClick = onClick, shape = SqueezeShape.Tile) { Text(action) }
    }
}

/** Not found: the name, its group, and the three numbers from the label, per 100 g. */
@Composable
private fun LabelForm(
    typed: String,
    onAdd: (String, FoodGroup, Double?, Double?, Double?) -> Boolean,
) {
    var name by rememberSaveable(typed) { mutableStateOf(typed) }
    var group by rememberSaveable { mutableStateOf(FoodGroup.GRAINS) }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    fun num(s: String) = s.trim().replace(',', '.').latinDigits().toDoubleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Not in the app yet. Add it from the label, per 100 g.", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        androidx.compose.material3.OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { Text("Name") },
            singleLine = true, shape = SqueezeShape.Tile, modifier = Modifier.fillMaxWidth(),
        )
        androidx.compose.foundation.layout.FlowRow(Modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            FoodGroup.entries.forEach { g ->
                FilterChip(selected = g == group, onClick = { group = g }, label = { Text(g.label) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple("Protein (g)", protein, { v: String -> protein = v }),
                Triple("Carbs (g)", carbs, { v: String -> carbs = v }),
                Triple("Fat (g)", fat, { v: String -> fat = v }),
            ).forEach { (label, value, set) ->
                androidx.compose.material3.OutlinedTextField(
                    value = value,
                    onValueChange = { set(it.take(5)) },
                    label = { Text(label) },
                    singleLine = true,
                    shape = SqueezeShape.Tile,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (invalid) Text("Check the numbers. Per 100 g, they can't add up to more than 100.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        PrimaryButton(text = "Add to my meals", onClick = { invalid = !onAdd(name, group, num(protein), num(carbs), num(fat)) })
    }
}

private fun Double.fmt(): String = if (this == kotlin.math.floor(this)) toInt().toString() else "%.1f".format(this)

/**
 * The nutrients this week's plan is short of: the worst one up front with its share of the
 * target, and a tap opens every gap with the foods that close it.
 */
@Composable
private fun MicroGapsCard(gaps: List<com.squeeze.core.nutrition.MicroCoverage>) {
    if (gaps.isEmpty()) return
    val sorted = gaps.sortedBy { it.percent }
    val first = sorted.first()
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val amber = androidx.compose.ui.graphics.Color(0xFFF59E0B)
    val ink = if (com.squeeze.app.ui.theme.LocalIsDarkTheme.current) androidx.compose.ui.graphics.Color(0xFFF8B84A) else androidx.compose.ui.graphics.Color(0xFFB45309)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Panel)
            .background(amber.copy(alpha = 0.12f))
            .clickable(onClickLabel = com.squeeze.app.i18n.tr(if (open) "Hide foods" else "Show foods")) { open = !open }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${first.percent}%", style = MaterialTheme.typography.titleLarge, color = ink)
            Text(
                "${first.nutrient.label} is short this week" +
                    (if (sorted.size > 1) " (and ${sorted.size - 1} more)" else "") + ".",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 12.dp).weight(1f),
            )
            com.squeeze.app.ui.components.FoldArrow(open, ink, modifier = Modifier.padding(start = 8.dp))
        }
        if (!open) {
            Text("Tap to see the foods that fix it.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        } else {
            sorted.forEach { g ->
                Column(Modifier.padding(top = 10.dp)) {
                    Text(
                        "${g.nutrient.label} · ${g.percent}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                        color = ink,
                    )
                    Text(
                        "Add " + g.nutrient.fixes + ".",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** A tab for Fuel to open on, asked for by a shortcut elsewhere; taken once. */
object NutritionTabs {
    const val PLAN = 2
    private var pending: Int? = null

    fun request(tab: Int) {
        pending = tab
    }

    fun take(): Int? = pending.also { pending = null }
}
