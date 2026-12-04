package com.aperture.photo

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.aperture.photo.ui.ReferenceAlignmentControls
import org.junit.Rule
import org.junit.Test

class ReferenceAlignmentControlsTest {
    @get:Rule val compose = createComposeRule()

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
