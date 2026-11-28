package com.aperture.photo

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.CropWindow
import com.aperture.photo.imaging.EditHistory
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.library.PhotoLibrary
import com.aperture.photo.library.RestoreResult
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LibraryBackupWorkflowTest {
    @Test fun restoresOriginalBytesAndSavedUndoRedoThroughLibraryApi() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val before = library.all().map { it.file.name }.toSet()
        val source = File.createTempFile("backup-photo-", ".png", context.cacheDir)
        val archive = File.createTempFile("aperture-backup-", ".aperture-backup", context.cacheDir)
        val bitmap = Bitmap.createBitmap(80, 48, Bitmap.Config.ARGB_8888)
        val created = mutableSetOf<String>()
        try {
            bitmap.eraseColor(Color.rgb(50, 100, 150))
            source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val first = library.import(Uri.fromFile(source))
            created.add(first.file.name)
            val pending = library.beginCapture()
            source.copyTo(pending, overwrite = true)
            val second = library.commitCapture(pending, Film.CHROME)
            created.add(second.file.name)
            val initial = Recipe()
            val adjusted = initial.copy(exposure = .5f, crop = CropWindow(.125f, .25f, .75f, .875f))
            val rotated = adjusted.copy(quarterTurns = 1, crop = adjusted.crop.rotateClockwise())
            val history = EditHistory(initial).commit(adjusted).commit(rotated).undo()
            library.saveEdits(first, history)
            val original = first.file.readBytes()
            val editFile = File(first.file.parentFile, "${first.file.name}.edits")
            val sidecar = editFile.readBytes()
            val secondOriginal = second.file.readBytes()

            assertEquals(before.size + 2, library.backupLibrary(Uri.fromFile(archive)))
            library.delete(first)
            library.delete(second)
            assertEquals(RestoreResult(2, before.size), library.restoreLibrary(Uri.fromFile(archive)))
            val restored = library.all().associateBy { it.file.name }
            val restoredFirst = checkNotNull(restored[first.file.name])
            val restoredSecond = checkNotNull(restored[second.file.name])
            assertArrayEquals(original, restoredFirst.file.readBytes())
            assertArrayEquals(sidecar, editFile.readBytes())
            assertArrayEquals(secondOriginal, restoredSecond.file.readBytes())
            assertEquals(Film.CHROME, restoredSecond.film)
            assertNull(library.loadEdits(restoredSecond))
            val reloaded = checkNotNull(library.loadEdits(restoredFirst))
            assertEquals(adjusted, reloaded.current)
            assertEquals(initial, reloaded.undo().current)
            assertEquals(rotated, reloaded.redo().current)
            library.saveEdits(restoredFirst, reloaded.commit(adjusted.copy(exposure = 1f)))
            val changed = editFile.readBytes()
            assertEquals(RestoreResult(0, before.size + 2), library.restoreLibrary(Uri.fromFile(archive)))
            assertArrayEquals(changed, editFile.readBytes())
        } finally {
            library.all().filter { it.file.name in created }.forEach(library::delete)
            bitmap.recycle()
            source.delete()
            archive.delete()
        }
    }
}
