package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.LassoSelectionOp
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val QUICK_RECOLOR_SWATCHES = listOf(
    0xFF16161DL,
    0xFFFFFFFFL,
    0xFFFF1F71L,
    0xFF3E95FFL,
    0xFF00E5A3L,
    0xFFFFB800L,
)

/**
 * Compact floating strip shown when the Lasso / Select tool is active or when
 * 1+ elements are selected. Gives instant access to Replace/Add/Subtract lasso ops,
 * Duplicate, Copy, Copy To, Move To, Save as Asset, Extract to New Layer, batch Recolor,
 * Opacity cycle, Flip H, and Delete.
 */
@Composable
fun SelectionActionStrip(
    selectedCount: Int,
    isLassoMode: Boolean,
    lassoOp: LassoSelectionOp,
    onLassoOpChange: (LassoSelectionOp) -> Unit,
    onExtractToNewLayer: () -> Unit,
    onCopyToClipboard: () -> Unit = {},
    onOpenCopyTo: () -> Unit = {},
    onOpenMoveTo: () -> Unit = {},
    onSaveAsAsset: () -> Unit = {},
    onRecolor: (Long) -> Unit,
    onCycleOpacity: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onClearSelection: () -> Unit,
    moveOnlyActive: Boolean = false,
    onToggleMoveOnly: () -> Unit = {},
    onOpenCreativeFx: () -> Unit = {},
    onOpenAnimationLab: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showRecolorPicker by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh.copy(alpha = 0.95f),
        border = BorderStroke(1.dp, if (selectedCount > 0) SnapGuideColor.copy(alpha = 0.75f) else StudioOutline),
        shadowElevation = 6.dp,
        modifier = modifier.testTag("selection_action_strip"),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selectedCount > 0) {
                Text(
                    text = "$selectedCount sel",
                    color = SnapGuideColor,
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 3.dp),
                )
                StripChip(
                    label = if (moveOnlyActive) "Move ON" else "Move",
                    icon = Icons.Rounded.OpenWith,
                    tint = Color(0xFF00E5A3),
                    tag = "sel_move_only_btn",
                    selected = moveOnlyActive,
                    onClick = onToggleMoveOnly,
                )
                StripChip(
                    label = "Dup",
                    icon = Icons.Rounded.ContentCopy,
                    tint = OnionPrevBlue,
                    tag = "sel_duplicate_btn",
                    onClick = onDuplicate,
                )
                StripChip(
                    label = "Copy",
                    icon = Icons.Rounded.LibraryAdd,
                    tint = Color(0xFF7AD7F0),
                    tag = "sel_copy_clip_btn",
                    onClick = onCopyToClipboard,
                )
                StripChip(
                    label = "Copy To",
                    icon = Icons.Rounded.ContentCopy,
                    tint = OnionPrevBlue,
                    tag = "sel_copy_to_btn",
                    onClick = onOpenCopyTo,
                )
                StripChip(
                    label = "Move To",
                    icon = Icons.Rounded.DriveFileMove,
                    tint = TrimAccentAmber,
                    tag = "sel_move_to_btn",
                    onClick = onOpenMoveTo,
                )
                StripChip(
                    label = "Save",
                    icon = Icons.Rounded.BookmarkAdd,
                    tint = Color(0xFF00E5A3),
                    tag = "sel_save_asset_btn",
                    onClick = onSaveAsAsset,
                )
                StripChip(
                    label = "Layer+",
                    icon = Icons.Rounded.Layers,
                    tint = BrandPink,
                    tag = "sel_extract_layer_btn",
                    onClick = onExtractToNewLayer,
                )
                StripChip(
                    label = "Flip",
                    icon = Icons.Rounded.Flip,
                    tint = TextPrimary,
                    tag = "sel_flip_h_btn",
                    onClick = onFlipHorizontal,
                )
                StripChip(
                    label = "Alpha",
                    icon = Icons.Rounded.Opacity,
                    tint = TrimAccentAmber,
                    tag = "sel_opacity_btn",
                    onClick = onCycleOpacity,
                )
                StripChip(
                    label = "FX",
                    icon = Icons.Rounded.AutoFixHigh,
                    tint = TrimAccentAmber,
                    tag = "sel_creative_fx_btn",
                    onClick = onOpenCreativeFx,
                )
                StripChip(
                    label = "Lab",
                    icon = Icons.Rounded.AccessibilityNew,
                    tint = Color(0xFF00E5A3),
                    tag = "sel_animation_lab_btn",
                    onClick = onOpenAnimationLab,
                )
                CustomColorPickerSwatchButton(
                    currentColorArgb = 0xFFFF1F71L,
                    onClick = { showRecolorPicker = true },
                    testTag = "sel_recolor_custom_picker_btn",
                    contentDescription = "Pick custom recolor",
                )
                QUICK_RECOLOR_SWATCHES.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .clickable { onRecolor(argb) }
                            .testTag("sel_recolor_${argb.toString(16)}"),
                    )
                }
                StripChip(
                    label = "Del",
                    icon = Icons.Rounded.DeleteOutline,
                    tint = StudioError,
                    tag = "sel_delete_btn",
                    onClick = onDelete,
                )
                Surface(
                    onClick = onClearSelection,
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sel_clear_btn"),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear selection", tint = TextSecondary, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
    if (showRecolorPicker) {
        ColorPickerDialog(
            initialColorArgb = 0xFFFF1F71L,
            savedPalette = QUICK_RECOLOR_SWATCHES,
            onDismiss = { showRecolorPicker = false },
            onColorSelected = { argb ->
                onRecolor(argb)
                showRecolorPicker = false
            },
            onSaveToPalette = {},
            onRemoveFromPalette = {},
        )
    }
}

@Composable
private fun StripChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tag: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) tint.copy(alpha = 0.28f) else tint.copy(alpha = 0.14f)
    val borderStroke = BorderStroke(if (selected) 1.2.dp else 0.5.dp, if (selected) tint else tint.copy(alpha = 0.55f))
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = bgColor,
        border = borderStroke,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(12.dp))
            Text(label, color = tint, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
