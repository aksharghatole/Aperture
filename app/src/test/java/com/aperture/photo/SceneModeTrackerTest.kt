package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SceneModeTrackerTest {
    private val dim = Scene(40, .8f, .03f, null)
    private val face = dim.copy(portraitEyes = FocusRegion(.4f, .3f), portraitConfidence = .8f)
    private val mixed = dim.copy(highlightFraction = .25f)
    private val normal = Scene(125, .15f, .05f, null)

    @Test fun onlySuggestsSupportedEvidenceAndPrioritizesFaces() {
        assertEquals(SceneModeSuggestion.PEOPLE, SceneModePolicy.classify(face))
        assertEquals(SceneModeSuggestion.DIM, SceneModePolicy.classify(dim))
        assertNull(SceneModePolicy.classify(mixed))
        assertNull(SceneModePolicy.classify(normal))
        assertNull(SceneModePolicy.classify(normal.copy(focus = FocusRegion(.5f,.5f))))
    }

    @Test fun portraitSuggestionRequiresTheNativeDetectorConfidence() {
        val portrait = normal.copy(portraitEyes = FocusRegion(.4f, .3f))
        assertNull(SceneModePolicy.classify(portrait))
        assertNull(SceneModePolicy.classify(portrait.copy(portraitConfidence = .64f)))
        assertNull(SceneModePolicy.classify(portrait.copy(portraitConfidence = Float.NaN)))
        assertNull(SceneModePolicy.classify(portrait.copy(portraitConfidence = Float.POSITIVE_INFINITY)))
        assertEquals(SceneModeSuggestion.PEOPLE,
            SceneModePolicy.classify(portrait.copy(portraitConfidence = .65f)))

        val group = normal.copy(portraitEyes = null,
            portraitGroup = PortraitGroup(.2f, .2f, .8f, .8f, FocusRegion(.5f, .4f)),
            portraitConfidence = .74f)
        assertNull(SceneModePolicy.classify(group))
        assertEquals(SceneModeSuggestion.PEOPLE,
            SceneModePolicy.classify(group.copy(portraitConfidence = .75f)))
    }

    @Test fun requiresFreshDistinctConsistentSamples() {
        val t = SceneModeTracker()
        fun sample(s: Scene, at: Long, now: Long = at) = t.update(SceneReading(s, at), now)
        assertNull(sample(dim, 1000))
        assertNull(sample(dim, 1000, 1100))
        assertNull(sample(dim, 1350))
        assertEquals(SceneModeSuggestion.DIM, sample(dim, 1700))
        assertNull(sample(dim, 1700, 2500))
        assertNull(sample(dim, 2600))
        assertNull(sample(face, 2950))
        assertNull(sample(face, 3300))
        assertEquals(SceneModeSuggestion.PEOPLE, sample(face, 3650))
        assertNull(sample(normal, 4000))
        assertNull(sample(face, 4350))
        assertNull(sample(face, 5200))
    }

    @Test fun clearsOnInvalidAndOutOfOrderReadings() {
        val t = SceneModeTracker()
        assertNull(t.update(SceneReading(face, 100), 100))
        assertNull(t.update(SceneReading(face, 450), 450))
        assertNull(t.update(SceneReading(face, 200), 500))
        assertNull(t.update(null, 550))
        assertNull(t.update(SceneReading(face, 700), 600))
        t.clear()
        assertNull(t.update(SceneReading(face, 800), 800))
    }

    @Test fun automaticChoiceRequiresFourFreshFramesAndFavorsPortraitOverDarkness() {
        val t = SceneModeTracker()
        for (at in listOf(1_000L, 1_350L, 1_700L)) {
            assertNull(t.automaticMode(SceneReading(face, at), at))
        }
        assertNull(t.automaticMode(SceneReading(face, 1_700), 1_900))
        assertEquals(ShootingMode.PORTRAIT, t.automaticMode(SceneReading(face, 2_050), 2_050))
        for (at in listOf(2_400L, 2_750L, 3_100L)) {
            assertNull(t.automaticMode(SceneReading(dim, at), at))
        }
        assertEquals(ShootingMode.NIGHT, t.automaticMode(SceneReading(dim, 3_450), 3_450))
    }

    @Test fun automaticChoiceFallsBackGraduallyAndTreatsAnObstructedPreviewAsGeneral() {
        val t = SceneModeTracker()
        val darkWithoutFaces = dim.copy(brightness = 3)
        val uncertain = normal.copy(portraitEyes = FocusRegion(.4f, .3f), portraitConfidence = .2f)
        for ((index, sample) in listOf(darkWithoutFaces, normal, mixed, uncertain).withIndex()) {
            val at = 1_000L + 350 * index
            assertNull(t.automaticMode(SceneReading(sample, at), at))
        }
        assertEquals(ShootingMode.STREET, t.automaticMode(SceneReading(darkWithoutFaces, 2_400), 2_400))
    }

    @Test fun expiredOrConflictingEvidenceCannotSwitchAutomaticMode() {
        val t = SceneModeTracker()
        for ((index, sample) in listOf(face, face, dim, face, face, face).withIndex()) {
            val at = 1_000L + 350 * index
            assertNull(t.automaticMode(SceneReading(sample, at), at))
        }
        assertNull(t.automaticMode(SceneReading(face, 2_750), 3_550))
        assertNull(t.automaticMode(SceneReading(face, 3_900), 3_900))
        t.clear()
        assertNull(t.automaticMode(SceneReading(dim, 4_250), 4_250))
    }
    @Test fun nearBlackFramesDoNotTriggerNightCoachingOrAutomaticFraming() {
        val obstructed = dim.copy(brightness = 3)
        assertNull(SceneModePolicy.classify(obstructed))
        assertNull(SceneModePolicy.classify(dim.copy(brightness = 7)))
        assertEquals(SceneModeSuggestion.DIM, SceneModePolicy.classify(dim.copy(brightness = 8)))
        val guided = SceneModeTracker()
        val automatic = SceneModeTracker()
        repeat(5) { index ->
            val at = 1000L + index * 350L
            val reading = SceneReading(obstructed, at)
            assertNull(guided.update(reading, at))
            assertEquals(if (index == 4) ShootingMode.STREET else null,
                automatic.automaticMode(reading, at))
        }
    }

    @Test fun nearDuplicateFramesCannotSatisfySceneStability() {
        val tracker = SceneModeTracker()
        for (at in listOf(1_000L, 1_050L, 1_100L, 1_150L, 1_200L)) {
            assertNull(tracker.automaticMode(SceneReading(face, at), at))
        }
        assertNull(tracker.automaticMode(SceneReading(face, 1_350L), 1_350L))
        // Four genuinely spaced samples (1,000, 1,150, 1,350, 1,500) qualify.
        assertEquals(ShootingMode.PORTRAIT,
            tracker.automaticMode(SceneReading(face, 1_500L), 1_500L))
        assertEquals(ShootingMode.PORTRAIT,
            tracker.automaticMode(SceneReading(face, 1_700L), 1_700L))
    }

    @Test fun outOfOrderFramesAreDiscardedInsteadOfSeedingNewEvidence() {
        val tracker = SceneModeTracker()
        assertNull(tracker.update(SceneReading(face, 1_000), 1_000))
        assertNull(tracker.update(SceneReading(face, 1_350), 1_350))
        assertNull(tracker.update(SceneReading(face, 1_200), 1_400))
        assertNull(tracker.update(SceneReading(face, 1_550), 1_550))
        assertNull(tracker.update(SceneReading(face, 1_900), 1_900))
        assertEquals(SceneModeSuggestion.PEOPLE,
            tracker.update(SceneReading(face, 2_250), 2_250))
    }

    @Test fun stableSemanticLabelsCanDriveSceneSpecificModes() {
        assertEquals(SceneModeSuggestion.LANDSCAPE, SceneModePolicy.classify(normal, "landscape"))
        assertEquals(SceneModeSuggestion.ARCHITECTURE, SceneModePolicy.classify(normal, "architecture"))
        assertEquals(SceneModeSuggestion.FOOD, SceneModePolicy.classify(normal, "food"))
        assertEquals(SceneModeSuggestion.STREET, SceneModePolicy.classify(normal, "street"))
        assertNull(SceneModePolicy.classify(normal, "pets"))
    }

    @Test fun semanticModeRequiresTheSameFreshReadingConsensusAsHeuristicModes() {
        val tracker = SceneModeTracker()
        for (at in listOf(1_000L, 1_350L, 1_700L)) {
            assertNull(tracker.update(SceneReading(normal, at, "landscape"), at))
        }
        assertEquals(SceneModeSuggestion.LANDSCAPE,
            tracker.update(SceneReading(normal, 2_050L, "landscape"), 2_050L))
        assertNull(tracker.update(SceneReading(normal, 2_400L, null), 2_400L))
    }
}
