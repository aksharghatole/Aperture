package com.aperture.photo.imaging

import org.junit.Assert.*
import org.junit.Test

class HslPersistenceTest {
    @Test fun roundTripPreservesUndoRedoAndGlow() {
        val original = Recipe()
        val graded = original.copy(bloom = .5f, hsl = mapOf(HueBand.RED to HslAdjustment(.2f, -.5f, .7f)))
        val history = EditHistory(original).commit(graded).undo()
        val encoded = EditHistoryCodec.encode(history)
        assertTrue(encoded.startsWith("10,"))
        val restored = checkNotNull(EditHistoryCodec.decode(encoded))
        assertEquals(original, restored.current)
        assertEquals(graded, restored.redo().current)
        assertNull(EditHistoryCodec.decode(encoded.replace("0.7", "NaN")))
    }

    @Test fun unchangedRecipesKeepLegacyFormat() {
        val encoded = EditHistoryCodec.encode(EditHistory(Recipe()))
        assertTrue(encoded.startsWith("8,"))
        assertEquals(Recipe(), EditHistoryCodec.decode(encoded)?.current)
    }
}
