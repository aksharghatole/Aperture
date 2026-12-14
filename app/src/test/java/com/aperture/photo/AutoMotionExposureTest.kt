package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class AutoMotionExposureTest {
    private val moving = PreviewMotion(30f, .5f, 3)
    private val dark = Scene(40, .8f, 0f, null, previewMotion = moving)

    @Test fun sustainedMotionSuppressesOnlyAutomaticDarkBoost() {
        assertEquals(ExposureSuggestion.BALANCED, SmartExposure.classifyAutomatic(dark, ShootingMode.STREET))
        assertEquals(ExposureSuggestion.DARK, SmartExposure.classify(dark, ShootingMode.STREET))
        assertEquals(ExposureSuggestion.DARK, SmartExposure.classifyAutomatic(dark.copy(previewMotion = moving.copy(consecutiveChanges = 1)), ShootingMode.STREET))
        assertEquals(ExposureSuggestion.DARK, SmartExposure.classifyAutomatic(dark.copy(previewMotion = null), ShootingMode.STREET))
    }

    @Test fun highlightProtectionAndNightIntentRemainAvailable() {
        val bright = Scene(200, 0f, .5f, null, previewMotion = moving)
        assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(bright, ShootingMode.STREET))
        assertEquals(ExposureSuggestion.NIGHT, SmartExposure.classifyAutomatic(dark, ShootingMode.NIGHT))
    }
}
