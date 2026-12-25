package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.DrawingTool
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeAssistanceConfig
import com.example.data.model.StrokeElement

/**
 * Unified input bridge connecting any virtual controller to the existing drawing engine.
 * Preserves separate raw and processed point streams, suppresses duplicate pointer events,
 * handles touch cancellation cleanly, and commits real StrokeElements through the app's
 * standard layer/frame/symmetry/undo history pipeline.
 */
class DrawingInputDispatcher {

    data class BrushSnapshot(
        val tool: DrawingTool,
        val colorArgb: Long,
        val sizeNorm: Float,
        val opacity: Float,
        val style: BrushStyle,
        val shapeKind: ShapeKind,
        val shapeFilled: Boolean,
        val gradientStyle: GradientStyle,
        val gradientEndColorArgb: Long?,
        val guideConfig: GuideConfig,
    )

    private var strokeActive = false
    private var activeBrush: BrushSnapshot? = null
    private var forceEraseMode = false
    private var lastEventTimeMs = 0L
    private var startPoint: NormalizedPoint? = null

    val rawPoints: MutableList<NormalizedPoint> = mutableListOf()
    val processedPoints: MutableList<NormalizedPoint> = mutableListOf()

    var currentStrokePreview: StrokeElement? = null
        private set

    val isStrokeActive: Boolean get() = strokeActive

    fun beginStroke(
        normX: Float,
        normY: Float,
        brush: BrushSnapshot,
        assistance: StrokeAssistanceConfig,
        extraStabilization: Float = 0f,
        forceErase: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        onPreviewChanged: (StrokeElement?) -> Unit,
        onSmudgeStart: (Float, Float) -> Unit = { _, _ -> },
    ) {
        // Cancel any lingering stroke cleanly to prevent duplicate pointer streams
        if (strokeActive) cancelStroke(onPreviewChanged)

        val clampedX = normX.coerceIn(0f, 1f)
        val clampedY = normY.coerceIn(0f, 1f)
        val raw = NormalizedPoint(clampedX, clampedY, pressure = 0.72f)
        val snapped = if (!forceErase && (brush.tool == DrawingTool.DRAW || brush.tool == DrawingTool.SHAPES) &&
            (brush.guideConfig.mode == GuideMode.RULER || brush.guideConfig.mode == GuideMode.ELLIPSE)
        ) {
            GuideSnapEngine.snapPointToGuide(raw, raw, brush.guideConfig)
        } else raw

        val processed = StrokeAssistanceEngine.filterIncomingPoint(
            rawPoint = snapped,
            previousProcessed = null,
            elapsedMs = 16L,
            config = assistance,
            extraStabilization = extraStabilization,
        ) ?: snapped

        strokeActive = true
        activeBrush = brush
        forceEraseMode = forceErase
        lastEventTimeMs = nowMs
        startPoint = snapped
        rawPoints.clear()
        processedPoints.clear()
        rawPoints.add(raw)
        processedPoints.add(processed)

        val effectiveErase = forceErase || brush.tool == DrawingTool.ERASER
        if (!effectiveErase && brush.tool == DrawingTool.DRAW && brush.style == BrushStyle.SMUDGE) {
            onSmudgeStart(clampedX, clampedY)
        }

        val element = if (!effectiveErase && brush.tool == DrawingTool.SHAPES) {
            StrokeElement(
                points = listOf(snapped, snapped),
                colorArgb = brush.colorArgb,
                strokeWidthNorm = brush.sizeNorm,
                opacity = brush.opacity,
                brushStyle = BrushStyle.PEN,
                shapeKind = brush.shapeKind,
                shapeFilled = brush.shapeFilled,
                gradientStyle = if (brush.shapeFilled) brush.gradientStyle else GradientStyle.NONE,
                gradientEndColorArgb = if (brush.shapeFilled) brush.gradientEndColorArgb else null,
            )
        } else {
            StrokeElement(
                points = processedPoints.toList(),
                colorArgb = brush.colorArgb,
                strokeWidthNorm = brush.sizeNorm,
                opacity = brush.opacity,
                brushStyle = if (effectiveErase) BrushStyle.PEN else brush.style,
                isEraser = effectiveErase,
                tapered = !effectiveErase && brush.style == BrushStyle.INK,
            )
        }
        currentStrokePreview = element
        onPreviewChanged(element)
    }

    fun moveStroke(
        normX: Float,
        normY: Float,
        assistance: StrokeAssistanceConfig,
        extraStabilization: Float = 0f,
        nowMs: Long = System.currentTimeMillis(),
        onPreviewChanged: (StrokeElement?) -> Unit,
    ) {
        if (!strokeActive) return
        val brush = activeBrush ?: return
        val sPt = startPoint ?: return
        val clampedX = normX.coerceIn(0f, 1f)
        val clampedY = normY.coerceIn(0f, 1f)

        // Duplicate coordinate guard
        val lastRaw = rawPoints.lastOrNull()
        if (lastRaw != null &&
            kotlin.math.abs(lastRaw.x - clampedX) < 0.0004f &&
            kotlin.math.abs(lastRaw.y - clampedY) < 0.0004f
        ) {
            return
        }

        val elapsed = (nowMs - lastEventTimeMs).coerceAtLeast(1L)
        val raw = NormalizedPoint(clampedX, clampedY, pressure = 0.72f)
        rawPoints.add(raw)

        val effectiveErase = forceEraseMode || brush.tool == DrawingTool.ERASER
        if (!effectiveErase && brush.tool == DrawingTool.SHAPES) {
            val snappedEnd = GuideSnapEngine.snapPointToGuide(raw, sPt, brush.guideConfig)
            val updated = currentStrokePreview?.copy(points = listOf(sPt, snappedEnd))
            currentStrokePreview = updated
            lastEventTimeMs = nowMs
            onPreviewChanged(updated)
            return
        }

        val snapped = if (!effectiveErase && brush.tool == DrawingTool.DRAW) {
            GuideSnapEngine.snapPointToGuide(raw, sPt, brush.guideConfig)
        } else raw

        val processed = StrokeAssistanceEngine.filterIncomingPoint(
            rawPoint = snapped,
            previousProcessed = processedPoints.lastOrNull(),
            elapsedMs = elapsed,
            config = assistance,
            extraStabilization = extraStabilization,
        ) ?: return

        processedPoints.add(processed)
        lastEventTimeMs = nowMs
        val updated = currentStrokePreview?.copy(points = processedPoints.toList())
        currentStrokePreview = updated
        onPreviewChanged(updated)
    }

    fun endStroke(
        assistance: StrokeAssistanceConfig,
        onPreviewChanged: (StrokeElement?) -> Unit,
        onCommit: (StrokeElement) -> Unit,
    ): Boolean {
        if (!strokeActive) return false
        val preview = currentStrokePreview
        val brush = activeBrush
        val effectiveErase = forceEraseMode || brush?.tool == DrawingTool.ERASER

        val finalized = if (preview != null) {
            if (!effectiveErase && brush?.tool == DrawingTool.SHAPES) {
                preview
            } else {
                val finalPts = StrokeAssistanceEngine.finalizeStroke(
                    rawPoints = rawPoints.toList(),
                    processedPoints = processedPoints.toList(),
                    config = assistance,
                )
                preview.copy(points = finalPts)
            }
        } else null

        strokeActive = false
        activeBrush = null
        forceEraseMode = false
        startPoint = null
        currentStrokePreview = null
        rawPoints.clear()
        processedPoints.clear()
        onPreviewChanged(null)

        if (finalized != null && finalized.points.isNotEmpty()) {
            onCommit(finalized)
            return true
        }
        return false
    }

    fun cancelStroke(onPreviewChanged: (StrokeElement?) -> Unit) {
        if (!strokeActive && currentStrokePreview == null) return
        strokeActive = false
        activeBrush = null
        forceEraseMode = false
        startPoint = null
        currentStrokePreview = null
        rawPoints.clear()
        processedPoints.clear()
        onPreviewChanged(null)
    }

    /**
     * Emits a single dot stroke at the cursor (for click-to-draw or click-to-erase).
     */
    fun dispatchDot(
        normX: Float,
        normY: Float,
        brush: BrushSnapshot,
        forceErase: Boolean = false,
        onCommit: (StrokeElement) -> Unit,
    ) {
        val pt = NormalizedPoint(normX.coerceIn(0f, 1f), normY.coerceIn(0f, 1f), pressure = 0.85f)
        val el = StrokeElement(
            points = listOf(pt),
            colorArgb = brush.colorArgb,
            strokeWidthNorm = brush.sizeNorm,
            opacity = brush.opacity,
            brushStyle = if (forceErase) BrushStyle.PEN else brush.style,
            isEraser = forceErase || brush.tool == DrawingTool.ERASER,
        )
        onCommit(el)
    }
}
