package com.squeeze.core.scan

/**
 * How sharp and how bright a photograph of a body is, judged before anything is read from it.
 *
 * **Why it exists.** The muscle read looks at fine detail: the line between two heads of a
 * muscle, the edge of a rib. Run on the shipped model, a photograph blurred by less than half a
 * per cent of its height read every muscle about 20 points lower, and one blurred by twice that
 * read 40 points lower and body fat two points higher. Halving the light moved the same
 * readings by 7. So a soft photograph costs more than anything else a camera does, and it is
 * the one fault a burst can fix by itself: the sharpest shot is the one to read.
 */
object FrameQuality {

    /** Height, in pixels, a photo is brought to before [blur], so one threshold fits all. */
    const val ROWS = 480

    /**
     * At or above this a photo is blurred. Ninety-four sharp pictures scored 0.31 to 0.46; the
     * same pictures blurred enough to cost 20 points scored 0.61 and up.
     */
    const val BLURRED = 0.55

    /** Where blur starts to count against a frame when frames are compared. */
    const val SHARP = 0.45

    /** The part of the frame looked at when no landmarks are known: where a centred body is. */
    val CENTRE = CropRegion(left = 0.28, top = 0.14, right = 0.72, bottom = 0.60)

    /** Brightest twentieth of the picture darker than this: the room is dark, not the clothes. */
    private const val DARK_HIGHLIGHT = 80

    private const val WINDOW = 9
    private const val MIN_EDGE = 24

    /**
     * How blurred a picture is, 0 sharp to 1, or null when it is too small or has no detail.
     *
     * The picture is blurred once more and compared with itself. A sharp one loses most of its
     * pixel to pixel change; one that was already soft has little left to lose. Measured across
     * and down, and the worse of the two is the answer, so a hand moving sideways is caught.
     *
     * @param luma row-major brightness, 0 to 255
     */
    fun blur(luma: IntArray, width: Int): Double? {
        if (width < MIN_EDGE || luma.size < width * MIN_EDGE) return null
        val height = luma.size / width
        val across = kept(height, width) { line, i -> luma[line * width + i] }
        val down = kept(width, height) { line, i -> luma[i * width + line] }
        return listOfNotNull(across, down).maxOrNull()
    }

    /** The share of the change along each line that survives one more blur. */
    private inline fun kept(lines: Int, length: Int, at: (Int, Int) -> Int): Double? {
        var total = 0.0
        var left = 0.0
        val half = WINDOW / 2
        val row = IntArray(length)
        for (line in 0 until lines) {
            for (i in 0 until length) row[i] = at(line, i)
            // The window's sum, with the ends repeated past the edge.
            var sum = 0
            for (k in -half..half) sum += row[k.coerceIn(0, length - 1)]
            var before = sum
            for (i in 1 until length) {
                sum += row[(i + half).coerceAtMost(length - 1)] - row[(i - 1 - half).coerceAtLeast(0)]
                val change = kotlin.math.abs(row[i] - row[i - 1]).toDouble()
                total += change
                left += minOf(change, kotlin.math.abs(sum - before) / WINDOW.toDouble())
                before = sum
            }
        }
        return if (total <= 0.0) null else left / total
    }

    /** Whether the picture is too dark to read: even its brightest parts are dim. */
    fun tooDark(luma: IntArray): Boolean {
        if (luma.isEmpty()) return false
        val counts = IntArray(256)
        luma.forEach { counts[it.coerceIn(0, 255)]++ }
        var above = 0
        for (v in 255 downTo 0) {
            above += counts[v]
            if (above >= luma.size * 0.05) return v < DARK_HIGHLIGHT
        }
        return false
    }

    /**
     * Which shots of a burst to use, sharpest first, at most [limit]. Blurred ones are left out
     * unless every shot is blurred, and then only the best of them is used. A shot whose
     * sharpness is unknown counts as just usable.
     */
    fun best(blurs: List<Double?>, limit: Int = 3): List<Int> {
        val ranked = blurs.indices.sortedBy { blurs[it] ?: SHARP }
        val sharp = ranked.filter { (blurs[it] ?: SHARP) < BLURRED }
        return sharp.ifEmpty { ranked.take(1) }.take(limit)
    }

    /** What blur takes off a frame's score when the best frame of several is picked. */
    fun penalty(blur: Double?): Double = ((blur ?: SHARP) - SHARP).coerceAtLeast(0.0) * 4.0
}

/**
 * Whether the phone stands upright, from its gravity sensor.
 *
 * A phone leaning back sees the body at a slant: the end nearer the lens is stretched, so the
 * height every girth is scaled by comes out long and the girths come out small. For a person
 * three metres away a lean of 10 degrees takes about 2 per cent off the waist and 15 degrees
 * about 4, which is one body fat point and more than two.
 */
object PhoneLevel {

    /** Past this lean the girths move by more than the scan repeats to. */
    const val MAX_LEAN = 10.0

    /** Degrees the phone leans back or forward from upright, however it is turned; null without a reading. */
    fun lean(x: Double, y: Double, z: Double): Double? {
        val size = kotlin.math.sqrt(x * x + y * y + z * z)
        if (!size.isFinite() || size < 1.0) return null
        return kotlin.math.abs(kotlin.math.asin((z / size).coerceIn(-1.0, 1.0))) * 180.0 / kotlin.math.PI
    }

    /**
     * Degrees the screen looks up from level, for a phone standing on its edge: positive when it
     * leans back, as phones on shelves do. The camera on the back looks down by the same amount.
     */
    fun tilt(x: Double, y: Double, z: Double): Double? {
        val size = kotlin.math.sqrt(x * x + y * y + z * z)
        if (!size.isFinite() || size < 1.0) return null
        return kotlin.math.asin((z / size).coerceIn(-1.0, 1.0)) * 180.0 / kotlin.math.PI
    }

    /**
     * How much too small a girth at mid body comes out, as a share, for a phone at mid body
     * height leaning [degrees] while the person stands [distances] body heights away.
     */
    fun girthLoss(degrees: Double, distances: Double = 1.7): Double {
        val t = degrees * kotlin.math.PI / 180.0
        val half = kotlin.math.atan(0.5 / distances)
        val seen = kotlin.math.tan(half + t) + kotlin.math.tan(half - t)
        val level = 2.0 * kotlin.math.tan(half)
        return 1.0 - (1.0 / kotlin.math.cos(t)) / (seen / level)
    }

    fun advice(lean: Double?): String? =
        if (lean != null && lean > MAX_LEAN) "Stand your phone more upright. It is leaning." else null
}

/**
 * Advice worth giving but not worth refusing a photo over: a dark room or a leaning phone may be
 * all the person has. It is given for a while, and then the photo is taken anyway.
 */
class PatientAdvice(private val patienceMs: Long = 12_000L) {
    private var since: Long? = null

    /** [advice], or null once it has been given for long enough. */
    fun next(advice: String?, nowMs: Long): String? {
        if (advice == null) return null
        val start = since ?: nowMs.also { since = it }
        return if (nowMs - start >= patienceMs) null else advice
    }

    fun reset() {
        since = null
    }
}
