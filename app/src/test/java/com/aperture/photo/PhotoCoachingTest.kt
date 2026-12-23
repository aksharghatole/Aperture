package com.aperture.photo

import com.aperture.photo.imaging.PhotoCoaching
import com.aperture.photo.imaging.PhotoReview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoCoachingTest {
    private fun review(nearBlack: Int = 0, nearWhite: Int = 0, sampleCount: Int = 4096) = PhotoReview(
        sampleCount = sampleCount,
        meanLuma = 128,
        nearBlackPercent = nearBlack,
        nearWhitePercent = nearWhite,
        channelClippingPercent = 0,
        tonalSpan = 180,
        detailPercent = 20,
        findings = emptyList()
    )

    @Test fun withholdsAdviceWhenThePreviewHasTooFewOpaqueSamples() {
        assertTrue(PhotoCoaching.suggestions(review(nearWhite = 40, sampleCount = 1023)).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(nearBlack = 40, nearWhite = 40, sampleCount = 0)).isEmpty())
    }

    @Test fun acceptsAdviceAtTheMinimumSampleCount() {
        assertEquals(1, PhotoCoaching.suggestions(review(nearWhite = 18, sampleCount = 1024)).size)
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

    @Test fun doesNotInventAProblemForBalancedOrUnconventionalPhotos() {
        assertTrue(PhotoCoaching.suggestions(review()).isEmpty())
        assertTrue(PhotoCoaching.suggestions(review(nearBlack = 9, nearWhite = 9)).isEmpty())
    }
}
