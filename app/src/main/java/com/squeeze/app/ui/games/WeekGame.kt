package com.squeeze.app.ui.games

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Haptics
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.games.Count
import com.squeeze.core.games.WeekOption
import com.squeeze.core.games.WeekRun
import com.squeeze.core.games.WeekSkill
import com.squeeze.core.motion.BodyPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** The four numbers a choice moves. */
private class Body(val fat: Double, val muscle: Double, val energy: Double, val drive: Double)

private fun body(run: WeekRun) = Body(run.fat, run.muscle, run.energy, run.drive)

private sealed interface Page {
    class Asking(val options: List<WeekOption>) : Page
    class Answered(val before: Body) : Page
    class Learning(val skills: List<WeekSkill>) : Page
}

/** A choice every week and a body that follows it. The fastest way is seldom the one that lasts. */
@Composable
internal fun WeekGame(table: GameTable, onExit: () -> Unit) {
    val view = LocalView.current
    val woman = LocalFemaleCoach.current
    val run = remember { WeekRun(woman) }
    var page by remember { mutableStateOf<Page>(Page.Asking(emptyList())) }
    var now by remember { mutableStateOf(body(run)) }

    fun status() {
        table.status = "${held(run.score)} · Week ${held(run.week)}"
    }

    fun ask() {
        val card = run.ask()
        table.ask = card.question
        table.askMore = if (run.week == 1) "You are: ${tr(run.role.title)}" else ""
        table.say("")
        now = body(run)
        status()
        page = Page.Asking(listOf(card.first, card.second).shuffled())
    }
    LaunchedEffect(Unit) { ask() }

    GameFrame(
        table, onExit,
        controls = {
            when (val p = page) {
                is Page.Asking -> p.options.forEach { option ->
                    GameButton(option.text, quiet = true) {
                        val before = body(run)
                        run.choose(option)
                        now = body(run)
                        status()
                        table.ask = option.text
                        table.askMore = ""
                        table.say(option.outcome)
                        table.count(Count.BEST, run.week)
                        if (run.over) Haptics.confirm(view) else Haptics.tick(view)
                        page = Page.Answered(before)
                    }
                }
                is Page.Answered -> GameButton(if (run.over) "See how far you came" else "Next week") {
                    if (run.over) {
                        val fat = held("%.1f%%".format(java.util.Locale.ENGLISH, run.fat))
                        table.over(
                            GameOver(
                                run.score,
                                "You reached week ${held(run.week)} with $fat body fat. " + if (run.outOfEnergy) "Your energy ran out." else "Your drive ran out.",
                                "The fastest plan is the one you can finish. Look at your energy and your drive before every choice.",
                            ),
                        )
                    } else if (run.next()) {
                        table.ask = "Pick a skill"
                        table.askMore = "It stays with you until the end of the game"
                        table.say("")
                        status()
                        page = Page.Learning(run.skills())
                    } else {
                        ask()
                    }
                }
                is Page.Learning -> p.skills.forEach { skill ->
                    GameButton(skill.title, more = skill.line, quiet = true) {
                        run.learn(skill)
                        Haptics.tick(view)
                        ask()
                    }
                }
            }
        },
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            val before = (page as? Page.Answered)?.before
            val lean = WeekRun.LEANEST + if (woman) WeekRun.WOMAN_SHIFT else 0.0
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meter("Body fat", now.fat, before?.fat, ((now.fat - lean + 2) / 18).toFloat(), Modifier.weight(1f), fat = true)
                Meter("Muscle", now.muscle, before?.muscle, (now.muscle / 100).toFloat(), Modifier.weight(1f))
                Meter("Energy", now.energy, before?.energy, (now.energy / 100).toFloat(), Modifier.weight(1f), warn = true)
                Meter("Drive", now.drive, before?.drive, (now.drive / 100).toFloat(), Modifier.weight(1f), warn = true)
            }
            BodyPicture(woman, now, Modifier.weight(1f).padding(top = 10.dp))
        }
    }
}

@Composable
private fun Meter(label: String, value: Double, before: Double?, share: Float, modifier: Modifier, fat: Boolean = false, warn: Boolean = false) {
    val low = warn && value < 22
    val filled by animateFloatAsState(share.coerceIn(0f, 1f), tween(500), label = label)
    val change = if (before == null) 0.0 else value - before
    fun figure(v: Double) = if (fat) "%.1f".format(java.util.Locale.ENGLISH, v) else "${v.roundToInt()}"
    Column(modifier.clip(SqueezeShape.Tile).background(Color(0x3307101F)).padding(horizontal = 8.dp, vertical = 8.dp)) {
        Text(label, color = GamePale, fontSize = 12.sp, maxLines = 1)
        androidx.compose.material3.Text(
            held(figure(value.coerceAtLeast(0.0)) + if (fat) "%" else ""),
            color = if (low) GameBad else Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(5.dp).clip(SqueezeShape.Pill).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(filled).clip(SqueezeShape.Pill).background(if (low) GameBad else Color(0xFF6CB8FF)))
        }
        val moved = abs(change) >= if (fat) .05 else .5
        androidx.compose.material3.Text(
            if (moved) held((if (change > 0) "+" else "−") + figure(abs(change))) else "",
            color = if ((change > 0) != fat) GameGood else GameBad, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/** The coach at this body fat, dimmer as the energy goes. */
@Composable
private fun BodyPicture(woman: Boolean, now: Body, modifier: Modifier) {
    val context = LocalContext.current
    val file by androidx.compose.runtime.produceState<Pair<ByteArray, BodyPack>?>(null, woman) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.resources.openRawResource(if (woman) R.raw.stage_woman else R.raw.stage_man).use { it.readBytes() }
                bytes to BodyPack(bytes)
            }.getOrNull()?.takeIf { it.second.whole }
        }
    }
    val which = file?.second?.nearest(now.fat.toFloat())
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file, which) {
        val (bytes, pack) = file ?: return@LaunchedEffect
        val (from, long) = pack.place(which ?: return@LaunchedEffect)
        withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, from, long)?.asImageBitmap() }?.let { picture = it }
    }
    val light by animateFloatAsState((.55f + (now.energy.coerceIn(0.0, 60.0) / 60 * .45).toFloat()), tween(500), label = "light")
    val describe = tr("The coach's body follows your choices")
    Crossfade(picture, modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = describe }, tween(400), label = "body") { p ->
        if (p != null) {
            Image(
                p, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(light, light, light, 1f) }),
            )
        }
    }
}
