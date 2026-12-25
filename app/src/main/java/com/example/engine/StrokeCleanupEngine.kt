package com.example.engine

import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import kotlin.math.hypot

object StrokeCleanupEngine {

    /**
     * Smooths shaky hand-drawn strokes via iterative neighbor averaging while keeping endpoints pinned.
     */
    fun smoothStroke(element: StrokeElement, passes: Int = 2): StrokeElement {
        if (passes <= 0 || element.shapeKind != null || element.textContent != null || element.points.size < 3) {
            return element
        }
        var pts = element.points
        repeat(passes.coerceIn(1, 5)) {
            val next = MutableList(pts.size) { idx ->
                if (idx == 0 || idx == pts.lastIndex) {
                    pts[idx]
                } else {
                    val prev = pts[idx - 1]
                    val curr = pts[idx]
                    val nxt = pts[idx + 1]
                    NormalizedPoint(
                        x = prev.x * 0.25f + curr.x * 0.5f + nxt.x * 0.25f,
                        y = prev.y * 0.25f + curr.y * 0.5f + nxt.y * 0.25f,
                        pressure = prev.pressure * 0.25f + curr.pressure * 0.5f + nxt.pressure * 0.25f,
                    )
                }
            }
            pts = next
        }
        return element.copy(points = pts)
    }

    /**
     * Reduces redundant points using Ramer–Douglas–Peucker simplification.
     */
    fun simplifyStroke(element: StrokeElement, tolerance: Float = 0.008f): StrokeElement {
        if (tolerance <= 0f || element.shapeKind != null || element.textContent != null || element.points.size < 4) {
            return element
        }
        val simplified = rdp(element.points, tolerance.coerceIn(0.001f, 0.05f))
        return if (simplified.size >= 2) element.copy(points = simplified) else element
    }

    private fun rdp(points: List<NormalizedPoint>, epsilon: Float): List<NormalizedPoint> {
        if (points.size <= 2) return points
        val start = points.first()
        val end = points.last()
        var maxDist = -1f
        var index = 0
        for (i in 1 until points.lastIndex) {
            val d = perpendicularDistance(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }
        return if (maxDist > epsilon) {
            val left = rdp(points.subList(0, index + 1), epsilon)
            val right = rdp(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(p: NormalizedPoint, a: NormalizedPoint, b: NormalizedPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val mag = hypot(dx, dy)
        if (mag < 1e-6f) return hypot(p.x - a.x, p.y - a.y)
        val num = kotlin.math.abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x)
        return num / mag
    }

    /**
     * Applies cleanup operations to either a single frame or every frame on [layer].
     * Returns the updated layer and the total number of points removed or strokes polished.
     */
    fun cleanupLayer(
        layer: LayerData,
        onlyFrameIndex: Int?,
        smoothPasses: Int,
        simplifyTolerance: Float,
        widthMultiplier: Float = 1f,
        taperOverride: Boolean? = null,
    ): Pair<LayerData, Int> {
        var pointsRemoved = 0
        var strokesTouched = 0
        val nextFrames = layer.frames.mapIndexed { idx, frame ->
            if (onlyFrameIndex != null && idx != onlyFrameIndex) {
                frame
            } else {
                val nextElements = frame.elements.map { el ->
                    if (el.isEraser || el.fillColorArgb != null || el.fillBitmapPath != null) {
                        el
                    } else {
                        val before = el.points.size
                        var cur = if (smoothPasses > 0) smoothStroke(el, smoothPasses) else el
                        cur = if (simplifyTolerance > 0f) simplifyStroke(cur, simplifyTolerance) else cur
                        val newWidth = (cur.strokeWidthNorm * widthMultiplier).coerceIn(0.002f, 0.12f)
                        cur = cur.copy(
                            strokeWidthNorm = newWidth,
                            tapered = taperOverride ?: cur.tapered,
                        )
                        pointsRemoved += (before - cur.points.size).coerceAtLeast(0)
                        strokesTouched++
                        cur
                    }
                }
                frame.copy(elements = nextElements)
            }
        }
        return layer.copy(frames = nextFrames) to (if (simplifyTolerance > 0f) pointsRemoved else strokesTouched)
    }
}
