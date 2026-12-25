package com.example.engine

import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ParticlePreset
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object ParticleFxEngine {

    private val ConfettiPalette = listOf(
        0xFFFF1F71L,
        0xFF00D4FFL,
        0xFFFFD166L,
        0xFF06D6A0L,
        0xFFA855F7L,
        0xFFFF6B35L,
    )

    /**
     * Generates deterministic looping particle FX frames (rain, snow, sparkles, dust, confetti, embers).
     */
    fun generateParticleFrames(
        preset: ParticlePreset,
        frameCount: Int,
        density: Int = 24,
        wind: Float = 0.25f,
        speed: Float = 1.0f,
        primaryColorArgb: Long = preset.defaultColorArgb,
        secondaryColorArgb: Long = preset.defaultSecondaryArgb,
        seed: Int = 42,
    ): List<FrameData> {
        val safeFrames = frameCount.coerceAtLeast(1)
        val safeCount = density.coerceIn(6, 60)
        val safeSpeed = speed.coerceIn(0.3f, 2.5f)
        val rng = Random(seed + preset.ordinal * 997)

        val baseX = FloatArray(safeCount) { rng.nextFloat() }
        val baseY = FloatArray(safeCount) { rng.nextFloat() }
        val phase = FloatArray(safeCount) { rng.nextFloat() }
        val scale = FloatArray(safeCount) { 0.65f + rng.nextFloat() * 0.9f }
        val colorPick = IntArray(safeCount) { rng.nextInt(ConfettiPalette.size) }

        return List(safeFrames) { frameIdx ->
            val t = frameIdx.toFloat() / safeFrames.toFloat()
            val elements = buildList<StrokeElement> {
                for (i in 0 until safeCount) {
                    val p = (t * safeSpeed + phase[i]) % 1f
                    val drift = (p * wind * 0.45f)
                    when (preset) {
                        ParticlePreset.RAIN -> {
                            val x = wrap01(baseX[i] + drift)
                            val y = wrap01(baseY[i] + p * 1.15f)
                            val streakX = wind * 0.032f
                            val streakY = 0.055f * scale[i]
                            add(
                                StrokeElement(
                                    points = listOf(
                                        NormalizedPoint(x, y),
                                        NormalizedPoint(x + streakX, y + streakY),
                                    ),
                                    colorArgb = if (i % 2 == 0) primaryColorArgb else secondaryColorArgb,
                                    strokeWidthNorm = 0.005f * scale[i],
                                    opacity = (0.45f + (i % 3) * 0.18f).coerceAtMost(0.9f),
                                    brushStyle = BrushStyle.PEN,
                                )
                            )
                        }
                        ParticlePreset.SNOW -> {
                            val sway = sin((p * 2f * PI).toFloat() + i) * 0.028f
                            val x = wrap01(baseX[i] + drift * 0.5f + sway)
                            val y = wrap01(baseY[i] + p * 0.85f)
                            val r = 0.008f * scale[i]
                            add(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(x - r, y - r), NormalizedPoint(x + r, y + r)),
                                    colorArgb = if (i % 3 == 0) secondaryColorArgb else primaryColorArgb,
                                    shapeKind = ShapeKind.OVAL,
                                    shapeFilled = true,
                                    opacity = 0.72f + (i % 3) * 0.09f,
                                )
                            )
                        }
                        ParticlePreset.SPARKLES -> {
                            val pulse = kotlin.math.abs(sin(((p * 2f + phase[i]) * PI).toFloat()))
                            if (pulse > 0.22f) {
                                val x = baseX[i]
                                val y = baseY[i]
                                val r = (0.010f + 0.022f * pulse) * scale[i]
                                val col = if (i % 2 == 0) primaryColorArgb else secondaryColorArgb
                                add(
                                    StrokeElement(
                                        points = listOf(NormalizedPoint(x - r, y), NormalizedPoint(x + r, y)),
                                        colorArgb = col,
                                        strokeWidthNorm = 0.006f * pulse + 0.003f,
                                        opacity = pulse.coerceIn(0.25f, 1f),
                                        brushStyle = BrushStyle.GLOW,
                                    )
                                )
                                add(
                                    StrokeElement(
                                        points = listOf(NormalizedPoint(x, y - r), NormalizedPoint(x, y + r)),
                                        colorArgb = col,
                                        strokeWidthNorm = 0.006f * pulse + 0.003f,
                                        opacity = pulse.coerceIn(0.25f, 1f),
                                        brushStyle = BrushStyle.GLOW,
                                    )
                                )
                            }
                        }
                        ParticlePreset.DUST -> {
                            val x = wrap01(0.15f + (baseX[i] * 0.7f) + drift * 0.4f + (p - 0.5f) * 0.14f)
                            val y = (0.82f - p * 0.35f * scale[i] + sin(i.toFloat()) * 0.06f).coerceIn(0.2f, 0.96f)
                            val r = (0.014f + p * 0.028f) * scale[i]
                            val fade = (1f - p).coerceIn(0.12f, 0.65f)
                            add(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(x - r, y - r), NormalizedPoint(x + r, y + r)),
                                    colorArgb = if (i % 2 == 0) primaryColorArgb else secondaryColorArgb,
                                    shapeKind = ShapeKind.OVAL,
                                    shapeFilled = true,
                                    opacity = fade,
                                )
                            )
                        }
                        ParticlePreset.CONFETTI -> {
                            val sway = sin((p * 4f * PI).toFloat() + i * 0.7f) * 0.032f
                            val x = wrap01(baseX[i] + drift * 0.6f + sway)
                            val y = wrap01(baseY[i] + p * 1.05f)
                            val ang = p * 2f * PI.toFloat() * 2f + i
                            val len = 0.018f * scale[i]
                            val dx = cos(ang) * len
                            val dy = sin(ang) * len * 0.7f
                            add(
                                StrokeElement(
                                    points = listOf(
                                        NormalizedPoint(x - dx, y - dy),
                                        NormalizedPoint(x + dx, y + dy),
                                    ),
                                    colorArgb = ConfettiPalette[colorPick[i]],
                                    strokeWidthNorm = 0.012f * scale[i],
                                    opacity = 0.95f,
                                    brushStyle = BrushStyle.MARKER,
                                )
                            )
                        }
                        ParticlePreset.EMBERS -> {
                            val sway = sin((p * 3f * PI).toFloat() + i) * 0.038f
                            val x = wrap01(baseX[i] + drift * 0.35f + sway)
                            val y = wrap01(1f - ((baseY[i] + p * 1.1f) % 1f))
                            val fade = (0.35f + 0.65f * (1f - (1f - y))).coerceIn(0.25f, 1f)
                            val r = 0.008f * scale[i]
                            add(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(x - r, y - r), NormalizedPoint(x + r, y + r)),
                                    colorArgb = if (i % 3 == 0) secondaryColorArgb else primaryColorArgb,
                                    shapeKind = ShapeKind.OVAL,
                                    shapeFilled = true,
                                    opacity = fade,
                                    brushStyle = BrushStyle.GLOW,
                                )
                            )
                        }
                    }
                }
            }
            FrameData(elements = elements)
        }
    }

    private fun wrap01(v: Float): Float {
        val m = v % 1f
        return if (m < 0f) m + 1f else m
    }
}
