package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BrandPink
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary

@Composable
fun LayerCleanupDialog(
    activeLayerName: String,
    canMergeDown: Boolean,
    visibleLayerCount: Int,
    currentFrameIndex: Int,
    onMergeDown: () -> Unit,
    onFlattenVisible: () -> Unit,
    onSpreadFrameToAll: () -> Unit,
    onTrimBlankTail: () -> Unit,
    onExportContactSheet: () -> Unit,
    onBatchExport: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 520.dp, horizontalPadding = 16.dp)
                .testTag("layer_cleanup_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = BrandPink)
                        Column {
                            Text("Layer & Timeline Actions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("Active: $activeLayerName · F${currentFrameIndex + 1}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                CleanupActionRow(
                    title = "Merge Layer Down",
                    subtitle = if (canMergeDown) "Combine \"$activeLayerName\" into the layer directly below" else "Select a layer above the bottom layer",
                    icon = Icons.Rounded.VerticalAlignBottom,
                    enabled = canMergeDown,
                    testTag = "cleanup_merge_down",
                    onClick = { onMergeDown(); onDismiss() },
                )
                CleanupActionRow(
                    title = "Flatten Visible Layers",
                    subtitle = "Merge all $visibleLayerCount visible layers into one clean layer",
                    icon = Icons.Rounded.Layers,
                    enabled = visibleLayerCount > 1,
                    testTag = "cleanup_flatten",
                    onClick = { onFlattenVisible(); onDismiss() },
                )
                CleanupActionRow(
                    title = "Spread F${currentFrameIndex + 1} Across All Frames",
                    subtitle = "Hold this prop or background across the whole timeline",
                    icon = Icons.Rounded.DynamicFeed,
                    testTag = "cleanup_spread_all",
                    onClick = { onSpreadFrameToAll(); onDismiss() },
                )
                CleanupActionRow(
                    title = "Trim Blank Tail Frames",
                    subtitle = "Remove unused empty frames at the end of the timeline",
                    icon = Icons.Rounded.LayersClear,
                    testTag = "cleanup_trim_tail",
                    onClick = { onTrimBlankTail(); onDismiss() },
                )

                HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 2.dp))

                CleanupActionRow(
                    title = "Export Contact Sheet PNG",
                    subtitle = "Save a numbered filmstrip poster with timecodes",
                    icon = Icons.Rounded.GridOn,
                    accent = OnionPrevBlue,
                    testTag = "export_contact_sheet",
                    onClick = onExportContactSheet,
                )
                CleanupActionRow(
                    title = "Quick Batch Export (Sheet + GIF)",
                    subtitle = "Render a contact sheet and looping GIF back-to-back",
                    icon = Icons.Rounded.AutoAwesomeMotion,
                    accent = BrandPink,
                    testTag = "batch_export_button",
                    onClick = onBatchExport,
                )
            }
        }
    }
}

@Composable
private fun CleanupActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    enabled: Boolean = true,
    accent: Color = Color.White,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh.copy(alpha = if (enabled) 1f else 0.45f),
        border = BorderStroke(1.dp, StudioOutline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = if (enabled) accent else TextSecondary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = if (enabled) Color.White else TextSecondary)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}
