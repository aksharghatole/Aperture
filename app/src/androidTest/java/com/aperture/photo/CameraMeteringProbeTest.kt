package com.aperture.photo

import android.annotation.SuppressLint
import androidx.camera.core.FocusMeteringAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aperture.photo.camera.MeteringSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraMeteringProbeTest {
    @SuppressLint("RestrictedApi") // Inspect CameraX's normalized coordinates in this regression test.
    @Test fun probesAutofocusAndExposureSeparatelyBeforePreviewExists() {
        val requests = mutableListOf<FocusMeteringAction>()
        val support = MeteringSupport.probeCenter(autofocusModeAvailable = true) { action ->
            requests += action
            action.meteringPointsAf.isNotEmpty()
        }
        assertEquals(2, requests.size)
        for (action in requests) {
            assertTrue(action.meteringPointsAwb.isEmpty())
            val point = (action.meteringPointsAf + action.meteringPointsAe).single()
            assertEquals(.5f, point.x, 0f)
            assertEquals(.5f, point.y, 0f)
        }
        assertEquals(MeteringSupport(autofocus = true, autoExposure = false), support)
    }

    @Test fun checksExposureWhenAutofocusProbeFails() {
        val support = MeteringSupport.probeCenter(autofocusModeAvailable = true) { action ->
            check(action.meteringPointsAf.isEmpty())
            action.meteringPointsAe.isNotEmpty()
        }
        assertEquals(MeteringSupport(autofocus = false, autoExposure = true), support)
    }

    @Test fun requiresTheTriggeredAutofocusModeEvenWhenTheRegionProbeWouldPass() {
        var autofocusProbed = false
        val support = MeteringSupport.probeCenter(autofocusModeAvailable = false) { action ->
            autofocusProbed = autofocusProbed || action.meteringPointsAf.isNotEmpty()
            true
        }
        assertEquals(MeteringSupport(autofocus = false, autoExposure = true), support)
        assertEquals(false, autofocusProbed)
    }
}
