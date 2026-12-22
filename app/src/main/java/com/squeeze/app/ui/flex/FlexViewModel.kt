package com.squeeze.app.ui.flex

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.FlexPerson
import com.squeeze.app.data.FlexStore
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.FlexArea
import com.squeeze.core.workout.FlexKind
import com.squeeze.core.workout.FlexSession
import com.squeeze.core.workout.Flexibility
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FlexUiState(
    /** The user's own sports, the one on screen among them. */
    val sports: List<Discipline> = emptyList(),
    val tight: Set<FlexArea> = emptySet(),
    val session: FlexSession? = null,
    val weekDone: Int = 0,
)

@HiltViewModel
class FlexViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val coach: CoachRepository,
) : ViewModel() {

    private val store = FlexStore(context)
    private var person = FlexPerson()
    private val _state = MutableStateFlow(FlexUiState(tight = store.tight, weekDone = store.thisWeek()))
    val state: StateFlow<FlexUiState> = _state.asStateFlow()

    /** Opens on [sport] when the user came from one of its days, else on today's sport. */
    fun open(sport: Discipline?, kind: FlexKind?) {
        if (_state.value.session != null) return
        viewModelScope.launch {
            person = runCatching { coach.flexPerson() }.getOrDefault(FlexPerson())
            val mine = person.sports.sortedBy { it.ordinal }.ifEmpty { listOf(Discipline.GYM) }
            val first = sport ?: person.today ?: mine[store.turn.mod(mine.size)]
            _state.update { it.copy(sports = (mine + first).distinct()) }
            build(first, kind ?: Flexibility.suggest(person.today != null, person.trained))
        }
    }

    fun setSport(sport: Discipline) = _state.value.session?.let { build(sport, it.kind) } ?: Unit

    fun setKind(kind: FlexKind) = _state.value.session?.let { build(it.discipline, kind) } ?: Unit

    fun toggleTight(area: FlexArea) {
        val now = _state.value.tight.let { if (area in it) it - area else it + area }
        store.tight = now
        _state.update { it.copy(tight = now) }
        _state.value.session?.let { build(it.discipline, it.kind) }
    }

    fun finished() {
        store.markDone()
        _state.update { it.copy(weekDone = store.thisWeek()) }
    }

    private fun build(sport: Discipline, kind: FlexKind) = _state.update {
        it.copy(session = Flexibility.session(sport, kind, person.trainingAge, person.teen, person.ageYears, it.tight, store.turn))
    }
}
