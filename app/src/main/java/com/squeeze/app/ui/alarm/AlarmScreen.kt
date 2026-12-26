package com.squeeze.app.ui.alarm

import com.squeeze.app.ui.components.switchRow
import com.squeeze.app.ui.components.SqueezeShape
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
import androidx.compose.foundation.selection.selectable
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
    var volume by remember { mutableStateOf(CoachAlarm.volume(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canNotify = CoachAlarm.canNotify(context)
                volume = CoachAlarm.volume(context)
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
    // The day whose own time is being picked, Monday 1.
    var pickingDay by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Time and days on the brand card.
        Column(
            Modifier.fillMaxWidth().clip(SqueezeShape.Sheet)
                .background(Brush.linearGradient(listOf(Color(0xFF1768FF), Color(0xFF0B2A6B), Color(0xFF081C45))))
                .border(1.dp, Accent.copy(alpha = 0.6f), SqueezeShape.Sheet).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().switchRow(s.enabled) {
                    change(s.copy(enabled = it))
                    if (it) askForRingPermissions()
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("WAKE ME AT", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Switch(checked = s.enabled, onCheckedChange = null)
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
                        modifier = Modifier.weight(1f).clip(SqueezeShape.Tile)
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
            // The whole week in one row, whatever the screen's width.
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0 until 7) {
                    val day = i + 1
                    val on = day in s.days
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(SqueezeShape.Tile)
                            .background(if (on) Accent else Color(0x6607101F))
                            .toggleable(value = on, role = Role.Checkbox) {
                                change(s.copy(days = if (on) s.days - day else s.days + day, own = if (on) s.own - day else s.own))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Text(
                            com.squeeze.app.ui.training.dayShort(i),
                            color = if (on) Color(0xFF081C45) else Color(0xFFC9D6F0),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = com.squeeze.app.ui.components.tabSize(13f, 1f),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // One day off, and days with a time of their own.
        val coming = CoachAlarm.next(s.copy(skipDay = null))
        if (s.enabled && coming != null) {
            val skipped = s.skipDay != null
            val dayName = java.time.format.DateTimeFormatter.ofPattern("EEEE", com.squeeze.app.i18n.Translator.formatLocale())
            Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(card).border(1.dp, line, SqueezeShape.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
                val shown = s.skipDay?.let { java.time.LocalDate.ofEpochDay(it) } ?: coming.toLocalDate()
                OptionRow(
                    "Skip ${shown.format(dayName)}",
                    if (skipped) "Quiet that day. The rest ring as usual." else "Just this once",
                    skipped,
                ) { on -> change(s.copy(skipDay = if (on) coming.toLocalDate().toEpochDay() else null)) }
            }
        }
        if (s.days.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(card).border(1.dp, line, SqueezeShape.Card).padding(14.dp)) {
                Text("Different time on a day", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                Text("Tap a day to give it its own time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.days.sorted().forEach { day ->
                        val own = s.own[day]
                        Text(
                            com.squeeze.app.ui.training.dayShort(day - 1) + "  " + clockText(own ?: s.minutes),
                            color = if (own != null) Color(0xFF081C45) else MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(SqueezeShape.Tile).background(if (own != null) Accent else line.copy(alpha = 0.5f))
                                .clickable(role = Role.Button) { pickingDay = day }.padding(horizontal = 14.dp, vertical = 14.dp),
                        )
                    }
                }
                if (s.own.isNotEmpty()) TextButton(onClick = { change(s.copy(own = emptyMap())) }) { Text("Same time every day") }
            }
        }

        pickingDay?.let { day ->
            AlarmTimeDialog(
                minutes = s.plan.minutesOn(day),
                onDismiss = { pickingDay = null },
                onSet = {
                    pickingDay = null
                    change(s.copy(own = if (it == s.minutes) s.own - day else s.own + (day to it)))
                },
            )
        }

        if (s.enabled && volume < 0.4f) {
            Row(
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(card).border(1.5.dp, Accent, SqueezeShape.Panel).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Your alarm volume is low", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    Text("You might sleep through it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = {
                    CoachAlarm.turnUp(context)
                    volume = CoachAlarm.volume(context)
                }) { Text("Turn it up", fontWeight = FontWeight.ExtraBold) }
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
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(card)
                    .border(1.5.dp, Accent, SqueezeShape.Panel).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Your alarm can't ring yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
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

        Text("HOW THE COACH WAKES YOU", color = com.squeeze.app.ui.components.Ink.accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        AlarmVoice.entries.forEach { v ->
            val on = s.voice == v
            Row(
                Modifier.fillMaxWidth().clip(SqueezeShape.Panel)
                    .background(if (on) Brush.linearGradient(listOf(Color(0x591768FF), card)) else Brush.linearGradient(listOf(card, card)))
                    .border(if (on) 1.5.dp else 1.dp, if (on) Accent else line, SqueezeShape.Panel)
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
                    Text("“" + com.squeeze.app.i18n.tr(ALARM_LINES.getValue(v).first()) + "”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (playing == v) Accent else Brand.Blue)
                        .clickable(role = Role.Button) { preview(v) }
                        .semantics { contentDescription = com.squeeze.app.i18n.tr(if (playing == v) "Stop" else "Listen") },
                    contentAlignment = Alignment.Center,
                ) {
                    com.squeeze.app.ui.components.Mark(if (playing == v) com.squeeze.app.ui.components.Marks.Pause else com.squeeze.app.ui.components.Marks.Play, if (playing == v) Color(0xFF081C45) else Color.White, 26.dp)
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(card).border(1.dp, line, SqueezeShape.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
            OptionRow("Then morning activation", "Five coached minutes start on their own", s.morningRoutine) { change(s.copy(morningRoutine = it)) }
            OptionRow("Gentle rise", "Starts soft, full volume in 30 seconds", s.gentleRise) { change(s.copy(gentleRise = it)) }
            OptionRow("Sunrise light", "The screen comes up slowly", s.sunrise) { change(s.copy(sunrise = it)) }
            OptionRow("Vibrate", if (s.gentleRise) "Joins in if the voice isn't enough" else "From the first second", s.vibrate) { change(s.copy(vibrate = it)) }
            OptionRow(
                "Snooze",
                if (s.snoozes == 1) "${s.snoozeMinutes} minutes, once" else "${s.snoozeMinutes} minutes, up to ${s.snoozes} times",
                s.snooze,
            ) { change(s.copy(snooze = it)) }
            if (s.snooze) {
                Choices(listOf(5, 10, 15), s.snoozeMinutes, { "$it min" }) { change(s.copy(snoozeMinutes = it)) }
                Choices(listOf(1, 2, 3), s.snoozes, { if (it == 1) "Once" else "$it times" }) { change(s.copy(snoozes = it)) }
            }
        }

        Text("TO SWITCH IT OFF", color = com.squeeze.app.ui.components.Ink.accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(card).border(1.dp, line, SqueezeShape.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
            com.squeeze.app.notify.WakeTask.entries.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected = s.task == t, role = Role.RadioButton) { change(s.copy(task = t)) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                        Text(t.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.RadioButton(selected = s.task == t, onClick = null)
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(card).border(1.dp, line, SqueezeShape.Card).padding(horizontal = 14.dp, vertical = 6.dp)) {
            val bed = CoachAlarm.bedtime(s)
            OptionRow(
                "Bedtime reminder",
                if (bed != null) "In bed by ${clockText(bed.hour * 60 + bed.minute)}. I'll call you half an hour before." else "Know when to go to bed for the sleep you want",
                s.sleepMinutes > 0,
            ) { change(s.copy(sleepMinutes = if (it) 8 * 60 else 0)) }
            if (s.sleepMinutes > 0) {
                Choices(listOf(420, 450, 480, 510, 540), s.sleepMinutes, { if (it % 60 == 0) "${it / 60} h" else "${it / 60}.5 h" }) { change(s.copy(sleepMinutes = it)) }
            }
        }

        com.squeeze.app.ui.components.SecondaryButton("Try it now", {
            stop()
            CoachAlarm.tryNow(context)
        }, Modifier.fillMaxWidth())

        if (s.enabled && !CoachAlarm.canBook(context)) {
            Text(
                "Allow alarms for Squeeze.fit and your coach wakes you on time.",
                style = MaterialTheme.typography.bodyMedium,
                color = com.squeeze.app.ui.components.Ink.accent,
                modifier = Modifier.fillMaxWidth().clip(SqueezeShape.Tile).clickable {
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
                "✓ " + com.squeeze.app.i18n.tr("Set for {0}").replace(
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
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SqueezeShape.Tile)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("Open settings", color = com.squeeze.app.ui.components.Ink.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 10.dp))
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

/** A few numbers to pick one of, under the switch they belong to. */
@Composable
private fun Choices(options: List<Int>, selected: Int, label: (Int) -> String, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(SqueezeShape.Tile)
                    .background(if (on) Accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .selectable(selected = on, role = Role.RadioButton) { onPick(o) },
                contentAlignment = Alignment.Center,
            ) { Text(label(o), color = if (on) Color(0xFF081C45) else MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

@Composable
private fun OptionRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().switchRow(checked, onChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
