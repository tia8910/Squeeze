package com.squeeze.app.ui.support

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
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
import com.squeeze.app.BuildConfig
import com.squeeze.app.billing.EntitlementState
import com.squeeze.app.data.CrashNote
import com.squeeze.app.data.SupportStore
import com.squeeze.app.i18n.Translator
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Chevron
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.support.HelpArticle
import com.squeeze.core.support.HelpTopic
import com.squeeze.core.support.RequestState
import com.squeeze.core.support.SupportDesk
import com.squeeze.core.support.SupportLetter
import com.squeeze.core.support.SupportRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import javax.inject.Inject

/** Where users write for help. */
internal const val SUPPORT_EMAIL = "contact@squeeze.fit"

enum class TurnState { ASKED, SOLVED, RAISE, RAISED }

/**
 * One problem and how far it got.
 *
 * @param typed what the user wrote, or null when they tapped a listed problem
 * @param request the number of the request it became
 */
data class SupportTurn(
    val typed: String?,
    val article: HelpArticle?,
    val others: List<HelpArticle> = emptyList(),
    val state: TurnState = TurnState.ASKED,
    val request: String? = null,
)

data class SupportUiState(val turns: List<SupportTurn> = emptyList(), val requests: List<SupportRequest> = emptyList())

/**
 * Help with the app for Pro members. The answers are written in the app and found on the phone.
 * A problem they do not solve becomes a message in the user's own mail app, which they read and
 * send themselves: the app sends nothing.
 */
@HiltViewModel
class SupportViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {

    private val _state = MutableStateFlow(SupportUiState(requests = SupportStore.load(context)))
    val state: StateFlow<SupportUiState> = _state.asStateFlow()

    fun ask(text: String): Boolean {
        val q = text.trim().take(SupportLetter.MAX_NOTE)
        if (q.isEmpty()) return false
        val reply = SupportDesk.reply(q)
        // Nothing fits and nothing is near: the way to the team is open at once.
        add(SupportTurn(q, reply.best, reply.others, if (reply.best == null && reply.others.isEmpty()) TurnState.RAISE else TurnState.ASKED))
        return true
    }

    fun open(article: HelpArticle, typed: String? = null) = add(SupportTurn(typed, article))

    private fun add(turn: SupportTurn) = _state.update { it.copy(turns = (it.turns + turn).takeLast(MAX_KEPT)) }

    fun mark(index: Int, state: TurnState) = change(index) { it.copy(state = state) }

    private fun change(index: Int, with: (SupportTurn) -> SupportTurn) =
        _state.update { s -> s.copy(turns = s.turns.mapIndexed { i, t -> if (i == index) with(t) else t }) }

    /** Turns a problem into a numbered request, ready for the mail app. */
    fun raise(index: Int, note: String, details: List<String>): SupportRequest? {
        val turn = _state.value.turns.getOrNull(index) ?: return null
        val number = SupportLetter.number(System.currentTimeMillis())
        val title = turn.article?.question ?: (turn.typed ?: note).lineSequence().first().trim().take(60)
        val request = SupportRequest(number, title, SupportLetter.body(number, turn.typed, turn.article, note, details), LocalDate.now().toEpochDay())
        change(index) { it.copy(state = TurnState.RAISED, request = number) }
        keep(request)
        return request
    }

    fun move(request: SupportRequest, to: RequestState) = keep(request.copy(state = to))

    private fun keep(request: SupportRequest) {
        val all = SupportStore.save(context, request)
        _state.update { it.copy(requests = all) }
    }

    private companion object {
        const val MAX_KEPT = 30
    }
}

/** The facts that help the team find a fault. Nothing about the body, the log or the photos. */
private fun phoneDetails(context: Context, pro: EntitlementState): List<String> = buildList {
    add("""App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})""")
    add("""Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}""")
    add("""Language: ${if (Translator.arabic) "ar" else "en"}""")
    add("""Plan: ${pro.basePlan ?: pro.plan ?: "pro"}${pro.trialDaysLeft?.let { """ (trial)""" }.orEmpty()}""")
    // The first lines name the fault; the rest would make the mail too long to open.
    CrashNote.read(context)?.let { add("\n" + it.take(900)) }
}

/** Opens the mail app with the message written. When there is none, the message is copied instead. */
private fun openMail(context: Context, request: SupportRequest): Boolean {
    val uri = Uri.parse("""mailto:$SUPPORT_EMAIL?subject=${Uri.encode(request.subject)}&body=${Uri.encode(request.body)}""")
    return try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, uri))
        true
    } catch (e: ActivityNotFoundException) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("request", request.subject + "\n\n" + request.body))
        false
    }
}

@Composable
fun SupportScreen(pro: EntitlementState, onLink: (String) -> Unit, viewModel: SupportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf(HelpTopic.BILLING) }
    // Set when no mail app could open: the message was copied.
    var copied by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(state.turns.size) { if (state.turns.isNotEmpty()) list.animateScrollToItem(state.turns.size) }
    val send = { if (viewModel.ask(text)) text = "" }
    val mail = { r: SupportRequest -> copied = !openMail(context, r) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "intro") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PremiumIcon(LineIcons.Shield, size = 42.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("How can we help?", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            Text("Quick fixes here. If one does not work, send it to our team.", color = Ink.sub, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (state.turns.isEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HelpTopic.entries.forEach { t -> Chip(t.label, selected = t == topic) { topic = t } }
                        }
                        SupportDesk.of(topic).forEach { a -> Listed(a.question) { viewModel.open(a) } }
                        if (state.requests.isNotEmpty()) {
                            Text("Your requests", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                            state.requests.forEach { r ->
                                RequestCard(r, copied, onMail = { mail(r) }, onMove = { viewModel.move(r, it) })
                            }
                        }
                    }
                }
            }
            itemsIndexed(state.turns) { i, turn ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Said(turn.typed, turn.article?.question)
                    when {
                        turn.article != null -> Answer(
                            turn.article, turn.state, newest = i == state.turns.lastIndex,
                            onLink = { open -> if (open == SupportDesk.PLAY_SUBSCRIPTIONS) com.squeeze.app.ui.pro.openSubscriptions(context) else onLink(open) },
                            onSolved = { viewModel.mark(i, TurnState.SOLVED) },
                            onNot = { viewModel.mark(i, TurnState.RAISE) },
                        )
                        turn.others.isNotEmpty() -> Panel(live = i == state.turns.lastIndex) {
                            Text("Is it one of these?", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        }
                        else -> Panel(live = i == state.turns.lastIndex) {
                            Text("I don't have a fix for that", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            Text("Our team can look at it. Your words are already in the message.", color = Ink.sub, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    if (turn.state == TurnState.ASKED && turn.others.isNotEmpty()) {
                        turn.others.forEach { o -> Listed(o.question) { viewModel.open(o, turn.typed) } }
                        if (turn.article == null) Listed("None of these. Send it to our team") { viewModel.mark(i, TurnState.RAISE) }
                    }
                    if (turn.state == TurnState.RAISE) {
                        RaiseCard(needsWords = turn.typed == null, details = phoneDetails(context, pro)) { note, details ->
                            viewModel.raise(i, note, details)?.let(mail)
                        }
                    }
                    if (turn.state == TurnState.RAISED) {
                        state.requests.firstOrNull { it.number == turn.request }?.let { r ->
                            RequestCard(r, copied, onMail = { mail(r) }, onMove = { viewModel.move(r, it) })
                        }
                    }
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
                placeholder = { Text("Describe the problem") },
                maxLines = 4,
                shape = SqueezeShape.Tile,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f),
            )
            val ready = text.isNotBlank()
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

/** What the user said: their own words as typed, or the listed problem in the app's language. */
@Composable
private fun Said(typed: String?, listed: String?) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        androidx.compose.material3.Text(
            typed ?: tr(listed.orEmpty()),
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.widthIn(max = 300.dp).clip(SqueezeShape.Panel).background(Brand.Blue).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Answer(a: HelpArticle, state: TurnState, newest: Boolean, onLink: (String) -> Unit, onSolved: () -> Unit, onNot: () -> Unit) {
    Panel(live = newest) {
        Text(a.question, color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            a.steps.forEachIndexed { i, step ->
                Row {
                    Text("${i + 1}", color = Ink.accent, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.widthIn(min = 22.dp))
                    Text(step, color = Ink.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
        a.link?.let { link -> Solid(link.label, Modifier.padding(top = 14.dp)) { onLink(link.open) } }
        if (!a.raise) return@Panel
        when (state) {
            TurnState.ASKED -> {
                Text("Did this solve it?", color = Ink.sub, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Solved", selected = false, onClick = onSolved)
                    Chip("Not solved", selected = false, onClick = onNot)
                }
            }
            TurnState.SOLVED -> Text("Glad it works. Back to training.", color = Ink.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            else -> Unit
        }
    }
}

/** The message to the team before it is written: what happened, and whether the phone's details go with it. */
@Composable
private fun RaiseCard(needsWords: Boolean, details: List<String>, onRaise: (String, List<String>) -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    var with by rememberSaveable { mutableStateOf(true) }
    Panel {
        Text("Send it to our team", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text("It opens in your mail app, so you can read it before it goes.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(SupportLetter.MAX_NOTE) },
            placeholder = { Text(if (needsWords) "What happened?" else "Anything to add? (optional)") },
            minLines = 2,
            maxLines = 6,
            shape = SqueezeShape.Tile,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(value = with, role = Role.Switch) { with = it }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Add phone details", color = Ink.text, style = MaterialTheme.typography.titleSmall)
                Text("App version, phone, plan and the last error. No photos or body data.", color = Ink.sub, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = with, onCheckedChange = null)
        }
        Solid("Write to support", Modifier.padding(top = 10.dp), enabled = !needsWords || note.isNotBlank()) { onRaise(note, if (with) details else emptyList()) }
    }
}

@Composable
private fun RequestCard(r: SupportRequest, copied: Boolean, onMail: () -> Unit, onMove: (RequestState) -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Text(r.number, color = Ink.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text(r.state.label, color = Ink.sub, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        // A listed problem reads in the app's language; the user's own words stay as typed.
        androidx.compose.material3.Text(tr(r.title), color = Ink.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        when (r.state) {
            RequestState.READY -> {
                Text(
                    if (copied) "No mail app opened. Your message is copied: paste it in an email to this address." else "Press Send in your mail app to finish.",
                    color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp),
                )
                if (copied) androidx.compose.material3.Text(SUPPORT_EMAIL, color = Ink.accent, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("I sent it", selected = false) { onMove(RequestState.SENT) }
                    Chip("Open the email", selected = false, onClick = onMail)
                }
            }
            RequestState.SENT -> {
                Text("We answer by email. Keep the number for follow up.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Solved", selected = false) { onMove(RequestState.SOLVED) }
                    Chip("Write again", selected = false, onClick = onMail)
                }
            }
            RequestState.SOLVED -> Unit
        }
    }
}

@Composable
private fun Panel(live: Boolean = false, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(MaterialTheme.colorScheme.surface).border(1.dp, Ink.line, SqueezeShape.Card)
            .then(if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier)
            .padding(16.dp),
        content = content,
    )
}

/** A listed problem, a tap away from its answer. */
@Composable
private fun Listed(question: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(MaterialTheme.colorScheme.surface).border(1.dp, Ink.line, SqueezeShape.Panel)
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(question, color = Ink.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Chevron(Ink.accent)
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.White else Ink.accent,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(SqueezeShape.Pill).background(if (selected) Brand.Blue else Ink.chip)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

@Composable
private fun Solid(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
        modifier = modifier.clip(SqueezeShape.Pill).background(if (enabled) Brand.Blue else Brand.Blue.copy(alpha = 0.45f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
    )
}
