package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class PortraitAutoExposureTest {
    private val backlit = Scene(190, .1f, .5f, null,
        portraitEyes = FocusRegion(.5f, .5f), portraitConfidence = 1f,
        subjectLight = SubjectLight(50f, 190f))

    @Test fun confidentBacklitPortraitAvoidsAutomaticDarkening() {
        assertEquals(ExposureSuggestion.MIXED, SmartExposure.classifyAutomatic(backlit, ShootingMode.PORTRAIT))
        assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classify(backlit, ShootingMode.PORTRAIT))
    }

    @Test fun confidentBacklitGroupAvoidsAutomaticDarkening() {
        val group = PortraitGroup(.2f, .2f, .8f, .8f, FocusRegion(.5f, .45f))
        val scene = backlit.copy(portraitEyes = null, portraitGroup = group,
            portraitConfidence = PortraitFraming.MinGroupConfidence)
        assertEquals(ExposureSuggestion.MIXED, SmartExposure.classifyAutomatic(scene, ShootingMode.PORTRAIT))
        assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classify(scene, ShootingMode.PORTRAIT))
    }

    @Test fun weakOrMissingGroupEvidenceDoesNotSuppressHighlightProtection() {
        val group = PortraitGroup(.2f, .2f, .8f, .8f, FocusRegion(.5f, .45f))
        for (confidence in listOf(null, PortraitFraming.MinGroupConfidence - .01f, Float.NaN)) {
            val scene = backlit.copy(portraitEyes = null, portraitGroup = group,
                portraitConfidence = confidence)
            assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(scene, ShootingMode.PORTRAIT))
        }
    }

    @Test fun missingOrUncertainSubjectEvidencePreservesHighlightProtection() {
        for (scene in listOf(backlit.copy(portraitConfidence = null),
            backlit.copy(portraitConfidence = Float.NaN), backlit.copy(portraitEyes = null),
            backlit.copy(subjectLight = null), backlit.copy(subjectLight = SubjectLight(150f, 190f)))) {
            assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(scene, ShootingMode.PORTRAIT))
        }
        assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(backlit, ShootingMode.STREET))
    }

    @Test fun portraitConfidenceMustBeWithinSupportedRange() {
        val threshold = PortraitFraming.MinSingleConfidence
        assertEquals(ExposureSuggestion.MIXED, SmartExposure.classifyAutomatic(
            backlit.copy(portraitConfidence = threshold), ShootingMode.PORTRAIT))
        for (confidence in listOf(threshold - .01f, -1f, 1.01f, Float.POSITIVE_INFINITY)) {
            assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(
                backlit.copy(portraitConfidence = confidence), ShootingMode.PORTRAIT))
        }
    }

    @Test fun protectedPortraitDoesNotRequestGlobalExposureAdjustment() {
        val suggestion = SmartExposure.classifyAutomatic(backlit, ShootingMode.PORTRAIT)
        for (index in -3..3) {
            val exposure = ExposureCompensation(index, -6, 6, 1f / 3f)
            assertNull(SmartExposure.target(suggestion, exposure, automatic = true))
        }
        val guided = SmartExposure.classify(backlit, ShootingMode.PORTRAIT)
        assertEquals(-2, SmartExposure.target(guided, ExposureCompensation(0, -6, 6, 1f / 3f)))
    }
}
