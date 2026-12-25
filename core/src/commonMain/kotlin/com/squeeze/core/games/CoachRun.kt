package com.squeeze.core.games

import com.squeeze.core.form.Joint
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** A bar to duck under, or a box to jump over. */
class Hurdle internal constructor(var x: Float, val high: Boolean) {
    internal var passed = false
}

enum class RunNews { DUCKED, JUMPED, HIT_HIGH, HIT_LOW }

/**
 * The running game: duck under bars, jump over boxes, three misses. It gets faster.
 *
 * @param forgiving hurdles touch later and let go sooner, for a body that is slower than a thumb
 */
class CoachRun(private val random: Random = Random.Default, forgiving: Boolean = false) {
    private val touch = if (forgiving) .6f else 1f
    val hurdles = ArrayList<Hurdle>()
    var lives = LIVES
        private set
    var squats = 0
        private set
    var jumps = 0
        private set
    var time = 0f
        private set
    /** How far off the ground. */
    var height = 0f
        private set
    /** Just hit: cannot be hit again for a moment. */
    val safe: Boolean get() = safeFor > 0
    val ducking: Boolean get() = duckFor > 0
    val clean: Int get() = squats + jumps
    var speed = 150f
        private set
    private var far = 0f
    private var nextAt = 300f
    private var rise = 0f
    private var duckFor = 0f
    private var safeFor = 0f

    fun duck(seconds: Float = DUCK_S) {
        if (height <= 0) duckFor = max(duckFor, seconds)
    }

    /** Stands up at once, for a body that did. */
    fun stand() {
        duckFor = 0f
    }

    fun jump() {
        if (height > 0) return
        duckFor = 0f
        rise = 430f
        height = 1f
    }

    /** Moves on by [dt] seconds and tells what happened at the hurdles passed. */
    fun step(dt: Float): List<RunNews> {
        val news = ArrayList<RunNews>()
        time += dt
        speed = min(360f, 150f + time * 2.4f)
        far += speed * dt
        duckFor -= dt
        safeFor -= dt
        if (height > 0) {
            height = max(0f, height + rise * dt)
            rise -= 1150f * dt
        }
        if (far > nextAt) {
            hurdles += Hurdle(START_X, random.nextBoolean())
            nextAt = far + speed * 1.15f + 60f + random.nextFloat() * 130f
        }
        for (h in hurdles) {
            h.x -= speed * dt
            if (h.passed) continue
            if (h.x < BODY_X + 28 * touch && h.x > BODY_X - 38 * touch && safeFor <= 0 && (if (h.high) duckFor <= 0 else height < 34f)) {
                h.passed = true
                lives--
                safeFor = .8f
                news += if (h.high) RunNews.HIT_HIGH else RunNews.HIT_LOW
            } else if (h.x <= BODY_X - 38 * touch) {
                h.passed = true
                if (h.high) squats++ else jumps++
                if (clean % 20 == 0 && lives < LIVES) lives++
                news += if (h.high) RunNews.DUCKED else RunNews.JUMPED
            }
        }
        hurdles.removeAll { it.x < -60 }
        return news
    }

    companion object {
        const val LIVES = 3
        const val BODY_X = 100f
        const val START_X = 360f
        const val DUCK_S = .62f
    }
}

enum class BodyMove { DUCK, STAND, JUMP }

/**
 * Turns the body the camera sees into moves: a squat ducks, a jump jumps.
 *
 * It first learns how tall the person stands in the picture, from shoulders to ankles, then reads
 * the shoulders against that. It keeps learning slowly while they stand, so a step toward the
 * phone does not leave them stuck in a squat.
 */
class MoveReader {
    private var standY = 0.0
    private var tall = 0.0
    private var feetY = 0.0
    private var seen = 0
    private var down = false
    private var up = false

    val ready: Boolean get() = seen >= LEARN

    /** @param joints pose landmarks by their number, y down, 0 to 1 */
    fun read(joints: Map<Int, Joint>): BodyMove? {
        fun mid(a: Int, b: Int): Double? {
            val both = listOfNotNull(joints[a], joints[b]).filter { it.visibility >= .5 }
            return if (both.isEmpty()) null else both.sumOf { it.y } / both.size
        }
        val shoulders = mid(11, 12) ?: return null
        val hips = mid(23, 24) ?: return null
        val feet = mid(27, 28)
        // Without the ankles the leg is taken as long as people's are, from the torso.
        val body = (feet?.let { it - shoulders } ?: ((hips - shoulders) * 2.7)).takeIf { it > .12 } ?: return null
        if (!ready) {
            standY += (shoulders - standY) / (seen + 1)
            tall += (body - tall) / (seen + 1)
            if (feet != null) feetY += (feet - feetY) / (seen + 1)
            seen++
            return null
        }
        val drop = (shoulders - standY) / tall
        if (drop > (if (down) .10 else .16)) {
            up = false
            // Said on every frame of the squat, so the runner stays down as long as they do.
            down = true
            return BodyMove.DUCK
        }
        if (down) {
            down = false
            return BodyMove.STAND
        }
        // Off the ground the feet rise with the shoulders; on tiptoe they do not.
        val feetRise = if (feet != null && feetY > 0) (feetY - feet) / tall else null
        if (drop < -.055 && (feetRise == null || feetRise > .03)) {
            if (up) return null
            up = true
            return BodyMove.JUMP
        }
        if (drop > -.03) {
            up = false
            standY += (shoulders - standY) * .03
            tall += (body - tall) * .03
            if (feet != null) feetY = if (feetY == 0.0) feet else feetY + (feet - feetY) * .03
        }
        return null
    }

    private companion object {
        const val LEARN = 20
    }
}
