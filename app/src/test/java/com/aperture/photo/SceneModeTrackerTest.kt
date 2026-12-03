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
}
