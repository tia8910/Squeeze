package com.squeeze.app.scan

import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.squeeze.core.scan.BodyPartMap
import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.NeckOutcome

/**
 * Copies a part-segmentation category mask out of MediaPipe and into plain bytes.
 *
 * The thinnest possible layer, on purpose. Everything that decides anything lives in
 * [BodyPartMap] in `:core`, where it is a function of an array and can be tested without a
 * device, a model or a photograph. This file exists only because `MPImage` is an Android
 * type and the geometry must not depend on one.
 *
 * The copy is deliberate rather than a view over the native buffer. MediaPipe owns that
 * memory and reuses it for the next inference, so holding a `ByteBuffer` past the call that
 * produced it is a read of whatever the model wrote next.
 */
object PartMaskReader {

    /**
     * Reads the neck from a part mask, in the mask's own coordinate space.
     *
     * @param geometry supplies the shoulder line, which bounds the neck search from below.
     *   Skin alone cannot say where a neck ends — a bare chest is body-skin too — so the
     *   skeleton has to draw that line.
     */
    fun readNeck(mask: MPImage, geometry: FrontPoseGeometry): NeckOutcome? {
        val width = mask.width
        val height = mask.height
        if (width <= 0 || height <= 0) return null

        val labels = copyLabels(mask, width, height) ?: return null

        // The part mask has its own resolution, so the landmark is projected into *its* rows
        // rather than the silhouette's. Pose landmarks are normalised 0..1, which is what
        // makes that a multiplication instead of a guess.
        val shoulderRow =
            (((geometry.shoulderLeft.y + geometry.shoulderRight.y) / 2.0) * height).toInt()

        val outcome = BodyPartMap.readNeckOutcome(labels, width, height, shoulderRow)
        val neck = (outcome as? NeckOutcome.Found)?.reading ?: return outcome

        // **The waist from this same mask, which is what makes the neck usable.**
        //
        // Not to report — the silhouette's waist is the better measurement and keeps its job.
        // This one exists only so the pair can be compared inside one coordinate space. See
        // NeckReading.waistWidthFraction: comparing them across two masks produced a neck of
        // 54.4 cm from a neck the model had measured correctly.
        val hipRow = (((geometry.hipLeft.y + geometry.hipRight.y) / 2.0) * height).toInt()

        return NeckOutcome.Found(
            neck.copy(
                waistWidthFraction = BodyPartMap.readWaist(
                    labels, width, height, shoulderRow, hipRow,
                ),
            ),
        )
    }

    /**
     * What share of the abdomen is bare skin rather than clothing.
     *
     * The band runs from the shoulders to the hips, which is the same span
     * [com.squeeze.core.scan.AbdominalDefinition] scores, so the answer is about the pixels
     * that metric actually reads.
     *
     * @return null when the band holds neither skin nor clothing, i.e. the landmarks put it
     *   somewhere that is not a body
     */
    fun bareAbdomenFraction(mask: MPImage, geometry: FrontPoseGeometry): Double? {
        val width = mask.width
        val height = mask.height
        if (width <= 0 || height <= 0) return null

        val labels = copyLabels(mask, width, height) ?: return null

        val shoulderRow =
            (((geometry.shoulderLeft.y + geometry.shoulderRight.y) / 2.0) * height).toInt()
        val hipRow = (((geometry.hipLeft.y + geometry.hipRight.y) / 2.0) * height).toInt()

        return BodyPartMap.bareSkinFraction(labels, width, height, shoulderRow, hipRow)
    }

    /**
     * How much of each muscle group's region is bare skin, 0 to 1 — see
     * [BodyPartMap.regionSkinFraction]. Groups with no region, or no body in it, are absent.
     */
    fun visibility(mask: MPImage, geometry: FrontPoseGeometry): Map<com.squeeze.core.scan.MuscleGroup, Double> {
        val width = mask.width
        val height = mask.height
        if (width <= 0 || height <= 0) return emptyMap()
        val labels = copyLabels(mask, width, height) ?: return emptyMap()
        return com.squeeze.core.scan.PhysiqueRegions.regions(geometry, width.toDouble() / height).mapNotNull { (group, boxes) ->
            val fractions = boxes.mapNotNull { BodyPartMap.regionSkinFraction(labels, width, height, it) }
            fractions.takeIf { it.isNotEmpty() }?.let { group to it.average() }
        }.toMap()
    }

    /** Which pixels of a part mask are the person at all, whatever part of them. */
    fun person(mask: MPImage): BooleanArray? {
        val labels = copyLabels(mask, mask.width, mask.height) ?: return null
        return BooleanArray(labels.size) { labels[it].toInt() != 0 }
    }

    /**
     * How sure the reader is of the person at each pixel, from its masks of background, hair, skin,
     * face, clothes and the rest: everything that is not background. Null when there are no masks.
     */
    fun confidence(masks: List<MPImage>): FloatArray? {
        val size = masks.firstOrNull()?.let { it.width * it.height } ?: return null
        fun floats(mask: MPImage): java.nio.FloatBuffer? =
            ByteBufferExtractor.extract(mask).duplicate().order(java.nio.ByteOrder.nativeOrder()).apply { rewind() }.asFloatBuffer().takeIf { it.limit() >= size }
        val all = masks.map { floats(it) ?: return null }
        val shares = (0 until size step 97).all { k -> all[0].get(k) in -0.001f..1.001f }
        if (shares) return FloatArray(size) { 1f - all[0].get(it) }
        // Raw scores: turned into shares of the whole first.
        return FloatArray(size) { k ->
            val top = all.maxOf { it.get(k) }
            var sum = 0f
            for (m in all) sum += kotlin.math.exp(m.get(k) - top)
            1f - kotlin.math.exp(all[0].get(k) - top) / sum
        }
    }

    private fun copyLabels(mask: MPImage, width: Int, height: Int): ByteArray? {
        val buffer = ByteBufferExtractor.extract(mask)
        val pixels = width * height
        if (buffer.limit() < pixels) return null

        val labels = ByteArray(pixels)
        // Absolute gets, so the buffer's own position is never consumed and a second reader
        // of the same mask sees what this one saw.
        for (index in 0 until pixels) {
            labels[index] = buffer.get(index)
        }
        return labels
    }
}
