package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.ControllerType
import com.example.data.model.CursorShape
import com.example.data.model.LoupePosition
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.VirtualControllerStore
import com.example.engine.CanvasRenderer
import com.example.engine.DrawingControllerManager
import kotlin.math.roundToInt

/**
 * Draws the live virtual cursor inside the canvas coordinate space (so it stays 100%
 * aligned under zoom, pan, and flip transforms) and optional precision magnified loupe.
 */
@Composable
fun VirtualCanvasCursorLayer(
    manager: DrawingControllerManager,
    store: VirtualControllerStore,
    project: ProjectData,
    currentFrameIndex: Int,
    activeLayerIndex: Int,
    brushSizeNorm: Float,
    isPlaying: Boolean,
    revision: Int,
    soloLayerIndex: Int? = null,
    activeLassoPolygon: List<NormalizedPoint> = emptyList(),
    modifier: Modifier = Modifier,
) {
    if (!store.enabled) return
    if (isPlaying && !store.universal.visibleDuringPlayback) return

    val showCursor = when (store.selectedType) {
        ControllerType.MOUSE -> store.universal.showCursor && store.mouse.cursorVisible
        else -> store.universal.showCursor
    }

    val cx = manager.cursorX
    val cy = manager.cursorY
    val drawing = manager.isDrawingHeld || manager.isDrawLocked || manager.isLassoActive || manager.isSelectDragActive
    val erasing = manager.isEraseMode || manager.activeTool == com.example.data.model.DrawingTool.ERASER

    val cursorColor = when {
        erasing -> Color(0xFFFF6B6B)
        manager.activeTool == com.example.data.model.DrawingTool.SELECT && manager.activeSelectMode == com.example.data.model.SelectMode.LASSO -> Color(0xFF00E5A3)
        manager.activeTool == com.example.data.model.DrawingTool.FILL -> Color(0xFFFFB800)
        manager.activeTool == com.example.data.model.DrawingTool.EYEDROPPER -> Color(0xFF00D4FF)
        manager.activeTool == com.example.data.model.DrawingTool.TEXT -> Color(0xFFFFD166)
        store.selectedType == ControllerType.MOUSE -> Color(store.mouse.cursorColorArgb)
        store.selectedType == ControllerType.PRECISION -> Color(store.precision.theme.accentArgb)
        store.selectedType == ControllerType.JOYSTICK -> Color(store.joystick.theme.accentArgb)
        store.selectedType == ControllerType.DIRECTIONAL -> Color(store.directional.theme.accentArgb)
        store.selectedType == ControllerType.TOUCHPAD -> Color(store.touchpad.theme.accentArgb)
        else -> Color(store.hybrid.theme.accentArgb)
    }

    val shape = when (store.selectedType) {
        ControllerType.PRECISION -> CursorShape.PRECISION_RETICLE
        ControllerType.MOUSE -> store.mouse.cursorShape
        else -> CursorShape.CROSSHAIR
    }

    val sizeDp = when (store.selectedType) {
        ControllerType.PRECISION -> store.precision.crosshairSizeDp
        ControllerType.MOUSE -> store.mouse.cursorSizeDp
        else -> 24f
    }

    if (showCursor) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val px = cx * size.width
            val py = cy * size.height
            val center = Offset(px, py)
            val r = (sizeDp.dp.toPx() * 0.5f).coerceIn(8f, 44f)
            val strokeW = if (drawing) 2.6.dp.toPx() else 1.8.dp.toPx()
            val halo = Color(0xCC0D0D12)

            // Outer active-stroke ring when drawing or locked
            if (drawing || manager.isPrecisionActive) {
                drawCircle(
                    color = if (drawing) cursorColor.copy(alpha = 0.25f) else Color(0x2200D4FF),
                    radius = r * 1.15f,
                    center = center,
                )
                drawCircle(
                    color = if (drawing) cursorColor else Color(0xFF00D4FF),
                    radius = r * 1.15f,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }

            when (shape) {
                CursorShape.CROSSHAIR -> {
                    val gap = r * 0.28f
                    drawLine(halo, Offset(px - r, py), Offset(px - gap, py), strokeWidth = strokeW + 2f, cap = StrokeCap.Round)
                    drawLine(halo, Offset(px + gap, py), Offset(px + r, py), strokeWidth = strokeW + 2f, cap = StrokeCap.Round)
                    drawLine(halo, Offset(px, py - r), Offset(px, py - gap), strokeWidth = strokeW + 2f, cap = StrokeCap.Round)
                    drawLine(halo, Offset(px, py + gap), Offset(px, py + r), strokeWidth = strokeW + 2f, cap = StrokeCap.Round)
                    drawLine(cursorColor, Offset(px - r, py), Offset(px - gap, py), strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawLine(cursorColor, Offset(px + gap, py), Offset(px + r, py), strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawLine(cursorColor, Offset(px, py - r), Offset(px, py - gap), strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawLine(cursorColor, Offset(px, py + gap), Offset(px, py + r), strokeWidth = strokeW, cap = StrokeCap.Round)
                    drawCircle(cursorColor, radius = 2.6.dp.toPx(), center = center)
                }
                CursorShape.PRECISION_RETICLE -> {
                    drawCircle(halo, radius = r * 0.72f, center = center, style = Stroke(strokeW + 2f))
                    drawCircle(cursorColor, radius = r * 0.72f, center = center, style = Stroke(strokeW * 0.85f))
                    drawLine(halo, Offset(px - r * 1.15f, py), Offset(px - r * 0.22f, py), strokeWidth = strokeW + 1.5f)
                    drawLine(halo, Offset(px + r * 0.22f, py), Offset(px + r * 1.15f, py), strokeWidth = strokeW + 1.5f)
                    drawLine(halo, Offset(px, py - r * 1.15f), Offset(px, py - r * 0.22f), strokeWidth = strokeW + 1.5f)
                    drawLine(halo, Offset(px, py + r * 0.22f), Offset(px, py + r * 1.15f), strokeWidth = strokeW + 1.5f)
                    drawLine(cursorColor, Offset(px - r * 1.15f, py), Offset(px - r * 0.22f, py), strokeWidth = strokeW * 0.8f)
                    drawLine(cursorColor, Offset(px + r * 0.22f, py), Offset(px + r * 1.15f, py), strokeWidth = strokeW * 0.8f)
                    drawLine(cursorColor, Offset(px, py - r * 1.15f), Offset(px, py - r * 0.22f), strokeWidth = strokeW * 0.8f)
                    drawLine(cursorColor, Offset(px, py + r * 0.22f), Offset(px, py + r * 1.15f), strokeWidth = strokeW * 0.8f)
                    drawCircle(Color.White, radius = 2.dp.toPx(), center = center)
                }
                CursorShape.ARROW -> {
                    val path = Path().apply {
                        moveTo(px, py)
                        lineTo(px, py + r * 1.45f)
                        lineTo(px + r * 0.42f, py + r * 1.05f)
                        lineTo(px + r * 0.98f, py + r * 1.05f)
                        close()
                    }
                    drawPath(path, color = halo, style = Stroke(width = 4.dp.toPx(), join = StrokeJoin.Round))
                    drawPath(path, color = cursorColor)
                    drawPath(path, color = Color.White, style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round))
                }
                CursorShape.DOT -> {
                    drawCircle(halo, radius = 6.dp.toPx(), center = center)
                    drawCircle(cursorColor, radius = 4.dp.toPx(), center = center)
                }
                CursorShape.RING -> {
                    drawCircle(halo, radius = r * 0.65f, center = center, style = Stroke(strokeW + 2f))
                    drawCircle(cursorColor, radius = r * 0.65f, center = center, style = Stroke(strokeW))
                    drawCircle(cursorColor, radius = 1.8.dp.toPx(), center = center)
                }
                CursorShape.BRUSH_OUTLINE -> {
                    val brushR = (brushSizeNorm * size.minDimension * 0.5f).coerceAtLeast(4.dp.toPx())
                    drawCircle(halo, radius = brushR, center = center, style = Stroke(strokeW + 1.5f))
                    drawCircle(cursorColor, radius = brushR, center = center, style = Stroke(1.5.dp.toPx()))
                    drawCircle(cursorColor, radius = 1.8.dp.toPx(), center = center)
                }
            }
        }
        val showToolBadge = erasing || manager.activeTool != com.example.data.model.DrawingTool.DRAW || manager.isLassoActive || manager.isSelectDragActive
        if (showToolBadge && !isPlaying) {
            BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                val badgeX = (cx * constraints.maxWidth + 24f).roundToInt().coerceIn(8, (constraints.maxWidth - 96).coerceAtLeast(8))
                val badgeY = (cy * constraints.maxHeight + 24f).roundToInt().coerceIn(8, (constraints.maxHeight - 36).coerceAtLeast(8))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xDD0E1018),
                    border = BorderStroke(1.dp, cursorColor.copy(alpha = 0.85f)),
                    modifier = Modifier.offset { IntOffset(badgeX, badgeY) },
                ) {
                    androidx.compose.material3.Text(
                        text = manager.activeToolCursorLabel(),
                        color = cursorColor,
                        fontSize = androidx.compose.ui.unit.TextUnit(8.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    // Magnified real-canvas loupe preview for Precision Controller
    if (store.selectedType == ControllerType.PRECISION && store.precision.showLoupe && !isPlaying) {
        val cfg = store.precision
        val loupeSize = cfg.previewSizeDp.coerceIn(76f, 168f).dp
        val mag = cfg.magnification.coerceIn(1.5f, 8f)
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val alignMod = when (cfg.previewPosition) {
                LoupePosition.TOP_LEFT -> Modifier.align(Alignment.TopStart).padding(8.dp)
                LoupePosition.TOP_RIGHT -> Modifier.align(Alignment.TopEnd).padding(8.dp)
                LoupePosition.BOTTOM_LEFT -> Modifier.align(Alignment.BottomStart).padding(8.dp)
                LoupePosition.ABOVE_CURSOR -> {
                    val xOff = (cx * constraints.maxWidth - loupeSize.value * 1.4f).roundToInt()
                        .coerceIn(8, (constraints.maxWidth - 180).coerceAtLeast(8))
                    val yOff = (cy * constraints.maxHeight - loupeSize.value * 2.8f).roundToInt()
                        .coerceIn(8, (constraints.maxHeight - 180).coerceAtLeast(8))
                    Modifier.offset { IntOffset(xOff, yOff) }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(project.backgroundColorArgb),
                border = BorderStroke(2.dp, Color(cfg.theme.accentArgb)),
                shadowElevation = 8.dp,
                modifier = alignMod.size(loupeSize),
            ) {
                Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rev = revision
                        if (rev >= 0) {
                            drawIntoCanvas { canvas ->
                                val nc = canvas.nativeCanvas
                                nc.save()
                                val targetW = size.width * mag
                                val targetH = size.height * mag
                                val tx = size.width * 0.5f - cx * targetW
                                val ty = size.height * 0.5f - cy * targetH
                                nc.translate(tx, ty)
                                CanvasRenderer.drawProjectFrame(
                                    canvas = nc,
                                    project = project,
                                    frameIndex = currentFrameIndex,
                                    width = targetW,
                                    height = targetH,
                                    includeOnionSkin = project.onionSkin.enabled,
                                    includeGrid = project.showGrid,
                                    activeLayerIndex = activeLayerIndex,
                                    activeStroke = manager.activeVirtualStroke,
                                    lassoPolygon = activeLassoPolygon,
                                    soloLayerIndex = soloLayerIndex,
                                    applyCamera = false,
                                )
                                nc.restore()
                            }
                            // Precision crosshair at center of loupe
                            val lcx = size.width * 0.5f
                            val lcy = size.height * 0.5f
                            drawLine(Color(cfg.theme.accentArgb), Offset(lcx - 10.dp.toPx(), lcy), Offset(lcx + 10.dp.toPx(), lcy), 1.4.dp.toPx())
                            drawLine(Color(cfg.theme.accentArgb), Offset(lcx, lcy - 10.dp.toPx()), Offset(lcx, lcy + 10.dp.toPx()), 1.4.dp.toPx())
                        }
                    }
                }
            }
        }
    }
}
