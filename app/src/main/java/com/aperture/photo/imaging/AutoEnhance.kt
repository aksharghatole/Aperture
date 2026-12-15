package com.aperture.photo.imaging

internal data class EnhancePlan(val exposure: Float = 0f, val contrast: Float = 0f,
    val shadows: Float = 0f, val highlights: Float = 0f, val warmth: Float = 0f,
    val tint: Float = 0f) {
    fun apply(base: Recipe, strength: Float): Recipe {
        val amount = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        if (amount == 0f) return base
        return base.copy(
            exposure = (base.exposure + exposure * amount).coerceIn(-2f, 2f),
            contrast = (base.contrast + contrast * amount).coerceIn(-.5f, .5f),
            shadows = (base.shadows + shadows * amount).coerceIn(-1f, 1f),
            highlights = (base.highlights + highlights * amount).coerceIn(-1f, 1f),
            warmth = (base.warmth + if (base.film == Film.CLEAN) warmth * amount else 0f).coerceIn(-1f, 1f),
            tint = (base.tint + if (base.film == Film.CLEAN) tint * amount else 0f).coerceIn(-1f, 1f)
        )
    }
}

/** Mild tonal suggestions, not a restoration of clipped data or an aesthetic score. */
internal object AutoEnhance {
    fun editCapturedPhoto(base: Recipe, review: PhotoReview?, captureIso: Int? = null): Recipe {
        val plan = propose(review, sourceReview = null)
        // ISO is a risk proxy, not a measurement of image noise.
        val liftScale = when {
            captureIso == null || captureIso <= 0 -> 1f
            captureIso >= 3200 -> .25f
            captureIso >= 1600 -> .5f
            else -> 1f
        }
        val preserveMood = review != null && review.tonalSpan >= 120 &&
            (review.meanLuma <= 75 || review.meanLuma >= 185)
        return plan.copy(
            exposure = if (preserveMood) 0f else if (plan.exposure > 0f) plan.exposure * liftScale else plan.exposure,
            shadows = plan.shadows * liftScale
        ).apply(base, strength = .75f)
    }

    fun propose(review: PhotoReview?, sourceReview: PhotoReview? = review): EnhancePlan {
        val r = review ?: return EnhancePlan()
        // An almost completely clipped frame has too little evidence for a useful correction.
        if (r.nearBlackPercent >= 90 || r.nearWhitePercent >= 90) return EnhancePlan()
        val exposure = when {
            r.meanLuma <= 75 && r.nearWhitePercent <= 2 && r.channelClippingPercent <= 5 && r.colorHighlightPercent < 5 -> .25f
            r.meanLuma >= 185 && r.nearBlackPercent <= 2 -> -.20f
            else -> 0f
        }
        val shadows = when {
            r.recoverableShadowPercent == null -> if (r.nearBlackPercent >= 8) .22f else 0f
            r.recoverableShadowPercent >= 15 -> .22f
            r.recoverableShadowPercent >= 5 -> .10f
            else -> 0f
        }
        val highlights = if (r.nearWhitePercent >= 8 || r.channelClippingPercent >= 20) -.18f else 0f
        val contrast = if (r.tonalSpan in 16..65 && r.meanLuma in 80..175 &&
            r.nearBlackPercent <= 2 && r.nearWhitePercent <= 2 && r.channelClippingPercent <= 5 && r.colorHighlightPercent < 5) .08f else 0f
        val warmth = sourceReview?.neutralWarmthCorrection ?: 0f
        val tint = sourceReview?.neutralTintCorrection ?: 0f
        return EnhancePlan(exposure, contrast, shadows, highlights, warmth, tint)
    }
}
