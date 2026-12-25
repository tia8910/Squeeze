package com.squeeze.app.ui.log

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.audio.CoachTalk
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.audio.SoundPrefs
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.KeepScreenOn
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.rememberHaptics
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.workout.HoldLine
import com.squeeze.core.workout.HoldTalk
import kotlinx.coroutines.delay

/** Time to get from the phone into the hold. */
private const val READY_MS = 6_000L

/**
 * A stopwatch inside a move that is held, such as a plank: six seconds to get into place, then
 * it counts up. A bell at the start of the range and three at its end are heard from the floor,
 * and the coach talks through it with the words for this kind of hold ([HoldTalk]). Stopping
 * hands the seconds to [onHeld].
 *
 * @param key a new set or move starts it fresh
 * @param onStart called as it starts, so a rest still counting does not ring over the hold
 */
@Composable
internal fun HoldTimer(exercise: String, key: String, seconds: IntRange, onStart: () -> Unit = {}, onHeld: (Int) -> Unit) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    // When the hold itself begins, on the phone's running clock; 0 while nothing runs.
    var begins by rememberSaveable(key) { mutableLongStateOf(0L) }
    var held by rememberSaveable(key) { mutableIntStateOf(0) }
    var now by remember(key) { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    val talk = remember(exercise) { HoldTalk.of(exercise) }
    // The coach's last words, on the screen too for a phone on silent.
    var line by remember(key) { mutableStateOf(talk.ready) }
    // Made on the first start: most cards are opened and never timed.
    val voice = remember { arrayOfNulls<VoiceGuide>(1) }
    DisposableEffect(Unit) { onDispose { voice[0]?.shutdown() } }
    fun say(said: HoldLine) {
        line = said
        // On Quiet the bells do the talking.
        if (SoundPrefs.talk(context) == CoachTalk.QUIET) return
        val coach = voice[0] ?: VoiceGuide(context).also { voice[0] = it }
        coach.say(said.text, force = true, ids = listOf(said.id))
    }

    if (begins == 0L) {
        Row(
            Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Ink.chip)
                .clickable(role = Role.Button) {
                    haptics.confirm()
                    now = SystemClock.elapsedRealtime()
                    begins = now + READY_MS
                    onStart()
                    say(talk.ready)
                }.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(LineIcons.Clock, size = 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(if (held > 0) "You held {0} seconds".fill(held) else "Stopwatch", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(if (held > 0) "Tap to time it again" else "The coach counts you in and talks you through it", color = Ink.sub, fontSize = 13.sp)
            }
            Text("Start", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(SqueezeShape.Pill).background(Color(0xFF1768FF)).padding(horizontal = 18.dp, vertical = 10.dp))
        }
        return
    }

    KeepScreenOn()
    LaunchedEffect(begins) {
        var before = SystemClock.elapsedRealtime() - begins
        while (true) {
            now = SystemClock.elapsedRealtime()
            val at = now - begins
            fun passed(ms: Long) = before < ms && at >= ms
            when {
                // Three beats lead into the hold.
                passed(-3_000L) -> GymSounds.play(context, GymSound.COUNTDOWN)
                passed(0L) -> haptics.confirm()
                passed(seconds.last * 1000L) -> {
                    GymSounds.play(context, GymSound.BELL_THREE)
                    haptics.confirm()
                }
                passed(seconds.first * 1000L) -> {
                    GymSounds.play(context, GymSound.BELL)
                    haptics.confirm()
                }
            }
            // Each second is looked at once, however late the screen draws it.
            if (at >= 0 && at / 1000 != before / 1000) talk.lineAt((at / 1000).toInt(), seconds)?.let(::say)
            before = at
            delay(50)
        }
    }
    val run = now - begins
    val ready = run < 0
    val count = if (ready) ((-run + 999) / 1000).toInt() else (run / 1000).toInt()
    val color = when {
        ready -> Color(0xFFFFD84A)
        count >= seconds.first -> Ink.good
        else -> Color(0xFF36A0FF)
    }
    val track = Ink.line
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Ink.chip).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 10.dp.toPx()
                val part = if (ready) -run / READY_MS.toFloat() else run / (seconds.last * 1000f)
                val corner = Offset(w / 2, w / 2)
                val box = Size(size.width - w, size.height - w)
                drawArc(track, 0f, 360f, false, corner, box, style = Stroke(w))
                drawArc(color, -90f, 360f * part.coerceIn(0f, 1f), false, corner, box, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.Text("$count", color = Ink.text, fontSize = 60.sp, lineHeight = 64.sp, fontFamily = Outfit, fontWeight = FontWeight.Light)
                Text(if (ready) "Get ready" else "seconds", color = Ink.sub, fontSize = 14.sp)
            }
        }
        Text(
            line.text,
            color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
        )
        Text(
            if (ready) "Cancel" else "Stop",
            color = if (ready) Ink.text else Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            // Wide and tall: it is reached for from the floor.
            modifier = Modifier.fillMaxWidth().clip(SqueezeShape.Pill).background(if (ready) Ink.line else Color(0xFF1768FF))
                .clickable(role = Role.Button) {
                    haptics.confirm()
                    val got = ((SystemClock.elapsedRealtime() - begins) / 1000).toInt()
                    begins = 0L
                    if (got <= 0) voice[0]?.stop()
                    if (got > 0) {
                        held = got
                        say(HoldTalk.DONE)
                        onHeld(got)
                    }
                }.padding(vertical = 16.dp),
        )
    }
}

private fun String.fill(n: Int) = com.squeeze.app.i18n.tr(this).replace("{0}", "\u2066$n\u2069")
