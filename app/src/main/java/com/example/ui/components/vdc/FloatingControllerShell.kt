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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val parentW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val parentH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val savedPos = store.positionFor(type)
        var panelW by remember { mutableFloatStateOf(240f) }
        var panelH by remember { mutableFloatStateOf(160f) }

        val effectiveX = if (universal.dockedMode) {
            if (universal.leftHanded) 16f else (parentW - panelW - 16f).coerceAtLeast(8f)
        } else {
            (savedPos.xFrac * parentW - panelW * 0.5f).coerceIn(8f, (parentW - panelW - 8f).coerceAtLeast(8f))
        }
        val effectiveY = if (universal.dockedMode) {
            (parentH - panelH - 12f).coerceAtLeast(8f)
        } else {
            (savedPos.yFrac * parentH - panelH * 0.5f).coerceIn(8f, (parentH - panelH - 8f).coerceAtLeast(8f))
        }

        if (manager.isMinimized) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = surfaceBg,
                border = BorderStroke(1.5.dp, accent),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(if (universal.leftHanded) Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(12.dp)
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
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            shadowElevation = 10.dp,
            modifier = Modifier
                .offset { IntOffset(effectiveX.roundToInt(), effectiveY.roundToInt()) }
                .onSizeChanged {
                    panelW = it.width.toFloat().coerceAtLeast(80f)
                    panelH = it.height.toFloat().coerceAtLeast(60f)
                }
                .graphicsLayer {
                    val s = universal.scale.coerceIn(0.7f, 1.35f)
                    scaleX = s
                    scaleY = s
                }
                .alpha(smoothAlpha)
                .testTag("vdc_floating_panel_${type.name.lowercase()}"),
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Header / Drag bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .pointerInput(type, universal.dockedMode) {
                            if (!universal.dockedMode) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    manager.markInteraction()
                                    val cur = store.positionFor(type)
                                    val nx = cur.xFrac + dragAmount.x / parentW
                                    val ny = cur.yFrac + dragAmount.y / parentH
                                    manager.updatePosition(type, ControllerPosition(nx, ny))
                                }
                            }
                        }
                        .padding(horizontal = 4.dp),
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = "Drag Controller",
                        tint = accent.copy(alpha = 0.85f),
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
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isActive) accent.copy(alpha = 0.28f) else StudioSurfaceHigh.copy(alpha = 0.8f),
                                border = BorderStroke(0.75.dp, if (isActive) accent else StudioOutline),
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onAction(action) }
                                    .testTag("vdc_action_${action.name.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        controllerActionIcon(action),
                                        contentDescription = action.label,
                                        tint = if (isActive) accent else TextPrimary,
                                        modifier = Modifier.size(16.dp),
                                    )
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
