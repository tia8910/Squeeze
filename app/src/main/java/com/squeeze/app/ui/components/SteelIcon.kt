package com.squeeze.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squeeze.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/** An icon's object: a still of it at rest, and a sheet of its movement. */
internal class SteelArt(val still: Int, val move: Int)

/** The 3D objects, by the name of the line icon each one stands for. */
internal object SteelSet {
    /** A sheet holds [COLS] by [ROWS] pictures, and the last leads back to the first. */
    const val COLS = 7
    const val ROWS = 4
    const val FRAMES = COLS * ROWS

    /** The tile fills this much of its picture; the rest is its shadow and what stands over its edge. */
    const val TILE = 0.7406f

    private val byName: Map<String, SteelArt> = mapOf(
        "award" to SteelArt(R.drawable.steel_award_still, R.drawable.steel_award_move),
        "ball" to SteelArt(R.drawable.steel_ball_still, R.drawable.steel_ball_move),
        "bar" to SteelArt(R.drawable.steel_bar_still, R.drawable.steel_bar_move),
        "basket" to SteelArt(R.drawable.steel_basket_still, R.drawable.steel_basket_move),
        "bed" to SteelArt(R.drawable.steel_bed_still, R.drawable.steel_bed_move),
        "bell" to SteelArt(R.drawable.steel_bell_still, R.drawable.steel_bell_move),
        "bike" to SteelArt(R.drawable.steel_bike_still, R.drawable.steel_bike_move),
        "bolt" to SteelArt(R.drawable.steel_bolt_still, R.drawable.steel_bolt_move),
        "bulb" to SteelArt(R.drawable.steel_bulb_still, R.drawable.steel_bulb_move),
        "cable" to SteelArt(R.drawable.steel_cable_still, R.drawable.steel_cable_move),
        "calendar" to SteelArt(R.drawable.steel_calendar_still, R.drawable.steel_calendar_move),
        "camera" to SteelArt(R.drawable.steel_camera_still, R.drawable.steel_camera_move),
        "check" to SteelArt(R.drawable.steel_check_still, R.drawable.steel_check_move),
        "climb" to SteelArt(R.drawable.steel_climb_still, R.drawable.steel_climb_move),
        "clock" to SteelArt(R.drawable.steel_clock_still, R.drawable.steel_clock_move),
        "cloud" to SteelArt(R.drawable.steel_cloud_still, R.drawable.steel_cloud_move),
        "compare" to SteelArt(R.drawable.steel_compare_still, R.drawable.steel_compare_move),
        "crown" to SteelArt(R.drawable.steel_crown_still, R.drawable.steel_crown_move),
        "drop" to SteelArt(R.drawable.steel_drop_still, R.drawable.steel_drop_move),
        "film" to SteelArt(R.drawable.steel_film_still, R.drawable.steel_film_move),
        "flame" to SteelArt(R.drawable.steel_flame_still, R.drawable.steel_flame_move),
        "fuel" to SteelArt(R.drawable.steel_fuel_still, R.drawable.steel_fuel_move),
        "gallery" to SteelArt(R.drawable.steel_gallery_still, R.drawable.steel_gallery_move),
        "globe" to SteelArt(R.drawable.steel_globe_still, R.drawable.steel_globe_move),
        "glove" to SteelArt(R.drawable.steel_glove_still, R.drawable.steel_glove_move),
        "insights" to SteelArt(R.drawable.steel_insights_still, R.drawable.steel_insights_move),
        "kettlebell" to SteelArt(R.drawable.steel_kettlebell_still, R.drawable.steel_kettlebell_move),
        "lock" to SteelArt(R.drawable.steel_lock_still, R.drawable.steel_lock_move),
        "machine" to SteelArt(R.drawable.steel_machine_still, R.drawable.steel_machine_move),
        "mic" to SteelArt(R.drawable.steel_mic_still, R.drawable.steel_mic_move),
        "moon" to SteelArt(R.drawable.steel_moon_still, R.drawable.steel_moon_move),
        "music" to SteelArt(R.drawable.steel_music_still, R.drawable.steel_music_move),
        "notebook" to SteelArt(R.drawable.steel_notebook_still, R.drawable.steel_notebook_move),
        "person" to SteelArt(R.drawable.steel_person_still, R.drawable.steel_person_move),
        "plate" to SteelArt(R.drawable.steel_plate_still, R.drawable.steel_plate_move),
        "plus" to SteelArt(R.drawable.steel_plus_still, R.drawable.steel_plus_move),
        "racket" to SteelArt(R.drawable.steel_racket_still, R.drawable.steel_racket_move),
        "ruler" to SteelArt(R.drawable.steel_ruler_still, R.drawable.steel_ruler_move),
        "run" to SteelArt(R.drawable.steel_run_still, R.drawable.steel_run_move),
        "scale" to SteelArt(R.drawable.steel_scale_still, R.drawable.steel_scale_move),
        "scan" to SteelArt(R.drawable.steel_scan_still, R.drawable.steel_scan_move),
        "share" to SteelArt(R.drawable.steel_share_still, R.drawable.steel_share_move),
        "shield" to SteelArt(R.drawable.steel_shield_still, R.drawable.steel_shield_move),
        "steps" to SteelArt(R.drawable.steel_steps_still, R.drawable.steel_steps_move),
        "stretch" to SteelArt(R.drawable.steel_stretch_still, R.drawable.steel_stretch_move),
        "sun" to SteelArt(R.drawable.steel_sun_still, R.drawable.steel_sun_move),
        "sunrise" to SteelArt(R.drawable.steel_sunrise_still, R.drawable.steel_sunrise_move),
        "sunset" to SteelArt(R.drawable.steel_sunset_still, R.drawable.steel_sunset_move),
        "swim" to SteelArt(R.drawable.steel_swim_still, R.drawable.steel_swim_move),
        "target" to SteelArt(R.drawable.steel_target_still, R.drawable.steel_target_move),
        "today" to SteelArt(R.drawable.steel_today_still, R.drawable.steel_today_move),
        "train" to SteelArt(R.drawable.steel_train_still, R.drawable.steel_train_move),
        "you" to SteelArt(R.drawable.steel_you_still, R.drawable.steel_you_move),
    )

    fun of(icon: ImageVector): SteelArt? = byName[icon.name]

    // Kept, so a page of icons does not read the same tile from storage once for each of them.
    private val pictures = object : LruCache<Int, ImageBitmap>(48) {}

    fun picture(context: Context, id: Int): ImageBitmap = pictures.get(id)
        ?: BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap().also { pictures.put(id, it) }

    // A sheet is about 3 MB open. The last few stay, so a second tap answers at once.
    private val sheets = object : LruCache<Int, ImageBitmap>(5) {}
    private val loading = Dispatchers.IO.limitedParallelism(2)

    /** The movement of [art], read off the main thread; null when it cannot be read. */
    suspend fun sheet(context: Context, art: SteelArt): ImageBitmap? = sheets.get(art.move) ?: withContext(loading) {
        try {
            val options = BitmapFactory.Options().apply { inScaled = false }
            BitmapFactory.decodeResource(context.resources, art.move, options)?.asImageBitmap()?.also { sheets.put(art.move, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Out of memory included: the icon stays still.
            null
        }
    }
}

private const val PLAY_MS = 2600

/** Eases in and out, so a movement starts from rest and settles back into it. */
private fun eased(p: Float) = p * p * (3f - 2f * p)

/**
 * A steel tile with a 3D object on it.
 *
 * It moves once when it first comes on screen and again under a finger, then rests: a page being
 * read draws no frames. The tilt, the light crossing the metal and the object's drift over it are
 * worked out for every frame the phone draws. The object's own movement is a short set of
 * pictures, and each frame is a blend of the two nearest, so it glides at any refresh rate.
 *
 * @param icon the line icon it stands for. One without a 3D object is pressed into the tile.
 */
@Composable
internal fun SteelTile(icon: ImageVector, size: Dp, gold: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val reduce = rememberReduceMotion()
    val art = remember(icon) { SteelSet.of(icon) }
    val tile = remember(gold) { SteelSet.picture(context, if (gold) R.drawable.steel_tile_gold else R.drawable.steel_tile_steel) }
    val still = remember(art) { art?.let { SteelSet.picture(context, it.still) } }
    var sheet by remember(art) { mutableStateOf<ImageBitmap?>(null) }
    val play = remember(art) { Animatable(0f) }
    // 0 until the icon is seen; each play after that adds one.
    var plays by remember(art) { mutableIntStateOf(0) }
    var wait by remember { mutableIntStateOf(0) }

    LaunchedEffect(plays, reduce) {
        if (plays == 0 || reduce) return@LaunchedEffect
        if (plays == 1) delay(wait.toLong())
        sheet = art?.let { SteelSet.sheet(context, it) }
        play.snapTo(0f)
        play.animateTo(1f, tween(PLAY_MS, easing = LinearEasing))
        play.snapTo(0f)
        sheet = null
    }

    val whole = size / SteelSet.TILE
    Box(
        modifier
            .size(size)
            .onGloballyPositioned {
                if (plays > 0 || reduce) return@onGloballyPositioned
                val seen = it.boundsInWindow()
                if (seen.width > 0f && seen.height > 0f) {
                    // Icons near each other start one after another, as a wave across the page.
                    wait = 120 + ((seen.left * 0.7f + seen.top * 0.4f) / density).toInt().mod(420)
                    plays = 1
                }
            }
            .pointerInput(art) {
                // Watches for a finger without taking the tap from the row it sits in.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToDownIgnoreConsumed() } && !play.isRunning) plays = plays.coerceAtLeast(1) + 1
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.requiredSize(whole).graphicsLayer {
                val e = eased(play.value)
                val lift = sin(PI.toFloat() * e)
                rotationY = 15f * sin(2f * PI.toFloat() * e)
                rotationX = -9f * lift * lift
                val s = 1f + 0.06f * lift * lift
                scaleX = s
                scaleY = s
                cameraDistance = 10f * density
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                fill(tile)
                val p = play.value
                if (p > 0f) light(eased(p), gold)
            }
            if (still != null) {
                val moving = sheet != null
                Canvas(
                    Modifier.fillMaxSize().graphicsLayer {
                        // The object stands above the tile, so it drifts a little further than it.
                        val e = eased(play.value)
                        val lift = sin(PI.toFloat() * e)
                        translationX = 0.035f * this.size.width * sin(2f * PI.toFloat() * e)
                        translationY = -0.025f * this.size.height * lift * lift
                        // Two pictures add up to one only in a layer of their own.
                        compositingStrategy = if (moving) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                    },
                ) {
                    val frames = sheet
                    if (frames == null) {
                        fill(still)
                    } else {
                        val at = eased(play.value) * SteelSet.FRAMES
                        val i = at.toInt()
                        val part = at - i
                        frame(frames, i % SteelSet.FRAMES, 1f - part, BlendMode.SrcOver)
                        if (part > 0f) frame(frames, (i + 1) % SteelSet.FRAMES, part, BlendMode.Plus)
                    }
                }
            } else {
                // No object for this one: its line icon, pressed into the metal.
                val ink = if (gold) Color(0xFF3A2404) else Color(0xFF0A2360)
                Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(size * 0.54f).graphicsLayer { translationY = density })
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(size * 0.54f))
            }
        }
    }
}

private fun DrawScope.fill(image: ImageBitmap) = drawImage(
    image,
    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
    filterQuality = FilterQuality.High,
)

private fun DrawScope.frame(sheet: ImageBitmap, i: Int, alpha: Float, blend: BlendMode) {
    val w = sheet.width / SteelSet.COLS
    val h = sheet.height / SteelSet.ROWS
    drawImage(
        sheet,
        srcOffset = IntOffset(i % SteelSet.COLS * w, i / SteelSet.COLS * h),
        srcSize = IntSize(w, h),
        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
        alpha = alpha.coerceIn(0f, 1f),
        blendMode = blend,
        filterQuality = FilterQuality.High,
    )
}

/** A band of light crossing the metal, kept inside the tile. */
private fun DrawScope.light(e: Float, gold: Boolean) {
    val side = size.width * SteelSet.TILE
    val from = (size.width - side) / 2f
    val shape = Path().apply { addRoundRect(RoundRect(Rect(from, from, from + side, from + side), CornerRadius(side * 0.3f))) }
    val x = from + side * (-0.5f + 2f * e)
    val strength = sin(PI.toFloat() * e).coerceIn(0f, 1f)
    val glow = if (gold) Color(0xFFFFF3C4) else Color.White
    clipPath(shape) {
        drawRect(
            Brush.linearGradient(
                0f to glow.copy(alpha = 0f), 0.42f to glow.copy(alpha = 0.16f * strength), 0.5f to glow.copy(alpha = 0.62f * strength),
                0.58f to glow.copy(alpha = 0.16f * strength), 1f to glow.copy(alpha = 0f),
                start = Offset(x - side * 0.42f, from), end = Offset(x + side * 0.42f, from + side * 0.4f),
            ),
        )
    }
}
