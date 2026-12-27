package com.example.engine

import android.graphics.RectF
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Hit target within an active selection frame, evaluated in real viewport screen pixels
 * so hit zones stay ergonomically consistent regardless of zoom, flip, or cut-out size.
 */
enum class SelectionHitTarget {
    NONE,
    MOVE,
    MOVE_HANDLE,
    ROTATE,
    RESIZE_TL,
    RESIZE_TR,
    RESIZE_BL,
    RESIZE_BR,
}

/**
 * Screen-space geometry for the active selection bounding box and its touch-friendly controls.
 * All coordinates are in outer container viewport pixels (unclipped, unflipped, zoom-independent).
 */
data class SelectionHandleLayout(
    val leftPx: Float,
    val topPx: Float,
    val rightPx: Float,
    val bottomPx: Float,
    val centerXPx: Float,
    val centerYPx: Float,
    val rotateXPx: Float,
    val rotateYPx: Float,
    val tlHandleX: Float,
    val tlHandleY: Float,
    val trHandleX: Float,
    val trHandleY: Float,
    val blHandleX: Float,
    val blHandleY: Float,
    val brHandleX: Float,
    val brHandleY: Float,
    val movePillCenterX: Float,
    val movePillCenterY: Float,
    val movePillWidthPx: Float,
    val movePillHeightPx: Float,
    val isCompactBox: Boolean,
    val isOffScreen: Boolean,
    val offScreenEdgeX: Float,
    val offScreenEdgeY: Float,
) {
    val widthPx: Float get() = rightPx - leftPx
    val heightPx: Float get() = bottomPx - topPx
}

/**
 * Pure geometry, coordinate transformation, hit-testing, and viewport edge auto-pan math
 * shared between touch/stylus/mouse gesture handling, the unclipped selection overlay, and tests.
 */
object SelectionInteractionEngine {

    /**
     * Maps a canvas-normalized point `(0..1)` into outer viewport screen pixels,
     * matching Compose's `graphicsLayer { scaleX = zoom*flipX; scaleY = zoom*flipY; translationX/Y = pan }`
     * centered inside a `containerW x containerH` viewport.
     */
    fun canvasNormToScreen(
        normX: Float,
        normY: Float,
        canvasW: Float,
        canvasH: Float,
        containerW: Float,
        containerH: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        flipHorizontal: Boolean = false,
        flipVertical: Boolean = false,
    ): Pair<Float, Float> {
        val sx = zoom * if (flipHorizontal) -1f else 1f
        val sy = zoom * if (flipVertical) -1f else 1f
        val localX = (normX - 0.5f) * canvasW
        val localY = (normY - 0.5f) * canvasH
        val screenX = containerW * 0.5f + panX + localX * sx
        val screenY = containerH * 0.5f + panY + localY * sy
        return screenX to screenY
    }

    /**
     * Exact inverse of [canvasNormToScreen]: maps an outer viewport screen pixel into
     * unclamped canvas-normalized space (allowing cut-outs to move freely beyond `[0..1]`).
     */
    fun screenToCanvasNorm(
        screenX: Float,
        screenY: Float,
        canvasW: Float,
        canvasH: Float,
        containerW: Float,
        containerH: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        flipHorizontal: Boolean = false,
        flipVertical: Boolean = false,
    ): Pair<Float, Float> {
        val safeW = canvasW.coerceAtLeast(1f)
        val safeH = canvasH.coerceAtLeast(1f)
        val safeZoom = zoom.coerceAtLeast(0.05f)
        val sx = safeZoom * if (flipHorizontal) -1f else 1f
        val sy = safeZoom * if (flipVertical) -1f else 1f
        val localX = (screenX - (containerW * 0.5f + panX)) / sx
        val localY = (screenY - (containerH * 0.5f + panY)) / sy
        return (localX / safeW + 0.5f) to (localY / safeH + 0.5f)
    }

    /**
     * Converts a screen-space pointer delta `(dxPx, dyPx)` into an unclamped canvas-normalized delta.
     */
    fun screenDeltaToCanvasNorm(
        dxPx: Float,
        dyPx: Float,
        canvasW: Float,
        canvasH: Float,
        zoom: Float,
        flipHorizontal: Boolean = false,
        flipVertical: Boolean = false,
    ): Pair<Float, Float> {
        val safeW = canvasW.coerceAtLeast(1f)
        val safeH = canvasH.coerceAtLeast(1f)
        val safeZoom = zoom.coerceAtLeast(0.05f)
        val sx = safeZoom * if (flipHorizontal) -1f else 1f
        val sy = safeZoom * if (flipVertical) -1f else 1f
        return (dxPx / (safeW * sx)) to (dyPx / (safeH * sy))
    }

    /**
     * Computes ergonomic, constant-DP screen-space layout for the selection bounding box,
     * corner resize handles, rotation stem/knob, and dedicated floating Move pill.
     *
     * When the selection box is compact (`< 112.dp` wide or tall on screen), corner resize
     * handles are pushed outward by [compactOutsetPx] so they NEVER swallow the box interior
     * and the user can always grab and drag even a tiny cut-out effortlessly.
     */
    fun computeHandleLayout(
        boundsNorm: RectF,
        canvasW: Float,
        canvasH: Float,
        containerW: Float,
        containerH: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        flipHorizontal: Boolean,
        flipVertical: Boolean,
        density: Float,
    ): SelectionHandleLayout {
        val d = density.coerceAtLeast(1f)
        val (x1, y1) = canvasNormToScreen(
            boundsNorm.left, boundsNorm.top,
            canvasW, canvasH, containerW, containerH, zoom, panX, panY, flipHorizontal, flipVertical,
        )
        val (x2, y2) = canvasNormToScreen(
            boundsNorm.right, boundsNorm.bottom,
            canvasW, canvasH, containerW, containerH, zoom, panX, panY, flipHorizontal, flipVertical,
        )
        val left = min(x1, x2)
        val right = max(x1, x2)
        val top = min(y1, y2)
        val bottom = max(y1, y2)
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        val wPx = right - left
        val hPx = bottom - top

        val compactThreshold = 112f * d
        val isCompact = wPx < compactThreshold || hPx < compactThreshold
        val outsetX = if (wPx < compactThreshold) ((compactThreshold - wPx) * 0.28f).coerceIn(10f * d, 22f * d) else 0f
        val outsetY = if (hPx < compactThreshold) ((compactThreshold - hPx) * 0.28f).coerceIn(10f * d, 22f * d) else 0f

        val tlX = left - outsetX
        val tlY = top - outsetY
        val trX = right + outsetX
        val trY = top - outsetY
        val blX = left - outsetX
        val blY = bottom + outsetY
        val brX = right + outsetX
        val brY = bottom + outsetY

        val rotStem = 38f * d
        val edgePad = 24f * d
        val rotX = cx.coerceIn(edgePad, (containerW - edgePad).coerceAtLeast(edgePad))
        val rawRotY = top - outsetY - rotStem
        val rotY = if (rawRotY < edgePad) {
            (top - outsetY - 22f * d).coerceAtLeast(edgePad)
        } else {
            rawRotY.coerceAtMost((containerH - edgePad).coerceAtLeast(edgePad))
        }

        val pillW = 78f * d
        val pillH = 30f * d
        val pillGap = 48f * d
        // Prefer below the box (clear of bottom corner resize handles and top rotate knob); flip above if near bottom strip
        val bottomLimit = containerH - 64f * d
        val rawBelowY = bottom + outsetY + pillGap
        val pillY = if (rawBelowY <= bottomLimit) {
            rawBelowY
        } else {
            (top - outsetY - rotStem - 42f * d).coerceIn(edgePad, bottomLimit.coerceAtLeast(edgePad))
        }
        val pillX = cx.coerceIn(pillW * 0.5f + 10f * d, (containerW - pillW * 0.5f - 10f * d).coerceAtLeast(pillW * 0.5f + 10f * d))

        val isOffScreen = right < 4f || left > containerW - 4f || bottom < 4f || top > containerH - 4f
        val edgeX = cx.coerceIn(28f * d, (containerW - 28f * d).coerceAtLeast(28f * d))
        val edgeY = cy.coerceIn(28f * d, (containerH - 72f * d).coerceAtLeast(28f * d))

        return SelectionHandleLayout(
            leftPx = left,
            topPx = top,
            rightPx = right,
            bottomPx = bottom,
            centerXPx = cx,
            centerYPx = cy,
            rotateXPx = rotX,
            rotateYPx = rotY,
            tlHandleX = tlX,
            tlHandleY = tlY,
            trHandleX = trX,
            trHandleY = trY,
            blHandleX = blX,
            blHandleY = blY,
            brHandleX = brX,
            brHandleY = brY,
            movePillCenterX = pillX,
            movePillCenterY = pillY,
            movePillWidthPx = pillW,
            movePillHeightPx = pillH,
            isCompactBox = isCompact,
            isOffScreen = isOffScreen,
            offScreenEdgeX = edgeX,
            offScreenEdgeY = edgeY,
        )
    }

    /**
     * Resolves what part of the selection the user touched in outer screen pixels.
     * Guarantees the interior of the selected artwork ALWAYS triggers [SelectionHitTarget.MOVE]
     * (never swallowed by corner resize handles), while keeping resize/rotate knobs easy to grab.
     */
    fun hitTestSelection(
        touchX: Float,
        touchY: Float,
        layout: SelectionHandleLayout,
        selectedLassoScreenPoly: List<Pair<Float, Float>>,
        density: Float,
        allowResizeAndRotate: Boolean,
        moveOnlyLocked: Boolean,
        hasDirectElementHit: Boolean = false,
    ): SelectionHitTarget {
        if (moveOnlyLocked) {
            return SelectionHitTarget.MOVE
        }
        val d = density.coerceAtLeast(1f)

        // 1. Dedicated Move Pill handle (highest priority when resizing/rotating is allowed)
        if (allowResizeAndRotate) {
            val halfW = layout.movePillWidthPx * 0.5f + 10f * d
            val halfH = layout.movePillHeightPx * 0.5f + 10f * d
            if (abs(touchX - layout.movePillCenterX) <= halfW &&
                abs(touchY - layout.movePillCenterY) <= halfH
            ) {
                return SelectionHitTarget.MOVE_HANDLE
            }
        }

        // 2. Inside the selection box center guard: if touch is closer to center than corners
        // on a compact box, favor MOVE so users don't fight the handles when grabbing small art.
        val cornerHitRadius = 21f * d
        val rotateHitRadius = 23f * d
        val boxPad = 12f * d
        val inBox = touchX in (layout.leftPx - boxPad)..(layout.rightPx + boxPad) &&
            touchY in (layout.topPx - boxPad)..(layout.bottomPx + boxPad)
        val inLasso = selectedLassoScreenPoly.size >= 3 && pointInScreenPolygon(touchX, touchY, selectedLassoScreenPoly)

        if (allowResizeAndRotate) {
            // 3. Rotation knob (always strictly outside top edge)
            if (hypot(touchX - layout.rotateXPx, touchY - layout.rotateYPx) <= rotateHitRadius) {
                return SelectionHitTarget.ROTATE
            }

            // 4. Corner resize handles: never steal touches strictly inside the central 55% of a box
            val inCoreInterior = layout.widthPx > 28f * d && layout.heightPx > 28f * d &&
                touchX in (layout.leftPx + layout.widthPx * 0.22f)..(layout.rightPx - layout.widthPx * 0.22f) &&
                touchY in (layout.topPx + layout.heightPx * 0.22f)..(layout.bottomPx - layout.heightPx * 0.22f)

            if (!inCoreInterior) {
                val dTL = hypot(touchX - layout.tlHandleX, touchY - layout.tlHandleY)
                val dTR = hypot(touchX - layout.trHandleX, touchY - layout.trHandleY)
                val dBL = hypot(touchX - layout.blHandleX, touchY - layout.blHandleY)
                val dBR = hypot(touchX - layout.brHandleX, touchY - layout.brHandleY)
                val best = minOf(dTL, dTR, dBL, dBR)
                if (best <= cornerHitRadius) {
                    return when (best) {
                        dTL -> SelectionHitTarget.RESIZE_TL
                        dTR -> SelectionHitTarget.RESIZE_TR
                        dBL -> SelectionHitTarget.RESIZE_BL
                        else -> SelectionHitTarget.RESIZE_BR
                    }
                }
            }
        }

        // 5. Anywhere inside the lasso loop, selection bounding box, or directly on a selected element
        if (inLasso || inBox || hasDirectElementHit) {
            return SelectionHitTarget.MOVE
        }

        return SelectionHitTarget.NONE
    }

    /**
     * Smooth edge auto-pan velocity (in viewport screen pixels per second) when dragging a selection
     * close to any edge of the canvas viewport. Returns `(0f, 0f)` when safely inside the viewport.
     */
    fun computeAutoPanVelocityPxPerSec(
        touchX: Float,
        touchY: Float,
        containerW: Float,
        containerH: Float,
        density: Float,
        edgeZoneDp: Float = 44f,
        maxSpeedDpPerSec: Float = 380f,
    ): Pair<Float, Float> {
        val d = density.coerceAtLeast(1f)
        val zone = (edgeZoneDp * d).coerceAtLeast(16f)
        val maxSpeed = maxSpeedDpPerSec * d

        val vx = when {
            touchX < zone -> {
                val t = ((zone - touchX) / zone).coerceIn(0f, 1.35f)
                maxSpeed * (t * t) // pan canvas right (reveals left side)
            }
            touchX > containerW - zone -> {
                val t = ((touchX - (containerW - zone)) / zone).coerceIn(0f, 1.35f)
                -maxSpeed * (t * t) // pan canvas left (reveals right side)
            }
            else -> 0f
        }
        val vy = when {
            touchY < zone -> {
                val t = ((zone - touchY) / zone).coerceIn(0f, 1.35f)
                maxSpeed * (t * t) // pan canvas down (reveals top side)
            }
            touchY > containerH - zone -> {
                val t = ((touchY - (containerH - zone)) / zone).coerceIn(0f, 1.35f)
                -maxSpeed * (t * t) // pan canvas up (reveals bottom side)
            }
            else -> 0f
        }
        return vx to vy
    }

    /**
     * Checks if a canvas-normalized point directly hits any currently selected element across
     * all visible unlocked layers (honoring hierarchy transforms).
     */
    fun hasDirectSelectedElementHit(
        project: ProjectData,
        frameIndex: Int,
        normX: Float,
        normY: Float,
        selectedIds: Set<String>,
        soloLayerIndex: Int?,
    ): Boolean {
        if (selectedIds.isEmpty()) return false
        val validSolo = soloLayerIndex?.takeIf { it in project.layers.indices }
        return project.layers.withIndex().any { (idx, layer) ->
            if (!layer.isVisible || layer.isLocked) return@any false
            if (!layer.isFrameInTrimRange(frameIndex, project.frameCount)) return@any false
            if (validSolo != null && idx != validSolo) return@any false
            val f = layer.frames.getOrNull(frameIndex) ?: return@any false
            val t = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIndex)
            val hit = CanvasRenderer.findElementAt(f, normX, normY, overrideTransform = t)
            hit != null && hit.id in selectedIds
        }
    }

    private fun pointInScreenPolygon(px: Float, py: Float, poly: List<Pair<Float, Float>>): Boolean {
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val (xi, yi) = poly[i]
            val (xj, yj) = poly[j]
            val intersects = ((yi > py) != (yj > py)) &&
                (px < (xj - xi) * (py - yi) / ((yj - yi).let { if (abs(it) < 1e-6f) 1e-6f else it }) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Helper to convert a normalized lasso polygon to screen-space pairs for hit-testing and rendering.
     */
    fun lassoToScreenPoints(
        lassoNorm: List<NormalizedPoint>,
        canvasW: Float,
        canvasH: Float,
        containerW: Float,
        containerH: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        flipHorizontal: Boolean,
        flipVertical: Boolean,
    ): List<Pair<Float, Float>> = lassoNorm.map { pt ->
        canvasNormToScreen(
            pt.x, pt.y, canvasW, canvasH, containerW, containerH, zoom, panX, panY, flipHorizontal, flipVertical,
        )
    }
}
