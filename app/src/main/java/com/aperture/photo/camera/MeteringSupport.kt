package com.aperture.photo.camera

import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.SurfaceOrientedMeteringPointFactory

internal data class MeteringSupport(val autofocus: Boolean, val autoExposure: Boolean) {
    companion object {
        fun probeCenter(autofocusModeAvailable: Boolean, isSupported: (FocusMeteringAction) -> Boolean): MeteringSupport {
            // With no preview transform yet, PreviewView returns an out-of-bounds metering point.
            val center = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(.5f, .5f)
            fun supports(mode: Int): Boolean = runCatching {
                isSupported(FocusMeteringAction.Builder(center, mode).build())
            }.getOrDefault(false)
            return MeteringSupport(
                autofocus = autofocusModeAvailable && supports(FocusMeteringAction.FLAG_AF),
                autoExposure = supports(FocusMeteringAction.FLAG_AE)
            )
        }
    }
}
