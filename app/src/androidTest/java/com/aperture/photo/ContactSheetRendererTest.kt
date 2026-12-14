package com.aperture.photo

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aperture.photo.imaging.Film
import com.aperture.photo.library.ContactSheetRenderer
import com.aperture.photo.library.VirtualFilmRoll
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactSheetRendererTest {
    @Test fun framesFollowCaptureOrderAndPreserveAspectRatio() {
        val roll = VirtualFilmRoll("test", "Test roll", Film.CLEAN, 12,
            listOf("red", "missing", "blue"))
        val red = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val blue = Bitmap.createBitmap(60, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val requested = mutableListOf<String>()
        val sheet = ContactSheetRenderer.render(roll, 64L * 1024 * 1024) { id ->
            requested.add(id)
            when (id) {
                "red" -> red
                "blue" -> blue
                else -> null
            }
        }
        try {
            assertEquals(listOf("red", "missing", "blue"), requested)
            assertEquals(1536, sheet.width)
            assertEquals(2208, sheet.height)
            assertEquals(Color.RED, sheet.getPixel(264, 336))
            assertEquals(Color.BLUE, sheet.getPixel(1272, 336))
            assertEquals(Color.rgb(24, 24, 24), sheet.getPixel(264, 110))
            assertEquals(Color.rgb(24, 24, 24), sheet.getPixel(1040, 336))
            assertEquals(Color.rgb(24, 24, 24), sheet.getPixel(264, 900))
            assertTrue(red.isRecycled)
            assertTrue(blue.isRecycled)
        } finally {
            sheet.recycle()
            if (!red.isRecycled) red.recycle()
            if (!blue.isRecycled) blue.recycle()
        }
    }

    @Test fun choosesSmallerTilesUnderMemoryPressure() {
        assertEquals(480, ContactSheetRenderer.tileSize(36, 64L * 1024 * 1024))
        assertEquals(240, ContactSheetRenderer.tileSize(36, 16L * 1024 * 1024))
        try {
            ContactSheetRenderer.tileSize(36, 1024)
            fail("Expected insufficient memory")
        } catch (_: IllegalStateException) { }
    }

    @Test fun failedPreviewReleasesPreviouslyRenderedFrame() {
        val roll = VirtualFilmRoll("test", "Test roll", Film.CLEAN, 12, listOf("first", "second"))
        val first = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        try {
            try {
                ContactSheetRenderer.render(roll, 64L * 1024 * 1024) { id ->
                    if (id == "first") first else throw IllegalStateException("preview failure")
                }.recycle()
                fail("Expected preview failure")
            } catch (expected: IllegalStateException) {
                assertEquals("preview failure", expected.message)
            }
            assertTrue(first.isRecycled)
        } finally {
            if (!first.isRecycled) first.recycle()
        }
    }
}
