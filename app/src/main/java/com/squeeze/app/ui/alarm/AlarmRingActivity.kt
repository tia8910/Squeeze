package com.squeeze.app.ui.alarm

import com.squeeze.app.ui.components.SqueezeShape
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import com.squeeze.app.ui.theme.drawEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.lifecycleScope
import com.squeeze.app.BuildConfig
import com.squeeze.app.notify.CoachAlarmService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.mutableStateOf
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
        "Up you get. Your body's ready, your plan's ready. Let's go!",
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

    override fun onCreate(savedInstanceState: Bundle?) {
        // Edge to edge on every Android version, like the rest of the app: the screen already
        // pads itself clear of the status and navigation bars.
        drawEdgeToEdge(darkBars = true)
        super.onCreate(savedInstanceState)
        // Android resets the default locale as the screen is created; set the app's again.
        // Before the first unlock after a reboot the setting cannot be read, so English stays.
        runCatching { com.squeeze.app.i18n.Translator.apply(this) }
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Back does not stop an alarm; slide, the wake button or snooze does. A callback, so it
        // also holds with predictive back.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = Unit
            },
        )
        val settings = CoachAlarm.load(this)
        val snoozed = intent.getBooleanExtra(CoachAlarm.EXTRA_SNOOZED, false)
        if (savedInstanceState == null && !CoachAlarmService.ringing.value) {
            if (CoachAlarm.ringingNow(this)) {
                // The sound could not start when the alarm rang; this screen starts it.
                CoachAlarm.startSound(this, snoozed)
            } else {
                // An old notification tapped after the ring ended: nothing plays.
                CoachAlarm.stop(this)
                finish()
                return
            }
        }
        // Stopped from the notification, or timed out: the screen goes with it.
        lifecycleScope.launch {
            CoachAlarmService.ringing.first { it }
            CoachAlarmService.ringing.first { !it }
            if (!isFinishing) finish()
        }
        val female = runCatching {
            getSharedPreferences("squeeze_ui", MODE_PRIVATE).getBoolean("female_coach", false)
        }.getOrDefault(false)
        setContent {
            com.squeeze.app.ui.theme.SqueezeTheme(themeMode = com.squeeze.app.ui.theme.ThemeMode.DARK) {
              androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.components.LocalFemaleCoach provides female) {
                RingScreen(
                    voice = settings.voice,
                    settings = settings,
                    canSnooze = settings.snooze && CoachAlarm.snoozesUsed(this@AlarmRingActivity) < settings.snoozes,
                    onWake = { wake(settings) },
                    onSnooze = { snooze() },
                    onTimeout = { stopAndClose() },
                )
              }
            }
        }
    }

    /**
     * Whether the user has Pro, read from the entitlement cache. False when it cannot be read,
     * such as before the first unlock after a reboot.
     */
    private fun isPro(): Boolean {
        if (BuildConfig.DEBUG || !BuildConfig.PRO_ON_SALE) return true
        return runCatching {
            val p = getSharedPreferences("squeeze_entitlements", MODE_PRIVATE)
            p.getBoolean("pro", false) || p.getBoolean("review_access", false)
        }.getOrDefault(false)
    }

    private fun wake(s: com.squeeze.app.notify.AlarmSettings) {
        CoachAlarm.stop(this)
        if (intent.getBooleanExtra(CoachAlarm.EXTRA_TRY, false)) {
            finish()
            return
        }
        if (s.morningRoutine) {
            // Morning activation is Pro: a free user lands on the home screen, not a locked one.
            val open = Intent(this, com.squeeze.app.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (isPro()) open.putExtra(Reminders.EXTRA_OPEN, "morning")
            runCatching { startActivity(open) }
        }
        finish()
    }

    private fun snooze() {
        CoachAlarm.stop(this)
        CoachAlarm.snooze(this)
        finish()
    }

    private fun stopAndClose() {
        CoachAlarm.stop(this)
        finish()
    }

    // Leaving this screen (Home, or the system closing it) does not stop the alarm: the sound
    // plays in CoachAlarmService, and its notification brings this screen back.

    @Composable
    private fun RingScreen(voice: AlarmVoice, settings: com.squeeze.app.notify.AlarmSettings, canSnooze: Boolean, onWake: () -> Unit, onSnooze: () -> Unit, onTimeout: () -> Unit) {
        val gold = Color(0xFFF5C55E)
        var now by remember { mutableIntStateOf(0) }
        // The slide, or the button: straight out, or first the thing to do.
        var task by remember { mutableStateOf<com.squeeze.app.notify.WakeTask?>(null) }
        val up: () -> Unit = {
            if (settings.task == com.squeeze.app.notify.WakeTask.NONE) {
                onWake()
            } else {
                task = settings.task
            }
        }
        // Sunrise: the light comes up over half a minute, on the screen and in the picture.
        val dawn = remember { androidx.compose.animation.core.Animatable(if (settings.sunrise) 0f else 1f) }
        LaunchedEffect(Unit) { dawn.animateTo(1f, androidx.compose.animation.core.tween(30_000, easing = androidx.compose.animation.core.LinearEasing)) }
        if (settings.sunrise) {
            LaunchedEffect(Unit) {
                androidx.compose.runtime.snapshotFlow { (dawn.value * 20).toInt() }.collect { step ->
                    window.attributes = window.attributes.apply { screenBrightness = (0.08f + 0.92f * step / 20f).coerceIn(0.05f, 1f) }
                }
            }
        }
        val today = remember { runCatching { com.squeeze.app.notify.WidgetData.today(this@AlarmRingActivity) }.getOrNull() }
        var line by remember { mutableIntStateOf(0) }
        val lines = ALARM_LINES.getValue(voice)
        LaunchedEffect(Unit) {
            var t = 0
            while (true) {
                delay(1000)
                t++
                now = t
                if (t % 6 == 0) line = (line + 1) % lines.size
                if (t >= 600) {
                    onTimeout()
                    Reminders.postMissedAlarm(this@AlarmRingActivity)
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
            if (settings.sunrise) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val d = dawn.value
                    // The sun climbs from under the edge, wider and paler as it rises.
                    val at = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * (1.12f - 0.34f * d))
                    drawRect(
                        Brush.radialGradient(
                            0f to Color(0xFFFFE9A8).copy(alpha = 0.75f * d),
                            0.18f to Color(0xFFFFC23C).copy(alpha = 0.5f * d),
                            0.5f to Color(0xFFFF8A2A).copy(alpha = 0.22f * d),
                            1f to Color.Transparent,
                            center = at, radius = size.width * (0.7f + 0.75f * d),
                        ),
                    )
                    // Night until the light is there.
                    drawRect(Color(0xFF050B18).copy(alpha = 0.6f * (1f - d)))
                }
            }
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Coach alarm", color = gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 18.dp))
                androidx.compose.material3.Text(
                    clock.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", com.squeeze.app.i18n.Translator.formatLocale())),
                    color = Color.White,
                    fontSize = 84.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                androidx.compose.material3.Text(
                    CoachAlarm.today().format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", com.squeeze.app.i18n.Translator.formatLocale())),
                    color = Color(0xFFC9D6F0),
                    style = MaterialTheme.typography.titleMedium,
                )
                today?.let {
                    Text("Today: $it", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.weight(1f))
                task?.let {
                    WakeTaskPanel(it, onDone = onWake)
                    return@Column
                }
                Column(
                    Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Color(0x9907101F))
                        .border(1.dp, gold.copy(alpha = 0.5f), SqueezeShape.Card).padding(16.dp),
                ) {
                    Text("YOUR COACH IS TALKING", color = gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "“" + com.squeeze.app.i18n.tr(lines[line]) + "”",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                    SlideToWake(up, Modifier.padding(top = 16.dp))
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RingButton("Wake up", up, Modifier.weight(1f))
                    if (canSnooze) RingButton("Snooze ${settings.snoozeMinutes} min", onSnooze, Modifier.weight(1f))
                }
            }
        }
    }

    @Composable
    private fun SlideToWake(onWake: () -> Unit, modifier: Modifier = Modifier) {
        val gold = Color(0xFFF5C55E)
        val wakeLabel = com.squeeze.app.i18n.tr("Wake up")
        BoxWithConstraints(
            modifier.fillMaxWidth().height(68.dp).clip(SqueezeShape.Pill).background(Color(0x66FFFFFF).copy(alpha = 0.14f))
                .border(1.dp, Color(0x40FFFFFF), SqueezeShape.Pill)
                // TalkBack and switch access wake with a double tap instead of the drag.
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick(label = wakeLabel) {
                        onWake()
                        true
                    }
                },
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
                com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Sun, Color(0xFF1A1408), 26.dp)
            }
        }
    }

    @Composable
    private fun RingButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
        Box(
            modifier.heightIn(min = 52.dp).clip(SqueezeShape.Tile).background(Color(0x33FFFFFF))
                .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                color = Color(0xFFC9D6F0),
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
