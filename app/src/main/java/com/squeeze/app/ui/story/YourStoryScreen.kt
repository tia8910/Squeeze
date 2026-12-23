package com.squeeze.app.ui.story

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.db.ActivityDao
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.WorkoutDao
import com.squeeze.app.data.photo.ScanPhotoStore
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.goldShimmer
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.motion.rememberSweep
import com.squeeze.core.story.ChapterKind
import com.squeeze.core.story.Story
import com.squeeze.core.story.StoryChapter
import com.squeeze.core.story.StoryInput
import com.squeeze.core.story.StoryScan
import com.squeeze.core.story.StorySet
import com.squeeze.core.story.StoryStat
import com.squeeze.core.story.YourStory
import com.squeeze.core.trend.TrendPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** Reads the record and builds the story; photos are decrypted only when a chapter shows them. */
@HiltViewModel
class YourStoryViewModel @Inject constructor(
    private val measurements: MeasurementDao,
    private val activity: ActivityDao,
    private val workouts: WorkoutDao,
    private val coach: CoachRepository,
    private val photos: ScanPhotoStore,
) : ViewModel() {

    private val _story = MutableStateFlow<Story?>(null)
    val story: StateFlow<Story?> = _story.asStateFlow()

    private val _teen = MutableStateFlow(false)
    val teen: StateFlow<Boolean> = _teen.asStateFlow()

    /** Decrypted photos, kept while the screen is open; only ever drawn on this phone. */
    private val cache = HashMap<String, Bitmap?>()

    fun load(
        bodyFat: List<TrendPoint>,
        weight: List<TrendPoint>,
        lean: List<TrendPoint>,
        targetBodyFat: Double?,
        targetEpochDay: Long?,
    ) {
        viewModelScope.launch {
            val teen = coach.isTeen()
            val scans = measurements.since(Long.MIN_VALUE)
            val sessions = activity.since(Long.MIN_VALUE)
            val sets = workouts.since(Long.MIN_VALUE)
            val streak = runCatching { coach.streakWeeks() }.getOrDefault(0)
            val built = withContext(Dispatchers.Default) {
                YourStory.build(
                    StoryInput(
                        today = LocalDate.now().toEpochDay(),
                        scans = scans.map { StoryScan(it.epochDay, it.photoId) },
                        bodyFat = bodyFat.map { it.epochDay to it.level },
                        weight = weight.map { it.epochDay to it.level },
                        lean = lean.map { it.epochDay to it.level },
                        workoutDays = sessions.map { it.epochDay },
                        records = YourStory.records(sets.map { StorySet(it.epochDay, it.exerciseName, it.weightKg, it.reps) }),
                        streakWeeks = streak,
                        targetBodyFat = targetBodyFat,
                        targetEpochDay = targetEpochDay,
                        teen = teen,
                    ),
                )
            }
            _teen.value = teen
            _story.value = built
        }
    }

    /** A scan photo, decrypted from the phone's own store; null when it is gone. */
    suspend fun photo(id: String): Bitmap? {
        if (cache.containsKey(id)) return cache[id]
        val bmp = withContext(Dispatchers.IO) { photos.load(id, PHOTO_EDGE) }
        cache[id] = bmp
        return bmp
    }

    private companion object {
        const val PHOTO_EDGE = 1000
    }
}

/** The date over a chapter, in the app's language. */
internal fun storyDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", com.squeeze.app.i18n.Translator.formatLocale()))

private fun chapterDate(ch: StoryChapter): String = when (ch.kind) {
    ChapterKind.TODAY -> com.squeeze.app.i18n.tr("Today")
    ChapterKind.AHEAD -> com.squeeze.app.i18n.tr("By {0}").replace("{0}", storyDate(ch.epochDay))
    else -> storyDate(ch.epochDay)
}

/**
 * Your story: the whole road so far as a chart and a timeline of chapters, from day one to
 * today and the goal ahead. Played as a story, or shared as a branded card drawn on the phone.
 */
@Composable
fun YourStoryScreen(
    bodyFat: List<TrendPoint>,
    weight: List<TrendPoint>,
    lean: List<TrendPoint>,
    targetBodyFat: Double?,
    targetEpochDay: Long?,
    onClose: () -> Unit,
    onScan: () -> Unit,
    viewModel: YourStoryViewModel = hiltViewModel(),
) {
    // Chapters can show body photos.
    com.squeeze.app.ui.components.SecureScreen()
    LaunchedEffect(bodyFat, weight, lean, targetBodyFat, targetEpochDay) {
        viewModel.load(bodyFat, weight, lean, targetBodyFat, targetEpochDay)
    }
    val story by viewModel.story.collectAsStateWithLifecycle()
    val teen by viewModel.teen.collectAsStateWithLifecycle()
    var playing by remember { mutableStateOf(false) }
    // The chapter to share, or the whole story when the wrapper holds null.
    var sharing by remember { mutableStateOf<ShareRequest?>(null) }
    val listState = rememberLazyListState()
    val reduce = rememberReducedMotion()
    val loadPhoto: suspend (String) -> Bitmap? = { id -> viewModel.photo(id) }

    androidx.activity.compose.BackHandler(enabled = sharing != null) { sharing = null }

    // Today is where the story is read from: scroll there once the chapters are in.
    val s = story
    LaunchedEffect(s) {
        val chapters = s?.chapters ?: return@LaunchedEffect
        val todayAt = chapters.indexOfLast { it.kind == ChapterKind.TODAY }.takeIf { it >= 0 } ?: return@LaunchedEffect
        // Two items come before the chapters (the header and the chart); landing one chapter
        // above today keeps a little of the road behind it in view.
        val target = (todayAt + HEADER_ITEMS - 1).coerceAtLeast(0)
        kotlinx.coroutines.delay(if (reduce) 0L else 650L)
        if (reduce) listState.scrollToItem(target) else listState.animateScrollToItem(target)
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        ) {
            item(key = "header") {
                Header(
                    story = s,
                    onClose = onClose,
                    onPlay = { playing = true },
                    onShare = { sharing = ShareRequest(null) },
                )
            }
            item(key = "chart") {
                if (s != null && !s.empty && !teen && bodyFat.isNotEmpty()) {
                    StoryChart(bodyFat, s, Modifier.padding(top = 14.dp, bottom = 8.dp).entrance(1))
                } else {
                    Spacer(Modifier.height(8.dp))
                }
            }
            when {
                s == null -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 72.dp), contentAlignment = Alignment.Center) {
                        com.squeeze.app.ui.components.OrbitLoader()
                    }
                }
                s.empty -> item(key = "empty") { EmptyStory(onScan) }
                else -> {
                    itemsIndexed(s.chapters, key = { i, ch -> "${ch.kind}-${ch.epochDay}-$i" }) { i, ch ->
                        ChapterRow(
                            chapter = ch,
                            first = i == 0,
                            last = i == s.chapters.lastIndex,
                            loadPhoto = loadPhoto,
                            onShare = { sharing = ShareRequest(ch) },
                            modifier = Modifier.entrance(i.coerceAtMost(6)),
                        )
                    }
                    item(key = "footer") {
                        Text(
                            "Photos stay on this phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.mute,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        )
                    }
                }
            }
        }

        if (playing && s != null && !s.empty) {
            StoryPlayer(
                chapters = s.chapters,
                loadPhoto = loadPhoto,
                dateLabel = ::chapterDate,
                onShare = {
                    playing = false
                    sharing = ShareRequest(null)
                },
                onClose = { playing = false },
            )
        }
        val request = sharing
        if (request != null && s != null && !s.empty) {
            StoryShareSheet(
                story = s,
                focus = request.chapter,
                loadPhoto = loadPhoto,
                onDismiss = { sharing = null },
            )
        }
    }
}

/** What the share sheet is for: one chapter, or the whole story when [chapter] is null. */
private data class ShareRequest(val chapter: StoryChapter?)

private const val HEADER_ITEMS = 2

@Composable
private fun Header(story: Story?, onClose: () -> Unit, onPlay: () -> Unit, onShare: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(SqueezeShape.Pill).clickable(onClickLabel = com.squeeze.app.i18n.tr("Go back"), onClick = onClose),
                contentAlignment = Alignment.Center,
            ) { com.squeeze.app.ui.components.BackArrow(tint = Ink.text) }
            Text("Your story", style = MaterialTheme.typography.titleMedium, color = Ink.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 4.dp))
            if (story != null && !story.empty) {
                Box(
                    Modifier.size(44.dp).clip(SqueezeShape.Pill).clickable(onClickLabel = com.squeeze.app.i18n.tr("Share"), onClick = onShare),
                    contentAlignment = Alignment.Center,
                ) { Icon(LineIcons.Share, contentDescription = com.squeeze.app.i18n.tr("Share"), tint = Ink.accent, modifier = Modifier.size(22.dp)) }
            }
        }
        Text(
            "Your story so far",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Ink.text,
            modifier = Modifier.padding(top = 8.dp).entrance(0),
        )
        if (story != null && !story.empty) {
            Text(
                story.subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = Ink.sub,
                modifier = Modifier.padding(top = 6.dp).entrance(0),
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp).entrance(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(text = "Play your story", onClick = onPlay, modifier = Modifier.weight(1.6f))
                SecondaryButton(text = "Share", onClick = onShare, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EmptyStory(onScan: () -> Unit) {
    BrandCard(Modifier.fillMaxWidth().padding(top = 8.dp).entrance(1)) {
        PremiumIcon(LineIcons.Scan, size = 52.dp)
        Text("Your story starts with a scan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
        Text(
            "One minute today becomes day one. Every scan after adds a chapter.",
            style = MaterialTheme.typography.bodyMedium,
            color = Ink.sub,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
        )
        PrimaryButton(text = "Start body scan", onClick = onScan)
    }
}

/**
 * The body fat trend with a pin for each chapter (gold for records) and a dotted line from
 * today to the goal, when the goal has a date.
 */
@Composable
private fun StoryChart(trend: List<TrendPoint>, story: Story, modifier: Modifier = Modifier) {
    val sweep = rememberSweep(1f, durationMillis = 1_400)
    val lineColor = Ink.accent
    val gridColor = Ink.line
    val gold = MotionColors.Gold
    val good = Ink.good
    val points = trend.map { it.epochDay to it.level }
    val projection = story.projection
    val pins = story.chapters.filter { it.bodyFat != null && it.kind != ChapterKind.AHEAD }
    BrandCard(modifier.fillMaxWidth(), contentPadding = 16.dp) {
        com.squeeze.app.ui.components.Eyebrow("Body fat")
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .padding(top = 10.dp)
                .semantics { contentDescription = com.squeeze.app.i18n.tr("Body fat trend with your chapters") },
        ) {
            val minDay = points.first().first
            val maxDay = maxOf(points.last().first, projection.lastOrNull()?.first ?: Long.MIN_VALUE, minDay + 1)
            val values = points.map { it.second } + projection.map { it.second }
            val lo = values.min() - 0.6
            val hi = maxOf(values.max() + 0.6, lo + 1.0)
            val padX = 10.dp.toPx()
            val w = size.width - 2 * padX
            val h = size.height
            fun x(day: Long) = padX + w * ((day - minDay).toFloat() / (maxDay - minDay).toFloat())
            fun y(v: Double) = (h * (1.0 - (v - lo) / (hi - lo))).toFloat()

            // Three faint guides.
            for (k in 1..3) {
                val gy = h * k / 4f
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
            }

            clipRect(right = padX + w * sweep.value + padX) {
                val line = Path()
                points.forEachIndexed { i, (d, v) -> if (i == 0) line.moveTo(x(d), y(v)) else line.lineTo(x(d), y(v)) }
                if (points.size >= 2) {
                    val fill = Path().apply {
                        addPath(line)
                        lineTo(x(points.last().first), h)
                        lineTo(x(points.first().first), h)
                        close()
                    }
                    drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.22f), Color.Transparent)))
                    drawPath(line, lineColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                if (projection.size == 2) {
                    val (a, b) = projection
                    drawLine(
                        lineColor.copy(alpha = 0.7f),
                        Offset(x(a.first), y(a.second)),
                        Offset(x(b.first), y(b.second)),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx())),
                    )
                    drawCircle(good, radius = 5.dp.toPx(), center = Offset(x(b.first), y(b.second)), style = Stroke(2.dp.toPx()))
                }
                pins.forEach { ch ->
                    val c = Offset(x(ch.epochDay.coerceIn(minDay, maxDay)), y(ch.bodyFat!!))
                    val color = if (ch.record) gold else lineColor
                    drawCircle(Color.White, radius = 5.5.dp.toPx(), center = c)
                    drawCircle(color, radius = 4.dp.toPx(), center = c)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            story.startBodyFat?.let { ChartLabel("Day one", "${fixed1(it)}%", Modifier.weight(1f), TextAlign.Start) }
            story.nowBodyFat?.let { ChartLabel("Today", "${fixed1(it)}%", Modifier.weight(1f), TextAlign.Center) }
            projection.lastOrNull()?.let { ChartLabel("Goal", "${fixed1(it.second)}%", Modifier.weight(1f), TextAlign.End) }
        }
    }
}

@Composable
private fun ChartLabel(label: String, value: String, modifier: Modifier, align: TextAlign) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ink.mute, textAlign = align, modifier = Modifier.fillMaxWidth())
        Text("\u2066$value\u2069", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Ink.text, textAlign = align, modifier = Modifier.fillMaxWidth())
    }
}

/** One chapter on the timeline: the rail with its dot, then the chapter's card. */
@Composable
private fun ChapterRow(
    chapter: StoryChapter,
    first: Boolean,
    last: Boolean,
    loadPhoto: suspend (String) -> Bitmap?,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rail = Ink.line
    val dot = when {
        chapter.record -> MotionColors.Gold
        chapter.kind == ChapterKind.AHEAD -> Ink.good
        else -> Ink.accent
    }
    val big = chapter.kind == ChapterKind.TODAY || chapter.kind == ChapterKind.DAY_ONE
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val cx = size.width / 2f
                    val cy = 34.dp.toPx()
                    val stroke = 2.dp.toPx()
                    if (!first) drawLine(rail, Offset(cx, 0f), Offset(cx, cy), strokeWidth = stroke)
                    if (!last) {
                        drawLine(
                            rail,
                            Offset(cx, cy),
                            Offset(cx, size.height),
                            strokeWidth = stroke,
                            pathEffect = if (chapter.kind == ChapterKind.TODAY) PathEffect.dashPathEffect(floatArrayOf(6f, 8f)) else null,
                        )
                    }
                    val r = (if (big) 8.dp else 6.dp).toPx()
                    if (chapter.kind == ChapterKind.AHEAD) {
                        drawCircle(dot, radius = r, center = Offset(cx, cy), style = Stroke(stroke))
                    } else {
                        if (big) drawCircle(dot.copy(alpha = 0.25f), radius = r * 1.8f, center = Offset(cx, cy))
                        drawCircle(dot, radius = r, center = Offset(cx, cy))
                    }
                },
        )
        Box(Modifier.weight(1f).padding(start = 6.dp, top = 10.dp, bottom = 10.dp)) {
            ChapterCard(chapter, loadPhoto, onShare)
        }
    }
}

@Composable
private fun ChapterCard(chapter: StoryChapter, loadPhoto: suspend (String) -> Bitmap?, onShare: () -> Unit) {
    val gold = chapter.record
    BrandCard(
        Modifier
            .fillMaxWidth()
            .then(if (gold) Modifier.border(1.dp, MotionColors.Gold.copy(alpha = 0.55f), SqueezeShape.Card) else Modifier),
        contentPadding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                com.squeeze.app.ui.components.Eyebrow(chapterDate(chapter), color = if (gold) Ink.gold else Ink.mute)
                Text(
                    chapter.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (gold) Ink.gold else Ink.text,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (gold) PremiumIcon(LineIcons.Award, size = 34.dp, gold = true)
            Box(
                Modifier.size(40.dp).clip(SqueezeShape.Pill).clickable(onClickLabel = com.squeeze.app.i18n.tr("Share this chapter"), onClick = onShare),
                contentAlignment = Alignment.Center,
            ) { Icon(LineIcons.Share, contentDescription = com.squeeze.app.i18n.tr("Share this chapter"), tint = Ink.mute, modifier = Modifier.size(18.dp)) }
        }

        if (chapter.badges.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                chapter.badges.forEachIndexed { i, badge ->
                    val goldBadge = gold && i == 0
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (goldBadge) Color(0xFF2A1F06) else Ink.accent,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(SqueezeShape.Chip)
                            .then(if (goldBadge) Modifier.goldShimmer(key = chapter.epochDay) else Modifier)
                            .background(if (goldBadge) MotionColors.Gold else Ink.chip)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }

        val photoIds = listOfNotNull(chapter.beforePhotoId, chapter.photoId)
        if (photoIds.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                photoIds.forEachIndexed { i, id ->
                    val bmp by produceState<Bitmap?>(null, id) { value = loadPhoto(id) }
                    // The whole photo, never cropped: the box takes the photo's own shape.
                    val ratio = bmp?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 0.75f
                    Box(
                        Modifier
                            .weight(1f, fill = false)
                            .heightIn(max = if (photoIds.size == 2) 220.dp else 280.dp)
                            .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                            .clip(SqueezeShape.Tile)
                            .background(Color(0xFF0B1B3F)),
                    ) {
                        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                        if (photoIds.size == 2) {
                            Text(
                                if (i == 0) "Day one" else chapter.title,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .clip(SqueezeShape.Small)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        if (chapter.stats.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chapter.stats.take(4).forEach { stat -> StatTile(stat, Modifier.weight(1f)) }
            }
        }

        Text(
            chapter.coachLine,
            style = MaterialTheme.typography.bodyMedium,
            color = Ink.sub,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun StatTile(stat: StoryStat, modifier: Modifier) {
    Column(
        modifier
            .clip(SqueezeShape.Tile)
            .background(Ink.chip)
            .padding(horizontal = 8.dp, vertical = 9.dp),
    ) {
        androidx.compose.material3.Text(
            if (com.squeeze.app.i18n.Translator.arabic) com.squeeze.app.i18n.tr(stat.text) else "\u2066${stat.text}\u2069",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Ink.text,
            maxLines = 1,
        )
        stat.deltaText?.let { d ->
            androidx.compose.material3.Text(
                if (com.squeeze.app.i18n.Translator.arabic) com.squeeze.app.i18n.tr(d) else "\u2066$d\u2069",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (stat.improved) Ink.good else Ink.mute,
                maxLines = 1,
            )
        }
        Text(stat.label, style = MaterialTheme.typography.labelSmall, color = Ink.mute, maxLines = 1)
    }
}

private fun fixed1(v: Double) = com.squeeze.core.text.Decimals.fixed(v, 1)
