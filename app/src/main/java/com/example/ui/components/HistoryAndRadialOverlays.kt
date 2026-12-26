package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.DrawingTool
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun UndoHistoryDialog(
    undoLabels: List<String>,
    redoLabels: List<String>,
    onJumpUndo: (Int) -> Unit,
    onJumpRedo: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 500.dp, horizontalPadding = 16.dp)
                .testTag("undo_history_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = BrandPink)
                        Column {
                            Text(
                                text = "Action History",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                            Text(
                                text = "${undoLabels.size} undo · ${redoLabels.size} redo",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                if (undoLabels.isEmpty() && redoLabels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No edits recorded yet in this session.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (redoLabels.isNotEmpty()) {
                            item {
                                Text(
                                    text = "REDO (Tap to jump forward)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = OnionPrevBlue,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            val reversedRedo = redoLabels.reversed()
                            itemsIndexed(reversedRedo) { idx, label ->
                                val stepsForward = reversedRedo.size - idx
                                HistoryRowItem(
                                    label = label,
                                    badge = "+$stepsForward",
                                    icon = Icons.AutoMirrored.Rounded.Redo,
                                    accent = OnionPrevBlue,
                                    onClick = { onJumpRedo(stepsForward) },
                                    testTag = "history_redo_$stepsForward",
                                )
                            }
                        }

                        item {
                            HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BrandPink.copy(alpha = 0.16f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(BrandPink))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Current Canvas State",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandPink,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (undoLabels.isNotEmpty()) {
                            item {
                                Text(
                                    text = "UNDO (Tap to revert multiple steps)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TextSecondary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            val reversedUndo = undoLabels.reversed()
                            itemsIndexed(reversedUndo) { idx, label ->
                                val stepsBack = idx + 1
                                HistoryRowItem(
                                    label = label,
                                    badge = "-$stepsBack",
                                    icon = Icons.AutoMirrored.Rounded.Undo,
                                    accent = Color.White,
                                    onClick = { onJumpUndo(stepsBack) },
                                    testTag = "history_undo_$stepsBack",
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRowItem(
    label: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.14f),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

private data class RadialActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val active: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun QuickRadialMenuOverlay(
    activeTool: DrawingTool,
    onionEnabled: Boolean,
    miniPreviewVisible: Boolean,
    onSelectTool: (DrawingTool) -> Unit,
    onUndo: () -> Unit,
    onToggleOnion: () -> Unit,
    onToggleMiniPreview: () -> Unit,
    onDismiss: () -> Unit,
) {
    val actions = listOf(
        RadialActionItem("pen", "Pen", Icons.Rounded.Brush, activeTool == DrawingTool.DRAW) { onSelectTool(DrawingTool.DRAW) },
        RadialActionItem("eraser", "Erase", Icons.Rounded.AutoFixHigh, activeTool == DrawingTool.ERASER) { onSelectTool(DrawingTool.ERASER) },
        RadialActionItem("fill", "Fill", Icons.Rounded.FormatColorFill, activeTool == DrawingTool.FILL) { onSelectTool(DrawingTool.FILL) },
        RadialActionItem("pick", "Pick", Icons.Rounded.Colorize, activeTool == DrawingTool.EYEDROPPER) { onSelectTool(DrawingTool.EYEDROPPER) },
        RadialActionItem("select", "Select", Icons.Rounded.NearMe, activeTool == DrawingTool.SELECT) { onSelectTool(DrawingTool.SELECT) },
        RadialActionItem("undo", "Undo", Icons.AutoMirrored.Rounded.Undo, false) { onUndo() },
        RadialActionItem("onion", "Onion", Icons.Rounded.RadioButtonUnchecked, onionEnabled) { onToggleOnion() },
        RadialActionItem("mini", "Mini", Icons.Rounded.PictureInPictureAlt, miniPreviewVisible) { onToggleMiniPreview() },
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(onClick = onDismiss)
            .testTag("radial_menu_overlay"),
        contentAlignment = Alignment.Center,
    ) {
        val radiusPx = 118.dp
        Box(
            modifier = Modifier.size(320.dp),
            contentAlignment = Alignment.Center,
        ) {
            actions.forEachIndexed { idx, item ->
                val angle = (-PI / 2.0) + (idx.toDouble() * 2.0 * PI / actions.size.toDouble())
                val xDp = (cos(angle) * radiusPx.value).toFloat()
                val yDp = (sin(angle) * radiusPx.value).toFloat()
                Surface(
                    modifier = Modifier
                        .offset(x = xDp.dp, y = yDp.dp)
                        .size(62.dp)
                        .clip(CircleShape)
                        .clickable {
                            item.onClick()
                            onDismiss()
                        }
                        .testTag("radial_${item.id}"),
                    shape = CircleShape,
                    color = if (item.active) BrandPink else StudioSurface,
                    border = BorderStroke(1.5.dp, if (item.active) Color.White else StudioOutline),
                    shadowElevation = 8.dp,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Center close hub
            Surface(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
                    .testTag("radial_close"),
                shape = CircleShape,
                color = StudioSurfaceHigh,
                border = BorderStroke(1.5.dp, BrandPink.copy(alpha = 0.7f)),
                shadowElevation = 10.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close shortcut wheel", tint = BrandPink, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}
