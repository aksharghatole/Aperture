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
import com.aperture.photo.camera.CreativeIntention

@Composable
internal fun CreativeIntentionPicker(
    selected: CreativeIntention,
    enabled: Boolean,
    onSelect: (CreativeIntention) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CreativeIntention.entries.forEach { choice ->
            FilterChip(selected = selected == choice, enabled = enabled,
                onClick = { onSelect(choice) }, label = { Text(choice.title) })
        }
    }
}
