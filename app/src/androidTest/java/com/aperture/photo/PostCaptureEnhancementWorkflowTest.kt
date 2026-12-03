package com.aperture.photo

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.aperture.photo.imaging.Film
import com.aperture.photo.library.PhotoLibrary
import com.aperture.photo.ui.EditorScreen
import com.aperture.photo.ui.PhotoOperations
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class PostCaptureEnhancementWorkflowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun directReviewOpensTheReversibleEnhancementDialog() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val library = PhotoLibrary(context)
        val pending = library.beginCapture()
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(88, 104, 120))
        pending.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        val photo = library.commitCapture(pending, Film.CLEAN)
        val operations = PhotoOperations(context.applicationContext as Application)
        val consumed = AtomicBoolean(false)
        try {
            compose.setContent {
                MaterialTheme {
                    EditorScreen(photo, operations, back = {}, onDeleted = {},
                        startWithAutoEnhance = true, onAutoEnhancePromptConsumed = { consumed.set(true) })
                }
            }
            compose.waitUntil(10_000) {
                consumed.get() && compose.onAllNodesWithText("Auto enhance").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Auto enhance").assertExists()
            compose.onNodeWithText("Cancel").performClick()
            compose.onNodeWithText("Auto enhance").assertDoesNotExist()
        } finally {
            compose.runOnIdle { library.delete(photo) }
            bitmap.recycle()
        }
    }
}
