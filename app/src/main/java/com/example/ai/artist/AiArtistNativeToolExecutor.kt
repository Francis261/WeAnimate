package com.example.ai.artist

import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.CelShadeMode
import com.example.data.model.FrameData
import com.example.data.model.GradientStyle
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LetterboxPreset
import com.example.data.model.NormalizedPoint
import com.example.data.model.ParticlePreset
import com.example.data.model.ProjectData
import com.example.data.model.SafeZoneMode
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.engine.CelShadeEngine
import com.example.engine.LayerCleanupEngine
import com.example.engine.ParticleFxEngine
import com.example.engine.StrokeCleanupEngine
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

data class NativeArtistExecOutcome(
    val updatedProject: ProjectData,
    val updatedTask: ArtistTaskState,
    val activeLayerIndex: Int,
    val appliedOps: List<String>,
    val skippedDuplicates: Int,
    val nextInspection: ArtistInspectionRequest? = null,
    val pendingConfirmation: ArtistPendingConfirmation? = null,
    val newPalette: Pair<String, List<Long>>? = null,
    val newSymbols: List<SymbolItem> = emptyList(),
    val requestedJumpToFrame: Int? = null,
    val requestedUndo: Boolean = false,
    val requestedExportFormat: String? = null,
    val elementsAddedCount: Int = 0,
    val errors: List<String> = emptyList(),
    val schemaVersion: Int = DRAWING_OP_SCHEMA_VERSION,
    val opResults: List<DrawingOpResult> = emptyList(),
    val createdLayerIds: Set<String> = emptySet(),
    val createdElementIds: Set<String> = emptySet(),
    val affectedLayerIds: Set<String> = emptySet(),
    val affectedFrameIndices: Set<Int> = emptySet(),
    val newPalettes: List<Pair<String, List<Long>>> = emptyList(),
    val mediaRequestsToGenerate: List<AiMediaRequest> = emptyList(),
    val requestedReviewVideo: com.example.ai.AiVideoReviewRequest? = null,
    val selectedElementIds: Set<String>? = null,
    val selectedLassoPolygon: List<NormalizedPoint>? = null,
    val copiedElements: List<StrokeElement>? = null,
    val brushUpdate: AiBrushStateUpdate? = null,
    val colorUpdate: AiColorStateUpdate? = null,
    val playbackCommand: AiPlaybackCommand? = null,
)

/**
 * Native Studio Drawing Engine executor operating directly on WeAnimate's real
 * [ProjectData], [LayerData], and [StrokeElement] document model so every stroke,
 * curve, gradient, layer, group, and FX pass created by the AI remains 100% editable.
 */
object AiArtistNativeToolExecutor {

    /**
     * Canvas size assumed when the model answers in pixel coordinates instead of the
     * documented normalized [0..1] space.
     */
    const val ASSUMED_PIXEL_CANVAS_SIZE = 1024f

    fun executeBatch(
        initialProject: ProjectData,
        initialTask: ArtistTaskState,
        frameIndex: Int,
        initialActiveLayerIndex: Int,
        calls: List<ArtistNativeToolCall>,
        userConfirmedDestructive: Boolean = false,
        availableSymbols: List<SymbolItem> = emptyList(),
        editorContext: AiToolEditorContext = AiToolEditorContext(availableSymbols = availableSymbols),
    ): NativeArtistExecOutcome {
        val mergedSymbols = (editorContext.availableSymbols + availableSymbols).distinctBy { it.id }
        val ctx = ArtistExecContext(
            project = initialProject,
            task = initialTask,
            activeLayerIdx = initialActiveLayerIndex.coerceIn(0, (initialProject.layers.size - 1).coerceAtLeast(0)),
            frameIndex = frameIndex.coerceIn(0, (initialProject.frameCount - 1).coerceAtLeast(0)),
            availableSymbols = mergedSymbols,
            userConfirmedDestructive = userConfirmedDestructive,
            editorContext = editorContext.copy(availableSymbols = mergedSymbols),
        )
        var skippedDuplicates = 0
        var nextInspection: ArtistInspectionRequest? = null
        var newPalette: Pair<String, List<Long>>? = null
        val activeStageId = ctx.task.currentStage?.id ?: "default"

        fun applyLayerFlags(base: LayerData, call: ArtistNativeToolCall): LayerData {
            var next = base
            if (call.opacity in 0.05f..1f) next = next.copy(opacity = call.opacity)
            if (call.blendMode.isNotBlank()) {
                runCatching { LayerBlendMode.valueOf(call.blendMode.uppercase()) }.getOrNull()?.let {
                    next = next.copy(blendMode = it)
                }
            }
            if (call.clipToBelow != null) next = next.copy(clipToLayerBelow = call.clipToBelow)
            if (call.alphaLock != null) next = next.copy(alphaLock = call.alphaLock)
            if (call.locked != null) next = next.copy(isLocked = call.locked)
            if (call.visible != null) next = next.copy(isVisible = call.visible)
            if (call.parallaxDepth in 0f..3f) next = next.copy(parallaxDepth = call.parallaxDepth)
            if (call.trimStartFrame >= 0) next = next.copy(trimStartFrame = call.trimStartFrame.coerceIn(0, (ctx.project.frameCount - 1).coerceAtLeast(0)))
            if (call.trimEndFrame >= 0) next = next.copy(trimEndFrame = call.trimEndFrame.coerceIn(0, (ctx.project.frameCount - 1).coerceAtLeast(0)))
            if (call.targetLayerName.isNotBlank() && call.tool in setOf(ArtistNativeToolKind.CREATE_LAYER, ArtistNativeToolKind.SET_LAYER_PROPS)) {
                ctx.project.layers.firstOrNull { it.name.equals(call.targetLayerName.trim(), ignoreCase = true) }?.let { parent ->
                    if (parent.id != next.id) next = next.copy(parentLayerId = parent.id)
                }
            }
            if (call.trackerTagName.isNotBlank()) {
                ctx.ensureTrackerTag(call.trackerTagName)?.let { next = next.copy(trackerTagId = it) }
            }
            return next
        }

        for (call in calls) {
            val opId = call.operationId.ifBlank { UUID.randomUUID().toString() }
            val fi = (if (call.frameIndex >= 0) call.frameIndex else ctx.frameIndex)
                .coerceIn(0, (ctx.project.frameCount - 1).coerceAtLeast(0))
            val validation = DrawingOpValidator.validateCall(call, ctx.project)
            if (!validation.isValid) {
                ctx.errors.addAll(validation.errors)
                ctx.opResults.add(
                    DrawingOpResult(
                        operationId = opId,
                        tool = call.tool,
                        status = DrawingOpStatus.VALIDATION_ERROR,
                        summary = validation.errors.firstOrNull() ?: "Validation failed",
                        warnings = validation.warnings,
                        errors = validation.errors,
                    )
                )
                continue
            }
            val isIdempotentTool = call.tool in setOf(
                ArtistNativeToolKind.CREATE_LAYER,
                ArtistNativeToolKind.DRAW_ELEMENTS,
                ArtistNativeToolKind.ADD_CEL_SHADE,
                ArtistNativeToolKind.ADD_PARTICLES,
                ArtistNativeToolKind.ADD_ACTION_BURST,
                ArtistNativeToolKind.ADD_TRANSITION,
                ArtistNativeToolKind.ADD_CYCLE_GUIDE,
                ArtistNativeToolKind.PAINT_ANIME_BACKDROP,
                ArtistNativeToolKind.PLACE_STUDIO_PROP,
                ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT,
                ArtistNativeToolKind.SET_SCENE_LIGHTING,
                ArtistNativeToolKind.CREATE_MODEL_SHEET,
                ArtistNativeToolKind.CREATE_PRODUCTION,
                ArtistNativeToolKind.FLOOD_FILL,
                ArtistNativeToolKind.ADD_TEXT,
                ArtistNativeToolKind.DUPLICATE_LAYER,
                ArtistNativeToolKind.CREATE_SMEAR_FRAME,
            )
            val opSig = if (call.operationId.isNotBlank()) {
                "op:${call.operationId}"
            } else {
                AiArtistWorkingMemory.computeOpSignature("$activeStageId:F$fi", call)
            }
            if (opSig in ctx.task.declinedOpSignatures) {
                skippedDuplicates++
                ctx.applied.add("Skipped ${call.tool.name} (declined by user — human artwork preserved)")
                ctx.opResults.add(
                    DrawingOpResult(
                        operationId = opId,
                        tool = call.tool,
                        status = DrawingOpStatus.SKIPPED_DUPLICATE,
                        affectedLayerIds = listOfNotNull(call.layerId.takeIf { it.isNotBlank() }),
                        affectedFrameIndices = listOf(fi),
                        summary = "Skipped — user declined modifying human artwork",
                        warnings = validation.warnings,
                    )
                )
                continue
            }
            if (isIdempotentTool) {
                val priorOp = AnimationTaskManager.findCompletedOperation(ctx.task, call.operationId, opSig)
                val alreadyExecutedSig = opSig in ctx.task.executedOpSignatures
                if (priorOp != null || alreadyExecutedSig) {
                    val existingReturnedId = priorOp?.returnedLayerId.orEmpty()
                    if (existingReturnedId.isNotBlank()) {
                        val existingIdx = ctx.project.layers.indexOfFirst { it.id == existingReturnedId }
                        if (existingIdx >= 0) {
                            ctx.activeLayerIdx = existingIdx
                            ctx.task = ctx.task.copy(activeLayerId = existingReturnedId)
                        }
                    }
                    skippedDuplicates++
                    ctx.opResults.add(
                        DrawingOpResult(
                            operationId = opId,
                            tool = call.tool,
                            status = DrawingOpStatus.SKIPPED_DUPLICATE,
                            affectedLayerIds = listOfNotNull(existingReturnedId.takeIf { it.isNotBlank() }),
                            affectedFrameIndices = listOf(fi),
                            summary = "Skipped duplicate operation (idempotent)",
                            warnings = validation.warnings,
                        )
                    )
                    continue
                }
            }
            val appliedBefore = ctx.applied.size
            val errorsBefore = ctx.errors.size
            val createdElsBefore = ctx.createdElementIds.size
            val createdLayersBefore = ctx.createdLayerIds.size
            ctx.affectedFrameIndices.add(fi)

            when (call.tool) {
                ArtistNativeToolKind.CREATE_LAYER -> {
                    val name = call.layerName.ifBlank { ctx.task.currentStage?.targetLayerName ?: "AI Layer" }
                    val beforeCount = ctx.project.layers.size
                    val idx = ctx.findOrCreateLayer(
                        name = name,
                        role = call.layerRole,
                        layerId = call.layerId,
                        purpose = call.layerPurpose,
                        characterOrObject = call.characterId,
                        taskId = call.taskId,
                    )
                    val layer = applyLayerFlags(ctx.project.layers[idx], call)
                    ctx.replaceLayer(idx, layer)
                    ctx.activeLayerIdx = idx
                    ctx.task = AnimationTaskManager.registerLayer(
                        task = ctx.task,
                        layer = layer,
                        orderIndex = idx,
                        frameCount = ctx.project.frameCount,
                        purpose = call.layerPurpose,
                        role = call.layerRole,
                        characterOrObject = call.characterId,
                        taskId = call.taskId,
                        isNewlyCreated = ctx.project.layers.size > beforeCount,
                    )
                    val verb = if (ctx.project.layers.size > beforeCount) "Created" else "Reused"
                    ctx.applied.add("$verb layer \"${layer.name}\" (id=${layer.id})")
                }

                ArtistNativeToolKind.SELECT_LAYER -> {
                    val target = AnimationTaskManager.findReusableLayer(
                        project = ctx.project,
                        task = ctx.task,
                        requestedLayerId = call.layerId,
                        requestedName = call.layerName,
                        purpose = call.layerPurpose,
                        role = call.layerRole,
                        characterOrObject = call.characterId,
                    )
                    val idx = target?.let { t -> ctx.project.layers.indexOfFirst { it.id == t.id } } ?: -1
                    if (idx >= 0 && target != null) {
                        ctx.activeLayerIdx = idx
                        ctx.task = ctx.task.copy(activeLayerId = target.id)
                        ctx.applied.add("Selected layer \"${target.name}\" (id=${target.id})")
                    } else {
                        ctx.errors.add("Layer \"${call.layerId.ifBlank { call.layerName }}\" not found")
                    }
                }

                ArtistNativeToolKind.SET_LAYER_PROPS -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx)
                    if (target != null) {
                        val next = applyLayerFlags(target, call)
                        ctx.replaceLayer(idx, next)
                        if (call.layerIndex in ctx.project.layers.indices && call.layerIndex != idx) {
                            val list = ctx.project.layers.toMutableList()
                            val moved = list.removeAt(idx)
                            list.add(call.layerIndex, moved)
                            ctx.project = ctx.project.copy(layers = list)
                            ctx.activeLayerIdx = call.layerIndex
                        }
                        ctx.applied.add("Updated \"${next.name}\" props")
                    }
                }

                ArtistNativeToolKind.CLEAR_LAYER -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val hasContent = target.frames.getOrNull(fi)?.elements?.isNotEmpty() == true
                    val isUserLayer = target.id !in ctx.task.aiAuthoredLayerIds
                    if (isUserLayer && hasContent && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Clear existing layer?",
                            detail = "The AI wants to clear \"${target.name}\", which contains your existing artwork.",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
                            opSignature = opSig,
                            affectedLayerId = target.id,
                        )
                        break
                    }
                    val frames = target.frames.toMutableList()
                    while (frames.size <= fi) frames.add(FrameData())
                    frames[fi] = frames[fi].copy(elements = emptyList())
                    val updated = target.copy(frames = frames)
                    ctx.replaceLayer(idx, updated)
                    val (reconAfterClear, _) = AnimationTaskManager.reconcile(ctx.task, ctx.project, ctx.task.projectRevision)
                    ctx.task = reconAfterClear
                    ctx.applied.add("Cleared \"${target.name}\" on F${fi + 1}")
                }

                ArtistNativeToolKind.SET_BACKGROUND -> {
                    val topColor = parseHexColor(call.colorHex)
                    val bottomColor = parseHexColor(call.gradientBottomHex.ifBlank { call.secondaryHex })
                    if (topColor != null) {
                        if (bottomColor != null && bottomColor != topColor) {
                            val bgIdx = ctx.project.layers.indexOfFirst {
                                (call.layerId.isNotBlank() && it.id == call.layerId) || it.isBackgroundFill
                            }
                            val bgName = call.layerName.ifBlank { "AI Sky / BG" }.take(28)
                            val gradLayer = if (bgIdx >= 0) {
                                ctx.project.layers[bgIdx].copy(
                                    name = bgName,
                                    isBackgroundFill = true,
                                    backgroundGradientTopArgb = topColor,
                                    backgroundGradientBottomArgb = bottomColor,
                                )
                            } else {
                                LayerData(
                                    name = bgName,
                                    frames = List(ctx.project.frameCount.coerceAtLeast(1)) { FrameData() },
                                    isBackgroundFill = true,
                                    backgroundGradientTopArgb = topColor,
                                    backgroundGradientBottomArgb = bottomColor,
                                )
                            }
                            val targetBgIdx = if (bgIdx >= 0) bgIdx else 0
                            ctx.project = if (bgIdx >= 0) {
                                replaceLayer(ctx.project, bgIdx, gradLayer)
                            } else {
                                ctx.project.copy(backgroundColorArgb = topColor, layers = listOf(gradLayer) + ctx.project.layers)
                            }
                            if (bgIdx < 0) {
                                ctx.activeLayerIdx = (ctx.activeLayerIdx + 1).coerceAtMost(ctx.project.layers.lastIndex)
                                ctx.createdLayerIds.add(gradLayer.id)
                            }
                            ctx.affectedLayerIds.add(gradLayer.id)
                            ctx.task = AnimationTaskManager.registerLayer(
                                task = ctx.task,
                                layer = gradLayer,
                                orderIndex = targetBgIdx,
                                frameCount = ctx.project.frameCount,
                                purpose = "BACKGROUND",
                                role = "BACKGROUND",
                                taskId = call.taskId,
                                isNewlyCreated = bgIdx < 0,
                            )
                            ctx.applied.add("Set gradient background ${call.colorHex} → ${call.gradientBottomHex.ifBlank { call.secondaryHex }}")
                        } else {
                            ctx.project = ctx.project.copy(backgroundColorArgb = topColor)
                            ctx.applied.add("Set background ${call.colorHex}")
                        }
                    }
                }

                ArtistNativeToolKind.SET_PALETTE -> {
                    val colors = call.hexColors.mapNotNull(::parseHexColor).take(8)
                    if (colors.isNotEmpty()) {
                        val palName = call.assetName.ifBlank { call.layerName.ifBlank { "AI Artist Palette" } }.take(28)
                        val entry = palName to colors
                        newPalette = entry
                        ctx.newPalettes.add(entry)
                        ctx.task = ctx.task.copy(paletteHexes = call.hexColors.take(8))
                        ctx.applied.add("Applied ${colors.size}-color palette")
                    }
                }

                ArtistNativeToolKind.DRAW_ELEMENTS -> {
                    if (call.elements.isEmpty()) continue
                    val rawTargetName = call.layerName.ifBlank { ctx.project.layers.getOrNull(ctx.activeLayerIdx)?.name ?: "AI Layer" }
                    val activeStage = ctx.task.stages.getOrNull(ctx.task.activeStageIndex)
                    val (safeTargetName, redirectNote) = AiArtistStageIntegrityGuard.resolveSafeDrawLayerName(
                        requestedLayerName = rawTargetName,
                        elements = call.elements,
                        stageTitle = activeStage?.title.orEmpty(),
                        stageRole = activeStage?.layerRole,
                    )
                    val wasRedirected = redirectNote != null && safeTargetName != rawTargetName
                    val targetName = safeTargetName
                    val effectiveLayerId = if (wasRedirected) "" else call.layerId
                    val effectiveRequestedName = if (wasRedirected) safeTargetName else call.layerName
                    if (redirectNote != null) ctx.applied.add(redirectNote)
                    val existingMatch = AnimationTaskManager.findReusableLayer(
                        project = ctx.project,
                        task = ctx.task,
                        requestedLayerId = effectiveLayerId,
                        requestedName = effectiveRequestedName,
                        purpose = if (wasRedirected) "" else call.layerPurpose,
                        role = if (wasRedirected) "" else call.layerRole,
                        characterOrObject = call.characterId,
                    )
                    if (existingMatch == null && effectiveLayerId.isNotBlank() && effectiveRequestedName.isBlank()) {
                        ctx.errors.add("Requested layerId=\"${call.layerId}\" no longer exists; refresh layer registry before drawing")
                        continue
                    }
                    val isNewStaticProp = existingMatch == null &&
                        effectiveLayerId.isBlank() &&
                        effectiveRequestedName.isNotBlank() &&
                        AiArtistQualityPolicy.isStaticPropOrBackdropLayer(targetName)
                    // A static environment layer (backdrop / ground / table / room) must hold
                    // the SAME artwork on every frame of the shot. Previously this was only
                    // true for freshly auto-created layers, so a background that the AI
                    // created explicitly and then drew into was painted on the current frame
                    // only - every other frame fell back to the flat project background.
                    // The decision now depends on what the target layer IS, not on whether
                    // the executor happened to create it in this call.
                    val targetIsStaticLayer = !wasRedirected && (
                        AiArtistQualityPolicy.isStaticPropOrBackdropLayer(targetName) ||
                            call.layerPurpose.equals("BACKGROUND", ignoreCase = true) ||
                            call.layerRole.equals("BACKGROUND", ignoreCase = true) ||
                            call.layerPurpose.equals("ENVIRONMENT", ignoreCase = true) ||
                            call.layerPurpose.equals("PROP", ignoreCase = true) &&
                            AiArtistQualityPolicy.isStaticPropOrBackdropLayer(targetName)
                        ) || (wasRedirected && AiArtistQualityPolicy.isStaticPropOrBackdropLayer(targetName))
                    val targetIdx = if (existingMatch != null) {
                        ctx.project.layers.indexOfFirst { it.id == existingMatch.id }
                    } else if (isNewStaticProp) {
                        val created = LayerData(
                            name = targetName.trim().take(28),
                            frames = List(ctx.project.frameCount.coerceAtLeast(1)) { FrameData() },
                            opacity = if (call.opacity in 0.05f..1f) call.opacity else 1f,
                            blendMode = runCatching { LayerBlendMode.valueOf(call.blendMode.uppercase()) }.getOrDefault(LayerBlendMode.NORMAL),
                        )
                        val insertIdx = AiArtistQualityPolicy.findInsertIndexForStaticLayer(ctx.project.layers, targetName)
                        val nextLayers = ctx.project.layers.toMutableList().apply { add(insertIdx, created) }
                        ctx.project = ctx.project.copy(layers = nextLayers)
                        ctx.createdLayerIds.add(created.id)
                        ctx.affectedLayerIds.add(created.id)
                        ctx.task = AnimationTaskManager.registerLayer(
                            task = ctx.task,
                            layer = created,
                            orderIndex = insertIdx,
                            frameCount = ctx.project.frameCount,
                            purpose = call.layerPurpose,
                            role = call.layerRole,
                            characterOrObject = call.characterId,
                            taskId = call.taskId,
                            isNewlyCreated = true,
                        )
                        insertIdx
                    } else if (call.layerName.isNotBlank() || call.layerId.isNotBlank()) {
                        ctx.findOrCreateLayer(
                            name = targetName,
                            role = call.layerRole,
                            layerId = call.layerId,
                            purpose = call.layerPurpose,
                            characterOrObject = call.characterId,
                            taskId = call.taskId,
                        )
                    } else {
                        ctx.activeLayerIdx
                    }
                    ctx.activeLayerIdx = targetIdx.coerceIn(0, (ctx.project.layers.size - 1).coerceAtLeast(0))
                    val targetLayer = ctx.project.layers[ctx.activeLayerIdx]
                    if (targetLayer.isLocked) {
                        ctx.errors.add("Cannot draw on locked layer \"${targetLayer.name}\" (id=${targetLayer.id})")
                        continue
                    }
                    val canvasW = (ctx.project.aspectRatio * 1000f).toInt().coerceAtLeast(100)
                    val canvasH = 1000
                    val converted = mutableListOf<StrokeElement>()
                    val skippedReasons = mutableListOf<String>()
                    call.elements.forEachIndexed { specIdx, spec ->
                        val inheritToolCenter = spec.centerX == null && spec.centerY == null
                        val mergedBase = spec.copy(
                            regionCells = spec.regionCells.ifEmpty { call.regionCells },
                            gridResolution = spec.gridResolution.ifBlank { call.gridResolution },
                            centerX = if (inheritToolCenter) call.centerX else spec.centerX,
                            centerY = if (inheritToolCenter) call.centerY else spec.centerY,
                            radius = spec.radius ?: call.radius,
                            attachTo = spec.attachTo.ifBlank { call.attachTo },
                            anchor = spec.anchor.ifBlank { call.anchor },
                            mirrorX = spec.mirrorX || call.mirrorX,
                            snapToSurface = spec.snapToSurface || call.snapToSurface,
                        )
                        // Re-collect landmarks sequentially so parts in the same batch can attach to earlier parts!
                        val liveLandmarks = if (mergedBase.attachTo.isNotBlank() || mergedBase.snapToSurface || mergedBase.mirrorX || mergedBase.anchor.equals("ON_SURFACE", true)) {
                            AiArtistAnchorEngine.collectLandmarks(ctx.project, fi, converted, targetLayer.name, targetLayer.id)
                        } else emptyList()
                        val (merged, _) = if (mergedBase.attachTo.isNotBlank()) {
                            AiArtistAnchorEngine.applyAnchorToSpecIfPointless(mergedBase, liveLandmarks)
                        } else mergedBase to null

                        val base = toNativeStrokeElement(
                            spec = merged,
                            canvasWidth = canvasW,
                            canvasHeight = canvasH,
                        )
                        if (base == null) {
                            val label = merged.label.ifBlank { "${merged.shape}#$specIdx" }
                            skippedReasons.add(
                                when {
                                    merged.points.isEmpty() && merged.regionCells.isEmpty() && (merged.centerX == null || merged.centerY == null) ->
                                        "$label: missing points/center/regionCells"
                                    merged.points.any { !it.x.isFinite() || !it.y.isFinite() } ->
                                        "$label: non-finite coordinates"
                                    else ->
                                        "$label: invalid geometry or parameters"
                                },
                            )
                            return@forEachIndexed
                        }
                        val (attached, mirrorAxis) = if (liveLandmarks.isNotEmpty()) {
                            AiArtistAnchorEngine.applyAttachmentAndSnap(base, merged, liveLandmarks)
                        } else base to null
                        val tagId = ctx.ensureTrackerTag(spec.trackerTagName)
                        val finalEl = if (tagId != null) attached.copy(trackerTagId = tagId) else attached
                        converted.add(finalEl)
                        if (merged.mirrorX) {
                            val axisX = mirrorAxis ?: liveLandmarks.firstOrNull {
                                it.layerId == targetLayer.id && (it.key.contains("body", true) || it.key.contains("head", true) || it.key.contains("walls", true))
                            }?.centerX ?: 0.50f
                            AiArtistAnchorEngine.buildMirroredTwin(finalEl, axisX)?.let { twin ->
                                converted.add(twin)
                            }
                        }
                    }
                    if (converted.isNotEmpty()) {
                        val wantsStage = call.attachTo.isBlank() && (
                            call.placeRelation.isNotBlank() ||
                                call.relativeTo.isNotBlank() ||
                                call.depthPlane.isNotBlank()
                            )
                        val staged = if (wantsStage) {
                            AiArtistSceneLayoutEngine.stageElements(
                                elements = converted,
                                project = ctx.project,
                                frameIndex = fi,
                                layerName = targetLayer.name,
                                existingLayerId = targetLayer.id,
                                placeRelation = call.placeRelation,
                                relativeTo = call.relativeTo,
                                depthPlaneRaw = call.depthPlane,
                                spacingRaw = call.spacing,
                                snapToSurface = call.snapToSurface,
                                avoidOverlap = call.avoidOverlap,
                                allowOverlap = call.allowOverlap,
                            )
                        } else null
                        val finalBatch = staged?.elements ?: converted
                        val frames = targetLayer.frames.toMutableList()
                        while (frames.size < ctx.project.frameCount) frames.add(FrameData())
                        val spanAll = call.applyToAllFrames || targetIsStaticLayer
                        val targetFrames = if (spanAll) frames.indices.toList() else listOf(fi)
                        val addedIds = mutableListOf<String>()
                        targetFrames.forEach { tIdx ->
                            while (frames.size <= tIdx) frames.add(FrameData())
                            val cur = frames[tIdx]
                            val els = if (targetFrames.size == 1) finalBatch else finalBatch.map { it.copy(id = UUID.randomUUID().toString()) }
                            addedIds.addAll(els.map { it.id })
                            frames[tIdx] = cur.copy(elements = cur.elements + els)
                        }
                        val updatedLayer = targetLayer.copy(frames = frames)
                        ctx.replaceLayer(ctx.activeLayerIdx, updatedLayer)
                        staged?.zOrderRefLayerId?.let { refId ->
                            val reordered = AiArtistSceneLayoutEngine.reorderLayerRelative(
                                layers = ctx.project.layers,
                                movingLayerId = updatedLayer.id,
                                refLayerId = refId,
                                insertBelow = staged.insertBelowRef,
                            )
                            ctx.project = ctx.project.copy(layers = reordered)
                            ctx.activeLayerIdx = reordered.indexOfFirst { it.id == updatedLayer.id }.takeIf { it >= 0 } ?: ctx.activeLayerIdx
                        }
                        ctx.elementsAdded += finalBatch.size
                        ctx.createdElementIds.addAll(addedIds)
                        ctx.affectedLayerIds.add(targetLayer.id)
                        ctx.affectedFrameIndices.addAll(targetFrames)
                        ctx.task = ctx.task.copy(
                            aiAuthoredElementIds = ctx.task.aiAuthoredElementIds + addedIds,
                        )
                        ctx.task = AnimationTaskManager.recordFrameWork(
                            task = ctx.task,
                            layer = updatedLayer,
                            frameIndices = targetFrames,
                            frameCount = ctx.project.frameCount,
                            taskId = call.taskId,
                        )
                        val spanNote = if (spanAll) "all ${frames.size}F" else "F${fi + 1}"
                        val stageNote = staged?.summaryNote?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                        val skipNote = if (skippedReasons.isNotEmpty()) " (skipped ${skippedReasons.size}: ${skippedReasons.take(2).joinToString("; ")})" else ""
                        ctx.applied.add("Drew ${finalBatch.size} element(s) on \"${targetLayer.name}\" (id=${targetLayer.id}, $spanNote$stageNote)$skipNote")
                    } else if (skippedReasons.isNotEmpty()) {
                        ctx.errors.add("No elements drawn on \"${targetLayer.name}\": ${skippedReasons.take(4).joinToString("; ")}")
                    }
                }

                ArtistNativeToolKind.ERASE_REGION -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val hasUserEls = f.elements.any { it.id !in ctx.task.aiAuthoredElementIds && elementInRegion(it, call) }
                    if (hasUserEls && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Erase region on existing art?",
                            detail = "The AI wants to erase strokes inside a region on \"${target.name}\".",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
                            opSignature = opSig,
                            affectedLayerId = target.id,
                        )
                        break
                    }
                    val remaining = f.elements.filterNot { elementInRegion(it, call) }
                    val removed = f.elements.size - remaining.size
                    if (removed > 0) {
                        val frames = target.frames.toMutableList()
                        frames[fi] = f.copy(elements = remaining)
                        ctx.replaceLayer(idx, target.copy(frames = frames))
                        ctx.applied.add("Erased $removed element(s) on \"${target.name}\"")
                    }
                }

                ArtistNativeToolKind.RECOLOR_ELEMENTS -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val newColor = parseHexColor(call.colorHex) ?: continue
                    val gradEnd = parseHexColor(call.secondaryHex)
                    val matchedForRecolor = f.elements.filter { matchesTarget(it, call) }
                    val touchesUserRecolor = matchedForRecolor.any { it.id !in ctx.task.aiAuthoredElementIds }
                    if (touchesUserRecolor && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Recolor your artwork?",
                            detail = "The AI wants to recolor ${matchedForRecolor.count { it.id !in ctx.task.aiAuthoredElementIds }} human-made element(s) on \"${target.name}\" to ${call.colorHex}.",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
                            opSignature = opSig,
                            affectedLayerId = target.id,
                        )
                        break
                    }
                    var count = 0
                    val updatedEls = f.elements.map { el ->
                        if (matchesTarget(el, call)) {
                            count++
                            el.copy(
                                colorArgb = newColor,
                                fillColorArgb = if (el.fillColorArgb != null) newColor else null,
                                opacity = if (call.opacity in 0.05f..1f) call.opacity else el.opacity,
                                gradientEndColorArgb = gradEnd ?: el.gradientEndColorArgb,
                                gradientStyle = if (gradEnd != null) GradientStyle.LINEAR else el.gradientStyle,
                            )
                        } else el
                    }
                    if (count > 0) {
                        val frames = target.frames.toMutableList()
                        frames[fi] = f.copy(elements = updatedEls)
                        ctx.replaceLayer(idx, target.copy(frames = frames))
                        ctx.applied.add("Recolored $count element(s) to ${call.colorHex}")
                    }
                }

                ArtistNativeToolKind.TRANSFORM_ELEMENTS -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val matching = f.elements.filter { matchesTarget(it, call) }
                    if (matching.isEmpty()) continue
                    val touchesUserTransform = matching.any { it.id !in ctx.task.aiAuthoredElementIds }
                    if (touchesUserTransform && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Modify your artwork?",
                            detail = "The AI wants to move/scale/rotate ${matching.count { it.id !in ctx.task.aiAuthoredElementIds }} human-made element(s) on \"${target.name}\".",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
                            opSignature = opSig,
                            affectedLayerId = target.id,
                        )
                        break
                    }
                    val allPts = matching.flatMap { it.points }
                    val cx = allPts.map { it.x }.average().toFloat()
                    val cy = allPts.map { it.y }.average().toFloat()
                    val rad = Math.toRadians(call.rotationDeg.toDouble())
                    val cosA = cos(rad).toFloat()
                    val sinA = sin(rad).toFloat()
                    val sx = call.scaleX.coerceIn(0.3f, 2.5f) * (if (call.flipX) -1f else 1f)
                    val sy = call.scaleY.coerceIn(0.3f, 2.5f) * (if (call.flipY) -1f else 1f)

                    val updatedEls = f.elements.map { el ->
                        if (matchesTarget(el, call)) {
                            val nextPts = el.points.map { p ->
                                p.mapCoordinates { px, py ->
                                    val dx = (px - cx) * sx
                                    val dy = (py - cy) * sy
                                    val rx = dx * cosA - dy * sinA + cx + call.offsetX
                                    val ry = dx * sinA + dy * cosA + cy + call.offsetY
                                    rx.coerceIn(-0.25f, 1.25f) to ry.coerceIn(-0.25f, 1.25f)
                                }
                            }
                            el.copy(points = nextPts)
                        } else el
                    }
                    val frames = target.frames.toMutableList()
                    frames[fi] = f.copy(elements = updatedEls)
                    ctx.replaceLayer(idx, target.copy(frames = frames))
                    ctx.applied.add("Transformed ${matching.size} element(s) on \"${target.name}\"")
                }

                ArtistNativeToolKind.DELETE_ELEMENTS -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val targets = f.elements.filter { matchesTarget(it, call) }
                    if (targets.isEmpty()) continue
                    val touchesUser = targets.any { it.id !in ctx.task.aiAuthoredElementIds }
                    if (touchesUser && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Delete existing artwork?",
                            detail = "The AI wants to delete ${targets.size} element(s) on \"${target.name}\".",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
                            opSignature = opSig,
                            affectedLayerId = target.id,
                        )
                        break
                    }
                    val ids = targets.map { it.id }.toSet()
                    val frames = target.frames.toMutableList()
                    frames[fi] = f.copy(elements = f.elements.filterNot { it.id in ids })
                    ctx.replaceLayer(idx, target.copy(frames = frames))
                    ctx.applied.add("Deleted ${targets.size} element(s)")
                }

                ArtistNativeToolKind.GROUP_ELEMENTS -> {
                    val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val gid = "grp_${(call.groupTag.ifBlank { UUID.randomUUID().toString().take(8) }).replace(" ", "_")}"
                    var count = 0
                    val updatedEls = f.elements.map { el ->
                        if (matchesTarget(el, call)) {
                            count++
                            el.copy(groupId = gid)
                        } else el
                    }
                    if (count > 0) {
                        val frames = target.frames.toMutableList()
                        frames[fi] = f.copy(elements = updatedEls)
                        ctx.replaceLayer(idx, target.copy(frames = frames))
                        ctx.applied.add("Grouped $count element(s) as $gid")
                    }
                }

                ArtistNativeToolKind.APPLY_CLEANUP -> {
                    if (call.preset.equals("TRIM_TAIL", ignoreCase = true)) {
                        val (next, removed) = LayerCleanupEngine.trimBlankTailFrames(ctx.project)
                        ctx.project = next
                        ctx.applied.add("Trimmed $removed empty tail frame(s)")
                    } else {
                        val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                        val target = ctx.project.layers.getOrNull(idx) ?: continue
                        val (cleaned, removed) = StrokeCleanupEngine.cleanupLayer(target, fi, smoothPasses = 2, simplifyTolerance = 0.005f)
                        ctx.replaceLayer(idx, cleaned)
                        ctx.applied.add("Smoothed \"${target.name}\" ($removed pts cleaned)")
                    }
                }

                ArtistNativeToolKind.ADD_CEL_SHADE -> {
                    val srcIdx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                    val src = ctx.project.layers.getOrNull(srcIdx) ?: continue
                    val hasStrokes = src.frames.any { f -> f.elements.any { !it.isHidden && !it.isEraser && it.points.isNotEmpty() } }
                    if (!hasStrokes || src.isBackgroundFill || AiArtistQualityPolicy.isBackdropLayerName(src.name)) {
                        ctx.errors.add("Skipped cel shade on empty/backdrop layer \"${src.name}\"")
                        continue
                    }
                    val mode = runCatching { CelShadeMode.valueOf(call.preset.uppercase()) }.getOrDefault(CelShadeMode.DUAL_TONE)
                    val shadow = parseNamedOrHexColor(call.colorHex) ?: 0xFF282048L
                    val rim = parseNamedOrHexColor(call.secondaryHex) ?: 0xFFFFF5B8L
                    val generated = CelShadeEngine.generateCelPassLayer(src, mode, shadowColorArgb = shadow, rimColorArgb = rim, passOpacity = call.intensity.coerceIn(0.25f, 0.85f))
                    val existingIdx = ctx.project.layers.indexOfFirst {
                        it.id != src.id && AnimationTaskManager.normalizeLayerKey(it.name) == AnimationTaskManager.normalizeLayerKey(generated.name)
                    }
                    val celIdx: Int
                    val celLayer: LayerData
                    if (existingIdx >= 0) {
                        celIdx = existingIdx
                        celLayer = generated.copy(id = ctx.project.layers[existingIdx].id)
                        ctx.replaceLayer(celIdx, celLayer)
                    } else {
                        celIdx = (srcIdx + 1).coerceAtMost(ctx.project.layers.size)
                        celLayer = generated
                        val nextLayers = ctx.project.layers.toMutableList()
                        nextLayers.add(celIdx, celLayer)
                        ctx.project = ctx.project.copy(layers = nextLayers)
                        ctx.createdLayerIds.add(celLayer.id)
                    }
                    ctx.activeLayerIdx = celIdx
                    ctx.affectedLayerIds.add(celLayer.id)
                    ctx.task = AnimationTaskManager.registerLayer(
                        task = ctx.task,
                        layer = celLayer,
                        orderIndex = celIdx,
                        frameCount = ctx.project.frameCount,
                        purpose = "SHADING",
                        role = "SHADING",
                        characterOrObject = call.characterId,
                        taskId = call.taskId,
                        isNewlyCreated = existingIdx < 0,
                    )
                    ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, celLayer, AnimationTaskManager.populatedFrameIndices(celLayer), ctx.project.frameCount, call.taskId)
                    ctx.applied.add("${if (existingIdx >= 0) "Updated" else "Added"} ${mode.label} pass over \"${src.name}\" (id=${celLayer.id})")
                }

                ArtistNativeToolKind.ADD_PARTICLES -> {
                    val preset = runCatching { ParticlePreset.valueOf(call.preset.uppercase()) }.getOrDefault(ParticlePreset.SPARKLES)
                    val pColor = parseHexColor(call.colorHex) ?: preset.defaultColorArgb
                    val sColor = parseHexColor(call.secondaryHex) ?: preset.defaultSecondaryArgb
                    val density = (12 + (call.intensity * 20).toInt()).coerceIn(8, 36)
                    val frames = ParticleFxEngine.generateParticleFrames(
                        preset = preset,
                        frameCount = ctx.project.frameCount,
                        density = density,
                        primaryColorArgb = pColor,
                        secondaryColorArgb = sColor,
                    )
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
                        fxLayer = existing.copy(frames = frames)
                        ctx.replaceLayer(fxIdx, fxLayer)
                    } else {
                        fxLayer = LayerData(name = desiredName, frames = frames)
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
                    ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, fxLayer, frames.indices, ctx.project.frameCount, call.taskId)
                    ctx.applied.add("${if (existing != null && !existing.isBackgroundFill) "Updated" else "Added"} ${preset.label} FX layer (id=${fxLayer.id})")
                }

                ArtistNativeToolKind.SET_DIRECTOR_STYLE -> {
                    val bgHex = call.colorHex.ifBlank { call.gradientBottomHex }
                    parseHexColor(bgHex)?.let {
                        ctx.project = ctx.project.copy(backgroundColorArgb = it)
                        ctx.applied.add("BG $bgHex")
                    }
                    if (call.fps in 4..30) {
                        ctx.project = ctx.project.copy(fps = call.fps)
                        ctx.applied.add("${call.fps} FPS")
                    }
                    if (call.overlayMode.isNotBlank()) {
                        runCatching { ScreenOverlayMode.valueOf(call.overlayMode.uppercase(java.util.Locale.ROOT)) }.getOrNull()?.let {
                            ctx.project = ctx.project.copy(screenOverlay = ScreenOverlayConfig(mode = it, intensity = call.intensity.coerceIn(0.12f, 0.8f)))
                            ctx.applied.add("Overlay: ${it.label}")
                        }
                    }
                    if (call.letterbox.isNotBlank()) {
                        runCatching { LetterboxPreset.valueOf(call.letterbox.uppercase(java.util.Locale.ROOT)) }.getOrNull()?.let {
                            ctx.project = ctx.project.copy(letterboxPreset = it)
                            ctx.applied.add("Letterbox: ${it.label}")
                        }
                    }
                    if (call.safeZone.isNotBlank()) {
                        runCatching { SafeZoneMode.valueOf(call.safeZone.uppercase(java.util.Locale.ROOT)) }.getOrNull()?.let {
                            ctx.project = ctx.project.copy(safeZoneMode = it)
                            ctx.applied.add("SafeZone: ${it.label}")
                        }
                    }
                }

                ArtistNativeToolKind.INSPECT_CANVAS -> {
                    val mode = runCatching { ArtistViewportMode.valueOf(call.inspectionMode.uppercase()) }
                        .getOrDefault(ArtistViewportMode.FULL_CANVAS)
                    nextInspection = ArtistInspectionRequest(
                        mode = mode,
                        left = call.regionLeft,
                        top = call.regionTop,
                        right = call.regionRight,
                        bottom = call.regionBottom,
                        layerName = call.layerName,
                        reason = call.reason,
                    )
                }

                ArtistNativeToolKind.UPDATE_STAGE -> {
                    val st = runCatching { ArtistStageStatus.valueOf(call.stageStatus.uppercase()) }.getOrNull()
                    if (st != null && ctx.task.stages.isNotEmpty()) {
                        val idx = ctx.task.activeStageIndex.coerceIn(0, ctx.task.stages.lastIndex)
                        val updatedStages = ctx.task.stages.toMutableList()
                        updatedStages[idx] = updatedStages[idx].copy(
                            status = st,
                            notes = call.stageNotes.ifBlank { updatedStages[idx].notes },
                            verified = st == ArtistStageStatus.COMPLETED,
                        )
                        ctx.task = ctx.task.copy(stages = updatedStages)
                    }
                }

                ArtistNativeToolKind.FINISH_TASK -> {
                    // Handled at orchestrator level after completion criteria verification.
                }

                else -> {
                    val handledBridge = AiArtistDirectorBridgeOps.execute(ctx, call, fi, ::matchesTarget)
                    val handledInteractive = if (!handledBridge) AiArtistInteractiveToolOps.execute(ctx, call, fi) else true
                    if (!handledInteractive) {
                        val keepGoing = AiArtistExtendedToolOps.execute(ctx, call, ::matchesTarget)
                        if (!keepGoing) {
                            ctx.pendingConfirm = ctx.pendingConfirm?.let { pc ->
                                if (pc.opSignature.isBlank()) pc.copy(opSignature = opSig) else pc
                            }
                            ctx.opResults.add(
                                DrawingOpResult(
                                    operationId = opId,
                                    tool = call.tool,
                                    status = if (ctx.pendingConfirm != null) DrawingOpStatus.NEEDS_CONFIRMATION else DrawingOpStatus.FAILED,
                                    affectedLayerIds = ctx.affectedLayerIds.toList(),
                                    affectedFrameIndices = listOf(fi),
                                    summary = ctx.pendingConfirm?.title ?: "Stopped",
                                    warnings = validation.warnings,
                                    errors = ctx.errors.drop(errorsBefore),
                                )
                            )
                            break
                        }
                    }
                }
            }
            val newErrors = ctx.errors.drop(errorsBefore)
            val newApplied = ctx.applied.drop(appliedBefore)
            val returnedLayerId = ctx.project.layers.getOrNull(ctx.activeLayerIdx)?.id.orEmpty()
            val opStatus = when {
                ctx.pendingConfirm != null -> DrawingOpStatus.NEEDS_CONFIRMATION
                newErrors.isNotEmpty() && newApplied.isEmpty() -> DrawingOpStatus.FAILED
                else -> DrawingOpStatus.SUCCEEDED
            }
            if (isIdempotentTool && opStatus == DrawingOpStatus.SUCCEEDED) {
                ctx.task = AnimationTaskManager.recordOperation(
                    task = ctx.task,
                    operationId = opId,
                    signature = opSig,
                    toolName = call.tool.name,
                    returnedLayerId = returnedLayerId,
                    frameIndex = fi,
                    succeeded = true,
                    summary = newApplied.joinToString(" · "),
                )
            } else if (isIdempotentTool && opStatus == DrawingOpStatus.FAILED) {
                ctx.task = AnimationTaskManager.recordOperation(
                    task = ctx.task,
                    operationId = opId,
                    signature = "",
                    toolName = call.tool.name,
                    returnedLayerId = returnedLayerId,
                    frameIndex = fi,
                    succeeded = false,
                    summary = newErrors.joinToString("; "),
                )
            }
            ctx.opResults.add(
                DrawingOpResult(
                    operationId = opId,
                    tool = call.tool,
                    status = opStatus,
                    affectedLayerIds = if (ctx.createdLayerIds.size > createdLayersBefore) {
                        ctx.createdLayerIds.toList()
                    } else {
                        listOfNotNull(returnedLayerId.takeIf { it.isNotBlank() })
                    },
                    affectedElementIds = if (ctx.createdElementIds.size > createdElsBefore) {
                        ctx.createdElementIds.toList().takeLast(ctx.createdElementIds.size - createdElsBefore)
                    } else emptyList(),
                    affectedFrameIndices = listOf(fi),
                    summary = newApplied.joinToString(" · "),
                    warnings = validation.warnings,
                    errors = newErrors,
                    recommendedNextInspection = if (call.tool == ArtistNativeToolKind.DRAW_ELEMENTS && fi > 0) {
                        ArtistViewportMode.ONION_SKIN
                    } else if (call.tool == ArtistNativeToolKind.DRAW_ELEMENTS) {
                        ArtistViewportMode.FULL_CANVAS
                    } else null,
                )
            )
            if (ctx.pendingConfirm != null) break
        }

        val (reconciledTask, _) = AnimationTaskManager.reconcile(ctx.task, ctx.project, ctx.task.projectRevision)
        ctx.task = reconciledTask

        return NativeArtistExecOutcome(
            updatedProject = ctx.project,
            updatedTask = ctx.task,
            activeLayerIndex = ctx.activeLayerIdx,
            appliedOps = ctx.applied,
            skippedDuplicates = skippedDuplicates,
            nextInspection = nextInspection,
            pendingConfirmation = ctx.pendingConfirm,
            newPalette = newPalette,
            newSymbols = ctx.newSymbols,
            requestedJumpToFrame = ctx.requestedJumpToFrame,
            requestedUndo = ctx.requestedUndo,
            requestedExportFormat = ctx.requestedExportFormat,
            elementsAddedCount = ctx.elementsAdded,
            errors = ctx.errors,
            schemaVersion = DRAWING_OP_SCHEMA_VERSION,
            opResults = ctx.opResults,
            createdLayerIds = ctx.createdLayerIds,
            createdElementIds = ctx.createdElementIds,
            affectedLayerIds = ctx.affectedLayerIds,
            affectedFrameIndices = ctx.affectedFrameIndices,
            newPalettes = ctx.newPalettes,
            mediaRequestsToGenerate = ctx.mediaRequests,
            requestedReviewVideo = ctx.requestedReviewVideo,
            selectedElementIds = if (ctx.selectionChanged) ctx.selectedIds else null,
            selectedLassoPolygon = ctx.lassoPolygon,
            copiedElements = if (ctx.clipboardChanged) ctx.clipboard else null,
            brushUpdate = ctx.brushUpdate,
            colorUpdate = ctx.colorUpdate,
            playbackCommand = ctx.playbackCommand,
        )
    }

    /**
     * Expands large DRAW_ELEMENTS tool calls into single-element operations so live AI
     * drawing streams stroke-by-stroke onto the canvas with pause/resume/cancel support.
     */
    fun expandProgressiveCalls(
        calls: List<ArtistNativeToolCall>,
        maxElementsPerBatch: Int = 1,
    ): List<ArtistNativeToolCall> {
        val chunk = maxElementsPerBatch.coerceAtLeast(1)
        val out = mutableListOf<ArtistNativeToolCall>()
        for (call in calls) {
            if (call.tool == ArtistNativeToolKind.DRAW_ELEMENTS && call.elements.size > chunk) {
                val baseOpId = call.operationId.ifBlank { UUID.randomUUID().toString() }
                call.elements.chunked(chunk).forEachIndexed { idx, piece ->
                    out.add(
                        call.copy(
                            elements = piece,
                            operationId = "${baseOpId}_$idx",
                        )
                    )
                }
            } else {
                out.add(call)
            }
        }
        return out
    }

    /**
     * Converts a rich [ArtistElementSpec] into WeAnimate's editable [StrokeElement],
     * applying Catmull-Rom spline smoothing to organic `PATH` elements so character
     * contours, hair, capes, and anatomy look fluid and hand-drawn instead of blocky.
     */
    fun toNativeStrokeElement(
        spec: ArtistElementSpec,
        creationSource: String = "ai_artist",
        canvasWidth: Int = 1000,
        canvasHeight: Int = 1000,
    ): StrokeElement? {
        val resolvedSpec = resolveHybridSpatialElementSpec(spec, canvasWidth, canvasHeight) ?: return null
        if (resolvedSpec.points.isEmpty()) return null
        if (resolvedSpec.points.any { !it.x.isFinite() || !it.y.isFinite() }) return null
        if (!resolvedSpec.opacity.isFinite() || !resolvedSpec.strokeWidth.isFinite()) return null
        @Suppress("NAME_SHADOWING")
        val spec = resolvedSpec
        val isEraser = spec.shape.uppercase() == "ERASER_PATH"
        val colorArgb = parseNamedOrHexColor(spec.colorHex) ?: 0xFF16161DL
        val fillArgb = parseNamedOrHexColor(spec.fillHex)
        val gradEnd = parseNamedOrHexColor(spec.gradientEndHex)
        // Normalize the coordinate space. The model is told to use [0..1], but it
        // sometimes answers in percentages (0..100) or in pixels. We detect the space
        // using the project's actual aspect ratio so drawings land accurately on canvas.
        val coordScale = detectCoordinateScale(spec.points, canvasWidth, canvasHeight)
        val rawPts = spec.points.map { p ->
            NormalizedPoint(
                x = (p.x * coordScale.first).coerceIn(0.0f, 1.0f),
                y = (p.y * coordScale.second).coerceIn(0.0f, 1.0f),
                pressure = p.pressure.takeIf { it.isFinite() }?.coerceIn(0.05f, 1.5f) ?: 1f,
                inHandleX = p.inHandleX?.takeIf { it.isFinite() }?.let { (it * coordScale.first).coerceIn(-0.5f, 1.5f) },
                inHandleY = p.inHandleY?.takeIf { it.isFinite() }?.let { (it * coordScale.second).coerceIn(-0.5f, 1.5f) },
                outHandleX = p.outHandleX?.takeIf { it.isFinite() }?.let { (it * coordScale.first).coerceIn(-0.5f, 1.5f) },
                outHandleY = p.outHandleY?.takeIf { it.isFinite() }?.let { (it * coordScale.second).coerceIn(-0.5f, 1.5f) },
            )
        }
        val nowMs = System.currentTimeMillis()

        if (spec.shape.uppercase() == "TEXT" && spec.text.isNotBlank()) {
            val font = runCatching { TextFontFamily.valueOf(spec.textFont.uppercase()) }.getOrDefault(TextFontFamily.SANS)
            val style = runCatching { TextStylePreset.valueOf(spec.textStyle.uppercase()) }.getOrDefault(TextStylePreset.BOLD)
            val effect = runCatching { TextEffectKind.valueOf(spec.textEffect.uppercase()) }.getOrDefault(TextEffectKind.NONE)
            val anim = runCatching { TextAnimationKind.valueOf(spec.textAnimation.uppercase()) }.getOrDefault(TextAnimationKind.NONE)
            return StrokeElement(
                points = listOf(rawPts.first()),
                colorArgb = colorArgb,
                strokeWidthNorm = spec.strokeWidth.coerceIn(0.004f, 0.06f),
                opacity = spec.opacity.coerceIn(0.1f, 1f),
                textContent = spec.text.take(60),
                textSizeNorm = spec.textSize.coerceIn(0.03f, 0.28f),
                textFont = font,
                textStyle = style,
                textEffect = effect,
                textEffectColorArgb = parseHexColor(spec.textEffectColorHex),
                textAnimation = anim,
                textLetterSpacing = spec.textLetterSpacing.coerceIn(-0.05f, 0.3f),
                textRotationDeg = spec.textRotationDeg.coerceIn(-180f, 180f),
                label = spec.label.takeIf { it.isNotBlank() },
                groupId = spec.groupTag.takeIf { it.isNotBlank() }?.let { "grp_${it.replace(" ", "_")}" },
                characterId = spec.characterId.takeIf { it.isNotBlank() },
                partId = spec.partId.takeIf { it.isNotBlank() },
                correspondenceGroupId = spec.correspondenceGroupId.takeIf { it.isNotBlank() },
                poseRole = spec.poseRole.takeIf { it.isNotBlank() },
                creationSource = creationSource,
                createdAtMs = nowMs,
            )
        }

        val shapeToken = spec.shape.trim().uppercase()
        val isPolygonAlias = shapeToken in setOf(
            "POLYGON", "POLY", "QUAD", "DIAMOND", "TRAPEZOID", "HEXAGON", "PENTAGON",
        )
        val isCurveAlias = shapeToken in setOf("ARC", "CURVE", "BEZIER", "SPLINE")
        val shapeKind = when (shapeToken) {
            "LINE" -> ShapeKind.LINE
            "OVAL", "CIRCLE", "ELLIPSE", "DISC", "SPHERE" -> ShapeKind.OVAL
            "RECT", "RECTANGLE", "SQUARE", "BOX", "ROUNDED_RECT" -> ShapeKind.RECT
            "TRIANGLE", "TRI" -> ShapeKind.TRIANGLE
            "STAR" -> ShapeKind.STAR
            "ARROW" -> ShapeKind.ARROW
            else -> null
        }
        val isDirectionalShape = shapeKind == ShapeKind.LINE || shapeKind == ShapeKind.ARROW
        val hasCubic = rawPts.any { it.hasCubicHandles }

        val effectivelyFilled = spec.filled || (
            fillArgb != null && (
                (shapeKind == null && rawPts.size >= 3) ||
                    (shapeKind != null && !isDirectionalShape)
                )
            )
        val isClosed = spec.isClosedPath || isPolygonAlias || (shapeKind == null && effectivelyFilled && rawPts.size >= 3)

        val isFullBleedQuad = shapeKind == null &&
            rawPts.size == 4 &&
            isClosed &&
            run {
                val minX = rawPts.minOf { it.x }
                val maxX = rawPts.maxOf { it.x }
                val minY = rawPts.minOf { it.y }
                val maxY = rawPts.maxOf { it.y }
                (maxX - minX) >= 0.85f && (maxY - minY) >= 0.85f
            }

        val shouldSmoothPath = shapeKind == null &&
            !hasCubic &&
            !isFullBleedQuad &&
            !isPolygonAlias &&
            (spec.smoothCurve || isCurveAlias) &&
            rawPts.size >= 3

        val finalPts = when {
            shapeKind != null && rawPts.size == 1 -> {
                val c = rawPts.first()
                val ar = (canvasWidth.toFloat() / canvasHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.45f, 2.25f)
                val ry = 0.06f
                val rx = if (shapeToken in setOf("CIRCLE", "DISC", "SPHERE", "SQUARE")) (ry / ar).coerceIn(0.02f, 0.25f) else ry
                listOf(
                    NormalizedPoint((c.x - rx).coerceIn(0.0f, 1.0f), (c.y - ry).coerceIn(0.0f, 1.0f), c.pressure),
                    NormalizedPoint((c.x + rx).coerceIn(0.0f, 1.0f), (c.y + ry).coerceIn(0.0f, 1.0f), c.pressure),
                )
            }
            // Directional shapes (LINE / ARROW) always connect first -> last.
            isDirectionalShape -> listOf(rawPts.first(), rawPts.last())
            // Bounding-box shapes (RECT / OVAL / TRIANGLE / STAR) MUST compute min..max when 3+
            // points are passed; taking first() & last() collapsed 4-corner RECTs [TL,TR,BR,BL] into lines!
            shapeKind != null && rawPts.size > 2 -> {
                val minX = rawPts.minOf { it.x }
                val minY = rawPts.minOf { it.y }
                val maxX = rawPts.maxOf { it.x }
                val maxY = rawPts.maxOf { it.y }
                val avgP = rawPts.map { it.pressure }.average().toFloat().coerceIn(0.05f, 1.5f)
                listOf(
                    NormalizedPoint(minX, minY, avgP),
                    NormalizedPoint(maxX, maxY, avgP),
                )
            }
            shapeKind != null -> listOf(rawPts.first(), rawPts.last())
            hasCubic -> rawPts // preserve exact cubic Bézier control handles!
            isFullBleedQuad || isPolygonAlias -> rawPts // keep hard-corner quads & polygons crisp
            shouldSmoothPath -> {
                val subdivs = if (!isClosed && rawPts.size <= 10) 6 else 4
                catmullRomSmooth(rawPts, subdivisions = subdivs, closed = isClosed)
            }
            else -> rawPts
        }

        val fallbackBrush = if (effectivelyFilled) BrushStyle.GOUACHE else BrushStyle.PEN
        val brush = AiArtistInteractiveToolOps.resolveBrushStyle(spec.brushStyle, fallbackBrush)
        val gradStyle = when {
            gradEnd == null -> GradientStyle.NONE
            spec.gradientStyle.equals("RADIAL", ignoreCase = true) -> GradientStyle.RADIAL
            spec.gradientStyle.equals("LINEAR", ignoreCase = true) -> GradientStyle.LINEAR
            effectivelyFilled -> GradientStyle.LINEAR
            else -> GradientStyle.NONE
        }
        val hasCustomTuning = spec.brushSpacing != null || spec.brushJitter != null ||
            spec.brushTaper != null || spec.pressureResponse != null || spec.brushFlow != null
        val tuning = if (hasCustomTuning) {
            BrushTuning(
                spacing = spec.brushSpacing ?: 1.0f,
                jitter = spec.brushJitter ?: 0.0f,
                taper = spec.brushTaper ?: 0.35f,
                pressureResponse = spec.pressureResponse ?: 1.0f,
                flow = spec.brushFlow ?: 1.0f,
            ).clamped()
        } else null
        val isInkBrush = brush == BrushStyle.INK || brush == BrushStyle.G_PEN || brush == BrushStyle.BRUSH_PEN || brush == BrushStyle.MAPPING_PEN || brush == BrushStyle.DIP_PEN_HARD
        // Preserve expressive tapering for open ink strokes, explicit taper/brushTaper requests,
        // and true cubic Bézier curves (sampled smoothly at 8 subdivisions per segment).
        // Avoid forcing tapered ribbons onto plain non-cubic closed filled contours, which
        // previously fragmented simple silhouettes into straight-line chords.
        val useTapered = spec.tapered ||
            (spec.brushTaper != null && spec.brushTaper > 0f) ||
            (isInkBrush && (hasCubic || !(isClosed && effectivelyFilled)))

        return StrokeElement(
            points = finalPts,
            colorArgb = colorArgb,
            strokeWidthNorm = spec.strokeWidth.coerceIn(0.0012f, 0.09f),
            opacity = spec.opacity.coerceIn(0.05f, 1f),
            brushStyle = brush,
            isEraser = isEraser,
            shapeKind = shapeKind,
            shapeFilled = effectivelyFilled && (shapeKind != null || finalPts.size >= 3),
            fillColorArgb = if (shapeKind == null && effectivelyFilled) (fillArgb ?: colorArgb) else fillArgb,
            gradientStyle = gradStyle,
            gradientEndColorArgb = if (gradStyle != GradientStyle.NONE) gradEnd else null,
            tapered = useTapered,
            alphaClipped = spec.alphaClipped,
            brushTuning = tuning,
            blurStrength = spec.blurStrength.coerceIn(0f, 1f),
            groupId = spec.groupTag.takeIf { it.isNotBlank() }?.let { "grp_${it.replace(" ", "_")}" },
            label = spec.label.takeIf { it.isNotBlank() },
            characterId = spec.characterId.takeIf { it.isNotBlank() },
            partId = spec.partId.takeIf { it.isNotBlank() },
            correspondenceGroupId = spec.correspondenceGroupId.takeIf { it.isNotBlank() },
            poseRole = spec.poseRole.takeIf { it.isNotBlank() },
            isClosedPath = isClosed,
            creationSource = creationSource,
            createdAtMs = nowMs,
        )
    }

    /**
     * Detects the coordinate space the model used and returns the scale that maps it onto
     * the normalized [0..1] canvas space.
     *
     * - [0..1]   -> identity (the documented format)
     * - [0..100] -> percentage space, divided by 100
     * - larger   -> pixel space, divided by the assumed pixel canvas size
     */
    internal fun detectCoordinateScale(
        points: List<ArtistPoint>,
        canvasWidth: Int = ASSUMED_PIXEL_CANVAS_SIZE.toInt(),
        canvasHeight: Int = ASSUMED_PIXEL_CANVAS_SIZE.toInt(),
    ): Pair<Float, Float> {
        if (points.isEmpty()) return 1f to 1f
        val maxAbsX = points.maxOf { kotlin.math.abs(it.x) }
        val maxAbsY = points.maxOf { kotlin.math.abs(it.y) }
        val maxAbs = maxOf(maxAbsX, maxAbsY)
        if (!maxAbs.isFinite() || maxAbs <= 1.02f) return 1f to 1f
        if (maxAbs <= 100.5f) return 0.01f to 0.01f
        val refW = if (maxAbsX > canvasWidth * 1.05f) maxAbsX else canvasWidth.toFloat().coerceAtLeast(100f)
        val refH = if (maxAbsY > canvasHeight * 1.05f) maxAbsY else canvasHeight.toFloat().coerceAtLeast(100f)
        return (1f / refW) to (1f / refH)
    }

    /**
     * Smoothly subdivides control points using **centripetal** Catmull-Rom (alpha = 0.5)
     * interpolation while smoothly interpolating per-point pressure. Centripetal
     * parameterization prevents loops, cusps, and wild overshoots when AI-emitted points
     * are unevenly spaced. When [closed] is true, wraps neighbor indices and subdivides
     * the closing edge so closed silhouettes never show a flat pinched seam.
     */
    internal fun catmullRomSmooth(
        pts: List<NormalizedPoint>,
        subdivisions: Int = 4,
        closed: Boolean = false,
    ): List<NormalizedPoint> {
        if (pts.size < 3 || subdivisions <= 1) return pts
        val n = pts.size
        val segCount = if (closed) n else n - 1
        val out = ArrayList<NormalizedPoint>(segCount * subdivisions + if (closed) 0 else 1)

        fun knotStep(a: NormalizedPoint, b: NormalizedPoint): Float {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val dist = kotlin.math.sqrt(dx * dx + dy * dy)
            // alpha = 0.5 => dist^0.5; floor prevents zero-length knot division on duplicate points.
            return kotlin.math.sqrt(dist.coerceAtLeast(1e-5f))
        }

        fun lerpPoint(
            ax: Float, ay: Float, bx: Float, by: Float,
            t0: Float, t1: Float, t: Float,
        ): Pair<Float, Float> {
            val span = t1 - t0
            if (span <= 1e-6f) return ax to ay
            val w0 = (t1 - t) / span
            val w1 = (t - t0) / span
            return (w0 * ax + w1 * bx) to (w0 * ay + w1 * by)
        }

        for (i in 0 until segCount) {
            val p0 = if (closed) pts[(i - 1 + n) % n] else pts[(i - 1).coerceAtLeast(0)]
            val p1 = pts[i]
            val p2 = if (closed) pts[(i + 1) % n] else pts[i + 1]
            val p3 = if (closed) pts[(i + 2) % n] else pts[(i + 2).coerceAtMost(n - 1)]

            val t0 = 0f
            val t1 = t0 + knotStep(p0, p1)
            val t2 = t1 + knotStep(p1, p2)
            val t3 = t2 + knotStep(p2, p3)

            for (s in 0 until subdivisions) {
                val u = s.toFloat() / subdivisions.toFloat()
                val t = t1 + (t2 - t1) * u
                val (a1x, a1y) = lerpPoint(p0.x, p0.y, p1.x, p1.y, t0, t1, t)
                val (a2x, a2y) = lerpPoint(p1.x, p1.y, p2.x, p2.y, t1, t2, t)
                val (a3x, a3y) = lerpPoint(p2.x, p2.y, p3.x, p3.y, t2, t3, t)
                val (b1x, b1y) = lerpPoint(a1x, a1y, a2x, a2y, t0, t2, t)
                val (b2x, b2y) = lerpPoint(a2x, a2y, a3x, a3y, t1, t3, t)
                val (cx, cy) = lerpPoint(b1x, b1y, b2x, b2y, t1, t2, t)
                val pressure = (p1.pressure + (p2.pressure - p1.pressure) * u).coerceIn(0.05f, 1.5f)
                out.add(NormalizedPoint(cx.coerceIn(0.0f, 1.0f), cy.coerceIn(0.0f, 1.0f), pressure))
            }
        }
        if (!closed) {
            out.add(pts.last())
        }
        return out
    }

    private fun replaceLayer(project: ProjectData, idx: Int, next: LayerData): ProjectData {
        val list = project.layers.toMutableList()
        list[idx] = next
        return project.copy(layers = list)
    }

    private fun matchesTarget(el: StrokeElement, call: ArtistNativeToolCall): Boolean {
        if (call.targetLabel.isNotBlank() && el.label?.equals(call.targetLabel.trim(), ignoreCase = true) == true) {
            return true
        }
        if (call.groupTag.isNotBlank()) {
            val expected = "grp_${call.groupTag.trim().replace(" ", "_")}"
            if (el.groupId?.equals(expected, ignoreCase = true) == true) return true
        }
        if (call.targetLabel.isBlank() && call.groupTag.isBlank()) {
            return elementInRegion(el, call)
        }
        return false
    }

    private fun elementInRegion(el: StrokeElement, call: ArtistNativeToolCall): Boolean {
        if (el.points.isEmpty()) return false
        val cellBounds = if (call.regionCells.isNotEmpty()) {
            val res = com.example.ai.artist.spatial.SpatialGridResolution.fromToken(call.gridResolution)
                ?: com.example.ai.artist.spatial.SpatialGridResolution.MEDIUM
            val gridSpec = com.example.ai.artist.spatial.SpatialGridEngine.specFor(res)
            com.example.ai.artist.spatial.SpatialGridEngine.boundsForCells(gridSpec, call.regionCells)
        } else null
        val l = cellBounds?.left ?: call.regionLeft.coerceIn(0f, 1f)
        val t = cellBounds?.top ?: call.regionTop.coerceIn(0f, 1f)
        val r = cellBounds?.right ?: call.regionRight.coerceIn(l, 1f)
        val b = cellBounds?.bottom ?: call.regionBottom.coerceIn(t, 1f)
        return el.points.any { p -> p.x in l..r && p.y in t..b }
    }

    /**
     * Resolves hybrid spatial grid references (regionCells + gridResolution + centerX/Y + radius)
     * into continuous normalized vector points while leaving explicit coordinate-only specs untouched.
     */
    internal fun resolveHybridSpatialElementSpec(
        spec: ArtistElementSpec,
        canvasWidth: Int = 1000,
        canvasHeight: Int = 1000,
    ): ArtistElementSpec? {
        if (spec.points.isNotEmpty()) return spec
        val hasCells = spec.regionCells.isNotEmpty()
        val hasCenter = spec.centerX != null && spec.centerY != null
        if (!hasCells && !hasCenter) return null

        val res = com.example.ai.artist.spatial.SpatialGridResolution.fromToken(spec.gridResolution)
            ?: com.example.ai.artist.spatial.SpatialGridResolution.MEDIUM
        val gridSpec = com.example.ai.artist.spatial.SpatialGridEngine.specFor(res, canvasWidth, canvasHeight)
        val (anchor, validation) = com.example.ai.artist.spatial.SpatialGridEngine.resolveHybridPoint(
            spec = gridSpec,
            regionCells = spec.regionCells,
            explicitX = spec.centerX,
            explicitY = spec.centerY,
        )
        if (!validation.isValid || anchor == null) return null

        val cellBounds = if (validation.normalizedCells.isNotEmpty()) {
            com.example.ai.artist.spatial.SpatialGridEngine.boundsForCells(gridSpec, validation.normalizedCells)
        } else null

        val shape = spec.shape.uppercase()
        val resolvedPoints: List<ArtistPoint> = when {
            shape == "TEXT" -> listOf(ArtistPoint(anchor.x, anchor.y))
            spec.radius != null && spec.radius.isFinite() && spec.radius > 0f -> {
                val ry = spec.radius.coerceIn(0.004f, 0.49f)
                val aspect = (canvasWidth.toFloat() / canvasHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.45f, 2.25f)
                val keepCircular = shape in setOf("CIRCLE", "DISC", "SPHERE", "OVAL", "SQUARE") ||
                    (shape == "PATH" && spec.isClosedPath)
                val rx = if (keepCircular) (ry / aspect).coerceIn(0.004f, 0.49f) else ry
                val cx = anchor.x
                val cy = anchor.y
                if (shape == "PATH" && spec.isClosedPath) {
                    // Build a smooth 12-point closed circle contour at continuous aspect-safe precision
                    List(12) { idx ->
                        val ang = (idx / 12.0) * Math.PI * 2.0
                        ArtistPoint(
                            x = (cx + rx * kotlin.math.cos(ang).toFloat()).coerceIn(0.005f, 0.995f),
                            y = (cy + ry * kotlin.math.sin(ang).toFloat()).coerceIn(0.005f, 0.995f),
                        )
                    }
                } else {
                    listOf(
                        ArtistPoint((cx - rx).coerceIn(0.005f, 0.995f), (cy - ry).coerceIn(0.005f, 0.995f)),
                        ArtistPoint((cx + rx).coerceIn(0.005f, 0.995f), (cy + ry).coerceIn(0.005f, 0.995f)),
                    )
                }
            }
            cellBounds != null -> {
                when (shape) {
                    "LINE", "ARROW" -> listOf(
                        ArtistPoint(cellBounds.left.coerceIn(0.005f, 0.995f), cellBounds.centerY.coerceIn(0.005f, 0.995f)),
                        ArtistPoint(cellBounds.right.coerceIn(0.005f, 0.995f), cellBounds.centerY.coerceIn(0.005f, 0.995f)),
                    )
                    "PATH" -> listOf(
                        ArtistPoint(cellBounds.left.coerceIn(0.005f, 0.995f), cellBounds.top.coerceIn(0.005f, 0.995f)),
                        ArtistPoint(cellBounds.right.coerceIn(0.005f, 0.995f), cellBounds.top.coerceIn(0.005f, 0.995f)),
                        ArtistPoint(cellBounds.right.coerceIn(0.005f, 0.995f), cellBounds.bottom.coerceIn(0.005f, 0.995f)),
                        ArtistPoint(cellBounds.left.coerceIn(0.005f, 0.995f), cellBounds.bottom.coerceIn(0.005f, 0.995f)),
                    )
                    else -> listOf(
                        ArtistPoint(cellBounds.left.coerceIn(0.005f, 0.995f), cellBounds.top.coerceIn(0.005f, 0.995f)),
                        ArtistPoint(cellBounds.right.coerceIn(0.005f, 0.995f), cellBounds.bottom.coerceIn(0.005f, 0.995f)),
                    )
                }
            }
            else -> listOf(
                ArtistPoint((anchor.x - 0.05f).coerceIn(0.005f, 0.995f), (anchor.y - 0.05f).coerceIn(0.005f, 0.995f)),
                ArtistPoint((anchor.x + 0.05f).coerceIn(0.005f, 0.995f), (anchor.y + 0.05f).coerceIn(0.005f, 0.995f)),
            )
        }
        return spec.copy(points = resolvedPoints)
    }

    fun parseHexColor(hex: String?): Long? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            3 -> {
                val r = clean[0]; val g = clean[1]; val b = clean[2]
                "$r$r$g$g$b$b".toLongOrNull(16)?.let { 0xFF000000L or it }
            }
            4 -> {
                val a = clean[0]; val r = clean[1]; val g = clean[2]; val b = clean[3]
                "$a$a$r$r$g$g$b$b".toLongOrNull(16)
            }
            6 -> clean.toLongOrNull(16)?.let { 0xFF000000L or it }
            8 -> clean.toLongOrNull(16)
            else -> null
        }
    }

    fun parseNamedOrHexColor(raw: String?): Long? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        parseHexColor(clean)?.let { return it }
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
}
