package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.example.data.model.FrameData
import com.example.data.model.LassoSelectionOp
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Visibility mode for comparing the active selection against unselected artwork in FX Studio.
 * Switching modes is purely visual and NEVER modifies drawing data or the active selection.
 */
enum class FxViewMode(val label: String) {
    /** Mode A: Show the complete original drawing context normally. */
    FULL_DRAWING("Full"),

    /** Mode B: Hide everything outside the active selection so only the target region is shown. */
    SELECTED_ONLY("Selected"),

    /** Mode C: Show the active selection clearly with unselected artwork as an onion-skin reference. */
    ISOLATED_ONION("Onion"),
}

/**
 * Interactive tool inside the FX Studio workspace canvas.
 */
enum class FxWorkspaceTool(val label: String) {
    VIEW("Wipe"),
    PAN("Pan"),
    LASSO("Lasso"),
    RECT_SELECT("Box"),
    STROKE_PICK("Tap"),
    BRUSH("Brush"),
    PAINT_FILL("Paint"),
    EYEDROPPER("Pick"),
    ERASER("Erase"),
    MOVE("Move"),
}

/**
 * Smart mask edge controls applied non-destructively to the active selection boundary.
 */
data class FxMaskSettings(
    val invertMask: Boolean = false,
    val expandPx: Float = 0f,   // -24..+24 (negative contracts, positive expands)
    val featherPx: Float = 0f,  // 0..28 soft Gaussian-like edge blend
) {
    val isDefault: Boolean
        get() = !invertMask && abs(expandPx) < 0.5f && featherPx < 0.5f
}

/**
 * 64-bin RGB + Luma histogram with shadow/highlight clipping percentages.
 * Computed strictly over visible (non-transparent) pixels of the active editing target.
 */
data class FxHistogramData(
    val r: FloatArray = FloatArray(BIN_COUNT),
    val g: FloatArray = FloatArray(BIN_COUNT),
    val b: FloatArray = FloatArray(BIN_COUNT),
    val luma: FloatArray = FloatArray(BIN_COUNT),
    val shadowClipPct: Float = 0f,
    val highlightClipPct: Float = 0f,
    val hasPixels: Boolean = false,
) {
    companion object {
        const val BIN_COUNT = 64
        val EMPTY = FxHistogramData()
    }
}

/**
 * Additional visible layer context used when Cross-Layer Isolation is active.
 */
data class FxCrossLayerContext(
    val layerIndex: Int,
    val layer: LayerData,
    val frame: FrameData,
    val transform: LayerTransform,
)

/**
 * Rendered 3-buffer preview snapshot used by FX Studio so the active selection,
 * original before-comparison, and unselected onion-skin reference remain completely separate.
 */
data class FxPreviewBuffers(
    val unselectedBitmap: Bitmap?,
    val selectedOriginalBitmap: Bitmap?,
    val selectedFxBitmap: Bitmap?,
    val overlayCompositeBitmap: Bitmap?,
    val histogram: FxHistogramData = FxHistogramData.EMPTY,
) {
    fun recycleAll() {
        unselectedBitmap?.takeIf { !it.isRecycled }?.recycle()
        selectedOriginalBitmap?.takeIf { !it.isRecycled }?.recycle()
        selectedFxBitmap?.takeIf { !it.isRecycled }?.recycle()
        overlayCompositeBitmap?.takeIf { !it.isRecycled }?.recycle()
    }
}

/**
 * Result of baking an isolated selection edit (FX and/or masked paint/erase) into an
 * alpha-preserving high-resolution raster element aligned to exact normalized coordinates.
 */
data class FxIsolatedBakeResult(
    val updatedElements: List<StrokeElement>,
    val resultingSelectedIds: Set<String>,
    val bakedFilePath: String,
    val boundsNorm: RectF,
)

/**
 * Core selection, coordinate alignment, masking, isolated rendering, and safe commit engine
 * shared between the main animation canvas and FX Studio.
 */
object FxIsolationEngine {

    /**
     * Converts a canvas-normalized point (matching main canvas gestures) into layer-local
     * normalized space accounting for translation, rotation, scale, and horizontal/vertical flips.
     */
    fun canvasNormToLayerLocal(pt: NormalizedPoint, transform: LayerTransform): NormalizedPoint =
        LassoEngine.transformPointToLayerLocal(pt, transform)

    /**
     * Converts a layer-local normalized point back into canvas-normalized space (exact inverse).
     */
    fun layerLocalToCanvasNorm(pt: NormalizedPoint, transform: LayerTransform): NormalizedPoint =
        LassoEngine.transformPointToCanvas(pt, transform)

    /**
     * Maps a viewport touch/pointer coordinate `(px, py)` inside a fitted `imgRect`
     * with interactive zoom/pan back into unclamped canvas-normalized coordinates `[0..1]`.
     */
    fun previewScreenToCanvasNorm(
        screenX: Float,
        screenY: Float,
        viewportW: Float,
        viewportH: Float,
        aspectRatio: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
    ): NormalizedPoint {
        val safeAspect = aspectRatio.coerceAtLeast(0.1f)
        val safeZoom = zoom.coerceAtLeast(0.25f)
        val scale = min(viewportW / safeAspect, viewportH)
        val imgW = (scale * safeAspect).coerceAtLeast(1f)
        val imgH = scale.coerceAtLeast(1f)
        val cx = viewportW * 0.5f + panX
        val cy = viewportH * 0.5f + panY
        val nx = (screenX - cx) / (imgW * safeZoom) + 0.5f
        val ny = (screenY - cy) / (imgH * safeZoom) + 0.5f
        return NormalizedPoint(nx, ny, 1f)
    }

    /**
     * Exact inverse of [previewScreenToCanvasNorm] for drawing selection outlines, live lasso loops,
     * and perspective handles directly aligned over zoomed/panned preview bitmaps.
     */
    fun canvasNormToPreviewScreen(
        normX: Float,
        normY: Float,
        viewportW: Float,
        viewportH: Float,
        aspectRatio: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
    ): Pair<Float, Float> {
        val safeAspect = aspectRatio.coerceAtLeast(0.1f)
        val safeZoom = zoom.coerceAtLeast(0.25f)
        val scale = min(viewportW / safeAspect, viewportH)
        val imgW = scale * safeAspect
        val imgH = scale
        val cx = viewportW * 0.5f + panX
        val cy = viewportH * 0.5f + panY
        val sx = cx + (normX - 0.5f) * imgW * safeZoom
        val sy = cy + (normY - 0.5f) * imgH * safeZoom
        return sx to sy
    }

    /**
     * Combines an existing selection element ID set with a newly lassoed/boxed/tapped set
     * according to [LassoSelectionOp] (`REPLACE`, `ADD`, `SUBTRACT`).
     */
    fun combineSelectedIds(
        existingIds: Set<String>,
        hitIds: Set<String>,
        op: LassoSelectionOp,
    ): Set<String> = when (op) {
        LassoSelectionOp.REPLACE -> hitIds.toSet()
        LassoSelectionOp.ADD -> existingIds + hitIds
        LassoSelectionOp.SUBTRACT -> existingIds - hitIds
    }

    /**
     * Inverts the selection inside [frame]: selects every visible, unlocked, non-eraser element
     * that is NOT currently in [currentSelectedIds].
     */
    fun invertSelectedIds(frame: FrameData, currentSelectedIds: Set<String>): Set<String> {
        return frame.elements
            .filter { !it.isHidden && !it.isLocked && !it.isEraser && it.id !in currentSelectedIds }
            .mapTo(linkedSetOf()) { it.id }
    }

    /**
     * Returns the common non-blank [StrokeElement.trackerTagId] shared by selected elements,
     * or the first tagged selected element's tag ID if the selection spans tagged parts.
     */
    fun detectCommonTrackerTagId(frame: FrameData, selectedIds: Set<String>): String? {
        if (selectedIds.isEmpty()) return null
        val tags = frame.elements
            .filter { it.id in selectedIds && !it.trackerTagId.isNullOrBlank() }
            .mapNotNull { it.trackerTagId }
            .distinct()
        return tags.firstOrNull()
    }

    /**
     * Finds all visible, unlocked, non-eraser element IDs in [frame] carrying [tagId].
     */
    fun findElementsByTag(frame: FrameData, tagId: String): Set<String> {
        if (tagId.isBlank()) return emptySet()
        return frame.elements
            .filter { !it.isHidden && !it.isLocked && !it.isEraser && it.trackerTagId == tagId }
            .mapTo(linkedSetOf()) { it.id }
    }

    /**
     * Counts how many frames in [range] across [layers] contain at least one element with [tagId].
     */
    fun countTaggedFramesInRange(
        layers: List<LayerData>,
        tagId: String,
        range: IntRange,
    ): Int {
        if (tagId.isBlank()) return 0
        var count = 0
        for (f in range) {
            val found = layers.any { layer ->
                layer.isVisible && !layer.isLocked &&
                    (layer.frames.getOrNull(f)?.elements?.any { it.trackerTagId == tagId && !it.isHidden } == true)
            }
            if (found) count++
        }
        return count
    }

    /**
     * Resolves a layer's non-destructive [TagEffectRule] for [tagId] at [frameIndex], if any.
     */
    fun resolveTagEffectAtFrame(
        layer: LayerData,
        tagId: String,
        frameIndex: Int,
    ): LayerEffectConfig? =
        layer.tagEffectRules.firstOrNull { it.tagId == tagId && it.frameIndex == frameIndex }?.effects

    /**
     * Upserts non-destructive [TagEffectRule] entries for [tagId] across [frameIndices].
     * Passing a default (no-op) [effects] removes the rule for those frames cleanly.
     */
    fun upsertTagEffectRules(
        existing: List<com.example.data.model.TagEffectRule>,
        tagId: String,
        frameIndices: Collection<Int>,
        effects: LayerEffectConfig,
    ): List<com.example.data.model.TagEffectRule> {
        val frameSet = frameIndices.toSet()
        val kept = existing.filterNot { it.tagId == tagId && it.frameIndex in frameSet }.toMutableList()
        if (!effects.isDefault) {
            frameSet.sorted().forEach { f ->
                kept.add(com.example.data.model.TagEffectRule(tagId = tagId, frameIndex = f, effects = effects))
            }
        }
        return kept
    }

    /**
     * Pure-Kotlin morphological mask refiner:
     * - Expand/Contract via separable min/max window (`expandPx > 0` expands, `< 0` contracts)
     * - Feather via 2-pass separable box blur (smooth Gaussian-like soft transition)
     * - Invert (`255 - alpha`)
     */
    fun refineMaskAlpha(
        alpha: IntArray,
        width: Int,
        height: Int,
        expandPx: Int,
        featherPx: Int,
        invert: Boolean,
    ): IntArray {
        val total = width * height
        if (total == 0 || alpha.size < total) return alpha
        var cur = alpha.copyOf(total)

        val exp = expandPx.coerceIn(-24, 24)
        if (exp != 0) {
            val r = abs(exp)
            val dilate = exp > 0
            val tmp = IntArray(total)
            // Horizontal pass
            for (y in 0 until height) {
                val row = y * width
                for (x in 0 until width) {
                    val x0 = (x - r).coerceAtLeast(0)
                    val x1 = (x + r).coerceAtMost(width - 1)
                    var best = if (dilate) 0 else 255
                    for (xx in x0..x1) {
                        val v = cur[row + xx]
                        if (dilate) {
                            if (v > best) best = v
                        } else {
                            if (v < best) best = v
                        }
                    }
                    tmp[row + x] = best
                }
            }
            // Vertical pass
            val out = IntArray(total)
            for (y in 0 until height) {
                val y0 = (y - r).coerceAtLeast(0)
                val y1 = (y + r).coerceAtMost(height - 1)
                for (x in 0 until width) {
                    var best = if (dilate) 0 else 255
                    for (yy in y0..y1) {
                        val v = tmp[yy * width + x]
                        if (dilate) {
                            if (v > best) best = v
                        } else {
                            if (v < best) best = v
                        }
                    }
                    out[y * width + x] = best
                }
            }
            cur = out
        }

        val fe = featherPx.coerceIn(0, 28)
        if (fe > 0) {
            repeat(2) {
                val tmp = IntArray(total)
                // Horizontal box blur using sliding sum
                for (y in 0 until height) {
                    val row = y * width
                    var sum = 0
                    var count = 0
                    for (x in 0 until min(fe + 1, width)) {
                        sum += cur[row + x]
                        count++
                    }
                    for (x in 0 until width) {
                        tmp[row + x] = if (count > 0) sum / count else 0
                        val removeX = x - fe
                        if (removeX >= 0) {
                            sum -= cur[row + removeX]
                            count--
                        }
                        val addX = x + fe + 1
                        if (addX < width) {
                            sum += cur[row + addX]
                            count++
                        }
                    }
                }
                val out = IntArray(total)
                // Vertical box blur using sliding sum
                for (x in 0 until width) {
                    var sum = 0
                    var count = 0
                    for (y in 0 until min(fe + 1, height)) {
                        sum += tmp[y * width + x]
                        count++
                    }
                    for (y in 0 until height) {
                        out[y * width + x] = if (count > 0) sum / count else 0
                        val removeY = y - fe
                        if (removeY >= 0) {
                            sum -= tmp[removeY * width + x]
                            count--
                        }
                        val addY = y + fe + 1
                        if (addY < height) {
                            sum += tmp[addY * width + x]
                            count++
                        }
                    }
                }
                cur = out
            }
        }

        if (invert) {
            for (i in 0 until total) {
                cur[i] = 255 - cur[i].coerceIn(0, 255)
            }
        }
        return cur
    }

    /**
     * Pure-Kotlin RGB + Luma histogram computed over non-transparent pixels (`alpha >= 12`).
     * Normalizes each channel curve to `0f..1f` for crisp Canvas plotting.
     */
    fun computeHistogramFromPixels(pixels: IntArray, binCount: Int = FxHistogramData.BIN_COUNT): FxHistogramData {
        val bins = binCount.coerceIn(16, 128)
        val rCounts = IntArray(bins)
        val gCounts = IntArray(bins)
        val bCounts = IntArray(bins)
        val lCounts = IntArray(bins)
        var total = 0
        var shadowClip = 0
        var highlightClip = 0
        val step = if (pixels.size > 60_000) 2 else 1
        var i = 0
        while (i < pixels.size) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a >= 12) {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val luma = ((r * 77 + g * 150 + b * 29) ushr 8).coerceIn(0, 255)
                rCounts[(r * bins) / 256]++
                gCounts[(g * bins) / 256]++
                bCounts[(b * bins) / 256]++
                lCounts[(luma * bins) / 256]++
                if (luma <= 3) shadowClip++
                if (luma >= 252) highlightClip++
                total++
            }
            i += step
        }
        if (total == 0) return FxHistogramData.EMPTY
        val maxVal = maxOf(
            rCounts.maxOrNull() ?: 1,
            gCounts.maxOrNull() ?: 1,
            bCounts.maxOrNull() ?: 1,
            lCounts.maxOrNull() ?: 1,
        ).coerceAtLeast(1).toFloat()

        return FxHistogramData(
            r = FloatArray(bins) { rCounts[it] / maxVal },
            g = FloatArray(bins) { gCounts[it] / maxVal },
            b = FloatArray(bins) { bCounts[it] / maxVal },
            luma = FloatArray(bins) { lCounts[it] / maxVal },
            shadowClipPct = (shadowClip * 100f) / total,
            highlightClipPct = (highlightClip * 100f) / total,
            hasPixels = true,
        )
    }

    /**
     * Computes a live RGB + Luma histogram from an Android [Bitmap] (ignores transparent background).
     */
    fun computeHistogram(bitmap: Bitmap?, binCount: Int = FxHistogramData.BIN_COUNT): FxHistogramData {
        if (bitmap == null || bitmap.isRecycled || bitmap.width < 2 || bitmap.height < 2) {
            return FxHistogramData.EMPTY
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return computeHistogramFromPixels(pixels, binCount)
    }

    /**
     * Combines visual selection polygons when adding/replacing/clearing disconnected regions.
     */
    fun combinePolygons(
        existing: List<List<NormalizedPoint>>,
        incoming: List<NormalizedPoint>,
        op: LassoSelectionOp,
    ): List<List<NormalizedPoint>> {
        if (incoming.size < 3) return existing
        return when (op) {
            LassoSelectionOp.REPLACE -> listOf(incoming)
            LassoSelectionOp.ADD -> existing + listOf(incoming)
            LassoSelectionOp.SUBTRACT -> existing // Exact subtracted outline follows remaining selected elements
        }
    }

    /**
     * Splits [frame] elements against [polygon] and combines the resulting selection IDs with
     * [existingSelectedIds] using [op]. Handles the subtle case where an *already-selected*
     * element is cut in half during `ADD` or `SUBTRACT`: its outside half stays selected!
     */
    fun splitAndCombineFrameSelection(
        frame: FrameData,
        polygon: List<NormalizedPoint>,
        existingSelectedIds: Set<String>,
        op: LassoSelectionOp,
        overrideTransform: LayerTransform?,
        rasterCutoutDir: File?,
    ): LassoSplitResult {
        if (polygon.size < 3) {
            return LassoSplitResult(frame.elements, existingSelectedIds, didSplit = false)
        }
        val origIds = frame.elements.map { it.id }.toSet()
        // For ADD/SUBTRACT we split elements one-by-one so we know exact parent->children lineage
        if (op == LassoSelectionOp.REPLACE) {
            return LassoEngine.splitFrameByLasso(
                frame = frame,
                polygon = polygon,
                overrideTransform = overrideTransform,
                rasterCutoutDir = rasterCutoutDir,
            )
        }
        val updatedElements = ArrayList<StrokeElement>(frame.elements.size + 4)
        val nextSelected = existingSelectedIds.filterTo(linkedSetOf()) { it in origIds }
        var anySplit = false

        for (el in frame.elements) {
            val wasSelected = el.id in existingSelectedIds
            // For ADD, skip already-selected elements entirely — they stay selected intact.
            if (op == LassoSelectionOp.ADD && wasSelected) {
                updatedElements.add(el)
                continue
            }
            // For SUBTRACT, skip already-unselected elements — subtracting from unselected does nothing.
            if (op == LassoSelectionOp.SUBTRACT && !wasSelected) {
                updatedElements.add(el)
                continue
            }
            val single = LassoEngine.splitFrameByLasso(
                frame = frame.copy(elements = listOf(el)),
                polygon = polygon,
                overrideTransform = overrideTransform,
                rasterCutoutDir = rasterCutoutDir,
            )
            if (single.didSplit) {
                anySplit = true
                updatedElements.addAll(single.updatedElements)
                if (op == LassoSelectionOp.ADD) {
                    nextSelected.addAll(single.selectedIds)
                } else {
                    // SUBTRACT on an already-selected element: drop original, KEEP outside halves, drop inside halves
                    nextSelected.remove(el.id)
                    single.updatedElements.forEach { piece ->
                        if (piece.id !in single.selectedIds) {
                            nextSelected.add(piece.id)
                        }
                    }
                }
            } else {
                updatedElements.add(el)
                if (op == LassoSelectionOp.ADD && el.id in single.selectedIds) {
                    nextSelected.add(el.id)
                } else if (op == LassoSelectionOp.SUBTRACT && el.id in single.selectedIds) {
                    nextSelected.remove(el.id)
                }
            }
        }
        return LassoSplitResult(
            updatedElements = if (anySplit) updatedElements else frame.elements,
            selectedIds = nextSelected,
            didSplit = anySplit,
        )
    }

    /**
     * Builds a closed 4-corner normalized polygon from two opposite marquee drag corners.
     */
    fun rectToPolygon(a: NormalizedPoint, b: NormalizedPoint): List<NormalizedPoint> {
        val left = min(a.x, b.x).coerceIn(0f, 1f)
        val right = max(a.x, b.x).coerceIn(0f, 1f)
        val top = min(a.y, b.y).coerceIn(0f, 1f)
        val bottom = max(a.y, b.y).coerceIn(0f, 1f)
        if (right - left < 0.008f || bottom - top < 0.008f) return emptyList()
        return listOf(
            NormalizedPoint(left, top),
            NormalizedPoint(right, top),
            NormalizedPoint(right, bottom),
            NormalizedPoint(left, bottom),
        )
    }

    /**
     * Filters [frame] into two strictly disjoint copies:
     * - `first`: unselected elements (protected artwork)
     * - `second`: selected elements (active editing target)
     *
     * Respects `el.isEraser`: when isolating selected strokes, eraser strokes drawn globally stay
     * attached to the layer side they belong to (tagged with `groupId == FX_ISO_ERASER_GROUP`
     * when created inside an isolated FX Studio session so they NEVER erase unselected art!).
     */
    const val FX_ISO_ERASER_GROUP = "__fx_iso_eraser__"
    const val FX_ISO_PAINT_GROUP = "__fx_iso_paint__"

    fun partitionFrameElements(
        frame: FrameData,
        selectedIds: Set<String>,
        isolatedEditStrokes: List<StrokeElement> = emptyList(),
    ): Pair<FrameData, FrameData> {
        val unselected = ArrayList<StrokeElement>(frame.elements.size)
        val selected = ArrayList<StrokeElement>(frame.elements.size + isolatedEditStrokes.size)
        for (el in frame.elements) {
            if (el.id in selectedIds) {
                selected.add(el)
            } else {
                unselected.add(el)
            }
        }
        if (isolatedEditStrokes.isNotEmpty()) {
            selected.addAll(isolatedEditStrokes)
        }
        return frame.copy(elements = unselected) to frame.copy(elements = selected)
    }

    /**
     * Checks whether a point is inside ANY polygon in [polygons] (supporting multiple disconnected regions).
     */
    fun pointInAnyPolygon(x: Float, y: Float, polygons: List<List<NormalizedPoint>>): Boolean {
        return polygons.any { poly -> pointInPolygon(x, y, poly) }
    }

    /**
     * Even-odd point-in-polygon check (pure Kotlin, JVM-testable).
     */
    fun pointInPolygon(x: Float, y: Float, poly: List<NormalizedPoint>): Boolean {
        if (poly.size < 3) return false
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].x
            val yi = poly[i].y
            val xj = poly[j].x
            val yj = poly[j].y
            val intersects = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).let { if (abs(it) < 1e-6f) 1e-6f else it }) + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    /**
     * Rasterizes one or more disconnected normalized polygons into an alpha mask array (0..255).
     */
    fun rasterizePolygonsMask(
        width: Int,
        height: Int,
        polygons: List<List<NormalizedPoint>>,
    ): IntArray {
        val alpha = IntArray(width * height)
        if (polygons.isEmpty() || width <= 0 || height <= 0) return alpha
        val valid = polygons.filter { it.size >= 3 }
        if (valid.isEmpty()) return alpha

        for (poly in valid) {
            val n = poly.size
            val px = FloatArray(n) { poly[it].x * width }
            val py = FloatArray(n) { poly[it].y * height }
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (i in 0 until n) {
                if (py[i] < minY) minY = py[i]
                if (py[i] > maxY) maxY = py[i]
            }
            val startY = minY.toInt().coerceIn(0, height - 1)
            val endY = (maxY.toInt() + 1).coerceIn(0, height - 1)
            val hits = FloatArray(n + 2)
            for (y in startY..endY) {
                val sampleY = y + 0.5f
                var count = 0
                var j = n - 1
                for (i in 0 until n) {
                    val yi = py[i]
                    val yj = py[j]
                    if ((yi > sampleY) != (yj > sampleY)) {
                        val t = (sampleY - yi) / (yj - yi)
                        hits[count++] = px[i] + t * (px[j] - px[i])
                    }
                    j = i
                }
                if (count < 2) continue
                for (a in 1 until count) {
                    val v = hits[a]
                    var b = a - 1
                    while (b >= 0 && hits[b] > v) {
                        hits[b + 1] = hits[b]
                        b--
                    }
                    hits[b + 1] = v
                }
                var k = 0
                val rowOff = y * width
                while (k + 1 < count) {
                    val x0 = hits[k].toInt().coerceIn(0, width - 1)
                    val x1 = hits[k + 1].toInt().coerceIn(0, width - 1)
                    for (x in x0..x1) {
                        alpha[rowOff + x] = 255
                    }
                    k += 2
                }
            }
        }
        return alpha
    }

    /**
     * Builds an Android ARGB_8888 alpha mask bitmap covering all polygons (in canvas normalized space)
     * plus optional selected-element coverage so isolated paint/erase strokes stay strictly inside.
     */
    private fun buildPolygonClipBitmap(
        width: Int,
        height: Int,
        polygonsCanvasNorm: List<List<NormalizedPoint>>,
    ): Bitmap? {
        val valid = polygonsCanvasNorm.filter { it.size >= 3 }
        if (valid.isEmpty()) return null
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFFFFFFFF.toInt()
        }
        for (poly in valid) {
            val path = LassoEngine.buildSmoothPath(poly, width.toFloat(), height.toFloat(), closed = true)
            c.drawPath(path, paint)
        }
        return bmp
    }

    /**
     * Computes the union bounding box in **canvas normalized space** for all selected elements
     * across [frame] applying [layerTransform] (matching [CanvasRenderer.drawLayerFrame]).
     */
    fun computeSelectionBoundsCanvasNorm(
        frame: FrameData,
        selectedIds: Set<String>,
        layerTransform: LayerTransform,
        lassoPolygons: List<List<NormalizedPoint>> = emptyList(),
    ): RectF? {
        var union: RectF? = null
        if (selectedIds.isNotEmpty()) {
            for (el in frame.elements) {
                if (el.isHidden || el.id !in selectedIds) continue
                val b = CanvasRenderer.computeElementBounds(el) ?: continue
                val corners = arrayOf(
                    NormalizedPoint(b.left, b.top),
                    NormalizedPoint(b.right, b.top),
                    NormalizedPoint(b.right, b.bottom),
                    NormalizedPoint(b.left, b.bottom),
                )
                for (c in corners) {
                    val wc = layerLocalToCanvasNorm(c, layerTransform)
                    if (union == null) {
                        union = RectF(wc.x, wc.y, wc.x, wc.y)
                    } else {
                        union!!.union(wc.x, wc.y)
                    }
                }
            }
        }
        if (union == null && lassoPolygons.isNotEmpty()) {
            for (poly in lassoPolygons) {
                for (pt in poly) {
                    if (union == null) {
                        union = RectF(pt.x, pt.y, pt.x, pt.y)
                    } else {
                        union!!.union(pt.x, pt.y)
                    }
                }
            }
        }
        return union
    }

    /**
     * Shifts all selected elements (and active selection polygon outlines) by a canvas-normalized delta
     * while accurately inverting the layer's rotation/scale/flip transform.
     */
    fun translateSelection(
        frame: FrameData,
        selectedIds: Set<String>,
        dxCanvas: Float,
        dyCanvas: Float,
        layerTransform: LayerTransform,
    ): FrameData {
        if (selectedIds.isEmpty() || (dxCanvas == 0f && dyCanvas == 0f)) return frame
        val (localDx, localDy) = LassoEngine.transformDeltaToLayerLocal(dxCanvas, dyCanvas, layerTransform)
        val updated = frame.elements.map { el ->
            if (el.id in selectedIds && !el.isLocked && el.points.isNotEmpty()) {
                el.copy(points = el.points.map { p -> p.copy(x = p.x + localDx, y = p.y + localDy) })
            } else {
                el
            }
        }
        return frame.copy(elements = updated)
    }

    /**
     * Clamps the onion-skin reference opacity safely into `0f..0.95f`.
     */
    fun clampOnionOpacity(value: Float): Float = value.coerceIn(0f, 0.95f)

    /**
     * Renders separate, non-destructive preview buffers for FX Studio:
     * - [FxPreviewBuffers.unselectedBitmap]: protected surrounding artwork (no FX applied)
     * - [FxPreviewBuffers.selectedOriginalBitmap]: active selection BEFORE FX (for wipe compare)
     * - [FxPreviewBuffers.selectedFxBitmap]: active selection + isolated brush/eraser edits + live FX
     *
     * When [isolationActive] is false or no selection exists, the entire layer is rendered into
     * `selectedOriginalBitmap` / `selectedFxBitmap` cleanly so full-layer FX Studio works identically.
     */
    fun renderPreviewBuffers(
        layer: LayerData,
        workingFrame: FrameData,
        frameIndex: Int,
        resolvedTransform: LayerTransform,
        selectedIds: Set<String>,
        selectionMaskPolygons: List<List<NormalizedPoint>>,
        isolatedPaintStrokes: List<StrokeElement>,
        activeFx: LayerEffectConfig,
        isolationActive: Boolean,
        width: Int,
        height: Int,
        canvasBackgroundArgb: Long,
        viewMode: FxViewMode,
        onionOpacity: Float,
        splitFraction: Float,
        maskSettings: FxMaskSettings = FxMaskSettings(),
        extraLayers: List<FxCrossLayerContext> = emptyList(),
    ): FxPreviewBuffers {
        val safeW = width.coerceAtLeast(16)
        val safeH = height.coerceAtLeast(16)
        val hasSelection = selectedIds.isNotEmpty() || selectionMaskPolygons.any { it.size >= 3 }
        val isolate = isolationActive && hasSelection

        // Build clean single-frame layer helper preserving transform without double-applying FX
        fun renderSingleLayerRaw(targetLayer: LayerData, frameToRender: FrameData, t: LayerTransform): Bitmap {
            val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(bmp)
            val tempLayer = targetLayer.copy(
                effects = LayerEffectConfig(),
                effectKeyframes = emptyList(),
                frames = List(frameIndex + 1) { idx ->
                    if (idx == frameIndex) frameToRender.copy(transform = t)
                    else FrameData()
                },
            )
            CanvasRenderer.drawLayerFrame(
                canvas = c,
                layer = tempLayer,
                frameIndex = frameIndex,
                width = safeW.toFloat(),
                height = safeH.toFloat(),
                tintColorArgb = null,
                alphaMultiplier = 1f,
            )
            return bmp
        }

        fun renderFrameRaw(frameToRender: FrameData): Bitmap =
            renderSingleLayerRaw(layer, frameToRender, resolvedTransform)

        // Renders combined multi-layer unselected or selected pass in exact project z-order
        fun renderCrossLayerPass(selectMode: Boolean): Bitmap {
            val bmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(bmp)
            for (ctx in extraLayers) {
                val (unsel, sel) = partitionFrameElements(ctx.frame, selectedIds, emptyList())
                val passFrame = if (selectMode) sel else unsel
                if (passFrame.elements.isEmpty()) continue
                val tempLayer = ctx.layer.copy(
                    effects = LayerEffectConfig(),
                    effectKeyframes = emptyList(),
                    frames = List(frameIndex + 1) { idx ->
                        if (idx == frameIndex) passFrame.copy(transform = ctx.transform)
                        else FrameData()
                    },
                )
                CanvasRenderer.drawLayerFrame(
                    canvas = c,
                    layer = tempLayer,
                    frameIndex = frameIndex,
                    width = safeW.toFloat(),
                    height = safeH.toFloat(),
                    tintColorArgb = null,
                    alphaMultiplier = 1f,
                )
            }
            return bmp
        }

        // Apply optional morphological expand/contract, feather, and invert to a bitmap mask
        fun buildRefinedMask(baseBmp: Bitmap?): Bitmap? =
            buildRefinedBitmapMask(baseBmp, safeW, safeH, maskSettings, refWidth = 540f)

        // Apply isolated Paint/Erase strokes clipped strictly to the selection boundary
        fun applyIsolatedEditsOnTop(
            targetBmp: Bitmap,
            baseSelectedMaskBmp: Bitmap?,
            polyMaskBmp: Bitmap?,
        ) {
            if (isolatedPaintStrokes.isEmpty()) return
            val editLayerBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            val editCanvas = AndroidCanvas(editLayerBmp)
            val c = AndroidCanvas(targetBmp)
            val paintStrokes = isolatedPaintStrokes.filter { !it.isEraser }
            val eraseStrokes = isolatedPaintStrokes.filter { it.isEraser }

            // 1. Paint strokes strictly inside mask (union of polygon mask + original selected silhouette if no poly)
            if (paintStrokes.isNotEmpty()) {
                val pFrame = workingFrame.copy(elements = paintStrokes)
                val pBmp = renderFrameRaw(pFrame)
                val maskToUse = polyMaskBmp ?: baseSelectedMaskBmp
                if (maskToUse != null && isolate) {
                    val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    AndroidCanvas(pBmp).drawBitmap(maskToUse, 0f, 0f, mPaint)
                }
                editCanvas.drawBitmap(pBmp, 0f, 0f, null)
                pBmp.recycle()
                c.drawBitmap(editLayerBmp, 0f, 0f, null)
            }
            editLayerBmp.recycle()

            // 2. Eraser strokes strictly inside the isolated selection target
            if (eraseStrokes.isNotEmpty()) {
                val eFrame = workingFrame.copy(
                    elements = eraseStrokes.map { it.copy(isEraser = false, colorArgb = 0xFFFFFFFFL, opacity = 1f) }
                )
                val eBmp = renderFrameRaw(eFrame)
                if (polyMaskBmp != null && isolate) {
                    val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    AndroidCanvas(eBmp).drawBitmap(polyMaskBmp, 0f, 0f, mPaint)
                }
                val dstOut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                }
                c.drawBitmap(eBmp, 0f, 0f, dstOut)
                eBmp.recycle()
            }
        }

        // Apply live LayerEffectConfig (Adjust, Enhance, Perspective, Dispersion, Reflection, Optics, Glow, Shadow)
        fun applyFxToBitmap(srcBmp: Bitmap, sourceElements: List<StrokeElement>): Bitmap {
            if (activeFx.isDefault) return srcBmp.copy(Bitmap.Config.ARGB_8888, true)
            val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
            val c = AndroidCanvas(out)

            val processed = CreativeEffectsEngine.processBitmap(
                src = srcBmp,
                fx = activeFx,
                includeColorMatrix = true,
                includePerspective = true,
            )

            // Reflection behind active selection (hugs the actual isolated artwork bounds!)
            if (activeFx.hasReflection) {
                val contentBounds = computeAlphaBoundsNorm(processed)
                CreativeEffectsEngine.drawReflectionOfBitmap(
                    canvas = c,
                    sourceBmp = processed,
                    boundsNorm = contentBounds,
                    fx = activeFx,
                    width = safeW.toFloat(),
                    height = safeH.toFloat(),
                    alphaMultiplier = 1f,
                )
            }

            // Drop Shadow behind active selection
            if (activeFx.hasShadow) {
                val blurRad = (activeFx.shadowBlur * (safeW / 720f)).coerceAtLeast(1f)
                val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = android.graphics.PorterDuffColorFilter(
                        activeFx.shadowColorArgb.toInt(),
                        PorterDuff.Mode.SRC_IN,
                    )
                    maskFilter = android.graphics.BlurMaskFilter(blurRad, android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                c.drawBitmap(
                    processed,
                    activeFx.shadowOffsetX * safeW,
                    activeFx.shadowOffsetY * safeH,
                    shPaint,
                )
            }

            // Glow halo behind active selection
            if (activeFx.glowRadius > 0.2f) {
                val glowRad = (activeFx.glowRadius * (safeW / 720f)).coerceAtLeast(1f)
                val glPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = android.graphics.PorterDuffColorFilter(
                        activeFx.glowColorArgb.toInt(),
                        PorterDuff.Mode.SRC_IN,
                    )
                    maskFilter = android.graphics.BlurMaskFilter(glowRad, android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                c.drawBitmap(processed, 0f, 0f, glPaint)
            }

            c.drawBitmap(processed, 0f, 0f, null)
            if (processed !== srcBmp && !processed.isRecycled) processed.recycle()

            // Dispersion particles generated ONLY from the active selection's elements
            if (activeFx.hasDispersion && sourceElements.isNotEmpty()) {
                val particles = CreativeEffectsEngine.generateDispersionParticles(sourceElements, activeFx)
                c.save()
                val cx = safeW * 0.5f
                val cy = safeH * 0.5f
                c.translate(cx + resolvedTransform.offsetX * safeW, cy + resolvedTransform.offsetY * safeH)
                c.rotate(resolvedTransform.rotationDeg)
                c.scale(resolvedTransform.scale * resolvedTransform.scaleX, resolvedTransform.scale * resolvedTransform.scaleY)
                c.translate(-cx, -cy)
                CreativeEffectsEngine.drawDispersionParticles(c, particles, safeW.toFloat(), safeH.toFloat(), 1f)
                c.restore()
            }

            return out
        }

        val unselectedBmp: Bitmap?
        val selectedOrigBmp: Bitmap
        val selectedFxBmp: Bitmap

        val useCrossLayer = extraLayers.size > 1
        val rawPolyMask = if (isolate && selectionMaskPolygons.any { it.size >= 3 }) {
            buildPolygonClipBitmap(safeW, safeH, selectionMaskPolygons)
        } else null
        val refinedPolyMask = buildRefinedMask(rawPolyMask)

        if (isolate) {
            if (useCrossLayer) {
                unselectedBmp = renderCrossLayerPass(selectMode = false)
                selectedOrigBmp = renderCrossLayerPass(selectMode = true)
            } else {
                val (unselectedFrame, selectedFrame) = partitionFrameElements(workingFrame, selectedIds, emptyList())
                unselectedBmp = renderFrameRaw(unselectedFrame)
                selectedOrigBmp = renderFrameRaw(selectedFrame)
            }
            val refinedSilhouette = if (refinedPolyMask == null && !maskSettings.isDefault) {
                buildRefinedMask(selectedOrigBmp)
            } else null
            val activeMask = refinedPolyMask ?: refinedSilhouette
            val editableBmp = selectedOrigBmp.copy(Bitmap.Config.ARGB_8888, true)
            applyIsolatedEditsOnTop(editableBmp, selectedOrigBmp, activeMask)
            val allSelEls = if (useCrossLayer) {
                extraLayers.flatMap { it.frame.elements.filter { el -> el.id in selectedIds } }
            } else {
                workingFrame.elements.filter { it.id in selectedIds }
            }
            val fxCandidate = applyFxToBitmap(editableBmp, allSelEls + isolatedPaintStrokes.filter { !it.isEraser })
            // Soft feather blend between original and FX when feather/expand is active
            selectedFxBmp = if (activeMask != null && maskSettings.featherPx >= 0.5f) {
                val blended = selectedOrigBmp.copy(Bitmap.Config.ARGB_8888, true)
                val fxMasked = fxCandidate.copy(Bitmap.Config.ARGB_8888, true)
                val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                AndroidCanvas(fxMasked).drawBitmap(activeMask, 0f, 0f, mPaint)
                AndroidCanvas(blended).drawBitmap(fxMasked, 0f, 0f, null)
                fxMasked.recycle()
                fxCandidate.recycle()
                blended
            } else {
                fxCandidate
            }
            refinedSilhouette?.recycle()
            editableBmp.recycle()
        } else {
            unselectedBmp = null
            selectedOrigBmp = if (useCrossLayer) renderCrossLayerPass(selectMode = false).also { cBmp ->
                val selPass = renderCrossLayerPass(selectMode = true)
                AndroidCanvas(cBmp).drawBitmap(selPass, 0f, 0f, null)
                selPass.recycle()
            } else renderFrameRaw(workingFrame)
            val editableBmp = selectedOrigBmp.copy(Bitmap.Config.ARGB_8888, true)
            applyIsolatedEditsOnTop(editableBmp, null, null)
            selectedFxBmp = applyFxToBitmap(editableBmp, workingFrame.elements + isolatedPaintStrokes.filter { !it.isEraser })
            editableBmp.recycle()
        }
        if (refinedPolyMask !== rawPolyMask) refinedPolyMask?.recycle()
        rawPolyMask?.recycle()

        // Compute live RGB + Luma histogram strictly over the active target pixels
        val liveHistogram = computeHistogram(selectedFxBmp)

        // Composite final view according to FxViewMode (purely visual — never mutates buffers)
        val composite = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val cc = AndroidCanvas(composite)
        cc.drawColor(canvasBackgroundArgb.toInt())

        val drawUnselectedReference: (Float, Boolean) -> Unit = { alpha, onionStyle ->
            if (unselectedBmp != null && alpha > 0.005f) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
                    if (onionStyle) {
                        val cm = ColorMatrix().apply { setSaturation(0.32f) }
                        val tint = ColorMatrix(
                            floatArrayOf(
                                0.78f, 0f, 0f, 0f, 8f,
                                0f, 0.88f, 0f, 0f, 18f,
                                0f, 0f, 1.15f, 0f, 36f,
                                0f, 0f, 0f, 1f, 0f,
                            )
                        )
                        cm.postConcat(tint)
                        colorFilter = ColorMatrixColorFilter(cm)
                    }
                }
                cc.drawBitmap(unselectedBmp, 0f, 0f, p)
            }
        }

        if (isolate) {
            when (viewMode) {
                FxViewMode.FULL_DRAWING -> drawUnselectedReference(1f, false)
                FxViewMode.SELECTED_ONLY -> Unit
                FxViewMode.ISOLATED_ONION -> drawUnselectedReference(clampOnionOpacity(onionOpacity), true)
            }
        }

        // Draw active region split between Before (left) and Live FX (right)
        val clampedSplit = splitFraction.coerceIn(0f, 1f)
        val splitX = (safeW * clampedSplit)
        cc.drawBitmap(selectedFxBmp, 0f, 0f, null)
        if (clampedSplit > 0.005f) {
            cc.save()
            cc.clipRect(0f, 0f, splitX, safeH.toFloat())
            cc.drawColor(canvasBackgroundArgb.toInt())
            if (isolate) {
                when (viewMode) {
                    FxViewMode.FULL_DRAWING -> drawUnselectedReference(1f, false)
                    FxViewMode.SELECTED_ONLY -> Unit
                    FxViewMode.ISOLATED_ONION -> drawUnselectedReference(clampOnionOpacity(onionOpacity), true)
                }
            }
            cc.drawBitmap(selectedOrigBmp, 0f, 0f, null)
            cc.restore()
        }

        return FxPreviewBuffers(
            unselectedBitmap = unselectedBmp,
            selectedOriginalBitmap = selectedOrigBmp,
            selectedFxBitmap = selectedFxBmp,
            overlayCompositeBitmap = composite,
            histogram = liveHistogram,
        )
    }

    /**
     * Bakes an isolated FX / paint / erase session non-destructively onto a high-resolution
     * alpha-preserving PNG element placed at the EXACT original normalized coordinates.
     *
     * Every element NOT in [selectedIds] is preserved 100% verbatim in [FxIsolatedBakeResult.updatedElements].
     */
    fun bakeIsolatedSelectionToElement(
        layer: LayerData,
        workingFrame: FrameData,
        frameIndex: Int,
        resolvedTransform: LayerTransform,
        selectedIds: Set<String>,
        selectionMaskPolygons: List<List<NormalizedPoint>>,
        isolatedPaintStrokes: List<StrokeElement>,
        activeFx: LayerEffectConfig,
        outputDir: File,
        bakeWidth: Int = 720,
        canvasAspectRatio: Float = 16f / 9f,
        maskSettings: FxMaskSettings = FxMaskSettings(),
        preserveTrackerTagId: String? = null,
    ): FxIsolatedBakeResult? {
        if (selectedIds.isEmpty() && isolatedPaintStrokes.isEmpty()) return null
        val safeW = bakeWidth.coerceIn(360, 1080)
        val safeH = (safeW / canvasAspectRatio.coerceIn(0.5f, 2.2f)).roundToInt().coerceIn(240, 1080)

        val (_, selectedFrame) = partitionFrameElements(workingFrame, selectedIds, emptyList())
        val baseBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val baseCanvas = AndroidCanvas(baseBmp)
        // Render in layer-local identity space so the baked bitmap aligns pixel-for-pixel
        // when the main canvas re-applies resolvedTransform (offset, rotation, scale, flip).
        val tempLayer = layer.copy(
            effects = LayerEffectConfig(),
            effectKeyframes = emptyList(),
            frames = List(frameIndex + 1) { idx ->
                if (idx == frameIndex) selectedFrame.copy(transform = LayerTransform())
                else FrameData()
            },
        )
        CanvasRenderer.drawLayerFrame(
            canvas = baseCanvas,
            layer = tempLayer,
            frameIndex = frameIndex,
            width = safeW.toFloat(),
            height = safeH.toFloat(),
            tintColorArgb = null,
            alphaMultiplier = 1f,
        )

        val localPolygons = selectionMaskPolygons.map { poly ->
            poly.map { pt -> canvasNormToLayerLocal(pt, resolvedTransform) }
        }
        val rawPolyMaskBmp = if (localPolygons.any { it.size >= 3 }) {
            buildPolygonClipBitmap(safeW, safeH, localPolygons)
        } else null
        val refinedPolyMask = buildRefinedBitmapMask(rawPolyMaskBmp, safeW, safeH, maskSettings, refWidth = 540f)
        val refinedSilhouette = if (refinedPolyMask == null && !maskSettings.isDefault) {
            buildRefinedBitmapMask(baseBmp, safeW, safeH, maskSettings, refWidth = 540f)
        } else null
        val activeMaskBmp = refinedPolyMask ?: refinedSilhouette

        // Snapshot untouched selected artwork before applying masked paint/erase/FX for soft feather blending
        val origSnapshot = if (activeMaskBmp != null && maskSettings.featherPx >= 0.5f) {
            baseBmp.copy(Bitmap.Config.ARGB_8888, true)
        } else null

        // Apply isolated paint/erase strictly inside the selection silhouette / polygon
        if (isolatedPaintStrokes.isNotEmpty()) {
            val paintStrokes = isolatedPaintStrokes.filter { !it.isEraser }
            val eraseStrokes = isolatedPaintStrokes.filter { it.isEraser }
            if (paintStrokes.isNotEmpty()) {
                val pBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                val pLayer = tempLayer.copy(
                    frames = List(frameIndex + 1) { idx ->
                        if (idx == frameIndex) selectedFrame.copy(elements = paintStrokes, transform = LayerTransform())
                        else FrameData()
                    }
                )
                CanvasRenderer.drawLayerFrame(
                    canvas = AndroidCanvas(pBmp),
                    layer = pLayer,
                    frameIndex = frameIndex,
                    width = safeW.toFloat(),
                    height = safeH.toFloat(),
                    tintColorArgb = null,
                    alphaMultiplier = 1f,
                )
                val mask = activeMaskBmp ?: baseBmp
                val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                AndroidCanvas(pBmp).drawBitmap(mask, 0f, 0f, mPaint)
                baseCanvas.drawBitmap(pBmp, 0f, 0f, null)
                pBmp.recycle()
            }
            if (eraseStrokes.isNotEmpty()) {
                val eBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                val eLayer = tempLayer.copy(
                    frames = List(frameIndex + 1) { idx ->
                        if (idx == frameIndex) selectedFrame.copy(
                            elements = eraseStrokes.map { it.copy(isEraser = false, colorArgb = 0xFFFFFFFFL, opacity = 1f) },
                            transform = LayerTransform(),
                        ) else FrameData()
                    }
                )
                CanvasRenderer.drawLayerFrame(
                    canvas = AndroidCanvas(eBmp),
                    layer = eLayer,
                    frameIndex = frameIndex,
                    width = safeW.toFloat(),
                    height = safeH.toFloat(),
                    tintColorArgb = null,
                    alphaMultiplier = 1f,
                )
                if (activeMaskBmp != null) {
                    val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    }
                    AndroidCanvas(eBmp).drawBitmap(activeMaskBmp, 0f, 0f, mPaint)
                }
                val dstOut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                }
                baseCanvas.drawBitmap(eBmp, 0f, 0f, dstOut)
                eBmp.recycle()
            }
        }

        // Apply full FX pipeline strictly to the isolated bitmap (in layer-local space)
        val fxCandidate = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val outCanvas = AndroidCanvas(fxCandidate)
        val processed = if (!activeFx.isDefault) {
            CreativeEffectsEngine.processBitmap(
                src = baseBmp,
                fx = activeFx,
                includeColorMatrix = true,
                includePerspective = true,
            )
        } else {
            baseBmp
        }

        if (activeFx.hasReflection) {
            val contentBounds = computeAlphaBoundsNorm(processed)
            CreativeEffectsEngine.drawReflectionOfBitmap(
                canvas = outCanvas,
                sourceBmp = processed,
                boundsNorm = contentBounds,
                fx = activeFx,
                width = safeW.toFloat(),
                height = safeH.toFloat(),
                alphaMultiplier = 1f,
            )
        }
        if (activeFx.hasShadow) {
            val blurRad = (activeFx.shadowBlur * (safeW / 720f)).coerceAtLeast(1f)
            val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = android.graphics.PorterDuffColorFilter(activeFx.shadowColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
                maskFilter = android.graphics.BlurMaskFilter(blurRad, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            outCanvas.drawBitmap(processed, activeFx.shadowOffsetX * safeW, activeFx.shadowOffsetY * safeH, shPaint)
        }
        if (activeFx.glowRadius > 0.2f) {
            val glowRad = (activeFx.glowRadius * (safeW / 720f)).coerceAtLeast(1f)
            val glPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = android.graphics.PorterDuffColorFilter(activeFx.glowColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
                maskFilter = android.graphics.BlurMaskFilter(glowRad, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            outCanvas.drawBitmap(processed, 0f, 0f, glPaint)
        }
        outCanvas.drawBitmap(processed, 0f, 0f, null)
        if (activeFx.hasDispersion) {
            val particles = CreativeEffectsEngine.generateDispersionParticles(
                selectedFrame.elements + isolatedPaintStrokes.filter { !it.isEraser },
                activeFx,
            )
            CreativeEffectsEngine.drawDispersionParticles(outCanvas, particles, safeW.toFloat(), safeH.toFloat(), 1f)
        }

        // Blend soft feathered mask over untouched original snapshot if feathering is active
        val fxOut = if (origSnapshot != null && activeMaskBmp != null) {
            val mPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            AndroidCanvas(fxCandidate).drawBitmap(activeMaskBmp, 0f, 0f, mPaint)
            AndroidCanvas(origSnapshot).drawBitmap(fxCandidate, 0f, 0f, null)
            fxCandidate.recycle()
            origSnapshot
        } else {
            origSnapshot?.recycle()
            fxCandidate
        }

        if (refinedPolyMask !== rawPolyMaskBmp) refinedPolyMask?.recycle()
        rawPolyMaskBmp?.recycle()
        refinedSilhouette?.recycle()

        if (processed !== baseBmp && !processed.isRecycled) processed.recycle()
        baseBmp.recycle()

        // Find tight opaque bounding box (preserving exact pixel alignment & alpha channel)
        val pixels = IntArray(safeW * safeH)
        fxOut.getPixels(pixels, 0, safeW, 0, 0, safeW, safeH)
        var minX = safeW; var minY = safeH; var maxX = -1; var maxY = -1
        for (y in 0 until safeH) {
            val row = y * safeW
            for (x in 0 until safeW) {
                if ((pixels[row + x] ushr 24) > 2) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        // Everything inside the selection was completely erased -> cleanly remove only selected elements
        if (maxX < minX || maxY < minY) {
            fxOut.recycle()
            return FxIsolatedBakeResult(
                updatedElements = workingFrame.elements.filterNot { it.id in selectedIds },
                resultingSelectedIds = emptySet(),
                bakedFilePath = "",
                boundsNorm = RectF(),
            )
        }

        val cropW = (maxX - minX + 1).coerceAtLeast(1)
        val cropH = (maxY - minY + 1).coerceAtLeast(1)
        val cropped = Bitmap.createBitmap(fxOut, minX, minY, cropW, cropH)
        fxOut.recycle()

        if (!outputDir.exists()) outputDir.mkdirs()
        val file = File(outputDir, "fx_iso_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
        val saved = runCatching {
            FileOutputStream(file).use { cropped.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        cropped.recycle()
        if (!saved) return null

        // Exact layer-local normalized bounds (rotation, scale, offset, and flips apply cleanly on canvas)
        val localLeft = minX.toFloat() / safeW
        val localTop = minY.toFloat() / safeH
        val localRight = (maxX + 1).toFloat() / safeW
        val localBottom = (maxY + 1).toFloat() / safeH

        val bakedEl = StrokeElement(
            id = UUID.randomUUID().toString(),
            fillBitmapPath = file.absolutePath,
            points = listOf(NormalizedPoint(localLeft, localTop), NormalizedPoint(localRight, localBottom)),
            opacity = 1f,
            colorArgb = 0xFFFFFFFFL,
            trackerTagId = preserveTrackerTagId
                ?: selectedFrame.elements.firstOrNull { !it.trackerTagId.isNullOrBlank() }?.trackerTagId,
        )

        // Preserve exact z-order position by inserting at the earliest replaced selected element
        val newElements = ArrayList<StrokeElement>(workingFrame.elements.size + 1)
        var inserted = false
        for (el in workingFrame.elements) {
            if (el.id in selectedIds) {
                if (!inserted) {
                    newElements.add(bakedEl)
                    inserted = true
                }
            } else {
                newElements.add(el)
            }
        }
        if (!inserted) newElements.add(bakedEl)

        val cTL = layerLocalToCanvasNorm(NormalizedPoint(localLeft, localTop), resolvedTransform)
        val cBR = layerLocalToCanvasNorm(NormalizedPoint(localRight, localBottom), resolvedTransform)
        return FxIsolatedBakeResult(
            updatedElements = newElements,
            resultingSelectedIds = setOf(bakedEl.id),
            bakedFilePath = file.absolutePath,
            boundsNorm = RectF(min(cTL.x, cBR.x), min(cTL.y, cBR.y), max(cTL.x, cBR.x), max(cTL.y, cBR.y)),
        )
    }

    /**
     * Scans a bitmap's alpha channel to find the tight normalized bounding rect of visible pixels.
     * Used so isolated Mirror Reflection hugs the selected part rather than the whole canvas.
     */
    private fun computeAlphaBoundsNorm(bmp: Bitmap): RectF? {
        val w = bmp.width
        val h = bmp.height
        if (w < 2 || h < 2) return null
        val step = (max(w, h) / 160).coerceAtLeast(1)
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w; var minY = h; var maxX = -1; var maxY = -1
        var y = 0
        while (y < h) {
            val row = y * w
            var x = 0
            while (x < w) {
                if ((pixels[row + x] ushr 24) > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += step
            }
            y += step
        }
        if (maxX < minX || maxY < minY) return null
        return RectF(
            minX.toFloat() / w,
            minY.toFloat() / h,
            (maxX + step).coerceAtMost(w).toFloat() / w,
            (maxY + step).coerceAtMost(h).toFloat() / h,
        )
    }

    /**
     * Shared morphological mask refiner used by both live preview rendering and final bake commit
     * so Expand/Contract, Feather, and Invert remain pixel-consistent.
     */
    private fun buildRefinedBitmapMask(
        baseBmp: Bitmap?,
        width: Int,
        height: Int,
        maskSettings: FxMaskSettings,
        refWidth: Float = 540f,
    ): Bitmap? {
        if (maskSettings.isDefault) return baseBmp
        if (baseBmp == null || baseBmp.isRecycled) return null
        val total = width * height
        val px = IntArray(total)
        baseBmp.getPixels(px, 0, width, 0, 0, width, height)
        val alpha = IntArray(total) { px[it] ushr 24 }
        val scaleFactor = width / refWidth
        val refined = refineMaskAlpha(
            alpha = alpha,
            width = width,
            height = height,
            expandPx = (maskSettings.expandPx * scaleFactor).roundToInt(),
            featherPx = (maskSettings.featherPx * scaleFactor).roundToInt(),
            invert = maskSettings.invertMask,
        )
        val outPx = IntArray(total) { (refined[it].coerceIn(0, 255) shl 24) or 0x00FFFFFF }
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, width, 0, 0, width, height)
        return out
    }

    /**
     * Focal-point zoom & pan math that anchors zooming directly under the pinch centroid
     * instead of drifting toward the canvas center, while keeping the canvas comfortably reachable.
     */
    fun computeFocalZoomPan(
        currentZoom: Float,
        currentPanX: Float,
        currentPanY: Float,
        zoomFactor: Float,
        panDeltaX: Float,
        panDeltaY: Float,
        centroidX: Float,
        centroidY: Float,
        viewportW: Float,
        viewportH: Float,
        minZoom: Float = 0.7f,
        maxZoom: Float = 6.0f,
    ): Triple<Float, Float, Float> {
        val safeZoom = currentZoom.coerceIn(minZoom, maxZoom)
        val nextZoom = (safeZoom * zoomFactor).coerceIn(minZoom, maxZoom)
        val ratio = nextZoom / safeZoom
        val cx = viewportW * 0.5f
        val cy = viewportH * 0.5f
        val relX = centroidX - cx
        val relY = centroidY - cy
        // Keep the canvas point currently beneath centroid stationary during scale
        val rawPanX = relX - (relX - currentPanX) * ratio + panDeltaX
        val rawPanY = relY - (relY - currentPanY) * ratio + panDeltaY
        val maxPanX = max(viewportW * 0.6f, viewportW * nextZoom * 0.85f)
        val maxPanY = max(viewportH * 0.6f, viewportH * nextZoom * 0.85f)
        return Triple(
            nextZoom,
            rawPanX.coerceIn(-maxPanX, maxPanX),
            rawPanY.coerceIn(-maxPanY, maxPanY),
        )
    }

    /**
     * Scanline BFS flood-fill inside FX Studio: renders the current working frame + pending strokes
     * in layer-local space, fills the enclosed/matching color region at [tapCanvasNorm] with
     * [fillColorArgb] (respecting optional [selectionMaskPolygons]), saves a tight transparent PNG,
     * and returns a [StrokeElement] ready to append to the FX session's paint list.
     */
    fun floodFillWorkingFrameToElement(
        layer: LayerData,
        workingFrame: FrameData,
        existingPaintStrokes: List<StrokeElement>,
        frameIndex: Int,
        resolvedTransform: LayerTransform,
        tapCanvasNorm: NormalizedPoint,
        fillColorArgb: Long,
        opacity: Float,
        canvasBackgroundArgb: Long,
        selectionMaskPolygons: List<List<NormalizedPoint>>,
        outputDir: File,
        aspectRatio: Float = 16f / 9f,
        tolerance: Int = 48,
        fillSize: Int = 480,
    ): StrokeElement? {
        val safeW = fillSize.coerceIn(220, 640)
        val safeH = (safeW / aspectRatio.coerceIn(0.5f, 2.2f)).roundToInt().coerceIn(180, 640)

        val localTap = canvasNormToLayerLocal(tapCanvasNorm, resolvedTransform)
        val sx = (localTap.x * safeW).roundToInt().coerceIn(0, safeW - 1)
        val sy = (localTap.y * safeH).roundToInt().coerceIn(0, safeH - 1)

        // Render layer-local composite so edges align pixel-for-pixel with working strokes
        val compositeBmp = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val compCanvas = AndroidCanvas(compositeBmp)
        compCanvas.drawColor(canvasBackgroundArgb.toInt())
        val tempLayer = layer.copy(
            effects = LayerEffectConfig(),
            effectKeyframes = emptyList(),
            frames = List(frameIndex + 1) { idx ->
                if (idx == frameIndex) {
                    workingFrame.copy(
                        elements = workingFrame.elements + existingPaintStrokes,
                        transform = LayerTransform(),
                    )
                } else FrameData()
            },
        )
        CanvasRenderer.drawLayerFrame(
            canvas = compCanvas,
            layer = tempLayer,
            frameIndex = frameIndex,
            width = safeW.toFloat(),
            height = safeH.toFloat(),
            tintColorArgb = null,
            alphaMultiplier = 1f,
        )

        val total = safeW * safeH
        val srcPixels = IntArray(total)
        compositeBmp.getPixels(srcPixels, 0, safeW, 0, 0, safeW, safeH)
        compositeBmp.recycle()

        // Optional selection polygon mask in layer-local space
        val localPolys = selectionMaskPolygons.filter { it.size >= 3 }.map { poly ->
            poly.map { canvasNormToLayerLocal(it, resolvedTransform) }
        }
        val allowMask: IntArray? = if (localPolys.isNotEmpty()) {
            rasterizePolygonsMask(safeW, safeH, localPolys)
        } else null

        val startIdx = sy * safeW + sx
        if (allowMask != null && allowMask[startIdx] == 0) return null

        val targetColor = srcPixels[startIdx]
        val tr = (targetColor shr 16) and 0xFF
        val tg = (targetColor shr 8) and 0xFF
        val tb = targetColor and 0xFF

        val finalAlpha = (opacity.coerceIn(0.05f, 1f) * 255f).roundToInt().coerceIn(1, 255)
        val fillRgb = (fillColorArgb.toInt() and 0x00FFFFFF) or (finalAlpha shl 24)

        val visited = BooleanArray(total)
        val queue = IntArray(total)
        var head = 0
        var tail = 0

        fun matches(idx: Int): Boolean {
            if (allowMask != null && allowMask[idx] == 0) return false
            val color = srcPixels[idx]
            val r = (color shr 16) and 0xFF
            val g = (color shr 8) and 0xFF
            val b = color and 0xFF
            return abs(r - tr) <= tolerance && abs(g - tg) <= tolerance && abs(b - tb) <= tolerance
        }

        visited[startIdx] = true
        queue[tail++] = startIdx

        var filledCount = 0
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % safeW
            val y = idx / safeW
            filledCount++

            var lx = x - 1
            while (lx >= 0) {
                val nIdx = y * safeW + lx
                if (!visited[nIdx] && matches(nIdx)) {
                    visited[nIdx] = true
                    queue[tail++] = nIdx
                    lx--
                } else break
            }
            var rx = x + 1
            while (rx < safeW) {
                val nIdx = y * safeW + rx
                if (!visited[nIdx] && matches(nIdx)) {
                    visited[nIdx] = true
                    queue[tail++] = nIdx
                    rx++
                } else break
            }

            val minSpan = lx + 1
            val maxSpan = rx - 1
            if (y > 0) {
                val rowOff = (y - 1) * safeW
                for (nx in minSpan..maxSpan) {
                    val nIdx = rowOff + nx
                    if (!visited[nIdx] && matches(nIdx)) {
                        visited[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
            if (y < safeH - 1) {
                val rowOff = (y + 1) * safeW
                for (nx in minSpan..maxSpan) {
                    val nIdx = rowOff + nx
                    if (!visited[nIdx] && matches(nIdx)) {
                        visited[nIdx] = true
                        queue[tail++] = nIdx
                    }
                }
            }
        }
        if (filledCount == 0) return null

        val outPixels = IntArray(total)
        var minX = safeW; var minY = safeH; var maxX = -1; var maxY = -1
        for (y in 0 until safeH) {
            val rowOff = y * safeW
            for (x in 0 until safeW) {
                val idx = rowOff + x
                val inside = visited[idx] || (
                    (allowMask == null || allowMask[idx] > 0) && (
                        (x > 0 && visited[idx - 1]) ||
                            (x < safeW - 1 && visited[idx + 1]) ||
                            (y > 0 && visited[idx - safeW]) ||
                            (y < safeH - 1 && visited[idx + safeW])
                        )
                    )
                if (inside) {
                    outPixels[idx] = fillRgb
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return null

        val cropW = (maxX - minX + 1).coerceAtLeast(1)
        val cropH = (maxY - minY + 1).coerceAtLeast(1)
        val fullOut = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        fullOut.setPixels(outPixels, 0, safeW, 0, 0, safeW, safeH)
        val cropped = Bitmap.createBitmap(fullOut, minX, minY, cropW, cropH)
        fullOut.recycle()

        if (!outputDir.exists()) outputDir.mkdirs()
        val file = File(outputDir, "fx_fill_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
        val saved = runCatching {
            FileOutputStream(file).use { cropped.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        cropped.recycle()
        if (!saved) return null

        return StrokeElement(
            id = UUID.randomUUID().toString(),
            fillBitmapPath = file.absolutePath,
            points = listOf(
                NormalizedPoint(minX.toFloat() / safeW, minY.toFloat() / safeH),
                NormalizedPoint((maxX + 1).toFloat() / safeW, (maxY + 1).toFloat() / safeH),
            ),
            colorArgb = fillColorArgb,
            opacity = 1f,
            groupId = FX_ISO_PAINT_GROUP,
            label = "FX Paint Fill",
        )
    }

    /**
     * Samples an opaque RGB color from a rendered FX Studio stage bitmap at normalized canvas
     * coordinates [0..1]. Falls back to [fallbackArgb] when the bitmap is missing or transparent.
     */
    fun sampleBitmapColorAt(
        bitmap: Bitmap?,
        canvasNorm: NormalizedPoint,
        fallbackArgb: Long,
    ): Long {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return (fallbackArgb and 0x00FFFFFFL) or 0xFF000000L
        }
        val px = (canvasNorm.x.coerceIn(0f, 1f) * (bitmap.width - 1)).roundToInt().coerceIn(0, bitmap.width - 1)
        val py = (canvasNorm.y.coerceIn(0f, 1f) * (bitmap.height - 1)).roundToInt().coerceIn(0, bitmap.height - 1)
        val pixel = bitmap.getPixel(px, py)
        val alpha = android.graphics.Color.alpha(pixel)
        if (alpha < 12) {
            return (fallbackArgb and 0x00FFFFFFL) or 0xFF000000L
        }
        return (pixel.toLong() and 0x00FFFFFFL) or 0xFF000000L
    }
}
