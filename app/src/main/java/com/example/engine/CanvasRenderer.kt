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
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import com.example.data.model.BrushStyle
import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerRigConfig
import com.example.data.model.LetterboxPreset
import com.example.data.model.ModelSheetPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.OnionSkinConfig
import com.example.data.model.ProjectData
import com.example.data.model.SafeZoneMode
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.data.model.ShapeKind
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

    private val bitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            return size > 24
        }
    }

    fun clearImageCache() {
        bitmapCache.clear()
    }

    private fun loadBitmapCached(path: String): Bitmap? {
        bitmapCache[path]?.let { if (!it.isRecycled) return it }
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxDim = 1280
            var sample = 1
            while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, decodeOpts)?.also { bitmapCache[path] = it }
        }.getOrNull()
    }

    fun expandWithSymmetry(element: StrokeElement, symmetry: SymmetryMode): List<StrokeElement> {
        if (symmetry == SymmetryMode.OFF || element.fillColorArgb != null || element.fillBitmapPath != null || element.textContent != null) {
            return listOf(element)
        }
        val out = mutableListOf(element)
        fun mirrorPts(mx: Boolean, my: Boolean): StrokeElement {
            val mirrored = element.points.map { p ->
                NormalizedPoint(if (mx) 1f - p.x else p.x, if (my) 1f - p.y else p.y, p.pressure)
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
            if (el.id in selectedIds) {
                val b = computeElementBounds(el) ?: continue
                union = if (union == null) RectF(b) else union.also { it.union(b) }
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
        if (el.fillColorArgb != null || el.fillBitmapPath != null || el.points.isEmpty()) return null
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
            if (el.textContent != null && hitTestTextElement(el, rx, ry, extra)) {
                return el
            }
        }
        return null
    }

    fun findElementAt(frame: FrameData, normX: Float, normY: Float): StrokeElement? {
        val (rx, ry) = frameLocalPoint(frame, normX, normY)

        for (el in frame.elements.asReversed()) {
            if (el.isEraser || el.fillColorArgb != null || el.fillBitmapPath != null) continue
            if (el.textContent != null) {
                if (hitTestTextElement(el, rx, ry, extra = 0.035f)) return el
                continue
            }
            val b = computeElementBounds(el) ?: continue
            val extra = 0.03f
            if (rx >= b.left - extra && rx <= b.right + extra && ry >= b.top - extra && ry <= b.bottom + extra) {
                if (el.shapeKind != null) return el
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
            if (el.isEraser || el.fillColorArgb != null || el.fillBitmapPath != null || el.points.isEmpty()) continue
            val cx = el.points.sumOf { it.x.toDouble() }.toFloat() / el.points.size
            val cy = el.points.sumOf { it.y.toDouble() }.toFloat() / el.points.size
            if (pointInPolygon(cx, cy, localPoly) || el.points.any { pointInPolygon(it.x, it.y, localPoly) }) {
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
        applyCamera: Boolean = false,
        showCameraViewfinder: Boolean = false,
        showGuides: Boolean = false,
        showMotionHeatmap: Boolean = false,
        showRigOverlay: Boolean = false,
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
        val drawOnionBehind = includeOnionSkin && project.onionSkin.enabled && !project.onionSkin.drawOnTop

        project.layers.forEachIndexed { idx, layer ->
            if (!layer.isVisible) return@forEachIndexed

            val layerCamSave = canvas.save()
            if (cam != null) {
                applyParallaxCameraTransform(canvas, cam, layer.parallaxDepth, width, height)
            }

            if (drawOnionBehind && idx == safeActiveIdx) {
                drawOnionSkinsForLayer(canvas, layer, frameIndex, project.frameCount, width, height, project.onionSkin)
            }

            val liveStrokes = if (idx == safeActiveIdx && activeStroke != null) {
                expandWithSymmetry(activeStroke, project.symmetryMode)
            } else emptyList()

            val maskLayer = if (layer.clipToLayerBelow && idx > 0) {
                project.layers.getOrNull(idx - 1)?.takeIf { it.isVisible }
            } else null

            val resolvedTransform = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIndex)

            drawLayerFrame(
                canvas = canvas,
                layer = layer,
                frameIndex = frameIndex,
                width = width,
                height = height,
                tintColorArgb = null,
                alphaMultiplier = layer.opacity,
                activeStrokes = liveStrokes,
                selectedElementIds = if (idx == safeActiveIdx) {
                    if (selectedElementId != null) selectedElementIds + selectedElementId else selectedElementIds
                } else emptySet(),
                maskSourceLayer = maskLayer,
                overrideTransform = resolvedTransform,
            )

            if (includeOnionSkin && project.onionSkin.enabled && project.onionSkin.drawOnTop && idx == safeActiveIdx) {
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
            val lPath = Path()
            lPath.moveTo(lassoPolygon.first().x * width, lassoPolygon.first().y * height)
            for (i in 1 until lassoPolygon.size) {
                lPath.lineTo(lassoPolygon[i].x * width, lassoPolygon[i].y * height)
            }
            if (lassoPolygon.size >= 3) lPath.close()
            val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 255, 31, 113)
                style = Paint.Style.FILL
            }
            val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF1F71")
                style = Paint.Style.STROKE
                strokeWidth = 3f
                pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            canvas.drawPath(lPath, fillP)
            canvas.drawPath(lPath, strokeP)
        }

        if (showMotionHeatmap) {
            drawMotionHeatmapOverlay(canvas, project, frameIndex, width, height)
        }

        if (showRigOverlay) {
            val activeLayer = project.layers.getOrNull(safeActiveIdx)
            if (activeLayer != null && activeLayer.rigConfig.enabled) {
                drawRigOverlay(canvas, activeLayer.rigConfig, width, height)
            }
        }

        canvas.restoreToCount(overlaySave)

        // Draw CineCam framing viewfinder when editing camera keyframes
        if (showCameraViewfinder) {
            drawCameraViewfinder(canvas, width, height, project.evaluateCamera(frameIndex))
        }

        // Draw Ruler / Ellipse Compass / Perspective vanishing guides
        if (showGuides && project.guideConfig.mode != GuideMode.OFF) {
            drawGuides(canvas, width, height, project.guideConfig)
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
                val p = Paint().apply {
                    color = Color.argb((alpha * 0.34f).toInt(), 0, 0, 0)
                    strokeWidth = (height / 240f).coerceIn(1.5f, 3.5f)
                }
                val step = (height / 72f).coerceIn(5f, 12f)
                var y = 0f
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, p)
                    y += step
                }
            }
            ScreenOverlayMode.HALFTONE -> {
                val step = (min(width, height) / 26f).coerceIn(14f, 28f)
                val r = (step * 0.19f * config.intensity.coerceIn(0.3f, 1f)).coerceAtLeast(1.8f)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alpha * 0.26f).toInt(), 16, 12, 24)
                    style = Paint.Style.FILL
                }
                var y = step / 2f
                var row = 0
                while (y < height) {
                    var x = if (row % 2 == 0) step / 2f else step
                    while (x < width) {
                        canvas.drawCircle(x, y, r, p)
                        x += step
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

    private fun drawGuides(canvas: Canvas, width: Float, height: Float, guide: GuideConfig) {
        val cx = guide.centerX * width
        val cy = guide.centerY * height
        val accent = Color.parseColor("#00D4FF")
        val pink = Color.parseColor("#FF1F71")

        when (guide.mode) {
            GuideMode.OFF -> return
            GuideMode.RULER -> {
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(guide.angleDeg)
                val span = maxOf(width, height) * 1.4f
                val halfH = 26f
                // Translucent glass straight-edge body
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(38, 0, 212, 255)
                    style = Paint.Style.FILL
                }
                canvas.drawRect(-span, -halfH, span, halfH, bodyPaint)
                // Primary snapping edge
                val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    strokeWidth = 3f
                    style = Paint.Style.STROKE
                }
                canvas.drawLine(-span, 0f, span, 0f, edgePaint)
                val subtleEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(120, 0, 212, 255)
                    strokeWidth = 1.5f
                }
                canvas.drawLine(-span, -halfH, span, -halfH, subtleEdge)
                canvas.drawLine(-span, halfH, span, halfH, subtleEdge)
                // Tick marks
                val tickStep = min(width, height) / 14f
                var tx = -span
                var ti = 0
                while (tx <= span) {
                    val tLen = if (ti % 2 == 0) 14f else 7f
                    canvas.drawLine(tx, -halfH, tx, -halfH + tLen, subtleEdge)
                    tx += tickStep
                    ti++
                }
                // Pivot handle
                val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pink; style = Paint.Style.FILL }
                canvas.drawCircle(0f, 0f, 8f, knob)
                canvas.restore()
            }
            GuideMode.ELLIPSE -> {
                val rx = guide.radiusX * width
                val ry = guide.radiusY * height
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
                val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pink; style = Paint.Style.FILL }
                canvas.drawCircle(0f, 0f, 7f, knob)
                canvas.restore()
            }
            GuideMode.PERSPECTIVE_1PT, GuideMode.PERSPECTIVE_2PT -> {
                val hy = guide.horizonY * height
                val horizonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(170, 255, 31, 113)
                    strokeWidth = 2.4f
                    pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
                }
                canvas.drawLine(0f, hy, width, hy, horizonPaint)

                val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(95, 0, 212, 255)
                    strokeWidth = 1.6f
                }
                val vpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pink
                    style = Paint.Style.FILL
                }
                val vps = if (guide.mode == GuideMode.PERSPECTIVE_2PT) {
                    listOf(guide.vp1X * width, guide.vp2X * width)
                } else {
                    listOf(guide.vp1X * width)
                }
                val rayCount = 12
                val radius = maxOf(width, height) * 1.5f
                for (vx in vps) {
                    for (i in 0 until rayCount) {
                        val a = (i.toDouble() / rayCount) * Math.PI * 2.0
                        canvas.drawLine(vx, hy, vx + (cos(a) * radius).toFloat(), hy + (sin(a) * radius).toFloat(), rayPaint)
                    }
                    canvas.drawCircle(vx.coerceIn(10f, width - 10f), hy.coerceIn(10f, height - 10f), 9f, vpPaint)
                }
            }
        }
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
        val luminance = Color.luminance(bgArgb.toInt())
        val lineColor = if (luminance > 0.5f) Color.argb(38, 120, 130, 150) else Color.argb(36, 255, 255, 255)
        val majorColor = if (luminance > 0.5f) Color.argb(62, 100, 115, 140) else Color.argb(60, 255, 255, 255)
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.2f }
        val step = min(width, height) / 12f
        var x = step
        var col = 1
        while (x < width) {
            gridPaint.color = if (col % 3 == 0) majorColor else lineColor
            canvas.drawLine(x, 0f, x, height, gridPaint)
            x += step
            col++
        }
        var y = step
        var row = 1
        while (y < height) {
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
    ) {
        val frame: FrameData = layer.frames.getOrNull(frameIndex) ?: FrameData()
        val hasGradient = layer.backgroundGradientTopArgb != null && layer.backgroundGradientBottomArgb != null
        val hasStaticImg = layer.staticImagePath != null
        val hasFrameImg = frame.backgroundImagePath != null
        if (!hasGradient && !hasStaticImg && !hasFrameImg && frame.elements.isEmpty() && activeStrokes.isEmpty()) return

        val alphaInt = (alphaMultiplier.coerceIn(0f, 1f) * 255f).toInt()
        val hasEffects = tintColorArgb == null && !layer.effects.isDefault
        val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = alphaInt
            if (tintColorArgb != null) {
                colorFilter = PorterDuffColorFilter(tintColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
            } else {
                applyBlendMode(this, layer.blendMode)
                if (hasEffects && hasColorGrade(layer.effects)) {
                    colorFilter = buildColorEffectFilter(layer.effects)
                }
            }
        }

        if (tintColorArgb == null) {
            if (hasGradient) {
                val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, height,
                        layer.backgroundGradientTopArgb!!.toInt(),
                        layer.backgroundGradientBottomArgb!!.toInt(),
                        Shader.TileMode.CLAMP,
                    )
                    alpha = alphaInt
                }
                canvas.drawRect(0f, 0f, width, height, gp)
            }
            val imgPath = frame.backgroundImagePath ?: layer.staticImagePath
            if (imgPath != null) {
                loadBitmapCached(imgPath)?.let { bmp ->
                    val dest = calculateCenterCropRect(bmp.width, bmp.height, width, height)
                    val ip = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaInt }
                    canvas.drawBitmap(bmp, null, dest, ip)
                }
            }
        }

        if (frame.elements.isEmpty() && activeStrokes.isEmpty()) return

        val outerClipSave = if (maskSourceLayer != null && tintColorArgb == null) {
            canvas.saveLayer(0f, 0f, width, height, null)
        } else null

        // Non-destructive offset drop shadow pass behind the layer
        if (tintColorArgb == null && layer.effects.hasShadow) {
            val baseScale = min(width, height)
            val blurPx = (layer.effects.shadowBlur / 720f * baseScale).coerceIn(0f, 40f)
            val offX = layer.effects.shadowOffsetX * width
            val offY = layer.effects.shadowOffsetY * height
            val shadowColor = layer.effects.shadowColorArgb.toInt()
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
                for (el in frame.elements) {
                    if (!el.isEraser && el.fillColorArgb == null && el.fillBitmapPath == null) {
                        drawElement(canvas, el, width, height, baseScale, true)
                    }
                }
            } finally {
                canvas.restoreToCount(shadowSave)
            }
        }

        // Non-destructive soft glow halo pass behind the layer
        if (tintColorArgb == null && layer.effects.glowRadius > 0.2f) {
            val baseScale = min(width, height)
            val blurPx = (layer.effects.glowRadius / 720f * baseScale).coerceIn(1f, 36f)
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = (alphaMultiplier.coerceIn(0f, 1f) * 180f).toInt()
                colorFilter = PorterDuffColorFilter(layer.effects.glowColorArgb.toInt(), PorterDuff.Mode.SRC_IN)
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
                for (el in frame.elements) {
                    if (!el.isEraser && el.fillColorArgb == null && el.fillBitmapPath == null) {
                        drawElement(canvas, el, width, height, baseScale, true)
                    }
                }
            } finally {
                canvas.restoreToCount(glowSave)
            }
        }

        val saveCount = canvas.saveLayer(0f, 0f, width, height, layerPaint)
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
            for (el in frame.elements) {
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
            for (live in activeStrokes) {
                drawElement(canvas, live, width, height, baseScale, false)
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
            canvas.restoreToCount(saveCount)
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

    private fun drawElement(
        canvas: Canvas,
        el: StrokeElement,
        width: Float,
        height: Float,
        baseScale: Float,
        isOnionTint: Boolean,
    ) {
        if (el.fillBitmapPath != null) {
            loadBitmapCached(el.fillBitmapPath)?.let { bmp ->
                val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = (el.opacity.coerceIn(0f, 1f) * 255f).toInt()
                }
                canvas.drawBitmap(bmp, null, RectF(0f, 0f, width, height), p)
            }
            return
        }

        if (el.fillColorArgb != null) {
            if (!isOnionTint) {
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    val endCol = el.gradientEndColorArgb
                    if (endCol != null && el.gradientStyle != GradientStyle.NONE) {
                        shader = if (el.gradientStyle == GradientStyle.RADIAL) {
                            RadialGradient(
                                width * 0.5f, height * 0.5f, maxOf(width, height) * 0.65f,
                                el.fillColorArgb.toInt(), endCol.toInt(), Shader.TileMode.CLAMP,
                            )
                        } else {
                            LinearGradient(
                                0f, 0f, 0f, height,
                                el.fillColorArgb.toInt(), endCol.toInt(), Shader.TileMode.CLAMP,
                            )
                        }
                    } else {
                        color = el.fillColorArgb.toInt()
                    }
                    alpha = (el.opacity.coerceIn(0f, 1f) * 255f).toInt()
                }
                canvas.drawRect(0f, 0f, width, height, fillPaint)
            }
            return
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
                style = if (el.shapeFilled && el.shapeKind != null && el.shapeKind != ShapeKind.LINE && el.shapeKind != ShapeKind.ARROW) {
                    Paint.Style.FILL
                } else Paint.Style.STROKE
                BrushEngine.configureStrokePaint(this, el, strokePx, isOnionTint)
                // Gradient fill shader for filled shapes
                val endCol = el.gradientEndColorArgb
                if (el.shapeFilled && el.shapeKind != null && el.points.size >= 2 && endCol != null && el.gradientStyle != GradientStyle.NONE && !isOnionTint) {
                    val s = el.points.first()
                    val e = el.points.last()
                    val l = minOf(s.x, e.x) * width
                    val r = maxOf(s.x, e.x) * width
                    val t = minOf(s.y, e.y) * height
                    val b = maxOf(s.y, e.y) * height
                    shader = if (el.gradientStyle == GradientStyle.RADIAL) {
                        val rad = (maxOf(r - l, b - t) * 0.65f).coerceAtLeast(4f)
                        RadialGradient((l + r) * 0.5f, (t + b) * 0.5f, rad, el.colorArgb.toInt(), endCol.toInt(), Shader.TileMode.CLAMP)
                    } else {
                        LinearGradient(l, t, r, b, el.colorArgb.toInt(), endCol.toInt(), Shader.TileMode.CLAMP)
                    }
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
            drawShape(canvas, el.shapeKind, el.points.first(), el.points.last(), width, height, paint)
            return
        }

        if (el.isEraser) {
            if (el.points.isEmpty()) return
            if (el.points.size == 1) {
                val pt = el.points.first()
                val dotPaint = Paint(paint).apply { style = Paint.Style.FILL }
                canvas.drawCircle(pt.x * width, pt.y * height, strokePx * pt.pressure * 0.7f, dotPaint)
                return
            }
            val path = BrushStampRenderer.buildSmoothPath(el.points, width, height)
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
            ShapeKind.RECT -> canvas.drawRoundRect(rect, 8f, 8f, paint)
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
        fx.brightness != 0f || fx.contrast != 1f || fx.saturation != 1f || fx.hueShiftDeg != 0f

    private fun buildColorEffectFilter(fx: LayerEffectConfig): ColorMatrixColorFilter {
        val result = ColorMatrix()

        // Saturation
        if (fx.saturation != 1f) {
            val sat = ColorMatrix()
            sat.setSaturation(fx.saturation.coerceIn(0f, 2.5f))
            result.postConcat(sat)
        }

        // Hue shift via RGB luminance rotation approximation
        if (fx.hueShiftDeg != 0f) {
            val rad = Math.toRadians(fx.hueShiftDeg.toDouble())
            val cosV = cos(rad).toFloat()
            val sinV = sin(rad).toFloat()
            val lumR = 0.213f
            val lumG = 0.715f
            val lumB = 0.072f
            val hue = ColorMatrix(
                floatArrayOf(
                    lumR + cosV * (1f - lumR) + sinV * (-lumR), lumG + cosV * (-lumG) + sinV * (-lumG), lumB + cosV * (-lumB) + sinV * (1f - lumB), 0f, 0f,
                    lumR + cosV * (-lumR) + sinV * 0.143f, lumG + cosV * (1f - lumG) + sinV * 0.140f, lumB + cosV * (-lumB) + sinV * (-0.283f), 0f, 0f,
                    lumR + cosV * (-lumR) + sinV * (-(1f - lumR)), lumG + cosV * (-lumG) + sinV * lumG, lumB + cosV * (1f - lumB) + sinV * lumB, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            result.postConcat(hue)
        }

        // Contrast & Brightness
        val c = fx.contrast.coerceIn(0.2f, 2.5f)
        val t = (-0.5f * c + 0.5f) * 255f + fx.brightness.coerceIn(-120f, 120f)
        val bc = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        result.postConcat(bc)
        return ColorMatrixColorFilter(result)
    }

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
}
