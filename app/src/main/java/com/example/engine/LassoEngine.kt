package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Path
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Result of applying a freehand Lasso cut/selection polygon to a [FrameData].
 * [updatedElements] replaces the frame's elements when [didSplit] is true;
 * [selectedIds] contains only the cut-out (inside) element IDs.
 */
data class LassoSplitResult(
    val updatedElements: List<StrokeElement>,
    val selectedIds: Set<String>,
    val didSplit: Boolean,
)

/**
 * Pure smoothing, decimation, curve-building, and geometric cutout/splitting utilities
 * for the freehand Lasso tool. Shared across touch/stylus gestures and Virtual Drawing
 * Controller cursor input.
 */
object LassoEngine {

    /** Minimum normalized spacing between consecutive raw freehand lasso samples. */
    const val DEFAULT_SAMPLE_DISTANCE_NORM = 0.0045f

    /** Cap raw points so extremely long drags stay silky smooth at 60fps. */
    const val MAX_RAW_POINTS = 600

    /**
     * Appends [candidate] to [points] if it is sufficiently far from the previous sample,
     * keeping the freehand loop responsive and jitter-free.
     */
    fun appendFreehandPoint(
        points: MutableList<NormalizedPoint>,
        candidate: NormalizedPoint,
        minDistNorm: Float = DEFAULT_SAMPLE_DISTANCE_NORM,
    ): Boolean {
        val clamped = NormalizedPoint(
            x = candidate.x.coerceIn(0f, 1f),
            y = candidate.y.coerceIn(0f, 1f),
            pressure = 1f,
        )
        if (points.isEmpty()) {
            points.add(clamped)
            return true
        }
        val prev = points.last()
        val dist = hypot(clamped.x - prev.x, clamped.y - prev.y)
        if (dist < minDistNorm) return false
        if (points.size >= MAX_RAW_POINTS) {
            // Merge into the final segment instead of growing unboundedly
            points[points.lastIndex] = NormalizedPoint(
                x = (prev.x + clamped.x) * 0.5f,
                y = (prev.y + clamped.y) * 0.5f,
                pressure = 1f,
            )
            return true
        }
        points.add(clamped)
        return true
    }

    /**
     * Smooths a closed freehand lasso polygon using Laplacian jitter damping followed by
     * optional Chaikin corner-cutting. Preserves overall shape while removing stair-stepping
     * and hand shake from touch, stylus, joystick, or D-pad input.
     */
    fun smoothLassoPoints(
        rawPoints: List<NormalizedPoint>,
        laplacianIterations: Int = 2,
        chaikinPasses: Int = 1,
        closed: Boolean = true,
    ): List<NormalizedPoint> {
        if (rawPoints.size < 3) return rawPoints

        // Step 1: Light Laplacian smoothing to tame micro-jitter
        var current = rawPoints.map { NormalizedPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f), 1f) }
        repeat(laplacianIterations.coerceIn(0, 4)) {
            if (current.size < 3) return@repeat
            val next = ArrayList<NormalizedPoint>(current.size)
            val n = current.size
            for (i in 0 until n) {
                if (!closed && (i == 0 || i == n - 1)) {
                    next.add(current[i])
                    continue
                }
                val prev = current[(i - 1 + n) % n]
                val curr = current[i]
                val nxt = current[(i + 1) % n]
                next.add(
                    NormalizedPoint(
                        x = (prev.x * 0.22f + curr.x * 0.56f + nxt.x * 0.22f).coerceIn(0f, 1f),
                        y = (prev.y * 0.22f + curr.y * 0.56f + nxt.y * 0.22f).coerceIn(0f, 1f),
                        pressure = 1f,
                    )
                )
            }
            current = next
        }

        // Step 2: Chaikin corner cutting for silky organic curves (skip if already super dense)
        repeat(chaikinPasses.coerceIn(0, 2)) {
            if (current.size !in 3..260) return@repeat
            val next = ArrayList<NormalizedPoint>(current.size * 2)
            val n = current.size
            val segmentCount = if (closed) n else n - 1
            if (!closed) next.add(current.first())
            for (i in 0 until segmentCount) {
                val p0 = current[i]
                val p1 = current[(i + 1) % n]
                next.add(
                    NormalizedPoint(
                        x = (0.75f * p0.x + 0.25f * p1.x).coerceIn(0f, 1f),
                        y = (0.75f * p0.y + 0.25f * p1.y).coerceIn(0f, 1f),
                        pressure = 1f,
                    )
                )
                next.add(
                    NormalizedPoint(
                        x = (0.25f * p0.x + 0.75f * p1.x).coerceIn(0f, 1f),
                        y = (0.25f * p0.y + 0.75f * p1.y).coerceIn(0f, 1f),
                        pressure = 1f,
                    )
                )
            }
            if (!closed) next.add(current.last())
            current = next
        }
        return current
    }

    /**
     * Builds a smooth quadratic Bezier [Path] from normalized lasso points.
     * Uses midpoint interpolation so the visible freehand selection loop has zero sharp kinks.
     */
    fun buildSmoothPath(
        points: List<NormalizedPoint>,
        width: Float,
        height: Float,
        closed: Boolean,
    ): Path {
        val path = Path()
        if (points.isEmpty()) return path
        if (points.size == 1) {
            val px = points[0].x * width
            val py = points[0].y * height
            path.moveTo(px, py)
            path.lineTo(px + 0.5f, py)
            return path
        }
        if (points.size == 2) {
            path.moveTo(points[0].x * width, points[0].y * height)
            path.lineTo(points[1].x * width, points[1].y * height)
            return path
        }

        if (closed) {
            val last = points.last()
            val first = points.first()
            val startMidX = (last.x + first.x) * 0.5f * width
            val startMidY = (last.y + first.y) * 0.5f * height
            path.moveTo(startMidX, startMidY)
            for (i in points.indices) {
                val curr = points[i]
                val next = points[(i + 1) % points.size]
                val midX = (curr.x + next.x) * 0.5f * width
                val midY = (curr.y + next.y) * 0.5f * height
                path.quadTo(curr.x * width, curr.y * height, midX, midY)
            }
            path.close()
        } else {
            path.moveTo(points[0].x * width, points[0].y * height)
            for (i in 1 until points.size - 1) {
                val curr = points[i]
                val next = points[i + 1]
                val midX = (curr.x + next.x) * 0.5f * width
                val midY = (curr.y + next.y) * 0.5f * height
                path.quadTo(curr.x * width, curr.y * height, midX, midY)
            }
            val last = points.last()
            path.lineTo(last.x * width, last.y * height)
        }
        return path
    }

    /**
     * Inverts a canvas-space normalized point into a layer's local normalized coordinate space,
     * matching the exact order of transforms in [CanvasRenderer.drawLayerFrame]
     * (translate -> rotate -> scaleX/scaleY -> translate).
     */
    fun transformPointToLayerLocal(pt: NormalizedPoint, t: LayerTransform): NormalizedPoint {
        val dx = pt.x - (0.5f + t.offsetX)
        val dy = pt.y - (0.5f + t.offsetY)
        val rad = -Math.toRadians(t.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val sx = (t.scale * t.scaleX).let { if (abs(it) < 0.05f) (if (it < 0f) -0.05f else 0.05f) else it }
        val sy = (t.scale * t.scaleY).let { if (abs(it) < 0.05f) (if (it < 0f) -0.05f else 0.05f) else it }
        return NormalizedPoint(
            x = (dx * cosR - dy * sinR) / sx + 0.5f,
            y = (dx * sinR + dy * cosR) / sy + 0.5f,
            pressure = pt.pressure,
        )
    }

    /**
     * Inverts a canvas-space drag delta `(dx, dy)` into a layer's local normalized delta so
     * dragging a multi-layer selection moves every layer's elements 1:1 with the pointer.
     */
    fun transformDeltaToLayerLocal(dx: Float, dy: Float, t: LayerTransform): Pair<Float, Float> {
        val rad = -Math.toRadians(t.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val sx = (t.scale * t.scaleX).let { if (abs(it) < 0.05f) (if (it < 0f) -0.05f else 0.05f) else it }
        val sy = (t.scale * t.scaleY).let { if (abs(it) < 0.05f) (if (it < 0f) -0.05f else 0.05f) else it }
        return ((dx * cosR - dy * sinR) / sx) to ((dx * sinR + dy * cosR) / sy)
    }

    /**
     * Maps a layer-local normalized point forward into canvas normalized space, matching
     * [CanvasRenderer.drawLayerFrame] transform order (exact inverse of [transformPointToLayerLocal]).
     */
    fun transformPointToCanvas(pt: NormalizedPoint, t: LayerTransform): NormalizedPoint {
        val rad = Math.toRadians(t.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val sx = t.scale * t.scaleX
        val sy = t.scale * t.scaleY
        val lx = (pt.x - 0.5f) * sx
        val ly = (pt.y - 0.5f) * sy
        return NormalizedPoint(
            x = 0.5f + t.offsetX + (lx * cosR - ly * sinR),
            y = 0.5f + t.offsetY + (lx * sinR + ly * cosR),
            pressure = pt.pressure,
        )
    }

    /**
     * Geometrically cuts/splits vector AND raster elements in [frame] against the closed [polygon].
     * - Parts strictly **inside** the lasso become newly selected elements.
     * - Parts strictly **outside** stay behind on the canvas unselected.
     * - Elements completely inside are selected as-is without unnecessary splitting.
     * - Respects parent/hierarchy [overrideTransform] (including `scaleX` / `scaleY` flips).
     * - When [rasterCutoutDir] is provided, `fillBitmapPath` raster elements are pixel-cut with
     *   exact `SRC_IN` (inside cutout, tightly cropped) and `DST_OUT` (outside remaining image).
     */
    fun splitFrameByLasso(
        frame: FrameData,
        polygon: List<NormalizedPoint>,
        overrideTransform: LayerTransform? = null,
        rasterCutoutDir: File? = null,
    ): LassoSplitResult {
        if (polygon.size < 3) {
            return LassoSplitResult(frame.elements, emptySet(), didSplit = false)
        }
        val t = overrideTransform ?: frame.transform
        val localPoly = polygon.map { transformPointToLayerLocal(it, t) }

        val updated = ArrayList<StrokeElement>(frame.elements.size)
        val selected = linkedSetOf<String>()
        var didSplit = false

        for (el in frame.elements) {
            if (el.isHidden || el.isEraser || el.isLocked) {
                updated.add(el)
                continue
            }

            // 0. Raster bitmap / Paint Bucket fill element -> real pixel-level cutout!
            if (el.fillBitmapPath != null) {
                if (rasterCutoutDir != null) {
                    val bmpSplit = splitBitmapElementByLasso(el, localPoly, rasterCutoutDir)
                    if (bmpSplit != null) {
                        updated.addAll(bmpSplit.outside)
                        updated.addAll(bmpSplit.inside)
                        bmpSplit.inside.forEach { selected.add(it.id) }
                        if (bmpSplit.didSplit) didSplit = true
                        continue
                    }
                }
                updated.add(el)
                continue
            }

            if (el.points.isEmpty()) {
                updated.add(el)
                continue
            }
            if (el.fillColorArgb != null && el.points.size < 2) {
                updated.add(el)
                continue
            }

            // Text elements and single-point dots: select whole when inside polygon
            if (el.textContent != null || el.points.size == 1) {
                val p = el.points.first()
                updated.add(el)
                if (pointInPoly(p.x, p.y, localPoly)) {
                    selected.add(el.id)
                }
                continue
            }

            // 1. Filled shapes or previously cut-out filled polygons
            val isFilledPoly = (el.shapeFilled && el.shapeKind == null && el.points.size >= 3) ||
                (el.shapeFilled && el.shapeKind != null && el.shapeKind != ShapeKind.LINE && el.shapeKind != ShapeKind.ARROW)
            if (isFilledPoly) {
                val subject = if (el.shapeKind != null) {
                    sampleShapeContour(el.shapeKind, el.points.first(), el.points.last(), el.strokeWidthNorm)
                } else {
                    el.points
                }
                if (subject.size >= 3) {
                    val splitFilled = splitFilledPolygon(el, subject, localPoly)
                    if (splitFilled != null) {
                        updated.addAll(splitFilled.outside)
                        updated.addAll(splitFilled.inside)
                        splitFilled.inside.forEach { selected.add(it.id) }
                        if (splitFilled.didSplit) didSplit = true
                        continue
                    }
                }
                updated.add(el)
                continue
            }

            // 2. Outlined shapes (LINE, ARROW, RECT, OVAL, TRIANGLE, STAR)
            if (el.shapeKind != null && el.points.size >= 2) {
                val polylines = sampleShapePolylines(el.shapeKind, el.points.first(), el.points.last(), el.strokeWidthNorm)
                val closedShape = el.shapeKind != ShapeKind.LINE && el.shapeKind != ShapeKind.ARROW
                var anyInside = false
                var anyOutside = false
                val insidePieces = mutableListOf<List<NormalizedPoint>>()
                val outsidePieces = mutableListOf<List<NormalizedPoint>>()

                for (poly in polylines) {
                    val res = splitPolylineByPolygon(poly, localPoly, closed = closedShape)
                    if (res.inside.isNotEmpty()) anyInside = true
                    if (res.outside.isNotEmpty()) anyOutside = true
                    insidePieces.addAll(res.inside)
                    outsidePieces.addAll(res.outside)
                }

                when {
                    anyInside && !anyOutside -> {
                        // Entire shape sits inside lasso — keep it intact as a shape!
                        updated.add(el)
                        selected.add(el.id)
                    }
                    !anyInside -> {
                        // Completely outside lasso — keep untouched
                        updated.add(el)
                    }
                    else -> {
                        // Cut shape into separate outside & inside stroke pieces!
                        didSplit = true
                        outsidePieces.forEach { pts ->
                            updated.add(
                                el.copy(
                                    id = UUID.randomUUID().toString(),
                                    points = pts,
                                    shapeKind = null,
                                    shapeFilled = false,
                                    brushStyle = BrushStyle.PEN,
                                    groupId = null,
                                )
                            )
                        }
                        insidePieces.forEach { pts ->
                            val cut = el.copy(
                                id = UUID.randomUUID().toString(),
                                points = pts,
                                shapeKind = null,
                                shapeFilled = false,
                                brushStyle = BrushStyle.PEN,
                                groupId = null,
                            )
                            updated.add(cut)
                            selected.add(cut.id)
                        }
                    }
                }
                continue
            }

            // 3. Freehand stroke polyline
            val res = splitPolylineByPolygon(el.points, localPoly, closed = false)
            when {
                res.inside.isNotEmpty() && res.outside.isEmpty() -> {
                    updated.add(el)
                    selected.add(el.id)
                }
                res.inside.isEmpty() -> {
                    updated.add(el)
                }
                else -> {
                    didSplit = true
                    res.outside.forEach { pts ->
                        updated.add(
                            el.copy(
                                id = UUID.randomUUID().toString(),
                                points = pts,
                                groupId = null,
                            )
                        )
                    }
                    res.inside.forEach { pts ->
                        val cut = el.copy(
                            id = UUID.randomUUID().toString(),
                            points = pts,
                            groupId = null,
                        )
                        updated.add(cut)
                        selected.add(cut.id)
                    }
                }
            }
        }

        return LassoSplitResult(
            updatedElements = if (didSplit) updated else frame.elements,
            selectedIds = selected,
            didSplit = didSplit,
        )
    }

    private data class PolylineSplit(
        val inside: List<List<NormalizedPoint>>,
        val outside: List<List<NormalizedPoint>>,
    )

    private data class FilledSplit(
        val inside: List<StrokeElement>,
        val outside: List<StrokeElement>,
        val didSplit: Boolean,
    )

    /**
     * Pixel-level cutout for raster elements (`fillBitmapPath`).
     * Supports both full-canvas fills (`points.size < 2`) and already-cropped/moved cutouts
     * (`points.size >= 2`, storing `[left, top]` and `[right, bottom]` normalized bounds).
     */
    private fun splitBitmapElementByLasso(
        el: StrokeElement,
        localPoly: List<NormalizedPoint>,
        outputDir: File,
    ): FilledSplit? {
        val path = el.fillBitmapPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        val src = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        val w = src.width
        val h = src.height
        if (w < 2 || h < 2) {
            src.recycle()
            return null
        }

        val baseLeft: Float
        val baseTop: Float
        val baseRight: Float
        val baseBottom: Float
        if (el.points.size >= 2) {
            baseLeft = minOf(el.points.first().x, el.points.last().x)
            baseTop = minOf(el.points.first().y, el.points.last().y)
            baseRight = maxOf(el.points.first().x, el.points.last().x)
            baseBottom = maxOf(el.points.first().y, el.points.last().y)
        } else {
            baseLeft = 0f
            baseTop = 0f
            baseRight = 1f
            baseBottom = 1f
        }
        val baseW = (baseRight - baseLeft).coerceAtLeast(0.001f)
        val baseH = (baseBottom - baseTop).coerceAtLeast(0.001f)

        // Map layer-local polygon into bitmap normalized coordinates [0..1]
        val bmpNormPoly = localPoly.map { pt ->
            NormalizedPoint(
                x = (pt.x - baseLeft) / baseW,
                y = (pt.y - baseTop) / baseH,
            )
        }
        // Fast exact scanline even-odd rasterization matching bmpNormPoly (with 2x2 anti-aliasing).
        // Zero dependency on hardware Path/PorterDuff quirks, works identically everywhere.
        val total = w * h
        val srcPixels = IntArray(total)
        src.getPixels(srcPixels, 0, w, 0, 0, w, h)
        src.recycle()

        val maskAlpha = rasterizePolygonAlpha(w, h, bmpNormPoly)

        val inPixels = IntArray(total)
        val outPixels = IntArray(total)
        var inMinX = w; var inMinY = h; var inMaxX = -1; var inMaxY = -1
        var outMinX = w; var outMinY = h; var outMaxX = -1; var outMaxY = -1
        var insideOpaqueCount = 0
        var outsideOpaqueCount = 0

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                val i = rowOff + x
                val sp = srcPixels[i]
                val sa = sp ushr 24
                if (sa == 0) continue
                val rgb = sp and 0x00FFFFFF
                val ma = maskAlpha[i]
                if (ma > 0) {
                    val na = (sa * ma + 127) / 255
                    if (na > 0) inPixels[i] = (na shl 24) or rgb
                    if (na > 8) {
                        insideOpaqueCount++
                        if (x < inMinX) inMinX = x
                        if (x > inMaxX) inMaxX = x
                        if (y < inMinY) inMinY = y
                        if (y > inMaxY) inMaxY = y
                    }
                }
                val oma = 255 - ma
                if (oma > 0) {
                    val oa = (sa * oma + 127) / 255
                    if (oa > 0) outPixels[i] = (oa shl 24) or rgb
                    if (oa > 8) {
                        outsideOpaqueCount++
                        if (x < outMinX) outMinX = x
                        if (x > outMaxX) outMaxX = x
                        if (y < outMinY) outMinY = y
                        if (y > outMaxY) outMaxY = y
                    }
                }
            }
        }

        if (insideOpaqueCount == 0 || inMaxX < inMinX || inMaxY < inMinY) {
            return null // Lasso only touched transparent space
        }

        if (outsideOpaqueCount == 0 || outMaxX < outMinX || outMaxY < outMinY) {
            // Entire visible raster sits inside lasso — select whole element intact
            return FilledSplit(inside = listOf(el), outside = emptyList(), didSplit = false)
        }

        if (!outputDir.exists()) outputDir.mkdirs()
        val stamp = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"

        val inCropW = (inMaxX - inMinX + 1).coerceAtLeast(1)
        val inCropH = (inMaxY - inMinY + 1).coerceAtLeast(1)
        val croppedInside = Bitmap.createBitmap(inCropW, inCropH, Bitmap.Config.ARGB_8888)
        croppedInside.setPixels(inPixels, inMinY * w + inMinX, w, 0, 0, inCropW, inCropH)

        val outCropW = (outMaxX - outMinX + 1).coerceAtLeast(1)
        val outCropH = (outMaxY - outMinY + 1).coerceAtLeast(1)
        val croppedOutside = Bitmap.createBitmap(outCropW, outCropH, Bitmap.Config.ARGB_8888)
        croppedOutside.setPixels(outPixels, outMinY * w + outMinX, w, 0, 0, outCropW, outCropH)

        val inFile = File(outputDir, "lasso_in_$stamp.png")
        val outFile = File(outputDir, "lasso_out_$stamp.png")
        val savedIn = runCatching {
            FileOutputStream(inFile).use { croppedInside.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        val savedOut = runCatching {
            FileOutputStream(outFile).use { croppedOutside.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.isSuccess
        croppedInside.recycle()
        croppedOutside.recycle()

        if (!savedIn || !savedOut) {
            runCatching { inFile.delete() }
            runCatching { outFile.delete() }
            return null
        }

        val inLeftNorm = baseLeft + (inMinX.toFloat() / w) * baseW
        val inTopNorm = baseTop + (inMinY.toFloat() / h) * baseH
        val inRightNorm = baseLeft + ((inMaxX + 1).toFloat() / w) * baseW
        val inBottomNorm = baseTop + ((inMaxY + 1).toFloat() / h) * baseH

        val outLeftNorm = baseLeft + (outMinX.toFloat() / w) * baseW
        val outTopNorm = baseTop + (outMinY.toFloat() / h) * baseH
        val outRightNorm = baseLeft + ((outMaxX + 1).toFloat() / w) * baseW
        val outBottomNorm = baseTop + ((outMaxY + 1).toFloat() / h) * baseH

        val insideEl = el.copy(
            id = UUID.randomUUID().toString(),
            fillBitmapPath = inFile.absolutePath,
            points = listOf(NormalizedPoint(inLeftNorm, inTopNorm), NormalizedPoint(inRightNorm, inBottomNorm)),
            groupId = null,
        )
        val outsideEl = el.copy(
            id = UUID.randomUUID().toString(),
            fillBitmapPath = outFile.absolutePath,
            points = listOf(NormalizedPoint(outLeftNorm, outTopNorm), NormalizedPoint(outRightNorm, outBottomNorm)),
            groupId = null,
        )
        return FilledSplit(inside = listOf(insideEl), outside = listOf(outsideEl), didSplit = true)
    }

    /**
     * Exact scanline even-odd polygon alpha rasterizer (0..255) with 2x vertical sub-sampling.
     * Supports arbitrary concave or self-intersecting closed polygons and matches [bmpNormPoly]
     * pixel-for-pixel across all Android versions and JVM tests.
     */
    private fun rasterizePolygonAlpha(
        width: Int,
        height: Int,
        normPoly: List<NormalizedPoint>,
    ): IntArray {
        val alpha = IntArray(width * height)
        val n = normPoly.size
        if (n < 3) return alpha

        val px = FloatArray(n) { normPoly[it].x * width }
        val py = FloatArray(n) { normPoly[it].y * height }
        var polyMinY = Float.MAX_VALUE
        var polyMaxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            if (py[i] < polyMinY) polyMinY = py[i]
            if (py[i] > polyMaxY) polyMaxY = py[i]
        }
        val startY = polyMinY.toInt().coerceIn(0, height - 1)
        val endY = (polyMaxY.toInt() + 1).coerceIn(0, height - 1)
        val intersections = FloatArray(n + 2)
        val subRows = floatArrayOf(0.25f, 0.75f)

        for (y in startY..endY) {
            val rowOff = y * width
            for (syOff in subRows) {
                val sampleY = y + syOff
                var count = 0
                var j = n - 1
                for (i in 0 until n) {
                    val yi = py[i]
                    val yj = py[j]
                    if ((yi > sampleY) != (yj > sampleY)) {
                        val t = (sampleY - yi) / (yj - yi)
                        intersections[count++] = px[i] + t * (px[j] - px[i])
                    }
                    j = i
                }
                if (count < 2) continue
                // Insertion sort (tiny array)
                for (a in 1 until count) {
                    val v = intersections[a]
                    var b = a - 1
                    while (b >= 0 && intersections[b] > v) {
                        intersections[b + 1] = intersections[b]
                        b--
                    }
                    intersections[b + 1] = v
                }
                var k = 0
                while (k + 1 < count) {
                    val x0 = intersections[k]
                    val x1 = intersections[k + 1]
                    val xiStart = x0.toInt().coerceIn(0, width - 1)
                    val xiEnd = (x1.toInt() + 1).coerceIn(0, width - 1)
                    for (x in xiStart..xiEnd) {
                        val leftHit = if ((x + 0.25f) in x0..x1) 64 else 0
                        val rightHit = if ((x + 0.75f) in x0..x1) 64 else 0
                        val contrib = leftHit + rightHit
                        if (contrib > 0) {
                            val idx = rowOff + x
                            val next = alpha[idx] + contrib
                            alpha[idx] = if (next > 255) 255 else next
                        }
                    }
                    k += 2
                }
            }
        }
        return alpha
    }

    private fun splitPolylineByPolygon(
        points: List<NormalizedPoint>,
        polygon: List<NormalizedPoint>,
        closed: Boolean,
    ): PolylineSplit {
        if (points.size < 2 || polygon.size < 3) return PolylineSplit(emptyList(), emptyList())
        val segCount = if (closed) points.size else points.lastIndex
        data class Chunk(val inside: Boolean, val pts: MutableList<NormalizedPoint>)
        val chunks = mutableListOf<Chunk>()

        for (i in 0 until segCount) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            val ts = mutableListOf(0f, 1f)
            for (j in polygon.indices) {
                val c = polygon[j]
                val d = polygon[(j + 1) % polygon.size]
                segmentIntersectT(a, b, c, d)?.let { t ->
                    if (t > 0.0005f && t < 0.9995f) ts.add(t)
                }
            }
            ts.sort()
            val cleanTs = mutableListOf(ts.first())
            for (k in 1 until ts.size) {
                if (ts[k] - cleanTs.last() > 0.0005f) cleanTs.add(ts[k])
            }
            if (cleanTs.size < 2) continue

            for (k in 0 until cleanTs.lastIndex) {
                val t0 = cleanTs[k]
                val t1 = cleanTs[k + 1]
                val p0 = lerpPoint(a, b, t0)
                val p1 = lerpPoint(a, b, t1)
                val midX = (p0.x + p1.x) * 0.5f
                val midY = (p0.y + p1.y) * 0.5f
                val isInside = pointInPoly(midX, midY, polygon)

                val last = chunks.lastOrNull()
                if (last != null && last.inside == isInside) {
                    val tail = last.pts.last()
                    if (hypot(p1.x - tail.x, p1.y - tail.y) > 0.0002f) {
                        last.pts.add(p1)
                    }
                } else {
                    chunks.add(Chunk(isInside, mutableListOf(p0, p1)))
                }
            }
        }

        // For closed shapes, merge wrap-around chunk so the seam stays continuous
        if (closed && chunks.size >= 2 && chunks.first().inside == chunks.last().inside) {
            val first = chunks.removeAt(0)
            val last = chunks.last()
            val dropHead = if (hypot(first.pts.first().x - last.pts.last().x, first.pts.first().y - last.pts.last().y) < 0.001f) 1 else 0
            for (idx in dropHead until first.pts.size) {
                last.pts.add(first.pts[idx])
            }
        }

        val inside = chunks.filter { it.inside && it.pts.size >= 2 }.map { it.pts.toList() }
        val outside = chunks.filter { !it.inside && it.pts.size >= 2 }.map { it.pts.toList() }
        return PolylineSplit(inside, outside)
    }

    /**
     * Splits a filled polygon [subject] against [lasso] into separate airtight filled
     * inside/outside [StrokeElement]s. Handles:
     * - Entirely inside → select whole element intact
     * - Entirely outside → leave intact
     * - Crossing cut → split both halves cleanly using exact intersection bridging
     * - Lasso strictly inside shape → cut out the lasso hole with an even-odd bridge slit
     */
    private fun splitFilledPolygon(
        el: StrokeElement,
        subject: List<NormalizedPoint>,
        lasso: List<NormalizedPoint>,
    ): FilledSplit? {
        val subjPtsInside = subject.count { pointInPoly(it.x, it.y, lasso) }
        val lassoPtsInside = lasso.count { pointInPoly(it.x, it.y, subject) }
        var hasCrossing = false
        for (i in subject.indices) {
            val a = subject[i]
            val b = subject[(i + 1) % subject.size]
            for (j in lasso.indices) {
                val c = lasso[j]
                val d = lasso[(j + 1) % lasso.size]
                if (segmentIntersectT(a, b, c, d) != null) {
                    hasCrossing = true
                    break
                }
            }
            if (hasCrossing) break
        }

        // Completely inside lasso (no crossings, all vertices in lasso, no lasso outside-hole)
        if (!hasCrossing && subjPtsInside == subject.size && lassoPtsInside == 0) {
            return FilledSplit(inside = emptyList(), outside = emptyList(), didSplit = false).let {
                // Signal whole-element selection
                FilledSplit(inside = listOf(el), outside = emptyList(), didSplit = false)
            }
        }
        // Completely disjoint
        if (!hasCrossing && subjPtsInside == 0 && lassoPtsInside == 0) {
            return FilledSplit(inside = emptyList(), outside = listOf(el), didSplit = false)
        }
        // Lasso is wholly inside the filled shape (punch out interior cutout + keep outer frame via keyhole slit)
        if (!hasCrossing && subjPtsInside == 0 && lassoPtsInside == lasso.size) {
            val cutout = el.copy(
                id = UUID.randomUUID().toString(),
                points = lasso.toList(),
                shapeKind = null,
                shapeFilled = true,
                groupId = null,
            )
            // Find closest vertex pair between subject and lasso for an invisible even-odd fill bridge
            var bestS = 0
            var bestL = 0
            var bestD = Float.MAX_VALUE
            for (si in subject.indices) {
                for (li in lasso.indices) {
                    val d = hypot(subject[si].x - lasso[li].x, subject[si].y - lasso[li].y)
                    if (d < bestD) {
                        bestD = d
                        bestS = si
                        bestL = li
                    }
                }
            }
            val bridged = buildList {
                for (k in 0..subject.size) {
                    add(subject[(bestS + k) % subject.size])
                }
                for (k in 0..lasso.size) {
                    add(lasso[(bestL + lasso.size - (k % lasso.size)) % lasso.size])
                }
            }
            val remaining = el.copy(
                id = UUID.randomUUID().toString(),
                points = bridged,
                shapeKind = null,
                shapeFilled = true,
                groupId = null,
            )
            return FilledSplit(inside = listOf(cutout), outside = listOf(remaining), didSplit = true)
        }

        // Crossing cut: split subject polygon cleanly along the lasso boundary
        val insidePoly = clipPolygonSutherlandHodgman(subject, makeConvexLikeCcw(lasso))
        val splitBorder = splitPolylineByPolygon(subject, lasso, closed = true)
        if (splitBorder.inside.isEmpty() || splitBorder.outside.isEmpty()) {
            // Degenerate graze
            return if (subjPtsInside > 0) {
                FilledSplit(inside = listOf(el), outside = emptyList(), didSplit = false)
            } else {
                FilledSplit(inside = emptyList(), outside = listOf(el), didSplit = false)
            }
        }

        // Build clean inside & outside filled polygons by clipping each crossing arc back through the lasso seam inside subject
        val insideEls = if (isConvexPolygon(lasso) && insidePoly.size >= 3) {
            listOf(
                el.copy(
                    id = UUID.randomUUID().toString(),
                    points = insidePoly,
                    shapeKind = null,
                    shapeFilled = true,
                    groupId = null,
                )
            )
        } else {
            splitBorder.inside.mapNotNull { arc ->
                val poly = closeArcAlongLasso(arc, lasso, subject)
                if (poly.size < 3) null
                else el.copy(
                    id = UUID.randomUUID().toString(),
                    points = poly,
                    shapeKind = null,
                    shapeFilled = true,
                    groupId = null,
                )
            }
        }

        val outsideEls = splitBorder.outside.mapNotNull { arc ->
            val poly = closeArcAlongLasso(arc, lasso, subject)
            if (poly.size < 3) null
            else el.copy(
                id = UUID.randomUUID().toString(),
                points = poly,
                shapeKind = null,
                shapeFilled = true,
                groupId = null,
            )
        }

        if (insideEls.isEmpty() || outsideEls.isEmpty()) {
            return FilledSplit(inside = listOf(el), outside = emptyList(), didSplit = false)
        }
        return FilledSplit(inside = insideEls, outside = outsideEls, didSplit = true)
    }

    /**
     * Closes an open subject boundary [arc] (whose endpoints sit near the [lasso] border)
     * by following the [lasso] perimeter walk that cuts **inside** the original [subject]
     * polygon, so both inside and outside pieces share an exact airtight cut seam.
     */
    private fun closeArcAlongLasso(
        arc: List<NormalizedPoint>,
        lasso: List<NormalizedPoint>,
        subject: List<NormalizedPoint>,
    ): List<NormalizedPoint> {
        if (arc.size < 2 || lasso.size < 3) return arc
        val start = arc.first()
        val end = arc.last()
        val iEnd = nearestPolygonVertex(end, lasso)
        val iStart = nearestPolygonVertex(start, lasso)
        val n = lasso.size

        // Build both forward and backward walks along lasso from iEnd -> iStart
        val forward = mutableListOf<NormalizedPoint>()
        var idx = iEnd
        var guard = 0
        while (idx != iStart && guard <= n) {
            forward.add(lasso[idx])
            idx = (idx + 1) % n
            guard++
        }
        val backward = mutableListOf<NormalizedPoint>()
        idx = iEnd
        guard = 0
        while (idx != iStart && guard <= n) {
            backward.add(lasso[idx])
            idx = (idx - 1 + n) % n
            guard++
        }

        val fwdInsideRatio = if (forward.isEmpty()) 0f else forward.count { pointInPoly(it.x, it.y, subject) }.toFloat() / forward.size
        val bwdInsideRatio = if (backward.isEmpty()) 0f else backward.count { pointInPoly(it.x, it.y, subject) }.toFloat() / backward.size
        val chosen = when {
            fwdInsideRatio > bwdInsideRatio + 0.01f -> forward
            bwdInsideRatio > fwdInsideRatio + 0.01f -> backward
            forward.size <= backward.size -> forward
            else -> backward
        }

        val out = ArrayList<NormalizedPoint>(arc.size + chosen.size)
        out.addAll(arc)
        out.addAll(chosen)
        return out
    }

    private fun nearestPolygonVertex(pt: NormalizedPoint, poly: List<NormalizedPoint>): Int {
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        for (i in poly.indices) {
            val d = hypot(pt.x - poly[i].x, pt.y - poly[i].y)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun isConvexPolygon(poly: List<NormalizedPoint>): Boolean {
        if (poly.size < 3) return false
        var sign = 0
        val n = poly.size
        for (i in 0 until n) {
            val a = poly[i]
            val b = poly[(i + 1) % n]
            val c = poly[(i + 2) % n]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (abs(cross) > 1e-6f) {
                val curSign = if (cross > 0f) 1 else -1
                if (sign == 0) sign = curSign
                else if (curSign != sign) return false
            }
        }
        return sign != 0
    }

    private fun makeConvexLikeCcw(poly: List<NormalizedPoint>): List<NormalizedPoint> {
        var area2 = 0f
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            area2 += a.x * b.y - b.x * a.y
        }
        return if (area2 < 0f) poly.reversed() else poly
    }

    private fun clipPolygonSutherlandHodgman(
        subject: List<NormalizedPoint>,
        clipCcw: List<NormalizedPoint>,
    ): List<NormalizedPoint> {
        var output = subject
        for (i in clipCcw.indices) {
            if (output.isEmpty()) return emptyList()
            val c1 = clipCcw[i]
            val c2 = clipCcw[(i + 1) % clipCcw.size]
            val input = output
            output = mutableListOf()
            var s = input.last()
            for (e in input) {
                val eIn = isLeftOfEdge(c1, c2, e)
                val sIn = isLeftOfEdge(c1, c2, s)
                if (eIn) {
                    if (!sIn) lineIntersectionInfinite(s, e, c1, c2)?.let { output.add(it) }
                    output.add(e)
                } else if (sIn) {
                    lineIntersectionInfinite(s, e, c1, c2)?.let { output.add(it) }
                }
                s = e
            }
        }
        return output
    }

    private fun isLeftOfEdge(a: NormalizedPoint, b: NormalizedPoint, p: NormalizedPoint): Boolean =
        (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x) >= -1e-6f

    private fun lineIntersectionInfinite(
        s: NormalizedPoint,
        e: NormalizedPoint,
        c1: NormalizedPoint,
        c2: NormalizedPoint,
    ): NormalizedPoint? {
        val dx1 = e.x - s.x
        val dy1 = e.y - s.y
        val dx2 = c2.x - c1.x
        val dy2 = c2.y - c1.y
        val denom = dx1 * dy2 - dy1 * dx2
        if (abs(denom) < 1e-7f) return null
        val t = ((c1.x - s.x) * dy2 - (c1.y - s.y) * dx2) / denom
        return lerpPoint(s, e, t.coerceIn(0f, 1f))
    }

    private fun sampleShapeContour(
        kind: ShapeKind,
        start: NormalizedPoint,
        end: NormalizedPoint,
        strokeWidthNorm: Float,
    ): List<NormalizedPoint> = sampleShapePolylines(kind, start, end, strokeWidthNorm).firstOrNull().orEmpty()

    private fun sampleShapePolylines(
        kind: ShapeKind,
        start: NormalizedPoint,
        end: NormalizedPoint,
        strokeWidthNorm: Float,
    ): List<List<NormalizedPoint>> {
        val left = minOf(start.x, end.x)
        val right = maxOf(start.x, end.x)
        val top = minOf(start.y, end.y)
        val bottom = maxOf(start.y, end.y)
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        val rx = (right - left) * 0.5f
        val ry = (bottom - top) * 0.5f

        return when (kind) {
            ShapeKind.LINE -> listOf(listOf(start, end))
            ShapeKind.RECT -> listOf(
                buildList {
                    val steps = 8
                    for (i in 0 until steps) add(NormalizedPoint(left + (right - left) * i / steps, top))
                    for (i in 0 until steps) add(NormalizedPoint(right, top + (bottom - top) * i / steps))
                    for (i in 0 until steps) add(NormalizedPoint(right - (right - left) * i / steps, bottom))
                    for (i in 0 until steps) add(NormalizedPoint(left, bottom - (bottom - top) * i / steps))
                }
            )
            ShapeKind.OVAL -> listOf(
                List(48) { i ->
                    val a = 2.0 * PI * i / 48.0
                    NormalizedPoint(
                        x = cx + (rx * cos(a)).toFloat(),
                        y = cy + (ry * sin(a)).toFloat(),
                    )
                }
            )
            ShapeKind.TRIANGLE -> listOf(
                listOf(
                    NormalizedPoint(cx, top),
                    NormalizedPoint(right, bottom),
                    NormalizedPoint(left, bottom),
                )
            )
            ShapeKind.STAR -> listOf(
                List(10) { i ->
                    val outerR = min(right - left, bottom - top) * 0.5f
                    val innerR = outerR * 0.44f
                    val r = if (i % 2 == 0) outerR else innerR
                    val angle = Math.toRadians(i * 36.0 - 90.0)
                    NormalizedPoint(
                        x = cx + (r * cos(angle)).toFloat(),
                        y = cy + (r * sin(angle)).toFloat(),
                    )
                }
            )
            ShapeKind.ARROW -> {
                val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
                val headLen = (strokeWidthNorm * 3.8f).coerceAtLeast(0.032f)
                val a1 = angle + Math.toRadians(150.0)
                val a2 = angle - Math.toRadians(150.0)
                listOf(
                    listOf(start, end),
                    listOf(end, NormalizedPoint(end.x + (headLen * cos(a1)).toFloat(), end.y + (headLen * sin(a1)).toFloat())),
                    listOf(end, NormalizedPoint(end.x + (headLen * cos(a2)).toFloat(), end.y + (headLen * sin(a2)).toFloat())),
                )
            }
        }
    }

    private fun lerpPoint(a: NormalizedPoint, b: NormalizedPoint, t: Float): NormalizedPoint =
        NormalizedPoint(
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t,
            pressure = a.pressure + (b.pressure - a.pressure) * t,
        )

    private fun segmentIntersectT(
        a: NormalizedPoint,
        b: NormalizedPoint,
        c: NormalizedPoint,
        d: NormalizedPoint,
    ): Float? {
        val rx = b.x - a.x
        val ry = b.y - a.y
        val sx = d.x - c.x
        val sy = d.y - c.y
        val denom = rx * sy - ry * sx
        if (abs(denom) < 1e-7f) return null
        val qpx = c.x - a.x
        val qpy = c.y - a.y
        val t = (qpx * sy - qpy * sx) / denom
        val u = (qpx * ry - qpy * rx) / denom
        return if (t in 0.0f..1.0f && u in 0.0f..1.0f) t else null
    }

    private fun pointInPoly(x: Float, y: Float, poly: List<NormalizedPoint>): Boolean {
        if (poly.size < 3) return false
        var inside = false
        var j = poly.lastIndex
        for (i in poly.indices) {
            val xi = poly[i].x
            val yi = poly[i].y
            val xj = poly[j].x
            val yj = poly[j].y
            val denom = (yj - yi).let { if (abs(it) < 1e-6f) 1e-6f else it }
            val intersects = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / denom + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}
