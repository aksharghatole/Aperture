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
        assertEquals(0f, plan.shadows, 0f)
        assertTrue(plan.highlights < 0f)
        assertEquals(0f, plan.contrast, 0f)
    }

    @Test fun automaticCaptureEditsApplyMildTonesAndPreserveColorAndFilm() {
        val cast = checkNotNull(review(25, 60)).copy(neutralWarmthCorrection = .22f, neutralTintCorrection = -.18f)
        for (film in listOf(Film.CLEAN, Film.AMBER)) {
            val original = Recipe(film = film)
            val edited = AutoEnhance.editCapturedPhoto(original, cast)
            assertEquals(.1875f, edited.exposure, .0001f)
            assertEquals(.165f, edited.shadows, .0001f)
            assertEquals(original, edited.copy(exposure = original.exposure, shadows = original.shadows))
            assertEquals(original, AutoEnhance.editCapturedPhoto(original, review(65, 185)))
        }
    }
    @Test fun shadowLiftUsesDarkToneEvidenceWithoutClaimingRecoverability() {
        val dark = checkNotNull(review(20, 150))
        assertEquals(50, dark.darkTonePercent)
        assertEquals(.22f, AutoEnhance.propose(dark).shadows, 0f)
        assertEquals(.10f, AutoEnhance.propose(dark.copy(darkTonePercent = 8)).shadows, 0f)
        assertEquals(0f, AutoEnhance.propose(review(0, 150)).shadows, 0f)
    }

    @Test fun captureEnhancementPreservesBroadRangeDarkAndBrightMood() {
        val dark = checkNotNull(review(25, 60)).copy(meanLuma = 65, tonalSpan = 150)
        val bright = checkNotNull(review(180, 220)).copy(meanLuma = 195, tonalSpan = 150)
        val base = Recipe(Film.CLEAN)
        assertTrue(AutoEnhance.propose(dark).exposure > 0f)
        assertTrue(AutoEnhance.propose(bright).exposure < 0f)
        assertEquals(base.exposure, AutoEnhance.editCapturedPhoto(base, dark).exposure, 0f)
        assertEquals(base.exposure, AutoEnhance.editCapturedPhoto(base, bright).exposure, 0f)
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

    @Test fun whiteBalanceSuggestionsRequireDistributedLowChromaPixelsAndAreReversible() {
        fun review(red: Int, green: Int, blue: Int): PhotoReview = PhotoQuality.review(
            IntArray(64 * 64) { 0xff000000.toInt() or (red shl 16) or (green shl 8) or blue },
            64, 64)!!

        val warm = review(138, 130, 124)
        val cool = review(124, 130, 138)
        val green = review(124, 138, 124)
        val magenta = review(138, 124, 138)
        assertEquals(-.28f, warm.neutralWarmthCorrection!!, .001f)
        assertEquals(.28f, cool.neutralWarmthCorrection!!, .001f)
        assertEquals(-14f / 54f, green.neutralTintCorrection!!, .001f)
        assertEquals(14f / 54f, magenta.neutralTintCorrection!!, .001f)
        assertNull(review(130, 130, 130).neutralWarmthCorrection)
        assertNull(review(130, 130, 130).neutralTintCorrection)
        assertNull(review(190, 110, 65).neutralWarmthCorrection)
        assertNull(review(190, 110, 65).neutralTintCorrection)

        val mostlyColorful = IntArray(64 * 64) { 0xffbe6e41.toInt() }
        for (y in 0 until 8) for (x in 0 until 8) {
            mostlyColorful[y * 64 + x] = 0xff8a827c.toInt()
        }
        assertNull(PhotoQuality.review(mostlyColorful, 64, 64)?.neutralWarmthCorrection)
        assertNull(PhotoQuality.review(mostlyColorful, 64, 64)?.neutralTintCorrection)

        val base = Recipe(film = Film.CLEAN, warmth = .1f, tint = .1f, quarterTurns = 1)
        val plan = AutoEnhance.propose(review(100, 100, 100), warm)
        assertEquals(base, plan.apply(base, 0f))
        val enhanced = plan.apply(base, .5f)
        assertEquals(-.04f, enhanced.warmth, .001f)
        val tintPlan = AutoEnhance.propose(review(100, 100, 100), green)
        assertEquals(-.0296f, tintPlan.apply(base, .5f).tint, .001f)
        assertEquals(.1f, plan.apply(base, Float.NaN).warmth, .001f)
        assertEquals(base, EditHistory(base).commit(enhanced).undo().current)
        assertEquals(.1f, plan.apply(base.copy(film = Film.AMBER), .5f).warmth, .001f)
        assertEquals(.1f, tintPlan.apply(base.copy(film = Film.AMBER), .5f).tint, .001f)
    }
}
