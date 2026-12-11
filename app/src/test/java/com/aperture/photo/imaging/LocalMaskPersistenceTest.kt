package com.aperture.photo.imaging
import org.junit.Assert.*
import org.junit.Test

class LocalMaskPersistenceTest {
    @Test fun roundTripWithUndo() {
        val recipe = Recipe(localAdjustments = listOf(
            LocalAdjustment(LocalMask.Radial(.5f,.5f,.3f,.4f, inverted = true), exposure = 1f),
            LocalAdjustment(LocalMask.Linear(0f,0f,1f,1f), saturation = -.5f)
        ), hsl = mapOf(HueBand.RED to HslAdjustment(hue = .2f)))
        val history = EditHistory(Recipe()).commit(recipe)
        val encoded = EditHistoryCodec.encode(history)
        assertTrue(encoded.startsWith("11,"))
        val decoded = checkNotNull(EditHistoryCodec.decode(encoded))
        assertEquals(recipe, decoded.current)
        assertEquals(Recipe(), decoded.undo().current)
        assertEquals(recipe, decoded.undo().redo().current)
        assertNull(EditHistoryCodec.decode(encoded.replace(":true:", ":invalid:")))
    }
}
