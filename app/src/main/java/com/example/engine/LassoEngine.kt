package com.example.engine

import android.graphics.Path
import com.example.data.model.NormalizedPoint
import kotlin.math.hypot

/**
 * Pure smoothing, decimation, and curve-building utilities for the freehand Lasso tool.
 * Shared across touch/stylus gestures and Virtual Drawing Controller cursor input.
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
}
