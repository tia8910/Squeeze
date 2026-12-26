package com.squeeze.app.ui.composition

import com.squeeze.app.ui.components.SqueezeShape
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.motion.attentionPulse
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.refreshSweep

private val Gold = Color(0xFFF5C55E)

/** What the home screen can open from its smart cards. */
data class HomeActions(
    val onMorning: () -> Unit = {},
    val onTrain: () -> Unit = {},
    val onFuel: () -> Unit = {},
    val onScan: () -> Unit = {},
    val onStory: () -> Unit = {},
    val onPro: () -> Unit = {},
    val onVideoCheck: () -> Unit = {},
    val onFormCoach: () -> Unit = {},
    val onCompare: () -> Unit = {},
    val onAwards: () -> Unit = {},
    val onPhysiqueCheck: () -> Unit = {},
    val onMachineScan: () -> Unit = {},
    val onStopwatch: () -> Unit = {},
    val onGames: () -> Unit = {},
    val onInsights: () -> Unit = {},
    val onProgress: () -> Unit = {},
    val onYourStory: () -> Unit = {},
    val onAskCoach: () -> Unit = {},
    val onRoad: () -> Unit = {},
    val onComeback: () -> Unit = {},
    /** One of the quick shortcuts under the hero. */
    val onShortcut: (com.squeeze.core.brain.Shortcut) -> Unit = {},
    /** The signed in account icon on the home: opens the You tab. */
    val onAccount: () -> Unit = {},
)

/** How the user feels this morning, asked once a day. Train reads it to lighten the session. */
enum class Readiness(val label: String) { GREAT("Great"), OKAY("Okay"), TIRED("Tired or sore") }

object ReadinessStore {
    private fun prefs(context: Context) = context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE)

    /** Counts answers, so the home's call follows a tap on the morning question at once. */
    private val answers = androidx.compose.runtime.mutableIntStateOf(0)

    /** Today's answer, or null when not asked yet today. */
    fun today(context: Context): Readiness? {
        answers.intValue
        val p = prefs(context)
        if (p.getLong("readiness_day", -1) != LocalDate.now().toEpochDay()) return null
        return runCatching { Readiness.valueOf(p.getString("readiness", null)!!) }.getOrNull()
    }

    fun save(context: Context, r: Readiness) {
        prefs(context).edit().putLong("readiness_day", LocalDate.now().toEpochDay()).putString("readiness", r.name).apply()
        answers.intValue++
    }

    /** True when today's session should be lighter. */
    fun lighter(context: Context): Boolean = today(context) == Readiness.TIRED
}

/**
 * The one thing worth doing now, by the time of day: the morning activation, the body
 * analysis when one is due, today's session, then the next meal.
 */
/** The one next action: what it is, a short call to act, and where it goes. */
internal data class NextPick(
    val icon: ImageVector,
    val kicker: String,
    val title: String,
    val line: String,
    /** The words on the home hero's button. */
    val cta: String,
    val action: () -> Unit,
)

/**
 * The next action by the time of day, shared by [SmartNowCard] and the home hero. A scan that
 * is due comes first: it is what every other number here is built from.
 */
internal fun nextPick(daysSinceScan: Long?, actions: HomeActions, hour: Int = LocalTime.now().hour): NextPick {
    val scanDue = daysSinceScan == null || daysSinceScan >= 7
    return when {
        daysSinceScan == null -> NextPick(LineIcons.Scan, "YOUR FIRST SCAN", "Your body fat in one minute", "One photo and your weight", "Start your first scan", actions.onScan)
        scanDue -> NextPick(LineIcons.Scan, "BODY ANALYSIS DUE", "See what changed this week", "Same spot and light, one minute", "Scan now", actions.onScan)
        hour in 5..9 -> NextPick(LineIcons.Sun, "THIS MORNING", "Morning activation", "Five coached minutes to wake your body up", "Start morning activation", actions.onMorning)
        hour in 10..19 -> NextPick(LineIcons.Train, "TODAY", "Today's session", "Your coach has it ready", "Open today's training", actions.onTrain)
        else -> NextPick(LineIcons.Fuel, "TONIGHT", "Your next meal", "Planned for your goal", "See your next meal", actions.onFuel)
    }
}

/** [facts] as they stand now: the hour, and how the user said they feel today. */
internal fun com.squeeze.core.brain.BrainFacts.now(context: Context): com.squeeze.core.brain.BrainFacts = copy(
    hour = LocalTime.now().hour,
    feel = when (ReadinessStore.today(context)) {
        Readiness.GREAT -> com.squeeze.core.brain.Feel.GREAT
        Readiness.OKAY -> com.squeeze.core.brain.Feel.OKAY
        Readiness.TIRED -> com.squeeze.core.brain.Feel.TIRED
        null -> null
    },
)

/** The coach's call as the home hero's next action. */
internal fun callPick(call: com.squeeze.core.brain.CoachCall, actions: HomeActions): NextPick = NextPick(
    icon = when (call.kind) {
        com.squeeze.core.brain.CallKind.SCAN -> LineIcons.Scan
        com.squeeze.core.brain.CallKind.TRAIN, com.squeeze.core.brain.CallKind.EASY -> LineIcons.Train
        com.squeeze.core.brain.CallKind.COMEBACK -> LineIcons.Bolt
        com.squeeze.core.brain.CallKind.PROTEIN -> LineIcons.Fuel
        com.squeeze.core.brain.CallKind.WATER -> LineIcons.Drop
        com.squeeze.core.brain.CallKind.MORNING -> LineIcons.Sun
        com.squeeze.core.brain.CallKind.REST -> LineIcons.Moon
        com.squeeze.core.brain.CallKind.DONE -> LineIcons.Check
    },
    kicker = "TODAY'S CALL",
    title = call.title,
    line = call.reasons.take(2).joinToString(" "),
    cta = if (call.kind == com.squeeze.core.brain.CallKind.WATER) "Log your water" else call.action.label,
    action = when (call.action) {
        com.squeeze.core.brain.BrainAction.SCAN -> actions.onScan
        com.squeeze.core.brain.BrainAction.TRAIN -> actions.onTrain
        com.squeeze.core.brain.BrainAction.FUEL -> actions.onFuel
        com.squeeze.core.brain.BrainAction.MORNING -> actions.onMorning
        com.squeeze.core.brain.BrainAction.INSIGHTS -> actions.onInsights
        com.squeeze.core.brain.BrainAction.COMEBACK -> actions.onComeback
    },
)

/** The way into Ask your coach, with a question that fits today. */
@Composable
internal fun AskCoachBar(facts: com.squeeze.core.brain.BrainFacts, pro: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val question = com.squeeze.core.brain.CoachTalk.starters(facts).firstOrNull() ?: return
    val ink = com.squeeze.app.ui.components.Ink
    Row(
        modifier.homeCard().pressClickable(shape = SqueezeShape.Card, onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(LineIcons.Bulb, size = 40.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Ask your coach", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = ink.text)
            Text(question, style = MaterialTheme.typography.bodySmall, color = ink.sub)
        }
        if (!pro) Text("PRO", color = ink.gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(end = 6.dp))
        com.squeeze.app.ui.components.Chevron(ink.mute)
    }
}

/** The line icon of a shortcut, the same one its place in the app wears. */
internal fun com.squeeze.core.brain.Shortcut.icon(): ImageVector = when (this) {
    com.squeeze.core.brain.Shortcut.WATER -> LineIcons.Drop
    com.squeeze.core.brain.Shortcut.LOG -> LineIcons.Notebook
    com.squeeze.core.brain.Shortcut.SCAN -> LineIcons.Scan
    com.squeeze.core.brain.Shortcut.ASK -> LineIcons.Bulb
    com.squeeze.core.brain.Shortcut.ROAD -> LineIcons.Steps
    com.squeeze.core.brain.Shortcut.FUEL -> LineIcons.Fuel
    com.squeeze.core.brain.Shortcut.STOPWATCH -> LineIcons.Clock
    com.squeeze.core.brain.Shortcut.FORM -> LineIcons.Mic
    com.squeeze.core.brain.Shortcut.INSIGHTS -> LineIcons.Insights
    com.squeeze.core.brain.Shortcut.MORNING -> LineIcons.Sun
}

/**
 * Four shortcuts under the hero, the ones this user opens most at this time of day. Water is
 * added on the spot; the rest open their screen.
 */
@Composable
internal fun QuickRow(picks: List<com.squeeze.core.brain.Shortcut>, onPick: (com.squeeze.core.brain.Shortcut) -> Unit, modifier: Modifier = Modifier) {
    if (picks.isEmpty()) return
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        picks.forEach { s ->
            Column(
                Modifier.weight(1f).homeCard()
                    .pressClickable(shape = SqueezeShape.Card, role = androidx.compose.ui.semantics.Role.Button) { onPick(s) }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PremiumIcon(s.icon(), size = 46.dp)
                Text(
                    s.short,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = com.squeeze.app.ui.components.Ink.text,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    // Two lines for all of them, so a long name neither touches the edge nor drops its card.
                    minLines = if (picks.any { it.short.length > 9 }) 2 else 1,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The way into the games, always in the same place: the shortcuts above change with habits. */
@Composable
internal fun GamesRow(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val ink = com.squeeze.app.ui.components.Ink
    Row(
        modifier.homeCard()
            .pressClickable(shape = SqueezeShape.Card, role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(com.squeeze.app.ui.training.SportIcons.Ball, size = 44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Games", color = ink.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Beat your own record between sets", color = ink.sub, style = MaterialTheme.typography.bodySmall)
        }
        com.squeeze.app.ui.components.Chevron(ink.mute)
    }
}

/** True once the next action was tapped today, so its nudge rests; and the way to mark it. */
@Composable
internal fun rememberNextActionTapped(): Pair<Boolean, () -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE) }
    val today = LocalDate.now().toEpochDay()
    var tappedToday by remember(today) { mutableStateOf(prefs.getLong("next_action_tapped_day", -1L) == today) }
    return tappedToday to {
        if (!tappedToday) {
            prefs.edit().putLong("next_action_tapped_day", today).apply()
            tappedToday = true
        }
    }
}

@Composable
internal fun SmartNowCard(daysSinceScan: Long?, actions: HomeActions) {
    val pick = nextPick(daysSinceScan, actions)
    val shape = SqueezeShape.Card
    // A gentle nudge every few seconds until the card is tapped once today.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE) }
    val today = LocalDate.now().toEpochDay()
    var tappedToday by remember(today) { mutableStateOf(prefs.getLong("next_action_tapped_day", -1L) == today) }
    Row(
        Modifier.fillMaxWidth()
            .entrance(1)
            .attentionPulse(enabled = !tappedToday, corner = SqueezeShape.CardRadius)
            .pressClickable(shape = shape) {
                if (!tappedToday) {
                    prefs.edit().putLong("next_action_tapped_day", today).apply()
                    tappedToday = true
                }
                pick.action()
            }
            // Starts deep enough that white and ice text read at AA.
            .background(Brush.linearGradient(listOf(Color(0xFF1452E0), Color(0xFF0E3FB8), Color(0xFF0B2A6B))))
            .refreshSweep()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(pick.icon, size = 46.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(pick.kicker, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
            Text(pick.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Text(pick.line, color = Color(0xFFE6EEFC), style = MaterialTheme.typography.bodySmall)
        }
        com.squeeze.app.ui.components.Chevron(Color.White)
    }
}

/** A ten-second question each morning; the answer shapes today's training. */
@Composable
internal fun RecoveryCheck() {
    val context = LocalContext.current
    var answer by remember { mutableStateOf(ReadinessStore.today(context)) }
    if (LocalTime.now().hour !in 4..13 && answer == null) return
    val dark = LocalIsDarkTheme.current
    val line = if (dark) Brand.DarkLine else Brand.Line
    Column(
        Modifier.homeCard().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIcon(LineIcons.Moon, size = 34.dp)
            Text(
                when (answer) {
                    null -> if (LocalTime.now().hour < 12) "How do you feel this morning?" else "How do you feel today?"
                    Readiness.TIRED -> "Recovery day. One set fewer, a lighter load."
                    Readiness.OKAY -> "A normal day. Train as planned."
                    Readiness.GREAT -> "Feeling strong. Good day to chase a record."
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f).padding(start = 10.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Readiness.entries.forEach { r ->
                val on = answer == r
                Text(
                    r.label,
                    color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).clip(SqueezeShape.Pill)
                        .background(if (on) Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF0757EA))) else Brush.linearGradient(listOf(line.copy(alpha = 0.5f), line.copy(alpha = 0.5f))))
                        .clickable {
                            ReadinessStore.save(context, r)
                            answer = r
                        }
                        .padding(vertical = 13.dp),
                )
            }
        }
    }
}

/** On Sunday and Monday, the way into the week's story. */
@Composable
internal fun WeeklyStoryCard(onOpen: () -> Unit) {
    val day = LocalDate.now().dayOfWeek
    if (day != DayOfWeek.SUNDAY && day != DayOfWeek.MONDAY) return
    Row(
        Modifier.fillMaxWidth()
            .pressClickable(shape = SqueezeShape.Card, onClick = onOpen)
            .background(Brush.linearGradient(listOf(Color(0xFF0E3FB8), Color(0xFF081C45))))
            .border(1.dp, Color(0xFF36A0FF).copy(alpha = 0.6f), SqueezeShape.Card)
            .refreshSweep()
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(LineIcons.Calendar, size = 42.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("YOUR WEEK", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
            Text("Your week in five cards", color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
        }
        com.squeeze.app.ui.components.Chevron(Color.White)
    }
}

/**
 * For someone whose Pro ended: what they achieved with it and the way back. Shown until they
 * subscribe again or close it.
 */
@Composable
internal fun WinBackCard(change: Double?, onPro: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE) }
    var hidden by remember { mutableStateOf(prefs.getBoolean("winback_hidden", false)) }
    if (hidden) return
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(Brush.linearGradient(listOf(Color(0xFF1768FF), Color(0xFF081C45))))
            .border(1.dp, Gold.copy(alpha = 0.6f), SqueezeShape.Card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIcon(LineIcons.Crown, size = 34.dp, gold = true)
            // A paler gold: the brand gold is under 4:1 on the bright blue end of this card.
            Text("WELCOME BACK", color = Color(0xFFFFE3A3), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f).padding(start = 10.dp))
            com.squeeze.app.ui.components.Mark(
                com.squeeze.app.ui.components.Marks.Close,
                tint = Color(0xFFC9D6F0),
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClickLabel = com.squeeze.app.i18n.tr("Close")) {
                        prefs.edit().putBoolean("winback_hidden", true).apply()
                        hidden = true
                    }
                    .padding(top = 12.dp)
                    .semantics { contentDescription = com.squeeze.app.i18n.tr("Close") },
            )
        }
        Text(
            if (change != null && change < 0) {
                com.squeeze.app.i18n.tr("You dropped {0}% body fat since you started. Pick up where you left off.").replace("{0}", "⁦%.1f⁩".format(-change))
            } else {
                com.squeeze.app.i18n.tr("Your plan and your coach are waiting. Pick up where you left off.")
            },
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            "Come back to Pro",
            color = Color(0xFF0B1B3F),
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clip(SqueezeShape.Tile).background(Color.White).clickable(onClick = onPro).padding(vertical = 12.dp),
        )
    }
}

/**
 * Remembers that the user has had Pro, so a lapse can be noticed. The note is written once
 * per change of [pro] inside an effect, not on every redraw.
 */
@Composable
fun rememberWasPro(context: Context, pro: Boolean, debug: Boolean): Boolean {
    val active = pro && !debug
    androidx.compose.runtime.LaunchedEffect(active) {
        if (active) {
            context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE).edit()
                .putBoolean("was_pro", true).putBoolean("winback_hidden", false).apply()
        }
    }
    val wasPro = remember(active) {
        !active && context.getSharedPreferences("squeeze_ui", Context.MODE_PRIVATE).getBoolean("was_pro", false)
    }
    return wasPro
}
