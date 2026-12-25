package com.example.engine

import androidx.compose.ui.geometry.Offset
import com.example.data.model.NormalizedPoint

/**
 * Pure bidirectional coordinate mapper between the viewport/screen coordinate space
 * and normalized canvas coordinates [0f..1f], faithfully honoring aspect ratio fit,
 * zoom, pan offset, and horizontal/vertical canvas flipping.
 */
object CanvasCoordinateMapper {

    data class CanvasViewportTransform(
        val canvasWidthPx: Float,
        val canvasHeightPx: Float,
        val zoom: Float = 1f,
        val panX: Float = 0f,
        val panY: Float = 0f,
        val flipHorizontal: Boolean = false,
        val flipVertical: Boolean = false,
    )

    /**
     * Converts a screen-space movement delta into a normalized canvas delta.
     * When [canvasRelative] is true, zooming in automatically slows cursor speed
     * relative to artwork pixels and flipping inverts the corresponding axis so
     * pushing right always moves right visually on screen.
     */
    fun deltaScreenToCanvasNorm(
        dxScreenPx: Float,
        dyScreenPx: Float,
        transform: CanvasViewportTransform,
        canvasRelative: Boolean = true,
    ): Offset {
        val safeW = transform.canvasWidthPx.coerceAtLeast(1f)
        val safeH = transform.canvasHeightPx.coerceAtLeast(1f)
        val scale = if (canvasRelative) transform.zoom.coerceIn(0.25f, 8f) else 1f
        val signX = if (transform.flipHorizontal) -1f else 1f
        val signY = if (transform.flipVertical) -1f else 1f
        return Offset(
            x = (dxScreenPx / (safeW * scale)) * signX,
            y = (dyScreenPx / (safeH * scale)) * signY,
        )
    }

    /**
     * Converts a normalized movement delta (e.g., from a joystick velocity vector)
     * into canvas space honoring zoom & flip transforms.
     */
    fun deltaNormToCanvasNorm(
        dxNorm: Float,
        dyNorm: Float,
        transform: CanvasViewportTransform,
        canvasRelative: Boolean = true,
    ): Offset {
        val zoomDivisor = if (canvasRelative) transform.zoom.coerceIn(0.25f, 8f) else 1f
        val signX = if (transform.flipHorizontal) -1f else 1f
        val signY = if (transform.flipVertical) -1f else 1f
        return Offset(
            x = (dxNorm / zoomDivisor) * signX,
            y = (dyNorm / zoomDivisor) * signY,
        )
    }

    /**
     * Converts a canvas-local pixel coordinate inside the fitted canvas box into
     * normalized canvas coordinates clamped to [0f..1f].
     */
    fun canvasPxToNorm(px: Float, py: Float, canvasWidthPx: Float, canvasHeightPx: Float): NormalizedPoint {
        val w = canvasWidthPx.coerceAtLeast(1f)
        val h = canvasHeightPx.coerceAtLeast(1f)
        return NormalizedPoint(
            x = (px / w).coerceIn(0f, 1f),
            y = (py / h).coerceIn(0f, 1f),
        )
    }

    /**
     * Converts a point relative to the center of the transformed canvas viewport
     * into normalized canvas coordinates [0f..1f], reversing zoom, pan, and flip.
     */
    fun viewportCenterRelToCanvasNorm(
        relXFromCenter: Float,
        relYFromCenter: Float,
        transform: CanvasViewportTransform,
    ): NormalizedPoint {
        val safeZ = transform.zoom.coerceIn(0.25f, 8f)
        val signX = if (transform.flipHorizontal) -1f else 1f
        val signY = if (transform.flipVertical) -1f else 1f
        val unpannedX = (relXFromCenter - transform.panX) / (safeZ * signX)
        val unpannedY = (relYFromCenter - transform.panY) / (safeZ * signY)
        val nx = (unpannedX / transform.canvasWidthPx.coerceAtLeast(1f)) + 0.5f
        val ny = (unpannedY / transform.canvasHeightPx.coerceAtLeast(1f)) + 0.5f
        return NormalizedPoint(nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
    }

    /**
     * Clamps normalized cursor coordinates strictly inside canvas bounds.
     */
    fun clampCursor(x: Float, y: Float, margin: Float = 0.002f): Offset = Offset(
        x = x.coerceIn(margin, 1f - margin),
        y = y.coerceIn(margin, 1f - margin),
    )
}
