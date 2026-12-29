package com.example.ai

import com.example.data.model.ActionBurstPreset
import com.example.data.model.CameraKeyframe
import com.example.data.model.CelShadeMode
import com.example.data.model.CyclePreset
import com.example.data.model.EnhancePreset
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
import com.example.data.model.LetterboxPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.ParticlePreset
import com.example.data.model.ProjectData
import com.example.data.model.ReflectionMode
import com.example.data.model.SafeZoneMode
import com.example.data.model.SceneMarker
import com.example.data.model.SceneTransition
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.data.model.SquashStretchPreset
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.TransitionPreset
import com.example.engine.ActionBurstEngine
import com.example.engine.CelShadeEngine
import com.example.engine.CycleGuideEngine
import com.example.engine.LayerCleanupEngine
import com.example.engine.LoopCheckerEngine
import com.example.engine.ParticleFxEngine
import com.example.engine.SquashStretchEngine
import com.example.engine.StrokeCleanupEngine
import com.example.engine.TransitionEngine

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

data class AiToolBatchOutcome(
    val updatedProject: ProjectData,
    val badges: List<AiToolExecutionBadge>,
    val newSymbols: List<SymbolItem>,
    val newPalettes: List<Pair<String, List<Long>>>,
    val requestedExportFormat: String? = null,
    val requestedReviewVideo: AiVideoReviewRequest? = null,
    val imagePromptsToGenerate: List<String> = emptyList(),
    val mediaRequestsToGenerate: List<AiMediaRequest> = emptyList(),
    val shouldJumpToFrame: Int? = null,
    val activeLayerHint: Int? = null,
    val selectedElementIds: Set<String>? = null,
    val selectedLassoPolygon: List<NormalizedPoint>? = null,
    val copiedElements: List<StrokeElement>? = null,
    val brushUpdate: AiBrushStateUpdate? = null,
    val colorUpdate: AiColorStateUpdate? = null,
    val playbackCommand: AiPlaybackCommand? = null,
)

/**
 * Pure Kotlin executor that translates structured AI tool calls into concrete mutations on
 * [ProjectData], reusable [SymbolItem] assets, palette sets, studio FX layers, and live
 * interactive editor state (brushes, tuning, selection, lasso, clipboard, text, playback).
 */
object AiToolExecutor {

    fun executeBatch(
        initialProject: ProjectData,
        currentFrameIndex: Int,
        activeLayerIndex: Int,
        calls: List<AiToolCall>,
        editorContext: AiToolEditorContext = AiToolEditorContext(),
    ): AiToolBatchOutcome {
        var project = initialProject
        val badges = mutableListOf<AiToolExecutionBadge>()
        val newSymbols = mutableListOf<SymbolItem>()
        val newPalettes = mutableListOf<Pair<String, List<Long>>>()
        val imagePrompts = mutableListOf<String>()
        val mediaRequests = mutableListOf<AiMediaRequest>()
        var requestedExport: String? = null
        var requestedReview: AiVideoReviewRequest? = null
        var layerHint: Int? = null
        var jumpToFrame: Int? = null
        val interactiveState = AiInteractiveMutableState(
            project = project,
            currentFrameIndex = currentFrameIndex,
            activeLayerIndex = activeLayerIndex,
            layerHint = layerHint,
            jumpToFrame = jumpToFrame,
            editorContext = editorContext,
            badges = badges,
            newPalettes = newPalettes,
        )

        for (call in calls) {
            interactiveState.project = project
            interactiveState.layerHint = layerHint
            interactiveState.jumpToFrame = jumpToFrame
            if (AiInteractiveToolOps.handleTool(call, interactiveState, ::resolveLayerIndex)) {
                project = interactiveState.project
                layerHint = interactiveState.layerHint
                jumpToFrame = interactiveState.jumpToFrame
                continue
            }
            when (call.tool) {
                AiToolKind.DRAW_ARTWORK -> {
                    val elements = call.elements.mapNotNull(AiAnimationAgent::toStrokeElement)
                    if (elements.isEmpty()) {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Draw skipped", detail = "No vector elements returned", succeeded = false))
                    } else {
                        val layerName = call.layerName.ifBlank { "AI Art" }
                        val targetIdx = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                        val blend = parseBlendMode(call.blendMode)
                        val isStaticProp = AiAgentQualityPolicy.isStaticPropOrBackdropLayer(layerName)
                        val spanAll = call.applyToAllFrames || isStaticProp
                        val frames = List(project.frameCount) { fIdx ->
                            if (spanAll || fIdx == targetIdx) {
                                FrameData(elements = elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                            } else {
                                FrameData()
                            }
                        }
                        val newLayer = LayerData(
                            name = layerName,
                            frames = frames,
                            opacity = call.opacity.coerceIn(0.05f, 1f),
                            blendMode = blend,
                            clipToLayerBelow = call.clipToBelow,
                        )
                        val shouldInsertBehind = call.insertAtBottom || isStaticProp
                        val insertIdx = when {
                            isStaticProp -> AiAgentQualityPolicy.findInsertIndexForStaticLayer(project.layers, layerName)
                            call.insertAtBottom -> 0
                            else -> project.layers.size
                        }.coerceIn(0, project.layers.size)
                        val nextLayers = if (shouldInsertBehind) {
                            project.layers.toMutableList().apply { add(insertIdx, newLayer) }
                        } else {
                            project.layers + newLayer
                        }
                        project = project.copy(layers = nextLayers)
                        layerHint = insertIdx
                        val spanLabel = if (spanAll) "all ${project.frameCount}F" else "F${targetIdx + 1}"
                        val blendLabel = if (blend != LayerBlendMode.NORMAL) " · ${blend.label}" else ""
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Drew \"$layerName\"",
                                detail = "${elements.size} strokes on $spanLabel$blendLabel",
                            )
                        )
                    }
                }

                AiToolKind.CREATE_PRODUCTION -> {
                    val targetCount = if (call.frameCount in 4..24) call.frameCount else project.frameCount.coerceIn(8, 16)
                    val targetFps = if (call.fps in 6..30) call.fps else project.fps
                    val bgArgb = parseNamedOrHexColor(call.bgHex) ?: project.backgroundColorArgb

                    // Resize existing layers safely if project frameCount grew
                    val resizedExisting = project.layers.map { layer ->
                        val padded = layer.frames.toMutableList()
                        while (padded.size < targetCount) padded.add(FrameData())
                        layer.copy(frames = padded.take(targetCount))
                    }

                    val prodFrames = MutableList(targetCount) { FrameData() }
                    var totalEls = 0
                    val fallbackEls = call.elements.mapNotNull(AiAnimationAgent::toStrokeElement)

                    if (call.frames.isNotEmpty()) {
                        val sorted = call.frames.sortedBy { it.frameIndex }
                        val keyedIndices = sorted.map { it.frameIndex.coerceIn(0, targetCount - 1) }.distinct().sorted()
                        sorted.forEach { spec ->
                            val idx = spec.frameIndex.coerceIn(0, targetCount - 1)
                            val els = spec.elements.mapNotNull(AiAnimationAgent::toStrokeElement).ifEmpty { fallbackEls }
                            totalEls += els.size
                            prodFrames[idx] = FrameData(
                                elements = els,
                                tag = FrameTag.KEY,
                                transform = LayerTransform(
                                    offsetX = spec.offsetX,
                                    offsetY = spec.offsetY,
                                    scaleX = spec.scaleX,
                                    scaleY = spec.scaleY,
                                    rotationDeg = spec.rotationDeg,
                                ),
                            )
                        }
                        // Smoothly interpolate transforms AND matching vector vertices between consecutive key poses
                        // instead of duplicating static frames!
                        interpolateProductionFrames(prodFrames, keyedIndices)
                    } else if (fallbackEls.isNotEmpty()) {
                        totalEls = fallbackEls.size
                        for (i in 0 until targetCount) {
                            prodFrames[i] = FrameData(elements = fallbackEls.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                        }
                    }

                    val layerName = call.layerName.ifBlank { "AI Production" }
                    val prodLayer = LayerData(name = layerName, frames = prodFrames)
                    project = project.copy(
                        frameCount = targetCount,
                        fps = targetFps,
                        backgroundColorArgb = bgArgb,
                        layers = resizedExisting + prodLayer,
                    )
                    layerHint = project.layers.lastIndex
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Built \"$layerName\"",
                            detail = "$targetCount frames @ $targetFps FPS ($totalEls keyed shapes)",
                        )
                    )
                }

                AiToolKind.CREATE_SYMBOL_ASSET -> {
                    val explicitEls = call.elements.mapNotNull(AiAnimationAgent::toStrokeElement)
                    val capturedPair: Pair<String, List<StrokeElement>> = if (explicitEls.isNotEmpty()) {
                        "AI spec" to explicitEls
                    } else {
                        val selIds = interactiveState.selectedIds
                        val frameIdx = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                        val fromSelection = if (selIds.isNotEmpty()) {
                            project.layers.flatMap { l ->
                                l.frames.getOrNull(frameIdx)?.elements?.filter { it.id in selIds }.orEmpty()
                            }
                        } else emptyList()
                        if (fromSelection.isNotEmpty()) {
                            "selection" to fromSelection.map { it.copy(id = java.util.UUID.randomUUID().toString()) }
                        } else {
                            val srcIdx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                            val srcLayer = project.layers.getOrNull(srcIdx)
                            val srcFrame = srcLayer?.frames?.getOrNull(frameIdx)?.takeIf { it.elements.isNotEmpty() }
                                ?: srcLayer?.frames?.firstOrNull { it.elements.isNotEmpty() }
                            val els = srcFrame?.elements?.filter { !it.isHidden && !it.isEraser }.orEmpty()
                                .map { it.copy(id = java.util.UUID.randomUUID().toString()) }
                            "layer \"${srcLayer?.name.orEmpty()}\"" to els
                        }
                    }
                    val (sourceLabel, elements) = capturedPair
                    if (elements.isEmpty()) {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Asset skipped", detail = "No elements found to save (draw, select, or name a layer)", succeeded = false))
                    } else {
                        val name = call.assetName.ifBlank { call.layerName.ifBlank { "Saved Asset" } }.take(24)
                        newSymbols.add(SymbolItem(name = name, elements = elements))
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Saved Asset \"$name\"",
                                detail = "${elements.size} shapes captured from $sourceLabel into Asset Library",
                            )
                        )
                    }
                }

                AiToolKind.GENERATE_IMAGE_ASSET -> {
                    val imgPrompt = call.prompt.ifBlank { call.layerName }
                    if (imgPrompt.isNotBlank()) {
                        val mode = runCatching { AiMediaMode.valueOf(call.mediaMode) }
                            .getOrDefault(AiMediaMode.BACKGROUND)
                        val quality = runCatching { AiImageQuality.valueOf(call.quality) }
                            .getOrDefault(if (mode == AiMediaMode.SPRITE_CLIP) AiImageQuality.STUDIO_PRO else AiImageQuality.FAST)
                        val style = runCatching { AiArtStylePreset.valueOf(call.artStyle) }
                            .getOrDefault(AiArtStylePreset.ANIME_CEL)
                        val motion = runCatching { AiMotionPreset.valueOf(call.motion) }
                            .getOrDefault(AiMotionPreset.CUSTOM)
                        imagePrompts.add(imgPrompt)
                        mediaRequests.add(
                            AiMediaRequest(
                                prompt = imgPrompt,
                                layerName = call.layerName.ifBlank { call.assetName }.take(24),
                                mediaMode = mode,
                                quality = quality,
                                artStyle = style,
                                motion = motion,
                                spriteFrames = if (call.spriteFrames in listOf(4, 6, 8)) call.spriteFrames else 4,
                                removeBg = call.removeBg,
                            )
                        )
                    } else {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "AI Image skipped", detail = "Empty prompt", succeeded = false))
                    }
                }

                AiToolKind.SET_PALETTE -> {
                    val colors = call.hexColors.mapNotNull(AiAnimationAgent::parseHexColor).take(5)
                    if (colors.isNotEmpty()) {
                        val name = call.assetName.ifBlank { "AI Palette" }.take(24)
                        newPalettes.add(name to colors)
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Applied \"$name\"",
                                detail = "${colors.size} swatches saved & activated",
                            )
                        )
                    }
                }

                AiToolKind.ADD_PARTICLES -> {
                    val preset = mapParticlePreset(call.preset)
                    val pColor = AiAnimationAgent.parseHexColor(call.colorHex) ?: preset.defaultColorArgb
                    val sColor = AiAnimationAgent.parseHexColor(call.secondaryHex) ?: preset.defaultSecondaryArgb
                    val density = (14 + (call.intensity * 26).toInt()).coerceIn(10, 44)
                    val frames = ParticleFxEngine.generateParticleFrames(
                        preset = preset,
                        frameCount = project.frameCount,
                        density = density,
                        primaryColorArgb = pColor,
                        secondaryColorArgb = sColor,
                    )
                    project = project.copy(layers = project.layers + LayerData(name = "FX ${preset.label}", frames = frames))
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added ${preset.label} FX", detail = "$density particles across ${project.frameCount} frames"))
                }

                AiToolKind.ADD_ACTION_BURST -> {
                    val preset = runCatching { ActionBurstPreset.valueOf(call.preset) }.getOrDefault(ActionBurstPreset.RADIAL_SPEED)
                    val primary = AiAnimationAgent.parseHexColor(call.colorHex) ?: 0xFF16161DL
                    val accent = AiAnimationAgent.parseHexColor(call.secondaryHex) ?: 0xFFFFFFFFL
                    val start = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)) else currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                    val dur = (if (call.durationFrames > 0) call.durationFrames else 3).coerceIn(1, 8)
                    val burst = ActionBurstEngine.generateBurstFrames(
                        preset = preset,
                        frameCount = dur,
                        intensity = call.intensity,
                        colorArgb = primary,
                        accentColorArgb = accent,
                    )
                    val fullFrames = MutableList(project.frameCount) { FrameData() }
                    burst.forEachIndexed { idx, bf ->
                        val target = start + idx
                        if (target < fullFrames.size) fullFrames[target] = bf
                    }
                    project = project.copy(layers = project.layers + LayerData(name = "FX ${preset.label}", frames = fullFrames))
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added ${preset.label}", detail = "$dur frames starting F${start + 1}"))
                }

                AiToolKind.ADD_CYCLE_GUIDE -> {
                    val preset = runCatching { CyclePreset.valueOf(call.preset) }.getOrDefault(CyclePreset.WALK)
                    val color = AiAnimationAgent.parseHexColor(call.colorHex) ?: 0xFF00D4FFL
                    val frames = CycleGuideEngine.generateCycleFrames(preset = preset, frameCount = project.frameCount, colorArgb = color)
                    val guideLayer = LayerData(name = "Guide: ${preset.label}", frames = frames, opacity = 0.65f)
                    project = project.copy(layers = listOf(guideLayer) + project.layers)
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added ${preset.label} Guide", detail = "Inserted mannequin guide underneath"))
                }

                AiToolKind.APPLY_SQUASH_STRETCH -> {
                    val preset = runCatching { SquashStretchPreset.valueOf(call.preset) }.getOrDefault(SquashStretchPreset.BOUNCE_SQUASH)
                    val layerIdx = (layerHint ?: activeLayerIndex).coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
                    val layer = project.layers.getOrNull(layerIdx)
                    if (layer != null) {
                        val start = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)) else 0
                        val end = if (call.durationFrames > 0) (start + call.durationFrames - 1).coerceIn(start, (project.frameCount - 1).coerceAtLeast(0)) else (project.frameCount - 1).coerceAtLeast(0)
                        val updated = project.layers.toMutableList()
                        updated[layerIdx] = layer.copy(
                            frames = SquashStretchEngine.applyPresetToFrames(layer.frames, start, end, preset, call.intensity)
                        )
                        project = project.copy(layers = updated)
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Applied ${preset.label}", detail = "On \"${layer.name}\" F${start + 1}–F${end + 1}"))
                    }
                }

                AiToolKind.ADD_CEL_SHADE -> {
                    val mode = runCatching { CelShadeMode.valueOf(call.preset) }.getOrDefault(CelShadeMode.DUAL_TONE)
                    val layerIdx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                    val src = project.layers.getOrNull(layerIdx)
                    val hasDrawableStrokes = src?.frames?.any { f ->
                        f.elements.any { !it.isEraser && !it.isHidden && it.textContent == null && it.fillColorArgb == null }
                    } == true
                    if (src != null && hasDrawableStrokes && !AiAgentQualityPolicy.isBackdropLayerName(src.name)) {
                        val shadow = AiAnimationAgent.parseHexColor(call.colorHex) ?: 0xFF282048L
                        val rim = AiAnimationAgent.parseHexColor(call.secondaryHex) ?: 0xFFFFF5B8L
                        val cel = CelShadeEngine.generateCelPassLayer(src, mode, shadowColorArgb = shadow, rimColorArgb = rim, passOpacity = call.intensity.coerceIn(0.25f, 0.85f))
                        val updated = project.layers.toMutableList()
                        updated.add((layerIdx + 1).coerceAtMost(updated.size), cel)
                        project = project.copy(layers = updated)
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added ${mode.label}", detail = "Clipped over \"${src.name}\""))
                    } else {
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Cel Shade skipped",
                                detail = if (src == null) "Layer not found" else "Skipped on empty/backdrop layer \"${src.name}\"",
                                succeeded = false,
                            )
                        )
                    }
                }

                AiToolKind.ADD_TRANSITION -> {
                    val preset = runCatching { TransitionPreset.valueOf(call.preset) }.getOrDefault(TransitionPreset.FADE_IN)
                    val start = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)) else 0
                    val dur = (if (call.durationFrames > 0) call.durationFrames else 5).coerceIn(2, 20)
                    if (preset == TransitionPreset.IMPACT_SHAKE) {
                        val nextCam = TransitionEngine.generateImpactShakeKeyframes(project.cameraKeyframes, project.frameCount, start, dur, call.intensity)
                        project = project.copy(cameraKeyframes = nextCam)
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added Camera Shake", detail = "Hit shake F${start + 1}–F${(start + dur).coerceAtMost(project.frameCount)}"))
                    } else {
                        val color = AiAnimationAgent.parseHexColor(call.colorHex) ?: 0xFF0A0A10L
                        val fx = TransitionEngine.generateTransitionLayer(preset, project.frameCount, start, dur, color)
                        project = project.copy(layers = project.layers + fx)
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added ${preset.label}", detail = "$dur frames starting F${start + 1}"))
                    }
                }

                AiToolKind.SET_STORYBOARD_MARKERS -> {
                    val markerColors = listOf(0xFFFF1F71L, 0xFF00D4FFL, 0xFFFFD166L, 0xFF4ADE80L)
                    val incoming = call.markers.mapIndexed { idx, m ->
                        SceneMarker(
                            frameIndex = (m.frameNumber - 1).coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                            name = m.label,
                            colorArgb = markerColors[idx % markerColors.size],
                        )
                    }
                    if (incoming.isNotEmpty()) {
                        val replaced = incoming.map { it.frameIndex }.toSet()
                        project = project.copy(
                            sceneMarkers = (project.sceneMarkers.filterNot { it.frameIndex in replaced } + incoming).sortedBy { it.frameIndex }
                        )
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Set Scene Markers", detail = "${incoming.size} timed beats placed on timeline"))
                    }
                }

                AiToolKind.SET_DIRECTOR_STYLE -> {
                    val notes = mutableListOf<String>()
                    parseNamedOrHexColor(call.bgHex)?.let {
                        project = project.copy(backgroundColorArgb = it)
                        notes.add("BG #${"%06X".format(it and 0xFFFFFFL)}")
                    }
                    if (call.fps in 6..30) {
                        project = project.copy(fps = call.fps)
                        notes.add("${call.fps} FPS")
                    }
                    if (call.overlayMode.isNotBlank()) {
                        runCatching { ScreenOverlayMode.valueOf(call.overlayMode) }.getOrNull()?.let {
                            project = project.copy(screenOverlay = ScreenOverlayConfig(mode = it, intensity = call.intensity.coerceIn(0.15f, 0.9f)))
                            notes.add(it.label)
                        }
                    }
                    if (call.letterbox.isNotBlank()) {
                        runCatching { LetterboxPreset.valueOf(call.letterbox) }.getOrNull()?.let {
                            project = project.copy(letterboxPreset = it)
                            notes.add(it.label)
                        }
                    }
                    if (call.safeZone.isNotBlank()) {
                        runCatching { SafeZoneMode.valueOf(call.safeZone) }.getOrNull()?.let {
                            project = project.copy(safeZoneMode = it)
                            notes.add(it.label)
                        }
                    }
                    if (notes.isNotEmpty()) {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Updated Studio Style", detail = notes.joinToString(" · ")))
                    }
                }

                AiToolKind.BRIDGE_LOOP -> {
                    val bridges = (if (call.durationFrames > 0) call.durationFrames else 2).coerceIn(1, 4)
                    val scoreBefore = LoopCheckerEngine.evaluateLoopSeam(project).scorePercent
                    project = LoopCheckerEngine.bridgeLoop(project, bridges)
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Bridged Loop Seam", detail = "Added $bridges transition frames (seam was $scoreBefore%)"))
                }

                AiToolKind.CLEANUP_LAYER -> {
                    when (call.preset) {
                        "MERGE_DOWN" -> {
                            project = LayerCleanupEngine.mergeLayerDown(project, activeLayerIndex)
                            badges.add(AiToolExecutionBadge(kind = call.tool, title = "Merged Layer Down", detail = "Combined into layer below"))
                        }
                        "FLATTEN" -> {
                            project = LayerCleanupEngine.flattenVisibleLayers(project)
                            badges.add(AiToolExecutionBadge(kind = call.tool, title = "Flattened Visible Layers", detail = "Unified onto single layer"))
                        }
                        "TRIM_TAIL" -> {
                            val (next, removed) = LayerCleanupEngine.trimBlankTailFrames(project)
                            project = next
                            badges.add(AiToolExecutionBadge(kind = call.tool, title = "Trimmed Blank Tail", detail = "Removed $removed empty tail frame(s)"))
                        }
                        else -> {
                            val idx = activeLayerIndex.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
                            val layer = project.layers.getOrNull(idx)
                            if (layer != null) {
                                val (cleaned, count) = StrokeCleanupEngine.cleanupLayer(layer, null, smoothPasses = 2, simplifyTolerance = 0.008f)
                                val updated = project.layers.toMutableList()
                                updated[idx] = cleaned
                                project = project.copy(layers = updated)
                                badges.add(AiToolExecutionBadge(kind = call.tool, title = "Smoothed Strokes", detail = "Removed $count redundant points"))
                            }
                        }
                    }
                }

                AiToolKind.EXPORT_VIDEO -> {
                    requestedExport = call.preset.ifBlank { "MP4" }
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Started $requestedExport Export", detail = "Rendering production file"))
                }

                AiToolKind.REVIEW_VIDEO -> {
                    val scopeEnum = when (call.scope.uppercase().ifBlank { call.preset.uppercase() }) {
                        "RANGE", "FRAMES", "FRAME_RANGE" -> AiVideoReviewScope.RANGE
                        "SCENE", "CURRENT_SCENE" -> AiVideoReviewScope.SCENE
                        else -> AiVideoReviewScope.ALL
                    }
                    requestedReview = AiVideoReviewRequest(
                        scope = scopeEnum,
                        startFrame = if (call.startFrame >= 0) call.startFrame else 0,
                        durationFrames = call.durationFrames.coerceAtLeast(0),
                        sceneIndex = call.sceneIndex,
                        fpsOverride = call.fps.coerceAtLeast(0),
                    )
                    val scopeDetail = when (scopeEnum) {
                        AiVideoReviewScope.RANGE -> "Frames ${(if (call.startFrame >= 0) call.startFrame else 0) + 1}..+${if (call.durationFrames > 0) call.durationFrames else project.frameCount}"
                        AiVideoReviewScope.SCENE -> if (call.sceneIndex >= 0) "Scene ${call.sceneIndex + 1}" else "Active Scene"
                        AiVideoReviewScope.ALL -> "All Scenes"
                    }
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Exported Test Review", detail = scopeDetail))
                }

                AiToolKind.CRITIQUE_FRAME -> {
                    badges.add(AiToolExecutionBadge(kind = call.tool, title = "Analyzed Frame", detail = "Visual critique complete"))
                }

                AiToolKind.ADD_SCENE -> {
                    val sceneName = call.assetName.ifBlank { call.layerName.ifBlank { "Scene ${project.totalSceneCount + 1}" } }.take(28)
                    val targetCount = if (call.frameCount in 4..24) call.frameCount else project.frameCount.coerceIn(6, 16)
                    val targetFps = if (call.fps in 6..30) call.fps else project.fps
                    val bgArgb = AiAnimationAgent.parseHexColor(call.bgHex) ?: project.backgroundColorArgb
                    val transition = runCatching { SceneTransition.valueOf(call.transition) }.getOrNull()
                    if (transition != null) {
                        val trFrames = (if (call.durationFrames > 0) call.durationFrames else 4).coerceIn(2, 12)
                        project = project.updateSceneTransition(project.activeSceneIndex, transition, trFrames)
                    }
                    project = project.addScene(
                        name = sceneName,
                        newFrameCount = targetCount,
                        newFps = targetFps,
                        newBackgroundColorArgb = bgArgb,
                        copyBackgroundLayers = call.copyBg,
                    )
                    layerHint = project.layers.lastIndex.coerceAtLeast(0)
                    jumpToFrame = 0
                    val trNote = if (transition != null) " (${transition.label} in)" else ""
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Added \"$sceneName\"",
                            detail = "Scene ${project.activeSceneIndex + 1} · $targetCount frames$trNote",
                        )
                    )
                }

                AiToolKind.SWITCH_SCENE -> {
                    val idx = if (call.sceneIndex >= 0) call.sceneIndex else (project.totalSceneCount - 1).coerceAtLeast(0)
                    val clamped = idx.coerceIn(0, (project.totalSceneCount - 1).coerceAtLeast(0))
                    project = project.switchToScene(clamped)
                    layerHint = project.layers.lastIndex.coerceAtLeast(0)
                    jumpToFrame = 0
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Switched to Scene ${clamped + 1}",
                            detail = project.activeSceneName,
                        )
                    )
                }

                AiToolKind.ADD_KEYFRAME -> {
                    val layerIdx = (layerHint ?: activeLayerIndex).coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
                    val targetFrame = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)) else currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                    val easing = runCatching { KeyframeEasing.valueOf(call.easing) }.getOrDefault(KeyframeEasing.SMOOTH)
                    val layer = project.layers.getOrNull(layerIdx)
                    if (layer != null && targetFrame < layer.frames.size) {
                        val updatedFrames = layer.frames.toMutableList()
                        val cur = updatedFrames[targetFrame]
                        updatedFrames[targetFrame] = cur.copy(
                            tag = FrameTag.KEY,
                            label = call.assetName.ifBlank { cur.label }.take(18),
                            keyframeEasing = easing,
                            transform = LayerTransform(
                                offsetX = call.offsetX,
                                offsetY = call.offsetY,
                                scale = cur.transform.scale,
                                scaleX = call.scaleX,
                                scaleY = call.scaleY,
                                rotationDeg = call.rotationDeg,
                            ),
                        )
                        val updatedLayers = project.layers.toMutableList()
                        updatedLayers[layerIdx] = layer.copy(frames = updatedFrames)
                        project = project.copy(layers = updatedLayers)
                        jumpToFrame = targetFrame
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Added Keyframe F${targetFrame + 1}",
                                detail = "\"${layer.name}\" · ${easing.label} easing",
                            )
                        )
                    }
                }

                AiToolKind.ADD_CAMERA_KEYFRAME -> {
                    val targetFrame = if (call.startFrame >= 0) {
                        call.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                    } else {
                        currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                    }
                    val kf = CameraKeyframe(
                        frameIndex = targetFrame,
                        centerX = call.centerX.coerceIn(0.05f, 0.95f),
                        centerY = call.centerY.coerceIn(0.05f, 0.95f),
                        zoom = call.zoom.coerceIn(1.0f, 3.0f),
                        rotationDeg = call.rotationDeg.coerceIn(-45f, 45f),
                    )
                    val nextCams = (project.cameraKeyframes.filterNot { it.frameIndex == targetFrame } + kf)
                        .sortedBy { it.frameIndex }
                    project = project.copy(cameraKeyframes = nextCams)
                    jumpToFrame = targetFrame
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Camera F${targetFrame + 1}",
                            detail = "${"%.2f".format(kf.zoom)}x zoom · center (${"%.2f".format(kf.centerX)}, ${"%.2f".format(kf.centerY)})",
                        )
                    )
                }

                AiToolKind.COPY_FRAME_TO_ALL -> {
                    val layerIdx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                    val layer = project.layers.getOrNull(layerIdx)
                    if (layer != null) {
                        val srcIdx = if (call.startFrame >= 0) {
                            call.startFrame.coerceIn(0, (layer.frames.size - 1).coerceAtLeast(0))
                        } else {
                            currentFrameIndex.coerceIn(0, (layer.frames.size - 1).coerceAtLeast(0))
                        }
                        val srcFrame = layer.frames.getOrNull(srcIdx)
                        if (srcFrame != null) {
                            val filled = List(project.frameCount) {
                                srcFrame.copy(
                                    elements = srcFrame.elements.map { el -> el.copy(id = java.util.UUID.randomUUID().toString()) },
                                )
                            }
                            val updatedLayers = project.layers.toMutableList()
                            updatedLayers[layerIdx] = layer.copy(frames = filled)
                            project = project.copy(layers = updatedLayers)
                            badges.add(
                                AiToolExecutionBadge(
                                    kind = call.tool,
                                    title = "Held \"${layer.name}\"",
                                    detail = "Copied F${srcIdx + 1} across all ${project.frameCount} frames",
                                )
                            )
                        }
                    }
                }

                AiToolKind.SET_LAYER_PROPERTIES -> {
                    val idx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                    val layer = project.layers.getOrNull(idx)
                    if (layer != null) {
                        val updatedLayers = project.layers.toMutableList()
                        val notes = mutableListOf<String>()
                        val nextBlend = if (call.blendMode.isNotBlank()) parseBlendMode(call.blendMode).also { notes.add(it.label) } else layer.blendMode
                        val nextOpacity = call.opacity.coerceIn(0.05f, 1f)
                        if (kotlin.math.abs(nextOpacity - layer.opacity) > 0.01f) notes.add("${(nextOpacity * 100).toInt()}%")
                        val nextClip = if (call.clipToBelow != layer.clipToLayerBelow) call.clipToBelow.also { if (it) notes.add("Clipped") } else layer.clipToLayerBelow
                        val nextVis = call.visible
                        if (!nextVis) notes.add("Hidden")
                        updatedLayers[idx] = layer.copy(
                            opacity = nextOpacity,
                            blendMode = nextBlend,
                            clipToLayerBelow = nextClip,
                            isVisible = nextVis,
                        )
                        var finalIdx = idx
                        val item = updatedLayers.removeAt(idx)
                        finalIdx = when (call.zOrder.uppercase()) {
                            "BOTTOM", "BACK" -> 0.also { notes.add("Back") }
                            "TOP", "FRONT" -> updatedLayers.size.also { notes.add("Front") }
                            "DOWN" -> (idx - 1).coerceAtLeast(0).also { notes.add("Down") }
                            "UP" -> (idx + 1).coerceAtMost(updatedLayers.size).also { notes.add("Up") }
                            else -> idx
                        }
                        updatedLayers.add(finalIdx, item)
                        project = project.copy(layers = updatedLayers)
                        layerHint = finalIdx
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Styled \"${item.name}\"",
                                detail = notes.ifEmpty { listOf("Updated properties") }.joinToString(" · "),
                            )
                        )
                    } else {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Layer not found", detail = call.layerName.ifBlank { "No active layer" }, succeeded = false))
                    }
                }
                AiToolKind.PAINT_ANIME_BACKDROP -> {
                    val requestedPreset = call.preset.ifBlank { call.prompt.ifBlank { call.layerName } }
                    val (resolvedPreset, elements) = AiAnimeBackdropEngine.generateBackdrop(
                        preset = requestedPreset,
                        primaryHex = call.colorHex,
                        secondaryHex = call.secondaryHex,
                        accentHex = call.bgHex,
                    )
                    val layerName = call.layerName.ifBlank {
                        resolvedPreset.split('_').joinToString(" ") { w ->
                            w.lowercase().replaceFirstChar { it.uppercase() }
                        } + " BG"
                    }
                    val frames = List(project.frameCount) {
                        FrameData(elements = elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                    }
                    val bgLayer = LayerData(
                        name = layerName,
                        frames = frames,
                        opacity = call.opacity.coerceIn(0.2f, 1f),
                        blendMode = parseBlendMode(call.blendMode),
                    )
                    val nextLayers = listOf(bgLayer) + project.layers
                    project = project.copy(layers = nextLayers)
                    layerHint = 0
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Painted \"$layerName\"",
                            detail = "$resolvedPreset · ${elements.size} layered strokes across all ${project.frameCount}F",
                        )
                    )
                }

                AiToolKind.DELETE_LAYER -> {
                    if (project.layers.size <= 1) {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Kept last layer", detail = "A scene needs at least 1 layer", succeeded = false))
                    } else {
                        val idx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                        val target = project.layers.getOrNull(idx)
                        if (target != null) {
                            val remaining = project.layers.filterIndexed { i, _ -> i != idx }
                            project = project.copy(layers = remaining)
                            layerHint = idx.coerceIn(0, remaining.lastIndex)
                            badges.add(AiToolExecutionBadge(kind = call.tool, title = "Deleted \"${target.name}\"", detail = "${remaining.size} layers remaining"))
                        } else {
                            badges.add(AiToolExecutionBadge(kind = call.tool, title = "Layer not found", detail = call.layerName, succeeded = false))
                        }
                    }
                }

                AiToolKind.RENAME_LAYER -> {
                    val idx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                    val newName = call.assetName.ifBlank { call.prompt }.trim().take(28)
                    val target = project.layers.getOrNull(idx)
                    if (target != null && newName.isNotEmpty()) {
                        val updatedLayers = project.layers.toMutableList()
                        updatedLayers[idx] = target.copy(name = newName)
                        project = project.copy(layers = updatedLayers)
                        layerHint = idx
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Renamed layer", detail = "\"${target.name}\" → \"$newName\""))
                    } else {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Rename skipped", detail = "Provide layerName and new assetName", succeeded = false))
                    }
                }

                AiToolKind.DUPLICATE_FRAME -> {
                    val maxF = (project.frameCount - 1).coerceAtLeast(0)
                    val srcF = if (call.startFrame >= 0) call.startFrame.coerceIn(0, maxF) else currentFrameIndex.coerceIn(0, maxF)
                    val dstF = if (call.sceneIndex >= 0) call.sceneIndex.coerceIn(0, maxF) else (srcF + 1).coerceIn(0, maxF)
                    val targetLayerIdx = if (call.layerName.isNotBlank()) resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex) else -1
                    val updatedLayers = project.layers.mapIndexed { lIdx, layer ->
                        if (targetLayerIdx >= 0 && lIdx != targetLayerIdx) {
                            layer
                        } else {
                            val srcFrame = layer.frames.getOrNull(srcF) ?: FrameData()
                            val cloned = srcFrame.copy(elements = srcFrame.elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                            val nextFrames = layer.frames.toMutableList()
                            while (nextFrames.size <= dstF) nextFrames.add(FrameData())
                            nextFrames[dstF] = cloned
                            layer.copy(frames = nextFrames)
                        }
                    }
                    project = project.copy(layers = updatedLayers)
                    jumpToFrame = dstF
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Duplicated F${srcF + 1} → F${dstF + 1}",
                            detail = if (targetLayerIdx >= 0) "Layer \"${updatedLayers[targetLayerIdx].name}\"" else "All layers",
                        )
                    )
                }

                AiToolKind.APPLY_LAYER_EFFECT -> {
                    val idx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                    val target = project.layers.getOrNull(idx)
                    if (target != null) {
                        val cur = target.effects
                        val nextPreset = if (call.preset.isNotBlank()) {
                            runCatching { EnhancePreset.valueOf(call.preset.trim().uppercase()) }.getOrDefault(cur.enhancePreset)
                        } else cur.enhancePreset
                        val nextReflect = if (call.reflectionMode.isNotBlank()) {
                            runCatching { ReflectionMode.valueOf(call.reflectionMode.trim().uppercase()) }.getOrDefault(cur.reflectionMode)
                        } else cur.reflectionMode
                        val nextGlowColor = parseNamedOrHexColor(call.colorHex) ?: cur.glowColorArgb
                        val updatedFx = cur.copy(
                            brightness = call.brightness?.coerceIn(-100f, 100f) ?: cur.brightness,
                            contrast = call.contrast?.coerceIn(0.2f, 2.2f) ?: cur.contrast,
                            clarity = call.clarity?.coerceIn(-100f, 100f) ?: cur.clarity,
                            saturation = call.saturation?.coerceIn(0f, 2.2f) ?: cur.saturation,
                            shadows = call.shadows?.coerceIn(-100f, 100f) ?: cur.shadows,
                            highlights = call.highlights?.coerceIn(-100f, 100f) ?: cur.highlights,
                            temperature = call.temperature?.coerceIn(-100f, 100f) ?: cur.temperature,
                            hueShiftDeg = call.hueShiftDeg?.coerceIn(-180f, 180f) ?: cur.hueShiftDeg,
                            enhancePreset = nextPreset,
                            enhanceStrength = if (call.preset.isNotBlank()) call.intensity.coerceIn(0.1f, 1f) else cur.enhanceStrength,
                            glowRadius = call.glowRadius?.coerceIn(0f, 24f) ?: cur.glowRadius,
                            glowColorArgb = nextGlowColor,
                            dispersionAmount = call.dispersionAmount?.coerceIn(0f, 1f) ?: cur.dispersionAmount,
                            reflectionMode = nextReflect,
                            vignette = call.vignette?.coerceIn(0f, 1f) ?: cur.vignette,
                            chromaticShift = call.chromaticShift?.coerceIn(0f, 1f) ?: cur.chromaticShift,
                        )
                        val updatedLayers = project.layers.toMutableList()
                        updatedLayers[idx] = target.copy(effects = updatedFx)
                        project = project.copy(layers = updatedLayers)
                        layerHint = idx
                        val notes = buildList {
                            if (nextPreset != EnhancePreset.NONE) add(nextPreset.label)
                            if (call.brightness != null || call.contrast != null || call.saturation != null) add("Adjust")
                            if (call.glowRadius != null && call.glowRadius > 0f) add("Glow")
                            if (call.dispersionAmount != null && call.dispersionAmount > 0f) add("Disperse")
                            if (nextReflect != ReflectionMode.OFF) add("Reflect")
                            if (call.chromaticShift != null && call.chromaticShift > 0f) add("Chromatic")
                            if (call.vignette != null && call.vignette > 0f) add("Vignette")
                        }.ifEmpty { listOf("Updated FX") }
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "FX on \"${target.name}\"", detail = notes.joinToString(" · ")))
                    } else {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Layer not found", detail = call.layerName, succeeded = false))
                    }
                }

                AiToolKind.RESIZE_TIMELINE -> {
                    val nextCount = if (call.frameCount in 1..120) call.frameCount else project.frameCount
                    val nextFps = if (call.fps in 6..30) call.fps else project.fps
                    val resizedLayers = project.layers.map { layer ->
                        val padded = layer.frames.toMutableList()
                        while (padded.size < nextCount) padded.add(FrameData())
                        layer.copy(frames = padded.take(nextCount))
                    }
                    project = project.copy(frameCount = nextCount, fps = nextFps, layers = resizedLayers)
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Timeline ${nextCount}F @ ${nextFps}fps",
                            detail = "${"%.1f".format(nextCount.toFloat() / nextFps.coerceAtLeast(1))}s duration",
                        )
                    )
                }

                AiToolKind.PLACE_STUDIO_PROP -> {
                    val rawPreset = call.preset.ifBlank { call.layerName.ifBlank { "WOODEN_TABLE" } }
                    val targetSy = call.targetSurfaceY ?: if (call.centerY != 0.5f) call.centerY else 0.66f
                    val propWidth = if (call.scaleX != 1f) call.scaleX else 0.58f
                    val prop = AiStudioPropEngine.generateProp(
                        preset = rawPreset,
                        centerX = call.centerX,
                        surfaceY = targetSy,
                        widthNorm = propWidth,
                        primaryHex = call.colorHex,
                        secondaryHex = call.secondaryHex,
                    )
                    val layerName = call.layerName.ifBlank { prop.displayName }.take(28)
                    val frames = List(project.frameCount) {
                        FrameData(elements = prop.elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                    }
                    val propLayer = LayerData(
                        name = layerName,
                        frames = frames,
                        opacity = if (call.hasOpacity) call.opacity.coerceIn(0.05f, 1f) else 1f,
                        blendMode = parseBlendMode(call.blendMode),
                    )
                    val insertIdx = AiAgentQualityPolicy.findInsertIndexForStaticLayer(project.layers, layerName)
                    val nextLayers = project.layers.toMutableList().apply { add(insertIdx, propLayer) }
                    project = project.copy(layers = nextLayers)
                    layerHint = insertIdx
                    val alignNotes = mutableListOf<String>()
                    if (call.alignLayerName.isNotBlank()) {
                        val targetIdx = nextLayers.indexOfFirst { it.name.equals(call.alignLayerName.trim(), ignoreCase = true) }
                            .takeIf { it >= 0 }
                            ?: nextLayers.indexOfFirst { it.name.contains(call.alignLayerName.trim(), ignoreCase = true) }
                        val targetLayer = nextLayers.getOrNull(targetIdx)
                        if (targetLayer != null && !targetLayer.isLocked && targetIdx != insertIdx) {
                            val (alignedLayer, note) = alignLayerFramesToSurface(
                                layer = targetLayer,
                                fromF = 0,
                                toF = (targetLayer.frames.size - 1).coerceAtLeast(0),
                                surfaceY = prop.surfaceY,
                                targetCenterX = prop.centerX,
                                offsetX = 0f,
                                offsetY = 0f,
                                scaleX = 1f,
                                scaleY = 1f,
                                rotationDeg = 0f,
                            )
                            val updatedLayers = project.layers.toMutableList()
                            updatedLayers[targetIdx] = alignedLayer
                            project = project.copy(layers = updatedLayers)
                            alignNotes.add("aligned \"${targetLayer.name}\" ($note)")
                        }
                    }
                    val extra = if (alignNotes.isNotEmpty()) " · ${alignNotes.joinToString(", ")}" else ""
                    badges.add(
                        AiToolExecutionBadge(
                            kind = call.tool,
                            title = "Placed \"$layerName\"",
                            detail = "${prop.preset} (${prop.elements.size} layered parts, surfaceY=${"%.2f".format(prop.surfaceY)}, centerX=${"%.2f".format(prop.centerX)}, all ${project.frameCount}F)$extra",
                        )
                    )
                }

                AiToolKind.PLACE_ASSET_SYMBOL -> {
                    val query = call.assetName.ifBlank { call.prompt }.trim()
                    val sym = (editorContext.availableSymbols + newSymbols).firstOrNull {
                        it.name.equals(query, ignoreCase = true)
                    } ?: (editorContext.availableSymbols + newSymbols).firstOrNull {
                        query.isNotEmpty() && it.name.contains(query, ignoreCase = true)
                    }
                    if (sym == null || sym.elements.isEmpty()) {
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Asset not found",
                                detail = "No saved asset matching \"$query\"",
                                succeeded = false,
                            )
                        )
                    } else {
                        val sx = call.scaleX.coerceIn(0.2f, 2.5f)
                        val sy = call.scaleY.coerceIn(0.2f, 2.5f)
                        val targetCx = if (call.centerX != 0.5f || call.offsetX == 0f) call.centerX + (if (call.centerX != 0.5f) call.offsetX else 0f) else 0.5f + call.offsetX
                        val targetCy = if (call.centerY != 0.5f || call.offsetY == 0f) call.centerY + (if (call.centerY != 0.5f) call.offsetY else 0f) else 0.5f + call.offsetY
                        // Measure original centroid so asset stamps cleanly centered at (targetCx, targetCy)
                        var sumX = 0f; var sumY = 0f; var count = 0
                        sym.elements.forEach { el -> el.points.forEach { p -> sumX += p.x; sumY += p.y; count++ } }
                        val origCx = if (count > 0) sumX / count else 0.5f
                        val origCy = if (count > 0) sumY / count else 0.5f
                        val placedEls = sym.elements.map { el ->
                            el.copy(
                                id = java.util.UUID.randomUUID().toString(),
                                points = el.points.map { p ->
                                    NormalizedPoint(
                                        x = (targetCx + (p.x - origCx) * sx).coerceIn(0.01f, 0.99f),
                                        y = (targetCy + (p.y - origCy) * sy).coerceIn(0.01f, 0.99f),
                                        pressure = p.pressure,
                                    )
                                },
                            )
                        }
                        val dstName = call.layerName.ifBlank { sym.name }.take(28)
                        val existingIdx = project.layers.indexOfFirst { it.name.equals(dstName, ignoreCase = true) }
                        val frameIdx = if (call.startFrame >= 0) call.startFrame.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)) else currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                        val layers = project.layers.toMutableList()
                        if (existingIdx >= 0) {
                            val l = layers[existingIdx]
                            val fl = l.frames.toMutableList()
                            while (fl.size < project.frameCount) fl.add(FrameData())
                            val targetFrames = if (call.applyToAllFrames) fl.indices.toList() else listOf(frameIdx)
                            targetFrames.forEach { fi ->
                                fl[fi] = fl[fi].copy(elements = fl[fi].elements + placedEls.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                            }
                            layers[existingIdx] = l.copy(frames = fl)
                            layerHint = existingIdx
                        } else {
                            val fl = List(project.frameCount) { fi ->
                                if (call.applyToAllFrames || fi == frameIdx) {
                                    FrameData(elements = placedEls.map { it.copy(id = java.util.UUID.randomUUID().toString()) })
                                } else FrameData()
                            }
                            layers.add(LayerData(name = dstName, frames = fl))
                            layerHint = layers.lastIndex
                        }
                        project = project.copy(layers = layers)
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Placed Asset \"${sym.name}\"",
                                detail = "${placedEls.size} shapes on \"$dstName\" at (${"%.2f".format(targetCx)}, ${"%.2f".format(targetCy)})",
                            )
                        )
                    }
                }

                AiToolKind.TRANSFORM_LAYER_FRAMES -> {
                    val idx = resolveLayerIndex(project, call.layerName, layerHint ?: activeLayerIndex)
                    val targetLayer = project.layers.getOrNull(idx)
                    if (targetLayer == null) {
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Align skipped",
                                detail = "No matching layer found",
                                succeeded = false,
                            )
                        )
                    } else if (targetLayer.isLocked) {
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Align skipped",
                                detail = "\"${targetLayer.name}\" is locked",
                                succeeded = false,
                            )
                        )
                    } else {
                        val maxFrameIdx = (targetLayer.frames.size - 1).coerceAtLeast(0)
                        val fromF = if (call.startFrame >= 0) call.startFrame.coerceIn(0, maxFrameIdx) else 0
                        val toF = if (call.endFrame >= 0) call.endFrame.coerceIn(fromF, maxFrameIdx) else maxFrameIdx
                        val (alignedLayer, note) = alignLayerFramesToSurface(
                            layer = targetLayer,
                            fromF = fromF,
                            toF = toF,
                            surfaceY = call.targetSurfaceY?.coerceIn(0.10f, 0.96f),
                            targetCenterX = null,
                            offsetX = call.offsetX,
                            offsetY = call.offsetY,
                            scaleX = call.scaleX,
                            scaleY = call.scaleY,
                            rotationDeg = call.rotationDeg,
                        )
                        val layers = project.layers.toMutableList()
                        layers[idx] = alignedLayer
                        project = project.copy(layers = layers)
                        layerHint = idx
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Aligned \"${targetLayer.name}\"",
                                detail = "F${fromF + 1}..F${toF + 1} · $note",
                            )
                        )
                    }
                }
                else -> Unit
            }
        }

        return AiToolBatchOutcome(
            updatedProject = project,
            badges = badges,
            newSymbols = newSymbols,
            newPalettes = newPalettes,
            requestedExportFormat = requestedExport,
            requestedReviewVideo = requestedReview,
            imagePromptsToGenerate = imagePrompts,
            mediaRequestsToGenerate = mediaRequests,
            shouldJumpToFrame = jumpToFrame,
            activeLayerHint = layerHint,
            selectedElementIds = if (interactiveState.selectionChanged) interactiveState.selectedIds else null,
            selectedLassoPolygon = interactiveState.lassoPolygon,
            copiedElements = if (interactiveState.clipboardChanged) interactiveState.clipboard else null,
            brushUpdate = interactiveState.brushUpdate,
            colorUpdate = interactiveState.colorUpdate,
            playbackCommand = interactiveState.playbackCommand,
        )
    }

    /**
     * Deterministically shifts/seats an animated layer's frames onto an optional contact [surfaceY]
     * and optional [targetCenterX], preserving round shapes (adjusting arc travel rather than
     * squashing individual frames) and keeping bounce peaks inside a clean top headroom margin.
     */
    internal fun alignLayerFramesToSurface(
        layer: LayerData,
        fromF: Int,
        toF: Int,
        surfaceY: Float?,
        targetCenterX: Float?,
        offsetX: Float,
        offsetY: Float,
        scaleX: Float,
        scaleY: Float,
        rotationDeg: Float,
    ): Pair<LayerData, String> {
        val nextFrames = layer.frames.toMutableList()
        if (nextFrames.isEmpty()) return layer to "no frames"
        val safeFrom = fromF.coerceIn(0, nextFrames.lastIndex)
        val safeTo = toF.coerceIn(safeFrom, nextFrames.lastIndex)
        val frameBounds = (safeFrom..safeTo).mapNotNull { fi ->
            nextFrames.getOrNull(fi)?.let(AiAgentQualityPolicy::computeFrameWorldBounds)?.let { fi to it }
        }
        val surfaceNote: String
        var updatedCount = 0

        if (surfaceY != null && frameBounds.isNotEmpty()) {
            val globalMaxY = frameBounds.maxOf { it.second.maxY }
            val globalMinY = frameBounds.minOf { it.second.minY }
            val maxObjHeight = frameBounds.maxOf { it.second.height }
            val avgCenterX = frameBounds.map { it.second.centerX }.average().toFloat()
            val cxShift = if (targetCenterX != null) targetCenterX - avgCenterX else 0f
            val rawDeltaY = surfaceY - globalMaxY
            val topMargin = 0.06f
            val arcScale = if (globalMinY + rawDeltaY < topMargin && (globalMaxY - globalMinY) > maxObjHeight + 0.01f) {
                val availableTravel = (surfaceY - topMargin - maxObjHeight).coerceAtLeast(0f)
                val currentTravel = (globalMaxY - globalMinY - maxObjHeight).coerceAtLeast(0.01f)
                (availableTravel / currentTravel).coerceIn(0f, 1f)
            } else 1f

            val boundsByFrame = frameBounds.toMap()
            for (fi in safeFrom..safeTo) {
                val f = nextFrames[fi]
                val b = boundsByFrame[fi] ?: continue
                val desiredBottom = if (arcScale < 0.999f) {
                    surfaceY - (globalMaxY - b.maxY) * arcScale
                } else {
                    b.maxY + rawDeltaY
                }
                val dy = desiredBottom - b.maxY
                nextFrames[fi] = f.copy(
                    transform = f.transform.copy(
                        offsetX = f.transform.offsetX + cxShift + offsetX,
                        offsetY = f.transform.offsetY + dy + offsetY,
                        scaleX = (f.transform.scaleX * scaleX).coerceIn(0.25f, 3.0f),
                        scaleY = (f.transform.scaleY * scaleY).coerceIn(0.25f, 3.0f),
                        rotationDeg = f.transform.rotationDeg + rotationDeg,
                    )
                )
                updatedCount++
            }
            surfaceNote = if (arcScale < 0.999f) {
                "seated on y=${"%.2f".format(surfaceY)} (arc scaled ${(arcScale * 100).toInt()}%, $updatedCount F)"
            } else {
                "seated on y=${"%.2f".format(surfaceY)} (Δy=${"%+.2f".format(rawDeltaY)}, $updatedCount F)"
            }
        } else {
            for (fi in safeFrom..safeTo) {
                val f = nextFrames[fi]
                nextFrames[fi] = f.copy(
                    transform = f.transform.copy(
                        offsetX = f.transform.offsetX + offsetX,
                        offsetY = f.transform.offsetY + offsetY,
                        scaleX = (f.transform.scaleX * scaleX).coerceIn(0.25f, 3.0f),
                        scaleY = (f.transform.scaleY * scaleY).coerceIn(0.25f, 3.0f),
                        rotationDeg = f.transform.rotationDeg + rotationDeg,
                    )
                )
                updatedCount++
            }
            surfaceNote = "shifted Δ(${"%+.2f".format(offsetX)}, ${"%+.2f".format(offsetY)}) ($updatedCount F)"
        }
        return layer.copy(frames = nextFrames) to surfaceNote
    }

    /**
     * Smoothly fills gaps between keyed production frames with ease-in-out transform
     * interpolation and element-by-element vertex morphing when matching shapes line up.
     */
    internal fun interpolateProductionFrames(
        prodFrames: MutableList<FrameData>,
        keyedIndices: List<Int>,
    ) {
        if (prodFrames.isEmpty() || keyedIndices.isEmpty()) return
        val firstKey = keyedIndices.first()
        val lastKey = keyedIndices.last()

        // Fill leading frames before first key with hold clone.
        for (i in 0 until firstKey) {
            prodFrames[i] = prodFrames[firstKey].copy(
                tag = FrameTag.NONE,
                elements = prodFrames[firstKey].elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) },
            )
        }

        // Smoothly interpolate between every pair of adjacent keys.
        for (k in 0 until keyedIndices.lastIndex) {
            val aIdx = keyedIndices[k]
            val bIdx = keyedIndices[k + 1]
            val span = bIdx - aIdx
            if (span <= 1) continue
            val a = prodFrames[aIdx]
            val b = prodFrames[bIdx]
            val canMorph = a.elements.size == b.elements.size && a.elements.isNotEmpty() &&
                a.elements.zip(b.elements).all { (ea, eb) -> ea.shapeKind == eb.shapeKind && ea.points.size == eb.points.size }

            for (idx in (aIdx + 1) until bIdx) {
                val rawT = (idx - aIdx).toFloat() / span.toFloat()
                // Cubic smoothstep ease-in-out for natural animation arcs.
                val t = rawT * rawT * (3f - 2f * rawT)
                val nextTransform = LayerTransform(
                    offsetX = lerp(a.transform.offsetX, b.transform.offsetX, t),
                    offsetY = lerp(a.transform.offsetY, b.transform.offsetY, t),
                    scale = lerp(a.transform.scale, b.transform.scale, t),
                    scaleX = lerp(a.transform.scaleX, b.transform.scaleX, t),
                    scaleY = lerp(a.transform.scaleY, b.transform.scaleY, t),
                    rotationDeg = lerp(a.transform.rotationDeg, b.transform.rotationDeg, t),
                )
                val nextEls = if (canMorph) {
                    a.elements.zip(b.elements).map { (ea, eb) ->
                        ea.copy(
                            id = java.util.UUID.randomUUID().toString(),
                            opacity = lerp(ea.opacity, eb.opacity, t),
                            strokeWidthNorm = lerp(ea.strokeWidthNorm, eb.strokeWidthNorm, t),
                            points = ea.points.zip(eb.points).map { (pa, pb) ->
                                com.example.data.model.NormalizedPoint(
                                    x = lerp(pa.x, pb.x, t),
                                    y = lerp(pa.y, pb.y, t),
                                    pressure = lerp(pa.pressure, pb.pressure, t),
                                )
                            },
                        )
                    }
                } else {
                    a.elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) }
                }
                prodFrames[idx] = FrameData(
                    elements = nextEls,
                    transform = nextTransform,
                    tag = FrameTag.INBETWEEN,
                )
            }
        }

        // Fill trailing frames after last key with hold clone.
        for (i in (lastKey + 1) until prodFrames.size) {
            prodFrames[i] = prodFrames[lastKey].copy(
                tag = FrameTag.NONE,
                elements = prodFrames[lastKey].elements.map { it.copy(id = java.util.UUID.randomUUID().toString()) },
            )
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun parseBlendMode(raw: String): LayerBlendMode {
        val clean = raw.trim().uppercase()
        return runCatching { LayerBlendMode.valueOf(clean) }.getOrDefault(LayerBlendMode.NORMAL)
    }

    private fun resolveLayerIndex(project: ProjectData, layerName: String, fallbackIdx: Int): Int {
        if (project.layers.isEmpty()) return 0
        val clean = layerName.trim()
        if (clean.isNotEmpty()) {
            val exact = project.layers.indexOfFirst { it.name.equals(clean, ignoreCase = true) }
            if (exact >= 0) return exact
            val partial = project.layers.indexOfFirst { it.name.contains(clean, ignoreCase = true) }
            if (partial >= 0) return partial
        }
        return fallbackIdx.coerceIn(0, project.layers.lastIndex)
    }

    internal fun parseNamedOrHexColor(raw: String): Long? {
        val clean = raw.trim()
        if (clean.isEmpty()) return null
        AiAnimationAgent.parseHexColor(clean)?.let { return it }
        return when (clean.lowercase()) {
            "white" -> 0xFFFFFFFFL
            "black" -> 0xFF0E1016L
            "yellow", "gold", "sun", "amber" -> 0xFFFFE047L
            "red", "crimson" -> 0xFFEF4444L
            "pink", "magenta" -> 0xFFFF1F71L
            "blue", "sky", "sky blue" -> 0xFF38BDF8L
            "navy", "dark blue", "night", "night sky", "midnight" -> 0xFF0F172AL
            "purple", "violet", "indigo" -> 0xFF7C3AEDL
            "green", "emerald" -> 0xFF10B981L
            "orange", "sunset", "sunset orange" -> 0xFFF97316L
            "cyan", "teal", "aqua" -> 0xFF06B6D4L
            "gray", "grey" -> 0xFF64748BL
            "cream", "beige", "warm white" -> 0xFFFFF8E7L
            "brown" -> 0xFF78350FL
            else -> null
        }
    }

    private fun mapParticlePreset(raw: String): ParticlePreset = when (raw.uppercase()) {
        "SNOW" -> ParticlePreset.SNOW
        "SPARKLES", "STARS", "BUBBLES" -> ParticlePreset.SPARKLES
        "DUST", "SMOKE" -> ParticlePreset.DUST
        "CONFETTI", "LEAVES" -> ParticlePreset.CONFETTI
        "EMBERS", "FIRE", "SPARKS" -> ParticlePreset.EMBERS
        else -> ParticlePreset.RAIN
    }
}
