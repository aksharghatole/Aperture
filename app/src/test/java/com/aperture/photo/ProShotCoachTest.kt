package com.aperture.photo

import com.aperture.photo.camera.ExposureCompensation
import com.aperture.photo.camera.ExposureStability
import com.aperture.photo.camera.ExposureSuggestion
import com.aperture.photo.camera.ManualExposure
import com.aperture.photo.camera.ManualExposureRange
import com.aperture.photo.camera.PreviewSettings
import com.aperture.photo.camera.ProAdjustmentIntent
import com.aperture.photo.camera.ProShotAdjustment
import com.aperture.photo.camera.ProShotCoach
import com.aperture.photo.camera.Composition
import com.aperture.photo.camera.SceneReading
import com.aperture.photo.camera.ShootingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProShotCoachTest {
    private val range = ManualExposureRange(100..1600, 125_000L..1_000_000_000L)
    private val compensation = ExposureCompensation(0, -6, 6, 1f / 3)
    private val mode = ShootingMode.STREET

    @Test fun waitsForThreeDistinctFramesWithTheSameHighlightEvidence() {
        val scene = Composition.measure(IntArray(100) { if (it < 6) 249 else 120 }, 10, 10)
        val tracker = ExposureStability(ProShotCoach::classify)
        val first = SceneReading(scene, 1000)
        assertNull(tracker.update(first, 1000, mode))
        assertNull(tracker.update(first, 1100, mode))
        assertNull(tracker.update(SceneReading(scene, 1200), 1200, mode))
        assertEquals(ExposureSuggestion.BRIGHT, tracker.update(SceneReading(scene, 1400), 1400, mode))
        assertNull(tracker.update(SceneReading(scene, 1400), 2200, mode))
        assertNull(tracker.update(SceneReading(scene, 2200), 2200, mode))
    }

    @Test fun distinguishesMixedLightAndNightFromAnUnderexposedLookingPreview() {
        val mixed = Composition.measure(IntArray(100) { if (it < 6) 5 else if (it < 12) 249 else 110 }, 10, 10)
        val dark = Composition.measure(IntArray(100) { if (it < 6) 5 else 48 }, 10, 10)
        assertEquals(ExposureSuggestion.MIXED, ProShotCoach.classify(mixed, mode))
        assertEquals(ExposureSuggestion.DARK, ProShotCoach.classify(dark, mode))
        assertEquals(ExposureSuggestion.NIGHT, ProShotCoach.classify(dark, ShootingMode.NIGHT))
        assertNull(ProShotCoach.classify(dark.copy(exposureDiagnostics = null), mode))
        val advice = ProShotCoach.advise(mode, ExposureSuggestion.MIXED, PreviewSettings(20_000_000, 200, 1000),
            true, false, range, compensation, 1100)
        assertNotNull(advice.lightHint)
        assertNotNull(advice.motionHint)
        assertNull(advice.adjustment)
    }

    @Test fun adjustsAutomaticExposureByASmallStepWithinTheLensRange() {
        val highlights = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, null,
            false, false, null, compensation, 1100)
        assertEquals(ProShotAdjustment.Compensation(ProAdjustmentIntent.HIGHLIGHTS, -1, -1f / 3), highlights.adjustment)
        val atMinimum = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, null,
            false, false, null, compensation.copy(index = -6), 1100)
        val coarseStep = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, null,
            false, false, null, compensation.copy(stepEv = 1f), 1100)
        assertNull(atMinimum.adjustment)
        assertNull(coarseStep.adjustment)
    }

    @Test fun doesNotSwitchToManualWhenAutomaticCompensationIsExhausted() {
        val preview = PreviewSettings(8_000_000, 400, 1000)
        val advice = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, preview,
            false, false, range, compensation.copy(index = -6), 1100)
        assertNotNull(advice.lightHint)
        assertNull(advice.adjustment)
    }

    @Test fun rejectsInvalidCompensationSteps() {
        for (step in listOf(0f, -0.1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val advice = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, null,
                false, false, null, compensation.copy(stepEv = step), 1100)
            assertNull(advice.adjustment)
        }
    }

    @Test fun liftsShadowsWithIsoWithoutLengtheningTheShutter() {
        val preview = PreviewSettings(8_000_000, 400, 1000)
        val advice = ProShotCoach.advise(mode, ExposureSuggestion.DARK, preview,
            false, true, range, compensation, 1100)
        assertEquals(ProShotAdjustment.Manual(ProAdjustmentIntent.SHADOWS, ManualExposure(504, 8_000_000)), advice.adjustment)
        val atIsoLimit = ProShotCoach.advise(mode, ExposureSuggestion.DARK, preview.copy(iso = 1600),
            false, true, range, compensation, 1100)
        assertNull(atIsoLimit.adjustment)
    }

    @Test fun shortensShutterForHighlightsWhenAlreadyAtTheMinimumIso() {
        val advice = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, PreviewSettings(8_000_000, 100, 1000),
            false, true, range, compensation, 1100)
        val adjustment = advice.adjustment as ProShotAdjustment.Manual
        assertEquals(ProAdjustmentIntent.HIGHLIGHTS, adjustment.intent)
        assertEquals(100, adjustment.exposure.iso)
        assertTrue(adjustment.exposure.shutterNanos < 8_000_000)
        assertTrue(range.supports(adjustment.exposure))
    }

    @Test fun preservesNightExposureWithoutMeasuredMovement() {
        val preview = PreviewSettings(200_000_000, 100, 1000)
        for (light in listOf(null, ExposureSuggestion.BALANCED, ExposureSuggestion.NIGHT)) {
            val advice = ProShotCoach.advise(ShootingMode.NIGHT, light, preview,
                false, false, range, compensation, 1100)
            assertNull(advice.adjustment)
            assertNull(advice.motionHint)
        }
    }

    @Test fun warnsAboutHighIsoOnlyWithFreshMetadata() {
        val preview = PreviewSettings(8_000_000, 1600, 1000)
        fun advice(p: PreviewSettings?, now: Long) = ProShotCoach.advise(
            mode, ExposureSuggestion.BALANCED, p, false, false, range, compensation, now)
        assertNotNull(advice(preview, 1100).noiseHint)
        assertNull(advice(preview.copy(iso = 800), 1100).noiseHint)
        assertNull(advice(preview, 2000).noiseHint)
        assertNull(advice(null, 1100).noiseHint)
    }

    @Test fun recommendsFasterShutterForBalancedPreviewOnlyWithMotion() {
        val preview = PreviewSettings(20_000_000, 200, 1000)
        for (light in listOf(null, ExposureSuggestion.BALANCED)) {
            val steady = ProShotCoach.advise(mode, light, preview,
                false, false, range, compensation, 1100)
            val moving = ProShotCoach.advise(mode, light, preview,
                true, false, range, compensation, 1100)
            assertNull(steady.adjustment)
            assertNotNull(moving.motionHint)
            assertEquals(ProShotAdjustment.Manual(ProAdjustmentIntent.FASTER,
                ManualExposure(1000, 4_000_000)), moving.adjustment)
        }
    }

    @Test fun usesFreshShutterMetadataForMotionAndOnlyOffersSupportedPairs() {
        val preview = PreviewSettings(20_000_000, 200, 1000)
        val moving = ProShotCoach.advise(mode, ExposureSuggestion.DARK, preview,
            true, false, range, compensation, 1100)
        assertNotNull(moving.motionHint)
        assertEquals(ProShotAdjustment.Manual(ProAdjustmentIntent.FASTER, ManualExposure(1000, 4_000_000)), moving.adjustment)
        val unsupported = ProShotCoach.advise(mode, ExposureSuggestion.DARK, preview,
            true, false, range.copy(iso = 100..800), compensation, 1100)
        assertNotNull(unsupported.motionHint)
        assertNull(unsupported.adjustment)
        val old = ProShotCoach.advise(mode, ExposureSuggestion.BRIGHT, preview,
            true, true, range, compensation, 2000)
        assertNull(old.motionHint)
        assertNull(old.adjustment)
    }
}
