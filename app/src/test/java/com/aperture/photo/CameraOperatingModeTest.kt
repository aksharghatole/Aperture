package com.aperture.photo

import com.aperture.photo.camera.CameraOperatingMode
import com.aperture.photo.camera.ExposureAssistMode
import org.junit.Assert.assertEquals
import org.junit.Test

class CameraOperatingModeTest {
    @Test fun newInstallAndUnknownStoredValuesUseIntelligentAuto() {
        assertEquals(CameraOperatingMode.INTELLIGENT_AUTO, CameraOperatingMode.fromPreference(null))
        assertEquals(CameraOperatingMode.INTELLIGENT_AUTO, CameraOperatingMode.fromPreference("FUTURE_VALUE"))
    }

    @Test fun storedModesAndExistingExposurePoliciesMapWithoutLoss() {
        assertEquals(CameraOperatingMode.GUIDED, CameraOperatingMode.fromPreference("GUIDED"))
        assertEquals(CameraOperatingMode.PRO, CameraOperatingMode.fromPreference("PRO"))
        assertEquals(ExposureAssistMode.AUTO, CameraOperatingMode.INTELLIGENT_AUTO.exposureAssist)
        assertEquals(ExposureAssistMode.GUIDED, CameraOperatingMode.GUIDED.exposureAssist)
        assertEquals(ExposureAssistMode.MANUAL, CameraOperatingMode.PRO.exposureAssist)
    }
}
