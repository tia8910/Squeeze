package com.squeeze.app.ui.ask

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.OrbitLoader
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.composition.now
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.brain.BrainAction
import com.squeeze.core.brain.BrainFacts
import com.squeeze.core.brain.CoachAnswer
import com.squeeze.core.brain.CoachBrain
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One question and what the coach said. */
data class Asked(val question: String, val answer: CoachAnswer)

data class AskUiState(
    val loading: Boolean = true,
    val asked: List<Asked> = emptyList(),
    val suggestions: List<String> = emptyList(),
)

/**
 * Answers questions from the user's own log, on the phone. Questions are kept only while the
 * screen is open: nothing is stored and nothing is sent.
 */
@HiltViewModel
class AskCoachViewModel @Inject constructor(
    private val coach: CoachRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _state = MutableStateFlow(AskUiState())
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    private var facts: BrainFacts? = null

    /** Reads the log again, so an answer after a workout or a meal knows about it. */
    fun refresh() {
        viewModelScope.launch {
            facts = runCatching { coach.dashboard().facts }.getOrNull() ?: facts
            _state.update { it.copy(loading = false, suggestions = notAsked(it.asked)) }
        }
    }

    fun ask(question: String): Boolean {
        val q = question.trim().take(MAX_QUESTION)
        val f = facts?.now(context) ?: return false
        if (q.isEmpty()) return false
        _state.update { s ->
            val asked = (s.asked + Asked(q, CoachBrain.answer(q, f))).takeLast(MAX_KEPT)
            s.copy(asked = asked, suggestions = notAsked(asked))
        }
        return true
    }

    /** The suggestions not asked yet. */
    private fun notAsked(asked: List<Asked>): List<String> {
        val done = asked.map { it.question }.toSet()
        return facts?.now(context)?.let { CoachBrain.suggestions(it) }.orEmpty().filter { it !in done }
    }

    private companion object {
        const val MAX_QUESTION = 160
        const val MAX_KEPT = 30
    }
}

/** Ask your coach: questions typed or picked, answered from the log with the numbers behind them. */
@Composable
fun AskCoachScreen(onAction: (BrainAction) -> Unit, viewModel: AskCoachViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    // A question that came with a link is asked once the log has been read.
    LaunchedEffect(state.loading, com.squeeze.app.data.LinkInbox.question) {
        if (!state.loading) {
            com.squeeze.app.data.LinkInbox.question?.let {
                com.squeeze.app.data.LinkInbox.question = null
                viewModel.ask(it)
            }
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(state.asked.size) { if (state.asked.isNotEmpty()) list.animateScrollToItem(state.asked.size) }
    val send = {
        // The words stay in the box until they are asked: a Send while the log is still read loses nothing.
        if (viewModel.ask(text)) text = ""
    }

    Column(Modifier.fillMaxSize()) {
        if (state.loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { OrbitLoader() }
        } else {
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "intro") { Intro() }
                itemsIndexed(state.asked) { i, a ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Question(a.question)
                        Answer(a.answer, newest = i == state.asked.lastIndex, onAction = onAction)
                    }
                }
            }
        }

        if (state.suggestions.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.suggestions.forEach { q ->
                    Text(
                        q,
                        color = Ink.accent,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(SqueezeShape.Pill).background(Ink.chip)
                            .clickable(role = Role.Button) { viewModel.ask(q) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Ask about training, food or your goal") },
                singleLine = true,
                shape = SqueezeShape.Tile,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f),
            )
            val ready = text.isNotBlank() && !state.loading
            Text(
                "Ask",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(start = 8.dp).clip(SqueezeShape.Tile)
                    .background(if (ready) Brand.Blue else Brand.Blue.copy(alpha = 0.45f))
                    .clickable(enabled = ready, role = Role.Button) { send() }
                    .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun Intro() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PremiumIcon(LineIcons.Bulb, size = 42.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text("Answers from your own log", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text("Worked out on this phone. Your questions stay here.", color = Ink.sub, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Question(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        // The user's own words: shown as typed.
        androidx.compose.material3.Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.widthIn(max = 300.dp).clip(SqueezeShape.Panel).background(Brand.Blue).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Answer(a: CoachAnswer, newest: Boolean, onAction: (BrainAction) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Ink.line, SqueezeShape.Card)
            // The newest answer is read out as it arrives.
            .then(if (newest) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            .padding(16.dp),
    ) {
        Text(a.title, color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(a.detail, color = Ink.sub, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (a.reasons.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(SqueezeShape.Tile).background(Ink.chip).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                a.reasons.forEach { Text(it, color = Ink.text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
            }
        }
        a.action?.let { action ->
            Text(
                action.label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 12.dp).clip(SqueezeShape.Pill).background(Brand.Blue)
                    .clickable(role = Role.Button) { onAction(action) }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
            )
        }
    }
}
