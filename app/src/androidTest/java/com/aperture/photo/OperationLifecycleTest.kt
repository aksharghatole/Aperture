package com.aperture.photo

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.library.Photo
import com.aperture.photo.library.PhotoLibrary
import com.aperture.photo.ui.CaptureOutcome
import com.aperture.photo.ui.CompletedCapture
import com.aperture.photo.ui.PhotoOperations
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class OperationLifecycleTest {
    @Test fun savedCaptureIsRetainedForPostCaptureEnhancement() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val operations = ViewModelProvider(activity)[PhotoOperations::class.java]
                val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                val captured = arrayOfNulls<Photo>(1)
                try {
                    bitmap.eraseColor(Color.rgb(92, 108, 124))
                    operations.capture(Film.AMBER) { pending, complete ->
                        pending.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
                        complete(true)
                    }
                    captured[0] = operations.latestCapturedPhoto
                    assertNotNull(captured[0])
                    assertEquals(Film.AMBER, captured[0]?.film)
                    assertEquals("Photo saved to library", operations.captureMessage)
                    assertTrue(captured[0]?.file?.isFile == true)
                    assertNull(operations.library.loadEdits(checkNotNull(captured[0])))
                } finally {
                    bitmap.recycle()
                    captured[0]?.let(operations.library::delete)
                }
            }
        }
    }

    @Test fun automaticCapturePersistsAnUndoableEditAndPreservesTheOriginal() {
        val bytes = jpeg(Color.rgb(44, 41, 39))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val (operations, result) = captureAndWait(scenario, Film.AMBER, bytes)
            try {
                assertEquals(CaptureOutcome.AUTO_EDITED, result.outcome)
                assertEquals(1, operations.libraryRevision)
                assertArrayEquals(bytes, result.photo.file.readBytes())
                val original = Recipe(Film.AMBER)
                val history = checkNotNull(operations.library.loadEdits(result.photo))
                assertTrue(history.current.exposure > 0f)
                assertTrue(history.current.shadows in 0f.. .1651f)
                assertEquals(original, history.current.copy(exposure = 0f, shadows = 0f))
                assertEquals(original, history.undo().current)
            } finally {
                operations.library.delete(result.photo)
            }
        }
    }

    @Test fun autoEditKeepsTheCaptureWhenEvidenceOrDecodingIsUnavailable() {
        val cases = listOf(jpeg(Color.rgb(120, 120, 120)) to CaptureOutcome.NO_AUTO_EDIT,
            byteArrayOf(1, 2, 3) to CaptureOutcome.AUTO_EDIT_FAILED)
        for ((bytes, expected) in cases) {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val (operations, result) = captureAndWait(scenario, Film.CLEAN, bytes)
                try {
                    assertEquals(expected, result.outcome)
                    assertNull(operations.library.loadEdits(result.photo))
                    assertArrayEquals(bytes, result.photo.file.readBytes())
                } finally {
                    operations.library.delete(result.photo)
                }
            }
        }
    }

    private fun jpeg(color: Int): ByteArray {
        val fixture = Bitmap.createBitmap(96, 64, Bitmap.Config.ARGB_8888)
        return try {
            fixture.eraseColor(color)
            ByteArrayOutputStream().use { output ->
                assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 100, output))
                output.toByteArray()
            }
        } finally {
            fixture.recycle()
        }
    }

    private fun captureAndWait(
        scenario: ActivityScenario<MainActivity>, film: Film, bytes: ByteArray
    ): Pair<PhotoOperations, CompletedCapture> {
        lateinit var operations: PhotoOperations
        scenario.onActivity { activity ->
            operations = ViewModelProvider(activity)[PhotoOperations::class.java]
            operations.capture(film, autoEdit = true) { pending, complete ->
                pending.writeBytes(bytes)
                complete(true)
                complete(false)
            }
        }
        scenario.recreate()
        var result: CompletedCapture? = null
        val deadline = SystemClock.elapsedRealtime() + 10_000L
        while (result == null && SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity { activity ->
                assertSame(operations, ViewModelProvider(activity)[PhotoOperations::class.java])
                if (!operations.captureBusy) result = operations.captureReview
            }
            if (result == null) SystemClock.sleep(25L)
        }
        return operations to checkNotNull(result) { "Automatic capture did not complete" }
    }

    @Test fun interruptedCaptureReportsFailureAndCleansUpAfterRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var retained: PhotoOperations
            lateinit var pending: File
            lateinit var finishCapture: (Boolean) -> Unit
            scenario.onActivity { activity ->
                retained = ViewModelProvider(activity)[PhotoOperations::class.java]
                retained.capture(Film.CLEAN) { file, complete ->
                    pending = file
                    finishCapture = complete
                }
                assertTrue(retained.captureBusy)
                retained.capture(Film.CLEAN) { _, _ -> fail("A second capture started") }
            }
            try {
                scenario.recreate()
                scenario.onActivity { activity ->
                    val recreated = ViewModelProvider(activity)[PhotoOperations::class.java]
                    assertSame(retained, recreated)
                    assertTrue(recreated.captureBusy)
                    finishCapture(false)
                    finishCapture(true)
                    assertFalse(recreated.captureBusy)
                    assertTrue(recreated.captureMessage.orEmpty().contains("interrupted"))
                    assertFalse(pending.exists())
                    assertEquals(0, recreated.libraryRevision)
                }
            } finally {
                retained.library.discardCapture(pending)
            }
        }
    }

    @Test fun exportReceiptSurvivesActivityRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val input = library.beginCapture()
        val bitmap = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.GRAY)
            input.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } finally {
            bitmap.recycle()
        }
        val photo = library.commitCapture(input, Film.CLEAN)
        val recipe = Recipe(exposure = .5f)
        var exported: Uri? = null
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    ViewModelProvider(activity)[PhotoOperations::class.java].export(photo, recipe)
                }
                scenario.recreate()
                val deadline = SystemClock.elapsedRealtime() + 15_000L
                while (exported == null && SystemClock.elapsedRealtime() < deadline) {
                    scenario.onActivity { activity ->
                        val result = ViewModelProvider(activity)[PhotoOperations::class.java].editorExport
                        assertEquals(photo, result?.photo)
                        if (result?.running == false) {
                            exported = result.result?.matching(recipe)
                            assertNotNull(result.message ?: "Export receipt missing", exported)
                            assertNull(result.result?.matching(Recipe()))
                        }
                    }
                    if (exported == null) SystemClock.sleep(50L)
                }
                assertNotNull(exported)
            }
        } finally {
            exported?.let { context.contentResolver.delete(it, null, null) }
            library.delete(photo)
        }
    }
}
