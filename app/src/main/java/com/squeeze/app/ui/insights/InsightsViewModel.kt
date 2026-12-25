package com.squeeze.app.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.InsightLog
import com.squeeze.core.insights.CauseKind
import com.squeeze.core.insights.Sleep
import com.squeeze.core.insights.Trial
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Reads the log for Insights; the reading itself is in core. */
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val coach: CoachRepository,
    private val history: com.squeeze.app.data.MuscleHistory,
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
) : ViewModel() {
    private val habits = com.squeeze.app.data.HabitStore(context)

    private val _trial = MutableStateFlow(habits.trial)
    val trial: StateFlow<Trial?> = _trial.asStateFlow()

    /** What a trial showed to work and the user kept. */
    private val _kept = MutableStateFlow(habits.kept)
    val kept: StateFlow<Set<CauseKind>> = _kept.asStateFlow()

    /** What the goal's date rests on; null without a goal, and for teens. */
    private val _whatIf = MutableStateFlow<com.squeeze.core.brain.WhatIfBase?>(null)
    val whatIf: StateFlow<com.squeeze.core.brain.WhatIfBase?> = _whatIf.asStateFlow()

    fun slept(sleep: Sleep) {
        habits.answer(sleep)
        _log.update { it?.copy(sleepByDay = habits.sleep()) }
    }

    fun startTrial(kind: CauseKind) = setTrial(Trial(kind, LocalDate.now().toEpochDay()))

    fun endTrial() = setTrial(null)

    fun keepTrial() {
        habits.trial?.let { habits.kept = habits.kept + it.kind }
        _kept.value = habits.kept
        endTrial()
    }

    private fun setTrial(trial: Trial?) {
        habits.trial = trial
        _trial.value = trial
    }

    private val _log = MutableStateFlow<InsightLog?>(null)
    val log: StateFlow<InsightLog?> = _log.asStateFlow()

    /** Ages 13 to 17: no body fat targets, forecasts or dates on this screen. */
    private val _teen = MutableStateFlow(false)
    val teen: StateFlow<Boolean> = _teen.asStateFlow()

    /** False until the log has been read once (found or not), so the screen can wait for it. */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    /** Which muscles changed over all scans. Slower than the log the first time, so it follows it. */
    private val _progress = MutableStateFlow<com.squeeze.core.scan.ProgressReport?>(null)
    val progress: StateFlow<com.squeeze.core.scan.ProgressReport?> = _progress.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _teen.value = runCatching { coach.isTeen() }.getOrDefault(false)
            _log.value = runCatching { coach.insightLog() }.getOrNull()
            _loaded.value = true
            if (!_teen.value) _whatIf.value = runCatching { coach.dashboard().whatIf }.getOrNull()
            _progress.value = runCatching { history.progress() }.getOrNull()
        }
    }
}
