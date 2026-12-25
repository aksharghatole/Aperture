package com.aperture.photo

import com.aperture.photo.imaging.PhotoCoaching
import com.aperture.photo.imaging.PhotoReview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCoachingTest {
    private fun review(sampleCount: Int = 4096, nearBlack: Int = 0, nearWhite: Int = 0, tonalSpan: Int = 180) = PhotoReview(
        sampleCount = sampleCount, meanLuma = 128, nearBlackPercent = nearBlack,
        nearWhitePercent = nearWhite, channelClippingPercent = 0, tonalSpan = tonalSpan,
        detailPercent = 20, findings = emptyList()
    )

    @Test fun withholdsAdviceWhenThePreviewHasTooFewOpaqueSamples() {
        assertTrue(PhotoCoaching.suggestions(review(sampleCount = 1023, nearWhite = 40)).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(sampleCount = 0, nearBlack = 40, nearWhite = 40)).isEmpty())
    }

    @Test fun acceptsAdviceAtTheMinimumSampleCount() {
        assertEquals(1, PhotoCoaching.suggestions(review(sampleCount = 1024, nearWhite = 18)).size)
    }

    @Test fun givesOptionalHighlightAdviceOnlyWhenThresholdIsMet() {
        assertTrue(PhotoCoaching.suggestions(review(nearWhite = 9)).isEmpty())
        val tip = PhotoCoaching.suggestions(review(nearWhite = 18)).single()
        assertTrue(tip.evidence.contains("18%"))
        assertTrue(tip.nextShot.contains("1/3 EV"))
        assertTrue(tip.whyItMayMatter.contains("cannot tell"))
    }

    @Test fun givesOptionalShadowAdviceAndPreservesIntentionalSilhouettes() {
        val tip = PhotoCoaching.suggestions(review(nearBlack = 20)).single()
        assertTrue(tip.title.contains("shadows", ignoreCase = true))
        assertTrue(tip.nextShot.contains("silhouette is intentional"))
    }

    @Test fun avoidsConflictingExposureAdviceWhenBothEndsAreDarkAndBright() {
        val tips = PhotoCoaching.suggestions(review(nearBlack = 15, nearWhite = 12))
        assertEquals(1, tips.size)
        assertTrue(tips.single().nextShot.contains("softer or more even light"))
        assertTrue(tips.none { it.nextShot.contains("1/3 EV") })
    }

    @Test fun offersCautiousTonalContrastAdviceAtTheNarrowSpanThreshold() {
        assertTrue(PhotoCoaching.suggestions(review(tonalSpan = 46)).isEmpty())
        val tip = PhotoCoaching.suggestions(review(tonalSpan = 45)).single()
        assertTrue(tip.evidence.contains("45 / 255"))
        assertTrue(tip.nextShot.contains("direction of light"))
        assertTrue(tip.whyItMayMatter.contains("intentional mist"))
    }

    @Test fun prioritizesExposureAdviceAndCapsSuggestionsAtTwo() {
        val conflicting = PhotoCoaching.suggestions(review(nearWhite = 20, nearBlack = 20, tonalSpan = 20))
        assertEquals(1, conflicting.size)
        assertTrue(conflicting.single().title.contains("Compare the lighting"))
        val two = PhotoCoaching.suggestions(review(nearWhite = 20, tonalSpan = 20))
        assertEquals(2, two.size)
        assertTrue(two.first().title.contains("highlights"))
    }

    @Test fun doesNotInventAProblemForBalancedOrUnconventionalPhotos() {
        assertTrue(PhotoCoaching.suggestions(review()).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(nearBlack = 9, nearWhite = 9)).isEmpty())
    }

    @Test fun malformedOrInsufficientMeasurementsNeverProduceAdvice() {
        assertTrue(PhotoCoaching.suggestions(review(sampleCount = 63, nearWhite = 90)).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(nearWhite = -1)).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(nearBlack = 101)).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(tonalSpan = -1)).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(tonalSpan = 256)).isEmpty())
    }
}
