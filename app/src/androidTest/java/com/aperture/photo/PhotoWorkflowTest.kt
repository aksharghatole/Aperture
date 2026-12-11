package com.aperture.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.CropWindow
import com.aperture.photo.imaging.EditHistory
import com.aperture.photo.imaging.ExportMemoryException
import com.aperture.photo.imaging.ExportSettings
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.imaging.PhotoRenderer
import com.aperture.photo.imaging.RgbCurves
import com.aperture.photo.imaging.ToneCurve
import com.aperture.photo.imaging.comparisonBaseline
import com.aperture.photo.library.PhotoLibrary
import com.aperture.photo.library.RecoveryPolicy
import com.aperture.photo.library.SavedEditException
import com.aperture.photo.library.SavedEditProblem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhotoWorkflowTest {
    @Test fun savedHslMatchesPreviewAndFullResolutionExport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val fixture = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val photo = try {
            fixture.eraseColor(Color.BLUE)
            Canvas(fixture).drawRect(0f, 0f, 160f, 240f, Paint().apply { color = Color.RED })
            pending.outputStream().use { assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            library.commitCapture(pending, Film.CLEAN)
        } finally {
            fixture.recycle()
            library.discardCapture(pending)
        }
        fun verify(bitmap: Bitmap) {
            val red = bitmap.getPixel(bitmap.width / 4, bitmap.height / 2)
            val blue = bitmap.getPixel(bitmap.width * 3 / 4, bitmap.height / 2)
            assertTrue(kotlin.math.abs(Color.red(red) - Color.green(red)) < 12)
            assertTrue(kotlin.math.abs(Color.red(red) - Color.blue(red)) < 12)
            assertTrue(Color.blue(blue) > 220 && Color.red(blue) < 30)
        }
        try {
            val original = photo.file.readBytes()
            val recipe = Recipe(hsl = mapOf(
                com.aperture.photo.imaging.HueBand.RED to
                    com.aperture.photo.imaging.HslAdjustment(saturation = -1f)))
            library.saveEdits(photo, EditHistory(Recipe()).commit(recipe))
            val reopened = PhotoLibrary(context)
            assertEquals(recipe, reopened.loadEdits(photo)?.current)
            val preview = reopened.renderSavedPreview(photo, maxEdge = 160)
            try { verify(preview) } finally { preview.recycle() }
            val uri = reopened.exportSavedEdits(photo, ExportSettings(quality = 100))
            try {
                val exported = checkNotNull(context.contentResolver.openInputStream(uri)).use {
                    checkNotNull(BitmapFactory.decodeStream(it))
                }
                try {
                    assertEquals(320, exported.width)
                    assertEquals(240, exported.height)
                    verify(exported)
                } finally { exported.recycle() }
            } finally { context.contentResolver.delete(uri, null, null) }
            assertArrayEquals(original, photo.file.readBytes())
        } finally { library.delete(photo) }
    }

    @Test fun savedLightLeakMatchesPreviewAndFullResolutionExport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val fixture = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val photo = try {
            fixture.eraseColor(Color.rgb(64, 64, 64))
            pending.outputStream().use { assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            library.commitCapture(pending, Film.CLEAN)
        } finally {
            fixture.recycle()
            library.discardCapture(pending)
        }
        fun verify(bitmap: Bitmap): Int {
            val warm = bitmap.getPixel(bitmap.width / 10, bitmap.height / 2)
            val untouched = bitmap.getPixel(bitmap.width * 9 / 10, bitmap.height / 2)
            assertTrue(Color.red(warm) - Color.blue(warm) > 60)
            assertTrue(kotlin.math.abs(Color.red(untouched) - 64) < 8)
            assertTrue(kotlin.math.abs(Color.red(untouched) - Color.blue(untouched)) < 8)
            return Color.red(warm)
        }
        try {
            val original = photo.file.readBytes()
            val recipe = Recipe(lightLeak = com.aperture.photo.imaging.LightLeak(
                .9f, com.aperture.photo.imaging.LeakEdge.LEFT, .5f))
            library.saveEdits(photo, EditHistory(Recipe()).commit(recipe))
            val reopened = PhotoLibrary(context)
            assertEquals(recipe, reopened.loadEdits(photo)?.current)
            val preview = reopened.renderSavedPreview(photo, maxEdge = 160)
            val previewRed = try { verify(preview) } finally { preview.recycle() }
            val uri = reopened.exportSavedEdits(photo, ExportSettings(quality = 100))
            try {
                val exported = checkNotNull(context.contentResolver.openInputStream(uri)).use {
                    checkNotNull(BitmapFactory.decodeStream(it))
                }
                try {
                    assertEquals(320, exported.width)
                    assertEquals(240, exported.height)
                    assertEquals(previewRed.toFloat(), verify(exported).toFloat(), 12f)
                } finally { exported.recycle() }
            } finally { context.contentResolver.delete(uri, null, null) }
            assertArrayEquals(original, photo.file.readBytes())
        } finally { library.delete(photo) }
    }

    @Test fun savedLocalMaskMatchesPreviewAndFullResolutionExport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val fixture = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val photo = try {
            fixture.eraseColor(Color.BLUE)
            Canvas(fixture).drawRect(0f, 0f, 160f, 240f, Paint().apply { color = Color.RED })
            pending.outputStream().use { assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            library.commitCapture(pending, Film.CLEAN)
        } finally {
            fixture.recycle()
            library.discardCapture(pending)
        }
        fun verify(bitmap: Bitmap) {
            val red = bitmap.getPixel(bitmap.width / 4, bitmap.height / 2)
            val blue = bitmap.getPixel(bitmap.width * 3 / 4, bitmap.height / 2)
            assertTrue(kotlin.math.abs(Color.red(red) - Color.green(red)) < 12)
            assertTrue(kotlin.math.abs(Color.red(red) - Color.blue(red)) < 12)
            assertTrue(Color.blue(blue) > 220 && Color.red(blue) < 30)
        }
        try {
            val original = photo.file.readBytes()
            val recipe = Recipe(localAdjustments = listOf(
                com.aperture.photo.imaging.LocalAdjustment(
                    com.aperture.photo.imaging.LocalMask.Radial(.25f, .5f, .2f, .4f, .5f),
                    saturation = -1f)))
            library.saveEdits(photo, EditHistory(Recipe()).commit(recipe))
            val reopened = PhotoLibrary(context)
            assertEquals(recipe, reopened.loadEdits(photo)?.current)
            val preview = reopened.renderSavedPreview(photo, maxEdge = 160)
            try { verify(preview) } finally { preview.recycle() }
            val uri = reopened.exportSavedEdits(photo, ExportSettings(quality = 100))
            try {
                val exported = checkNotNull(context.contentResolver.openInputStream(uri)).use {
                    checkNotNull(BitmapFactory.decodeStream(it))
                }
                try {
                    assertEquals(320, exported.width)
                    assertEquals(240, exported.height)
                    verify(exported)
                } finally { exported.recycle() }
            } finally { context.contentResolver.delete(uri, null, null) }
            assertArrayEquals(original, photo.file.readBytes())
        } finally { library.delete(photo) }
    }

    @Test fun savedFilmGlowMatchesPreviewFramingInFullResolutionJpeg() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val fixture = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val photo = try {
            fixture.eraseColor(Color.rgb(48, 48, 48))
            Canvas(fixture).drawRect(290f, 210f, 350f, 270f, Paint().apply { color = Color.WHITE })
            pending.outputStream().use { assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            library.commitCapture(pending, Film.CLEAN)
        } finally {
            fixture.recycle()
            library.discardCapture(pending)
        }

        try {
            val original = photo.file.readBytes()
            val recipe = Recipe(bloom = .85f, halation = 1f)
            library.saveEdits(photo, EditHistory(Recipe()).commit(recipe))
            val preview = library.renderSavedPreview(photo, maxEdge = 320)
            val previewPixel = try {
                preview.getPixel(177, 120)
            } finally {
                preview.recycle()
            }
            assertTrue(Color.red(previewPixel) - Color.blue(previewPixel) > 8)

            val uri = library.exportSavedEdits(photo, ExportSettings(quality = 100))
            try {
                val exported = checkNotNull(context.contentResolver.openInputStream(uri)).use {
                    checkNotNull(BitmapFactory.decodeStream(it))
                }
                try {
                    assertEquals(640, exported.width)
                    assertEquals(480, exported.height)
                    val pixel = exported.getPixel(354, 240)
                    assertTrue(Color.red(pixel) - Color.blue(pixel) > 8)
                    assertEquals(Color.red(previewPixel).toFloat(), Color.red(pixel).toFloat(), 14f)
                } finally {
                    exported.recycle()
                }
            } finally {
                context.contentResolver.delete(uri, null, null)
            }
            assertArrayEquals(original, photo.file.readBytes())
        } finally {
            library.delete(photo)
        }
    }

    @Test fun beforeAndAfterShareFramingOnImportedAndCapturedPhotos() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val input = File.createTempFile("comparison-test", ".jpg", context.cacheDir)
        val pending = library.beginCapture()
        val fixture = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        try {
            fixture.eraseColor(Color.rgb(96, 128, 160))
            input.outputStream().use { assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            input.copyTo(pending, overwrite = true)
            val imported = library.import(Uri.fromFile(input))
            try {
                val captured = library.commitCapture(pending, Film.SILVER)
                try {
                    val edit = Recipe(exposure = 1f, quarterTurns = 1, crop = CropWindow(0f, .25f, .5f, .75f))
                    for (photo in listOf(imported, captured)) {
                        val source = PhotoRenderer.decode(photo.file, 1400)
                        val before = PhotoRenderer.render(source, edit.comparisonBaseline(photo.film))
                        val after = PhotoRenderer.render(source, edit)
                        try {
                            assertEquals(16, before.width)
                            assertEquals(32, before.height)
                            assertEquals(before.width, after.width)
                            assertEquals(before.height, after.height)
                            val center = before.getPixel(8, 16)
                            assertTrue(center != after.getPixel(8, 16))
                            if (photo == captured) assertEquals(Color.red(center), Color.blue(center))
                            else assertTrue(Color.red(center) < Color.blue(center))
                        } finally {
                            before.recycle()
                            after.recycle()
                            source.recycle()
                        }
                    }
                } finally {
                    library.delete(captured)
                }
            } finally {
                library.delete(imported)
            }
        } finally {
            fixture.recycle()
            library.discardCapture(pending)
            input.delete()
        }
    }

    @Test fun decoderRejectsOversizedBuffersAndAppliesOptInSampling() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val input = File.createTempFile("export-fixture-", ".png", context.cacheDir)
        val fixture = Bitmap.createBitmap(960, 640, Bitmap.Config.ARGB_8888)
        try {
            input.outputStream().use { assertTrue(fixture.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            val budget = { 8L * 1024 * 1024 }
            val guarded = assertThrows(ExportMemoryException::class.java) {
                PhotoRenderer.decodeForExport(input, Recipe(), null, budget)
            }
            assertEquals(budget(), checkNotNull(guarded.budgetBytes))
            assertTrue(checkNotNull(guarded.estimatedBytes) > budget())
            val maxEdge = checkNotNull(guarded.suggestedMaxEdge)
            val reduced = PhotoRenderer.decodeForExport(input, Recipe(), maxEdge, budget)
            try {
                assertTrue(reduced.bitmap.width <= maxEdge)
                assertTrue(reduced.bitmap.height < fixture.height)
            } finally {
                reduced.bitmap.recycle()
            }
        } finally {
            fixture.recycle()
            input.delete()
        }
    }

    @Test fun recoveryRemovesStaleArtifactsButKeepsActiveAndOriginalFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val now = System.currentTimeMillis()
        val old = now - RecoveryPolicy.MaxAgeMillis - 10_000L
        val stale = File.createTempFile("capture-", ".jpg", context.cacheDir)
        val recent = File.createTempFile("capture-", ".jpg", context.cacheDir)
        val active = library.beginCapture()
        val original = library.commitCapture(library.beginCapture().apply { writeText("original") }, Film.CLEAN)
        val sidecar = File(original.file.parentFile, "${original.file.name}.edits")
        val orphan = File(original.file.parentFile, original.file.name.replace("_CLEAN.photo", "_AMBER.photo.edits"))
        try {
            sidecar.writeText("existing edits")
            orphan.writeText("missing original")
            for (file in listOf(stale, active, sidecar, orphan)) assertTrue(file.setLastModified(old))
            library.recoverInterruptedWork(now)
            assertTrue(!stale.exists())
            assertTrue(!orphan.exists())
            assertTrue(recent.isFile)
            assertTrue(active.isFile)
            assertEquals("original", original.file.readText())
            assertEquals("existing edits", sidecar.readText())
        } finally {
            stale.delete()
            recent.delete()
            orphan.delete()
            library.discardCapture(active)
            library.delete(original)
        }
    }

    @Test fun invalidEditFilesArePreservedUntilExplicitReplacement() {
        val library = PhotoLibrary(InstrumentationRegistry.getInstrumentation().targetContext)
        val pending = library.beginCapture().apply { writeText("original") }
        val photo = library.commitCapture(pending, Film.CLEAN)
        val sidecar = File(photo.file.parentFile, "${photo.file.name}.edits")
        val replacement = EditHistory(Recipe(exposure = .5f))
        try {
            for ((encoded, expected) in listOf(
                "4,0\nCLEAN,0.0" to SavedEditProblem.CORRUPT,
                "99,0\nfuture-format" to SavedEditProblem.UNSUPPORTED
            )) {
                sidecar.writeText(encoded)
                assertEquals(expected, assertThrows(SavedEditException::class.java) { library.loadEdits(photo) }.problem)
                assertThrows(SavedEditException::class.java) { library.exportSavedEdits(photo) }
                assertThrows(SavedEditException::class.java) { library.saveEdits(photo, replacement) }
                assertEquals(encoded, sidecar.readText())
                library.saveEdits(photo, replacement, expected)
                assertEquals(replacement.current, library.loadEdits(photo)?.current)
            }
            assertTrue(sidecar.delete())
            assertTrue(sidecar.mkdir())
            assertEquals(SavedEditProblem.UNREADABLE,
                assertThrows(SavedEditException::class.java) { library.loadEdits(photo) }.problem)
            assertThrows(SavedEditException::class.java) {
                library.saveEdits(photo, replacement, SavedEditProblem.UNREADABLE)
            }
            assertTrue(sidecar.isDirectory)
            assertEquals("original", photo.file.readText())
        } finally {
            sidecar.delete()
            library.delete(photo)
        }
    }

    @Test fun rendererAppliesSelectiveHslWithoutChangingSource() {
        val source = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, Color.RED)
        source.setPixel(1, 0, Color.BLUE)
        try {
            val recipe = Recipe(hsl = mapOf(
                com.aperture.photo.imaging.HueBand.RED to
                    com.aperture.photo.imaging.HslAdjustment(saturation = -1f)))
            val rendered = PhotoRenderer.render(source, recipe)
            try {
                assertEquals(Color.rgb(128, 128, 128), rendered.getPixel(0, 0))
                assertEquals(Color.BLUE, rendered.getPixel(1, 0))
                assertEquals(Color.RED, source.getPixel(0, 0))
            } finally { rendered.recycle() }
        } finally { source.recycle() }
    }

    @Test fun rendererAppliesMasterAndChannelCurvesToOutput() {
        val source = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, Color.rgb(128, 128, 128))
        source.setPixel(1, 0, Color.rgb(0, 0, 0))
        try {
            val recipe = Recipe(curves = RgbCurves(master = ToneCurve(midtone = 64), red = ToneCurve(midtone = 192)))
            val rendered = PhotoRenderer.render(source, recipe)
            try {
                assertEquals(Color.rgb(96, 64, 64), rendered.getPixel(0, 0))
                assertEquals(Color.BLACK, rendered.getPixel(1, 0))
                assertEquals(Color.rgb(128, 128, 128), source.getPixel(0, 0))
            } finally {
                rendered.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    @Test fun deletingPhotoWithoutSavedEditsRemovesOriginal() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val source = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLUE)
        try {
            pending.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
        } finally {
            source.recycle()
        }
        val photo = library.commitCapture(pending, Film.CLEAN)
        try {
            library.delete(photo)
            assertTrue(!photo.file.exists())
            assertTrue(!File(photo.file.parentFile, "${photo.file.name}.edits").exists())
            assertTrue(!library.all().contains(photo))
        } finally {
            photo.file.delete()
            File(photo.file.parentFile, "${photo.file.name}.edits").delete()
        }
    }

    @Test fun deletingPhotoWithSavedEditsRemovesOriginalAndHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val source = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)
        try {
            pending.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
        } finally {
            source.recycle()
        }
        val photo = library.commitCapture(pending, Film.CLEAN)
        try {
            library.saveEdits(photo, EditHistory(Recipe(photo.film)))
            assertTrue(File(photo.file.parentFile, "${photo.file.name}.edits").exists())
            library.delete(photo)
            assertTrue(!photo.file.exists())
            assertTrue(!File(photo.file.parentFile, "${photo.file.name}.edits").exists())
            assertTrue(!library.all().contains(photo))
        } finally {
            photo.file.delete()
            File(photo.file.parentFile, "${photo.file.name}.edits").delete()
        }
    }

    @Test fun originalSurvivesSavedEditsAndFullResolutionExport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val source = Bitmap.createBitmap(960, 640, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(224, 80, 23))
        try {
            pending.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
        } finally {
            source.recycle()
        }
        val bytes = pending.readBytes()
        val photo = library.commitCapture(pending, Film.SILVER)
        try {
            assertTrue(library.all().contains(photo))
            assertNull(library.loadEdits(photo))
            val originalThumbnail = library.thumbnail(photo)
            try {
                assertTrue(originalThumbnail.width > originalThumbnail.height)
            } finally {
                originalThumbnail.recycle()
            }
            val initial = Recipe(photo.film)
            val rotated = initial.copy(quarterTurns = 1, crop = CropWindow(.25f, .125f, .75f, .875f))
            val adjusted = rotated.copy(exposure = .5f)
            library.saveEdits(photo, EditHistory(initial).commit(rotated).commit(adjusted).undo())
            val reloaded = checkNotNull(PhotoLibrary(context).loadEdits(photo))
            assertEquals(rotated, reloaded.current)
            val editedThumbnail = library.thumbnail(photo)
            try {
                assertTrue(editedThumbnail.height > editedThumbnail.width)
            } finally {
                editedThumbnail.recycle()
            }
            assertEquals(initial, reloaded.undo().current)
            assertEquals(adjusted, reloaded.redo().current)
            assertEquals(listOf(photo), library.all().filter { it.file.name.startsWith(photo.file.name) })
            val uri = library.exportSavedEdits(photo)
            try {
                context.contentResolver.openInputStream(uri)!!.use {
                    val output = BitmapFactory.decodeStream(it)
                    try {
                        assertEquals(320, output.width)
                        assertEquals(720, output.height)
                        val pixel = output.getPixel(160, 360)
                        assertEquals(Color.red(pixel), Color.green(pixel))
                        assertEquals(Color.green(pixel), Color.blue(pixel))
                    } finally {
                        output.recycle()
                    }
                }
                val sidecar = File(photo.file.parentFile, "${photo.file.name}.edits")
                sidecar.writeText("invalid")
                val fallback = library.thumbnail(photo)
                try {
                    assertTrue(fallback.width > fallback.height)
                } finally {
                    fallback.recycle()
                }
                assertArrayEquals(bytes, photo.file.readBytes())
            } finally {
                context.contentResolver.delete(uri, null, null)
            }
        } finally {
            File(photo.file.parentFile, "${photo.file.name}.edits").delete()
            photo.file.delete()
        }
    }
}
