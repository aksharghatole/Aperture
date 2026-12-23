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
        // Tiny/partially transparent previews are too noisy for percentage-based advice.
        if (review.sampleCount < MinimumSamples) return emptyList()

        val highlights = review.nearWhitePercent
        val shadows = review.nearBlackPercent

        // Opposing exposure advice is unsafe when both ends of the preview are populated.
        if (highlights >= 10 && shadows >= 10) {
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
        if (highlights >= 10) {
            tips += PhotoCoachingTip(
                title = "Check important highlights",
                evidence = "$highlights% of sampled pixels are near white.",
                whyItMayMatter = "Bright areas may have little visible texture, although this preview estimate cannot tell whether source detail is clipped.",
                nextShot = "If highlight texture matters, try a slightly lower exposure (about 1/3 EV) for the next frame and compare. Keep the brighter version if it better fits your intent."
            )
        }
        if (shadows >= 10 && tips.size < 2) {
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
}
