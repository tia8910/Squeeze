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
import androidx.compose.foundation.layout.statusBarsPadding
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
            .padding(bottom = 24.dp),
    ) {
        val next = summary?.journey?.next
        val latest = bodyFatTrend.lastOrNull()?.level
        val previous = bodyFatTrend.dropLast(1).lastOrNull()?.level

        // The coach live across the top, edge to edge, with today's one thing on glass.
        Box(Modifier.fillMaxWidth().height(470.dp)) {
            com.squeeze.app.ui.components.CoachClip(R.raw.coach_welcome, Modifier.fillMaxSize(), poster = R.drawable.coach2_front)
            Box(Modifier.fillMaxSize().background(com.squeeze.app.ui.theme.Golden.Scrim))
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.squeeze.app.ui.brand.SqueezeWordmark(markSize = 30.dp, fontSize = 17.sp)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                summary?.let {
                    Glass(Modifier) {
                        Text("🔥 ${it.sessionsDone}/${it.sessionsPlanned ?: it.sessionsDone}", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(
                    today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Translator.formatLocale())) + " · " + com.squeeze.app.i18n.tr(greeting()),
                    color = Color(0xFFB9D3FF),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    next?.title ?: "All done today ✓",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
                next?.detail?.takeIf { it.isNotBlank() }?.let { Text(it, color = Color(0xFFC9D6F0), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp)) }
                if (next != null) {
                    Glass(Modifier.padding(top = 14.dp).fillMaxWidth().clickable { actions.onStep(next) }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (summary?.trainingToday == true) "TODAY'S SESSION" else "NEXT UP", color = com.squeeze.app.ui.theme.Golden.Gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    summary?.takeIf { it.trainingToday }?.todaysTraining ?: next.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                next.action,
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(com.squeeze.app.ui.theme.Golden.Action)
                                    .border(1.dp, com.squeeze.app.ui.theme.Golden.Gold.copy(alpha = 0.8f), RoundedCornerShape(99.dp))
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
        // Rings for the day: training this week, protein, the morning routine, and body fat.
        Rings(summary, latest, previous, actions, Modifier.padding(top = 14.dp).entrance(1))

        // What comes after today's thing, with the coach on a small loop.
        Row(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(if (dark) Brand.DarkCard else Brand.Card)
                .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, RoundedCornerShape(22.dp))
                .clickable(onClick = actions.onPhysique)
                .padding(10.dp)
                .entrance(2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).border(1.5.dp, com.squeeze.app.ui.theme.Golden.Gold.copy(alpha = 0.7f), RoundedCornerShape(16.dp))) {
                com.squeeze.app.ui.components.CoachClip(R.raw.coach_pose_front_flexed, Modifier.fillMaxSize(), poster = R.drawable.coach2_front)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("THIS WEEK", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                Text("Physique check", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                Text("Four poses, hands free. See what changed.", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            com.squeeze.app.ui.components.Chevron(muted)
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
            QuickCard(com.squeeze.app.ui.components.LineIcons.Mic, "Form coach", "Counts every rep", Color(0xFF1F5BFF), Color(0xFF0B1A3E), locked = !pro, onClick = actions.onFormCoach)
            QuickCard(com.squeeze.app.ui.components.LineIcons.Scan, "Physique check", "Live read", Color(0xFF0E7A4A), Color(0xFF062B1C), locked = !pro, onClick = actions.onPhysique)
            QuickCard(com.squeeze.app.ui.components.LineIcons.Flame, "Morning activation", "Five minutes", Color(0xFF6D28D9), Color(0xFF24104A), locked = !pro, onClick = actions.onMorning)
            QuickCard(com.squeeze.app.ui.components.LineIcons.Train, "Scan a machine", "Learn any machine", Color(0xFFB4511F), Color(0xFF3A1708), locked = !pro, onClick = actions.onMachine)
            QuickCard(com.squeeze.app.ui.components.LineIcons.Compare, "Compare", "Then and now", Color(0xFF1E3A8A), Color(0xFF0B1530), locked = false, onClick = actions.onCompare)
            QuickCard(com.squeeze.app.ui.components.LineIcons.Award, "Awards", "Your badges", Color(0xFFA16207), Color(0xFF3A2604), locked = false, onClick = actions.onAwards)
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
}

/** A pane of glass over the coach video. */
@Composable
private fun Glass(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x8C07101F))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp)),
    ) { content() }
}

/** Three rings and the body fat number: the day at a glance, each one tap to its place. */
@Composable
private fun Rings(summary: DashboardSummary?, latest: Double?, previous: Double?, actions: TodayActions, modifier: Modifier) {
    val dark = LocalIsDarkTheme.current
    val muted = if (dark) Brand.DarkMuted else Brand.Muted
    val done = summary?.sessionsDone ?: 0
    val planned = (summary?.sessionsPlanned ?: 0).coerceAtLeast(1)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, RoundedCornerShape(22.dp))
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(done / planned.toFloat(), "$done/${summary?.sessionsPlanned ?: 0}", "Training", Color(0xFF36A0FF), actions.onTrain)
        Ring(if (summary?.fuel != null) 1f else 0f, summary?.fuel?.proteinG?.let { "${it}g" } ?: "·", "Protein", Color(0xFF34D399), actions.onFuel)
        Ring(0f, "5′", "Morning", com.squeeze.app.ui.theme.Golden.Gold, actions.onMorning)
        Column(
            Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = if (latest == null) actions.onPhoto else actions.onProgress).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.material3.Text(
                latest?.let { "%.1f%%".format(it) } ?: "Scan",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = com.squeeze.app.ui.theme.Golden.Gold,
            )
            if (latest != null && previous != null) {
                val d = latest - previous
                androidx.compose.material3.Text(
                    (if (d <= 0) "▼ " else "▲ ") + "%.1f".format(kotlin.math.abs(d)),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (d <= 0) Color(0xFF22C55E) else Color(0xFFF97316),
                )
            }
            Text("Body fat", style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}

@Composable
private fun Ring(fraction: Float, value: String, label: String, color: Color, onClick: () -> Unit) {
    val dark = LocalIsDarkTheme.current
    val sweep = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(fraction) { sweep.animateTo(fraction.coerceIn(0f, 1f), androidx.compose.animation.core.tween(900)) }
    Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val w = 6.dp.toPx()
                drawArc(color.copy(alpha = 0.18f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawArc(color, -90f, 360f * sweep.value, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
            androidx.compose.material3.Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (dark) Brand.DarkMuted else Brand.Muted, modifier = Modifier.padding(top = 4.dp))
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

/** Short Arabic day names, Monday to Sunday; single letters are ambiguous in Arabic. */
private val AR_DAYS = listOf("اتنين", "تلات", "أربع", "خميس", "جمعة", "سبت", "حد")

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
                        text = if (Translator.arabic) AR_DAYS[i] else day.dayOfWeek.getDisplayName(TextStyle.SHORT, java.util.Locale.ENGLISH),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) MaterialTheme.colorScheme.onBackground else muted,
                    )
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent,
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
    // Golden hour: the coach greeting you on video, the day's next step over him.
    Box(
        modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(com.squeeze.app.ui.theme.Golden.Night)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        com.squeeze.app.ui.theme.VideoBackdrop(R.raw.coach_welcome, Modifier.fillMaxSize(), poster = R.drawable.coach2_front)
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp).fillMaxWidth()) {
            Text(eyebrow, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = com.squeeze.app.ui.theme.Golden.Gold)
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.padding(top = 6.dp))
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE2E8F5), modifier = Modifier.padding(top = 4.dp)) }
            action?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(com.squeeze.app.ui.theme.Golden.Button)
                        .padding(horizontal = 20.dp, vertical = 11.dp),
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
            val empty = value.firstOrNull()?.isLetter() == true
            Text(
                value,
                style = if (empty) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = if (empty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(top = if (empty) 6.dp else 0.dp),
            )
            if (unit.isNotEmpty() && !empty) Text(unit, style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.padding(bottom = 3.dp, start = 1.dp))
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
private fun QuickCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, detail: String, from: Color, to: Color, locked: Boolean, onClick: () -> Unit) {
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
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 40.dp)
        // Pro as a small gold crown, the same mark the rest of the app uses for it.
        if (locked) {
            com.squeeze.app.ui.components.PremiumIcon(
                com.squeeze.app.ui.components.LineIcons.Crown,
                Modifier.align(Alignment.TopEnd),
                size = 24.dp,
                gold = true,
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
            com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.POUR)
        },
    )
}

private const val WATER_PREFS = "squeeze_water"
private const val WATER_GOAL_ML = 3000
