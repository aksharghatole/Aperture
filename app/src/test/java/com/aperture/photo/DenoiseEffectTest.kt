package com.aperture.photo

import com.aperture.photo.imaging.DenoiseEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DenoiseEffectTest {
    @Test fun reducesFineFlatFieldVariation() {
        val width = 9
        val height = 9
        val base = 128
        val source = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            val value = if ((x + y) % 2 == 0) base + 12 else base - 12
            0xff000000.toInt() or (value shl 16) or (value shl 8) or value
        }
        val denoised = apply(source, width, height, 1f)
        assertTrue(errorFromGray(source, base) > errorFromGray(denoised, base))
        assertEquals(source[width * 4 + 4] ushr 24, denoised[width * 4 + 4] ushr 24)
    }

    @Test fun preservesStrongEdgesAndLeavesZeroStrengthUntouched() {
        val width = 7
        val height = 3
        val dark = gray(40)
        val light = gray(220)
        val source = IntArray(width * height) { index -> if (index % width < 3) dark else light }
        val denoised = apply(source, width, height, 1f)
        for (y in 0 until height) {
            assertEquals(dark, denoised[y * width + 2])
            assertEquals(light, denoised[y * width + 3])
        }
        assertTrue(source.contentEquals(apply(source, width, height, 0f)))
    }

    private fun apply(pixels: IntArray, width: Int, height: Int, amount: Float): IntArray {
        val output = IntArray(pixels.size)
        DenoiseEffect.apply(width, height, amount,
            readRow = { y, row -> pixels.copyInto(row, 0, y * width, (y + 1) * width) },
            writeRow = { y, row -> row.copyInto(output, y * width) })
        return output
    }

    private fun errorFromGray(pixels: IntArray, target: Int): Int = pixels.sumOf { pixel ->
        kotlin.math.abs((pixel ushr 16 and 255) - target)
    }

    private fun gray(value: Int) = 0xff000000.toInt() or (value shl 16) or (value shl 8) or value
}
