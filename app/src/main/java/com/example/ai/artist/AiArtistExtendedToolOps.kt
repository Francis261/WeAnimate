package com.example.ai.artist

import android.graphics.Color
import com.example.data.model.ActionBurstPreset
import com.example.data.model.BrushTrackerTag
import com.example.data.model.CameraKeyframe
import com.example.data.model.CyclePreset
import com.example.data.model.DispersionStyle
import com.example.data.model.EnhancePreset
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.GuideMode
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerRigConfig
import com.example.data.model.LayerTransform
import com.example.data.model.ModelSheetPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ReflectionMode
import com.example.data.model.SceneMarker
import com.example.data.model.SceneTransition
import com.example.data.model.SquashStretchPreset
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.SymmetryMode
import com.example.data.model.TransitionPreset
import com.example.data.model.TweenEasing
import com.example.engine.ActionBurstEngine
import com.example.engine.CreativeEffectsEngine
import com.example.engine.CycleGuideEngine
import com.example.engine.LayerCleanupEngine
import com.example.engine.LoopCheckerEngine
import com.example.engine.RigEngine
import com.example.engine.SquashStretchEngine
import com.example.engine.TransitionEngine
import com.example.engine.TweenEngine
import java.util.UUID

/**
 * Mutable execution context passed between [AiArtistNativeToolExecutor] and extended
 * studio tool handlers so both files stay focused, modular, and under 500 lines.
 */
internal class ArtistExecContext(
    var project: ProjectData,
    var task: ArtistTaskState,
    var activeLayerIdx: Int,
    val frameIndex: Int,
    val availableSymbols: List<SymbolItem>,
    val userConfirmedDestructive: Boolean,
    val applied: MutableList<String> = mutableListOf(),
    val errors: MutableList<String> = mutableListOf(),
    val newSymbols: MutableList<SymbolItem> = mutableListOf(),
    var elementsAdded: Int = 0,
    var pendingConfirm: ArtistPendingConfirmation? = null,
    var requestedJumpToFrame: Int? = null,
    var requestedUndo: Boolean = false,
    var requestedExportFormat: String? = null,
    val createdLayerIds: MutableSet<String> = mutableSetOf(),
    val createdElementIds: MutableSet<String> = mutableSetOf(),
    val affectedLayerIds: MutableSet<String> = mutableSetOf(),
    val affectedFrameIndices: MutableSet<Int> = mutableSetOf(),
    val opResults: MutableList<DrawingOpResult> = mutableListOf(),
    val editorContext: AiToolEditorContext = AiToolEditorContext(),
    val newPalettes: MutableList<Pair<String, List<Long>>> = mutableListOf(),
    val mediaRequests: MutableList<AiMediaRequest> = mutableListOf(),
    var requestedReviewVideo: com.example.ai.AiVideoReviewRequest? = null,
    var selectedIds: Set<String> = editorContext.selectedElementIds,
    var selectionChanged: Boolean = false,
    var lassoPolygon: List<NormalizedPoint>? = null,
    var clipboard: List<StrokeElement> = editorContext.clipboardElements,
    var clipboardChanged: Boolean = false,
    var brushUpdate: AiBrushStateUpdate? = null,
    var colorUpdate: AiColorStateUpdate? = null,
    var playbackCommand: AiPlaybackCommand? = null,
    var activeBrushStyle: com.example.data.model.BrushStyle = editorContext.activeBrushStyle,
    var activeBrushColorArgb: Long = editorContext.activeBrushColorArgb,
    var activeBrushSizeNorm: Float = editorContext.activeBrushSizeNorm,
    var activeBrushOpacity: Float = editorContext.activeBrushOpacity,
    var activeBrushTuning: com.example.data.model.BrushTuning = editorContext.activeBrushTuning,
    var activeGradientStyle: com.example.data.model.GradientStyle = editorContext.activeGradientStyle,
    var activeGradientEndColorArgb: Long = editorContext.activeGradientEndColorArgb,
) {
    fun resolveLayerIndex(
        name: String,
        layerId: String = "",
        purpose: String = "",
        role: String = "",
        characterOrObject: String = "",
    ): Int {
        val reused = AnimationTaskManager.findReusableLayer(
            project = project,
            task = task,
            requestedLayerId = layerId,
            requestedName = name,
            purpose = purpose,
            role = role,
            characterOrObject = characterOrObject,
        )
        if (reused != null) {
            val foundIdx = project.layers.indexOfFirst { it === reused }
                .takeIf { it >= 0 }
                ?: project.layers.indexOfFirst { it.id == reused.id }
            if (foundIdx >= 0) return foundIdx
        }
        return if (name.isNotBlank()) {
            project.layers.indexOfFirst { it.name.equals(name.trim(), ignoreCase = true) }
                .takeIf { it >= 0 } ?: activeLayerIdx
        } else {
            activeLayerIdx
        }.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
    }

    fun replaceLayer(idx: Int, next: LayerData) {
        if (idx !in project.layers.indices) return
        val list = project.layers.toMutableList()
        list[idx] = next
        project = project.copy(layers = list)
    }

    fun ensureTrackerTag(tagName: String): String? {
        val clean = tagName.trim()
        if (clean.isEmpty()) return null
        val existing = project.trackerTags.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (existing != null) return existing.id
        val created = BrushTrackerTag(name = clean.take(20))
        project = project.copy(trackerTags = project.trackerTags + created)
        return created.id
    }

    fun findOrCreateLayer(
        name: String,
        role: String = "",
        layerId: String = "",
        purpose: String = "",
        characterOrObject: String = "",
        taskId: String = "",
        allowIndependentCreate: Boolean = false,
    ): Int {
        val clean = name.trim().ifBlank { task.currentStage?.targetLayerName ?: "AI Layer" }
        val existingLayer = AnimationTaskManager.findReusableLayer(
            project = project,
            task = task,
            requestedLayerId = layerId,
            requestedName = clean,
            purpose = purpose,
            role = role,
            characterOrObject = characterOrObject,
            allowIndependentCreate = allowIndependentCreate,
        )
        if (existingLayer != null) {
            val existingIdx = project.layers.indexOfFirst { it.id == existingLayer.id }
            if (existingIdx >= 0) {
                affectedLayerIds.add(existingLayer.id)
                task = AnimationTaskManager.registerLayer(
                    task = task,
                    layer = existingLayer,
                    orderIndex = existingIdx,
                    frameCount = project.frameCount,
                    purpose = purpose,
                    role = role,
                    characterOrObject = characterOrObject,
                    taskId = taskId,
                    isNewlyCreated = false,
                )
                return existingIdx
            }
        }
        val created = LayerData(
            name = clean.take(28),
            frames = List(project.frameCount.coerceAtLeast(1)) { FrameData() },
        )
        project = project.copy(layers = project.layers + created)
        val newIdx = project.layers.lastIndex
        createdLayerIds.add(created.id)
        affectedLayerIds.add(created.id)
        task = AnimationTaskManager.registerLayer(
            task = task,
            layer = created,
            orderIndex = newIdx,
            frameCount = project.frameCount,
            purpose = purpose,
            role = role,
            characterOrObject = characterOrObject,
            taskId = taskId,
            isNewlyCreated = true,
        )
        return newIdx
    }
}

/**
 * Full-parity handlers for layers, element editing, FX Studio, animation/timeline,
 * scenes, camera, rigging, guides, reusable assets, undo, and export.
 */
internal object AiArtistExtendedToolOps {

    fun execute(
        ctx: ArtistExecContext,
        call: ArtistNativeToolCall,
        matchesTarget: (StrokeElement, ArtistNativeToolCall) -> Boolean,
    ): Boolean {
        val fi = (if (call.frameIndex >= 0) call.frameIndex else ctx.frameIndex)
            .coerceIn(0, (ctx.project.frameCount - 1).coerceAtLeast(0))

        when (call.tool) {
            ArtistNativeToolKind.DUPLICATE_LAYER -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val src = ctx.project.layers.getOrNull(idx) ?: return true
                val copyName = call.targetLayerName.ifBlank { "${src.name} Copy" }.take(28)
                val existing = ctx.project.layers.firstOrNull {
                    it.id != src.id && AnimationTaskManager.normalizeLayerKey(it.name) == AnimationTaskManager.normalizeLayerKey(copyName)
                }
                val dupIdx: Int
                val cloned: LayerData
                if (existing != null && call.targetLayerName.isNotBlank()) {
                    dupIdx = ctx.project.layers.indexOfFirst { it.id == existing.id }
                    cloned = existing
                } else {
                    cloned = src.copy(
                        id = UUID.randomUUID().toString(),
                        name = copyName,
                        frames = src.frames.map { f ->
                            f.copy(
                                id = UUID.randomUUID().toString(),
                                elements = f.elements.map { it.copy(id = UUID.randomUUID().toString()) },
                            )
                        },
                    )
                    val next = ctx.project.layers.toMutableList()
                    dupIdx = (idx + 1).coerceAtMost(next.size)
                    next.add(dupIdx, cloned)
                    ctx.project = ctx.project.copy(layers = next)
                    ctx.createdLayerIds.add(cloned.id)
                }
                ctx.activeLayerIdx = dupIdx.coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                ctx.affectedLayerIds.add(cloned.id)
                ctx.task = AnimationTaskManager.registerLayer(
                    task = ctx.task,
                    layer = cloned,
                    orderIndex = ctx.activeLayerIdx,
                    frameCount = ctx.project.frameCount,
                    purpose = call.layerPurpose,
                    role = call.layerRole,
                    characterOrObject = call.characterId,
                    taskId = call.taskId,
                    isNewlyCreated = existing == null || call.targetLayerName.isBlank(),
                )
                ctx.applied.add("${if (existing != null && call.targetLayerName.isNotBlank()) "Reused" else "Duplicated"} \"${src.name}\" → \"${cloned.name}\" (id=${cloned.id})")
            }

            ArtistNativeToolKind.DELETE_LAYER -> {
                if (ctx.project.layers.size <= 1) {
                    ctx.errors.add("Cannot delete the last remaining layer")
                    return true
                }
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val isUser = target.id !in ctx.task.aiAuthoredLayerIds
                val hasArt = target.frames.any { it.elements.isNotEmpty() } || !target.staticImagePath.isNullOrBlank()
                if (isUser && hasArt && !ctx.userConfirmedDestructive && !call.confirmed) {
                    ctx.pendingConfirm = ArtistPendingConfirmation(
                        title = "Delete existing layer?",
                        detail = "The AI wants to delete \"${target.name}\", which contains existing artwork.",
                        affectedLayerName = target.name,
                        toolKind = call.tool,
                    )
                    return false
                }
                val next = ctx.project.layers.toMutableList().apply { removeAt(idx) }
                ctx.project = ctx.project.copy(layers = next)
                ctx.activeLayerIdx = idx.coerceIn(0, next.lastIndex)
                ctx.applied.add("Deleted layer \"${target.name}\"")
            }

            ArtistNativeToolKind.REORDER_LAYER -> {
                val from = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(from) ?: return true
                val to = call.layerIndex.coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                if (from != to) {
                    val list = ctx.project.layers.toMutableList()
                    val moved = list.removeAt(from)
                    list.add(to, moved)
                    ctx.project = ctx.project.copy(layers = list)
                    ctx.activeLayerIdx = to
                    ctx.applied.add("Moved \"${target.name}\" to #$to")
                }
            }

            ArtistNativeToolKind.MERGE_LAYER_DOWN -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                if (idx <= 0) {
                    ctx.errors.add("No layer below to merge into")
                    return true
                }
                val upper = ctx.project.layers[idx]
                val lower = ctx.project.layers[idx - 1]
                if ((upper.id !in ctx.task.aiAuthoredLayerIds || lower.id !in ctx.task.aiAuthoredLayerIds) &&
                    !ctx.userConfirmedDestructive && !call.confirmed
                ) {
                    ctx.pendingConfirm = ArtistPendingConfirmation(
                        title = "Merge existing layers?",
                        detail = "The AI wants to merge \"${upper.name}\" down into \"${lower.name}\".",
                        affectedLayerName = upper.name,
                        toolKind = call.tool,
                    )
                    return false
                }
                ctx.project = LayerCleanupEngine.mergeLayerDown(ctx.project, idx)
                ctx.activeLayerIdx = (idx - 1).coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                ctx.applied.add("Merged \"${upper.name}\" into \"${lower.name}\"")
            }

            ArtistNativeToolKind.FLATTEN_VISIBLE_LAYERS -> {
                val touchesUser = ctx.project.layers.any { it.isVisible && it.id !in ctx.task.aiAuthoredLayerIds }
                if (touchesUser && !ctx.userConfirmedDestructive && !call.confirmed) {
                    ctx.pendingConfirm = ArtistPendingConfirmation(
                        title = "Flatten visible layers?",
                        detail = "The AI wants to flatten visible layers into one merged layer.",
                        affectedLayerName = "Visible Layers",
                        toolKind = call.tool,
                    )
                    return false
                }
                ctx.project = LayerCleanupEngine.flattenVisibleLayers(ctx.project)
                ctx.activeLayerIdx = ctx.project.layers.lastIndex.coerceAtLeast(0)
                ctx.applied.add("Flattened visible layers")
            }

            ArtistNativeToolKind.ADJUST_COLORS -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val f = target.frames.getOrNull(fi) ?: return true
                var count = 0
                val nextEls = f.elements.map { el ->
                    if (matchesTarget(el, call)) {
                        count++
                        el.copy(
                            colorArgb = shiftColor(el.colorArgb, call.hueShiftDeg, call.saturationMult, call.brightnessDelta),
                            fillColorArgb = el.fillColorArgb?.let { shiftColor(it, call.hueShiftDeg, call.saturationMult, call.brightnessDelta) },
                            gradientEndColorArgb = el.gradientEndColorArgb?.let { shiftColor(it, call.hueShiftDeg, call.saturationMult, call.brightnessDelta) },
                            opacity = if (call.opacity in 0.05f..1f) call.opacity else el.opacity,
                        )
                    } else el
                }
                if (count > 0) {
                    val frames = target.frames.toMutableList()
                    frames[fi] = f.copy(elements = nextEls)
                    ctx.replaceLayer(idx, target.copy(frames = frames))
                    ctx.applied.add("Color-adjusted $count element(s) on \"${target.name}\"")
                }
            }

            ArtistNativeToolKind.DUPLICATE_ELEMENTS -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val src = ctx.project.layers.getOrNull(idx) ?: return true
                val f = src.frames.getOrNull(fi) ?: return true
                val matched = f.elements.filter { matchesTarget(it, call) }
                if (matched.isEmpty()) return true
                val copies = matched.map { el ->
                    el.copy(
                        id = UUID.randomUUID().toString(),
                        points = el.points.map { p ->
                            p.mapCoordinates { px, py ->
                                (px + call.offsetX).coerceIn(-0.25f, 1.25f) to
                                    (py + call.offsetY).coerceIn(-0.25f, 1.25f)
                            }
                        },
                        label = el.label?.let { "${it}_copy" },
                    )
                }
                val dstIdx = if (call.targetLayerName.isNotBlank()) ctx.findOrCreateLayer(call.targetLayerName, call.layerRole, purpose = call.layerPurpose, characterOrObject = call.characterId, taskId = call.taskId) else idx
                val dst = ctx.project.layers[dstIdx]
                val dstFrames = dst.frames.toMutableList()
                while (dstFrames.size <= fi) dstFrames.add(FrameData())
                dstFrames[fi] = dstFrames[fi].copy(elements = dstFrames[fi].elements + copies)
                val updatedDst = dst.copy(frames = dstFrames)
                ctx.replaceLayer(dstIdx, updatedDst)
                ctx.elementsAdded += copies.size
                ctx.task = ctx.task.copy(aiAuthoredElementIds = ctx.task.aiAuthoredElementIds + copies.map { it.id })
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedDst, listOf(fi), ctx.project.frameCount, call.taskId)
                ctx.applied.add("Duplicated ${copies.size} element(s) to \"${dst.name}\"")
            }

            ArtistNativeToolKind.MOVE_ELEMENTS_TO_LAYER -> {
                val srcIdx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val src = ctx.project.layers.getOrNull(srcIdx) ?: return true
                val f = src.frames.getOrNull(fi) ?: return true
                val matched = f.elements.filter { matchesTarget(it, call) }
                if (matched.isEmpty()) return true
                val dstName = call.targetLayerName.ifBlank { "AI Layer" }
                val dstIdx = ctx.findOrCreateLayer(dstName, call.layerRole, purpose = call.layerPurpose, characterOrObject = call.characterId, taskId = call.taskId)
                if (dstIdx == srcIdx) return true
                val ids = matched.map { it.id }.toSet()
                val srcFrames = src.frames.toMutableList()
                srcFrames[fi] = f.copy(elements = f.elements.filterNot { it.id in ids })
                ctx.replaceLayer(srcIdx, src.copy(frames = srcFrames))

                val dst = ctx.project.layers[dstIdx]
                val dstFrames = dst.frames.toMutableList()
                while (dstFrames.size <= fi) dstFrames.add(FrameData())
                dstFrames[fi] = dstFrames[fi].copy(elements = dstFrames[fi].elements + matched)
                val updatedDst = dst.copy(frames = dstFrames)
                ctx.replaceLayer(dstIdx, updatedDst)
                ctx.activeLayerIdx = dstIdx
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedDst, listOf(fi), ctx.project.frameCount, call.taskId)
                ctx.applied.add("Moved ${matched.size} element(s) from \"${src.name}\" → \"${dst.name}\"")
            }

            ArtistNativeToolKind.UNGROUP_ELEMENTS -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val f = target.frames.getOrNull(fi) ?: return true
                var count = 0
                val nextEls = f.elements.map { el ->
                    if (matchesTarget(el, call) && el.groupId != null) {
                        count++
                        el.copy(groupId = null)
                    } else el
                }
                if (count > 0) {
                    val frames = target.frames.toMutableList()
                    frames[fi] = f.copy(elements = nextEls)
                    ctx.replaceLayer(idx, target.copy(frames = frames))
                    ctx.applied.add("Ungrouped $count element(s)")
                }
            }

            ArtistNativeToolKind.ADD_ACTION_BURST -> {
                val preset = runCatching { ActionBurstPreset.valueOf(call.preset.uppercase()) }
                    .getOrDefault(ActionBurstPreset.RADIAL_SPEED)
                val primary = AiArtistNativeToolExecutor.parseHexColor(call.colorHex) ?: 0xFF16161DL
                val accent = AiArtistNativeToolExecutor.parseHexColor(call.secondaryHex) ?: 0xFFFFFFFFL
                val dur = (if (call.endFrameIndex >= fi) call.endFrameIndex - fi + 1 else 3).coerceIn(1, 8)
                val burst = ActionBurstEngine.generateBurstFrames(
                    preset = preset,
                    frameCount = dur,
                    intensity = call.intensity.coerceIn(0.2f, 1f),
                    colorArgb = primary,
                    accentColorArgb = accent,
                )
                val fullFrames = MutableList(ctx.project.frameCount.coerceAtLeast(1)) { FrameData() }
                burst.forEachIndexed { offset, bf ->
                    val tf = fi + offset
                    if (tf < fullFrames.size) fullFrames[tf] = bf
                }
                val desiredName = call.layerName.ifBlank { "FX ${preset.label}" }.take(28)
                val existing = AnimationTaskManager.findReusableLayer(
                    project = ctx.project,
                    task = ctx.task,
                    requestedLayerId = call.layerId,
                    requestedName = desiredName,
                    purpose = "FX",
                    role = "FX",
                    characterOrObject = call.characterId,
                )
                val fxIdx: Int
                val fxLayer: LayerData
                if (existing != null && !existing.isBackgroundFill) {
                    fxIdx = ctx.project.layers.indexOfFirst { it.id == existing.id }
                    val mergedFrames = existing.frames.toMutableList()
                    while (mergedFrames.size < fullFrames.size) mergedFrames.add(FrameData())
                    burst.forEachIndexed { offset, bf ->
                        val tf = fi + offset
                        if (tf < mergedFrames.size) mergedFrames[tf] = bf
                    }
                    fxLayer = existing.copy(frames = mergedFrames)
                    ctx.replaceLayer(fxIdx, fxLayer)
                } else {
                    fxLayer = LayerData(name = desiredName, frames = fullFrames)
                    ctx.project = ctx.project.copy(layers = ctx.project.layers + fxLayer)
                    fxIdx = ctx.project.layers.lastIndex
                    ctx.createdLayerIds.add(fxLayer.id)
                }
                ctx.activeLayerIdx = fxIdx
                ctx.affectedLayerIds.add(fxLayer.id)
                ctx.task = AnimationTaskManager.registerLayer(
                    task = ctx.task,
                    layer = fxLayer,
                    orderIndex = fxIdx,
                    frameCount = ctx.project.frameCount,
                    purpose = "FX",
                    role = "FX",
                    characterOrObject = call.characterId,
                    taskId = call.taskId,
                    isNewlyCreated = existing == null || existing.isBackgroundFill,
                )
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, fxLayer, fi until (fi + dur).coerceAtMost(fullFrames.size), ctx.project.frameCount, call.taskId)
                ctx.applied.add("${if (existing != null && !existing.isBackgroundFill) "Updated" else "Added"} ${preset.label} burst on F${fi + 1} (id=${fxLayer.id})")
            }

            ArtistNativeToolKind.ADD_TRANSITION -> {
                val preset = runCatching { TransitionPreset.valueOf(call.preset.uppercase()) }
                    .getOrDefault(TransitionPreset.FADE_IN)
                val dur = (if (call.endFrameIndex >= fi) call.endFrameIndex - fi + 1 else 5).coerceIn(2, 20)
                if (preset == TransitionPreset.IMPACT_SHAKE) {
                    val nextCam = TransitionEngine.generateImpactShakeKeyframes(
                        ctx.project.cameraKeyframes,
                        ctx.project.frameCount,
                        fi,
                        dur,
                        call.intensity.coerceIn(0.2f, 1f),
                    )
                    ctx.project = ctx.project.copy(cameraKeyframes = nextCam)
                    ctx.applied.add("Added Impact Camera Shake F${fi + 1}")
                } else {
                    val color = AiArtistNativeToolExecutor.parseHexColor(call.colorHex) ?: 0xFF0A0A10L
                    val generated = TransitionEngine.generateTransitionLayer(preset, ctx.project.frameCount, fi, dur, color)
                    val existingIdx = ctx.project.layers.indexOfFirst {
                        (call.layerId.isNotBlank() && it.id == call.layerId) ||
                            AnimationTaskManager.normalizeLayerKey(it.name) == AnimationTaskManager.normalizeLayerKey(generated.name)
                    }
                    val fxIdx: Int
                    val fx: LayerData
                    if (existingIdx >= 0) {
                        fxIdx = existingIdx
                        fx = generated.copy(id = ctx.project.layers[existingIdx].id)
                        ctx.replaceLayer(fxIdx, fx)
                    } else {
                        fx = generated
                        ctx.project = ctx.project.copy(layers = ctx.project.layers + fx)
                        fxIdx = ctx.project.layers.lastIndex
                        ctx.createdLayerIds.add(fx.id)
                    }
                    ctx.activeLayerIdx = fxIdx
                    ctx.affectedLayerIds.add(fx.id)
                    ctx.task = AnimationTaskManager.registerLayer(
                        task = ctx.task,
                        layer = fx,
                        orderIndex = fxIdx,
                        frameCount = ctx.project.frameCount,
                        purpose = "FX",
                        role = "FX",
                        taskId = call.taskId,
                        isNewlyCreated = existingIdx < 0,
                    )
                    ctx.applied.add("${if (existingIdx >= 0) "Updated" else "Added"} ${preset.label} transition F${fi + 1} (id=${fx.id})")
                }
            }

            ArtistNativeToolKind.SET_LAYER_FX -> {
                val spec = call.fx ?: return true
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val fxConfig = toLayerEffectConfig(spec, target.effects)
                val nextLayer = if (spec.asKeyframe) {
                    val easing = runCatching { KeyframeEasing.valueOf(call.easing.uppercase()) }
                        .getOrDefault(KeyframeEasing.SMOOTH)
                    target.copy(
                        effectKeyframes = CreativeEffectsEngine.upsertFxKeyframe(
                            target.effectKeyframes,
                            fi,
                            fxConfig,
                            easing,
                        )
                    )
                } else {
                    target.copy(effects = fxConfig)
                }
                ctx.replaceLayer(idx, nextLayer)
                ctx.applied.add("Applied FX Studio pass to \"${target.name}\"${if (spec.asKeyframe) " (KF F${fi + 1})" else ""}")
            }

            ArtistNativeToolKind.SET_FRAME_SETTINGS -> {
                var nextProj = ctx.project
                if (call.fps in 4..30) nextProj = nextProj.copy(fps = call.fps)
                if (call.frameCount in 1..60 && call.frameCount != nextProj.frameCount) {
                    val newCount = call.frameCount
                    val resized = nextProj.layers.map { l ->
                        val fList = l.frames.toMutableList()
                        while (fList.size < newCount) fList.add(FrameData())
                        l.copy(frames = fList.take(newCount))
                    }
                    nextProj = nextProj.copy(frameCount = newCount, layers = resized)
                }
                if (call.loopInFrame >= 0) nextProj = nextProj.copy(loopInFrame = call.loopInFrame.coerceIn(0, nextProj.frameCount - 1))
                if (call.loopOutFrame >= 0) nextProj = nextProj.copy(loopOutFrame = call.loopOutFrame.coerceIn(0, nextProj.frameCount - 1))
                val targetFrame = (if (call.frameIndex >= 0) call.frameIndex else ctx.frameIndex)
                    .coerceIn(0, (nextProj.frameCount - 1).coerceAtLeast(0))
                if (call.frameTag.isNotBlank() || call.frameLabel.isNotBlank() || call.holdCount > 0) {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val l = nextProj.layers.getOrNull(idx)
                    if (l != null && targetFrame < l.frames.size) {
                        val fl = l.frames.toMutableList()
                        val cur = fl[targetFrame]
                        val tag = runCatching { FrameTag.valueOf(call.frameTag.uppercase()) }.getOrNull() ?: cur.tag
                        fl[targetFrame] = cur.copy(
                            tag = tag,
                            label = call.frameLabel.ifBlank { cur.label }.take(18),
                            holdCount = if (call.holdCount in 1..12) call.holdCount else cur.holdCount,
                        )
                        val layers = nextProj.layers.toMutableList().apply { set(idx, l.copy(frames = fl)) }
                        nextProj = nextProj.copy(layers = layers)
                    }
                }
                ctx.project = nextProj
                if (call.frameIndex >= 0) ctx.requestedJumpToFrame = targetFrame
                ctx.applied.add("Updated timeline settings (F${targetFrame + 1}/${nextProj.frameCount}, ${nextProj.fps}fps)")
            }

            ArtistNativeToolKind.ADD_KEYFRAME -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val easing = runCatching { KeyframeEasing.valueOf(call.easing.uppercase()) }
                    .getOrDefault(KeyframeEasing.SMOOTH)
                val fl = target.frames.toMutableList()
                while (fl.size <= fi) fl.add(FrameData())
                val cur = fl[fi]
                fl[fi] = cur.copy(
                    tag = FrameTag.KEY,
                    label = call.frameLabel.ifBlank { call.assetName }.ifBlank { cur.label }.take(18),
                    keyframeEasing = easing,
                    transform = LayerTransform(
                        offsetX = call.offsetX,
                        offsetY = call.offsetY,
                        scale = cur.transform.scale,
                        scaleX = call.scaleX.coerceIn(0.2f, 3f),
                        scaleY = call.scaleY.coerceIn(0.2f, 3f),
                        rotationDeg = call.rotationDeg.coerceIn(-180f, 180f),
                    ),
                )
                ctx.replaceLayer(idx, target.copy(frames = fl))
                ctx.activeLayerIdx = idx
                ctx.requestedJumpToFrame = fi
                ctx.applied.add("Keyframed \"${target.name}\" (id=${target.id}) at F${fi + 1} (${easing.label})")
            }

            ArtistNativeToolKind.TWEEN_FRAMES -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val startIdx = fi
                val endIdx = (if (call.endFrameIndex > startIdx) call.endFrameIndex else startIdx + 2)
                    .coerceIn(startIdx + 1, (ctx.project.frameCount - 1).coerceAtLeast(startIdx + 1))
                val inBetweenCount = (endIdx - startIdx - 1).coerceIn(1, 12)
                val startF = target.frames.getOrNull(startIdx) ?: return true
                val endF = target.frames.getOrNull(endIdx) ?: return true
                val easing = runCatching { TweenEasing.valueOf(call.easing.uppercase()) }
                    .getOrDefault(TweenEasing.EASE_IN_OUT)
                val generated = TweenEngine.generateInBetweens(startF, endF, inBetweenCount, easing)
                val fl = target.frames.toMutableList()
                while (fl.size <= endIdx) fl.add(FrameData())
                generated.forEachIndexed { offset, frame ->
                    fl[startIdx + 1 + offset] = frame.copy(tag = FrameTag.INBETWEEN)
                }
                val updated = target.copy(frames = fl)
                ctx.replaceLayer(idx, updated)
                ctx.activeLayerIdx = idx
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updated, (startIdx + 1) until endIdx, ctx.project.frameCount, call.taskId)
                ctx.applied.add("Tweened ${generated.size} in-between(s) on \"${target.name}\" F${startIdx + 1}→F${endIdx + 1}")
            }

            ArtistNativeToolKind.COPY_FRAME_ELEMENTS -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                if (call.endFrameIndex < 0) {
                    val spread = LayerCleanupEngine.spreadFrameToAll(target, ctx.project.frameCount, fi)
                    ctx.replaceLayer(idx, spread)
                    ctx.activeLayerIdx = idx
                    ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, spread, spread.frames.indices, ctx.project.frameCount, call.taskId)
                    ctx.applied.add("Spread \"${target.name}\" F${fi + 1} across all frames")
                } else {
                    val srcF = target.frames.getOrNull(fi) ?: return true
                    val dstIdx = call.endFrameIndex.coerceIn(0, (ctx.project.frameCount - 1).coerceAtLeast(0))
                    val fl = target.frames.toMutableList()
                    while (fl.size <= dstIdx) fl.add(FrameData())
                    fl[dstIdx] = srcF.copy(
                        id = UUID.randomUUID().toString(),
                        elements = srcF.elements.map { it.copy(id = UUID.randomUUID().toString()) },
                    )
                    val updated = target.copy(frames = fl)
                    ctx.replaceLayer(idx, updated)
                    ctx.activeLayerIdx = idx
                    ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updated, listOf(dstIdx), ctx.project.frameCount, call.taskId)
                    ctx.applied.add("Copied \"${target.name}\" F${fi + 1} → F${dstIdx + 1}")
                }
            }

            ArtistNativeToolKind.APPLY_SQUASH_STRETCH -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val preset = runCatching { SquashStretchPreset.valueOf(call.preset.uppercase()) }
                    .getOrDefault(SquashStretchPreset.BOUNCE_SQUASH)
                val endF = (if (call.endFrameIndex >= fi) call.endFrameIndex else ctx.project.frameCount - 1)
                    .coerceIn(fi, (ctx.project.frameCount - 1).coerceAtLeast(fi))
                val updatedFrames = SquashStretchEngine.applyPresetToFrames(
                    target.frames,
                    fi,
                    endF,
                    preset,
                    call.intensity.coerceIn(0.2f, 1f),
                )
                ctx.replaceLayer(idx, target.copy(frames = updatedFrames))
                ctx.activeLayerIdx = idx
                ctx.applied.add("Applied ${preset.label} to \"${target.name}\" F${fi + 1}–F${endF + 1}")
            }

            ArtistNativeToolKind.ADD_CYCLE_GUIDE -> {
                val preset = runCatching { CyclePreset.valueOf(call.preset.uppercase()) }
                    .getOrDefault(CyclePreset.WALK)
                val color = AiArtistNativeToolExecutor.parseHexColor(call.colorHex) ?: 0xFF00D4FFL
                val frames = CycleGuideEngine.generateCycleFrames(
                    preset = preset,
                    frameCount = ctx.project.frameCount,
                    colorArgb = color,
                )
                val guideName = "Guide: ${preset.label}"
                val existingIdx = ctx.project.layers.indexOfFirst {
                    (call.layerId.isNotBlank() && it.id == call.layerId) ||
                        AnimationTaskManager.normalizeLayerKey(it.name) == AnimationTaskManager.normalizeLayerKey(guideName)
                }
                val guideIdx: Int
                val guideLayer: LayerData
                if (existingIdx >= 0) {
                    guideIdx = existingIdx
                    guideLayer = ctx.project.layers[existingIdx].copy(frames = frames, opacity = 0.6f)
                    ctx.replaceLayer(guideIdx, guideLayer)
                } else {
                    guideLayer = LayerData(name = guideName, frames = frames, opacity = 0.6f)
                    ctx.project = ctx.project.copy(layers = listOf(guideLayer) + ctx.project.layers)
                    guideIdx = 0
                    ctx.createdLayerIds.add(guideLayer.id)
                    ctx.activeLayerIdx = (ctx.activeLayerIdx + 1).coerceAtMost(ctx.project.layers.lastIndex)
                }
                ctx.affectedLayerIds.add(guideLayer.id)
                ctx.task = AnimationTaskManager.registerLayer(
                    task = ctx.task,
                    layer = guideLayer,
                    orderIndex = guideIdx,
                    frameCount = ctx.project.frameCount,
                    purpose = "GUIDE",
                    role = "SKETCH",
                    taskId = call.taskId,
                    isNewlyCreated = existingIdx < 0,
                )
                ctx.applied.add("${if (existingIdx >= 0) "Updated" else "Added"} ${preset.label} cycle mannequin guide (id=${guideLayer.id})")
            }

            ArtistNativeToolKind.BRIDGE_LOOP -> {
                val bridges = (if (call.frameCount in 1..4) call.frameCount else 2)
                val scoreBefore = LoopCheckerEngine.evaluateLoopSeam(ctx.project).scorePercent
                ctx.project = LoopCheckerEngine.bridgeLoop(ctx.project, bridges)
                ctx.applied.add("Bridged loop seam (+$bridges frames, was $scoreBefore%)")
            }

            ArtistNativeToolKind.SET_STORYBOARD_MARKERS -> {
                val palette = listOf(0xFFFF1F71L, 0xFF00D4FFL, 0xFFFFD166L, 0xFF4ADE80L)
                val incoming = call.markerLabels.mapIndexedNotNull { i, label ->
                    val clean = label.trim().take(24)
                    if (clean.isEmpty()) null
                    else {
                        val mf = call.markerFrames.getOrNull(i)?.coerceIn(0, (ctx.project.frameCount - 1).coerceAtLeast(0))
                            ?: ((i * ctx.project.frameCount) / call.markerLabels.size.coerceAtLeast(1))
                        SceneMarker(frameIndex = mf, name = clean, colorArgb = palette[i % palette.size])
                    }
                }
                if (incoming.isNotEmpty()) {
                    val replaceFrames = incoming.map { it.frameIndex }.toSet()
                    ctx.project = ctx.project.copy(
                        sceneMarkers = (ctx.project.sceneMarkers.filterNot { it.frameIndex in replaceFrames } + incoming)
                            .sortedBy { it.frameIndex }
                    )
                    ctx.applied.add("Placed ${incoming.size} storyboard marker(s)")
                }
            }

            ArtistNativeToolKind.ADD_SCENE -> {
                val name = call.sceneName.ifBlank { call.assetName }.ifBlank { "Scene ${ctx.project.totalSceneCount + 1}" }.take(28)
                val fCount = if (call.frameCount in 4..30) call.frameCount else ctx.project.frameCount.coerceIn(6, 16)
                val fps = if (call.fps in 4..30) call.fps else ctx.project.fps
                val bg = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.colorHex.ifBlank { call.gradientBottomHex }) ?: ctx.project.backgroundColorArgb
                val trFrames = if (call.durationFrames > 0) call.durationFrames.coerceIn(1, 24) else 4
                runCatching { SceneTransition.valueOf(call.transition.uppercase(java.util.Locale.ROOT)) }.getOrNull()?.let { tr ->
                    ctx.project = ctx.project.updateSceneTransition(ctx.project.activeSceneIndex, tr, trFrames)
                }
                ctx.project = ctx.project.addScene(name, fCount, fps, bg, call.copyBg)
                ctx.activeLayerIdx = ctx.project.layers.lastIndex.coerceAtLeast(0)
                ctx.requestedJumpToFrame = 0
                ctx.applied.add("Added scene \"$name\" ($fCount frames)")
            }

            ArtistNativeToolKind.SWITCH_SCENE -> {
                val idx = call.sceneIndex.coerceIn(0, (ctx.project.totalSceneCount - 1).coerceAtLeast(0))
                ctx.project = ctx.project.switchToScene(idx)
                ctx.activeLayerIdx = ctx.project.layers.lastIndex.coerceAtLeast(0)
                ctx.requestedJumpToFrame = 0
                ctx.applied.add("Switched to scene ${idx + 1} (\"${ctx.project.activeSceneName}\")")
            }

            ArtistNativeToolKind.SET_CAMERA_KEYFRAME -> {
                val kf = CameraKeyframe(
                    frameIndex = fi,
                    centerX = call.cameraCenterX.coerceIn(0.05f, 0.95f),
                    centerY = call.cameraCenterY.coerceIn(0.05f, 0.95f),
                    zoom = call.cameraZoom.coerceIn(1f, 3f),
                    rotationDeg = call.rotationDeg.coerceIn(-45f, 45f),
                )
                val next = (ctx.project.cameraKeyframes.filterNot { it.frameIndex == fi } + kf)
                    .sortedBy { it.frameIndex }
                ctx.project = ctx.project.copy(cameraKeyframes = next)
                ctx.applied.add("Set camera KF at F${fi + 1} (zoom=${"%.2f".format(kf.zoom)}x)")
            }

            ArtistNativeToolKind.SET_LAYER_RIG -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val target = ctx.project.layers.getOrNull(idx) ?: return true
                val rig = LayerRigConfig(
                    enabled = true,
                    pivotX = call.rigPivotX.coerceIn(0.05f, 0.95f),
                    pivotY = call.rigPivotY.coerceIn(0.05f, 0.95f),
                    jointX = call.rigJointX.coerceIn(0.05f, 0.95f),
                    jointY = call.rigJointY.coerceIn(0.05f, 0.95f),
                    swingStartDeg = call.rigSwingStartDeg.coerceIn(-120f, 120f),
                    swingEndDeg = call.rigSwingEndDeg.coerceIn(-120f, 120f),
                )
                val updated = if (call.bakeRigSwing) {
                    val mutableFrames = target.frames.toMutableList()
                    while (mutableFrames.size < ctx.project.frameCount) mutableFrames.add(FrameData())
                    val baked = RigEngine.bakeSwingAnimation(
                        frames = mutableFrames,
                        rig = rig,
                        startFrame = fi,
                        endFrame = (if (call.endFrameIndex >= fi) call.endFrameIndex else ctx.project.frameCount - 1)
                            .coerceIn(fi, (mutableFrames.lastIndex).coerceAtLeast(fi)),
                    )
                    target.copy(rigConfig = rig, frames = baked)
                } else {
                    target.copy(rigConfig = rig)
                }
                ctx.replaceLayer(idx, updated)
                if (call.bakeRigSwing) {
                    val endF = (if (call.endFrameIndex >= fi) call.endFrameIndex else ctx.project.frameCount - 1).coerceIn(fi, (updated.frames.lastIndex).coerceAtLeast(fi))
                    ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updated, fi..endF, ctx.project.frameCount, call.taskId)
                }
                ctx.applied.add("Configured rig on \"${target.name}\" (id=${target.id})${if (call.bakeRigSwing) " & baked swing" else ""}")
            }

            ArtistNativeToolKind.SET_STUDIO_GUIDES -> {
                var p = ctx.project
                if (call.guideMode.isNotBlank()) {
                    runCatching { GuideMode.valueOf(call.guideMode.uppercase()) }.getOrNull()?.let {
                        p = p.copy(guideConfig = p.guideConfig.copy(mode = it))
                    }
                }
                if (call.modelSheetPreset.isNotBlank()) {
                    runCatching { ModelSheetPreset.valueOf(call.modelSheetPreset.uppercase()) }.getOrNull()?.let {
                        p = p.copy(modelSheetPreset = it)
                    }
                }
                if (call.symmetryMode.isNotBlank()) {
                    runCatching { SymmetryMode.valueOf(call.symmetryMode.uppercase()) }.getOrNull()?.let {
                        p = p.copy(symmetryMode = it)
                    }
                }
                if (call.onionSkinEnabled != null) {
                    p = p.copy(onionSkin = p.onionSkin.copy(enabled = call.onionSkinEnabled))
                }
                ctx.project = p
                ctx.applied.add("Updated guides/symmetry/onion-skin")
            }

            ArtistNativeToolKind.SAVE_TO_ASSET_LIBRARY -> {
                val explicitEls = call.elements.mapNotNull { AiArtistNativeToolExecutor.toNativeStrokeElement(it) }
                val els: List<StrokeElement> = when {
                    explicitEls.isNotEmpty() -> explicitEls
                    call.targetLabel.isNotBlank() || call.groupTag.isNotBlank() -> {
                        val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                        val f = ctx.project.layers.getOrNull(idx)?.frames?.getOrNull(fi)
                        f?.elements?.filter { matchesTarget(it, call) }.orEmpty()
                    }
                    ctx.selectedIds.isNotEmpty() -> {
                        ctx.project.layers.flatMap { l ->
                            l.frames.getOrNull(fi)?.elements?.filter { it.id in ctx.selectedIds }.orEmpty()
                        }
                    }
                    else -> {
                        val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                        val target = ctx.project.layers.getOrNull(idx)
                        val f = target?.frames?.getOrNull(fi)?.takeIf { it.elements.isNotEmpty() }
                            ?: target?.frames?.firstOrNull { it.elements.isNotEmpty() }
                        f?.elements?.filter { !it.isHidden && !it.isEraser }.orEmpty()
                    }
                }
                if (els.isEmpty()) {
                    ctx.errors.add("No elements found to save as asset")
                    return true
                }
                val fallbackName = ctx.project.layers.getOrNull(ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId))?.name ?: "Saved Asset"
                val sym = SymbolItem(
                    name = call.assetName.ifBlank { call.layerName.ifBlank { fallbackName } }.take(24),
                    elements = els.map { it.copy(id = UUID.randomUUID().toString()) },
                    folder = call.assetFolder.take(24),
                    tags = call.assetTags.take(48),
                )
                ctx.newSymbols.add(sym)
                ctx.applied.add("Saved asset \"${sym.name}\" (${els.size} elements)")
            }

            ArtistNativeToolKind.PLACE_ASSET_SYMBOL -> {
                val query = call.assetName.ifBlank { call.prompt }.trim()
                val sym = (ctx.editorContext.availableSymbols + ctx.availableSymbols + ctx.newSymbols).firstOrNull {
                    it.name.equals(query, ignoreCase = true)
                } ?: (ctx.editorContext.availableSymbols + ctx.availableSymbols + ctx.newSymbols).firstOrNull {
                    query.isNotEmpty() && it.name.contains(query, ignoreCase = true)
                }
                if (sym == null || sym.elements.isEmpty()) {
                    ctx.errors.add("Asset \"$query\" not found in library")
                    return true
                }
                val dstIdx = if (call.layerName.isNotBlank() || call.layerId.isNotBlank()) {
                    ctx.findOrCreateLayer(call.layerName, call.layerRole, call.layerId, call.layerPurpose, call.characterId, call.taskId)
                } else ctx.activeLayerIdx
                val dst = ctx.project.layers.getOrNull(dstIdx) ?: return true
                val sx = call.scaleX.coerceIn(0.2f, 2.5f)
                val sy = call.scaleY.coerceIn(0.2f, 2.5f)
                val targetCx = call.cameraCenterX + call.offsetX
                val targetCy = call.cameraCenterY + call.offsetY
                var sumX = 0f; var sumY = 0f; var count = 0
                sym.elements.forEach { el -> el.points.forEach { p -> sumX += p.x; sumY += p.y; count++ } }
                val origCx = if (count > 0) sumX / count else 0.5f
                val origCy = if (count > 0) sumY / count else 0.5f
                val placed = sym.elements.map { el ->
                    el.copy(
                        id = UUID.randomUUID().toString(),
                        points = el.points.map { p ->
                            p.mapCoordinates { px, py ->
                                (targetCx + (px - origCx) * sx).coerceIn(0.01f, 0.99f) to
                                    (targetCy + (py - origCy) * sy).coerceIn(0.01f, 0.99f)
                            }
                        },
                    )
                }
                val fl = dst.frames.toMutableList()
                while (fl.size < ctx.project.frameCount) fl.add(FrameData())
                val targetFrames = if (call.applyToAllFrames) fl.indices.toList() else listOf(fi)
                targetFrames.forEach { idx ->
                    while (fl.size <= idx) fl.add(FrameData())
                    val cloned = placed.map { it.copy(id = UUID.randomUUID().toString()) }
                    ctx.createdElementIds.addAll(cloned.map { it.id })
                    fl[idx] = fl[idx].copy(elements = fl[idx].elements + cloned)
                }
                val updatedDst = dst.copy(frames = fl)
                ctx.replaceLayer(dstIdx, updatedDst)
                ctx.activeLayerIdx = dstIdx
                ctx.elementsAdded += placed.size
                ctx.affectedLayerIds.add(updatedDst.id)
                ctx.affectedFrameIndices.addAll(targetFrames)
                ctx.task = ctx.task.copy(aiAuthoredElementIds = ctx.task.aiAuthoredElementIds + ctx.createdElementIds)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedDst, targetFrames, ctx.project.frameCount, call.taskId)
                ctx.applied.add("Placed asset \"${sym.name}\" on \"${dst.name}\" (id=${dst.id})")
            }

            ArtistNativeToolKind.UNDO_LAST_STEP -> {
                ctx.requestedUndo = true
                ctx.applied.add("Requested undo of last step")
            }

            ArtistNativeToolKind.EXPORT_PROJECT -> {
                ctx.requestedExportFormat = call.preset.ifBlank { "MP4" }.uppercase()
                ctx.applied.add("Requested ${ctx.requestedExportFormat} export")
            }

            else -> {
                if (AiArtistSceneAndPropOps.execute(ctx, call, fi)) return true
                return AiArtistRoadmapToolOps.execute(ctx, call, fi, matchesTarget)
            }
        }
        return true
    }

    private fun toLayerEffectConfig(spec: ArtistFxSpec, base: LayerEffectConfig): LayerEffectConfig {
        val enhance = runCatching { EnhancePreset.valueOf(spec.enhancePreset.uppercase()) }
            .getOrNull() ?: base.enhancePreset
        val disp = runCatching { DispersionStyle.valueOf(spec.dispersionStyle.uppercase()) }
            .getOrNull() ?: base.dispersionStyle
        val refl = runCatching { ReflectionMode.valueOf(spec.reflectionMode.uppercase()) }
            .getOrNull() ?: base.reflectionMode
        return base.copy(
            brightness = spec.brightness.coerceIn(-100f, 100f),
            contrast = spec.contrast.coerceIn(0.2f, 2.2f),
            clarity = spec.clarity.coerceIn(-100f, 100f),
            saturation = spec.saturation.coerceIn(0f, 2.2f),
            shadows = spec.shadows.coerceIn(-100f, 100f),
            highlights = spec.highlights.coerceIn(-100f, 100f),
            temperature = spec.temperature.coerceIn(-100f, 100f),
            hueShiftDeg = spec.hueShiftDeg.coerceIn(-180f, 180f),
            enhancePreset = enhance,
            enhanceStrength = spec.enhanceStrength.coerceIn(0f, 1f),
            glowRadius = spec.glowRadius.coerceIn(0f, 24f),
            glowColorArgb = AiArtistNativeToolExecutor.parseHexColor(spec.glowColorHex) ?: base.glowColorArgb,
            shadowOffsetX = spec.shadowOffsetX.coerceIn(-0.08f, 0.08f),
            shadowOffsetY = spec.shadowOffsetY.coerceIn(-0.08f, 0.08f),
            shadowBlur = spec.shadowBlur.coerceIn(0f, 24f),
            shadowColorArgb = AiArtistNativeToolExecutor.parseHexColor(spec.shadowColorHex) ?: base.shadowColorArgb,
            perspectiveTiltX = spec.perspectiveTiltX.coerceIn(-1f, 1f),
            perspectiveTiltY = spec.perspectiveTiltY.coerceIn(-1f, 1f),
            skewXDeg = spec.skewXDeg.coerceIn(-45f, 45f),
            skewYDeg = spec.skewYDeg.coerceIn(-45f, 45f),
            dispersionAmount = spec.dispersionAmount.coerceIn(0f, 1f),
            dispersionSpread = spec.dispersionSpread.coerceIn(0f, 1f),
            dispersionAngleDeg = spec.dispersionAngleDeg.coerceIn(0f, 360f),
            dispersionSize = spec.dispersionSize.coerceIn(0.4f, 2.2f),
            dispersionStyle = disp,
            reflectionMode = refl,
            reflectionOpacity = spec.reflectionOpacity.coerceIn(0f, 1f),
            reflectionFade = spec.reflectionFade.coerceIn(0.2f, 1f),
            reflectionGap = spec.reflectionGap.coerceIn(-0.2f, 0.2f),
            reflectionBlur = spec.reflectionBlur.coerceIn(0f, 18f),
            reflectionRipple = spec.reflectionRipple.coerceIn(0f, 1f),
            vignette = spec.vignette.coerceIn(0f, 1f),
            chromaticShift = spec.chromaticShift.coerceIn(0f, 1f),
            pixelate = spec.pixelate.coerceIn(0f, 1f),
        )
    }

    private fun shiftColor(argb: Long, hueDeg: Float, satMult: Float, brightDelta: Float): Long {
        val alpha = ((argb shr 24) and 0xFF).toInt()
        val hsv = FloatArray(3)
        Color.colorToHSV(argb.toInt(), hsv)
        hsv[0] = ((hsv[0] + hueDeg) % 360f + 360f) % 360f
        hsv[1] = (hsv[1] * satMult.coerceIn(0f, 2.5f)).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] + brightDelta.coerceIn(-1f, 1f)).coerceIn(0f, 1f)
        return Color.HSVToColor(alpha, hsv).toLong() and 0xFFFFFFFFL
    }
}
