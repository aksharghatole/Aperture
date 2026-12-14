package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class PortraitLightGuidanceTest {
    private val scene = Scene(130, .1f, .1f, null,
        portraitEyes = FocusRegion(.5f, .4f), portraitConfidence = 1f,
        subjectLight = SubjectLight(45f, 180f))

    @Test fun confidentPortraitGetsLightingAdvice() {
        assertTrue(Composition.guidance(scene, null, ShootingMode.PORTRAIT).contains("softer light"))
    }

    @Test fun uncertainOrBalancedPortraitDoesNotGetLightingAdvice() {
        for (reading in listOf(scene.copy(portraitConfidence = null),
            scene.copy(portraitConfidence = Float.NaN),
            scene.copy(subjectLight = SubjectLight(120f, 130f)))) {
            assertFalse(Composition.guidance(reading, null, ShootingMode.PORTRAIT).contains("softer light"))
        }
    }

    @Test fun manualFramingAndOtherModesKeepTheirGuidance() {
        assertFalse(Composition.guidance(scene, null, ShootingMode.STREET).contains("softer light"))
        assertFalse(Composition.guidance(scene, null, ShootingMode.PORTRAIT, manualSubject = true).contains("softer light"))
    }
}
