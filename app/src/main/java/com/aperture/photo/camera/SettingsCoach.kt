package com.aperture.photo.camera

import kotlin.math.roundToInt

/** Read-only values from a repeating preview capture result, not the final JPEG. */
internal data class PreviewSettings(val exposureNanos: Long?, val iso: Int?, val sampledAtMillis: Long) {
    fun fresh(now: Long): Boolean = now >= sampledAtMillis && now - sampledAtMillis < 1_000L
    fun shutterLabel(): String? {
        val ns = exposureNanos?.takeIf { it > 0 } ?: return null
        val seconds = ns / 1_000_000_000.0
        return if (seconds >= .5) String.format(java.util.Locale.getDefault(), "%.2f s", seconds)
            else "1/${(1.0 / seconds).roundToInt().coerceAtLeast(1)} s"
    }
}

internal data class SettingsAdvice(val shutterTarget: String, val isoTip: String, val observation: String?)

internal object SettingsCoach {
    fun advise(mode: ShootingMode, sample: PreviewSettings?, now: Long): SettingsAdvice {
        val minimumDenominator = when (mode) {
            ShootingMode.STREET -> 250
            ShootingMode.PORTRAIT, ShootingMode.MACRO -> 125
            ShootingMode.FOOD, ShootingMode.ARCHITECTURE, ShootingMode.LANDSCAPE -> 60
            ShootingMode.NIGHT -> 30
        }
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
            time != null && time > 1_000_000_000L / minimumDenominator ->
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
