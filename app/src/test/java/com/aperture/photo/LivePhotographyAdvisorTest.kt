package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class LivePhotographyAdvisorTest {
    private val balanced = Scene(125, .20f, .08f, null)
    private val dark = Scene(42, .80f, .01f, null)
    private val compensation = ExposureCompensation(0, -6, 6, 1f / 3f)
    private val range = ManualExposureRange(100..3200, 125_000L..1_000_000_000L)

    private fun advise(
        mode: ShootingMode = ShootingMode.STREET,
        operatingMode: CameraOperatingMode = CameraOperatingMode.GUIDED,
        scene: Scene = balanced,
        sampledAt: Long = 1_000L,
        semanticLabel: String? = null,
        preview: PreviewSettings? = PreviewSettings(4_000_000L, 200, 1_000L),
        exposure: ExposureSuggestion? = null,
        ev: ExposureCompensation? = compensation,
        capabilities: CameraCapabilities? = null,
        proSettings: ProSettings = ProSettings(),
        steadiness: Steadiness = Steadiness.STEADY,
        now: Long = 1_100L,
        manualAllowed: Boolean = true
    ) = LivePhotographyAdvisor.advise(
        mode, operatingMode, SceneReading(scene, sampledAt, semanticLabel), preview,
        exposure, ev, capabilities, proSettings, steadiness, now, manualAllowed
    )

    @Test fun staleSceneAndPreviewCannotProduceAdvice() {
        assertNull(advise(sampledAt = 100L, preview = PreviewSettings(4_000_000L, 200, 100L), now = 1_000L))
        assertNull(advise(preview = null, sampledAt = 100L, now = 1_000L))
    }

    @Test fun expiredSceneCannotReuseAStoredExposureSuggestion() {
        val advice = advise(
            scene = dark,
            sampledAt = 100L,
            preview = PreviewSettings(4_000_000L, 200, 1_000L),
            exposure = ExposureSuggestion.DARK,
            now = 1_100L
        )
        assertNull(advice)
    }

    @Test fun stableDarkPreviewProducesOneSmallGuidedExposureStep() {
        val advice = advise(scene = dark, exposure = ExposureSuggestion.DARK)
        assertEquals("Lift the preview carefully", advice?.title)
        assertEquals(2, advice?.exposureCompensationTarget)
        assertEquals("+0.7 EV", advice?.recommendedSettings)
        assertNull(advice?.manualExposureTarget)
    }

    @Test fun repeatedPreviewMotionTakesPriorityOverDarkExposureBoost() {
        val moving = dark.copy(previewMotion = PreviewMotion(18f, .32f, consecutiveChanges = 3))
        val advice = advise(scene = moving, preview = PreviewSettings(100_000_000L, 200, 1_000L),
            exposure = ExposureSuggestion.DARK)
        assertEquals("Prioritize a safer shutter", advice?.title)
        assertNull(advice?.exposureCompensationTarget)
        assertTrue(advice?.explanation?.contains("cannot reliably tell which") == true)
        assertTrue(advice?.recommendedSettings?.contains("1/250") == true)
    }

    @Test fun proModeOffersCapabilityBoundedShutterAndIsoPair() {
        val moving = balanced.copy(previewMotion = PreviewMotion(18f, .32f, consecutiveChanges = 3))
        val advice = advise(
            operatingMode = CameraOperatingMode.PRO,
            scene = moving,
            preview = PreviewSettings(20_000_000L, 200, 1_000L),
            capabilities = CameraCapabilities(pro = ProCapabilities(exposure = range))
        )
        assertEquals("Prioritize a safer shutter", advice?.title)
        assertEquals(ManualExposure(1000, 4_000_000L), advice?.manualExposureTarget)
        assertEquals("1/250 s · ISO 1000", advice?.recommendedSettings)
    }

    @Test fun unsupportedProManualExposureFallsBackToAdviceNotAnInventedSetting() {
        val moving = balanced.copy(previewMotion = PreviewMotion(18f, .32f, consecutiveChanges = 3))
        val advice = advise(
            operatingMode = CameraOperatingMode.PRO,
            scene = moving,
            preview = PreviewSettings(20_000_000L, 200, 1_000L),
            capabilities = CameraCapabilities(pro = ProCapabilities(exposure = null))
        )
        assertNotNull(advice)
        assertNull(advice?.manualExposureTarget)
        assertTrue(advice?.recommendedSettings?.contains("1/250") == true)
    }

    @Test fun existingProExposureIsNeverReplacedByAutomaticAdvice() {
        val manual = ManualExposure(400, 8_000_000L)
        val advice = advise(
            operatingMode = CameraOperatingMode.PRO,
            preview = PreviewSettings(8_000_000L, 400, 1_000L),
            exposure = ExposureSuggestion.BRIGHT,
            proSettings = ProSettings(exposure = manual)
        )
        assertEquals("Manual exposure is active", advice?.title)
        assertNull(advice?.manualExposureTarget)
        assertNull(advice?.exposureCompensationTarget)
    }

    @Test fun highIsoWarnsOutsideNightButNightKeepsItsIntentionalLook() {
        val preview = PreviewSettings(2_000_000L, 3200, 1_000L)
        assertEquals("Watch high ISO noise",
            advise(preview = preview, mode = ShootingMode.STREET, exposure = null)?.title)
        assertNull(advise(preview = preview, mode = ShootingMode.NIGHT, exposure = null))
    }

    @Test fun stableSemanticSceneLabelProvidesContextualModeMatch() {
        val advice = advise(scene = balanced, semanticLabel = "food", preview = null, exposure = null)
        assertEquals("Scene match · Food", advice?.title)
        assertTrue(advice?.explanation?.contains("Food scene detected") == true)
    }

    @Test fun unsupportedExposureCompensationNeverProducesAnEvTarget() {
        val advice = advise(
            scene = dark,
            exposure = ExposureSuggestion.DARK,
            ev = ExposureCompensation(0, 0, 0, 1f / 3f)
        )
        assertNull(advice?.exposureCompensationTarget)
    }

    @Test fun slowNightShutterDoesNotGetAnOverconfidentFasterShutterPrescription() {
        val advice = advise(
            mode = ShootingMode.NIGHT,
            scene = dark,
            preview = PreviewSettings(250_000_000L, 800, 1_000L),
            exposure = ExposureSuggestion.NIGHT
        )
        assertEquals("Scene match · Night", advice?.title)
    }
}
