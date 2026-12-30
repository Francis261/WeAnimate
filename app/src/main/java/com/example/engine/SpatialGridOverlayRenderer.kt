package com.example.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import com.example.ai.artist.spatial.SpatialGridEngine
import com.example.ai.artist.spatial.SpatialGridOverlayConfig
import com.example.ai.artist.spatial.SpatialOccupancyIndex
import com.example.data.model.ProjectData

/**
 * Editor-only non-exported canvas overlay renderer for the numbered adaptive spatial grid.
 *
 * IMPORTANT: Never call this from [CanvasRenderer.renderProjectFrameToBitmap], [GifEncoder],
 * [Mp4Exporter], or [SvgAndGameExportEngine]. It is exclusively rendered in the interactive
 * editor viewport when playback is stopped.
 */
object SpatialGridOverlayRenderer {

    private val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.25f
    }

    private val majorLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.0f
    }

    private val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textAlign = Paint.Align.LEFT
    }

    private val cellTextBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val occupancyFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val selectedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val selectedStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.8f
    }

    private val boundsStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
    }

    private val boundsLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textSize = 20f
    }

    private data class OccupancyCacheKey(
        val projectId: String,
        val frameIndex: Int,
        val cols: Int,
        val rows: Int,
        val aspectBucket: Int,
        val layerSignature: Int,
    )

    @Volatile
    private var lastCacheKey: OccupancyCacheKey? = null

    @Volatile
    private var lastOccupancyIndex: SpatialOccupancyIndex? = null

    private fun computeLayerSignature(project: ProjectData, frameIndex: Int): Int {
        var h = 17
        for (layer in project.layers) {
            h = 31 * h + layer.id.hashCode()
            h = 31 * h + (if (layer.isVisible) 1 else 0)
            h = 31 * h + (if (layer.isBackgroundFill) 1 else 0)
            h = 31 * h + layer.opacity.toBits()
            val els = layer.frames.getOrNull(frameIndex)?.elements
            h = 31 * h + (els?.size ?: 0)
            if (els != null && els.isNotEmpty()) {
                for (el in els) {
                    h = 31 * h + el.id.hashCode()
                    h = 31 * h + el.points.size
                    h = 31 * h + el.opacity.toBits()
                    h = 31 * h + el.strokeWidthNorm.toBits()
                    h = 31 * h + (el.label?.hashCode() ?: 0)
                    h = 31 * h + (el.characterId?.hashCode() ?: 0)
                    h = 31 * h + (el.partId?.hashCode() ?: 0)
                    h = 31 * h + (el.groupId?.hashCode() ?: 0)
                    val first = el.points.firstOrNull()
                    val last = el.points.lastOrNull()
                    if (first != null) {
                        h = 31 * h + first.x.toBits()
                        h = 31 * h + first.y.toBits()
                    }
                    if (last != null) {
                        h = 31 * h + last.x.toBits()
                        h = 31 * h + last.y.toBits()
                    }
                }
            }
        }
        return h
    }

    internal fun clearCache() {
        lastCacheKey = null
        lastOccupancyIndex = null
    }

    fun drawOverlay(
        canvas: Canvas,
        project: ProjectData,
        frameIndex: Int,
        width: Float,
        height: Float,
        config: SpatialGridOverlayConfig,
    ) {
        if (!config.enabled || width <= 8f || height <= 8f) return
        val alphaScale = config.overlayOpacity.coerceIn(0.1f, 1f)
        val spec = SpatialGridEngine.specFor(
            config.resolution,
            (project.aspectRatio * 1000f).toInt().coerceAtLeast(100),
            1000,
        )
        val cellW = width / spec.cols.toFloat()
        val cellH = height / spec.rows.toFloat()

        val needsOccupancy = config.showOccupiedCells || config.showObjectBounds
        val occupancyIndex = if (needsOccupancy) {
            val key = OccupancyCacheKey(
                projectId = project.id,
                frameIndex = frameIndex,
                cols = spec.cols,
                rows = spec.rows,
                aspectBucket = (spec.aspectRatio * 100f).toInt(),
                layerSignature = computeLayerSignature(project, frameIndex),
            )
            val cached = lastOccupancyIndex
            if (cached != null && lastCacheKey == key) {
                cached
            } else {
                val rebuilt = SpatialOccupancyIndex(spec).apply { rebuildFromProject(project, frameIndex) }
                lastCacheKey = key
                lastOccupancyIndex = rebuilt
                rebuilt
            }
        } else null

        // 1. Occupied cells translucent coverage heatmap
        if (config.showOccupiedCells && occupancyIndex != null) {
            val occupied = occupancyIndex.allOccupiedCells()
            val rect = RectF()
            for ((cellId, occ) in occupied) {
                val cell = SpatialGridEngine.cellForId(spec, cellId) ?: continue
                rect.set(
                    cell.left * width,
                    cell.top * height,
                    cell.right * width,
                    cell.bottom * height,
                )
                val fillAlpha = ((28 + occ.coverageFraction * 110f) * alphaScale).toInt().coerceIn(14, 150)
                occupancyFillPaint.color = if (occ.isTransparentOnly) {
                    Color.argb(fillAlpha, 56, 189, 248) // soft cyan for translucent strokes
                } else {
                    Color.argb(fillAlpha, 255, 31, 113) // WeAnimate accent magenta for opaque coverage
                }
                canvas.drawRect(rect, occupancyFillPaint)
            }
        }

        // 2. Selected region cells highlight
        if (config.showSelectedRegion && config.selectedCells.isNotEmpty()) {
            selectedFillPaint.color = Color.argb((62 * alphaScale).toInt().coerceIn(20, 96), 0, 212, 255)
            selectedStrokePaint.color = Color.argb((220 * alphaScale).toInt().coerceIn(90, 240), 0, 212, 255)
            val rect = RectF()
            for (cellId in config.selectedCells) {
                val cell = SpatialGridEngine.cellForId(spec, cellId) ?: continue
                rect.set(
                    cell.left * width,
                    cell.top * height,
                    cell.right * width,
                    cell.bottom * height,
                )
                canvas.drawRect(rect, selectedFillPaint)
                canvas.drawRect(rect, selectedStrokePaint)
            }
        }

        // 3. Grid lines (every 5th line subtly emphasized on dense grids)
        gridLinePaint.color = Color.argb((88 * alphaScale).toInt().coerceIn(28, 128), 100, 116, 139)
        majorLinePaint.color = Color.argb((148 * alphaScale).toInt().coerceIn(50, 185), 56, 189, 248)

        val majorStep = when {
            spec.cols >= 20 -> 5
            spec.cols >= 10 -> 5
            else -> 3
        }
        for (c in 0..spec.cols) {
            val x = c * cellW
            val paint = if (c == 0 || c == spec.cols || c % majorStep == 0) majorLinePaint else gridLinePaint
            canvas.drawLine(x, 0f, x, height, paint)
        }
        for (r in 0..spec.rows) {
            val y = r * cellH
            val paint = if (r == 0 || r == spec.rows || r % majorStep == 0) majorLinePaint else gridLinePaint
            canvas.drawLine(0f, y, width, y, paint)
        }

        // 4. Cell numbers (skip dense labels if cells are too small to keep canvas legible)
        if (config.showCellNumbers) {
            val minDim = minOf(cellW, cellH)
            val labelStep = when {
                minDim >= 36f -> 1
                minDim >= 20f -> 2
                minDim >= 12f -> 4
                else -> 0
            }
            if (labelStep > 0) {
                val textSize = (minDim * (if (labelStep == 1) 0.28f else 0.44f)).coerceIn(11f, 22f)
                cellTextPaint.textSize = textSize
                cellTextPaint.color = Color.argb((220 * alphaScale).toInt().coerceIn(110, 240), 241, 245, 249)
                cellTextBgPaint.color = Color.argb((115 * alphaScale).toInt().coerceIn(48, 145), 15, 23, 42)
                val padX = (textSize * 0.25f).coerceAtLeast(3f)
                val padY = (textSize * 0.18f).coerceAtLeast(2f)
                for (r in 0 until spec.rows step labelStep) {
                    for (c in 0 until spec.cols step labelStep) {
                        val id = r * spec.cols + c + 1
                        val label = spec.formatCellId(id)
                        val tx = c * cellW + 4f
                        val ty = r * cellH + textSize + 3f
                        val tw = cellTextPaint.measureText(label)
                        canvas.drawRoundRect(
                            tx - padX * 0.5f,
                            r * cellH + 2f,
                            tx + tw + padX,
                            ty + padY,
                            4f,
                            4f,
                            cellTextBgPaint,
                        )
                        canvas.drawText(label, tx, ty, cellTextPaint)
                    }
                }
            }
        }

        // 5. Object bounding boxes + collision-avoiding semantic labels
        if (config.showObjectBounds && occupancyIndex != null) {
            val objBounds = occupancyIndex.objectBounds()
            boundsStrokePaint.color = Color.argb((215 * alphaScale).toInt().coerceIn(115, 240), 52, 211, 153)
            boundsLabelPaint.color = Color.argb((250 * alphaScale).toInt().coerceIn(170, 255), 110, 231, 183)
            boundsLabelPaint.textSize = (minOf(width, height) * 0.023f).coerceIn(13f, 20f)
            val rect = RectF()
            val placedLabels = mutableListOf<RectF>()
            var hiddenCount = 0
            val labelH = boundsLabelPaint.textSize + 6f
            val bgPaintColor = Color.argb((228 * alphaScale).toInt().coerceIn(140, 242), 15, 23, 42)
            cellTextBgPaint.color = bgPaintColor

            // First draw all bounding boxes so labels always render cleanly on top
            val entries = objBounds.entries.toList()
            for ((_, bounds) in entries) {
                val clipped = bounds.clippedToCanvas()
                rect.set(
                    clipped.left * width,
                    clipped.top * height,
                    clipped.right * width,
                    clipped.bottom * height,
                )
                canvas.drawRect(rect, boundsStrokePaint)
            }

            // Place labels with 2D vertical + horizontal collision avoidance
            for ((objKey, bounds) in entries) {
                val clipped = bounds.clippedToCanvas()
                val bx = clipped.left * width
                val by = clipped.top * height
                val br = clipped.right * width
                val bb = clipped.bottom * height
                val tag = objKey.take(18)
                val tw = boundsLabelPaint.measureText(tag)
                val pillW = tw + 10f
                val maxX = (width - pillW - 4f).coerceAtLeast(4f)
                val maxY = (height - labelH - 4f).coerceAtLeast(4f)
                val candidates = listOf(
                    Pair(bx, by - labelH - 3f),
                    Pair(bx, bb + 3f),
                    Pair(br + 4f, by),
                    Pair(bx - pillW - 4f, by),
                    Pair(br + 4f, (by + bb - labelH) * 0.5f),
                    Pair(bx - pillW - 4f, (by + bb - labelH) * 0.5f),
                    Pair(bx, by - labelH * 2f - 6f),
                    Pair(bx, bb + labelH + 6f),
                )
                var chosen: RectF? = null
                for ((cx, cy) in candidates) {
                    val left = cx.coerceIn(4f, maxX)
                    val top = cy.coerceIn(4f, maxY)
                    val cand = RectF(left, top, left + pillW, top + labelH)
                    if (placedLabels.none { RectF.intersects(it, cand) }) {
                        chosen = cand
                        break
                    }
                }
                if (chosen == null) {
                    hiddenCount++
                    continue
                }
                placedLabels.add(chosen)
                canvas.drawRoundRect(chosen, 5f, 5f, cellTextBgPaint)
                canvas.drawText(tag, chosen.left + 5f, chosen.bottom - 5f, boundsLabelPaint)
            }

            if (hiddenCount > 0) {
                val overflowTag = "+$hiddenCount"
                val tw = boundsLabelPaint.measureText(overflowTag)
                val pill = RectF(
                    (width - tw - 16f).coerceAtLeast(4f),
                    (height - labelH - 6f).coerceAtLeast(4f),
                    (width - 6f).coerceAtLeast(24f),
                    (height - 6f).coerceAtLeast(labelH),
                )
                canvas.drawRoundRect(pill, 6f, 6f, cellTextBgPaint)
                canvas.drawText(overflowTag, pill.left + 5f, pill.bottom - 5f, boundsLabelPaint)
            }
        }
    }
}
