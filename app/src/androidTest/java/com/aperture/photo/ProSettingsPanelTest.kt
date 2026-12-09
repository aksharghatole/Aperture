package com.aperture.photo

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.aperture.photo.camera.CameraCapabilities
import com.aperture.photo.camera.ManualExposure
import com.aperture.photo.camera.ManualExposureRange
import com.aperture.photo.camera.ProCapabilities
import com.aperture.photo.camera.ProControlState
import com.aperture.photo.camera.ProAdjustmentIntent
import com.aperture.photo.camera.ProShotAdjustment
import com.aperture.photo.camera.ProShotAdvice
import com.aperture.photo.camera.ProWhiteBalance
import com.aperture.photo.camera.ShootingMode
import com.aperture.photo.ui.ProSettingsPanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProSettingsPanelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun manualExposureShowsTheRequestedIsoAndShutterControls() {
        val capabilities = CameraCapabilities(pro = ProCapabilities(
            exposure = ManualExposureRange(100..1600, 125_000L..1_000_000_000L)))
        var state by mutableStateOf(ProControlState())
        compose.setContent {
            MaterialTheme {
                ProSettingsPanel(capabilities, state, null, ShootingMode.STREET, enabled = true,
                    manualExposureAllowed = true, lastCapture = null, submit = { state = ProControlState(it) })
            }
        }
        compose.onNodeWithText("Start with 1/60 s · ISO 100").performClick()
        compose.onNodeWithContentDescription("ISO").assertIsDisplayed()
        compose.onNodeWithContentDescription("Shutter speed").assertIsDisplayed()
        compose.onNodeWithText("White balance").assertDoesNotExist()
        compose.onNodeWithText("Manual focus").assertDoesNotExist()
        compose.runOnIdle { assertEquals(ManualExposure(100, 16_666_667L), state.settings.exposure) }
    }

    @Test fun onlyTheActiveLensPresetsCanBeSelected() {
        val capabilities = CameraCapabilities(pro = ProCapabilities(whiteBalance = listOf(ProWhiteBalance.DAYLIGHT)))
        var state by mutableStateOf(ProControlState())
        compose.setContent {
            MaterialTheme {
                ProSettingsPanel(capabilities, state, null, ShootingMode.STREET, enabled = true,
                    manualExposureAllowed = true, lastCapture = null, submit = { state = ProControlState(it) })
            }
        }
        compose.onNodeWithText("Shade").assertDoesNotExist()
        compose.onNodeWithText("Daylight").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(ProWhiteBalance.DAYLIGHT, state.settings.whiteBalance) }
        compose.onNodeWithText("Auto").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(null, state.settings.whiteBalance) }
    }

    @Test fun shotCheckShowsTheTargetAndOnlyAppliesItOnTapWhenControlsAreEnabled() {
        val target = ProShotAdjustment.Compensation(ProAdjustmentIntent.HIGHLIGHTS, -1, -1f / 3)
        val hint = "Bright areas are near white in the preview."
        var enabled by mutableStateOf(false)
        var submitted: ProShotAdjustment? = null
        compose.setContent {
            MaterialTheme {
                ProSettingsPanel(null, ProControlState(), null, ShootingMode.STREET, enabled,
                    manualExposureAllowed = false, lastCapture = null, submit = {},
                    shotAdvice = ProShotAdvice(lightHint = hint, adjustment = target),
                    applyShotAdvice = { submitted = it })
            }
        }
        compose.onNodeWithText(hint).assertIsDisplayed()
        compose.onNodeWithText("Protect highlights", substring = true).assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(null, submitted)
            enabled = true
        }
        compose.onNodeWithText("Protect highlights", substring = true).performClick()
        compose.runOnIdle { assertEquals(target, submitted) }
    }
}
