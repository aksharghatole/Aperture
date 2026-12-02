package com.aperture.photo

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.aperture.photo.camera.CameraOperatingMode
import com.aperture.photo.ui.CameraOperatingModePicker
import org.junit.Rule
import org.junit.Test

class CameraOperatingModeWorkflowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun pickerStartsInIntelligentAutoAndSelectsGuidedAndPro() {
        var selected by mutableStateOf(CameraOperatingMode.INTELLIGENT_AUTO)
        compose.setContent {
            MaterialTheme {
                CameraOperatingModePicker(selected, enabled = true, onSelect = { selected = it })
            }
        }

        compose.onNodeWithText("Intelligent Auto").assertIsSelected()
        compose.onNodeWithText("Guided").performClick().assertIsSelected()
        compose.onNodeWithText("Pro").performClick().assertIsSelected()
    }
}
