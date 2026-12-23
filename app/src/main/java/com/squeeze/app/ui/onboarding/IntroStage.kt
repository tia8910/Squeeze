package com.squeeze.app.ui.onboarding

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.squeeze.app.R
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.plinth
import com.squeeze.app.ui.motion.rememberCoachHologram
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.motion.rememberSeconds
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.motion.HoloBody
import com.squeeze.core.motion.StageFrame
import com.squeeze.core.motion.StageLook
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.workout.Discipline
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The steps of the first launch, in order. */
internal enum class IntroStep { LANGUAGE, WELCOME, NAME, GOAL, SPORTS, BODY, TARGET, WEEK, SAFETY, PLAN }

/**
 * What the light on the stage shows: the step, and every answer that changes him.
 *
 * @param softness and [build] the body today, [goalSoftness] and [goalBuild] the one aimed for;
 *   see [StageLook]
 * @param pulse goes up when an answer is worth a blink of light
 */
internal data class IntroScene(
    val step: IntroStep,
    val name: String = "",
    val sports: Set<Discipline> = emptySet(),
    val heightCm: Int = 175,
    val softness: Float = 0f,
    val build: Float = 0f,
    val goalSoftness: Float = 0f,
    val goalBuild: Float = 0f,
    val days: List<Boolean> = List(7) { false },
    val time: TrainingTime? = null,
    val locked: Boolean = false,
    val pulse: Int = 0,
)

/** The muscles a sport works most, for lighting them up. */
private fun Discipline.muscles(): List<MuscleGroup> = when (this) {
    Discipline.GYM, Discipline.CROSSFIT ->
        listOf(MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.ARMS, MuscleGroup.ABS, MuscleGroup.LEGS)
    Discipline.CALISTHENICS -> listOf(MuscleGroup.SHOULDERS, MuscleGroup.CHEST, MuscleGroup.ARMS, MuscleGroup.ABS)
    Discipline.PILATES -> listOf(MuscleGroup.ABS)
    Discipline.YOGA -> listOf(MuscleGroup.ABS, MuscleGroup.LEGS)
    Discipline.RUNNING, Discipline.CYCLING, Discipline.TEAM_SPORTS -> listOf(MuscleGroup.LEGS)
    Discipline.SWIMMING -> listOf(MuscleGroup.SHOULDERS, MuscleGroup.ARMS, MuscleGroup.ABS)
    Discipline.HIIT -> listOf(MuscleGroup.CHEST, MuscleGroup.ABS, MuscleGroup.LEGS)
    Discipline.MARTIAL_ARTS, Discipline.CLIMBING -> listOf(MuscleGroup.SHOULDERS, MuscleGroup.ARMS)
    Discipline.RACKET -> listOf(MuscleGroup.SHOULDERS, MuscleGroup.ARMS, MuscleGroup.LEGS)
}

/** Sun or moon for a time of day: where it hangs across and down the stage, and its colour. */
private class Daylight(val x: Float, val y: Float, val colour: Color, val moon: Boolean = false)

private fun daylight(time: TrainingTime?) = when (time) {
    TrainingTime.EARLY_MORNING, TrainingTime.MORNING -> Daylight(0.15f, 0.36f, Color(0xFFFFBA3C))
    TrainingTime.AFTERNOON -> Daylight(0.83f, 0.09f, Color(0xFFFFD92E))
    TrainingTime.NIGHT -> Daylight(0.17f, 0.11f, Color(0xFFCEDFFF), moon = true)
    TrainingTime.EVENING, null -> Daylight(0.85f, 0.38f, Color(0xFFFF8024))
}

private val BodyInk = intArrayOf(
    0xFF0F2F73.toInt(), 0xFF1450C8.toInt(), 0xFF1768FF.toInt(), 0xFF2A86FF.toInt(), 0xFF36A0FF.toInt(),
    0xFF64B6FF.toInt(), 0xFF9CCBFF.toInt(), 0xFFCFE6FF.toInt(), Color.White.toArgb(),
)
/** The same light on a light ground, where the brightest point is the deepest blue. */
private val BodyInkOnLight = intArrayOf(
    0xFFC4D8FA.toInt(), 0xFF9CC0F9.toInt(), 0xFF74A6F8.toInt(), 0xFF4A8BF7.toInt(), 0xFF2A76FB.toInt(),
    0xFF1768FF.toInt(), 0xFF1254D6.toInt(), 0xFF0D3C9C.toInt(), 0xFF081C45.toInt(),
)
private val SunInkOnLight = intArrayOf(0xFFF5B04A.toInt(), 0xFFEE952A.toInt(), 0xFFDF7A12.toInt(), 0xFFB85B06.toInt())
private val MoonInkOnLight = intArrayOf(0xFFA3B8E6.toInt(), 0xFF7891D2.toInt(), 0xFF4C69B4.toInt(), 0xFF263F82.toInt())
private val SunInk = intArrayOf(0xFFE98A1C.toInt(), 0xFFFFB52E.toInt(), 0xFFFFD75E.toInt(), 0xFFFFF3C4.toInt())
private val MoonInk = intArrayOf(0xFF7F9FE0.toInt(), 0xFFB4CAF7.toInt(), 0xFFDFE9FF.toInt(), Color.White.toArgb())

/** The coach's cut out photo, and where the body stands on it, as the light was made from it. */
private const val PHOTO_TOP = 0.05785f
private const val PHOTO_TALL = 0.94112f
private const val PHOTO_MIDDLE = 0.51589f
private const val PHOTO_SHAPE = 0.55785f

private const val LASER_FROM = 0.5f
private const val LASER_SECONDS = 2.3f

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * The stage behind the first launch: one body of light that stays from the first screen to the
 * plan while the answers change him. Drag sideways to turn him. With reduced motion every change
 * shows at once and nothing moves by itself.
 *
 * @param room the bottom of the space he has, in pixels: the top of the panel over the stage
 * @param head the top of it, under the bar
 * @param lightness 0 on the dark ground, 1 on the light one, and between them while the look changes
 */
@Composable
internal fun IntroStage(scene: IntroScene, head: Float, room: () -> Float, lightness: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val body = rememberCoachHologram()
    val photo = ImageBitmap.imageResource(R.drawable.coach_cut)
    val still = rememberReducedMotion()
    val seconds = rememberSeconds(running = !still)
    val density = LocalDensity.current.density
    val painter = remember { StagePainter(density, outfit(context)) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    // The word or the padlock, as places for the points, made off the main thread.
    var shape by remember { mutableStateOf<FloatArray?>(null) }
    val letters = scene.step == IntroStep.NAME && scene.name.isNotBlank()
    val lock = scene.step == IntroStep.SAFETY
    val roomNow = room().roundToInt()
    LaunchedEffect(letters, lock, scene.name, scene.locked, size, roomNow, body) {
        val n = body?.size ?: return@LaunchedEffect
        if (size.width == 0 || roomNow <= head || !(letters || lock)) return@LaunchedEffect
        delay(16)
        shape = withContext(Dispatchers.Default) {
            spots(context, if (letters) scene.name.trim() else null, scene.locked, size.width.toFloat(), head, roomNow - head)
                ?.let { StageFrame.scatter(it, n) }
        }
    }
    LaunchedEffect(scene.pulse) { if (scene.pulse > 0) painter.look.flash = 1f }
    LaunchedEffect(scene.step) {
        painter.enter(scene.step, seconds())
        if (scene.step == IntroStep.PLAN && !still) painter.look.burst = 1f
    }

    var turned by remember { mutableFloatStateOf(0f) }
    Canvas(
        modifier
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, by ->
                    change.consume()
                    turned += by / density * 0.012f
                }
            }
            .clearAndSetSemantics {},
    ) {
        painter.draw(this, body ?: return@Canvas, photo, scene, shape, head, room(), seconds(), turned, still, lightness)
    }
}

/** Outfit at a readable weight, for what is written on the stage. */
private fun outfit(context: android.content.Context): Typeface? =
    runCatching { ResourcesCompat.getFont(context, R.font.outfit) }.getOrNull()

/** The places inside [word], or inside a padlock when it is null, in screen pixels. */
private fun spots(context: android.content.Context, word: String?, locked: Boolean, width: Float, top: Float, tall: Float): FloatArray? {
    val w = 380
    val k = width / w
    val h = (tall / k).toInt().coerceIn(40, 900)
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    if (word != null) {
        ink.typeface = outfit(context)
        ink.fontVariationSettings = "'wght' 600"
        ink.textAlign = Paint.Align.CENTER
        ink.textSize = min(146f, h * 0.7f)
        val wide = ink.measureText(word)
        if (wide > w - 44) ink.textSize *= (w - 44) / wide
        canvas.drawText(word, w / 2f, h * 0.5f - (ink.ascent() + ink.descent()) / 2, ink)
    } else {
        val u = min(w * 0.5f, h * 0.48f)
        val cx = w / 2f
        val cy = h * 0.6f
        // Open, the shackle stands up out of the body on one leg.
        val up = if (locked) 0f else u * 0.17f
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = u * 0.13f
        val shackle = android.graphics.Path().apply {
            moveTo(cx - u * 0.29f, cy - u * 0.3f)
            lineTo(cx - u * 0.29f, cy - u * 0.55f - up)
            arcTo(cx - u * 0.29f, cy - u * 0.84f - up, cx + u * 0.29f, cy - u * 0.26f - up, 180f, 180f, false)
            lineTo(cx + u * 0.29f, cy - u * (if (locked) 0.3f else 0.52f) - up)
        }
        canvas.drawPath(shackle, ink)
        ink.style = Paint.Style.FILL
        canvas.drawRoundRect(cx - u * 0.5f, cy - u * 0.32f, cx + u * 0.5f, cy + u * 0.48f, u * 0.13f, u * 0.13f, ink)
        ink.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        canvas.drawCircle(cx, cy + u * 0.02f, u * 0.1f, ink)
        canvas.drawRect(cx - u * 0.04f, cy + u * 0.04f, cx + u * 0.04f, cy + u * 0.26f, ink)
    }
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    bitmap.recycle()
    val found = ArrayList<Float>(8000)
    for (y in 0 until h step 2) for (x in 0 until w step 2) {
        if (pixels[y * w + x] ushr 24 > 120) {
            found += x * k
            found += top + y * k
        }
    }
    return found.takeIf { it.isNotEmpty() }?.toFloatArray()
}

/** Keeps where everything on the stage is now, and eases it toward what the answers ask for. */
private class StagePainter(private val density: Float, face: Typeface?) {
    val look = StageLook()
    private val frame = StageFrame()
    private val dots = Paint().apply { isAntiAlias = false; strokeCap = Paint.Cap.SQUARE }
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; fontVariationSettings = "'wght' 500" }
    private val path = Path()

    private var paper = 0f
    private var ink = Color.White
    private var last = -1f
    private var began = -1f
    private var entered = 0f

    private var soft = 0f
    private var muscle = 0f
    private var goalSoft = 0f
    private var goalMuscle = 0f
    private var tallness = 1f
    private var dim = 1f
    private var ruler = 0f
    private var pair = 0f
    private var bar = 0f
    private var top = -1f
    private var stage = 0f
    private var sunX = 0.85f
    private var sunY = 0.38f
    private var sun = Color(0xFFFF8024)
    private var moon = 0f
    private val plates = FloatArray(7)

    private fun dp(v: Float) = v * density

    fun enter(step: IntroStep, now: Float) {
        entered = now
        // Going on ends the laser, so he is whole on every later step.
        if (step > IntroStep.WELCOME) began = min(if (began < 0) now else began, now - LASER_FROM - LASER_SECONDS)
    }

    fun draw(scope: DrawScope, body: HoloBody, photo: ImageBitmap, scene: IntroScene, shape: FloatArray?, head: Float, floor: Float, t: Float, turned: Float, still: Boolean, lightness: Float) = with(scope) {
        paper = lightness
        val ground = lerp(MotionColors.Night, LightGround, paper)
        ink = lerp(Color.White, DeepInk, paper)
        // Before the panel is laid out there is nowhere to stand him.
        if (floor <= head) {
            drawRect(ground)
            return@with
        }
        val dt = if (last < 0) 0f else (t - last).coerceIn(0f, 0.05f)
        last = t
        // While the language is chosen he is still the photo; the laser waits for the welcome.
        if (began < 0 || scene.step == IntroStep.LANGUAGE) began = t
        val e = if (still || top < 0) 1f else 1 - exp(-6f * dt)
        val step = scene.step
        fun ease(from: Float, to: Float) = from + (to - from) * e

        // What this step asks for.
        soft = ease(soft, scene.softness)
        muscle = ease(muscle, scene.build)
        goalSoft = ease(goalSoft, scene.goalSoftness)
        goalMuscle = ease(goalMuscle, scene.goalBuild)
        tallness = ease(tallness, if (step == IntroStep.BODY) mix(0.8f, 1.06f, (scene.heightCm - 120) / 110f) else 1f)
        dim = ease(dim, when (step) { IntroStep.SPORTS -> 0.6f; IntroStep.WEEK -> 0.85f; else -> 1f })
        ruler = ease(ruler, if (step == IntroStep.BODY) 1f else 0f)
        pair = ease(pair, if (step == IntroStep.TARGET) 1f else 0f)
        bar = ease(bar, if (step == IntroStep.WEEK) 1f else 0f)
        look.form = ease(look.form, if (step == IntroStep.SAFETY || (step == IntroStep.NAME && scene.name.isNotBlank())) 1f else 0f)
        look.litShare = ease(look.litShare, if (step == IntroStep.SPORTS) 1f else 0f)
        val picked = if (step == IntroStep.SPORTS) scene.sports.flatMap { it.muscles() }.toSet() else emptySet()
        for (g in MuscleGroup.entries) if (g.ordinal < look.lit.size) look.lit[g.ordinal] = ease(look.lit[g.ordinal], if (g in picked) 1f else 0f)
        val day = daylight(scene.time)
        sunX = ease(sunX, day.x)
        sunY = ease(sunY, day.y)
        sun = lerp(sun, day.colour, e)
        moon = ease(moon, if (day.moon) 1f else 0f)
        look.flash = if (still) 0f else look.flash * exp(-3.7f * dt)
        look.burst = if (still) 0f else look.burst * exp(-4.4f * dt)
        look.shape = shape

        // His space: from the bar down to the panel.
        val space = (floor + dp(26f) - head).coerceAtLeast(dp(80f))
        val wanted = min(space, size.width * 1.32f)
        stage = ease(stage, wanted)
        top = if (top < 0) head + (space - wanted) / 2 else ease(top, head + (space - wanted) / 2)
        val cx = size.width / 2
        val tall = stage * 0.95f * tallness
        val foot = top + stage * 0.965f
        val crown = foot - tall * 0.985f

        drawRect(ground)
        val glow = Offset(cx, foot - stage * 0.55f)
        drawRect(Brush.radialGradient(listOf(MotionColors.Blue.copy(alpha = mix(0.42f, 0.2f, paper)), Color.Transparent), glow, size.width * 0.72f))
        if (bar > 0.02f) sky(t, still)
        if (look.form < 0.6f) plinth(Offset(cx, foot), stage * 0.95f, if (still) null else t)

        val laser = if (still && step != IntroStep.LANGUAGE) 1f else StageFrame.ease((t - began - LASER_FROM) / LASER_SECONDS)
        val cut = laser * 1040f - 20f
        val cutY = crown + cut * tall / 1000f
        if (laser < 1f) {
            val ph = tall / PHOTO_TALL
            val pw = ph * PHOTO_SHAPE
            clipRect(top = cutY.coerceIn(0f, size.height)) {
                drawImage(
                    photo,
                    dstOffset = IntOffset((cx - pw * PHOTO_MIDDLE).roundToInt(), (crown - ph * PHOTO_TOP).roundToInt()),
                    dstSize = IntSize(pw.roundToInt(), ph.roundToInt()),
                )
            }
        }

        val sway = when {
            still -> 0f
            step == IntroStep.WEEK -> 0.06f
            step == IntroStep.BODY -> 0.2f
            else -> 0.34f
        }
        val angle = turned + sin(t / 1.5f) * sway * (1 - look.form)
        look.band = if (still) null else t * 170f % 1500f
        look.cut = if (laser < 1f) cut else 1001f
        look.light = bar
        look.lightX = size.width * sunX
        look.lightY = top + stage * sunY
        val apart = pair * size.width * 0.235f
        val share = tall * (1 - pair * 0.12f)
        look.angle = angle
        look.softness = soft
        look.build = muscle
        look.dim = dim * (1 - pair * 0.45f)
        light(body, cx - apart, foot - share * 0.985f, share, t)
        if (pair > 0.02f) {
            look.angle = -angle
            look.softness = goalSoft
            look.build = goalMuscle
            look.dim = pair * 1.1f
            light(body, cx + apart, foot - share * 0.985f, share, t)
        }
        if (pair > 0.6f) {
            words.textSize = dp(14f)
            words.textAlign = Paint.Align.CENTER
            val shown = ((pair - 0.6f) * 2.5f).coerceIn(0f, 1f)
            words.color = lerp(Color(0xFFB9C7E3), Color(0xFF43557A), paper).copy(alpha = shown).toArgb()
            drawContext.canvas.nativeCanvas.drawText(com.squeeze.app.i18n.tr("Today"), cx - apart, foot - share - dp(6f), words)
            words.color = ink.copy(alpha = shown).toArgb()
            drawContext.canvas.nativeCanvas.drawText(com.squeeze.app.i18n.tr("Your goal"), cx + apart, foot - share - dp(6f), words)
        }
        if (laser > 0f && laser < 1f) beam(cutY, -80f)
        if (step == IntroStep.PLAN && !still) {
            val k = (t - entered) / 1.7f
            if (k < 1f) beam(mix(foot, top, StageFrame.ease(k)), 46f)
        }
        if (ruler > 0.02f) measure(scene.heightCm, crown, foot, cx)
        if (bar > 0.02f) barbell(scene.days, crown + 0.648f * tall, tall, cx, t, still, e)
    }

    private fun DrawScope.light(body: HoloBody, cx: Float, top: Float, tall: Float, t: Float) {
        frame.project(body, look, cx, top, tall, size.width, t)
        dots.strokeWidth = dp(if (tall > dp(470f)) 1.9f else 1.6f)
        val canvas = drawContext.canvas.nativeCanvas
        val onLight = paper > 0.5f
        val points = if (onLight) BodyInkOnLight else BodyInk
        val glint = if (moon > 0.5f) (if (onLight) MoonInkOnLight else MoonInk) else if (onLight) SunInkOnLight else SunInk
        for (l in frame.points.indices) {
            if (frame.count[l] == 0) continue
            dots.color = if (l < StageFrame.LEVELS) points[l] else glint[l - StageFrame.LEVELS]
            canvas.drawPoints(frame.points[l], 0, frame.count[l], dots)
        }
    }

    /** A line of light with its glow [trail] dp behind it. */
    private fun DrawScope.beam(y: Float, trail: Float) {
        val end = y + dp(trail)
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, MotionColors.BlueLight.copy(alpha = 0.42f)), startY = end, endY = y),
            Offset(0f, min(y, end)), Size(size.width, kotlin.math.abs(end - y)),
        )
        drawRect(lerp(Color.White, MotionColors.Blue, paper), Offset(0f, y - dp(1f)), Size(size.width, dp(2.5f)))
    }

    /** The sun or the moon, its glow across the sky, and the stars when it is the moon. */
    private fun DrawScope.sky(t: Float, still: Boolean) {
        val at = Offset(size.width * sunX, top + stage * sunY)
        val r = size.width.coerceAtMost(dp(460f)) * 0.082f
        // A yellow haze over navy turns green, so the sun's own is warmer than its face.
        val haze = lerp(Color(1f, sun.green * 0.78f, 0.27f), sun, moon)
        drawRect(
            Brush.radialGradient(
                0f to haze.copy(alpha = mix(0.62f, 0.42f, moon) * bar),
                0.22f to haze.copy(alpha = mix(0.3f, 0.17f, moon) * bar),
                1f to haze.copy(alpha = 0f),
                center = at, radius = size.width * 0.85f,
            ),
        )
        if (moon > 0.02f) {
            for (i in 0 until 34) {
                val twinkle = if (still) 0.7f else 0.5f + 0.5f * sin(t / 0.7f + i * 2.4f)
                val d = dp(if (i % 6 == 0) 2.6f else 1.6f)
                drawRect(
                    lerp(Color.White, Color(0xFF7891D2), paper).copy(alpha = (bar * moon * twinkle * 0.85f).coerceIn(0f, 1f)),
                    Offset((dp(i * 97.3f + 23f)) % size.width, top - dp(20f) + dp(i * 61.7f) % (stage * 0.62f)), Size(d, d),
                )
            }
        }
        val day = bar * (1 - moon)
        if (day > 0.02f) {
            rotate(if (still) 0f else t * 6.4f, at) {
                for (i in 0 until 14) {
                    val long = r * (if (i % 2 == 0) 1.95f else 1.62f) * (if (still) 1f else 1 + 0.06f * sin(t / 0.42f + i * 1.9f))
                    val a = i * 2 * PI.toFloat() / 14
                    val ux = cos(a)
                    val uy = sin(a)
                    path.rewind()
                    path.moveTo(at.x + ux * r * 1.2f + uy * r * 0.085f, at.y + uy * r * 1.2f - ux * r * 0.085f)
                    path.lineTo(at.x + ux * long, at.y + uy * long)
                    path.lineTo(at.x + ux * r * 1.2f - uy * r * 0.085f, at.y + uy * r * 1.2f + ux * r * 0.085f)
                    path.close()
                    drawPath(path, sun, alpha = (day * if (i % 2 == 0) 0.85f else 0.55f).coerceIn(0f, 1f))
                }
            }
            val face = Color(1f, (sun.green + 0.13f).coerceAtMost(1f), (sun.blue + 0.2f).coerceAtMost(1f))
            drawCircle(
                Brush.radialGradient(0f to Color(0xFFFFFBE0), 0.45f to face, 1f to sun, center = Offset(at.x - r * 0.3f, at.y - r * 0.35f), radius = r * 1.35f),
                r, at, alpha = day.coerceIn(0f, 1f),
            )
        }
        val night = (bar * moon).coerceIn(0f, 1f)
        if (night > 0.02f) {
            // A crescent: the disc with a second circle cut out of it.
            path.rewind()
            path.fillType = PathFillType.EvenOdd
            path.addRect(Rect(Offset.Zero, size))
            path.addOval(Rect(Offset(at.x + r * 0.62f, at.y - r * 0.3f), r * 0.92f))
            clipPath(path) {
                drawCircle(
                    Brush.radialGradient(listOf(lerp(Color.White, Color(0xFFD5E1FA), paper), lerp(Color(0xFFA9C2F3), Color(0xFF7891D2), paper)), Offset(at.x - r * 0.5f, at.y + r * 0.2f), r * 1.3f),
                    r * 1.12f, at, alpha = night,
                )
                for (c in Craters) drawCircle(Color(0xFF8FABE4), c[2] * r, Offset(at.x + c[0] * r, at.y + c[1] * r), alpha = night * 0.55f)
            }
            path.fillType = PathFillType.NonZero
        }
    }

    /** The height, on a line across the top of his head and a scale at the side. */
    private fun DrawScope.measure(cm: Int, crown: Float, foot: Float, cx: Float) {
        val right = size.width - dp(34f)
        val scale = lerp(Color(0xFF9CCBFF), Color(0xFF0B4FC4), paper).copy(alpha = ruler)
        for (i in 0..22) {
            val long = dp(if (i % 5 == 0) 16f else 8f)
            drawRect(scale, Offset(right - long, foot - i * stage * 0.044f), Size(long, dp(1.5f)))
        }
        words.textSize = dp(25f)
        words.textAlign = Paint.Align.LEFT
        words.color = ink.copy(alpha = ruler).toArgb()
        val text = com.squeeze.app.i18n.tr("$cm cm")
        drawContext.canvas.nativeCanvas.drawText(text, dp(22f), crown + dp(9f), words)
        val from = dp(32f) + words.measureText(text)
        drawRect(ink.copy(alpha = ruler), Offset(from, crown), Size(right - from, dp(2f)))
    }

    /** The bar in his hands, one pair of plates for each day picked. */
    private fun DrawScope.barbell(days: List<Boolean>, at: Float, tall: Float, cx: Float, t: Float, still: Boolean, e: Float) {
        val s = tall / 1000f
        val y = at + if (still) 0f else sin(t / 1.5f) * dp(2f)
        val half = min(size.width * 0.5f - dp(10f), 228f * s + dp(110f))
        drawRect(lerp(Color(0xFFDFEAFF), Color(0xFF8E9DB8), paper).copy(alpha = bar), Offset(cx - half, y - dp(3f)), Size(half * 2, dp(6f)))
        drawRect(lerp(Color(0xFF8FA6D3), Color(0xFF5E6E8C), paper).copy(alpha = bar), Offset(cx - half, y + dp(1f)), Size(half * 2, dp(2f)))
        // The end nearest the light takes its colour.
        val lit = listOf(sun.copy(alpha = 0.9f * bar), sun.copy(alpha = 0f))
        if (sunX < 0.5f) {
            drawRect(Brush.horizontalGradient(lit, startX = cx - half, endX = cx), Offset(cx - half, y - dp(3f)), Size(half, dp(3f)))
        } else {
            drawRect(Brush.horizontalGradient(lit.reversed(), startX = cx, endX = cx + half), Offset(cx, y - dp(3f)), Size(half, dp(3f)))
        }
        val wide = min(dp(13f), (half - 228f * s - dp(12f)) / 7).coerceAtLeast(dp(3f))
        var x = cx + 228f * s
        for (side in 0..1) {
            val collar = if (side == 0) x - dp(7f) else 2 * cx - x + dp(1f)
            drawRect(lerp(Color.White, Color(0xFF5E6E8C), paper).copy(alpha = bar), Offset(collar, y - dp(11f)), Size(dp(6f), dp(22f)))
        }
        for (i in plates.indices) {
            plates[i] += ((if (days.getOrElse(i) { false }) 1f else 0f) - plates[i]) * (if (still) 1f else 1 - (1 - e) * (1 - e))
            val on = plates[i]
            if (on < 0.02f) continue
            val high = stage * 0.115f * if (i % 2 == 0) 1f else 0.9f
            val out = x + (1 - on) * dp(90f)
            val alpha = (bar * on).coerceIn(0f, 1f)
            for (left in floatArrayOf(out, 2 * cx - out - wide + dp(1.5f))) {
                drawRoundRect(
                    if (i % 2 == 0) MotionColors.BlueLight else MotionColors.Blue,
                    Offset(left, y - high), Size(wide - dp(1.5f), high * 2), CornerRadius(dp(3f)), alpha = alpha,
                )
                drawRect(Color.White.copy(alpha = 0.35f * alpha), Offset(left + dp(1.5f), y - high + dp(4f)), Size(dp(1.5f), high * 2 - dp(8f)))
            }
            x += wide * on
        }
    }

    private companion object {
        val LightGround = Color(0xFFF4F7FF)
        val DeepInk = Color(0xFF0B1B3F)

        /** Across, down and size, in the moon's own radius. */
        val Craters = listOf(
            floatArrayOf(-0.72f, -0.1f, 0.13f), floatArrayOf(-0.5f, 0.42f, 0.17f),
            floatArrayOf(-0.1f, 0.82f, 0.1f), floatArrayOf(-0.62f, -0.5f, 0.08f),
        )
    }
}
