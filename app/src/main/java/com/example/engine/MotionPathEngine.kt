package com.example.engine

import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameData
import com.example.data.model.MotionPathPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

object MotionPathEngine {

    /**
     * Cubic Bezier timing curve evaluator with adjustable ease-in / ease-out weights (0f..1f).
     */
    fun evaluateSpeedCurve(t: Float, easeIn: Float, easeOut: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val p1 = easeIn.coerceIn(0f, 1f) * 0.48f
        val p2 = 1f - easeOut.coerceIn(0f, 1f) * 0.48f
        // Map smoothly using cubic Hermite/Bezier blend over y(x)
        val inv = 1f - x
        val y = 3f * inv * inv * x * (0.5f - p1) +
            3f * inv * x * x * (0.5f + (1f - p2)) +
            x * x * x
        // Keep exact endpoints 0 and 1 and monotonic response
        return ((x * 0.25f) + (y * 0.75f)).coerceIn(0f, 1f)
    }

    /**
     * Evaluates a clean preset trajectory normalized around center (0.5, 0.5).
     */
    fun evaluateOffsetForPreset(preset: MotionPathPreset, easedT: Float): NormalizedPoint {
        val t = easedT.coerceIn(0f, 1f)
        return when (preset) {
            MotionPathPreset.ARC_JUMP -> {
                val x = -0.26f + 0.52f * t
                val y = -0.28f * (4f * t * (1f - t))
                NormalizedPoint(x, y)
            }
            MotionPathPreset.S_WAVE -> {
                val x = -0.25f + 0.50f * t
                val y = sin(t * 2f * PI.toFloat()) * 0.14f
                NormalizedPoint(x, y)
            }
            MotionPathPreset.LINEAR_SLIDE -> {
                val x = -0.28f + 0.56f * t
                NormalizedPoint(x, 0f)
            }
            MotionPathPreset.ORBIT -> {
                val ang = t * 2f * PI.toFloat()
                NormalizedPoint(cos(ang) * 0.18f, sin(ang) * 0.14f)
            }
        }
    }

    /**
     * Generates a smooth cubic Bezier curve sample list for UI preview.
     */
    fun sampleCurve(easeIn: Float, easeOut: Float, steps: Int = 24): List<Pair<Float, Float>> {
        val safeSteps = steps.coerceAtLeast(4)
        return List(safeSteps + 1) { i ->
            val t = i.toFloat() / safeSteps.toFloat()
            t to evaluateSpeedCurve(t, easeIn, easeOut)
        }
    }

    /**
     * Applies a motion path to a list of source elements across a frame range.
     */
    fun applyPathToElements(
        sourceElements: List<StrokeElement>,
        frames: MutableList<FrameData>,
        startFrame: Int,
        endFrame: Int,
        preset: MotionPathPreset,
        easeIn: Float,
        easeOut: Float,
        rotateAlongPath: Boolean = false,
    ): MutableList<FrameData> {
        if (sourceElements.isEmpty() || frames.isEmpty()) return frames
        val sIdx = startFrame.coerceIn(0, frames.lastIndex)
        val eIdx = endFrame.coerceIn(sIdx, frames.lastIndex)
        val span = (eIdx - sIdx).coerceAtLeast(1)

        // Compute centroid of source elements
        val pts = sourceElements.flatMap { it.points }
        if (pts.isEmpty()) return frames
        val baseCx = pts.sumOf { it.x.toDouble() }.toFloat() / pts.size
        val baseCy = pts.sumOf { it.y.toDouble() }.toFloat() / pts.size

        for (f in sIdx..eIdx) {
            val rawT = (f - sIdx).toFloat() / span.toFloat()
            val eased = evaluateSpeedCurve(rawT, easeIn, easeOut)
            val off = evaluateOffsetForPreset(preset, eased)
            val targetX = 0.5f + off.x
            val targetY = 0.5f + off.y
            val dx = targetX - baseCx
            val dy = targetY - baseCy
            val spinDeg = if (rotateAlongPath) (eased - 0.5f) * 32f else 0f
            val rad = Math.toRadians(spinDeg.toDouble())
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()

            val moved = sourceElements.map { el ->
                el.copy(
                    id = UUID.randomUUID().toString(),
                    points = el.points.map { p ->
                        val lx = p.x - baseCx
                        val ly = p.y - baseCy
                        NormalizedPoint(
                            x = (baseCx + lx * cosR - ly * sinR + dx).coerceIn(-0.4f, 1.4f),
                            y = (baseCy + lx * sinR + ly * cosR + dy).coerceIn(-0.4f, 1.4f),
                            pressure = p.pressure,
                        )
                    },
                )
            }
            val existing = frames[f]
            val srcIds = sourceElements.map { it.id }.toSet()
            frames[f] = existing.copy(
                elements = existing.elements.filterNot { it.id in srcIds } + moved,
            )
        }
        return frames
    }

    /**
     * Generates smooth CineCam camera keyframes following a preset path with timing curve.
     */
    fun generateCameraKeyframes(
        startFrame: Int,
        endFrame: Int,
        preset: MotionPathPreset,
        easeIn: Float,
        easeOut: Float,
        zoomPeak: Float = 1.45f,
    ): List<CameraKeyframe> {
        val sIdx = startFrame.coerceAtLeast(0)
        val eIdx = endFrame.coerceAtLeast(sIdx + 1)
        val span = eIdx - sIdx
        return (0..span).map { step ->
            val rawT = step.toFloat() / span.toFloat()
            val eased = evaluateSpeedCurve(rawT, easeIn, easeOut)
            val off = evaluateOffsetForPreset(preset, eased)
            val zoomCurve = 1f + (zoomPeak - 1f) * sin(rawT * PI.toFloat()).pow(1.2f)
            CameraKeyframe(
                frameIndex = sIdx + step,
                centerX = (0.5f + off.x * 0.55f).coerceIn(0.15f, 0.85f),
                centerY = (0.5f + off.y * 0.55f).coerceIn(0.15f, 0.85f),
                zoom = zoomCurve.coerceIn(1f, 3f),
                rotationDeg = off.x * 16f,
            )
        }
    }
}
