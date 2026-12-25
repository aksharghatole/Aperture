package com.aperture.photo.camera

import kotlin.math.floor
import kotlin.math.roundToInt

internal enum class ExposureAssistMode(val title: String) {
    GUIDED("Guided"), AUTO("Auto"), MANUAL("Manual")
}

internal enum class ExposureSuggestion(val text: String) {
    DARK("Dark preview. Try a small exposure boost, or add light."),
    BRIGHT("Bright preview. Lower exposure to protect bright detail."),
    MIXED("Deep shadows and bright highlights. Try changing the lighting or angle."),
    NIGHT("Dark night scene. Hold steady or use a support; preserve the night mood."),
    BALANCED("No strong exposure warning in the sampled preview.")
}

internal object SmartExposure {
    fun classify(scene: Scene, mode: ShootingMode): ExposureSuggestion {
        // Reject invalid or nearly black evidence before recommending exposure changes.
        if (scene.brightness !in 8..255 ||
            scene.shadowFraction !in 0f..1f || scene.highlightFraction !in 0f..1f ||
            scene.shadowFraction + scene.highlightFraction > 1.0001f)
            return ExposureSuggestion.BALANCED
        // Preview luma is an estimate, not RAW clipping or an understanding of the subject.
        if (scene.shadowFraction >= .35f && scene.highlightFraction >= .18f)
            return ExposureSuggestion.MIXED
        if (scene.brightness >= 165 && scene.highlightFraction >= .28f)
            return ExposureSuggestion.BRIGHT
        if (scene.brightness <= 65 && scene.shadowFraction >= .55f)
            return if (mode == ShootingMode.NIGHT) ExposureSuggestion.NIGHT else ExposureSuggestion.DARK
        return ExposureSuggestion.BALANCED
    }

    /** Preserve native AE when a brightness boost could worsen motion blur. */
    fun classifyAutomatic(scene: Scene, mode: ShootingMode): ExposureSuggestion {
        val suggestion = classify(scene, mode)
        // Protect confidently detected single or group portraits from global darkening.
        val minimumPortraitConfidence = if (scene.portraitGroup != null)
            PortraitFraming.MinGroupConfidence else PortraitFraming.MinSingleConfidence
        val hasPortraitEvidence = scene.portraitEyes != null || scene.portraitGroup != null
        val backlitPortrait = mode == ShootingMode.PORTRAIT && hasPortraitEvidence &&
            scene.portraitConfidence?.let { it.isFinite() && it in minimumPortraitConfidence..1f } == true &&
            scene.subjectLight?.possibleBacklight == true
        if (backlitPortrait && suggestion == ExposureSuggestion.BRIGHT) return ExposureSuggestion.MIXED
        val moving = scene.previewMotion?.let { it.substantialChange && it.consecutiveChanges >= 3 } == true
        return if (moving && suggestion == ExposureSuggestion.DARK) ExposureSuggestion.BALANCED else suggestion
    }

    /** One small adjustment, bounded by lens capabilities and a one-EV safety envelope. */
    fun target(suggestion: ExposureSuggestion, exposure: ExposureCompensation?, automatic: Boolean = false): Int? {
        val e = exposure?.takeIf { it.supported && it.stepEv.isFinite() } ?: return null
        val sign = when (suggestion) {
            ExposureSuggestion.DARK -> 1
            ExposureSuggestion.BRIGHT -> -1
            else -> return null
        }
        val limit = floor(1f / e.stepEv).toInt()
        if (limit < 1 || e.index !in -limit..limit) return null
        val change = (.5f / e.stepEv).roundToInt().coerceIn(1, limit)
        // Automatic checks use a fixed offset from native exposure, so repeated shots cannot stack corrections.
        val origin = if (automatic) 0L else e.index.toLong()
        val desired = e.clamp((origin + sign.toLong() * change)
            .coerceIn(-limit.toLong(), limit.toLong()).toInt())
        if (automatic && desired.toLong() * sign <= 0L) return null
        val target = desired.toLong().coerceIn(e.index.toLong() - limit, e.index.toLong() + limit).toInt()
        return target.takeIf { it != e.index && it in -limit..limit }
    }
}

/** Require three distinct, consecutive fresh samples; invalid or stalled readings clear the evidence. */
internal class ExposureStability(
    private val classify: (Scene, ShootingMode) -> ExposureSuggestion? = SmartExposure::classify
) {
    private var previous: ExposureSuggestion? = null
    private var lastAt: Long? = null
    private var count = 0

    private companion object {
        // Frame analysis normally samples every 200–350 ms; ignore near-duplicates.
        const val MinimumSampleIntervalMillis = 150L
    }

    fun update(reading: SceneReading?, now: Long, mode: ShootingMode): ExposureSuggestion? {
        val sample = SceneReading.accept(reading, now)
        if (sample == null) {
            clear()
            return null
        }
        val prior = lastAt
        if (prior != null) {
            val elapsed = sample.sampledAtMillis - prior
            if (elapsed == 0L) return previous.takeIf { count >= 3 }
            if (elapsed < 0L) {
                clear()
                return null
            }
            if (elapsed < MinimumSampleIntervalMillis) return previous.takeIf { count >= 3 }
            if (elapsed >= SceneReading.MaxAgeMillis) clear()
        }
        val next = classify(sample.scene, mode)
        if (next == null) {
            clear()
            return null
        }
        count = if (next == previous) (count + 1).coerceAtMost(3) else 1
        previous = next
        lastAt = sample.sampledAtMillis
        return next.takeIf { count >= 3 }
    }

    fun clear() {
        previous = null
        lastAt = null
        count = 0
    }
}
