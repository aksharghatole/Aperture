package com.aperture.photo.camera

import kotlin.math.abs
import kotlin.math.roundToInt

internal data class ManualExposure(val iso: Int, val shutterNanos: Long)

internal data class ManualExposureRange(val iso: IntRange, val shutterNanos: LongRange) {
    fun supports(value: ManualExposure): Boolean = value.iso in iso && value.shutterNanos in shutterNanos

    companion object {
        // Keep a live viewfinder and allow time to confirm a change before accepting another shot.
        const val MaxLiveShutterNanos = 1_000_000_000L
        const val PreviewFrameNanos = 33_333_334L

        fun fromSensor(iso: IntRange?, shutter: LongRange?, maxFrameNanos: Long?): ManualExposureRange? {
            if (iso == null || shutter == null || maxFrameNanos == null || maxFrameNanos < PreviewFrameNanos ||
                iso.first <= 0 || iso.isEmpty() || shutter.first <= 0 || shutter.isEmpty()) return null
            val longest = minOf(shutter.last, maxFrameNanos, MaxLiveShutterNanos)
            if (longest < shutter.first) return null
            return ManualExposureRange(iso, shutter.first..longest)
        }
    }
}

internal enum class ProWhiteBalance(val title: String) {
    INCANDESCENT("Incandescent"), FLUORESCENT("Fluorescent"), WARM_FLUORESCENT("Warm fluorescent"),
    DAYLIGHT("Daylight"), CLOUDY("Cloudy"), TWILIGHT("Twilight"), SHADE("Shade")
}

internal data class ProSettings(
    val exposure: ManualExposure? = null,
    val whiteBalance: ProWhiteBalance? = null,
    val focusDiopters: Float? = null
) {
    val isAutomatic: Boolean get() = exposure == null && whiteBalance == null && focusDiopters == null
}

internal data class ProCapabilities(
    val exposure: ManualExposureRange? = null,
    val whiteBalance: List<ProWhiteBalance> = emptyList(),
    val maxFocusDiopters: Float? = null
) {
    fun supports(settings: ProSettings): Boolean =
        (settings.exposure == null || exposure?.supports(settings.exposure) == true) &&
            (settings.whiteBalance == null || settings.whiteBalance in whiteBalance) &&
            (settings.focusDiopters == null || maxFocusDiopters?.let { settings.focusDiopters in 0f..it } == true)
}

internal data class ProControlState(
    val settings: ProSettings = ProSettings(),
    val pending: ProSettings? = null,
    val message: String? = null
) {
    val updating: Boolean get() = pending != null
    val hasOverrides: Boolean get() = updating || !settings.isAutomatic
}

internal enum class ProVerification { CONFIRMED, DIFFERENT, UNREPORTED }

internal data class ProReadback(
    val iso: Int?, val shutterNanos: Long?, val automaticExposure: Boolean?,
    val whiteBalance: ProWhiteBalance?, val whiteBalanceReported: Boolean,
    val focusDiopters: Float?, val autofocusOff: Boolean?
) {
    fun compare(settings: ProSettings): ProVerification {
        var missing = false
        settings.exposure?.let { wanted ->
            if (automaticExposure == true) return ProVerification.DIFFERENT
            val observedIso = iso
            val observedTime = shutterNanos
            if (observedIso != null && (observedIso <= 0 ||
                    abs(observedIso.toLong() - wanted.iso) > maxOf(2, (wanted.iso * .02f).roundToInt()))) {
                return ProVerification.DIFFERENT
            }
            if (observedTime != null && (observedTime <= 0L ||
                    abs(observedTime - wanted.shutterNanos) > maxOf(1_000L, wanted.shutterNanos / 25))) {
                return ProVerification.DIFFERENT
            }
            missing = observedIso == null || observedTime == null || automaticExposure == null
        }
        settings.whiteBalance?.let {
            if (whiteBalanceReported && whiteBalance != it) return ProVerification.DIFFERENT
            missing = missing || !whiteBalanceReported
        }
        settings.focusDiopters?.let { wanted ->
            if (autofocusOff == false || (focusDiopters != null && (!focusDiopters.isFinite() || focusDiopters < 0f ||
                    abs(focusDiopters - wanted) > maxOf(.15f, wanted * .08f)))) {
                return ProVerification.DIFFERENT
            }
            missing = missing || autofocusOff == null || focusDiopters == null
        }
        return if (missing) ProVerification.UNREPORTED else ProVerification.CONFIRMED
    }
}

/** A newer submission or lifecycle reset supersedes results already queued on the main thread. */
internal class ProRequestTracker {
    data class Request(val settings: ProSettings)
    var current: Request? = null
        private set
    private var submitted = false
    private var seen = false

    fun begin(settings: ProSettings): Request = Request(settings).also {
        current = it
        submitted = false
        seen = settings.isAutomatic
    }

    fun submitted(request: Request): ProSettings? {
        if (current !== request) return null
        submitted = true
        return complete()
    }

    fun observed(readback: ProReadback): ProSettings? {
        val request = current ?: return null
        if (readback.compare(request.settings) != ProVerification.CONFIRMED) return null
        seen = true
        return complete()
    }

    fun clear() { current = null }

    private fun complete(): ProSettings? = if (submitted && seen) current?.settings.also { clear() } else null
}
