package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LassoSelectionOp
import com.example.data.model.NormalizedPoint
import com.example.engine.FxIsolationEngine
import com.example.engine.FxViewMode
import com.example.engine.FxWorkspaceTool
import com.example.engine.LassoEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.TextSecondary
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private val STAGE_EMERALD = Color(0xFF00E5A3)
private val STAGE_AMBER = Color(0xFFFFB800)

/**
 * Interactive FX Studio preview canvas supporting:
 * - Separate rendering buffers (unselected onion-skin reference + isolated live FX + wipe compare)
 * - Exact zoom & pan via 2-finger pinch/drag with pixel-aligned coordinate inverse mapping
 * - Live Lasso, Marquee Box, Tap-pick, Isolated Paint, Isolated Erase, and Move gestures
 * - Animated marching-ants selection outlines & 4-corner Perspective handles
 */
@Composable
fun FxInteractiveStage(
    compositeBitmap: Bitmap?,
    aspectRatio: Float,
    activeTool: FxWorkspaceTool,
    lassoOp: LassoSelectionOp,
    viewMode: FxViewMode,
    onionOpacity: Float,
    isolationEnabled: Boolean,
    hasSelection: Boolean,
    showSelectionOutline: Boolean,
    selectionPolygons: List<List<NormalizedPoint>>,
    selectionBoundsNorm: RectF?,
    splitFraction: Float,
    onSplitChange: (Float) -> Unit,
    showCornerHandles: Boolean,
    cornerQuad: List<NormalizedPoint>,
    onCornerDrag: (Int, NormalizedPoint) -> Unit,
    brushColorArgb: Long,
    brushSizeNorm: Float,
    brushOpacity: Float = 1f,
    zoom: Float,
    panX: Float,
    panY: Float,
    onZoomPanChange: (nextZoom: Float, nextPanX: Float, nextPanY: Float) -> Unit,
    onLassoComplete: (List<NormalizedPoint>) -> Unit,
    onTapPickElement: (NormalizedPoint) -> Unit,
    onPaintStrokeComplete: (pointsCanvasNorm: List<NormalizedPoint>, isEraser: Boolean) -> Unit,
    onMoveSelectionDelta: (dxCanvasNorm: Float, dyCanvasNorm: Float, finished: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeCornerIdx by remember { mutableIntStateOf(-1) }
    var draggingWipe by remember { mutableStateOf(false) }

    val livePoints = remember { mutableStateListOf<NormalizedPoint>() }
    var rectStart by remember { mutableStateOf<NormalizedPoint?>(null) }
    var rectEnd by remember { mutableStateOf<NormalizedPoint?>(null) }
    var lastMovePt by remember { mutableStateOf<NormalizedPoint?>(null) }

    val infiniteTransition = rememberInfiniteTransition(label = "fx_ants")
    val antsPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "fx_ants_phase",
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF14151C))
            .border(
                width = 1.dp,
                color = if (hasSelection && isolationEnabled) STAGE_EMERALD.copy(alpha = 0.55f) else StudioOutlineSubtle,
                shape = RoundedCornerShape(14.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Checkerboard transparency backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 14.dp.toPx()
            val cA = Color(0xFF1C1E27)
            val cB = Color(0xFF232531)
            val cols = (size.width / step).toInt() + 1
            val rows = (size.height / step).toInt() + 1
            for (r in 0..rows) {
                for (c in 0..cols) {
                    drawRect(
                        color = if ((r + c) % 2 == 0) cA else cB,
                        topLeft = Offset(c * step, r * step),
                        size = Size(step, step),
                    )
                }
            }
        }

        // Main interactive canvas stage
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .pointerInput(
                    activeTool,
                    showCornerHandles,
                    cornerQuad,
                    aspectRatio,
                    zoom,
                    panX,
                    panY,
                    hasSelection,
                ) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val vw = size.width.toFloat().coerceAtLeast(1f)
                        val vh = size.height.toFloat().coerceAtLeast(1f)
                        val scale = min(vw / aspectRatio, vh)
                        val imgW = (scale * aspectRatio).coerceAtLeast(1f)
                        val imgH = scale.coerceAtLeast(1f)

                        var isMultiTouch = false
                        var curZoom = zoom
                        var curPanX = panX
                        var curPanY = panY
                        val startPos = down.position
                        val startNorm = FxIsolationEngine.previewScreenToCanvasNorm(
                            startPos.x, startPos.y, vw, vh, aspectRatio, curZoom, curPanX, curPanY,
                        )
                        var totalDragPx = 0f

                        // Single-pointer start dispatch
                        when (activeTool) {
                            FxWorkspaceTool.VIEW -> {
                                if (showCornerHandles && cornerQuad.size == 4) {
                                    val hitIdx = cornerQuad.indexOfFirst { pt ->
                                        val (sx, sy) = FxIsolationEngine.canvasNormToPreviewScreen(
                                            pt.x, pt.y, vw, vh, aspectRatio, curZoom, curPanX, curPanY,
                                        )
                                        hypot(startPos.x - sx, startPos.y - sy) <= 44f
                                    }
                                    if (hitIdx >= 0) {
                                        activeCornerIdx = hitIdx
                                        draggingWipe = false
                                    } else {
                                        activeCornerIdx = -1
                                        draggingWipe = true
                                        onSplitChange(startNorm.x.coerceIn(0f, 1f))
                                    }
                                } else {
                                    activeCornerIdx = -1
                                    draggingWipe = true
                                    onSplitChange(startNorm.x.coerceIn(0f, 1f))
                                }
                            }
                            FxWorkspaceTool.LASSO -> {
                                livePoints.clear()
                                LassoEngine.appendFreehandPoint(livePoints, startNorm)
                            }
                            FxWorkspaceTool.RECT_SELECT -> {
                                rectStart = startNorm
                                rectEnd = startNorm
                            }
                            FxWorkspaceTool.BRUSH, FxWorkspaceTool.ERASER -> {
                                livePoints.clear()
                                livePoints.add(NormalizedPoint(startNorm.x, startNorm.y, 1f))
                            }
                            FxWorkspaceTool.MOVE -> {
                                lastMovePt = startNorm
                            }
                            FxWorkspaceTool.STROKE_PICK -> Unit
                        }

                        var prevSinglePos = startPos
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                // Smooth 2-finger pinch zoom & pan on any tool
                                if (!isMultiTouch) {
                                    isMultiTouch = true
                                    livePoints.clear()
                                    rectStart = null
                                    rectEnd = null
                                    lastMovePt = null
                                    activeCornerIdx = -1
                                    draggingWipe = false
                                }
                                val zChange = event.calculateZoom()
                                val pChange = event.calculatePan()
                                if (zChange != 1f || pChange != Offset.Zero) {
                                    val nextZ = (curZoom * zChange).coerceIn(0.6f, 5.0f)
                                    curPanX = (curPanX + pChange.x).coerceIn(-imgW * 2.2f, imgW * 2.2f)
                                    curPanY = (curPanY + pChange.y).coerceIn(-imgH * 2.2f, imgH * 2.2f)
                                    curZoom = nextZ
                                    onZoomPanChange(curZoom, curPanX, curPanY)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                continue
                            }

                            if (isMultiTouch) continue

                            val ch = pressed.first()
                            val pos = ch.position
                            val stepDist = hypot(pos.x - prevSinglePos.x, pos.y - prevSinglePos.y)
                            totalDragPx += stepDist
                            prevSinglePos = pos
                            val norm = FxIsolationEngine.previewScreenToCanvasNorm(
                                pos.x, pos.y, vw, vh, aspectRatio, curZoom, curPanX, curPanY,
                            )

                            when (activeTool) {
                                FxWorkspaceTool.VIEW -> {
                                    if (activeCornerIdx >= 0) {
                                        onCornerDrag(
                                            activeCornerIdx,
                                            NormalizedPoint(norm.x.coerceIn(-0.15f, 1.15f), norm.y.coerceIn(-0.15f, 1.15f)),
                                        )
                                    } else if (draggingWipe) {
                                        onSplitChange(norm.x.coerceIn(0f, 1f))
                                    }
                                }
                                FxWorkspaceTool.LASSO -> {
                                    LassoEngine.appendFreehandPoint(livePoints, norm)
                                }
                                FxWorkspaceTool.RECT_SELECT -> {
                                    rectEnd = norm
                                }
                                FxWorkspaceTool.BRUSH, FxWorkspaceTool.ERASER -> {
                                    if (livePoints.isEmpty() || hypot(norm.x - livePoints.last().x, norm.y - livePoints.last().y) >= 0.0025f) {
                                        livePoints.add(NormalizedPoint(norm.x, norm.y, 1f))
                                    }
                                }
                                FxWorkspaceTool.MOVE -> {
                                    val prev = lastMovePt
                                    if (prev != null && (norm.x != prev.x || norm.y != prev.y)) {
                                        onMoveSelectionDelta(norm.x - prev.x, norm.y - prev.y, false)
                                        lastMovePt = norm
                                    }
                                }
                                FxWorkspaceTool.STROKE_PICK -> Unit
                            }
                            if (ch.positionChanged()) ch.consume()
                        }

                        // Finalize single-pointer gesture
                        if (!isMultiTouch) {
                            when (activeTool) {
                                FxWorkspaceTool.LASSO -> {
                                    if (livePoints.size >= 4) {
                                        val smoothed = LassoEngine.smoothLassoPoints(livePoints.toList())
                                        onLassoComplete(smoothed)
                                    }
                                    livePoints.clear()
                                }
                                FxWorkspaceTool.RECT_SELECT -> {
                                    val a = rectStart
                                    val b = rectEnd
                                    if (a != null && b != null) {
                                        val poly = FxIsolationEngine.rectToPolygon(a, b)
                                        if (poly.size >= 3) onLassoComplete(poly)
                                    }
                                    rectStart = null
                                    rectEnd = null
                                }
                                FxWorkspaceTool.STROKE_PICK -> {
                                    if (totalDragPx < 24f) {
                                        onTapPickElement(startNorm)
                                    }
                                }
                                FxWorkspaceTool.BRUSH -> {
                                    if (livePoints.isNotEmpty()) {
                                        onPaintStrokeComplete(livePoints.toList(), false)
                                    }
                                    livePoints.clear()
                                }
                                FxWorkspaceTool.ERASER -> {
                                    if (livePoints.isNotEmpty()) {
                                        onPaintStrokeComplete(livePoints.toList(), true)
                                    }
                                    livePoints.clear()
                                }
                                FxWorkspaceTool.MOVE -> {
                                    onMoveSelectionDelta(0f, 0f, true)
                                    lastMovePt = null
                                }
                                FxWorkspaceTool.VIEW -> Unit
                            }
                        }
                        activeCornerIdx = -1
                        draggingWipe = false
                    }
                }
                .testTag("fx_preview_wipe_canvas"),
        ) {
            val vw = size.width
            val vh = size.height
            val scale = min(vw / aspectRatio, vh)
            val imgW = scale * aspectRatio * zoom
            val imgH = scale * zoom
            val left = vw * 0.5f + panX - imgW * 0.5f
            val top = vh * 0.5f + panY - imgH * 0.5f
            val dstOff = IntOffset(left.roundToInt(), top.roundToInt())
            val dstSize = IntSize(imgW.roundToInt().coerceAtLeast(1), imgH.roundToInt().coerceAtLeast(1))

            // Draw composited 3-layer preview (reference + isolated selection + wipe)
            compositeBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                drawImage(image = bmp.asImageBitmap(), dstOffset = dstOff, dstSize = dstSize)
            }

            // Draw subtle image border
            drawRect(
                color = Color.White.copy(alpha = 0.14f),
                topLeft = Offset(left, top),
                size = Size(imgW, imgH),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Split-wipe divider handle
            if (splitFraction > 0.005f && activeTool == FxWorkspaceTool.VIEW) {
                val splitX = left + imgW * splitFraction.coerceIn(0f, 1f)
                drawLine(
                    color = Color.White,
                    start = Offset(splitX, top),
                    end = Offset(splitX, top + imgH),
                    strokeWidth = 2.dp.toPx(),
                )
                val cy = top + imgH * 0.5f
                drawCircle(Color(0xFF14151C), radius = 11.dp.toPx(), center = Offset(splitX, cy))
                drawCircle(STAGE_EMERALD, radius = 11.dp.toPx(), center = Offset(splitX, cy), style = Stroke(2.dp.toPx()))
                drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(splitX - 3.5.dp.toPx(), cy))
                drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(splitX + 3.5.dp.toPx(), cy))
            }

            // Animated marching-ants selection outlines (polygons + bounds box fallback)
            if (hasSelection && showSelectionOutline) {
                val dashWhite = PathEffect.dashPathEffect(floatArrayOf(14f, 14f), antsPhase)
                val dashDark = PathEffect.dashPathEffect(floatArrayOf(14f, 14f), antsPhase + 14f)
                val strokeW = 1.7.dp.toPx()

                val drawnPolys = selectionPolygons.filter { it.size >= 3 }
                if (drawnPolys.isNotEmpty()) {
                    drawnPolys.forEach { poly ->
                        val p = Path()
                        poly.forEachIndexed { i, pt ->
                            val (sx, sy) = FxIsolationEngine.canvasNormToPreviewScreen(
                                pt.x, pt.y, vw, vh, aspectRatio, zoom, panX, panY,
                            )
                            if (i == 0) p.moveTo(sx, sy) else p.lineTo(sx, sy)
                        }
                        p.close()
                        drawPath(p, Color(0xFF101218).copy(alpha = 0.85f), style = Stroke(strokeW + 1f, pathEffect = dashDark))
                        drawPath(p, STAGE_EMERALD, style = Stroke(strokeW, pathEffect = dashWhite))
                    }
                } else if (selectionBoundsNorm != null) {
                    val (sx1, sy1) = FxIsolationEngine.canvasNormToPreviewScreen(
                        selectionBoundsNorm.left, selectionBoundsNorm.top, vw, vh, aspectRatio, zoom, panX, panY,
                    )
                    val (sx2, sy2) = FxIsolationEngine.canvasNormToPreviewScreen(
                        selectionBoundsNorm.right, selectionBoundsNorm.bottom, vw, vh, aspectRatio, zoom, panX, panY,
                    )
                    val tl = Offset(minOf(sx1, sx2), minOf(sy1, sy2))
                    val sz = Size(kotlin.math.abs(sx2 - sx1).coerceAtLeast(2f), kotlin.math.abs(sy2 - sy1).coerceAtLeast(2f))
                    drawRect(Color(0xFF101218).copy(alpha = 0.8f), tl, sz, style = Stroke(strokeW + 1f, pathEffect = dashDark))
                    drawRect(STAGE_EMERALD, tl, sz, style = Stroke(strokeW, pathEffect = dashWhite))
                }
            }

            // Live freehand Lasso loop preview
            if (activeTool == FxWorkspaceTool.LASSO && livePoints.size >= 2) {
                val opColor = when (lassoOp) {
                    LassoSelectionOp.REPLACE -> OnionPrevBlue
                    LassoSelectionOp.ADD -> STAGE_EMERALD
                    LassoSelectionOp.SUBTRACT -> BrandPink
                }
                val path = Path()
                livePoints.forEachIndexed { i, pt ->
                    val (sx, sy) = FxIsolationEngine.canvasNormToPreviewScreen(
                        pt.x, pt.y, vw, vh, aspectRatio, zoom, panX, panY,
                    )
                    if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                }
                if (livePoints.size >= 3) {
                    val closePath = Path().apply {
                        addPath(path)
                        close()
                    }
                    drawPath(closePath, opColor.copy(alpha = 0.14f))
                }
                drawPath(
                    path = path,
                    color = opColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
                )
            }

            // Live Marquee Box selection preview
            val rA = rectStart
            val rB = rectEnd
            if (activeTool == FxWorkspaceTool.RECT_SELECT && rA != null && rB != null) {
                val opColor = when (lassoOp) {
                    LassoSelectionOp.REPLACE -> OnionPrevBlue
                    LassoSelectionOp.ADD -> STAGE_EMERALD
                    LassoSelectionOp.SUBTRACT -> BrandPink
                }
                val (sx1, sy1) = FxIsolationEngine.canvasNormToPreviewScreen(rA.x, rA.y, vw, vh, aspectRatio, zoom, panX, panY)
                val (sx2, sy2) = FxIsolationEngine.canvasNormToPreviewScreen(rB.x, rB.y, vw, vh, aspectRatio, zoom, panX, panY)
                val tl = Offset(minOf(sx1, sx2), minOf(sy1, sy2))
                val sz = Size(kotlin.math.abs(sx2 - sx1), kotlin.math.abs(sy2 - sy1))
                drawRect(opColor.copy(alpha = 0.14f), tl, sz)
                drawRect(opColor, tl, sz, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))))
            }

            // Live Paint / Eraser stroke preview
            if ((activeTool == FxWorkspaceTool.BRUSH || activeTool == FxWorkspaceTool.ERASER) && livePoints.size >= 2) {
                val path = Path()
                livePoints.forEachIndexed { i, pt ->
                    val (sx, sy) = FxIsolationEngine.canvasNormToPreviewScreen(
                        pt.x, pt.y, vw, vh, aspectRatio, zoom, panX, panY,
                    )
                    if (i == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                }
                val col = if (activeTool == FxWorkspaceTool.ERASER) {
                    STAGE_AMBER.copy(alpha = 0.72f)
                } else {
                    Color(brushColorArgb).copy(alpha = brushOpacity.coerceIn(0.05f, 1f))
                }
                val wPx = (brushSizeNorm * imgW).coerceIn(2f, 64f)
                drawPath(path, col, style = Stroke(width = wPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // Interactive 4-corner Perspective handles
            if (showCornerHandles && activeTool == FxWorkspaceTool.VIEW && cornerQuad.size == 4) {
                val pts = cornerQuad.map {
                    val (sx, sy) = FxIsolationEngine.canvasNormToPreviewScreen(
                        it.x, it.y, vw, vh, aspectRatio, zoom, panX, panY,
                    )
                    Offset(sx, sy)
                }
                val qPath = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(
                    path = qPath,
                    color = OnionPrevBlue.copy(alpha = 0.9f),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f))),
                )
                pts.forEachIndexed { idx, p ->
                    val hot = idx == activeCornerIdx
                    val rad = if (hot) 11.dp.toPx() else 9.dp.toPx()
                    drawCircle(Color(0xFF101218), radius = rad, center = p)
                    drawCircle(if (hot) BrandPink else STAGE_EMERALD, radius = rad, center = p, style = Stroke(2.5.dp.toPx()))
                    drawCircle(Color.White, radius = 2.5.dp.toPx(), center = p)
                }
            }
        }

        // Top status pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val badgeText = when {
                activeTool == FxWorkspaceTool.LASSO -> "LASSO · ${lassoOp.label.uppercase()}"
                activeTool == FxWorkspaceTool.RECT_SELECT -> "BOX SELECT · ${lassoOp.label.uppercase()}"
                activeTool == FxWorkspaceTool.STROKE_PICK -> "TAP PART · ${lassoOp.label.uppercase()}"
                activeTool == FxWorkspaceTool.BRUSH -> if (isolationEnabled && hasSelection) "PAINT · MASKED" else "PAINT"
                activeTool == FxWorkspaceTool.ERASER -> if (isolationEnabled && hasSelection) "ERASE · MASKED" else "ERASE"
                activeTool == FxWorkspaceTool.MOVE -> "DRAG TO MOVE"
                splitFraction >= 0.97f -> "BEFORE"
                splitFraction <= 0.03f && showCornerHandles -> "DRAG CORNERS"
                splitFraction > 0.03f -> "BEFORE | AFTER"
                isolationEnabled && hasSelection -> when (viewMode) {
                    FxViewMode.FULL_DRAWING -> "ISOLATED · FULL"
                    FxViewMode.SELECTED_ONLY -> "SELECTED ONLY"
                    FxViewMode.ISOLATED_ONION -> "ONION ${(onionOpacity * 100).roundToInt()}%"
                }
                else -> "LIVE FX · WIPE"
            }
            val badgeTint = when {
                activeTool == FxWorkspaceTool.BRUSH -> BrandPink
                activeTool == FxWorkspaceTool.ERASER -> STAGE_AMBER
                activeTool == FxWorkspaceTool.LASSO || activeTool == FxWorkspaceTool.RECT_SELECT -> STAGE_EMERALD
                splitFraction >= 0.97f -> TextSecondary
                showCornerHandles -> OnionPrevBlue
                isolationEnabled && hasSelection && viewMode == FxViewMode.ISOLATED_ONION -> OnionPrevBlue
                isolationEnabled && hasSelection -> STAGE_EMERALD
                else -> STAGE_EMERALD
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.68f),
            ) {
                Text(
                    text = badgeText,
                    color = badgeTint,
                    fontSize = 9.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
    }
}
