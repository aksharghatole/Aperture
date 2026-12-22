package com.aperture.photo

import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.CameraExposureRange
import com.aperture.photo.camera.CameraZoomRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

        assertEquals("Available here: exposure compensation, tap focus, zoom.",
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

        assertEquals("Available here: exposure compensation, zoom.",
            capabilities.proControlSummary())
        assertEquals("Exposure range: -2.0 to 2.0 EV · Zoom range: 1.0–8.0× · " +
            "Manual ISO and shutter request ranges are unavailable for this lens. · " +
            "Camera2 white-balance modes: auto, daylight.",
            capabilities.hardwareSummary())
    }

    @Test fun delayedZoomStatePromotesTheBoundLensCapabilityWithoutChangingOtherEvidence() {
        val initial = CameraCapabilities(frameAnalysis = true, autofocusMetering = true)
        val refreshed = initial.withObservedZoomRange(CameraZoomRange(1f, 6f))

        assertTrue(refreshed.zoom)
        assertEquals(CameraZoomRange(1f, 6f), refreshed.zoomRange)
        assertTrue(refreshed.frameAnalysis)
        assertTrue(refreshed.autofocusMetering)
        assertFalse(initial.zoom)
        assertEquals(null, initial.zoomRange)
    }

    @Test fun invalidObservedZoomStateKeepsZoomUnavailable() {
        val initial = CameraCapabilities(zoom = true, zoomRange = CameraZoomRange(1f, 4f))
        val refreshed = initial.withObservedZoomRange(CameraZoomRange(1f, 1f))

        assertFalse(refreshed.zoom)
        assertEquals(CameraZoomRange(1f, 1f), refreshed.zoomRange)
    }

    @Test fun invalidZoomRangesAreNotReportedAsAvailable() {
        val invalid = listOf(CameraZoomRange(0f, 4f), CameraZoomRange(-1f, 4f),
            CameraZoomRange(2f, 1f), CameraZoomRange(1f, Float.POSITIVE_INFINITY),
            CameraZoomRange(Float.NaN, 4f))
        for (range in invalid) {
            org.junit.Assert.assertFalse(range.supported)
            org.junit.Assert.assertNull(CameraCapabilities(zoomRange = range).hardwareSummary())
        }
        org.junit.Assert.assertTrue(CameraZoomRange(.5f, 4f).supported)
    }

    @Test fun invalidExposureRangesAreNotReportedAsAvailable() {
        val invalid = listOf(
            CameraExposureRange(0, 0, 1f),
            CameraExposureRange(2, 1, 1f),
            CameraExposureRange(-6, 6, 0f),
            CameraExposureRange(-6, 6, Float.NaN),
            CameraExposureRange(-6, 6, Float.POSITIVE_INFINITY),
            CameraExposureRange(Int.MIN_VALUE, 1, Float.MAX_VALUE),
            CameraExposureRange(-1, Int.MAX_VALUE, Float.MAX_VALUE)
        )
        for (range in invalid) {
            org.junit.Assert.assertFalse(range.supported)
            org.junit.Assert.assertNull(CameraCapabilities(exposureRange = range).hardwareSummary())
        }
        org.junit.Assert.assertTrue(CameraExposureRange(-6, 6, 1f / 3f).supported)
    }

    @Test fun unknownHardwareMetadataDoesNotInventRangesOrModes() {
        assertEquals(null, CameraCapabilities().hardwareSummary())
        assertEquals("Camera2 does not report manual sensor capability.",
            CameraCapabilities(manualSensorReported = false).hardwareSummary())
    }
    @org.junit.Test fun rawMetadataDoesNotAdvertiseAnActiveCaptureControl() {
        val reported = CameraCapabilities(rawSensorReported = true)
        org.junit.Assert.assertTrue(reported.hardwareSummary().orEmpty().contains("DNG capture is not enabled"))
        org.junit.Assert.assertFalse(reported.proControlSummary().contains("RAW"))
        org.junit.Assert.assertTrue(CameraCapabilities(rawSensorReported = false).hardwareSummary().orEmpty().contains("does not report RAW"))
        org.junit.Assert.assertNull(CameraCapabilities().hardwareSummary())
    }
    @Test fun rawSizesArePositiveUniqueAndOrdered() {
        val large = com.aperture.photo.camera.RawOutputSize(4000, 3000)
        val small = com.aperture.photo.camera.RawOutputSize(2000, 1500)
        val sizes = com.aperture.photo.camera.normalizeRawSizes(listOf(small, large, small,
            com.aperture.photo.camera.RawOutputSize(0, 100)))
        assertEquals(listOf(large, small), sizes)
        val summary = CameraCapabilities(rawSensorReported = true, rawOutputSizes = sizes).hardwareSummary().orEmpty()
        org.junit.Assert.assertTrue(summary.contains("4000×3000, 2000×1500"))
        org.junit.Assert.assertFalse(CameraCapabilities(rawSensorReported = false, rawOutputSizes = sizes)
            .hardwareSummary().orEmpty().contains("4000"))
    }
}
