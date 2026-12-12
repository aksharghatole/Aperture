package com.aperture.photo

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.Film
import com.aperture.photo.library.VirtualFilmRoll
import com.aperture.photo.library.VirtualFilmRollStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VirtualFilmRollStoreTest {
    @Test fun roundTripAndReplace() {
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("film-roll", ".json", dir)
        file.delete()
        try {
            val store = VirtualFilmRollStore(file)
            assertTrue(store.load().isEmpty())
            val roll = VirtualFilmRoll("one", "Weekend, night", Film.CLEAN, 24).record("photo-1")
            val closed = VirtualFilmRoll("two", "Finished", Film.CLEAN, 12).finish()
            store.save(listOf(roll, closed))
            assertEquals(listOf(roll, closed), VirtualFilmRollStore(file).load())
            assertThrows(IllegalArgumentException::class.java) { store.save(listOf(roll, roll)) }
            assertEquals(listOf(roll, closed), store.load())
            store.save(listOf(roll.finish()))
            assertEquals(listOf(roll.finish()), VirtualFilmRollStore(file).load())
            file.writeText("{\"version\":2,\"rolls\":[]}")
            assertThrows(IllegalArgumentException::class.java) { store.load() }
        } finally { android.util.AtomicFile(file).delete() }
    }
}
