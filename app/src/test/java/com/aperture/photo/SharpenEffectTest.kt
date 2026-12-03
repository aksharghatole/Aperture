package com.aperture.photo

import com.aperture.photo.imaging.SharpenEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharpenEffectTest {
    @Test fun increasesSmallLocalContrastWithoutChangingFlatAreas() {
        val width = 7
        val height = 7
        val ramp = intArrayOf(100, 110, 130, 150, 160, 150, 130).map(::gray)
        val source = IntArray(width * height) { index -> ramp[index % width] }
        val sharpened = apply(source, width, height, .8f)
        val neighbor = 3 * width + 2
        val center = 3 * width + 3
        assertTrue((sharpened[center] ushr 16 and 255) - (sharpened[neighbor] ushr 16 and 255) >
            (source[center] ushr 16 and 255) - (source[neighbor] ushr 16 and 255))
        assertEquals(source[0], sharpened[0])
    }

    @Test fun strongStepDoesNotCreatePixelsOutsideNearbyValuesAndZeroIsNeutral() {
        val width = 7
        val height = 3
        val dark = gray(40)
        val light = gray(220)
        val source = IntArray(width * height) { index -> if (index % width < 3) dark else light }
        val sharpened = apply(source, width, height, 1f)
        assertTrue(sharpened.all { (it and 255) in 40..220 })
        assertTrue(source.contentEquals(apply(source, width, height, 0f)))
    }

    private fun apply(pixels: IntArray, width: Int, height: Int, amount: Float): IntArray {
        val output = IntArray(pixels.size)
        SharpenEffect.apply(width, height, amount,
            readRow = { y, row -> pixels.copyInto(row, 0, y * width, (y + 1) * width) },
            writeRow = { y, row -> row.copyInto(output, y * width) })
        return output
    }

    private fun gray(value: Int) = 0xff000000.toInt() or (value shl 16) or (value shl 8) or value
}
