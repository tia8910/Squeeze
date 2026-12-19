package com.squeeze.app.ui.composition

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** The pose photos, decoded once at a reduced size and kept for the home's previews. */
internal object PoseImages {
    private val cache = android.util.LruCache<String, ImageBitmap>(12)

    fun cached(id: Int, sample: Int): ImageBitmap? = cache.get("$id/$sample")

    fun load(res: android.content.res.Resources, id: Int, sample: Int): ImageBitmap? {
        cached(id, sample)?.let { return it }
        val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
        val bitmap = runCatching { BitmapFactory.decodeResource(res, id, options) }.getOrNull() ?: return null
        val image = bitmap.asImageBitmap()
        cache.put("$id/$sample", image)
        return image
    }
}

/** A pose photo decoded off the main thread at 1/[sample] size; null until it is ready. */
@Composable
internal fun rememberPoseImage(@DrawableRes id: Int, sample: Int = 2): ImageBitmap? {
    val res = LocalContext.current.resources
    val state = produceState(PoseImages.cached(id, sample), id, sample) {
        if (value == null) value = withContext(Dispatchers.IO) { PoseImages.load(res, id, sample) }
    }
    return state.value
}

/** Draws [image] to fill [dst], cropped round its centre (a little toward the top). */
internal fun DrawScope.drawCover(image: ImageBitmap, dst: Rect, alpha: Float = 1f, topBias: Float = 0.25f) {
    val iw = image.width.toFloat()
    val ih = image.height.toFloat()
    if (iw <= 0f || ih <= 0f || dst.width <= 0f || dst.height <= 0f) return
    val s = max(dst.width / iw, dst.height / ih)
    val sw = (dst.width / s).coerceIn(1f, iw)
    val sh = (dst.height / s).coerceIn(1f, ih)
    val sx = ((iw - sw) / 2f).coerceAtLeast(0f)
    val sy = ((ih - sh) * topBias).coerceAtLeast(0f)
    drawImage(
        image = image,
        srcOffset = IntOffset(sx.toInt(), sy.toInt()),
        srcSize = IntSize(sw.toInt().coerceAtMost(image.width - sx.toInt()), sh.toInt().coerceAtMost(image.height - sy.toInt())),
        dstOffset = IntOffset(dst.left.toInt(), dst.top.toInt()),
        dstSize = IntSize(dst.width.toInt().coerceAtLeast(1), dst.height.toInt().coerceAtLeast(1)),
        alpha = alpha,
    )
}

private enum class ToolPreview { FORM, VIDEO, PHYSIQUE, MORNING, STOPWATCH, WEEK, MEALS, MACHINES, INSIGHTS, RECORDS, STORY }

private data class CoachTool(val title: String, val line: String, val preview: ToolPreview, val open: () -> Unit)

/** The time [CoachCarousel]'s previews run on, frozen on a finished frame with reduced motion. */
private const val STILL_SECONDS = 3f

/**
 * Every Pro tool as a horizontal carousel of gold edged cards, each with a tiny live preview.
 * Members open the tool; everyone else sees a small PRO tag and opens Pro. The previews share
 * one clock that runs only while the carousel is on screen, and read it in draw only.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CoachCarousel(actions: HomeActions, pro: Boolean, onOpenPro: () -> Unit, modifier: Modifier = Modifier) {
    val tools = listOf(
        CoachTool("Form coach", "Live reps, counted for you", ToolPreview.FORM, actions.onFormCoach),
        CoachTool("Video check", "Your stage routine, checked", ToolPreview.VIDEO, actions.onVideoCheck),
        CoachTool("Physique", "Muscle by muscle", ToolPreview.PHYSIQUE, actions.onPhysiqueCheck),
        CoachTool("Morning", "Five minutes to wake up", ToolPreview.MORNING, actions.onMorning),
        CoachTool("Stopwatch", "Rest timed for you", ToolPreview.STOPWATCH, actions.onStopwatch),
        CoachTool("Your week", "Your training plan", ToolPreview.WEEK, actions.onTrain),
        CoachTool("Meals", "Built for your goal", ToolPreview.MEALS, actions.onFuel),
        CoachTool("Machines", "Scan a machine, learn it", ToolPreview.MACHINES, actions.onMachineScan),
        CoachTool("Insights", "What is working", ToolPreview.INSIGHTS, actions.onInsights),
        CoachTool("Records", "Your best days", ToolPreview.RECORDS, actions.onProgress),
        CoachTool("Your story", "How far you have come", ToolPreview.STORY, actions.onYourStory),
    )
    val reduce = rememberReducedMotion()
    var onScreen by remember { mutableStateOf(true) }
    val clock = remember { mutableFloatStateOf(STILL_SECONDS) }
    LaunchedEffect(onScreen, reduce) {
        if (reduce) {
            clock.floatValue = STILL_SECONDS
            return@LaunchedEffect
        }
        if (!onScreen) return@LaunchedEffect
        val resumeAt = clock.floatValue
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                clock.floatValue = (resumeAt + (now - start) / 1_000_000_000f) % 3_600f
            }
        }
    }
    val time: () -> Float = remember { { clock.floatValue } }
    val gold = Ink.gold
    Column(
        modifier
            .fillMaxWidth()
            // Paused once it scrolls out of view: nothing off screen keeps drawing.
            .onGloballyPositioned { c ->
                val b = c.boundsInWindow()
                val visible = b.height > 1f && b.width > 1f
                if (visible != onScreen) onScreen = visible
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(LineIcons.Crown, contentDescription = null, tint = gold, modifier = Modifier.size(14.dp))
            androidx.compose.material3.Text(
                tr("YOUR PRO COACH"),
                color = gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.padding(start = 6.dp),
            )
            androidx.compose.material3.Text(
                " · " + tr("{0} tools").replace("{0}", "⁦${tools.size}⁩"),
                color = Ink.mute,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )
        }
        val listState = rememberLazyListState()
        LazyRow(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
            contentPadding = PaddingValues(horizontal = HomeGutter),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                // Runs edge to edge: the home's side padding is given back to the row.
                .layout { measurable, constraints ->
                    val extra = (HomeGutter * 2).roundToPx()
                    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
                    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
                    val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                    layout(width, placeable.height) { placeable.place(-extra / 2, 0) }
                },
        ) {
            items(tools, key = { it.title }) { tool ->
                CoachToolCard(tool, pro, onOpenPro, time)
            }
        }
    }
}

/** The home's side padding, which the carousel runs past. */
internal val HomeGutter = 22.dp

@Composable
private fun CoachToolCard(tool: CoachTool, pro: Boolean, onOpenPro: () -> Unit, time: () -> Float) {
    val dark = LocalIsDarkTheme.current
    val shape = SqueezeShape.Panel
    val fill = if (dark) {
        Brush.verticalGradient(listOf(Color(0xFF13264D), Color(0xFF0A1A3C)))
    } else {
        Brush.verticalGradient(listOf(Color.White, Color(0xFFF6F8FD)))
    }
    val ground = if (dark) Color(0xFF0A1630) else Color(0xFFEDF2FB)
    Column(
        Modifier
            .width(150.dp)
            .height(186.dp)
            .pressClickable(shape = shape, role = Role.Button) { if (pro) tool.open() else onOpenPro() }
            .background(fill)
            .border(1.dp, Ink.gold.copy(alpha = if (dark) 0.55f else 0.6f), shape)
            .semantics(mergeDescendants = true) {
                if (!pro) contentDescription = tr(tool.title) + ". " + tr("Part of Pro")
            }
            .padding(10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(SqueezeShape.Tile)
                .background(ground),
        ) {
            ToolPreviewArt(tool.preview, time, Modifier.fillMaxSize())
            if (!pro) ProTag(Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(
            tool.title,
            color = Ink.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            tool.line,
            color = Ink.sub,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** A small gold lock and PRO, for a tool that opens with Pro. */
@Composable
private fun ProTag(modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(SqueezeShape.Pill)
            .background(Brand.Gold)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(LineIcons.Lock, contentDescription = null, tint = GoldInk, modifier = Modifier.size(10.dp))
        androidx.compose.material3.Text("PRO", color = GoldInk, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, modifier = Modifier.padding(start = 3.dp))
    }
}

private val GoldInk = Color(0xFF2A1C02)

@Composable
private fun ToolPreviewArt(kind: ToolPreview, time: () -> Float, modifier: Modifier) {
    val dark = LocalIsDarkTheme.current
    val accent = if (dark) Brand.BlueLight else Brand.Blue
    val ink = if (dark) Color.White else Brand.Navy
    val female = LocalFemaleCoach.current
    when (kind) {
        ToolPreview.FORM -> FormPreview(female, accent, ink, time, modifier)
        ToolPreview.VIDEO -> VideoPreview(female, accent, time, modifier)
        ToolPreview.STORY -> StoryPreview(female, accent, dark, time, modifier)
        else -> Canvas(modifier) {
            val t = time()
            when (kind) {
                ToolPreview.PHYSIQUE -> drawPhysique(t, accent)
                ToolPreview.MORNING -> drawMorning(t, accent, ink)
                ToolPreview.STOPWATCH -> drawStopwatch(t, accent, ink)
                ToolPreview.WEEK -> drawWeek(t, accent)
                ToolPreview.MEALS -> drawMeals(t, accent)
                ToolPreview.MACHINES -> drawMachine(t, accent, ink)
                ToolPreview.INSIGHTS -> drawInsights(t, accent, ink)
                ToolPreview.RECORDS -> drawRecords(t)
                else -> Unit
            }
        }
    }
}

private fun easeOut(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return 1f - (1f - c) * (1f - c) * (1f - c)
}

/** The coach photo with a rep count ticking beside it. */
@Composable
private fun FormPreview(female: Boolean, accent: Color, ink: Color, time: () -> Float, modifier: Modifier) {
    val photo = rememberPoseImage(if (female) R.drawable.pose_f_front_double_biceps else R.drawable.pose_m_front_double_biceps, sample = 2)
    val rep by remember { derivedStateOf { ((time() / 1.4f).toInt() % 12) + 1 } }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val t = time()
            photo?.let { drawCover(it, Rect(size.width * 0.42f, 0f, size.width, size.height), topBias = 0.15f) }
            // A ring that closes once per rep, round the count.
            val c = Offset(size.width * 0.22f, size.height * 0.5f)
            val r = size.height * 0.3f
            val w = 3.dp.toPx()
            val p = (t / 1.4f) % 1f
            drawCircle(accent.copy(alpha = 0.18f), radius = r, center = c, style = Stroke(w))
            drawArc(accent, -90f, 360f * easeOut(p), false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(
            Modifier.fillMaxWidth(0.44f).fillMaxHeight().align(androidx.compose.ui.AbsoluteAlignment.CenterLeft),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            androidx.compose.material3.Text("$rep", color = ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            androidx.compose.material3.Text(tr("REPS"), color = accent, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

/** A film strip of the pose photos, scrolling past. */
@Composable
private fun VideoPreview(female: Boolean, accent: Color, time: () -> Float, modifier: Modifier) {
    val ids = if (female) {
        listOf(R.drawable.pose_f_front_double_biceps, R.drawable.pose_f_front_lat_spread, R.drawable.pose_f_side_chest, R.drawable.pose_f_back_lat_spread)
    } else {
        listOf(R.drawable.pose_m_front_double_biceps, R.drawable.pose_m_front_lat_spread, R.drawable.pose_m_side_chest, R.drawable.pose_m_back_lat_spread)
    }
    val frames = ids.map { rememberPoseImage(it, sample = 4) }
    Canvas(modifier) {
        val t = time()
        val band = 9.dp.toPx()
        val gap = 4.dp.toPx()
        val fh = size.height - band * 2
        val fw = fh * 0.66f
        val step = fw + gap
        val loop = step * frames.size
        val shift = (t * 18.dp.toPx()) % loop
        drawRect(Color(0xFF050B18), topLeft = Offset.Zero, size = size)
        clipRect {
            var i = 0
            var x = -shift
            while (x < size.width) {
                val img = frames[i % frames.size]
                val dst = Rect(x, band, x + fw, band + fh)
                if (img != null) drawCover(img, dst, topBias = 0.2f) else drawRect(accent.copy(alpha = 0.2f), dst.topLeft, dst.size)
                x += step
                i++
            }
            // Sprocket holes along both edges, moving with the film.
            val hole = 4.dp.toPx()
            val pitch = 10.dp.toPx()
            var h = -(t * 18.dp.toPx()) % pitch
            while (h < size.width) {
                drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(h, (band - hole) / 2f), Size(hole, hole), CornerRadius(1.5f, 1.5f))
                drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(h, size.height - band + (band - hole) / 2f), Size(hole, hole), CornerRadius(1.5f, 1.5f))
                h += pitch
            }
        }
        // The frame being checked, outlined in the middle.
        drawRect(accent, Offset(size.width / 2f - fw / 2f, band), Size(fw, fh), style = Stroke(1.5.dp.toPx()))
    }
}

/** A pose photo with story bars across the top. */
@Composable
private fun StoryPreview(female: Boolean, accent: Color, dark: Boolean, time: () -> Float, modifier: Modifier) {
    val photo = rememberPoseImage(if (female) R.drawable.pose_f_front else R.drawable.pose_m_front, sample = 2)
    val ground = if (dark) Color(0xFF0A1630) else Color(0xFFEDF2FB)
    Canvas(modifier) {
        val t = time()
        photo?.let { drawCover(it, Rect(size.width * 0.18f, 0f, size.width * 0.82f, size.height), topBias = 0.1f) }
        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to ground))
        val pad = 6.dp.toPx()
        val gap = 3.dp.toPx()
        val bars = 3
        val w = (size.width - pad * 2 - gap * (bars - 1)) / bars
        val h = 2.dp.toPx()
        val cycle = (t / 2.5f)
        val active = cycle.toInt() % bars
        val fill = cycle % 1f
        repeat(bars) { i ->
            val x = pad + i * (w + gap)
            drawRoundRect(Color.White.copy(alpha = 0.45f), Offset(x, pad), Size(w, h), CornerRadius(h, h))
            val f = when {
                i < active -> 1f
                i == active -> fill
                else -> 0f
            }
            if (f > 0f) drawRoundRect(accent, Offset(x, pad), Size(w * f, h), CornerRadius(h, h))
        }
    }
}

private fun DrawScope.drawPhysique(t: Float, accent: Color) {
    val heights = floatArrayOf(0.55f, 0.8f, 0.62f, 0.95f, 0.7f)
    val p = (t % 3.2f) / 3.2f
    val pad = 12.dp.toPx()
    val gap = 7.dp.toPx()
    val w = (size.width - pad * 2 - gap * (heights.size - 1)) / heights.size
    val floor = size.height - 10.dp.toPx()
    val top = 10.dp.toPx()
    drawLine(accent.copy(alpha = 0.25f), Offset(pad, floor), Offset(size.width - pad, floor), 1.dp.toPx())
    heights.forEachIndexed { i, h ->
        val grow = easeOut((p - i * 0.06f) / 0.5f)
        val bh = (floor - top) * h * grow
        val x = pad + i * (w + gap)
        drawRoundRect(
            Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.45f)), startY = floor - bh, endY = floor),
            Offset(x, floor - bh),
            Size(w, bh),
            CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
    }
}

private fun DrawScope.drawMorning(t: Float, accent: Color, ink: Color) {
    val horizon = size.height * 0.72f
    val rise = easeOut((t % 5f) / 3f)
    val r = size.height * 0.2f
    val c = Offset(size.width / 2f, horizon + r - (r * 2.3f) * rise)
    clipRect(bottom = horizon) {
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f * rise), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
        repeat(8) { i ->
            val a = (i * 45.0 + t * 12.0) * PI / 180.0
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            drawLine(accent.copy(alpha = 0.7f), Offset(c.x + dx * r * 1.3f, c.y + dy * r * 1.3f), Offset(c.x + dx * r * 1.7f, c.y + dy * r * 1.7f), 2.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFBFE0FF), accent), startY = c.y - r, endY = c.y + r), r, c)
    }
    drawLine(ink.copy(alpha = 0.5f), Offset(10.dp.toPx(), horizon), Offset(size.width - 10.dp.toPx(), horizon), 1.5.dp.toPx(), StrokeCap.Round)
    drawLine(ink.copy(alpha = 0.2f), Offset(28.dp.toPx(), horizon + 8.dp.toPx()), Offset(size.width - 28.dp.toPx(), horizon + 8.dp.toPx()), 1.dp.toPx(), StrokeCap.Round)
}

private fun DrawScope.drawStopwatch(t: Float, accent: Color, ink: Color) {
    val r = size.height * 0.34f
    val c = Offset(size.width / 2f, size.height * 0.55f)
    val w = 4.dp.toPx()
    val sweep = ((t % 4f) / 4f) * 360f
    drawRoundRect(ink.copy(alpha = 0.6f), Offset(c.x - 4.dp.toPx(), c.y - r - 10.dp.toPx()), Size(8.dp.toPx(), 5.dp.toPx()), CornerRadius(2f, 2f))
    drawCircle(accent.copy(alpha = 0.18f), r, c, style = Stroke(w))
    drawArc(accent, -90f, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Round))
    rotate(sweep, c) {
        drawLine(ink, c, Offset(c.x, c.y - r * 0.72f), 2.dp.toPx(), StrokeCap.Round)
    }
    drawCircle(ink, 2.5.dp.toPx(), c)
}

private fun DrawScope.drawWeek(t: Float, accent: Color) {
    val heights = floatArrayOf(0.7f, 0.35f, 0.85f, 0.25f, 0.75f, 0.5f, 0.2f)
    val today = java.time.LocalDate.now().dayOfWeek.value - 1
    val pad = 12.dp.toPx()
    val gap = 5.dp.toPx()
    val w = (size.width - pad * 2 - gap * 6) / 7f
    val floor = size.height - 16.dp.toPx()
    val top = 10.dp.toPx()
    val glow = 0.6f + 0.4f * (0.5f + 0.5f * sin(t * 2.2f))
    heights.forEachIndexed { i, h ->
        val bh = (floor - top) * h * easeOut(t / 1.2f - i * 0.05f)
        val x = pad + i * (w + gap)
        val on = i == today
        drawRoundRect(
            if (on) accent.copy(alpha = glow) else accent.copy(alpha = 0.3f),
            Offset(x, floor - bh),
            Size(w, bh),
            CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
        )
        drawCircle(if (on) accent else accent.copy(alpha = 0.3f), 1.8.dp.toPx(), Offset(x + w / 2f, floor + 7.dp.toPx()))
    }
}

private fun DrawScope.drawMeals(t: Float, accent: Color) {
    val r = size.height * 0.33f
    val c = Offset(size.width / 2f, size.height / 2f)
    val w = 9.dp.toPx()
    val parts = floatArrayOf(0.4f, 0.35f, 0.25f)
    val alphas = floatArrayOf(1f, 0.6f, 0.32f)
    val shown = easeOut((t % 4.5f) / 2f) * 360f
    drawCircle(accent.copy(alpha = 0.12f), r, c, style = Stroke(w))
    var start = -90f
    parts.forEachIndexed { i, f ->
        val full = 360f * f
        val drawn = (shown - (start + 90f)).coerceIn(0f, full)
        if (drawn > 0.5f) {
            drawArc(accent.copy(alpha = alphas[i]), start + 2f, (drawn - 4f).coerceAtLeast(0.5f), false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(w, cap = StrokeCap.Butt))
        }
        start += full
    }
}

/** The Machine line icon's own strokes, in its 24 unit box. */
private val MachinePaths: List<Path> = listOf(
    "M5 20.5V3.5h14v17", "M12 3.5v4", "M10 7.5h4v6.5h-4z", "M10 10.5h4", "M3 20.5h18", "M8 17h8",
).map { PathParser().parsePathString(it).toPath() }

private fun DrawScope.drawMachine(t: Float, accent: Color, ink: Color) {
    val box = size.height * 0.74f
    val left = (size.width - box) / 2f
    val top = (size.height - box) / 2f
    val s = box / 24f
    translate(left, top) {
        scale(s, s, pivot = Offset.Zero) {
            MachinePaths.forEach { p ->
                drawPath(p, ink.copy(alpha = 0.85f), style = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
    // Scan corners round the machine.
    val m = 4.dp.toPx()
    val arm = 9.dp.toPx()
    val sw = 2.dp.toPx()
    val l = left - m
    val r = left + box + m
    val tp = top - m
    val b = top + box + m
    listOf(
        Triple(Offset(l, tp), 1f, 1f), Triple(Offset(r, tp), -1f, 1f),
        Triple(Offset(l, b), 1f, -1f), Triple(Offset(r, b), -1f, -1f),
    ).forEach { (o, dx, dy) ->
        drawLine(accent, o, Offset(o.x + arm * dx, o.y), sw, StrokeCap.Round)
        drawLine(accent, o, Offset(o.x, o.y + arm * dy), sw, StrokeCap.Round)
    }
    // A scan line sweeping down and back, with a soft trail.
    val phase = (t % 2.4f) / 2.4f
    val k = if (phase < 0.5f) phase * 2f else 2f - phase * 2f
    val y = tp + (b - tp) * k
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.28f)), startY = y - 14.dp.toPx(), endY = y),
        Offset(l, y - 14.dp.toPx()),
        Size(r - l, 14.dp.toPx()),
    )
    drawLine(accent, Offset(l, y), Offset(r, y), 1.5.dp.toPx())
}

private fun DrawScope.drawInsights(t: Float, accent: Color, ink: Color) {
    val heights = floatArrayOf(0.35f, 0.5f, 0.42f, 0.62f, 0.7f, 0.86f)
    val pad = 12.dp.toPx()
    val gap = 6.dp.toPx()
    val w = (size.width - pad * 2 - gap * (heights.size - 1)) / heights.size
    val floor = size.height - 10.dp.toPx()
    val top = 12.dp.toPx()
    val grow = easeOut((t % 5f) / 1.6f)
    val line = Path()
    heights.forEachIndexed { i, h ->
        val bh = (floor - top) * h * grow
        val x = pad + i * (w + gap)
        drawRoundRect(accent.copy(alpha = 0.3f), Offset(x, floor - bh), Size(w, bh), CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()))
        val px = x + w / 2f
        val py = floor - bh - 5.dp.toPx()
        if (i == 0) line.moveTo(px, py) else line.lineTo(px, py)
    }
    drawPath(line, accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    val lastX = pad + (heights.size - 1) * (w + gap) + w / 2f
    val lastY = floor - (floor - top) * heights.last() * grow - 5.dp.toPx()
    val pulse = 0.5f + 0.5f * sin(t * 3f)
    drawCircle(accent.copy(alpha = 0.25f * pulse), 6.dp.toPx(), Offset(lastX, lastY))
    drawCircle(ink, 2.5.dp.toPx(), Offset(lastX, lastY))
}

/** Records are gold: a medal with a slow glow and turning rays. */
private fun DrawScope.drawRecords(t: Float) {
    val gold = Brand.Gold
    val soft = Color(0xFFFDE68A)
    val c = Offset(size.width / 2f, size.height * 0.5f)
    val r = size.height * 0.24f
    val glow = 0.5f + 0.5f * sin(t * 1.6f)
    drawCircle(Brush.radialGradient(listOf(gold.copy(alpha = 0.22f + 0.2f * glow), Color.Transparent), c, r * 2.6f), r * 2.6f, c)
    rotate(t * 10f, c) {
        repeat(12) { i ->
            val a = i * 30.0 * PI / 180.0
            val dx = cos(a).toFloat()
            val dy = sin(a).toFloat()
            drawLine(gold.copy(alpha = 0.55f), Offset(c.x + dx * r * 1.35f, c.y + dy * r * 1.35f), Offset(c.x + dx * r * 1.75f, c.y + dy * r * 1.75f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
    drawCircle(Brush.linearGradient(listOf(soft, gold, Color(0xFF9C6B12)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), r, c)
    drawCircle(Color.White.copy(alpha = 0.55f), r * 0.68f, c, style = Stroke(1.5.dp.toPx()))
    // A small star in the middle.
    val star = Path()
    repeat(10) { i ->
        val a = (-90.0 + i * 36.0) * PI / 180.0
        val rr = if (i % 2 == 0) r * 0.42f else r * 0.18f
        val x = c.x + cos(a).toFloat() * rr
        val y = c.y + sin(a).toFloat() * rr
        if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
    }
    star.close()
    drawPath(star, Color(0xFF5A3D05).copy(alpha = 0.85f))
    // A glint crossing the medal now and then.
    val g = (t % 4f) / 4f
    if (g < 0.3f) {
        val k = g / 0.3f
        drawCircle(Color.White.copy(alpha = 0.6f * sin(k * PI.toFloat())), 2.5.dp.toPx(), Offset(c.x - r * 0.5f + r * k, c.y - r * 0.5f + r * 0.4f * k))
    }
}
