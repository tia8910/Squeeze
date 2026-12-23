package com.squeeze.app.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.data.NutritionContext
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LocalNotice
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.rememberHaptics
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.Fx
import com.squeeze.app.ui.motion.LocalScreenFx
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.nutrition.BalancedDay
import com.squeeze.core.nutrition.FoodSwaps
import com.squeeze.core.nutrition.MealState
import com.squeeze.core.nutrition.Micronutrient
import com.squeeze.core.nutrition.NutritionPlan
import com.squeeze.core.nutrition.RealBurn
import com.squeeze.core.nutrition.ReadFood
import kotlin.math.roundToInt

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalIsDarkTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, SqueezeShape.Card)
            .padding(16.dp),
        content = content,
    )
}

/** Things people add between meals, one tap each. */
private val QUICK = listOf("Banana", "Greek yogurt", "Protein shake", "Latte", "Protein bar", "Almonds", "Burger", "Koshary", "Shawarma", "Pizza", "Cola")

/**
 * "What did you eat?": a line typed the way it is said, read into foods as it is typed, with the
 * amounts to nudge. What was logged stays under it.
 */
@Composable
internal fun FoodComposer(state: NutritionUiState, viewModel: NutritionViewModel, onScanMeal: () -> Unit) {
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val fx = LocalScreenFx.current
    val context = LocalContext.current
    val notice = LocalNotice.current
    val found = state.read.filter { it.food != null }
    fun log() {
        if (found.isEmpty()) return
        haptics.confirm()
        focus.clearFocus()
        GymSounds.play(context, GymSound.POUR)
        fx.play(Fx.SPLASH)
        viewModel.logTyped()
    }
    Panel {
        Text("What did you eat?", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("Off the plan is fine. Scan it or type it, and the rest of today adjusts.", color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 3.dp))
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth().clip(SqueezeShape.Tile)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(0f to Brand.BlueLight, 0.32f to Brand.Blue, 1f to Brand.BlueDeep))
                .clickable(role = Role.Button) { haptics.tick(); onScanMeal() }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Camera, size = 46.dp)
            Column(Modifier.padding(start = 12.dp)) {
                Text("Scan your plate", color = androidx.compose.ui.graphics.Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Text("Names the foods and works out the grams", color = androidx.compose.ui.graphics.Color.White, fontSize = 13.sp)
            }
        }
        OutlinedTextField(
            value = state.typed,
            onValueChange = { viewModel.type(it.take(200)) },
            placeholder = { Text("2 eggs and foul with bread", color = Ink.mute, maxLines = 1) },
            singleLine = true,
            shape = SqueezeShape.Tile,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (found.isEmpty()) focus.clearFocus() else log() }),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        if (state.typed.isBlank()) {
            Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QUICK.forEach { name ->
                    Text(
                        name,
                        color = Ink.text,
                        fontSize = 14.sp,
                        maxLines = 1,
                        modifier = Modifier.clip(SqueezeShape.Pill).background(Ink.chip)
                            .clickable(role = Role.Button) { haptics.tick(); viewModel.type(name) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
        state.read.forEachIndexed { i, r -> ReadRow(r, onLess = { haptics.tick(); viewModel.moreOf(i, false) }, onMore = { haptics.tick(); viewModel.moreOf(i, true) }) }
        if (found.isNotEmpty()) {
            val kcal = found.sumOf { it.macros?.calories ?: 0 }
            Box(Modifier.padding(top = 12.dp)) { PrimaryButton(text = "Log $kcal kcal", onClick = ::log) }
        }

        if (state.foods.isNotEmpty()) {
            Text("Logged today", color = Ink.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            state.foods.forEach { f ->
                Hairline()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(f.name, color = Ink.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${f.grams} g, ${f.macros.calories} kcal, ${f.macros.proteinG} g protein", color = Ink.sub, fontSize = 13.sp, maxLines = 1)
                    }
                    TextButton(onClick = {
                        haptics.reject()
                        viewModel.removeFood(f)
                        notice.show("${f.name} removed", "Undo", onAction = { viewModel.restoreFood(f) })
                    }) { Text("Remove", color = Ink.accent, fontSize = 14.sp) }
                }
            }
        }
    }
}

@Composable
private fun ReadRow(read: ReadFood, onLess: () -> Unit, onMore: () -> Unit) {
    val food = read.food
    if (food == null) {
        Text("I don't know \"${read.text}\" yet. Add it in Your foods.", color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 12.dp))
        return
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (read.sure) food.name else "${food.name}?", color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val m = read.macros
            Text("${m?.calories ?: 0} kcal, ${m?.proteinG ?: 0} g protein", color = Ink.sub, fontSize = 13.sp, maxLines = 1)
        }
        Nudge("−", "Less ${food.name}", onLess)
        Text("${read.grams} g", color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp))
        Nudge("+", "More ${food.name}", onMore)
    }
}

@Composable
private fun Nudge(sign: String, describe: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Ink.chip).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = describe },
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Text(sign, color = Ink.accent, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
}

/** What the coach says when the day has left the plan; null while it is on it. */
internal fun balanceNote(day: BalancedDay, state: NutritionUiState, teen: Boolean): String? {
    val open = day.meals.count { it.state == MealState.OPEN }
    val lighter = day.meals.filter { it.changed }.let { l -> l.sumOf { it.meal.macros.calories } < l.sumOf { it.planned.macros.calories } }
    return when {
        open == 0 -> null
        day.resized && lighter && teen -> "The rest of today is a little lighter. Eat until you are full."
        day.resized && lighter && day.endsOverKcal > 150 ->
            "The rest of today is lighter, and still ends about ${day.endsOverKcal} kcal over. One day does not undo a week."
        day.resized && lighter -> "I made the rest of today lighter to fit what you ate. Your protein stays."
        day.resized && state.skipped.isNotEmpty() -> "What you skip moves into your other meals."
        day.resized -> "Your other meals are a little bigger, so the day still adds up."
        day.proteinShortG > 20 && (state.skipped.isNotEmpty() || state.foods.isNotEmpty()) ->
            "Protein ends about ${day.proteinShortG} g short today. A yogurt or a shake closes it."
        else -> null
    }
}

/** One trade, from foods the user likes, for the nutrient today is most short of. */
@Composable
internal fun GapSwapCard(day: BalancedDay, context: NutritionContext, state: NutritionUiState, viewModel: NutritionViewModel) {
    val haptics = rememberHaptics()
    val swap = remember(day, context) {
        FoodSwaps.best(day, context.plan.micros
            // Vitamin D, omega 3 and B12 are covered over the week, not on every single day.
            .filter { it.nutrient !in com.squeeze.core.nutrition.WeekCompleter.STORED }.associate { it.nutrient to it.target }, context.favourites)
    }
    if (swap == null && state.foodSwaps.isEmpty()) return
    Panel {
        if (swap != null) {
            fun percent(v: Double) = (v / swap.target * 100).roundToInt().coerceAtMost(100)
            Text("Fill the gap", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "${swap.to} instead of ${swap.from} at ${swap.meal.lowercase()}. Same calories, and ${label(swap.nutrient)} goes from ${percent(swap.before)}% to ${percent(swap.after)}%.",
                color = Ink.sub, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 3.dp),
            )
            Box(
                Modifier.padding(top = 12.dp).fillMaxWidth().height(8.dp).clip(SqueezeShape.Pill).background(Ink.chip),
            ) { Box(Modifier.fillMaxWidth().height(8.dp).animatedBar((swap.after / swap.target).toFloat().coerceIn(0f, 1f), Brand.BlueLight)) }
        }
        Row(Modifier.padding(top = 4.dp)) {
            if (swap != null) TextButton(onClick = { haptics.confirm(); viewModel.swapFood(swap) }) { Text("Swap it", color = Ink.accent, fontWeight = FontWeight.SemiBold) }
            if (state.foodSwaps.isNotEmpty()) TextButton(onClick = viewModel::undoFoodSwaps) { Text("Undo today's swaps", color = Ink.accent) }
        }
    }
}

private fun label(n: Micronutrient): String = n.label.replaceFirstChar { if (n.label.length > 1 && n.label[1].isLowerCase()) it.lowercase() else it.toString() }

/** What the user really burns in a day, learnt from the food log and the scale. */
@Composable
internal fun RealBurnCard(plan: NutritionPlan) {
    val real = plan.realBurn?.takeIf { it.trust > 0 }
    Panel {
        Text("Your real daily burn", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (real == null) {
            Text(
                "Log ${RealBurn.FIRST_DAYS} full days of food and weigh in now and then. I'll work out what you burn, and your plan will follow it.",
                color = Ink.sub, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 3.dp),
            )
            return@Panel
        }
        com.squeeze.app.ui.motion.CountUp(real.kcal.toDouble(), { "%,d".format(java.util.Locale.ENGLISH, it.roundToInt()) }) { shown ->
            Text("$shown kcal", color = Ink.text, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp).heightIn(min = 40.dp))
        }
        Text(
            "From ${real.days} days you logged in full, about ${real.averageIntake} kcal a day, and what your weight did. " +
                if (real.trust >= RealBurn.LEADS) "Your plan runs on it now." else "The more days you log, the more your plan trusts it.",
            color = Ink.sub, fontSize = 14.sp, lineHeight = 21.sp,
        )
        Text("How sure I am: ${(real.trust * 100).roundToInt()}%", color = Ink.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(SqueezeShape.Pill).background(Ink.chip)) {
            Box(Modifier.fillMaxWidth().height(8.dp).animatedBar(real.trust.toFloat(), Brand.BlueLight))
        }
    }
}
