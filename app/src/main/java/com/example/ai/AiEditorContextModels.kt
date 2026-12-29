package com.example.ai

import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.DrawingTool
import com.example.data.model.FillMode
import com.example.data.model.GradientStyle
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.SymmetryMode
import java.io.File

/**
 * Shared editor-state update payloads and media request contract used exclusively
 * by the unified Native AI Artist pipeline (`com.example.ai.artist.*`).
 */
data class AiBrushStateUpdate(
    val activeTool: DrawingTool? = null,
    val brushStyle: BrushStyle? = null,
    val brushSizeNorm: Float? = null,
    val brushOpacity: Float? = null,
    val brushColorArgb: Long? = null,
    val brushStabilizer: Float? = null,
    val symmetryMode: SymmetryMode? = null,
    val fillMode: FillMode? = null,
    val brushTuning: BrushTuning? = null,
    val gradientStyle: GradientStyle? = null,
    val gradientEndColorArgb: Long? = null,
)

data class AiColorStateUpdate(
    val brushColorArgb: Long? = null,
    val gradientEndColorArgb: Long? = null,
    val gradientStyle: GradientStyle? = null,
    val sampledColorHex: String? = null,
)

data class AiPlaybackCommand(
    val action: String, // PLAY | PAUSE | STOP | JUMP_FRAME | TOGGLE_LOOP | SET_FPS | TOGGLE_ONION | TOGGLE_CAMERA_PREVIEW
    val frameIndex: Int? = null,
    val fps: Int? = null,
    val enabled: Boolean? = null,
)

data class AiToolEditorContext(
    val selectedElementIds: Set<String> = emptySet(),
    val clipboardElements: List<StrokeElement> = emptyList(),
    val activeBrushStyle: BrushStyle = BrushStyle.PEN,
    val activeBrushColorArgb: Long = 0xFF16161DL,
    val activeBrushSizeNorm: Float = 0.014f,
    val activeBrushOpacity: Float = 1f,
    val activeBrushTuning: BrushTuning = BrushTuning(),
    val activeStabilizer: Float = 0.25f,
    val activeSymmetry: SymmetryMode = SymmetryMode.OFF,
    val activeTool: DrawingTool = DrawingTool.DRAW,
    val activeGradientStyle: GradientStyle = GradientStyle.NONE,
    val activeGradientEndColorArgb: Long = 0xFF00A6FFL,
    val activeFillMode: FillMode = FillMode.BUCKET,
    val rasterCutoutDir: File? = null,
    val eyedropperColorSampler: ((Float, Float) -> Long?)? = null,
    val availableSymbols: List<SymbolItem> = emptyList(),
)

data class AiMediaRequest(
    val prompt: String,
    val layerName: String = "",
    val mediaMode: AiMediaMode = AiMediaMode.BACKGROUND,
    val quality: AiImageQuality = AiImageQuality.FAST,
    val artStyle: AiArtStylePreset = AiArtStylePreset.ANIME_CEL,
    val motion: AiMotionPreset = AiMotionPreset.CUSTOM,
    val spriteFrames: Int = 4,
    val removeBg: Boolean = true,
)
