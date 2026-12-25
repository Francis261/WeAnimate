package com.example.engine

import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeAssistanceConfig
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Keeps raw pointer coordinates separate from processed output coordinates so
 * users can tune or disable stroke assistance without altering raw capture.
 */
object StrokeAssistanceEngine {

    /**
     * Filters a new raw sample against the previous processed point using optional
     * jitter reduction, smoothing strength, stabilization, and simulated pressure.
     * Returns null when the sample should be skipped as micro-jitter.
     */
    fun filterIncomingPoint(
        rawPoint: NormalizedPoint,
        previousProcessed: NormalizedPoint?,
        elapsedMs: Long,
        config: StrokeAssistanceConfig,
        extraStabilization: Float = 0f,
    ): NormalizedPoint? {
        if (!config.enabled) return rawPoint
        if (previousProcessed == null) {
            val baseP = if (config.simulatedPressureEnabled) {
                rawPoint.pressure.coerceIn(0.35f, 1.2f)
            } else 1.0f
            return rawPoint.copy(pressure = baseP)
        }

        val dist = hypot(rawPoint.x - previousProcessed.x, rawPoint.y - previousProcessed.y)
        if (config.jitterReductionEnabled && dist < 0.0018f) {
            return null
        }

        val dt = elapsedMs.coerceAtLeast(1L).toFloat()
        val velocity = dist / (dt / 16f) // normalized per ~60fps frame
        val pressure = if (config.simulatedPressureEnabled) {
            val strength = config.simulatedPressureStrength.coerceIn(0f, 1f)
            val dynamicP = (1.28f - velocity * 14f).coerceIn(0.32f, 1.32f)
            1.0f * (1f - strength) + dynamicP * strength
        } else {
            1.0f
        }

        var alpha = 1f
        if (config.stabilizationEnabled) {
            val delayFactor = (config.stabilizationDelayMs.coerceIn(0, 120) / 140f)
            val stab = (delayFactor + extraStabilization * 0.55f).coerceIn(0f, 0.85f)
            alpha *= (1f - stab)
        }
        if (config.smoothingEnabled) {
            val smooth = config.smoothingStrength.coerceIn(0f, 0.9f)
            alpha *= (1f - smooth * 0.72f)
        }
        alpha = alpha.coerceIn(0.12f, 1f)

        val nx = previousProcessed.x + (rawPoint.x - previousProcessed.x) * alpha
        val ny = previousProcessed.y + (rawPoint.y - previousProcessed.y) * alpha
        return NormalizedPoint(x = nx, y = ny, pressure = pressure)
    }

    /**
     * Post-processes a completed raw stroke into final committed points.
     * Raw input stays untouched when [config.enabled] is false.
     */
    fun finalizeStroke(
        rawPoints: List<NormalizedPoint>,
        processedPoints: List<NormalizedPoint>,
        config: StrokeAssistanceConfig,
    ): List<NormalizedPoint> {
        if (!config.enabled) return rawPoints
        var pts = if (processedPoints.isNotEmpty()) processedPoints else rawPoints
        if (pts.size < 3) return pts

        if (config.lineAssistEnabled && isNearlyStraightLine(pts)) {
            val first = pts.first()
            val last = pts.last()
            pts = listOf(first, last)
            return pts
        }

        if (config.curveAssistEnabled && pts.size >= 4) {
            pts = applyCurveRelaxation(pts, passes = 2, strength = config.smoothingStrength.coerceIn(0.15f, 0.75f))
        }

        return pts
    }

    fun isNearlyStraightLine(points: List<NormalizedPoint>, maxDeviation: Float = 0.018f): Boolean {
        if (points.size < 3) return false
        val start = points.first()
        val end = points.last()
        val lineLen = hypot(end.x - start.x, end.y - start.y)
        if (lineLen < 0.04f) return false
        for (i in 1 until points.lastIndex) {
            val p = points[i]
            val dist = abs((end.y - start.y) * p.x - (end.x - start.x) * p.y + end.x * start.y - end.y * start.x) / lineLen
            if (dist > maxDeviation) return false
        }
        return true
    }

    private fun applyCurveRelaxation(
        points: List<NormalizedPoint>,
        passes: Int,
        strength: Float,
    ): List<NormalizedPoint> {
        var cur = points
        repeat(passes) {
            val next = MutableList(cur.size) { cur[it] }
            for (i in 1 until cur.lastIndex) {
                val prev = cur[i - 1]
                val curr = cur[i]
                val nxt = cur[i + 1]
                val avgX = (prev.x + nxt.x) * 0.5f
                val avgY = (prev.y + nxt.y) * 0.5f
                next[i] = curr.copy(
                    x = curr.x + (avgX - curr.x) * strength,
                    y = curr.y + (avgY - curr.y) * strength,
                )
            }
            cur = next
        }
        return cur
    }
}
