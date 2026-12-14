package com.aperture.photo

import com.aperture.photo.imaging.*
import org.junit.Assert.*
import org.junit.Test

class ColorHighlightEnhanceTest {
    @Test fun nearClippedColorIsNotMistakenForSafeDarkExposure() {
        val pixels = IntArray(4096) { if (it % 10 == 0) 0xfff50000.toInt() else 0xff303030.toInt() }
        val review = checkNotNull(PhotoQuality.review(pixels, 64, 64))
        assertEquals(10, review.colorHighlightPercent)
        assertEquals(0, review.channelClippingPercent)
        assertEquals(0f, AutoEnhance.propose(review).exposure, 0f)
        assertTrue(AutoEnhance.propose(review.copy(colorHighlightPercent = 0)).exposure > 0f)
    }

    @Test fun neutralBrightPixelsAreNotColorHighlights() {
        val review = checkNotNull(PhotoQuality.review(IntArray(4096) { 0xfff5f5f5.toInt() }, 64, 64))
        assertEquals(0, review.colorHighlightPercent)
    }
}
