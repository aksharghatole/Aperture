package com.aperture.photo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.Film
import com.aperture.photo.library.VirtualFilmRollManager
import com.aperture.photo.library.VirtualFilmRollStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VirtualFilmRollManagerTest {
    @Test fun lifecycleSurvivesReopening() {
        val file = File.createTempFile("roll-manager", ".json",
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)
        file.delete()
        try {
            val manager = VirtualFilmRollManager(VirtualFilmRollStore(file))
            val first = manager.start(" Weekend ", Film.CLEAN, 12)
            assertEquals("Weekend", first.name)
            assertThrows(IllegalStateException::class.java) { manager.start("Other", Film.CLEAN, 24) }
            val captured = manager.record(first.id, "photo-1")
            assertEquals(11, captured.remaining)
            assertEquals(captured, manager.record(first.id, "photo-1"))
            val reopened = VirtualFilmRollManager(VirtualFilmRollStore(file))
            assertEquals(captured, reopened.active())
            reopened.finish(first.id)
            assertNull(reopened.active())
            val second = reopened.start("Next", Film.CLEAN, 24)
            assertThrows(IllegalStateException::class.java) { reopened.record(second.id, "photo-1") }
            assertEquals(second, reopened.active())
            assertEquals(2, reopened.rolls().size)
        } finally { android.util.AtomicFile(file).delete() }
    }
}
