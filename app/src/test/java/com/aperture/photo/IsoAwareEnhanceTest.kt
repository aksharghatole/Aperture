package com.aperture.photo

import com.aperture.photo.imaging.*
import org.junit.Assert.*
import org.junit.Test

class IsoAwareEnhanceTest {
    @Test fun highIsoReducesOnlyPositiveTonalLifts() {
        val base = Recipe(Film.CLEAN)
        val dark = PhotoReview(4096, 50, 0, 0, 0, 40, null, emptyList(),
            recoverableShadowPercent = 30)
        val normal = AutoEnhance.editCapturedPhoto(base, dark, 100)
        val high = AutoEnhance.editCapturedPhoto(base, dark, 1600)
        val veryHigh = AutoEnhance.editCapturedPhoto(base, dark, 3200)
        assertTrue(normal.exposure > 0f)
        assertTrue(normal.shadows > 0f)
        assertEquals(normal.exposure * .5f, high.exposure, .0001f)
        assertEquals(normal.shadows * .25f, veryHigh.shadows, .0001f)
        assertEquals(normal, AutoEnhance.editCapturedPhoto(base, dark))
        assertEquals(normal, AutoEnhance.editCapturedPhoto(base, dark, -1))
        val bright = dark.copy(meanLuma = 200, recoverableShadowPercent = 0)
        assertEquals(AutoEnhance.editCapturedPhoto(base, bright, 100),
            AutoEnhance.editCapturedPhoto(base, bright, 3200))
    }
}
