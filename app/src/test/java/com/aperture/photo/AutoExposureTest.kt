package com.aperture.photo

import com.aperture.photo.camera.AutoExposure
import com.aperture.photo.camera.ExposureCompensation
import com.aperture.photo.camera.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoExposureTest {
    @Test fun balancedPreviewKeepsTheCurrentExposureTarget() {
        assertEquals(0, AutoExposure.targetIndex(scene(118), ExposureCompensation(0, -6, 6, .5f)))
    }

    @Test fun darkPreviewSuggestsAClampedPositiveCorrection() {
        assertEquals(2, AutoExposure.targetIndex(scene(59), ExposureCompensation(0, -4, 4, .5f)))
    }

    @Test fun brightHighlightsPreventAutomaticBrightening() {
        assertEquals(0, AutoExposure.targetIndex(scene(40, highlights = .2f), ExposureCompensation(0, -4, 4, .5f)))
    }

    @Test fun suggestionRequiresSceneAnalysisAndExposureSupport() {
        assertNull(AutoExposure.targetIndex(null, ExposureCompensation(0, -4, 4, .5f)))
        assertNull(AutoExposure.targetIndex(scene(40), ExposureCompensation(0, 0, 0, .5f)))
    }

    private fun scene(brightness: Int, highlights: Float = 0f) =
        Scene(brightness, shadowFraction = 0f, highlightFraction = highlights, focus = null)
}
