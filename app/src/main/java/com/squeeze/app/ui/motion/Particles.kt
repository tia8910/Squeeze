package com.squeeze.app.ui.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Most particles alive at once, across one system. */
const val MaxParticles = 120

private class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val radius: Float,
    val color: Color,
    /** Confetti is a spinning paper strip; anything else is a round spark. */
    val strip: Boolean,
    var angle: Float,
    val spin: Float,
    val gravity: Float,
    val drag: Float,
)

/**
 * A small Canvas particle system for sparks and confetti. Particles live in plain fields, not
 * in snapshot state; a single frame counter is read in the draw lambda, so a running burst
 * only re-runs drawing, never composition or layout. The frame loop runs only while
 * particles are alive and stops by itself when the last one fades.
 *
 * Create with [rememberParticleSystem], attach with [Modifier.particles].
 */
@Stable
class ParticleSystem internal constructor(private val enabled: Boolean, private val cap: Int) {
    private val items = ArrayList<Particle>(cap)
    private val random = Random(System.nanoTime())

    /** Bumped every frame; read only while drawing. */
    internal var frame by mutableLongStateOf(0L)

    /** Bumped on every burst, to (re)start the frame loop. */
    internal var generation by mutableIntStateOf(0)
        private set

    /** The layer's size, updated on layout, for bursts placed relative to it. */
    internal var size: Size = Size.Zero

    val isActive: Boolean get() = items.isNotEmpty()

    /**
     * Round sparks flying out from [origin] (in the attached layer's pixels; null means its
     * centre). [speed] is in px per second.
     */
    fun burst(
        origin: Offset? = null,
        count: Int = 22,
        colors: List<Color> = MotionColors.Sparks,
        speed: Float = 620f,
        radius: Float = 5f,
        gravity: Float = 700f,
        lifeSeconds: Float = 0.7f,
    ) {
        if (!enabled || colors.isEmpty()) return
        val o = origin ?: Offset(size.width / 2f, size.height / 2f)
        repeat(room(count)) {
            val a = random.nextFloat() * 2f * PI.toFloat()
            val v = speed * (0.35f + 0.65f * random.nextFloat())
            val life = lifeSeconds * (0.6f + 0.4f * random.nextFloat())
            items += Particle(
                x = o.x, y = o.y,
                vx = cos(a) * v, vy = sin(a) * v - speed * 0.25f,
                life = life, maxLife = life,
                radius = radius * (0.5f + 0.7f * random.nextFloat()),
                color = colors[random.nextInt(colors.size)],
                strip = false, angle = 0f, spin = 0f,
                gravity = gravity, drag = 2.6f,
            )
        }
        generation++
    }

    /**
     * Paper confetti thrown up from the bottom of the layer (or across its top with
     * [fromTop]), falling and spinning. Needs the layer measured; uses [fallbackWidth] before.
     */
    fun confetti(
        count: Int = 90,
        colors: List<Color> = MotionColors.Confetti,
        fromTop: Boolean = false,
        fallbackWidth: Float = 1080f,
        fallbackHeight: Float = 1920f,
    ) {
        if (!enabled || colors.isEmpty()) return
        val w = if (size.width > 0f) size.width else fallbackWidth
        val h = if (size.height > 0f) size.height else fallbackHeight
        repeat(room(count)) {
            val life = 2.4f + 1.4f * random.nextFloat()
            val x: Float
            val y: Float
            val vx: Float
            val vy: Float
            if (fromTop) {
                x = random.nextFloat() * w
                y = -20f - random.nextFloat() * h * 0.2f
                vx = (random.nextFloat() - 0.5f) * 160f
                vy = 120f + random.nextFloat() * 220f
            } else {
                // Two cannons from the lower corners, aimed up and inward.
                val left = it % 2 == 0
                x = if (left) w * 0.08f else w * 0.92f
                y = h * 0.78f
                val spread = (random.nextFloat() - 0.5f) * 0.5f
                val a = (if (left) -PI.toFloat() * 0.36f else -PI.toFloat() * 0.64f) + spread
                val v = h * (0.9f + 0.55f * random.nextFloat())
                vx = cos(a) * v
                vy = sin(a) * v
            }
            items += Particle(
                x = x, y = y, vx = vx, vy = vy,
                life = life, maxLife = life,
                radius = 7f + 6f * random.nextFloat(),
                color = colors[random.nextInt(colors.size)],
                strip = true,
                angle = random.nextFloat() * 360f,
                spin = (random.nextFloat() - 0.5f) * 720f,
                gravity = h * 0.55f,
                drag = 1.1f,
            )
        }
        generation++
    }

    /**
     * One ember drifting up from [origin] (null: the bottom centre of the layer), swaying a
     * little and fading. For a streak flame now and then.
     */
    fun ember(origin: Offset? = null, color: Color = MotionColors.GoldSoft, radius: Float = 3f) {
        if (!enabled || room(1) == 0) return
        val o = origin ?: Offset(size.width / 2f, size.height * 0.8f)
        val life = 1.1f + 0.6f * random.nextFloat()
        items += Particle(
            x = o.x + (random.nextFloat() - 0.5f) * size.width * 0.2f, y = o.y,
            vx = (random.nextFloat() - 0.5f) * 40f, vy = -(70f + 50f * random.nextFloat()),
            life = life, maxLife = life,
            radius = radius * (0.7f + 0.5f * random.nextFloat()),
            color = color,
            strip = false, angle = 0f, spin = 0f,
            gravity = -20f, drag = 0.4f,
        )
        generation++
    }

    private fun room(wanted: Int): Int = wanted.coerceAtMost(cap - items.size).coerceAtLeast(0)

    /** Advances every particle by [dt] seconds; false once none are left. */
    internal fun step(dt: Float): Boolean {
        val it = items.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) {
                it.remove()
                continue
            }
            val damp = 1f / (1f + p.drag * dt)
            p.vx *= damp
            p.vy = p.vy * damp + p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.angle += p.spin * dt
        }
        return items.isNotEmpty()
    }

    internal fun draw(scope: DrawScope) {
        if (items.isEmpty()) return
        for (i in items.indices) {
            val p = items[i]
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            // Full strength most of the way, fading over the last third.
            val alpha = (t * 3f).coerceAtMost(1f)
            if (p.strip) {
                // A strip seen edge-on as it turns: its width breathes with the spin.
                val wobble = 0.35f + 0.65f * kotlin.math.abs(cos(p.angle * PI.toFloat() / 90f))
                val w = p.radius * 1.6f * wobble
                val h = p.radius * 0.7f
                scope.rotate(p.angle, Offset(p.x, p.y)) {
                    drawRect(p.color.copy(alpha = alpha), topLeft = Offset(p.x - w / 2f, p.y - h / 2f), size = Size(w, h))
                }
            } else {
                scope.drawCircle(p.color.copy(alpha = alpha * 0.35f), radius = p.radius * 2.2f, center = Offset(p.x, p.y))
                scope.drawCircle(p.color.copy(alpha = alpha), radius = p.radius * (0.4f + 0.6f * t), center = Offset(p.x, p.y))
            }
        }
    }
}

/** A particle system for this composition; inert (bursts do nothing) with reduced motion. */
@Composable
fun rememberParticleSystem(cap: Int = MaxParticles): ParticleSystem {
    val reduce = rememberReducedMotion()
    return remember(reduce, cap) { ParticleSystem(enabled = !reduce, cap = cap.coerceAtMost(MaxParticles)) }
}

/**
 * Draws [system]'s particles over this element (not clipped by it; put it before any clip in
 * the chain) and runs its frame loop while it has particles.
 */
fun Modifier.particles(system: ParticleSystem): Modifier = composed {
    val generation = system.generation
    LaunchedEffect(system, generation) {
        if (!system.isActive) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
            val alive = system.step(dt)
            system.frame++
            if (!alive) break
        }
    }
    this
        .onSizeChanged { system.size = it.toSize() }
        .drawWithContent {
            drawContent()
            // Reading the counter here ties redraws to frames, in the draw phase only.
            if (system.frame >= 0L) system.draw(this)
        }
}

/**
 * Full-size confetti layer: throws [count] pieces each time [trigger] changes to a new
 * non-null value. Place it last in a Box so it falls over the content; it takes no touches.
 */
@Composable
fun ConfettiLayer(
    trigger: Any?,
    modifier: Modifier = Modifier,
    count: Int = 100,
    colors: List<Color> = MotionColors.Confetti,
) {
    val system = rememberParticleSystem()
    LaunchedEffect(trigger) {
        if (trigger == null) return@LaunchedEffect
        // One frame so the layer has been measured and the cannons sit at its corners.
        withFrameNanos { }
        system.confetti(count = count, colors = colors)
    }
    Box(modifier.fillMaxSize().particles(system))
}
