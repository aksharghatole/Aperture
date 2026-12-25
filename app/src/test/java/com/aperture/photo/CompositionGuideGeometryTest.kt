package com.aperture.photo

import com.aperture.photo.camera.CompositionGuide
import com.aperture.photo.camera.CompositionGuideGeometry
import com.aperture.photo.camera.NormalizedGuideLine
import com.aperture.photo.camera.ShootingMode
import com.aperture.photo.camera.CompositionAnchor
import com.aperture.photo.ui.cameraGuideDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionGuideGeometryTest {
    @Test
    fun automaticGuidesKeepModeDefaultsAndOffDrawsNoGrid() {
        assertEquals(4, CompositionGuideGeometry.lines(CompositionGuide.AUTO, ShootingMode.STREET).size)
        assertTrue(CompositionGuideGeometry.lines(CompositionGuide.AUTO, ShootingMode.PORTRAIT).isEmpty())
        assertTrue(CompositionGuideGeometry.lines(CompositionGuide.OFF, ShootingMode.STREET).isEmpty())
        assertEquals(1, CompositionGuideGeometry.lines(CompositionGuide.AUTO, ShootingMode.LANDSCAPE).size)
    }

    @Test
    fun gridsUseNormalizedPreviewCoordinatesAcrossOrientations() {
        val lines = CompositionGuideGeometry.lines(CompositionGuide.THIRDS, ShootingMode.PORTRAIT)
        assertEquals(4, lines.size)
        lines.forEach { line ->
            listOf(line.startX, line.startY, line.endX, line.endY).forEach {
                assertTrue(it in 0f..1f)
            }
        }
        assertEquals(NormalizedGuideLine(.382f, 0f, .382f, 1f),
            CompositionGuideGeometry.lines(CompositionGuide.GOLDEN, ShootingMode.STREET).first())
    }
    @Test
    fun cameraGuideDescriptionExplainsVisualGuidesAndSubjectTargetWithoutPixels() {
        val automatic = cameraGuideDescription(
            ShootingMode.PORTRAIT, CompositionGuide.AUTO, CompositionAnchor.AUTO,
            hasManualSubject = false, markingSubject = false
        )
        assertTrue(automatic.contains("Portrait mode"))
        assertTrue(automatic.contains("Automatic composition guide"))
        assertTrue(automatic.contains("Automatic subject placement"))

        val manual = cameraGuideDescription(
            ShootingMode.LANDSCAPE, CompositionGuide.OFF, CompositionAnchor.LOWER_RIGHT,
            hasManualSubject = true, markingSubject = false
        )
        assertTrue(manual.contains("Composition grid off"))
        assertTrue(manual.contains("Manual subject target placed"))

        val placing = cameraGuideDescription(
            ShootingMode.STREET, CompositionGuide.THIRDS, CompositionAnchor.AUTO,
            hasManualSubject = false, markingSubject = true
        )
        assertTrue(placing.contains("Tap the preview to place a subject target"))
    }

}
