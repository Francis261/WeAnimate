package com.example.engine

import com.example.data.model.FrameData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.SquashStretchPreset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import java.util.UUID

object SquashStretchEngine {

    /**
     * Applies volume-preserving squash & stretch or trailing speed-smear ghosts across
     * [startFrame]..[endFrame] (inclusive).
     */
    fun applyPresetToFrames(
        frames: List<FrameData>,
        startFrame: Int,
        endFrame: Int,
        preset: SquashStretchPreset,
        intensity: Float = 0.65f,
        directionDeg: Float = 180f,
    ): List<FrameData> {
        if (frames.isEmpty()) return frames
        val safeStart = startFrame.coerceIn(0, frames.lastIndex)
        val safeEnd = endFrame.coerceIn(safeStart, frames.lastIndex)
        val span = (safeEnd - safeStart).coerceAtLeast(1)
        val amt = intensity.coerceIn(0.1f, 1.0f)

        val result = frames.toMutableList()
        for (i in safeStart..safeEnd) {
            val t = (i - safeStart).toFloat() / span.toFloat()
            val frame = result[i]
            result[i] = when (preset) {
                SquashStretchPreset.BOUNCE_SQUASH -> {
                    // Launch tall (t ~ 0.15), flat impact squash (t ~ 0.55), settle (t = 1)
                    val squashWave = sin(t * PI.toFloat() * 2f)
                    val sy = (1f + 0.34f * amt * squashWave).coerceIn(0.60f, 1.48f)
                    val sx = (1f / sy).coerceIn(0.68f, 1.55f)
                    val liftY = -0.08f * amt * sin(t * PI.toFloat()).pow(2)
                    frame.copy(
                        transform = frame.transform.copy(
                            scaleX = sx,
                            scaleY = sy,
                            offsetY = frame.transform.offsetY + liftY,
                        )
                    )
                }
                SquashStretchPreset.ANTICIPATION -> {
                    // Crouch flat first, then snap tall forward
                    val curve = if (t < 0.45f) {
                        -sin((t / 0.45f) * PI.toFloat())
                    } else {
                        sin(((t - 0.45f) / 0.55f) * PI.toFloat())
                    }
                    val sy = (1f + 0.32f * amt * curve).coerceIn(0.62f, 1.45f)
                    val sx = (1f / sy).coerceIn(0.68f, 1.55f)
                    val shiftY = (1f - sy) * 0.14f
                    frame.copy(
                        transform = frame.transform.copy(
                            scaleX = sx,
                            scaleY = sy,
                            offsetY = frame.transform.offsetY + shiftY,
                        )
                    )
                }
                SquashStretchPreset.OVERSHOOT -> {
                    // Elastic spring pop past 1.0 then settle
                    val decay = (1f - t).pow(1.4f)
                    val spring = sin(t * PI.toFloat() * 3f) * decay
                    val sy = (1f + 0.38f * amt * spring).coerceIn(0.64f, 1.48f)
                    val sx = (1f / sy).coerceIn(0.68f, 1.50f)
                    frame.copy(
                        transform = frame.transform.copy(scaleX = sx, scaleY = sy)
                    )
                }
                SquashStretchPreset.IMPACT_PULSE -> {
                    val pulse = sin(t * PI.toFloat()).pow(0.6f)
                    val sx = (1f + 0.36f * amt * pulse).coerceIn(0.65f, 1.52f)
                    val sy = (1f / sx).coerceIn(0.65f, 1.42f)
                    frame.copy(
                        transform = frame.transform.copy(
                            scaleX = sx,
                            scaleY = sy,
                            offsetY = frame.transform.offsetY + 0.04f * amt * pulse,
                        )
                    )
                }
                SquashStretchPreset.SPEED_SMEAR -> {
                    val rad = directionDeg * (PI.toFloat() / 180f)
                    val stepDist = 0.028f * amt
                    val dx = cos(rad) * stepDist
                    val dy = sin(rad) * stepDist
                    val src = frame.elements.filter { !it.isEraser && it.fillColorArgb == null }
                    if (src.isEmpty()) frame
                    else {
                        val ghost1 = src.map { el ->
                            el.copy(
                                id = UUID.randomUUID().toString(),
                                opacity = (el.opacity * 0.42f).coerceIn(0.08f, 0.7f),
                                points = el.points.map { p ->
                                    NormalizedPoint(
                                        x = (p.x + dx).coerceIn(0f, 1f),
                                        y = (p.y + dy).coerceIn(0f, 1f),
                                        pressure = p.pressure,
                                    )
                                },
                            )
                        }
                        val ghost2 = src.map { el ->
                            el.copy(
                                id = UUID.randomUUID().toString(),
                                opacity = (el.opacity * 0.22f).coerceIn(0.05f, 0.45f),
                                points = el.points.map { p ->
                                    NormalizedPoint(
                                        x = (p.x + dx * 2f).coerceIn(0f, 1f),
                                        y = (p.y + dy * 2f).coerceIn(0f, 1f),
                                        pressure = p.pressure,
                                    )
                                },
                            )
                        }
                        frame.copy(elements = ghost2 + ghost1 + frame.elements)
                    }
                }
            }
        }
        return result
    }

    fun resetTransformsInRange(
        frames: List<FrameData>,
        startFrame: Int,
        endFrame: Int,
    ): List<FrameData> {
        if (frames.isEmpty()) return frames
        val safeStart = startFrame.coerceIn(0, frames.lastIndex)
        val safeEnd = endFrame.coerceIn(safeStart, frames.lastIndex)
        return frames.mapIndexed { idx, f ->
            if (idx in safeStart..safeEnd) f.copy(transform = LayerTransform()) else f
        }
    }
}
