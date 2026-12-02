package com.aperture.photo

import com.aperture.photo.camera.CameraCapabilities
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraCapabilitiesTest {
    @Test fun proSummaryListsOnlyCapabilitiesObservedForCurrentLens() {
        val capabilities = CameraCapabilities(
            exposureCompensation = true,
            autofocusMetering = true,
            autoExposureMetering = false,
            flash = false,
            zoom = true
        )

        assertEquals("Available here: exposure compensation, tap focus, zoom. ISO and shutter stay automatic.",
            capabilities.proControlSummary())
    }

    @Test fun noProCapabilitiesHasExplicitFallback() {
        assertEquals("This lens exposes no Pro controls.", CameraCapabilities().proControlSummary())
    }
}
