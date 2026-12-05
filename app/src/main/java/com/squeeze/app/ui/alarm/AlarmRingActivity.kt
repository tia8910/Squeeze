package com.squeeze.app.ui.alarm

import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.notify.AlarmVoice
import com.squeeze.app.notify.CoachAlarm
import com.squeeze.app.notify.Reminders
import com.squeeze.app.ui.i18n.Text
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** The lines each voice says, in the order the track plays them. */
internal val ALARM_LINES = mapOf(
    AlarmVoice.HYPE to listOf(
        "Morning, champ! Up you get, today is yours.",
        "Come on, beast, your body is waiting. Let's crush it!",
        "Open your eyes, champ. New day, new chance!",
    ),
    AlarmVoice.CALM to listOf(
        "Good morning. Drink a glass of water and your body wakes with you.",
        "A new day has started. Easy, one step at a time.",
    ),
    AlarmVoice.TOUGH to listOf(
        "Still in bed? Muscles don't build themselves. Up!",
        "Your goal won't wait for you. Get up now.",
        "Five more minutes? No. Up, champ!",
    ),
)

/**
 * The wake screen, shown over the lock screen: the time, the coach on video, the line being
 * spoken, slide to wake and one snooze. The track loops, rising from soft to full in thirty
 * seconds when Gentle rise is on, and stops on its own after ten minutes.
 */
class AlarmRingActivity : ComponentActivity() {

    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val settings = CoachAlarm.load(this)
        val snoozed = intent.getBooleanExtra(CoachAlarm.EXTRA_SNOOZED, false)
        start(settings)
        setContent {
            val female = getSharedPreferences("squeeze_ui", MODE_PRIVATE).getBoolean("female_coach", false)
            com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
              androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.components.LocalFemaleCoach provides female) {
                RingScreen(
                    voice = settings.voice,
                    canSnooze = settings.snooze && !snoozed,
                    onWake = { wake(settings) },
                    onSnooze = { snooze() },
                    onTimeout = { stopAndClose() },
                )
              }
            }
        }
    }

    private fun start(s: com.squeeze.app.notify.AlarmSettings) {
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                resources.openRawResourceFd(s.voice.track).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true
                setVolume(if (s.gentleRise) 0.15f else 1f, if (s.gentleRise) 0.15f else 1f)
                prepare()
                start()
            }
        }.getOrNull()
    }

    internal fun setVolume(v: Float) {
        runCatching { player?.setVolume(v, v) }
    }

    private fun release() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        CoachAlarm.dismissNotification(this)
    }

    private fun wake(s: com.squeeze.app.notify.AlarmSettings) {
        release()
        if (s.morningRoutine) {
            startActivity(
                Intent(this, com.squeeze.app.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(Reminders.EXTRA_OPEN, "morning"),
            )
        }
        finish()
    }

    private fun snooze() {
        release()
        CoachAlarm.snooze(this)
        finish()
    }

    private fun stopAndClose() {
        release()
        finish()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    @Deprecated("Back does not stop an alarm; slide or snooze does.")
    override fun onBackPressed() = Unit

    @Composable
    private fun RingScreen(voice: AlarmVoice, canSnooze: Boolean, onWake: () -> Unit, onSnooze: () -> Unit, onTimeout: () -> Unit) {
        val gold = Color(0xFFF5C55E)
        var now by remember { mutableIntStateOf(0) }
        var line by remember { mutableIntStateOf(0) }
        val lines = ALARM_LINES.getValue(voice)
        val gentle = remember { CoachAlarm.load(this).gentleRise }
        LaunchedEffect(Unit) {
            var t = 0
            while (true) {
                delay(1000)
                t++
                now = t
                if (gentle && t <= 30) setVolume(0.15f + 0.85f * t / 30f)
                if (t % 6 == 0) line = (line + 1) % lines.size
                if (t >= 600) {
                    onTimeout()
                    break
                }
            }
        }
        val clock = java.time.LocalTime.now().withSecond(0)
        @Suppress("UNUSED_EXPRESSION") now
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B2A6B), Color(0xFF07101F))))) {
            com.squeeze.app.ui.components.CoachClip(
                com.squeeze.app.R.raw.coach_welcome,
                Modifier.fillMaxSize(),
                poster = com.squeeze.app.R.drawable.coach2_front,
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xCC07101F), 0.35f to Color(0x3307101F), 0.6f to Color(0x9907101F), 1f to Color(0xF207101F))))
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Coach alarm", color = gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 18.dp))
                androidx.compose.material3.Text(
                    clock.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                    color = Color.White,
                    fontSize = 84.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                androidx.compose.material3.Text(
                    CoachAlarm.today().format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale())),
                    color = Color(0xFFC9D6F0),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0x9907101F))
                        .border(1.dp, gold.copy(alpha = 0.5f), RoundedCornerShape(22.dp)).padding(16.dp),
                ) {
                    Text("YOUR COACH IS TALKING", color = gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                    Text("“" + com.squeeze.app.i18n.tr(lines[line]) + "”", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp))
                }
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    SlideToWake(onWake, Modifier.padding(top = 16.dp))
                }
                if (canSnooze) {
                    Text(
                        "Snooze 5 min",
                        color = Color(0xFFC9D6F0),
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onSnooze).padding(vertical = 12.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun SlideToWake(onWake: () -> Unit, modifier: Modifier = Modifier) {
        val gold = Color(0xFFF5C55E)
        BoxWithConstraints(
            modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(50)).background(Color(0x66FFFFFF).copy(alpha = 0.14f))
                .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(50)),
            contentAlignment = Alignment.CenterStart,
        ) {
            val density = LocalDensity.current
            val max = with(density) { (maxWidth - 68.dp).toPx() }
            var x by remember { mutableFloatStateOf(0f) }
            Text("Slide to wake up", color = Color.White, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Box(
                Modifier
                    .offset { IntOffset(x.roundToInt(), 0) }
                    .padding(6.dp)
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(gold, Color(0xFF9C6B12))))
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { d -> x = (x + d).coerceIn(0f, max) },
                        onDragStopped = { if (x > max * 0.8f) onWake() else x = 0f },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text("☀", fontSize = 24.sp, color = Color(0xFF1A1408))
            }
        }
    }
}
