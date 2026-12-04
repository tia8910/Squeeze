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
import androidx.compose.ui.unit.sp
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
                FuelPills(
                    goal = goalLabel(context.goal),
                    pace = when {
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
                    0 -> TodayTab(context, state, viewModel)
                    1 -> FavouritesSection(state, viewModel)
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

/**
 * Today, or any day of the week: what is left to eat, the macros, the days, and the meals
 * to tick off. Other days show their targets and meals, with nothing to tick.
 */
@Composable
private fun TodayTab(context: NutritionContext, state: NutritionUiState, viewModel: NutritionViewModel) {
    val plan = context.plan
    val todayIndex = java.time.LocalDate.now().dayOfWeek.value - 1
    val selected = state.selectedDay ?: todayIndex
    val dayPlan = plan.week.getOrNull(selected) ?: return
    val isToday = selected == todayIndex
    val training = "training" in dayPlan.name
    val eaten = if (isToday) state.eaten else emptyList()
    val target = dayPlan.macros

    Box(Modifier.entrance(0)) {
        FuelHero(
            target = target.calories,
            eaten = eaten.sumOf { it.calories },
            training = training,
            isToday = isToday,
            waterLitres = plan.waterLitres,
        )
    }
    Box(Modifier.entrance(1)) {
        MacroTriple(
            target,
            if (isToday) Triple(eaten.sumOf { it.proteinG }, eaten.sumOf { it.carbsG }, eaten.sumOf { it.fatG }) else null,
        )
    }
    FuelDays(
        trainingDays = plan.week.map { "training" in it.name },
        selected = selected,
        todayIndex = todayIndex,
        onSelect = viewModel::selectDay,
    )
    val ticked = eaten.map { it.mealName }.toSet()
    if (isToday) {
        val next = dayPlan.meals.firstOrNull { it.name !in ticked }
        val proteinLeft = (target.proteinG - eaten.sumOf { it.proteinG }).toInt()
        com.squeeze.app.ui.training.CoachLine(
            when {
                next == null -> "Every meal is in today. Drink your water and sleep well."
                proteinLeft > 0 -> "%d g of protein left today. %s covers a good part of it.".format(proteinLeft, next.name)
                else -> "Protein is done for today. Keep %s light and easy.".format(next.name)
            },
        )
    }
    val times = mealTimes(dayPlan.meals.size)
    dayPlan.meals.forEachIndexed { i, meal ->
        Row(verticalAlignment = Alignment.Top) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) {
                androidx.compose.material3.Text(
                    times[i],
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                    color = androidx.compose.ui.graphics.Color(0xFF8DB3FF),
                    modifier = Modifier.padding(top = 16.dp, end = 10.dp).width(44.dp),
                )
            }
            Box(Modifier.weight(1f)) {
                FuelMealCard(meal, done = if (isToday) meal.name in ticked else null) { viewModel.toggleEaten(meal) }
            }
        }
    }
    if (isToday) {
        Text(
            "Tap a meal once eaten.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
                    (if (gaps.size > 1) " (and ${gaps.size - 1} more)" else "") + ", see Your plan for the foods that fix it.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** When each meal sits in the day, spread from breakfast to dinner. */
private fun mealTimes(n: Int): List<String> = when (n) {
    1 -> listOf("13:00")
    2 -> listOf("10:00", "19:00")
    3 -> listOf("08:00", "13:30", "20:00")
    4 -> listOf("08:00", "13:00", "17:00", "20:30")
    5 -> listOf("08:00", "11:00", "14:00", "17:30", "20:30")
    else -> List(n) { i -> "%02d:00".format(7 + i * 14 / (n - 1).coerceAtLeast(1)) }
}

@Composable
private fun DetailsTab(
    context: NutritionContext,
    onScan: () -> Unit,
    onOpenTraining: () -> Unit,
    onEditGoal: () -> Unit,
) {
    val plan = context.plan
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanTile("%,d".format(plan.maintenanceCalories), "Daily burn", Modifier.weight(1f))
        PlanTile("%,d".format(plan.trainingDay.calories), "Daily target", Modifier.weight(1f), accent = com.squeeze.app.ui.theme.Brand.Success)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanTile(plan.leanMassKg?.let { "${it.fixed(1)} kg" } ?: "--", "Lean mass", Modifier.weight(1f))
        PlanTile(
            (if (plan.intendedKgPerWeek > 0) "+" else "") + plan.intendedKgPerWeek.fixed(2),
            "kg per week",
            Modifier.weight(1f),
        )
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
    SecondaryButton(text = "Goal & deadline", onClick = onEditGoal)

    Text(
        "General guidance for healthy adults. If you have a medical condition or are pregnant, consult your doctor first.",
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
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colour))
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
    val foods = FoodLibrary.everything.filter { it.group == group }.map { it.name }
    FoodPicker(
        group = group,
        onGroup = { group = it },
        foods = foods,
        picked = state.favourites,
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
