package com.example.ai.artist

import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.DrawingTool
import com.example.data.model.FillMode
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.HarmonyMode
import com.example.data.model.LassoSelectionOp
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.SymmetryMode
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.engine.ColorHarmonyEngine
import com.example.engine.FloodFillEngine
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
 * Live editor context passed into [AiArtistNativeToolExecutor.executeBatch] so the unified
 * Native AI Artist operates directly on the human's real selection, clipboard, active brush
 * settings, cutout directory, symbols, and eyedropper.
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
    val availableSymbols: List<SymbolItem> = emptyList(),
)

/**
 * Interactive human-parity tool handlers for the unified Native AI Artist:
 * brushes & tuning, custom color / eyedropper / harmony / recolor, fill & gradient,
 * full select modes, freehand lasso cutting, selection transform, copy/cut/paste/duplicate,
 * Text Studio, and playback control.
 */
internal object AiArtistInteractiveToolOps {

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

    fun execute(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int): Boolean = when (call.tool) {
        ArtistNativeToolKind.SET_BRUSH -> {
            applySetBrush(ctx, call)
            true
        }
        ArtistNativeToolKind.SET_COLOR -> {
            applySetColor(ctx, call)
            true
        }
        ArtistNativeToolKind.FLOOD_FILL -> {
            applyFloodFill(ctx, call, fi)
            true
        }
        ArtistNativeToolKind.SELECT_ELEMENTS -> {
            applySelectElements(ctx, call, fi)
            true
        }
        ArtistNativeToolKind.LASSO_CUTOUT -> {
            applyLassoCutout(ctx, call, fi)
            true
        }
        ArtistNativeToolKind.TRANSFORM_SELECTION -> {
            applyTransformSelection(ctx, call, fi)
            true
        }
        ArtistNativeToolKind.COPY_PASTE_ELEMENTS -> {
            applyCopyPaste(ctx, call, fi)
            true
        }
        ArtistNativeToolKind.ADD_TEXT -> {
            applyAddText(ctx, call, fi)
            true
        }
        ArtistNativeToolKind.PLAYBACK_CONTROL -> {
            applyPlaybackControl(ctx, call)
            true
        }
        else -> false
    }

    private fun applySetBrush(ctx: ArtistExecContext, call: ArtistNativeToolCall) {
        val nextTool = call.activeTool.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { DrawingTool.valueOf(raw.uppercase()) }.getOrNull()
        }
        val nextBrush = call.brushStyle.takeIf { it.isNotBlank() }?.let { resolveBrushStyle(it, ctx.activeBrushStyle) }
        val nextSize = call.strokeWidth?.coerceIn(0.002f, 0.08f)
        val nextOpacity = if (call.opacity in 0.05f..1f) call.opacity else null
        val nextColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex)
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
            ctx.activeBrushTuning.copy(
                spacing = call.brushSpacing ?: ctx.activeBrushTuning.spacing,
                jitter = call.brushJitter ?: ctx.activeBrushTuning.jitter,
                taper = call.brushTaper ?: ctx.activeBrushTuning.taper,
                pressureResponse = call.pressureResponse ?: ctx.activeBrushTuning.pressureResponse,
                flow = call.brushFlow ?: ctx.activeBrushTuning.flow,
            ).clamped()
        } else null
        val nextGradStyle = call.gradientStyle.takeIf { it.isNotBlank() }?.let {
            runCatching { GradientStyle.valueOf(it.uppercase()) }.getOrNull()
        }
        val nextGradEnd = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.secondaryHex)

        if (nextBrush != null) ctx.activeBrushStyle = nextBrush
        if (nextSize != null) ctx.activeBrushSizeNorm = nextSize
        if (nextOpacity != null) ctx.activeBrushOpacity = nextOpacity
        if (nextColor != null) ctx.activeBrushColorArgb = nextColor
        if (nextTuning != null) ctx.activeBrushTuning = nextTuning
        if (nextGradStyle != null) ctx.activeGradientStyle = nextGradStyle
        if (nextGradEnd != null) ctx.activeGradientEndColorArgb = nextGradEnd

        val prev = ctx.brushUpdate ?: AiBrushStateUpdate()
        ctx.brushUpdate = prev.copy(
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
        ctx.applied.add("Brush: ${parts.joinToString(" · ")}")
    }

    private fun applySetColor(ctx: ArtistExecContext, call: ArtistNativeToolCall) {
        var primaryColor: Long? = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex)
        var sampledHex: String? = null
        if (call.pickX != null && call.pickY != null) {
            val picked = ctx.editorContext.eyedropperColorSampler?.invoke(
                call.pickX.coerceIn(0f, 1f),
                call.pickY.coerceIn(0f, 1f),
            )
            if (picked != null) {
                primaryColor = picked
                sampledHex = "#%06X".format(picked and 0xFFFFFFL)
            }
        }
        val secondaryColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.secondaryHex)
        val gradStyle = call.gradientStyle.takeIf { it.isNotBlank() }?.let {
            runCatching { GradientStyle.valueOf(it.uppercase()) }.getOrNull()
        }

        if (primaryColor != null) ctx.activeBrushColorArgb = primaryColor
        if (secondaryColor != null) ctx.activeGradientEndColorArgb = secondaryColor
        if (gradStyle != null) ctx.activeGradientStyle = gradStyle

        val prev = ctx.colorUpdate ?: AiColorStateUpdate()
        ctx.colorUpdate = prev.copy(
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

        if (call.harmonyMode.isNotBlank() && primaryColor != null) {
            val mode = runCatching { HarmonyMode.valueOf(call.harmonyMode.uppercase()) }.getOrNull()
            if (mode != null) {
                val colors = ColorHarmonyEngine.generateHarmony(primaryColor, mode)
                val pName = call.assetName.ifBlank { "${mode.label} Harmony" }
                ctx.newPalettes.add(pName to colors)
                notes.add("${mode.label} palette (${colors.size})")
            }
        }

        val fromColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.recolorFromHex)
        if (fromColor != null && primaryColor != null) {
            if (call.scope.equals("PROJECT", ignoreCase = true) || call.layerName.isBlank()) {
                val (updatedProj, count) = ColorHarmonyEngine.recolorProject(ctx.project, fromColor, primaryColor)
                ctx.project = updatedProj
                notes.add("Recolored $count item(s) across project")
            } else {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val layer = ctx.project.layers.getOrNull(idx)
                if (layer != null) {
                    val (updatedLayer, count) = ColorHarmonyEngine.recolorLayer(layer, fromColor, primaryColor)
                    ctx.replaceLayer(idx, updatedLayer)
                    notes.add("Recolored $count item(s) in \"${layer.name}\"")
                }
            }
        }

        if (primaryColor != null || secondaryColor != null || gradStyle != null) {
            ctx.applied.add(if (sampledHex != null) "Eyedropper: ${notes.joinToString(" · ")}" else notes.joinToString(" · "))
        } else {
            ctx.errors.add("No valid color provided for SET_COLOR")
        }
    }

    private fun applyFloodFill(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int) {
        val fillColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex) ?: ctx.activeBrushColorArgb
        val endColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.secondaryHex)
        val gradStyle = when {
            call.gradientStyle.isNotBlank() -> runCatching { GradientStyle.valueOf(call.gradientStyle.uppercase()) }.getOrDefault(GradientStyle.NONE)
            endColor != null -> GradientStyle.LINEAR
            else -> GradientStyle.NONE
        }
        val mode = if (call.fillMode.equals("BUCKET", ignoreCase = true)) "BUCKET" else "LAYER"
        val safeIdx = if (call.layerName.isNotBlank() || call.layerId.isNotBlank()) {
            ctx.findOrCreateLayer(call.layerName, call.layerRole, call.layerId, call.layerPurpose, call.characterId, call.taskId)
        } else {
            if (ctx.project.layers.isEmpty()) ctx.findOrCreateLayer("Fill Layer", role = call.layerRole, taskId = call.taskId) else ctx.activeLayerIdx
        }
        val layer = ctx.project.layers[safeIdx]
        val frames = layer.frames.toMutableList()
        while (frames.size < ctx.project.frameCount) frames.add(FrameData())
        val indices = if (call.applyToAllFrames) frames.indices.toList() else listOf(fi)
        val fillOpacity = if (call.opacity in 0.05f..1f) call.opacity else 1f
        val fillsDir = ctx.editorContext.rasterCutoutDir
        val useScanlineBucket = mode == "BUCKET" &&
            endColor == null &&
            gradStyle == GradientStyle.NONE &&
            call.points.isNotEmpty() &&
            fillsDir != null &&
            call.points.size == 1

        var rasterFillCount = 0
        if (useScanlineBucket) {
            val seed = call.points.first()
            val seedX = seed.x.coerceIn(0f, 1f)
            val seedY = seed.y.coerceIn(0f, 1f)
            indices.forEach { idx ->
                while (frames.size <= idx) frames.add(FrameData())
                val patchPath = runCatching {
                    FloodFillEngine.floodFillRegionToPng(
                        project = ctx.project,
                        layerIndex = safeIdx,
                        frameIndex = idx,
                        normX = seedX,
                        normY = seedY,
                        fillColorArgb = fillColor,
                        opacity = fillOpacity,
                        fillsDir = fillsDir!!,
                    )
                }.getOrNull()
                if (patchPath != null) {
                    val el = StrokeElement(
                        points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f)),
                        colorArgb = fillColor,
                        strokeWidthNorm = 0.004f,
                        opacity = fillOpacity,
                        fillBitmapPath = patchPath,
                        label = call.assetName.ifBlank { "Bucket Fill" },
                        creationSource = "ai_artist",
                    )
                    ctx.createdElementIds.add(el.id)
                    val cur = frames[idx]
                    frames[idx] = if (call.insertAtBottom) cur.copy(elements = listOf(el) + cur.elements)
                    else cur.copy(elements = cur.elements + el)
                    rasterFillCount++
                }
            }
        }

        if (rasterFillCount == 0) {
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
                    opacity = fillOpacity,
                    shapeKind = ShapeKind.RECT,
                    shapeFilled = true,
                    fillColorArgb = fillColor,
                    gradientStyle = if (endColor != null) gradStyle else GradientStyle.NONE,
                    gradientEndColorArgb = endColor,
                    label = call.assetName.ifBlank { "Fill" },
                    creationSource = "ai_artist",
                )
            }
            indices.forEach { idx ->
                while (frames.size <= idx) frames.add(FrameData())
                val cur = frames[idx]
                val el = makeFillElement()
                ctx.createdElementIds.add(el.id)
                frames[idx] = if (call.insertAtBottom) cur.copy(elements = listOf(el) + cur.elements)
                else cur.copy(elements = cur.elements + el)
            }
        }
        val updatedLayer = layer.copy(frames = frames)
        ctx.replaceLayer(safeIdx, updatedLayer)
        ctx.activeLayerIdx = safeIdx
        ctx.affectedLayerIds.add(updatedLayer.id)
        ctx.affectedFrameIndices.addAll(indices)
        ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedLayer, indices, ctx.project.frameCount, call.taskId)
        val hex = "#%06X".format(fillColor and 0xFFFFFFL)
        val fillKind = if (rasterFillCount > 0) "Bucket-filled" else "Filled"
        ctx.applied.add("$fillKind \"${layer.name}\" (id=${layer.id}) with $hex${if (endColor != null) " → #%06X".format(endColor and 0xFFFFFFL) else ""}")
    }

    private fun applySelectElements(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int) {
        val mode = call.selectMode.ifBlank { call.preset }.ifBlank { "ALL" }.uppercase()
        val op = runCatching { LassoSelectionOp.valueOf(call.lassoOp.uppercase()) }.getOrDefault(LassoSelectionOp.REPLACE)
        val allLayers = call.scope.equals("ALL_LAYERS", ignoreCase = true) || call.scope.equals("PROJECT", ignoreCase = true)
        val targetLayers = if (allLayers) {
            ctx.project.layers.indices.toList()
        } else {
            listOf(ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId))
        }
        val matchingIds = mutableSetOf<String>()
        val allVisibleIds = mutableSetOf<String>()
        val matchColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex)
        val matchBrush = call.brushStyle.takeIf { it.isNotBlank() }?.let { resolveBrushStyle(it) }
        val matchLabel = call.assetName.ifBlank { call.targetLabel.ifBlank { call.reason } }.trim()

        targetLayers.forEach { lIdx ->
            val layer = ctx.project.layers.getOrNull(lIdx) ?: return@forEach
            val frame = layer.frames.getOrNull(fi) ?: return@forEach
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
                    val px = call.pickX ?: call.points.firstOrNull()?.x ?: call.cameraCenterX
                    val py = call.pickY ?: call.points.firstOrNull()?.y ?: call.cameraCenterY
                    val hit = findNearestElement(frame, px, py)
                    if (hit != null) {
                        val grp = hit.groupId
                        if (grp != null) matchingIds.addAll(frame.elements.filter { it.groupId == grp }.map { it.id })
                        else matchingIds.add(hit.id)
                    }
                }
                "INVERT" -> matchingIds.addAll(frame.elements.map { it.id }.filterNot { it in ctx.selectedIds })
                else -> matchingIds.addAll(frame.elements.map { it.id })
            }
        }
        val combined = when {
            mode in setOf("CLEAR", "NONE", "DESELECT") -> emptySet()
            mode == "INVERT" -> allVisibleIds - ctx.selectedIds
            op == LassoSelectionOp.ADD -> ctx.selectedIds + matchingIds
            op == LassoSelectionOp.SUBTRACT -> ctx.selectedIds - matchingIds
            else -> matchingIds
        }
        ctx.selectedIds = combined
        ctx.selectionChanged = true
        ctx.lassoPolygon = emptyList()
        ctx.applied.add("Selected ${combined.size} item(s) ($mode)")
    }

    private fun applyLassoCutout(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int) {
        val rawPts = call.points.map { NormalizedPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f), 1f) }
        if (rawPts.size < 3) {
            ctx.errors.add("LASSO_CUTOUT requires at least 3 polygon points")
            return
        }
        val polygon = LassoEngine.smoothLassoPoints(rawPts, laplacianIterations = 1, chaikinPasses = 1, closed = true)
        val op = runCatching { LassoSelectionOp.valueOf(call.lassoOp.uppercase()) }.getOrDefault(LassoSelectionOp.REPLACE)
        val targetLayerIdx = if (call.layerId.isNotBlank() || call.layerName.isNotBlank()) {
            ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
        } else null
        val hitIds = mutableSetOf<String>()
        val updatedLayers = ctx.project.layers.toMutableList()
        var anySplit = false
        var touchedLayers = 0
        updatedLayers.forEachIndexed { idx, layer ->
            if (layer.isLocked || !layer.isVisible) return@forEachIndexed
            if (targetLayerIdx != null && idx != targetLayerIdx) return@forEachIndexed
            val frame = layer.frames.getOrNull(fi) ?: return@forEachIndexed
            val resolvedT = runCatching {
                SceneSequenceEngine.resolveHierarchyTransform(ctx.project.layers, idx, fi)
            }.getOrNull()
            val result = FxIsolationEngine.splitAndCombineFrameSelection(
                frame = frame,
                polygon = polygon,
                existingSelectedIds = ctx.selectedIds,
                op = op,
                overrideTransform = resolvedT,
                rasterCutoutDir = ctx.editorContext.rasterCutoutDir,
            )
            if (result.didSplit) {
                anySplit = true
                val frames = layer.frames.toMutableList()
                while (frames.size <= fi) frames.add(FrameData())
                frames[fi] = frame.copy(elements = result.updatedElements)
                updatedLayers[idx] = layer.copy(frames = frames)
            }
            if (result.selectedIds.isNotEmpty()) {
                touchedLayers++
                hitIds.addAll(result.selectedIds)
            }
        }
        if (anySplit) ctx.project = ctx.project.copy(layers = updatedLayers)
        ctx.selectedIds = hitIds
        ctx.selectionChanged = true
        ctx.lassoPolygon = if (hitIds.isNotEmpty()) polygon else emptyList()
        ctx.applied.add("${if (anySplit) "Lasso cutout" else "Lasso select"}: ${hitIds.size} item(s) across $touchedLayers layer(s)")
    }

    private fun applyTransformSelection(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int) {
        val selIds = ctx.selectedIds
        if (selIds.isEmpty()) {
            ctx.errors.add("TRANSFORM_SELECTION skipped — select or lasso elements first")
            return
        }
        val op = call.transformOp.ifBlank { call.preset }.uppercase()
        val dx = call.offsetX
        val dy = call.offsetY
        val sx = if (call.flipX) -call.scaleX else call.scaleX
        val sy = if (call.flipY) -call.scaleY else call.scaleY
        val rotRad = Math.toRadians(call.rotationDeg.toDouble())
        val cosR = cos(rotRad).toFloat()
        val sinR = sin(rotRad).toFloat()
        val recolor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex)
        val groupId = if (op == "GROUP") "grp_${UUID.randomUUID().toString().take(8)}" else null

        var sumX = 0f; var sumY = 0f; var ptCount = 0
        ctx.project.layers.forEach { l ->
            l.frames.getOrNull(fi)?.elements?.filter { it.id in selIds }?.forEach { el ->
                el.points.forEach { p -> sumX += p.x; sumY += p.y; ptCount++ }
            }
        }
        val cx = if (ptCount > 0) sumX / ptCount else 0.5f
        val cy = if (ptCount > 0) sumY / ptCount else 0.5f

        var affected = 0
        val updatedLayers = ctx.project.layers.map { layer ->
            val frame = layer.frames.getOrNull(fi) ?: return@map layer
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
                                NormalizedPoint(
                                    x = (cx + lx * cosR - ly * sinR + dx).coerceIn(0f, 1f),
                                    y = (cy + lx * sinR + ly * cosR + dy).coerceIn(0f, 1f),
                                    pressure = p.pressure,
                                )
                            }
                        } else el.points
                        el.copy(
                            points = movedPts,
                            colorArgb = recolor ?: el.colorArgb,
                            opacity = if (call.opacity in 0.05f..1f) call.opacity else el.opacity,
                            strokeWidthNorm = call.strokeWidth?.coerceIn(0.002f, 0.08f) ?: el.strokeWidthNorm,
                            isLocked = when (op) { "LOCK" -> true; "UNLOCK" -> false; else -> el.isLocked },
                            groupId = when (op) { "GROUP" -> groupId; "UNGROUP" -> null; else -> el.groupId },
                        )
                    }
                }
            }
            val nextFrames = layer.frames.toMutableList()
            nextFrames[fi] = frame.copy(elements = nextEls)
            layer.copy(frames = nextFrames)
        }
        ctx.project = ctx.project.copy(layers = updatedLayers)
        if (op in setOf("DELETE", "REMOVE", "ERASE")) {
            ctx.selectedIds = emptySet()
            ctx.lassoPolygon = emptyList()
            ctx.selectionChanged = true
        }
        ctx.applied.add("Transformed $affected selected item(s)${if (op.isNotBlank()) " ($op)" else ""}")
    }

    private fun applyCopyPaste(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int) {
        val action = call.clipboardOp.ifBlank { call.preset }.ifBlank { "COPY" }.uppercase()
        val targetLayerIdx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)

        fun gather(cut: Boolean): List<StrokeElement> {
            val wholeFrame = call.scope.equals("FRAME", ignoreCase = true) || ctx.selectedIds.isEmpty()
            val gathered = mutableListOf<StrokeElement>()
            val groupRemap = mutableMapOf<String, String>()
            val nextLayers = ctx.project.layers.toMutableList()
            nextLayers.forEachIndexed { idx, layer ->
                if (wholeFrame && idx != targetLayerIdx) return@forEachIndexed
                val frame = layer.frames.getOrNull(fi) ?: return@forEachIndexed
                val matches = if (wholeFrame) frame.elements else frame.elements.filter { it.id in ctx.selectedIds }
                if (matches.isEmpty()) return@forEachIndexed
                matches.forEach { el ->
                    val newGrp = el.groupId?.let { old -> groupRemap.getOrPut(old) { "grp_${UUID.randomUUID().toString().take(8)}" } }
                    gathered.add(el.copy(id = UUID.randomUUID().toString(), groupId = newGrp, isLocked = false))
                }
                if (cut) {
                    val matchIds = matches.map { it.id }.toSet()
                    val nextFrames = layer.frames.toMutableList()
                    nextFrames[fi] = frame.copy(elements = frame.elements.filterNot { it.id in matchIds })
                    nextLayers[idx] = layer.copy(frames = nextFrames)
                }
            }
            if (cut && gathered.isNotEmpty()) {
                ctx.project = ctx.project.copy(layers = nextLayers)
                ctx.selectedIds = emptySet()
                ctx.lassoPolygon = emptyList()
                ctx.selectionChanged = true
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
                if (items.isEmpty()) ctx.errors.add("Nothing selected to $action")
                else {
                    ctx.clipboard = items
                    ctx.clipboardChanged = true
                    ctx.applied.add("${if (action == "CUT") "Cut" else "Copied"} ${items.size} item(s)")
                }
            }
            "PASTE" -> {
                if (ctx.clipboard.isEmpty()) {
                    ctx.errors.add("Clipboard is empty — copy first")
                    return
                }
                val dstIdx = targetLayerIdx.coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                val targetLayer = ctx.project.layers[dstIdx]
                val frames = targetLayer.frames.toMutableList()
                while (frames.size < ctx.project.frameCount) frames.add(FrameData())
                val destFrames = if (call.applyToAllFrames) frames.indices.toList() else listOf(fi)
                var lastPastedIds = emptySet<String>()
                destFrames.forEach { idx ->
                    while (frames.size <= idx) frames.add(FrameData())
                    val pasted = pasteList(ctx.clipboard)
                    lastPastedIds = pasted.map { it.id }.toSet()
                    ctx.createdElementIds.addAll(lastPastedIds)
                    frames[idx] = frames[idx].copy(elements = frames[idx].elements + pasted)
                }
                val updatedDst = targetLayer.copy(frames = frames)
                ctx.replaceLayer(dstIdx, updatedDst)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedDst, destFrames, ctx.project.frameCount, call.taskId)
                ctx.selectedIds = lastPastedIds
                ctx.selectionChanged = true
                ctx.requestedJumpToFrame = fi
                ctx.activeLayerIdx = dstIdx
                ctx.applied.add("Pasted ${ctx.clipboard.size} item(s) onto \"${targetLayer.name}\" (id=${targetLayer.id})")
            }
            "DUPLICATE" -> {
                val copied = gather(cut = false)
                if (copied.isEmpty()) {
                    ctx.errors.add("Nothing to duplicate")
                    return
                }
                ctx.clipboard = copied
                ctx.clipboardChanged = true
                val pasted = pasteList(copied)
                val dstIdx = targetLayerIdx.coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                val targetLayer = ctx.project.layers[dstIdx]
                val frames = targetLayer.frames.toMutableList()
                while (frames.size <= fi) frames.add(FrameData())
                frames[fi] = frames[fi].copy(elements = frames[fi].elements + pasted)
                val updatedDst = targetLayer.copy(frames = frames)
                ctx.replaceLayer(dstIdx, updatedDst)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedDst, listOf(fi), ctx.project.frameCount, call.taskId)
                ctx.selectedIds = pasted.map { it.id }.toSet()
                ctx.createdElementIds.addAll(ctx.selectedIds)
                ctx.selectionChanged = true
                ctx.applied.add("Duplicated ${pasted.size} item(s) on \"${targetLayer.name}\" (id=${targetLayer.id})")
            }
        }
    }

    private fun applyAddText(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int) {
        val text = call.text.ifBlank { call.prompt }.trim()
        if (text.isEmpty()) {
            ctx.errors.add("ADD_TEXT skipped — no text content provided")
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
        val primaryColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex) ?: 0xFFFFFFFFL
        val fxColor = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.secondaryHex)
        val posX = (call.pickX ?: call.points.firstOrNull()?.x ?: call.cameraCenterX).coerceIn(0.05f, 0.95f)
        val posY = (call.pickY ?: call.points.firstOrNull()?.y ?: call.cameraCenterY).coerceIn(0.05f, 0.95f)

        val baseEl = StrokeElement(
            points = listOf(NormalizedPoint(posX, posY, 1f)),
            colorArgb = primaryColor,
            opacity = if (call.opacity in 0.1f..1f) call.opacity else 1f,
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
            creationSource = "ai_artist",
        )
        val lIdx = if (call.layerName.isNotBlank() || call.layerId.isNotBlank()) {
            ctx.findOrCreateLayer(call.layerName, call.layerRole, call.layerId, call.layerPurpose, call.characterId, call.taskId)
        } else ctx.activeLayerIdx
        val targetLayer = ctx.project.layers[lIdx]
        val frames = targetLayer.frames.toMutableList()
        while (frames.size < ctx.project.frameCount) frames.add(FrameData())
        val spanCount = when {
            call.applyToAllFrames -> frames.size - fi
            call.durationFrames > 0 -> call.durationFrames
            anim != TextAnimationKind.NONE -> (frames.size - fi).coerceAtLeast(1)
            else -> 1
        }.coerceIn(1, (frames.size - fi).coerceAtLeast(1))

        var firstId: String? = null
        val touchedFrames = mutableListOf<Int>()
        for (i in 0 until spanCount) {
            val fIdx = fi + i
            touchedFrames.add(fIdx)
            while (frames.size <= fIdx) frames.add(FrameData())
            val el = if (anim != TextAnimationKind.NONE && spanCount > 1) {
                TextStudioEngine.computeAnimatedTextFrameElement(baseEl, anim, i, spanCount)
            } else {
                baseEl.copy(id = UUID.randomUUID().toString())
            }
            if (i == 0) firstId = el.id
            ctx.createdElementIds.add(el.id)
            frames[fIdx] = frames[fIdx].copy(elements = frames[fIdx].elements + el)
        }
        val updatedLayer = targetLayer.copy(frames = frames)
        ctx.replaceLayer(lIdx, updatedLayer)
        ctx.activeLayerIdx = lIdx
        ctx.affectedLayerIds.add(updatedLayer.id)
        ctx.affectedFrameIndices.addAll(touchedFrames)
        ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedLayer, touchedFrames, ctx.project.frameCount, call.taskId)
        ctx.requestedJumpToFrame = fi
        ctx.elementsAdded += spanCount
        if (firstId != null) {
            ctx.selectedIds = setOf(firstId)
            ctx.selectionChanged = true
        }
        ctx.applied.add("Added text \"${text.take(20)}\" on \"${targetLayer.name}\" (id=${targetLayer.id}, ${font.label} · ${effect.label})")
    }

    private fun applyPlaybackControl(ctx: ArtistExecContext, call: ArtistNativeToolCall) {
        val action = call.playbackAction.ifBlank { call.preset }.ifBlank { "PLAY" }.uppercase()
        val maxF = (ctx.project.frameCount - 1).coerceAtLeast(0)
        val frameTarget = if (call.frameIndex >= 0) call.frameIndex.coerceIn(0, maxF) else null
        val fpsTarget = if (call.fps in 6..30) call.fps else null
        if (fpsTarget != null) ctx.project = ctx.project.copy(fps = fpsTarget)
        if (frameTarget != null) ctx.requestedJumpToFrame = frameTarget
        ctx.playbackCommand = AiPlaybackCommand(
            action = action,
            frameIndex = frameTarget,
            fps = fpsTarget,
            enabled = call.visible,
        )
        ctx.applied.add("Playback: $action${frameTarget?.let { " F${it + 1}" }.orEmpty()}${fpsTarget?.let { " ${it}fps" }.orEmpty()}")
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
