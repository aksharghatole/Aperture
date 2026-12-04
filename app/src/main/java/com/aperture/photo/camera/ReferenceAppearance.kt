package com.aperture.photo.camera

import kotlin.math.ceil
import kotlin.math.floor

internal enum class ReferenceDifference { LOWER, HIGHER }

internal data class ReferenceAppearance(
    val brightness: ReferenceDifference?,
    val warmColor: ReferenceDifference?
)

/** Packed bounds on red-minus-blue in 8-bit channel units. */
internal object ReferenceColorRange {
    fun rgb(red: Int, blue: Int): Int = pack(red - blue, red - blue)

    fun preview(cb: Int, cr: Int): Int {
        val blue = cb - 128
        val red = cr - 128
        // Require agreement under common SD and HD matrices, with either chroma range.
        val sd = 1.402f * red - 1.772f * blue
        val hd = 1.5748f * red - 1.8556f * blue
        val low = minOf(sd, hd)
        val high = maxOf(sd, hd)
        val limitedScale = 255f / 224f
        return pack(
            floor(minOf(low, low * limitedScale)).toInt(),
            ceil(maxOf(high, high * limitedScale)).toInt()
        )
    }

    fun low(packed: Int): Int = packed shr 16
    fun high(packed: Int): Int = packed.toShort().toInt()
    private fun pack(low: Int, high: Int): Int = (low shl 16) or (high and 0xffff)
}

/** Aggregates only geometrically matching patches. Broad agreement is required for either cue. */
internal class ReferenceAppearanceComparison {
    private val brightness = Evidence()
    private val warmColor = Evidence()

    fun addTile(quadrant: Int, points: List<ReferenceAppearancePoint>) {
        if (points.isEmpty()) return
        var lowLight = 0f
        var highLight = 0f
        var lowColor = 0
        var highColor = 0
        var colorCount = 0
        for (point in points) {
            val raw = point.previewLuma
            val expanded = ((raw - 16f) * (255f / 219f)).coerceIn(0f, 255f)
            val refLow = minOf(point.referenceLuma, point.alternateReferenceLuma)
            val refHigh = maxOf(point.referenceLuma, point.alternateReferenceLuma)
            lowLight += minOf(raw, expanded) - refHigh
            highLight += maxOf(raw, expanded) - refLow

            val reference = point.referenceColor
            val preview = point.previewColor
            if (reference != null && preview != null &&
                refLow >= 40f && refHigh <= 215f && minOf(raw, expanded) >= 40f && maxOf(raw, expanded) <= 215f) {
                lowColor += ReferenceColorRange.low(preview) - ReferenceColorRange.high(reference)
                highColor += ReferenceColorRange.high(preview) - ReferenceColorRange.low(reference)
                colorCount++
            }
        }
        brightness.add(quadrant, lowLight / points.size, highLight / points.size, threshold = 18f)
        if (colorCount * 2 >= points.size) {
            warmColor.add(quadrant, lowColor.toFloat() / colorCount, highColor.toFloat() / colorCount, threshold = 24f)
        }
    }

    fun result(): ReferenceAppearance = ReferenceAppearance(brightness.result(), warmColor.result())

    private class Evidence {
        private var count = 0
        private var lower = 0
        private var higher = 0
        private var lowerRegions = 0
        private var higherRegions = 0

        fun add(quadrant: Int, low: Float, high: Float, threshold: Float) {
            count++
            if (high <= -threshold) {
                lower++
                lowerRegions = lowerRegions or (1 shl quadrant)
            } else if (low >= threshold) {
                higher++
                higherRegions = higherRegions or (1 shl quadrant)
            }
        }

        fun result(): ReferenceDifference? = when {
            accepts(lower, higher, lowerRegions) -> ReferenceDifference.LOWER
            accepts(higher, lower, higherRegions) -> ReferenceDifference.HIGHER
            else -> null
        }

        private fun accepts(agree: Int, disagree: Int, regions: Int): Boolean =
            agree >= 6 && agree * 4 >= count * 3 && disagree <= 1 && Integer.bitCount(regions) >= 3
    }
}

internal data class ReferenceAppearancePoint(
    val referenceLuma: Float,
    val alternateReferenceLuma: Float,
    val previewLuma: Float,
    val referenceColor: Int?,
    val previewColor: Int?
)
