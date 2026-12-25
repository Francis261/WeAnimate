package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import com.example.data.model.TweenEasing
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates smooth intermediate animation frames (in-betweens) between two keyframes
 * using Linear, Ease In-Out, or Bounce interpolation curves.
 */
object TweenEngine {

    fun generateInBetweens(
        startFrame: FrameData,
        endFrame: FrameData,
        inBetweenCount: Int,
        easing: TweenEasing,
    ): List<FrameData> {
        val count = inBetweenCount.coerceIn(1, 12)
        val result = mutableListOf<FrameData>()

        for (step in 1..count) {
            val rawT = step.toFloat() / (count + 1).toFloat()
            val t = applyEasing(rawT, easing)

            val transform = LayerTransform(
                offsetX = lerp(startFrame.transform.offsetX, endFrame.transform.offsetX, t),
                offsetY = lerp(startFrame.transform.offsetY, endFrame.transform.offsetY, t),
                scale = lerp(startFrame.transform.scale, endFrame.transform.scale, t),
                rotationDeg = lerp(startFrame.transform.rotationDeg, endFrame.transform.rotationDeg, t),
                scaleX = lerp(startFrame.transform.scaleX, endFrame.transform.scaleX, t),
                scaleY = lerp(startFrame.transform.scaleY, endFrame.transform.scaleY, t),
            )

            // Match strokes by index (or preserve startFrame strokes when counts differ)
            val elements = if (startFrame.elements.size == endFrame.elements.size && startFrame.elements.isNotEmpty()) {
                startFrame.elements.mapIndexed { idx, sEl ->
                    val eEl = endFrame.elements[idx]
                    interpolateElement(sEl, eEl, t)
                }
            } else {
                startFrame.elements.map { it.copy(id = UUID.randomUUID().toString()) }
            }

            result.add(
                FrameData(
                    id = UUID.randomUUID().toString(),
                    elements = elements,
                    transform = transform,
                    backgroundImagePath = startFrame.backgroundImagePath,
                    holdCount = 1,
                )
            )
        }
        return result
    }

    private fun interpolateElement(a: StrokeElement, b: StrokeElement, t: Float): StrokeElement {
        val interpPoints = if (a.points.size == b.points.size) {
            a.points.mapIndexed { i, pa ->
                val pb = b.points[i]
                NormalizedPoint(
                    x = lerp(pa.x, pb.x, t),
                    y = lerp(pa.y, pb.y, t),
                    pressure = lerp(pa.pressure, pb.pressure, t),
                )
            }
        } else if (a.points.isNotEmpty() && b.points.isNotEmpty()) {
            // Simple bounding shift interpolation when point counts differ
            val ac = centroid(a.points)
            val bc = centroid(b.points)
            val dx = (bc.x - ac.x) * t
            val dy = (bc.y - ac.y) * t
            a.points.map { NormalizedPoint(it.x + dx, it.y + dy, it.pressure) }
        } else {
            a.points
        }

        return a.copy(
            id = UUID.randomUUID().toString(),
            points = interpPoints,
            colorArgb = lerpColor(a.colorArgb, b.colorArgb, t),
            strokeWidthNorm = lerp(a.strokeWidthNorm, b.strokeWidthNorm, t),
            opacity = lerp(a.opacity, b.opacity, t),
            textSizeNorm = lerp(a.textSizeNorm, b.textSizeNorm, t),
        )
    }

    private fun centroid(pts: List<NormalizedPoint>): NormalizedPoint {
        val sx = pts.sumOf { it.x.toDouble() }.toFloat() / pts.size
        val sy = pts.sumOf { it.y.toDouble() }.toFloat() / pts.size
        return NormalizedPoint(sx, sy)
    }

    private fun applyEasing(t: Float, easing: TweenEasing): Float {
        return when (easing) {
            TweenEasing.LINEAR -> t
            TweenEasing.EASE_IN_OUT -> 0.5f - 0.5f * cos(Math.PI * t).toFloat()
            TweenEasing.BOUNCE -> {
                val c1 = 1.70158f
                val c3 = c1 + 1f
                val p = t - 1f
                (1f + c3 * p * p * p + c1 * p * p).coerceIn(0f, 1.12f)
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpColor(a: Long, b: Long, t: Float): Long {
        val ca = a.toInt()
        val cb = b.toInt()
        val aa = ((ca shr 24) and 0xFF)
        val ar = ((ca shr 16) and 0xFF)
        val ag = ((ca shr 8) and 0xFF)
        val ab = (ca and 0xFF)
        val ba = ((cb shr 24) and 0xFF)
        val br = ((cb shr 16) and 0xFF)
        val bg = ((cb shr 8) and 0xFF)
        val bb = (cb and 0xFF)
        val oa = (aa + (ba - aa) * t).toInt().coerceIn(0, 255)
        val or = (ar + (br - ar) * t).toInt().coerceIn(0, 255)
        val og = (ag + (bg - ag) * t).toInt().coerceIn(0, 255)
        val ob = (ab + (bb - ab) * t).toInt().coerceIn(0, 255)
        return ((oa.toLong() shl 24) or (or.toLong() shl 16) or (og.toLong() shl 8) or ob.toLong())
    }
}
