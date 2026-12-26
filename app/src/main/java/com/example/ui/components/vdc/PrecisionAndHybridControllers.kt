package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ControllerAction
import com.example.data.model.HybridArrangement
import com.example.data.model.HybridControllerConfig
import com.example.data.model.PrecisionControllerConfig
import com.example.data.model.StrokeElement
import com.example.data.model.VirtualControllerStore
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import kotlin.math.roundToInt

/**
 * Ultra-accurate Precision Drawing Controller featuring sub-pixel coordinate nudging,
 * live XY readout, loupe magnification toggle, fine-glide strip, and draw/erase lock.
 */
@Composable
fun PrecisionControlPad(
    config: PrecisionControllerConfig,
    manager: DrawingControllerManager,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
    compactMode: Boolean = false,
) {
    val accent = Color(config.theme.accentArgb)
    val latestCfg by rememberUpdatedState(config)
    val latestBrush by rememberUpdatedState(brushSnapshot)
    val latestCommit by rememberUpdatedState(onStrokeCommit)
    val latestSmudge by rememberUpdatedState(onSmudgeStart)

    @Composable
    fun NudgeKey(dx: Float, dy: Float, icon: ImageVector, desc: String) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier
                .size(if (compactMode) 32.dp else 38.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    val inc = latestCfg.movementIncrementNorm.coerceIn(0.0005f, 0.025f) *
                        latestCfg.fineSensitivity.coerceIn(0.1f, 2f)
                    manager.moveCursorByCanvasDelta(dx * inc, dy * inc, canvasRelative = true, discreteStep = true)
                }
                .testTag("vdc_precision_${dx.roundToInt()}_${dy.roundToInt()}"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (!compactMode) {
            val pxW = manager.viewportTransform.canvasWidthPx.coerceAtLeast(1f)
            val pxH = manager.viewportTransform.canvasHeightPx.coerceAtLeast(1f)
            val xPx = (manager.cursorX * pxW).roundToInt()
            val yPx = (manager.cursorY * pxH).roundToInt()
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "X:$xPx  Y:$yPx",
                    fontSize = 10.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (config.showLoupe) accent.copy(alpha = 0.25f) else StudioSurfaceHigh,
                    border = BorderStroke(0.75.dp, if (config.showLoupe) accent else StudioOutline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { manager.updatePrecision { it.copy(showLoupe = !it.showLoupe) } },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = "Toggle Loupe", tint = if (config.showLoupe) accent else Color.White, modifier = Modifier.size(12.dp))
                        Text("${config.magnification.roundToInt()}×", fontSize = 9.sp, fontFamily = MonoFontFamily, color = Color.White)
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Precision XY Nudger
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                NudgeKey(0f, -1f, Icons.Rounded.KeyboardArrowUp, "Nudge Up")
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    NudgeKey(-1f, 0f, Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Nudge Left")
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (manager.isDrawLocked) accent else StudioSurfaceHigh,
                        border = BorderStroke(1.dp, accent),
                        modifier = Modifier
                            .size(if (compactMode) 32.dp else 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { manager.toggleDrawLock(latestBrush(), latestCommit, latestSmudge) }
                            .testTag("vdc_precision_lock_btn"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (manager.isDrawLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = "Toggle Pen Down",
                                tint = if (manager.isDrawLocked) Color(0xFF0D0D12) else accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    NudgeKey(1f, 0f, Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Nudge Right")
                }
                NudgeKey(0f, 1f, Icons.Rounded.KeyboardArrowDown, "Nudge Down")
            }

            if (!compactMode) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Ultra-slow glide pad
                    Box(
                        modifier = Modifier
                            .width(96.dp)
                            .height(62.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(config.theme.surfaceArgb).copy(alpha = 0.9f))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    var prev = down.position
                                    manager.beginLiveMoveGesture()
                                    do {
                                        val ev = awaitPointerEvent()
                                        val ptr = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                        if (ptr == null || !ptr.pressed) break
                                        val dx = ptr.position.x - prev.x
                                        val dy = ptr.position.y - prev.y
                                        prev = ptr.position
                                        val speed = latestCfg.cursorSpeed.coerceIn(0.05f, 1f) *
                                            latestCfg.fineSensitivity.coerceIn(0.1f, 1.5f) *
                                            (1f - latestCfg.precisionLevel.coerceIn(0f, 0.85f) * 0.65f)
                                        manager.moveCursorByCanvasDelta(
                                            dxNorm = (dx / size.width.coerceAtLeast(1)) * speed,
                                            dyNorm = (dy / size.height.coerceAtLeast(1)) * speed,
                                            canvasRelative = true,
                                        )
                                        ptr.consume()
                                    } while (true)
                                    manager.endLiveMoveGesture()
                                }
                            }
                            .testTag("vdc_precision_glide_pad"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Fine Glide", fontSize = 9.sp, color = Color.White.copy(alpha = 0.42f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HoldActionButton(
                            icon = Icons.Rounded.Edit,
                            label = "Pen",
                            active = (manager.isDrawingHeld || manager.isDrawLocked) && !manager.isEraseMode,
                            locked = manager.isDrawLocked && !manager.isEraseMode,
                            accent = accent,
                            tag = "vdc_precision_draw_btn",
                            onToggle = {
                                manager.toggleModeStrokeLock(
                                    erase = false,
                                    brush = latestBrush(),
                                    onCommit = latestCommit,
                                    onSmudgeStart = latestSmudge,
                                )
                            },
                        )
                        HoldActionButton(
                            icon = Icons.Rounded.AutoFixNormal,
                            label = "Del",
                            active = (manager.isDrawingHeld || manager.isDrawLocked) && manager.isEraseMode,
                            locked = manager.isDrawLocked && manager.isEraseMode,
                            accent = Color(0xFFFF6B6B),
                            tag = "vdc_precision_erase_btn",
                            onToggle = {
                                manager.toggleModeStrokeLock(
                                    erase = true,
                                    brush = latestBrush(),
                                    onCommit = latestCommit,
                                    onSmudgeStart = latestSmudge,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Modular Hybrid Controller allowing users to mix Joystick, D-Pad, Virtual Mouse Pad,
 * Precision Nudger, and custom Action Buttons in their chosen arrangement.
 */
@Composable
fun HybridControlDeck(
    store: VirtualControllerStore,
    config: HybridControllerConfig,
    manager: DrawingControllerManager,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onFillTap: (Float, Float) -> Unit,
    onEyedropperTap: (Float, Float) -> Unit,
    onSelectTap: (Float, Float) -> Unit,
    onUndo: () -> Unit,
    onAction: (ControllerAction) -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
) {
    val accent = Color(config.theme.accentArgb)
    val modules = buildList<@Composable () -> Unit> {
        if (config.showJoystick) {
            add {
                VirtualJoystickPad(
                    config = store.joystick.copy(theme = config.theme),
                    manager = manager,
                    brushSnapshot = brushSnapshot,
                    onStrokeCommit = onStrokeCommit,
                    onSmudgeStart = onSmudgeStart,
                    compactSizeDp = 96f * config.scale.coerceIn(0.8f, 1.25f),
                    showButtons = false,
                )
            }
        }
        if (config.showDPad) {
            add {
                DirectionalDPad(
                    config = store.directional.copy(theme = config.theme),
                    manager = manager,
                    brushSnapshot = brushSnapshot,
                    onStrokeCommit = onStrokeCommit,
                    onSmudgeStart = onSmudgeStart,
                    compactBtnDp = 32f * config.scale.coerceIn(0.85f, 1.2f),
                    showButtons = false,
                )
            }
        }
        if (config.showMousePad) {
            add {
                VirtualMousePad(
                    config = store.mouse.copy(theme = config.theme),
                    manager = manager,
                    brushSnapshot = brushSnapshot,
                    onStrokeCommit = onStrokeCommit,
                    onFillTap = onFillTap,
                    onEyedropperTap = onEyedropperTap,
                    onSelectTap = onSelectTap,
                    onUndo = onUndo,
                    onSmudgeStart = onSmudgeStart,
                    compactWidthDp = 128f * config.scale.coerceIn(0.85f, 1.2f),
                )
            }
        }
        if (config.showPrecisionNudge) {
            add {
                PrecisionControlPad(
                    config = store.precision.copy(theme = config.theme),
                    manager = manager,
                    brushSnapshot = brushSnapshot,
                    onStrokeCommit = onStrokeCommit,
                    onSmudgeStart = onSmudgeStart,
                    compactMode = true,
                )
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (modules.isNotEmpty()) {
            when (config.arrangement) {
                HybridArrangement.HORIZONTAL_DECK -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        modules.forEach { it() }
                    }
                }
                HybridArrangement.STACKED_COMPACT -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        modules.forEach { it() }
                    }
                }
                HybridArrangement.SPLIT_CORNERS -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        modules.forEach { it() }
                    }
                }
            }
        }

        if (config.showActionButtons) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                HoldActionButton(
                    icon = Icons.Rounded.Edit,
                    label = "Draw",
                    active = (manager.isDrawingHeld || manager.isDrawLocked) && !manager.isEraseMode,
                    locked = manager.isDrawLocked && !manager.isEraseMode,
                    accent = accent,
                    tag = "vdc_hybrid_draw_btn",
                    onToggle = {
                        manager.toggleModeStrokeLock(
                            erase = false,
                            brush = brushSnapshot(),
                            onCommit = onStrokeCommit,
                            onSmudgeStart = onSmudgeStart,
                        )
                    },
                )
                HoldActionButton(
                    icon = Icons.Rounded.AutoFixNormal,
                    label = "Erase",
                    active = (manager.isDrawingHeld || manager.isDrawLocked) && manager.isEraseMode,
                    locked = manager.isDrawLocked && manager.isEraseMode,
                    accent = Color(0xFFFF6B6B),
                    tag = "vdc_hybrid_erase_btn",
                    onToggle = {
                        manager.toggleModeStrokeLock(
                            erase = true,
                            brush = brushSnapshot(),
                            onCommit = onStrokeCommit,
                            onSmudgeStart = onSmudgeStart,
                        )
                    },
                )
                config.actionButtons.filter { it != ControllerAction.DRAW && it != ControllerAction.ERASE && it != ControllerAction.NONE }.take(4).forEach { act ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (act == ControllerAction.PRECISION_TOGGLE && manager.isPrecisionActive) accent.copy(alpha = 0.28f) else StudioSurfaceHigh,
                        border = BorderStroke(0.75.dp, if (act == ControllerAction.PRECISION_TOGGLE && manager.isPrecisionActive) accent else StudioOutline),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onAction(act) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(controllerActionIcon(act), contentDescription = act.label, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Root floating overlay host that mounts whichever virtual drawing controller is active.
 */
@Composable
fun VirtualControllerOverlayHost(
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
    isPlaying: Boolean,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onFillTap: (Float, Float) -> Unit,
    onEyedropperTap: (Float, Float) -> Unit,
    onSelectTap: (Float, Float) -> Unit,
    onUndo: () -> Unit,
    onZoomPanDelta: (zoomFactor: Float, panDelta: Offset) -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
    onUniversalAction: (ControllerAction) -> Unit,
    activeTool: com.example.data.model.DrawingTool = com.example.data.model.DrawingTool.DRAW,
    activeSelectMode: com.example.data.model.SelectMode = com.example.data.model.SelectMode.STROKE,
    onLassoCommit: (List<com.example.data.model.NormalizedPoint>) -> Unit = {},
    onSelectDrag: (Float, Float) -> Unit = { _, _ -> },
    onSelectDragStart: () -> Unit = {},
    onTextTap: (Float, Float) -> Unit = { _, _ -> },
    hasSelectedElement: () -> Boolean = { false },
    selectedCount: Int = 0,
    onSelectionAction: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    manager.bindToolContext(
        tool = activeTool,
        selectMode = activeSelectMode,
        onLassoCommit = onLassoCommit,
        onFillTap = onFillTap,
        onEyedropperTap = onEyedropperTap,
        onSelectTap = onSelectTap,
        onSelectDrag = onSelectDrag,
        onSelectDragStart = onSelectDragStart,
        onTextTap = onTextTap,
        hasSelectedElement = hasSelectedElement,
    )
    if (!store.enabled) return
    if (isPlaying && !store.universal.visibleDuringPlayback) return

    val activeTheme = when (store.selectedType) {
        com.example.data.model.ControllerType.JOYSTICK -> store.joystick.theme
        com.example.data.model.ControllerType.MOUSE -> store.mouse.theme
        com.example.data.model.ControllerType.TOUCHPAD -> store.touchpad.theme
        com.example.data.model.ControllerType.DIRECTIONAL -> store.directional.theme
        com.example.data.model.ControllerType.PRECISION -> store.precision.theme
        com.example.data.model.ControllerType.HYBRID -> store.hybrid.theme
    }
    val activeOpacity = when (store.selectedType) {
        com.example.data.model.ControllerType.JOYSTICK -> store.joystick.opacity
        com.example.data.model.ControllerType.MOUSE -> store.mouse.opacity
        com.example.data.model.ControllerType.TOUCHPAD -> store.touchpad.opacity
        com.example.data.model.ControllerType.DIRECTIONAL -> store.directional.opacity
        com.example.data.model.ControllerType.PRECISION -> store.precision.opacity
        com.example.data.model.ControllerType.HYBRID -> store.hybrid.opacity
    }

    FloatingControllerShell(
        type = store.selectedType,
        theme = activeTheme,
        controllerOpacity = activeOpacity,
        manager = manager,
        store = store,
        onAction = onUniversalAction,
        showUniversalStrip = store.selectedType != com.example.data.model.ControllerType.HYBRID,
        selectedCount = selectedCount,
        onSelectionAction = onSelectionAction,
        modifier = modifier,
    ) {
        when (store.selectedType) {
            com.example.data.model.ControllerType.JOYSTICK -> VirtualJoystickPad(
                config = store.joystick,
                manager = manager,
                brushSnapshot = brushSnapshot,
                onStrokeCommit = onStrokeCommit,
                onSmudgeStart = onSmudgeStart,
            )
            com.example.data.model.ControllerType.MOUSE -> VirtualMousePad(
                config = store.mouse,
                manager = manager,
                brushSnapshot = brushSnapshot,
                onStrokeCommit = onStrokeCommit,
                onFillTap = onFillTap,
                onEyedropperTap = onEyedropperTap,
                onSelectTap = onSelectTap,
                onUndo = onUndo,
                onSmudgeStart = onSmudgeStart,
            )
            com.example.data.model.ControllerType.TOUCHPAD -> VirtualTouchpadSurface(
                config = store.touchpad,
                manager = manager,
                brushSnapshot = brushSnapshot,
                onStrokeCommit = onStrokeCommit,
                onZoomPanDelta = onZoomPanDelta,
                onSmudgeStart = onSmudgeStart,
            )
            com.example.data.model.ControllerType.DIRECTIONAL -> DirectionalDPad(
                config = store.directional,
                manager = manager,
                brushSnapshot = brushSnapshot,
                onStrokeCommit = onStrokeCommit,
                onSmudgeStart = onSmudgeStart,
            )
            com.example.data.model.ControllerType.PRECISION -> PrecisionControlPad(
                config = store.precision,
                manager = manager,
                brushSnapshot = brushSnapshot,
                onStrokeCommit = onStrokeCommit,
                onSmudgeStart = onSmudgeStart,
            )
            com.example.data.model.ControllerType.HYBRID -> HybridControlDeck(
                store = store,
                config = store.hybrid,
                manager = manager,
                brushSnapshot = brushSnapshot,
                onStrokeCommit = onStrokeCommit,
                onFillTap = onFillTap,
                onEyedropperTap = onEyedropperTap,
                onSelectTap = onSelectTap,
                onUndo = onUndo,
                onAction = onUniversalAction,
                onSmudgeStart = onSmudgeStart,
            )
        }
    }
}
