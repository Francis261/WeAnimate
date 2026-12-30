package com.example.ai.artist.spatial

import kotlin.math.abs

/**
 * Adaptive virtual spatial grid resolutions overlaid in normalized [0..1] canvas space.
 *
 * The grid is strictly a reasoning, addressing, and visualization coordinate aid:
 * it never restricts vector point precision, brush widths, or curve resolution.
 */
enum class SpatialGridResolution(
    val cols: Int,
    val rows: Int,
    val label: String,
    val usage: String,
) {
    COARSE(
        cols = 6,
        rows = 6,
        label = "Coarse 6×6",
        usage = "Scene blocking, background layout, major framing",
    ),
    MEDIUM(
        cols = 10,
        rows = 10,
        label = "Medium 10×10",
        usage = "Default object placement, characters, props, choreography",
    ),
    FINE(
        cols = 20,
        rows = 20,
        label = "Fine 20×20",
        usage = "Body parts, clothing, poses, prop alignments",
    ),
    EXTRA_FINE(
        cols = 40,
        rows = 40,
        label = "Extra Fine 40×40",
        usage = "Facial features, eyes, hands, tight contact details",
    ),
    ;

    val cellCount: Int get() = cols * rows

    companion object {
        fun fromToken(token: String?): SpatialGridResolution? {
            if (token.isNullOrBlank()) return null
            val norm = token.trim().uppercase().replace('-', '_').replace(' ', '_')
            return entries.firstOrNull { it.name == norm }
                ?: when (norm) {
                    "6X6", "6", "LOW" -> COARSE
                    "10X10", "10", "DEFAULT", "NORMAL" -> MEDIUM
                    "20X20", "20", "HIGH" -> FINE
                    "40X40", "40", "ULTRA", "DETAIL" -> EXTRA_FINE
                    else -> null
                }
        }
    }
}

/**
 * Axis-aligned rectangle in normalized [0..1] canvas coordinates (origin top-left).
 */
data class SpatialRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height

    fun isEmpty(): Boolean = width <= 1e-6f || height <= 1e-6f

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom

    fun intersects(other: SpatialRect): Boolean =
        left < other.right && right > other.left && top < other.bottom && bottom > other.top

    fun intersectionArea(other: SpatialRect): Float {
        val ix1 = maxOf(left, other.left)
        val iy1 = maxOf(top, other.top)
        val ix2 = minOf(right, other.right)
        val iy2 = minOf(bottom, other.bottom)
        if (ix2 <= ix1 || iy2 <= iy1) return 0f
        return (ix2 - ix1) * (iy2 - iy1)
    }

    fun union(other: SpatialRect): SpatialRect = SpatialRect(
        left = minOf(left, other.left),
        top = minOf(top, other.top),
        right = maxOf(right, other.right),
        bottom = maxOf(bottom, other.bottom),
    )

    fun iou(other: SpatialRect): Float {
        val inter = intersectionArea(other)
        if (inter <= 0f) return 0f
        val union = area + other.area - inter
        return if (union <= 1e-7f) 0f else (inter / union).coerceIn(0f, 1f)
    }

    fun isOutOfCanvas(tolerance: Float = 0.002f): Boolean =
        left < -tolerance || top < -tolerance || right > 1f + tolerance || bottom > 1f + tolerance

    fun clippedToCanvas(): SpatialRect = SpatialRect(
        left = left.coerceIn(0f, 1f),
        top = top.coerceIn(0f, 1f),
        right = right.coerceIn(0f, 1f),
        bottom = bottom.coerceIn(0f, 1f),
    )

    fun toCanvasRectPx(canvasWidth: Float, canvasHeight: Float): CanvasRectPx = CanvasRectPx(
        left = left * canvasWidth,
        top = top * canvasHeight,
        right = right * canvasWidth,
        bottom = bottom * canvasHeight,
    )

    fun almostEquals(other: SpatialRect, eps: Float = 1e-4f): Boolean =
        abs(left - other.left) <= eps &&
            abs(top - other.top) <= eps &&
            abs(right - other.right) <= eps &&
            abs(bottom - other.bottom) <= eps
}

data class CanvasRectPx(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

/**
 * Immutable cell descriptor for a numbered virtual spatial grid cell.
 * Cell IDs are 1-based, stable, ordered left-to-right then top-to-bottom.
 */
data class SpatialCell(
    val id: Int,
    val label: String,
    val row: Int,
    val col: Int,
    val bounds: SpatialRect,
    val neighbors: List<Int>,
) {
    val left: Float get() = bounds.left
    val top: Float get() = bounds.top
    val right: Float get() = bounds.right
    val bottom: Float get() = bounds.bottom
    val centerX: Float get() = bounds.centerX
    val centerY: Float get() = bounds.centerY
    val width: Float get() = bounds.width
    val height: Float get() = bounds.height

    fun toCanvasRectPx(canvasWidth: Float, canvasHeight: Float): CanvasRectPx =
        bounds.toCanvasRectPx(canvasWidth, canvasHeight)
}

/**
 * Virtual grid specification independent of zoom, pan, or display pixel density.
 * Cells are computed lazily on demand rather than eagerly allocating large arrays.
 */
data class SpatialGridSpec(
    val cols: Int,
    val rows: Int,
    val resolution: SpatialGridResolution? = null,
    val aspectRatio: Float = 1f,
) {
    init {
        require(cols in 1..64) { "Grid cols must be in 1..64 (got $cols)" }
        require(rows in 1..64) { "Grid rows must be in 1..64 (got $rows)" }
    }

    val cellCount: Int get() = cols * rows
    val cellWidth: Float get() = 1f / cols.toFloat()
    val cellHeight: Float get() = 1f / rows.toFloat()
    val idPadWidth: Int get() = (cellCount - 1).coerceAtLeast(1).toString().length.coerceAtLeast(2)

    fun formatCellId(id: Int): String = id.toString().padStart(idPadWidth, '0')
}

data class SpatialPoint(
    val x: Float,
    val y: Float,
)

data class SpatialValidationResult(
    val isValid: Boolean,
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val normalizedCells: List<Int> = emptyList(),
)

/**
 * Editor-only overlay configuration. Never serialized into exported PNG/GIF/MP4/SVG output.
 */
data class SpatialGridOverlayConfig(
    val enabled: Boolean = false,
    val showCellNumbers: Boolean = true,
    val resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
    val showOccupiedCells: Boolean = true,
    val showSelectedRegion: Boolean = true,
    val showObjectBounds: Boolean = false,
    val selectedCells: Set<Int> = emptySet(),
    val overlayOpacity: Float = 0.55f,
)
