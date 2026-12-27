package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.FrameTag
import com.example.data.model.ProjectData
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkContainer
import com.example.ui.theme.BrandPinkSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun ExposureSheetDialog(
    project: ProjectData,
    activeLayerIndex: Int,
    currentFrameIndex: Int,
    onJumpToFrame: (Int) -> Unit,
    onCycleTag: (Int) -> Unit,
    onSetLoopIn: (Int) -> Unit,
    onSetLoopOut: (Int) -> Unit,
    onClearLoop: () -> Unit,
    onOpenMarkerForFrame: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val activeLayer = project.layers.getOrNull(activeLayerIndex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.studioDialogWidth(maxWidth = 760.dp, horizontalPadding = 16.dp),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, tint = BrandPink, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Exposure Sheet (X-Sheet)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "${activeLayer?.name ?: "Layer"} · ${project.frameCount} frames · ${project.totalExpandedFrames} exposures",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = TextSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("xsheet_close_button")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                if (project.hasLoopRange) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(BrandPinkContainer.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Loop Range: F${project.effectiveLoopStart + 1} – F${project.effectiveLoopEnd + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = BrandPinkSoft,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Reset",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.clickable(onClick = onClearLoop).padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                // Header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#", style = MaterialTheme.typography.labelSmall, color = TextTertiary, modifier = Modifier.width(34.dp))
                    Text("Tag", style = MaterialTheme.typography.labelSmall, color = TextTertiary, modifier = Modifier.width(56.dp))
                    Text("Marker / Notes", style = MaterialTheme.typography.labelSmall, color = TextTertiary, modifier = Modifier.weight(1f))
                    Text("Hold", style = MaterialTheme.typography.labelSmall, color = TextTertiary, modifier = Modifier.width(40.dp))
                    Text("Range", style = MaterialTheme.typography.labelSmall, color = TextTertiary, modifier = Modifier.width(58.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    items(project.frameCount) { fIdx ->
                        val frame = activeLayer?.frames?.getOrNull(fIdx)
                        val tag = frame?.tag ?: FrameTag.NONE
                        val hold = project.effectiveHoldForFrame(fIdx)
                        val marker = project.sceneMarkers.firstOrNull { it.frameIndex == fIdx }
                        val isCurrent = fIdx == currentFrameIndex
                        val inRange = fIdx in project.effectiveLoopStart..project.effectiveLoopEnd
                        val isIn = project.loopInFrame == fIdx
                        val isOut = project.loopOutFrame == fIdx

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isCurrent -> BrandPinkContainer
                                project.hasLoopRange && inRange -> StudioSurfaceHigh
                                else -> Color(0xFF14141B)
                            },
                            border = BorderStroke(
                                width = if (isCurrent) 1.5.dp else 0.5.dp,
                                color = if (isCurrent) BrandPink else StudioOutlineSubtle,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToFrame(fIdx); onDismiss() },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "F${fIdx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) Color.White else TextPrimary,
                                    modifier = Modifier.width(34.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .width(50.dp)
                                        .height(24.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (tag == FrameTag.NONE) StudioSurfaceHigh else Color(tag.colorArgb).copy(alpha = 0.25f)
                                        )
                                        .border(
                                            1.dp,
                                            if (tag == FrameTag.NONE) StudioOutlineSubtle else Color(tag.colorArgb),
                                            RoundedCornerShape(6.dp),
                                        )
                                        .clickable { onCycleTag(fIdx) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (tag == FrameTag.NONE) "—" else tag.label.take(5),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (tag == FrameTag.NONE) TextTertiary else Color.White,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onJumpToFrame(fIdx); onOpenMarkerForFrame(fIdx) },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (marker != null) {
                                        Icon(
                                            Icons.Rounded.Flag,
                                            contentDescription = null,
                                            tint = Color(marker.colorArgb),
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            marker.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(marker.colorArgb),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else {
                                        Text(
                                            frame?.label?.ifBlank { "${frame.elements.size} strokes" } ?: "Empty",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    "×$hold",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = if (hold > 1) OnionPrevBlue else TextSecondary,
                                    modifier = Modifier.width(36.dp),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isIn) BrandPink else StudioSurfaceHigh)
                                            .clickable { onSetLoopIn(fIdx) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("In", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isOut) OnionPrevBlue else StudioSurfaceHigh)
                                            .clickable { onSetLoopOut(fIdx) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("Out", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SceneMarkerDialog(
    frameIndex: Int,
    initialName: String,
    initialColorArgb: Long,
    onSave: (name: String, colorArgb: Long) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(frameIndex, initialName) { mutableStateOf(initialName) }
    var colorArgb by remember(frameIndex, initialColorArgb) { mutableLongStateOf(initialColorArgb) }
    var showColorPicker by remember { mutableStateOf(false) }
    val presetColors = listOf(0xFFFFD166L, 0xFFFF1F71L, 0xFF00A6FFL, 0xFF06D6A0L, 0xFFFF8C42L, 0xFFB07CFFL)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, tint = Color(colorArgb))
                    Text("Scene Marker · F${frameIndex + 1}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    label = { Text("Marker Name (e.g. Jump, Blink, Impact)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("marker_name_input"),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CustomColorPickerSwatchButton(
                        currentColorArgb = colorArgb,
                        onClick = { showColorPicker = true },
                        testTag = "marker_custom_color_picker_btn",
                        contentDescription = "Pick custom marker color",
                    )
                    presetColors.forEach { col ->
                        val active = col == colorArgb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(CircleShape)
                                .border(if (active) 2.5.dp else 1.dp, if (active) Color.White else StudioOutline, CircleShape)
                                .padding(if (active) 3.dp else 0.dp)
                                .clip(CircleShape)
                                .background(Color(col))
                                .clickable { colorArgb = col },
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (initialName.isNotEmpty()) {
                        TextButton(onClick = onRemove) { Text("Remove", color = Color(0xFFFF6B6B)) }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    Row {
                        TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
                        Spacer(Modifier.width(6.dp))
                        Button(
                            onClick = { onSave(name, colorArgb) },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Save", color = Color.White)
                        }
                    }
                }
            }
        }
    }
    if (showColorPicker) {
        ColorPickerDialog(
            initialColorArgb = colorArgb,
            savedPalette = presetColors,
            onDismiss = { showColorPicker = false },
            onColorSelected = { colorArgb = it },
            onSaveToPalette = {},
            onRemoveFromPalette = {},
        )
    }
}
