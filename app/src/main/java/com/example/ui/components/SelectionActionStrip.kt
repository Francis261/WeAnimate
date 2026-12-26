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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
 * Extract to New Layer, batch Recolor, Opacity cycle, Flip H, Duplicate, and Delete.
 */
@Composable
fun SelectionActionStrip(
    selectedCount: Int,
    isLassoMode: Boolean,
    lassoOp: LassoSelectionOp,
    onLassoOpChange: (LassoSelectionOp) -> Unit,
    onExtractToNewLayer: () -> Unit,
    onRecolor: (Long) -> Unit,
    onCycleOpacity: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, if (selectedCount > 0) SnapGuideColor.copy(alpha = 0.7f) else StudioOutline),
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
            if (isLassoMode) {
                LassoSelectionOp.entries.forEach { op ->
                    val active = op == lassoOp
                    Surface(
                        onClick = { onLassoOpChange(op) },
                        shape = RoundedCornerShape(7.dp),
                        color = if (active) SnapGuideColor.copy(alpha = 0.24f) else Color.Transparent,
                        border = BorderStroke(0.75.dp, if (active) SnapGuideColor else StudioOutline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lasso_op_${op.name.lowercase()}"),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)) {
                            Text(
                                text = op.label,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) SnapGuideColor else TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (selectedCount > 0) {
                if (isLassoMode) {
                    Spacer(Modifier.width(2.dp))
                }
                Text(
                    text = "$selectedCount sel",
                    color = SnapGuideColor,
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 3.dp),
                )
                StripChip(
                    label = "Layer+",
                    icon = Icons.Rounded.Layers,
                    tint = OnionPrevBlue,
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
                    label = "Dup",
                    icon = Icons.Rounded.ContentCopy,
                    tint = OnionPrevBlue,
                    tag = "sel_duplicate_btn",
                    onClick = onDuplicate,
                )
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
}

@Composable
private fun StripChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, tint.copy(alpha = 0.55f)),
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
