package com.example.engine

import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.TransitionPreset
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

object TransitionEngine {

    /**
     * Generates a transition overlay layer positioned from [startFrame] across [durationFrames].
     */
    fun generateTransitionLayer(
        preset: TransitionPreset,
        totalFrameCount: Int,
        startFrame: Int,
        durationFrames: Int,
        colorArgb: Long = 0xFF0A0A10L,
    ): LayerData {
        val safeTotal = totalFrameCount.coerceAtLeast(1)
        val safeStart = startFrame.coerceIn(0, safeTotal - 1)
        val safeDur = durationFrames.coerceIn(2, 24)
        val endFrame = (safeStart + safeDur - 1).coerceAtMost(safeTotal - 1)
        val span = (endFrame - safeStart).coerceAtLeast(1)

        val frames = List(safeTotal) { fIdx ->
            if (fIdx !in safeStart..endFrame) {
                FrameData()
            } else {
                val t = (fIdx - safeStart).toFloat() / span.toFloat()
                FrameData(elements = buildTransitionElements(preset, t, fIdx, colorArgb))
            }
        }
        return LayerData(
            name = "FX ${preset.label}",
            frames = frames,
            opacity = 1f,
        )
    }

    private fun rectCover(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        colorArgb: Long,
        opacity: Float,
    ) = StrokeElement(
        points = listOf(NormalizedPoint(x1, y1), NormalizedPoint(x2, y2)),
        colorArgb = colorArgb,
        strokeWidthNorm = 0.01f,
        opacity = opacity.coerceIn(0f, 1f),
        shapeKind = ShapeKind.RECT,
        shapeFilled = true,
    )

    private fun buildTransitionElements(
        preset: TransitionPreset,
        t: Float,
        seed: Int,
        colorArgb: Long,
    ): List<StrokeElement> = when (preset) {
        TransitionPreset.FADE_IN -> listOf(
            rectCover(0f, 0f, 1f, 1f, colorArgb, (1f - t).coerceIn(0f, 1f))
        )
        TransitionPreset.FADE_OUT -> listOf(
            rectCover(0f, 0f, 1f, 1f, colorArgb, t.coerceIn(0f, 1f))
        )
        TransitionPreset.FLASH_WHITE -> {
            val peak = sin(t * PI.toFloat()).coerceIn(0f, 1f)
            listOf(rectCover(0f, 0f, 1f, 1f, 0xFFFFFFFFL, peak))
        }
        TransitionPreset.WIPE_LEFT -> {
            val rightX = t.coerceIn(0.02f, 1f)
            listOf(rectCover(0f, 0f, rightX, 1f, colorArgb, 1f))
        }
        TransitionPreset.IRIS_CLOSE -> irisBars(progress = t, colorArgb = colorArgb)
        TransitionPreset.IRIS_OPEN -> irisBars(progress = 1f - t, colorArgb = colorArgb)
        TransitionPreset.GLITCH_BARS -> {
            val rng = Random(seed * 439 + 19)
            val env = sin(t * PI.toFloat()).coerceIn(0.25f, 1f)
            List(7) {
                val y = rng.nextFloat() * 0.9f
                val h = (0.03f + rng.nextFloat() * 0.08f) * env
                val x1 = rng.nextFloat() * 0.55f
                val x2 = (x1 + 0.25f + rng.nextFloat() * 0.55f).coerceAtMost(1f)
                val barColor = if (it % 2 == 0) 0xFFFF1F71L else 0xFF00D4FFL
                rectCover(x1, y, x2, (y + h).coerceAtMost(1f), barColor, 0.72f * env)
            }
        }
        TransitionPreset.IMPACT_SHAKE -> emptyList() // Handled via camera keyframes
    }

    // Four framing rectangles close inward around a shrinking circular-feel window
    private fun irisBars(progress: Float, colorArgb: Long): List<StrokeElement> {
        val margin = (progress * 0.52f).coerceIn(0f, 0.52f)
        if (margin <= 0.01f) return emptyList()
        return listOf(
            rectCover(0f, 0f, 1f, margin, colorArgb, 1f),
            rectCover(0f, 1f - margin, 1f, 1f, colorArgb, 1f),
            rectCover(0f, 0f, margin, 1f, colorArgb, 1f),
            rectCover(1f - margin, 0f, 1f, 1f, colorArgb, 1f),
        )
    }

    /**
     * Generates decaying camera shake keyframes starting at [startFrame] for [durationFrames].
     */
    fun generateImpactShakeKeyframes(
        existing: List<CameraKeyframe>,
        totalFrameCount: Int,
        startFrame: Int,
        durationFrames: Int = 6,
        intensity: Float = 0.7f,
    ): List<CameraKeyframe> {
        val safeStart = startFrame.coerceIn(0, (totalFrameCount - 1).coerceAtLeast(0))
        val safeDur = durationFrames.coerceIn(3, 18)
        val endFrame = (safeStart + safeDur).coerceAtMost((totalFrameCount - 1).coerceAtLeast(0))
        val rng = Random(safeStart * 97 + 13)
        val amt = intensity.coerceIn(0.2f, 1f)

        val generated = mutableListOf<CameraKeyframe>()
        for (f in safeStart..endFrame) {
            val t = if (endFrame == safeStart) 1f else (f - safeStart).toFloat() / (endFrame - safeStart).toFloat()
            val decay = (1f - t)
            if (f == endFrame) {
                generated.add(CameraKeyframe(frameIndex = f, centerX = 0.5f, centerY = 0.5f, zoom = 1f, rotationDeg = 0f))
            } else {
                val dx = (rng.nextFloat() * 2f - 1f) * 0.065f * amt * decay
                val dy = (rng.nextFloat() * 2f - 1f) * 0.065f * amt * decay
                val rot = (rng.nextFloat() * 2f - 1f) * 4.5f * amt * decay
                val zoom = 1f + 0.14f * amt * decay
                generated.add(
                    CameraKeyframe(
                        frameIndex = f,
                        centerX = (0.5f + dx).coerceIn(0.2f, 0.8f),
                        centerY = (0.5f + dy).coerceIn(0.2f, 0.8f),
                        zoom = zoom.coerceIn(1f, 2f),
                        rotationDeg = rot,
                    )
                )
            }
        }
        val replacedIndices = generated.map { it.frameIndex }.toSet()
        return (existing.filterNot { it.frameIndex in replacedIndices } + generated).sortedBy { it.frameIndex }
    }
}
