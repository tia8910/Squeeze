package com.squeeze.app.ui.story

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.CountUp
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.core.story.ChapterKind
import com.squeeze.core.story.StoryChapter
import com.squeeze.core.story.YourStory

/** How long each chapter shows in story mode. */
private const val CHAPTER_MILLIS = 4_000

/**
 * The story played full screen, one chapter at a time: progress bars at the top, tap the right
 * side for the next, the left for the one before, press and hold to pause.
 */
@Composable
internal fun StoryPlayer(
    chapters: List<StoryChapter>,
    loadPhoto: suspend (String) -> Bitmap?,
    dateLabel: (StoryChapter) -> String,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    if (chapters.isEmpty()) return
    androidx.activity.compose.BackHandler(onBack = onClose)
    val reduce = rememberReducedMotion()
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val last = chapters.lastIndex

    // Which chapter the bar's value belongs to: a new chapter starts its bar from zero.
    var progressFor by remember { mutableIntStateOf(-1) }

    // Runs the current chapter's bar to the end, then moves on; holding pauses where it is.
    LaunchedEffect(index, paused) {
        if (progressFor != index) {
            progress.snapTo(0f)
            progressFor = index
        }
        if (paused) {
            progress.stop()
            return@LaunchedEffect
        }
        val left = ((1f - progress.value) * CHAPTER_MILLIS).toInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(left, easing = LinearEasing))
        if (index < last) index++
    }

    fun go(to: Int) {
        val next = to.coerceIn(0, last)
        if (next == index) return
        index = next
        paused = false
    }

    val chapter = chapters[index.coerceIn(0, last)]
    var pressedAt by remember { mutableStateOf(0L) }

    // Music under the story: Rise, then Epic, round again; held with the story, muted on request.
    val context = androidx.compose.ui.platform.LocalContext.current
    var musicOn by remember { mutableStateOf(StoryMusic.enabled(context)) }
    StoryMusic.Play(playing = musicOn && !paused)

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MotionColors.Navy, MotionColors.Night)))
            .drawBehind {
                // The blue aurora, still: calm behind the numbers.
                drawCircle(
                    Brush.radialGradient(
                        listOf(MotionColors.Blue.copy(alpha = 0.45f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.12f),
                        radius = size.width * 0.9f,
                    ),
                    radius = size.width * 0.9f,
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.12f),
                )
                drawCircle(
                    Brush.radialGradient(
                        listOf(MotionColors.BlueLight.copy(alpha = 0.22f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.55f),
                        radius = size.width * 0.7f,
                    ),
                    radius = size.width * 0.7f,
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.55f),
                )
            }
            .pointerInput(last) {
                detectTapGestures(
                    onPress = {
                        pressedAt = System.currentTimeMillis()
                        paused = true
                        tryAwaitRelease()
                        paused = false
                    },
                    onTap = { pos ->
                        // A hold is a pause, not a tap.
                        if (System.currentTimeMillis() - pressedAt < 300L) {
                            if (pos.x > size.width / 3f) go(index + 1) else go(index - 1)
                        }
                    },
                )
            }
            .semantics { contentDescription = com.squeeze.app.i18n.tr("Your story. Tap right for next, left for back, hold to pause.") },
    ) {
        key(index) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp)
                    .padding(top = 84.dp, bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val gold = chapter.record
                Text(
                    dateLabel(chapter),
                    color = Color(0xFFB9D3FF),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.entrance(0),
                )
                Text(
                    chapter.title,
                    color = if (gold) MotionColors.Gold else MotionColors.BlueLight,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp).entrance(0),
                )
                val photoIds = listOfNotNull(chapter.beforePhotoId, chapter.photoId)
                if (photoIds.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().weight(1f, fill = false).padding(vertical = 16.dp).entrance(1),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    ) {
                        photoIds.forEach { id ->
                            val bmp by produceState<Bitmap?>(null, id) { value = loadPhoto(id) }
                            // Sized to the photo itself, so the whole body shows, head to feet.
                            val ratio = bmp?.let { it.width.toFloat() / it.height.coerceAtLeast(1) } ?: 0.75f
                            Box(
                                Modifier
                                    .weight(1f, fill = false)
                                    .heightIn(max = if (photoIds.size == 2) 300.dp else 380.dp)
                                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                                    .clip(SqueezeShape.Card)
                                    .background(Color(0x33FFFFFF)),
                            ) {
                                bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
                            }
                        }
                    }
                }
                chapter.big?.let { big ->
                    val signed = chapter.kind == ChapterKind.MONTH || chapter.kind == ChapterKind.FAT_MILESTONE
                    CountUp(
                        big,
                        { v ->
                            (if (signed) YourStory.signed(v, chapter.bigDecimals) else com.squeeze.core.text.Decimals.fixed(v, chapter.bigDecimals)) + chapter.bigUnit
                        },
                        durationMillis = if (reduce) 1 else 1_100,
                    ) { shown ->
                        androidx.compose.material3.Text(
                            if (com.squeeze.app.i18n.Translator.arabic) com.squeeze.app.i18n.tr(shown) else "\u2066$shown\u2069",
                            color = if (gold) MotionColors.Gold else Color.White,
                            fontSize = if (photoIds.isEmpty()) 76.sp else 56.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(top = 8.dp).entrance(1),
                        )
                    }
                }
                Text(
                    chapter.caption,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.entrance(2),
                )
                Text(
                    chapter.coachLine,
                    color = Color(0xFFC9D6F0),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 18.dp).entrance(3),
                )
                if (index == last) {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        "Share my story",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .entrance(4)
                            .clip(SqueezeShape.Panel)
                            .background(Brush.linearGradient(listOf(MotionColors.BlueLight, MotionColors.Blue)))
                            .clickable(onClick = onShare)
                            .padding(vertical = 15.dp),
                    )
                }
            }
        }

        // Progress bars and close, like a story.
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                chapters.indices.forEach { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(SqueezeShape.Pill)
                            .background(Color.White.copy(alpha = 0.22f))
                            .drawBehind {
                                val f = when {
                                    i < index -> 1f
                                    i > index -> 0f
                                    else -> progress.value
                                }
                                drawRect(Color.White, size = size.copy(width = size.width * f))
                            },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (paused) {
                    Text("Paused", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(SqueezeShape.Pill)
                        .background(Color(0x6607101F))
                        .clickable(onClickLabel = com.squeeze.app.i18n.tr(if (musicOn) "Mute music" else "Play music")) {
                            musicOn = !musicOn
                            StoryMusic.setEnabled(context, musicOn)
                        },
                    contentAlignment = Alignment.Center,
                ) { com.squeeze.app.ui.components.Mark(if (musicOn) com.squeeze.app.ui.components.Marks.Music else com.squeeze.app.ui.components.Marks.Mute, Color.White, 22.dp) }
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(SqueezeShape.Pill)
                        .background(Color(0x6607101F))
                        .clickable(onClickLabel = com.squeeze.app.i18n.tr("Close"), onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Close, Color.White, 22.dp) }
            }
        }
    }
}
