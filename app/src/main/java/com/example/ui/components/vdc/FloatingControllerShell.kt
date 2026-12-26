package com.example.ui.components.vdc

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ControllerAction
import com.example.data.model.ControllerPosition
import com.example.data.model.ControllerTheme
import com.example.data.model.ControllerType
import com.example.data.model.VirtualControllerStore
import com.example.engine.DrawingControllerManager
import com.example.ui.theme.BrandPink
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun controllerActionIcon(action: ControllerAction): ImageVector = when (action) {
    ControllerAction.DRAW -> Icons.Rounded.Edit
    ControllerAction.ERASE -> Icons.Rounded.AutoFixNormal
    ControllerAction.UNDO -> Icons.AutoMirrored.Rounded.Undo
    ControllerAction.REDO -> Icons.AutoMirrored.Rounded.Redo
    ControllerAction.BRUSH_SIZE_UP -> Icons.Rounded.Add
    ControllerAction.BRUSH_SIZE_DOWN -> Icons.Rounded.Remove
    ControllerAction.BRUSH_OPACITY_UP -> Icons.Rounded.UnfoldMore
    ControllerAction.BRUSH_OPACITY_DOWN -> Icons.Rounded.UnfoldLess
    ControllerAction.COLOR_PICKER -> Icons.Rounded.Palette
    ControllerAction.PRECISION_TOGGLE -> Icons.Rounded.GpsFixed
    ControllerAction.RESET_CURSOR -> Icons.Rounded.CenterFocusStrong
    ControllerAction.ZOOM_IN -> Icons.Rounded.ZoomIn
    ControllerAction.ZOOM_OUT -> Icons.Rounded.ZoomOut
    ControllerAction.PAN_RESET -> Icons.Rounded.FitScreen
    ControllerAction.FLIP_H -> Icons.Rounded.Flip
    ControllerAction.NONE -> Icons.Rounded.Remove
}

/**
 * Shared floating dock shell for all 6 virtual controllers.
 * Supports drag-repositioning (persisted per controller), docked mode, left/right-handed
 * anchoring, scaling, opacity, auto-hide fade, minimize chip, quick switcher, and gear
 * trigger opening that controller's own configuration sheet.
 */
@Composable
fun FloatingControllerShell(
    type: ControllerType,
    theme: ControllerTheme,
    controllerOpacity: Float,
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
    onAction: (ControllerAction) -> Unit,
    showUniversalStrip: Boolean = true,
    selectedCount: Int = 0,
    onSelectionAction: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val universal = store.universal
    val accent = Color(theme.accentArgb)
    val surfaceBg = Color(theme.surfaceArgb).copy(alpha = (controllerOpacity * universal.opacity).coerceIn(0.32f, 0.98f))

    // Periodic idle auto-hide check
    LaunchedEffect(universal.autoHideSeconds, store.enabled) {
        if (universal.autoHideSeconds > 0 && store.enabled) {
            while (true) {
                delay(500L)
                manager.checkAutoHide()
            }
        }
    }

    val targetAlpha = when {
        manager.isAutoHidden -> 0.22f
        else -> (controllerOpacity * universal.opacity).coerceIn(0.35f, 1.0f)
    }
    val smoothAlpha by animateFloatAsState(targetValue = targetAlpha, label = "vdc_alpha")

    if (!universal.visible) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val parentW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val parentH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val savedPos = store.positionFor(type)
        val scale = universal.scale.coerceIn(0.7f, 1.35f)
        var panelW by remember { mutableFloatStateOf(240f) }
        var panelH by remember { mutableFloatStateOf(160f) }
        var chipW by remember { mutableFloatStateOf(110f) }
        var chipH by remember { mutableFloatStateOf(40f) }
        var isDraggingPanel by remember { mutableStateOf(false) }

        val safePad = 12f
        val scaledExtraW = panelW * (scale - 1f) * 0.5f
        val scaledExtraH = panelH * (scale - 1f) * 0.5f
        val minX = (safePad + scaledExtraW).coerceAtLeast(4f)
        val maxX = (parentW - panelW - safePad - scaledExtraW).coerceAtLeast(minX)
        val minY = (safePad + scaledExtraH).coerceAtLeast(4f)
        val maxY = (parentH - panelH - safePad - scaledExtraH).coerceAtLeast(minY)

        val effectiveX = if (universal.dockedMode) {
            if (universal.leftHanded) minX else maxX
        } else {
            (savedPos.xFrac * parentW - panelW * 0.5f).coerceIn(minX, maxX)
        }
        val effectiveY = if (universal.dockedMode) {
            maxY
        } else {
            (savedPos.yFrac * parentH - panelH * 0.5f).coerceIn(minY, maxY)
        }

        if (manager.isMinimized) {
            val chipMinX = safePad
            val chipMaxX = (parentW - chipW - safePad).coerceAtLeast(chipMinX)
            val chipMinY = safePad
            val chipMaxY = (parentH - chipH - safePad).coerceAtLeast(chipMinY)
            val chipX = (savedPos.xFrac * parentW - chipW * 0.5f).coerceIn(chipMinX, chipMaxX)
            val chipY = (savedPos.yFrac * parentH - chipH * 0.5f).coerceIn(chipMinY, chipMaxY)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = surfaceBg,
                border = BorderStroke(1.5.dp, accent),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(chipX.roundToInt(), chipY.roundToInt()) }
                    .onSizeChanged {
                        chipW = it.width.toFloat().coerceAtLeast(48f)
                        chipH = it.height.toFloat().coerceAtLeast(36f)
                    }
                    .pointerInput(type) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            manager.markInteraction()
                            if (universal.dockedMode) {
                                manager.updateUniversal { it.copy(dockedMode = false) }
                            }
                            val cur = manager.store.value.positionFor(type)
                            val nx = ((cur.xFrac * parentW + dragAmount.x) / parentW).coerceIn(
                                (chipMinX + chipW * 0.5f) / parentW,
                                (chipMaxX + chipW * 0.5f) / parentW,
                            )
                            val ny = ((cur.yFrac * parentH + dragAmount.y) / parentH).coerceIn(
                                (chipMinY + chipH * 0.5f) / parentH,
                                (chipMaxY + chipH * 0.5f) / parentH,
                            )
                            manager.updatePosition(type, ControllerPosition(nx, ny))
                        }
                    }
                    .clickable { manager.toggleMinimized() }
                    .testTag("vdc_minimized_chip"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Icon(Icons.Rounded.Gamepad, contentDescription = "Restore Controller", tint = accent, modifier = Modifier.size(16.dp))
                    Text(type.shortName, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            return@BoxWithConstraints
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = surfaceBg,
            border = BorderStroke(if (isDraggingPanel) 1.75.dp else 1.dp, accent.copy(alpha = if (isDraggingPanel) 0.95f else 0.55f)),
            shadowElevation = if (isDraggingPanel) 16.dp else 10.dp,
            modifier = Modifier
                .offset { IntOffset(effectiveX.roundToInt(), effectiveY.roundToInt()) }
                .onSizeChanged {
                    panelW = it.width.toFloat().coerceAtLeast(80f)
                    panelH = it.height.toFloat().coerceAtLeast(60f)
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .alpha(smoothAlpha)
                .testTag("vdc_floating_panel_${type.name.lowercase()}"),
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Header / Drag bar (always draggable to any safe area)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDraggingPanel) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.05f))
                        .pointerInput(type) {
                            detectDragGestures(
                                onDragStart = {
                                    isDraggingPanel = true
                                    manager.markInteraction()
                                    if (manager.store.value.universal.dockedMode) {
                                        manager.updateUniversal { it.copy(dockedMode = false) }
                                    }
                                },
                                onDragEnd = { isDraggingPanel = false },
                                onDragCancel = { isDraggingPanel = false },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    manager.markInteraction()
                                    val cur = manager.store.value.positionFor(type)
                                    val nx = ((cur.xFrac * parentW + dragAmount.x * scale) / parentW).coerceIn(
                                        (minX + panelW * 0.5f) / parentW,
                                        (maxX + panelW * 0.5f) / parentW,
                                    )
                                    val ny = ((cur.yFrac * parentH + dragAmount.y * scale) / parentH).coerceIn(
                                        (minY + panelH * 0.5f) / parentH,
                                        (maxY + panelH * 0.5f) / parentH,
                                    )
                                    manager.updatePosition(type, ControllerPosition(nx, ny))
                                },
                            )
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = "Drag Controller to any safe area",
                        tint = if (isDraggingPanel) Color.White else accent.copy(alpha = 0.9f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = type.shortName,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(4.dp))
                    MiniHeaderIcon(
                        icon = Icons.Rounded.SwapHoriz,
                        desc = "Switch Controller",
                        tint = TextSecondary,
                        tag = "vdc_switch_btn",
                        onClick = { manager.showSelectorSheet = true },
                    )
                    MiniHeaderIcon(
                        icon = Icons.Rounded.Settings,
                        desc = "Configure ${type.displayName}",
                        tint = accent,
                        tag = "vdc_settings_btn",
                        onClick = { manager.activeSettingsSheetType = type },
                    )
                    MiniHeaderIcon(
                        icon = Icons.Rounded.Remove,
                        desc = "Minimize Controller",
                        tint = TextSecondary,
                        tag = "vdc_minimize_btn",
                        onClick = { manager.toggleMinimized() },
                    )
                    MiniHeaderIcon(
                        icon = Icons.Rounded.Close,
                        desc = "Disable Controller",
                        tint = TextSecondary,
                        tag = "vdc_close_btn",
                        onClick = { manager.setEnabled(false) },
                    )
                }

                // Controller-specific interactive controls
                content()

                // Optional universal quick-action strip
                if (showUniversalStrip && universal.quickActionSlots.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        universal.quickActionSlots.take(5).filter { it != ControllerAction.NONE }.forEach { action ->
                            val isActive = when (action) {
                                ControllerAction.DRAW -> !manager.isEraseMode
                                ControllerAction.ERASE -> manager.isEraseMode
                                ControllerAction.PRECISION_TOGGLE -> manager.isPrecisionActive
                                else -> false
                            }
                            val isEnabled = when (action) {
                                ControllerAction.UNDO -> manager.canUndoLiveMove
                                ControllerAction.REDO -> manager.canRedoLiveMove
                                else -> true
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isActive) accent.copy(alpha = 0.28f) else StudioSurfaceHigh.copy(alpha = if (isEnabled) 0.8f else 0.42f),
                                border = BorderStroke(0.75.dp, if (isActive) accent else StudioOutline.copy(alpha = if (isEnabled) 1f else 0.5f)),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = isEnabled) { onAction(action) }
                                    .testTag("vdc_action_${action.name.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        controllerActionIcon(action),
                                        contentDescription = when (action) {
                                            ControllerAction.UNDO -> "Undo last live controller move"
                                            ControllerAction.REDO -> "Redo last live controller move"
                                            else -> action.label
                                        },
                                        tint = when {
                                            !isEnabled -> TextSecondary.copy(alpha = 0.35f)
                                            isActive -> accent
                                            else -> TextPrimary
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Contextual selection quick-action chips when 1+ elements are selected
                if (selectedCount > 0 && onSelectionAction != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("vdc_selection_chips_row"),
                    ) {
                        val chips = listOf(
                            Triple("extract", "Layer+", Color(0xFF3E95FF)),
                            Triple("flip", "Flip", TextPrimary),
                            Triple("dup", "Dup", Color(0xFF00E5A3)),
                            Triple("del", "Del", Color(0xFFFF6B6B)),
                        )
                        chips.forEach { (id, label, tint) ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = tint.copy(alpha = 0.16f),
                                border = BorderStroke(0.6.dp, tint.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        manager.markInteraction()
                                        onSelectionAction(id)
                                    }
                                    .testTag("vdc_sel_chip_$id"),
                            ) {
                                Text(
                                    text = label,
                                    color = tint,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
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
private fun MiniHeaderIcon(
    icon: ImageVector,
    desc: String,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(15.dp))
    }
}
