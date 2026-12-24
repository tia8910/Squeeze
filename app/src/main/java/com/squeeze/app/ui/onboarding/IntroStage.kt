package com.squeeze.app.ui.onboarding

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.squeeze.app.R
import com.squeeze.app.ui.composition.ClipShape
import com.squeeze.app.ui.composition.SWEPT
import com.squeeze.app.ui.composition.ScanLineFrame
import com.squeeze.app.ui.composition.StageClip
import com.squeeze.app.ui.composition.ZoneLight
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.plinth
import com.squeeze.app.ui.motion.rememberCoachHologram
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.motion.rememberSeconds
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.motion.HoloBody
import com.squeeze.core.motion.StageBody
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
 * @param today the body as the numbers have it now, and [goal] the one aimed for
 * @param pulse goes up when an answer is worth a blink of light
 */
internal data class IntroScene(
    val step: IntroStep,
    val name: String = "",
    val sports: Set<Discipline> = emptySet(),
    val heightCm: Int = 175,
    val today: StageBody = StageBody.COACH,
    val goal: StageBody = StageBody.COACH,
    val days: List<Boolean> = List(7) { false },
    val time: TrainingTime? = null,
    val locked: Boolean = false,
    val pulse: Int = 0,
    val female: Boolean = false,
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

/**
 * One coach: the cut out picture, the same body as points, the clip that moves, and where the body
 * stands on them in the clip's pixels. Made together by design/coach/stage.py, so one lies on the other.
 */
private class StageCoach(
    val photo: Int,
    /** The same picture with the muscles' lines covered; null where clothes do that already. */
    val soft: Int?,
    val points: Int, val clip: Int, val zones: Int,
    val crown: Float, val tall: Float, val middle: Float, val fadeFrom: Float, val fadeTo: Float,
    /** Where the bar lies: in his hands, or on a rack in front of her. */
    val bar: Float,
)

private val ManStage = StageCoach(
    R.drawable.coach_stage, R.drawable.coach_stage_soft, R.raw.holo_stage, R.raw.coach_scan_line, R.drawable.coach_zones, 71f, 1242f, 369f, 0.90f, 0.985f, 0.655f,
)
private val WomanStage = StageCoach(
    R.drawable.coach_f_stage, null, R.raw.holo_stage_f, R.raw.coach_f_scan_line, R.drawable.coach_f_zones, 40f, 1160f, 367f, 0.78f, 0.90f, 0.87f,
)
private const val CLIP_WIDE = 720f
private const val CLIP_TALL = 1280f

/** Points for a moment, then a line of light comes down him and leaves the coach himself above it. */
private const val POINTS_FADE = 0.35f
private const val LASER_FROM = 0.6f
private const val LASER_SECONDS = 1.9f

/** The picture is laid over a grid this fine, so it can follow the answers. */
private const val MESH_X = 20
private const val MESH_Y = 32

/** The middle of the space over the panel, how much of it he gets, and from where. */
private class Room(floor: Float, head: Float, width: Float, density: Float) {
    private val space = (floor + 26f * density - head).coerceAtLeast(80f * density)
    val stage = min(space, width * 1.32f)
    val top = head + (space - stage) / 2
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * The stage behind the first launch: the coach, from the first screen to the plan, while the answers
 * change him. Every step and every answer that matters shows him as points of light first, then a line
 * of light comes down and he is himself again. Dragging sideways turns the points. With reduced motion
 * every change shows at once and nothing moves by itself.
 *
 * @param room the bottom of the space he has, in pixels: the top of the panel over the stage
 * @param head the top of it, under the bar
 * @param lightness 0 on the dark ground, 1 on the light one, and between them while the look changes
 */
@Composable
internal fun IntroStage(scene: IntroScene, head: Float, room: () -> Float, lightness: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coach = if (scene.female) WomanStage else ManStage
    val body = rememberCoachHologram(coach.points)
    val photo = ImageBitmap.imageResource(coach.photo)
    val covered = coach.soft?.let { ImageBitmap.imageResource(it) }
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
    LaunchedEffect(scene.pulse) {
        if (scene.pulse > 0) {
            painter.look.flash = 1f
            // A new shape, or the other coach, comes out of the light. The rest only blinks.
            if (scene.step == IntroStep.GOAL || scene.step == IntroStep.BODY || scene.step == IntroStep.TARGET) painter.again(seconds())
        }
    }
    LaunchedEffect(scene.step) {
        painter.again(seconds())
        if (scene.step == IntroStep.PLAN && !still) painter.look.burst = 1f
    }

    var turned by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    // On the week he moves: the clip takes over from the picture once it is running.
    val moving = scene.step == IntroStep.WEEK && !still
    var running by remember(moving, coach) { mutableStateOf(false) }
    val clipShown = animateFloatAsState(if (running) 1f else 0f, tween(if (running) 260 else 0), label = "clip")
    Box(
        modifier
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { held = true },
                    onDragEnd = { held = false; turned = 0f },
                    onDragCancel = { held = false; turned = 0f },
                ) { change, by ->
                    change.consume()
                    turned += by / density * 0.012f
                }
            }
            .clearAndSetSemantics {},
    ) {
        Canvas(Modifier.fillMaxSize()) {
            painter.draw(this, body ?: return@Canvas, coach, photo, covered, scene, shape, head, room(), seconds(), turned, held, still, lightness, clipShown.value)
        }
        if (moving && size.width > 0 && roomNow > head) {
            val frame = remember(size, roomNow, head, coach) {
                val r = Room(roomNow.toFloat(), head, size.width.toFloat(), density)
                val k = r.stage * FIGURE / coach.tall
                val crown = r.top + r.stage * FOOT - r.stage * FIGURE * CROWN
                ScanLineFrame(size.width / 2f - coach.middle * k, crown - coach.crown * k, CLIP_WIDE * k, CLIP_TALL * k, coach.fadeFrom, coach.fadeTo)
            }
            val whole = remember { mutableFloatStateOf(SWEPT) }
            val plain = remember { mutableFloatStateOf(0f) }
            // The clip wears the same body as the picture it takes over from.
            val shape = remember(scene.today, coach) {
                ClipShape(scene.today.softness, scene.today.build, scene.today.cover, coach.crown, coach.tall, coach.middle, coach.soft)
            }
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = clipShown.value }
                    .drawWithContent {
                        seconds()
                        clipRect(bottom = painter.lineAt.coerceIn(0f, this.size.height)) { this@drawWithContent.drawContent() }
                    },
            ) {
                key(coach) { StageClip(coach.clip, coach.zones, frame, whole, plain, { ZoneLight() }, shape, onReady = { running = true }, onFailed = {}) }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            seconds()
            painter.front(this, scene, body != null, room() > head)
        }
    }
}

/** How tall he is on the stage, where his feet are on it, and the share of him above them. */
private const val FIGURE = 0.95f
private const val FOOT = 0.965f
private const val CROWN = 0.985f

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
    /** When the points began to show, and when the line was last sent for. */
    private var faded = -10f
    private var began = -1f
    private var wasWhole = false
    private var wasHeld = false
    private var shownCoach: StageCoach? = null
    private var laser = 0f
    private var turn = 0f
    private val mesh = FloatArray((MESH_X + 1) * (MESH_Y + 1) * 2)
    private val print = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    // Where things are in this frame, for what is drawn in front of him.
    private var now = 0f
    private var share = 1f
    private var middle = 0f
    private var crownAt = 0f
    private var barAt = 0f
    private var easing = 1f
    private var stillNow = false

    /** Where the line of light is on the screen; below everything once it has passed. */
    var lineAt = 0f
        private set

    /** Softness, build and cover, as they are drawn now. */
    val shapeNow = FloatArray(3)
    private val shapeGoal = FloatArray(3)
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

    /** Back to points, and the line down him again. */
    fun again(t: Float) {
        // A second answer while the points still fade in goes on from there.
        if (t - faded > POINTS_FADE) {
            wasWhole = laser > 0.5f && look.form < 0.5f
            faded = t
        }
        began = t
    }

    fun draw(
        scope: DrawScope, body: HoloBody, coach: StageCoach, photo: ImageBitmap, covered: ImageBitmap?, scene: IntroScene, shape: FloatArray?, head: Float, floor: Float,
        t: Float, turned: Float, held: Boolean, still: Boolean, lightness: Float, clip: Float,
    ) = with(scope) {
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
        now = t
        stillNow = still
        if (began < 0) began = t
        // The other coach comes out of the light, not out of a fading picture.
        if (coach !== shownCoach) {
            shownCoach = coach
            wasWhole = false
            faded = t
            began = t
        }
        // While a finger turns him he is points, and the line comes when it lets go.
        if (held) {
            if (!wasHeld) again(t)
            began = t
        }
        wasHeld = held
        turn = if (still || held) turned else turn + (turned - turn) * (1 - exp(-11f * dt))
        val e = if (still || top < 0) 1f else 1 - exp(-6f * dt)
        val step = scene.step
        fun ease(from: Float, to: Float) = from + (to - from) * e

        // What this step asks for.
        fun FloatArray.follow(b: StageBody) {
            this[0] = ease(this[0], b.softness)
            this[1] = ease(this[1], b.build)
            this[2] = ease(this[2], b.cover)
        }
        shapeNow.follow(scene.today)
        shapeGoal.follow(scene.goal)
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

        easing = e

        // His space: from the bar down to the panel.
        val room = Room(floor, head, size.width, density)
        stage = ease(stage, room.stage)
        top = if (top < 0) room.top else ease(top, room.top)
        val cx = size.width / 2
        val tall = stage * FIGURE * tallness
        val foot = top + stage * FOOT

        drawRect(ground)
        val glow = Offset(cx, foot - stage * 0.55f)
        drawRect(Brush.radialGradient(listOf(MotionColors.Blue.copy(alpha = mix(0.42f, 0.2f, paper)), Color.Transparent), glow, size.width * 0.72f))
        if (bar > 0.02f) sky(t, still)
        if (look.form < 0.6f) plinth(Offset(cx, foot), stage * 0.95f, if (still) null else t)

        laser = when {
            still -> if (held) 0f else 1f
            else -> StageFrame.ease((t - began - LASER_FROM) / LASER_SECONDS)
        }
        val cut = laser * 1040f - 20f
        val apart = pair * size.width * 0.235f
        share = tall * (1 - pair * 0.12f)
        middle = cx
        crownAt = foot - share * CROWN
        barAt = crownAt + coach.bar * share
        lineAt = if (laser >= 1f) size.height else crownAt + cut * share / 1000f
        // How much of the picture is left under the line while the points take over.
        val leaving = if (wasWhole && !still) (1 - (t - faded) / POINTS_FADE).coerceIn(0f, 1f) else 0f
        // Letters and the padlock are made of the points, so he gives way to them.
        val himself = (1 - look.form * 2.5f).coerceIn(0f, 1f)
        val goal = pair > 0.02f
        look.band = if (still || laser >= 1f) null else t * 170f % 1500f
        look.cut = if (look.form > 0.001f || look.burst > 0.05f) -1000f else cut
        look.light = bar
        look.lightX = size.width * sunX
        look.lightY = top + stage * sunY
        // The points come in turned a little and straighten before the line reaches them.
        val age = t - began
        val settle = if (still || wasWhole || held) 0f else 0.5f * (1 - StageFrame.ease(age / LASER_FROM))
        look.angle = (turn + settle) * (1 - look.form)
        val alpha = himself * mix(1f, dim, 0.6f)
        val points = dim * (1 - leaving)
        val whole = laser >= 1f && !held && look.form <= 0.001f && look.burst <= 0.05f && look.litShare < 0.02f

        wear(shapeNow)
        // The clip is the same coach; the picture under it would show as a second edge.
        figure(photo, covered, coach, cx - apart, shapeNow, alpha * (1 - pair * 0.2f) * (1 - clip), leaving)
        look.dim = points * (1 - pair * 0.45f)
        if (!whole) light(body, cx - apart, crownAt, share, t)
        if (goal) {
            look.angle = -look.angle
            wear(shapeGoal)
            look.dim = pair * 1.1f * (1 - leaving)
            figure(photo, covered, coach, cx + apart, shapeGoal, alpha * pair, leaving)
            if (!whole) light(body, cx + apart, crownAt, share, t)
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
    }

    /** What stands in front of him: the bar, the scale, the line of light, and the sun's warmth on him. */
    fun front(scope: DrawScope, scene: IntroScene, ready: Boolean, laidOut: Boolean) = with(scope) {
        if (!ready || !laidOut || top < 0) return@with
        if (bar > 0.02f) {
            val at = Offset(size.width * sunX, top + stage * sunY)
            drawRect(Brush.radialGradient(listOf(sun.copy(alpha = 0.26f * bar), sun.copy(alpha = 0f)), at, size.width * 0.8f), blendMode = BlendMode.Softlight)
        }
        if (laser > 0f && laser < 1f && look.form < 0.5f) beam(lineAt, -80f)
        if (ruler > 0.02f) measure(scene.heightCm, crownAt, top + stage * FOOT, middle)
        if (bar > 0.02f) barbell(scene.days, barAt, share, middle, now, stillNow, easing)
    }

    private fun wear(shape: FloatArray) {
        look.softness = shape[0]
        look.build = shape[1]
        look.cover = shape[2]
    }

    /**
     * The coach's own picture above the line of light, and [leaving] of it below, bent by the same
     * rule as the points.
     */
    private fun DrawScope.figure(photo: ImageBitmap, covered: ImageBitmap?, coach: StageCoach, cx: Float, shape: FloatArray, alpha: Float, leaving: Float) {
        if (alpha < 0.01f) return
        var k = 0
        for (j in 0..MESH_Y) {
            val y = (j * CLIP_TALL / MESH_Y - coach.crown) / coach.tall * 1000f
            for (i in 0..MESH_X) {
                val x = (i * CLIP_WIDE / MESH_X - coach.middle) / coach.tall * 1000f
                mesh[k++] = cx + StageFrame.across(x, y, shape[0], shape[1]) * share / 1000f
                mesh[k++] = crownAt + y * share / 1000f
            }
        }
        val line = lineAt.coerceIn(0f, size.height)
        fun lay(a: Float) {
            print.alpha = (a * 255).roundToInt().coerceIn(0, 255)
            if (print.alpha > 0) drawContext.canvas.nativeCanvas.drawBitmapMesh(photo.asAndroidBitmap(), MESH_X, MESH_Y, mesh, 0, null, 0, print)
            if (covered == null || shape[2] < 0.01f) return
            // Over the first, as strong as the fat that covers the lines.
            print.alpha = (a * shape[2] * 255).roundToInt().coerceIn(0, 255)
            drawContext.canvas.nativeCanvas.drawBitmapMesh(covered.asAndroidBitmap(), MESH_X, MESH_Y, mesh, 0, null, 0, print)
        }
        if (line > 0f) clipRect(bottom = line) { lay(alpha) }
        if (leaving > 0.01f && line < size.height) clipRect(top = line) { lay(alpha * leaving) }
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
