package com.aperture.photo

import com.aperture.photo.camera.CameraControlPolicy
import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.CameraOperatingMode
import com.aperture.photo.camera.ExposureRequestSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraControlPolicyTest {
    @Test fun capabilityGatesRejectUnknownAndPartialHardwareSupport() {
        assertFalse(CameraControlPolicy.allowsTapFocus(null))
        // AE metering alone can meter a region but cannot focus the lens.
        assertFalse(CameraControlPolicy.allowsTapFocus(CameraCapabilities(autoExposureMetering = true)))
        assertFalse(CameraControlPolicy.allowsZoom(null))
        assertFalse(CameraControlPolicy.allowsFlash(null))

        val partial = CameraCapabilities(autofocusMetering = true, autoExposureMetering = false)
        assertTrue(CameraControlPolicy.allowsTapFocus(partial))
        assertFalse(CameraControlPolicy.allowsZoom(partial))
        assertFalse(CameraControlPolicy.allowsFlash(partial))
        assertTrue(CameraControlPolicy.allowsZoom(CameraCapabilities(zoom = true)))
        assertTrue(CameraControlPolicy.allowsFlash(CameraCapabilities(flash = true)))
    }

    @Test fun tapFocusRequiresAReadyPreviewAndNoManualFocusTransition() {
        val supported = CameraCapabilities(autofocusMetering = true)
        assertTrue(CameraControlPolicy.allowsTapFocus(supported, true, false, false))
        assertFalse(CameraControlPolicy.allowsTapFocus(null, true, false, false))
        assertFalse(CameraControlPolicy.allowsTapFocus(supported, false, false, false))
        assertFalse(CameraControlPolicy.allowsTapFocus(supported, true, true, false))
        assertFalse(CameraControlPolicy.allowsTapFocus(supported, true, false, true))
    }

    @Test fun automaticEvidenceIsBoundedToArmedIntelligentAuto() {
        assertTrue(allows(CameraOperatingMode.INTELLIGENT_AUTO, ExposureRequestSource.AUTO_EVIDENCE, armed = true))
        assertFalse(allows(CameraOperatingMode.INTELLIGENT_AUTO, ExposureRequestSource.AUTO_EVIDENCE))
        assertFalse(allows(CameraOperatingMode.GUIDED, ExposureRequestSource.AUTO_EVIDENCE, armed = true))
        assertFalse(allows(CameraOperatingMode.PRO, ExposureRequestSource.AUTO_EVIDENCE, armed = true))
    }

    @Test fun guidedAndProRequireTheirOwnExplicitControlPaths() {
        assertTrue(allows(CameraOperatingMode.GUIDED, ExposureRequestSource.GUIDED_CONFIRMATION))
        assertFalse(allows(CameraOperatingMode.INTELLIGENT_AUTO, ExposureRequestSource.GUIDED_CONFIRMATION))
        assertFalse(allows(CameraOperatingMode.PRO, ExposureRequestSource.GUIDED_CONFIRMATION))
        assertTrue(allows(CameraOperatingMode.PRO, ExposureRequestSource.PRO_CONTROL))
        assertFalse(allows(CameraOperatingMode.GUIDED, ExposureRequestSource.PRO_CONTROL))
    }

    @Test fun unsupportedCompensationBlocksEveryChangeIncludingReset() {
        for (mode in CameraOperatingMode.entries) {
            for (source in ExposureRequestSource.entries) {
                assertFalse(CameraControlPolicy.allowsExposureChange(
                    mode, exposureCompensationSupported = false, autoCorrectionArmed = true, source = source))
            }
        }
    }

    @Test fun nativeAutoResetIsOnlyAllowedWhileEnteringIntelligentAuto() {
        assertTrue(allows(CameraOperatingMode.INTELLIGENT_AUTO,
            ExposureRequestSource.RESET_FOR_INTELLIGENT_AUTO))
        assertFalse(allows(CameraOperatingMode.GUIDED,
            ExposureRequestSource.RESET_FOR_INTELLIGENT_AUTO))
        assertFalse(allows(CameraOperatingMode.PRO,
            ExposureRequestSource.RESET_FOR_INTELLIGENT_AUTO))
    }

    @Test fun manualExposureOverrideBlocksCompensationUntilAutomaticResetCompletes() {
        assertFalse(allows(CameraOperatingMode.INTELLIGENT_AUTO,
            ExposureRequestSource.AUTO_EVIDENCE, armed = true, proExposureOverrideActive = true))
        assertFalse(allows(CameraOperatingMode.GUIDED,
            ExposureRequestSource.GUIDED_CONFIRMATION, proExposureOverrideActive = true))
        assertFalse(allows(CameraOperatingMode.PRO,
            ExposureRequestSource.PRO_CONTROL, proExposureOverrideActive = true))
        assertTrue(allows(CameraOperatingMode.INTELLIGENT_AUTO,
            ExposureRequestSource.AUTO_EVIDENCE, armed = true))
    }

    @Test fun pendingProRequestBlocksCompensationUntilItsReadbackCompletes() {
        for (mode in CameraOperatingMode.entries) {
            for (source in ExposureRequestSource.entries.filter { it != ExposureRequestSource.LENS_REBIND_RESET }) {
                assertFalse(allows(mode, source, armed = true, proRequestPending = true))
            }
        }
    }

    @Test fun supportedLensRebindResetIsAllowedInEveryModeEvenDuringProReset() {
        for (mode in CameraOperatingMode.entries) {
            assertTrue(allows(mode, ExposureRequestSource.LENS_REBIND_RESET,
                proExposureOverrideActive = true, proRequestPending = true))
        }
    }

    private fun allows(
        mode: CameraOperatingMode,
        source: ExposureRequestSource,
        armed: Boolean = false,
        proExposureOverrideActive: Boolean = false,
        proRequestPending: Boolean = false
    ) = CameraControlPolicy.allowsExposureChange(
        mode, true, armed, source, proExposureOverrideActive, proRequestPending
    )
}
