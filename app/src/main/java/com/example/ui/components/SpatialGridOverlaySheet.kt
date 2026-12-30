package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.artist.spatial.SpatialGridOverlayConfig
import com.example.ai.artist.spatial.SpatialGridResolution

/**
 * Editor-only configuration sheet for the hybrid numbered Spatial Grid overlay.
 * Changes never affect exported PNG, GIF, MP4, or SVG frames.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpatialGridOverlaySheet(
    config: SpatialGridOverlayConfig,
    onUpdate: (SpatialGridOverlayConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridOn,
                    contentDescription = "Spatial grid settings",
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Spatial Grid Overlay",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Editor guide only — never exported in frames or video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { onUpdate(config.copy(enabled = it)) },
                    modifier = Modifier.testTag("spatial_grid_enable_switch"),
                )
            }

            Text(
                text = "Grid Resolution",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpatialGridResolution.entries.forEach { res ->
                    FilterChip(
                        selected = config.resolution == res,
                        onClick = { onUpdate(config.copy(resolution = res, enabled = true)) },
                        label = { Text(res.label) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("spatial_grid_res_${res.name.lowercase()}"),
                    )
                }
            }

            ToggleRow(
                label = "Show cell numbers",
                checked = config.showCellNumbers,
                testTag = "spatial_grid_numbers_switch",
                onCheckedChange = { onUpdate(config.copy(showCellNumbers = it)) },
            )
            ToggleRow(
                label = "Show occupied cells",
                checked = config.showOccupiedCells,
                testTag = "spatial_grid_occupied_switch",
                onCheckedChange = { onUpdate(config.copy(showOccupiedCells = it)) },
            )
            ToggleRow(
                label = "Show selected region",
                checked = config.showSelectedRegion,
                testTag = "spatial_grid_selected_switch",
                onCheckedChange = { onUpdate(config.copy(showSelectedRegion = it)) },
            )
            ToggleRow(
                label = "Show object bounds",
                checked = config.showObjectBounds,
                testTag = "spatial_grid_bounds_switch",
                onCheckedChange = { onUpdate(config.copy(showObjectBounds = it)) },
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Overlay opacity (${(config.overlayOpacity * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = config.overlayOpacity,
                    onValueChange = { onUpdate(config.copy(overlayOpacity = it.coerceIn(0.15f, 1f))) },
                    valueRange = 0.15f..1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("spatial_grid_opacity_slider"),
                )
            }

            if (config.selectedCells.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${config.selectedCells.size} region cell(s) highlighted",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = { onUpdate(config.copy(selectedCells = emptySet())) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("spatial_grid_clear_selection"),
                    ) {
                        Text("Clear")
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
