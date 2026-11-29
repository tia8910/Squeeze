package com.squeeze.app.ui.today

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.data.DashboardSummary
import com.squeeze.app.i18n.Translator
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.coach.JourneyStep
import com.squeeze.core.trend.TrendPoint
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** Everything Today can open. Each is one tap from the home screen. */
class TodayActions(
    val onStep: (JourneyStep) -> Unit,
    val onTrain: () -> Unit,
    val onFuel: () -> Unit,
    val onPhoto: () -> Unit,
    val onFormCoach: () -> Unit,
    val onPhysique: () -> Unit,
    val onMorning: () -> Unit,
    val onMachine: () -> Unit,
    val onCompare: () -> Unit,
    val onAwards: () -> Unit,
    val onProgress: () -> Unit,
)

/**
 * The home tab: the day at a glance and one tap to everything in it.
 *
 * The week strip, the one next thing to do, three numbers, the coach's line for today, every
 * coached feature in a row of cards, the day as a timeline, and when the next photo is due.
 */
@Composable
fun TodayScreen(
    summary: DashboardSummary?,
    bodyFatTrend: List<TrendPoint>,
    lastPhotoEpochDay: Long?,
    pro: Boolean,
    actions: TodayActions,
) {
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    val today = LocalDate.now()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
    ) {
        Text(
            text = today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Translator.formatLocale())),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = greeting(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(top = 2.dp),
        )

        WeekStrip(today, summary, Modifier.padding(top = 16.dp).entrance(0))

        val next = summary?.journey?.next
        Hero(
            eyebrow = if (next == null) "TODAY" else "NEXT UP",
            title = next?.title ?: "All done today ✓",
            detail = next?.detail,
            action = next?.action,
            onClick = next?.let { { actions.onStep(it) } },
            modifier = Modifier.padding(top = 14.dp).entrance(1),
        )

        val latest = bodyFatTrend.lastOrNull()?.level
        val previous = bodyFatTrend.dropLast(1).lastOrNull()?.level
        Row(Modifier.padding(top = 10.dp).entrance(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Body fat", latest?.let { "%.1f".format(it) } ?: "--", "%", delta = if (latest != null && previous != null) latest - previous else null, Modifier.weight(1f), onClick = actions.onProgress)
            Stat("Protein", summary?.fuel?.proteinG?.toString() ?: "--", "g", null, Modifier.weight(1f), onClick = actions.onFuel)
            Stat("Calories", summary?.fuel?.calories?.let { "%,d".format(it) } ?: "--", "", null, Modifier.weight(1f), onClick = actions.onFuel)
        }

        summary?.tips?.firstOrNull()?.let { tip ->
            Row(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0x3DA855F7), Color(0x242F8CFF))))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                    .padding(12.dp)
                    .entrance(3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.coach_quarter),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF0B1A3E)),
                )
                Text(
                    text = tip,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }

        SectionTitle("Quick start")
        Row(
            Modifier
                .padding(top = 10.dp)
                .horizontalScroll(rememberScrollState())
                .entrance(4),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickCard("🎯", "Form coach", "Counts every rep", Color(0xFF1F5BFF), Color(0xFF0B1A3E), locked = !pro, onClick = actions.onFormCoach)
            QuickCard("🧍", "Physique check", "Four poses", Color(0xFF0E7A4A), Color(0xFF062B1C), locked = !pro, onClick = actions.onPhysique)
            QuickCard("🌅", "Morning activation", "Five minutes", Color(0xFF6D28D9), Color(0xFF24104A), locked = !pro, onClick = actions.onMorning)
            QuickCard("🏋️", "Scan a machine", "Learn any machine", Color(0xFFB4511F), Color(0xFF3A1708), locked = !pro, onClick = actions.onMachine)
            QuickCard("⇆", "Compare", "Then and now", Color(0xFF1E3A8A), Color(0xFF0B1530), locked = false, onClick = actions.onCompare)
            QuickCard("🏅", "Awards", "Your badges", Color(0xFFA16207), Color(0xFF3A2604), locked = false, onClick = actions.onAwards)
        }

        SectionTitle("Your day")
        Column(Modifier.padding(top = 4.dp)) {
            DayItem("🌅", "Morning activation", "Five minutes", "Start", actions.onMorning)
            // A rest day is a rest day, with nothing to start, whatever the plan calls it.
            if (summary?.trainingToday == true && summary.todaysTraining != null) {
                DayItem("🏋️", summary.todaysTraining, "Coach on", "Start", actions.onTrain, highlight = true)
            } else {
                DayItem("🧘", "Rest day", "Recover well", null, null)
            }
            summary?.fuelToday?.let { DayItem("🍽️", "Meals", it, "Log", actions.onFuel) }
            WaterItem()
        }

        val nextPhoto = lastPhotoEpochDay?.let { (it + 7 - today.toEpochDay()).coerceAtLeast(0) }
        Row(
            Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (dark) Brand.DarkCard else Brand.Card)
                .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, RoundedCornerShape(20.dp))
                .clickable(onClick = actions.onPhoto)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Text("📸", fontSize = 26.sp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    text = when (nextPhoto) {
                        null -> "Take your first photo"
                        0L -> "New photo today"
                        1L -> "New photo tomorrow"
                        else -> "New photo in $nextPhoto days"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text("Same spot, same light", style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
}

@Composable
private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(top = 20.dp),
    )
}

/** Monday to Sunday, today in white; the count of sessions this week beside it. */
@Composable
private fun WeekStrip(today: LocalDate, summary: DashboardSummary?, modifier: Modifier) {
    val monday = today.with(DayOfWeek.MONDAY)
    val muted = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0..6) {
                val day = monday.plusDays(i.toLong())
                val isToday = day == today
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text(
                        text = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Translator.formatLocale()),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) MaterialTheme.colorScheme.onBackground else muted,
                    )
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isToday -> MaterialTheme.colorScheme.primary
                                    day.isBefore(today) -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else -> Color.Transparent
                                },
                            )
                            .border(1.dp, if (isToday) Color.Transparent else muted.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Text(
                            text = day.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isToday) Color.White else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }
        summary?.sessionsPlanned?.let { planned ->
            Text(
                text = "${summary.sessionsDone} of $planned sessions this week",
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun Hero(eyebrow: String, title: String, detail: String?, action: String?, onClick: (() -> Unit)?, modifier: Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1F5BFF), Color(0xFF0B1A3E))))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Image(
            painter = painterResource(R.drawable.coach_front_ghost),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.BottomEnd).height(230.dp).padding(end = 4.dp),
        )
        Column(Modifier.padding(18.dp).fillMaxWidth(0.6f)) {
            Text(eyebrow, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB9D3FF))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(top = 8.dp))
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D6F0), modifier = Modifier.padding(top = 4.dp)) }
            action?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0B1B3F),
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, unit: String, delta: Double?, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = muted)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Absolute.Left, modifier = Modifier.padding(top = 4.dp)) {
            androidx.compose.material3.Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            if (unit.isNotEmpty()) androidx.compose.material3.Text(unit, style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.padding(bottom = 3.dp, start = 1.dp))
        }
        delta?.let {
            val down = it < 0
            androidx.compose.material3.Text(
                text = (if (down) "▼ " else "▲ ") + "%.1f".format(kotlin.math.abs(it)),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = if (down) Color(0xFF22C55E) else Color(0xFFF97316),
            )
        }
    }
}

@Composable
private fun QuickCard(icon: String, title: String, detail: String, from: Color, to: Color, locked: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .width(128.dp)
            .height(146.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(from, to)))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Text(icon, fontSize = 20.sp) }
        if (locked) {
            androidx.compose.material3.Text(
                "PRO",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF3A2604),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFDE68A), Color(0xFFF59E0B))))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun DayItem(icon: String, title: String, detail: String, action: String?, onClick: (() -> Unit)?, highlight: Boolean = false) {
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Text(icon, fontSize = 15.sp) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        action?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (highlight) Color(0xFF0B1B3F) else MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (highlight) Color.White else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Water for today, a glass at a time. Kept on this phone, reset each day. */
@Composable
private fun WaterItem() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(WATER_PREFS, Context.MODE_PRIVATE) }
    val key = "ml_${LocalDate.now().toEpochDay()}"
    var ml by remember(key) { mutableIntStateOf(prefs.getInt(key, 0)) }
    DayItem(
        icon = "💧",
        title = "Water",
        detail = "%,d of %,d ml".format(ml, WATER_GOAL_ML),
        action = "+250",
        onClick = {
            ml = (ml + 250).coerceAtMost(WATER_GOAL_ML * 2)
            prefs.edit().putInt(key, ml).apply()
        },
    )
}

private const val WATER_PREFS = "squeeze_water"
private const val WATER_GOAL_ML = 3000
