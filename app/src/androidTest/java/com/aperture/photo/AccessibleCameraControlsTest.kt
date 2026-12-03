package com.aperture.photo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aperture.photo.camera.CompositionCue
import com.aperture.photo.ui.CameraFramingHint
import com.aperture.photo.ui.CameraShutterBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccessibleCameraControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun narrowLandscapePanelWithLargeTextKeepsShutterLibraryAndFlipReachable() {
        val countdown = mutableStateOf<Int?>(null)
        var opened = 0
        var flipped = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                MaterialTheme {
                    Column(Modifier.width(150.dp)) {
                        CameraShutterBar(ready = true, busy = false, shutterEnabled = true,
                            steadyArmed = false, countdown = countdown.value, canFlip = true, flipEnabled = true,
                            onOpenLibrary = { opened++ }, onShutter = {
                                countdown.value = if (countdown.value == null) 3 else null
                            }, onFlip = { flipped++ })
                    }
                }
            }
        }
        val library = compose.onNodeWithText("Photos").assertHasClickAction().assertIsDisplayed()
        val flip = compose.onNodeWithText("Flip").assertHasClickAction().assertIsDisplayed()
        val shutter = compose.onNodeWithContentDescription("Shutter").assertHasClickAction().assertIsDisplayed()
        val minPixels = with(compose.density) { 48.dp.toPx() }
        for (node in listOf(library, flip, shutter)) {
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue("Action must be at least 48dp wide", bounds.width >= minPixels - 1f)
            assertTrue("Action must be at least 48dp high", bounds.height >= minPixels - 1f)
        }
        library.performClick()
        flip.performClick()
        shutter.performClick()
        compose.onNodeWithContentDescription("Cancel timer").assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "3 seconds remaining"))
            .performClick()
        compose.onNodeWithContentDescription("Shutter").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, opened); assertEquals(1, flipped) }
    }

    @Test fun veryNarrowPanelStacksActionsWithoutHidingShutter() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(120.dp)) {
                    CameraShutterBar(ready = true, busy = false, shutterEnabled = true,
                        steadyArmed = true, countdown = null, canFlip = true, flipEnabled = true,
                        onOpenLibrary = {}, onShutter = {}, onFlip = {})
                }
            }
        }
        compose.onNodeWithText("Photos").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("Flip").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithContentDescription("Cancel auto capture").assertHasClickAction().assertIsDisplayed()
    }

    @Test fun autoCountdownKeepsTheSameAccessibleCancelAction() {
        val armed = mutableStateOf(true)
        val counting = mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                CameraShutterBar(ready = true, busy = false, shutterEnabled = true,
                    steadyArmed = armed.value, countdown = null, canFlip = false, flipEnabled = false,
                    onOpenLibrary = {}, onShutter = { armed.value = false }, onFlip = {},
                    steadyCountdown = counting.value)
            }
        }
        val cancel = compose.onNodeWithContentDescription("Cancel auto capture")
        cancel.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Armed"))
        compose.runOnIdle { counting.value = true }
        cancel.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 second remaining"))
            .performClick()
        compose.onNodeWithContentDescription("Shutter").assertHasClickAction()
    }

    @Test fun visualFrameChangesDoNotChangeStableScreenReaderHint() {
        val visual = mutableStateOf("Rotate clockwise · 9°")
        val cue = mutableStateOf<CompositionCue?>(CompositionCue.CLOCKWISE)
        compose.setContent {
            MaterialTheme {
                CameraFramingHint(visual.value, screenReaderActive = true, announcedCue = cue.value,
                    announceStatus = false)
            }
        }
        val stable = compose.onNodeWithContentDescription("Rotate clockwise")
        stable.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText("Rotate clockwise · 9°").assertDoesNotExist()
        compose.runOnIdle { visual.value = "Rotate clockwise · 10°" }
        stable.assertExists()
        compose.onNodeWithText("Rotate clockwise · 10°").assertDoesNotExist()
        compose.runOnIdle { cue.value = null }
        stable.assertDoesNotExist()
        compose.onNodeWithContentDescription("No stable framing cue. Use the shooting coach for guidance.").assertExists()
    }
}
