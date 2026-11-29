package com.squeeze.app.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import com.squeeze.core.text.latinDigits
import androidx.compose.ui.text.font.FontWeight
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
 *  - **Today** — the only numbers most people need: calories and macros for a training or rest
 *    day.
 *  - **Meals** — the week of meals and the favourite foods it is built from.
 *  - **Details** — why each number is what it is, micronutrients, and the links to change the
 *    inputs.
 *
 * Nothing is typed in here. Weight and body fat come from the scan, activity from the week of
 * sports, and the meals from the favourite foods.
 */
@Composable
fun NutritionScreen(
    onScan: () -> Unit,
    onOpenTraining: () -> Unit,
    onEditGoal: () -> Unit,
    nextStep: com.squeeze.core.coach.JourneyStep? = null,
    onNextStep: () -> Unit = {},
    onPlanChanged: () -> Unit = {},
    viewModel: NutritionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(state.context?.favourites) { onPlanChanged() }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val context = state.context
        when {
            state.loading -> Unit
            context == null -> NeedsScan(onScan)
            else -> {
                val plan = context.plan
                SectionHeader(
                    title = goalLabel(context.goal),
                    eyebrow = "Your plan",
                    caption = when {
                        plan.intendedKgPerWeek < -0.01 -> "Losing ${(-plan.intendedKgPerWeek).fixed(2)} kg a week"
                        plan.intendedKgPerWeek > 0.01 -> "Gaining ${plan.intendedKgPerWeek.fixed(2)} kg a week"
                        else -> "Same weight, a leaner body"
                    },
                )
                nextStep?.let { com.squeeze.app.ui.components.NextStepBanner(it, onNextStep) }

                com.squeeze.app.ui.components.SegmentedControl(
                    options = listOf("Today", "Meals", "Details"),
                    selected = tab,
                    onSelect = { tab = it },
                )

                when (tab) {
                    0 -> TodayTab(
                        context,
                        state.showTrainingDay,
                        viewModel::showTrainingDay,
                        eaten = state.eaten,
                        onToggleEaten = viewModel::toggleEaten,
                    )
                    1 -> {
                        FavouritesSection(state, viewModel)
                        WeekSection(context, state.selectedDay, viewModel::selectDay)
                    }
                    else -> DetailsTab(context, onScan, onOpenTraining, onEditGoal)
                }
            }
        }
    }
}

@Composable
private fun NeedsScan(onScan: () -> Unit) {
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

@Composable
private fun TodayTab(
    context: NutritionContext,
    trainingDay: Boolean,
    onDayType: (Boolean) -> Unit,
    eaten: List<com.squeeze.app.data.db.MealLogEntity> = emptyList(),
    onToggleEaten: (Meal) -> Unit = {},
) {
    val plan = context.plan
    val day = if (trainingDay) plan.trainingDay else plan.restDay

    com.squeeze.app.ui.components.SegmentedControl(
        options = listOf("Training day", "Rest day"),
        selected = if (trainingDay) 0 else 1,
        onSelect = { onDayType(it == 0) },
    )

    BrandCard(Modifier.fillMaxWidth().entrance(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The ring is the day's target against maintenance: full at maintenance, short
            // of it in a deficit, past it (capped) in a surplus.
            com.squeeze.app.ui.components.ProgressRing(
                progress = (day.calories.toFloat() / plan.maintenanceCalories.coerceAtLeast(1)).coerceIn(0f, 1f),
                size = 124.dp,
                stroke = 12.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    com.squeeze.app.ui.components.AnimatedNumber(
                        value = day.calories.toDouble(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text("kcal target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val total = (day.proteinG * 4f + day.carbsG * 4f + day.fatG * 9f).coerceAtLeast(1f)
                MacroLine("Protein", day.proteinG, day.proteinG * 4f / total, com.squeeze.app.ui.theme.Brand.IconBlueLight)
                MacroLine("Carbs", day.carbsG, day.carbsG * 4f / total, MaterialTheme.colorScheme.primary)
                MacroLine("Fat", day.fatG, day.fatG * 9f / total, com.squeeze.app.ui.theme.Brand.OutlineBlue)
            }
        }
        Text(
            "Maintenance ≈ %,d kcal".format(plan.maintenanceCalories),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 12.dp),
        )
        Box(Modifier.height(6.dp))
        Text(
            "Water ${plan.waterLitres} L · Fibre ${plan.fiberG} g · Sodium ${"%,d".format(plan.sodiumMg)} mg",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (plan.adjustmentKcal != 0) {
        NoticePill(
            "Adjusted ${if (plan.adjustmentKcal > 0) "+" else ""}${plan.adjustmentKcal} kcal from your weight trend",
        )
    }
    plan.warnings.take(2).forEach { warning ->
        Text("• $warning", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    // Today's meals, in the order they are eaten, the one around training marked.
    val today = java.time.LocalDate.now().dayOfWeek.value - 1
    plan.week.getOrNull(today)?.let { dayPlan ->
        EatenTodayCard(target = dayPlan.macros, eaten = eaten)
        MealTimeline(
            dayPlan.meals,
            eaten = eaten.map { it.mealName }.toSet(),
            onToggle = onToggleEaten,
        )
    }

    val gaps = plan.micros.filter { it.short }
    gaps.firstOrNull()?.let { gap ->
        val amber = androidx.compose.ui.graphics.Color(0xFFF59E0B)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(amber.copy(alpha = 0.12f))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${(gap.supplied / gap.target * 100).toInt()}%",
                style = MaterialTheme.typography.titleLarge,
                color = if (com.squeeze.app.ui.theme.LocalIsDarkTheme.current) androidx.compose.ui.graphics.Color(0xFFF8B84A) else androidx.compose.ui.graphics.Color(0xFFB45309),
            )
            Text(
                "${gap.nutrient.label} is short this week" +
                    (if (gaps.size > 1) " (and ${gaps.size - 1} more)" else "") + ", see Details for the foods that fix it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun MacroLine(label: String, grams: Int, share: Float, colour: androidx.compose.ui.graphics.Color) {
    val fill by androidx.compose.animation.core.animateFloatAsState(share, androidx.compose.animation.core.tween(900), label = "macro")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("$grams g", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.outline),
        ) {
            Box(Modifier.fillMaxWidth(fill.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(colour))
        }
    }
}

/** Calories and macros eaten so far today, against today's plan. */
@Composable
private fun EatenTodayCard(target: com.squeeze.core.nutrition.Macros, eaten: List<com.squeeze.app.data.db.MealLogEntity>) {
    val kcal = eaten.sumOf { it.calories }
    val protein = eaten.sumOf { it.proteinG }
    val carbs = eaten.sumOf { it.carbsG }
    val fat = eaten.sumOf { it.fatG }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF2F8CFF), Color(0xFF0E4BD8), Color(0xFF081C45)),
                ),
            )
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text("Eaten today", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text("Target %,d kcal".format(target.calories), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "%,d kcal".format(kcal),
            color = Color.White,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
        )
        Box(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.2f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((kcal.toFloat() / target.calories.coerceAtLeast(1)).coerceIn(0f, 1f))
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            listOf(
                Triple("Protein", protein, target.proteinG),
                Triple("Carbs", carbs, target.carbsG),
                Triple("Fat", fat, target.fatG),
            ).forEach { (name, got, goal) ->
                Column(Modifier.weight(1f)) {
                    Text("$got g", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("$name of $goal", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Text(
            "Tick each meal once eaten.",
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** A day's meals as a timeline: a dot per meal, the line joining them, cards beside. */
@Composable
private fun MealTimeline(
    meals: List<Meal>,
    /** Today's ticked meals; null on other days, where there is nothing to tick. */
    eaten: Set<String>? = null,
    onToggle: (Meal) -> Unit = {},
) {
    val line = MaterialTheme.colorScheme.outline
    Column {
        meals.forEachIndexed { i, meal ->
            val training = meal.name == "Around training"
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                Column(Modifier.width(22.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .padding(top = 18.dp)
                            .size(14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (training) MaterialTheme.colorScheme.primary else line),
                    )
                    if (i < meals.lastIndex) {
                        Box(Modifier.width(2.dp).weight(1f).background(line))
                    }
                }
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 10.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (training) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                        )
                        .border(1.dp, if (training) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else line, RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (eaten != null) {
                            val done = meal.name in eaten
                            Box(
                                Modifier
                                    .padding(end = 10.dp)
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (done) Color(0xFF16A34A) else Color.Transparent)
                                    .border(2.dp, if (done) Color(0xFF16A34A) else line, RoundedCornerShape(12.dp))
                                    .clickable(onClickLabel = if (done) "Mark not eaten" else "Mark eaten") { onToggle(meal) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (done) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(if (training) "Pre/post-workout" else meal.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(
                            "${meal.macros.calories} kcal · ${meal.macros.proteinG} g P",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (training) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        // Each name translated on its own: a joined line has no key of its own, so
                        // only the names that happened to match inside it came out in Arabic.
                        meal.items.joinToString(" · ") { item ->
                            val name = if (item.food.startsWith("Vegetables")) com.squeeze.app.i18n.tr("Vegetables") else com.squeeze.app.i18n.tr(item.food)
                            "\u2068$name ${item.grams} ${com.squeeze.app.i18n.tr("g")}\u2069"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailsTab(
    context: NutritionContext,
    onScan: () -> Unit,
    onOpenTraining: () -> Unit,
    onEditGoal: () -> Unit,
) {
    val plan = context.plan
    SectionHeader(title = "The numbers behind your plan", caption = "Every number, from your data")
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            plan.reasoning.forEachIndexed { i, line ->
                Row {
                    Text(
                        "${i + 1}.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(24.dp),
                    )
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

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
    SecondaryButton(text = "Goal & deadline", onClick = onEditGoal)

    Text(
        "General guidance for healthy adults. If you have a medical condition or are pregnant, consult your doctor first.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Protein, carbs and fat as shares of the day's calories, in one bar. */
@Composable
private fun MacroBar(day: Macros) {
    val p = day.proteinG * 4f
    val c = day.carbsG * 4f
    val f = day.fatG * 9f
    val total = (p + c + f).coerceAtLeast(1f)
    Row(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp)),
    ) {
        Box(Modifier.weight((p / total).coerceAtLeast(0.001f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Box(Modifier.weight((c / total).coerceAtLeast(0.001f)).fillMaxHeight().background(MaterialTheme.colorScheme.tertiary))
        Box(Modifier.weight((f / total).coerceAtLeast(0.001f)).fillMaxHeight().background(MaterialTheme.colorScheme.secondary))
    }
    Text(
        "Protein ${(p / total * 100).toInt()}% · Carbs ${(c / total * 100).toInt()}% · Fat ${(f / total * 100).toInt()}%",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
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
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colour))
        }
    }
}

@Composable
private fun MealCard(meal: Meal) {
    BrandCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                meal.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${meal.macros.calories} kcal · ${meal.macros.proteinG}P ${meal.macros.carbsG}C ${meal.macros.fatG}F",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.height(6.dp))
        meal.items.forEach { item ->
            Row {
                Text(item.food, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${item.grams} g", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Favourite foods, grouped; the week of meals is built from these. */
@Composable
private fun FavouritesSection(state: NutritionUiState, viewModel: NutritionViewModel) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val open = editing || state.favourites.isEmpty() || state.favouritesDirty
    if (!open) {
        com.squeeze.app.ui.components.BrandRow(onClick = { editing = true }) {
            Column(Modifier.weight(1f)) {
                Text("Built from your ${state.favourites.size} favourite foods", style = MaterialTheme.typography.titleSmall)
                Text("Your meals rotate through them", style = MaterialTheme.typography.bodySmall)
            }
            Text("Edit ›", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        AddFoodCard(state, viewModel)
        return
    }
    SectionHeader(
        title = "Your favourite foods",
        caption = "Choose what you love. Your meals are built from it.",
    )
    BrandCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FoodGroup.entries.forEach { group ->
                val foods = FoodLibrary.everything.filter { it.group == group }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(group.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = { viewModel.toggleGroup(foods.map { it.name }) }) {
                        Text(if (foods.all { it.name in state.favourites }) "Clear" else "All")
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    foods.forEach { food ->
                        FilterChip(
                            selected = food.name in state.favourites,
                            onClick = { viewModel.toggleFood(food.name) },
                            label = { Text(food.name) },
                        )
                    }
                }
            }
        }
    }
    if (state.favouritesDirty) {
        PrimaryButton(
            text = "Build my meals from these (${state.favourites.size})",
            onClick = { viewModel.buildMeals(); editing = false },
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
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { viewModel.findFood(query) }),
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.Button(
                    onClick = { viewModel.findFood(query) },
                    enabled = query.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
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
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.customFoods.forEach { name ->
                        androidx.compose.material3.InputChip(
                            selected = name in state.favourites,
                            onClick = { viewModel.toggleFood(name) },
                            label = { Text(name) },
                            trailingIcon = {
                                androidx.compose.material3.Text(
                                    "✕",
                                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { viewModel.removeCustomFood(name) }.padding(4.dp),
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
private fun FoodResultRow(title: String, detail: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Button(onClick = onClick, shape = RoundedCornerShape(14.dp)) { Text(action) }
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
            singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (invalid) Text("Check the numbers: per 100 g they add up to 100 at most.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        PrimaryButton(text = "Add to my meals", onClick = { invalid = !onAdd(name, group, num(protein), num(carbs), num(fat)) })
    }
}

private fun Double.fmt(): String = if (this == kotlin.math.floor(this)) toInt().toString() else "%.1f".format(this)

/** The seven days of meals. */
@Composable
private fun WeekSection(context: NutritionContext, selected: Int, onSelect: (Int) -> Unit) {
    val week = context.plan.week
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        week.forEachIndexed { i, day ->
            FilterChip(selected = selected == i, onClick = { onSelect(i) }, label = { Text(day.name.substringBefore(" ·")) })
        }
    }
    week.getOrNull(selected)?.let { day ->
        val m = day.macros
        Text(
            "${day.name.substringAfter("· ", "")} day · ${m.calories} kcal · ${m.proteinG} g protein · ${m.carbsG} g carbs · ${m.fatG} g fat",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MealTimeline(day.meals)
    }
}
