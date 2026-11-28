package com.aperture.photo

import com.aperture.photo.imaging.*
import org.junit.Assert.*
import org.junit.Test

class AutoEnhanceTest {
    private fun gray(v: Int) = 0xff000000.toInt() or (v * 0x010101)
    private fun review(a: Int, b: Int) =
        PhotoQuality.review(IntArray(64 * 64) { gray(if (it % 2 == 0) a else b) }, 64, 64)
    @Test fun mildExposureOnlyWhenEvidenceSupportsIt() {
        assertTrue(AutoEnhance.propose(review(25, 60)).exposure > 0f)
        assertTrue(AutoEnhance.propose(review(180, 220)).exposure < 0f)
        assertEquals(0f, AutoEnhance.propose(review(0, 255)).exposure, 0f)
        assertEquals(EnhancePlan(), AutoEnhance.propose(review(0, 0)))
        assertEquals(EnhancePlan(), AutoEnhance.propose(null))
        assertEquals(EnhancePlan(), AutoEnhance.propose(review(65, 185)))
    }
    @Test fun mixedRangeUsesLocalTonesWithoutGlobalExposure() {
        val plan = AutoEnhance.propose(review(0, 255))
        assertTrue(plan.shadows > 0f)
        assertTrue(plan.highlights < 0f)
        assertEquals(0f, plan.contrast, 0f)
    }
    @Test fun strengthAndHistoryPreserveOtherEdits() {
        val base = Recipe(film = Film.AMBER, quarterTurns = 1, saturation = .2f,
            grainIntensity = .2f, exposure = 1.9f)
        val plan = EnhancePlan(.25f, .08f, .22f, -.18f)
        assertEquals(base, plan.apply(base, 0f))
        assertEquals(base, plan.apply(base, Float.NaN))
        val changed = plan.apply(base, .5f)
        assertEquals(2f, changed.exposure, .001f)
        assertEquals(.04f, changed.contrast, .001f)
        assertEquals(base, changed.copy(exposure = base.exposure, contrast = base.contrast,
            shadows = base.shadows, highlights = base.highlights))
        val history = EditHistory(base).commit(changed)
        assertEquals(base, history.undo().current)
        assertEquals(changed, history.undo().redo().current)
    }
}
