package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class DetailFocusCoachTest {
    private val point = FocusRegion(.4f, .6f)
    private val scene = Scene(120, .1f, .05f, point)
    private fun focus(mode: ShootingMode, sample: Scene = scene, now: Long = 1100) =
        ShootingCoach.advise(mode, SceneReading(sample, 1000), now, null).focus

    @Test fun detailModesOfferExplicitFocusSuggestion() {
        assertEquals(point, focus(ShootingMode.MACRO)?.point)
        assertEquals(point, focus(ShootingMode.FOOD)?.point)
        assertNull(focus(ShootingMode.STREET))
    }

    @Test fun staleMovingOrInvalidEvidenceDoesNotSuggestFocus() {
        assertNull(focus(ShootingMode.MACRO, now = 3000))
        assertNull(focus(ShootingMode.MACRO, scene.copy(previewMotion = PreviewMotion(30f, .5f))))
        assertNull(focus(ShootingMode.FOOD, scene.copy(brightness = 3)))
        assertNull(focus(ShootingMode.FOOD, scene.copy(focus = FocusRegion(Float.NaN, .5f))))
    }
}
