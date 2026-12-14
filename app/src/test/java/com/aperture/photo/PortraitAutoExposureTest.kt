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

    @Test fun missingOrUncertainSubjectEvidencePreservesHighlightProtection() {
        for (scene in listOf(backlit.copy(portraitConfidence = null),
            backlit.copy(portraitConfidence = Float.NaN), backlit.copy(portraitEyes = null),
            backlit.copy(subjectLight = null), backlit.copy(subjectLight = SubjectLight(150f, 190f)))) {
            assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(scene, ShootingMode.PORTRAIT))
        }
        assertEquals(ExposureSuggestion.BRIGHT, SmartExposure.classifyAutomatic(backlit, ShootingMode.STREET))
    }
}
