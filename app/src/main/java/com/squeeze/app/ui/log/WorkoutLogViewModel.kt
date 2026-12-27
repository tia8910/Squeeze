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
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.workout.ActivityCalories
import com.squeeze.core.workout.Coaching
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
import kotlinx.coroutines.joinAll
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
    /** Loads in the big lower body steps (a bar, stack or sled); false for a dumbbell leg move. */
    val lowerBody: Boolean = false,
    /** The best estimated one-rep max ever logged before today, for a loaded move. */
    val bestE1rm: Double? = null,
    /** The most reps ever logged at bodyweight before today (seconds, for a hold). */
    val bestReps: Int? = null,
    /** A hold, logged and shown in seconds instead of reps. */
    val hold: Boolean = false,
    /** What can stand in for it when the machine is taken. */
    val swaps: List<String> = emptyList(),
) {
    /**
     * True when this set beats every set of this exercise ever logged before today: a heavier
     * estimated max under load, or more reps (seconds) at bodyweight. A first time is no record.
     */
    fun isRecord(weightKg: Double, reps: Int): Boolean {
        if (reps <= 0) return false
        return if (weightKg > 0.0) {
            val best = bestE1rm ?: return false
            Coaching.strengthOf(name, LoggedSet(weightKg, reps)) > best + 1e-6
        } else {
            val best = bestReps ?: return false
            reps > best
        }
    }
}

/**
 * Which of today's sets a saved session already covers: the newest set id at the last save,
 * per day. The log enables Finish only for sets after it, so a reopened log cannot save the
 * same workout twice, and the form coach marks its own session the same way.
 */
internal object FinishMarks {
    private const val PREFS = "squeeze_log"
    private const val KEY = "finished_"

    private fun store(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun today() = java.time.LocalDate.now().toEpochDay()

    /** The newest set id a saved session covers on [day] (today by default), or 0. */
    fun through(context: Context, day: Long = today()): Long =
        store(context).getLong(KEY + day, 0L)

    /**
     * Marks [day]'s sets up to [newestId] as saved. Yesterday's mark is kept too, so a workout
     * that runs past midnight still knows what its Finish saved; older days are dropped.
     */
    fun mark(context: Context, newestId: Long, day: Long = today()) {
        val prefs = store(context)
        val keep = setOf(KEY + day, KEY + today(), KEY + (today() - 1))
        val stale = prefs.all.keys.filter { it.startsWith(KEY) && it !in keep }
        prefs.edit()
            .apply { stale.forEach { remove(it) } }
            .putLong(KEY + day, maxOf(newestId, through(context, day)))
            .apply()
    }
}

/** True for a move held for time: its "reps" are seconds. */
internal fun isHold(name: String): Boolean = Coaching.isHold(name)

/**
 * A one-shot signal from the log to the app: true once a workout left with Back was saved
 * quietly. The app shows "Workout saved" and sets it back to false.
 */
object WorkoutLogEvents {
    val quietlySaved = MutableStateFlow(false)
}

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
    /** Sport sessions of the last three months, newest first: the user's own sports and last time. */
    val sportHistory: List<ActivitySessionEntity> = emptyList(),
    /** The name a sport session was handed over with, such as a timed workout; null for the sport's own. */
    val sportTitle: String? = null,
    val message: String? = null,
    /** Today's workout against last time, shown when the workout is finished. */
    val summary: com.squeeze.core.workout.WorkoutSummary? = null,
    /** Calories burned by the session just saved, for the summary. */
    val kcal: Int? = null,
    /** What to aim for next session on each exercise just trained, by name: "40 kg × 8 to 12". */
    val nextTargets: Map<String, String> = emptyMap(),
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
    /** Sets logged today since the last Finish; Finish is live only while this is above 0. */
    val unsavedSets: Int = 0,
    /** The teen program: no sets to failure, at least [com.squeeze.core.model.Teen.MIN_RIR] in the tank. */
    val teen: Boolean = false,
    /** The cardio is being logged; more taps are ignored. */
    val cardioSaving: Boolean = false,
    /** A record set just now, until its moment on screen is over. */
    val record: NewRecord? = null,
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
    private val entitlements: com.squeeze.app.billing.Entitlements,
    @ApplicationContext private val context: Context,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkoutLogUiState())
    val state: StateFlow<WorkoutLogUiState> = _state.asStateFlow()

    private var goal = Goal.HYPERTROPHY
    private var weak: Set<MuscleGroup> = emptySet()
    private var lighter = false

    /** A week or more since the last strength session: today's loads come down about 10%. */
    private var easeIn = false

    /** The teen program: every set leaves at least Teen.MIN_RIR reps in the tank. */
    private var teen = false

    /**
     * The best set of each exercise before today, from the whole history: estimated max under
     * load, and the most reps at bodyweight. A new best is measured against these, not against
     * last session only. Computed here from [CoachRepository.progress]; it can move to a shared
     * core helper once there is one.
     */
    private var bestE1rm: Map<String, Double> = emptyMap()
    private var bestReps: Map<String, Int> = emptyMap()

    /** Exercises whose set is being saved, so a double tap on Log set saves one set. */
    private val inFlight = mutableSetOf<String>()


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
                    sportTitle = pending.title.takeIf { _ -> pending.sport != Sport.STRENGTH },
                    sport = pending.sport.takeIf { sport -> sport != Sport.STRENGTH } ?: it.sport,
                    minutes = pending.minutes,
                    intensity = pending.intensity,
                )
            }
        } else if (pending.exercises.isNotEmpty()) {
            _state.update { it.copy(strength = true) }
        } else if (pending.sport != Sport.STRENGTH) {
            // A cardio machine scanned mid-workout: its session opens on the sport tab, ready to save.
            _state.update {
                it.copy(
                    strength = false,
                    sport = pending.sport,
                    sportTitle = pending.title,
                    minutes = pending.minutes,
                    intensity = pending.intensity,
                )
            }
        }
        rememberPlan(pending.exercises)
        addAll(pending.exercises.map { it.name to it.group })
        viewModelScope.launch { refresh() }
    }

    /**
     * Reads this week's strength sessions for the picker. Opened with nothing handed over and
     * nothing logged yet today, the log starts today's planned session by itself, so it never
     * opens on an empty "Workout" on a training day. The planned week is Pro; without it the
     * log is free to fill by hand.
     */
    private suspend fun loadPlan(autoStart: Boolean) {
        if (!entitlements.state.value.pro) return
        val week = runCatching { coach.week() }.getOrNull() ?: return
        val today = java.time.LocalDate.now().dayOfWeek.value - 1
        val picks = week.days.flatMap { d ->
            d.sessions
                .filter { it.role.kind == com.squeeze.core.workout.DisciplineKind.STRENGTH && it.items.any { i -> i.prescription != null } }
                .map { session ->
                    // Today's is the one Train shows: fitted to the time, with the swaps made there.
                    val fitted = if (d.index == today) coach.forToday(session).let { f -> session.copy(items = f.items, minutes = f.minutes) } else session
                    PlanPick(d.name, d.index == today, fitted)
                }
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
                it.copy(strength = true, title = session.title, minutes = session.minutes - session.items.sumOf { i -> i.minutes }, exercises = it.exercises.filter { e -> e.name in items.map { i -> i.name } })
            } else {
                it.copy(strength = true)
            }
        }
        // The coach opens once the cards are built, so he can name the first exercise. Set
        // before the cards start building, and cleared when nothing new needs building.
        if (fresh) opening = true
        val launched = addAll(items.map { it.name to it.group })
        if (fresh && !launched) {
            opening = false
            viewModelScope.launch {
                loaded.await()
                openSession()
            }
        }
    }

    private fun rememberPlan(items: List<com.squeeze.core.workout.PlannedItem>) {
        items.forEach { item -> item.prescription?.let { planned[item.name] = it } }
    }

    fun setStrength(strength: Boolean) { _state.update { it.copy(strength = strength) } }
    fun setSport(sport: Sport) { _state.update { it.copy(sport = sport, sportTitle = null, distanceKm = if (it.sport == sport) it.distanceKm else null) } }

    /** Five minutes more or less, landing on the fives. */
    fun stepMinutes(up: Boolean) {
        _state.update { it.copy(minutes = (if (up) (it.minutes / 5 + 1) * 5 else (it.minutes - 1) / 5 * 5).coerceIn(5, 600)) }
    }

    /** One step more or less distance; back at nothing it is left out. */
    fun stepDistance(up: Boolean) {
        _state.update {
            val step = com.squeeze.core.workout.SportSession.distanceStep(it.sport)
            val km = Math.round(((it.distanceKm ?: 0.0) + if (up) step else -step) * 10) / 10.0
            it.copy(distanceKm = km.takeIf { v -> v > 0.0 }?.coerceAtMost(MOST_KM))
        }
    }

    /** Fills in the minutes, effort and distance of a session logged before. */
    fun repeatSport(last: ActivitySessionEntity) {
        _state.update {
            it.copy(
                minutes = last.minutes.coerceIn(1, 600),
                intensity = runCatching { Intensity.valueOf(last.intensity) }.getOrDefault(it.intensity),
                distanceKm = last.distanceKm,
            )
        }
    }
    fun setMinutes(minutes: Int) { _state.update { it.copy(minutes = minutes.coerceIn(1, 600)) } }
    fun setIntensity(intensity: Intensity) { _state.update { it.copy(intensity = intensity) } }
    fun setDistance(km: Double?) { _state.update { it.copy(distanceKm = km?.takeIf { v -> v > 0.0 }?.coerceAtMost(MOST_KM)) } }

    /** Adds an exercise with its prescription and today's suggestion from the last session. */
    fun addExercise(name: String, knownGroup: MuscleGroup? = null) {
        // A tap on a list: no sound. Sounds are kept for moments.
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
            com.squeeze.app.ui.scan.CoachLines.Moment.LOG_PR, com.squeeze.app.ui.scan.CoachLines.Moment.LOG_REST_DONE,
            com.squeeze.app.ui.scan.CoachLines.Moment.LOG_PLAN_DONE -> true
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
        val climbing = !easeIn && _state.value.exercises.any { e ->
            val best = e.lastSets.maxOfOrNull { it.weightKg } ?: return@any false
            (e.suggestion.weightKg ?: 0.0) > best
        }
        val moment = when {
            lighter -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_LIGHT
            // The loads are already eased in by entry(), so the line and the numbers agree.
            easeIn -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_BACK
            climbing -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_BEAT
            else -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_START
        }
        coachSays(moment, delayMs = 600, then = nextUp(null))
    }

    /** The rest ran out on screen: the coach calls the next set. */
    fun restOver() = coachSays(com.squeeze.app.ui.scan.CoachLines.Moment.LOG_REST_DONE, delayMs = 900)

    override fun onCleared() {
        com.squeeze.app.notify.Reminders.cancelRest(context)
        if (voiceHolder.isInitialized()) voice.shutdown()
        // Left without Finish: the sets logged here still count as today's session, saved
        // quietly, so the week, Fuel, streaks and reminders all see it.
        val s = _state.value
        val saved = finishedThrough()
        if (!s.finishing && s.todaysSets.any { it.id > saved }) {
            val minutes = finishMinutes()
            val title = s.title
            val day = workoutDay()
            val newest = s.todaysSets.maxOfOrNull { it.id } ?: 0L
            markFinished(newest)
            // The screen the user lands on says so: the workout was not lost.
            WorkoutLogEvents.quietlySaved.value = true
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching {
                    coach.logSession(Sport.STRENGTH, title, minutes, Intensity.MODERATE, null, day)
                    coach.celebrateRecords(coach.workoutSummary(day).records)
                }
            }
        }
        super.onCleared()
    }

    private fun finishedThrough(): Long = FinishMarks.through(context, workoutDay())

    private fun markFinished(newestId: Long) = FinishMarks.mark(context, newestId, workoutDay())

    /**
     * The day this workout belongs to: the day its first set was logged. A workout that runs
     * past midnight stays on the day it began, so its sets, its session and its Finish mark
     * all agree instead of splitting the workout or saving it twice. A day older than
     * yesterday is a log left open, and today starts afresh.
     */
    private fun workoutDay(): Long {
        val today = java.time.LocalDate.now().toEpochDay()
        return savedState.get<Long>(KEY_DAY)?.takeIf { it in (today - 1)..today } ?: today
    }

    /** Sets still being written: Finish waits for them so none is left out of the session. */
    private val pendingSets = mutableListOf<kotlinx.coroutines.Job>()

    /**
     * Next session's target on each exercise trained today, from today's sets and its plan: the
     * same progression the log suggests when that exercise is opened next time.
     */
    private fun nextTargets(today: List<LoggedSetEntity>): Map<String, String> {
        val byName = today.filter { it.reps > 0 }.groupBy { it.exerciseName }
        return _state.value.exercises.mapNotNull { e ->
            val sets = byName[e.name] ?: return@mapNotNull null
            val next = Coaching.next(sets.map { LoggedSet(it.weightKg, it.reps, it.rir) }, e.prescription, e.compound, e.lowerBody)
            val unit = if (e.hold) "s" else "reps"
            val reps = next.reps
            val range = if (reps.first == reps.last) "${reps.first}" else "${reps.first} to ${reps.last}"
            val w = next.weightKg
            e.name to if (w != null && w > 0.0) "${fmtKg(w)} kg × $range" else "$range $unit"
        }.toMap()
    }

    /**
     * The session's minutes for calories: from the first to the last set logged here plus a
     * warm up and the last rest, when sets were logged on this screen; otherwise the clock,
     * kept under twice the plan; the plan's minutes when it was logged afterwards. Never
     * above [MAX_MINUTES], so a log left open all day cannot log hours of training.
     */
    fun finishMinutes(): Int {
        val now = SystemClock.elapsedRealtime()
        val first = savedState.get<Long>(KEY_FIRST_SET)?.takeIf { it <= now }
        val last = savedState.get<Long>(KEY_LAST_SET)?.takeIf { it <= now }
        val planned = _state.value.minutes
        val measured = when {
            first != null && last != null && last >= first -> ((last - first) / 60_000L).toInt() + WARM_UP_AND_REST_MIN
            // After a Finish the clock belongs to the saved session; later sets count by themselves.
            savedState.get<Boolean>(KEY_FINISHED) == true -> 0
            sessionSeconds() >= 300 -> (sessionSeconds() / 60).coerceAtMost((planned * 2).coerceAtLeast(30))
            else -> planned
        }
        // Sets typed in after the workout arrive seconds apart, so the clock alone would call an
        // hour's training a few minutes. Every set takes its work and rest, whenever it is logged.
        val sets = _state.value.unsavedSets
        // Rounded up: three sets are at least 7.5 minutes, so 8, not 7.
        val fromSets = kotlin.math.ceil(sets * MIN_PER_SET).toInt() + if (sets > 0) WARM_UP_AND_REST_MIN else 0
        return maxOf(measured, fromSets).coerceIn(1, MAX_MINUTES)
    }

    /**
     * Adds several exercises in one coroutine, in the order given. Names already on the log or
     * still being added are skipped.
     */
    private fun addAll(items: List<Pair<String, MuscleGroup?>>): Boolean {
        val fresh = items.distinctBy { it.first }
            .filter { (name, _) -> name !in adding && _state.value.exercises.none { it.name == name } }
        if (fresh.isEmpty()) return false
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
        return true
    }

    /** The log before today, read once: loads are decided from every earlier session. */
    private var book: com.squeeze.app.data.LiftBook? = null

    private suspend fun entry(name: String, knownGroup: MuscleGroup?): ExerciseEntry {
        val lift = (book ?: coach.liftBook(workoutDay()).also { book = it }).call(name, knownGroup, planned[name])
        return ExerciseEntry(
            name = name,
            group = lift.group,
            prescription = lift.prescription,
            suggestion = lift.suggestion,
            lastSets = coach.lastSession(name, workoutDay()),
            weakPoint = lift.group in weak,
            compound = lift.compound,
            lowerBody = lift.lowerBody,
            bestE1rm = bestE1rm[name],
            bestReps = bestReps[name],
            hold = isHold(name),
            swaps = coach.swapsFor(name, lift.group, _state.value.exercises.map { it.name }.toSet() + planned.keys),
        )
    }

    /**
     * The machine is taken: does [to] instead, in the same place and with the same sets. Only
     * before the first set, so nothing logged loses its card.
     */
    fun swapExercise(from: ExerciseEntry, to: String) {
        if (to in adding || _state.value.exercises.any { it.name == to } || _state.value.todaysSets.any { it.exerciseName == from.name }) return
        adding += to
        viewModelScope.launch {
            try {
                building.withLock {
                    loaded.await()
                    planned.remove(from.name)?.let { planned[to] = it }
                    val entry = entry(to, from.group)
                    _state.update { s -> s.copy(exercises = s.exercises.map { if (it.name == from.name) entry else it }) }
                }
            } finally {
                adding -= to
            }
        }
    }

    fun logSet(exercise: ExerciseEntry, weightKg: Double, reps: Int, rir: Int?) {
        if (reps <= 0) return
        // One set per tap: a second tap before the first is saved is ignored.
        if (!inFlight.add(exercise.name)) return
        val now = SystemClock.elapsedRealtime()
        if (savedState.get<Long>(KEY_FIRST_SET)?.takeIf { it <= now } == null) savedState[KEY_FIRST_SET] = now
        savedState[KEY_LAST_SET] = now
        // The workout's day is fixed by its first set, so one past midnight stays one workout.
        if (savedState.get<Long>(KEY_DAY) == null || workoutDay() != savedState.get<Long>(KEY_DAY)) {
            savedState[KEY_DAY] = java.time.LocalDate.now().toEpochDay()
        }
        val day = workoutDay()
        // Every set: plates onto the bar. A set past the all time best: the gym cheers too,
        // once per exercise, so the cheer still means something on the third good set.
        com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.PLATE)
        val record = exercise.isRecord(weightKg, reps) && cheered.add(exercise.name)
        if (record) {
            com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.CHEER, delayMs = 450)
            _state.update { it.copy(record = NewRecord(exercise.name, weightKg, reps)) }
        }
        // Then a word from the coach: a new best, the last planned set, or a word on the set.
        val logged = _state.value.todaysSets.groupingBy { it.exerciseName }.eachCount()
        val done = (logged[exercise.name] ?: 0) + 1 == exercise.prescription.sets
        // The last planned set of the whole plan: the coach closes the plan, no next set.
        val planDone = done && _state.value.exercises.all { e -> e.name == exercise.name || (logged[e.name] ?: 0) >= e.prescription.sets }
        coachSays(
            when {
                record -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_PR
                planDone -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_PLAN_DONE
                done -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_EX_DONE
                else -> com.squeeze.app.ui.scan.CoachLines.Moment.LOG_SET
            },
            delayMs = if (record) 1_600 else 700,
            // The last planned set: the coach names what comes next.
            then = if (done && !planDone) nextUp(exercise.name) else null,
        )
        val safeRir = if (teen) rir?.coerceAtLeast(com.squeeze.core.model.Teen.MIN_RIR) else rir
        val job = viewModelScope.launch {
            try {
                coach.logSet(exercise.name, exercise.group, LoggedSet(weightKg, reps, safeRir), day)
                refresh()
            } finally {
                inFlight -= exercise.name
            }
        }
        pendingSets += job
        job.invokeOnCompletion { viewModelScope.launch { pendingSets -= job } }
    }

    /** Deletes and their Undo run one after another, so an Undo never lands before its delete. */
    private val edits = kotlinx.coroutines.sync.Mutex()

    fun deleteSet(set: LoggedSetEntity) {
        viewModelScope.launch { edits.withLock { coach.deleteSet(set) }; refresh() }
    }

    /** Undo for [deleteSet]: the set comes back as it was. */
    fun restoreSet(set: LoggedSetEntity) {
        viewModelScope.launch { edits.withLock { coach.restoreSet(set) }; refresh() }
    }

    /** The record's moment is over. */
    fun recordSeen() {
        _state.update { it.copy(record = null) }
    }

    /** The phone calls the end of this rest itself, for when it is locked or in a pocket. */
    private fun bookRest(sets: List<LoggedSetEntity>) {
        val done = sets.groupingBy { it.exerciseName }.eachCount()
        val exercises = _state.value.exercises
        val next = exercises.firstOrNull { (done[it.name] ?: 0) < it.prescription.sets }
        if (next == null) {
            com.squeeze.app.notify.Reminders.cancelRest(context)
            return
        }
        val rest = exercises.firstOrNull { it.name == sets.maxBy { s -> s.id }.exerciseName }?.prescription?.restSeconds ?: 90
        com.squeeze.app.notify.Reminders.bookRest(context, rest, "${next.name}, set ${(done[next.name] ?: 0) + 1} of ${next.prescription.sets}.")
    }

    /** Ends the rest early. */
    fun skipRest() {
        com.squeeze.app.notify.Reminders.cancelRest(context)
        _state.update { it.copy(restSetId = null) }
    }

    /** Closes a strength session: its duration goes to the activity log for calories. */
    fun finishStrength() {
        // Only sets not yet saved by a Finish today: a reopened log cannot save them twice.
        if (_state.value.finishing || _state.value.message != null || _state.value.unsavedSets == 0) return
        _state.update { it.copy(finishing = true) }
        // The workout is done: the kettlebell goes down.
        com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.KETTLEBELL)
        viewModelScope.launch {
            // A set still being written when Finish was tapped belongs to this session: wait
            // for it, so it is not left unmarked and saved later as a small session of its own.
            pendingSets.toList().joinAll()
            refresh()
            com.squeeze.app.notify.Reminders.cancelRest(context)
            val s = _state.value
            val day = workoutDay()
            markFinished(s.todaysSets.maxOfOrNull { it.id } ?: 0L)
            val minutes = finishMinutes()
            // The saved session owns these minutes: a set logged after Finish is timed from
            // itself, not from this session's first set, so its quiet save cannot count them again.
            savedState.remove<Long>(KEY_FIRST_SET)
            savedState.remove<Long>(KEY_LAST_SET)
            savedState[KEY_FINISHED] = true
            val kcal = coach.logSession(Sport.STRENGTH, s.title, minutes, Intensity.MODERATE, null, day)
            val summary = coach.workoutSummary(day)
            coach.celebrateRecords(summary.records)
            val today = coach.setsSince(day)
            val sets = today.size
            val targets = nextTargets(today)
            _state.update {
                it.copy(
                    minutes = minutes,
                    message = "Saved. $sets sets, about $kcal kcal. Your meals and weekly volume are updated.",
                    summary = summary,
                    kcal = kcal,
                    nextTargets = targets,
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
            val kcal = coach.logSession(s.sport, s.sportTitle ?: s.sport.label, s.minutes, s.intensity, s.distanceKm.takeIf { s.sport.hasDistance })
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

    /** Logs the cardio that ends today's session, by itself: Finish counts only the sets. */
    fun logCardio(item: com.squeeze.core.workout.PlannedItem) {
        if (_state.value.cardioSaving) return
        _state.update { it.copy(cardioSaving = true) }
        viewModelScope.launch {
            try {
                val (sport, intensity) = com.squeeze.core.workout.GoalCardio.logAs(item)
                coach.logSession(sport, item.name, item.minutes, intensity, null, workoutDay())
                refresh()
            } finally {
                _state.update { it.copy(cardioSaving = false) }
            }
        }
    }

    fun deleteSession(session: ActivitySessionEntity) {
        viewModelScope.launch { edits.withLock { coach.deleteSession(session) }; refresh() }
    }

    /** Undo for [deleteSession]. */
    fun restoreSession(session: ActivitySessionEntity) {
        viewModelScope.launch { edits.withLock { coach.restoreSession(session) }; refresh() }
    }

    private suspend fun refresh() {
        // Read first, then update the state as it is now. Copying first captured the state
        // from before these reads, so exercises added meanwhile were overwritten.
        val sets = coach.setsSince(workoutDay())
        val recent = coach.recentSessions(14)
        val sports = coach.recentSessions(90).filter { it.sport != Sport.STRENGTH.name }.sortedWith(compareByDescending<ActivitySessionEntity> { it.epochDay }.thenByDescending { it.id })
        val newest = sets.maxOfOrNull { it.id } ?: 0L
        val seen = newestSeenId
        // A set newer than any seen while this log is open was just logged: its rest begins.
        // The first read only sets the mark, so reopening the log starts no rest.
        val justLogged = if (seen != null && newest > seen) newest else null
        if (seen == null || newest > seen) newestSeenId = newest
        val now = SystemClock.elapsedRealtime()
        val saved = finishedThrough()
        _state.update { s ->
            s.copy(
                todaysSets = sets,
                unsavedSets = sets.count { it.id > saved },
                recent = recent,
                sportHistory = sports,
                restSetId = justLogged ?: s.restSetId?.takeIf { id -> sets.any { it.id == id } },
                restStartedAt = if (justLogged != null) now else s.restStartedAt,
            )
        }
        if (justLogged != null) bookRest(sets)
        // A card for every exercise with sets today, so a reopened log shows them all.
        addAll(
            sets.distinctBy { it.exerciseName }.map { set ->
                set.exerciseName to runCatching { MuscleGroup.valueOf(set.muscleGroup) }.getOrNull()
            },
        )
    }

    // Last on purpose: the reads can finish at once, and everything above must exist by then.
    init {
        // Taken at once, so a resume that comes before the reads below cannot take it twice.
        val pending = coach.pendingLog.also { coach.pendingLog = null }
        viewModelScope.launch {
            profileDao.get()?.let { p ->
                goal = runCatching { Goal.valueOf(p.goal) }.getOrDefault(Goal.HYPERTROPHY)
            }
            weak = coach.aiWeakTrainingGroups(goal).toSet()
            lighter = com.squeeze.app.ui.composition.ReadinessStore.lighter(context)
            teen = runCatching { coach.isTeen() }.getOrDefault(false)
            val today = java.time.LocalDate.now().toEpochDay()
            val lastTrained = runCatching {
                coach.recentSessions(60).filter { it.sport == Sport.STRENGTH.name && it.epochDay < today }.maxOfOrNull { it.epochDay }
            }.getOrNull()
            easeIn = lastTrained != null && today - lastTrained >= com.squeeze.app.data.LiftBook.EASE_IN_DAYS
            runCatching { coach.progress() }.getOrNull()?.let { all ->
                val e1rm = mutableMapOf<String, Double>()
                val reps = mutableMapOf<String, Int>()
                all.forEach { p ->
                    val before = p.sessions.filter { it.epochDay < today }.flatMap { it.sets }.filter { it.reps > 0 }
                    before.filter { it.weightKg > 0.0 }.maxOfOrNull { Coaching.strengthOf(p.exercise, it) }?.let { e1rm[p.exercise] = it }
                    before.filter { it.weightKg <= 0.0 }.maxOfOrNull { it.reps }?.let { reps[p.exercise] = it }
                }
                bestE1rm = e1rm
                bestReps = reps
            }
            // The weight logSession saves calories with (the smoothed trend), so the calories on
            // Finish and on the sport tab are the calories that get saved.
            val weight = runCatching { coach.trendWeightKg() }.getOrNull() ?: measurementDao.latestWeightKg() ?: 75.0
            loaded.complete(Unit)
            // Read first, then update the state as it is now.
            _state.update {
                it.copy(
                    weightKg = weight,
                    lighter = lighter,
                    strength = pending?.sport?.let { sport -> sport == Sport.STRENGTH } ?: true,
                    title = pending?.title ?: "Workout",
                    sportTitle = pending?.takeIf { p -> p.sport != Sport.STRENGTH }?.title,
                    sport = pending?.sport?.takeIf { sport -> sport != Sport.STRENGTH } ?: Sport.RUNNING,
                    minutes = pending?.minutes ?: 45,
                    intensity = pending?.intensity ?: Intensity.MODERATE,
                    teen = teen,
                )
            }
            rememberPlan(pending?.exercises.orEmpty())
            addAll(pending?.exercises.orEmpty().map { it.name to it.group })
            loadPlan(autoStart = pending == null)
            refresh()
        }
    }

    private companion object {
        const val MOST_KM = 500.0
        const val KEY_STARTED_AT = "session_started_at"
        const val KEY_FIRST_SET = "session_first_set"
        const val KEY_LAST_SET = "session_last_set"
        const val KEY_FINISHED = "session_finished"
        const val KEY_DAY = "session_day"

        /** The longest strength session the log will record. */
        const val MAX_MINUTES = 180

        /** A warm up before the first set and a rest after the last. */
        const val WARM_UP_AND_REST_MIN = 8

        /** A working set and the rest after it, in minutes, for sets logged after the fact. */
        const val MIN_PER_SET = 2.5

        fun fmtKg(kg: Double): String =
            if (kg % 1.0 == 0.0) kg.toInt().toString() else ((kg * 10).roundToInt() / 10.0).toString()
    }
}
