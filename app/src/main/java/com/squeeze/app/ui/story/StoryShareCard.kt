package com.squeeze.app.ui.story

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.squeeze.app.ui.components.switchRow
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.story.ChapterKind
import com.squeeze.core.story.Story
import com.squeeze.core.story.StoryChapter
import com.squeeze.core.story.StoryStat
import com.squeeze.core.story.YourStory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal const val STORY_CARD_W = 1080
internal const val STORY_CARD_H = 1920

private val NAVY: Int = 0xFF081C45.toInt()
private val NIGHT: Int = 0xFF050B18.toInt()
private val BLUE: Int = 0xFF1768FF.toInt()
private val BLUE_LIGHT: Int = 0xFF36A0FF.toInt()
private val GOLD: Int = 0xFFF5C55E.toInt()

/**
 * The share sheet over the story: a preview of the branded card, the photo switch (off until
 * the user turns it on) and Share. Drawn on the phone; nothing leaves it until the user shares.
 *
 * @param focus a single chapter to share; the whole story when null
 */
@Composable
internal fun StoryShareSheet(
    story: Story,
    focus: StoryChapter?,
    loadPhoto: suspend (String) -> Bitmap?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // Private by default: photos go on the card only once the user turns them on.
    var withPhotos by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf<Bitmap?>(null) }
    val beforeId = if (focus != null) focus.beforePhotoId else story.firstPhotoId
    val afterId = if (focus != null) focus.photoId else story.latestPhotoId?.takeIf { it != story.firstPhotoId }
    val hasPhotos = beforeId != null || afterId != null

    LaunchedEffect(story, focus, withPhotos) {
        val before = if (withPhotos) beforeId?.let { loadPhoto(it) } else null
        val after = if (withPhotos) afterId?.let { loadPhoto(it) } else null
        card = withContext(Dispatchers.Default) {
            runCatching { renderStoryCard(context, story, focus, before, after) }.getOrNull()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xCC050B18))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(SqueezeShape.SheetTop)
                .background(MaterialTheme.colorScheme.surface)
                // Taps on the sheet stay on the sheet.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (focus != null) "Share this chapter" else "Share your story",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(
                Modifier
                    .height(360.dp)
                    .aspectRatio(STORY_CARD_W.toFloat() / STORY_CARD_H)
                    .clip(SqueezeShape.Tile)
                    .background(Color(0xFF081C45)),
                contentAlignment = Alignment.Center,
            ) {
                card?.let {
                    Image(
                        it.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = com.squeeze.app.i18n.tr("Preview of your story card") },
                    )
                } ?: com.squeeze.app.ui.components.OrbitLoader()
            }
            if (hasPhotos) {
                Row(Modifier.fillMaxWidth().switchRow(withPhotos) { withPhotos = it }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Include photos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Off by default. Photos are private.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = withPhotos, onCheckedChange = null)
                }
            }
            PrimaryButton(text = "Share", onClick = { card?.let { shareStoryCard(context, it) } }, enabled = card != null)
            SecondaryButton(text = "Close", onClick = onDismiss)
        }
    }
}

/** Draws the 1080 × 1920 story card with plain Android drawing, the same image on every phone. */
internal fun renderStoryCard(
    context: Context,
    story: Story,
    focus: StoryChapter?,
    beforePhoto: Bitmap?,
    afterPhoto: Bitmap?,
): Bitmap {
    val arabic = com.squeeze.app.i18n.Translator.arabic
    val w = STORY_CARD_W.toFloat()
    val h = STORY_CARD_H.toFloat()
    val bmp = Bitmap.createBitmap(STORY_CARD_W, STORY_CARD_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val tr = { s: String -> com.squeeze.app.i18n.Translator.tr(s) }

    // Navy into night, with the blue aurora.
    c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h, NAVY, NIGHT, Shader.TileMode.CLAMP) })
    fun glow(x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        val center = (color and 0x00FFFFFF) or (alpha shl 24)
        c.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(x, y, r, center, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        })
    }
    glow(180f, 260f, 820f, BLUE, 150)
    glow(980f, 760f, 640f, BLUE_LIGHT, 90)
    glow(520f, 1880f, 860f, BLUE, 80)

    val readex = if (arabic) runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, com.squeeze.app.R.font.readex_pro) }.getOrNull() else null
    fun paint(size: Float, bold: Boolean, color: Int = android.graphics.Color.WHITE, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.alpha = alpha
        textSize = size
        typeface = Typeface.create(readex ?: Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    val pad = 84f
    val inner = w - 2 * pad

    // The brand: logo and "Squeeze.fit", left to right in every language.
    context.getDrawable(com.squeeze.app.R.drawable.logo_squeeze_on_dark)?.let { logo ->
        logo.setBounds(pad.toInt(), 96, pad.toInt() + 96, 192)
        logo.draw(c)
    }
    val brand = paint(58f, true).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    c.drawText("Squeeze", pad + 120f, 166f, brand)
    val brandFit = Paint(brand).apply { color = BLUE_LIGHT }
    c.drawText(".fit", pad + 120f + brand.measureText("Squeeze"), 166f, brandFit)

    // In Arabic the card reads from the right: text sits as far from the right edge as it would from the left.
    fun put(text: String, x: Float, y: Float, p: Paint) = c.drawText(text, if (arabic) w - x - p.measureText(text) else x, y, p)

    var y = 330f
    // Kicker and headline.
    val kicker = tr(if (focus != null) "MY STORY · ${focus.title.uppercase()}" else "MY STORY SO FAR")
    put(kicker, pad, y, paint(36f, true, BLUE_LIGHT))
    y += 30f
    val headline = when {
        focus != null -> focus.big?.let { bigText(it, focus) } ?: tr(focus.title)
        story.startBodyFat != null && story.nowBodyFat != null && story.checkIns >= 2 ->
            "\u2066${fixed1(story.startBodyFat!!)}% → ${fixed1(story.nowBodyFat!!)}%\u2069"
        // Day one: the starting figure, not a count of nothing.
        story.workouts == 0 -> story.startBodyFat?.let { "\u2066${fixed1(it)}%\u2069" } ?: tr("Day one")
        else -> tr(if (story.workouts == 1) "1 workout" else "${story.workouts} workouts")
    }
    val headPaint = paint(if (headline.length > 14) 96f else 120f, true)
    while (headPaint.measureText(headline) > inner && headPaint.textSize > 48f) headPaint.textSize -= 4f
    y += headPaint.textSize
    put(headline, pad, y, headPaint)
    // Arabic letters hang lower than Latin ones.
    y += (headPaint.descent() - headPaint.textSize * 0.22f).coerceAtLeast(0f)
    val sub = if (focus != null) tr(focus.caption) else tr(story.subtitle)
    val subPaint = paint(40f, false, alpha = 215)
    wrap(sub, subPaint, inner).take(2).forEach { line ->
        y += 56f
        put(line, pad, y, subPaint)
    }
    y += 50f

    // Start → now, one row per figure.
    val rows: List<Triple<String, String, Pair<String?, Boolean>>> = if (focus != null) {
        focus.stats.take(4).map { s -> Triple(tr(s.label), tr(s.text), (s.deltaText?.let(tr) to s.improved)) }
    } else {
        buildList<Triple<String, String, Pair<String?, Boolean>>> {
            fun row(label: String, a: Double?, b: Double?, unit: String, good: Int) {
                if (a == null || b == null) return
                val d = b - a
                val stat = StoryStat(label, b, unit, 1, d, good)
                add(Triple(tr(label), if (story.checkIns < 2) "\u2066${fixed1(b)}\u2069".let { v -> if (unit == "%") "\u2066${fixed1(b)}%\u2069" else if (arabic) "$v ${tr(unit.trim())}" else "\u2066${fixed1(b)}$unit\u2069" } else if (arabic && unit.isNotBlank() && unit != "%") "\u2066${fixed1(a)} → ${fixed1(b)}\u2069 ${tr(unit.trim())}" else "\u2066${fixed1(a)}$unit → ${fixed1(b)}$unit\u2069", ((if (story.checkIns >= 2) stat.deltaText?.let(tr) else null) to stat.improved)))
            }
            row("Body fat", story.startBodyFat, story.nowBodyFat, "%", -1)
            row("Weight", story.startWeight, story.nowWeight, " kg", 0)
            row("Lean mass", story.startLean, story.nowLean, " kg", 1)
            if (isEmpty()) {
                add(Triple(tr("Check-ins"), "${story.checkIns}", null to false))
                add(Triple(tr("Workouts"), "${story.workouts}", null to false))
                add(Triple(tr("Records"), "${story.records}", null to false))
            }
        }
    }
    val rowH = 118f
    rows.forEach { (label, value, delta) ->
        val r = RectF(pad, y, w - pad, y + rowH)
        c.drawRoundRect(r, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF })
        val base = y + rowH / 2 + 14f
        put(label, pad + 36f, base, paint(36f, false, alpha = 200))
        val deltaText = delta.first
        val dp = paint(36f, true, if (delta.second) 0xFF3DDC97.toInt() else 0xFFB9D3FF.toInt())
        val deltaW = deltaText?.let { dp.measureText(it) + 28f } ?: 0f
        val vp = paint(44f, true)
        c.drawText(value, if (arabic) pad + 36f + deltaW else w - pad - 36f - deltaW - vp.measureText(value), base, vp)
        deltaText?.let { c.drawText(it, if (arabic) pad + 36f else w - pad - 36f - dp.measureText(it), base, dp) }
        y += rowH + 16f
    }

    // The photo pair, only when the user chose it.
    val photos = listOfNotNull(beforePhoto?.let { it to "Day one" }, afterPhoto?.let { it to (if (focus != null) focus.title else "Today") })
    if (photos.isNotEmpty()) {
        y += 14f
        val gap = 24f
        val pw = if (photos.size == 2) (inner - gap) / 2 else inner * 0.6f
        val ph = 460f
        photos.forEachIndexed { i, (photo, label) ->
            val left = if (photos.size == 2) pad + i * (pw + gap) else pad + (inner - pw) / 2
            val r = RectF(left, y, left + pw, y + ph)
            drawCropped(c, photo, r)
            val lp = paint(30f, true)
            val tw = lp.measureText(tr(label))
            val tag = RectF(r.left + 20f, r.top + 20f, r.left + 20f + tw + 36f, r.top + 76f)
            c.drawRoundRect(tag, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99000000.toInt() })
            c.drawText(tr(label), tag.left + 18f, tag.bottom - 18f, lp)
        }
        y += ph + 30f
    }

    // Key milestones, as many as fit above the footer.
    val milestones = keyMilestones(story, focus)
    if (milestones.isNotEmpty() && y < h - 340f) {
        y += 40f
        put(tr("MILESTONES"), pad, y, paint(32f, true, BLUE_LIGHT))
        y += 20f
        val mp = paint(38f, true)
        for (m in milestones) {
            if (y + 70f > h - 190f) break
            y += 70f
            c.drawCircle(if (arabic) w - pad - 12f else pad + 12f, y - 12f, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (m.record) GOLD else BLUE_LIGHT })
            var text = tr(m.title)
            while (mp.measureText(text) > inner - 60f && text.length > 4) text = text.dropLast(2) + "…"
            put(text, pad + 44f, y, mp)
        }
    }

    // Footer.
    val fp = paint(34f, false, alpha = 190)
    val footer = tr("Made with Squeeze.fit")
    c.drawText(footer, (w - fp.measureText(footer)) / 2f, h - 96f, fp)
    return bmp
}

/** The chapters worth listing on a card: whole points lost, workout counts, records, the streak. */
private fun keyMilestones(story: Story, focus: StoryChapter?): List<StoryChapter> {
    val kinds = setOf(ChapterKind.FAT_MILESTONE, ChapterKind.WORKOUT_MILESTONE, ChapterKind.RECORD, ChapterKind.LOWEST, ChapterKind.STREAK, ChapterKind.FIRST_WORKOUT)
    val all = story.chapters.filter { it.kind in kinds && (focus == null || it.epochDay <= focus.epochDay) && it != focus }
    // The latest of each kind first, then anything else, newest first.
    val latestPerKind = all.groupBy { it.kind }.values.map { it.last() }.sortedByDescending { it.epochDay }
    return (latestPerKind + all.reversed()).distinct().take(5)
}

private fun bigText(value: Double, ch: StoryChapter): String {
    val signed = ch.kind == ChapterKind.MONTH || ch.kind == ChapterKind.FAT_MILESTONE
    val number = if (signed) YourStory.signed(value, ch.bigDecimals) else com.squeeze.core.text.Decimals.fixed(value, ch.bigDecimals)
    return number + ch.bigUnit
}

private fun fixed1(v: Double) = com.squeeze.core.text.Decimals.fixed(v, 1)

/** Fills [r] with [photo], cropped to cover, keeping the head and shoulders in frame. */
private fun drawCropped(c: Canvas, photo: Bitmap, r: RectF) {
    val scale = maxOf(r.width() / photo.width, r.height() / photo.height)
    val srcW = r.width() / scale
    val srcH = r.height() / scale
    val left = (photo.width - srcW) / 2f
    val top = ((photo.height - srcH) * 0.2f).coerceAtLeast(0f)
    val src = Rect(left.toInt(), top.toInt(), (left + srcW).toInt(), (top + srcH).toInt())
    c.save()
    c.clipPath(Path().apply { addRoundRect(r, 36f, 36f, Path.Direction.CW) })
    c.drawBitmap(photo, src, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    c.restore()
}

/** Breaks [text] into lines no wider than [width]. */
private fun wrap(text: String, paint: Paint, width: Float): List<String> {
    val lines = mutableListOf<String>()
    var line = ""
    text.split(' ').forEach { word ->
        val next = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(next) <= width || line.isEmpty()) {
            line = next
        } else {
            lines += line
            line = word
        }
    }
    if (line.isNotEmpty()) lines += line
    return lines
}

/** Shares the card through the app's FileProvider, the same way the progress card does. */
internal fun shareStoryCard(context: Context, bmp: Bitmap) {
    runCatching {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "squeeze-story.png").apply { outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, com.squeeze.app.i18n.tr("My story with Squeeze Fit") + "\nhttps://squeeze.fit")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, com.squeeze.app.i18n.tr("Share your story")))
        com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.SHARE_OPENED, "card" to "story")
    }.onFailure { Toast.makeText(context, com.squeeze.app.i18n.tr("Couldn't share the card."), Toast.LENGTH_SHORT).show() }
}
