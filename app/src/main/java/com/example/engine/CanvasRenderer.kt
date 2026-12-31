package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import com.example.data.model.BrushStyle
import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameData
import com.example.data.model.GradientStop
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerRigConfig
import com.example.data.model.LayerTransform
import com.example.data.model.LetterboxPreset
import com.example.data.model.ModelSheetPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.OnionSkinConfig
import com.example.data.model.ProjectData
import com.example.data.model.SafeZoneMode
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.data.model.ShapeKind
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.data.model.SymmetryMode
import com.example.data.model.TextStylePreset
import java.io.File
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

object CanvasRenderer {

    private val bitmapCacheLock = Any()
    private val bitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            return size > 24
        }
    }

    private val layerFxCacheLock = Any()
    private val layerFxCache = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            return size > 8
        }
    }

    fun clearImageCache() {
        synchronized(bitmapCacheLock) { bitmapCache.clear() }
        synchronized(layerFxCacheLock) { layerFxCache.clear() }
    }

    internal fun clearLayerFxCache() {
        synchronized(layerFxCacheLock) { layerFxCache.clear() }
    }

    internal fun layerFxCacheSize(): Int = synchronized(layerFxCacheLock) { layerFxCache.size }

    private fun computeFrameElementsKey(
        layerId: String,
        frameIndex: Int,
        bmpW: Int,
        bmpH: Int,
        elements: List<StrokeElement>,
    ): String {
        var h = 1125899906842597L
        for (el in elements) {
            h = h * 31L + el.id.hashCode()
            h = h * 31L + el.points.size
            h = h * 31L + el.colorArgb
            h = h * 31L + java.lang.Float.floatToIntBits(el.strokeWidthNorm)
            h = h * 31L + java.lang.Float.floatToIntBits(el.opacity)
            h = h * 31L + el.brushStyle.ordinal
            h = h * 31L + if (el.isEraser) 1 else 0
            h = h * 31L + if (el.isHidden) 1 else 0
            h = h * 31L + java.lang.Float.floatToIntBits(el.blurStrength)
            el.points.firstOrNull()?.let {
                h = h * 31L + java.lang.Float.floatToIntBits(it.x)
                h = h * 31L + java.lang.Float.floatToIntBits(it.y)
            }
            if (el.points.size > 2) {
                val mid = el.points[el.points.size / 2]
                h = h * 31L + java.lang.Float.floatToIntBits(mid.x)
                h = h * 31L + java.lang.Float.floatToIntBits(mid.y)
            }
            el.points.lastOrNull()?.let {
                h = h * 31L + java.lang.Float.floatToIntBits(it.x)
                h = h * 31L + java.lang.Float.floatToIntBits(it.y)
            }
            el.fillColorArgb?.let { h = h * 31L + it }
            el.textContent?.let { h = h * 31L + it.hashCode() }
            el.shapeKind?.let { h = h * 31L + it.ordinal }
            el.fillBitmapPath?.let { h = h * 31L + it.hashCode() }
        }
        return "$layerId|$frameIndex|${bmpW}x${bmpH}|${elements.size}|$h"
    }

    private fun loadBitmapCached(path: String): Bitmap? {
        synchronized(bitmapCacheLock) {
            bitmapCache[path]?.let { if (!it.isRecycled) return it }
        }
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxDim = 1280
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, decodeOpts)?.also { bmp ->
                synchronized(bitmapCacheLock) {
                    bitmapCache[path] = bmp
                }
            }
        }.getOrNull()
    }

    private val maxCachedPaths = 256
    private val smoothPathCache = object : LinkedHashMap<String, Path>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Path>?): Boolean =
            size > maxCachedPaths
    }

    private fun getCachedPath(
        el: StrokeElement,
        width: Float,
        height: Float,
        closed: Boolean,
        filled: Boolean,
    ): Path {
        val pts = el.points
        val f = pts.firstOrNull()
        val l = pts.lastOrNull()
        // The cache key MUST cover the whole geometry: keying on the id, the point count
        // and the first/last point only meant that an in-place edit of an interior point
        // (EDIT_PATH_POINTS) kept serving the stale Path for the rest of the session.
        val geometryDigest = pts.fold(1469598103934665603L) { acc, p ->
            var h = acc
            h = (h xor (p.x.toRawBits().toLong() * 31L)) * 1099511628211L
            h = (h xor (p.y.toRawBits().toLong() * 17L)) * 1099511628211L
            h = (h xor (p.outHandleX?.toRawBits()?.toLong() ?: 0L) * 13L) * 1099511628211L
            h = (h xor (p.outHandleY?.toRawBits()?.toLong() ?: 0L) * 11L) * 1099511628211L
            h
        }
        val key = "${el.id}|$geometryDigest|${pts.size}|${closed}|${filled}|${width.toInt()}x${height.toInt()}|${((f?.x ?: 0f) * 1000).toInt()},${((f?.y ?: 0f) * 1000).toInt()}|${((l?.x ?: 0f) * 1000).toInt()},${((l?.y ?: 0f) * 1000).toInt()}"
        synchronized(smoothPathCache) {
            smoothPathCache[key]?.let { return it }
        }
        val built = if (filled) {
            BrushStampRenderer.buildFilledPath(pts, width, height)
        } else {
            BrushStampRenderer.buildSmoothPath(pts, width, height, closed)
        }
        synchronized(smoothPathCache) {
            smoothPathCache[key] = built
        }
        return built
    }

    fun expandWithSymmetry(element: StrokeElement, symmetry: SymmetryMode): List<StrokeElement> {
        if (symmetry == SymmetryMode.OFF || element.fillColorArgb != null || element.fillBitmapPath != null || element.textContent != null) {
            return listOf(element)
        }
        val out = mutableListOf(element)
        fun mirrorPts(mx: Boolean, my: Boolean): StrokeElement {
            val mirrored = element.points.map { p ->
                p.mapCoordinates { px, py ->
                    (if (mx) 1f - px else px) to (if (my) 1f - py else py)
                }
            }
            return element.copy(id = UUID.randomUUID().toString(), points = mirrored)
        }
        when (symmetry) {
            SymmetryMode.OFF -> {}
            SymmetryMode.HORIZONTAL -> out.add(mirrorPts(mx = true, my = false))
            SymmetryMode.VERTICAL -> out.add(mirrorPts(mx = false, my = true))
            SymmetryMode.QUAD -> {
                out.add(mirrorPts(mx = true, my = false))
                out.add(mirrorPts(mx = false, my = true))
                out.add(mirrorPts(mx = true, my = true))
            }
        }
        return out
    }

    data class TextBoundsMetrics(
        val halfWidthNorm: Float,
        val topOffsetNorm: Float,
        val bottomOffsetNorm: Float,
    )

    fun computeTextMetricsNorm(el: StrokeElement): TextBoundsMetrics? {
        val raw = el.textContent ?: return null
        val display = if (el.textStyle == TextStylePreset.UPPER_CAPS) raw.uppercase() else raw
        val lines = display.split('\n')
        val maxChars = (lines.maxOfOrNull { it.length } ?: 1).coerceAtLeast(1)
        val capsSpacing = if (el.textStyle == TextStylePreset.UPPER_CAPS) 0.08f else 0f
        val spacingExtra = (el.textLetterSpacing.coerceAtLeast(0f) + capsSpacing) * maxChars * 0.52f
        val hasBox = el.textStyle == TextStylePreset.BOXED ||
            el.textStyle == TextStylePreset.PILL_TAG ||
            el.textStyle == TextStylePreset.SHADOW_BOX ||
            el.textStyle == TextStylePreset.HIGHLIGHT
        val stylePadX = if (hasBox) el.textSizeNorm * 0.50f else 0f
        val stylePadY = if (hasBox) el.textSizeNorm * 0.28f else 0f
        val halfW = (maxChars * el.textSizeNorm * 0.34f + spacingExtra * el.textSizeNorm + stylePadX)
            .coerceIn(0.08f, 0.48f)
        val lineHeight = el.textSizeNorm * 1.18f
        val totalSpan = (lines.size - 1) * lineHeight
        val topOff = totalSpan * 0.5f + el.textSizeNorm * 0.85f + stylePadY
        val bottomOff = totalSpan * 0.5f + el.textSizeNorm * 0.30f + stylePadY
        return TextBoundsMetrics(halfW, topOff, bottomOff)
    }

    const val ROTATE_HANDLE_OFFSET_NORM = 0.06f

    fun computeSelectionBounds(frame: FrameData, selectedIds: Set<String>): RectF? {
        if (selectedIds.isEmpty()) return null
        var union: RectF? = null
        for (el in frame.elements) {
            if (el.isHidden) continue
            if (el.id in selectedIds) {
                val b = computeElementBounds(el) ?: continue
                union = if (union == null) RectF(b) else union.also { it.union(b) }
            }
        }
        return union
    }

    /**
     * Computes the combined selection bounding box in **canvas normalized space** across
     * ALL visible, unlocked layers matching [selectedIds] (applying each layer's resolved
     * hierarchy transform so multi-layer characters and flipped/scaled rigs align exactly).
     */
    fun computeProjectSelectionBounds(
        project: ProjectData,
        frameIndex: Int,
        selectedIds: Set<String>,
        soloLayerIndex: Int? = null,
    ): RectF? {
        if (selectedIds.isEmpty()) return null
        val validSolo = soloLayerIndex?.takeIf { it in project.layers.indices }
        var union: RectF? = null
        project.layers.forEachIndexed { idx, layer ->
            if (!layer.isVisible || layer.isLocked) return@forEachIndexed
            if (!layer.isFrameInTrimRange(frameIndex, project.frameCount)) return@forEachIndexed
            if (validSolo != null && idx != validSolo) return@forEachIndexed
            val frame = layer.frames.getOrNull(frameIndex) ?: return@forEachIndexed
            val t = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIndex)
            val rad = Math.toRadians(t.rotationDeg.toDouble())
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            val sx = t.scale * t.scaleX
            val sy = t.scale * t.scaleY
            for (el in frame.elements) {
                if (el.isHidden || el.id !in selectedIds) continue
                val b = computeElementBounds(el) ?: continue
                val corners = arrayOf(
                    b.left to b.top, b.right to b.top,
                    b.right to b.bottom, b.left to b.bottom,
                )
                for ((cx, cy) in corners) {
                    val lx = (cx - 0.5f) * sx
                    val ly = (cy - 0.5f) * sy
                    val wx = 0.5f + t.offsetX + (lx * cosR - ly * sinR)
                    val wy = 0.5f + t.offsetY + (lx * sinR + ly * cosR)
                    if (union == null) {
                        union = RectF(wx, wy, wx, wy)
                    } else {
                        union!!.union(wx, wy)
                    }
                }
            }
        }
        return union
    }

    fun rotationHandleNorm(bounds: RectF): Pair<Float, Float> {
        val cx = bounds.centerX().coerceIn(0.04f, 0.96f)
        val cy = (bounds.top - ROTATE_HANDLE_OFFSET_NORM).coerceAtLeast(0.035f)
        return cx to cy
    }

    fun computeElementBounds(el: StrokeElement): RectF? {
        if (el.isEraser) return null
        if (el.fillBitmapPath != null) {
            if (el.points.size < 2) return null
            val minX = minOf(el.points.first().x, el.points.last().x)
            val maxX = maxOf(el.points.first().x, el.points.last().x)
            val minY = minOf(el.points.first().y, el.points.last().y)
            val maxY = maxOf(el.points.first().y, el.points.last().y)
            return RectF(minX, minY, maxX, maxY)
        }
        if (el.points.isEmpty()) return null
        if (el.fillColorArgb != null && el.points.size < 2) return null
        if (el.textContent != null) {
            val p = el.points.first()
            val m = computeTextMetricsNorm(el) ?: return null
            val rawLeft = p.x - m.halfWidthNorm
            val rawRight = p.x + m.halfWidthNorm
            val rawTop = p.y - m.topOffsetNorm
            val rawBottom = p.y + m.bottomOffsetNorm
            if (el.textRotationDeg == 0f) {
                return RectF(rawLeft, rawTop, rawRight, rawBottom)
            }
            val rad = Math.toRadians(el.textRotationDeg.toDouble())
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            val corners = arrayOf(
                rawLeft to rawTop,
                rawRight to rawTop,
                rawRight to rawBottom,
                rawLeft to rawBottom,
            )
            var minX = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for ((cx, cy) in corners) {
                val dx = cx - p.x
                val dy = cy - p.y
                val rx = p.x + dx * cosR - dy * sinR
                val ry = p.y + dx * sinR + dy * cosR
                if (rx < minX) minX = rx
                if (rx > maxX) maxX = rx
                if (ry < minY) minY = ry
                if (ry > maxY) maxY = ry
            }
            return RectF(minX, minY, maxX, maxY)
        }
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in el.points) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        val pad = (el.strokeWidthNorm * 1.3f).coerceAtLeast(0.025f)
        return RectF(minX - pad, minY - pad, maxX + pad, maxY + pad)
    }

    private fun frameLocalPoint(frame: FrameData, normX: Float, normY: Float): Pair<Float, Float> {
        val t = frame.transform
        val dx = normX - (0.5f + t.offsetX)
        val dy = normY - (0.5f + t.offsetY)
        val rad = -Math.toRadians(t.rotationDeg.toDouble())
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat() / t.scale.coerceAtLeast(0.1f) + 0.5f
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat() / t.scale.coerceAtLeast(0.1f) + 0.5f
        return rx to ry
    }

    private fun hitTestTextElement(el: StrokeElement, rx: Float, ry: Float, extra: Float = 0.035f): Boolean {
        if (el.textContent == null || el.points.isEmpty()) return false
        val m = computeTextMetricsNorm(el) ?: return false
        val p = el.points.first()
        val dx = rx - p.x
        val dy = ry - p.y
        val rad = -Math.toRadians(el.textRotationDeg.toDouble())
        val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()
        return lx >= -m.halfWidthNorm - extra &&
            lx <= m.halfWidthNorm + extra &&
            ly >= -m.topOffsetNorm - extra &&
            ly <= m.bottomOffsetNorm + extra
    }

    fun findTextElementAt(frame: FrameData, normX: Float, normY: Float, extra: Float = 0.04f): StrokeElement? {
        val (rx, ry) = frameLocalPoint(frame, normX, normY)
        for (el in frame.elements.asReversed()) {
            if (el.isHidden) continue
            if (el.textContent != null && hitTestTextElement(el, rx, ry, extra)) {
                return el
            }
        }
        return null
    }

    fun findElementAt(
        frame: FrameData,
        normX: Float,
        normY: Float,
        overrideTransform: LayerTransform? = null,
    ): StrokeElement? {
        val (rx, ry) = if (overrideTransform != null) {
            val local = LassoEngine.transformPointToLayerLocal(NormalizedPoint(normX, normY), overrideTransform)
            local.x to local.y
        } else {
            frameLocalPoint(frame, normX, normY)
        }

        for (el in frame.elements.asReversed()) {
            if (el.isHidden || el.isEraser || el.fillColorArgb != null) continue
            if (el.fillBitmapPath != null) {
                if (el.points.size >= 2) {
                    val b = computeElementBounds(el) ?: continue
                    if (rx in b.left..b.right && ry in b.top..b.bottom) return el
                }
                continue
            }
            if (el.textContent != null) {
                if (hitTestTextElement(el, rx, ry, extra = 0.035f)) return el
                continue
            }
            val b = computeElementBounds(el) ?: continue
            val extra = 0.03f
            if (rx >= b.left - extra && rx <= b.right + extra && ry >= b.top - extra && ry <= b.bottom + extra) {
                if (el.shapeKind != null) return el
                if (el.shapeFilled && el.points.size >= 3 && pointInPolygon(rx, ry, el.points)) return el
                if (el.points.any { hypot(it.x - rx, it.y - ry) <= (el.strokeWidthNorm + 0.055f) }) return el
            }
        }
        return null
    }

    fun renderProjectFrameToBitmap(
        project: ProjectData,
        frameIndex: Int,
        width: Int,
        height: Int,
        includeOnionSkin: Boolean = false,
        includeGrid: Boolean = false,
        activeLayerIndex: Int = 0,
        applyCamera: Boolean = true,
    ): Bitmap {
        val safeW = width.coerceAtLeast(16)
        val safeH = height.coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawProjectFrame(
            canvas = canvas,
            project = project,
            frameIndex = frameIndex,
            width = safeW.toFloat(),
            height = safeH.toFloat(),
            includeOnionSkin = includeOnionSkin,
            includeGrid = includeGrid,
            activeLayerIndex = activeLayerIndex,
            applyCamera = applyCamera,
        )
        return bitmap
    }

    fun pointInPolygon(x: Float, y: Float, polygon: List<NormalizedPoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val denom = (yj - yi).let { if (kotlin.math.abs(it) < 1e-6f) 1e-6f else it }
            val intersects = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / denom + xi)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    fun findElementsInPolygon(frame: FrameData, polygon: List<NormalizedPoint>): Set<String> {
        if (polygon.size < 3) return emptySet()
        val t = frame.transform
        val rad = -Math.toRadians(t.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val scale = t.scale.coerceAtLeast(0.1f)

        val localPoly = polygon.map { pt ->
            val dx = pt.x - (0.5f + t.offsetX)
            val dy = pt.y - (0.5f + t.offsetY)
            NormalizedPoint(
                x = (dx * cosR - dy * sinR) / scale + 0.5f,
                y = (dx * sinR + dy * cosR) / scale + 0.5f,
            )
        }

        val hits = linkedSetOf<String>()
        for (el in frame.elements) {
            if (el.isHidden || el.isEraser || el.fillBitmapPath != null || el.points.isEmpty()) continue
            if (el.fillColorArgb != null && el.points.size < 2) continue
            val cx = el.points.sumOf { it.x.toDouble() }.toFloat() / el.points.size
            val cy = el.points.sumOf { it.y.toDouble() }.toFloat() / el.points.size
            val hitVertexOrCenter = pointInPolygon(cx, cy, localPoly) ||
                el.points.any { pointInPolygon(it.x, it.y, localPoly) }
            val hitShapeInterior = if (!hitVertexOrCenter && el.shapeKind != null && el.points.size >= 2) {
                val p0 = el.points.first()
                val p1 = el.points.last()
                val minX = minOf(p0.x, p1.x)
                val maxX = maxOf(p0.x, p1.x)
                val minY = minOf(p0.y, p1.y)
                val maxY = maxOf(p0.y, p1.y)
                val samplePts = listOf(
                    minX to minY, maxX to minY, minX to maxY, maxX to maxY,
                    (minX + maxX) * 0.5f to minY, (minX + maxX) * 0.5f to maxY,
                    minX to (minY + maxY) * 0.5f, maxX to (minY + maxY) * 0.5f,
                )
                samplePts.any { (sx, sy) -> pointInPolygon(sx, sy, localPoly) } ||
                    localPoly.any { lp -> lp.x in minX..maxX && lp.y in minY..maxY }
            } else false
            val hitSegmentMid = if (!hitVertexOrCenter && !hitShapeInterior && el.points.size >= 2) {
                var matched = false
                for (i in 0 until el.points.lastIndex) {
                    val a = el.points[i]
                    val b = el.points[i + 1]
                    if (pointInPolygon((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f, localPoly)) {
                        matched = true
                        break
                    }
                }
                matched
            } else false
            if (hitVertexOrCenter || hitShapeInterior || hitSegmentMid) {
                hits.add(el.id)
            }
        }
        return hits
    }

    fun drawProjectFrame(
        canvas: Canvas,
        project: ProjectData,
        frameIndex: Int,
        width: Float,
        height: Float,
        includeOnionSkin: Boolean,
        includeGrid: Boolean,
        activeLayerIndex: Int,
        activeStroke: StrokeElement? = null,
        showSymmetryGuides: Boolean = false,
        selectedElementId: String? = null,
        selectedElementIds: Set<String> = emptySet(),
        lassoPolygon: List<NormalizedPoint> = emptyList(),
        selectedLassoPolygon: List<NormalizedPoint> = emptyList(),
        lassoDashPhase: Float = 0f,
        soloLayerIndex: Int? = null,
        applyCamera: Boolean = false,
        showCameraViewfinder: Boolean = false,
        showGuides: Boolean = false,
        showMotionHeatmap: Boolean = false,
        showRigOverlay: Boolean = false,
        activeDrawingColorArgb: Long? = null,
        isDrawingNow: Boolean = false,
        showElementSelectionOverlay: Boolean = true,
    ) {
        canvas.drawColor(project.backgroundColorArgb.toInt())

        val hasCam = applyCamera && project.hasAnimatedCamera
        val cam = if (hasCam) project.evaluateCamera(frameIndex) else null

        if (includeGrid) {
            val gridSave = canvas.save()
            if (cam != null) applyParallaxCameraTransform(canvas, cam, 1f, width, height)
            drawGrid(canvas, width, height, project.backgroundColorArgb)
            canvas.restoreToCount(gridSave)
        }

        val safeActiveIdx = activeLayerIndex.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
        val validSoloIdx = soloLayerIndex?.takeIf { it in project.layers.indices }
        val drawOnionBehind = includeOnionSkin && project.onionSkin.enabled && !project.onionSkin.drawOnTop

        project.layers.forEachIndexed { idx, layer ->
            if (validSoloIdx != null) {
                // In View Drawings mode, always display the soloed layer even if hidden;
                // render all other visible layers as soft onion-skinned ghost silhouettes.
                if (idx != validSoloIdx && !layer.isVisible) return@forEachIndexed
            } else {
                if (!layer.isVisible) return@forEachIndexed
            }
            if (!layer.isFrameInTrimRange(frameIndex, project.frameCount)) return@forEachIndexed

            val isSoloGhost = validSoloIdx != null && idx != validSoloIdx
            val layerCamSave = canvas.save()
            if (cam != null) {
                applyParallaxCameraTransform(canvas, cam, layer.parallaxDepth, width, height)
            }

            // A negative activeLayerIndex means "onion skin every visible layer", which is
            // what the AI continuity reference needs: it must see how the background AND
            // the character moved between frames, not one layer in isolation.
            val onionAllLayers = activeLayerIndex < 0
            val isOnionTarget = if (validSoloIdx != null) idx == validSoloIdx
            else if (onionAllLayers) true
            else idx == safeActiveIdx
            if (drawOnionBehind && isOnionTarget) {
                drawOnionSkinsForLayer(canvas, layer, frameIndex, project.frameCount, width, height, project.onionSkin)
            }

            val liveStrokes = if (idx == safeActiveIdx && activeStroke != null) {
                expandWithSymmetry(activeStroke, project.symmetryMode)
            } else emptyList()

            val maskLayer = if (!isSoloGhost && layer.clipToLayerBelow && idx > 0) {
                project.layers.getOrNull(idx - 1)?.takeIf { it.isVisible }
            } else null

            val resolvedTransform = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIndex)

            val ghostTintArgb: Long? = when {
                !isSoloGhost || validSoloIdx == null -> null
                idx < validSoloIdx -> 0xFF3E95FF // layers behind tinted cool blue onion
                else -> 0xFFFFB800                 // layers in front tinted warm amber onion
            }
            val effectiveAlpha = if (isSoloGhost) (layer.opacity * 0.24f).coerceIn(0.08f, 0.28f) else layer.opacity

            val combinedSelectedIds = if (selectedElementId != null) selectedElementIds + selectedElementId else selectedElementIds
            drawLayerFrame(
                canvas = canvas,
                layer = layer,
                frameIndex = frameIndex,
                width = width,
                height = height,
                tintColorArgb = ghostTintArgb,
                alphaMultiplier = effectiveAlpha,
                activeStrokes = liveStrokes,
                selectedElementIds = if (showElementSelectionOverlay && !isSoloGhost && layer.isVisible && !layer.isLocked && selectedLassoPolygon.size < 3) {
                    combinedSelectedIds
                } else emptySet(),
                maskSourceLayer = maskLayer,
                overrideTransform = resolvedTransform,
                skeletons = project.skeletons,
            )

            if (includeOnionSkin && project.onionSkin.enabled && project.onionSkin.drawOnTop && isOnionTarget) {
                drawOnionSkinsForLayer(canvas, layer, frameIndex, project.frameCount, width, height, project.onionSkin)
            }

            canvas.restoreToCount(layerCamSave)
        }

        val overlaySave = canvas.save()
        if (cam != null) applyParallaxCameraTransform(canvas, cam, 1f, width, height)

        if (showSymmetryGuides && project.symmetryMode != SymmetryMode.OFF) {
            drawSymmetryGuides(canvas, width, height, project.symmetryMode)
        }

        if (lassoPolygon.size >= 2) {
            val lPath = LassoEngine.buildSmoothPath(lassoPolygon, width, height, closed = lassoPolygon.size >= 3)
            val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 0, 229, 163)
                style = Paint.Style.FILL
            }
            val haloP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 10, 14, 22)
                style = Paint.Style.STROKE
                strokeWidth = 5.5f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val dashP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#00E5A3")
                style = Paint.Style.STROKE
                strokeWidth = 3f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                pathEffect = DashPathEffect(floatArrayOf(14f, 10f), lassoDashPhase)
            }
            if (lassoPolygon.size >= 3) {
                canvas.drawPath(lPath, fillP)
            }
            canvas.drawPath(lPath, haloP)
            canvas.drawPath(lPath, dashP)

            // Faint closing preview chord between active tip and start anchor while drawing
            if (lassoPolygon.size >= 2) {
                val first = lassoPolygon.first()
                val last = lassoPolygon.last()
                val closeGuideP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(150, 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.8f
                    pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
                }
                canvas.drawLine(last.x * width, last.y * height, first.x * width, first.y * height, closeGuideP)
            }

            // Crisp start & live tip anchor dots
            val firstPt = lassoPolygon.first()
            val dotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 10, 14, 22)
                style = Paint.Style.FILL
            }
            val startFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val tipFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#00E5A3")
                style = Paint.Style.FILL
            }
            canvas.drawCircle(firstPt.x * width, firstPt.y * height, 7.5f, dotHalo)
            canvas.drawCircle(firstPt.x * width, firstPt.y * height, 5f, startFill)
            val tipPt = lassoPolygon.last()
            canvas.drawCircle(tipPt.x * width, tipPt.y * height, 6.5f, dotHalo)
            canvas.drawCircle(tipPt.x * width, tipPt.y * height, 4f, tipFill)
        } else if (showElementSelectionOverlay && selectedLassoPolygon.size >= 3) {
            val selPath = LassoEngine.buildSmoothPath(selectedLassoPolygon, width, height, closed = true)
            val tintP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(26, 0, 229, 163)
                style = Paint.Style.FILL
            }
            val haloP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(200, 12, 16, 26)
                style = Paint.Style.STROKE
                strokeWidth = 4.6f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val antsP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#00E5A3")
                style = Paint.Style.STROKE
                strokeWidth = 2.6f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                pathEffect = DashPathEffect(floatArrayOf(12f, 9f), lassoDashPhase)
            }
            canvas.drawPath(selPath, tintP)
            canvas.drawPath(selPath, haloP)
            canvas.drawPath(selPath, antsP)

            val combIds = if (selectedElementId != null) selectedElementIds + selectedElementId else selectedElementIds
            val combBounds = computeProjectSelectionBounds(project, frameIndex, combIds, soloLayerIndex)
            if (combBounds != null) {
                val rect = RectF(
                    combBounds.left * width,
                    combBounds.top * height,
                    combBounds.right * width,
                    combBounds.bottom * height,
                )
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(180, 255, 31, 113)
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
                }
                val knobFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
                val knobStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FF1F71")
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                }
                canvas.drawRoundRect(rect, 6f, 6f, boxPaint)
                for ((cx, cy) in arrayOf(rect.left to rect.top, rect.right to rect.top, rect.left to rect.bottom, rect.right to rect.bottom)) {
                    canvas.drawCircle(cx, cy, 7.5f, knobFill)
                    canvas.drawCircle(cx, cy, 7.5f, knobStroke)
                }
                val (rxN, ryN) = rotationHandleNorm(combBounds)
                val rx = rxN * width
                val ry = ryN * height
                canvas.drawLine(rect.centerX(), rect.top, rx, ry, knobStroke)
                canvas.drawCircle(rx, ry, 8.5f, Paint(knobFill).apply { color = Color.parseColor("#FF1F71") })
                canvas.drawCircle(rx, ry, 4f, knobFill)
            }
        }

        if (showMotionHeatmap) {
            drawMotionHeatmapOverlay(canvas, project, frameIndex, width, height)
        }

        if (showRigOverlay) {
            val activeLayer = project.layers.getOrNull(safeActiveIdx)
            if (activeLayer != null && activeLayer.rigConfig.enabled) {
                drawRigOverlay(canvas, activeLayer.rigConfig, width, height)
            }
            if (project.skeletons.isNotEmpty()) {
                val posedSkeletons = project.skeletons.map { SkeletonEngine.evaluateSkeletonAtFrame(it, frameIndex) }
                drawSkeletonOverlay(canvas, posedSkeletons, width, height)
            }
        }

        canvas.restoreToCount(overlaySave)

        // Draw CineCam framing viewfinder when editing camera keyframes
        if (showCameraViewfinder) {
            drawCameraViewfinder(canvas, width, height, project.evaluateCamera(frameIndex))
        }

        // Draw Ruler / Ellipse Compass / Perspective vanishing guides
        if (showGuides && project.guideConfig.mode != GuideMode.OFF) {
            if (project.guideConfig.mode == GuideMode.RULER) {
                drawRulerGuideBody(
                    canvas = canvas,
                    width = width,
                    height = height,
                    guide = project.guideConfig,
                    activeDrawingColorArgb = activeDrawingColorArgb ?: activeStroke?.colorArgb,
                    isDrawingNow = isDrawingNow || activeStroke != null,
                )
                // Re-draw live stroke on top of the ruler edge so its exact color, width & opacity stay fully visible!
                if (activeStroke != null && validSoloIdx == null) {
                    val activeLayer = project.layers.getOrNull(safeActiveIdx)
                    if (activeLayer != null && activeLayer.isVisible) {
                        val liveSave = canvas.save()
                        if (cam != null) applyParallaxCameraTransform(canvas, cam, activeLayer.parallaxDepth, width, height)
                        val liveStrokes = expandWithSymmetry(activeStroke, project.symmetryMode)
                        val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, safeActiveIdx, frameIndex)
                        val liveOnlyLayer = activeLayer.copy(
                            frames = listOf(FrameData()),
                            staticImagePath = null,
                            backgroundGradientTopArgb = null,
                            backgroundGradientBottomArgb = null,
                        )
                        drawLayerFrame(
                            canvas = canvas,
                            layer = liveOnlyLayer,
                            frameIndex = 0,
                            width = width,
                            height = height,
                            tintColorArgb = null,
                            alphaMultiplier = activeLayer.opacity,
                            activeStrokes = liveStrokes,
                            overrideTransform = resolvedT,
                        )
                        canvas.restoreToCount(liveSave)
                    }
                }
                drawRulerHandles(
                    canvas = canvas,
                    width = width,
                    height = height,
                    guide = project.guideConfig,
                    activeDrawingColorArgb = activeDrawingColorArgb ?: activeStroke?.colorArgb,
                    isDrawingNow = isDrawingNow || activeStroke != null,
                )
            } else {
                drawGuides(canvas, width, height, project.guideConfig)
            }
        }

        // Draw Character Model Sheet proportion guides inside editor
        if (showGuides && project.modelSheetPreset != ModelSheetPreset.OFF) {
            drawModelSheetGuides(canvas, width, height, project.modelSheetPreset)
        }

        // Apply Wave 8 screen-space finishing overlay (renders in preview & all exports!)
        if (project.screenOverlay.mode != ScreenOverlayMode.NONE) {
            drawScreenOverlay(canvas, width, height, frameIndex, project.screenOverlay)
        }

        // Apply Wave 9 cinema letterbox / pillarbox matte (renders in preview & all exports!)
        if (project.letterboxPreset != LetterboxPreset.OFF) {
            drawLetterboxBars(canvas, width, height, project.letterboxPreset)
        }

        // Draw Wave 9 editor-only safe-zone framing guides
        if (showGuides && project.safeZoneMode != SafeZoneMode.OFF) {
            drawSafeZoneGuides(canvas, width, height, project.safeZoneMode)
        }
    }

    private fun drawLetterboxBars(
        canvas: Canvas,
        width: Float,
        height: Float,
        preset: LetterboxPreset,
    ) {
        if (preset == LetterboxPreset.OFF || preset.targetRatio <= 0f || height <= 0f) return
        val currentRatio = width / height
        val barPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        if (preset.targetRatio > currentRatio + 0.02f) {
            // Top & bottom cinema bars
            val innerH = width / preset.targetRatio
            val barH = ((height - innerH) / 2f).coerceAtLeast(0f)
            canvas.drawRect(0f, 0f, width, barH, barPaint)
            canvas.drawRect(0f, height - barH, width, height, barPaint)
        } else if (preset.targetRatio < currentRatio - 0.02f) {
            // Left & right pillarbox bars
            val innerW = height * preset.targetRatio
            val barW = ((width - innerW) / 2f).coerceAtLeast(0f)
            canvas.drawRect(0f, 0f, barW, height, barPaint)
            canvas.drawRect(width - barW, 0f, width, height, barPaint)
        }
    }

    private fun drawSafeZoneGuides(
        canvas: Canvas,
        width: Float,
        height: Float,
        mode: SafeZoneMode,
    ) {
        if (mode == SafeZoneMode.OFF) return
        val dangerPaint = Paint().apply {
            color = Color.argb(68, 255, 31, 113)
            style = Paint.Style.FILL
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 209, 102)
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 255, 209, 102)
            textSize = (min(width, height) * 0.026f).coerceIn(13f, 22f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        when (mode) {
            SafeZoneMode.OFF -> Unit
            SafeZoneMode.TIKTOK_REELS -> {
                // Top caption bar, bottom caption + audio, right-side icon rail
                canvas.drawRect(0f, 0f, width, height * 0.11f, dangerPaint)
                canvas.drawRect(0f, height * 0.78f, width, height, dangerPaint)
                canvas.drawRect(width * 0.82f, height * 0.40f, width, height * 0.78f, dangerPaint)
                canvas.drawRect(width * 0.05f, height * 0.11f, width * 0.82f, height * 0.78f, linePaint)
                canvas.drawText("REELS SAFE", width * 0.07f, height * 0.145f, textPaint)
                canvas.drawText("UI", width * 0.87f, height * 0.60f, textPaint)
            }
            SafeZoneMode.YOUTUBE_SHORTS -> {
                canvas.drawRect(0f, 0f, width, height * 0.09f, dangerPaint)
                canvas.drawRect(0f, height * 0.74f, width, height, dangerPaint)
                canvas.drawRect(width * 0.84f, height * 0.44f, width, height * 0.74f, dangerPaint)
                canvas.drawRect(width * 0.05f, height * 0.09f, width * 0.84f, height * 0.74f, linePaint)
                canvas.drawText("SHORTS SAFE", width * 0.07f, height * 0.125f, textPaint)
            }
            SafeZoneMode.BROADCAST_TV -> {
                // Action safe (90%) and Title safe (80%)
                canvas.drawRect(width * 0.05f, height * 0.05f, width * 0.95f, height * 0.95f, linePaint)
                canvas.drawRect(width * 0.10f, height * 0.10f, width * 0.90f, height * 0.90f, linePaint)
                canvas.drawText("TITLE SAFE 80%", width * 0.12f, height * 0.135f, textPaint)
                canvas.drawText("ACTION 90%", width * 0.07f, height * 0.082f, textPaint)
            }
        }
    }

    private fun drawModelSheetGuides(canvas: Canvas, width: Float, height: Float, preset: ModelSheetPreset) {
        val heads = preset.headUnits
        if (heads <= 0f) return
        val topMargin = height * 0.08f
        val bottomMargin = height * 0.92f
        val figureH = bottomMargin - topMargin
        val headH = figureH / heads

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 0, 212, 255)
            strokeWidth = 1.6f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 255, 31, 113)
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 0, 212, 255)
            textSize = (min(width, height) * 0.025f).coerceIn(14f, 24f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        // Horizontal head unit lines
        val totalLines = heads.toInt() + 1
        for (i in 0..totalLines) {
            val y = (topMargin + i * headH).coerceAtMost(bottomMargin)
            canvas.drawLine(width * 0.06f, y, width * 0.94f, y, linePaint)
            val label = when {
                i == 0 -> "TOP"
                i == 1 -> "CHIN"
                y >= bottomMargin - 2f -> "GROUND"
                else -> "${i}H"
            }
            canvas.drawText(label, width * 0.07f, y - 4f, textPaint)
        }

        // Front / Side / 3-4 turnaround vertical axes
        listOf(0.25f, 0.5f, 0.75f).forEachIndexed { idx, fx ->
            canvas.drawLine(width * fx, topMargin, width * fx, bottomMargin, if (idx == 1) axisPaint else linePaint)
        }
    }

    private fun drawScreenOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        frameIndex: Int,
        config: ScreenOverlayConfig,
    ) {
        val alpha = (config.intensity.coerceIn(0.1f, 1f) * 255f).toInt()
        when (config.mode) {
            ScreenOverlayMode.NONE -> return
            ScreenOverlayMode.VIGNETTE -> {
                val r = maxOf(width, height) * 0.72f
                val shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    r,
                    intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb((alpha * 0.85f).toInt(), 8, 6, 16)),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
                canvas.drawRect(0f, 0f, width, height, p)
            }
            ScreenOverlayMode.FILM_GRAIN -> {
                val rng = kotlin.random.Random(frameIndex * 7919 + 37)
                val dots = (width * height / 650f).toInt().coerceIn(80, 420)
                val darkPaint = Paint().apply { color = Color.argb((alpha * 0.28f).toInt(), 10, 10, 12) }
                val lightPaint = Paint().apply { color = Color.argb((alpha * 0.20f).toInt(), 255, 250, 240) }
                val sz = (min(width, height) * 0.004f).coerceIn(1.5f, 4f)
                for (i in 0 until dots) {
                    val x = rng.nextFloat() * width
                    val y = rng.nextFloat() * height
                    canvas.drawRect(x, y, x + sz, y + sz, if (i % 2 == 0) darkPaint else lightPaint)
                }
            }
            ScreenOverlayMode.SCANLINES -> {
                if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return
                val p = Paint().apply {
                    color = Color.argb((alpha * 0.34f).toInt(), 0, 0, 0)
                    strokeWidth = (height / 240f).coerceIn(1.5f, 3.5f)
                }
                val step = (height / 72f).coerceIn(5f, 12f)
                var y = 0f
                var count = 0
                while (y < height && count < 400) {
                    canvas.drawLine(0f, y, width, y, p)
                    y += step
                    count++
                }
            }
            ScreenOverlayMode.HALFTONE -> {
                if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return
                val step = (min(width, height) / 26f).coerceIn(14f, 28f)
                val r = (step * 0.19f * config.intensity.coerceIn(0.3f, 1f)).coerceAtLeast(1.8f)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alpha * 0.26f).toInt(), 16, 12, 24)
                    style = Paint.Style.FILL
                }
                var y = step / 2f
                var row = 0
                var drawn = 0
                while (y < height && row < 200 && drawn < 5000) {
                    var x = if (row % 2 == 0) step / 2f else step
                    while (x < width && drawn < 5000) {
                        canvas.drawCircle(x, y, r, p)
                        x += step
                        drawn++
                    }
                    y += step
                    row++
                }
            }
            ScreenOverlayMode.PAPER_TEXTURE -> {
                val tint = Paint().apply {
                    color = Color.argb((alpha * 0.16f).toInt(), 218, 198, 162)
                }
                canvas.drawRect(0f, 0f, width, height, tint)
                val rng = kotlin.random.Random(9001)
                val fiberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alpha * 0.22f).toInt(), 145, 126, 98)
                    strokeWidth = 1.4f
                }
                val fibers = 70
                for (i in 0 until fibers) {
                    val x = rng.nextFloat() * width
                    val y = rng.nextFloat() * height
                    val dx = (rng.nextFloat() - 0.5f) * 26f
                    val dy = (rng.nextFloat() - 0.5f) * 14f
                    canvas.drawLine(x, y, x + dx, y + dy, fiberPaint)
                }
            }
        }
    }

    private fun applyParallaxCameraTransform(
        canvas: Canvas,
        cam: CameraKeyframe,
        parallaxDepth: Float,
        width: Float,
        height: Float,
    ) {
        val d = parallaxDepth.coerceIn(0.2f, 2.0f)
        val effZoom = (1f + (cam.zoom - 1f) * d).coerceIn(0.5f, 4f)
        val effCx = 0.5f + (cam.centerX - 0.5f) * d
        val effCy = 0.5f + (cam.centerY - 0.5f) * d
        val effRot = cam.rotationDeg * d
        canvas.translate(width / 2f, height / 2f)
        canvas.rotate(-effRot)
        canvas.scale(effZoom, effZoom)
        canvas.translate(-effCx * width, -effCy * height)
    }

    private fun drawMotionHeatmapOverlay(
        canvas: Canvas,
        project: ProjectData,
        frameIndex: Int,
        width: Float,
        height: Float,
    ) {
        val prevIdx = frameIndex - 1
        val hotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 0, 212, 255)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 0, 212, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 209, 102)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        var changedCount = 0
        for (layer in project.layers) {
            if (!layer.isVisible) continue
            val curr = layer.frames.getOrNull(frameIndex) ?: continue
            val prev = if (prevIdx >= 0) layer.frames.getOrNull(prevIdx) else null
            val prevIds = prev?.elements?.map { it.id }?.toSet().orEmpty()
            for (el in curr.elements) {
                if (el.isEraser || el.fillColorArgb != null || el.fillBitmapPath != null) continue
                if (prev == null || el.id !in prevIds) {
                    val b = computeElementBounds(el) ?: continue
                    val rect = RectF(b.left * width, b.top * height, b.right * width, b.bottom * height)
                    canvas.drawRoundRect(rect, 8f, 8f, hotPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                    changedCount++
                }
            }
        }
        if (changedCount == 0) {
            canvas.drawRect(3f, 3f, width - 3f, height - 3f, warnPaint)
        }
    }

    private fun drawRigOverlay(canvas: Canvas, rig: LayerRigConfig, width: Float, height: Float) {
        val px = rig.pivotX * width
        val py = rig.pivotY * height
        val jx = rig.jointX * width
        val jy = rig.jointY * height

        val bonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFD166")
            strokeWidth = 5f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val pivotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF1F71")
            style = Paint.Style.FILL
        }
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 3f
            style = Paint.Style.STROKE
        }
        val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00D4FF")
            style = Paint.Style.FILL
        }
        canvas.drawLine(px, py, jx, jy, bonePaint)
        canvas.drawCircle(px, py, 14f, pivotPaint)
        canvas.drawCircle(px, py, 14f, ringPaint)
        canvas.drawCircle(jx, jy, 10f, jointPaint)
        canvas.drawCircle(jx, jy, 10f, ringPaint)
    }

    fun rulerHandlesNorm(guide: GuideConfig, width: Float, height: Float): Pair<Pair<Float, Float>, Pair<Float, Float>> {
        val safeW = width.coerceAtLeast(1f)
        val safeH = height.coerceAtLeast(1f)
        val handleDistPx = min(safeW, safeH) * 0.34f
        val rad = Math.toRadians(guide.angleDeg.toDouble())
        val dx = (cos(rad) * handleDistPx).toFloat() / safeW
        val dy = (sin(rad) * handleDistPx).toFloat() / safeH
        return (guide.centerX - dx to guide.centerY - dy) to (guide.centerX + dx to guide.centerY + dy)
    }

    fun computeRulerAngleDeg(
        centerX: Float,
        centerY: Float,
        pointerX: Float,
        pointerY: Float,
        width: Float,
        height: Float,
    ): Float {
        val dxPx = (pointerX - centerX) * width.coerceAtLeast(1f)
        val dyPx = (pointerY - centerY) * height.coerceAtLeast(1f)
        if (hypot(dxPx, dyPx) < 1f) return 0f
        var deg = Math.toDegrees(atan2(dyPx.toDouble(), dxPx.toDouble())).toFloat()
        while (deg > 90f) deg -= 180f
        while (deg < -90f) deg += 180f
        return deg.coerceIn(-90f, 90f)
    }

    private fun drawRulerGuideBody(
        canvas: Canvas,
        width: Float,
        height: Float,
        guide: GuideConfig,
        activeDrawingColorArgb: Long?,
        isDrawingNow: Boolean,
    ) {
        val cx = guide.centerX * width
        val cy = guide.centerY * height
        val accent = Color.parseColor("#00D4FF")
        val brushColor = activeDrawingColorArgb?.toInt() ?: accent
        val bodyAlpha = if (isDrawingNow) 18 else 34
        val edgeAlpha = if (isDrawingNow) 110 else 210

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(guide.angleDeg)
        val span = maxOf(width, height) * 1.4f
        val bodyDepth = 32f

        // Place glass straight-edge body on the lower side (+y) so the top drawing edge (y=0) stays unobstructed
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(bodyAlpha, 0, 212, 255)
            style = Paint.Style.FILL
        }
        canvas.drawRect(-span, 2f, span, bodyDepth, bodyPaint)

        // Subtle contrasting halo + brush-color-tinted dashed snapping line behind the stroke
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (isDrawingNow) 60 else 110, 0, 0, 0)
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(-span, 0f, span, 0f, haloPaint)

        val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(edgeAlpha, Color.red(brushColor), Color.green(brushColor), Color.blue(brushColor))
            strokeWidth = if (isDrawingNow) 1.6f else 2.2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
        }
        canvas.drawLine(-span, 0f, span, 0f, edgePaint)

        val subtleEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (isDrawingNow) 52 else 115, 0, 212, 255)
            strokeWidth = 1.4f
        }
        canvas.drawLine(-span, bodyDepth, span, bodyDepth, subtleEdge)

        // Ruler tick marks along the lower body edge
        val rawTickStep = min(width, height) / 14f
        if (width.isFinite() && height.isFinite() && span.isFinite() && span > 0f && rawTickStep.isFinite()) {
            val tickStep = rawTickStep.coerceAtLeast(8f)
            var tx = -span
            var ti = 0
            while (tx <= span && ti < 256) {
                val tLen = if (ti % 2 == 0) 13f else 7f
                canvas.drawLine(tx, 2f, tx, 2f + tLen, subtleEdge)
                tx += tickStep
                ti++
            }
        }
        canvas.restore()
    }

    private fun drawRulerHandles(
        canvas: Canvas,
        width: Float,
        height: Float,
        guide: GuideConfig,
        activeDrawingColorArgb: Long?,
        isDrawingNow: Boolean,
    ) {
        val cx = guide.centerX * width
        val cy = guide.centerY * height
        val accent = Color.parseColor("#00D4FF")
        val pink = Color.parseColor("#FF1F71")
        val brushColor = activeDrawingColorArgb?.toInt() ?: pink
        val alphaScale = if (isDrawingNow) 0.28f else 1f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(guide.angleDeg)

        val handleDist = min(width, height) * 0.34f
        val handleBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((210 * alphaScale).toInt(), 19, 19, 26)
            style = Paint.Style.FILL
        }
        val handleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alphaScale).toInt(), Color.red(accent), Color.green(accent), Color.blue(accent))
            strokeWidth = 2.6f
            style = Paint.Style.STROKE
        }
        val handleArc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alphaScale).toInt(), 255, 255, 255)
            strokeWidth = 1.8f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val handleCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alphaScale).toInt(), Color.red(accent), Color.green(accent), Color.blue(accent))
            style = Paint.Style.FILL
        }
        for (sign in floatArrayOf(-1f, 1f)) {
            val hx = sign * handleDist
            val hy = 16f
            canvas.drawCircle(hx, hy, 16f, handleBg)
            canvas.drawCircle(hx, hy, 16f, handleRing)
            val arcRect = RectF(hx - 8f, hy - 8f, hx + 8f, hy + 8f)
            canvas.drawArc(arcRect, -55f, 110f, false, handleArc)
            canvas.drawArc(arcRect, 125f, 110f, false, handleArc)
            canvas.drawCircle(hx, hy, 3f, handleCore)
        }

        // Center pivot handle displays the active drawing color so users always see what color they're drawing
        val pivotY = 16f
        val pivotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((80 * alphaScale).toInt(), Color.red(brushColor), Color.green(brushColor), Color.blue(brushColor))
            style = Paint.Style.FILL
        }
        val pivotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alphaScale).toInt(), 255, 255, 255)
            strokeWidth = 2.4f
            style = Paint.Style.STROKE
        }
        val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alphaScale).toInt(), Color.red(brushColor), Color.green(brushColor), Color.blue(brushColor))
            style = Paint.Style.FILL
        }
        canvas.drawCircle(0f, pivotY, 18f, pivotHalo)
        canvas.drawCircle(0f, pivotY, 10.5f, knob)
        canvas.drawCircle(0f, pivotY, 10.5f, pivotRing)
        canvas.restore()
    }

    private fun drawGuides(canvas: Canvas, width: Float, height: Float, guide: GuideConfig) {
        val cx = guide.centerX * width
        val cy = guide.centerY * height
        val accent = Color.parseColor("#00D4FF")
        val pink = Color.parseColor("#FF1F71")

        when (guide.mode) {
            GuideMode.OFF -> return
            GuideMode.RULER -> {
                drawRulerGuideBody(canvas, width, height, guide, activeDrawingColorArgb = null, isDrawingNow = false)
                drawRulerHandles(canvas, width, height, guide, activeDrawingColorArgb = null, isDrawingNow = false)
            }
            GuideMode.ELLIPSE -> {
                val rx = guide.radiusX * width
                val ry = guide.radiusY * height
                val rotOffset = 36f
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(guide.angleDeg)
                val rect = RectF(-rx, -ry, rx, ry)
                val ovalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = 3f
                    style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                }
                canvas.drawOval(rect, ovalPaint)
                val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(110, 0, 212, 255)
                    strokeWidth = 1.6f
                }
                canvas.drawLine(-rx, 0f, rx, 0f, axisPaint)
                canvas.drawLine(0f, -ry, 0f, ry, axisPaint)
                // Rotation stem
                canvas.drawLine(0f, -ry, 0f, -ry - rotOffset, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = 2.2f
                })

                val handleBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(220, 19, 19, 26)
                    style = Paint.Style.FILL
                }
                val handleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = 2.8f
                    style = Paint.Style.STROKE
                }
                val handleCore = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    style = Paint.Style.FILL
                }
                val whiteArc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                }

                // RX resize handle (+X) and RY resize handle (+Y)
                for ((hx, hy) in listOf(rx to 0f, 0f to ry)) {
                    canvas.drawCircle(hx, hy, 14f, handleBg)
                    canvas.drawCircle(hx, hy, 14f, handleRing)
                    canvas.drawCircle(hx, hy, 4f, handleCore)
                }

                // Top rotation handle (-Y)
                val rotY = -ry - rotOffset
                canvas.drawCircle(0f, rotY, 16f, handleBg)
                canvas.drawCircle(0f, rotY, 16f, handleRing)
                val arcRect = RectF(-8f, rotY - 8f, 8f, rotY + 8f)
                canvas.drawArc(arcRect, -55f, 110f, false, whiteArc)
                canvas.drawArc(arcRect, 125f, 110f, false, whiteArc)
                canvas.drawCircle(0f, rotY, 3f, handleCore)

                // Center pivot drag handle
                val pivotHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(90, 255, 31, 113)
                    style = Paint.Style.FILL
                }
                val pivotRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 2.4f
                    style = Paint.Style.STROKE
                }
                val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pink; style = Paint.Style.FILL }
                canvas.drawCircle(0f, 0f, 19f, pivotHalo)
                canvas.drawCircle(0f, 0f, 10.5f, knob)
                canvas.drawCircle(0f, 0f, 10.5f, pivotRing)
                canvas.restore()
            }
            GuideMode.PERSPECTIVE_1PT, GuideMode.PERSPECTIVE_2PT -> {
                val hy = guide.horizonY * height
                val clampedHy = hy.coerceIn(14f, height - 14f)
                val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(185, 255, 31, 113)
                    strokeWidth = 2.6f
                    pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
                }
                canvas.drawLine(0f, clampedHy, width, clampedHy, horizonPaint)

                val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(95, 0, 212, 255)
                    strokeWidth = 1.6f
                }
                val vpHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(95, 255, 31, 113)
                    style = Paint.Style.FILL
                }
                val vpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pink
                    style = Paint.Style.FILL
                }
                val vpRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 2.5f
                    style = Paint.Style.STROKE
                }
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(220, 19, 19, 26)
                    style = Paint.Style.FILL
                }
                val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = (min(width, height) * 0.026f).coerceIn(18f, 26f)
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }

                val vps = if (guide.mode == GuideMode.PERSPECTIVE_2PT) {
                    listOf("VP1" to guide.vp1X * width, "VP2" to guide.vp2X * width)
                } else {
                    listOf("VP1" to guide.vp1X * width)
                }
                val rayCount = 12
                val radius = maxOf(width, height) * 1.5f
                for ((label, rawVx) in vps) {
                    for (i in 0 until rayCount) {
                        val a = (i.toDouble() / rayCount) * Math.PI * 2.0
                        canvas.drawLine(rawVx, clampedHy, rawVx + (cos(a) * radius).toFloat(), clampedHy + (sin(a) * radius).toFloat(), rayPaint)
                    }
                    val vx = rawVx.coerceIn(18f, width - 18f)
                    canvas.drawCircle(vx, clampedHy, 21f, vpHalo)
                    canvas.drawCircle(vx, clampedHy, 11.5f, vpPaint)
                    canvas.drawCircle(vx, clampedHy, 11.5f, vpRing)
                    val labelY = if (clampedHy > 56f) clampedHy - 30f else clampedHy + 38f
                    val pillW = badgeText.measureText(label) + 18f
                    val pillRect = RectF(vx - pillW * 0.5f, labelY - 22f, vx + pillW * 0.5f, labelY + 8f)
                    canvas.drawRoundRect(pillRect, 8f, 8f, badgeBg)
                    canvas.drawText(label, vx, labelY - 2f, badgeText)
                }

                // Horizon vertical drag pill handle
                val (hhNormX, hhNormY) = perspectiveHorizonHandleNorm(guide)
                val hx = (hhNormX * width).coerceIn(34f, width - 34f)
                val hPy = (hhNormY * height).coerceIn(14f, height - 14f)
                val hPill = RectF(hx - 24f, hPy - 11f, hx + 24f, hPy + 11f)
                canvas.drawRoundRect(hPill, 11f, 11f, badgeBg)
                canvas.drawRoundRect(hPill, 11f, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = 2.4f
                    style = Paint.Style.STROKE
                })
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = 2.4f
                    strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(hx - 9f, hPy - 3f, hx + 9f, hPy - 3f, tickPaint)
                canvas.drawLine(hx - 9f, hPy + 3f, hx + 9f, hPy + 3f, tickPaint)
            }
        }
    }

    data class EllipseHandles(
        val rxHandle: Pair<Float, Float>,
        val ryHandle: Pair<Float, Float>,
        val rotateHandle: Pair<Float, Float>,
    )

    fun ellipseHandlesNorm(guide: GuideConfig, width: Float, height: Float): EllipseHandles {
        val safeW = width.coerceAtLeast(1f)
        val safeH = height.coerceAtLeast(1f)
        val rxPx = guide.radiusX * safeW
        val ryPx = guide.radiusY * safeH
        val rotOffset = 36f
        val rad = Math.toRadians(guide.angleDeg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()

        fun localToNorm(lx: Float, ly: Float): Pair<Float, Float> {
            val px = guide.centerX * safeW + lx * c - ly * s
            val py = guide.centerY * safeH + lx * s + ly * c
            return (px / safeW) to (py / safeH)
        }

        return EllipseHandles(
            rxHandle = localToNorm(rxPx, 0f),
            ryHandle = localToNorm(0f, ryPx),
            rotateHandle = localToNorm(0f, -ryPx - rotOffset),
        )
    }

    fun computeEllipseRadii(
        guide: GuideConfig,
        pointerX: Float,
        pointerY: Float,
        width: Float,
        height: Float,
        axis: Int,
    ): Pair<Float, Float> {
        val safeW = width.coerceAtLeast(1f)
        val safeH = height.coerceAtLeast(1f)
        val dx = (pointerX - guide.centerX) * safeW
        val dy = (pointerY - guide.centerY) * safeH
        val rad = Math.toRadians((-guide.angleDeg).toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val lx = dx * c - dy * s
        val ly = dx * s + dy * c
        return if (axis == 1) {
            (kotlin.math.abs(lx) / safeW).coerceIn(0.04f, 0.48f) to guide.radiusY
        } else {
            guide.radiusX to (kotlin.math.abs(ly) / safeH).coerceIn(0.04f, 0.48f)
        }
    }

    fun computeEllipseAngleDeg(
        centerX: Float,
        centerY: Float,
        pointerX: Float,
        pointerY: Float,
        width: Float,
        height: Float,
    ): Float {
        val dxPx = (pointerX - centerX) * width.coerceAtLeast(1f)
        val dyPx = (pointerY - centerY) * height.coerceAtLeast(1f)
        if (hypot(dxPx, dyPx) < 1f) return 0f
        var deg = Math.toDegrees(atan2(dyPx.toDouble(), dxPx.toDouble())).toFloat() + 90f
        while (deg > 90f) deg -= 180f
        while (deg < -90f) deg += 180f
        return deg.coerceIn(-90f, 90f)
    }

    fun perspectiveHorizonHandleNorm(guide: GuideConfig): Pair<Float, Float> {
        val hx = if (guide.mode == GuideMode.PERSPECTIVE_2PT) {
            ((guide.vp1X + guide.vp2X) * 0.5f).coerceIn(0.15f, 0.85f)
        } else {
            (if (guide.vp1X < 0.65f) guide.vp1X + 0.22f else guide.vp1X - 0.22f).coerceIn(0.12f, 0.88f)
        }
        return hx to guide.horizonY.coerceIn(0.05f, 0.95f)
    }

    private fun drawCameraViewfinder(canvas: Canvas, width: Float, height: Float, cam: CameraKeyframe) {
        val boxW = width / cam.zoom.coerceIn(0.8f, 3.5f)
        val boxH = height / cam.zoom.coerceIn(0.8f, 3.5f)
        val cx = cam.centerX * width
        val cy = cam.centerY * height

        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(cam.rotationDeg)

        val rect = RectF(-boxW / 2f, -boxH / 2f, boxW / 2f, boxH / 2f)
        // Subtle darkened mask outside camera bounds
        val maskPaint = Paint().apply {
            color = Color.argb(95, 13, 13, 18)
            style = Paint.Style.FILL
        }
        val path = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(-width * 2f, -height * 2f, width * 2f, height * 2f, Path.Direction.CW)
            addRect(rect, Path.Direction.CCW)
        }
        canvas.drawPath(path, maskPaint)

        // Hot-cyan framing border with corner ticks
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00A6FF")
            strokeWidth = 3f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
        }
        canvas.drawRect(rect, borderPaint)

        // Rule-of-thirds crosshair
        val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 0, 166, 255)
            strokeWidth = 2f
        }
        canvas.drawLine(-16f, 0f, 16f, 0f, crossPaint)
        canvas.drawLine(0f, -16f, 0f, 16f, crossPaint)
        canvas.restore()
    }

    private fun drawSymmetryGuides(canvas: Canvas, width: Float, height: Float, mode: SymmetryMode) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 31, 113)
            strokeWidth = 2.5f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }
        if (mode == SymmetryMode.HORIZONTAL || mode == SymmetryMode.QUAD) {
            canvas.drawLine(width / 2f, 0f, width / 2f, height, paint)
        }
        if (mode == SymmetryMode.VERTICAL || mode == SymmetryMode.QUAD) {
            canvas.drawLine(0f, height / 2f, width, height / 2f, paint)
        }
    }

    private fun drawOnionSkinsForLayer(
        canvas: Canvas,
        layer: LayerData,
        currentFrame: Int,
        totalFrames: Int,
        width: Float,
        height: Float,
        config: OnionSkinConfig,
    ) {
        val falloff = config.opacityFalloff.coerceIn(0.05f, 0.75f)
        for (step in config.prevFrames downTo 1) {
            val targetIdx = currentFrame - step
            if (targetIdx in 0 until totalFrames) {
                val factor = config.opacity * (1f - (step - 1) * falloff).coerceAtLeast(0.15f)
                drawLayerFrame(canvas, layer, targetIdx, width, height, config.prevColorArgb, factor)
            }
        }
        for (step in config.nextFrames downTo 1) {
            val targetIdx = currentFrame + step
            if (targetIdx in 0 until totalFrames) {
                val factor = config.opacity * (1f - (step - 1) * falloff).coerceAtLeast(0.15f)
                drawLayerFrame(canvas, layer, targetIdx, width, height, config.nextColorArgb, factor)
            }
        }
    }

    private fun drawGrid(canvas: Canvas, width: Float, height: Float, bgArgb: Long) {
        if (!width.isFinite() || !height.isFinite() || width <= 1f || height <= 1f) return
        val luminance = Color.luminance(bgArgb.toInt())
        val lineColor = if (luminance > 0.5f) Color.argb(38, 120, 130, 150) else Color.argb(36, 255, 255, 255)
        val majorColor = if (luminance > 0.5f) Color.argb(62, 100, 115, 140) else Color.argb(60, 255, 255, 255)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.2f }
        val step = (min(width, height) / 12f).coerceAtLeast(4f)
        if (!step.isFinite() || step <= 0f) return
        var x = step
        var col = 1
        while (x < width && col <= 256) {
            gridPaint.color = if (col % 3 == 0) majorColor else lineColor
            canvas.drawLine(x, 0f, x, height, gridPaint)
            x += step
            col++
        }
        var y = step
        var row = 1
        while (y < height && row <= 256) {
            gridPaint.color = if (row % 3 == 0) majorColor else lineColor
            canvas.drawLine(0f, y, width, y, gridPaint)
            y += step
            row++
        }
    }

    private fun applyBlendMode(paint: Paint, mode: LayerBlendMode) {
        if (mode == LayerBlendMode.NORMAL) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = when (mode) {
                LayerBlendMode.NORMAL -> BlendMode.SRC_OVER
                LayerBlendMode.MULTIPLY -> BlendMode.MULTIPLY
                LayerBlendMode.SCREEN -> BlendMode.SCREEN
                LayerBlendMode.OVERLAY -> BlendMode.OVERLAY
                LayerBlendMode.DARKEN -> BlendMode.DARKEN
                LayerBlendMode.ADD -> BlendMode.PLUS
            }
        } else {
            val pd = when (mode) {
                LayerBlendMode.NORMAL -> PorterDuff.Mode.SRC_OVER
                LayerBlendMode.MULTIPLY -> PorterDuff.Mode.MULTIPLY
                LayerBlendMode.SCREEN -> PorterDuff.Mode.SCREEN
                LayerBlendMode.OVERLAY -> PorterDuff.Mode.OVERLAY
                LayerBlendMode.DARKEN -> PorterDuff.Mode.DARKEN
                LayerBlendMode.ADD -> PorterDuff.Mode.ADD
            }
            paint.xfermode = PorterDuffXfermode(pd)
        }
    }

    fun drawLayerFrame(
        canvas: Canvas,
        layer: LayerData,
        frameIndex: Int,
        width: Float,
        height: Float,
        tintColorArgb: Long?,
        alphaMultiplier: Float,
        activeStrokes: List<StrokeElement> = emptyList(),
        selectedElementIds: Set<String> = emptySet(),
        maskSourceLayer: LayerData? = null,
        overrideTransform: com.example.data.model.LayerTransform? = null,
        skeletons: List<SkeletonData> = emptyList(),
    ) {
        val frame: FrameData = layer.frames.getOrNull(frameIndex) ?: FrameData()
        val hasGradient = layer.backgroundGradientTopArgb != null && layer.backgroundGradientBottomArgb != null
        val hasStaticImg = layer.staticImagePath != null
        val hasFrameImg = frame.backgroundImagePath != null
        if (!hasGradient && !hasStaticImg && !hasFrameImg && frame.elements.isEmpty() && activeStrokes.isEmpty()) return
        val renderedElements = if (skeletons.isNotEmpty()) {
            resolveDeformedElements(frame.elements, skeletons, frameIndex)
        } else {
            frame.elements
        }

        val alphaInt = (alphaMultiplier.coerceIn(0f, 1f) * 255f).toInt()
        val activeFx = CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, frameIndex)
        val effAdj = CreativeEffectsEngine.resolveEffectiveAdjust(activeFx)
        val hasEffects = tintColorArgb == null && !activeFx.isDefault
        val needsCreativeBmpPipeline = tintColorArgb == null &&
            (CreativeEffectsEngine.needsBitmapPipeline(activeFx) ||
                activeFx.hasReflection ||
                activeFx.hasDispersion)
        val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = alphaInt
            if (tintColorArgb != null) {
                colorFilter = PorterDuffColorFilter(tintColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
            } else {
                applyBlendMode(this, layer.blendMode)
                if (hasEffects && !needsCreativeBmpPipeline && effAdj.hasColorMatrix) {
                    colorFilter = buildColorEffectFilter(activeFx)
                }
            }
        }

        if (tintColorArgb == null) {
            if (hasGradient) {
                val topArgb = layer.backgroundGradientTopArgb
                val botArgb = layer.backgroundGradientBottomArgb
                if (topArgb != null && botArgb != null) {
                    val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, height,
                            topArgb.toInt(),
                            botArgb.toInt(),
                            Shader.TileMode.CLAMP,
                        )
                        alpha = alphaInt
                    }
                    canvas.drawRect(0f, 0f, width, height, gp)
                }
            }
            val imgPath = frame.backgroundImagePath ?: layer.staticImagePath
            if (imgPath != null) {
                loadBitmapCached(imgPath)?.let { bmp ->
                    val dest = calculateCenterCropRect(bmp.width, bmp.height, width, height)
                    val ip = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                        alpha = alphaInt
                        if (hasEffects && !needsCreativeBmpPipeline && effAdj.hasColorMatrix) {
                            colorFilter = buildColorEffectFilter(activeFx)
                        }
                    }
                    if (needsCreativeBmpPipeline) {
                        val processedImg = CreativeEffectsEngine.processBitmap(
                            bmp,
                            activeFx,
                            includeColorMatrix = true,
                            includePerspective = true,
                        )
                        if (activeFx.hasReflection) {
                            CreativeEffectsEngine.drawReflectionOfBitmap(
                                canvas = canvas,
                                sourceBmp = processedImg,
                                boundsNorm = RectF(0f, 0f, 1f, 1f),
                                fx = activeFx,
                                width = width,
                                height = height,
                                alphaMultiplier = alphaMultiplier,
                            )
                        }
                        canvas.drawBitmap(processedImg, null, dest, ip)
                        if (processedImg !== bmp) processedImg.recycle()
                    } else {
                        canvas.drawBitmap(bmp, null, dest, ip)
                    }
                }
            }
        }

        if (frame.elements.isEmpty() && activeStrokes.isEmpty()) return

        val outerClipSave = if (maskSourceLayer != null && tintColorArgb == null) {
            canvas.saveLayer(0f, 0f, width, height, null)
        } else null

        // Non-destructive offset drop shadow pass behind the layer
        if (tintColorArgb == null && activeFx.hasShadow) {
            val baseScale = min(width, height)
            val blurPx = (activeFx.shadowBlur / 720f * baseScale).coerceIn(0f, 40f)
            val offX = activeFx.shadowOffsetX * width
            val offY = activeFx.shadowOffsetY * height
            val shadowColor = activeFx.shadowColorArgb.toInt()
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = ((Color.alpha(shadowColor) / 255f) * alphaMultiplier.coerceIn(0f, 1f) * 255f).toInt()
                colorFilter = PorterDuffColorFilter(shadowColor, PorterDuff.Mode.SRC_IN)
                if (blurPx > 0.4f) {
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
            val shadowSave = canvas.saveLayer(0f, 0f, width, height, shadowPaint)
            try {
                canvas.translate(offX, offY)
                val t = overrideTransform ?: frame.transform
                if (t.offsetX != 0f || t.offsetY != 0f || t.scale != 1f || t.scaleX != 1f || t.scaleY != 1f || t.rotationDeg != 0f) {
                    canvas.translate(width / 2f + t.offsetX * width, height / 2f + t.offsetY * height)
                    canvas.rotate(t.rotationDeg)
                    canvas.scale(t.scale * t.scaleX, t.scale * t.scaleY)
                    canvas.translate(-width / 2f, -height / 2f)
                }
                for (el in renderedElements) {
                    if (!el.isHidden && !el.isEraser && el.fillColorArgb == null && el.fillBitmapPath == null) {
                        drawElement(canvas, el, width, height, baseScale, true)
                    }
                }
            } finally {
                canvas.restoreToCount(shadowSave)
            }
        }

        // Non-destructive soft glow halo pass behind the layer (also driven by Enhance SOFT_GLOW preset)
        if (tintColorArgb == null && effAdj.glowRadius > 0.2f) {
            val baseScale = min(width, height)
            val blurPx = (effAdj.glowRadius / 720f * baseScale).coerceIn(1f, 36f)
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = (alphaMultiplier.coerceIn(0f, 1f) * 180f).toInt()
                colorFilter = PorterDuffColorFilter(activeFx.glowColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
            val glowSave = canvas.saveLayer(0f, 0f, width, height, glowPaint)
            try {
                val t = overrideTransform ?: frame.transform
                if (t.offsetX != 0f || t.offsetY != 0f || t.scale != 1f || t.scaleX != 1f || t.scaleY != 1f || t.rotationDeg != 0f) {
                    canvas.translate(width / 2f + t.offsetX * width, height / 2f + t.offsetY * height)
                    canvas.rotate(t.rotationDeg)
                    canvas.scale(t.scale * t.scaleX, t.scale * t.scaleY)
                    canvas.translate(-width / 2f, -height / 2f)
                }
                for (el in renderedElements) {
                    if (!el.isHidden && !el.isEraser && el.fillColorArgb == null && el.fillBitmapPath == null) {
                        drawElement(canvas, el, width, height, baseScale, true)
                    }
                }
            } finally {
                canvas.restoreToCount(glowSave)
            }
        }

        val hasColorMatrixFilter = hasEffects && !needsCreativeBmpPipeline && effAdj.hasColorMatrix
        val hasEraser = renderedElements.any { it.isEraser && !it.isHidden } || activeStrokes.any { it.isEraser }
        val hasAlphaClip = tintColorArgb == null && (
            renderedElements.any { it.alphaClipped && !it.isHidden } ||
                activeStrokes.any { it.alphaClipped && !it.isHidden }
            )
        val needsSaveLayer = alphaInt != 255 ||
            layer.blendMode != LayerBlendMode.NORMAL ||
            tintColorArgb != null ||
            maskSourceLayer != null ||
            hasColorMatrixFilter ||
            hasEraser ||
            hasAlphaClip
        val saveCount: Int? = if (needsSaveLayer) {
            canvas.saveLayer(0f, 0f, width, height, layerPaint)
        } else {
            canvas.save()
            null
        }
        try {
            val t = overrideTransform ?: frame.transform
            if (t.offsetX != 0f || t.offsetY != 0f || t.scale != 1f || t.scaleX != 1f || t.scaleY != 1f || t.rotationDeg != 0f) {
                canvas.translate(width / 2f + t.offsetX * width, height / 2f + t.offsetY * height)
                canvas.rotate(t.rotationDeg)
                canvas.scale(t.scale * t.scaleX, t.scale * t.scaleY)
                canvas.translate(-width / 2f, -height / 2f)
            }

            val baseScale = min(width, height)
            var unionBounds: RectF? = null
            var singleSelectedText: StrokeElement? = null
            var selectedCount = 0
            var anySelectedLocked = false
            var anySelectedGrouped = false

            val hasFxStroke = tintColorArgb == null && (
                frame.elements.any { (it.brushStyle == BrushStyle.BLUR_BRUSH || it.brushStyle == BrushStyle.SMUDGE) && !it.isEraser && it.points.isNotEmpty() } ||
                    activeStrokes.any { (it.brushStyle == BrushStyle.BLUR_BRUSH || it.brushStyle == BrushStyle.SMUDGE) && !it.isEraser && it.points.isNotEmpty() }
                )
            if (needsCreativeBmpPipeline && width >= 4f && height >= 4f) {
                val bmpW = width.toInt().coerceIn(4, 1440)
                val bmpH = height.toInt().coerceIn(4, 1440)
                val scaleX = bmpW.toFloat() / width
                val scaleY = bmpH.toFloat() / height
                val workBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val workCanvas = Canvas(workBmp)
                var elementsBoundsNorm: RectF? = null
                workCanvas.save()
                workCanvas.scale(scaleX, scaleY)
                val activeTagFxMap = if (tintColorArgb == null && layer.tagEffectRules.isNotEmpty()) {
                    layer.tagEffectRules
                        .filter { it.frameIndex == frameIndex && !it.effects.isDefault }
                        .associate { it.tagId to it.effects }
                } else emptyMap()
                try {
                    if (activeTagFxMap.isNotEmpty() && renderedElements.any { it.trackerTagId in activeTagFxMap }) {
                        drawElementsWithTagFx(
                            targetCanvas = workCanvas,
                            elements = renderedElements,
                            activeTagFx = activeTagFxMap,
                            width = width,
                            height = height,
                            baseScale = baseScale,
                        )
                        for (el in renderedElements) {
                            if (!el.isHidden && !el.isEraser) {
                                computeElementBounds(el)?.let { b ->
                                    elementsBoundsNorm = if (elementsBoundsNorm == null) RectF(b) else elementsBoundsNorm!!.also { it.union(b) }
                                }
                            }
                            if (el.id in selectedElementIds) {
                                selectedCount++
                                if (el.isLocked) anySelectedLocked = true
                                if (el.groupId != null) anySelectedGrouped = true
                                singleSelectedText = if (selectedCount == 1 && el.textContent != null) el else null
                                computeElementBounds(el)?.let { b ->
                                    unionBounds = if (unionBounds == null) RectF(b) else unionBounds!!.also { it.union(b) }
                                }
                            }
                        }
                    } else {
                        for (el in renderedElements) {
                            if (!el.isHidden) {
                                when {
                                    el.brushStyle == BrushStyle.BLUR_BRUSH && !el.isEraser && el.points.isNotEmpty() ->
                                        applySoftBlurStroke(workCanvas, workBmp, el, width, height, baseScale, scaleX, scaleY)
                                    el.brushStyle == BrushStyle.SMUDGE && !el.isEraser && el.points.size >= 2 ->
                                        applyPixelSmudgeStroke(workCanvas, workBmp, el, width, height, baseScale, scaleX, scaleY)
                                    else ->
                                        drawElement(workCanvas, el, width, height, baseScale, false)
                                }
                                if (!el.isEraser) {
                                    computeElementBounds(el)?.let { b ->
                                        elementsBoundsNorm = if (elementsBoundsNorm == null) RectF(b) else elementsBoundsNorm!!.also { it.union(b) }
                                    }
                                }
                            }
                            if (el.id in selectedElementIds) {
                                selectedCount++
                                if (el.isLocked) anySelectedLocked = true
                                if (el.groupId != null) anySelectedGrouped = true
                                singleSelectedText = if (selectedCount == 1 && el.textContent != null) el else null
                                computeElementBounds(el)?.let { b ->
                                    unionBounds = if (unionBounds == null) RectF(b) else unionBounds!!.also { it.union(b) }
                                }
                            }
                        }
                    }
                    for (live in activeStrokes) {
                        when {
                            live.brushStyle == BrushStyle.BLUR_BRUSH && !live.isEraser && live.points.isNotEmpty() ->
                                applySoftBlurStroke(workCanvas, workBmp, live, width, height, baseScale, scaleX, scaleY)
                            live.brushStyle == BrushStyle.SMUDGE && !live.isEraser && live.points.size >= 2 ->
                                applyPixelSmudgeStroke(workCanvas, workBmp, live, width, height, baseScale, scaleX, scaleY)
                            else ->
                                drawElement(workCanvas, live, width, height, baseScale, false)
                        }
                    }
                } finally {
                    workCanvas.restore()
                }
                val processedBmp = CreativeEffectsEngine.processBitmap(
                    src = workBmp,
                    fx = activeFx,
                    includeColorMatrix = true,
                    includePerspective = true,
                )
                if (activeFx.hasReflection) {
                    CreativeEffectsEngine.drawReflectionOfBitmap(
                        canvas = canvas,
                        sourceBmp = processedBmp,
                        boundsNorm = elementsBoundsNorm,
                        fx = activeFx,
                        width = width,
                        height = height,
                        alphaMultiplier = 1f,
                    )
                }
                canvas.drawBitmap(processedBmp, null, RectF(0f, 0f, width, height), null)
                if (activeFx.hasDispersion) {
                    val particles = CreativeEffectsEngine.generateDispersionParticles(frame.elements, activeFx)
                    CreativeEffectsEngine.drawDispersionParticles(canvas, particles, width, height, 1f)
                }
                if (processedBmp !== workBmp) processedBmp.recycle()
                workBmp.recycle()
            } else if (hasFxStroke && width >= 4f && height >= 4f) {
                val bmpW = width.toInt().coerceIn(4, 1440)
                val bmpH = height.toInt().coerceIn(4, 1440)
                val scaleX = bmpW.toFloat() / width
                val scaleY = bmpH.toFloat() / height
                val cacheKey = computeFrameElementsKey(layer.id, frameIndex, bmpW, bmpH, renderedElements)

                // Collect selection bounds separately so selecting elements never invalidates the FX cache
                for (el in renderedElements) {
                    if (el.id in selectedElementIds) {
                        selectedCount++
                        if (el.isLocked) anySelectedLocked = true
                        if (el.groupId != null) anySelectedGrouped = true
                        singleSelectedText = if (selectedCount == 1 && el.textContent != null) el else null
                        val b = computeElementBounds(el)
                        if (b != null) {
                            unionBounds = if (unionBounds == null) RectF(b) else unionBounds.also { it.union(b) }
                        }
                    }
                }

                var cachedBase = synchronized(layerFxCacheLock) {
                    layerFxCache[cacheKey]?.takeIf { !it.isRecycled }
                }
                if (cachedBase == null) {
                    cachedBase = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    val baseCanvas = Canvas(cachedBase)
                    baseCanvas.save()
                    baseCanvas.scale(scaleX, scaleY)
                    try {
                        for (el in renderedElements) {
                            if (el.isHidden) continue
                            when {
                                el.brushStyle == BrushStyle.BLUR_BRUSH && !el.isEraser && el.points.isNotEmpty() ->
                                    applySoftBlurStroke(baseCanvas, cachedBase, el, width, height, baseScale, scaleX, scaleY)
                                el.brushStyle == BrushStyle.SMUDGE && !el.isEraser && el.points.size >= 2 ->
                                    applyPixelSmudgeStroke(baseCanvas, cachedBase, el, width, height, baseScale, scaleX, scaleY)
                                else ->
                                    drawElement(baseCanvas, el, width, height, baseScale, false)
                            }
                        }
                    } finally {
                        baseCanvas.restore()
                    }
                    synchronized(layerFxCacheLock) {
                        layerFxCache[cacheKey] = cachedBase
                    }
                }

                if (activeStrokes.isEmpty()) {
                    canvas.drawBitmap(cachedBase, null, RectF(0f, 0f, width, height), null)
                } else {
                    val liveBmp = cachedBase.copy(Bitmap.Config.ARGB_8888, true)
                    val liveCanvas = Canvas(liveBmp)
                    liveCanvas.save()
                    liveCanvas.scale(scaleX, scaleY)
                    try {
                        for (live in activeStrokes) {
                            when {
                                live.brushStyle == BrushStyle.BLUR_BRUSH && !live.isEraser && live.points.isNotEmpty() ->
                                    applySoftBlurStroke(liveCanvas, liveBmp, live, width, height, baseScale, scaleX, scaleY)
                                live.brushStyle == BrushStyle.SMUDGE && !live.isEraser && live.points.size >= 2 ->
                                    applyPixelSmudgeStroke(liveCanvas, liveBmp, live, width, height, baseScale, scaleX, scaleY)
                                else ->
                                    drawElement(liveCanvas, live, width, height, baseScale, false)
                            }
                        }
                    } finally {
                        liveCanvas.restore()
                    }
                    canvas.drawBitmap(liveBmp, null, RectF(0f, 0f, width, height), null)
                    liveBmp.recycle()
                }
            } else {
                val activeTagFxMap = if (tintColorArgb == null && layer.tagEffectRules.isNotEmpty()) {
                    layer.tagEffectRules
                        .filter { it.frameIndex == frameIndex && !it.effects.isDefault }
                        .associate { it.tagId to it.effects }
                } else emptyMap()
                if (activeTagFxMap.isNotEmpty() && renderedElements.any { it.trackerTagId in activeTagFxMap }) {
                    drawElementsWithTagFx(
                        targetCanvas = canvas,
                        elements = renderedElements,
                        activeTagFx = activeTagFxMap,
                        width = width,
                        height = height,
                        baseScale = baseScale,
                    )
                    for (el in renderedElements) {
                        if (el.id in selectedElementIds) {
                            selectedCount++
                            if (el.isLocked) anySelectedLocked = true
                            if (el.groupId != null) anySelectedGrouped = true
                            singleSelectedText = if (selectedCount == 1 && el.textContent != null) el else null
                            computeElementBounds(el)?.let { b ->
                                unionBounds = if (unionBounds == null) RectF(b) else unionBounds!!.also { it.union(b) }
                            }
                        }
                    }
                } else {
                    for (el in renderedElements) {
                        drawElement(canvas, el, width, height, baseScale, tintColorArgb != null)
                        if (el.id in selectedElementIds) {
                            selectedCount++
                            if (el.isLocked) anySelectedLocked = true
                            if (el.groupId != null) anySelectedGrouped = true
                            if (selectedCount == 1 && el.textContent != null) {
                                singleSelectedText = el
                            } else {
                                singleSelectedText = null
                            }
                            val b = computeElementBounds(el)
                            if (b != null) {
                                unionBounds = if (unionBounds == null) RectF(b) else unionBounds.also { it.union(b) }
                            }
                        }
                    }
                }
                for (live in activeStrokes) {
                    drawElement(canvas, live, width, height, baseScale, false)
                }
            }

            if (unionBounds != null && tintColorArgb == null) {
                val selColor = when {
                    anySelectedLocked -> Color.parseColor("#FFB300")
                    anySelectedGrouped -> Color.parseColor("#29B6F6")
                    else -> Color.parseColor("#FF1F71")
                }
                val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = selColor
                    style = Paint.Style.STROKE
                    strokeWidth = if (anySelectedLocked) 3.5f else 3f
                    pathEffect = if (anySelectedLocked) null else DashPathEffect(floatArrayOf(10f, 7f), 0f)
                }
                val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = selColor
                    style = Paint.Style.FILL
                }
                val txtMetrics = singleSelectedText?.let { computeTextMetricsNorm(it) }
                if (singleSelectedText != null && txtMetrics != null && singleSelectedText.points.isNotEmpty()) {
                    val p = singleSelectedText.points.first()
                    val cx = p.x * width
                    val cy = p.y * height
                    val padPx = 8f
                    val rect = RectF(
                        cx - txtMetrics.halfWidthNorm * width - padPx,
                        cy - txtMetrics.topOffsetNorm * height - padPx,
                        cx + txtMetrics.halfWidthNorm * width + padPx,
                        cy + txtMetrics.bottomOffsetNorm * height + padPx,
                    )
                    canvas.save()
                    if (singleSelectedText.textRotationDeg != 0f) {
                        canvas.rotate(singleSelectedText.textRotationDeg, cx, cy)
                    }
                    canvas.drawRoundRect(rect, 10f, 10f, selPaint)
                    canvas.drawCircle(rect.left, rect.top, 6f, cornerPaint)
                    canvas.drawCircle(rect.right, rect.top, 6f, cornerPaint)
                    canvas.drawCircle(rect.left, rect.bottom, 6f, cornerPaint)
                    canvas.drawCircle(rect.right, rect.bottom, 6f, cornerPaint)
                    canvas.restore()
                } else {
                    val rect = RectF(
                        unionBounds.left * width,
                        unionBounds.top * height,
                        unionBounds.right * width,
                        unionBounds.bottom * height,
                    )
                    canvas.drawRoundRect(rect, 8f, 8f, selPaint)
                    if (!anySelectedLocked) {
                        val knobFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.WHITE
                            style = Paint.Style.FILL
                        }
                        val knobStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = selColor
                            style = Paint.Style.STROKE
                            strokeWidth = 3f
                        }
                        val corners = arrayOf(
                            rect.left to rect.top,
                            rect.right to rect.top,
                            rect.left to rect.bottom,
                            rect.right to rect.bottom,
                        )
                        for ((cx, cy) in corners) {
                            canvas.drawCircle(cx, cy, 8.5f, knobFill)
                            canvas.drawCircle(cx, cy, 8.5f, knobStroke)
                        }
                        val (rxNorm, ryNorm) = rotationHandleNorm(unionBounds)
                        val rx = rxNorm * width
                        val ry = ryNorm * height
                        val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = selColor
                            style = Paint.Style.STROKE
                            strokeWidth = 2.6f
                        }
                        canvas.drawLine(rect.centerX(), rect.top, rx, ry, stemPaint)
                        canvas.drawCircle(rx, ry, 9.5f, cornerPaint)
                        canvas.drawCircle(rx, ry, 4.5f, knobFill)
                    } else {
                        canvas.drawCircle(rect.left, rect.top, 6f, cornerPaint)
                        canvas.drawCircle(rect.right, rect.top, 6f, cornerPaint)
                        canvas.drawCircle(rect.left, rect.bottom, 6f, cornerPaint)
                        canvas.drawCircle(rect.right, rect.bottom, 6f, cornerPaint)
                    }
                }
            }
        } finally {
            if (saveCount != null) {
                canvas.restoreToCount(saveCount)
            } else {
                canvas.restore()
            }
        }

        // Apply non-destructive clipping mask from the layer directly below
        if (outerClipSave != null && maskSourceLayer != null) {
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            val maskSave = canvas.saveLayer(0f, 0f, width, height, maskPaint)
            try {
                drawLayerFrame(
                    canvas = canvas,
                    layer = maskSourceLayer,
                    frameIndex = frameIndex,
                    width = width,
                    height = height,
                    tintColorArgb = null,
                    alphaMultiplier = 1f,
                )
            } finally {
                canvas.restoreToCount(maskSave)
                canvas.restoreToCount(outerClipSave)
            }
        }
    }

    /**
     * Renders a single [StrokeElement] zoomed and centered to fill a square/rectangular thumbnail
     * for the Frame Contents Inspector — even when the drawing itself is hidden on the main canvas.
     */
    fun drawElementPreview(
        canvas: Canvas,
        el: StrokeElement,
        width: Float,
        height: Float,
    ) {
        if (width <= 1f || height <= 1f) return
        val baseScale = min(width, height)
        val previewEl = if (el.isHidden) el.copy(isHidden = false, opacity = el.opacity.coerceAtLeast(0.85f)) else el
        val b = computeElementBounds(previewEl)
        canvas.save()
        try {
            if (b != null && b.width() > 0.002f && b.height() > 0.002f) {
                val pad = 0.14f
                val spanW = (b.width()).coerceAtLeast(0.05f)
                val spanH = (b.height()).coerceAtLeast(0.05f)
                val fitScale = ((1f - pad * 2f) / maxOf(spanW, spanH)).coerceIn(0.6f, 8f)
                val cx = b.centerX() * width
                val cy = b.centerY() * height
                canvas.translate(width * 0.5f, height * 0.5f)
                canvas.scale(fitScale, fitScale)
                canvas.translate(-cx, -cy)
            }
            if (previewEl.isEraser) {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (previewEl.strokeWidthNorm * baseScale).coerceAtLeast(2.5f)
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    color = 0xFFFF6B9E.toInt()
                }
                if (previewEl.points.size >= 2) {
                    val path = android.graphics.Path()
                    path.moveTo(previewEl.points.first().x * width, previewEl.points.first().y * height)
                    for (i in 1 until previewEl.points.size) {
                        path.lineTo(previewEl.points[i].x * width, previewEl.points[i].y * height)
                    }
                    canvas.drawPath(path, p)
                }
            } else {
                drawElement(canvas, previewEl, width, height, baseScale, false)
            }
        } finally {
            canvas.restore()
        }
    }

    private fun drawElement(
        canvas: Canvas,
        el: StrokeElement,
        width: Float,
        height: Float,
        baseScale: Float,
        isOnionTint: Boolean,
    ) {
        if (el.isHidden) return
        if (el.fillBitmapPath != null) {
            loadBitmapCached(el.fillBitmapPath)?.let { bmp ->
                val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = (el.opacity.coerceIn(0f, 1f) * 255f).toInt()
                }
                val dst = if (el.points.size >= 2) {
                    val l = minOf(el.points.first().x, el.points.last().x) * width
                    val t = minOf(el.points.first().y, el.points.last().y) * height
                    val r = maxOf(el.points.first().x, el.points.last().x) * width
                    val b = maxOf(el.points.first().y, el.points.last().y) * height
                    RectF(l, t, r, b)
                } else {
                    RectF(0f, 0f, width, height)
                }
                canvas.drawBitmap(bmp, null, dst, p)
            }
            return
        }

        // ------------------------------------------------------------------
        // FILL PASS
        // A fill is only ever painted inside the element's own geometry.
        // It NEVER falls back to a full-canvas rectangle (that flooded the
        // whole composition with a single fill colour), and it NEVER returns
        // early, because the contour below must still be drawn on top of it.
        // ------------------------------------------------------------------
        val isFillableShape = el.shapeKind != null &&
            el.shapeKind != ShapeKind.LINE &&
            el.shapeKind != ShapeKind.ARROW &&
            el.points.size >= 2
        val isFillablePath = el.shapeKind == null &&
            el.points.size >= 3 &&
            (el.isClosedPath || el.shapeFilled)

        if (el.fillColorArgb != null) {
            if (!isOnionTint || isFillablePath) {
                val targetPath = if (isFillablePath) {
                    getCachedPath(el, width, height, closed = true, filled = true)
                } else null
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    val endCol = el.gradientEndColorArgb
                    val hasMultiStop = el.gradientStops.size >= 2
                    if (!isOnionTint && el.gradientStyle != GradientStyle.NONE && (hasMultiStop || endCol != null)) {
                        if (targetPath != null) {
                            val b = RectF()
                            targetPath.computeBounds(b, true)
                            shader = buildGradientShader(
                                style = el.gradientStyle,
                                left = b.left,
                                top = b.top,
                                right = b.right,
                                bottom = b.bottom,
                                startColorArgb = el.fillColorArgb,
                                endColorArgb = endCol ?: el.fillColorArgb,
                                stops = el.gradientStops,
                            )
                        } else {
                            // Shape fills are bounded by the shape's own rectangle,
                            // never by the canvas.
                            val s = el.points.firstOrNull()
                            val e = el.points.lastOrNull()
                            val left = (minOf(s?.x ?: 0f, e?.x ?: 0f) * width)
                            val right = (maxOf(s?.x ?: 0f, e?.x ?: 0f) * width)
                            val top = (minOf(s?.y ?: 0f, e?.y ?: 0f) * height)
                            val bottom = (maxOf(s?.y ?: 0f, e?.y ?: 0f) * height)
                            shader = buildGradientShader(
                                style = el.gradientStyle,
                                left = left,
                                top = top,
                                right = right,
                                bottom = bottom,
                                startColorArgb = el.fillColorArgb,
                                endColorArgb = endCol ?: el.fillColorArgb,
                                stops = el.gradientStops,
                            )
                        }
                    } else {
                        color = el.fillColorArgb.toInt()
                    }
                    alpha = (el.opacity.coerceIn(0f, 1f) * 255f).toInt()
                    if (el.alphaClipped && !isOnionTint) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            blendMode = BlendMode.SRC_ATOP
                        } else {
                            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                        }
                    }
                }
                if (targetPath != null) {
                    canvas.drawPath(targetPath, fillPaint)
                } else if (isFillableShape) {
                    drawShape(canvas, el.shapeKind!!, el.points.first(), el.points.last(), width, height, fillPaint)
                }
                // Elements without drawable geometry (single-point dots, bare
                // lines) are intentionally left unfilled instead of flooding.
            }
        }

        if (el.textContent != null && el.points.isNotEmpty()) {
            TextStudioEngine.drawStyledText(canvas, el, width, height, baseScale)
            return
        }

        val strokePx = (el.strokeWidthNorm * baseScale).coerceAtLeast(1.5f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (el.isEraser) {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                style = Paint.Style.STROKE
                strokeWidth = strokePx * 1.4f
                color = Color.TRANSPARENT
            } else {
                // The contour pass always strokes. Filled shapes get their fill
                // painted separately below so the outline is never lost.
                style = Paint.Style.STROKE
                BrushEngine.configureStrokePaint(this, el, strokePx, isOnionTint)
                // Gradient fill shader for filled shapes (supports multi-stop and legacy 2-stop)
                val endCol = el.gradientEndColorArgb
                val hasMultiStop = el.gradientStops.size >= 2
                if (el.shapeFilled && el.shapeKind != null && el.points.size >= 2 && el.gradientStyle != GradientStyle.NONE && (hasMultiStop || endCol != null) && !isOnionTint) {
                    val s = el.points.first()
                    val e = el.points.last()
                    val l = minOf(s.x, e.x) * width
                    val r = maxOf(s.x, e.x) * width
                    val t = minOf(s.y, e.y) * height
                    val b = maxOf(s.y, e.y) * height
                    shader = buildGradientShader(
                        style = el.gradientStyle,
                        left = l,
                        top = t,
                        right = r,
                        bottom = b,
                        startColorArgb = el.colorArgb,
                        endColorArgb = endCol ?: el.colorArgb,
                        stops = el.gradientStops,
                        radiusFactor = 0.65f,
                    )
                }
                // Non-destructive Alpha-Lock: paint strictly inside already-drawn pixels on this layer
                if (el.alphaClipped && !isOnionTint) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        blendMode = BlendMode.SRC_ATOP
                    } else {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
                    }
                }
            }
        }

        if (el.shapeKind != null && el.points.size >= 2) {
            val shapeFillable = el.shapeKind != ShapeKind.LINE && el.shapeKind != ShapeKind.ARROW
            if (el.shapeFilled && shapeFillable) {
                // Base fill when the model did not supply an explicit fill colour.
                if (el.fillColorArgb == null) {
                    val baseFill = Paint(paint).apply {
                        style = Paint.Style.FILL
                        shader = null
                        color = el.colorArgb.toInt()
                    }
                    drawShape(canvas, el.shapeKind, el.points.first(), el.points.last(), width, height, baseFill)
                }
                // Contour on top of the fill so the shape keeps a readable contour,
                // unless the stroke color is explicitly transparent (borderless glows/shadows/blush).
                if (((el.colorArgb ushr 24) and 0xFFL) > 0L || isOnionTint || el.fillColorArgb == null) {
                    val outlinePaint = Paint(paint).apply {
                        style = Paint.Style.STROKE
                        shader = null
                    }
                    drawShape(canvas, el.shapeKind, el.points.first(), el.points.last(), width, height, outlinePaint)
                }
            } else {
                drawShape(canvas, el.shapeKind, el.points.first(), el.points.last(), width, height, paint)
            }
            return
        }

        // Filled freehand / cubic Bézier closed contour (cel-shaded planes, hair shapes, outfits, lasso cut-outs)
        if (el.shapeFilled && el.shapeKind == null && !el.isEraser && el.points.size >= 3) {
            var pMinX = Float.POSITIVE_INFINITY
            var pMinY = Float.POSITIVE_INFINITY
            var pMaxX = Float.NEGATIVE_INFINITY
            var pMaxY = Float.NEGATIVE_INFINITY
            for (pt in el.points) {
                val xi = pt.x * width
                val yi = pt.y * height
                if (xi < pMinX) pMinX = xi
                if (xi > pMaxX) pMaxX = xi
                if (yi < pMinY) pMinY = yi
                if (yi > pMaxY) pMaxY = yi
                if (pt.hasInHandle) {
                    val hx = pt.inHandleX!! * width; val hy = pt.inHandleY!! * height
                    if (hx < pMinX) pMinX = hx; if (hx > pMaxX) pMaxX = hx
                    if (hy < pMinY) pMinY = hy; if (hy > pMaxY) pMaxY = hy
                }
                if (pt.hasOutHandle) {
                    val hx = pt.outHandleX!! * width; val hy = pt.outHandleY!! * height
                    if (hx < pMinX) pMinX = hx; if (hx > pMaxX) pMaxX = hx
                    if (hy < pMinY) pMinY = hy; if (hy > pMaxY) pMaxY = hy
                }
            }
            val polyPath = getCachedPath(el, width, height, closed = true, filled = true)
            // When an explicit fill colour was supplied it was already painted by the
            // FILL PASS above; otherwise fill with the element's base colour here.
            if (el.fillColorArgb == null) {
                val fillPaint = Paint(paint).apply {
                    style = Paint.Style.FILL
                    shader = null
                    color = el.colorArgb.toInt()
                }
                canvas.drawPath(polyPath, fillPaint)
            }
            // No early return: the contour is stroked by the brush pass below, so a
            // filled silhouette keeps its outline instead of becoming a flat blob.
        }

        if (el.isEraser) {
            if (el.points.isEmpty()) return
            if (el.points.size == 1) {
                val pt = el.points.first()
                val dotPaint = Paint(paint).apply { style = Paint.Style.FILL }
                canvas.drawCircle(pt.x * width, pt.y * height, strokePx * pt.pressure * 0.7f, dotPaint)
                return
            }
            val path = getCachedPath(el, width, height, closed = el.isClosedPath, filled = false)
            canvas.drawPath(path, paint)
            return
        }

        BrushEngine.drawBrushStroke(
            canvas = canvas,
            el = el,
            basePaint = paint,
            width = width,
            height = height,
            strokePx = strokePx,
            isOnionTint = isOnionTint,
        )
    }

    private fun drawShape(
        canvas: Canvas,
        kind: ShapeKind,
        start: NormalizedPoint,
        end: NormalizedPoint,
        width: Float,
        height: Float,
        paint: Paint,
    ) {
        val x1 = start.x * width
        val y1 = start.y * height
        val x2 = end.x * width
        val y2 = end.y * height
        val left = minOf(x1, x2)
        val right = maxOf(x1, x2)
        val top = minOf(y1, y2)
        val bottom = maxOf(y1, y2)
        val rect = RectF(left, top, right, bottom)

        when (kind) {
            ShapeKind.OVAL -> canvas.drawOval(rect, paint)
            ShapeKind.RECT -> {
                val cr = (minOf(rect.width(), rect.height()) * 0.04f).coerceIn(0f, 2f)
                canvas.drawRoundRect(rect, cr, cr, paint)
            }
            ShapeKind.LINE -> canvas.drawLine(x1, y1, x2, y2, paint)
            ShapeKind.TRIANGLE -> {
                val path = Path().apply {
                    moveTo((left + right) / 2f, top)
                    lineTo(right, bottom)
                    lineTo(left, bottom)
                    close()
                }
                canvas.drawPath(path, paint)
            }
            ShapeKind.STAR -> {
                val cx = (left + right) / 2f
                val cy = (top + bottom) / 2f
                val outerR = min(right - left, bottom - top) / 2f
                val innerR = outerR * 0.44f
                val path = Path()
                for (i in 0 until 10) {
                    val angle = Math.toRadians((i * 36.0) - 90.0)
                    val r = if (i % 2 == 0) outerR else innerR
                    val px = cx + (r * cos(angle)).toFloat()
                    val py = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
            ShapeKind.ARROW -> {
                canvas.drawLine(x1, y1, x2, y2, paint)
                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val headLen = (paint.strokeWidth * 3.8f).coerceAtLeast(18f)
                val a1 = angle + Math.toRadians(150.0)
                val a2 = angle - Math.toRadians(150.0)
                canvas.drawLine(x2, y2, x2 + (headLen * cos(a1)).toFloat(), y2 + (headLen * sin(a1)).toFloat(), paint)
                canvas.drawLine(x2, y2, x2 + (headLen * cos(a2)).toFloat(), y2 + (headLen * sin(a2)).toFloat(), paint)
            }
        }
    }

    private fun calculateCenterCropRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): RectF {
        val srcRatio = srcW.toFloat() / srcH.toFloat().coerceAtLeast(1f)
        val dstRatio = dstW / dstH.coerceAtLeast(1f)
        return if (srcRatio > dstRatio) {
            val scaledW = dstH * srcRatio
            val left = (dstW - scaledW) / 2f
            RectF(left, 0f, left + scaledW, dstH)
        } else {
            val scaledH = dstW / srcRatio
            val top = (dstH - scaledH) / 2f
            RectF(0f, top, dstW, top + scaledH)
        }
    }

    private fun hasColorGrade(fx: LayerEffectConfig): Boolean =
        CreativeEffectsEngine.resolveEffectiveAdjust(fx).hasColorMatrix

    private fun buildColorEffectFilter(fx: LayerEffectConfig): ColorMatrixColorFilter =
        CreativeEffectsEngine.buildColorFilter(fx)

    fun drawWatermark(bitmap: Bitmap, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val textSize = (min(w, h) * 0.036f).coerceIn(14f, 44f)
        val pad = (min(w, h) * 0.032f).coerceIn(12f, 40f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            color = Color.argb(215, 255, 255, 255)
            setShadowLayer(6f, 0f, 2f, Color.argb(180, 0, 0, 0))
        }
        val tw = paint.measureText(clean)
        val bgRect = RectF(w - pad - tw - 18f, h - pad - textSize - 10f, w - pad + 10f, h - pad + 8f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 13, 13, 18)
        }
        canvas.drawRoundRect(bgRect, 12f, 12f, bgPaint)
        canvas.drawText(clean, w - pad - 4f, h - pad - 4f, paint)
    }

    /**
     * Pure-Kotlin premultiplied-alpha separable box blur (2 passes for Gaussian-like smoothness).
     * Works identically on API 24+ and avoids dark fringes around transparent edges.
     */
    internal fun boxBlurArgb(pixels: IntArray, w: Int, h: Int, radius: Int, passes: Int = 2): IntArray {
        val r = radius.coerceIn(1, 24)
        if (w <= 1 || h <= 1) return pixels.copyOf()
        var src = pixels.copyOf()
        var dst = IntArray(src.size)
        val tmp = IntArray(src.size)

        repeat(passes.coerceIn(1, 3)) {
            // Horizontal pass (premultiplied accumulation)
            for (y in 0 until h) {
                val rowOff = y * w
                var sumA = 0L
                var sumR = 0L
                var sumG = 0L
                var sumB = 0L
                val win = r * 2 + 1
                for (kx in -r..r) {
                    val px = src[rowOff + kx.coerceIn(0, w - 1)]
                    val a = (px ushr 24) and 0xFF
                    sumA += a
                    sumR += ((px ushr 16) and 0xFF) * a
                    sumG += ((px ushr 8) and 0xFF) * a
                    sumB += (px and 0xFF) * a
                }
                for (x in 0 until w) {
                    val outA = (sumA / win).toInt().coerceIn(0, 255)
                    tmp[rowOff + x] = if (sumA > 0L && outA > 0) {
                        val outR = (sumR / sumA).toInt().coerceIn(0, 255)
                        val outG = (sumG / sumA).toInt().coerceIn(0, 255)
                        val outB = (sumB / sumA).toInt().coerceIn(0, 255)
                        (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
                    } else 0
                    val rem = src[rowOff + (x - r).coerceIn(0, w - 1)]
                    val add = src[rowOff + (x + r + 1).coerceIn(0, w - 1)]
                    val remA = (rem ushr 24) and 0xFF
                    val addA = (add ushr 24) and 0xFF
                    sumA += addA - remA
                    sumR += ((add ushr 16) and 0xFF) * addA - ((rem ushr 16) and 0xFF) * remA
                    sumG += ((add ushr 8) and 0xFF) * addA - ((rem ushr 8) and 0xFF) * remA
                    sumB += (add and 0xFF) * addA - (rem and 0xFF) * remA
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var sumA = 0L
                var sumR = 0L
                var sumG = 0L
                var sumB = 0L
                val win = r * 2 + 1
                for (ky in -r..r) {
                    val px = tmp[ky.coerceIn(0, h - 1) * w + x]
                    val a = (px ushr 24) and 0xFF
                    sumA += a
                    sumR += ((px ushr 16) and 0xFF) * a
                    sumG += ((px ushr 8) and 0xFF) * a
                    sumB += (px and 0xFF) * a
                }
                for (y in 0 until h) {
                    val outA = (sumA / win).toInt().coerceIn(0, 255)
                    dst[y * w + x] = if (sumA > 0L && outA > 0) {
                        val outR = (sumR / sumA).toInt().coerceIn(0, 255)
                        val outG = (sumG / sumA).toInt().coerceIn(0, 255)
                        val outB = (sumB / sumA).toInt().coerceIn(0, 255)
                        (outA shl 24) or (outR shl 16) or (outG shl 8) or outB
                    } else 0
                    val rem = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                    val add = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    val remA = (rem ushr 24) and 0xFF
                    val addA = (add ushr 24) and 0xFF
                    sumA += addA - remA
                    sumR += ((add ushr 16) and 0xFF) * addA - ((rem ushr 16) and 0xFF) * remA
                    sumG += ((add ushr 8) and 0xFF) * addA - ((rem ushr 8) and 0xFF) * remA
                    sumB += (add and 0xFF) * addA - (rem and 0xFF) * remA
                }
            }
            val swap = src
            src = dst
            dst = swap
        }
        return src
    }

    private fun applySoftBlurStroke(
        targetCanvas: Canvas,
        sourceBitmap: Bitmap,
        el: StrokeElement,
        width: Float,
        height: Float,
        baseScale: Float,
        scaleX: Float,
        scaleY: Float,
    ) {
        if (el.points.isEmpty()) return
        val strength = el.blurStrength.coerceIn(0.1f, 1f)
        val strokePx = (el.strokeWidthNorm * baseScale).coerceAtLeast(3f)
        val pad = (strokePx * (1.8f + strength * 1.1f)).coerceAtLeast(16f)

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in el.points) {
            val px = p.x * width
            val py = p.y * height
            if (px < minX) minX = px
            if (py < minY) minY = py
            if (px > maxX) maxX = px
            if (py > maxY) maxY = py
        }
        val bLeft = ((minX - pad) * scaleX).toInt().coerceIn(0, sourceBitmap.width - 1)
        val bTop = ((minY - pad) * scaleY).toInt().coerceIn(0, sourceBitmap.height - 1)
        val bRight = ((maxX + pad) * scaleX).toInt().coerceIn(bLeft + 1, sourceBitmap.width)
        val bBottom = ((maxY + pad) * scaleY).toInt().coerceIn(bTop + 1, sourceBitmap.height)
        val cropW = bRight - bLeft
        val cropH = bBottom - bTop
        if (cropW < 2 || cropH < 2) return

        val maxDim = maxOf(cropW, cropH)
        val downScale = when {
            maxDim > 720 -> 0.30f
            maxDim > 360 -> 0.42f
            else -> 0.55f
        }
        val dw = (cropW * downScale).toInt().coerceIn(4, cropW)
        val dh = (cropH * downScale).toInt().coerceIn(4, cropH)

        val crop = Bitmap.createBitmap(sourceBitmap, bLeft, bTop, cropW, cropH)
        val small = Bitmap.createScaledBitmap(crop, dw, dh, true)
        if (small !== crop) crop.recycle()

        val pixels = IntArray(dw * dh)
        small.getPixels(pixels, 0, dw, 0, 0, dw, dh)
        var anyOpaque = false
        for (px in pixels) {
            if ((px ushr 24) != 0) {
                anyOpaque = true
                break
            }
        }
        if (!anyOpaque) {
            small.recycle()
            val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = el.colorArgb.toInt()
                alpha = (el.opacity.coerceIn(0f, 1f) * (16f + strength * 24f)).toInt().coerceIn(4, 48)
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = (strokePx * 2.2f).coerceAtLeast(4f)
                maskFilter = BlurMaskFilter((strokePx * (0.4f + strength * 0.55f)).coerceAtLeast(1.5f), BlurMaskFilter.Blur.NORMAL)
            }
            if (el.points.size == 1) {
                val p = el.points.first()
                targetCanvas.drawCircle(p.x * width, p.y * height, strokePx * 1.1f, Paint(hintPaint).apply { style = Paint.Style.FILL })
            } else {
                targetCanvas.drawPath(BrushStampRenderer.buildSmoothPath(el.points, width, height), hintPaint)
            }
            return
        }

        val radius = (1.5f + strength * 9.5f).toInt().coerceIn(1, 14)
        val blurredPixels = boxBlurArgb(pixels, dw, dh, radius, passes = 2)
        small.setPixels(blurredPixels, 0, dw, 0, 0, dw, dh)

        val dstRect = RectF(bLeft / scaleX, bTop / scaleY, bRight / scaleX, bBottom / scaleY)
        val maskBmp = Bitmap.createBitmap(cropW, cropH, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(maskBmp)
        maskCanvas.translate(-bLeft.toFloat(), -bTop.toFloat())
        maskCanvas.scale(scaleX, scaleY)

        val maskStrokeW = (strokePx * (1.7f + strength * 1.0f)).coerceAtLeast(4f)
        val featherPx = (strokePx * (0.4f + strength * 0.7f)).coerceAtLeast(1.5f)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = (el.opacity.coerceIn(0f, 1f) * (105f + strength * 150f)).toInt().coerceIn(25, 255)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = maskStrokeW
            maskFilter = BlurMaskFilter(featherPx, BlurMaskFilter.Blur.NORMAL)
        }
        if (el.points.size == 1) {
            val p = el.points.first()
            maskCanvas.drawCircle(p.x * width, p.y * height, maskStrokeW * 0.55f, Paint(maskPaint).apply { style = Paint.Style.FILL })
        } else {
            maskCanvas.drawPath(BrushStampRenderer.buildSmoothPath(el.points, width, height), maskPaint)
        }

        val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        val composeCanvas = Canvas(maskBmp)
        composeCanvas.drawBitmap(small, Rect(0, 0, dw, dh), Rect(0, 0, cropW, cropH), srcInPaint)
        small.recycle()

        val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (el.opacity.coerceIn(0f, 1f) * (120f + strength * 135f)).toInt().coerceIn(30, 255)
        }
        targetCanvas.drawBitmap(maskBmp, null, dstRect, blendPaint)
        maskBmp.recycle()
    }

    /**
     * Pure-Kotlin premultiplied-alpha pixel smudge along a local-space polyline.
     * Picks up color and alpha from under the brush start and drags/blends it smoothly
     * along subsequent points with zero dark fringes on transparent edges.
     */
    internal fun smudgePixelsAlongPath(
        pixels: IntArray,
        w: Int,
        h: Int,
        pointsPx: List<Pair<Float, Float>>,
        radiusPx: Int,
        strength: Float = 0.72f,
        fallbackColorArgb: Int = 0,
    ) {
        if (w < 2 || h < 2 || pointsPx.size < 2) return
        val r = radiusPx.coerceIn(2, 40)
        val kSize = r * 2 + 1
        val carryA = FloatArray(kSize * kSize)
        val carryR = FloatArray(kSize * kSize) // premultiplied R
        val carryG = FloatArray(kSize * kSize) // premultiplied G
        val carryB = FloatArray(kSize * kSize) // premultiplied B
        val falloff = FloatArray(kSize * kSize)
        val rSq = (r * r).toFloat()

        for (ky in -r..r) {
            for (kx in -r..r) {
                val dSq = (kx * kx + ky * ky).toFloat()
                if (dSq <= rSq) {
                    val dNorm = kotlin.math.sqrt(dSq) / r.toFloat()
                    falloff[(ky + r) * kSize + (kx + r)] = (1f - dNorm) * (1f - dNorm)
                }
            }
        }

        // Seed pickup buffer at stroke start
        val sx0 = pointsPx.first().first.toInt()
        val sy0 = pointsPx.first().second.toInt()
        var seededAlpha = 0f
        for (ky in -r..r) {
            val py = sy0 + ky
            if (py !in 0 until h) continue
            for (kx in -r..r) {
                val px = sx0 + kx
                if (px !in 0 until w) continue
                val idx = (ky + r) * kSize + (kx + r)
                val c = pixels[py * w + px]
                val a = ((c ushr 24) and 0xFF) / 255f
                carryA[idx] = a
                carryR[idx] = (((c ushr 16) and 0xFF) / 255f) * a
                carryG[idx] = (((c ushr 8) and 0xFF) / 255f) * a
                carryB[idx] = ((c and 0xFF) / 255f) * a
                seededAlpha += a
            }
        }
        // If starting on empty transparent space, softly tint pickup with fallback brush color
        if (seededAlpha < 0.01f && ((fallbackColorArgb ushr 24) and 0xFF) > 0) {
            val fa = 0.25f * strength.coerceIn(0.1f, 1f)
            val fr = ((fallbackColorArgb ushr 16) and 0xFF) / 255f * fa
            val fg = ((fallbackColorArgb ushr 8) and 0xFF) / 255f * fa
            val fb = (fallbackColorArgb and 0xFF) / 255f * fa
            for (i in carryA.indices) {
                if (falloff[i] > 0f) {
                    carryA[i] = fa
                    carryR[i] = fr
                    carryG[i] = fg
                    carryB[i] = fb
                }
            }
        }

        val blendBase = strength.coerceIn(0.1f, 1f) * 0.85f
        val absorbRate = 0.26f
        val stepPx = (r * 0.35f).coerceAtLeast(1f)

        for (seg in 0 until pointsPx.size - 1) {
            val (x0, y0) = pointsPx[seg]
            val (x1, y1) = pointsPx[seg + 1]
            val dist = hypot(x1 - x0, y1 - y0)
            if (dist < 0.5f) continue
            val steps = kotlin.math.ceil(dist / stepPx).toInt().coerceIn(1, 256)
            for (s in 1..steps) {
                val t = s.toFloat() / steps.toFloat()
                val cx = (x0 + (x1 - x0) * t).toInt()
                val cy = (y0 + (y1 - y0) * t).toInt()
                for (ky in -r..r) {
                    val py = cy + ky
                    if (py !in 0 until h) continue
                    val rowOff = py * w
                    val kRowOff = (ky + r) * kSize
                    for (kx in -r..r) {
                        val px = cx + kx
                        if (px !in 0 until w) continue
                        val kIdx = kRowOff + (kx + r)
                        val wFall = falloff[kIdx]
                        if (wFall <= 0.001f) continue

                        val pIdx = rowOff + px
                        val dst = pixels[pIdx]
                        val dA = ((dst ushr 24) and 0xFF) / 255f
                        val dR = (((dst ushr 16) and 0xFF) / 255f) * dA
                        val dG = (((dst ushr 8) and 0xFF) / 255f) * dA
                        val dB = ((dst and 0xFF) / 255f) * dA

                        val amt = (wFall * blendBase).coerceIn(0f, 0.92f)
                        val outA = (dA + (carryA[kIdx] - dA) * amt).coerceIn(0f, 1f)
                        val outR = (dR + (carryR[kIdx] - dR) * amt).coerceIn(0f, 1f)
                        val outG = (dG + (carryG[kIdx] - dG) * amt).coerceIn(0f, 1f)
                        val outB = (dB + (carryB[kIdx] - dB) * amt).coerceIn(0f, 1f)

                        pixels[pIdx] = if (outA > 0.004f) {
                            val aByte = (outA * 255f).toInt().coerceIn(0, 255)
                            val rByte = ((outR / outA) * 255f).toInt().coerceIn(0, 255)
                            val gByte = ((outG / outA) * 255f).toInt().coerceIn(0, 255)
                            val bByte = ((outB / outA) * 255f).toInt().coerceIn(0, 255)
                            (aByte shl 24) or (rByte shl 16) or (gByte shl 8) or bByte
                        } else 0

                        // Update carried sample gently with previous destination pixel
                        carryA[kIdx] += (dA - carryA[kIdx]) * absorbRate
                        carryR[kIdx] += (dR - carryR[kIdx]) * absorbRate
                        carryG[kIdx] += (dG - carryG[kIdx]) * absorbRate
                        carryB[kIdx] += (dB - carryB[kIdx]) * absorbRate
                    }
                }
            }
        }
    }

    private fun applyPixelSmudgeStroke(
        targetCanvas: Canvas,
        sourceBitmap: Bitmap,
        el: StrokeElement,
        width: Float,
        height: Float,
        baseScale: Float,
        scaleX: Float,
        scaleY: Float,
    ) {
        if (el.points.size < 2) return
        val strength = el.opacity.coerceIn(0.15f, 1f)
        val strokePx = (el.strokeWidthNorm * baseScale).coerceAtLeast(4f)
        val pad = (strokePx * 2.0f).coerceAtLeast(18f)

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in el.points) {
            val px = p.x * width
            val py = p.y * height
            if (px < minX) minX = px
            if (py < minY) minY = py
            if (px > maxX) maxX = px
            if (py > maxY) maxY = py
        }
        val bLeft = ((minX - pad) * scaleX).toInt().coerceIn(0, sourceBitmap.width - 1)
        val bTop = ((minY - pad) * scaleY).toInt().coerceIn(0, sourceBitmap.height - 1)
        val bRight = ((maxX + pad) * scaleX).toInt().coerceIn(bLeft + 1, sourceBitmap.width)
        val bBottom = ((maxY + pad) * scaleY).toInt().coerceIn(bTop + 1, sourceBitmap.height)
        val cropW = bRight - bLeft
        val cropH = bBottom - bTop
        if (cropW < 2 || cropH < 2) return

        val maxDim = maxOf(cropW, cropH)
        val downScale = when {
            maxDim > 720 -> 0.42f
            maxDim > 360 -> 0.60f
            else -> 0.85f
        }
        val dw = (cropW * downScale).toInt().coerceIn(4, cropW)
        val dh = (cropH * downScale).toInt().coerceIn(4, cropH)
        val sx = dw.toFloat() / cropW.toFloat()
        val sy = dh.toFloat() / cropH.toFloat()

        val crop = Bitmap.createBitmap(sourceBitmap, bLeft, bTop, cropW, cropH)
        val work = Bitmap.createScaledBitmap(crop, dw, dh, true)
        if (work !== crop) crop.recycle()

        val pixels = IntArray(dw * dh)
        work.getPixels(pixels, 0, dw, 0, 0, dw, dh)

        val localPts = el.points.map { p ->
            val lx = (p.x * width * scaleX - bLeft) * sx
            val ly = (p.y * height * scaleY - bTop) * sy
            lx to ly
        }
        val radiusPx = (strokePx * 1.15f * scaleX * sx).toInt().coerceIn(2, 34)
        smudgePixelsAlongPath(
            pixels = pixels,
            w = dw,
            h = dh,
            pointsPx = localPts,
            radiusPx = radiusPx,
            strength = strength,
            fallbackColorArgb = el.colorArgb.toInt(),
        )
        work.setPixels(pixels, 0, dw, 0, 0, dw, dh)

        val dstRect = RectF(bLeft / scaleX, bTop / scaleY, bRight / scaleX, bBottom / scaleY)
        val replacePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
        }
        targetCanvas.drawBitmap(work, Rect(0, 0, dw, dh), dstRect, replacePaint)
        work.recycle()
    }

    /**
     * Renders [elements] in exact original z-order, routing contiguous runs of elements that
     * carry an active [com.example.data.model.TagEffectRule] through [CreativeEffectsEngine]
     * so live tag FX stay completely non-destructive and lossless across frames.
     */
    private fun drawElementsWithTagFx(
        targetCanvas: Canvas,
        elements: List<StrokeElement>,
        activeTagFx: Map<String, com.example.data.model.LayerEffectConfig>,
        width: Float,
        height: Float,
        baseScale: Float,
    ) {
        if (width < 4f || height < 4f) {
            elements.forEach { drawElement(targetCanvas, it, width, height, baseScale, false) }
            return
        }
        val bmpW = width.toInt().coerceIn(4, 1280)
        val bmpH = height.toInt().coerceIn(4, 1280)
        val sx = bmpW.toFloat() / width
        val sy = bmpH.toFloat() / height
        val dst = RectF(0f, 0f, width, height)

        var idx = 0
        while (idx < elements.size) {
            val el = elements[idx]
            val tagId = el.trackerTagId
            val fx = if (tagId != null) activeTagFx[tagId] else null
            if (fx == null || fx.isDefault) {
                drawElement(targetCanvas, el, width, height, baseScale, false)
                idx++
                continue
            }
            val run = ArrayList<StrokeElement>()
            while (idx < elements.size && elements[idx].trackerTagId == tagId) {
                run.add(elements[idx])
                idx++
            }
            val visibleRun = run.filter { !it.isHidden }
            if (visibleRun.isEmpty()) continue

            val runBmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val runCanvas = Canvas(runBmp)
            runCanvas.save()
            runCanvas.scale(sx, sy)
            var runBounds: RectF? = null
            for (rEl in visibleRun) {
                drawElement(runCanvas, rEl, width, height, baseScale, false)
                if (!rEl.isEraser) {
                    computeElementBounds(rEl)?.let { b ->
                        runBounds = if (runBounds == null) RectF(b) else runBounds!!.also { it.union(b) }
                    }
                }
            }
            runCanvas.restore()

            val processed = CreativeEffectsEngine.processBitmap(
                src = runBmp,
                fx = fx,
                includeColorMatrix = true,
                includePerspective = true,
            )
            if (fx.hasReflection) {
                CreativeEffectsEngine.drawReflectionOfBitmap(
                    canvas = targetCanvas,
                    sourceBmp = processed,
                    boundsNorm = runBounds,
                    fx = fx,
                    width = width,
                    height = height,
                    alphaMultiplier = 1f,
                )
            }
            if (fx.hasShadow) {
                val blurRad = (fx.shadowBlur * (width / 720f)).coerceAtLeast(1f)
                val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = PorterDuffColorFilter(fx.shadowColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
                    maskFilter = BlurMaskFilter(blurRad, BlurMaskFilter.Blur.NORMAL)
                }
                val ox = fx.shadowOffsetX * width
                val oy = fx.shadowOffsetY * height
                targetCanvas.drawBitmap(processed, null, RectF(ox, oy, width + ox, height + oy), shPaint)
            }
            if (fx.glowRadius > 0.2f) {
                val glowRad = (fx.glowRadius * (width / 720f)).coerceAtLeast(1f)
                val glPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = PorterDuffColorFilter(fx.glowColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
                    maskFilter = BlurMaskFilter(glowRad, BlurMaskFilter.Blur.NORMAL)
                }
                targetCanvas.drawBitmap(processed, null, dst, glPaint)
            }
            targetCanvas.drawBitmap(processed, null, dst, null)
            if (fx.hasDispersion) {
                val particles = CreativeEffectsEngine.generateDispersionParticles(visibleRun, fx)
                CreativeEffectsEngine.drawDispersionParticles(targetCanvas, particles, width, height, 1f)
            }
            if (processed !== runBmp && !processed.isRecycled) processed.recycle()
            runBmp.recycle()
        }
    }

    /**
     * Applies active skeleton skin bindings and rigid prop attachments non-destructively
     * without mutating rest-pose source elements.
     */
    fun resolveDeformedElements(
        elements: List<StrokeElement>,
        skeletons: List<SkeletonData>,
        frameIndex: Int? = null,
    ): List<StrokeElement> {
        if (elements.isEmpty() || skeletons.isEmpty()) return elements
        val hasAnyBinding = skeletons.any { it.skinBindings.isNotEmpty() || it.rigidAttachments.isNotEmpty() }
        if (!hasAnyBinding) return elements

        val evaluatedSkeletons = if (frameIndex != null) {
            skeletons.map { SkeletonEngine.evaluateSkeletonAtFrame(it, frameIndex) }
        } else {
            skeletons
        }

        return elements.map { el ->
            var current = el
            for (sk in evaluatedSkeletons) {
                val rigid = sk.rigidAttachments.firstOrNull {
                    (it.elementId != null && it.elementId == el.id) ||
                        (!it.partId.isNullOrBlank() && it.partId.equals(el.partId, ignoreCase = true))
                }
                if (rigid != null) {
                    current = SkeletonEngine.applyRigidAttachment(current, rigid, sk)
                    break
                }
                val binding = sk.skinBindings.firstOrNull { it.elementId == el.id }
                if (binding != null) {
                    current = SkeletonEngine.deformElement(current, sk, binding)
                    break
                }
            }
            current
        }
    }

    /**
     * Draws Klad-style skeletal bone diamonds, joint pivots, and 2-bone IK target rings
     * (amber when reachable, red ring when out of reach/clamped).
     */
    fun drawSkeletonOverlay(
        canvas: Canvas,
        skeletons: List<SkeletonData>,
        width: Float,
        height: Float,
        selectedBoneId: String? = null,
    ) {
        val boneFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val boneStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val jointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val ikPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.8f
        }

        skeletons.filter { it.isVisible }.forEach { sk ->
            val poses = SkeletonEngine.evaluateWorldPoses(sk, useRestPose = false)
            val (_, reachability) = SkeletonEngine.applyIkTargets(sk)

            sk.bones.filter { it.isVisible }.forEach { bone ->
                val p = poses[bone.id] ?: return@forEach
                val sx = p.startX * width
                val sy = p.startY * height
                val ex = p.endX * width
                val ey = p.endY * height
                val dx = ex - sx
                val dy = ey - sy
                val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val midX = sx + dx * 0.25f
                val midY = sy + dy * 0.25f
                val halfW = (len * 0.14f).coerceIn(5f, 16f)

                val diamond = Path().apply {
                    moveTo(sx, sy)
                    lineTo(midX + nx * halfW, midY + ny * halfW)
                    lineTo(ex, ey)
                    lineTo(midX - nx * halfW, midY - ny * halfW)
                    close()
                }
                val isSelected = bone.id == selectedBoneId
                val baseColor = bone.colorArgb.toInt()
                boneFill.color = Color.argb(if (isSelected) 125 else 72, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                boneStroke.color = if (isSelected) Color.WHITE else baseColor
                boneStroke.strokeWidth = if (isSelected) 3.2f else 2f
                canvas.drawPath(diamond, boneFill)
                canvas.drawPath(diamond, boneStroke)

                jointPaint.color = if (isSelected) Color.parseColor("#FF1F71") else Color.WHITE
                canvas.drawCircle(sx, sy, if (isSelected) 6.5f else 4.5f, jointPaint)
                jointPaint.color = baseColor
                canvas.drawCircle(ex, ey, 3.2f, jointPaint)
            }

            sk.ikTargets.filter { it.enabled }.forEach { target ->
                val tx = target.targetX * width
                val ty = target.targetY * height
                val ok = reachability[target.id] ?: true
                ikPaint.color = if (ok) Color.parseColor("#FFB800") else Color.parseColor("#FF4D6D")
                canvas.drawCircle(tx, ty, 11f, ikPaint)
                canvas.drawLine(tx - 15f, ty, tx + 15f, ty, ikPaint)
                canvas.drawLine(tx, ty - 15f, tx, ty + 15f, ikPaint)
            }
        }
    }

    /**
     * Draws M6 motion-arc trajectories, spacing dots, Contact/Passing/Release event markers,
     * and loop-seam gap indicators for semantic parts on [activeLayerIndex].
     * Falls back to FrameTag.KEY transform arc when no semantic partId spans >= 2 frames.
     */
    fun drawMotionArcsOverlay(
        canvas: Canvas,
        project: ProjectData,
        activeLayerIndex: Int,
        currentFrameIndex: Int,
        width: Float,
        height: Float,
    ) {
        val layer = project.layers.getOrNull(activeLayerIndex) ?: return
        val partIds = layer.frames.flatMap { f -> f.elements.mapNotNull { it.partId?.takeIf { id -> id.isNotBlank() } } }
            .distinct()
            .take(6)

        val arcPalette = intArrayOf(
            Color.parseColor("#00E5A3"),
            Color.parseColor("#3E95FF"),
            Color.parseColor("#FFB800"),
            Color.parseColor("#FF66A1"),
            Color.parseColor("#B388FF"),
            Color.parseColor("#7AD7F0"),
        )

        val activeClip = project.animationClips.firstOrNull { currentFrameIndex in it.startFrame..it.endFrame }
            ?: project.animationClips.firstOrNull()
        val eventByFrame = activeClip?.events?.associateBy { activeClip.startFrame + it.frameOffset }.orEmpty()

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (min(width, height) * 0.022f).coerceIn(14f, 24f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val seamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF4D6D")
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            pathEffect = DashPathEffect(floatArrayOf(9f, 7f), 0f)
        }

        var drewSemantic = false
        partIds.forEachIndexed { pIdx, partId ->
            val samples = MotionAnalysisEngine.samplePartMotionPath(layer.frames, partId)
            if (samples.size < 2) return@forEachIndexed
            drewSemantic = true
            val color = arcPalette[pIdx % arcPalette.size]
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = Color.argb(205, Color.red(color), Color.green(color), Color.blue(color))
                style = Paint.Style.STROKE
                strokeWidth = 3f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            val path = Path()
            samples.forEachIndexed { idx, s ->
                val sx = s.x * width
                val sy = s.y * height
                if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
            }
            canvas.drawPath(path, linePaint)

            samples.forEach { s ->
                val sx = s.x * width
                val sy = s.y * height
                val ev = eventByFrame[s.frameIndex]
                val isCur = s.frameIndex == currentFrameIndex
                when {
                    ev != null -> {
                        val r = if (isCur) 10f else 7.5f
                        val diamond = Path().apply {
                            moveTo(sx, sy - r)
                            lineTo(sx + r, sy)
                            lineTo(sx, sy + r)
                            lineTo(sx - r, sy)
                            close()
                        }
                        dotPaint.color = if (ev.kind == "CONTACT") Color.parseColor("#FFB800") else Color.parseColor("#00E5A3")
                        canvas.drawPath(diamond, dotPaint)
                        canvas.drawText(ev.kind.take(4), sx + r + 4f, sy + 5f, labelPaint)
                        dotPaint.color = color
                    }
                    else -> {
                        canvas.drawCircle(sx, sy, if (isCur) 8f else 4.5f, dotPaint)
                    }
                }
            }

            // Loop seam indicator when looping and gap exceeds threshold
            if (activeClip?.loop != false) {
                val first = samples.first()
                val last = samples.last()
                val gap = hypot((last.x - first.x).toDouble(), (last.y - first.y).toDouble()).toFloat()
                if (gap > 0.04f) {
                    canvas.drawLine(last.x * width, last.y * height, first.x * width, first.y * height, seamPaint)
                }
            }
        }

        if (!drewSemantic) {
            val keyPts = layer.frames.mapIndexedNotNull { idx, f ->
                if (f.tag == com.example.data.model.FrameTag.KEY) {
                    Triple(idx, (0.5f + f.transform.offsetX) * width, (0.5f + f.transform.offsetY) * height)
                } else null
            }
            if (keyPts.size >= 2) {
                val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(190, 255, 209, 102)
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                }
                val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 209, 102)
                    style = Paint.Style.FILL
                }
                val path = Path()
                path.moveTo(keyPts[0].second, keyPts[0].third)
                for (i in 1 until keyPts.size) path.lineTo(keyPts[i].second, keyPts[i].third)
                canvas.drawPath(path, arcPaint)
                keyPts.forEach { (fIdx, x, y) ->
                    canvas.drawCircle(x, y, if (fIdx == currentFrameIndex) 9f else 6f, nodePaint)
                }
            }
        }
    }

    /**
     * Renders unresolved pinned canvas annotations directly on the editor viewport so human
     * animators can see the exact same frame-scoped and global notes that the AI inspects.
     * Intentionally called only in interactive canvas view — never included in exports.
     */
    fun drawAnnotationsOverlay(
        canvas: Canvas,
        project: ProjectData,
        currentFrameIndex: Int,
        width: Float,
        height: Float,
    ) {
        if (width <= 1f || height <= 1f || project.annotations.isEmpty()) return
        val visible = project.annotations.filter {
            !it.isResolved && (it.frameIndex == null || it.frameIndex == currentFrameIndex)
        }
        if (visible.isEmpty()) return

        val pinRadius = (minOf(width, height) * 0.018f).coerceIn(10f, 18f)
        val textSize = (minOf(width, height) * 0.022f).coerceIn(18f, 28f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 22, 24, 34)
            style = Paint.Style.FILL
        }
        val frameBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 184, 0)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val globalBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 212, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val pinFillFrame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 184, 0)
            style = Paint.Style.FILL
        }
        val pinFillGlobal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 212, 255)
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.textSize = textSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 20, 28)
            this.textSize = pinRadius * 1.15f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val usedOffsets = mutableMapOf<Int, Int>()
        visible.forEachIndexed { idx, note ->
            val rawX = (note.x.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0.06f, 0.94f) * width
            val rawY = (note.y.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0.06f, 0.94f) * height
            // Stagger overlapping pins placed at the same default location
            val bucketKey = ((rawX / 40f).toInt() * 1000) + (rawY / 40f).toInt()
            val stackIdx = usedOffsets.getOrDefault(bucketKey, 0)
            usedOffsets[bucketKey] = stackIdx + 1
            val cx = rawX.coerceIn(pinRadius + 6f, width - pinRadius - 6f)
            val cy = (rawY + stackIdx * (pinRadius * 2.8f + 10f))
                .coerceIn(pinRadius + 6f, height - pinRadius - 6f)

            val isFrameScoped = note.frameIndex != null
            val pinPaint = if (isFrameScoped) pinFillFrame else pinFillGlobal
            val borderPaint = if (isFrameScoped) frameBorder else globalBorder

            val label = note.text.trim().replace('\n', ' ').let {
                if (it.length > 26) it.take(25) + "…" else it
            }
            val textW = textPaint.measureText(label)
            val padH = 12f
            val pillH = maxOf(pinRadius * 2f + 4f, textSize + 14f)
            val pillW = textW + padH * 2f
            val placeLeft = cx + pinRadius + 8f + pillW > width - 8f
            val pillLeft = if (placeLeft) (cx - pinRadius - 8f - pillW).coerceAtLeast(8f) else cx + pinRadius + 8f
            val pillTop = (cy - pillH / 2f).coerceIn(6f, (height - pillH - 6f).coerceAtLeast(6f))
            val pillRect = RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH)

            canvas.drawRoundRect(pillRect, pillH * 0.45f, pillH * 0.45f, pillBg)
            canvas.drawRoundRect(pillRect, pillH * 0.45f, pillH * 0.45f, borderPaint)
            val fm = textPaint.fontMetrics
            val baseline = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, pillRect.left + padH, baseline, textPaint)

            canvas.drawCircle(cx, cy, pinRadius, pinPaint)
            val nfm = numPaint.fontMetrics
            canvas.drawText("${idx + 1}", cx, cy - (nfm.ascent + nfm.descent) / 2f, numPaint)
        }
    }

    /**
     * Builds a LinearGradient or RadialGradient shader from optional multi-stop [stops]
     * (sorted and clamped to 0..1), falling back cleanly to 2-stop start/end colors.
     */
    internal fun buildGradientShader(
        style: GradientStyle,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        startColorArgb: Long,
        endColorArgb: Long,
        stops: List<GradientStop> = emptyList(),
        radiusFactor: Float = 0.6f,
    ): Shader {
        val bw = (right - left).coerceAtLeast(1f)
        val bh = (bottom - top).coerceAtLeast(1f)
        val cx = (left + right) * 0.5f
        val cy = (top + bottom) * 0.5f
        val validStops = if (stops.size >= 2) {
            stops.sortedBy { it.offset }
        } else {
            emptyList()
        }
        val colors: IntArray
        val positions: FloatArray?
        if (validStops.size >= 2) {
            colors = IntArray(validStops.size) { validStops[it].colorArgb.toInt() }
            positions = FloatArray(validStops.size) { validStops[it].offset.coerceIn(0f, 1f) }
        } else {
            colors = intArrayOf(startColorArgb.toInt(), endColorArgb.toInt())
            positions = null
        }
        return if (style == GradientStyle.RADIAL) {
            val rad = (maxOf(bw, bh) * radiusFactor).coerceAtLeast(4f)
            RadialGradient(cx, cy, rad, colors, positions, Shader.TileMode.CLAMP)
        } else {
            LinearGradient(cx, top, cx, top + bh, colors, positions, Shader.TileMode.CLAMP)
        }
    }
}

