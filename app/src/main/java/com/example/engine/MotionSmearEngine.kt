package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.FrameData
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Generates expressive tapered motion smears and directional speed trails between consecutive
 * animation poses so fast limbs, swings, jumps, and dashes read with crisp energy.
 * Reusable by both manual editor actions and the AI Animation Director.
 */
object MotionSmearEngine {

    data class BoundsCenter(
        val cx: Float,
        val cy: Float,
        val width: Float,
        val height: Float,
    )

    fun computeFrameBounds(frame: FrameData): BoundsCenter? {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var found = false
        for (el in frame.elements) {
            if (el.isEraser || el.isHidden) continue
            for (pt in el.points) {
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
                found = true
            }
        }
        if (!found) return null
        return BoundsCenter(
            cx = (minX + maxX) * 0.5f,
            cy = (minY + maxY) * 0.5f,
            width = (maxX - minX).coerceAtLeast(0.02f),
            height = (maxY - minY).coerceAtLeast(0.02f),
        )
    }

    /**
     * Produces tapered directional smear ribbons and crisp trailing speed lines
     * pointing from [prevFrame] toward [currFrame].
     * If [prevFrame] is empty or stationary, uses [fallbackDirDeg] so manual/AI callers
     * can still place a purposeful smear arc.
     */
    fun generateSmearElements(
        prevFrame: FrameData?,
        currFrame: FrameData,
        colorArgb: Long = 0xFFFFFFFFL,
        accentColorArgb: Long = 0xFF38BDF8L,
        intensity: Float = 0.65f,
        streakCount: Int = 5,
        fallbackDirDeg: Float = 0f,
        trackerTagId: String? = null,
        creationSource: String = "manual",
    ): List<StrokeElement> {
        val clampedIntensity = intensity.coerceIn(0.15f, 1.5f)
        val curr = computeFrameBounds(currFrame) ?: return emptyList()
        val prev = prevFrame?.let(::computeFrameBounds)

        val rawDx = if (prev != null) curr.cx - prev.cx else 0f
        val rawDy = if (prev != null) curr.cy - prev.cy else 0f
        val dist = hypot(rawDx, rawDy)

        val dirAngle = if (dist > 0.008f) {
            atan2(rawDy.toDouble(), rawDx.toDouble()).toFloat()
        } else {
            Math.toRadians(fallbackDirDeg.toDouble()).toFloat()
        }
        val ux = cos(dirAngle)
        val uy = sin(dirAngle)
        val px = -uy
        val py = ux

        val trailLen = (if (dist > 0.008f) dist * 1.15f else curr.width * 0.7f)
            .coerceIn(0.04f, 0.28f) * clampedIntensity
        val spreadHalf = (maxOf(curr.width, curr.height) * 0.42f).coerceIn(0.03f, 0.20f)
        val count = streakCount.coerceIn(2, 10)
        val out = ArrayList<StrokeElement>(count + 2)
        val nowMs = System.currentTimeMillis()
        val inkTuning = BrushTuning(taper = 0.85f, pressureResponse = 1.15f).clamped()

        // 1. Primary soft smear ribbon connecting previous center to current silhouette
        val ribbonPts = (0..4).map { step ->
            val t = step / 4f
            val arcLift = sin(t * Math.PI).toFloat() * 0.012f * clampedIntensity
            val x = (curr.cx - ux * trailLen * (1f - t) + px * arcLift).coerceIn(0.01f, 0.99f)
            val y = (curr.cy - uy * trailLen * (1f - t) + py * arcLift).coerceIn(0.01f, 0.99f)
            val pressure = (0.18f + sin(t * Math.PI).toFloat() * 1.05f).coerceIn(0.18f, 1.35f)
            NormalizedPoint(x, y, pressure)
        }
        out.add(
            StrokeElement(
                id = UUID.randomUUID().toString(),
                points = ribbonPts,
                colorArgb = accentColorArgb,
                strokeWidthNorm = (0.018f * clampedIntensity).coerceIn(0.008f, 0.04f),
                opacity = (0.34f * clampedIntensity).coerceIn(0.16f, 0.58f),
                brushStyle = BrushStyle.AIRBRUSH,
                tapered = true,
                brushTuning = inkTuning,
                blurStrength = 0.22f,
                label = "Motion Smear Ribbon",
                trackerTagId = trackerTagId,
                creationSource = creationSource,
                createdAtMs = nowMs,
            )
        )

        // 2. Tapered high-energy speed lines fanning cleanly behind the motion vector
        for (i in 0 until count) {
            val frac = if (count == 1) 0f else (i.toFloat() / (count - 1)) * 2f - 1f
            val lateralOffset = frac * spreadHalf
            val lengthScale = 0.72f + (1f - kotlin.math.abs(frac)) * 0.48f
            val localLen = trailLen * lengthScale
            val headX = curr.cx - ux * (0.015f + kotlin.math.abs(frac) * 0.025f) + px * lateralOffset
            val headY = curr.cy - uy * (0.015f + kotlin.math.abs(frac) * 0.025f) + py * lateralOffset
            val pts = listOf(
                NormalizedPoint((headX - ux * localLen).coerceIn(0.01f, 0.99f), (headY - uy * localLen).coerceIn(0.01f, 0.99f), 0.16f),
                NormalizedPoint((headX - ux * localLen * 0.45f).coerceIn(0.01f, 0.99f), (headY - uy * localLen * 0.45f).coerceIn(0.01f, 0.99f), 0.95f),
                NormalizedPoint(headX.coerceIn(0.01f, 0.99f), headY.coerceIn(0.01f, 0.99f), 0.28f),
            )
            val useAccent = i % 2 == 1
            out.add(
                StrokeElement(
                    id = UUID.randomUUID().toString(),
                    points = pts,
                    colorArgb = if (useAccent) accentColorArgb else colorArgb,
                    strokeWidthNorm = (if (useAccent) 0.0045f else 0.0065f) * clampedIntensity.coerceIn(0.6f, 1.3f),
                    opacity = (if (useAccent) 0.65f else 0.85f).coerceIn(0.25f, 0.95f),
                    brushStyle = BrushStyle.INK,
                    tapered = true,
                    brushTuning = inkTuning,
                    label = "Smear Streak ${i + 1}",
                    trackerTagId = trackerTagId,
                    creationSource = creationSource,
                    createdAtMs = nowMs,
                )
            )
        }
        return out
    }
}
