package com.aperture.photo

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.aperture.photo.camera.HdrState
import com.aperture.photo.ui.HdrControl
import org.junit.Rule
import org.junit.Test

class HdrControlTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyOffersHdrWithSupportAndCanExitWhilePreviewStarts() {
        val state = mutableStateOf(HdrState())
        val ready = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                HdrControl(state.value, ready.value, enabled = true) { active ->
                    ready.value = false
                    state.value = state.value.copy(active = active)
                }
            }
        }

        val toggle = compose.onNodeWithContentDescription("HDR capture")
        toggle.assertDoesNotExist()
        compose.runOnIdle { state.value = HdrState(available = true) }
        toggle.assertIsOff().assertIsNotEnabled()
        compose.runOnIdle { ready.value = true }
        toggle.performClick().assertIsOn()
        toggle.performClick().assertIsOff()
    }

    @Test fun showsFallbackMessageEvenIfHdrIsUnavailable() {
        val message = "HDR preview did not start. Standard camera restored."
        compose.setContent {
            MaterialTheme { HdrControl(HdrState(message = message), ready = true, enabled = true) {} }
        }
        compose.onNodeWithText(message).assertExists()
        compose.onNodeWithContentDescription("HDR capture").assertDoesNotExist()
    }
}
