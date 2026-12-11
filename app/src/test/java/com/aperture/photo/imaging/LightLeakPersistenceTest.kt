package com.aperture.photo.imaging

import org.junit.Assert.*
import org.junit.Test

class LightLeakPersistenceTest {
    @Test fun roundTripWithMasksAndHistory() {
        val base = Recipe()
        val edited = base.copy(lightLeak = LightLeak(.7f, LeakEdge.BOTTOM, .3f),
            localAdjustments = listOf(LocalAdjustment(LocalMask.Radial(.5f,.5f,.3f,.3f), exposure = .5f)))
        val encoded = EditHistoryCodec.encode(EditHistory(base).commit(edited))
        assertTrue(encoded.startsWith("12,"))
        val restored = checkNotNull(EditHistoryCodec.decode(encoded))
        assertEquals(edited, restored.current)
        assertEquals(base, restored.undo().current)
        assertEquals(edited, restored.undo().redo().current)
        assertNull(EditHistoryCodec.decode(encoded.replace("BOTTOM", "INVALID")))
        assertNull(EditHistoryCodec.decode(encoded.replace(",0.7,BOTTOM", ",NaN,BOTTOM")))
    }
    @Test fun neutralHistoryKeepsOldFormat() {
        val encoded = EditHistoryCodec.encode(EditHistory(Recipe()))
        assertTrue(encoded.startsWith("8,"))
        assertEquals(LightLeak(), EditHistoryCodec.decode(encoded)?.current?.lightLeak)
    }
}
