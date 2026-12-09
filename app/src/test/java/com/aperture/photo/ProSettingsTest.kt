package com.aperture.photo

import com.aperture.photo.camera.ManualExposure
import com.aperture.photo.camera.ManualExposureRange
import com.aperture.photo.camera.PreviewSettings
import com.aperture.photo.camera.ProCapabilities
import com.aperture.photo.camera.ProReadback
import com.aperture.photo.camera.ProRequestTracker
import com.aperture.photo.camera.ProSettings
import com.aperture.photo.camera.ProVerification
import com.aperture.photo.camera.ProWhiteBalance
import com.aperture.photo.camera.SettingsCoach
import com.aperture.photo.camera.ShootingMode
import org.junit.Assert.*
import org.junit.Test

class ProSettingsTest {
    private val range = ManualExposureRange(100..1600, 125_000L..1_000_000_000L)
    private val selected = ProSettings(ManualExposure(400, 8_000_000), ProWhiteBalance.DAYLIGHT, 2f)
    private val matches = ProReadback(403, 8_040_000, false, ProWhiteBalance.DAYLIGHT, true, 2.1f, true)

    @Test fun acceptsOnlyValuesInsideObservedLensCapabilities() {
        val caps = ProCapabilities(range, listOf(ProWhiteBalance.DAYLIGHT), 3f)
        assertTrue(caps.supports(selected))
        assertFalse(caps.supports(selected.copy(exposure = ManualExposure(3200, 8_000_000))))
        assertFalse(caps.supports(selected.copy(whiteBalance = ProWhiteBalance.SHADE)))
        assertFalse(caps.supports(selected.copy(focusDiopters = Float.NaN)))
        assertFalse(caps.supports(selected.copy(focusDiopters = 4f)))
        assertFalse(ProCapabilities().supports(selected))
        assertTrue(ProCapabilities().supports(ProSettings()))
        assertNull(ManualExposureRange.fromSensor(100..1600, null, 1_000_000_000L))
        assertEquals(range, ManualExposureRange.fromSensor(100..1600, 125_000L..10_000_000_000L, 10_000_000_000L))
    }

    @Test fun verifiesObservedSettingsAndDistinguishesMissingMetadataFromDisagreement() {
        assertEquals(ProVerification.CONFIRMED, matches.compare(selected))
        assertEquals(ProVerification.UNREPORTED, matches.copy(iso = null).compare(selected))
        assertEquals(ProVerification.DIFFERENT, matches.copy(automaticExposure = true).compare(selected))
        assertEquals(ProVerification.DIFFERENT, matches.copy(shutterNanos = 10_000_000).compare(selected))
        assertEquals(ProVerification.DIFFERENT, matches.copy(whiteBalance = null).compare(selected))
        assertEquals(ProVerification.DIFFERENT, matches.copy(focusDiopters = Float.NaN).compare(selected))
        assertEquals(ProVerification.DIFFERENT, matches.copy(autofocusOff = false).compare(selected))
    }

    @Test fun confirmationRequiresSubmissionAndReadbackAndIgnoresSupersededRequests() {
        val tracker = ProRequestTracker()
        val stale = tracker.begin(selected)
        val current = tracker.begin(selected)
        assertNull(tracker.submitted(stale))
        assertNull(tracker.observed(matches))
        assertEquals(selected, tracker.submitted(current))
        val pending = tracker.begin(selected)
        tracker.clear()
        assertNull(tracker.observed(matches))
        assertNull(tracker.submitted(pending))
        val reset = tracker.begin(ProSettings())
        assertEquals(ProSettings(), tracker.submitted(reset))
    }

    @Test fun suggestsFasterMotionStartingPointOnlyWhenIsoCanCompensate() {
        val preview = PreviewSettings(20_000_000L, 200, sampledAtMillis = 1_000)
        val current = checkNotNull(SettingsCoach.previewExposure(preview, range, now = 1_900))
        assertEquals(ManualExposure(1000, 4_000_000L), SettingsCoach.handheldExposure(ShootingMode.STREET, current, range))
        assertNull(SettingsCoach.previewExposure(preview, range, now = 2_000))
        assertNull(SettingsCoach.handheldExposure(ShootingMode.STREET, current.copy(iso = 400), range))
        assertNull(SettingsCoach.handheldExposure(ShootingMode.STREET, current, range.copy(shutterNanos = 5_000_000L..1_000_000_000L)))
    }
}
