package com.squeeze.app.ui.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.NutritionContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NutritionUiState(
    val loading: Boolean = true,
    /** Null when there is no profile or no logged weight yet. */
    val context: NutritionContext? = null,
    /** Foods ticked on the page, saved when the user builds their meals. */
    val favourites: Set<String> = emptySet(),
    val favouritesDirty: Boolean = false,
    /** The day shown on Today; null opens on today itself. */
    val selectedDay: Int? = null,
    /** Today's plan meals ticked as eaten, by name. */
    val eaten: List<com.squeeze.app.data.db.MealLogEntity> = emptyList(),
    /** What the user typed in "Add your food", and what the finder made of it. */
    val foodQuery: String = "",
    val foodMatches: List<com.squeeze.core.nutrition.FoodMatch> = emptyList(),
    /** A food already in the app that the query names; it is ticked rather than added. */
    val foodBuiltIn: String? = null,
    /** True once a search has run and found nothing, so the label form shows. */
    val foodNotFound: Boolean = false,
    /** The foods the user added themselves. */
    val customFoods: List<String> = emptyList(),
    /** One line confirming the last add, cleared on the next search. */
    val foodAdded: String? = null,
    /** When the user trains, to time meals around it. */
    val trainingTime: com.squeeze.core.coach.TrainingTime? = null,
    /** Water drunk today, in ml; both water controls read and write it. */
    val waterMl: Int = 0,
    /** Foods ticked off this week's shopping list. */
    val bought: Set<String> = emptySet(),
)

/**
 * Surfaces the nutrition plan [CoachRepository] builds from the rest of the app.
 *
 * Recomputed every time the page opens rather than cached, because every input — a new
 * weight, a new scan, a regenerated programme, an edited goal — lives on another screen, and
 * a plan that lagged behind them would be the one part of the app that had not heard.
 */
@HiltViewModel
class NutritionViewModel @Inject constructor(
    private val coach: CoachRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(NutritionUiState())
    val state: StateFlow<NutritionUiState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            // Everything is read before the state is copied, so a tap made while this loads
            // is not overwritten by a copy taken before it.
            val context = coach.nutritionPlan()
            val favourites = coach.favouriteFoods()
            val custom = coach.customFoods().map { it.name }
            val time = coach.trainingTime()
            val water = coach.waterMlToday()
            val bought = coach.boughtThisWeek()
            val eaten = coach.mealsEatenToday()
            _state.update {
                it.copy(
                    loading = false,
                    context = context,
                    // Ticks not built into meals yet survive a trip to another tab.
                    favourites = if (it.favouritesDirty) it.favourites else favourites,
                    customFoods = custom,
                    trainingTime = time,
                    waterMl = water,
                    bought = bought,
                    eaten = eaten,
                )
            }
        }
    }

    fun toggleFood(name: String) {
        val current = _state.value.favourites
        _state.value = _state.value.copy(
            favourites = if (name in current) current - name else current + name,
            favouritesDirty = true,
        )
    }

    /** Ticks or clears a whole group at once. */
    fun toggleGroup(names: List<String>) {
        val current = _state.value.favourites
        val all = names.all { it in current }
        _state.value = _state.value.copy(
            favourites = if (all) current - names.toSet() else current + names,
            favouritesDirty = true,
        )
    }

    /** Saves the favourites and rebuilds the week of meals from them. */
    fun buildMeals() {
        viewModelScope.launch {
            coach.saveFavouriteFoods(_state.value.favourites)
            _state.update { it.copy(favouritesDirty = false) }
            refresh()
        }
    }

    /** Sets today's glasses of water. */
    fun setWater(glasses: Int) = setWaterMl(glasses.coerceAtLeast(0) * 250)

    /** Adds one glass of water. */
    fun addGlass() = setWaterMl(_state.value.waterMl + 250)

    private fun setWaterMl(ml: Int) {
        coach.setWaterMlToday(ml)
        _state.update { it.copy(waterMl = coach.waterMlToday()) }
    }

    /** Ticks a food off this week's shopping list, or back on. */
    fun toggleBought(food: String) {
        val now = _state.value.bought.let { if (food in it) it - food else it + food }
        coach.setBought(now)
        _state.value = _state.value.copy(bought = now)
    }

    /** Ticks or unticks one of today's plan meals. */
    fun toggleEaten(meal: com.squeeze.core.nutrition.Meal) {
        viewModelScope.launch {
            // One tick at a time: two quick taps would otherwise both read the same "eaten".
            eatenLock.withLock {
                val eaten = _state.value.eaten.any { it.mealName == meal.name }
                coach.setMealEaten(meal, !eaten)
                val now = coach.mealsEatenToday()
                _state.update { it.copy(eaten = now) }
            }
        }
    }

    private val eatenLock = Mutex()

    /** Looks the typed food up on the phone: the app's own foods first, then the catalogue. */
    fun findFood(query: String) {
        val builtIn = com.squeeze.core.nutrition.FoodFinder.builtIn(query) { com.squeeze.app.i18n.tr(it) }
        val matches = if (builtIn == null) com.squeeze.core.nutrition.FoodFinder.matches(query) else emptyList()
        _state.value = _state.value.copy(
            foodQuery = query,
            foodBuiltIn = builtIn?.name,
            foodMatches = matches,
            foodNotFound = query.isNotBlank() && builtIn == null && matches.isEmpty(),
            foodAdded = null,
        )
    }

    /** Ticks a food that was already in the app and rebuilds the meals around it. */
    fun tickBuiltIn(name: String) {
        _state.value = _state.value.copy(favourites = _state.value.favourites + name, foodAdded = name)
        resetSearch()
        buildMeals()
    }

    /** Adds a catalogue food to the user's own and rebuilds the meals around it. */
    fun addMatch(reference: com.squeeze.core.nutrition.ReferenceFood) =
        add(com.squeeze.core.nutrition.FoodFinder.toFood(reference))

    /** Adds a food typed from its label, per 100 g. False when the numbers cannot be a food. */
    fun addFromLabel(name: String, group: com.squeeze.core.nutrition.FoodGroup, protein: Double?, carbs: Double?, fat: Double?): Boolean {
        val food = com.squeeze.core.nutrition.FoodFinder.fromLabel(name, group, protein ?: 0.0, carbs ?: 0.0, fat ?: 0.0)
            ?: return false
        add(food)
        return true
    }

    fun removeCustomFood(name: String) {
        viewModelScope.launch {
            coach.removeCustomFood(name)
            _state.update { it.copy(favourites = it.favourites - name) }
            refresh()
        }
    }

    private fun add(food: com.squeeze.core.nutrition.Food) {
        viewModelScope.launch {
            // Ticks already made on the page are kept: save them first, then the new food.
            coach.saveFavouriteFoods(_state.value.favourites)
            coach.addCustomFood(food)
            resetSearch()
            _state.update { it.copy(foodAdded = food.name, favouritesDirty = false) }
            refresh()
        }
    }

    private fun resetSearch() {
        _state.value = _state.value.copy(foodQuery = "", foodMatches = emptyList(), foodBuiltIn = null, foodNotFound = false)
    }

    fun selectDay(index: Int) {
        _state.value = _state.value.copy(selectedDay = index)
    }

}
