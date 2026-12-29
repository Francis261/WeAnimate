package com.example.ai

import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.DrawingTool
import com.example.data.model.FillMode
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.HarmonyMode
import com.example.data.model.LassoSelectionOp
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.SymmetryMode
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.engine.ColorHarmonyEngine
import com.example.engine.FxIsolationEngine
import com.example.engine.LassoEngine
import com.example.engine.SceneSequenceEngine
import com.example.engine.TextStudioEngine
import java.io.File
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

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

/**
 * Live editor context passed into [AiToolExecutor.executeBatch] so the AI can operate directly
 * on the human's real selection, clipboard, active brush settings, cutout directory, and eyedropper.
 */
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
    val availableSymbols: List<com.example.data.model.SymbolItem> = emptyList(),
)

internal class AiInteractiveMutableState(
    var project: ProjectData,
    val currentFrameIndex: Int,
    val activeLayerIndex: Int,
    var layerHint: Int?,
    var jumpToFrame: Int?,
    val editorContext: AiToolEditorContext,
    val badges: MutableList<AiToolExecutionBadge>,
    val newPalettes: MutableList<Pair<String, List<Long>>>,
) {
    var selectedIds: Set<String> = editorContext.selectedElementIds
    var selectionChanged: Boolean = false
    var lassoPolygon: List<NormalizedPoint>? = null
    var clipboard: List<StrokeElement> = editorContext.clipboardElements
    var clipboardChanged: Boolean = false
    var brushUpdate: AiBrushStateUpdate? = null
    var colorUpdate: AiColorStateUpdate? = null
    var playbackCommand: AiPlaybackCommand? = null
    var activeBrushStyle: BrushStyle = editorContext.activeBrushStyle
    var activeBrushColorArgb: Long = editorContext.activeBrushColorArgb
    var activeBrushSizeNorm: Float = editorContext.activeBrushSizeNorm
    var activeBrushOpacity: Float = editorContext.activeBrushOpacity
    var activeBrushTuning: BrushTuning = editorContext.activeBrushTuning
    var activeGradientStyle: GradientStyle = editorContext.activeGradientStyle
    var activeGradientEndColorArgb: Long = editorContext.activeGradientEndColorArgb
}

/**
 * Real interactive human-parity tool implementations:
 * brushes & tuning, custom color / eyedropper / harmony / recolor, fill & gradient,
 * full select modes, freehand lasso cutting, selection transform, copy/cut/paste/duplicate,
 * Text Studio (22 fonts, 13 styles, 16 effects, 17 kinetic animations), and playback control.
 */
internal object AiInteractiveToolOps {

    fun resolveBrushStyle(raw: String, fallback: BrushStyle = BrushStyle.PEN): BrushStyle {
        val clean = raw.trim()
        if (clean.isEmpty()) return fallback
        val upper = clean.uppercase().replace('-', '_').replace(' ', '_').replace("(", "").replace(")", "")
        runCatching { BrushStyle.valueOf(upper) }.getOrNull()?.let { return it }
        BrushStyle.entries.firstOrNull {
            it.label.equals(clean, ignoreCase = true) ||
                it.name.replace("_", "").equals(upper.replace("_", ""), ignoreCase = true)
        }?.let { return it }
        BrushStyle.entries.firstOrNull {
            it.label.contains(clean, ignoreCase = true) || it.name.contains(upper, ignoreCase = true)
        }?.let { return it }
        return fallback
    }

    fun handleTool(
        call: AiToolCall,
        state: AiInteractiveMutableState,
        resolveLayer: (ProjectData, String, Int) -> Int,
    ): Boolean = when (call.tool) {
        AiToolKind.SET_BRUSH -> {
            applySetBrush(call, state)
            true
        }
        AiToolKind.SET_COLOR -> {
            applySetColor(call, state, resolveLayer)
            true
        }
        AiToolKind.FLOOD_FILL -> {
            applyFloodFill(call, state, resolveLayer)
            true
        }
        AiToolKind.SELECT_ELEMENTS -> {
            applySelectElements(call, state, resolveLayer)
            true
        }
        AiToolKind.LASSO_CUTOUT -> {
            applyLassoCutout(call, state)
            true
        }
        AiToolKind.TRANSFORM_SELECTION -> {
            applyTransformSelection(call, state)
            true
        }
        AiToolKind.COPY_PASTE_ELEMENTS -> {
            applyCopyPaste(call, state, resolveLayer)
            true
        }
        AiToolKind.ADD_TEXT -> {
            applyAddText(call, state, resolveLayer)
            true
        }
        AiToolKind.PLAYBACK_CONTROL -> {
            applyPlaybackControl(call, state)
            true
        }
        else -> false
    }

    private fun applySetBrush(call: AiToolCall, state: AiInteractiveMutableState) {
        val nextTool = call.activeTool.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { DrawingTool.valueOf(raw.uppercase()) }.getOrNull()
        }
        val nextBrush = call.brushStyle.takeIf { it.isNotBlank() }?.let { resolveBrushStyle(it, state.activeBrushStyle) }
        val nextSize = call.strokeWidth?.coerceIn(0.002f, 0.08f)
        val nextOpacity = if (call.hasOpacity) call.opacity.coerceIn(0.05f, 1f) else null
        val nextColor = AiToolExecutor.parseNamedOrHexColor(call.colorHex)
        val nextStabilizer = call.brushStabilizer?.coerceIn(0f, 0.85f)
        val nextSymmetry = call.symmetryMode.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { SymmetryMode.valueOf(raw.uppercase()) }.getOrNull()
        }
        val nextFillMode = call.fillMode.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { FillMode.valueOf(raw.uppercase()) }.getOrNull()
        }
        val hasTuning = call.brushSpacing != null || call.brushJitter != null ||
            call.brushTaper != null || call.pressureResponse != null || call.brushFlow != null
        val nextTuning = if (hasTuning) {
            state.activeBrushTuning.copy(
                spacing = call.brushSpacing ?: state.activeBrushTuning.spacing,
                jitter = call.brushJitter ?: state.activeBrushTuning.jitter,
                taper = call.brushTaper ?: state.activeBrushTuning.taper,
                pressureResponse = call.pressureResponse ?: state.activeBrushTuning.pressureResponse,
                flow = call.brushFlow ?: state.activeBrushTuning.flow,
            ).clamped()
        } else null
        val nextGradStyle = call.gradientStyle.takeIf { it.isNotBlank() }?.let {
            runCatching { GradientStyle.valueOf(it.uppercase()) }.getOrNull()
        }
        val nextGradEnd = AiToolExecutor.parseNamedOrHexColor(call.secondaryHex)

        if (nextBrush != null) state.activeBrushStyle = nextBrush
        if (nextSize != null) state.activeBrushSizeNorm = nextSize
        if (nextOpacity != null) state.activeBrushOpacity = nextOpacity
        if (nextColor != null) state.activeBrushColorArgb = nextColor
        if (nextTuning != null) state.activeBrushTuning = nextTuning
        if (nextGradStyle != null) state.activeGradientStyle = nextGradStyle
        if (nextGradEnd != null) state.activeGradientEndColorArgb = nextGradEnd

        val prev = state.brushUpdate ?: AiBrushStateUpdate()
        state.brushUpdate = prev.copy(
            activeTool = nextTool ?: prev.activeTool,
            brushStyle = nextBrush ?: prev.brushStyle,
            brushSizeNorm = nextSize ?: prev.brushSizeNorm,
            brushOpacity = nextOpacity ?: prev.brushOpacity,
            brushColorArgb = nextColor ?: prev.brushColorArgb,
            brushStabilizer = nextStabilizer ?: prev.brushStabilizer,
            symmetryMode = nextSymmetry ?: prev.symmetryMode,
            fillMode = nextFillMode ?: prev.fillMode,
            brushTuning = nextTuning ?: prev.brushTuning,
            gradientStyle = nextGradStyle ?: prev.gradientStyle,
            gradientEndColorArgb = nextGradEnd ?: prev.gradientEndColorArgb,
        )

        val parts = buildList {
            nextTool?.let { add("Tool ${it.label}") }
            nextBrush?.let { add(it.label) }
            nextSize?.let { add("size ${(it * 1000).toInt()}‰") }
            nextOpacity?.let { add("${(it * 100).toInt()}% alpha") }
            nextSymmetry?.let { add(it.label) }
            nextTuning?.let {
                add("tuned (sp=${"%.2f".format(it.spacing)}, jit=${"%.2f".format(it.jitter)}, tap=${"%.2f".format(it.taper)}, pr=${"%.2f".format(it.pressureResponse)}, fl=${"%.2f".format(it.flow)})")
            }
        }.ifEmpty { listOf("Updated brush settings") }

        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = nextBrush?.let { "Brush: ${it.label}" } ?: "Brush & Tool Tuned",
                detail = parts.joinToString(" · "),
            )
        )
    }

    private fun applySetColor(
        call: AiToolCall,
        state: AiInteractiveMutableState,
        resolveLayer: (ProjectData, String, Int) -> Int,
    ) {
        var primaryColor: Long? = AiToolExecutor.parseNamedOrHexColor(call.colorHex)
        var sampledHex: String? = null
        // Eyedropper mode: sample directly from the live rendered canvas if coordinates are given!
        if (call.pickX != null && call.pickY != null) {
            val sampler = state.editorContext.eyedropperColorSampler
            val px = call.pickX.coerceIn(0f, 1f)
            val py = call.pickY.coerceIn(0f, 1f)
            val picked = sampler?.invoke(px, py)
            if (picked != null) {
                primaryColor = picked
                sampledHex = "#%06X".format(picked and 0xFFFFFFL)
            }
        }
        val secondaryColor = AiToolExecutor.parseNamedOrHexColor(call.secondaryHex)
        val gradStyle = call.gradientStyle.takeIf { it.isNotBlank() }?.let {
            runCatching { GradientStyle.valueOf(it.uppercase()) }.getOrNull()
        }

        if (primaryColor != null) state.activeBrushColorArgb = primaryColor
        if (secondaryColor != null) state.activeGradientEndColorArgb = secondaryColor
        if (gradStyle != null) state.activeGradientStyle = gradStyle

        val prev = state.colorUpdate ?: AiColorStateUpdate()
        state.colorUpdate = prev.copy(
            brushColorArgb = primaryColor ?: prev.brushColorArgb,
            gradientEndColorArgb = secondaryColor ?: prev.gradientEndColorArgb,
            gradientStyle = gradStyle ?: prev.gradientStyle,
            sampledColorHex = sampledHex ?: prev.sampledColorHex,
        )

        val notes = mutableListOf<String>()
        if (sampledHex != null) notes.add("Picked $sampledHex at (${"%.2f".format(call.pickX)}, ${"%.2f".format(call.pickY)})")
        else if (primaryColor != null) notes.add("Color #${"%06X".format(primaryColor and 0xFFFFFFL)}")
        if (secondaryColor != null) notes.add("End #${"%06X".format(secondaryColor and 0xFFFFFFL)}")
        if (gradStyle != null && gradStyle != GradientStyle.NONE) notes.add("${gradStyle.label} gradient")

        // Generate real ColorHarmonyEngine palette if requested
        if (call.harmonyMode.isNotBlank() && primaryColor != null) {
            val mode = runCatching { HarmonyMode.valueOf(call.harmonyMode.uppercase()) }.getOrNull()
            if (mode != null) {
                val colors = ColorHarmonyEngine.generateHarmony(primaryColor, mode)
                val pName = call.assetName.ifBlank { "${mode.label} Harmony" }
                state.newPalettes.add(pName to colors)
                notes.add("${mode.label} palette (${colors.size})")
            }
        }

        // Recolor matching strokes on layer or whole project if recolorFromHex is given
        val fromColor = AiToolExecutor.parseNamedOrHexColor(call.recolorFromHex)
        if (fromColor != null && primaryColor != null) {
            if (call.scope.equals("PROJECT", ignoreCase = true) || call.layerName.isBlank()) {
                val (updatedProj, count) = ColorHarmonyEngine.recolorProject(state.project, fromColor, primaryColor)
                state.project = updatedProj
                notes.add("Recolored $count item(s) across project")
            } else {
                val idx = resolveLayer(state.project, call.layerName, state.layerHint ?: state.activeLayerIndex)
                val layer = state.project.layers.getOrNull(idx)
                if (layer != null) {
                    val (updatedLayer, count) = ColorHarmonyEngine.recolorLayer(layer, fromColor, primaryColor)
                    val layers = state.project.layers.toMutableList()
                    layers[idx] = updatedLayer
                    state.project = state.project.copy(layers = layers)
                    notes.add("Recolored $count item(s) in \"${layer.name}\"")
                }
            }
        }

        val ok = primaryColor != null || secondaryColor != null || gradStyle != null
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = if (sampledHex != null) "Eyedropper: $sampledHex" else "Custom Color Set",
                detail = notes.joinToString(" · ").ifBlank { "No valid color provided" },
                succeeded = ok,
            )
        )
    }

    private fun applyFloodFill(
        call: AiToolCall,
        state: AiInteractiveMutableState,
        resolveLayer: (ProjectData, String, Int) -> Int,
    ) {
        val fillColor = AiToolExecutor.parseNamedOrHexColor(call.colorHex) ?: state.activeBrushColorArgb
        val endColor = AiToolExecutor.parseNamedOrHexColor(call.secondaryHex)
        val gradStyle = when {
            call.gradientStyle.isNotBlank() -> runCatching { GradientStyle.valueOf(call.gradientStyle.uppercase()) }.getOrDefault(GradientStyle.NONE)
            endColor != null -> GradientStyle.LINEAR
            else -> GradientStyle.NONE
        }
        val mode = if (call.fillMode.equals("BUCKET", ignoreCase = true)) "BUCKET" else "LAYER"
        val frameIdx = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        else state.currentFrameIndex.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        val targetLayerIdx = if (call.layerName.isNotBlank()) resolveLayer(state.project, call.layerName, state.layerHint ?: state.activeLayerIndex)
        else (state.layerHint ?: state.activeLayerIndex).coerceIn(0, (state.project.layers.size - 1).coerceAtLeast(0))

        val fillPts = if (mode == "BUCKET" && call.points.size >= 2) {
            listOf(
                NormalizedPoint(call.points.first().x.coerceIn(0f, 1f), call.points.first().y.coerceIn(0f, 1f)),
                NormalizedPoint(call.points.last().x.coerceIn(0f, 1f), call.points.last().y.coerceIn(0f, 1f)),
            )
        } else {
            listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f))
        }

        val makeFillElement = {
            StrokeElement(
                points = fillPts,
                colorArgb = fillColor,
                strokeWidthNorm = 0.004f,
                opacity = if (call.hasOpacity) call.opacity.coerceIn(0.05f, 1f) else 1f,
                shapeKind = ShapeKind.RECT,
                shapeFilled = true,
                fillColorArgb = fillColor,
                gradientStyle = if (endColor != null) gradStyle else GradientStyle.NONE,
                gradientEndColorArgb = endColor,
                label = call.assetName.ifBlank { "Fill" },
            )
        }

        val layers = state.project.layers.toMutableList()
        if (layers.isEmpty()) {
            layers.add(LayerData(name = call.layerName.ifBlank { "Fill Layer" }, frames = List(state.project.frameCount) { FrameData() }))
        }
        val safeIdx = targetLayerIdx.coerceIn(0, layers.lastIndex)
        val layer = layers[safeIdx]
        val frames = layer.frames.toMutableList()
        while (frames.size < state.project.frameCount) frames.add(FrameData())
        val indices = if (call.applyToAllFrames) frames.indices.toList() else listOf(frameIdx)
        indices.forEach { fi ->
            val cur = frames[fi]
            val el = makeFillElement()
            frames[fi] = if (call.insertAtBottom) cur.copy(elements = listOf(el) + cur.elements)
            else cur.copy(elements = cur.elements + el)
        }
        val nextLayer = layer.copy(frames = frames)
        layers[safeIdx] = nextLayer
        state.project = state.project.copy(layers = layers)
        state.layerHint = safeIdx
        val hex = "#%06X".format(fillColor and 0xFFFFFFL)
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = "Filled \"${nextLayer.name}\"",
                detail = "$hex${if (endColor != null) " → #%06X".format(endColor and 0xFFFFFFL) else ""} · ${if (call.applyToAllFrames) "all ${frames.size}F" else "F${frameIdx + 1}"}",
            )
        )
    }

    private fun applySelectElements(
        call: AiToolCall,
        state: AiInteractiveMutableState,
        resolveLayer: (ProjectData, String, Int) -> Int,
    ) {
        val frameIdx = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        else state.currentFrameIndex.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        val mode = call.selectMode.ifBlank { call.preset }.ifBlank { "ALL" }.uppercase()
        val op = runCatching { LassoSelectionOp.valueOf(call.lassoOp.uppercase()) }.getOrDefault(LassoSelectionOp.REPLACE)
        val allLayers = call.scope.equals("ALL_LAYERS", ignoreCase = true) || call.scope.equals("PROJECT", ignoreCase = true)
        val targetLayers = if (allLayers) {
            state.project.layers.indices.toList()
        } else {
            listOf(resolveLayer(state.project, call.layerName, state.layerHint ?: state.activeLayerIndex))
        }

        val matchingIds = mutableSetOf<String>()
        val allVisibleIds = mutableSetOf<String>()
        val matchColor = AiToolExecutor.parseNamedOrHexColor(call.colorHex)
        val matchBrush = call.brushStyle.takeIf { it.isNotBlank() }?.let { resolveBrushStyle(it) }
        val matchLabel = call.assetName.ifBlank { call.prompt }.trim()

        targetLayers.forEach { lIdx ->
            val layer = state.project.layers.getOrNull(lIdx) ?: return@forEach
            val frame = layer.frames.getOrNull(frameIdx) ?: return@forEach
            frame.elements.forEach { allVisibleIds.add(it.id) }
            when (mode) {
                "ALL" -> matchingIds.addAll(frame.elements.map { it.id })
                "CLEAR", "NONE", "DESELECT" -> Unit
                "BY_COLOR", "COLOR" -> if (matchColor != null) {
                    matchingIds.addAll(frame.elements.filter { ColorHarmonyEngine.colorsMatch(it.colorArgb, matchColor) }.map { it.id })
                }
                "BY_BRUSH", "BRUSH" -> if (matchBrush != null) {
                    matchingIds.addAll(frame.elements.filter { it.brushStyle == matchBrush }.map { it.id })
                }
                "BY_TEXT", "TEXT" -> {
                    matchingIds.addAll(frame.elements.filter { !it.textContent.isNullOrBlank() }.map { it.id })
                }
                "BY_LABEL", "LABEL" -> if (matchLabel.isNotBlank()) {
                    matchingIds.addAll(
                        frame.elements.filter { el ->
                            el.label?.contains(matchLabel, ignoreCase = true) == true ||
                                el.textContent?.contains(matchLabel, ignoreCase = true) == true
                        }.map { it.id }
                    )
                }
                "BY_TRACKER_TAG", "TAG" -> if (matchLabel.isNotBlank()) {
                    matchingIds.addAll(frame.elements.filter { it.trackerTagId == matchLabel }.map { it.id })
                }
                "POINT", "STROKE", "TAP" -> {
                    val px = call.pickX ?: call.points.firstOrNull()?.x ?: call.centerX
                    val py = call.pickY ?: call.points.firstOrNull()?.y ?: call.centerY
                    val hit = findNearestElement(frame, px, py)
                    if (hit != null) {
                        val grp = hit.groupId
                        if (grp != null) matchingIds.addAll(frame.elements.filter { it.groupId == grp }.map { it.id })
                        else matchingIds.add(hit.id)
                    }
                }
                "INVERT" -> matchingIds.addAll(frame.elements.map { it.id }.filterNot { it in state.selectedIds })
                else -> matchingIds.addAll(frame.elements.map { it.id })
            }
        }

        val combined = when {
            mode in setOf("CLEAR", "NONE", "DESELECT") -> emptySet()
            mode == "INVERT" -> allVisibleIds - state.selectedIds
            op == LassoSelectionOp.ADD -> state.selectedIds + matchingIds
            op == LassoSelectionOp.SUBTRACT -> state.selectedIds - matchingIds
            else -> matchingIds
        }
        state.selectedIds = combined
        state.selectionChanged = true
        state.lassoPolygon = emptyList()
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = "Select ($mode)",
                detail = "${combined.size} item(s) selected · ${op.label}",
            )
        )
    }

    private fun applyLassoCutout(call: AiToolCall, state: AiInteractiveMutableState) {
        val rawPts = call.points.map { NormalizedPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f), 1f) }
        if (rawPts.size < 3) {
            state.badges.add(
                AiToolExecutionBadge(
                    kind = call.tool,
                    title = "Lasso skipped",
                    detail = "Need at least 3 polygon points",
                    succeeded = false,
                )
            )
            return
        }
        val polygon = LassoEngine.smoothLassoPoints(rawPts, laplacianIterations = 1, chaikinPasses = 1, closed = true)
        val op = runCatching { LassoSelectionOp.valueOf(call.lassoOp.uppercase()) }.getOrDefault(LassoSelectionOp.REPLACE)
        val frameIdx = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        else state.currentFrameIndex.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        val targetLayerIdx = if (call.layerName.isNotBlank()) {
            state.project.layers.indexOfFirst { it.name.equals(call.layerName, ignoreCase = true) }
                .takeIf { it >= 0 }
        } else null

        val hitIds = mutableSetOf<String>()
        val updatedLayers = state.project.layers.toMutableList()
        var anySplit = false
        var touchedLayers = 0
        updatedLayers.forEachIndexed { idx, layer ->
            if (layer.isLocked || !layer.isVisible) return@forEachIndexed
            if (targetLayerIdx != null && idx != targetLayerIdx) return@forEachIndexed
            val frame = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
            val resolvedT = runCatching {
                SceneSequenceEngine.resolveHierarchyTransform(state.project.layers, idx, frameIdx)
            }.getOrNull()
            val result = FxIsolationEngine.splitAndCombineFrameSelection(
                frame = frame,
                polygon = polygon,
                existingSelectedIds = state.selectedIds,
                op = op,
                overrideTransform = resolvedT,
                rasterCutoutDir = state.editorContext.rasterCutoutDir,
            )
            if (result.didSplit) {
                anySplit = true
                val frames = layer.frames.toMutableList()
                while (frames.size <= frameIdx) frames.add(FrameData())
                frames[frameIdx] = frame.copy(elements = result.updatedElements)
                updatedLayers[idx] = layer.copy(frames = frames)
            }
            if (result.selectedIds.isNotEmpty()) {
                touchedLayers++
                hitIds.addAll(result.selectedIds)
            }
        }
        if (anySplit) {
            state.project = state.project.copy(layers = updatedLayers)
        }
        state.selectedIds = hitIds
        state.selectionChanged = true
        state.lassoPolygon = if (hitIds.isNotEmpty()) polygon else emptyList()
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = if (anySplit) "Lasso Cutout" else "Lasso Select",
                detail = "${hitIds.size} item(s) across $touchedLayers layer(s) · ${polygon.size} pts · ${op.label}",
            )
        )
    }

    private fun applyTransformSelection(call: AiToolCall, state: AiInteractiveMutableState) {
        val selIds = state.selectedIds
        if (selIds.isEmpty()) {
            state.badges.add(
                AiToolExecutionBadge(
                    kind = call.tool,
                    title = "Transform skipped",
                    detail = "Select or lasso elements first",
                    succeeded = false,
                )
            )
            return
        }
        val frameIdx = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        else state.currentFrameIndex.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        val op = call.transformOp.ifBlank { call.preset }.uppercase()
        val dx = call.offsetX
        val dy = call.offsetY
        val sx = if (call.flipX) -call.scaleX else call.scaleX
        val sy = if (call.flipY) -call.scaleY else call.scaleY
        val rotRad = Math.toRadians(call.rotationDeg.toDouble())
        val cosR = cos(rotRad).toFloat()
        val sinR = sin(rotRad).toFloat()
        val recolor = AiToolExecutor.parseNamedOrHexColor(call.colorHex)
        val groupId = if (op == "GROUP") "grp_${UUID.randomUUID().toString().take(8)}" else null

        // Compute centroid of selected elements so scaling/rotation happens naturally in place.
        var sumX = 0f
        var sumY = 0f
        var ptCount = 0
        state.project.layers.forEach { l ->
            l.frames.getOrNull(frameIdx)?.elements?.filter { it.id in selIds }?.forEach { el ->
                el.points.forEach { p -> sumX += p.x; sumY += p.y; ptCount++ }
            }
        }
        val cx = if (ptCount > 0) sumX / ptCount else 0.5f
        val cy = if (ptCount > 0) sumY / ptCount else 0.5f

        var affected = 0
        val updatedLayers = state.project.layers.map { layer ->
            val frame = layer.frames.getOrNull(frameIdx) ?: return@map layer
            if (frame.elements.none { it.id in selIds }) return@map layer
            val nextEls = when (op) {
                "DELETE", "REMOVE", "ERASE" -> {
                    val kept = frame.elements.filterNot { it.id in selIds }
                    affected += (frame.elements.size - kept.size)
                    kept
                }
                else -> frame.elements.map { el ->
                    if (el.id !in selIds) el else {
                        affected++
                        val movedPts = if (dx != 0f || dy != 0f || sx != 1f || sy != 1f || call.rotationDeg != 0f) {
                            el.points.map { p ->
                                val lx = (p.x - cx) * sx
                                val ly = (p.y - cy) * sy
                                val rx = lx * cosR - ly * sinR
                                val ry = lx * sinR + ly * cosR
                                NormalizedPoint(
                                    x = (cx + rx + dx).coerceIn(0f, 1f),
                                    y = (cy + ry + dy).coerceIn(0f, 1f),
                                    pressure = p.pressure,
                                )
                            }
                        } else el.points
                        el.copy(
                            points = movedPts,
                            colorArgb = recolor ?: el.colorArgb,
                            opacity = if (call.hasOpacity) call.opacity.coerceIn(0.05f, 1f) else el.opacity,
                            strokeWidthNorm = call.strokeWidth?.coerceIn(0.002f, 0.08f) ?: el.strokeWidthNorm,
                            isLocked = when (op) {
                                "LOCK" -> true
                                "UNLOCK" -> false
                                else -> el.isLocked
                            },
                            groupId = when (op) {
                                "GROUP" -> groupId
                                "UNGROUP" -> null
                                else -> el.groupId
                            },
                        )
                    }
                }
            }
            val nextFrames = layer.frames.toMutableList()
            nextFrames[frameIdx] = frame.copy(elements = nextEls)
            layer.copy(frames = nextFrames)
        }
        state.project = state.project.copy(layers = updatedLayers)
        if (op in setOf("DELETE", "REMOVE", "ERASE")) {
            state.selectedIds = emptySet()
            state.lassoPolygon = emptyList()
            state.selectionChanged = true
        }
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = "Transform${if (op.isNotBlank()) " ($op)" else ""}",
                detail = "Updated $affected selected item(s)",
            )
        )
    }

    private fun applyCopyPaste(
        call: AiToolCall,
        state: AiInteractiveMutableState,
        resolveLayer: (ProjectData, String, Int) -> Int,
    ) {
        val action = call.clipboardOp.ifBlank { call.preset }.ifBlank { "COPY" }.uppercase()
        val frameIdx = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        else state.currentFrameIndex.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        val targetLayerIdx = resolveLayer(state.project, call.layerName, state.layerHint ?: state.activeLayerIndex)

        fun gather(cut: Boolean): List<StrokeElement> {
            val wholeFrame = call.scope.equals("FRAME", ignoreCase = true) || state.selectedIds.isEmpty()
            val gathered = mutableListOf<StrokeElement>()
            val groupRemap = mutableMapOf<String, String>()
            val nextLayers = state.project.layers.toMutableList()
            nextLayers.forEachIndexed { idx, layer ->
                if (wholeFrame && idx != targetLayerIdx) return@forEachIndexed
                val frame = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
                val matches = if (wholeFrame) frame.elements else frame.elements.filter { it.id in state.selectedIds }
                if (matches.isEmpty()) return@forEachIndexed
                matches.forEach { el ->
                    val newGrp = el.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
                    gathered.add(el.copy(id = UUID.randomUUID().toString(), groupId = newGrp, isLocked = false))
                }
                if (cut) {
                    val matchIds = matches.map { it.id }.toSet()
                    val nextFrames = layer.frames.toMutableList()
                    nextFrames[frameIdx] = frame.copy(elements = frame.elements.filterNot { it.id in matchIds })
                    nextLayers[idx] = layer.copy(frames = nextFrames)
                }
            }
            if (cut && gathered.isNotEmpty()) {
                state.project = state.project.copy(layers = nextLayers)
                state.selectedIds = emptySet()
                state.lassoPolygon = emptyList()
                state.selectionChanged = true
            }
            return gathered
        }

        fun pasteList(source: List<StrokeElement>): List<StrokeElement> {
            if (source.isEmpty()) return emptyList()
            val groupRemap = mutableMapOf<String, String>()
            val dx = if (call.offsetX != 0f) call.offsetX else 0.03f
            val dy = if (call.offsetY != 0f) call.offsetY else 0.03f
            val sx = call.scaleX
            val sy = call.scaleY
            val rotRad = Math.toRadians(call.rotationDeg.toDouble())
            val cosR = cos(rotRad).toFloat()
            val sinR = sin(rotRad).toFloat()
            val cx = source.flatMap { it.points }.map { it.x }.average().toFloat().takeIf { !it.isNaN() } ?: 0.5f
            val cy = source.flatMap { it.points }.map { it.y }.average().toFloat().takeIf { !it.isNaN() } ?: 0.5f
            return source.map { el ->
                val newGrp = el.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
                el.copy(
                    id = UUID.randomUUID().toString(),
                    groupId = newGrp,
                    isLocked = false,
                    points = el.points.map { p ->
                        val lx = (p.x - cx) * sx
                        val ly = (p.y - cy) * sy
                        NormalizedPoint(
                            x = (cx + lx * cosR - ly * sinR + dx).coerceIn(0f, 1f),
                            y = (cy + lx * sinR + ly * cosR + dy).coerceIn(0f, 1f),
                            pressure = p.pressure,
                        )
                    },
                )
            }
        }

        when (action) {
            "COPY", "CUT" -> {
                val items = gather(cut = action == "CUT")
                if (items.isEmpty()) {
                    state.badges.add(AiToolExecutionBadge(kind = call.tool, title = "$action skipped", detail = "Nothing selected to $action", succeeded = false))
                } else {
                    state.clipboard = items
                    state.clipboardChanged = true
                    state.badges.add(AiToolExecutionBadge(kind = call.tool, title = if (action == "CUT") "Cut ${items.size}" else "Copied ${items.size}", detail = "Stored in editor clipboard"))
                }
            }
            "PASTE" -> {
                if (state.clipboard.isEmpty()) {
                    state.badges.add(AiToolExecutionBadge(kind = call.tool, title = "Paste skipped", detail = "Clipboard is empty — copy first", succeeded = false))
                    return
                }
                val dstLayerIdx = targetLayerIdx.coerceIn(0, (state.project.layers.size - 1).coerceAtLeast(0))
                val layers = state.project.layers.toMutableList()
                val targetLayer = layers[dstLayerIdx]
                val frames = targetLayer.frames.toMutableList()
                while (frames.size < state.project.frameCount) frames.add(FrameData())
                val destFrames = if (call.applyToAllFrames) frames.indices.toList() else listOf(frameIdx)
                var lastPastedIds = emptySet<String>()
                destFrames.forEach { fi ->
                    val pasted = pasteList(state.clipboard)
                    lastPastedIds = pasted.map { it.id }.toSet()
                    frames[fi] = frames[fi].copy(elements = frames[fi].elements + pasted)
                }
                layers[dstLayerIdx] = targetLayer.copy(frames = frames)
                state.project = state.project.copy(layers = layers)
                state.selectedIds = lastPastedIds
                state.selectionChanged = true
                state.jumpToFrame = frameIdx
                state.layerHint = dstLayerIdx
                state.badges.add(
                    AiToolExecutionBadge(
                        kind = call.tool,
                        title = "Pasted ${state.clipboard.size} item(s)",
                        detail = "Into \"${targetLayer.name}\" · ${if (call.applyToAllFrames) "all ${frames.size}F" else "F${frameIdx + 1}"}",
                    )
                )
            }
            "DUPLICATE" -> {
                val copied = gather(cut = false)
                if (copied.isEmpty()) {
                    state.badges.add(AiToolExecutionBadge(kind = call.tool, title = "Duplicate skipped", detail = "Nothing to duplicate", succeeded = false))
                    return
                }
                state.clipboard = copied
                state.clipboardChanged = true
                val pasted = pasteList(copied)
                val dstLayerIdx = targetLayerIdx.coerceIn(0, (state.project.layers.size - 1).coerceAtLeast(0))
                val layers = state.project.layers.toMutableList()
                val targetLayer = layers[dstLayerIdx]
                val frames = targetLayer.frames.toMutableList()
                while (frames.size < state.project.frameCount) frames.add(FrameData())
                frames[frameIdx] = frames[frameIdx].copy(elements = frames[frameIdx].elements + pasted)
                layers[dstLayerIdx] = targetLayer.copy(frames = frames)
                state.project = state.project.copy(layers = layers)
                state.selectedIds = pasted.map { it.id }.toSet()
                state.selectionChanged = true
                state.badges.add(AiToolExecutionBadge(kind = call.tool, title = "Duplicated ${pasted.size} item(s)", detail = "On \"${targetLayer.name}\" F${frameIdx + 1}"))
            }
        }
    }

    private fun applyAddText(
        call: AiToolCall,
        state: AiInteractiveMutableState,
        resolveLayer: (ProjectData, String, Int) -> Int,
    ) {
        val text = call.text.ifBlank { call.prompt }.trim()
        if (text.isEmpty()) {
            state.badges.add(AiToolExecutionBadge(kind = call.tool, title = "Text skipped", detail = "No text content provided", succeeded = false))
            return
        }
        val font = call.textFont.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { TextFontFamily.valueOf(raw.uppercase().replace(' ', '_')) }.getOrNull()
                ?: TextFontFamily.entries.firstOrNull { it.label.equals(raw, ignoreCase = true) }
        } ?: TextFontFamily.BANGERS
        val style = call.textStyle.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { TextStylePreset.valueOf(raw.uppercase().replace(' ', '_')) }.getOrNull()
        } ?: TextStylePreset.BOLD
        val effect = call.textEffect.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { TextEffectKind.valueOf(raw.uppercase().replace(' ', '_')) }.getOrNull()
        } ?: TextEffectKind.OUTLINE
        val anim = call.textAnimation.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { TextAnimationKind.valueOf(raw.uppercase().replace(' ', '_')) }.getOrNull()
        } ?: TextAnimationKind.NONE
        val primaryColor = AiToolExecutor.parseNamedOrHexColor(call.colorHex) ?: 0xFFFFFFFFL
        val fxColor = AiToolExecutor.parseNamedOrHexColor(call.secondaryHex)
        val posX = (call.pickX ?: call.points.firstOrNull()?.x ?: call.centerX).coerceIn(0.05f, 0.95f)
        val posY = (call.pickY ?: call.points.firstOrNull()?.y ?: call.centerY).coerceIn(0.05f, 0.95f)

        val baseEl = StrokeElement(
            points = listOf(NormalizedPoint(posX, posY, 1f)),
            colorArgb = primaryColor,
            opacity = if (call.hasOpacity) call.opacity.coerceIn(0.1f, 1f) else 1f,
            textContent = text.take(120),
            textSizeNorm = (call.textSize ?: 0.085f).coerceIn(0.03f, 0.25f),
            textFont = font,
            textStyle = style,
            textEffect = effect,
            textEffectColorArgb = fxColor,
            textAnimation = anim,
            textLetterSpacing = call.textLetterSpacing.coerceIn(-0.06f, 0.4f),
            textRotationDeg = call.rotationDeg.coerceIn(-180f, 180f),
            label = text.take(24),
        )

        val startF = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        else state.currentFrameIndex.coerceIn(0, (state.project.frameCount - 1).coerceAtLeast(0))
        val layers = state.project.layers.toMutableList()
        val lIdx = if (call.layerName.isNotBlank()) {
            val found = layers.indexOfFirst { it.name.equals(call.layerName, ignoreCase = true) }
            if (found >= 0) found else {
                layers.add(LayerData(name = call.layerName, frames = List(state.project.frameCount) { FrameData() }))
                layers.lastIndex
            }
        } else {
            resolveLayer(state.project, "", state.layerHint ?: state.activeLayerIndex)
        }
        val targetLayer = layers[lIdx]
        val frames = targetLayer.frames.toMutableList()
        while (frames.size < state.project.frameCount) frames.add(FrameData())

        val spanCount = when {
            call.applyToAllFrames -> frames.size - startF
            call.durationFrames > 0 -> call.durationFrames
            anim != TextAnimationKind.NONE -> (frames.size - startF).coerceAtLeast(1)
            else -> 1
        }.coerceIn(1, (frames.size - startF).coerceAtLeast(1))

        var firstId: String? = null
        for (i in 0 until spanCount) {
            val fIdx = startF + i
            val el = if (anim != TextAnimationKind.NONE && spanCount > 1) {
                TextStudioEngine.computeAnimatedTextFrameElement(baseEl, anim, i, spanCount)
            } else {
                baseEl.copy(id = UUID.randomUUID().toString())
            }
            if (i == 0) firstId = el.id
            frames[fIdx] = frames[fIdx].copy(elements = frames[fIdx].elements + el)
        }
        layers[lIdx] = targetLayer.copy(frames = frames)
        state.project = state.project.copy(layers = layers)
        state.layerHint = lIdx
        state.jumpToFrame = startF
        if (firstId != null) {
            state.selectedIds = setOf(firstId)
            state.selectionChanged = true
        }
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = "Text: \"${text.take(20)}\"",
                detail = "${font.label} · ${style.label} · ${effect.label}${if (anim != TextAnimationKind.NONE) " · ${anim.label} ($spanCount F)" else ""}",
            )
        )
    }

    private fun applyPlaybackControl(call: AiToolCall, state: AiInteractiveMutableState) {
        val action = call.playbackAction.ifBlank { call.preset }.ifBlank { "PLAY" }.uppercase()
        val maxF = (state.project.frameCount - 1).coerceAtLeast(0)
        val frameTarget = if (call.startFrame >= 0) call.startFrame.coerceIn(0, maxF) else null
        val fpsTarget = if (call.fps in 6..30) call.fps else null
        if (fpsTarget != null) {
            state.project = state.project.copy(fps = fpsTarget)
        }
        if (frameTarget != null) {
            state.jumpToFrame = frameTarget
        }
        state.playbackCommand = AiPlaybackCommand(
            action = action,
            frameIndex = frameTarget,
            fps = fpsTarget,
            enabled = call.visible,
        )
        state.badges.add(
            AiToolExecutionBadge(
                kind = call.tool,
                title = "Playback: $action",
                detail = buildList {
                    frameTarget?.let { add("F${it + 1}") }
                    fpsTarget?.let { add("${it}fps") }
                }.joinToString(" · ").ifBlank { "Updated playback" },
            )
        )
    }

    private fun findNearestElement(frame: FrameData, x: Float, y: Float): StrokeElement? {
        var best: StrokeElement? = null
        var bestDist = 0.08f
        for (el in frame.elements.reversed()) {
            val d = el.points.minOfOrNull { kotlin.math.hypot(it.x - x, it.y - y) } ?: continue
            if (d < bestDist) {
                bestDist = d
                best = el
            }
        }
        return best
    }
}
