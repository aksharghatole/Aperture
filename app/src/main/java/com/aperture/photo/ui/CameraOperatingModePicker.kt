package com.aperture.photo.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aperture.photo.camera.CameraOperatingMode

@Composable
internal fun CameraOperatingModePicker(
    selected: CameraOperatingMode,
    enabled: Boolean,
    onSelect: (CameraOperatingMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CameraOperatingMode.entries.forEach { choice ->
            FilterChip(selected = selected == choice, enabled = enabled, onClick = { onSelect(choice) },
                label = { Text(choice.title) })
        }
    }
}
