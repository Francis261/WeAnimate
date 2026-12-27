package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ProjectData
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Dialog for converting selected timeline frames or the full animation into a reusable
 * asset (saved in My Assets and optionally exported as a shareable `.weasset.json` file),
 * with a prominent Remove Background toggle.
 */
@Composable
fun SaveFramesAsAssetDialog(
    title: String,
    subtitle: String,
    defaultName: String,
    initialRemoveBg: Boolean = true,
    onDismiss: () -> Unit,
    onSaveAsset: (name: String, removeBackground: Boolean, exportFile: Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(defaultName) }
    var removeBg by remember { mutableStateOf(initialRemoveBg) }
    var alsoExportFile by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesomeMotion, contentDescription = null, tint = BrandPink, modifier = Modifier.size(22.dp))
                Column {
                    Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, color = TextSecondary, fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Asset Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("frames_asset_name_input"),
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (removeBg) Color(0xFF00E5A3).copy(alpha = 0.6f) else StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { removeBg = !removeBg }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Remove Background", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (removeBg) "Saves without background fill so it layers transparently"
                                else "Includes canvas background metadata",
                                color = TextSecondary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        Switch(
                            checked = removeBg,
                            onCheckedChange = { removeBg = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF00E5A3), checkedThumbColor = Color(0xFF081410)),
                            modifier = Modifier.testTag("frames_asset_remove_bg_switch"),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (alsoExportFile) OnionPrevBlue.copy(alpha = 0.6f) else StudioOutline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { alsoExportFile = !alsoExportFile }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Also Export File (.weasset)", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Share or import this animation asset in another project",
                                color = TextSecondary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                            )
                        }
                        Switch(
                            checked = alsoExportFile,
                            onCheckedChange = { alsoExportFile = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = OnionPrevBlue),
                            modifier = Modifier.testTag("frames_asset_export_file_switch"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveAsset(name.trim().ifEmpty { defaultName }, removeBg, alsoExportFile) },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                modifier = Modifier.testTag("frames_asset_confirm_btn"),
            ) {
                Text(if (alsoExportFile) "Save & Export" else "Save Asset", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}

/**
 * Dialog for copying or moving currently lassoed/selected strokes to any Layer & Frame.
 */
@Composable
fun CopyMoveSelectionDialog(
    project: ProjectData,
    selectedCount: Int,
    initialLayerIndex: Int,
    initialFrameIndex: Int,
    initialMoveMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (targetLayerIndex: Int, targetFrameIndex: Int, move: Boolean) -> Unit,
) {
    var moveMode by remember { mutableStateOf(initialMoveMode) }
    var targetLayerIdx by remember { mutableIntStateOf(initialLayerIndex.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))) }
    var targetFrameIdx by remember { mutableIntStateOf(initialFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (moveMode) Icons.Rounded.DriveFileMove else Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = if (moveMode) Color(0xFFFFD166) else OnionPrevBlue,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    if (moveMode) "Move $selectedCount Selected Item${if (selectedCount == 1) "" else "s"}"
                    else "Copy $selectedCount Selected Item${if (selectedCount == 1) "" else "s"}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = !moveMode,
                        onClick = { moveMode = false },
                        label = { Text("Copy To") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OnionPrevBlue.copy(alpha = 0.22f),
                            selectedLabelColor = OnionPrevBlue,
                        ),
                        modifier = Modifier.weight(1f).testTag("sel_dialog_mode_copy"),
                    )
                    FilterChip(
                        selected = moveMode,
                        onClick = { moveMode = true },
                        label = { Text("Move To") },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFFD166).copy(alpha = 0.22f),
                            selectedLabelColor = Color(0xFFFFD166),
                        ),
                        modifier = Modifier.weight(1f).testTag("sel_dialog_mode_move"),
                    )
                }

                Text("Target Layer", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    project.layers.forEachIndexed { idx, layer ->
                        val active = idx == targetLayerIdx
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) BrandPink.copy(alpha = 0.24f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (active) BrandPink else StudioOutline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { targetLayerIdx = idx }
                                .testTag("sel_target_layer_$idx"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Layers, contentDescription = null, tint = if (active) BrandPink else TextSecondary, modifier = Modifier.size(13.dp))
                                Text(layer.name, fontSize = 11.sp, color = if (active) Color.White else TextSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Target Frame", fontSize = 11.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                        Text("F${targetFrameIdx + 1} / ${project.frameCount}", fontSize = 11.sp, fontFamily = MonoFontFamily, color = BrandPink, fontWeight = FontWeight.Bold)
                    }
                    if (project.frameCount > 1) {
                        Slider(
                            value = targetFrameIdx.toFloat(),
                            onValueChange = { targetFrameIdx = it.roundToInt().coerceIn(0, project.frameCount - 1) },
                            valueRange = 0f..(project.frameCount - 1).toFloat(),
                            steps = (project.frameCount - 2).coerceAtLeast(0),
                            colors = SliderDefaults.colors(
                                thumbColor = BrandPink,
                                activeTrackColor = BrandPink,
                                inactiveTrackColor = StudioSurfaceHigh,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("sel_target_frame_slider"),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { targetFrameIdx = (targetFrameIdx - 1).coerceAtLeast(0) },
                            enabled = targetFrameIdx > 0,
                            border = BorderStroke(1.dp, StudioOutline),
                            modifier = Modifier.weight(1f),
                        ) { Text("Prev", fontSize = 11.sp, color = TextPrimary) }
                        OutlinedButton(
                            onClick = { targetFrameIdx = (targetFrameIdx + 1).coerceAtMost((project.frameCount - 1).coerceAtLeast(0)) },
                            enabled = targetFrameIdx < project.frameCount - 1,
                            border = BorderStroke(1.dp, StudioOutline),
                            modifier = Modifier.weight(1f),
                        ) { Text("Next", fontSize = 11.sp, color = TextPrimary) }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(targetLayerIdx, targetFrameIdx, moveMode) },
                colors = ButtonDefaults.buttonColors(containerColor = if (moveMode) Color(0xFFFFD166) else OnionPrevBlue),
                modifier = Modifier.testTag("sel_dialog_confirm_btn"),
            ) {
                Text(
                    if (moveMode) "Move to F${targetFrameIdx + 1}" else "Copy to F${targetFrameIdx + 1}",
                    color = Color(0xFF0E1017),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        },
    )
}
