package com.squeeze.app.ui.meal

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.MealMemoryStore
import com.squeeze.app.scan.MealRecognizer
import com.squeeze.app.scan.PhotoLoader
import com.squeeze.app.scan.PhotoQuality
import com.squeeze.app.scan.PlateLook
import com.squeeze.core.nutrition.Eatable
import com.squeeze.core.nutrition.FoodReader
import com.squeeze.core.nutrition.Macros
import com.squeeze.core.nutrition.MealReader
import com.squeeze.core.nutrition.PlateRing
import com.squeeze.core.nutrition.PlateSize
import com.squeeze.core.nutrition.ReadFood
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * One food on the result, as the user is settling it.
 *
 * @param guessed the grams the scan worked out for this food, before the user touched them
 * @param options other names it could be, the likeliest first
 * @param patches where it lies on the plate; empty for a food the user added
 */
data class MealItem(
    val id: Int,
    val food: Eatable,
    val grams: Int,
    val guessed: Int,
    val options: List<String> = emptyList(),
    val patches: List<Int> = emptyList(),
    val areaCm2: Double = 0.0,
    val sure: Boolean = true,
    val poured: Boolean = false,
    /** The user chose this name. */
    val named: Boolean = false,
    /** The user set these grams. */
    val weighed: Boolean = false,
) {
    val macros: Macros get() = food.macros(grams)
}

enum class MealStage { CAMERA, READING, RESULT }

data class MealScanState(
    val stage: MealStage = MealStage.CAMERA,
    val plate: PlateSize = PlateSize.DINNER,
    val progress: Float = 0f,
    val look: PlateLook? = null,
    val items: List<MealItem> = emptyList(),
    /** Something about the photo that makes the numbers less good. */
    val warning: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    val total: Macros
        get() = items.map { it.macros }.let { m -> Macros(m.sumOf { it.calories }, m.sumOf { it.proteinG }, m.sumOf { it.carbsG }, m.sumOf { it.fatG }) }
}

/**
 * Photograph a plate and log what is on it. The photo is read on the phone and let go: what stays
 * is the food in the log, and what the user corrected, so the next plate comes out better.
 */
@HiltViewModel
class MealScanViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val recognizer: MealRecognizer,
    private val coach: CoachRepository,
) : ViewModel() {

    private val store = MealMemoryStore(context)
    private var memory = store.load()
    private var nextId = 0

    private val _state = MutableStateFlow(MealScanState(plate = store.plate))
    val state: StateFlow<MealScanState> = _state.asStateFlow()

    fun setPlate(size: PlateSize) {
        store.plate = size
        _state.update { it.copy(plate = size) }
        // On the result: the scale changed, so every weight the user has not set changes with it.
        val look = _state.value.look ?: return
        val k = { (size.cm / 2 / look.cut.ring.r).let { it * it } }
        _state.update { s ->
            s.copy(
                items = s.items.map { item ->
                    if (item.patches.isEmpty() || item.poured) return@map item
                    val area = item.patches.sumOf { look.cut.patches[it].area } * k()
                    val g = grams(item.food.name, area)
                    item.copy(areaCm2 = area, guessed = g, grams = if (item.weighed) item.grams else g)
                },
            )
        }
    }

    private fun unread() = com.squeeze.app.data.CrashNote.guard(context, "A meal scan could not finish") {
        _state.update { it.copy(stage = MealStage.CAMERA, error = "Something went wrong reading that photo. Take it again.") }
    }

    fun onPicked(uri: Uri) {
        viewModelScope.launch(unread()) {
            val photo = withContext(Dispatchers.IO) { PhotoLoader.load(context, uri) }
            if (photo == null) _state.update { it.copy(error = "That photo won't open. Try another.") } else onPhoto(photo, null)
        }
    }

    /** @param ring where the user lined the plate up in [photo]; null for a photo from the gallery */
    fun onPhoto(photo: Bitmap, ring: PlateRing?) {
        if (_state.value.stage == MealStage.READING) return
        _state.update { it.copy(stage = MealStage.READING, progress = 0f, error = null, warning = null, saved = false) }
        viewModelScope.launch(unread()) {
            val look = withContext(Dispatchers.Default) {
                runCatching { recognizer.look(photo, ring) { p -> _state.update { it.copy(progress = p) } } }.getOrNull()
            }
            val meal = look?.let { withContext(Dispatchers.Default) { MealReader.read(it.cut, it.patches, it.whole, _state.value.plate, recognizer.foods, memory) } }.orEmpty()
            val items = meal.mapNotNull { m ->
                // A name the app has no numbers for cannot be logged, so the next guess stands in.
                val name = m.guesses.firstOrNull { FoodReader.named(it.name) != null }?.name ?: return@mapNotNull null
                val food = FoodReader.named(name)!!
                MealItem(
                    id = nextId++, food = food, grams = m.grams, guessed = m.grams,
                    options = m.guesses.map { it.name }.filter { it != name && FoodReader.named(it) != null }.take(4),
                    patches = m.patches, areaCm2 = m.areaCm2, sure = m.sure && name == m.name, poured = m.poured,
                )
            }
            val blurred = look != null && withContext(Dispatchers.Default) { PhotoQuality.blurred(look.picture) }
            _state.update {
                when {
                    look == null -> it.copy(stage = MealStage.CAMERA, error = "The meal scan isn't available on this phone. Type what you ate instead.")
                    items.isEmpty() -> it.copy(stage = MealStage.CAMERA, error = "I can't see any food on that plate. Put the ring around it and try again.")
                    else -> it.copy(
                        stage = MealStage.RESULT, look = look, items = items,
                        warning = when {
                            look.cut.overEdge > OVER_EDGE -> "Some food is outside the ring, so the weight can be well off. Retake with the whole plate inside it."
                            blurred -> "This photo is blurred. Hold still and retake it for a better answer."
                            else -> null
                        },
                    )
                }
            }
        }
    }

    fun retake() = _state.update { it.copy(stage = MealStage.CAMERA, look = null, items = emptyList(), warning = null, error = null) }

    fun setGrams(id: Int, grams: Int) = change(id) { it.copy(grams = grams.coerceIn(5, 3000), weighed = true) }

    /** The user says what it is. Its weight is worked out again, as that food. */
    fun rename(id: Int, name: String) {
        val food = FoodReader.named(name) ?: return
        change(id) { item ->
            val scan = recognizer.foods.firstOrNull { it.name == name }
            val g = when {
                item.patches.isEmpty() -> item.grams
                scan?.poured == true -> food.portion
                else -> grams(name, item.areaCm2)
            }
            item.copy(
                food = food, sure = true, named = true, poured = scan?.poured == true, guessed = g,
                grams = if (item.weighed) item.grams else g,
                options = (listOf(item.food.name) + item.options).filter { it != name }.distinct().take(4),
            )
        }
    }

    /** What the user typed for a food: the first thing in it that the app knows. False when nothing is. */
    fun renameTyped(id: Int, text: String): Boolean {
        val read = FoodReader.read(text).firstOrNull { it.food != null }?.food ?: return false
        rename(id, read.name)
        return true
    }

    fun confirm(id: Int) = change(id) { it.copy(sure = true, named = true) }

    fun remove(id: Int) = _state.update { s -> s.copy(items = s.items.filter { it.id != id }) }

    fun restore(item: MealItem) = _state.update { it.copy(items = (it.items + item).sortedBy { i -> i.id }) }

    /** Something the photo does not show: the oil, the sauce, the drink beside it. */
    fun add(text: String): Boolean {
        val read = FoodReader.read(text).filter { it.food != null }
        if (read.isEmpty()) return false
        _state.update { s -> s.copy(items = s.items + read.map { MealItem(nextId++, it.food!!, it.grams, it.grams) }) }
        return true
    }

    fun save() {
        val s = _state.value
        if (s.saving || s.items.isEmpty()) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch(com.squeeze.app.data.CrashNote.guard(context, "A meal could not be saved") { _state.update { it.copy(saving = false) } }) {
            coach.logFoods(s.items.map { ReadFood(it.food.name, it.food, it.grams, sure = true) })
            com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.MEAL_SCANNED)
            learn(s)
            _state.update { it.copy(saving = false, saved = true) }
        }
    }

    /** Only what the user said themselves is learnt, and only once the meal is really logged. */
    private suspend fun learn(s: MealScanState) = withContext(Dispatchers.Default) {
        val look = s.look ?: return@withContext
        var m = memory
        for (item in s.items) {
            if (item.patches.isEmpty()) continue
            if (item.named) {
                val views = if (item.patches.size == look.cut.patches.size && item.patches.size > 1) listOf(look.whole) else item.patches.map { look.patches.getOrNull(it) }
                views.filterNotNull().forEach { m = m.named(item.food.name, it) }
            }
            if (item.weighed && !item.poured && look.cut.overEdge <= OVER_EDGE) m = m.weighed(item.food.name, item.guessed, item.grams)
        }
        if (m != memory) {
            memory = m
            store.save(m)
        }
    }

    private fun grams(name: String, area: Double): Int =
        MealReader.grams(recognizer.foods.firstOrNull { it.name == name }, area, _state.value.look?.cut?.covered ?: 0.25, memory)

    private fun change(id: Int, how: (MealItem) -> MealItem) = _state.update { s -> s.copy(items = s.items.map { if (it.id == id) how(it) else it }) }

    private companion object {
        /** On the test plates the error doubled past a tenth of the rim. */
        const val OVER_EDGE = 0.10
    }
}
