package com.aperture.photo

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.aperture.photo.camera.CreativeIntention
import com.aperture.photo.ui.CreativeIntentionPicker
import org.junit.Rule
import org.junit.Test

class CreativeIntentionWorkflowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pickerDefaultsToNaturalAndAllowsExplicitPortraitAndAnalogSelection() {
        compose.setContent {
            var selected by remember { mutableStateOf(CreativeIntention.NATURAL) }
            MaterialTheme {
                CreativeIntentionPicker(selected, enabled = true, onSelect = { selected = it })
            }
        }

        compose.onNodeWithText("Natural").assertIsSelected()
        compose.onNodeWithText("Portrait").performScrollTo()
        compose.onNodeWithText("Portrait").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Portrait").assertIsSelected()
        compose.onNodeWithText("Analog").performScrollTo()
        compose.onNodeWithText("Analog").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Analog").assertIsSelected()
    }
}
