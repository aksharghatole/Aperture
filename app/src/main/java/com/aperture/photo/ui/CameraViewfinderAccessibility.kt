package com.aperture.photo.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

internal fun cameraCenterFocusAvailable(
    ready: Boolean,
    aligningReference: Boolean,
    markingSubject: Boolean,
    manualFocusActive: Boolean,
    proUpdating: Boolean,
    autofocusSupported: Boolean
): Boolean = ready && !aligningReference && !markingSubject &&
    !manualFocusActive && !proUpdating && autofocusSupported

/**
 * Gives the gesture-only camera preview a keyboard/screen-reader focus action.
 * The visual tap-to-focus gesture remains available for touch users.
 */
internal fun Modifier.cameraViewfinderAccessibility(
    focusAvailable: Boolean,
    onFocus: () -> Unit
): Modifier = semantics {
    contentDescription = "Camera viewfinder"
    stateDescription = if (focusAvailable) "Ready. Activate to focus center." else "Focus unavailable"
    onClick(label = "Focus center") {
        if (focusAvailable) {
            onFocus()
            true
        } else {
            false
        }
    }
}
