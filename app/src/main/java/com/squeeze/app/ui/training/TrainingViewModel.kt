package com.squeeze.app.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.BodyCompositionRepository
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.PendingLog
import com.squeeze.core.workout.cardioMinutes
import com.squeeze.app.data.VolumeRow
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.HybridWeek
import com.squeeze.core.workout.PlannedSession
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.model.UnitSystem
import com.squeeze.core.program.CompositionFeedback
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.Mesocycle
import com.squeeze.core.program.ProgramGenerator
import com.squeeze.core.program.TrainingConstraints
import com.squeeze.core.program.VolumeAdjustment
import com.squeeze.core.program.WeakPoint
import com.squeeze.core.program.WeakPointAnalysis
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TrainingUiState(
    val profileMissing: Boolean = false,
    val daysPerWeek: Int = 4,
    val goal: Goal = Goal.HYPERTROPHY,
    val trainingAge: TrainingAge = TrainingAge.INTERMEDIATE,
    val equipment: Set<Equipment> = Equipment.entries.toSet(),
    /** The gym split the user likes. */
    val split: com.squeeze.core.program.SplitStyle = com.squeeze.core.program.SplitStyle.AUTO,
    /** How calisthenics sits in the week. */
    val caliSplit: com.squeeze.core.workout.CaliSplit = com.squeeze.core.workout.CaliSplit.AUTO,
    /** Cardio for the goal, at the end of strength sessions. */
    val goalCardio: Boolean = true,
    val mesocycle: Mesocycle? = null,
    /** Why the composition trend changed the prescription, if it did. */
    val adjustmentRationale: String? = null,
    val selectedWeek: Int = 0,
    /**
     * Lagging body parts read from the latest scan, worst first.
     *
     * The programme is built with these as priority groups, so this list is not decoration —
     * it is the explanation for why the block looks the way it does.
     */
    val weakPoints: List<WeakPoint> = emptyList(),
    /** The sports the user trains; the week is built across all of them. */
    val disciplines: Set<Discipline> = emptySet(),
    /** The combined week, once created. */
    val week: HybridWeek? = null,
    /** Sets logged this week per muscle group against the plan. */
    val volume: List<VolumeRow> = emptyList(),
    /** Planned exercise calories a day, for the link to nutrition. */
    val plannedKcalPerDay: Int? = null,
    /** When the user usually trains; times meals and tips. */
    val trainingTime: com.squeeze.core.coach.TrainingTime? = null,
    /** Days trained since Monday, the same count as the home card. */
    val sessionsDone: Int = 0,
    /** Days this week (0 is Monday) with at least one session logged. */
    val doneDays: Set<Int> = emptySet(),
    /** Calisthenics ladders and the chosen skill, from the log. */
    val cali: com.squeeze.app.data.CaliState? = null,
    /** False until the stored week has been read once, so setup does not flash before the week. */
    val loaded: Boolean = false,
    /** True from the tap on Create or Save until the new week is read back. */
    val building: Boolean = false,
    /** Today's strength session as the time, the day and the machines make it. */
    val today: SmartToday? = null,
    /** The week with the user's changes to it, and what was missed. */
    val weekView: com.squeeze.app.data.WeekView? = null,
    /** How each muscle answers its training, once the log can say. */
    val answers: Map<com.squeeze.core.program.MuscleGroup, com.squeeze.core.program.MuscleAnswer> = emptyMap(),
    /** What the user told the coach about each sport. */
    val sports: Map<Discipline, com.squeeze.core.workout.SportProfile> = emptyMap(),
    /** Each sport program at a glance. */
    val programs: List<com.squeeze.core.workout.SportRead> = emptyList(),
    val teen: Boolean = false,
    /** Who the flexibility sessions are for. */
    val flex: com.squeeze.app.data.FlexPerson = com.squeeze.app.data.FlexPerson(),
)

/** One of today's lifts. [from] is the plan's own exercise when this one stands in for it. */
data class LiftToday(val lift: com.squeeze.app.data.LiftCall, val from: String?, val swaps: List<String>)

/**
 * @param full the lifts before any are left out for time
 * @param minutes the time the user has; null for the whole session
 */
data class SmartToday(
    val session: PlannedSession,
    val fitted: com.squeeze.core.workout.FittedSession,
    val lifts: List<LiftToday>,
    val fullMinutes: Int,
    val minutes: Int?,
    val feel: com.squeeze.app.ui.composition.Readiness?,
)

/**
 * Generates a training block and keeps it in step with the composition trend.
 *
 * The generator itself is a deterministic rules engine in `:core` with its own tests; this
 * class only supplies the inputs and surfaces the result. That split is why a change to
 * training logic is verified without an emulator.
 */
@HiltViewModel
class TrainingViewModel @Inject constructor(
    private val profileDao: ProfileDao,
    private val measurementDao: MeasurementDao,
    private val repository: BodyCompositionRepository,
    private val generator: ProgramGenerator,
    private val coach: CoachRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TrainingUiState())
    val state: StateFlow<TrainingUiState> = _state.asStateFlow()

    /** The week the answers on the setup screen make, worked out as they change and before they are saved. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val preview: StateFlow<HybridWeek?> = _state
        .map { com.squeeze.app.data.WeekChoices(it.disciplines, it.daysPerWeek, it.goal, it.trainingAge, it.equipment, it.split, it.caliSplit) }
        .distinctUntilChanged()
        .mapLatest { choices -> runCatching { coach.previewWeek(choices) }.getOrNull() }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), null)

    fun setDaysPerWeek(days: Int) {
        _state.update { it.copy(daysPerWeek = days.coerceIn(1, 7)) }
    }

    fun setSplit(split: com.squeeze.core.program.SplitStyle) {
        _state.update { it.copy(split = split) }
    }

    fun setCaliSplit(split: com.squeeze.core.workout.CaliSplit) {
        _state.update { it.copy(caliSplit = split) }
    }

    /** Turns the goal's cardio on or off and lays the week out again. */
    fun setGoalCardio(on: Boolean) {
        _state.update { it.copy(goalCardio = on) }
        coach.saveGoalCardio(on)
        refreshWeek()
    }

    fun setGoal(goal: Goal) {
        _state.update { it.copy(goal = goal) }
    }

    fun setTrainingAge(age: TrainingAge) {
        _state.update { it.copy(trainingAge = age) }
    }

    fun toggleEquipment(equipment: Equipment) {
        val current = _state.value.equipment
        val next = if (equipment in current) current - equipment else current + equipment
        // Never allow an empty set: the generator cannot prescribe anything at all, and a
        // constraint with no equipment throws rather than returning an empty programme.
        if (next.isNotEmpty()) _state.update { it.copy(equipment = next) }
    }

    fun toggleDiscipline(discipline: Discipline) {
        _state.update { s ->
            s.copy(disciplines = if (discipline in s.disciplines) s.disciplines - discipline else s.disciplines + discipline)
        }
    }

    /**
     * An answer about a sport. [now] saves it and builds the week again; from setup it waits for
     * the button, like every other choice there.
     */
    fun setSport(d: Discipline, next: com.squeeze.core.workout.SportProfile, now: Boolean) {
        val old = _state.value.sports[d] ?: com.squeeze.core.workout.SportProfile()
        val clean = com.squeeze.core.workout.SportSetup.clean(d, next, _state.value.teen)
        val main = com.squeeze.core.workout.SportSetup.questions(d).firstOrNull()?.id
        // A new goal starts its program at the beginning.
        val fresh = main != null && clean[main] != old[main]
        val monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val profile = if (!clean.set) com.squeeze.core.workout.SportProfile() else if (fresh || clean.since == null) clean.copy(since = monday) else clean
        _state.update { it.copy(sports = it.sports + (d to profile)) }
        if (now) {
            coach.saveSportProfile(d, profile)
            refreshWeek()
        }
    }

    /** The answers as they were when the week was opened for editing. */
    private var before: TrainingUiState? = null

    fun startEdits() {
        before = _state.value
    }

    /** Back to the answers as saved, when setup is left without saving. */
    fun dropEdits() {
        before?.let { b ->
            _state.update { it.copy(disciplines = b.disciplines, daysPerWeek = b.daysPerWeek, trainingAge = b.trainingAge, split = b.split, caliSplit = b.caliSplit, equipment = b.equipment) }
        }
        before = null
        _state.update { s -> s.copy(sports = Discipline.entries.associateWith { d -> com.squeeze.core.workout.SportSetup.clean(d, coach.sportProfile(d), s.teen) }) }
    }

    /** Saved straight away: it changes the meal order and today's tips, not the week. */
    fun setTrainingTime(time: com.squeeze.core.coach.TrainingTime) {
        val next = time.takeIf { it != _state.value.trainingTime }
        _state.update { it.copy(trainingTime = next) }
        viewModelScope.launch { coach.saveTrainingTime(next) }
    }

    /**
     * Saves the choices and builds the week across every chosen sport. Saved first, because
     * the nutrition plan, the log and the dashboard all read them from the profile.
     */
    fun createWeek(onReady: () -> Unit = {}) {
        if (_state.value.building) return
        _state.update { it.copy(building = true) }
        viewModelScope.launch {
            try {
                val current = _state.value
                val chosen = current.disciplines.ifEmpty { setOf(Discipline.GYM) }
                // The goal is set in You: saved as it is stored now, never as Train last read it.
                coach.saveTrainingChoices(storedGoal() ?: current.goal, current.trainingAge, current.daysPerWeek)
                coach.saveDisciplines(chosen)
                // The week, the log and the calories are built with this equipment from now on.
                coach.saveEquipment(current.equipment)
                coach.saveSplit(current.split)
                coach.saveCaliSplit(current.caliSplit)
                current.sports.filterKeys { it in chosen }.forEach { (d, p) -> coach.saveSportProfile(d, p) }
                _state.update { it.copy(disciplines = chosen) }
                before = null
                loadWeek()
            } finally {
                _state.update { it.copy(building = false) }
            }
            onReady()
        }
    }

    /** Re-reads the week and this week's logged volume, e.g. after returning from the log. */
    fun refreshWeek() {
        viewModelScope.launch { loadWeek() }
    }

    private suspend fun loadWeek() {
        run {
            val view = coach.weekView()
            val week = view?.repaired?.week
            val smart = runCatching { smartToday(week) }.getOrNull()
            val programs = runCatching { coach.sportReads() }.getOrDefault(emptyList())
            val answers = runCatching { coach.muscleAnswers() }.getOrDefault(emptyMap())
            val cali = runCatching { coach.caliState() }.getOrNull()
            val flex = runCatching { coach.flexPerson() }.getOrDefault(com.squeeze.app.data.FlexPerson())
            // The weight Fuel prices the planned week with (the smoothed trend), so the burn shown
            // here is the burn the nutrition plan adds.
            val weight = runCatching { coach.trendWeightKg() }.getOrNull() ?: measurementDao.latestWeightKg() ?: 75.0
            val today = java.time.LocalDate.now()
            val monday = today.with(java.time.DayOfWeek.MONDAY).toEpochDay()
            val logged = coach.recentSessions((today.dayOfWeek.value - 1).toLong())
                .filter { it.epochDay >= monday }
            val volume = coach.weeklyVolume()
            // The goal may have changed in You since this screen first loaded.
            val goal = storedGoal()
            _state.update {
                it.copy(
                    // Days trained, like the home card: the header reads it against training
                    // days, so a run and a gym session on one day count once.
                    sessionsDone = logged.map { s -> s.epochDay }.distinct().size,
                    doneDays = logged.map { s -> (s.epochDay - monday).toInt() }.toSet(),
                    week = week,
                    cali = cali,
                    volume = volume,
                    plannedKcalPerDay = week?.netKcalPerDay(weight)?.toInt(),
                    goal = goal ?: it.goal,
                    loaded = true,
                    weekView = view,
                    today = smart,
                    programs = programs,
                    answers = answers,
                    flex = flex,
                )
            }
        }
    }

    /** The goal as You stored it, or null without a profile. */
    private suspend fun storedGoal(): Goal? =
        profileDao.get()?.let { runCatching { Goal.valueOf(it.goal) }.getOrNull() }

    /** Sets the skill the week works toward. */
    fun chooseSkill(id: String) {
        coach.chooseSkill(id)
        refreshWeek()
    }

    /** The log as it was when this screen last loaded, so the slider answers at once. */
    private var book: com.squeeze.app.data.LiftBook? = null
    private var swaps: Map<String, List<String>> = emptyMap()

    private suspend fun smartToday(week: HybridWeek?): SmartToday? {
        val session = week?.days?.getOrNull(java.time.LocalDate.now().dayOfWeek.value - 1)?.sessions
            ?.firstOrNull { s -> s.items.any { it.prescription != null } } ?: return null
        book = coach.liftBook()
        val names = coach.forToday(session).items.map { it.name }.toSet() + session.items.map { it.name }
        // Swaps are looked up for every lift, so one that comes back with more time has them too.
        val chosen = coach.dayChoices().swaps
        swaps = session.items.filter { it.prescription != null }.associate { i ->
            val now = chosen[i.name] ?: i.name
            now to coach.swapsFor(now, i.group, names)
        }
        return today(session)
    }

    private fun today(session: PlannedSession): SmartToday? {
        val log = book ?: return null
        val choices = coach.dayChoices()
        val fitted = coach.forToday(session)
        val whole = session.items.filter { it.prescription != null || it.minutes > 0 }
        return SmartToday(
            session = session,
            fitted = fitted,
            lifts = fitted.items.filter { it.prescription != null }.map { item ->
                LiftToday(
                    lift = log.call(item.name, item.group, item.prescription),
                    from = choices.swaps.entries.firstOrNull { it.value == item.name }?.key,
                    swaps = swaps[item.name].orEmpty(),
                )
            },
            fullMinutes = com.squeeze.core.workout.SessionFit.minutes(whole),
            minutes = choices.minutes,
            feel = coach.feelToday(),
        )
    }

    /** The time there is today; null for the whole session. Answers as the slider moves. */
    fun setMinutes(minutes: Int?) {
        coach.setDayMinutes(minutes)
        _state.update { s -> s.copy(today = s.today?.let { today(it.session) }) }
    }

    fun setFeel(feel: com.squeeze.app.ui.composition.Readiness) {
        coach.setFeel(feel)
        _state.update { s -> s.copy(today = s.today?.copy(feel = feel)) }
        refreshWeek()
    }

    fun swap(from: String, to: String) {
        coach.swapToday(from, to)
        refreshWeek()
    }

    /** Saves a change to this week and lays the rest of it out again. */
    fun editWeek(edits: com.squeeze.core.workout.WeekEdits) {
        coach.saveWeekEdits(edits)
        refreshWeek()
    }

    /** Brings missed sessions into the days left, free days included. */
    fun moveMissed() {
        val view = _state.value.weekView ?: return
        val today = java.time.LocalDate.now().dayOfWeek.value - 1
        val free = view.planned.days.filter { it.rest && it.index >= today }.map { it.index }.toSet()
        editWeek(view.edits.copy(move = true, extra = free))
    }

    /** Hands a planned session to the log screen; today's goes as the user has fitted it. */
    fun startLog(session: PlannedSession) {
        val today = _state.value.week?.days?.getOrNull(java.time.LocalDate.now().dayOfWeek.value - 1)?.sessions.orEmpty()
        val fitted = if (session in today) coach.forToday(session) else com.squeeze.core.workout.FittedSession(session.items, session.minutes)
        coach.pendingLog = PendingLog(
            sport = session.sport,
            title = session.title,
            minutes = fitted.minutes - fitted.items.cardioMinutes,
            intensity = session.intensity,
            exercises = fitted.items.filter { it.prescription != null },
        )
    }

    fun selectWeek(index: Int) {
        _state.update { it.copy(selectedWeek = index) }
    }

    /**
     * Builds a block, adjusted by what the composition trend shows.
     *
     * This is the loop the whole app is built around: the volume prescribed depends on
     * whether lean mass is actually holding, not only on what the lifter chose.
     */
    fun generate() {
        viewModelScope.launch {
            val stored = profileDao.get()
            if (stored == null) {
                _state.update { it.copy(profileMissing = true) }
                return@launch
            }

            val current = _state.value
            // The goal comes from the profile, where You sets it.
            val goal = runCatching { Goal.valueOf(stored.goal) }.getOrDefault(current.goal)
            val profile = Profile(
                heightCm = stored.heightCm,
                birthYear = stored.birthYear,
                sex = Sex.valueOf(stored.sex),
                trainingAge = current.trainingAge,
                goal = goal,
                unitSystem = UnitSystem.valueOf(stored.unitSystem),
            )

            // Proportions from the most recent measurement carrying each site. Ratios
            // survive the scan's scale error — both sides of a ratio come from one
            // photograph at one scale — which is what makes them safe to prescribe from
            // when the absolute centimetres may not be.
            val measurements = measurementDao.since(Long.MIN_VALUE)
                .sortedByDescending { it.epochDay }
            val circumferences = Circumferences(
                neckCm = measurements.firstNotNullOfOrNull { it.neckCm },
                waistCm = measurements.firstNotNullOfOrNull { it.waistCm },
                hipCm = measurements.firstNotNullOfOrNull { it.hipCm },
                chestCm = measurements.firstNotNullOfOrNull { it.chestCm },
                thighCm = measurements.firstNotNullOfOrNull { it.thighCm },
                armCm = measurements.firstNotNullOfOrNull { it.armCm },
                calfCm = measurements.firstNotNullOfOrNull { it.calfCm },
            )
            // Two independent reads of what is lagging: proportions from the tape or scan
            // girths, and the on-device AI's look at each group on the last scan. The AI's
            // go first when both flag a group — it saw the muscle, the ratio inferred it.
            val aiWeakPoints = coach.aiWeakPoints(goal)
            val weakPoints = (aiWeakPoints + WeakPointAnalysis.analyse(circumferences, profile.sex))
                .distinctBy { it.group }
                .take(WeakPointAnalysis.MAX_PRIORITIES)

            // Remembered, so the nutrition plan fuels the block that was actually built.
            coach.saveTrainingChoices(goal, current.trainingAge, current.daysPerWeek)

            val snapshot = repository.snapshot(profile)
            val adjustment: VolumeAdjustment = CompositionFeedback.evaluate(
                bodyFatTrend = snapshot.bodyFatTrend,
                leanMassTrend = snapshot.leanMassTrend,
                goal = goal,
            )

            val mesocycle = generator.generate(
                profile = profile,
                constraints = TrainingConstraints(
                    // The gym block's splits run 2–6 days; the combined week takes 1–7.
                    daysPerWeek = current.daysPerWeek.coerceIn(2, 6),
                    availableEquipment = current.equipment,
                    priorityGroups = WeakPointAnalysis.priorityGroups(weakPoints),
                    split = current.split,
                ),
                adjustment = adjustment,
            )

            // Only what this built is written; the week and volume refreshWeek loaded, and any
            // choice made meanwhile, stay as they are now.
            _state.update {
                it.copy(
                    goal = goal,
                    mesocycle = mesocycle,
                    adjustmentRationale = adjustment.rationale,
                    weakPoints = weakPoints,
                    selectedWeek = 0,
                    profileMissing = false,
                )
            }
        }
    }

    // Last on purpose: the reads can finish at once, and everything above must exist by then.
    init {
        viewModelScope.launch {
            val profile = profileDao.get()
            val disciplines = coach.disciplines()
            val time = coach.trainingTime()
            // The equipment the week is built with, as last saved (all of it by default).
            val equipment = runCatching { coach.savedEquipment() }.getOrNull()?.takeIf { it.isNotEmpty() }
            val teen = runCatching { coach.isTeen() }.getOrDefault(false)
            _state.update {
                it.copy(
                    teen = teen,
                    sports = Discipline.entries.associateWith { d -> com.squeeze.core.workout.SportSetup.clean(d, coach.sportProfile(d), teen) },
                    profileMissing = profile == null,
                    goal = profile?.let { p -> Goal.valueOf(p.goal) } ?: Goal.HYPERTROPHY,
                    trainingAge = profile?.let { p -> TrainingAge.valueOf(p.trainingAge) }
                        ?: TrainingAge.INTERMEDIATE,
                    daysPerWeek = profile?.trainingDaysPerWeek ?: it.daysPerWeek,
                    disciplines = disciplines,
                    trainingTime = time,
                    equipment = equipment ?: it.equipment,
                    split = runCatching { coach.savedSplit() }.getOrDefault(it.split),
                    caliSplit = runCatching { coach.savedCaliSplit() }.getOrDefault(it.caliSplit),
                    goalCardio = coach.goalCardio(),
                )
            }
            refreshWeek()
        }
    }
}
