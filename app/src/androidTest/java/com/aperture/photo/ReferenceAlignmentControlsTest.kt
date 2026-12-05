package com.aperture.photo

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.aperture.photo.camera.ReferenceAlignment
import com.aperture.photo.camera.ReferencePerspective
import com.aperture.photo.ui.ReferenceAlignmentControls
import com.aperture.photo.ui.CameraReferenceOverlay
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReferenceAlignmentControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun drawsPerspectiveCorrectionInReferenceCoordinates() {
        val source = Bitmap.createBitmap(100, 60, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK)
        for (y in 49..52) for (x in 86..89) source.setPixel(x, y, Color.WHITE)
        val image = source.asImageBitmap()
        compose.setContent {
            CameraReferenceOverlay(image,
                ReferenceAlignment.of(0f, 0f, 1f, perspective = ReferencePerspective(.18f, .18f)),
                opacity = 1f, modifier = Modifier.size(160.dp, 96.dp).testTag("projectedReference"))
        }
        val rendered = compose.onNodeWithTag("projectedReference").captureToImage().asAndroidBitmap()
        fun redAt(u: Float, v: Float) =
            Color.red(rendered.getPixel((u * rendered.width).toInt(), (v * rendered.height).toInt()))
        assertTrue(redAt(.835f, .81f) > 220)
        assertTrue(redAt(.88f, .85f) < 30)
    }

    @Test fun overlayRotatesClockwiseAroundItsTranslatedCenter() {
        val source = Bitmap.createBitmap(100, 60, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK)
        for (y in 18..25) for (x in 68..75) source.setPixel(x, y, Color.WHITE)
        val image = source.asImageBitmap()
        compose.setContent {
            CameraReferenceOverlay(image, ReferenceAlignment.of(.07f, .10f, 1f, 30f), opacity = 1f,
                modifier = Modifier.size(160.dp, 96.dp).testTag("reference"))
        }
        val rendered = compose.onNodeWithTag("reference").captureToImage().asAndroidBitmap()
        fun redAt(u: Float, v: Float) =
            Color.red(rendered.getPixel((u * rendered.width).toInt(), (v * rendered.height).toInt()))
        assertTrue(redAt(.80f, .67f) > 220)
        assertTrue(redAt(.79f, .47f) < 30)
    }

    @Test fun exposesUncertaintyAndAllowsExitDuringComparison() {
        val aligning = mutableStateOf(true)
        val matching = mutableStateOf(false)
        val status = mutableStateOf<String?>("Several alignments look similar. Align manually.")
        compose.setContent {
            MaterialTheme {
                if (aligning.value) ReferenceAlignmentControls(
                    canMatch = true,
                    enabled = true,
                    matching = matching.value,
                    status = status.value,
                    onMatch = {
                        status.value = null
                        matching.value = true
                    },
                    onReset = {},
                    onDone = { aligning.value = false }
                )
            }
        }
        compose.onNodeWithText("Several alignments look similar. Align manually.").assertExists()
        compose.onNodeWithText("Match overlay").performClick().assertIsNotEnabled()
        compose.onNodeWithText("Comparing the viewfinder…").assertExists()
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Comparing the viewfinder…").assertDoesNotExist()
    }
}
