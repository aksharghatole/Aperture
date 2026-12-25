package com.aperture.photo.camera

import kotlin.math.roundToInt

/** Read-only values from a repeating preview capture result, not the final JPEG. */
internal data class PreviewSettings(
    val exposureNanos: Long?, val iso: Int?, val sampledAtMillis: Long, val focusDiopters: Float? = null
) {
    fun fresh(now: Long): Boolean = now >= sampledAtMillis && now - sampledAtMillis < 1_000L
    fun shutterLabel(): String? {
        val ns = exposureNanos?.takeIf { it > 0 } ?: return null
        return shutterLabel(ns)
    }
}

internal fun shutterLabel(nanos: Long): String {
    val seconds = nanos / 1_000_000_000.0
    return if (seconds >= .5) String.format(java.util.Locale.getDefault(), "%.2f s", seconds)
        else "1/${(1.0 / seconds).roundToInt().coerceAtLeast(1)} s"
}

internal data class SettingsAdvice(val shutterTarget: String, val isoTip: String, val observation: String?)

internal object SettingsCoach {
    private fun handheldDenominator(mode: ShootingMode): Int = when (mode) {
        ShootingMode.STREET -> 250
        ShootingMode.PORTRAIT, ShootingMode.MACRO -> 125
        ShootingMode.FOOD, ShootingMode.ARCHITECTURE, ShootingMode.LANDSCAPE -> 60
        ShootingMode.NIGHT -> 30
    }

    fun previewExposure(sample: PreviewSettings?, range: ManualExposureRange, now: Long): ManualExposure? {
        val fresh = sample?.takeIf { it.fresh(now) } ?: return null
        val iso = fresh.iso ?: return null
        val time = fresh.exposureNanos ?: return null
        return ManualExposure(iso, time).takeIf(range::supports)
    }

    fun handheldExposure(mode: ShootingMode, current: ManualExposure, range: ManualExposureRange): ManualExposure? {
        val target = 1_000_000_000L / handheldDenominator(mode)
        if (current.shutterNanos <= target || target !in range.shutterNanos) return null
        // Keep the exposure product close for the same scene and fixed aperture.
        val iso = (current.iso.toDouble() * current.shutterNanos / target).roundToInt()
        return ManualExposure(iso, target).takeIf(range::supports)
    }

    fun isSlowForHandheld(mode: ShootingMode, exposureNanos: Long?): Boolean =
        exposureNanos != null && exposureNanos > 1_000_000_000L / handheldDenominator(mode)

    /** Conservative starting points, not a guarantee of freezing every subject. */
    fun subjectMotionShutterNanos(category: String): Long {
        val denominator = when (category.lowercase()) {
            "sports ball", "bird", "frisbee", "motorcycle", "skateboard", "surfboard",
            "skis", "snowboard", "kite" -> 1_000
            "person", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear",
            "zebra", "giraffe", "bicycle", "car", "airplane", "bus", "train", "truck", "boat" -> 500
            else -> 250
        }
        return 1_000_000_000L / denominator
    }

    /** Return a compensated Pro pair only when the lens can support both requested values. */
    fun subjectMotionExposure(
        category: String,
        current: ManualExposure,
        range: ManualExposureRange
    ): ManualExposure? {
        val targetShutter = subjectMotionShutterNanos(category)
        if (current.shutterNanos <= targetShutter || targetShutter !in range.shutterNanos) return null
        val requiredIso = (current.iso.toDouble() * current.shutterNanos / targetShutter).roundToInt()
        if (requiredIso !in range.iso) return null
        return ManualExposure(requiredIso, targetShutter).takeIf(range::supports)
    }

    fun advise(mode: ShootingMode, sample: PreviewSettings?, now: Long): SettingsAdvice {
        val minimumDenominator = handheldDenominator(mode)
        val target = if (mode == ShootingMode.NIGHT)
            "For handheld still scenes, try 1/30 s or faster; use support for longer exposures."
        else "Starting point: 1/$minimumDenominator s or faster when handheld."
        val isoTip = if (mode == ShootingMode.NIGHT)
            "Use the lowest ISO that still exposes the scene suitably; support allows longer exposures for still subjects."
        else "Prefer lower ISO when light allows. Faster shutter speeds may need more light or higher ISO."
        val fresh = sample?.takeIf { it.fresh(now) }
        val time = fresh?.exposureNanos?.takeIf { it > 0 }
        val iso = fresh?.iso?.takeIf { it > 0 }
        val observation = when {
            isSlowForHandheld(mode, time) ->
                "Preview exposure is slower than the starting point. Add light, steady the phone, or ask the subject to hold still."
            iso != null && iso >= 1600 ->
                "Preview ISO is elevated. Noise may be more visible; additional light can help."
            time != null || iso != null ->
                "Preview settings are available. Check subject motion and the final photo; sharpness is not guaranteed."
            else -> null
        }
        return SettingsAdvice(target, isoTip, observation)
    }
}
