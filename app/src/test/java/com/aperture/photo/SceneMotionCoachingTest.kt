package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SceneMotionCoachingTest {
    private fun advice(moved: Boolean, steady: Boolean, sceneMoving: Boolean) =
        ProShotCoach.advise(ShootingMode.STREET, null, PreviewSettings(100_000_000, 200, 1000),
            moved, false, null, null, 1100, sustainedPreviewMotion = sceneMoving, phoneSteady = steady)

    @Test fun steadyPhoneAndMovingPreviewHaveDistinctAdvice() {
        assertTrue(advice(false, true, true).motionHint!!.contains("preview is changing"))
        assertTrue(advice(false, true, true).motionHint!!.contains("If your subject is moving"))
        assertTrue(advice(false, false, true).motionHint!!.contains("preview is changing"))
        assertTrue(advice(false, false, true).motionHint!!.contains("Brace the phone"))
        assertTrue(advice(true, true, true).motionHint!!.contains("Recent phone movement"))
        assertNull(advice(false, true, false).motionHint)
    }
}
