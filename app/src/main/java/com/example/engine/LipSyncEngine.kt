package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.VisemeShape

object LipSyncEngine {

    /**
     * Analyzes waveform peaks across the project frame count and maps loudness levels
     * to natural cartoon mouth shapes (visemes).
     */
    fun suggestVisemesForProject(project: ProjectData): List<VisemeShape> {
        val frameCount = project.frameCount.coerceAtLeast(1)
        val peaks = project.audioTrack?.waveformPeaks.orEmpty()
        if (peaks.isEmpty()) {
            // Balanced default cycle when no audio track is loaded
            val cycle = listOf(VisemeShape.REST, VisemeShape.M, VisemeShape.A, VisemeShape.O, VisemeShape.E, VisemeShape.F)
            return List(frameCount) { i -> cycle[i % cycle.size] }
        }
        return List(frameCount) { f ->
            val startP = (f * peaks.size) / frameCount
            val endP = (((f + 1) * peaks.size) / frameCount).coerceAtLeast(startP + 1).coerceAtMost(peaks.size)
            val slice = peaks.subList(startP, endP)
            val avg = if (slice.isEmpty()) 0f else slice.average().toFloat()
            when {
                avg < 0.14f -> VisemeShape.REST
                avg < 0.30f -> VisemeShape.M
                avg < 0.48f -> if (f % 2 == 0) VisemeShape.E else VisemeShape.F
                avg < 0.70f -> VisemeShape.O
                else -> VisemeShape.A
            }
        }
    }

    /**
     * Creates clean vector cartoon mouth elements for the requested viseme shape.
     */
    fun createMouthElements(
        shape: VisemeShape,
        centerX: Float = 0.5f,
        centerY: Float = 0.58f,
        scale: Float = 1f,
        outlineColorArgb: Long = 0xFF16161D,
        mouthFillArgb: Long = 0xFF8B1E3F,
        teethColorArgb: Long = 0xFFFFFFFF,
        tongueColorArgb: Long = 0xFFFF5C8A,
    ): List<StrokeElement> {
        val s = scale.coerceIn(0.4f, 2.2f)
        fun pt(dx: Float, dy: Float) = NormalizedPoint(centerX + dx * s, centerY + dy * s)

        return when (shape) {
            VisemeShape.REST -> listOf(
                StrokeElement(
                    points = listOf(pt(-0.08f, 0f), pt(0f, 0.015f), pt(0.08f, 0f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.012f * s,
                    brushStyle = BrushStyle.INK,
                )
            )
            VisemeShape.M -> listOf(
                StrokeElement(
                    points = listOf(pt(-0.09f, 0.005f), pt(0f, -0.004f), pt(0.09f, 0.005f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.016f * s,
                    brushStyle = BrushStyle.PEN,
                )
            )
            VisemeShape.A -> listOf(
                StrokeElement(
                    points = listOf(pt(-0.095f, -0.045f), pt(0.095f, 0.068f)),
                    colorArgb = mouthFillArgb,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.055f, 0.025f), pt(0.055f, 0.060f)),
                    colorArgb = tongueColorArgb,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.068f, -0.038f), pt(0.068f, -0.012f)),
                    colorArgb = teethColorArgb,
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.095f, -0.045f), pt(0.095f, 0.068f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.012f * s,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = false,
                ),
            )
            VisemeShape.E -> listOf(
                StrokeElement(
                    points = listOf(pt(-0.105f, -0.028f), pt(0.105f, 0.032f)),
                    colorArgb = teethColorArgb,
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.105f, -0.028f), pt(0.105f, 0.032f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.012f * s,
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = false,
                ),
                StrokeElement(
                    points = listOf(pt(-0.10f, 0.002f), pt(0.10f, 0.002f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.007f * s,
                    brushStyle = BrushStyle.PEN,
                ),
            )
            VisemeShape.O -> listOf(
                StrokeElement(
                    points = listOf(pt(-0.058f, -0.058f), pt(0.058f, 0.058f)),
                    colorArgb = mouthFillArgb,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.035f, 0.015f), pt(0.035f, 0.050f)),
                    colorArgb = tongueColorArgb,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.058f, -0.058f), pt(0.058f, 0.058f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.012f * s,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = false,
                ),
            )
            VisemeShape.F -> listOf(
                StrokeElement(
                    points = listOf(pt(-0.075f, -0.024f), pt(0.075f, 0.004f)),
                    colorArgb = teethColorArgb,
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = true,
                ),
                StrokeElement(
                    points = listOf(pt(-0.075f, -0.024f), pt(0.075f, 0.004f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.010f * s,
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = false,
                ),
                StrokeElement(
                    points = listOf(pt(-0.082f, 0.012f), pt(0f, 0.022f), pt(0.082f, 0.012f)),
                    colorArgb = outlineColorArgb,
                    strokeWidthNorm = 0.012f * s,
                    brushStyle = BrushStyle.PEN,
                ),
            )
        }
    }
}
