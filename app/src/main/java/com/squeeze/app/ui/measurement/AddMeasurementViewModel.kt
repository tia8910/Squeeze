package com.squeeze.app.ui.measurement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.core.model.MeasurementInput
import com.squeeze.core.model.MeasurementSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * Fields the user can type into. Every one is optional and held as text rather than a
 * number, so a half-typed "18." is a valid intermediate state instead of a parse error
 * fighting the keyboard.
 */
data class MeasurementForm(
    val weightKg: String = "",
    val neckCm: String = "",
    val waistCm: String = "",
    val hipCm: String = "",
    val chestCm: String = "",
    val thighCm: String = "",
    val armCm: String = "",
    val calfCm: String = "",
    val referenceBodyFat: String = "",
    val note: String = "",
) {
    /** Every number typed, with the bounds it is read against. */
    private val numbers: List<Pair<MeasurementInput, String>>
        get() = listOf(
            MeasurementInput.WEIGHT to weightKg,
            MeasurementInput.NECK to neckCm,
            MeasurementInput.WAIST to waistCm,
            MeasurementInput.HIP to hipCm,
            MeasurementInput.CHEST to chestCm,
            MeasurementInput.THIGH to thighCm,
            MeasurementInput.ARM to armCm,
            MeasurementInput.CALF to calfCm,
            MeasurementInput.BODY_FAT to referenceBodyFat,
        )

    /**
     * Whether this form carries anything worth storing.
     *
     * Saving an empty measurement would insert a row that contributes nothing to the trend
     * but still counts as a session, which quietly degrades the repeatability estimate.
     */
    val hasAnything: Boolean
        get() = numbers.any { (input, text) -> input.valueOf(text) != null }

    /** Something to store, and nothing typed that cannot be a body. */
    val canSave: Boolean
        get() = hasAnything && numbers.all { (input, text) -> input.error(text) == null }

    /**
     * Sites the Navy equation needs. Surfaced so the UI can tell the user *why* an entry
     * will not produce a body-fat number, rather than silently storing one that cannot.
     */
    val canEstimateBodyFat: Boolean
        get() = MeasurementInput.NECK.valueOf(neckCm) != null && MeasurementInput.WAIST.valueOf(waistCm) != null

    fun toEntity(epochDay: Long): MeasurementEntity = MeasurementEntity(
        epochDay = epochDay,
        // A typed reference scan is the anchor for personal calibration, so it is recorded
        // as a reference rather than as an ordinary tape session.
        source = if (MeasurementInput.BODY_FAT.valueOf(referenceBodyFat) != null) {
            MeasurementSource.REFERENCE_SCAN.name
        } else {
            MeasurementSource.TAPE.name
        },
        weightKg = MeasurementInput.WEIGHT.valueOf(weightKg),
        neckCm = MeasurementInput.NECK.valueOf(neckCm),
        waistCm = MeasurementInput.WAIST.valueOf(waistCm),
        hipCm = MeasurementInput.HIP.valueOf(hipCm),
        chestCm = MeasurementInput.CHEST.valueOf(chestCm),
        thighCm = MeasurementInput.THIGH.valueOf(thighCm),
        armCm = MeasurementInput.ARM.valueOf(armCm),
        calfCm = MeasurementInput.CALF.valueOf(calfCm),
        chestMm = null,
        abdomenMm = null,
        thighMm = null,
        tricepsMm = null,
        suprailiacMm = null,
        referenceBodyFatPercent = MeasurementInput.BODY_FAT.valueOf(referenceBodyFat),
        note = note.trim().takeIf { it.isNotEmpty() },
    )
}

@HiltViewModel
class AddMeasurementViewModel @Inject constructor(
    private val measurementDao: MeasurementDao,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    private val _form = MutableStateFlow(MeasurementForm())
    val form: StateFlow<MeasurementForm> = _form.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    init {
        // Today's weight starts as the last one saved, or the one typed on the scan screen.
        viewModelScope.launch {
            val kg = com.squeeze.app.ui.turn.TurnScanHandoff.weightKg ?: measurementDao.latestWeightKg()
                ?: com.squeeze.app.data.settings.WeightMemory.recall(context)
            com.squeeze.app.ui.turn.TurnScanHandoff.weightKg = null
            if (kg != null && _form.value.weightKg.isEmpty()) {
                _form.value = _form.value.copy(weightKg = "%.1f".format(java.util.Locale.ENGLISH, kg))
            }
        }
    }

    fun update(transform: (MeasurementForm) -> MeasurementForm) {
        _form.value = transform(_form.value)
    }

    /** True from the tap on Save, so a double tap stores one measurement. */
    private var saving = false

    fun save() {
        val form = _form.value
        if (saving || !form.canSave) return
        saving = true

        viewModelScope.launch {
            val entity = form.toEntity(LocalDate.now().toEpochDay())
            com.squeeze.app.data.settings.WeightMemory.remember(context, entity.weightKg)
            measurementDao.insert(entity)
            _saved.value = true
        }
    }
}
