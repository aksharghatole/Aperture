package com.aperture.photo

import com.aperture.photo.camera.Composition
import com.aperture.photo.camera.Scene
import com.aperture.photo.camera.ShootingMode
import org.junit.Assert.*
import org.junit.Test

class ObstructedPreviewGuidanceTest {
    @Test fun nearBlackPreviewSuggestsCheckingLensWithoutClaimingObstruction() {
        val scene = Scene(3, 1f, 0f, null)
        assertTrue(Composition.guidance(scene, null, ShootingMode.STREET).contains("check the lens"))
    }

    @Test fun ordinaryDimPreviewDoesNotSuggestObstruction() {
        val scene = Scene(30, .9f, 0f, null)
        assertFalse(Composition.guidance(scene, null, ShootingMode.STREET).contains("check the lens"))
    }
}
