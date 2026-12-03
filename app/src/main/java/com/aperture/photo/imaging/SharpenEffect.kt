package com.aperture.photo.imaging

import kotlin.math.roundToInt

/** Mild local-contrast sharpening, clamped to nearby channel values to avoid overshoot halos. */
internal object SharpenEffect {
    fun apply(
        width: Int,
        height: Int,
        amount: Float,
        readRow: (y: Int, row: IntArray) -> Unit,
        writeRow: (y: Int, row: IntArray) -> Unit
    ) {
        require(width > 0 && height > 0)
        val strength = amount.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        if (strength == 0f) {
            val row = IntArray(width)
            for (y in 0 until height) {
                readRow(y, row)
                writeRow(y, row)
            }
            return
        }

        var above = IntArray(width)
        readRow(0, above)
        var center = above.copyOf()
        var below = if (height == 1) center.copyOf() else IntArray(width).also { readRow(1, it) }
        val filtered = IntArray(width)
        for (y in 0 until height) {
            for (x in 0 until width) filtered[x] = sharpenPixel(x, width, above, center, below, strength)
            writeRow(y, filtered)
            if (y + 1 < height) {
                val recycled = above
                above = center
                center = below
                below = recycled
                readRow((y + 2).coerceAtMost(height - 1), below)
            }
        }
    }

    private fun sharpenPixel(
        x: Int, width: Int, above: IntArray, center: IntArray, below: IntArray, amount: Float
    ): Int {
        val source = center[x]
        val sourceRed = source ushr 16 and 255
        val sourceGreen = source ushr 8 and 255
        val sourceBlue = source and 255
        var redTotal = 0f
        var greenTotal = 0f
        var blueTotal = 0f
        var weightTotal = 0f
        var minRed = sourceRed
        var minGreen = sourceGreen
        var minBlue = sourceBlue
        var maxRed = sourceRed
        var maxGreen = sourceGreen
        var maxBlue = sourceBlue
        for (dy in -1..1) for (dx in -1..1) {
            val row = when (dy) { -1 -> above; 0 -> center; else -> below }
            val sample = row[(x + dx).coerceIn(0, width - 1)]
            val red = sample ushr 16 and 255
            val green = sample ushr 8 and 255
            val blue = sample and 255
            minRed = minOf(minRed, red)
            maxRed = maxOf(maxRed, red)
            minGreen = minOf(minGreen, green)
            maxGreen = maxOf(maxGreen, green)
            minBlue = minOf(minBlue, blue)
            maxBlue = maxOf(maxBlue, blue)
            val weight = when {
                dx == 0 && dy == 0 -> CenterWeight
                dx == 0 || dy == 0 -> CardinalWeight
                else -> DiagonalWeight
            }
            redTotal += red * weight
            greenTotal += green * weight
            blueTotal += blue * weight
            weightTotal += weight
        }
        val blurredRed = (redTotal / weightTotal).roundToInt()
        val blurredGreen = (greenTotal / weightTotal).roundToInt()
        val blurredBlue = (blueTotal / weightTotal).roundToInt()
        val red = (sourceRed + (sourceRed - blurredRed) * amount).roundToInt().coerceIn(minRed, maxRed)
        val green = (sourceGreen + (sourceGreen - blurredGreen) * amount).roundToInt().coerceIn(minGreen, maxGreen)
        val blue = (sourceBlue + (sourceBlue - blurredBlue) * amount).roundToInt().coerceIn(minBlue, maxBlue)
        return ((source ushr 24 and 255) shl 24) or (red shl 16) or (green shl 8) or blue
    }

    private const val CenterWeight = 4f
    private const val CardinalWeight = 2f
    private const val DiagonalWeight = 1f
}
