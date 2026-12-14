package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class PreviewShutterCoachTest {
    @Test fun slowShutterAndPreviewMotionProduceAdviceWithoutManualCapability() {
        val advice = ProShotCoach.advise(ShootingMode.STREET, null,
            PreviewSettings(100_000_000, 200, 1000), false, false, null, null, 1100,
            sustainedPreviewMotion = true)
        assertTrue(advice.motionHint!!.contains("Movement in the preview"))
        assertNull(advice.adjustment)
    }

    @Test fun staleOrFastShutterDoesNotProduceMotionAdvice() {
        for (settings in listOf(PreviewSettings(100_000_000, 200, 0),
            PreviewSettings(1_000_000, 200, 2000))) {
            val advice = ProShotCoach.advise(ShootingMode.STREET, null,
                settings, false, false, null, null, 2100, sustainedPreviewMotion = true)
            assertNull(advice.motionHint)
        }
    }
}
