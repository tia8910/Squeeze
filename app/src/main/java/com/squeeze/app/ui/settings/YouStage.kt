package com.squeeze.app.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.R
import com.squeeze.app.i18n.Translator
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.achievements.AchievementsViewModel
import com.squeeze.app.ui.achievements.iconOf
import com.squeeze.app.ui.achievements.isGold
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.PhotoScreen
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.composition.MyPictureViewModel
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.bodycomp.GoalPlanner
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val Night = Color(0xFF061433)
private val Light = Color(0xFF6CB8FF)
private val Pale = Color(0xFFDBE7FF)

/** Widens this past the page's side margin of [side], to the edges of the screen. */
internal fun Modifier.bleed(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx() * 2
    val wide = constraints.maxWidth + extra
    val placed = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, placed.height) { placed.place(-extra / 2, 0) }
}

private fun shortDay(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMMM", Translator.formatLocale()))

private fun points(v: Double): String = if (abs(v - v.roundToInt()) < 0.05) "${v.roundToInt()}" else "%.1f".format(java.util.Locale.ENGLISH, v)

/**
 * The top of You: the coach, or the user's own picture, beside a road of light that ends at the
 * goal. Dragging the plate moves the goal, its date and the stops on the way together. The stage is
 * dark in both looks, and nothing on it moves by itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YouStage(
    goal: Goal,
    target: Double?,
    current: Double?,
    targetEpochDay: Long?,
    sex: Sex,
    teen: Boolean,
    lowest: Int,
    onName: () -> Unit,
    onGoal: (Goal) -> Unit,
    onTarget: (Double, Long) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val nick by com.squeeze.app.data.settings.Nickname.flow(context).collectAsStateWithLifecycle()
    val today = LocalDate.now().toEpochDay()
    val highest = (current?.let { max(ceil(it) + 5, (target ?: 0.0)) } ?: 40.0).coerceIn(lowest + 7.0, 40.0).toInt()
    var t by remember(target, lowest) { mutableFloatStateOf((target ?: min(lowest + 7.0, current ?: 40.0)).toFloat()) }
    val fat = t.roundToInt().coerceIn(min(lowest, t.roundToInt()), max(highest, t.roundToInt()))
    // The saved date until the plate is moved; after that, a date the body can keep up with.
    val moved = target == null || fat != target.roundToInt()
    fun dayFor(f: Int): Long = if (current == null) {
        targetEpochDay?.takeIf { it > today } ?: (today + 84)
    } else if (abs(current - f) < 0.5) {
        today + 84
    } else {
        today + 7L * GoalPlanner.steadyWeeks(current, f.toDouble(), sex)
    }
    val day = if (moved) dayFor(fat) else targetEpochDay
    val holding = current != null && abs(current - fat) < 0.5

    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp)).background(Night)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(400.dp).clipToBounds()) {
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val across = maxWidth
            // He stands away from the words: on the left in Arabic, on the right in English.
            val centre = (across * 0.25f).coerceAtLeast(98.dp)
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val x = { f: Float -> if (rtl) f else w - f }
                drawRect(
                    Brush.radialGradient(
                        0f to Color(0xFF1C5FE0), 0.5f to Color(0xFF0E3488), 1f to Night,
                        center = Offset(x(centre.toPx() + 20.dp.toPx()), size.height * 0.46f), radius = size.height * 0.92f,
                    ),
                )
                // Higher up the stage the lower the goal: the road climbs.
                val climb = ((fat - lowest).toFloat() / (highest - lowest).coerceAtLeast(1)).coerceIn(0f, 1f)
                // On a narrow phone it ends short of the number.
                val end = Offset(min(centre.toPx() + 112.dp.toPx(), w - 190.dp.toPx()), 74.dp.toPx() + 80.dp.toPx() * climb)
                val road = Path().apply {
                    moveTo(x(w + 10.dp.toPx()), size.height + 20.dp.toPx())
                    cubicTo(
                        x(w * 0.66f), size.height - 20.dp.toPx(),
                        x(end.x + (w - end.x) * 0.62f), end.y + 170.dp.toPx(),
                        x(end.x), end.y,
                    )
                }
                val at = Offset(x(end.x), end.y)
                drawPath(road, Light.copy(alpha = 0.15f), style = Stroke(32.dp.toPx(), cap = StrokeCap.Round))
                drawPath(
                    road,
                    Brush.linearGradient(listOf(Light.copy(alpha = 0f), Color(0xFFE4F2FF)), start = Offset(x(w), size.height), end = at),
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                )
                drawCircle(Light.copy(alpha = 0.3f), 18.dp.toPx(), at)
                drawCircle(Color.White, 7.dp.toPx(), at)
            }
            Figure(centre, rtl, teen)
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(130.dp)
                    .background(Brush.verticalGradient(listOf(Night.copy(alpha = 0f), Night.copy(alpha = 0.85f), Night))),
            )
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    nick?.let { tr("Hi") + (if (Translator.arabic) "، " else ", ") + it } ?: tr("What should I call you?"),
                    color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                StageChip(if (nick == null) "Add" else "Edit", onName)
            }
            Column(Modifier.padding(start = 22.dp, top = 82.dp).widthIn(max = (across - centre - 120.dp).coerceAtLeast(150.dp))) {
                Text("Your goal", color = Pale, style = MaterialTheme.typography.bodyMedium)
                if (teen) {
                    Text("Grow strong", color = Color.White, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Light)
                } else {
                    androidx.compose.material3.Text(
                        "\u2066$fat%\u2069", color = Color.White, fontSize = 72.sp, lineHeight = 78.sp,
                        fontFamily = Outfit, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false,
                    )
                    Text(
                        when {
                            target == null -> tr("Slide to set your target")
                            holding -> tr("Hold {0}%").replace("{0}", "\u2066$fat\u2069")
                            day != null && day > today -> shortDay(day)
                            else -> tr("Drag the plate to set a new date")
                        },
                        color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    )
                    if (target != null && day != null && day > today && !holding) {
                        Text(
                            tr("Weeks to go: {0}").replace("{0}", "\u2066${ceil((day - today) / 7.0).toInt()}\u2069"),
                            color = Pale, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Box(Modifier.padding(top = 12.dp)) { StageChip("Date and weight", onMore) }
            }
        }
        Column(Modifier.padding(horizontal = 22.dp)) {
            if (teen) {
                Text(
                    "Teen program: skill, strength and good habits. No body fat target.",
                    color = Pale, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 16.dp),
                )
            } else {
                // Today's side first and the lowest target at the far end, so the plate moves toward the goal.
                val low = min(lowest, fat)
                val high = max(highest, fat)
                val says = "$fat%"
                Slider(
                    value = (high + low - fat).toFloat(),
                    onValueChange = { t = (high + low - it).roundToInt().toFloat() },
                    onValueChangeFinished = {
                        val f = t.roundToInt()
                        if (target == null || f != target.roundToInt() || (targetEpochDay ?: 0) <= today) onTarget(f.toDouble(), dayFor(f))
                    },
                    valueRange = low.toFloat()..high.toFloat(),
                    steps = (high - low - 1).coerceAtLeast(0),
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = tr("Your target body fat")
                        stateDescription = says
                    },
                    thumb = { Image(painterResource(R.drawable.steel_plate_still), contentDescription = null, modifier = Modifier.size(46.dp)) },
                    track = { Road(low, high, fat, current) },
                )
                if (current != null && !holding && day != null && day > today) {
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 16.dp)) {
                        // Every whole step there is, up to four stops.
                        val legs = min(3, max(1, abs(current - fat).roundToInt()))
                        for (i in 0..legs) {
                            val v = current + (fat - current) * i / legs
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                androidx.compose.material3.Text("\u2066${points(v)}%\u2069", color = Color.White, fontFamily = Outfit, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (i == 0) tr("Today") else shortDay(today + (day - today) * i / legs),
                                    color = Pale, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    Box(Modifier.height(14.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // The teen program: grow or hold, no cut.
            val shown = if (teen) TeenUi.safe(goal) else goal
            (if (teen) listOf(Goal.RECOMP to "Maintain", Goal.HYPERTROPHY to "Build") else listOf(Goal.CUT to "Cut", Goal.RECOMP to "Recomp", Goal.HYPERTROPHY to "Build")).forEach { (g, label) ->
                val on = shown == g
                Text(
                    label, color = if (on) Color.White else Pale, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clip(SqueezeShape.Tile).background(if (on) Color(0xFF1768FF) else Color.White.copy(alpha = 0.09f))
                        .clickable(role = Role.Tab) { onGoal(g) }.semantics { selected = on }.padding(vertical = 13.dp, horizontal = 4.dp),
                )
            }
        }
    }
}

/** The coach, the man or the woman, or the user's own picture where they put it on the home. */
@Composable
private fun Figure(centre: Dp, rtl: Boolean, teen: Boolean, pictures: MyPictureViewModel = hiltViewModel()) {
    val female = LocalFemaleCoach.current
    // The app shows teens no read of their body, so the coach stands there for them.
    LaunchedEffect(female, teen) { if (!teen) pictures.sync(female) }
    val state by pictures.state.collectAsStateWithLifecycle()
    val own = state.look.takeIf { !teen }
    if (state.waiting && !teen) return
    if (own != null) PhotoScreen()
    val painter = if (own != null) {
        remember(own) { BitmapPainter(own.figure.asImageBitmap()) }
    } else {
        painterResource(if (female) R.drawable.coach_f_scan_line_still else R.drawable.coach_scan_line_still)
    }
    val tall = if (own != null) 420.dp else if (female) 440.dp else 480.dp
    val middle = if (own != null) 0.5f else if (female) 0.51f else 0.525f
    Image(
        painter, contentDescription = null, contentScale = ContentScale.FillBounds,
        // Taller than the stage, so he is measured on his own terms; the stage's foot fades him out.
        modifier = Modifier.layout { measurable, constraints ->
            val h = tall.roundToPx()
            val w = h * 9 / 16
            val placed = measurable.measure(Constraints.fixed(w, h))
            val at = centre.roundToPx()
            val x = if (rtl) at - (w * middle).toInt() else constraints.maxWidth - at - (w * middle).toInt()
            layout(constraints.maxWidth, constraints.maxHeight) { placed.place(x, 22.dp.roundToPx()) }
        },
    )
}

@Composable
private fun StageChip(text: String, onClick: () -> Unit) {
    Text(
        text, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.15f)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    )
}

/** The slider's track: lit from where the body is today to the plate. */
@Composable
private fun Road(low: Int, high: Int, fat: Int, current: Double?) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val r = CornerRadius(size.height / 2)
        val span = (high - low).coerceAtLeast(1).toFloat()
        val x = { v: Double -> (((high - v) / span).toFloat().coerceIn(0f, 1f)).let { if (rtl) 1f - it else it } * size.width }
        drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = r)
        val from = x(current ?: high.toDouble())
        val to = x(fat.toDouble())
        drawRoundRect(Light, Offset(min(from, to), 0f), Size(abs(from - to), size.height), r)
        if (current != null) drawCircle(Color.White, size.height * 0.75f, Offset(from.coerceIn(size.height, size.width - size.height), size.height / 2))
    }
}

/**
 * The level as a barbell: five plates a side, one more for each fifth of the way to the next level.
 * The plates slide on once when the page opens.
 */
@Composable
internal fun LoadedBar(title: String, line: String, foot: String, fraction: Float) {
    val still = rememberReducedMotion()
    // A hair over, so four of five sessions is four plates whatever the rounding.
    val plates = (fraction.coerceIn(0f, 1f) * 5 + 0.001f).toInt()
    val on = remember { Animatable(if (still) plates.toFloat() else 0f) }
    LaunchedEffect(plates) {
        if (still) on.snapTo(plates.toFloat()) else on.animateTo(plates.toFloat(), tween(260 + 170 * plates, easing = FastOutSlowInEasing))
    }
    val empty = Ink.line
    BrandCard(Modifier.fillMaxWidth()) {
        Text(title, color = Ink.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(line, color = Ink.sub, style = MaterialTheme.typography.bodyMedium)
        Canvas(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp).widthIn(max = 420.dp).fillMaxWidth().height(118.dp)) {
            val mid = size.height / 2
            val steel = Brush.verticalGradient(listOf(Color(0xFFF4F7FB), Color(0xFF9AA6B8), Color(0xFF5F6C82)), startY = mid - 16.dp.toPx(), endY = mid + 16.dp.toPx())
            val inner = size.width * 0.205f
            val plate = 14.dp.toPx()
            val step = 16.dp.toPx()
            val heights = listOf(1f, 0.93f, 0.84f, 0.73f, 0.61f)
            fun left(i: Int, right: Boolean) = if (right) size.width / 2 + inner + step * i else size.width / 2 - inner - plate - step * i
            for (right in listOf(false, true)) for (i in 0..4) {
                val h = size.height * heights[i]
                drawRoundRect(
                    empty, Offset(left(i, right), mid - h / 2), Size(plate, h), CornerRadius(5.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))),
                )
            }
            drawRoundRect(steel, Offset(0f, mid - 6.dp.toPx()), Size(size.width, 12.dp.toPx()), CornerRadius(6.dp.toPx()))
            for (right in listOf(false, true)) {
                val x = if (right) size.width / 2 + inner - 10.dp.toPx() else size.width / 2 - inner + 2.dp.toPx()
                drawRoundRect(steel, Offset(x, mid - 16.dp.toPx()), Size(8.dp.toPx(), 32.dp.toPx()), CornerRadius(3.dp.toPx()))
                for (i in 0..4) {
                    val p = (on.value - i).coerceIn(0f, 1f)
                    if (p == 0f) continue
                    val h = size.height * heights[i]
                    val away = (1f - p) * 60.dp.toPx() * if (right) 1 else -1
                    drawRoundRect(
                        (if (i % 2 == 0) Color(0xFF1768FF) else Color(0xFF0B3FB5)).copy(alpha = p),
                        Offset(left(i, right) + away, mid - h / 2), Size(plate, h), CornerRadius(5.dp.toPx()),
                    )
                    drawRoundRect(
                        Color.White.copy(alpha = 0.35f * p),
                        Offset(left(i, right) + away + 2.5.dp.toPx(), mid - h / 2 + 4.dp.toPx()), Size(3.dp.toPx(), h - 8.dp.toPx()), CornerRadius(1.5.dp.toPx()),
                    )
                }
            }
        }
        Text(foot, color = Ink.sub, style = MaterialTheme.typography.bodySmall)
    }
}

/** The three numbers the plan is built on, stamped on one steel plate. A tap changes any of them. */
@Composable
internal fun SteelPlate(
    heightCm: Double?,
    birthYear: Int?,
    sex: Sex?,
    saved: Boolean,
    onHeight: () -> Unit,
    onBirthYear: () -> Unit,
    onSex: () -> Unit,
) {
    Column {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(SqueezeShape.Card)
                .background(Brush.linearGradient(0f to Color(0xFFEEF2F7), 0.45f to Color(0xFFB9C3D2), 0.7f to Color(0xFFE3E8EF), 1f to Color(0xFFA6B1C2)))
                .border(1.dp, Brush.verticalGradient(listOf(Color.White, Color(0xFF7F8BA0))), SqueezeShape.Card),
        ) {
            Stamp("Height", heightCm?.let { "${it.toInt()} cm" } ?: "·", onHeight, Modifier.weight(1f))
            Groove()
            Stamp("Age", birthYear?.let { "${LocalDate.now().year - it}" } ?: "·", onBirthYear, Modifier.weight(1f))
            Groove()
            Stamp("Sex", when (sex) { Sex.MALE -> "Man"; Sex.FEMALE -> "Woman"; null -> "·" }, onSex, Modifier.weight(1f))
        }
        Text(
            if (saved) "✓ Saved" else "Tap any number to change it",
            color = if (saved) Ink.good else Ink.sub, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
            fontWeight = if (saved) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun Groove() {
    Row(Modifier.fillMaxHeight()) {
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF8995AA)))
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFF3F6FA)))
    }
}

@Composable
private fun Stamp(label: String, value: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        // The same height for all three, whatever the letters in them.
        modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(label, color = Color(0xFF22345C), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Text(value, color = Color(0xFF0A1C40), fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Four awards on a shelf: the newest earned, then the ones closest to being earned, waiting pale. */
@Composable
internal fun AwardShelf(onOpen: () -> Unit, viewModel: AchievementsViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val list by viewModel.list.collectAsStateWithLifecycle()
    val shown = remember(list) {
        val all = list.orEmpty()
        val earned = all.filter { it.earned }.sortedByDescending { it.earnedOn }.take(3)
        earned + all.filter { !it.earned }.sortedByDescending { it.progress.toDouble() / it.target }.take(4 - earned.size)
    }
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(start = 14.dp, end = 14.dp, top = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your awards", color = Ink.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("All", color = Ink.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(top = 14.dp, bottom = 10.dp)) {
            shown.forEach { a ->
                Column(Modifier.weight(1f).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PremiumIcon(iconOf(a), size = 52.dp, gold = a.earned && isGold(a), modifier = Modifier.alpha(if (a.earned) 1f else 0.38f))
                    Text(
                        a.title, color = if (a.earned) Ink.text else Ink.sub, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(SqueezeShape.Pill).background(Brush.verticalGradient(listOf(Color(0xFFDDE4EE), Color(0xFF97A3B6)))))
    }
}

/** One full width card in a colour of its own. */
@Composable
internal fun WideCard(icon: ImageVector, title: String, line: String, fill: Brush, ink: Color, gold: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(fill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(icon, size = 46.dp, gold = gold)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(line, color = ink, style = MaterialTheme.typography.bodyMedium)
        }
        com.squeeze.app.ui.components.Chevron(ink.copy(alpha = 0.7f))
    }
}
