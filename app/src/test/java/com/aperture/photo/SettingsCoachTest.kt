package com.aperture.photo

import com.aperture.photo.camera.*
import org.junit.Assert.*
import org.junit.Test

class SettingsCoachTest {
    @Test fun shutterLabelAndFreshness() {
        assertEquals("1/125 s", PreviewSettings(8_000_000, 100, 1000).shutterLabel())
        assertNull(PreviewSettings(0, 100, 1000).shutterLabel())
        assertTrue(PreviewSettings(null, 100, 1000).fresh(1999))
        assertFalse(PreviewSettings(null, 100, 1000).fresh(2000))
        assertFalse(PreviewSettings(null, 100, 1000).fresh(999))
    }

    @Test fun modeChangesShutterRecommendationAndSlowExposureWarning() {
        val sample = PreviewSettings(10_000_000, 100, 1000)
        val street = SettingsCoach.advise(ShootingMode.STREET, sample, 1100)
        val landscape = SettingsCoach.advise(ShootingMode.LANDSCAPE, sample, 1100)
        assertTrue(street.shutterTarget.contains("1/250"))
        assertTrue(street.observation!!.contains("slower"))
        assertTrue(landscape.shutterTarget.contains("1/60"))
        assertFalse(landscape.observation!!.contains("slower"))
    }

    @Test fun warnsAboutHighIsoOnlyWithFreshValidEvidence() {
        val sample = PreviewSettings(null, 3200, 1000)
        assertTrue(SettingsCoach.advise(ShootingMode.NIGHT, sample, 1200).observation!!.contains("ISO"))
        assertNull(SettingsCoach.advise(ShootingMode.NIGHT, sample, 2000).observation)
        assertNull(SettingsCoach.advise(ShootingMode.MACRO, PreviewSettings(-1, -1, 1000), 1200).observation)
    }
}
