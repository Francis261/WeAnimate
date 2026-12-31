package com.example.engine

import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiArtistSceneLayoutEngine
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sin

enum class SceneLightingPreset(
    val displayName: String,
    val angleDeg: Float, // -90 = far left, 0 = overhead noon, +90 = far right
    val shadowArgb: Long,
    val rimArgb: Long,
    val washTopArgb: Long,
    val washBottomArgb: Long,
    val defaultIntensity: Float,
    val blendMode: LayerBlendMode,
) {
    MORNING_LEFT(
        displayName = "Morning Left",
        angleDeg = -48f,
        shadowArgb = 0xFF1E293BL,
        rimArgb = 0xFFFFF4D6L,
        washTopArgb = 0xFFFFDF9AL,
        washBottomArgb = 0xFF93C5FDL,
        defaultIntensity = 0.55f,
        blendMode = LayerBlendMode.NORMAL,
    ),
    AFTERNOON_RIGHT(
        displayName = "Afternoon Right",
        angleDeg = 48f,
        shadowArgb = 0xFF1F2438L,
        rimArgb = 0xFFFFF0C8L,
        washTopArgb = 0xFFFFC971L,
        washBottomArgb = 0xFF3B82F6L,
        defaultIntensity = 0.58f,
        blendMode = LayerBlendMode.NORMAL,
    ),
    NOON_TOP(
        displayName = "Crisp Noon",
        angleDeg = 0f,
        shadowArgb = 0xFF0F172AL,
        rimArgb = 0xFFFFFFFFL,
        washTopArgb = 0xFFFFFFFFL,
        washBottomArgb = 0xFFBFDBFEL,
        defaultIntensity = 0.42f,
        blendMode = LayerBlendMode.OVERLAY,
    ),
    GOLDEN_SUNSET(
        displayName = "Golden Sunset",
        angleDeg = -70f,
        shadowArgb = 0xFF2D1B4EL,
        rimArgb = 0xFFFFC857L,
        washTopArgb = 0xFFFF7B29L,
        washBottomArgb = 0xFF5B21B6L,
        defaultIntensity = 0.72f,
        blendMode = LayerBlendMode.NORMAL,
    ),
    MOONLIT_NIGHT(
        displayName = "Moonlit",
        angleDeg = 38f,
        shadowArgb = 0xFF090D1FL,
        rimArgb = 0xFF93C5FDL,
        washTopArgb = 0xFF1E3A8AL,
        washBottomArgb = 0xFF0F172AL,
        defaultIntensity = 0.68f,
        blendMode = LayerBlendMode.MULTIPLY,
    ),
    DRAMATIC_BACK(
        displayName = "Dramatic Rim",
        angleDeg = 0f,
        shadowArgb = 0xFF120E24L,
        rimArgb = 0xFFFFE5A3L,
        washTopArgb = 0xFFF59E0BL,
        washBottomArgb = 0xFF1E1B4BL,
        defaultIntensity = 0.78f,
        blendMode = LayerBlendMode.OVERLAY,
    );

    companion object {
        fun fromToken(raw: String): SceneLightingPreset? {
            val k = raw.trim().uppercase(Locale.US).replace("-", "_").replace(" ", "_")
            return entries.firstOrNull { it.name == k } ?: when {
                "SUNSET" in k || "GOLDEN" in k || "DUSK" in k -> GOLDEN_SUNSET
                "MOON" in k || "NIGHT" in k -> MOONLIT_NIGHT
                "MORNING" in k || "LEFT" in k -> MORNING_LEFT
                "AFTERNOON" in k || "RIGHT" in k -> AFTERNOON_RIGHT
                "NOON" in k || "TOP" in k -> NOON_TOP
                "BACK" in k || "RIM" in k || "DRAMA" in k -> DRAMATIC_BACK
                else -> null
            }
        }
    }
}

/**
 * Applies a single cohesive scene light angle, directional contact shadows, sun-facing rim
 * highlights, and a subtle atmospheric wash across every visible subject layer on the canvas.
 *
 * All generated elements are tagged with `creationSource = SMART_LIGHT_SOURCE` so re-applying
 * or clearing scene lighting never harms hand-drawn artwork.
 */
object SceneLightingEngine {

    const val SMART_LIGHT_SOURCE = "smart_scene_lighting"
    const val LIGHTING_LAYER_NAME = "Scene Lighting"

    private val SURFACE_TOKENS = listOf("floor", "ground", "road", "table", "desk", "platform", "surface")
    private val SKY_TOKENS = listOf("cloud", "sun", "moon", "star", "sky")

    fun clearSceneLighting(project: ProjectData): ProjectData {
        val cleanedLayers = project.layers
            .filterNot { it.name == LIGHTING_LAYER_NAME }
            .map { layer ->
                val frames = layer.frames.map { frame ->
                    frame.copy(elements = frame.elements.filterNot { it.creationSource == SMART_LIGHT_SOURCE })
                }
                layer.copy(frames = frames)
            }
        return project.copy(layers = cleanedLayers)
    }

    fun applySceneLighting(
        project: ProjectData,
        preset: SceneLightingPreset,
        intensity: Float = preset.defaultIntensity,
        customAngleDeg: Float? = null,
        targetFrames: List<Int> = (0 until project.frameCount.coerceAtLeast(1)).toList(),
        onlyLayerName: String = "",
    ): ProjectData {
        val safeIntensity = intensity.takeIf { it.isFinite() }?.coerceIn(0.10f, 1.0f) ?: preset.defaultIntensity
        val angleDeg = (customAngleDeg ?: preset.angleDeg).coerceIn(-82f, 82f)
        val angleRad = Math.toRadians(angleDeg.toDouble())
        // Light from left (-angle) casts shadow toward right (+dx) and places rim highlight on left edge!
        val shadowDirX = -sin(angleRad).toFloat()
        val litFromLeft = angleDeg < -12f
        val litFromRight = angleDeg > 12f
        val cleanBase = clearSceneLighting(project)
        val frameSet = targetFrames.filter { it in 0 until cleanBase.frameCount.coerceAtLeast(1) }.toSet()
        if (frameSet.isEmpty()) return cleanBase

        val updatedLayers = cleanBase.layers.map { layer ->
            if (!layer.isVisible || layer.isLocked) return@map layer
            if (onlyLayerName.isNotBlank() && !layer.name.equals(onlyLayerName, ignoreCase = true)) return@map layer
            if (AiArtistQualityPolicy.isBackdropLayerName(layer.name)) return@map layer
            val lowName = layer.name.lowercase(Locale.US)
            if (SURFACE_TOKENS.any { it in lowName } || SKY_TOKENS.any { it in lowName }) return@map layer

            val nextFrames = layer.frames.mapIndexed { fi, frame ->
                if (fi !in frameSet) return@mapIndexed frame
                val contentEls = frame.elements.filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
                if (contentEls.isEmpty()) return@mapIndexed frame
                val box = AiArtistSceneLayoutEngine.unionBounds(contentEls) ?: return@mapIndexed frame
                if (box.width > 0.85f && box.height > 0.75f) return@mapIndexed frame

                val shadowStretch = abs(shadowDirX) * box.width * 0.42f * safeIntensity
                val shadowShiftX = shadowDirX * box.width * 0.28f * safeIntensity
                val shMinX = (box.minX + shadowShiftX - shadowStretch * 0.25f).coerceIn(0f, 0.98f)
                val shMaxX = (box.maxX + shadowShiftX + shadowStretch * 0.25f).coerceIn(shMinX + 0.02f, 1f)
                val shH = (box.height * 0.11f).coerceIn(0.015f, 0.055f)
                val shadowEl = StrokeElement(
                    id = UUID.randomUUID().toString(),
                    points = listOf(
                        NormalizedPoint(shMinX, (box.maxY - shH * 0.45f).coerceIn(0f, 0.99f), 0.8f),
                        NormalizedPoint(shMaxX, (box.maxY + shH * 0.55f).coerceIn(0f, 1f), 0.8f),
                    ),
                    colorArgb = 0x00000000L, // Borderless soft shadow!
                    fillColorArgb = preset.shadowArgb,
                    strokeWidthNorm = 0.0012f,
                    opacity = (0.28f * safeIntensity).coerceIn(0.10f, 0.45f),
                    brushStyle = BrushStyle.GOUACHE,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = true,
                    label = "${layer.name}_cast_shadow",
                    creationSource = SMART_LIGHT_SOURCE,
                )

                // Silhouette-clipped radial rim/key glow centered on the sun-facing edge:
                // zero floating lines in empty sky and natural falloff from any light angle!
                val rimRect = when {
                    litFromLeft -> listOf(
                        NormalizedPoint((box.minX - box.width * 0.28f).coerceIn(0f, 1f), (box.minY - box.height * 0.10f).coerceIn(0f, 1f), 1f),
                        NormalizedPoint((box.minX + box.width * 0.42f).coerceIn(0f, 1f), (box.maxY - box.height * 0.05f).coerceIn(0f, 1f), 1f),
                    )
                    litFromRight -> listOf(
                        NormalizedPoint((box.maxX - box.width * 0.42f).coerceIn(0f, 1f), (box.minY - box.height * 0.10f).coerceIn(0f, 1f), 1f),
                        NormalizedPoint((box.maxX + box.width * 0.28f).coerceIn(0f, 1f), (box.maxY - box.height * 0.05f).coerceIn(0f, 1f), 1f),
                    )
                    else -> listOf(
                        NormalizedPoint((box.minX - box.width * 0.05f).coerceIn(0f, 1f), (box.minY - box.height * 0.24f).coerceIn(0f, 1f), 1f),
                        NormalizedPoint((box.maxX + box.width * 0.05f).coerceIn(0f, 1f), (box.minY + box.height * 0.44f).coerceIn(0f, 1f), 1f),
                    )
                }
                val rimEl = StrokeElement(
                    id = UUID.randomUUID().toString(),
                    points = rimRect,
                    colorArgb = 0x00000000L, // Borderless clipped key-light glow!
                    fillColorArgb = preset.rimArgb,
                    gradientStyle = GradientStyle.RADIAL,
                    gradientEndColorArgb = 0x00000000L,
                    strokeWidthNorm = 0.0012f,
                    opacity = (0.36f * safeIntensity).coerceIn(0.14f, 0.50f),
                    brushStyle = BrushStyle.GOUACHE,
                    shapeKind = ShapeKind.OVAL,
                    shapeFilled = true,
                    alphaClipped = true,
                    label = "${layer.name}_rim_light",
                    creationSource = SMART_LIGHT_SOURCE,
                )
                // Cast shadow underneath subject; silhouette-clipped rim highlight on top!
                frame.copy(elements = listOf(shadowEl) + frame.elements + listOf(rimEl))
            }
            layer.copy(frames = nextFrames)
        }

        // Top-level cohesive atmospheric wash + directional sun-side radial glow matching the light angle
        val washOpacity = when (preset.blendMode) {
            LayerBlendMode.MULTIPLY -> (0.58f * safeIntensity).coerceIn(0.22f, 0.72f)
            LayerBlendMode.OVERLAY -> (0.38f * safeIntensity).coerceIn(0.14f, 0.50f)
            else -> (0.42f * safeIntensity).coerceIn(0.18f, 0.52f)
        }
        val sunCx = (0.5f + sin(angleRad).toFloat() * 0.42f).coerceIn(0.06f, 0.94f)
        val washFrames = List(cleanBase.frameCount.coerceAtLeast(1)) { fi ->
            if (fi !in frameSet) FrameData()
            else FrameData(
                elements = listOf(
                    StrokeElement(
                        id = UUID.randomUUID().toString(),
                        points = listOf(
                            NormalizedPoint(0f, 0f, 1f),
                            NormalizedPoint(1f, 1f, 1f),
                        ),
                        colorArgb = 0x00000000L,
                        fillColorArgb = preset.washTopArgb,
                        gradientStyle = GradientStyle.LINEAR,
                        gradientEndColorArgb = preset.washBottomArgb,
                        strokeWidthNorm = 0.0012f,
                        opacity = washOpacity,
                        brushStyle = BrushStyle.GOUACHE,
                        shapeKind = ShapeKind.RECT,
                        shapeFilled = true,
                        label = "scene_light_wash",
                        creationSource = SMART_LIGHT_SOURCE,
                    ),
                    StrokeElement(
                        id = UUID.randomUUID().toString(),
                        points = listOf(
                            NormalizedPoint((sunCx - 0.36f), -0.10f, 1f),
                            NormalizedPoint((sunCx + 0.36f), 0.72f, 1f),
                        ),
                        colorArgb = 0x00000000L,
                        fillColorArgb = preset.rimArgb,
                        gradientStyle = GradientStyle.RADIAL,
                        gradientEndColorArgb = 0x00000000L,
                        gradientStops = listOf(
                            com.example.data.model.GradientStop(0f, preset.rimArgb),
                            com.example.data.model.GradientStop(0.72f, 0x00000000L),
                        ),
                        strokeWidthNorm = 0.0012f,
                        opacity = (0.34f * safeIntensity).coerceIn(0.12f, 0.44f),
                        brushStyle = BrushStyle.GOUACHE,
                        shapeKind = ShapeKind.OVAL,
                        shapeFilled = true,
                        label = "scene_light_flare",
                        creationSource = SMART_LIGHT_SOURCE,
                    ),
                )
            )
        }
        val washLayer = LayerData(
            name = LIGHTING_LAYER_NAME,
            frames = washFrames,
            opacity = 1.0f,
            blendMode = preset.blendMode,
        )
        return cleanBase.copy(layers = updatedLayers + washLayer)
    }
}
