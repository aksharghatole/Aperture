package com.aperture.photo

import com.aperture.photo.imaging.FilmGlowEffect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilmGlowEffectTest {
    @Test fun disabledEffectsDoNotReadOrWritePixels() {
        FilmGlowEffect.apply(160, 120, bloom = 0f, halation = 0f,
            readRow = { _, _ -> error("Disabled effects should skip reads") },
            writeRow = { _, _ -> error("Disabled effects should skip writes") })
    }

    @Test fun bloomSpreadsNeutralLightAndHalationMakesAWarmFringe() {
        val width = 160
        val height = 120
        val pixels = scene(width, height)
        val bloom = render(pixels, width, height, bloom = 1f)
        val halation = render(pixels, width, height, halation = 1f)
        val edge = width * 60 + 87
        assertTrue(red(bloom[edge]) > red(pixels[edge]))
        assertEquals(red(bloom[edge]), green(bloom[edge]))
        assertEquals(red(bloom[edge]), blue(bloom[edge]))
        assertTrue(red(halation[edge]) > green(halation[edge]))
        assertTrue(green(halation[edge]) > blue(halation[edge]))
        val further = width * 60 + 91
        assertTrue(red(bloom[further]) > red(halation[further]))
        assertEquals(pixels[0], bloom[0])
        assertEquals(pixels[width * 60 + 80], halation[width * 60 + 80])
    }

    @Test fun strengthAndResolutionAreConsistentForTheSameFraming() {
        val small = scene(160, 120)
        val large = scene(640, 480)
        val smallFull = render(small, 160, 120, bloom = 1f)
        val smallHalf = render(small, 160, 120, bloom = .5f)
        val largeFull = render(large, 640, 480, bloom = 1f)
        val sample = 60 * 160 + 87
        assertTrue(red(smallHalf[sample]) in (red(small[sample]) + 1) until red(smallFull[sample]))
        assertEquals(red(smallFull[sample]).toFloat(), red(largeFull[242 * 640 + 350]).toFloat(), 10f)
    }

    @Test fun transparentHighlightsDoNotGlowAndExistingAlphaSurvives() {
        val width = 160
        val height = 120
        val transparentHighlights = scene(width, height).map { pixel ->
            if (red(pixel) == 255) pixel and 0x00ffffff else pixel
        }.toIntArray()
        assertArrayEquals(transparentHighlights, render(transparentHighlights, width, height, bloom = 1f, halation = 1f))
        val pixels = scene(width, height)
        val edge = 60 * width + 87
        pixels[edge] = (pixels[edge] and 0x00ffffff) or (125 shl 24)
        val adjusted = render(pixels, width, height, bloom = 1f, halation = 1f)
        assertEquals(125, adjusted[edge] ushr 24)
        assertTrue(red(adjusted[edge]) > red(pixels[edge]))
    }

    private fun scene(width: Int, height: Int) = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        if (x in width * 37 / 80 until width * 43 / 80 && y in height * 9 / 20 until height * 11 / 20) {
            0xffffffff.toInt()
        } else 0xff303030.toInt()
    }

    private fun render(source: IntArray, width: Int, height: Int, bloom: Float = 0f, halation: Float = 0f): IntArray {
        val pixels = source.copyOf()
        FilmGlowEffect.apply(width, height, bloom, halation,
            readRow = { y, row -> pixels.copyInto(row, 0, y * width, (y + 1) * width) },
            writeRow = { y, row -> row.copyInto(pixels, y * width) })
        return pixels
    }

    private fun red(pixel: Int) = pixel ushr 16 and 255
    private fun green(pixel: Int) = pixel ushr 8 and 255
    private fun blue(pixel: Int) = pixel and 255
}
