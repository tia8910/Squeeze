package com.squeeze.app.ui.log

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.db.ActivitySessionEntity
import com.squeeze.app.data.db.LoggedSetEntity
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.workout.ActivityCalories
import com.squeeze.core.workout.Coaching
import com.squeeze.core.workout.EquipmentCatalog
import com.squeeze.core.workout.Intensity
import com.squeeze.core.workout.LoggedSet
import com.squeeze.core.workout.Prescription
import com.squeeze.core.workout.Sport
import com.squeeze.core.workout.Suggestion
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import kotlin.math.roundToInt

/** One exercise on today's log, with what the log says to do on it. */
data class ExerciseEntry(
    val name: String,
    val group: MuscleGroup?,
    val prescription: Prescription,
    val suggestion: Suggestion,
    val lastSets: List<LoggedSet>,
    val weakPoint: Boolean,
    val compound: Boolean = false,
    val lowerBody: Boolean = false,
)

/** One strength session of this week's plan, to log from: the day it is on and whether that is today. */
data class PlanPick(val day: String, val today: Boolean, val session: com.squeeze.core.workout.PlannedSession)

data class WorkoutLogUiState(
    val strength: Boolean = true,
    val title: String = "Workout",
    val exercises: List<ExerciseEntry> = emptyList(),
    val todaysSets: List<LoggedSetEntity> = emptyList(),
    val sport: Sport = Sport.RUNNING,
    val minutes: Int = 45,
    val intensity: Intensity = Intensity.MODERATE,
    val distanceKm: Double? = null,
    val weightKg: Double = 75.0,
    val recent: List<ActivitySessionEntity> = emptyList(),
    val message: String? = null,
    /** Today's workout against last time, shown when the workout is finished. */
    val summary: com.squeeze.core.workout.WorkoutSummary? = null,
    /** True from the tap on Finish or Save until the session is stored; more taps are ignored. */
    val finishing: Boolean = false,
    /** A tired morning: one set fewer, a lighter load and one more rep in the tank. */
    val lighter: Boolean = false,
    /** The set whose rest is counting down: only a set logged while this log is open. */
    val restSetId: Long? = null,
    /** When that rest began, in [SystemClock.elapsedRealtime] milliseconds. */
    val restStartedAt: Long = 0L,
    /** This week's strength sessions, today's first, to pick one to log. */
    val plan: List<PlanPick> = emptyList(),
) {
    val estimatedKcal: Int
        get() = ActivityCalories.netKcal(if (strength) Sport.STRENGTH else sport, intensity, minutes, weightKg)
}

/**
 * The log for every sport. Strength is logged set by set, and each exercise shows what the
 * last session was and what to do today because of it (see [Coaching.next]); every other
 * sport is logged as a session with its duration and intensity. Both feed the nutrition plan
 * and this week's volume, so logging here is what makes the rest of the app follow reality.
 */
@HiltViewModel
class WorkoutLogViewModel @Inject constructor(
    private val coach: CoachRepository,
    private val profileDao: ProfileDao,
    private val measurementDao: MeasurementDao,
    private val appReview: com.squeeze.app.play.AppReview,
    @ApplicationContext private val context: Context,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkoutLogUiState())
    val state: StateFlow<WorkoutLogUiState> = _state.asStateFlow()

    private var goal = Goal.HYPERTROPHY
    private var age = TrainingAge.INTERMEDIATE
    private var weak: Set<MuscleGroup> = emptySet()
    private var lighter = false

    /** Completes once the profile is read, so no card is built with the default goal. */
    private val loaded = CompletableDeferred<Unit>()

    /** Builds cards one batch at a time, in the order they were asked for. */
    private val building = Mutex()

    /** Names whose cards are still being built, so a double tap does not add one twice. */
    private val adding = mutableSetOf<String>()

    /**
     * What today's plan prescribed for each exercise it handed over. The log keeps to it, so the
     * sets on the plan card and the sets on the log are the same; an exercise added by hand
     * falls back to the coaching rules.
     */
    private val planned = mutableMapOf<String, Prescription>()

    /** The newest set id seen so far; a newer one is a set just logged, and starts the rest. */
    private var newestSeenId: Long? = null

    /**
     * When this session began, in [SystemClock.elapsedRealtime] milliseconds. Kept in the saved
     * state, so a rotation, a trip to the machine scan or a process restart keeps the clock.
     */
    val sessionStartedAt: Long = run {
        val now = SystemClock.elapsedRealtime()
        // After a reboot the elapsed clock starts again from 0: a stored start ahead of now is stale.
        savedState.get<Long>(KEY_STARTED_AT)?.takeIf { it <= now }
            ?: now.also { savedState[KEY_STARTED_AT] = it }
    }

    /** Seconds since [sessionStartedAt]. */
    fun sessionSeconds(): Int =
        ((SystemClock.elapsedRealtime() - sessionStartedAt) / 1000).toInt().coerceAtLeast(0)

    init {
        // Taken at once, so a resume that comes before the reads below cannot take it twice.
        val pending = coach.pendingLog.also { coach.pendingLog = null }
        viewModelScope.launch {
            profileDao.get()?.let { p ->
                goal = runCatching { Goal.valueOf(p.goal) }.getOrDefault(Goal.HYPERTROPHY)
                age = runCatching { TrainingAge.valueOf(p.trainingAge) }.getOrDefault(TrainingAge.INTERMEDIATE)
            }
            weak = coach.aiWeakTrainingGroups(goal).toSet()
            lighter = com.squeeze.app.ui.composition.ReadinessStore.lighter(context)
            val weight = measurementDao.latestWeightKg() ?: 75.0
            loaded.complete(Unit)
            // Read first, then update the state as it is now.
            _state.update {
                it.copy(
                    weightKg = weight,
                    lighter = lighter,
                    strength = pending?.sport?.let { sport -> sport == Sport.STRENGTH } ?: true,
                    title = pending?.title ?: "Workout",
                    sport = pending?.sport?.takeIf { sport -> sport != Sport.STRENGTH } ?: Sport.RUNNING,
                    minutes = pending?.minutes ?: 45,
                    intensity = pending?.intensity ?: Intensity.MODERATE,
                )
            }
            rememberPlan(pending?.exercises.orEmpty())
            addAll(pending?.exercises.orEmpty().map { it.name to it.group })
            loadPlan(autoStart = pending == null)
            refresh()
        }
    }

    /**
     * Called each time the log is shown again. An exercise handed over meanwhile (the machine
     * scan) joins the open session instead of replacing it.
     */
    fun onResume() {
        val pending = coach.pendingLog ?: return
        coach.pendingLog = null
        val s = _state.value
        val empty = s.exercises.isEmpty() && s.todaysSets.isEmpty() && adding.isEmpty() && s.message == null
        if (empty) {
            _state.update {
                it.copy(
                    strength = pending.sport == Sport.STRENGTH,
                    title = pending.title,
                    sport = pending.sport.takeIf { sport -> sport != Sport.STRENGTH } ?: it.sport,
                    minutes = pending.minutes,
                    intensity = pending.intensity,
                )
            }
        } else if (pending.exercises.isNotEmpty()) {
            _state.update { it.copy(strength = true) }
        }
        rememberPlan(pending.exercises)
        addAll(pending.exercises.map { it.name to it.group })
        viewModelScope.launch { refresh() }
    }

    /**
     * Reads this week's strength sessions for the picker. Opened with nothing handed over and
     * nothing logged yet today, the log starts today's planned session by itself, so it never
     * opens on an empty "Workout" on a training day.
     */
    private suspend fun loadPlan(autoStart: Boolean) {
        val week = runCatching { coach.week() }.getOrNull() ?: return
        val today = java.time.LocalDate.now().dayOfWeek.value - 1
        val picks = week.days.flatMap { d ->
            d.sessions
                .filter { it.discipline.kind == com.squeeze.core.workout.DisciplineKind.STRENGTH && it.items.any { i -> i.prescription != null } }
                .map { PlanPick(d.name, d.index == today, it) }
        }.sortedByDescending { it.today }
        _state.update { it.copy(plan = picks) }
        val todays = picks.firstOrNull { it.today } ?: return
        if (autoStart && coach.todaysSets().isEmpty() && _state.value.exercises.isEmpty()) startPlanned(todays.session)
    }

    /**
     * Logs one of the week's planned sessions. Before the first set it replaces what is on the
     * log; once sets are logged its exercises join the session instead, so nothing logged is lost.
     */
    fun startPlanned(session: com.squeeze.core.workout.PlannedSession) {
        val items = session.items.filter { it.prescription != null }
        rememberPlan(items)
        val fresh = _state.value.todaysSets.isEmpty()
        _state.update {
            if (fresh) {
                it.copy(strength = true, title = session.title, minutes = session.minutes, exercises = it.exercises.filter { e -> e.name in items.map { i -> i.name } })
            } else {
                it.copy(strength = true)
            }
        }
        addAll(items.map { it.name to it.group })
        // The coach opens once the cards are built, so he can name the first exercise.
        if (fresh) opening = true
    }

    private fun rememberPlan(items: List<com.squeeze.core.workout.PlannedItem>) {
        items.forEach { item -> item.prescription?.let { planned[item.name] = it } }
    }

    fun setStrength(strength: Boolean) { _state.update { it.copy(strength = strength) } }
    fun setSport(sport: Sport) { _state.update { it.copy(sport = sport, title = sport.label) } }
    fun setMinutes(minutes: Int) { _state.update { it.copy(minutes = minutes.coerceIn(1, 600)) } }
    fun setIntensity(intensity: Intensity) { _state.update { it.copy(intensity = intensity) } }
    fun setDistance(km: Double?) { _state.update { it.copy(distanceKm = km) } }

    /** Adds an exercise with its prescription and today's suggestion from the last session. */
    fun addExercise(name: String, knownGroup: MuscleGroup? = null) {
        // Picked by hand: a dumbbell goes back on the rack.
        if (_state.value.exercises.none { it.name == name }) com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.DUMBBELL)
        addAll(listOf(name to knownGroup))
    }

    /** Exercises that have already cheered a new best this session, so each cheers once. */
    private val cheered = mutableSetOf<String>()

    /** The coach's voice on the log, with a fresh line for each moment. */
    private val voiceHolder = lazy { com.squeeze.app.ui.scan.VoiceGuide(context) }
    private val voice by voiceHolder
    private val lines by lazy { com.squeeze.app.ui.scan.CoachLines.Picker(context) }

    /** Sets logged on this screen, so on Normal the coach speaks on every second one. */
    private var setsSaid = 0

    /**
     * The coach says a line for [moment] after [delayMs], so it lands after the gym sound of the
     * same moment. How often follows the Coach voice choice in Settings; on silent or vibrate he
     * speaks only into earbuds, like the sounds.
     */
    private fun coachSays(moment: com.squeeze.app.ui.scan.CoachLines.Moment, delayMs: Long = 0L, then: List<String>? = null) {
        if (!com.squeeze.app.audio.SoundPrefs.mayPlay(context)) return
        val talk = com.squeeze.app.audio.SoundPrefs.talk(context)
        val speaks = when (moment) {
            com.squeeze.app.ui.scan.CoachLines.Moment.LOG_PR, com.squeeze.app.ui.scan.CoachLines.Moment.LOG_REST_DONE -> true
            com.squeeze.app.ui.scan.CoachLines.Moment.LOG_REST_TEN -> talk == com.squeeze.app.audio.CoachTalk.HYPE
            com.squeeze.app.ui.scan.CoachLines.Moment.LOG_SET -> talk == com.squeeze.app.audio.CoachTalk.HYPE ||
                (talk == com.squeeze.app.audio.CoachTalk.NORMAL && ++setsSaid % 2 == 0)
            else -> talk != com.squeeze.app.audio.CoachTalk.QUIET
        }
        if (!speaks) return
        val text = lines.pick(moment)
        viewModelScope.launch {
            kotlinx.coroutines.delay(delayMs)
            voice.say(text, force = true, ids = then?.let { more -> listOfNotNull(com.squeeze.app.ui.scan.CoachLines.idFor(text)) + more })
        }
    }

    /** Ten seconds of rest left: on Hype the coach gets you up. */
    fun restTen() = coachSays(com.squeeze.app.ui.scan.CoachLines.Moment.LOG_REST_TEN)

    /** Set when today's plan starts, until the coach has opened the session. */
    private var opening = false

    /**
     * The call for the next exercise still to finish, after [done], in the log's order:
     * "Next up, Back Squat. Three sets of eight to twelve." Null when none is left or it has no
     * recording.
     */
    private fun nextUp(done: String?): List<String>? {
        val logged = _state.value.todaysSets.groupingBy { it.exerciseName }.eachCount()
        val next = _state.value.exercises.firstOrNull { it.name != done && (logged[it.name] ?: 0) < it.prescription.sets } ?: return null
        return com.squeeze.app.ui.scan.CoachLines.nextUpIds(next.name, next.prescription.sets, next.prescription.reps)
    }

    /**
     * Opens today's session with a line that fits the day, then names the first exercise:
     * lighter on a tired day, easing in after a week or more away, ready to beat last time
     * when today's loads go up, or a plain start.
     */
    private suspend fun openSession() {
        val today = java.time.LocalDate.now().toEpochDay()
        val lastTrained = runCatching {
            coach.recentSessions(60).filter { it.sport == com.squeeze.core.workout.Sport.STRENGTH.name && it.epochDay < today }.maxOfOrNull { it.epochDay }
        }.getOrNull()
        val climbing = _state.value.exercises.any { e ->
            val best = e.lastSets.maxOfOrNull { it.weightKg } ?: return@any false
            (e.suggestion.weightKg ?: 0.0) > best
        }
        val moment = when {
            lighter -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_LIGHT
            lastTrained != null && today - lastTrained >= 8 -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_BACK
            climbing -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_BEAT
            else -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_START
        }
        coachSays(moment, delayMs = 600, then = nextUp(null))
    }

    /** The rest ran out on screen: the coach calls the next set. */
    fun restOver() = coachSays(com.squeeze.app.ui.scan.CoachLines.Moment.LOG_REST_DONE, delayMs = 900)

    override fun onCleared() {
        if (voiceHolder.isInitialized()) voice.shutdown()
        super.onCleared()
    }

    /**
     * Adds several exercises in one coroutine, in the order given. Names already on the log or
     * still being added are skipped.
     */
    private fun addAll(items: List<Pair<String, MuscleGroup?>>) {
        val fresh = items.distinctBy { it.first }
            .filter { (name, _) -> name !in adding && _state.value.exercises.none { it.name == name } }
        if (fresh.isEmpty()) return
        val names = fresh.map { it.first }.toSet()
        adding += names
        viewModelScope.launch {
            try {
                building.withLock {
                    loaded.await()
                    val entries = fresh.map { (name, group) -> entry(name, group) }
                    _state.update { s ->
                        s.copy(exercises = s.exercises + entries.filter { e -> s.exercises.none { it.name == e.name } })
                    }
                    if (opening) {
                        opening = false
                        openSession()
                    }
                }
            } finally {
                adding -= names
            }
        }
    }

    private suspend fun entry(name: String, knownGroup: MuscleGroup?): ExerciseEntry {
        val library = ExerciseLibrary.ALL.firstOrNull { it.name == name }
        val machine = EquipmentCatalog.ALL.firstOrNull { it.exercise == name }
        val group = knownGroup ?: library?.primary ?: machine?.group
        val compound = library?.compound ?: machine?.compound ?: false
        val lowerBody = group in LOWER
        val prescription = planned[name] ?: Coaching.prescribe(goal, age, compound, group in weak)
        val last = coach.lastSession(name)
        val next = Coaching.next(last, prescription, compound, lowerBody)
        if (!lighter) return ExerciseEntry(name, group, prescription, next, last, group in weak, compound, lowerBody)

        // A tired morning: one set fewer, one more rep in the tank and about 7.5% less load.
        val p = prescription.copy(sets = (prescription.sets - 1).coerceAtLeast(1), rir = prescription.rir + 1)
        val step = Coaching.increment(compound, lowerBody)
        val easier = next.weightKg?.takeIf { it > 0.0 }?.let { kg -> tiredLoad(kg, step) }
        val suggestion = if (easier == null) {
            next
        } else {
            next.copy(
                weightKg = easier,
                // English here; the screen translates it sentence by sentence.
                reason = next.reason + " Tired today: ${fmtKg(easier)} kg, ${p.rir} in the tank.",
            )
        }
        return ExerciseEntry(name, group, p, suggestion, last, group in weak, compound, lowerBody)
    }

    fun logSet(exercise: ExerciseEntry, weightKg: Double, reps: Int, rir: Int?) {
        if (reps <= 0) return
        // Every set: plates onto the bar. A set past last session's best: the gym cheers too,
        // once per exercise, so the cheer still means something on the third good set.
        com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.PLATE)
        val best = exercise.lastSets.maxOfOrNull { it.weightKg * 100 + it.reps }
        val record = best != null && weightKg * 100 + reps > best && cheered.add(exercise.name)
        if (record) com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.CHEER, delayMs = 450)
        // Then a word from the coach: a new best, the last planned set, or a word on the set.
        val done = _state.value.todaysSets.count { it.exerciseName == exercise.name } + 1 == exercise.prescription.sets
        coachSays(
            when {
                record -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_PR
                done -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_EX_DONE
                else -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_SET
            },
            delayMs = if (record) 1_600 else 700,
            // The last planned set: the coach names what comes next.
            then = if (done) nextUp(exercise.name) else null,
        )
        viewModelScope.launch {
            coach.logSet(exercise.name, exercise.group, LoggedSet(weightKg, reps, rir))
            refresh()
        }
    }

    fun deleteSet(set: LoggedSetEntity) {
        viewModelScope.launch { coach.deleteSet(set); refresh() }
    }

    /** Ends the rest early. */
    fun skipRest() {
        _state.update { it.copy(restSetId = null) }
    }

    /** Closes a strength session: its duration goes to the activity log for calories. */
    fun finishStrength() {
        if (_state.value.finishing || _state.value.message != null) return
        _state.update { it.copy(finishing = true) }
        // The workout is done: the kettlebell goes down.
        com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.KETTLEBELL)
        viewModelScope.launch {
            // Minutes from the session clock once it has run a while; the plan's minutes when
            // the workout is logged afterwards.
            val seconds = sessionSeconds()
            val s = _state.value
            val minutes = if (seconds >= 300) seconds / 60 else s.minutes
            val kcal = coach.logSession(Sport.STRENGTH, s.title, minutes, Intensity.MODERATE, null)
            val summary = coach.workoutSummary()
            coach.celebrateRecords(summary.records)
            val sets = coach.todaysSets().size
            _state.update {
                it.copy(
                    minutes = minutes,
                    message = "Saved: $sets sets, about $kcal kcal. Your nutrition plan and " +
                        "this week's volume now include it.",
                    summary = summary,
                    finishing = false,
                )
            }
            refresh()
            appReview.goodMoment()
        }
    }

    fun saveSport() {
        if (_state.value.finishing || _state.value.message != null) return
        _state.update { it.copy(finishing = true) }
        viewModelScope.launch {
            val s = _state.value
            val kcal = coach.logSession(s.sport, s.title.ifBlank { s.sport.label }, s.minutes, s.intensity, s.distanceKm)
            _state.update {
                it.copy(
                    message = "Saved ${s.sport.label.lowercase()}: ${s.minutes} min, about $kcal kcal above rest.",
                    finishing = false,
                )
            }
            refresh()
            appReview.goodMoment()
        }
    }

    fun deleteSession(session: ActivitySessionEntity) {
        viewModelScope.launch { coach.deleteSession(session); refresh() }
    }

    private suspend fun refresh() {
        // Read first, then update the state as it is now. Copying first captured the state
        // from before these reads, so exercises added meanwhile were overwritten.
        val sets = coach.todaysSets()
        val recent = coach.recentSessions(14)
        val newest = sets.maxOfOrNull { it.id } ?: 0L
        val seen = newestSeenId
        // A set newer than any seen while this log is open was just logged: its rest begins.
        // The first read only sets the mark, so reopening the log starts no rest.
        val justLogged = if (seen != null && newest > seen) newest else null
        if (seen == null || newest > seen) newestSeenId = newest
        val now = SystemClock.elapsedRealtime()
        _state.update { s ->
            s.copy(
                todaysSets = sets,
                recent = recent,
                restSetId = justLogged ?: s.restSetId?.takeIf { id -> sets.any { it.id == id } },
                restStartedAt = if (justLogged != null) now else s.restStartedAt,
            )
        }
        // A card for every exercise with sets today, so a reopened log shows them all.
        addAll(
            sets.distinctBy { it.exerciseName }.map { set ->
                set.exerciseName to runCatching { MuscleGroup.valueOf(set.muscleGroup) }.getOrNull()
            },
        )
    }

    private companion object {
        val LOWER = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES)
        const val KEY_STARTED_AT = "session_started_at"

        /** About 7.5% under [kg], on the plates the exercise moves in, and always below it. */
        fun tiredLoad(kg: Double, step: Double): Double {
            val down = ((kg * 0.925) / step).roundToInt() * step
            return (if (down >= kg) kg - step else down).coerceAtLeast(0.0)
        }

        fun fmtKg(kg: Double): String =
            if (kg % 1.0 == 0.0) kg.toInt().toString() else ((kg * 10).roundToInt() / 10.0).toString()
    }
}
