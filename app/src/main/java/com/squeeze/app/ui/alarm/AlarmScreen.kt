package com.squeeze.app.ui.alarm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.notify.AlarmSettings
import com.squeeze.app.notify.AlarmVoice
import com.squeeze.app.notify.CoachAlarm
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme

// Blue for selection and accents: gold is kept for Pro and records.
private val Accent = Color(0xFF36A0FF)

/** Sets the coach alarm: the time, the days, how the coach wakes you, and what happens after. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var s by remember { mutableStateOf(CoachAlarm.load(context)) }
    @Suppress("UNUSED_VARIABLE") var saved by remember { mutableStateOf(false) }
    val dark = LocalIsDarkTheme.current
    val card = if (dark) Brand.DarkCard else Brand.Card
    val line = if (dark) Brand.DarkLine else Brand.Line
    // Every change saves and rebooks the alarm at once, like a phone's own clock app.
    fun change(next: AlarmSettings) {
        s = next
        CoachAlarm.save(context, next)
        saved = true
    }

    // Preview of a voice: one tap plays its track, a second stops it.
    var playing by remember { mutableStateOf<AlarmVoice?>(null) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    fun stop() {
        runCatching { player[0]?.release() }
        player[0] = null
        playing = null
    }
    fun preview(v: AlarmVoice) {
        val again = playing == v
        stop()
        if (again) return
        player[0] = runCatching { MediaPlayer.create(context, v.track)?.apply { setOnCompletionListener { stop() }; start() } }.getOrNull()
        playing = v
    }
    DisposableEffect(Unit) { onDispose { stop() } }

    // What Android allows: read again each time the screen comes back from Settings.
    var canNotify by remember { mutableStateOf(CoachAlarm.canNotify(context)) }
    var canFullScreen by remember { mutableStateOf(CoachAlarm.canShowFullScreen(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canNotify = CoachAlarm.canNotify(context)
                canFullScreen = CoachAlarm.canShowFullScreen(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    fun openNotificationSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
    fun openFullScreenSettings() {
        if (Build.VERSION.SDK_INT >= 34) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
    val notificationAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        canNotify = CoachAlarm.canNotify(context)
        // Asked before and turned down: Android shows nothing, so Settings opens instead.
        if (!granted && !canNotify) {
            openNotificationSettings()
        } else if (!CoachAlarm.canShowFullScreen(context)) {
            openFullScreenSettings()
        }
    }
    // Turning the alarm on asks for what it needs to ring: notifications, then the full screen.
    fun askForRingPermissions() {
        canNotify = CoachAlarm.canNotify(context)
        canFullScreen = CoachAlarm.canShowFullScreen(context)
        if (!canNotify) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                runCatching { notificationAsk.launch(Manifest.permission.POST_NOTIFICATIONS) }
            } else {
                openNotificationSettings()
            }
        } else if (!canFullScreen) {
            openFullScreenSettings()
        }
    }
    var picking by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Time and days on the brand card.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF1768FF), Color(0xFF0B2A6B), Color(0xFF081C45))))
                .border(1.dp, Accent.copy(alpha = 0.6f), RoundedCornerShape(26.dp)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("WAKE ME AT", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Switch(
                    checked = s.enabled,
                    onCheckedChange = {
                        change(s.copy(enabled = it))
                        if (it) askForRingPermissions()
                    },
                )
            }
            val setTimeLabel = com.squeeze.app.i18n.tr("Set time")
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Round("−", com.squeeze.app.i18n.tr("5 minutes earlier")) { change(s.copy(minutes = (s.minutes + 1440 - 5) % 1440)) }
                    androidx.compose.material3.Text(
                        clockText(s.minutes),
                        color = Color.White,
                        fontSize = 56.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                            .clickable(onClickLabel = setTimeLabel, role = Role.Button) { picking = true },
                    )
                    Round("+", com.squeeze.app.i18n.tr("5 minutes later")) { change(s.copy(minutes = (s.minutes + 5) % 1440)) }
                }
            }
            if (s.enabled) {
                CoachAlarm.next(s)?.let {
                    val mins = java.time.Duration.between(java.time.LocalDateTime.now(), it).toMinutes()
                    Text(
                        com.squeeze.app.i18n.tr("Rings in {0} h {1} min").replace("{0}", "⁦${mins / 60}⁩").replace("{1}", "⁦${mins % 60}⁩"),
                        color = Color(0xFFC9D6F0),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (i in 0 until 7) {
                    val day = i + 1
                    val on = day in s.days
                    Box(
                        Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                            .background(if (on) Accent else Color(0x6607101F))
                            .toggleable(value = on, role = Role.Checkbox) {
                                change(s.copy(days = if (on) s.days - day else s.days + day))
                            }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Text(
                            com.squeeze.app.ui.training.dayShort(i),
                            color = if (on) Color(0xFF081C45) else Color(0xFFC9D6F0),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }

        if (picking) {
            AlarmTimeDialog(
                minutes = s.minutes,
                onDismiss = { picking = false },
                onSet = {
                    picking = false
                    change(s.copy(minutes = it))
                },
            )
        }

        if (s.enabled && (!canNotify || !canFullScreen)) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(card)
                    .border(1.5.dp, Accent, RoundedCornerShape(18.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("The alarm cannot ring yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                if (!canNotify) {
                    PermissionRow("Allow notifications for Squeeze.fit.") {
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            runCatching { notificationAsk.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        } else {
                            openNotificationSettings()
                        }
                    }
                }
                if (!canFullScreen) {
                    PermissionRow("Allow full screen alarms for Squeeze.fit.") { openFullScreenSettings() }
                }
            }
        }

        Text("HOW THE COACH WAKES YOU", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        AlarmVoice.entries.forEach { v ->
            val on = s.voice == v
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(if (on) Brush.linearGradient(listOf(Color(0x591768FF), card)) else Brush.linearGradient(listOf(card, card)))
                    .border(if (on) 1.5.dp else 1.dp, if (on) Accent else line, RoundedCornerShape(20.dp))
                    .clickable { change(s.copy(voice = v)) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.squeeze.app.ui.components.PremiumIcon(
                    when (v) {
                        AlarmVoice.HYPE -> com.squeeze.app.ui.components.LineIcons.Flame
                        AlarmVoice.CALM -> com.squeeze.app.ui.components.LineIcons.Sun
                        AlarmVoice.TOUGH -> com.squeeze.app.ui.components.LineIcons.Bolt
                    },
                    size = 42.dp,
                    gold = on,
                )
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(v.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Text("“" + com.squeeze.app.i18n.tr(ALARM_LINES.getValue(v).first()) + "”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(if (playing == v) Accent else MaterialTheme.colorScheme.primary)
                        .clickable { preview(v) },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text(if (playing == v) "❚❚" else "▶", color = if (playing == v) Color(0xFF081C45) else Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card).border(1.dp, line, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 6.dp)) {
            OptionRow("Then morning activation", "Five coached minutes start on their own", s.morningRoutine) { change(s.copy(morningRoutine = it)) }
            OptionRow("Gentle rise", "Starts soft, full volume in 30 seconds", s.gentleRise) { change(s.copy(gentleRise = it)) }
            OptionRow("Snooze 5 min", "Once only", s.snooze) { change(s.copy(snooze = it)) }
        }

        if (s.enabled && !CoachAlarm.canBook(context)) {
            Text(
                "Allow alarms for Squeeze.fit so the coach can wake you on time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable {
                    if (Build.VERSION.SDK_INT >= 31) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + context.packageName)))
                        }
                    }
                }.padding(12.dp),
            )
        }

        val nextRing = CoachAlarm.next(s)
        Text(
            if (nextRing == null) {
                com.squeeze.app.i18n.tr("The alarm is off")
            } else {
                "✓ " + com.squeeze.app.i18n.tr("Saved. Next ring {0}").replace(
                    "{0}",
                    nextRing.format(java.time.format.DateTimeFormatter.ofPattern("EEEE HH:mm", com.squeeze.app.i18n.Translator.formatLocale())),
                )
            },
            color = if (nextRing == null) MaterialTheme.colorScheme.onSurfaceVariant else Brand.Success,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

/** The alarm time as 06:30, in Western digits whatever the language. */
private fun clockText(minutes: Int): String =
    (minutes / 60).toString().padStart(2, '0') + ":" + (minutes % 60).toString().padStart(2, '0')

@Composable
private fun Round(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color(0x6607101F))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(symbol, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun PermissionRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("Open settings", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 10.dp))
    }
}

/** Picks the alarm time on a clock face, in 24 hours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmTimeDialog(minutes: Int, onDismiss: () -> Unit, onSet: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onSet(state.hour * 60 + state.minute) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        text = {
            androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            }
        },
    )
}

@Composable
private fun OptionRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
