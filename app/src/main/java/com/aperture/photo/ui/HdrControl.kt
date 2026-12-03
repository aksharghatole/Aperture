package com.aperture.photo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.aperture.photo.camera.HdrState

@Composable
internal fun HdrControl(state: HdrState, ready: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    if (state.available) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("HDR capture", style = MaterialTheme.typography.titleSmall)
                Text(if (state.active) "Device HDR is on. Live guidance and camera controls are limited."
                    else "Uses this camera’s HDR processing for still photos.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = state.active, enabled = enabled && (ready || state.active),
                onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = "HDR capture" })
        }
    }
    state.message?.let {
        Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall)
    }
}
