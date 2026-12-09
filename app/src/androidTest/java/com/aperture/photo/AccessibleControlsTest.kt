package com.aperture.photo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aperture.photo.ui.LabeledEditSlider
import com.aperture.photo.ui.CurveSlider
import com.aperture.photo.ui.ScreenHeader
import kotlin.math.roundToInt
import org.junit.Rule
import org.junit.Test

class AccessibleControlsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun largeTextHeaderKeepsBackAndActionsAccessible() {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                MaterialTheme {
                    Column(Modifier.width(200.dp)) {
                        ScreenHeader("Darkroom", "Library", {}) {
                            TextButton(onClick = {}) { Text("Enhance") }
                            TextButton(onClick = {}) { Text("Export original") }
                            TextButton(onClick = {}) { Text("Share") }
                            TextButton(onClick = {}) { Text("More") }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("‹ Library").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("Enhance").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("Export original").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("Share").assertHasClickAction().assertIsDisplayed()
        compose.onNodeWithText("More").assertHasClickAction().assertIsDisplayed()
    }

    @Test fun adjustmentHasLabelAndAccessibleProgressAction() {
        compose.setContent {
            MaterialTheme {
                var value by remember { mutableFloatStateOf(0f) }
                LabeledEditSlider("Exposure", value, -2f..2f, { value = it }, {})
            }
        }
        val slider = compose.onNodeWithContentDescription("Exposure")
        slider.assertIsDisplayed()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.onNodeWithText("Exposure · " + String.format(java.util.Locale.getDefault(), "%.2f", 1f))
            .assertIsDisplayed()
    }

    @Test fun curveSlidersExposeChannelValueAndProgressAction() {
        compose.setContent {
            MaterialTheme {
                var value by remember { mutableFloatStateOf(128f) }
                CurveSlider("Midtone", value.roundToInt()) { value = it.toFloat() }
            }
        }
        val slider = compose.onNodeWithContentDescription("Midtone")
        slider.assertIsDisplayed()
        slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "128"))
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(200f) }
        compose.onNodeWithContentDescription("Midtone")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "200"))
        compose.onNodeWithText("Midtone 200").assertIsDisplayed()
    }
}
