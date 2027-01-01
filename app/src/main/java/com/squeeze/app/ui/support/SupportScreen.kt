package com.squeeze.app.ui.support

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.BuildConfig
import com.squeeze.app.billing.EntitlementState
import com.squeeze.app.data.ChatGone
import com.squeeze.app.data.ChatNews
import com.squeeze.app.data.CrashNote
import com.squeeze.app.data.SupportApi
import com.squeeze.app.data.SupportInbox
import com.squeeze.app.data.SupportStore
import com.squeeze.app.i18n.Translator
import com.squeeze.app.i18n.tr
import com.squeeze.app.notify.Reminders
import com.squeeze.app.ui.components.Chevron
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.support.ChatMessage
import com.squeeze.core.support.HelpArticle
import com.squeeze.core.support.HelpTopic
import com.squeeze.core.support.RequestState
import com.squeeze.core.support.SupportDesk
import com.squeeze.core.support.SupportLetter
import com.squeeze.core.support.SupportRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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

/**
 * @param live the number of the chat with the team on screen, or null for the help itself
 * @param messages what was said in that chat
 * @param sending a message or a new chat is on its way
 * @param failed the last thing sent did not arrive
 */
data class SupportUiState(
    val turns: List<SupportTurn> = emptyList(),
    val requests: List<SupportRequest> = emptyList(),
    val live: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val sending: Boolean = false,
    val failed: Boolean = false,
) {
    val open: SupportRequest? get() = requests.firstOrNull { it.number == live }
}

/**
 * Help with the app for Pro members. The answers are written in the app and found on the phone.
 * A problem they do not solve can be sent to the team, who answer in a chat on this screen.
 * Nothing goes to them before the user starts that chat.
 */
@HiltViewModel
class SupportViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {

    private val _state = MutableStateFlow(SupportUiState())
    val state: StateFlow<SupportUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            SupportStore.all(context).collect { all -> _state.update { it.copy(requests = all.orEmpty()) } }
        }
        // A reply waits: open on it.
        SupportStore.load(context).firstOrNull { it.news }?.let { enter(it.number) }
    }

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

    /** Sends a problem to the team and opens the chat with them. */
    fun raise(index: Int, note: String, phone: List<String>) {
        val turn = _state.value.turns.getOrNull(index) ?: return
        if (turn.state != TurnState.RAISE) return
        val number = SupportLetter.number(System.currentTimeMillis())
        val words = SupportLetter.words(turn.typed, note)
        if (words.isEmpty()) return
        val title = turn.article?.question ?: words.lineSequence().first().take(60)
        SupportStore.add(context, SupportRequest(number, title, words, SupportLetter.details(turn.article, phone), LocalDate.now().toEpochDay()))
        change(index) { it.copy(state = TurnState.RAISED, request = number) }
        enter(number)
        deliver()
    }

    fun enter(number: String) = _state.update { it.copy(live = number, messages = emptyList(), failed = false) }

    fun leave() = _state.update { it.copy(live = null, messages = emptyList(), failed = false) }

    /** Opens the chat on the server. The problem is already kept on the phone, so it can be tried again. */
    fun deliver() {
        val request = _state.value.open ?: SupportStore.load(context).firstOrNull { it.number == _state.value.live } ?: return
        if (request.chat != null) return
        sending {
            val chat = SupportApi.start(request, Translator.arabic)
            SupportStore.change(context, request.number) { it.copy(chat = chat, state = RequestState.SENT) }
            SupportInbox.watch(context)
            // The chat exists from here on: a failed first read is not a failed send.
            runCatching { refresh() }
        }
    }

    fun say(text: String, onSent: () -> Unit) {
        val request = _state.value.open ?: return
        val chat = request.chat ?: return
        val words = text.trim().take(SupportLetter.MAX_TEXT)
        if (words.isEmpty()) return
        sending {
            show(request.number, SupportApi.say(chat, words, newest()))
            SupportInbox.watch(context)
            onSent()
        }
    }

    fun solve() {
        val request = _state.value.open ?: return
        val chat = request.chat ?: return
        sending {
            SupportApi.solved(chat, true)
            SupportStore.change(context, request.number) { it.copy(state = RequestState.SOLVED) }
        }
    }

    /** Deletes the chat on the server and here. One that was not sent is only here. */
    fun delete() {
        val request = _state.value.open ?: return
        sending {
            try {
                request.chat?.let { SupportApi.delete(it) }
            } catch (_: ChatGone) {
                // Gone already.
            }
            SupportStore.change(context, request.number) { null }
            leave()
        }
    }

    /** Follows the chat [number] until it leaves the screen: often just after a message, then less. */
    suspend fun follow(number: String) {
        SupportInbox.dismiss(context)
        while (_state.value.live == number) {
            try {
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No connection: what is on screen stays, and the next turn tries again.
            }
            val last = _state.value.messages.lastOrNull()?.atMs ?: 0
            delay(if (System.currentTimeMillis() - last < LIVELY_MS) 4_000 else 15_000)
        }
    }

    private suspend fun refresh() {
        val request = _state.value.live?.let { n -> SupportStore.load(context).firstOrNull { it.number == n } } ?: return
        val chat = request.chat ?: return
        try {
            show(request.number, SupportApi.read(chat, newest()))
        } catch (e: ChatGone) {
            SupportStore.change(context, request.number) { it.copy(chat = null, state = RequestState.SOLVED, news = false) }
        }
    }

    private fun newest(): Long = _state.value.messages.lastOrNull()?.n ?: 0

    private fun show(number: String, got: ChatNews) {
        if (_state.value.live != number) return
        _state.update { s -> s.copy(messages = (s.messages + got.messages).distinctBy { it.n }.sortedBy { it.n }) }
        SupportStore.change(context, number) { it.read(got.messages, got.solved) }
    }

    private fun sending(what: suspend () -> Unit) {
        if (_state.value.sending) return
        _state.update { it.copy(sending = true, failed = false) }
        viewModelScope.launch {
            val failed = try {
                what()
                false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            }
            _state.update { it.copy(sending = false, failed = failed) }
        }
    }

    private companion object {
        const val MAX_KEPT = 30
        const val LIVELY_MS = 10 * 60_000L
    }
}

/** The facts that help the team find a fault. Nothing about the body, the log or the photos. */
private fun phoneDetails(context: Context, pro: EntitlementState): List<String> = buildList {
    add("""App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})""")
    add("""Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}""")
    add("""Language: ${if (Translator.arabic) "ar" else "en"}""")
    add("""Plan: ${pro.basePlan ?: pro.plan ?: "pro"}${pro.trialDaysLeft?.let { """ (trial)""" }.orEmpty()}""")
    // The first lines name the fault; the rest would make the message too long.
    CrashNote.read(context)?.let { add("\n" + it.take(900)) }
}

/** For when the chat cannot be reached: the mail app with the message written, or the message copied when there is none. */
private fun openMail(context: Context, request: SupportRequest): Boolean {
    val uri = Uri.parse("""mailto:$SUPPORT_EMAIL?subject=${Uri.encode(request.subject)}&body=${Uri.encode(request.mail)}""")
    return try {
        context.startActivity(Intent(Intent.ACTION_SENDTO, uri))
        true
    } catch (e: ActivityNotFoundException) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("request", request.subject + "\n\n" + request.mail))
        false
    }
}

@Composable
fun SupportScreen(pro: EntitlementState, onLink: (String) -> Unit, viewModel: SupportViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val live = state.open
    if (live != null) return LiveChat(live, state, viewModel)
    var text by rememberSaveable { mutableStateOf("") }
    var topic by rememberSaveable { mutableStateOf(HelpTopic.BILLING) }
    val list = rememberLazyListState()
    LaunchedEffect(state.turns.size) { if (state.turns.isNotEmpty()) list.animateScrollToItem(state.turns.size) }
    val send = { if (viewModel.ask(text)) text = "" }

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
                            Text("Quick fixes here. If one does not work, our team joins the chat.", color = Ink.sub, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (state.turns.isEmpty()) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HelpTopic.entries.forEach { t -> Chip(t.label, selected = t == topic) { topic = t } }
                        }
                        SupportDesk.of(topic).forEach { a -> Listed(a.question) { viewModel.open(a) } }
                        if (state.requests.isNotEmpty()) {
                            Text("Your chats with our team", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                            state.requests.forEach { r -> RequestCard(r) { viewModel.enter(r.number) } }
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
                        if (turn.article == null) Listed("None of these. Ask our team") { viewModel.mark(i, TurnState.RAISE) }
                    }
                    if (turn.state == TurnState.RAISE) {
                        RaiseCard(needsWords = turn.typed == null, details = phoneDetails(context, pro)) { note, details ->
                            viewModel.raise(i, note, details)
                        }
                    }
                    if (turn.state == TurnState.RAISED) {
                        state.requests.firstOrNull { it.number == turn.request }?.let { r ->
                            RequestCard(r) { viewModel.enter(r.number) }
                        }
                    }
                }
            }
        }
        Composer(text, { text = it }, "Describe the problem", "Ask", enabled = true) { send() }
    }
}

/** The field at the foot of the screen, for the help and for the chat with the team. */
@Composable
private fun Composer(text: String, onText: (String) -> Unit, hint: String, action: String, enabled: Boolean, onSend: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { onText(it.take(SupportLetter.MAX_TEXT)) },
            placeholder = { Text(hint) },
            maxLines = 4,
            shape = SqueezeShape.Tile,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (enabled) onSend() }),
            modifier = Modifier.weight(1f),
        )
        val ready = enabled && text.isNotBlank()
        Text(
            action,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(start = 8.dp).clip(SqueezeShape.Tile)
                .background(if (ready) Brand.Blue else Brand.Blue.copy(alpha = 0.45f))
                .clickable(enabled = ready, role = Role.Button, onClick = onSend)
                .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 16.dp),
        )
    }
}

/** The chat with the team about one problem. */
@Composable
private fun LiveChat(r: SupportRequest, state: SupportUiState, viewModel: SupportViewModel) {
    val context = LocalContext.current
    var draft by rememberSaveable(r.number) { mutableStateOf("") }
    // Set when no mail app could open: the message was copied.
    var copied by rememberSaveable(r.number) { mutableStateOf(false) }
    var sure by rememberSaveable(r.number) { mutableStateOf(false) }
    val list = rememberLazyListState()
    val owner = LocalLifecycleOwner.current
    BackHandler { viewModel.leave() }
    LaunchedEffect(r.number, owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.follow(r.number) } }
    // The newest message at the foot, under the card and its notes.
    LaunchedEffect(state.messages.size) { if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.size) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "about") {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Text(r.number, color = Ink.accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        Text(r.state.label, color = Ink.sub, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    androidx.compose.material3.Text(tr(r.title), color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
                    when {
                        r.chat != null && r.state == RequestState.SENT -> {
                            val told = Reminders.canPost(context)
                            Text(
                                if (told) "Our team answers here. You can close the app: a notification tells you when they do." else "Our team answers here. Notifications are off, so come back to see the reply.",
                                color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
                            )
                            if (!told) Chip("Turn on notifications", selected = false, modifier = Modifier.padding(top = 10.dp)) { openNotificationSettings(context) }
                        }
                        r.chat != null -> Text("Glad it works. Write here if it comes back.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                        r.state == RequestState.SOLVED -> Text("This chat has ended and its messages were deleted.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                        else -> Unit
                    }
                    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (r.chat != null && r.state == RequestState.SENT) Chip("Solved", selected = false) { viewModel.solve() }
                        Chip("Back to help", selected = false) { viewModel.leave() }
                        if (!sure) Chip("Delete chat", selected = false) { sure = true }
                    }
                    if (sure) {
                        Text("This deletes the chat for you and for our team.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("Yes, delete it", selected = true) { viewModel.delete() }
                            Chip("Keep it", selected = false) { sure = false }
                        }
                    }
                }
            }
            if (r.chat == null && r.state == RequestState.READY) {
                item(key = "first") { Bubble(r.text, team = false, atMs = null) }
                item(key = "unsent") {
                    Panel(live = true) {
                        if (state.sending) {
                            Text("Sending to our team", color = Ink.sub, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Text("It did not reach our team", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            Text("Your message is kept here. Check your connection and try again.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Chip("Try again", selected = true) { viewModel.deliver() }
                                Chip("Email it instead", selected = false) { copied = !openMail(context, r) }
                            }
                            if (copied) {
                                Text("No mail app opened. Your message is copied: paste it in an email to this address.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                                androidx.compose.material3.Text(SUPPORT_EMAIL, color = Ink.accent, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            }
            items(state.messages, key = { it.n }) { m ->
                Bubble(m.text, m.team, m.atMs, Modifier.then(if (m.team && m.n == state.messages.last().n) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier))
            }
        }
        if (r.chat != null) {
            if (state.failed) {
                Text("It did not go through. Check your connection and try again.", color = Ink.text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
            Composer(draft, { draft = it }, "Write to our team", "Send", enabled = !state.sending) { viewModel.say(draft) { draft = "" } }
        }
    }
}

private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
}

/** One message, shown as it was written. */
@Composable
private fun Bubble(text: String, team: Boolean, atMs: Long?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = if (team) Alignment.CenterStart else Alignment.CenterEnd) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(SqueezeShape.Panel)
                .background(if (team) MaterialTheme.colorScheme.surface else Brand.Blue)
                .then(if (team) Modifier.border(1.dp, Ink.line, SqueezeShape.Panel) else Modifier)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (team) Text("Squeeze Fit team", color = Ink.accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            androidx.compose.material3.Text(text, color = if (team) Ink.text else Color.White, style = MaterialTheme.typography.bodyLarge)
            if (atMs != null) {
                androidx.compose.material3.Text(clock(atMs), color = if (team) Ink.sub else Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/** The time today, with the date before that. */
private fun clock(atMs: Long): String {
    val at = Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault())
    return at.format(DateTimeFormatter.ofPattern(if (at.toLocalDate() == LocalDate.now()) "HH:mm" else "d MMM HH:mm", Translator.formatLocale()))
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
        Text("Talk to our team", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text("Your message goes to the Squeeze Fit team, and they answer in this chat.", color = Ink.sub, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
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
        Solid("Start the chat", Modifier.padding(top = 10.dp), enabled = !needsWords || note.isNotBlank()) { onRaise(note, if (with) details else emptyList()) }
    }
}

/** A problem sent to the team, a tap away from its chat. */
@Composable
private fun RequestCard(r: SupportRequest, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(MaterialTheme.colorScheme.surface).border(1.dp, if (r.news) Ink.accent else Ink.line, SqueezeShape.Panel)
            .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            // A listed problem reads in the app's language; the user's own words stay as typed.
            androidx.compose.material3.Text(tr(r.title), color = Ink.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(if (r.news) "New reply" else r.state.label, color = if (r.news) Ink.accent else Ink.sub, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
        Chevron(Ink.accent)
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
private fun Chip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.White else Ink.accent,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = modifier.clip(SqueezeShape.Pill).background(if (selected) Brand.Blue else Ink.chip)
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
