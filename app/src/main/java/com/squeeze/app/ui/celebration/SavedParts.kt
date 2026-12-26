package com.squeeze.app.ui.celebration

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.ProPreview
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PlateOrb
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.rememberReduceMotion
import com.squeeze.app.ui.components.tabSize
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.app.ui.training.MoveThumb
import com.squeeze.app.ui.training.dayShort
import com.squeeze.core.brain.SavedRoad
import com.squeeze.core.brain.SavedWords
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

// The page follows the app's light or dark look. The photo at the top is film, dark in both.
private val dark: Boolean @Composable get() = LocalIsDarkTheme.current
internal val SavedGround: Color @Composable get() = if (dark) Color(0xFF07101F) else Brand.Ground
internal val SavedInk: Color @Composable get() = if (dark) Color.White else Brand.Navy
internal val SavedSoft: Color @Composable get() = if (dark) Color(0xFFC9D6F0) else Brand.Sub
private val Quiet: Color @Composable get() = if (dark) Color(0xFF9FB0D0) else Brand.Muted
private val Pale: Color @Composable get() = if (dark) GlowPale else Ink.accent
private val GlowPale = Color(0xFF8DC6FF)
private val DoorInk = Color(0xFF33415F)

/**
 * The way from the first reading to the goal, with today on it. A finger along it shows about where
 * each week lands. The line falls or rises as the goal does.
 */
@Composable
internal fun SavedRoadCard(road: SavedRoad, goalDay: String) {
    var week by remember(road) { mutableIntStateOf(0) }
    val down = road.target < road.start
    val said = if (week == 0) "Today, ${one(road.now)}%" else "Week $week, about ${one(road.after(week))}%"
    val rail = if (dark) Color(0xFF24457F) else Color(0xFFBFD0EE)
    val pole = if (dark) Color(0xFFFFF0B8) else Color(0xFFA87721)
    val blue = if (dark) Brand.Blue else Brand.BlueLight
    val dot = if (dark) Color.White else Brand.Navy
    Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your road", color = SavedInk, fontSize = 19.sp, fontFamily = Outfit, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(said, color = Pale, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            // The road is drawn from the left, start to goal, in every language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // Where a finger at x points, in weeks from today. Left of today there is nothing to pick.
            fun weekAt(x: Float, width: Float): Int {
                val along = ((x / width - road.at) / (1f - road.at).coerceAtLeast(0.05f)).coerceIn(0f, 1f)
                return (along * road.weeks).roundToInt()
            }
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(96.dp)
                    .pointerInput(road) { detectTapGestures { week = weekAt(it.x, size.width.toFloat()) } }
                    .pointerInput(road) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            week = weekAt(change.position.x, size.width.toFloat())
                        }
                    }
                    .semantics {
                        contentDescription = tr("Your road")
                        stateDescription = tr(said)
                        progressBarRangeInfo = ProgressBarRangeInfo(week.toFloat(), 0f..road.weeks.toFloat(), (road.weeks - 1).coerceAtLeast(0))
                        setProgress { week = it.roundToInt().coerceIn(0, road.weeks); true }
                    },
            ) {
                val edge = 14.dp.toPx()
                val flag = 44.dp.toPx()
                val span = size.height - flag - 26.dp.toPx()
                fun at(p: Float): Offset {
                    val e = Math.pow(p.toDouble(), 0.82).toFloat()
                    return Offset(edge + p * (size.width - edge * 2), if (down) flag * 0.45f + e * (span + flag * 0.55f) else size.height - 13.dp.toPx() - e * span)
                }
                fun line(from: Float, to: Float) = Path().apply {
                    val n = 40
                    for (i in 0..n) at(from + (to - from) * i / n).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
                }
                val width = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                val here = road.at + (1f - road.at) * week / road.weeks
                drawPath(line(0f, 1f), rail, style = width)
                if (here > 0.005f) drawPath(line(0f, here), Brand.BlueLight, style = width)
                // The goal, with its flag.
                val end = at(1f)
                drawLine(pole, end, end.copy(y = end.y - flag), 3.dp.toPx(), StrokeCap.Round)
                val wave = 28.dp.toPx()
                val tall = 18.dp.toPx()
                drawPath(
                    Path().apply {
                        moveTo(end.x, end.y - flag)
                        lineTo(end.x - wave, end.y - flag)
                        lineTo(end.x - wave * 0.75f, end.y - flag + tall / 2)
                        lineTo(end.x - wave, end.y - flag + tall)
                        lineTo(end.x, end.y - flag + tall)
                        close()
                    },
                    Brand.Gold,
                )
                if (week > 0) drawCircle(dot, 5.dp.toPx(), at(road.at))
                drawCircle(dot, 13.dp.toPx(), at(here))
                drawCircle(blue, 7.dp.toPx(), at(here))
            }
            Row(Modifier.padding(top = 2.dp)) {
                Text("${one(road.start)}% at the start", color = Quiet, fontSize = 13.sp, textAlign = TextAlign.Left, modifier = Modifier.weight(1f).padding(end = 8.dp))
                Text("${one(road.target)}% by $goalDay", color = Quiet, fontSize = 13.sp)
            }
            }
    }
}

private fun one(v: Double) = "%.1f".format(java.util.Locale.ENGLISH, v).removeSuffix(".0")

/** How far the doors are open, 0 to 1, and the one way they move. */
internal class Doors(open: Boolean) {
    val part = Animatable(if (open) 1f else 0f)
}

/**
 * The week behind steel doors. Closed, a plate slides them apart; open, the nearest training day is
 * there whole and the days after it are gold with a lock, or simply there for a Pro member.
 */
@Composable
internal fun WeekVault(
    words: SavedWords,
    preview: ProPreview,
    day: ProPreview.DayOne,
    teen: Boolean,
    pro: Boolean,
    open: Boolean,
    doors: Doors,
    onOpened: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Sheet)
            .background(if (dark) Brush.verticalGradient(listOf(Color(0xFF0E2F78), Brand.Navy)) else Brush.verticalGradient(listOf(Brand.Card, Brand.Card)))
            .border(1.dp, if (dark) GlowPale.copy(alpha = 0.28f) else Brand.Line, SqueezeShape.Sheet),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
            Text(words.weekTitle, color = SavedInk, fontSize = 19.sp, fontFamily = Outfit, fontWeight = FontWeight.SemiBold)
            Text(words.weekLine, color = SavedSoft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Box(Modifier.padding(horizontal = 10.dp).fillMaxWidth().clip(SqueezeShape.Card).background(if (dark) Color(0xFF071634) else Brand.Ice)) {
            // Not read out until the doors are open.
            Box(if (open) Modifier else Modifier.clearAndSetSemantics { }.graphicsLayer { alpha = if (doors.part.value > 0f) 1f else 0f }) {
                DayInside(preview, day, teen, pro)
            }
            if (!open) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { SteelDoors(words, doors) }
        }
        if (!open) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { SlideToOpen(doors, onOpened) }
        } else {
            Text(
                when {
                    pro -> "Every day is planned, with the weight for each set."
                    teen -> "Pro opens the other days and the weight for every set."
                    else -> "This day is yours to see. Pro opens the others, the weight for every set and all your meals."
                },
                color = SavedSoft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun DayInside(preview: ProPreview, day: ProPreview.DayOne, teen: Boolean, pro: Boolean) {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(day.title.substringAfter(", "), color = SavedInk, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                val n = day.moves.size
                Text(if (n > 0) "${day.minutes} min, $n " + (if (n == 1) "exercise" else "exercises") else "${day.minutes} min", color = SavedSoft, fontSize = 13.sp)
            }
            Text(if (day.today) "Today" else FULL[day.day], color = Pale, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        day.moves.take(2).forEach { (name, detail) ->
            Inside(name, detail) { MoveThumb(name, 50.dp) }
        }
        if (preview.calories != null && preview.protein != null) {
            Inside(
                "Today's food",
                // Under 18 the plan is about eating enough, not about a number of calories.
                if (teen) "Enough to train and grow" else "%,d kcal, %d g protein".format(java.util.Locale.ENGLISH, preview.calories, preview.protein),
            ) { PremiumIcon(LineIcons.Fuel, size = 46.dp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            day.rest.forEach { (d, rest) ->
                val gold = !pro && !rest
                Column(
                    Modifier.weight(1f).heightIn(min = 60.dp).clip(SqueezeShape.Chip)
                        .background(if (gold) Brush.verticalGradient(listOf(Color(0xFFE8BF62), Color(0xFFA87721))) else Brush.verticalGradient(if (dark) listOf(Color(0x2936A0FF), Color(0x1F36A0FF)) else listOf(Brand.Card, Brand.Card))),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val ink = if (gold) Color(0xFF2A1C05) else SavedSoft
                    androidx.compose.material3.Text(dayShort(d), color = ink, fontSize = tabSize(13f), fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
                    if (gold) {
                        Icon(LineIcons.Lock, contentDescription = tr("Locked"), tint = ink, modifier = Modifier.padding(top = 3.dp).size(15.dp))
                    } else {
                        Text(if (rest) "Rest" else "Train", color = ink, fontSize = tabSize(11.5f), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private val FULL = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

@Composable
private fun Inside(title: String, detail: String, picture: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(if (dark) Color.White.copy(alpha = 0.06f) else Brand.Card).padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) { picture() }
        Column(Modifier.padding(start = 11.dp)) {
            Text(title, color = SavedInk, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = SavedSoft, fontSize = 13.sp)
        }
    }
}

/** Two brushed steel doors that part from the middle, with light between them as they do. */
@Composable
private fun BoxScope.SteelDoors(words: SavedWords, doors: Doors) {
    BoxWithConstraints(Modifier.matchParentSize().clipToBounds()) {
        val whole = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val glow = sin(PI.toFloat() * doors.part.value.coerceIn(0f, 1f)).coerceAtLeast(0f)
            if (glow > 0.01f) {
                val r = size.height * 0.62f
                drawCircle(Brush.radialGradient(listOf(GlowPale.copy(alpha = 0.75f * glow), Color.Transparent), center, r), r, center)
            }
        }
        Door(words, whole, left = true, doors)
        Door(words, whole, left = false, doors)
    }
}

@Composable
private fun BoxScope.Door(words: SavedWords, whole: Dp, left: Boolean, doors: Doors) {
    Box(
        Modifier
            .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
            .width(whole / 2)
            .fillMaxHeight()
            .graphicsLayer {
                translationX = size.width * 1.02f * doors.part.value * (if (left) -1f else 1f)
                clip = true
            }
            .drawWithCache {
                val steel = Brush.linearGradient(
                    0f to Color(0xFF7D899F), 0.34f to Color(0xFFC6CEDB), 0.58f to Color(0xFF8F9AB0), 0.78f to Color(0xFFDFE5EE), 1f to Color(0xFF77839A),
                    start = Offset.Zero, end = Offset(size.width, size.height * 0.35f),
                )
                val inner = if (left) size.width else 0f
                val shade = 26.dp.toPx()
                val fold = if (left) {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color(0x590A142D)), startX = size.width - shade, endX = size.width)
                } else {
                    Brush.horizontalGradient(listOf(Color(0x470A142D), Color.Transparent), startX = 0f, endX = shade)
                }
                val hair = 1.dp.toPx()
                onDrawBehind {
                    drawRect(steel)
                    // The brushing: fine lines, light then dark.
                    var x = 0f
                    while (x < size.width) {
                        drawRect(Color.White.copy(alpha = 0.055f), Offset(x, 0f), Size(hair, size.height))
                        drawRect(Color.Black.copy(alpha = 0.05f), Offset(x + hair, 0f), Size(hair, size.height))
                        x += hair * 4.5f
                    }
                    drawRect(fold)
                    drawRect(if (left) Color(0xFF3B465C) else Color(0xFFEEF3FA), Offset(if (left) inner - hair * 1.5f else 0f, 0f), Size(hair * 1.5f, size.height))
                    // Bolts in the outer corners.
                    val b = 5.5.dp.toPx()
                    val e = 20.dp.toPx()
                    listOf(e, size.height - e).forEach { y ->
                        val c = Offset(if (left) e else size.width - e, y)
                        drawCircle(Brush.radialGradient(0f to Color.White, 0.55f to Color(0xFF7B869B), 1f to Color(0xFF3D475B), center = c - Offset(b * 0.3f, b * 0.4f), radius = b * 1.3f), b, c)
                    }
                }
            },
    ) {
        // One stamp across both doors: each shows its own half.
        Column(
            Modifier
                .align(if (left) Alignment.CenterStart else Alignment.CenterEnd)
                .wrapContentWidth(if (left) Alignment.Start else Alignment.End, unbounded = true)
                .width(whole)
                .then(if (left) Modifier else Modifier.clearAndSetSemantics { }),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.7f), Offset(0f, 2.5f), 0.5f)
            androidx.compose.material3.Text(
                tr(words.doorTitle), color = DoorInk, fontSize = 30.sp, fontFamily = Outfit, fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(shadow = shadow), maxLines = 1,
            )
            androidx.compose.material3.Text(
                tr(words.doorLine), color = DoorInk, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                style = androidx.compose.ui.text.TextStyle(shadow = shadow, textDirection = androidx.compose.ui.text.style.TextDirection.Content), modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** The plate that opens the doors. Let go before the middle and it rolls back. */
@Composable
private fun SlideToOpen(doors: Doors, onOpened: () -> Unit) {
    val scope = rememberCoroutineScope()
    val plate = 66.dp
    val label = tr("Slide to open your week")
    BoxWithConstraints(
        Modifier.padding(10.dp).fillMaxWidth().height(78.dp).clip(SqueezeShape.Pill)
            .background(Color(0xFF050F27)).border(1.dp, Color.White.copy(alpha = 0.14f), SqueezeShape.Pill)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                onClick(label) { onOpened(); true }
            },
    ) {
        val way = with(LocalDensity.current) { (maxWidth - plate - 12.dp).toPx() }.coerceAtLeast(1f)
        Canvas(Modifier.fillMaxSize()) {
            val p = doors.part.value.coerceIn(0f, 1f)
            if (p > 0f) drawRect(Brush.horizontalGradient(listOf(Color(0x331768FF), Color(0xBF36A0FF))), size = Size(72.dp.toPx() + p * way, size.height))
        }
        Text(
            "Slide to open", color = Color(0xFFDBE8FF), fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.Center).padding(start = 64.dp).graphicsLayer { alpha = (1f - doors.part.value * 2.2f).coerceIn(0f, 1f) },
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp)
                .size(plate)
                .graphicsLayer {
                    translationX = doors.part.value * way
                    rotationZ = doors.part.value * 360f
                }
                .draggable(
                    rememberDraggableState { d -> scope.launch { doors.part.snapTo((doors.part.value + d / way).coerceIn(0f, 1f)) } },
                    Orientation.Horizontal,
                    onDragStopped = { speed ->
                        if (doors.part.value > 0.45f || speed > 1_400f) onOpened() else doors.part.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 300f))
                    },
                ),
        ) { PlateOrb(open = false, size = plate) }
    }
}

/** Body fat counting up to where it is, once. */
@Composable
internal fun CountedNumber(to: Double) {
    val still = rememberReduceMotion()
    val run = remember { Animatable(if (still) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(to) { if (!still) run.animateTo(1f, tween(1_300, delayMillis = 350, easing = LinearOutSlowInEasing)) }
    androidx.compose.material3.Text(
        "%.1f".format(java.util.Locale.ENGLISH, to * run.value),
        color = Color.White, fontSize = 88.sp, lineHeight = 88.sp, letterSpacing = (-4).sp, fontFamily = Outfit, fontWeight = FontWeight.Light,
        maxLines = 1, softWrap = false, modifier = Modifier.semantics { contentDescription = "%.1f%%".format(java.util.Locale.ENGLISH, to) },
    )
}

/** A line of light that reads the body once, top to bottom, as the screen arrives. */
@Composable
internal fun BoxScope.ScanLight() {
    if (rememberReduceMotion()) return
    val run = remember { Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { run.animateTo(1f, tween(1_600, delayMillis = 250, easing = FastOutSlowInEasing)) }
    Canvas(Modifier.matchParentSize()) {
        val p = run.value
        if (p <= 0f || p >= 1f) return@Canvas
        val y = size.height * (0.12f + 0.8f * p)
        val a = (sin(PI.toFloat() * p) * 1.6f).coerceIn(0f, 1f)
        val glow = 26.dp.toPx()
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Brand.BlueLight.copy(alpha = 0.34f * a), Color.Transparent), startY = y - glow, endY = y + glow),
            Offset(0f, y - glow), Size(size.width, glow * 2),
        )
        drawRect(
            Brush.horizontalGradient(listOf(Color.Transparent, Brand.BlueLight.copy(alpha = a), Color.White.copy(alpha = a), Brand.BlueLight.copy(alpha = a), Color.Transparent)),
            Offset(0f, y - 1.dp.toPx()), Size(size.width, 2.dp.toPx()),
        )
    }
}
