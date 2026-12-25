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
        if (review.sampleCount < MinimumSamples || review.nearWhitePercent !in 0..100 ||
            review.nearBlackPercent !in 0..100 || review.tonalSpan !in 0..255) return emptyList()
        val highlights = review.nearWhitePercent
        val shadows = review.nearBlackPercent
        if (highlights >= ThresholdPercent && shadows >= ThresholdPercent) {
            return listOf(PhotoCoachingTip(
                title = "Compare the lighting before changing exposure",
                evidence = "$highlights% of sampled pixels are near white and $shadows% are near black.",
                whyItMayMatter = "The scene may contain a wide brightness range; a global exposure change could simply trade highlight detail for shadow detail.",
                nextShot = "Keep the subject and framing the same, then try softer or more even light. Compare the result with the original."
            ))
        }
        val tips = mutableListOf<PhotoCoachingTip>()
        if (highlights >= ThresholdPercent) tips += PhotoCoachingTip(
            title = "Check important highlights",
            evidence = "$highlights% of sampled pixels are near white.",
            whyItMayMatter = "Bright areas may have little visible texture, although this preview estimate cannot tell whether source detail is clipped.",
            nextShot = "If highlight texture matters, try a slightly lower exposure (about 1/3 EV) for the next frame and compare. Keep the brighter version if it better fits your intent."
        )
        if (shadows >= ThresholdPercent && tips.size < MaximumSuggestions) tips += PhotoCoachingTip(
            title = "Check important shadows",
            evidence = "$shadows% of sampled pixels are near black.",
            whyItMayMatter = "Dark areas may hide visible texture; this estimate cannot tell whether detail exists in the original capture.",
            nextShot = "If shadow detail matters, try a slightly higher exposure (about 1/3 EV) or add light to the subject. Keep the darker version if the silhouette is intentional."
        )
        // A narrow sampled span can be intentional (mist, soft light, or a restrained palette).
        if (review.tonalSpan <= NarrowTonalSpan && tips.size < MaximumSuggestions) tips += PhotoCoachingTip(
            title = "Compare the scene's tonal contrast",
            evidence = "The sampled 5th–95th percentile luminance span is ${review.tonalSpan} / 255.",
            whyItMayMatter = "A narrow range can make tones look similar, but preview samples cannot distinguish a flat-looking result from intentional mist, soft light or a restrained palette.",
            nextShot = "If you want more separation, try changing the direction of light or moving the subject away from a similarly toned background. Keep the softer result if it suits the scene."
        )
        return tips.take(MaximumSuggestions)
    }
    private const val MinimumSamples = 1_024
    private const val ThresholdPercent = 10
    private const val NarrowTonalSpan = 45
    private const val MaximumSuggestions = 2
}
