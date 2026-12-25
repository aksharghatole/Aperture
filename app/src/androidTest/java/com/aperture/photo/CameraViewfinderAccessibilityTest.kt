package com.aperture.photo

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.aperture.photo.ui.cameraViewfinderAccessibility
import com.aperture.photo.ui.cameraCenterFocusAvailable
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CameraViewfinderAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun exposesCenterFocusAsAnAccessibleAction() {
        var focused = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.cameraViewfinderAccessibility(focusAvailable = true) { focused++ })
            }
        }
        val preview = compose.onNodeWithContentDescription("Camera viewfinder")
        preview.assert(SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription, "Ready. Activate to focus center."
        ))
        preview.assertHasClickAction()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(1, focused) }
    }

    @Test fun unavailableFocusDoesNotInvokeCameraAction() {
        var focused = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.cameraViewfinderAccessibility(focusAvailable = false) { focused++ })
            }
        }
        val preview = compose.onNodeWithContentDescription("Camera viewfinder")
        preview.assert(SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription, "Focus unavailable"
        ))
        preview.performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(0, focused) }
    }
}
