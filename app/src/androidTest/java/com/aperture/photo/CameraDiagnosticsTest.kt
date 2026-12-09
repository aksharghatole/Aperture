package com.aperture.photo

import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aperture.photo.camera.DiagnosticJpeg
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraDiagnosticsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun canCopyNotRunChecksAndReturnToTheCamera() {
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Diagnostics").performClick()
        compose.onNodeWithText("Start camera check").assertIsDisplayed()
        compose.onNodeWithText("Copy report").performScrollTo().performClick()
        compose.onNodeWithText("Report copied. Paste it into your chat.").performScrollTo().assertIsDisplayed()
        compose.runOnIdle {
            val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
            val clip = checkNotNull(clipboard.primaryClip)
            assertEquals("text/plain", clip.description.getMimeType(0))
            val report = clip.getItemAt(0).text.toString()
            assertTrue(report.contains("Live preview: Not run"))
            assertTrue(report.contains("JPEG capture: Not run"))
            assertNull(clip.getItemAt(0).uri)
        }
        compose.onNodeWithText("Back").performScrollTo().performClick()
        compose.onNodeWithText("Aperture").assertIsDisplayed()
    }

    @Test fun verifiesJpegDimensionsAndRejectsOtherFiles() {
        val file = File.createTempFile("verify-diagnostic-", ".jpg", compose.activity.cacheDir)
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        try {
            assertNull(DiagnosticJpeg.read(file))
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            assertEquals(DiagnosticJpeg(800, 600), DiagnosticJpeg.read(file))
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            assertNull(DiagnosticJpeg.read(file))
        } finally {
            bitmap.recycle()
            file.delete()
        }
    }
}
