package com.example.engine

import com.example.data.model.ActionBurstPreset
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

object ActionBurstEngine {

    /**
     * Generates punchy anime/comic action bursts (radial speed lines, whip pan streaks,
     * high-contrast impact flashes, and jagged comic star bursts).
     */
    fun generateBurstFrames(
        preset: ActionBurstPreset,
        frameCount: Int = 3,
        intensity: Float = 0.7f,
        colorArgb: Long = 0xFF16161DL,
        accentColorArgb: Long = 0xFFFFFFFFL,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        seed: Int = 101,
    ): List<FrameData> {
        val safeCount = frameCount.coerceIn(1, 8)
        val amt = intensity.coerceIn(0.25f, 1.0f)

        return List(safeCount) { fIdx ->
            val rng = Random(seed + fIdx * 131 + preset.ordinal * 57)
            val elements = buildList<StrokeElement> {
                when (preset) {
                    ActionBurstPreset.RADIAL_SPEED -> {
                        val lineCount = (18 + amt * 28).toInt()
                        val innerBase = (0.28f - amt * 0.10f).coerceAtLeast(0.14f)
                        for (i in 0 until lineCount) {
                            val angle = (i.toFloat() / lineCount.toFloat()) * 2f * PI.toFloat() + (rng.nextFloat() - 0.5f) * 0.1f
                            val inner = innerBase + rng.nextFloat() * 0.16f
                            val outer = 0.74f
                            add(
                                StrokeElement(
                                    points = listOf(
                                        NormalizedPoint(centerX + cos(angle) * inner, centerY + sin(angle) * inner),
                                        NormalizedPoint(centerX + cos(angle) * outer, centerY + sin(angle) * outer),
                                    ),
                                    colorArgb = if (i % 5 == 0) accentColorArgb else colorArgb,
                                    strokeWidthNorm = (0.004f + rng.nextFloat() * 0.011f) * (0.7f + amt * 0.6f),
                                    brushStyle = BrushStyle.INK,
                                    tapered = true,
                                    opacity = 0.75f + rng.nextFloat() * 0.25f,
                                )
                            )
                        }
                    }
                    ActionBurstPreset.WHIP_LINES -> {
                        val streakCount = (12 + amt * 24).toInt()
                        for (i in 0 until streakCount) {
                            val y = rng.nextFloat()
                            val xStart = (rng.nextFloat() * 0.6f) - 0.1f
                            val len = 0.35f + rng.nextFloat() * 0.65f
                            add(
                                StrokeElement(
                                    points = listOf(
                                        NormalizedPoint(xStart, y),
                                        NormalizedPoint((xStart + len).coerceAtMost(1.05f), y + (rng.nextFloat() - 0.5f) * 0.01f),
                                    ),
                                    colorArgb = if (i % 4 == 0) accentColorArgb else colorArgb,
                                    strokeWidthNorm = (0.004f + rng.nextFloat() * 0.014f) * (0.7f + amt * 0.5f),
                                    brushStyle = BrushStyle.MARKER,
                                    opacity = 0.55f + rng.nextFloat() * 0.4f,
                                )
                            )
                        }
                    }
                    ActionBurstPreset.IMPACT_FLASH -> {
                        // Stark black/white alternating flash frame + jagged radiating shards
                        val isInvert = fIdx % 2 == 1
                        val bg = if (isInvert) 0xFFFFFFFFL else 0xFF101018L
                        val fg = if (isInvert) 0xFF101018L else 0xFFFFFFFFL
                        add(
                            StrokeElement(
                                points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f)),
                                colorArgb = bg,
                                shapeKind = ShapeKind.RECT,
                                shapeFilled = true,
                                opacity = (0.55f + amt * 0.35f).coerceAtMost(0.95f),
                            )
                        )
                        val spikeCount = (10 + amt * 14).toInt()
                        for (i in 0 until spikeCount) {
                            val ang = (i.toFloat() / spikeCount.toFloat()) * 2f * PI.toFloat() + rng.nextFloat() * 0.18f
                            val r1 = 0.08f + rng.nextFloat() * 0.1f
                            val r2 = 0.42f + rng.nextFloat() * 0.25f
                            add(
                                StrokeElement(
                                    points = listOf(
                                        NormalizedPoint(centerX + cos(ang) * r1, centerY + sin(ang) * r1),
                                        NormalizedPoint(centerX + cos(ang) * r2, centerY + sin(ang) * r2),
                                    ),
                                    colorArgb = fg,
                                    strokeWidthNorm = 0.014f + rng.nextFloat() * 0.018f,
                                    brushStyle = BrushStyle.INK,
                                    tapered = true,
                                )
                            )
                        }
                    }
                    ActionBurstPreset.STAR_BURST -> {
                        val pts = mutableListOf<NormalizedPoint>()
                        val spikes = 12 + (amt * 6).toInt()
                        for (i in 0..spikes * 2) {
                            val ang = (i.toFloat() / (spikes * 2).toFloat()) * 2f * PI.toFloat()
                            val r = if (i % 2 == 0) (0.34f + amt * 0.12f) else (0.14f + amt * 0.04f)
                            pts.add(NormalizedPoint(centerX + cos(ang) * r, centerY + sin(ang) * r))
                        }
                        add(
                            StrokeElement(
                                points = pts,
                                colorArgb = colorArgb,
                                strokeWidthNorm = 0.016f,
                                brushStyle = BrushStyle.INK,
                            )
                        )
                        add(
                            StrokeElement(
                                points = listOf(
                                    NormalizedPoint(centerX - 0.12f, centerY - 0.12f),
                                    NormalizedPoint(centerX + 0.12f, centerY + 0.12f),
                                ),
                                colorArgb = accentColorArgb,
                                shapeKind = ShapeKind.OVAL,
                                shapeFilled = true,
                                opacity = 0.85f,
                            )
                        )
                    }
                }
            }
            FrameData(elements = elements)
        }
    }
}
