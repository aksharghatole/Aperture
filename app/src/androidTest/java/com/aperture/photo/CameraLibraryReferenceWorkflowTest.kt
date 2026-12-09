package com.aperture.photo

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aperture.photo.imaging.CropWindow
import com.aperture.photo.imaging.EditHistory
import com.aperture.photo.imaging.Film
import com.aperture.photo.imaging.Recipe
import com.aperture.photo.ui.CameraReferenceState
import com.aperture.photo.ui.PhotoOperations
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraLibraryReferenceWorkflowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun libraryReferenceUsesSavedEditsAndRetainsTheSelectionWhenPickerIsCancelled() {
        val provider = compose.runOnIdle { ViewModelProvider(compose.activity) }
        val operations = compose.runOnIdle { provider[PhotoOperations::class.java] }
        val reference = compose.runOnIdle { provider[CameraReferenceState::class.java] }
        val library = operations.library
        val temporary = library.beginCapture()
        val source = Bitmap.createBitmap(160, 100, Bitmap.Config.ARGB_8888)
        val photo = try {
            source.eraseColor(Color.rgb(192, 83, 110))
            temporary.outputStream().use { check(source.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            library.commitCapture(temporary, Film.CLEAN)
        } finally {
            library.discardCapture(temporary)
            source.recycle()
        }

        try {
            val originalBytes = photo.file.readBytes()
            val saved = Recipe(film = Film.SILVER, quarterTurns = 1, crop = CropWindow(0f, 0f, 1f, .5f))
            library.saveEdits(photo, EditHistory(Recipe(Film.CLEAN)).commit(saved))
            compose.runOnIdle { operations.libraryChanged() }

            compose.onNodeWithText("Reference").performClick()
            compose.onNodeWithText("Choose from Aperture Library").performClick()
            compose.onNodeWithText("Choose reference").assertIsDisplayed()
            val photoLabel = "Photo 1, ${Film.CLEAN.title}"
            compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription(photoLabel).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription(photoLabel).performClick()

            compose.waitUntil(10_000) {
                compose.onAllNodesWithContentDescription("Current reference").fetchSemanticsNodes().isNotEmpty()
            }
            val overlay = compose.runOnIdle {
                assertNotNull(reference.matchImage)
                val image = checkNotNull(reference.image)
                assertEquals(100, image.width)
                assertEquals(80, image.height)
                val pixel = image.asAndroidBitmap().getPixel(40, 40)
                assertEquals(Color.red(pixel), Color.green(pixel))
                assertEquals(Color.green(pixel), Color.blue(pixel))
                image
            }
            compose.onNodeWithText("Choose from Aperture Library").performClick()
            compose.onNodeWithText("‹ Camera").performClick()
            compose.onNodeWithContentDescription("Current reference").assertIsDisplayed()
            compose.runOnIdle { assertSame(overlay, reference.image) }
            assertArrayEquals(originalBytes, photo.file.readBytes())
        } finally {
            library.delete(photo)
        }
    }
}
