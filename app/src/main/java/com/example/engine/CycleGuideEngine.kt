package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.CyclePreset
import com.example.data.model.FrameData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object CycleGuideEngine {

    /**
     * Generates an editable stick-figure/mannequin cycle guide across [frameCount] frames
     * so animators can draw characters cleanly over solid motion timing.
     */
    fun generateCycleFrames(
        preset: CyclePreset,
        frameCount: Int,
        stride: Float = 0.85f,
        bounce: Float = 0.7f,
        colorArgb: Long = 0xFF00D4FFL,
    ): List<FrameData> {
        val count = frameCount.coerceAtLeast(2)
        val s = stride.coerceIn(0.3f, 1.4f)
        val b = bounce.coerceIn(0.1f, 1.5f)
        return List(count) { idx ->
            val phase = (idx.toFloat() / count.toFloat()) * (PI.toFloat() * 2f)
            FrameData(
                elements = buildPose(preset, phase, s, b, colorArgb)
            )
        }
    }

    private fun line(
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        colorArgb: Long,
        widthNorm: Float = 0.010f,
        opacity: Float = 0.78f,
    ) = StrokeElement(
        points = listOf(
            NormalizedPoint(x1.coerceIn(0.05f, 0.95f), y1.coerceIn(0.05f, 0.95f)),
            NormalizedPoint(x2.coerceIn(0.05f, 0.95f), y2.coerceIn(0.05f, 0.95f)),
        ),
        colorArgb = colorArgb,
        strokeWidthNorm = widthNorm,
        opacity = opacity,
        brushStyle = BrushStyle.PEN,
    )

    private fun headOval(
        cx: Float,
        cy: Float,
        radius: Float,
        colorArgb: Long,
    ) = StrokeElement(
        points = listOf(
            NormalizedPoint((cx - radius).coerceIn(0.05f, 0.95f), (cy - radius).coerceIn(0.05f, 0.95f)),
            NormalizedPoint((cx + radius).coerceIn(0.05f, 0.95f), (cy + radius).coerceIn(0.05f, 0.95f)),
        ),
        colorArgb = colorArgb,
        strokeWidthNorm = 0.010f,
        opacity = 0.80f,
        shapeKind = ShapeKind.OVAL,
        shapeFilled = false,
    )

    private fun buildPose(
        preset: CyclePreset,
        phase: Float,
        stride: Float,
        bounce: Float,
        color: Long,
    ): List<StrokeElement> {
        val groundY = 0.84f
        val cx = 0.5f

        val hipBob: Float
        val torsoLean: Float
        val legAmp: Float
        val armAmp: Float
        val kneeBend: Float
        val headR = 0.068f

        when (preset) {
            CyclePreset.WALK -> {
                hipBob = -abs(sin(phase)) * 0.032f * bounce
                torsoLean = 0.025f
                legAmp = 0.14f * stride
                armAmp = 0.11f * stride
                kneeBend = 0.05f * stride
            }
            CyclePreset.RUN -> {
                hipBob = -abs(sin(phase)) * 0.065f * bounce
                torsoLean = 0.075f
                legAmp = 0.21f * stride
                armAmp = 0.17f * stride
                kneeBend = 0.085f * stride
            }
            CyclePreset.SNEAK -> {
                hipBob = 0.045f - abs(sin(phase)) * 0.022f * bounce
                torsoLean = 0.095f
                legAmp = 0.11f * stride
                armAmp = 0.08f * stride
                kneeBend = 0.07f * stride
            }
            CyclePreset.JUMP -> {
                val air = sin(phase * 0.5f).coerceAtLeast(0f)
                hipBob = -air * 0.20f * bounce
                torsoLean = 0.03f * cos(phase * 0.5f)
                val hipY = 0.54f + hipBob
                val shX = cx + torsoLean
                val shY = hipY - 0.19f
                val headY = shY - 0.088f
                val tuck = air * 0.075f
                val armLift = air * 0.16f
                return listOf(
                    headOval(shX, headY, headR, color),
                    line(cx, hipY, shX, shY, color, 0.012f),
                    // Legs tuck in midair
                    line(cx, hipY, cx + 0.06f, hipY + 0.14f - tuck, color),
                    line(cx + 0.06f, hipY + 0.14f - tuck, cx + 0.02f, (groundY - air * 0.18f * bounce), color),
                    line(cx, hipY, cx - 0.06f, hipY + 0.14f - tuck, color),
                    line(cx - 0.06f, hipY + 0.14f - tuck, cx - 0.03f, (groundY - air * 0.18f * bounce), color),
                    // Arms sweep upward
                    line(shX, shY, shX + 0.10f, shY + 0.08f - armLift, color),
                    line(shX, shY, shX - 0.10f, shY + 0.08f - armLift, color),
                    // Ground marker
                    line(0.28f, groundY + 0.015f, 0.72f, groundY + 0.015f, color, 0.006f, 0.35f),
                )
            }
            CyclePreset.IDLE -> {
                val breath = sin(phase) * 0.015f * bounce
                val hipY = 0.55f
                val shY = 0.35f + breath
                val headY = shY - 0.088f
                return listOf(
                    headOval(cx, headY, headR, color),
                    line(cx, hipY, cx, shY, color, 0.012f),
                    line(cx, hipY, cx - 0.045f, 0.70f, color),
                    line(cx - 0.045f, 0.70f, cx - 0.055f, groundY, color),
                    line(cx, hipY, cx + 0.045f, 0.70f, color),
                    line(cx + 0.045f, 0.70f, cx + 0.055f, groundY, color),
                    line(cx, shY, cx - 0.08f, shY + 0.13f + breath * 0.5f, color),
                    line(cx, shY, cx + 0.08f, shY + 0.13f + breath * 0.5f, color),
                    line(0.30f, groundY + 0.015f, 0.70f, groundY + 0.015f, color, 0.006f, 0.35f),
                )
            }
            CyclePreset.WAVE -> {
                val sway = sin(phase) * 0.015f * bounce
                val waveHandX = cx + 0.15f + sin(phase * 2f) * 0.065f * stride
                val waveHandY = 0.19f + cos(phase * 2f) * 0.025f
                val hipY = 0.55f
                val shY = 0.35f + sway
                val headY = shY - 0.088f
                return listOf(
                    headOval(cx, headY, headR, color),
                    line(cx, hipY, cx, shY, color, 0.012f),
                    line(cx, hipY, cx - 0.05f, 0.70f, color),
                    line(cx - 0.05f, 0.70f, cx - 0.06f, groundY, color),
                    line(cx, hipY, cx + 0.05f, 0.70f, color),
                    line(cx + 0.05f, 0.70f, cx + 0.06f, groundY, color),
                    // Resting left arm
                    line(cx, shY, cx - 0.09f, shY + 0.14f, color),
                    // Waving right arm
                    line(cx, shY, cx + 0.11f, shY - 0.05f, color),
                    line(cx + 0.11f, shY - 0.05f, waveHandX, waveHandY, color),
                    line(0.30f, groundY + 0.015f, 0.70f, groundY + 0.015f, color, 0.006f, 0.35f),
                )
            }
        }

        val hipY = 0.54f + hipBob
        val shX = cx + torsoLean
        val shY = hipY - 0.19f
        val headY = shY - 0.088f

        val legSwing1 = sin(phase) * legAmp
        val legLift1 = cos(phase).coerceAtLeast(0f) * kneeBend
        val legSwing2 = -legSwing1
        val legLift2 = (-cos(phase)).coerceAtLeast(0f) * kneeBend

        val knee1X = cx + legSwing1 * 0.65f + 0.02f
        val knee1Y = hipY + 0.15f - legLift1 * 0.6f
        val foot1X = cx + legSwing1
        val foot1Y = (groundY - legLift1).coerceAtMost(groundY)

        val knee2X = cx + legSwing2 * 0.65f + 0.02f
        val knee2Y = hipY + 0.15f - legLift2 * 0.6f
        val foot2X = cx + legSwing2
        val foot2Y = (groundY - legLift2).coerceAtMost(groundY)

        // Arms swing opposite the legs
        val armSwing1 = -sin(phase) * armAmp
        val armSwing2 = sin(phase) * armAmp
        val elbow1X = shX + armSwing1 * 0.55f
        val elbow1Y = shY + 0.10f
        val hand1X = shX + armSwing1 + 0.03f
        val hand1Y = shY + 0.17f - abs(armSwing1) * 0.25f

        val elbow2X = shX + armSwing2 * 0.55f
        val elbow2Y = shY + 0.10f
        val hand2X = shX + armSwing2 + 0.03f
        val hand2Y = shY + 0.17f - abs(armSwing2) * 0.25f

        return listOf(
            // Back limbs (slightly dimmer for instant depth readability)
            line(cx, hipY, knee2X, knee2Y, color, 0.009f, 0.45f),
            line(knee2X, knee2Y, foot2X, foot2Y, color, 0.009f, 0.45f),
            line(shX, shY, elbow2X, elbow2Y, color, 0.008f, 0.45f),
            line(elbow2X, elbow2Y, hand2X, hand2Y, color, 0.008f, 0.45f),
            // Torso & head
            line(cx, hipY, shX, shY, color, 0.013f, 0.85f),
            headOval(shX + 0.01f, headY, headR, color),
            // Front limbs
            line(cx, hipY, knee1X, knee1Y, color, 0.010f, 0.85f),
            line(knee1X, knee1Y, foot1X, foot1Y, color, 0.010f, 0.85f),
            line(shX, shY, elbow1X, elbow1Y, color, 0.009f, 0.85f),
            line(elbow1X, elbow1Y, hand1X, hand1Y, color, 0.009f, 0.85f),
            // Ground line
            line(0.20f, groundY + 0.015f, 0.80f, groundY + 0.015f, color, 0.006f, 0.35f),
        )
    }
}
