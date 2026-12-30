package com.example.ai.artist.spatial

import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Authoritative math, caching, hybrid coordinate resolution, and validation engine for the
 * WeAnimate numbered adaptive spatial grid.
 *
 * All cell IDs are 1-based, numbered left-to-right then top-to-bottom:
 * e.g. for a 10×10 grid, row 0 = 01..10, row 1 = 11..20, ..., row 9 = 91..100.
 */
object SpatialGridEngine {

    private data class GridCacheKey(val cols: Int, val rows: Int, val aspectBucket: Int)

    private val specCache = ConcurrentHashMap<GridCacheKey, SpatialGridSpec>()
    private val cellCache = ConcurrentHashMap<Pair<GridCacheKey, Int>, SpatialCell>()
    private const val MAX_CELL_CACHE_ENTRIES = 1024

    fun specFor(
        resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
        canvasWidth: Int = 1000,
        canvasHeight: Int = 1000,
    ): SpatialGridSpec {
        val ratio = if (canvasHeight > 0 && canvasWidth > 0) canvasWidth.toFloat() / canvasHeight.toFloat() else 1f
        val bucket = (ratio * 100f).roundToInt().coerceIn(25, 400)
        val key = GridCacheKey(resolution.cols, resolution.rows, bucket)
        return specCache.getOrPut(key) {
            SpatialGridSpec(
                cols = resolution.cols,
                rows = resolution.rows,
                resolution = resolution,
                aspectRatio = ratio.coerceIn(0.25f, 4f),
            )
        }
    }

    /**
     * Aspect-aware grid spec that keeps cells visually close to square on wide/tall canvases
     * while preserving exact [0..1] normalized coordinates and stable numbering.
     */
    fun adaptiveAspectSpec(
        resolution: SpatialGridResolution = SpatialGridResolution.MEDIUM,
        canvasWidth: Int,
        canvasHeight: Int,
    ): SpatialGridSpec {
        if (canvasWidth <= 0 || canvasHeight <= 0) return specFor(resolution)
        val ratio = (canvasWidth.toFloat() / canvasHeight.toFloat()).coerceIn(0.4f, 2.5f)
        val (cols, rows) = if (ratio >= 1.25f) {
            val c = (resolution.cols * ratio).roundToInt().coerceIn(resolution.cols, 64)
            c to resolution.rows
        } else if (ratio <= 0.8f) {
            val r = (resolution.rows / ratio).roundToInt().coerceIn(resolution.rows, 64)
            resolution.cols to r
        } else {
            resolution.cols to resolution.rows
        }
        return customSpec(cols, rows, ratio, resolution)
    }

    fun customSpec(
        cols: Int,
        rows: Int,
        aspectRatio: Float = 1f,
        resolution: SpatialGridResolution? = SpatialGridResolution.entries.firstOrNull { it.cols == cols && it.rows == rows },
    ): SpatialGridSpec {
        val c = cols.coerceIn(1, 64)
        val r = rows.coerceIn(1, 64)
        val bucket = (aspectRatio * 100f).roundToInt().coerceIn(25, 400)
        val key = GridCacheKey(c, r, bucket)
        return specCache.getOrPut(key) {
            SpatialGridSpec(cols = c, rows = r, resolution = resolution, aspectRatio = aspectRatio.coerceIn(0.25f, 4f))
        }
    }

    /**
     * Chooses the best grid resolution automatically based on the task hint and expected subject size.
     */
    fun chooseResolution(
        taskHint: String = "",
        normalizedObjectSpan: Float? = null,
    ): SpatialGridResolution {
        val lower = taskHint.lowercase()
        if (normalizedObjectSpan != null && normalizedObjectSpan.isFinite()) {
            return when {
                normalizedObjectSpan <= 0.08f -> SpatialGridResolution.EXTRA_FINE
                normalizedObjectSpan <= 0.22f -> SpatialGridResolution.FINE
                normalizedObjectSpan <= 0.55f -> SpatialGridResolution.MEDIUM
                else -> SpatialGridResolution.COARSE
            }
        }
        return when {
            listOf("eye", "iris", "pupil", "mouth", "finger", "eyebrow", "lip", "nose", "catchlight", "button").any { it in lower } ->
                SpatialGridResolution.EXTRA_FINE
            listOf("face", "hand", "foot", "shoe", "arm", "leg", "hair", "sleeve", "collar", "head", "joint").any { it in lower } ->
                SpatialGridResolution.FINE
            listOf("background", "sky", "ground", "floor", "room", "layout", "scene", "horizon", "composition").any { it in lower } ->
                SpatialGridResolution.COARSE
            else -> SpatialGridResolution.MEDIUM
        }
    }

    fun isValidCellId(spec: SpatialGridSpec, cellId: Int): Boolean =
        cellId in 1..spec.cellCount

    /**
     * Lazy, cached lookup for a single cell descriptor by 1-based cell ID.
     * Returns null when [cellId] is outside 1..[spec.cellCount].
     */
    fun cellForId(spec: SpatialGridSpec, cellId: Int, includeDiagonals: Boolean = true): SpatialCell? {
        if (!isValidCellId(spec, cellId)) return null
        val key = GridCacheKey(spec.cols, spec.rows, (spec.aspectRatio * 100f).roundToInt().coerceIn(25, 400))
        val cacheKey = key to (if (includeDiagonals) cellId else -cellId)
        cellCache[cacheKey]?.let { return it }
        val zeroIdx = cellId - 1
        val row = zeroIdx / spec.cols
        val col = zeroIdx % spec.cols
        val cell = buildCell(spec, row, col, includeDiagonals)
        if (cellCache.size >= MAX_CELL_CACHE_ENTRIES) {
            cellCache.clear()
        }
        cellCache[cacheKey] = cell
        return cell
    }

    fun cellForRowCol(spec: SpatialGridSpec, row: Int, col: Int, includeDiagonals: Boolean = true): SpatialCell? {
        if (row !in 0 until spec.rows || col !in 0 until spec.cols) return null
        return cellForId(spec, row * spec.cols + col + 1, includeDiagonals)
    }

    private fun buildCell(spec: SpatialGridSpec, row: Int, col: Int, includeDiagonals: Boolean): SpatialCell {
        val id = row * spec.cols + col + 1
        val cw = spec.cellWidth
        val ch = spec.cellHeight
        val left = col * cw
        val top = row * ch
        val right = if (col == spec.cols - 1) 1f else (col + 1) * cw
        val bottom = if (row == spec.rows - 1) 1f else (row + 1) * ch
        val neighbors = buildList(8) {
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    if (!includeDiagonals && dr != 0 && dc != 0) continue
                    val nr = row + dr
                    val nc = col + dc
                    if (nr in 0 until spec.rows && nc in 0 until spec.cols) {
                        add(nr * spec.cols + nc + 1)
                    }
                }
            }
        }
        return SpatialCell(
            id = id,
            label = spec.formatCellId(id),
            row = row,
            col = col,
            bounds = SpatialRect(left, top, right, bottom),
            neighbors = neighbors,
        )
    }

    /**
     * Converts a normalized [0..1] point into its 1-based cell ID.
     * Returns null if coordinates are non-finite or outside [0..1] when [clampToCanvas] is false.
     */
    fun cellIdForPoint(
        spec: SpatialGridSpec,
        x: Float,
        y: Float,
        clampToCanvas: Boolean = false,
    ): Int? {
        if (!x.isFinite() || !y.isFinite()) return null
        if (!clampToCanvas && (x < 0f || x > 1f || y < 0f || y > 1f)) return null
        val cx = x.coerceIn(0f, 1f)
        val cy = y.coerceIn(0f, 1f)
        val col = floor(cx * spec.cols).toInt().coerceIn(0, spec.cols - 1)
        val row = floor(cy * spec.rows).toInt().coerceIn(0, spec.rows - 1)
        return row * spec.cols + col + 1
    }

    /**
     * Returns all cell IDs overlapped by the given normalized rectangle.
     * Ordered left-to-right, top-to-bottom.
     */
    fun cellsForBounds(spec: SpatialGridSpec, rect: SpatialRect): List<Int> {
        if (rect.isEmpty()) {
            val ptCell = cellIdForPoint(spec, rect.centerX, rect.centerY, clampToCanvas = true)
            return if (ptCell != null) listOf(ptCell) else emptyList()
        }
        val clipped = rect.clippedToCanvas()
        val eps = 1e-6f
        val cStart = floor(clipped.left * spec.cols).toInt().coerceIn(0, spec.cols - 1)
        val cEnd = (ceil(clipped.right * spec.cols - eps).toInt() - 1).coerceIn(cStart, spec.cols - 1)
        val rStart = floor(clipped.top * spec.rows).toInt().coerceIn(0, spec.rows - 1)
        val rEnd = (ceil(clipped.bottom * spec.rows - eps).toInt() - 1).coerceIn(rStart, spec.rows - 1)
        val out = ArrayList<Int>((cEnd - cStart + 1) * (rEnd - rStart + 1))
        for (r in rStart..rEnd) {
            for (c in cStart..cEnd) {
                out.add(r * spec.cols + c + 1)
            }
        }
        return out
    }

    /**
     * Computes the tight normalized bounding rectangle covering the supplied valid cell IDs.
     */
    fun boundsForCells(spec: SpatialGridSpec, cellIds: Collection<Int>): SpatialRect? {
        var minL = Float.POSITIVE_INFINITY
        var minT = Float.POSITIVE_INFINITY
        var maxR = Float.NEGATIVE_INFINITY
        var maxB = Float.NEGATIVE_INFINITY
        var found = false
        for (id in cellIds) {
            val cell = cellForId(spec, id) ?: continue
            found = true
            if (cell.left < minL) minL = cell.left
            if (cell.top < minT) minT = cell.top
            if (cell.right > maxR) maxR = cell.right
            if (cell.bottom > maxB) maxB = cell.bottom
        }
        return if (found) SpatialRect(minL, minT, maxR, maxB) else null
    }

    /**
     * Validates a collection of cell IDs for the given grid specification.
     * Deduplicates while preserving order and explicitly rejects out-of-range IDs.
     */
    fun validateCellIds(spec: SpatialGridSpec, cellIds: Collection<Int>): SpatialValidationResult {
        if (cellIds.isEmpty()) {
            return SpatialValidationResult(isValid = true)
        }
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val seen = LinkedHashSet<Int>()
        for (id in cellIds) {
            if (!isValidCellId(spec, id)) {
                errors.add("Cell ID $id is out of range for ${spec.cols}×${spec.rows} grid (valid: 1..${spec.cellCount}).")
            } else if (!seen.add(id)) {
                warnings.add("Duplicate cell ID $id ignored.")
            }
        }
        return SpatialValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings,
            normalizedCells = seen.toList(),
        )
    }

    /**
     * Resolves a hybrid spatial reference:
     * - Explicit finite normalized coordinates always take full continuous precision.
     * - If coordinates are omitted, the centroid of [regionCells] is returned.
     * - When both are provided, continuous coords refine the cell region; a warning is emitted
     *   if the explicit point falls outside the declared cell region.
     */
    fun resolveHybridPoint(
        spec: SpatialGridSpec,
        regionCells: Collection<Int>,
        explicitX: Float?,
        explicitY: Float?,
    ): Pair<SpatialPoint?, SpatialValidationResult> {
        val cellCheck = validateCellIds(spec, regionCells)
        if (!cellCheck.isValid) return null to cellCheck

        val regionBounds = if (cellCheck.normalizedCells.isNotEmpty()) {
            boundsForCells(spec, cellCheck.normalizedCells)
        } else null

        val warnings = cellCheck.warnings.toMutableList()
        if (explicitX != null || explicitY != null) {
            if (explicitX == null || explicitY == null) {
                return null to SpatialValidationResult(false, listOf("Both centerX and centerY must be provided together."), warnings, cellCheck.normalizedCells)
            }
            if (!explicitX.isFinite() || !explicitY.isFinite()) {
                return null to SpatialValidationResult(false, listOf("Continuous coordinates must be finite numbers."), warnings, cellCheck.normalizedCells)
            }
            if (explicitX < 0f || explicitX > 1f || explicitY < 0f || explicitY > 1f) {
                return null to SpatialValidationResult(false, listOf("Coordinates ($explicitX, $explicitY) exceed normalized canvas bounds [0..1]."), warnings, cellCheck.normalizedCells)
            }
            if (regionBounds != null && !regionBounds.contains(explicitX, explicitY)) {
                warnings.add("Explicit point ($explicitX, $explicitY) lies outside declared regionCells ${cellCheck.normalizedCells}.")
            }
            return SpatialPoint(explicitX, explicitY) to SpatialValidationResult(true, emptyList(), warnings, cellCheck.normalizedCells)
        }

        if (regionBounds != null) {
            return SpatialPoint(regionBounds.centerX, regionBounds.centerY) to cellCheck
        }
        return null to cellCheck
    }

    /**
     * Converts a canvas-space pixel coordinate to normalized [0..1] space.
     */
    fun pixelToNormalized(pxX: Float, pxY: Float, canvasWidth: Float, canvasHeight: Float): SpatialPoint? {
        if (!pxX.isFinite() || !pxY.isFinite() || canvasWidth <= 0f || canvasHeight <= 0f) return null
        return SpatialPoint(pxX / canvasWidth, pxY / canvasHeight)
    }

    /**
     * Converts a normalized [0..1] coordinate to canvas-space pixels.
     */
    fun normalizedToPixel(normX: Float, normY: Float, canvasWidth: Float, canvasHeight: Float): SpatialPoint =
        SpatialPoint(normX * canvasWidth, normY * canvasHeight)

    /**
     * Remaps cell IDs when switching between grid resolutions while preserving exact physical coverage.
     */
    fun remapCells(
        fromSpec: SpatialGridSpec,
        toSpec: SpatialGridSpec,
        fromCellIds: Collection<Int>,
    ): List<Int> {
        if (fromSpec.cols == toSpec.cols && fromSpec.rows == toSpec.rows) {
            return fromCellIds.filter { isValidCellId(toSpec, it) }.distinct().sorted()
        }
        val out = LinkedHashSet<Int>()
        for (id in fromCellIds) {
            val cell = cellForId(fromSpec, id) ?: continue
            // Shrink slightly to avoid picking adjacent cells from shared border edges.
            val inset = 1e-4f
            val inner = SpatialRect(
                left = (cell.left + inset).coerceAtMost(cell.centerX),
                top = (cell.top + inset).coerceAtMost(cell.centerY),
                right = (cell.right - inset).coerceAtLeast(cell.centerX),
                bottom = (cell.bottom - inset).coerceAtLeast(cell.centerY),
            )
            out.addAll(cellsForBounds(toSpec, inner))
        }
        return out.sorted()
    }

    /**
     * Euclidean distance between two cell centers in normalized canvas space.
     */
    fun centerDistance(spec: SpatialGridSpec, cellA: Int, cellB: Int): Float? {
        val a = cellForId(spec, cellA) ?: return null
        val b = cellForId(spec, cellB) ?: return null
        return hypot(a.centerX - b.centerX, a.centerY - b.centerY)
    }

    /**
     * Computes the real geometric bounding box of a [StrokeElement] in normalized [0..1] space,
     * including stroke half-width, cubic Bézier handles, shape bounds, and text extent estimation.
     */
    fun computeElementBounds(el: StrokeElement): SpatialRect? {
        if (el.points.isEmpty()) return null
        if (!el.textContent.isNullOrBlank()) {
            val anchor = el.points.first()
            val h = el.textSizeNorm.coerceIn(0.02f, 0.4f)
            val w = (el.textContent.length * h * 0.56f).coerceIn(0.03f, 0.95f)
            return SpatialRect(
                left = (anchor.x - w * 0.5f).coerceIn(-0.5f, 1.5f),
                top = (anchor.y - h * 0.5f).coerceIn(-0.5f, 1.5f),
                right = (anchor.x + w * 0.5f).coerceIn(-0.5f, 1.5f),
                bottom = (anchor.y + h * 0.5f).coerceIn(-0.5f, 1.5f),
            )
        }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in el.points) {
            if (!p.x.isFinite() || !p.y.isFinite()) continue
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
            // Account mildly for cubic handles when they extend the curve hull
            p.inHandleX?.takeIf { it.isFinite() }?.let { hx ->
                val bx = hx.coerceIn(-0.2f, 1.2f)
                if (bx < minX) minX = bx
                if (bx > maxX) maxX = bx
            }
            p.outHandleX?.takeIf { it.isFinite() }?.let { hx ->
                val bx = hx.coerceIn(-0.2f, 1.2f)
                if (bx < minX) minX = bx
                if (bx > maxX) maxX = bx
            }
            p.inHandleY?.takeIf { it.isFinite() }?.let { hy ->
                val by = hy.coerceIn(-0.2f, 1.2f)
                if (by < minY) minY = by
                if (by > maxY) maxY = by
            }
            p.outHandleY?.takeIf { it.isFinite() }?.let { hy ->
                val by = hy.coerceIn(-0.2f, 1.2f)
                if (by < minY) minY = by
                if (by > maxY) maxY = by
            }
        }
        if (!minX.isFinite() || !minY.isFinite()) return null
        val isFilled = el.fillColorArgb != null
        val pad = if (el.shapeKind == ShapeKind.OVAL || el.shapeKind == ShapeKind.RECT || isFilled) {
            (el.strokeWidthNorm * 0.5f).coerceAtLeast(0.001f)
        } else {
            (el.strokeWidthNorm * 0.6f).coerceAtLeast(0.002f)
        }
        return SpatialRect(minX - pad, minY - pad, maxX + pad, maxY + pad)
    }

    /**
     * Estimates fraction of [cellBounds] covered by a single [StrokeElement] using
     * true geometry (filled rects/ovals use analytical area ratio; strokes use bbox + density factor).
     */
    fun estimateElementCellCoverage(el: StrokeElement, elBounds: SpatialRect, cellBounds: SpatialRect): Float {
        val interArea = elBounds.intersectionArea(cellBounds)
        val cellArea = cellBounds.area
        if (interArea <= 0f || cellArea <= 1e-7f) return 0f
        val rectFraction = (interArea / cellArea).coerceIn(0f, 1f)
        val alphaFactor = el.opacity.coerceIn(0f, 1f)
        val isFilled = el.fillColorArgb != null
        val shapeFactor = when {
            el.shapeKind == ShapeKind.OVAL && isFilled -> 0.785398f // pi / 4
            el.shapeKind == ShapeKind.TRIANGLE && isFilled -> 0.5f
            el.shapeKind == ShapeKind.STAR && isFilled -> 0.45f
            isFilled -> 0.96f
            el.shapeKind == ShapeKind.LINE || el.shapeKind == ShapeKind.ARROW -> {
                val diag = hypot(elBounds.width, elBounds.height).coerceAtLeast(0.001f)
                ((el.strokeWidthNorm * diag) / elBounds.area.coerceAtLeast(1e-5f)).coerceIn(0.06f, 0.75f)
            }
            !el.textContent.isNullOrBlank() -> 0.42f
            else -> {
                // Freehand/curved stroke: scale by stroke thickness relative to cell span
                val strokeSpan = el.strokeWidthNorm * 2.2f
                val cellSpan = hypot(cellBounds.width, cellBounds.height).coerceAtLeast(0.01f)
                (strokeSpan / cellSpan).coerceIn(0.08f, 0.65f)
            }
        }
        return (rectFraction * shapeFactor * alphaFactor).coerceIn(0f, 1f)
    }

    /**
     * Generates a compact human-readable ASCII preview of the numbered grid labels for a small range.
     */
    fun formatRegionLabel(spec: SpatialGridSpec, cellIds: Collection<Int>, maxDisplay: Int = 8): String {
        val sorted = cellIds.filter { isValidCellId(spec, it) }.distinct().sorted()
        if (sorted.isEmpty()) return "none"
        val shown = sorted.take(maxDisplay).joinToString(",") { spec.formatCellId(it) }
        return if (sorted.size > maxDisplay) "$shown,+${sorted.size - maxDisplay}" else shown
    }
}
