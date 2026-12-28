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

    /** A number typed that cannot be a body. */
    val hasMistake: Boolean
        get() = numbers.any { (input, text) -> input.error(text) != null }

    /** Something to store, and nothing typed that cannot be a body. */
    val canSave: Boolean
        get() = hasAnything && numbers.all { (input, text) -> input.error(text) == null }

    /**
     * Sites the Navy equation needs. Surfaced so the UI can tell the user *why* an entry
     * will not produce a body-fat number, rather than silently storing one that cannot.
     */
    val canEstimateBodyFat: Boolean
        get() = MeasurementInput.WAIST.valueOf(waistCm) != null

    /** With a neck too (and hips for a woman), the full tape equation runs instead of the waist alone. */
    fun fullTape(female: Boolean): Boolean = canEstimateBodyFat &&
        MeasurementInput.NECK.valueOf(neckCm) != null && (!female || MeasurementInput.HIP.valueOf(hipCm) != null)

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
    private val profileDao: com.squeeze.app.data.db.ProfileDao,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    private val _form = MutableStateFlow(MeasurementForm())
    val form: StateFlow<MeasurementForm> = _form.asStateFlow()

    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    /** Her waist is measured at the narrowest point and his at the navel: each equation was fitted that way. */
    private val _female = MutableStateFlow(false)
    val female: StateFlow<Boolean> = _female.asStateFlow()

    /** The last value saved at each site and its day, to ask about one that is far from it. */
    private val _last = MutableStateFlow<Map<MeasurementInput, Pair<Double, Long>>>(emptyMap())

    /** Days since each site's last value, with the value. Tape against tape: photo girths are left out. */
    val last: StateFlow<Map<MeasurementInput, Pair<Double, Long>>> = _last.asStateFlow()

    init {
        viewModelScope.launch {
            _female.value = profileDao.get()?.sex == com.squeeze.core.model.Sex.FEMALE.name
            val today = LocalDate.now().toEpochDay()
            val rows = measurementDao.since(Long.MIN_VALUE).sortedByDescending { it.epochDay }
            val tape = rows.filter { !it.source.startsWith("PHOTO") }
            fun newest(from: List<MeasurementEntity>, get: (MeasurementEntity) -> Double?) =
                from.firstNotNullOfOrNull { m -> get(m)?.let { it to today - m.epochDay } }
            _last.value = listOfNotNull(
                newest(rows) { it.weightKg }?.let { MeasurementInput.WEIGHT to it },
                newest(tape) { it.neckCm }?.let { MeasurementInput.NECK to it },
                newest(tape) { it.waistCm }?.let { MeasurementInput.WAIST to it },
                newest(tape) { it.hipCm }?.let { MeasurementInput.HIP to it },
                newest(tape) { it.chestCm }?.let { MeasurementInput.CHEST to it },
                newest(tape) { it.thighCm }?.let { MeasurementInput.THIGH to it },
                newest(tape) { it.armCm }?.let { MeasurementInput.ARM to it },
                newest(tape) { it.calfCm }?.let { MeasurementInput.CALF to it },
                newest(rows) { it.referenceBodyFatPercent }?.let { MeasurementInput.BODY_FAT to it },
            ).toMap()
        }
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
            com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.CHECK_IN_SAVED, "method" to "manual")
            _saved.value = true
        }
    }
}
