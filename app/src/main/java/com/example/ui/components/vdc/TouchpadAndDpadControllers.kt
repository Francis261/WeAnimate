package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import com.example.data.model.DPadLayoutStyle
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.StrokeElement
import com.example.data.model.VirtualTouchpadConfig
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.engine.PointerMovementEngine
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Laptop-style floating Virtual Touchpad supporting:
 * - Relative 1-finger pointer movement (independent H/V sensitivity + precision mode)
 * - Tap-to-click & double-tap toggle draw/erase
 * - Tap-and-hold draw (or continuous 1-finger drag draw)
 * - Two-finger canvas pan & pinch-zoom isolated safely from the main canvas gesture loop
 */
@Composable
fun VirtualTouchpadSurface(
    config: VirtualTouchpadConfig,
    manager: DrawingControllerManager,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onZoomPanDelta: (zoomFactor: Float, panDelta: Offset) -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
    compactWidthDp: Float? = null,
    compactHeightDp: Float? = null,
) {
    val accent = Color(config.theme.accentArgb)
    val wDp = (compactWidthDp ?: config.widthDp).coerceIn(130f, 320f).dp
    val hDp = (compactHeightDp ?: config.heightDp).coerceIn(78f, 220f).dp
    val latestCfg by rememberUpdatedState(config)
    val latestBrush by rememberUpdatedState(brushSnapshot)
    val latestCommit by rememberUpdatedState(onStrokeCommit)
    val latestZoomPan by rememberUpdatedState(onZoomPanDelta)
    val latestSmudge by rememberUpdatedState(onSmudgeStart)
    val scope = rememberCoroutineScope()

    var lastTapMs by remember { mutableLongStateOf(0L) }
    var isHoldingToDraw by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .width(wDp)
                .height(hDp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(config.theme.surfaceArgb).copy(alpha = config.backgroundAlpha.coerceIn(0.18f, 0.96f)))
                .then(
                    if (config.showBorder) {
                        Modifier.border(
                            width = if (isHoldingToDraw || manager.isDrawingHeld) 2.dp else 1.dp,
                            color = if (isHoldingToDraw || manager.isDrawingHeld) accent else accent.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                        )
                    } else Modifier
                )
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startTime = System.currentTimeMillis()
                        var prevPos = down.position
                        var totalMove = 0f
                        var isTwoFinger = false
                        var startedStrokeHere = false
                        manager.markInteraction()

                        // Launch tap-and-hold timer only when Draw/Erase isn't already locked
                        val wasAlreadyLocked = manager.isDrawLocked
                        val holdJob = if (latestCfg.tapAndHoldDraw && !wasAlreadyLocked) {
                            scope.launch {
                                delay(260L)
                                if (totalMove < 10f && !isTwoFinger && !startedStrokeHere && !manager.isDrawLocked) {
                                    startedStrokeHere = true
                                    isHoldingToDraw = true
                                    manager.beginStroke(latestBrush(), forceErase = manager.isEraseMode, onSmudgeStart = latestSmudge)
                                }
                            }
                        } else null

                        if (latestCfg.oneFingerDragDraw && !startedStrokeHere && !wasAlreadyLocked) {
                            startedStrokeHere = true
                            manager.beginStroke(latestBrush(), forceErase = manager.isEraseMode, onSmudgeStart = latestSmudge)
                        }

                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break

                            if (pressed >= 2) {
                                isTwoFinger = true
                                holdJob?.cancel()
                                if (startedStrokeHere) {
                                    startedStrokeHere = false
                                    isHoldingToDraw = false
                                    manager.cancelActiveStroke()
                                }
                                val zChange = if (latestCfg.twoFingerZoom) event.calculateZoom() else 1f
                                val pChange = if (latestCfg.twoFingerPan) event.calculatePan() else Offset.Zero
                                if (zChange != 1f || pChange != Offset.Zero) {
                                    latestZoomPan(zChange, pChange)
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            val ptr = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                            val dx = ptr.position.x - prevPos.x
                            val dy = ptr.position.y - prevPos.y
                            prevPos = ptr.position
                            totalMove += hypot(dx, dy)
                            if (abs(dx) > 0.2f || abs(dy) > 0.2f) {
                                val d = PointerMovementEngine.computeTouchpadDelta(
                                    dxPx = dx,
                                    dyPx = dy,
                                    padWidthPx = size.width.toFloat(),
                                    padHeightPx = size.height.toFloat(),
                                    config = latestCfg,
                                    precisionMode = manager.isPrecisionActive,
                                )
                                manager.moveCursorByCanvasDelta(d.x, d.y, canvasRelative = true)
                            }
                            ptr.consume()
                        } while (true)

                        holdJob?.cancel()
                        val elapsed = System.currentTimeMillis() - startTime
                        if (startedStrokeHere) {
                            isHoldingToDraw = false
                            manager.endStroke(latestCommit)
                        } else {
                            manager.endLiveMoveGesture()
                        }
                        if (!startedStrokeHere && !wasAlreadyLocked && !isTwoFinger && totalMove < 12f && elapsed < 260L) {
                            val now = System.currentTimeMillis()
                            if (latestCfg.doubleTapEnabled && now - lastTapMs < 320L) {
                                manager.toggleEraseMode()
                                lastTapMs = 0L
                            } else if (latestCfg.singleTapEnabled) {
                                manager.dispatchClickAction(
                                    action = if (manager.isEraseMode) com.example.data.model.ClickAction.ERASE_TAP else com.example.data.model.ClickAction.DRAW_STROKE,
                                    brush = latestBrush(),
                                    onCommit = latestCommit,
                                    onFillTap = { x, y -> manager.triggerBoundFill(x, y) },
                                    onEyedropperTap = { x, y -> manager.triggerBoundEyedropper(x, y) },
                                    onSelectTap = { x, y -> manager.triggerBoundSelect(x, y) },
                                )
                                lastTapMs = now
                            }
                        }
                    }
                }
                .testTag("vdc_touchpad_surface"),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = when {
                        manager.isDrawLocked -> if (manager.isEraseMode) "ERASE LOCKED" else "DRAW LOCKED"
                        isHoldingToDraw || manager.isDrawingHeld -> if (manager.isEraseMode) "ERASING" else "DRAWING"
                        manager.isPrecisionActive -> "PRECISION TRACKPAD"
                        else -> "TRACKPAD"
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (manager.isDrawLocked || isHoldingToDraw || manager.isDrawingHeld) accent else Color.White.copy(alpha = 0.42f),
                )
                Text(
                    text = if (manager.isDrawLocked) "Slide to continue · Tap button to stop" else "Tap dot · Hold draw · 2-finger pan/zoom",
                    fontSize = 9.sp,
                    color = Color.White.copy(alpha = 0.28f),
                )
            }
        }

        // Quick Touchpad bottom control bar
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            HoldActionButton(
                icon = Icons.Rounded.Edit,
                label = "Draw",
                active = (manager.isDrawingHeld || manager.isDrawLocked) && !manager.isEraseMode,
                locked = manager.isDrawLocked && !manager.isEraseMode,
                accent = accent,
                tag = "vdc_touchpad_draw_btn",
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
                label = "Erase",
                active = (manager.isDrawingHeld || manager.isDrawLocked) && manager.isEraseMode,
                locked = manager.isDrawLocked && manager.isEraseMode,
                accent = Color(0xFFFF6B6B),
                tag = "vdc_touchpad_erase_btn",
                onToggle = {
                    manager.toggleModeStrokeLock(
                        erase = true,
                        brush = latestBrush(),
                        onCommit = latestCommit,
                        onSmudgeStart = latestSmudge,
                    )
                },
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (manager.isPrecisionActive) Color(0xFF00D4FF).copy(alpha = 0.28f) else StudioSurfaceHigh,
                border = BorderStroke(1.dp, if (manager.isPrecisionActive) Color(0xFF00D4FF) else StudioOutline),
                modifier = Modifier
                    .width(56.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { manager.togglePrecisionMode() }
                    .testTag("vdc_touchpad_precision_btn"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Rounded.GpsFixed, contentDescription = "Precision Mode", tint = if (manager.isPrecisionActive) Color(0xFF00D4FF) else Color.White, modifier = Modifier.size(14.dp))
                    Text("Fine", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(start = 2.dp))
                }
            }
        }
    }
}

/**
 * 8-way Directional Drawing Controller with hold-to-repeat initial delay & repeat interval,
 * configurable step size, diagonal speed scaling, and 3 visual layouts.
 */
@Composable
fun DirectionalDPad(
    config: DirectionalControllerConfig,
    manager: DrawingControllerManager,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
    compactBtnDp: Float? = null,
    showButtons: Boolean = true,
) {
    val accent = Color(config.theme.accentArgb)
    val btnDp = (compactBtnDp ?: config.buttonSizeDp).coerceIn(32f, 56f).dp
    val gapDp = config.buttonSpacingDp.coerceIn(2f, 10f).dp
    val latestCfg by rememberUpdatedState(config)
    val latestBrush by rememberUpdatedState(brushSnapshot)
    val latestCommit by rememberUpdatedState(onStrokeCommit)
    val latestSmudge by rememberUpdatedState(onSmudgeStart)

    @Composable
    fun DirKey(dx: Int, dy: Int, icon: ImageVector, desc: String, isCenter: Boolean = false) {
        val scope = rememberCoroutineScope()
        var pressed by remember { mutableStateOf(false) }
        val shape = if (latestCfg.layoutStyle == DPadLayoutStyle.COMPACT_RING) CircleShape else RoundedCornerShape(10.dp)
        Surface(
            shape = shape,
            color = when {
                isCenter -> if (manager.isDrawLocked) accent else StudioSurfaceHigh
                pressed -> accent
                else -> StudioSurfaceHigh.copy(alpha = 0.9f)
            },
            border = BorderStroke(
                1.dp,
                when {
                    isCenter && manager.isDrawLocked -> Color.White
                    pressed -> Color.White
                    else -> accent.copy(alpha = 0.42f)
                },
            ),
            modifier = Modifier
                .size(btnDp)
                .pointerInput(dx, dy, isCenter) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        if (isCenter) {
                            do {
                                val ev = awaitPointerEvent()
                                if (ev.changes.none { it.pressed }) break
                            } while (true)
                            manager.toggleDrawLock(latestBrush(), latestCommit, latestSmudge)
                            return@awaitEachGesture
                        }

                        pressed = true
                        val stepNow: () -> Unit = {
                            val d = PointerMovementEngine.computeDirectionalStep(dx, dy, latestCfg, manager.isPrecisionActive)
                            manager.moveCursorByCanvasDelta(d.x, d.y, canvasRelative = true, discreteStep = true)
                        }
                        stepNow()
                        val job = scope.launch {
                            delay(latestCfg.initialRepeatDelayMs.coerceIn(80, 700).toLong())
                            while (pressed) {
                                stepNow()
                                delay(latestCfg.repeatIntervalMs.coerceIn(25, 250).toLong())
                            }
                        }
                        do {
                            val ev = awaitPointerEvent()
                            if (ev.changes.none { it.pressed }) break
                        } while (true)
                        pressed = false
                        job.cancel()
                    }
                }
                .testTag("vdc_dpad_${dx}_$dy"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = desc,
                    tint = if (pressed || (isCenter && manager.isDrawLocked)) Color(0xFF0D0D12) else Color.White,
                    modifier = Modifier.size((btnDp.value * 0.50f).dp),
                )
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(gapDp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                DirKey(-1, -1, Icons.Rounded.NorthWest, "Up-Left")
                DirKey(0, -1, Icons.Rounded.KeyboardArrowUp, "Up")
                DirKey(1, -1, Icons.Rounded.NorthEast, "Up-Right")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                DirKey(-1, 0, Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left")
                DirKey(0, 0, if (manager.isEraseMode) Icons.Rounded.AutoFixNormal else Icons.Rounded.Edit, "Toggle Draw Lock", isCenter = true)
                DirKey(1, 0, Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                DirKey(-1, 1, Icons.Rounded.SouthWest, "Down-Left")
                DirKey(0, 1, Icons.Rounded.KeyboardArrowDown, "Down")
                DirKey(1, 1, Icons.Rounded.SouthEast, "Down-Right")
            }
        }

        if (showButtons) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                HoldActionButton(
                    icon = Icons.Rounded.Edit,
                    label = "Draw",
                    active = (manager.isDrawingHeld || manager.isDrawLocked) && !manager.isEraseMode,
                    locked = manager.isDrawLocked && !manager.isEraseMode,
                    accent = accent,
                    tag = "vdc_dpad_draw_btn",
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
                    label = "Erase",
                    active = (manager.isDrawingHeld || manager.isDrawLocked) && manager.isEraseMode,
                    locked = manager.isDrawLocked && manager.isEraseMode,
                    accent = Color(0xFFFF6B6B),
                    tag = "vdc_dpad_erase_btn",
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
