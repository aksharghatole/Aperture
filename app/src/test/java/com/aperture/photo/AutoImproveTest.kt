package com.aperture.photo

import com.aperture.photo.imaging.AutoImprove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoImproveTest {
    @Test fun evenlyExposedPhotoGetsAlmostNoGlobalCorrection() {
        val result = AutoImprove.suggest(IntArray(100) { 120 })
        assertEquals(0f, result.exposure, .001f)
        assertEquals(0f, result.shadows, .001f)
        assertEquals(0f, result.highlights, .001f)
    }

    @Test fun darkPhotoGetsBoundedExposureAndShadowLift() {
        val result = AutoImprove.suggest(IntArray(100) { 32 })
        assertEquals(.7f, result.exposure, .001f)
        assertTrue(result.shadows > 0f)
        assertTrue(result.shadows <= .28f)
    }

    @Test fun highlightHeavyPhotoDoesNotGetBrightenedFurther() {
        val result = AutoImprove.suggest(IntArray(100) { if (it < 55) 48 else 250 })
        assertEquals(0f, result.exposure, .001f)
        assertTrue(result.highlights < 0f)
        assertTrue(result.highlights >= -.30f)
    }

    @Test fun emptySamplesAreRejected() {
        try {
            AutoImprove.suggest(intArrayOf())
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected an empty analysis sample to be rejected")
    }
}
