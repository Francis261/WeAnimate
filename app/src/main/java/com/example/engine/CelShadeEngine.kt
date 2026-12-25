package com.example.engine

import com.example.data.model.CelShadeMode
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import java.util.UUID

object CelShadeEngine {

    /**
     * Generates a clip-masked cel-shadow and/or rim-light layer from [sourceLayer]'s ink strokes,
     * offset opposite/toward [lightAngleDeg].
     */
    fun generateCelPassLayer(
        sourceLayer: LayerData,
        mode: CelShadeMode,
        lightAngleDeg: Float = -45f,
        offsetNorm: Float = 0.018f,
        shadowColorArgb: Long = 0xFF282048L,
        rimColorArgb: Long = 0xFFFFF5B8L,
        passOpacity: Float = 0.45f,
    ): LayerData {
        val rad = lightAngleDeg * (PI.toFloat() / 180f)
        val lightDx = cos(rad) * offsetNorm
        val lightDy = sin(rad) * offsetNorm
        val safeOpacity = passOpacity.coerceIn(0.15f, 0.95f)

        val frames = sourceLayer.frames.map { frame ->
            val src = frame.elements.filter { !it.isEraser && it.textContent == null }
            val outElements = buildList {
                if (mode == CelShadeMode.SHADOW || mode == CelShadeMode.DUAL_TONE) {
                    // Shadow shifted away from the light source
                    for (el in src) {
                        add(
                            el.copy(
                                id = UUID.randomUUID().toString(),
                                colorArgb = shadowColorArgb,
                                fillColorArgb = el.fillColorArgb?.let { shadowColorArgb },
                                strokeWidthNorm = (el.strokeWidthNorm * 1.45f).coerceAtMost(0.08f),
                                opacity = safeOpacity,
                                points = el.points.map { p ->
                                    NormalizedPoint(
                                        x = (p.x - lightDx).coerceIn(0f, 1f),
                                        y = (p.y - lightDy).coerceIn(0f, 1f),
                                        pressure = p.pressure,
                                    )
                                },
                            )
                        )
                    }
                }
                if (mode == CelShadeMode.RIM_LIGHT || mode == CelShadeMode.DUAL_TONE) {
                    // Bright crisp rim shifted toward the light source
                    for (el in src) {
                        add(
                            el.copy(
                                id = UUID.randomUUID().toString(),
                                colorArgb = rimColorArgb,
                                fillColorArgb = el.fillColorArgb?.let { rimColorArgb },
                                strokeWidthNorm = (el.strokeWidthNorm * 0.85f).coerceAtLeast(0.004f),
                                opacity = (safeOpacity + 0.18f).coerceAtMost(0.95f),
                                points = el.points.map { p ->
                                    NormalizedPoint(
                                        x = (p.x + lightDx * 0.7f).coerceIn(0f, 1f),
                                        y = (p.y + lightDy * 0.7f).coerceIn(0f, 1f),
                                        pressure = p.pressure,
                                    )
                                },
                            )
                        )
                    }
                }
            }
            FrameData(
                elements = outElements,
                transform = frame.transform,
                holdCount = frame.holdCount,
            )
        }

        val name = when (mode) {
            CelShadeMode.SHADOW -> "Cel Shadow (${sourceLayer.name})"
            CelShadeMode.RIM_LIGHT -> "Rim Light (${sourceLayer.name})"
            CelShadeMode.DUAL_TONE -> "Cel Shade (${sourceLayer.name})"
        }
        return LayerData(
            name = name,
            frames = frames,
            clipToLayerBelow = true,
            opacity = 1f,
        )
    }
}
