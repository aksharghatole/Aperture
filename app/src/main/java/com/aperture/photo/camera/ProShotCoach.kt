package com.aperture.photo.camera

import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal enum class ProAdjustmentIntent(val title: String) {
    HIGHLIGHTS("Protect highlights"), SHADOWS("Lift dark preview"), FASTER("Try faster shutter")
}

internal sealed interface ProShotAdjustment {
    val intent: ProAdjustmentIntent

    data class Manual(override val intent: ProAdjustmentIntent, val exposure: ManualExposure) : ProShotAdjustment
    data class Compensation(override val intent: ProAdjustmentIntent, val index: Int, val ev: Float) : ProShotAdjustment
}

internal data class ProShotAdvice(
    val lightHint: String? = null,
    val motionHint: String? = null,
    val adjustment: ProShotAdjustment? = null,
    val noiseHint: String? = null
)

internal object ProShotCoach {
    private const val ThirdStopRatio = 1.2599210499

    fun classify(scene: Scene, mode: ShootingMode): ExposureSuggestion? {
        val light = scene.exposureDiagnostics ?: return null
        if (light.darkFraction !in 0f..1f || light.brightFraction !in 0f..1f) return null
        return when {
            light.brightWarning && light.darkWarning -> ExposureSuggestion.MIXED
            light.brightWarning -> ExposureSuggestion.BRIGHT
            light.darkWarning && scene.brightness <= 80 ->
                if (mode == ShootingMode.NIGHT) ExposureSuggestion.NIGHT else ExposureSuggestion.DARK
            else -> ExposureSuggestion.BALANCED
        }
    }

    fun advise(
        mode: ShootingMode, light: ExposureSuggestion?, preview: PreviewSettings?, recentMovement: Boolean,
        manualActive: Boolean, range: ManualExposureRange?, compensation: ExposureCompensation?, now: Long,
        sustainedPreviewMotion: Boolean = false,
        phoneSteady: Boolean = false
    ): ProShotAdvice {
        val fresh = preview?.takeIf { it.fresh(now) }
        val motionHint = if (recentMovement && SettingsCoach.isSlowForHandheld(mode, fresh?.exposureNanos)) {
            "Recent phone movement at this shutter speed. Brace the phone or try a faster shutter."
        } else if (sustainedPreviewMotion && SettingsCoach.isSlowForHandheld(mode, fresh?.exposureNanos)) {
            if (phoneSteady) "The preview is changing while the phone appears steady. If your subject is moving, try a faster shutter or wait for a still moment."
            else "The preview is changing at this shutter speed. Brace the phone; if your subject is moving too, try a faster shutter."
        } else null
        val metered = range?.let { SettingsCoach.previewExposure(fresh, it, now) }
        val faster = if (range != null && metered != null) {
            SettingsCoach.handheldExposure(mode, metered, range)?.let { ProShotAdjustment.Manual(ProAdjustmentIntent.FASTER, it) }
        } else null

        fun brightnessAdjustment(intent: ProAdjustmentIntent): ProShotAdjustment? {
            val sign = if (intent == ProAdjustmentIntent.HIGHLIGHTS) -1 else 1
            if (!manualActive) return adjustmentIndex(compensation, intent, sign)
            if (range == null || metered == null) return null
            val ratio = if (sign < 0) 1.0 / ThirdStopRatio else ThirdStopRatio
            val iso = (metered.iso * ratio).roundToInt().coerceIn(range.iso)
            // Keep the shutter for a brightness change if ISO has room. Avoid lengthening a handheld exposure.
            val time = if (iso == metered.iso && sign < 0) {
                (metered.shutterNanos * ratio).roundToLong().coerceIn(range.shutterNanos)
            } else metered.shutterNanos
            val target = ManualExposure(iso, time)
            return target.takeUnless { it == metered }?.let { ProShotAdjustment.Manual(intent, it) }
        }

        val noiseHint = fresh?.iso?.takeIf { it >= 1600 }?.let {
            "High ISO ($it) may increase image noise. Add light or use a slower shutter for a still subject if the phone is steady."
        }
        return when (light) {
            ExposureSuggestion.MIXED -> ProShotAdvice(
                "The preview has deep shadows and bright highlights. Try adding light to your subject or changing the angle.",
                motionHint)
            ExposureSuggestion.BRIGHT -> ProShotAdvice(
                "Bright areas are near white in the preview. Lower exposure if those details matter.",
                motionHint, brightnessAdjustment(ProAdjustmentIntent.HIGHLIGHTS))
            ExposureSuggestion.DARK -> ProShotAdvice(
                "The preview is dark. Add light or raise exposure if the subject needs more detail.",
                motionHint, if (motionHint != null) faster else brightnessAdjustment(ProAdjustmentIntent.SHADOWS))
            ExposureSuggestion.NIGHT -> ProShotAdvice(
                "The preview is dark in Night mode. Use support for longer exposures of still subjects.",
                motionHint, faster.takeIf { motionHint != null })
            else -> ProShotAdvice(motionHint = motionHint,
                adjustment = faster.takeIf { motionHint != null })
        }.copy(noiseHint = noiseHint)
    }

    private fun adjustmentIndex(
        compensation: ExposureCompensation?, intent: ProAdjustmentIntent, sign: Int
    ): ProShotAdjustment.Compensation? {
        val current = compensation?.takeIf { it.supported && it.stepEv.isFinite() && it.stepEv > 0f && it.stepEv <= .5f &&
            it.index in it.minIndex..it.maxIndex } ?: return null
        val step = ((1f / 3f) / current.stepEv).roundToInt().coerceAtLeast(1)
        val target = (current.index.toLong() + sign.toLong() * step)
            .coerceIn(current.minIndex.toLong(), current.maxIndex.toLong()).toInt()
        return if (target == current.index) null else ProShotAdjustment.Compensation(intent, target, target * current.stepEv)
    }
}
