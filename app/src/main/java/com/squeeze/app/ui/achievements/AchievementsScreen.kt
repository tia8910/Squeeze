package com.squeeze.app.ui.achievements

import com.squeeze.app.ui.motion.recordGlow
import com.squeeze.app.ui.motion.animatedBar
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.rotate
import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.coach.Achievement
import com.squeeze.core.coach.Achievements
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class AchievementsViewModel @Inject constructor(
    private val coach: CoachRepository,
) : ViewModel() {

    private val _list = MutableStateFlow<List<Achievement>?>(null)
    val list: StateFlow<List<Achievement>?> = _list.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            val all = Achievements.all(coach.achievementInputs())
            // The teen program keeps to effort and habits: no waist or body fat awards.
            _list.value = if (coach.isTeen()) all.filter { it.id !in BODY_SIZE_AWARDS } else all
        }
    }
}

private val BODY_SIZE_AWARDS = setOf("waist_2", "waist_5", "goal")

private val Gold = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFEA580C)))

/** Where the next award is earned: "scan", "train" or "fuel". */
private fun whereToEarn(a: Achievement): String = when {
    a.id.startsWith("meals") -> "fuel"
    a.id.startsWith("workouts") || a.id.startsWith("first_workout") || a.id.startsWith("streak") || a.id.startsWith("first_record") -> "train"
    else -> "scan"
}

private fun actionLabel(target: String): String = when (target) {
    "train" -> "Train now"
    "fuel" -> "Open Fuel"
    else -> "Take a scan"
}

/**
 * Private badges for consistency and measured results, newest first, with the next one in reach.
 *
 * @param onOpen opens where the next award is earned: "scan", "train" or "fuel"
 * @param onShare opens the share card
 */
@Composable
fun AchievementsScreen(
    onOpen: ((String) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    viewModel: AchievementsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val list by viewModel.list.collectAsStateWithLifecycle()
    val all = list ?: return
    val earned = all.count { it.earned }
    // An award earned since this screen was last opened: the medals clink.
    val medalSound = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(earned) {
        val seen = medalSound.getSharedPreferences("sound", android.content.Context.MODE_PRIVATE)
        val before = seen.getInt("awards_seen", -1)
        if (before in 0 until earned) com.squeeze.app.audio.GymSounds.play(medalSound, com.squeeze.app.audio.GymSound.MEDAL, delayMs = 300)
        seen.edit().putInt("awards_seen", earned).apply()
    }
    val latest = Achievements.latest(all)
    val next = Achievements.next(all)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Achievements", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text("$earned of ${all.size} earned · private to you", style = MaterialTheme.typography.bodyMedium, color = muted)

        latest?.let { a ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Card)
                    .background(Gold)
                    // A gold light crosses the latest award; earned today, it sweeps twice
                    // and throws a few gold sparks, once.
                    .recordGlow(isNew = a.earnedOn == LocalDate.now().toEpochDay(), key = a.id)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Medal(a.emoji, size = 60, shine = true, background = Color.White.copy(alpha = 0.22f))
                Column(Modifier.padding(start = 14.dp)) {
                    Text(
                        if (a.earnedOn == LocalDate.now().toEpochDay()) "NEW · TODAY" else "LATEST · ${day(a.earnedOn!!)}",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.3.sp,
                    )
                    Text(a.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    Text(a.detail, color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        next?.let { a ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Panel)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Panel)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth()) {
                    Text("Next: ${a.title}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text("${a.progress} of ${a.target}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(SqueezeShape.Pill)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .animatedBar(
                                a.progress.toFloat() / a.target.coerceAtLeast(1),
                                Brush.horizontalGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF))),
                                minFraction = 0.02f,
                            ),
                    )
                }
            }
        }

        // A next step, so the screen is not a dead end.
        next?.let { a ->
            onOpen?.let { open ->
                val target = whereToEarn(a)
                com.squeeze.app.ui.components.PrimaryButton(text = actionLabel(target), onClick = { open(target) })
            }
        }
        if (earned > 0) {
            onShare?.let { com.squeeze.app.ui.components.SecondaryButton(text = "Share my progress", onClick = it) }
        }

        Text(
            "ALL ACHIEVEMENTS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = muted,
            modifier = Modifier.padding(top = 4.dp),
        )
        // Earned first, newest first; then locked, closest first.
        val ordered = all.filter { it.earned }.sortedByDescending { it.earnedOn } +
            all.filter { !it.earned }.sortedByDescending { it.progress.toDouble() / it.target }
        ordered.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { a -> Badge(a, Modifier.weight(1f)) }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Badge(a: Achievement, modifier: Modifier) {
    val dark = LocalIsDarkTheme.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .heightIn(min = 124.dp)
            .clip(SqueezeShape.Panel)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Panel)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (a.earned) {
            Medal(a.emoji, size = 50, shine = true, background = (if (dark) Color(0xFF1E3A8A) else Color(0xFFE8F0FF)))
        } else {
            Box(
                Modifier.size(50.dp).clip(SqueezeShape.Tile).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            a.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = if (a.earned) MaterialTheme.colorScheme.onSurface else muted,
        )
        Text(
            if (a.earned) day(a.earnedOn!!) else "${a.target - a.progress} to go".takeIf { a.target > 1 } ?: "Locked",
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            textAlign = TextAlign.Center,
        )
    }
}

/** An emoji on a rounded tile, with a slow light sweep across earned ones. */
@Composable
private fun Medal(emoji: String, size: Int, shine: Boolean, background: Color) {
    // The band is drawn, not laid out: a running sweep costs a draw pass per frame, never a
    // relayout of the grid. Still with animations off.
    val reduce = com.squeeze.app.ui.motion.rememberReducedMotion()
    val sweep: androidx.compose.runtime.State<Float> = if (shine && !reduce) {
        rememberInfiniteTransition(label = "shine").animateFloat(
            initialValue = -1f,
            targetValue = 2f,
            animationSpec = infiniteRepeatable(tween(3_200, easing = LinearEasing), RepeatMode.Restart),
            label = "sweep",
        )
    } else {
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(-1f) }
    }
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.3f).dp))
            .background(background)
            .drawWithContent {
                drawContent()
                val t = sweep.value
                if (!shine || t <= -0.5f || t >= 1.5f) return@drawWithContent
                val w = this.size.width
                val bandW = w * 0.3f
                val cx = w * t
                rotate(20f, androidx.compose.ui.geometry.Offset(cx, this.size.height / 2f)) {
                    drawRect(
                        Color.White.copy(alpha = 0.35f),
                        topLeft = androidx.compose.ui.geometry.Offset(cx - bandW / 2f, -this.size.height * 0.3f),
                        size = androidx.compose.ui.geometry.Size(bandW, this.size.height * 1.6f),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size * 0.5f).sp)
    }
}

private fun day(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern(if (com.squeeze.app.i18n.Translator.arabic) "d MMM" else "MMM d", com.squeeze.app.i18n.Translator.formatLocale()))
