package com.squeeze.app.ui.share

import com.squeeze.app.ui.components.switchRow
import com.squeeze.app.ui.components.SqueezeShape
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.squeeze.app.data.CoachRepository
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.core.coach.Achievements
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Counts and a trend line; the photo and the weight only when the user adds them. */
data class ShareStats(
    val weeks: Int,
    val bodyFatChange: Double?,
    val trend: List<Double>,
    val streakWeeks: Int,
    val workouts: Int,
    val awards: Int,
    /** The latest weight, shown only when the user chooses to. */
    val weightKg: Double? = null,
)

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val coach: CoachRepository,
    private val measurements: MeasurementDao,
    private val photos: com.squeeze.app.data.photo.ScanPhotoStore,
) : ViewModel() {

    private val _stats = MutableStateFlow<ShareStats?>(null)
    val stats: StateFlow<ShareStats?> = _stats.asStateFlow()

    /** The latest scan photo, decrypted only once the user chooses to put it on the card. */
    private val _photo = MutableStateFlow<Bitmap?>(null)
    val photo: StateFlow<Bitmap?> = _photo.asStateFlow()
    private val _hasPhoto = MutableStateFlow(false)
    val hasPhoto: StateFlow<Boolean> = _hasPhoto.asStateFlow()

    fun loadPhoto() {
        if (_photo.value != null) return
        viewModelScope.launch {
            val id = measurements.since(Long.MIN_VALUE).filter { it.photoId != null }.maxByOrNull { it.epochDay }?.photoId
                ?: return@launch
            _photo.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { photos.load(id) }
        }
    }

    fun load() {
        viewModelScope.launch {
            val inputs = coach.achievementInputs()
            // The smoothed trend, as on Body: a card should not show one noisy reading's swing.
            // Teens share effort and habits, not body size.
            val teen = coach.isTeen()
            val readings = if (teen) emptyList() else coach.bodyFatTrend().map { it.epochDay to it.level }
            _hasPhoto.value = measurements.since(Long.MIN_VALUE).any { it.photoId != null }
            val firstDay = (inputs.scanDays + inputs.workoutDays).minOrNull()
            val today = java.time.LocalDate.now().toEpochDay()
            _stats.value = ShareStats(
                weeks = firstDay?.let { ((today - it) / 7).toInt().coerceAtLeast(1) } ?: 1,
                bodyFatChange = if (readings.size >= 2) readings.last().second - readings.first().second else null,
                trend = readings.takeLast(12).map { it.second },
                streakWeeks = coach.streakWeeks(),
                workouts = inputs.workoutDays.size,
                awards = Achievements.all(inputs).count { it.earned },
                weightKg = if (teen) null else coach.trendWeightKg(),
            )
        }
    }
}

/** The four looks, each a three-stop gradient. */
private val Styles = listOf(
    Triple(0xFF2F8CFF.toInt(), 0xFF0E4BD8.toInt(), 0xFF081C45.toInt()),
    Triple(0xFFF59E0B.toInt(), 0xFFEA580C.toInt(), 0xFFDB2777.toInt()),
    Triple(0xFF22C55E.toInt(), 0xFF15803D.toInt(), 0xFF065F46.toInt()),
    Triple(0xFF334155.toInt(), 0xFF0F172A.toInt(), 0xFF020617.toInt()),
)

/**
 * A branded progress image to post or send, drawn on the phone.
 *
 * The body fat change, the user's latest photo and their weight are each the user's choice.
 * The photo and the weight are off until they turn them on; the photo is only decrypted then.
 */
@Composable
fun ShareScreen(viewModel: ShareViewModel = hiltViewModel()) {
    com.squeeze.app.ui.components.PhotoScreen()
    LaunchedEffect(Unit) { viewModel.load() }
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var style by remember { mutableIntStateOf(0) }
    var showFat by remember { mutableStateOf(true) }
    // Off until the user turns it on: a progress card is private by default.
    var withPhoto by remember { mutableStateOf(false) }
    var withWeight by remember { mutableStateOf(false) }
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val hasPhoto by viewModel.hasPhoto.collectAsStateWithLifecycle()
    val s = stats
    if (s == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.squeeze.app.ui.components.OrbitLoader() }
        return
    }
    val shown = photo?.takeIf { withPhoto }
    val weight = s.weightKg?.takeIf { withWeight }
    val card = remember(s, style, showFat, shown, weight) { renderCard(context, s, style, showFat && s.bodyFatChange != null, shown, weight) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val viewer = com.squeeze.app.ui.components.rememberPhotoViewer()
        Image(
            card.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CARD_W.toFloat() / CARD_H)
                .clip(SqueezeShape.Card)
                .clickable { viewer.open = card }
                .semantics { contentDescription = com.squeeze.app.i18n.tr("Preview of your progress card") },
        )

        Text("STYLE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Styles.forEachIndexed { i, (a, _, c) ->
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(SqueezeShape.Tile)
                        .background(Brush.linearGradient(listOf(Color(a), Color(c))))
                        .border(3.dp, if (style == i) MaterialTheme.colorScheme.onSurface else Color.Transparent, SqueezeShape.Tile)
                        .selectable(selected = style == i, role = androidx.compose.ui.semantics.Role.RadioButton) { style = i }
                        .semantics { contentDescription = com.squeeze.app.i18n.tr("Style {0}").replace("{0}", "${i + 1}") },
                )
            }
        }

        if (s.bodyFatChange != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Tile)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Tile)
                    .switchRow(showFat) { showFat = it }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show body fat change", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = showFat, onCheckedChange = null)
            }
        }

        if (hasPhoto) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Tile)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Tile)
                    .switchRow(withPhoto) { withPhoto = it; if (it) viewModel.loadPhoto() }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Include my photo", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = withPhoto, onCheckedChange = null)
            }
        }

        if (s.weightKg != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(SqueezeShape.Tile)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, SqueezeShape.Tile)
                    .switchRow(withWeight) { withWeight = it }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show my weight", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(checked = withWeight, onCheckedChange = null)
            }
        }

        PrimaryButton(text = "Share", onClick = { share(context, card) })
        com.squeeze.app.ui.components.SecondaryButton(text = "Save to Photos", onClick = { save(context, card) })
    }
}

private const val CARD_W = 1080
private const val CARD_H = 1350

/** Draws the card at post size with plain Android drawing, so it is the same image everywhere. */
private fun renderCard(context: Context, s: ShareStats, styleIndex: Int, showFat: Boolean, photo: Bitmap? = null, weightKg: Double? = null): Bitmap {
    val arabic = com.squeeze.app.i18n.Translator.arabic
    val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val (a, b, d) = Styles[styleIndex]
    val bg = Paint().apply {
        shader = LinearGradient(0f, 0f, CARD_W * 0.6f, CARD_H.toFloat(), intArrayOf(a, b, d), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }
    c.drawRect(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), bg)

    fun text(size: Float, bold: Boolean, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        this.alpha = alpha
        textSize = size
        typeface = if (arabic) {
            Typeface.create(
                androidx.core.content.res.ResourcesCompat.getFont(context, com.squeeze.app.R.font.readex_pro),
                if (bold) Typeface.BOLD else Typeface.NORMAL,
            )
        } else {
            Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    // In Arabic the card reads from the right: text that starts at a left position starts at
    // the same distance from the right edge instead.
    fun start(x: Float, width: Float) = if (arabic) CARD_W - x - width else x

    val pad = 84f
    // Header: the mark and name.
    context.getDrawable(com.squeeze.app.R.drawable.logo_squeeze_on_dark)?.let { logo ->
        logo.setBounds(pad.toInt(), 84, pad.toInt() + 72, 156)
        logo.draw(c)
    }
    c.drawText("Squeeze.fit", pad + 96, 136f, text(44f, true))
    val weeks = com.squeeze.app.i18n.tr(if (s.weeks == 1) "1 week" else "${s.weeks} weeks")
    val wp = text(36f, false, 215)
    // The opposite corner from the logo, which stays on the left in both languages.
    c.drawText(weeks, CARD_W - pad - wp.measureText(weeks), 134f, wp)

    val heading = com.squeeze.app.i18n.tr("MY PROGRESS")
    val hp = text(36f, true, 215)
    c.drawText(heading, start(pad, hp.measureText(heading)), 300f, hp)
    val (big, unit) = if (showFat && s.bodyFatChange != null) {
        "%+.1f%%".format(s.bodyFatChange).replace("-", "−") to com.squeeze.app.i18n.tr("body fat")
    } else {
        "${s.workouts}" to com.squeeze.app.i18n.tr("workouts done")
    }
    val bp = text(150f, true)
    val up = text(46f, true, 215)
    val bigWidth = bp.measureText(big)
    c.drawText(big, start(pad, bigWidth), 440f, bp)
    c.drawText(unit, start(pad + bigWidth + 24f, up.measureText(unit)), 440f, up)

    // With the user's photo, it takes the chart's place: cropped to fill, rounded like the tiles.
    if (photo != null) {
        val r = RectF(pad, 500f, CARD_W - pad, 860f)
        val scale = maxOf(r.width() / photo.width, r.height() / photo.height)
        val srcW = r.width() / scale
        val srcH = r.height() / scale
        val left = (photo.width - srcW) / 2f
        // Keep the head and shoulders in the crop rather than the middle of the body.
        val topSrc = ((photo.height - srcH) * 0.2f).coerceAtLeast(0f)
        val src = android.graphics.Rect(left.toInt(), topSrc.toInt(), (left + srcW).toInt(), (topSrc + srcH).toInt())
        c.save()
        c.clipPath(Path().apply { addRoundRect(r, 36f, 36f, Path.Direction.CW) })
        c.drawBitmap(photo, src, r, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        c.restore()
        drawTiles(c, s, pad, arabic, ::text, weightKg)
        c.drawText("squeeze.fit", pad, 1240f, text(34f, false, 190))
        return bmp
    }

    // Trend line, or a gentle rising line before there is a trend to draw.
    val top = 520f
    val bottom = 800f
    val values = s.trend.takeIf { it.size >= 2 }
    val points = if (values != null) {
        val lo = values.min()
        val hi = values.max().coerceAtLeast(lo + 0.1)
        values.mapIndexed { i, v ->
            val x = pad + (CARD_W - 2 * pad) * i / (values.size - 1)
            val y = top + (bottom - top) * ((v - lo) / (hi - lo)).toFloat()
            x to y
        }
    } else {
        listOf(pad to bottom - 40f, CARD_W / 2f to bottom - 140f, CARD_W - pad to top + 40f)
    }
    val line = Path().apply {
        moveTo(points.first().first, points.first().second)
        points.drop(1).forEach { (x, y) -> lineTo(x, y) }
    }
    val fill = Path(line).apply {
        lineTo(points.last().first, bottom + 40f)
        lineTo(points.first().first, bottom + 40f)
        close()
    }
    c.drawPath(fill, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, top, 0f, bottom + 40f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    })
    c.drawPath(line, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 9f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    })
    c.drawCircle(points.last().first, points.last().second, 16f, text(1f, false))

    drawTiles(c, s, pad, arabic, ::text, weightKg)
    c.drawText("squeeze.fit", pad, 1240f, text(34f, false, 190))
    return bmp
}

/** Three stat tiles along the bottom of the card. */
private fun drawTiles(c: Canvas, s: ShareStats, pad: Float, arabic: Boolean, text: (Float, Boolean, Int) -> Paint, weightKg: Double?) {
    val tiles = listOf(
        "${s.streakWeeks}" to com.squeeze.app.i18n.tr("week streak"),
        "${s.workouts}" to com.squeeze.app.i18n.tr("workouts"),
        // The weight takes the awards tile only when the user chose to show it.
        if (weightKg != null) "%.1f".format(weightKg) to com.squeeze.app.i18n.tr("kg") else "${s.awards}" to com.squeeze.app.i18n.tr("awards"),
    ).let { if (arabic) it.reversed() else it }
    val gap = 24f
    val w = (CARD_W - 2 * pad - 2 * gap) / 3
    tiles.forEachIndexed { i, (value, label) ->
        val left = pad + i * (w + gap)
        val r = RectF(left, 900f, left + w, 1110f)
        c.drawRoundRect(r, 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x29FFFFFF })
        val vp = text(64f, true, 255)
        c.drawText(value, r.centerX() - vp.measureText(value) / 2, 1005f, vp)
        val lp = text(32f, false, 215)
        c.drawText(label, r.centerX() - lp.measureText(label) / 2, 1065f, lp)
    }
}

private fun cardFile(context: Context, bmp: Bitmap): File {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    return File(dir, "squeeze-progress.png").apply { outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
}

private fun share(context: Context, bmp: Bitmap) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", cardFile(context, bmp))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, com.squeeze.app.i18n.tr("My progress with Squeeze Fit") + "\nhttps://squeeze.fit")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, com.squeeze.app.i18n.tr("Share progress")))
        com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.SHARE_OPENED, "card" to "progress")
    }.onFailure { Toast.makeText(context, com.squeeze.app.i18n.tr("Couldn't share the card."), Toast.LENGTH_SHORT).show() }
}

/** Saves to Pictures/Squeeze. Needs no permission on Android 10 and later. */
private fun save(context: Context, bmp: Bitmap) {
    val ok = runCatching {
        if (Build.VERSION.SDK_INT < 29) error("needs Android 10")
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "squeeze-progress-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Squeeze")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no uri")
        context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.isSuccess
    Toast.makeText(context, com.squeeze.app.i18n.tr(if (ok) "Saved to Photos" else "Use Share to save it instead."), Toast.LENGTH_SHORT).show()
}
