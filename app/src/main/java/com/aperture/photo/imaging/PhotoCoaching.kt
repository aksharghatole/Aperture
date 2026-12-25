package com.aperture.photo.imaging

/** Optional next-shot guidance derived only from bounded rendered-preview measurements. */
internal data class PhotoCoachingTip(
    val title: String,
    val evidence: String,
    val whyItMayMatter: String,
    val nextShot: String
)

internal object PhotoCoaching {
    fun suggestions(review: PhotoReview): List<PhotoCoachingTip> {
        // Keep this boundary defensive: reviews may be restored, constructed by tests,
        // or supplied by a future analysis path. Never turn malformed evidence into advice.
        if (review.sampleCount < MinimumSamples ||
            review.nearWhitePercent !in 0..100 ||
            review.nearBlackPercent !in 0..100) return emptyList()

        val highlights = review.nearWhitePercent
        val shadows = review.nearBlackPercent

        // Opposing exposure advice is unsafe when both ends of the preview are populated.
        if (highlights >= ThresholdPercent && shadows >= ThresholdPercent) {
            return listOf(
                PhotoCoachingTip(
                    title = "Compare the lighting before changing exposure",
                    evidence = "$highlights% of sampled pixels are near white and $shadows% are near black.",
                    whyItMayMatter = "The scene may contain a wide brightness range; a global exposure change could simply trade highlight detail for shadow detail.",
                    nextShot = "Keep the subject and framing the same, then try softer or more even light. Compare the result with the original."
                )
            )
        }

        val tips = mutableListOf<PhotoCoachingTip>()
        if (highlights >= ThresholdPercent) {
            tips += PhotoCoachingTip(
                title = "Check important highlights",
                evidence = "$highlights% of sampled pixels are near white.",
                whyItMayMatter = "Bright areas may have little visible texture, although this preview estimate cannot tell whether source detail is clipped.",
                nextShot = "If highlight texture matters, try a slightly lower exposure (about 1/3 EV) for the next frame and compare. Keep the brighter version if it better fits your intent."
            )
        }
        if (shadows >= ThresholdPercent && tips.size < 2) {
            tips += PhotoCoachingTip(
                title = "Check important shadows",
                evidence = "$shadows% of sampled pixels are near black.",
                whyItMayMatter = "Dark areas may hide visible texture; this estimate cannot tell whether detail exists in the original capture.",
                nextShot = "If shadow detail matters, try a slightly higher exposure (about 1/3 EV) or add light to the subject. Keep the darker version if the silhouette is intentional."
            )
        }
        return tips.take(2)
    }

    private const val MinimumSamples = 1_024
    private const val ThresholdPercent = 10
}
