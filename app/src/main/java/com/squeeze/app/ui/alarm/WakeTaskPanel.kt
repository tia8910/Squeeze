package com.squeeze.app.ui.alarm

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.notify.CoachAlarmService
import com.squeeze.app.notify.WakeTask
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.rememberHaptics
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.alarm.SquatCounter
import com.squeeze.core.alarm.WakeSum
import kotlinx.coroutines.delay

private const val SQUATS = 10
private const val SUMS = 2

/** With nothing done for this long the alarm comes back to full. */
private const val DOZE_MS = 20_000L

/** The coach's words over the alarm, on the alarm's own volume. */
private class WakeVoice(private val context: Context) {
    private var player: MediaPlayer? = null

    fun say(clip: Int) {
        stop()
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        player = runCatching { MediaPlayer.create(context, clip, attributes, 0)?.apply { start() } }.getOrNull()
    }

    fun stop() {
        runCatching { player?.release() }
        player = null
    }
}

private val COUNTS = intArrayOf(
    R.raw.vo_num_1, R.raw.vo_num_2, R.raw.vo_num_3, R.raw.vo_num_4, R.raw.vo_num_5,
    R.raw.vo_num_6, R.raw.vo_num_7, R.raw.vo_num_8, R.raw.vo_num_9, R.raw.vo_num_10,
)

/**
 * What it takes to switch the alarm off: ten squats the phone counts, or two sums. The alarm
 * goes quiet while something is happening and comes back when nothing is. Sums are always there
 * for anyone who cannot squat this morning, and for a phone without the sensor.
 */
@Composable
internal fun WakeTaskPanel(task: WakeTask, onDone: () -> Unit) {
    val context = LocalContext.current
    val voice = remember { WakeVoice(context) }
    val sensor = remember { context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    var squats by remember { mutableStateOf(task == WakeTask.SQUATS && sensor != null) }
    var doing by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    val done by rememberUpdatedState(onDone)

    LaunchedEffect(squats) { voice.say(if (squats) R.raw.vo_wake_squats else R.raw.vo_wake_sums) }
    LaunchedEffect(doing, squats) {
        CoachAlarmService.hush(true)
        delay(DOZE_MS)
        CoachAlarmService.hush(false)
    }
    LaunchedEffect(finished) {
        if (!finished) return@LaunchedEffect
        voice.say(R.raw.vo_wake_done)
        delay(1_900)
        done()
    }
    DisposableEffect(Unit) { onDispose { voice.stop(); CoachAlarmService.hush(false) } }

    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Sheet).background(Color(0xE6050B18)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            finished -> {
                Text("You're up", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 40.dp))
            }
            squats -> {
                Squats(sensor!!, voice, onRep = { doing++ }, onDone = { finished = true })
                TextButton(onClick = { squats = false }) { Text("Do two sums instead", color = Color(0xFF8DB3FF)) }
            }
            else -> Sums(onRight = { doing++ }, onDone = { finished = true })
        }
    }
}

@Composable
private fun Squats(sensor: Sensor, voice: WakeVoice, onRep: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var count by remember { mutableIntStateOf(0) }
    val fill = remember { Animatable(0f) }
    LaunchedEffect(count) { fill.animateTo(count / SQUATS.toFloat(), tween(350)) }
    DisposableEffect(sensor) {
        val manager = context.getSystemService(SensorManager::class.java)
        val counter = SquatCounter()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (count >= SQUATS) return
                if (!counter.add(e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble(), SystemClock.elapsedRealtime())) return
                count++
                haptics.confirm()
                voice.say(COUNTS[count - 1])
                onRep()
                if (count >= SQUATS) onDone()
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
        }
        manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager?.unregisterListener(listener) }
    }
    Text("Ten squats", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
    Text("Hold the phone to your chest, all the way down and up.", color = Color(0xFFC9D6F0), fontSize = 14.sp, lineHeight = 20.sp)
    Box(Modifier.padding(vertical = 18.dp).size(170.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(170.dp)) {
            val w = 12.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            drawArc(Color.White.copy(alpha = 0.14f), 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            drawArc(Color(0xFFFFC23C), -90f, 360f * fill.value, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("$count", color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

@Composable
private fun Sums(onRight: () -> Unit, onDone: () -> Unit) {
    val haptics = rememberHaptics()
    val seed = remember { (System.currentTimeMillis() / 1000 % 100_000).toInt() }
    var at by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val sum = remember(at) { WakeSum.of(seed * 31 + at * 7919) }

    fun press(key: String) {
        wrong = false
        if (key == "⌫") {
            typed = typed.dropLast(1)
            return
        }
        typed += key
        if (typed.length < "${sum.answer}".length) {
            haptics.tick()
            return
        }
        if (typed.toIntOrNull() == sum.answer) {
            haptics.confirm()
            typed = ""
            onRight()
            if (at + 1 >= SUMS) onDone() else at++
        } else {
            haptics.reject()
            typed = ""
            wrong = true
        }
    }

    Text("Sum ${at + 1} of $SUMS", color = Color(0xFFC9D6F0), fontSize = 14.sp)
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Text(sum.question + " = ", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
        androidx.compose.material3.Text(typed.ifEmpty { "?" }, color = Color(0xFFFFC23C), fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
    }
    Text(if (wrong) "Not quite. Try again." else "", color = Color(0xFFFFB4A8), fontSize = 14.sp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { key ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(SqueezeShape.Tile)
                        .background(if (key.isEmpty()) Color.Transparent else Color.White.copy(alpha = 0.12f))
                        .clickable(enabled = key.isNotEmpty(), role = Role.Button) { press(key) }
                        .semantics { if (key == "⌫") contentDescription = "Delete" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (key == "⌫") com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Erase, Color.White, 24.dp)
                    else androidx.compose.material3.Text(key, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
