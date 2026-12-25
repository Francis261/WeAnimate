package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StrokeElement
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.engine.DrawingControllerManager
import com.example.engine.DrawingInputDispatcher
import com.example.engine.PointerMovementEngine
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import kotlin.math.hypot

/**
 * Fully functional 360° analog joystick with frame-rate-independent acceleration,
 * deceleration, response curves, dead-zone visualization, fixed/floating base,
 * auto-return, and independent Draw / Erase / Lock triggers.
 */
@Composable
fun VirtualJoystickPad(
    config: VirtualJoystickConfig,
    manager: DrawingControllerManager,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
    compactSizeDp: Float? = null,
    showButtons: Boolean = true,
) {
    val accent = Color(config.theme.accentArgb)
    val padSize = (compactSizeDp ?: config.joystickSizeDp).coerceIn(76f, 200f).dp
    val latestCfg by rememberUpdatedState(config)
    val latestBrush by rememberUpdatedState(brushSnapshot)
    val latestCommit by rememberUpdatedState(onStrokeCommit)
    val latestSmudge by rememberUpdatedState(onSmudgeStart)

    var stickVec by remember { mutableStateOf(Offset.Zero) }
    var floatingBase by remember { mutableStateOf<Offset?>(null) }
    var velocity by remember { mutableStateOf(PointerMovementEngine.VelocityState()) }

    // Continuous 60fps movement loop with frame-rate-independent dt
    LaunchedEffect(manager) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.06f)
                lastNanos = nanos
                val nextVel = PointerMovementEngine.stepJoystickVelocity(
                    stickX = stickVec.x,
                    stickY = stickVec.y,
                    currentVelocity = velocity,
                    config = latestCfg,
                    dtSec = dt,
                    precisionMode = manager.isPrecisionActive,
                )
                velocity = nextVel
                if (hypot(nextVel.vx, nextVel.vy) > 0.0005f) {
                    manager.moveCursorByCanvasDelta(
                        dxNorm = nextVel.vx * dt,
                        dyNorm = nextVel.vy * dt,
                        canvasRelative = latestCfg.canvasRelativeMovement,
                    )
                }
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(padSize)
                .clip(CircleShape)
                .background(Color(config.theme.surfaceArgb).copy(alpha = config.backgroundAlpha.coerceIn(0.15f, 0.95f)))
                .pointerInput(config.fixedBase, config.autoReturnToCenter) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        manager.markInteraction()
                        val center = Offset(size.width * 0.5f, size.height * 0.5f)
                        val maxRadius = (minOf(size.width, size.height).toFloat() * 0.36f * config.outerRingScale.coerceIn(0.7f, 1.3f))
                            .coerceAtLeast(18f)
                        val base = if (latestCfg.fixedBase) center else down.position
                        floatingBase = base
                        val initDelta = down.position - base
                        val initMag = hypot(initDelta.x, initDelta.y).coerceAtLeast(0.001f)
                        val initClamped = (initMag / maxRadius).coerceIn(0f, 1f)
                        stickVec = if (initMag > 1f) Offset(initDelta.x / initMag * initClamped, initDelta.y / initMag * initClamped) else Offset.Zero
                        down.consume()

                        do {
                            val event = awaitPointerEvent()
                            val ptr = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (ptr == null || !ptr.pressed) break
                            val delta = ptr.position - base
                            val mag = hypot(delta.x, delta.y).coerceAtLeast(0.001f)
                            val frac = (mag / maxRadius).coerceIn(0f, 1f)
                            stickVec = Offset((delta.x / mag) * frac, (delta.y / mag) * frac)
                            manager.markInteraction()
                            ptr.consume()
                        } while (true)

                        if (latestCfg.autoReturnToCenter) {
                            stickVec = Offset.Zero
                        }
                        floatingBase = null
                        manager.endLiveMoveGesture()
                    }
                }
                .testTag("vdc_joystick_pad"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val base = floatingBase ?: Offset(size.width * 0.5f, size.height * 0.5f)
                val outerR = (size.minDimension * 0.38f * config.outerRingScale.coerceIn(0.7f, 1.25f)).coerceAtMost(size.minDimension * 0.47f)
                val deadR = outerR * config.deadZone.coerceIn(0.04f, 0.45f)
                val thumbR = (outerR * config.thumbstickScale.coerceIn(0.22f, 0.55f)).coerceAtLeast(10f)
                val thumbPos = Offset(
                    x = base.x + stickVec.x * (outerR * 0.85f),
                    y = base.y + stickVec.y * (outerR * 0.85f),
                )

                // Outer ring & crosshair guides
                drawCircle(accent.copy(alpha = 0.25f), radius = outerR, center = base, style = Stroke(2.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.12f), radius = deadR, center = base, style = Stroke(1.dp.toPx()))
                drawLine(Color.White.copy(alpha = 0.09f), Offset(base.x - outerR, base.y), Offset(base.x + outerR, base.y), 1.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.09f), Offset(base.x, base.y - outerR), Offset(base.x, base.y + outerR), 1.dp.toPx())

                // Direction vector line
                if (hypot(stickVec.x, stickVec.y) > config.deadZone) {
                    drawLine(accent.copy(alpha = 0.6f), base, thumbPos, 2.dp.toPx())
                }

                // Thumbstick
                drawCircle(Color(0xFF0B0C11), radius = thumbR + 2.dp.toPx(), center = thumbPos)
                drawCircle(accent, radius = thumbR, center = thumbPos)
                drawCircle(Color.White.copy(alpha = 0.35f), radius = thumbR * 0.42f, center = Offset(thumbPos.x - thumbR * 0.15f, thumbPos.y - thumbR * 0.18f))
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
                    tag = "vdc_joystick_draw_btn",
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
                    tag = "vdc_joystick_erase_btn",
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
                    color = if (manager.isDrawLocked) accent.copy(alpha = 0.3f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (manager.isDrawLocked) accent else StudioOutline),
                    modifier = Modifier
                        .width(62.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { manager.toggleDrawLock(latestBrush(), latestCommit, latestSmudge) }
                        .testTag("vdc_joystick_lock_btn"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        Icon(
                            if (manager.isDrawLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (manager.isDrawLocked) "Unlock Stroke" else "Lock Stroke",
                            tint = if (manager.isDrawLocked) accent else Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            if (manager.isDrawLocked) "On" else "Lock",
                            fontSize = 9.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 3.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable tap-to-lock Draw/Erase toggle button shared across all virtual controllers.
 * Tapping once locks the stroke ON so users can freely steer the joystick, mouse,
 * touchpad, D-pad, or precision pad with one thumb; tapping again commits the stroke.
 */
@Composable
fun HoldActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    tag: String,
    locked: Boolean = active,
    onToggle: () -> Unit,
) {
    val latestToggle by rememberUpdatedState(onToggle)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) accent else StudioSurfaceHigh,
        border = BorderStroke(
            width = if (active) 1.5.dp else 1.dp,
            color = if (active) Color.White else accent.copy(alpha = 0.5f),
        ),
        modifier = Modifier
            .width(62.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { latestToggle() }
            .testTag(tag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            Icon(
                if (locked) Icons.Rounded.Lock else icon,
                contentDescription = if (locked) "$label Locked (Tap to stop)" else "Tap to lock $label",
                tint = if (active) Color(0xFF0D0D12) else accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) Color(0xFF0D0D12) else Color.White,
                modifier = Modifier.padding(start = 3.dp),
            )
        }
    }
}

/**
 * Fully functional Virtual Mouse controller with track surface, click/double-click actions,
 * left hold-to-draw button, right hold-to-erase button, and cursor lock toggle.
 */
@Composable
fun VirtualMousePad(
    config: VirtualMouseConfig,
    manager: DrawingControllerManager,
    brushSnapshot: () -> DrawingInputDispatcher.BrushSnapshot,
    onStrokeCommit: (StrokeElement) -> Unit,
    onFillTap: (Float, Float) -> Unit,
    onEyedropperTap: (Float, Float) -> Unit,
    onSelectTap: (Float, Float) -> Unit,
    onUndo: () -> Unit,
    onSmudgeStart: (Float, Float) -> Unit,
    compactWidthDp: Float? = null,
) {
    val accent = Color(config.theme.accentArgb)
    val wDp = (compactWidthDp ?: config.controllerSizeDp).coerceIn(112f, 240f).dp
    val latestCfg by rememberUpdatedState(config)
    val latestBrush by rememberUpdatedState(brushSnapshot)
    val latestCommit by rememberUpdatedState(onStrokeCommit)
    val latestSmudge by rememberUpdatedState(onSmudgeStart)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Left & Right mouse buttons — tap once to lock ON, tap again to unlock & commit
        val leftLocked = (manager.isDrawingHeld || manager.isDrawLocked) && !manager.isEraseMode
        val rightLocked = (manager.isDrawingHeld || manager.isDrawLocked) && manager.isEraseMode
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Surface(
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                color = if (leftLocked) accent else StudioSurfaceHigh,
                border = BorderStroke(if (leftLocked) 1.5.dp else 1.dp, if (leftLocked) Color.White else accent.copy(alpha = 0.6f)),
                modifier = Modifier
                    .width((wDp.value * 0.42f).dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                    .clickable {
                        if (latestCfg.holdToDraw) {
                            manager.toggleModeStrokeLock(
                                erase = false,
                                brush = latestBrush(),
                                onCommit = latestCommit,
                                onSmudgeStart = latestSmudge,
                            )
                        } else {
                            manager.dispatchClickAction(latestCfg.singleClickAction, latestBrush(), latestCommit, onFillTap, onEyedropperTap, onSelectTap)
                        }
                    }
                    .testTag("vdc_mouse_left_btn"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (leftLocked) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Draw Locked", tint = Color(0xFF0D0D12), modifier = Modifier.size(12.dp))
                    }
                    Text(
                        if (leftLocked) " L · Locked" else "L · Draw",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (leftLocked) Color(0xFF0D0D12) else Color.White,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(topStart = 6.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp),
                color = if (rightLocked) Color(0xFFFF6B6B) else StudioSurfaceHigh,
                border = BorderStroke(if (rightLocked) 1.5.dp else 1.dp, if (rightLocked) Color.White else Color(0xFFFF6B6B).copy(alpha = 0.6f)),
                modifier = Modifier
                    .width((wDp.value * 0.42f).dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 12.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                    .clickable {
                        if (latestCfg.holdToErase) {
                            manager.toggleModeStrokeLock(
                                erase = true,
                                brush = latestBrush(),
                                onCommit = latestCommit,
                                onSmudgeStart = latestSmudge,
                            )
                        } else {
                            manager.dispatchClickAction(
                                com.example.data.model.ClickAction.ERASE_TAP,
                                latestBrush(),
                                latestCommit,
                                onFillTap,
                                onEyedropperTap,
                                onSelectTap,
                            )
                        }
                    }
                    .testTag("vdc_mouse_right_btn"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (rightLocked) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Erase Locked", tint = Color(0xFF0D0D12), modifier = Modifier.size(12.dp))
                    }
                    Text(
                        if (rightLocked) " R · Locked" else "R · Erase",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (rightLocked) Color(0xFF0D0D12) else Color.White,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (config.cursorLocked) accent.copy(alpha = 0.3f) else StudioSurfaceHigh,
                border = BorderStroke(1.dp, if (config.cursorLocked) accent else StudioOutline),
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { manager.updateMouse { it.copy(cursorLocked = !it.cursorLocked) } }
                    .testTag("vdc_mouse_lock_btn"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (config.cursorLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = "Lock Cursor",
                        tint = if (config.cursorLocked) accent else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Virtual Mouse movement surface
        Box(
            modifier = Modifier
                .width(wDp)
                .height((wDp.value * 0.56f).dp.coerceAtLeast(72.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(Color(config.theme.surfaceArgb).copy(alpha = 0.85f))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (!manager.isDrawLocked) {
                                manager.dispatchClickAction(latestCfg.singleClickAction, latestBrush(), latestCommit, onFillTap, onEyedropperTap, onSelectTap)
                            }
                        },
                        onDoubleTap = {
                            if (!manager.isDrawLocked) {
                                manager.dispatchDoubleClickAction(latestCfg.doubleClickAction, onUndo, onEyedropperTap)
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var prev = down.position
                        manager.beginLiveMoveGesture()
                        do {
                            val event = awaitPointerEvent()
                            val ptr = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (ptr == null || !ptr.pressed) break
                            val dx = ptr.position.x - prev.x
                            val dy = ptr.position.y - prev.y
                            prev = ptr.position
                            if (!latestCfg.cursorLocked && (kotlin.math.abs(dx) > 0.2f || kotlin.math.abs(dy) > 0.2f)) {
                                val d = PointerMovementEngine.computeMouseDelta(dx, dy, size.width.toFloat(), latestCfg, manager.isPrecisionActive)
                                manager.moveCursorByCanvasDelta(d.x, d.y, canvasRelative = true)
                            }
                            ptr.consume()
                        } while (true)
                        manager.endLiveMoveGesture()
                    }
                }
                .testTag("vdc_mouse_surface"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    config.cursorLocked -> "Cursor Locked"
                    manager.isDrawLocked && manager.isEraseMode -> "R · ERASE LOCKED — Slide to erase"
                    manager.isDrawLocked -> "L · DRAW LOCKED — Slide to draw"
                    else -> "Slide to move · Tap L/R to lock"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (manager.isDrawLocked && !config.cursorLocked) accent else Color.White.copy(alpha = 0.42f),
                fontSize = 10.sp,
                fontWeight = if (manager.isDrawLocked) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}
