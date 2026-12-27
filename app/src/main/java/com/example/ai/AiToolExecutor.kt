package com.example.ai

import com.example.data.model.ActionBurstPreset
import com.example.data.model.CelShadeMode
import com.example.data.model.CyclePreset
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
import com.example.data.model.LetterboxPreset
import com.example.data.model.ParticlePreset
import com.example.data.model.ProjectData
import com.example.data.model.SafeZoneMode
import com.example.data.model.SceneMarker
import com.example.data.model.SceneTransition
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.data.model.SquashStretchPreset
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
    val imagePromptsToGenerate: List<String> = emptyList(),
    val mediaRequestsToGenerate: List<AiMediaRequest> = emptyList(),
    val shouldJumpToFrame: Int? = null,
    val activeLayerHint: Int? = null,
)

/**
 * Pure Kotlin executor that translates structured AI tool calls into concrete mutations on
 * [ProjectData], reusable [SymbolItem] assets, palette sets, and studio FX layers.
 */
object AiToolExecutor {

    fun executeBatch(
        initialProject: ProjectData,
        currentFrameIndex: Int,
        activeLayerIndex: Int,
        calls: List<AiToolCall>,
    ): AiToolBatchOutcome {
        var project = initialProject
        val badges = mutableListOf<AiToolExecutionBadge>()
        val newSymbols = mutableListOf<SymbolItem>()
        val newPalettes = mutableListOf<Pair<String, List<Long>>>()
        val imagePrompts = mutableListOf<String>()
        val mediaRequests = mutableListOf<AiMediaRequest>()
        var requestedExport: String? = null
        var layerHint: Int? = null
        var jumpToFrame: Int? = null

        for (call in calls) {
            when (call.tool) {
                AiToolKind.DRAW_ARTWORK -> {
                    val elements = call.elements.mapNotNull(AiAnimationAgent::toStrokeElement)
                    if (elements.isEmpty()) {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Draw skipped", detail = "No vector elements returned", succeeded = false))
                    } else {
                        val layerName = call.layerName.ifBlank { "AI Art" }
                        val targetIdx = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
                        val frames = List(project.frameCount) { fIdx ->
                            if (fIdx == targetIdx) FrameData(elements = elements) else FrameData()
                        }
                        val newLayer = LayerData(name = layerName, frames = frames)
                        project = project.copy(layers = project.layers + newLayer)
                        layerHint = project.layers.lastIndex
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Drew \"$layerName\"",
                                detail = "${elements.size} editable vector strokes on F${targetIdx + 1}",
                            )
                        )
                    }
                }

                AiToolKind.CREATE_PRODUCTION -> {
                    val targetCount = if (call.frameCount in 4..24) call.frameCount else project.frameCount.coerceIn(8, 16)
                    val targetFps = if (call.fps in 6..30) call.fps else project.fps
                    val bgArgb = AiAnimationAgent.parseHexColor(call.bgHex) ?: project.backgroundColorArgb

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
                    val elements = call.elements.mapNotNull(AiAnimationAgent::toStrokeElement)
                    if (elements.isEmpty()) {
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Asset skipped", detail = "No elements returned", succeeded = false))
                    } else {
                        val name = call.assetName.ifBlank { call.layerName.ifBlank { "AI Asset" } }.take(24)
                        newSymbols.add(SymbolItem(name = name, elements = elements))
                        badges.add(
                            AiToolExecutionBadge(
                                kind = call.tool,
                                title = "Saved Asset \"$name\"",
                                detail = "${elements.size} shapes added to Symbol Library",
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
                    val layerIdx = (layerHint ?: activeLayerIndex).coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
                    val src = project.layers.getOrNull(layerIdx)
                    if (src != null) {
                        val shadow = AiAnimationAgent.parseHexColor(call.colorHex) ?: 0xFF282048L
                        val rim = AiAnimationAgent.parseHexColor(call.secondaryHex) ?: 0xFFFFF5B8L
                        val cel = CelShadeEngine.generateCelPassLayer(src, mode, shadowColorArgb = shadow, rimColorArgb = rim, passOpacity = call.intensity.coerceIn(0.25f, 0.85f))
                        val updated = project.layers.toMutableList()
                        updated.add((layerIdx + 1).coerceAtMost(updated.size), cel)
                        project = project.copy(layers = updated)
                        badges.add(AiToolExecutionBadge(kind = call.tool, title = "Added ${mode.label}", detail = "Clipped over \"${src.name}\""))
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
                    AiAnimationAgent.parseHexColor(call.bgHex)?.let {
                        project = project.copy(backgroundColorArgb = it)
                        notes.add("BG ${call.bgHex}")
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
            }
        }

        return AiToolBatchOutcome(
            updatedProject = project,
            badges = badges,
            newSymbols = newSymbols,
            newPalettes = newPalettes,
            requestedExportFormat = requestedExport,
            imagePromptsToGenerate = imagePrompts,
            mediaRequestsToGenerate = mediaRequests,
            shouldJumpToFrame = jumpToFrame,
            activeLayerHint = layerHint,
        )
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

    private fun mapParticlePreset(raw: String): ParticlePreset = when (raw.uppercase()) {
        "SNOW" -> ParticlePreset.SNOW
        "SPARKLES", "STARS", "BUBBLES" -> ParticlePreset.SPARKLES
        "DUST", "SMOKE" -> ParticlePreset.DUST
        "CONFETTI", "LEAVES" -> ParticlePreset.CONFETTI
        "EMBERS", "FIRE", "SPARKS" -> ParticlePreset.EMBERS
        else -> ParticlePreset.RAIN
    }
}
