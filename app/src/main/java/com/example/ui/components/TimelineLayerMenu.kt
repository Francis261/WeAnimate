package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import com.example.data.model.BrushTrackerTag
import com.example.data.model.LayerData
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

/**
 * Display state for the bottom timeline sheet so the editor stays uncluttered on any screen size.
 */
enum class TimelineSheetMode {
    HIDDEN,
    MINIMIZED,
    NORMAL,
    MAXIMIZED;

    fun nextToggleMinimize(): TimelineSheetMode =
        if (this == MINIMIZED) NORMAL else MINIMIZED

    fun nextToggleMaximize(): TimelineSheetMode =
        if (this == MAXIMIZED) NORMAL else MAXIMIZED
}

/**
 * Compact 3-dot (`⋮`) action menu shown on every layer header in the timeline.
 * Provides: Duplicate, View Drawings (solo with others onioned), Organize, Hide/Unhide, Delete.
 */
@Composable
fun LayerMoreOptionsButton(
    layerIndex: Int,
    layer: LayerData,
    isViewingDrawings: Boolean,
    canDelete: Boolean,
    onDuplicate: () -> Unit,
    onToggleViewDrawings: () -> Unit,
    onOpenOrganize: () -> Unit,
    onToggleVisibility: () -> Unit,
    onDelete: () -> Unit,
    assignedTag: BrushTrackerTag? = null,
    onOpenTagPicker: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("timeline_layer_more_$layerIndex"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "More options for ${layer.name}",
                tint = if (isViewingDrawings) SnapGuideColor else TextSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = StudioSurfaceHigh,
        ) {
            DropdownMenuItem(
                text = { Text("Duplicate", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    expanded = false
                    onDuplicate()
                },
                modifier = Modifier.testTag("layer_menu_duplicate_$layerIndex"),
            )
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            if (isViewingDrawings) "Exit View Drawings" else "View Drawings",
                            color = if (isViewingDrawings) SnapGuideColor else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isViewingDrawings) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            if (isViewingDrawings) "Show all layers normally" else "Isolate layer, onion others",
                            color = TextTertiary,
                            fontSize = 10.sp,
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = if (isViewingDrawings) SnapGuideColor else TrimAccentAmber,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onToggleViewDrawings()
                },
                modifier = Modifier.testTag("layer_menu_view_drawings_$layerIndex"),
            )
            DropdownMenuItem(
                text = { Text("Organize", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    expanded = false
                    onOpenOrganize()
                },
                modifier = Modifier.testTag("layer_menu_organize_$layerIndex"),
            )
            if (onOpenTagPicker != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = assignedTag?.let { "Tag: ${it.name}" } ?: "Set Tag",
                            color = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (assignedTag != null) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Label,
                            contentDescription = null,
                            tint = assignedTag?.let { Color(it.badgeColorArgb) } ?: TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        expanded = false
                        onOpenTagPicker()
                    },
                    modifier = Modifier.testTag("layer_menu_tag_$layerIndex"),
                )
            }
            DropdownMenuItem(
                text = { Text(if (layer.isVisible) "Hide" else "Unhide", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        if (layer.isVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = if (layer.isVisible) TextSecondary else OnionPrevBlue,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onToggleVisibility()
                },
                modifier = Modifier.testTag("layer_menu_visibility_$layerIndex"),
            )
            HorizontalDivider(color = StudioOutlineSubtle)
            DropdownMenuItem(
                text = {
                    Text(
                        "Delete",
                        color = if (canDelete) StudioError else TextTertiary,
                        fontSize = 13.sp,
                    )
                },
                enabled = canDelete,
                leadingIcon = {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = if (canDelete) StudioError else TextTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
                modifier = Modifier.testTag("layer_menu_delete_$layerIndex"),
            )
        }
    }
}

/**
 * Dialog for organizing a layer: rename, reorder up/down, toggle visibility, and toggle View Drawings.
 */
@Composable
fun OrganizeLayerDialog(
    layerIndex: Int,
    layer: LayerData,
    totalLayers: Int,
    isViewingDrawings: Boolean,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleViewDrawings: () -> Unit,
    assignedTag: BrushTrackerTag? = null,
    onOpenTagPicker: (() -> Unit)? = null,
) {
    var draftName by remember(layer.id, layer.name) { mutableStateOf(layer.name) }
    val canMoveUp = layerIndex < totalLayers - 1 // higher index renders on top in the stack
    val canMoveDown = layerIndex > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceHigh,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(20.dp))
                Text("Organize Layer", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 32) draftName = it },
                    label = { Text("Layer Name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OnionPrevBlue,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = OnionPrevBlue,
                        unfocusedLabelColor = TextSecondary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("organize_layer_name_input"),
                )

                Text(
                    "Layer Order (${layerIndex + 1} of $totalLayers — top renders in front)",
                    color = TextSecondary,
                    fontSize = 11.sp,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        shape = RoundedCornerShape(10.dp),
                        color = if (canMoveUp) StudioSurface else StudioSurface.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, if (canMoveUp) OnionPrevBlue.copy(alpha = 0.6f) else StudioOutlineSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("organize_layer_move_up"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = null,
                                tint = if (canMoveUp) OnionPrevBlue else TextTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Move Up",
                                color = if (canMoveUp) TextPrimary else TextTertiary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Surface(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        shape = RoundedCornerShape(10.dp),
                        color = if (canMoveDown) StudioSurface else StudioSurface.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, if (canMoveDown) OnionPrevBlue.copy(alpha = 0.6f) else StudioOutlineSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("organize_layer_move_down"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = null,
                                tint = if (canMoveDown) OnionPrevBlue else TextTertiary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Move Down",
                                color = if (canMoveDown) TextPrimary else TextTertiary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        onClick = onToggleViewDrawings,
                        shape = RoundedCornerShape(10.dp),
                        color = if (isViewingDrawings) SnapGuideColor.copy(alpha = 0.2f) else StudioSurface,
                        border = BorderStroke(1.dp, if (isViewingDrawings) SnapGuideColor else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                        ) {
                            Text(
                                if (isViewingDrawings) "Solo: ON" else "View Drawings",
                                color = if (isViewingDrawings) SnapGuideColor else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                    Surface(
                        onClick = onToggleVisibility,
                        shape = RoundedCornerShape(10.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                        ) {
                            Text(
                                if (layer.isVisible) "Hide Layer" else "Show Layer",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (onOpenTagPicker != null) {
                    val tagAccent = assignedTag?.let { Color(it.badgeColorArgb) } ?: OnionPrevBlue
                    Surface(
                        onClick = onOpenTagPicker,
                        shape = RoundedCornerShape(10.dp),
                        color = if (assignedTag != null) tagAccent.copy(alpha = 0.16f) else StudioSurface,
                        border = BorderStroke(1.dp, if (assignedTag != null) tagAccent else StudioOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("organize_layer_tag_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Rounded.Label, contentDescription = null, tint = tagAccent, modifier = Modifier.size(16.dp))
                            Text(
                                text = assignedTag?.let { "Tag: ${it.name}" } ?: "Assign Tag to Layer",
                                color = if (assignedTag != null) TextPrimary else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                if (onOpenTagPicker != null) {
                    val tagAccent = assignedTag?.let { Color(it.badgeColorArgb) } ?: OnionPrevBlue
                    Surface(
                        onClick = onOpenTagPicker,
                        shape = RoundedCornerShape(10.dp),
                        color = if (assignedTag != null) tagAccent.copy(alpha = 0.16f) else StudioSurface,
                        border = BorderStroke(1.dp, if (assignedTag != null) tagAccent else StudioOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("organize_layer_tag_btn"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Icon(Icons.Rounded.Label, contentDescription = null, tint = tagAccent, modifier = Modifier.size(16.dp))
                            Text(
                                text = assignedTag?.let { "Tag: ${it.name}" } ?: "Assign Tag to Layer",
                                color = if (assignedTag != null) TextPrimary else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = draftName.trim()
                    if (trimmed.isNotEmpty() && trimmed != layer.name) {
                        onRename(trimmed)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                modifier = Modifier.testTag("organize_layer_save_btn"),
            ) {
                Text("Save", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}

/**
 * Floating badge over the canvas when "View Drawings" (solo layer + others onioned) is active.
 */
@Composable
fun ViewDrawingsBanner(
    layerName: String,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onExit,
        shape = RoundedCornerShape(999.dp),
        color = Color(0xEE101C1A),
        border = BorderStroke(1.dp, SnapGuideColor),
        shadowElevation = 6.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("view_drawings_banner"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Rounded.Layers, contentDescription = null, tint = SnapGuideColor, modifier = Modifier.size(14.dp))
            Text(
                text = "Viewing: $layerName (others onioned)",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.Close, contentDescription = "Exit View Drawings", tint = SnapGuideColor, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Sleek minimal strip shown when the timeline sheet is minimized so the canvas stays huge
 * while keeping frame readout, play/pause, expand, and hide controls right at hand.
 */
@Composable
fun TimelineMinimizedBar(
    sceneName: String,
    currentFrameIndex: Int,
    frameCount: Int,
    activeLayerName: String,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onExpand: () -> Unit,
    onMaximize: () -> Unit,
    onHide: () -> Unit,
) {
    Surface(
        color = StudioSurface,
        border = BorderStroke(0.5.dp, StudioOutlineSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .testTag("timeline_minimized_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = BrandPink,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = "$sceneName · F${currentFrameIndex + 1}/$frameCount",
                color = TextPrimary,
                fontSize = 11.sp,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = "• $activeLayerName",
                color = TextSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = onExpand,
                shape = RoundedCornerShape(6.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(0.5.dp, StudioOutlineSubtle),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(26.dp)
                    .testTag("timeline_restore_btn"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Restore timeline", tint = OnionPrevBlue, modifier = Modifier.size(15.dp))
                    Text("Timeline", color = OnionPrevBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                onClick = onMaximize,
                shape = RoundedCornerShape(6.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(0.5.dp, StudioOutlineSubtle),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(26.dp)
                    .testTag("timeline_minimized_max_btn"),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                    Icon(Icons.Rounded.UnfoldMore, contentDescription = "Maximize timeline", tint = TextSecondary, modifier = Modifier.size(14.dp))
                }
            }
            Surface(
                onClick = onHide,
                shape = RoundedCornerShape(6.dp),
                color = StudioSurfaceHigh,
                border = BorderStroke(0.5.dp, StudioOutlineSubtle),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(26.dp)
                    .testTag("timeline_minimized_hide_btn"),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = "Hide timeline", tint = TextSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/**
 * Floating pill shown when the timeline is completely hidden so the user can restore it in 1 tap.
 */
@Composable
fun TimelineHiddenRestorePill(
    currentFrameIndex: Int,
    frameCount: Int,
    onShowTimeline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onShowTimeline,
        shape = RoundedCornerShape(999.dp),
        color = StudioSurfaceHigh.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.8f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("timeline_show_pill"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Show timeline", tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
            Text(
                text = "Show Timeline · F${currentFrameIndex + 1}/$frameCount",
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
