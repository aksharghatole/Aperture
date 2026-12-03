package com.aperture.photo

import com.aperture.photo.camera.*
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.Recipe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreativeIntentionTest {
    @Test fun everyIntentionStaysWithinReportedCapabilitiesAndHasAReversibleFilmRecipe() {
        val capabilityStates = listOf(true, false, null)
        for (intention in CreativeIntention.entries) {
            for (exposureSupported in capabilityStates) {
                for (tapFocusSupported in capabilityStates) {
                    val decision = CreativeIntentionPolicy.resolve(
                        intention,
                        selectedFilm = Film.SILVER,
                        capabilities = IntentionCameraCapabilities(exposureSupported, tapFocusSupported),
                        hasConfidentSceneEvidence = false
                    )
                    val expectedFilm = intention.defaultFilm ?: Film.SILVER
                    assertEquals(Recipe(film = expectedFilm, vignette = expectedFilm.vignette), decision.recipe)
                    val expectedExposureAdvice = when (intention) {
                        CreativeIntention.NATURAL, CreativeIntention.CINEMATIC, CreativeIntention.ANALOG ->
                            exposureSupported == true
                        else -> false
                    }
                    assertEquals("$intention / $exposureSupported", expectedExposureAdvice,
                        decision.exposureCompensationAdviceAllowed)
                    if (intention.requiresEvidence) assertNull(decision.suggestedMode)
                }
            }
        }
    }

    @Test fun portraitAndNightOnlyActivateTheirModeAfterConfidentEvidence() {
        val caps = IntentionCameraCapabilities(exposureCompensationSupported = true, tapFocusSupported = true)
        val portrait = CreativeIntentionPolicy.resolve(
            CreativeIntention.PORTRAIT, Film.CLEAN, caps, hasConfidentSceneEvidence = true)
        val night = CreativeIntentionPolicy.resolve(
            CreativeIntention.NIGHT, Film.CLEAN, caps, hasConfidentSceneEvidence = true)

        assertEquals(ShootingMode.PORTRAIT, portrait.suggestedMode)
        assertTrue(portrait.exposureCompensationAdviceAllowed)
        assertEquals(ShootingMode.NIGHT, night.suggestedMode)
        assertFalse(night.exposureCompensationAdviceAllowed)
    }

    @Test fun actionNeverClaimsFastShutterAndDetailUsesOnlyTapFocusEvidence() {
        val caps = IntentionCameraCapabilities(exposureCompensationSupported = true, tapFocusSupported = false)
        val action = CreativeIntentionPolicy.resolve(CreativeIntention.ACTION, Film.CLEAN, caps, false)
        val detail = CreativeIntentionPolicy.resolve(CreativeIntention.DETAIL, Film.CLEAN, caps, false)

        assertFalse(action.status.contains("faster shutter is applied"))
        assertTrue(action.status.contains("Shutter remains automatic"))
        assertFalse(action.exposureCompensationAdviceAllowed)
        assertTrue(detail.status.contains("tap focus is unavailable"))
        assertFalse(detail.exposureCompensationAdviceAllowed)
    }

    @Test fun nightEvidenceRequiresThreeDistinctFreshDimSamples() {
        val tracker = CreativeIntentionEvidenceTracker()
        val dark = Scene(42, .8f, .01f, null)
        fun sample(at: Long, now: Long = at) = tracker.update(
            CreativeIntention.NIGHT, SceneReading(dark, at), now)

        assertFalse(sample(1000))
        assertFalse(sample(1000, 1100))
        assertFalse(sample(1200))
        assertTrue(sample(1400))
        assertFalse(tracker.update(CreativeIntention.NIGHT, null, 1500))
        assertFalse(sample(1600))
        assertFalse(sample(2800))
    }

    @Test fun portraitEvidenceMustBeFreshAndStableBeforeActivatingPortraitPolicy() {
        val tracker = CreativeIntentionEvidenceTracker()
        val portrait = Scene(120, .1f, .05f, null, portraitEyes = FocusRegion(.5f, .35f))
        fun sample(at: Long, now: Long = at) = tracker.update(
            CreativeIntention.PORTRAIT, SceneReading(portrait, at), now)

        assertFalse(sample(1000))
        assertFalse(sample(1000, 1100))
        assertFalse(sample(1200))
        assertTrue(sample(1400))
        assertFalse(sample(2300))
    }
}
