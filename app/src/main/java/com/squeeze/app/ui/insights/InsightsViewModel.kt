package com.squeeze.app.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.InsightLog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Reads the log for Insights; the reading itself is in core. */
@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val coach: CoachRepository,
    private val history: com.squeeze.app.data.MuscleHistory,
) : ViewModel() {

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
            _progress.value = runCatching { history.progress() }.getOrNull()
        }
    }
}
