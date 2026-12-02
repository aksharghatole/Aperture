package com.aperture.photo

import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.CameraExposureRange
import com.aperture.photo.camera.CameraZoomRange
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

    @Test fun hardwareMetadataIsLabeledWithoutEnablingManualSensorControls() {
        val capabilities = CameraCapabilities(
            exposureCompensation = true,
            exposureRange = CameraExposureRange(-6, 6, 1f / 3f),
            zoom = true,
            zoomRange = CameraZoomRange(1f, 8f),
            manualSensorReported = true,
            whiteBalanceModes = listOf("auto", "daylight")
        )

        assertEquals("Available here: exposure compensation, zoom. ISO and shutter stay automatic.",
            capabilities.proControlSummary())
        assertEquals("Exposure range: -2.0 to 2.0 EV · Zoom range: 1.0–8.0× · " +
            "Camera2 reports manual sensor hardware; ISO and shutter controls remain read-only. · " +
            "Camera2 white-balance modes: auto, daylight; capture stays automatic.",
            capabilities.hardwareSummary())
    }

    @Test fun unknownHardwareMetadataDoesNotInventRangesOrModes() {
        assertEquals(null, CameraCapabilities().hardwareSummary())
        assertEquals("Camera2 does not report manual sensor capability.",
            CameraCapabilities(manualSensorReported = false).hardwareSummary())
    }
}
