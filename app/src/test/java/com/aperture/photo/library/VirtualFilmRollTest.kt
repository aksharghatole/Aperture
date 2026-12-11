package com.aperture.photo.library

import com.aperture.photo.imaging.Film
import org.junit.Assert.*
import org.junit.Test

class VirtualFilmRollTest {
    private fun roll() = VirtualFilmRoll("roll-1", "Weekend", Film.CLEAN, 12)

    @Test fun successfulCapturesConsumeFramesOnlyOnce() {
        val initial = roll()
        val first = initial.record("photo-1")
        assertEquals(12, initial.remaining)
        assertEquals(11, first.remaining)
        assertEquals(first, first.record("photo-1"))
        val full = (2..12).fold(first) { r, n -> r.record("photo-$n") }
        assertEquals(0, full.remaining)
        assertFalse(full.canCapture)
        assertThrows(IllegalStateException::class.java) { full.record("extra") }
    }

    @Test fun finishingEarlyPreservesUnusedFramesAndPhotos() {
        val closed = roll().record("photo-1").finish()
        assertEquals(11, closed.remaining)
        assertEquals(listOf("photo-1"), closed.photoIds)
        assertFalse(closed.canCapture)
        assertEquals(closed, closed.finish())
        assertThrows(IllegalStateException::class.java) { closed.record("photo-2") }
    }

    @Test fun rejectsInvalidCapacityAndDuplicatePhotos() {
        assertThrows(IllegalArgumentException::class.java) { roll().copy(capacity = 0) }
        assertThrows(IllegalArgumentException::class.java) {
            roll().copy(photoIds = listOf("same", "same"))
        }
    }
}
