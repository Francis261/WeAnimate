package com.example.ui.components

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.data.model.NormalizedPoint
import com.example.engine.SelectionHandleLayout
import com.example.engine.SelectionHitTarget
import com.example.engine.SelectionInteractionEngine
import com.example.ui.theme.BrandPink
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val LassoEmerald = Color(0xFF00E5A3)
private val OverlayInkDark = Color(0xFF0C101A)
private val OverlayAmber = Color(0xFFFFB800)

/**
 * Unclipped, viewport-space overlay displaying the active selection's marching-ants
 * boundary, constant-DP bounding box, corner resize handles, rotation stem & knob,
 * dedicated floating Move pill, live drag feedback, and off-screen recovery indicator.
 */
@Composable
fun SelectionOverlayLayer(
    layout: SelectionHandleLayout,
    selectedLassoNorm: List<NormalizedPoint>,
    canvasW: Float,
    canvasH: Float,
    containerW: Float,
    containerH: Float,
    zoom: Float,
    panX: Float,
    panY: Float,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    marchingAntsPhase: Float,
    activeDragTarget: SelectionHitTarget,
    isLocked: Boolean,
    allowResizeAndRotate: Boolean,
    moveOnlyLocked: Boolean,
    dragDeltaPx: Offset,
    dragScaleFactor: Float,
    dragAngleDeg: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val d = density
        val isDragging = activeDragTarget != SelectionHitTarget.NONE
        val isMoving = activeDragTarget == SelectionHitTarget.MOVE || activeDragTarget == SelectionHitTarget.MOVE_HANDLE
        val isRotating = activeDragTarget == SelectionHitTarget.ROTATE
        val isResizing = activeDragTarget == SelectionHitTarget.RESIZE_TL ||
            activeDragTarget == SelectionHitTarget.RESIZE_TR ||
            activeDragTarget == SelectionHitTarget.RESIZE_BL ||
            activeDragTarget == SelectionHitTarget.RESIZE_BR

        // 1. Animated marching-ants lasso boundary mapped directly to screen space
        if (selectedLassoNorm.size >= 3) {
            val screenPts = SelectionInteractionEngine.lassoToScreenPoints(
                lassoNorm = selectedLassoNorm,
                canvasW = canvasW,
                canvasH = canvasH,
                containerW = containerW,
                containerH = containerH,
                zoom = zoom,
                panX = panX,
                panY = panY,
                flipHorizontal = flipHorizontal,
                flipVertical = flipVertical,
            )
            val path = buildSmoothComposePath(screenPts)
            drawPath(
                path = path,
                color = LassoEmerald.copy(alpha = if (isMoving) 0.14f else 0.08f),
            )
            drawPath(
                path = path,
                color = OverlayInkDark.copy(alpha = 0.72f),
                style = Stroke(width = 4.2f * d, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = path,
                color = LassoEmerald.copy(alpha = if (isMoving) 1f else 0.92f),
                style = Stroke(
                    width = (if (isMoving) 2.6f else 2.1f) * d,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * d, 6f * d), marchingAntsPhase * d),
                ),
            )
        }

        // 2. If dragged completely off-viewport, render a clear recovery arrow badge
        if (layout.isOffScreen) {
            drawOffScreenBadge(layout, d)
            return@Canvas
        }

        val accentColor = when {
            isLocked -> OverlayAmber
            moveOnlyLocked || isMoving -> LassoEmerald
            else -> BrandPink
        }

        // 3. Soft translucent lift glow behind the bounding box while dragging
        val boxRect = RectF(layout.leftPx, layout.topPx, layout.rightPx, layout.bottomPx)
        val boxSize = Size(boxRect.width().coerceAtLeast(1f), boxRect.height().coerceAtLeast(1f))
        if (isDragging) {
            drawRoundRect(
                color = accentColor.copy(alpha = 0.10f),
                topLeft = Offset(boxRect.left - 2f * d, boxRect.top - 2f * d),
                size = Size(boxSize.width + 4f * d, boxSize.height + 4f * d),
                cornerRadius = CornerRadius(8f * d, 8f * d),
            )
        }

        // High-contrast dark halo + crisp dashed box border (constant DP thickness at every zoom!)
        drawRoundRect(
            color = OverlayInkDark.copy(alpha = 0.55f),
            topLeft = Offset(boxRect.left, boxRect.top),
            size = boxSize,
            cornerRadius = CornerRadius(6f * d, 6f * d),
            style = Stroke(width = (if (isDragging) 3.8f else 3f) * d),
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(boxRect.left, boxRect.top),
            size = boxSize,
            cornerRadius = CornerRadius(6f * d, 6f * d),
            style = Stroke(
                width = (if (isDragging) 2.2f else 1.7f) * d,
                pathEffect = if (isMoving || moveOnlyLocked) null else PathEffect.dashPathEffect(floatArrayOf(6f * d, 4f * d), 0f),
            ),
        )

        // Subtle pivot crosshair while rotating or resizing
        if (isRotating || isResizing) {
            val ch = 9f * d
            drawLine(OverlayInkDark.copy(alpha = 0.65f), Offset(layout.centerXPx - ch, layout.centerYPx), Offset(layout.centerXPx + ch, layout.centerYPx), strokeWidth = 3f * d)
            drawLine(OverlayInkDark.copy(alpha = 0.65f), Offset(layout.centerXPx, layout.centerYPx - ch), Offset(layout.centerXPx, layout.centerYPx + ch), strokeWidth = 3f * d)
            drawLine(accentColor, Offset(layout.centerXPx - ch, layout.centerYPx), Offset(layout.centerXPx + ch, layout.centerYPx), strokeWidth = 1.5f * d)
            drawLine(accentColor, Offset(layout.centerXPx, layout.centerYPx - ch), Offset(layout.centerXPx, layout.centerYPx + ch), strokeWidth = 1.5f * d)
        }

        // 4. Resize corner knobs & top rotation knob (hidden in Move-Only mode or locked state)
        if (!isLocked && allowResizeAndRotate && !moveOnlyLocked) {
            val corners = listOf(
                Triple(layout.tlHandleX, layout.tlHandleY, activeDragTarget == SelectionHitTarget.RESIZE_TL),
                Triple(layout.trHandleX, layout.trHandleY, activeDragTarget == SelectionHitTarget.RESIZE_TR),
                Triple(layout.blHandleX, layout.blHandleY, activeDragTarget == SelectionHitTarget.RESIZE_BL),
                Triple(layout.brHandleX, layout.brHandleY, activeDragTarget == SelectionHitTarget.RESIZE_BR),
            )

            // Faint connector ticks when handles are pushed outward for compact boxes
            if (layout.isCompactBox) {
                val boxCorners = listOf(
                    layout.leftPx to layout.topPx,
                    layout.rightPx to layout.topPx,
                    layout.leftPx to layout.bottomPx,
                    layout.rightPx to layout.bottomPx,
                )
                corners.forEachIndexed { i, (hx, hy, _) ->
                    val (bx, by) = boxCorners[i]
                    drawLine(
                        color = accentColor.copy(alpha = 0.5f),
                        start = Offset(bx, by),
                        end = Offset(hx, hy),
                        strokeWidth = 1.2f * d,
                    )
                }
            }

            // Corner circular resize handles with dark shadow halo for visibility on white & dark canvas
            for ((hx, hy, active) in corners) {
                val r = (if (active) 9.5f else 7.5f) * d
                drawCircle(OverlayInkDark.copy(alpha = 0.35f), radius = r + 2.2f * d, center = Offset(hx, hy + 1f * d))
                drawCircle(if (active) BrandPink else Color.White, radius = r, center = Offset(hx, hy))
                drawCircle(
                    color = if (active) Color.White else BrandPink,
                    radius = r,
                    center = Offset(hx, hy),
                    style = Stroke(width = 2.4f * d),
                )
            }

            // Top rotation stem & knob
            val stemAnchorY = if (layout.isCompactBox) layout.tlHandleY else layout.topPx
            drawLine(
                color = OverlayInkDark.copy(alpha = 0.5f),
                start = Offset(layout.centerXPx, stemAnchorY),
                end = Offset(layout.rotateXPx, layout.rotateYPx),
                strokeWidth = 3.2f * d,
            )
            drawLine(
                color = if (isRotating) LassoEmerald else BrandPink,
                start = Offset(layout.centerXPx, stemAnchorY),
                end = Offset(layout.rotateXPx, layout.rotateYPx),
                strokeWidth = 1.8f * d,
            )
            val rotR = (if (isRotating) 11.5f else 9.5f) * d
            drawCircle(OverlayInkDark.copy(alpha = 0.4f), radius = rotR + 2.2f * d, center = Offset(layout.rotateXPx, layout.rotateYPx + 1f * d))
            drawCircle(if (isRotating) LassoEmerald else BrandPink, radius = rotR, center = Offset(layout.rotateXPx, layout.rotateYPx))
            drawCircle(Color.White, radius = 4f * d, center = Offset(layout.rotateXPx, layout.rotateYPx), style = Stroke(width = 1.7f * d))
        }

        // 5. Dedicated floating Move Pill handle (always easy to grab even when artwork fills box!)
        if (!isLocked && allowResizeAndRotate) {
            drawMoveHandlePill(
                layout = layout,
                density = d,
                isActive = isMoving || moveOnlyLocked,
                label = when {
                    isMoving -> {
                        val dxDp = (dragDeltaPx.x / d).roundToInt()
                        val dyDp = (dragDeltaPx.y / d).roundToInt()
                        val sx = if (dxDp >= 0) "+$dxDp" else "$dxDp"
                        val sy = if (dyDp >= 0) "+$dyDp" else "$dyDp"
                        "$sx, $sy"
                    }
                    moveOnlyLocked -> "Move ON"
                    else -> "Move"
                },
            )
        }

        // 6. Live angle / scale readout pill while rotating or resizing
        if (isRotating || isResizing) {
            val pillLabel = if (isRotating) {
                val deg = dragAngleDeg.roundToInt()
                if (deg >= 0) "+${deg}°" else "${deg}°"
            } else {
                "${(dragScaleFactor * 100f).roundToInt()}%"
            }
            val pillY = (layout.rotateYPx - 26f * d).coerceAtLeast(18f * d)
            drawInfoPill(
                cx = layout.rotateXPx,
                cy = pillY,
                text = pillLabel,
                density = d,
                borderColor = if (isRotating) LassoEmerald else BrandPink,
            )
        }
    }
}

private fun DrawScope.drawMoveHandlePill(
    layout: SelectionHandleLayout,
    density: Float,
    isActive: Boolean,
    label: String,
) {
    val pillH = layout.movePillHeightPx
    val textW = label.length * 6.4f * density
    val pillW = maxOf(layout.movePillWidthPx, textW + 34f * density)
    val left = layout.movePillCenterX - pillW * 0.5f
    val top = layout.movePillCenterY - pillH * 0.5f
    val accent = if (isActive) LassoEmerald else Color.White

    drawRoundRect(
        color = OverlayInkDark.copy(alpha = 0.45f),
        topLeft = Offset(left, top + 2f * density),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
    )
    drawRoundRect(
        color = if (isActive) Color(0xEE0B221D) else Color(0xE8161924),
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
    )
    drawRoundRect(
        color = if (isActive) LassoEmerald else BrandPink.copy(alpha = 0.85f),
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
        style = Stroke(width = (if (isActive) 1.8f else 1.2f) * density),
    )

    // Crisp 4-way move arrows icon
    val iconCx = left + 14f * density
    val iconCy = layout.movePillCenterY
    val arm = 6f * density
    val tip = 2.6f * density
    val sw = 1.6f * density
    drawLine(accent, Offset(iconCx - arm, iconCy), Offset(iconCx + arm, iconCy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx, iconCy - arm), Offset(iconCx, iconCy + arm), strokeWidth = sw, cap = StrokeCap.Round)
    // Arrowheads
    drawLine(accent, Offset(iconCx + arm - tip, iconCy - tip), Offset(iconCx + arm, iconCy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx + arm - tip, iconCy + tip), Offset(iconCx + arm, iconCy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx - arm + tip, iconCy - tip), Offset(iconCx - arm, iconCy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx - arm + tip, iconCy + tip), Offset(iconCx - arm, iconCy), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx - tip, iconCy - arm + tip), Offset(iconCx, iconCy - arm), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx + tip, iconCy - arm + tip), Offset(iconCx, iconCy - arm), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx - tip, iconCy + arm - tip), Offset(iconCx, iconCy + arm), strokeWidth = sw, cap = StrokeCap.Round)
    drawLine(accent, Offset(iconCx + tip, iconCy + arm - tip), Offset(iconCx, iconCy + arm), strokeWidth = sw, cap = StrokeCap.Round)

    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isActive) android.graphics.Color.rgb(0, 229, 163) else android.graphics.Color.WHITE
            textSize = 10.5f * density
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.LEFT
        }
        val fm = paint.fontMetrics
        val baseline = layout.movePillCenterY - (fm.ascent + fm.descent) * 0.5f
        canvas.nativeCanvas.drawText(label, left + 26f * density, baseline, paint)
    }
}

private fun DrawScope.drawInfoPill(
    cx: Float,
    cy: Float,
    text: String,
    density: Float,
    borderColor: Color,
) {
    val pillW = maxOf(48f * density, text.length * 7.2f * density + 18f * density)
    val pillH = 22f * density
    val left = cx - pillW * 0.5f
    val top = cy - pillH * 0.5f
    drawRoundRect(
        color = Color(0xEE111520),
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
    )
    drawRoundRect(
        color = borderColor,
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
        style = Stroke(width = 1.4f * density),
    )
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 10.5f * density
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        canvas.nativeCanvas.drawText(text, cx, cy - (fm.ascent + fm.descent) * 0.5f, paint)
    }
}

private fun DrawScope.drawOffScreenBadge(layout: SelectionHandleLayout, density: Float) {
    val bx = layout.offScreenEdgeX
    val by = layout.offScreenEdgeY
    val r = 16f * density
    drawCircle(Color(0xEE101420), radius = r, center = Offset(bx, by))
    drawCircle(LassoEmerald, radius = r, center = Offset(bx, by), style = Stroke(width = 2f * density))
    val ang = atan2(layout.centerYPx - by, layout.centerXPx - bx)
    val tip = Offset(bx + cos(ang) * 8f * density, by + sin(ang) * 8f * density)
    val leftWing = Offset(bx + cos(ang + 2.4f) * 6.5f * density, by + sin(ang + 2.4f) * 6.5f * density)
    val rightWing = Offset(bx + cos(ang - 2.4f) * 6.5f * density, by + sin(ang - 2.4f) * 6.5f * density)
    val arrow = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(arrow, color = LassoEmerald)
}

private fun buildSmoothComposePath(points: List<Pair<Float, Float>>): Path {
    val path = Path()
    if (points.size < 3) return path
    val last = points.last()
    val first = points.first()
    path.moveTo((last.first + first.first) * 0.5f, (last.second + first.second) * 0.5f)
    for (i in points.indices) {
        val curr = points[i]
        val next = points[(i + 1) % points.size]
        path.quadraticTo(
            curr.first, curr.second,
            (curr.first + next.first) * 0.5f, (curr.second + next.second) * 0.5f,
        )
    }
    path.close()
    return path
}
