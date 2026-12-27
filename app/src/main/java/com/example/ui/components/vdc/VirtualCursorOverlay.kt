package com.example.ui.components.vdc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ControllerType
import com.example.data.model.CursorShape
import com.example.data.model.DrawingTool
import com.example.data.model.LoupePosition
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SelectMode
import com.example.data.model.UniversalControllerSettings
import com.example.data.model.VirtualControllerStore
import com.example.engine.CanvasRenderer
import com.example.engine.DrawingControllerManager
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Shared cursor glyph renderer used by both the live canvas overlay and the settings
 * sheet live previews so users see the exact pointer icon, size, stroke, halo, and color.
 */
fun DrawScope.drawCursorGlyph(
    shape: CursorShape,
    center: Offset,
    radiusPx: Float,
    color: Color,
    strokeWidthPx: Float,
    showHalo: Boolean = true,
    showCenterDot: Boolean = true,
    brushRadiusPx: Float? = null,
) {
    val px = center.x
    val py = center.y
    val r = radiusPx.coerceIn(6f, 64f)
    val halo = Color(0xCC0D0D12).copy(alpha = (0.82f * color.alpha).coerceIn(0f, 0.9f))
    val strokeW = strokeWidthPx.coerceIn(1f, 8f)

    when (shape) {
        CursorShape.CROSSHAIR -> {
            val gap = r * 0.28f
            if (showHalo) {
                drawLine(halo, Offset(px - r, py), Offset(px - gap, py), strokeWidth = strokeW + 2.2f, cap = StrokeCap.Round)
                drawLine(halo, Offset(px + gap, py), Offset(px + r, py), strokeWidth = strokeW + 2.2f, cap = StrokeCap.Round)
                drawLine(halo, Offset(px, py - r), Offset(px, py - gap), strokeWidth = strokeW + 2.2f, cap = StrokeCap.Round)
                drawLine(halo, Offset(px, py + gap), Offset(px, py + r), strokeWidth = strokeW + 2.2f, cap = StrokeCap.Round)
            }
            drawLine(color, Offset(px - r, py), Offset(px - gap, py), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(color, Offset(px + gap, py), Offset(px + r, py), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(color, Offset(px, py - r), Offset(px, py - gap), strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(color, Offset(px, py + gap), Offset(px, py + r), strokeWidth = strokeW, cap = StrokeCap.Round)
            if (showCenterDot) drawCircle(color, radius = 2.4.dp.toPx(), center = center)
        }
        CursorShape.PRECISION_RETICLE -> {
            if (showHalo) {
                drawCircle(halo, radius = r * 0.72f, center = center, style = Stroke(strokeW + 2f))
                drawLine(halo, Offset(px - r * 1.15f, py), Offset(px - r * 0.22f, py), strokeWidth = strokeW + 1.5f)
                drawLine(halo, Offset(px + r * 0.22f, py), Offset(px + r * 1.15f, py), strokeWidth = strokeW + 1.5f)
                drawLine(halo, Offset(px, py - r * 1.15f), Offset(px, py - r * 0.22f), strokeWidth = strokeW + 1.5f)
                drawLine(halo, Offset(px, py + r * 0.22f), Offset(px, py + r * 1.15f), strokeWidth = strokeW + 1.5f)
            }
            drawCircle(color, radius = r * 0.72f, center = center, style = Stroke(strokeW * 0.85f))
            drawLine(color, Offset(px - r * 1.15f, py), Offset(px - r * 0.22f, py), strokeWidth = strokeW * 0.8f)
            drawLine(color, Offset(px + r * 0.22f, py), Offset(px + r * 1.15f, py), strokeWidth = strokeW * 0.8f)
            drawLine(color, Offset(px, py - r * 1.15f), Offset(px, py - r * 0.22f), strokeWidth = strokeW * 0.8f)
            drawLine(color, Offset(px, py + r * 0.22f), Offset(px, py + r * 1.15f), strokeWidth = strokeW * 0.8f)
            if (showCenterDot) drawCircle(Color.White.copy(alpha = color.alpha), radius = 2.dp.toPx(), center = center)
        }
        CursorShape.ARROW -> {
            val path = Path().apply {
                moveTo(px, py)
                lineTo(px, py + r * 1.38f)
                lineTo(px + r * 0.42f, py + r * 1.0f)
                lineTo(px + r * 0.96f, py + r * 0.98f)
                close()
            }
            if (showHalo) drawPath(path, color = halo, style = Stroke(width = strokeW + 2.4f, join = StrokeJoin.Round))
            drawPath(path, color = color)
            drawPath(path, color = Color.White.copy(alpha = color.alpha), style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round))
        }
        CursorShape.STYLUS_PEN -> {
            val nib = Path().apply {
                moveTo(px, py)
                lineTo(px + r * 0.9f, py - r * 0.55f)
                lineTo(px + r * 1.15f, py - r * 0.30f)
                lineTo(px + r * 0.62f, py - r * 0.02f)
                close()
            }
            val body = Path().apply {
                moveTo(px + r * 0.62f, py - r * 0.02f)
                lineTo(px + r * 1.15f, py - r * 0.30f)
                lineTo(px + r * 1.55f, py - r * 0.72f)
                lineTo(px + r * 1.25f, py - r * 1.02f)
                lineTo(px + r * 0.85f, py - r * 0.60f)
                close()
            }
            if (showHalo) {
                drawPath(nib, color = halo, style = Stroke(width = strokeW + 2.2f, join = StrokeJoin.Round))
                drawPath(body, color = halo, style = Stroke(width = strokeW + 2.2f, join = StrokeJoin.Round))
            }
            drawPath(nib, color = Color.White.copy(alpha = color.alpha))
            drawPath(body, color = color)
            if (showCenterDot) drawCircle(color, radius = 2.dp.toPx(), center = center)
        }
        CursorShape.POINTER_HAND -> {
            val tip = Path().apply {
                moveTo(px, py)
                lineTo(px + r * 0.32f, py + r * 1.22f)
                lineTo(px + r * 0.58f, py + r * 0.80f)
                lineTo(px + r * 1.08f, py + r * 1.22f)
                lineTo(px + r * 1.26f, py + r * 1.02f)
                lineTo(px + r * 0.78f, py + r * 0.60f)
                lineTo(px + r * 1.20f, py + r * 0.36f)
                close()
            }
            if (showHalo) drawPath(tip, color = halo, style = Stroke(width = strokeW + 2.4f, join = StrokeJoin.Round))
            drawPath(tip, color = color)
            drawPath(tip, color = Color.White.copy(alpha = color.alpha), style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round))
        }
        CursorShape.DOT -> {
            if (showHalo) drawCircle(halo, radius = (r * 0.38f).coerceAtLeast(5.dp.toPx()), center = center)
            drawCircle(color, radius = (r * 0.28f).coerceAtLeast(3.5.dp.toPx()), center = center)
            if (showCenterDot) drawCircle(Color.White.copy(alpha = color.alpha), radius = 1.5.dp.toPx(), center = center)
        }
        CursorShape.RING -> {
            if (showHalo) drawCircle(halo, radius = r * 0.68f, center = center, style = Stroke(strokeW + 2f))
            drawCircle(color, radius = r * 0.68f, center = center, style = Stroke(strokeW))
            if (showCenterDot) drawCircle(color, radius = 2.dp.toPx(), center = center)
        }
        CursorShape.BRUSH_OUTLINE -> {
            val brushR = (brushRadiusPx ?: (r * 0.82f)).coerceAtLeast(4.dp.toPx())
            if (showHalo) drawCircle(halo, radius = brushR, center = center, style = Stroke(strokeW + 1.6f))
            drawCircle(color, radius = brushR, center = center, style = Stroke(strokeW.coerceAtLeast(1.3.dp.toPx())))
            if (showCenterDot) drawCircle(color, radius = 1.8.dp.toPx(), center = center)
        }
        CursorShape.DIAMOND -> {
            val d = Path().apply {
                moveTo(px, py - r * 0.85f)
                lineTo(px + r * 0.85f, py)
                lineTo(px, py + r * 0.85f)
                lineTo(px - r * 0.85f, py)
                close()
            }
            if (showHalo) drawPath(d, color = halo, style = Stroke(width = strokeW + 2.2f, join = StrokeJoin.Round))
            drawPath(d, color = color, style = Stroke(width = strokeW, join = StrokeJoin.Round))
            if (showCenterDot) drawCircle(Color.White.copy(alpha = color.alpha), radius = 2.dp.toPx(), center = center)
        }
        CursorShape.TARGET_SCOPE -> {
            if (showHalo) drawCircle(halo, radius = r * 0.62f, center = center, style = Stroke(strokeW + 2f))
            drawCircle(color, radius = r * 0.62f, center = center, style = Stroke(strokeW * 0.9f))
            val inner = r * 0.42f
            val outer = r * 1.05f
            listOf(
                Offset(px - outer, py) to Offset(px - inner, py),
                Offset(px + inner, py) to Offset(px + outer, py),
                Offset(px, py - outer) to Offset(px, py - inner),
                Offset(px, py + inner) to Offset(px, py + outer),
            ).forEach { (a, b) ->
                if (showHalo) drawLine(halo, a, b, strokeWidth = strokeW + 1.6f, cap = StrokeCap.Round)
                drawLine(color, a, b, strokeWidth = strokeW, cap = StrokeCap.Round)
            }
            if (showCenterDot) drawCircle(color, radius = 2.2.dp.toPx(), center = center)
        }
        CursorShape.PLUS_THIN -> {
            if (showHalo) {
                drawLine(halo, Offset(px - r, py), Offset(px + r, py), strokeWidth = strokeW + 1.6f, cap = StrokeCap.Round)
                drawLine(halo, Offset(px, py - r), Offset(px, py + r), strokeWidth = strokeW + 1.6f, cap = StrokeCap.Round)
            }
            drawLine(color, Offset(px - r, py), Offset(px + r, py), strokeWidth = (strokeW * 0.72f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
            drawLine(color, Offset(px, py - r), Offset(px, py + r), strokeWidth = (strokeW * 0.72f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
            if (showCenterDot) drawCircle(Color.White.copy(alpha = color.alpha), radius = 1.6.dp.toPx(), center = center)
        }
        CursorShape.STAR_SPARK -> {
            val s = r * 0.92f
            val k = r * 0.24f
            val star = Path().apply {
                moveTo(px, py - s)
                lineTo(px + k, py - k)
                lineTo(px + s, py)
                lineTo(px + k, py + k)
                lineTo(px, py + s)
                lineTo(px - k, py + k)
                lineTo(px - s, py)
                lineTo(px - k, py - k)
                close()
            }
            if (showHalo) drawPath(star, color = halo, style = Stroke(width = strokeW + 2f, join = StrokeJoin.Round))
            drawPath(star, color = color)
            if (showCenterDot) drawCircle(Color.White.copy(alpha = color.alpha), radius = 1.8.dp.toPx(), center = center)
        }
    }
}

/**
 * Compact grid of all 12 pointer/cursor icon choices with live drawn previews.
 */
@Composable
fun CursorIconPickerGrid(
    selected: CursorShape,
    color: Color,
    onSelect: (CursorShape) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CursorShape.entries.chunked(4).forEach { rowShapes ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowShapes.forEach { shape ->
                    val isSel = shape == selected
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) color.copy(alpha = 0.20f) else StudioSurfaceHigh,
                        border = BorderStroke(if (isSel) 1.5.dp else 1.dp, if (isSel) color else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(shape) }
                            .testTag("vdc_cursor_shape_${shape.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Canvas(modifier = Modifier.size(26.dp)) {
                                drawCursorGlyph(
                                    shape = shape,
                                    center = when (shape) {
                                        CursorShape.ARROW, CursorShape.POINTER_HAND -> Offset(size.width * 0.28f, size.height * 0.22f)
                                        CursorShape.STYLUS_PEN -> Offset(size.width * 0.20f, size.height * 0.72f)
                                        else -> Offset(size.width * 0.5f, size.height * 0.5f)
                                    },
                                    radiusPx = size.minDimension * 0.36f,
                                    color = if (isSel) color else Color.White.copy(alpha = 0.85f),
                                    strokeWidthPx = 1.6.dp.toPx(),
                                    showHalo = false,
                                )
                            }
                            Text(
                                text = shape.label,
                                fontSize = 9.sp,
                                color = if (isSel) Color.White else TextSecondary,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full live cursor customization panel shared by Universal Settings and individual controller sheets.
 */
@Composable
fun CursorCustomizationSection(
    universal: UniversalControllerSettings,
    themeAccent: Color,
    onUpdateUniversal: ((UniversalControllerSettings) -> UniversalControllerSettings) -> Unit,
    onSyncMouseShapeAndSize: ((CursorShape?, Float?, Long?) -> Unit)? = null,
) {
    val activeColor = if (universal.useThemeColorForCursor) themeAccent else Color(universal.cursorColorArgb)
    val cursorColors = listOf(0xFFFF1F71L, 0xFF00B8FFL, 0xFFFFC845L, 0xFF2ED573L, 0xFF8B5CF6L, 0xFFFFFFFFL, 0xFF16161DL)

    VdcSectionHeader("Pointer & Cursor Icon", activeColor)
    // Live preview card
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0E0F16),
        border = BorderStroke(1.dp, activeColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${universal.cursorShape.label} Pointer", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Size ${universal.cursorSizeDp.toInt()}dp · Line ${"%.1f".format(universal.cursorStrokeWidthDp)}dp · ${(universal.cursorOpacity * 100).toInt()}%",
                    color = TextSecondary,
                    fontSize = 10.sp,
                )
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF191C28)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = when (universal.cursorShape) {
                        CursorShape.ARROW, CursorShape.POINTER_HAND -> Offset(size.width * 0.34f, size.height * 0.28f)
                        CursorShape.STYLUS_PEN -> Offset(size.width * 0.24f, size.height * 0.72f)
                        else -> Offset(size.width * 0.5f, size.height * 0.5f)
                    }
                    drawCursorGlyph(
                        shape = universal.cursorShape,
                        center = c,
                        radiusPx = (universal.cursorSizeDp.dp.toPx() * 0.46f).coerceIn(7f, 24f),
                        color = activeColor.copy(alpha = universal.cursorOpacity),
                        strokeWidthPx = universal.cursorStrokeWidthDp.dp.toPx(),
                        showHalo = universal.showCursorHalo,
                        showCenterDot = universal.showCursorCenterDot,
                    )
                }
            }
        }
    }

    CursorIconPickerGrid(
        selected = universal.cursorShape,
        color = activeColor,
        onSelect = { shape ->
            onUpdateUniversal { it.copy(cursorShape = shape) }
            onSyncMouseShapeAndSize?.invoke(shape, null, null)
        },
    )

    VdcSliderRow("Pointer Size", "${universal.cursorSizeDp.toInt()}dp", universal.cursorSizeDp, 14f..56f, activeColor) { v ->
        onUpdateUniversal { it.copy(cursorSizeDp = v) }
        onSyncMouseShapeAndSize?.invoke(null, v, null)
    }
    VdcSliderRow("Pointer Line Thickness", "${"%.1f".format(universal.cursorStrokeWidthDp)}dp", universal.cursorStrokeWidthDp, 1.0f..4.0f, activeColor) { v ->
        onUpdateUniversal { it.copy(cursorStrokeWidthDp = v) }
    }
    VdcSliderRow("Pointer Opacity", "${(universal.cursorOpacity * 100).toInt()}%", universal.cursorOpacity, 0.3f..1f, activeColor) { v ->
        onUpdateUniversal { it.copy(cursorOpacity = v) }
    }
    VdcSliderRow("Pointer Y Offset", "${universal.cursorOffsetYDp.toInt()}dp", universal.cursorOffsetYDp, -32f..32f, activeColor) { v ->
        onUpdateUniversal { it.copy(cursorOffsetYDp = v) }
    }
    VdcSwitchRow("Match Controller Theme Color", universal.useThemeColorForCursor, activeColor) { v ->
        onUpdateUniversal { it.copy(useThemeColorForCursor = v) }
    }
    if (!universal.useThemeColorForCursor) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Custom Color", color = TextSecondary, fontSize = 11.sp)
            cursorColors.forEach { argb ->
                val sel = (universal.cursorColorArgb and 0xFFFFFFL) == (argb and 0xFFFFFFL)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(argb))
                        .border(if (sel) 2.5.dp else 1.dp, if (sel) Color.White else StudioOutline, RoundedCornerShape(13.dp))
                        .clickable {
                            onUpdateUniversal { it.copy(cursorColorArgb = argb) }
                            onSyncMouseShapeAndSize?.invoke(null, null, argb)
                        },
                )
            }
        }
    }
    VdcSwitchRow("Show Center Pinpoint Dot", universal.showCursorCenterDot, activeColor) { v ->
        onUpdateUniversal { it.copy(showCursorCenterDot = v) }
    }
    VdcSwitchRow("Show Contrast Halo", universal.showCursorHalo, activeColor) { v ->
        onUpdateUniversal { it.copy(showCursorHalo = v) }
    }
    VdcSwitchRow("Show Active Draw Ring", universal.showCursorActiveRing, activeColor) { v ->
        onUpdateUniversal { it.copy(showCursorActiveRing = v) }
    }
    VdcSwitchRow("Show Tool Label Badge", universal.showCursorToolBadge, activeColor) { v ->
        onUpdateUniversal { it.copy(showCursorToolBadge = v) }
    }
}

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

    val u = store.universal
    val showCursor = when (store.selectedType) {
        ControllerType.MOUSE -> u.showCursor && store.mouse.cursorVisible
        else -> u.showCursor
    }

    val cx = manager.cursorX
    val cy = manager.cursorY
    val drawing = manager.isDrawingHeld || manager.isDrawLocked || manager.isLassoActive || manager.isSelectDragActive
    val erasing = manager.isEraseMode || manager.activeTool == DrawingTool.ERASER

    val baseThemeAccent = when (store.selectedType) {
        ControllerType.MOUSE -> if (u.useThemeColorForCursor) Color(store.mouse.cursorColorArgb) else Color(u.cursorColorArgb)
        ControllerType.PRECISION -> Color(store.precision.theme.accentArgb)
        ControllerType.JOYSTICK -> Color(store.joystick.theme.accentArgb)
        ControllerType.DIRECTIONAL -> Color(store.directional.theme.accentArgb)
        ControllerType.TOUCHPAD -> Color(store.touchpad.theme.accentArgb)
        else -> Color(store.hybrid.theme.accentArgb)
    }

    val cursorColor = when {
        erasing -> Color(0xFFFF6B6B)
        manager.activeTool == DrawingTool.SELECT && manager.activeSelectMode == SelectMode.LASSO -> Color(0xFF00E5A3)
        manager.activeTool == DrawingTool.FILL -> Color(0xFFFFB800)
        manager.activeTool == DrawingTool.EYEDROPPER -> Color(0xFF00D4FF)
        manager.activeTool == DrawingTool.TEXT -> Color(0xFFFFD166)
        u.useThemeColorForCursor -> baseThemeAccent
        else -> Color(u.cursorColorArgb)
    }.copy(alpha = u.cursorOpacity.coerceIn(0.3f, 1f))

    val shape = when (store.selectedType) {
        ControllerType.MOUSE -> store.mouse.cursorShape
        else -> u.cursorShape
    }

    val sizeDp = when (store.selectedType) {
        ControllerType.MOUSE -> store.mouse.cursorSizeDp
        ControllerType.PRECISION -> maxOf(u.cursorSizeDp, store.precision.crosshairSizeDp * 0.85f)
        else -> u.cursorSizeDp
    }

    if (showCursor) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val px = cx * size.width
            val py = (cy * size.height + u.cursorOffsetYDp.dp.toPx()).coerceIn(0f, size.height)
            val center = Offset(px, py)
            val r = (sizeDp.dp.toPx() * 0.5f).coerceIn(7f, 48f)
            val strokeW = (if (drawing) u.cursorStrokeWidthDp + 0.6f else u.cursorStrokeWidthDp).dp.toPx()

            // Outer active-stroke ring when drawing or precision mode is locked
            if (u.showCursorActiveRing && (drawing || manager.isPrecisionActive)) {
                drawCircle(
                    color = if (drawing) cursorColor.copy(alpha = 0.22f) else Color(0x2200D4FF),
                    radius = r * 1.18f,
                    center = center,
                )
                drawCircle(
                    color = if (drawing) cursorColor else Color(0xFF00D4FF),
                    radius = r * 1.18f,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx()),
                )
            }

            drawCursorGlyph(
                shape = shape,
                center = center,
                radiusPx = r,
                color = cursorColor,
                strokeWidthPx = strokeW,
                showHalo = u.showCursorHalo,
                showCenterDot = u.showCursorCenterDot,
                brushRadiusPx = (brushSizeNorm * size.minDimension * 0.5f).coerceAtLeast(4.dp.toPx()),
            )
        }
        val showToolBadge = u.showCursorToolBadge &&
            (erasing || manager.activeTool != DrawingTool.DRAW || manager.isLassoActive || manager.isSelectDragActive)
        if (showToolBadge && !isPlaying) {
            BoxWithConstraints(modifier = modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val badgeOffsetPx = with(density) { 16.dp.toPx() }
                val badgeWidthPx = with(density) { 78.dp.roundToPx() }
                val badgeHeightPx = with(density) { 26.dp.roundToPx() }
                val badgeX = (cx * constraints.maxWidth + badgeOffsetPx).roundToInt()
                    .coerceIn(8, (constraints.maxWidth - badgeWidthPx).coerceAtLeast(8))
                val badgeY = (cy * constraints.maxHeight + badgeOffsetPx).roundToInt()
                    .coerceIn(8, (constraints.maxHeight - badgeHeightPx).coerceAtLeast(8))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xDD0E1018),
                    border = BorderStroke(1.dp, cursorColor.copy(alpha = 0.85f)),
                    modifier = Modifier.offset { IntOffset(badgeX, badgeY) },
                ) {
                    Text(
                        text = manager.activeToolCursorLabel(),
                        color = cursorColor,
                        fontSize = TextUnit(8.5f, TextUnitType.Sp),
                        fontWeight = FontWeight.Bold,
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
            val density = LocalDensity.current
            val loupePx = with(density) { loupeSize.toPx() }
            val padPx = with(density) { 8.dp.roundToPx() }
            val alignMod = when (cfg.previewPosition) {
                LoupePosition.TOP_LEFT -> Modifier.align(Alignment.TopStart).padding(8.dp)
                LoupePosition.TOP_RIGHT -> Modifier.align(Alignment.TopEnd).padding(8.dp)
                LoupePosition.BOTTOM_LEFT -> Modifier.align(Alignment.BottomStart).padding(8.dp)
                LoupePosition.ABOVE_CURSOR -> {
                    val gapPx = with(density) { 28.dp.toPx() }
                    val xOff = (cx * constraints.maxWidth - loupePx * 0.5f).roundToInt()
                        .coerceIn(padPx, (constraints.maxWidth - loupePx.roundToInt() - padPx).coerceAtLeast(padPx))
                    val yOff = (cy * constraints.maxHeight - loupePx - gapPx).roundToInt()
                        .coerceIn(padPx, (constraints.maxHeight - loupePx.roundToInt() - padPx).coerceAtLeast(padPx))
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
