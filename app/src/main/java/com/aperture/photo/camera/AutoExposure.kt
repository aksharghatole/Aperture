package com.aperture.photo.camera

import kotlin.math.ln
import kotlin.math.roundToInt

/** Conservative, one-shot exposure suggestion from a fresh, sampled preview frame. */
internal object AutoExposure {
    private const val TargetBrightness = 118f
    private const val MaxCorrectionEv = 1f
    private const val HighlightLimit = .12f

    fun targetIndex(scene: Scene?, current: ExposureCompensation?): Int? {
        if (scene == null || current == null || !current.supported) return null

        var correctionEv = (ln(TargetBrightness / scene.brightness.coerceAtLeast(1)) / ln(2f))
            .coerceIn(-MaxCorrectionEv, MaxCorrectionEv)
        if (scene.highlightFraction >= HighlightLimit && correctionEv > 0f) correctionEv = 0f

        return (correctionEv / current.stepEv).roundToInt().let(current::clamp)
    }
}
