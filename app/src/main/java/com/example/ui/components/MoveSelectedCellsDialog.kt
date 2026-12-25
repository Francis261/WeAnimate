package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.ProjectData
import com.example.engine.TimelineCellRef
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Dialog triggered when the user double-taps one or more timeline frames and taps
 * the Move Selected Frames icon. Lets them choose any target layer row, starting
 * frame position, pack vs keep-column placement, and Move vs Copy mode.
 */
@Composable
fun MoveSelectedCellsDialog(
    project: ProjectData,
    selectedCells: Set<TimelineCellRef>,
    initialTargetLayer: Int,
    onConfirm: (targetLayer: Int, startFrame: Int, packContiguously: Boolean, copyMode: Boolean) -> Unit,
    onClearCells: () -> Unit,
    onDismiss: () -> Unit,
) {
    var targetLayer by remember { mutableIntStateOf(initialTargetLayer.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))) }
    var startFrame by remember { mutableIntStateOf((selectedCells.minOfOrNull { it.frameIndex } ?: 0).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))) }
    var packContiguously by remember { mutableStateOf(true) }
    var copyMode by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth().testTag("move_cells_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                        contentDescription = null,
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Move ${selectedCells.size} Selected Frame${if (selectedCells.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        val summary = selectedCells
                            .sortedWith(compareBy({ it.layerIndex }, { it.frameIndex }))
                            .take(4)
                            .joinToString(", ") { ref ->
                                val lName = project.layers.getOrNull(ref.layerIndex)?.name?.take(8) ?: "L${ref.layerIndex + 1}"
                                "$lName F${ref.frameIndex + 1}"
                            } + if (selectedCells.size > 4) "…" else ""
                        Text(
                            text = summary,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = MonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Target Layer Row selector
                Text(
                    text = "TARGET TIMELINE ROW",
                    color = TextSecondary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    project.layers.indices.reversed().forEach { lIdx ->
                        val layer = project.layers[lIdx]
                        val active = targetLayer == lIdx
                        Surface(
                            onClick = { targetLayer = lIdx },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) OnionPrevBlue.copy(alpha = 0.2f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (active) OnionPrevBlue else StudioOutline),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("move_target_layer_$lIdx"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Layers,
                                    contentDescription = null,
                                    tint = if (active) OnionPrevBlue else TextSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = layer.name,
                                    color = if (active) Color.White else TextPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                if (active) {
                                    Text(
                                        text = "TARGET",
                                        color = OnionPrevBlue,
                                        fontSize = 9.5.sp,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Pack vs Keep original frame column
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pack starting at frame", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (packContiguously) "Places frames side-by-side at F${startFrame + 1}" else "Keeps each frame's original column",
                            color = TextSecondary,
                            fontSize = 10.5.sp,
                        )
                    }
                    Switch(
                        checked = packContiguously,
                        onCheckedChange = { packContiguously = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = OnionPrevBlue),
                    )
                }

                if (packContiguously) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val maxStart = project.frameCount
                        for (fIdx in 0..maxStart) {
                            val selected = startFrame == fIdx
                            Surface(
                                onClick = { startFrame = fIdx },
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) Color(0xFFFFD166).copy(alpha = 0.24f) else StudioSurfaceHighest,
                                border = BorderStroke(1.dp, if (selected) Color(0xFFFFD166) else StudioOutline),
                                modifier = Modifier.heightIn(min = 42.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(
                                        text = if (fIdx == maxStart) "End" else "F${fIdx + 1}",
                                        color = if (selected) Color(0xFFFFD166) else TextSecondary,
                                        fontSize = 11.5.sp,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                // Move vs Copy toggle chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = { copyMode = false },
                        shape = RoundedCornerShape(10.dp),
                        color = if (!copyMode) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                        border = BorderStroke(1.dp, if (!copyMode) BrandPink else StudioOutline),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, tint = if (!copyMode) BrandPink else TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Move", color = if (!copyMode) BrandPink else TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                    Surface(
                        onClick = { copyMode = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (copyMode) OnionPrevBlue.copy(alpha = 0.2f) else StudioSurfaceHigh,
                        border = BorderStroke(1.dp, if (copyMode) OnionPrevBlue else StudioOutline),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = if (copyMode) OnionPrevBlue else TextSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Copy", color = if (copyMode) OnionPrevBlue else TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }

                HorizontalDivider(color = StudioOutline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onClearCells,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear Selected Frames", tint = StudioError, modifier = Modifier.size(18.dp))
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancel", color = TextSecondary)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { onConfirm(targetLayer, startFrame, packContiguously, copyMode) },
                        colors = ButtonDefaults.buttonColors(containerColor = if (copyMode) OnionPrevBlue else BrandPink),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("move_cells_confirm_btn"),
                    ) {
                        Text(
                            text = if (copyMode) "Copy Here" else "Move Here",
                            color = if (copyMode) Color(0xFF06131C) else Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
