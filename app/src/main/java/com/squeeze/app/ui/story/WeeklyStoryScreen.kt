package com.squeeze.app.ui.story

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.i18n.Text
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private val Gold = Color(0xFFF5C55E)
private val Soft = Color(0xFFC9D6F0)

/**
 * The week's numbers, handed in from the app's state.
 *
 * @param week the story's Monday to Sunday, as epoch days (see [storyWeek])
 * @param sessionsDone sessions logged in [week]; the screen counts them itself when null
 */
data class WeekStory(
    val bodyFatChange: Double?,
    val leanChange: Double?,
    val sessionsDone: Int?,
    val sessionsPlanned: Int?,
    val checkIns: Int,
    val targetBodyFat: Double?,
    val currentBodyFat: Double?,
    val week: LongRange = storyWeek(java.time.LocalDate.now()),
)

/**
 * The Monday to Sunday the story tells: the week ending today on a Sunday, otherwise the week
 * that ended last Sunday. On a Monday that is the week just finished, not the one just begun.
 */
fun storyWeek(today: java.time.LocalDate): LongRange {
    val sunday = today.minusDays((today.dayOfWeek.value % 7).toLong())
    return sunday.minusDays(6).toEpochDay()..sunday.toEpochDay()
}

/** The change in a trend over [week]: null unless a reading falls inside it. */
fun weekChange(points: List<com.squeeze.core.trend.TrendPoint>, week: LongRange): Double? {
    val last = points.lastOrNull { it.epochDay in week } ?: return null
    val before = points.lastOrNull { it.epochDay < week.first } ?: return null
    return last.level - before.level
}

/** Counts the sessions logged in the story's week. */
@dagger.hilt.android.lifecycle.HiltViewModel
class WeekStoryViewModel @javax.inject.Inject constructor(
    private val coach: com.squeeze.app.data.CoachRepository,
) : androidx.lifecycle.ViewModel() {
    private val _sessions = MutableStateFlow<Int?>(null)
    val sessions: StateFlow<Int?> = _sessions.asStateFlow()

    fun load(week: LongRange) {
        viewModelScope.launch {
            val today = java.time.LocalDate.now().toEpochDay()
            val logged = coach.recentSessions((today - week.first).coerceAtLeast(0))
            _sessions.value = logged.count { it.epochDay in week }
        }
    }
}

/**
 * Sunday's recap as five cards to swipe: the cover, the body, the training, the best moment and
 * what comes next.
 */
@Composable
fun WeeklyStoryScreen(
    story: WeekStory,
    onClose: () -> Unit,
    onShare: () -> Unit,
    insights: com.squeeze.app.ui.insights.InsightsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    weekSessions: WeekStoryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    LaunchedEffect(Unit) { insights.refresh() }
    LaunchedEffect(story.week) { if (story.sessionsDone == null) weekSessions.load(story.week) }
    val counted by weekSessions.sessions.collectAsStateWithLifecycle()
    val sessionsDone = story.sessionsDone ?: counted ?: 0
    val log by insights.log.collectAsStateWithLifecycle()
    val streak = log?.let {
        com.squeeze.core.insights.Insights.streakWeeks(
            com.squeeze.core.insights.InsightInput(
                today = java.time.LocalDate.now().toEpochDay(), trainedDays = it.trainedDays, plannedPerWeek = it.plannedPerWeek,
                proteinByDay = emptyMap(), proteinTarget = null, bodyFat = emptyList(), bodyFatPerWeek = null,
                lean = emptyList(), targetBodyFat = null, lifts = emptyMap(),
            ),
        )
    } ?: 0
    val pager = rememberPagerState { 5 }
    val scope = rememberCoroutineScope()
    val fmt = { d: Double -> "⁦%.1f⁩".format(kotlin.math.abs(d)) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B2A6B), Color(0xFF07101F))))) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp).padding(top = 90.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (page) {
                    0 -> {
                        PremiumIcon(LineIcons.Award, size = 72.dp, gold = true)
                        Big("Your week")
                        Line(java.time.LocalDate.ofEpochDay(story.week.first).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale())) + " · " +
                            java.time.LocalDate.ofEpochDay(story.week.last).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", com.squeeze.app.i18n.Translator.formatLocale())))
                    }
                    1 -> {
                        PremiumIcon(LineIcons.Scan, size = 64.dp)
                        Kicker("YOUR BODY")
                        val c = story.bodyFatChange
                        Big(
                            when {
                                c == null -> com.squeeze.app.i18n.tr("No body analysis this week")
                                c < -0.05 -> "▼ " + fmt(c) + "%"
                                c > 0.05 -> "▲ " + fmt(c) + "%"
                                else -> com.squeeze.app.i18n.tr("Holding steady")
                            },
                        )
                        Line(if (c == null) "One minute next week shows the change." else "body fat this week")
                        story.leanChange?.takeIf { kotlin.math.abs(it) >= 0.1 }?.let {
                            Line((if (it > 0) "+" else "−") + fmt(it) + " kg " + com.squeeze.app.i18n.tr("lean mass"))
                        }
                    }
                    2 -> {
                        PremiumIcon(LineIcons.Train, size = 64.dp)
                        Kicker("YOUR TRAINING")
                        Big("⁦${sessionsDone}${story.sessionsPlanned?.let { " / $it" } ?: ""}⁩")
                        Line("sessions this week")
                        if (streak > 0) Line(com.squeeze.app.i18n.tr("{0} weeks in a row").replace("{0}", "⁦$streak⁩"))
                    }
                    3 -> {
                        PremiumIcon(LineIcons.Flame, size = 64.dp, gold = true)
                        Kicker("BEST MOMENT")
                        Big(
                            when {
                                (story.bodyFatChange ?: 0.0) < -0.05 -> com.squeeze.app.i18n.tr("Leaner than last week")
                                story.sessionsPlanned != null && sessionsDone >= story.sessionsPlanned -> com.squeeze.app.i18n.tr("Every session done")
                                streak >= 2 -> com.squeeze.app.i18n.tr("The streak lives on")
                                else -> com.squeeze.app.i18n.tr("You showed up")
                            },
                        )
                        Line(com.squeeze.app.i18n.tr("{0} check-ins so far").replace("{0}", "⁦${story.checkIns}⁩"))
                    }
                    else -> {
                        PremiumIcon(LineIcons.Target, size = 64.dp, gold = true)
                        Kicker("NEXT")
                        val t = story.targetBodyFat
                        val now = story.currentBodyFat
                        Big(
                            if (t != null && now != null && now > t) {
                                com.squeeze.app.i18n.tr("{0}% to go").replace("{0}", fmt(now - t))
                            } else {
                                com.squeeze.app.i18n.tr("Keep the week going")
                            },
                        )
                        Line("Same spot and light for next week's analysis.")
                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Share my week",
                            color = Color(0xFF1A1408),
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(listOf(Gold, Color(0xFFE0A93A))))
                                .clickable(onClick = onShare).padding(vertical = 15.dp),
                        )
                    }
                }
            }
        }
        // Progress bars and close, like a story.
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(5) { i ->
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50))
                            .background(if (i <= pager.currentPage) Gold else Color.White.copy(alpha = 0.22f)),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(50)).background(Color(0x6607101F)).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { androidx.compose.material3.Text("✕", color = Color.White, fontSize = 18.sp) }
            }
        }
        if (pager.currentPage < 4) {
            Text(
                "Next",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 24.dp).clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
                    .padding(vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun Kicker(text: String) {
    Text(text, color = Gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 18.dp))
}

@Composable
private fun Big(text: String) {
    Text(text, color = Color.White, fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun Line(text: String) {
    Text(text, color = Soft, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
}
