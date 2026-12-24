package com.squeeze.core.scan

/**
 * A body silhouette reduced to per-row widths.
 *
 * Two arrays, because a silhouette row does not have one meaningful width.
 *
 * At chest height a front-on person is not a single blob: there is a torso with an arm
 * either side of it. Measuring leftmost-to-rightmost there returns the shoulder-and-arms
 * span, which is roughly twice a chest diameter and produces a chest circumference no human
 * has. At thigh height the same measurement spans both legs plus the gap between them.
 *
 * So [torsoWidths] holds the width of the run containing the body's midline — the torso
 * alone, arms excluded whenever a gap separates them — and [legWidths] holds the width of a
 * single leg. Anatomy is measured on whichever is actually the body part in question.
 *
 * @param torsoWidths central-run width per row, as a fraction of image width
 * @param legWidths width of one leg per row, 0 where a single leg cannot be isolated
 * @param topRow first row containing the body, i.e. the crown of the head
 * @param bottomRow last row containing the body, normally the feet
 * @param clippedRows rows whose torso width was cut back by the pose-derived trunk bound,
 *   i.e. rows where an arm was touching the body. See [wasClippedAt] — those widths are the
 *   bound, not the body, and nothing anatomical may be measured on them.
 */
data class WidthProfile(
    val torsoWidths: DoubleArray,
    val legWidths: DoubleArray,
    val topRow: Int,
    val bottomRow: Int,
    val clippedRows: BooleanArray = BooleanArray(torsoWidths.size),
) {
    init {
        require(torsoWidths.isNotEmpty()) { "profile cannot be empty" }
        require(legWidths.size == torsoWidths.size) { "width arrays must be the same length" }
        require(clippedRows.size == torsoWidths.size) { "clip flags must match the profile" }
        require(topRow in torsoWidths.indices) { "topRow $topRow outside profile" }
        require(bottomRow in torsoWidths.indices) { "bottomRow $bottomRow outside profile" }
        require(topRow < bottomRow) { "topRow must be above bottomRow" }
    }

    /**
     * Whether this row's torso width came from the trunk bound rather than the silhouette.
     *
     * A clipped row is missing data, not a narrow body. The bound is interpolated from the
     * shoulder and hip landmarks and widened by fixed margins, so when it bites, the width it
     * returns is a function of those constants and of the subject's skeleton — never of their
     * adiposity. A whole trunk band of clipped rows produces very nearly the same shape
     * ratios for any two people of similar frame, which is how a silhouette estimate can
     * report the same nineteen per cent to a lean body and a heavy one.
     */
    fun wasClippedAt(row: Int): Boolean = clippedRows.getOrElse(row) { false }

    /**
     * What share of [fromRow]..[toRow] was cut back by the bound.
     *
     * Used to decide whether to tell the user to move their arms, rather than to decide any
     * measurement — measurements skip clipped rows one at a time.
     */
    fun clippedFractionBetween(fromRow: Int, toRow: Int): Double {
        val start = maxOf(fromRow, topRow, 0)
        val end = minOf(toRow, bottomRow, clippedRows.lastIndex)
        if (start > end) return 0.0
        val clipped = (start..end).count { clippedRows[it] }
        return clipped.toDouble() / (end - start + 1).toDouble()
    }

    /** How much of the frame the body occupies vertically; the basis of scale recovery. */
    val bodyHeightFraction: Double
        get() = (bottomRow - topRow).toDouble() / torsoWidths.size.toDouble()

    fun torsoWidthAt(row: Int): Double = torsoWidths.getOrElse(row) { 0.0 }

    fun legWidthAt(row: Int): Double = legWidths.getOrElse(row) { 0.0 }

    fun heightFractionOf(row: Int): Double = row.toDouble() / torsoWidths.size.toDouble()

    /**
     * The row at a fraction of the frame's height, clamped into this profile.
     *
     * The inverse of [heightFractionOf], and the only sanctioned way to bring a position
     * measured on a *different* mask into this one's row space. The part segmenter emits at
     * 256 square whatever the photograph was, so its rows are not this profile's rows, and
     * treating them as if they were would index the wrong band by a factor of two or three.
     */
    fun rowAt(heightFraction: Double): Int =
        (heightFraction * torsoWidths.size).toInt().coerceIn(0, torsoWidths.lastIndex)

    // Explicit equals/hashCode: a data class compares DoubleArray by identity, which would
    // make two identical profiles unequal.
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WidthProfile) return false
        return topRow == other.topRow &&
            bottomRow == other.bottomRow &&
            torsoWidths.contentEquals(other.torsoWidths) &&
            legWidths.contentEquals(other.legWidths) &&
            clippedRows.contentEquals(other.clippedRows)
    }

    override fun hashCode(): Int =
        (
            (
                (torsoWidths.contentHashCode() * 31 + legWidths.contentHashCode()) * 31 +
                    clippedRows.contentHashCode()
                ) * 31 + topRow
            ) * 31 + bottomRow

    companion object {
        /** Convenience for callers with no leg data, e.g. a side-on view. */
        fun torsoOnly(widths: DoubleArray, topRow: Int, bottomRow: Int) =
            WidthProfile(widths, DoubleArray(widths.size), topRow, bottomRow)
    }
}

/**
 * Vertical positions of the skeletal landmarks a pose model reports, as image rows.
 *
 * Only the anchors needed to bound an anatomical search are kept. The pose model is good at
 * locating joints and poor at locating soft-tissue landmarks like the natural waist, so it
 * says roughly *where to look* and the silhouette decides exactly where the site is.
 */
data class PoseAnchors(
    val shoulderRow: Int,
    val hipRow: Int,
    val kneeRow: Int,
    /** Bottom of the chin, the lower bound of the head. */
    val chinRow: Int,
) {
    init {
        require(chinRow < shoulderRow) { "chin must sit above the shoulders" }
        require(shoulderRow < hipRow) { "shoulders must sit above the hips" }
        require(hipRow < kneeRow) { "hips must sit above the knees" }
    }
}

/**
 * Locates anatomical measurement sites on a silhouette.
 *
 * Each site is found by the geometric property that defines it, rather than by a fixed
 * fraction of height:
 *
 *  - **Neck** — narrowest torso row between chin and shoulders.
 *  - **Waist** — narrowest torso row between shoulders and hips. This is what "natural
 *    waist" means anatomically, and searching for it is far more robust than the common
 *    shortcut of taking a fixed proportion between two joints, which lands on the ribs for
 *    a long-torsoed person and on the hips for a short one.
 *  - **Hip** — widest torso row in the upper part of the hip-to-knee span.
 *  - **Chest** — the band a tape crosses, below the armpits, where no shoulder is in the width.
 *  - **Thigh** — widest *single-leg* row, below the hip band so the two cannot collide.
 */
object AnatomicalLevelFinder {

    /**
     * Hip search stops before the thigh band starts.
     *
     * These bands previously overlapped, so the same widest row satisfied both and hip and
     * thigh came back byte-identical — a bug visible in the app as two sites reporting the
     * same centimetre value. Disjoint ranges make that impossible by construction.
     */
    // NECK_BAND_START and NECK_BAND_END are gone. They trimmed the chin-to-shoulder span to
    // 0.35..0.80 to keep the jaw and the trapezius out of the neck search, which reads as
    // sound and is not: the search takes a minimum, so those rows were never selected anyway,
    // and the 0.35 cut removed the rows just below the jaw where the neck is narrowest. See
    // the neck search in detectSites for what it cost.

    private const val HIP_BAND_END = 0.18

    /** Thigh is measured below the gluteal fold, where the legs have genuinely separated. */
    private const val THIGH_BAND_START = 0.28
    private const val THIGH_BAND_END = 0.48

    /**
     * Arm measurement: the upper arm between the acromion (shoulder joint) and the elbow.
     *
     * The arm hangs at the side of the body in a front-on photograph. At shoulder height
     * the deltoid merges with the torso into one run, but a few rows below, the arm
     * separates and can be measured as the widest non-torso run. This is the same data
     * the mask already stores in legWidths for rows above the hips. When the arm is
     * touching the body everywhere in this band, no arm is returned.
     *
     * The band is expressed as a fraction of the trunk height (shoulder-to-hip).
     */
    private const val ARM_BAND_START = 0.02
    private const val ARM_BAND_END = 0.28

    /**
     * Calf measurement: the widest point of the lower leg, below the knee.
     *
     * Measured on leg-width data (a single leg's width). At this height the two legs are
     * typically separate, but when they are close together the mask extractor halves the
     * shared run to approximate one leg.
     */
    private const val CALF_BAND_START = 0.50
    private const val CALF_BAND_END = 0.78

    /**
     * The row that stands for the navel band's width: its middle value, from rows no arm was cut
     * out of. Null when the band is not clear, or so much wider than the narrowest row that an
     * arm or clothing is in it: over 247 men the navel is 4% larger, and 25% is out of reach.
     */
    fun navelRow(profile: WidthProfile, anchors: PoseAnchors, narrowestRow: Int): Int? {
        val band = TrunkBands.from(anchors).waist
        val rows = (maxOf(band.fromRow, profile.topRow)..minOf(band.toRowInclusive, profile.bottomRow))
            .filter { !profile.wasClippedAt(it) && profile.torsoWidthAt(it) > 0.0 }
            .sortedBy { profile.torsoWidthAt(it) }
        val row = rows.getOrNull(rows.size / 2) ?: return null
        val narrowest = profile.torsoWidthAt(narrowestRow)
        return row.takeIf { narrowest > 0.0 && profile.torsoWidthAt(it) <= narrowest * MAX_NAVEL_TO_NARROWEST }
    }

    private const val MAX_NAVEL_TO_NARROWEST = 1.25

    /**
     * The row that stands for the chest: the middle width of the band from just below the armpits
     * to the foot of the breastbone.
     *
     * It used to be the widest row between shoulders and waist. That row is always at the top, where
     * the outline is both shoulders and not a chest: a 75 kg man at 11% body fat read 124 cm. Rows
     * far wider than the narrowest of the band still have an arm in them and are left out.
     */
    fun chestRow(profile: WidthProfile, anchors: PoseAnchors, waistRow: Int): Int? {
        val trunk = anchors.hipRow - anchors.shoulderRow
        val from = maxOf(anchors.shoulderRow + (trunk * CHEST_BAND_START).toInt(), profile.topRow)
        val to = minOf(anchors.shoulderRow + (trunk * CHEST_BAND_END).toInt(), waistRow - 1, profile.bottomRow)
        val rows = (from..to).filter { !profile.wasClippedAt(it) && profile.torsoWidthAt(it) > 0.0 }
        val narrowest = rows.minOfOrNull { profile.torsoWidthAt(it) } ?: return null
        val clear = rows.filter { profile.torsoWidthAt(it) <= narrowest * MAX_CHEST_SPREAD }.sortedBy { profile.torsoWidthAt(it) }
        return clear[clear.size / 2]
    }

    private const val CHEST_BAND_START = 0.26
    private const val CHEST_BAND_END = 0.42
    private const val MAX_CHEST_SPREAD = 1.15

    /**
     * Finds every site the silhouette supports.
     *
     * @return rows keyed by site. A site is absent when its search band is degenerate or
     *   the relevant width is unavailable; callers must treat absence as "not measured"
     *   rather than substituting a default.
     */
    /**
     * @param hipsInFrame false when only an upper-body photograph was taken and the pelvis
     *   sits outside the frame. In that case the hip search clamps to the bottom rows of the
     *   mask — which are the lower abdomen, not the hip — and the resulting measurement
     *   produces a wrong waist-to-hip ratio and a wrong body fat. Skipping the search
     *   instead returns no hip, which feeds the male Navy equation (which does not need one)
     *   and signals the female path to rely on shape-based estimates.
     */
    fun detectSites(
        profile: WidthProfile,
        anchors: PoseAnchors,
        hipsInFrame: Boolean = true,
    ): Map<ScanSite, Int> {
        val sites = mutableMapOf<ScanSite, Int>()

        // **The whole chin-to-shoulder span, because this is a minimum and a minimum over
        // more rows cannot be larger.**
        //
        // This used to search only 0.35 to 0.80 of the span, to avoid the jaw above and the
        // trapezius below — "including them is how a 175 cm man ends up with a 52 cm neck,
        // which drives the Navy equation to a negative body fat and so produces no estimate
        // at all". The diagnosis was right and the remedy was backwards.
        //
        // [narrowestBetween] returns the narrowest row it finds. Adding rows to its range can
        // only lower the width it settles on, never raise it, so the band could not have been
        // what inflated the neck — and cutting the span at 0.35 removed the rows just under
        // the jaw, which is exactly where a neck is narrowest. The trim was throwing away the
        // measurement it was trying to protect.
        //
        // What it cost: a competition-lean bodybuilder and a soft-midsectioned man both
        // scanned at 11.6%, the method's own constant. Both had produced a waist — 73.4 cm
        // for the bodybuilder — and both lost their neck, so `waist − neck` fell under the
        // 30.8 cm that a 175 cm frame needs to keep the equation above two per cent, the
        // estimate came back null, and the tape path vanished without a word.
        //
        // The jaw and the trapezius are still in range and still wider than the neck. A
        // minimum ignores them. What catches a row that is too *narrow* — a segmentation
        // notch rather than anatomy — is [PlausibleRanges], which holds the neck to between
        // 0.17 and 0.27 of stature and always did.
        narrowestBetween(profile, anchors.chinRow, anchors.shoulderRow)
            ?.let { sites[ScanSite.NECK] = it }

        narrowestBetween(profile, anchors.shoulderRow, anchors.hipRow)
            ?.let { sites[ScanSite.WAIST] = it }

        // Chest sits above the waist, so it can only be searched once the waist is known.
        sites[ScanSite.WAIST]?.let { waistRow ->
            chestRow(profile, anchors, waistRow)?.let { sites[ScanSite.CHEST] = it }
        }

        if (hipsInFrame) {
            val hipSpan = anchors.kneeRow - anchors.hipRow

            widestBetween(
                profile,
                anchors.hipRow,
                anchors.hipRow + (hipSpan * HIP_BAND_END).toInt(),
            )?.let { sites[ScanSite.HIP] = it }

            widestBetween(
                profile = profile,
                fromRow = anchors.hipRow + (hipSpan * THIGH_BAND_START).toInt(),
                toRow = anchors.hipRow + (hipSpan * THIGH_BAND_END).toInt(),
                useLegWidth = true,
            )?.let { sites[ScanSite.THIGH] = it }
        }

        // Arm: the widest non-torso run in the upper arm region. Arms hang at the sides
        // of the body; at shoulder height the deltoid merges with the torso, but a few
        // rows below the arm separates and can be measured as the widest non-torso run.
        // The data is already in legWidths for rows above the hips. When the arm is
        // touching the body everywhere in this band, no arm is returned.
        val armSpan = anchors.hipRow - anchors.shoulderRow
        val armFrom = anchors.shoulderRow + (armSpan * ARM_BAND_START).toInt()
        val armTo = anchors.shoulderRow + (armSpan * ARM_BAND_END).toInt()

        var bestArmRow: Int? = null
        var bestArmWidth = 0.0
        for (row in maxOf(armFrom, profile.topRow)..minOf(armTo, profile.bottomRow)) {
            if (profile.wasClippedAt(row)) continue
            val w = profile.legWidthAt(row)
            if (w > bestArmWidth) {
                bestArmWidth = w
                bestArmRow = row
            }
        }
        bestArmRow?.let { row ->
            // The arm width must be materially wider than noise but cannot exceed the
            // torso width at that level — that would mean the "arm" run is the trunk.
            if (bestArmWidth > 0.01 &&
                bestArmWidth < profile.torsoWidthAt(row)
            ) {
                sites[ScanSite.ARM] = row
            }
        }

        // Calf: the widest single-leg width below the knee band.
        val legSpan = profile.bottomRow - anchors.kneeRow
        if (legSpan > 0) {
            val calfFrom = anchors.kneeRow + (legSpan * CALF_BAND_START).toInt()
            val calfTo = anchors.kneeRow + (legSpan * CALF_BAND_END).toInt()
            widestBetween(
                profile = profile,
                fromRow = calfFrom,
                toRow = calfTo,
                useLegWidth = true,
            )?.let { sites[ScanSite.CALF] = it }
        }

        return sites
    }

    /**
     * Row with the smallest non-zero, unclipped width in [fromRow, toRow].
     *
     * Zero-width rows are skipped rather than winning: a gap in the mask is missing data,
     * not an infinitely narrow waist. Ignoring this is how a segmentation hole becomes a
     * 20 cm waist measurement.
     *
     * Clipped rows are skipped for the same reason and it matters more here than anywhere
     * else in this file. Where an arm rests against the waist, the trunk bound cuts the run
     * back to its own allowance, and that allowance narrows steadily from the shoulders to
     * the hips — so the narrowest row in a fully clipped band is always the bottom of it,
     * whatever the body looks like. The search would return the bound's shape rather than
     * the person's, confidently and every time.
     */
    fun narrowestBetween(
        profile: WidthProfile,
        fromRow: Int,
        toRow: Int,
        useLegWidth: Boolean = false,
    ): Int? {
        val range = clampRange(profile, fromRow, toRow) ?: return null

        var bestRow: Int? = null
        var bestWidth = Double.MAX_VALUE
        for (row in range) {
            if (!useLegWidth && profile.wasClippedAt(row)) continue
            val width = if (useLegWidth) profile.legWidthAt(row) else profile.torsoWidthAt(row)
            if (width > 0.0 && width < bestWidth) {
                bestWidth = width
                bestRow = row
            }
        }
        return bestRow
    }

    /**
     * Median unclipped width across [fromRow, toRow], and the row nearest to it.
     *
     * The repeatable way to read a fixed anatomical level. Both [narrowestBetween] and
     * [widestBetween] select an extremum, and an extremum is chosen by whichever row happens
     * to be most extreme on the day — a different row each scan, and a different row on two
     * people of the same build. A median over a band is decided by the band, which is decided
     * by the landmarks, which do not move.
     *
     * @return the width itself, not a row: there is no single row that is the median, and
     *   returning one would invite callers to measure something else at it
     */
    fun medianBetween(profile: WidthProfile, fromRow: Int, toRow: Int): Double? {
        val range = clampRange(profile, fromRow, toRow) ?: return null

        val widths = range
            .filterNot { profile.wasClippedAt(it) }
            .map { profile.torsoWidthAt(it) }
            .filter { it > 0.0 }
            .sorted()

        if (widths.isEmpty()) return null
        return widths[widths.size / 2]
    }

    /** Row with the largest unclipped width in [fromRow, toRow]. */
    fun widestBetween(
        profile: WidthProfile,
        fromRow: Int,
        toRow: Int,
        useLegWidth: Boolean = false,
    ): Int? {
        val range = clampRange(profile, fromRow, toRow) ?: return null

        var bestRow: Int? = null
        var bestWidth = 0.0
        for (row in range) {
            if (!useLegWidth) {
                // A clipped row cannot be the widest anything. It is the bound's width, and
                // the bound is at its most generous exactly where the body is not — at the
                // hips, where the margin doubles to clear the glutes.
                if (profile.wasClippedAt(row)) continue
            }
            val width = if (useLegWidth) profile.legWidthAt(row) else profile.torsoWidthAt(row)
            if (width > bestWidth) {
                bestWidth = width
                bestRow = row
            }
        }
        return bestRow
    }

    private fun clampRange(profile: WidthProfile, fromRow: Int, toRow: Int): IntRange? {
        val start = maxOf(fromRow, profile.topRow, 0)
        val end = minOf(toRow, profile.bottomRow, profile.torsoWidths.lastIndex)
        return if (start > end) null else start..end
    }
}
