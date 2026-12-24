package com.example.engine

import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.NormalizedPoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure math snapping engine for straight ruler, ellipse compass, and 1-point/2-point
 * perspective vanishing-line guides.
 */
object GuideSnapEngine {

    fun snapPointToGuide(
        raw: NormalizedPoint,
        start: NormalizedPoint,
        guide: GuideConfig,
    ): NormalizedPoint {
        if (!guide.snapEnabled || guide.mode == GuideMode.OFF) return raw
        return when (guide.mode) {
            GuideMode.OFF -> raw
            GuideMode.RULER -> snapToRuler(raw, guide)
            GuideMode.ELLIPSE -> snapToEllipse(raw, guide)
            GuideMode.PERSPECTIVE_1PT -> snapToPerspective(raw, start, guide, twoPoint = false)
            GuideMode.PERSPECTIVE_2PT -> snapToPerspective(raw, start, guide, twoPoint = true)
        }
    }

    private fun snapToRuler(raw: NormalizedPoint, guide: GuideConfig): NormalizedPoint {
        val rad = Math.toRadians(guide.angleDeg.toDouble())
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()
        val vx = raw.x - guide.centerX
        val vy = raw.y - guide.centerY
        val proj = vx * dx + vy * dy
        return raw.copy(
            x = (guide.centerX + proj * dx).coerceIn(-0.08f, 1.08f),
            y = (guide.centerY + proj * dy).coerceIn(-0.08f, 1.08f),
        )
    }

    private fun snapToEllipse(raw: NormalizedPoint, guide: GuideConfig): NormalizedPoint {
        val rx = guide.radiusX.coerceIn(0.04f, 0.7f)
        val ry = guide.radiusY.coerceIn(0.04f, 0.7f)
        val rad = Math.toRadians(guide.angleDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()

        // Transform into ellipse local unrotated coordinates
        val vx = raw.x - guide.centerX
        val vy = raw.y - guide.centerY
        val lx = vx * cosR + vy * sinR
        val ly = -vx * sinR + vy * cosR

        val theta = atan2((ly / ry).toDouble(), (lx / rx).toDouble())
        val sx = (rx * cos(theta)).toFloat()
        val sy = (ry * sin(theta)).toFloat()

        // Rotate back into canvas normalized coordinates
        val outX = guide.centerX + (sx * cosR - sy * sinR)
        val outY = guide.centerY + (sx * sinR + sy * cosR)
        return raw.copy(
            x = outX.coerceIn(-0.08f, 1.08f),
            y = outY.coerceIn(-0.08f, 1.08f),
        )
    }

    private fun snapToPerspective(
        raw: NormalizedPoint,
        start: NormalizedPoint,
        guide: GuideConfig,
        twoPoint: Boolean,
    ): NormalizedPoint {
        val moveX = raw.x - start.x
        val moveY = raw.y - start.y
        val moveLen = hypot(moveX, moveY)
        if (moveLen < 0.008f) return raw

        val candidates = mutableListOf<Pair<Float, Float>>()
        // Vertical axis
        candidates.add(0f to 1f)
        // Horizontal axis for 1-point perspective
        if (!twoPoint) {
            candidates.add(1f to 0f)
        }
        // Vanishing Point 1 ray from stroke start
        val v1x = guide.vp1X - start.x
        val v1y = guide.horizonY - start.y
        val v1Len = hypot(v1x, v1y)
        if (v1Len > 0.01f) candidates.add((v1x / v1Len) to (v1y / v1Len))

        // Vanishing Point 2 ray for 2-point perspective
        if (twoPoint) {
            val v2x = guide.vp2X - start.x
            val v2y = guide.horizonY - start.y
            val v2Len = hypot(v2x, v2y)
            if (v2Len > 0.01f) candidates.add((v2x / v2Len) to (v2y / v2Len))
        }

        val normMx = moveX / moveLen
        val normMy = moveY / moveLen

        // Choose candidate line with largest |dot product| (smallest angle)
        var bestDx = 1f
        var bestDy = 0f
        var bestDot = -1f
        for ((cx, cy) in candidates) {
            val dot = abs(normMx * cx + normMy * cy)
            if (dot > bestDot) {
                bestDot = dot
                bestDx = cx
                bestDy = cy
            }
        }

        val signedProj = moveX * bestDx + moveY * bestDy
        return raw.copy(
            x = (start.x + signedProj * bestDx).coerceIn(-0.08f, 1.08f),
            y = (start.y + signedProj * bestDy).coerceIn(-0.08f, 1.08f),
        )
    }
}
