package com.aperture.photo

import com.aperture.photo.camera.CameraZoom
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraZoomTest {
    @Test
    fun clampsRequestedRatiosToObservedCameraLimits() {
        val zoom = CameraZoom(2f, 1f, 2.5f)
        assertEquals(1f, zoom.clamp(.5f))
        assertEquals(2.25f, zoom.clamp(2.25f))
        assertEquals(2.5f, zoom.clamp(9f))
    }

    @Test
    fun invalidLiveMetadataAndRequestsAreRejected() {
        val zoom = CameraZoom(2f, .5f, 4f)
        assertEquals(4f, zoom.request(6f))
        assertEquals(.5f, zoom.request(.1f))
        for (invalid in listOf(Float.NaN, Float.POSITIVE_INFINITY, 0f, -1f)) {
            org.junit.Assert.assertNull(zoom.request(invalid))
        }
        org.junit.Assert.assertNull(CameraZoom(Float.NaN, .5f, 4f).request(2f))
        org.junit.Assert.assertNull(CameraZoom(5f, .5f, 4f).request(2f))
        org.junit.Assert.assertNull(CameraZoom(2f, 4f, 1f).request(2f))
    }

    @Test
    fun onlyOffersPresetsWithinSupportedRange() {
        assertEquals(listOf(1f, 2f), CameraZoom(1f, 1f, 2.4f).presets())
        assertEquals(listOf(2f, 3f), CameraZoom(2f, 1.5f, 3.5f).presets())
    }

    @Test
    fun hidesPresetsWhenLiveZoomStateIsInvalid() {
        assertEquals(emptyList<Float>(), CameraZoom(Float.NaN, 1f, 4f).presets())
        assertEquals(emptyList<Float>(), CameraZoom(5f, 1f, 4f).presets())
        assertEquals(emptyList<Float>(), CameraZoom(2f, 4f, 1f).presets())
    }
}
