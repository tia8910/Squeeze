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
class InsightsViewModel @Inject constructor(private val coach: CoachRepository) : ViewModel() {

    private val _log = MutableStateFlow<InsightLog?>(null)
    val log: StateFlow<InsightLog?> = _log.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _log.value = runCatching { coach.insightLog() }.getOrNull() }
    }
}
