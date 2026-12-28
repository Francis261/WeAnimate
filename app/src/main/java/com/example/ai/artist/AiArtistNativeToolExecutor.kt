package com.example.ai.artist

import com.example.data.model.BrushStyle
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
)

/**
 * Native Studio Drawing Engine executor operating directly on WeAnimate's real
 * [ProjectData], [LayerData], and [StrokeElement] document model so every stroke,
 * curve, gradient, layer, group, and FX pass created by the AI remains 100% editable.
 */
object AiArtistNativeToolExecutor {

    fun executeBatch(
        initialProject: ProjectData,
        initialTask: ArtistTaskState,
        frameIndex: Int,
        initialActiveLayerIndex: Int,
        calls: List<ArtistNativeToolCall>,
        userConfirmedDestructive: Boolean = false,
        availableSymbols: List<SymbolItem> = emptyList(),
    ): NativeArtistExecOutcome {
        val ctx = ArtistExecContext(
            project = initialProject,
            task = initialTask,
            activeLayerIdx = initialActiveLayerIndex.coerceIn(0, (initialProject.layers.size - 1).coerceAtLeast(0)),
            frameIndex = frameIndex.coerceIn(0, (initialProject.frameCount - 1).coerceAtLeast(0)),
            availableSymbols = availableSymbols,
            userConfirmedDestructive = userConfirmedDestructive,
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
            if (call.tool == ArtistNativeToolKind.DRAW_ELEMENTS ||
                call.tool == ArtistNativeToolKind.ADD_PARTICLES ||
                call.tool == ArtistNativeToolKind.ADD_ACTION_BURST
            ) {
                val sig = if (call.operationId.isNotBlank()) {
                    "op:${call.operationId}"
                } else {
                    AiArtistWorkingMemory.computeOpSignature("$activeStageId:F$fi", call)
                }
                if (sig in ctx.task.executedOpSignatures) {
                    skippedDuplicates++
                    ctx.opResults.add(
                        DrawingOpResult(
                            operationId = opId,
                            tool = call.tool,
                            status = DrawingOpStatus.SKIPPED_DUPLICATE,
                            summary = "Skipped duplicate operation",
                            warnings = validation.warnings,
                        )
                    )
                    continue
                }
                ctx.task = ctx.task.copy(executedOpSignatures = ctx.task.executedOpSignatures + sig)
            }
            val appliedBefore = ctx.applied.size
            val errorsBefore = ctx.errors.size
            val createdElsBefore = ctx.createdElementIds.size
            val createdLayersBefore = ctx.createdLayerIds.size
            ctx.affectedFrameIndices.add(fi)

            when (call.tool) {
                ArtistNativeToolKind.CREATE_LAYER -> {
                    val name = call.layerName.ifBlank { ctx.task.currentStage?.targetLayerName ?: "AI Layer" }
                    val idx = ctx.findOrCreateLayer(name, call.layerRole)
                    val layer = applyLayerFlags(ctx.project.layers[idx], call)
                    ctx.replaceLayer(idx, layer)
                    ctx.activeLayerIdx = idx
                    ctx.applied.add("Created/selected layer \"${layer.name}\"")
                }

                ArtistNativeToolKind.SELECT_LAYER -> {
                    val idx = ctx.project.layers.indexOfFirst { it.name.equals(call.layerName.trim(), ignoreCase = true) }
                    if (idx >= 0) {
                        ctx.activeLayerIdx = idx
                        ctx.applied.add("Selected layer \"${ctx.project.layers[idx].name}\"")
                    } else {
                        ctx.errors.add("Layer \"${call.layerName}\" not found")
                    }
                }

                ArtistNativeToolKind.SET_LAYER_PROPS -> {
                    val idx = ctx.resolveLayerIndex(call.layerName)
                    val target = ctx.project.layers.getOrNull(idx)
                    if (target != null) {
                        val next = applyLayerFlags(target, call)
                        ctx.replaceLayer(idx, next)
                        ctx.applied.add("Updated \"${next.name}\" props")
                    }
                }

                ArtistNativeToolKind.CLEAR_LAYER -> {
                    val idx = ctx.resolveLayerIndex(call.layerName)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val hasContent = target.frames.getOrNull(fi)?.elements?.isNotEmpty() == true
                    val isUserLayer = target.id !in ctx.task.aiAuthoredLayerIds
                    if (isUserLayer && hasContent && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Clear existing layer?",
                            detail = "The AI wants to clear \"${target.name}\", which contains your existing artwork.",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
                        )
                        break
                    }
                    val frames = target.frames.toMutableList()
                    while (frames.size <= fi) frames.add(FrameData())
                    frames[fi] = frames[fi].copy(elements = emptyList())
                    ctx.replaceLayer(idx, target.copy(frames = frames))
                    ctx.applied.add("Cleared \"${target.name}\" on F${fi + 1}")
                }

                ArtistNativeToolKind.SET_BACKGROUND -> {
                    val topColor = parseHexColor(call.colorHex)
                    val bottomColor = parseHexColor(call.gradientBottomHex.ifBlank { call.secondaryHex })
                    if (topColor != null) {
                        if (bottomColor != null && bottomColor != topColor) {
                            val bgIdx = ctx.project.layers.indexOfFirst { it.isBackgroundFill }
                            val gradLayer = LayerData(
                                name = call.layerName.ifBlank { "AI Sky / BG" }.take(28),
                                frames = List(ctx.project.frameCount.coerceAtLeast(1)) { FrameData() },
                                isBackgroundFill = true,
                                backgroundGradientTopArgb = topColor,
                                backgroundGradientBottomArgb = bottomColor,
                            )
                            ctx.project = if (bgIdx >= 0) {
                                replaceLayer(ctx.project, bgIdx, gradLayer.copy(id = ctx.project.layers[bgIdx].id))
                            } else {
                                ctx.project.copy(backgroundColorArgb = topColor, layers = listOf(gradLayer) + ctx.project.layers)
                            }
                            if (bgIdx < 0) ctx.activeLayerIdx++
                            ctx.task = ctx.task.copy(aiAuthoredLayerIds = ctx.task.aiAuthoredLayerIds + gradLayer.id)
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
                        newPalette = (call.layerName.ifBlank { "AI Artist Palette" }) to colors
                        ctx.task = ctx.task.copy(paletteHexes = call.hexColors.take(8))
                        ctx.applied.add("Applied ${colors.size}-color palette")
                    }
                }

                ArtistNativeToolKind.DRAW_ELEMENTS -> {
                    if (call.elements.isEmpty()) continue
                    val targetIdx = if (call.layerName.isNotBlank()) ctx.findOrCreateLayer(call.layerName, call.layerRole) else ctx.activeLayerIdx
                    ctx.activeLayerIdx = targetIdx
                    val targetLayer = ctx.project.layers[targetIdx]
                    val converted = call.elements.mapNotNull { spec ->
                        val base = toNativeStrokeElement(spec) ?: return@mapNotNull null
                        val tagId = ctx.ensureTrackerTag(spec.trackerTagName)
                        if (tagId != null) base.copy(trackerTagId = tagId) else base
                    }
                    if (converted.isNotEmpty()) {
                        val frames = targetLayer.frames.toMutableList()
                        while (frames.size <= fi) frames.add(FrameData())
                        val cur = frames[fi]
                        frames[fi] = cur.copy(elements = cur.elements + converted)
                        ctx.replaceLayer(targetIdx, targetLayer.copy(frames = frames))
                        val addedIds = converted.map { it.id }
                        ctx.elementsAdded += converted.size
                        ctx.createdElementIds.addAll(addedIds)
                        ctx.affectedLayerIds.add(targetLayer.id)
                        ctx.task = ctx.task.copy(
                            aiAuthoredElementIds = ctx.task.aiAuthoredElementIds + addedIds,
                        )
                        ctx.applied.add("Drew ${converted.size} element(s) on \"${targetLayer.name}\" (F${fi + 1})")
                    }
                }

                ArtistNativeToolKind.ERASE_REGION -> {
                    val idx = ctx.resolveLayerIndex(call.layerName)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val hasUserEls = f.elements.any { it.id !in ctx.task.aiAuthoredElementIds && elementInRegion(it, call) }
                    if (hasUserEls && !ctx.userConfirmedDestructive && !call.confirmed) {
                        ctx.pendingConfirm = ArtistPendingConfirmation(
                            title = "Erase region on existing art?",
                            detail = "The AI wants to erase strokes inside a region on \"${target.name}\".",
                            affectedLayerName = target.name,
                            toolKind = call.tool,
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
                    val idx = ctx.resolveLayerIndex(call.layerName)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val newColor = parseHexColor(call.colorHex) ?: continue
                    val gradEnd = parseHexColor(call.secondaryHex)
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
                    val idx = ctx.resolveLayerIndex(call.layerName)
                    val target = ctx.project.layers.getOrNull(idx) ?: continue
                    val f = target.frames.getOrNull(fi) ?: continue
                    val matching = f.elements.filter { matchesTarget(it, call) }
                    if (matching.isEmpty()) continue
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
                                val dx = (p.x - cx) * sx
                                val dy = (p.y - cy) * sy
                                val rx = dx * cosA - dy * sinA + cx + call.offsetX
                                val ry = dx * sinA + dy * cosA + cy + call.offsetY
                                NormalizedPoint(rx.coerceIn(0.01f, 0.99f), ry.coerceIn(0.01f, 0.99f), p.pressure)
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
                    val idx = ctx.resolveLayerIndex(call.layerName)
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
                    val idx = ctx.resolveLayerIndex(call.layerName)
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
                        val idx = ctx.resolveLayerIndex(call.layerName)
                        val target = ctx.project.layers.getOrNull(idx) ?: continue
                        val (cleaned, removed) = StrokeCleanupEngine.cleanupLayer(target, fi, smoothPasses = 2, simplifyTolerance = 0.005f)
                        ctx.replaceLayer(idx, cleaned)
                        ctx.applied.add("Smoothed \"${target.name}\" ($removed pts cleaned)")
                    }
                }

                ArtistNativeToolKind.ADD_CEL_SHADE -> {
                    val srcIdx = ctx.resolveLayerIndex(call.layerName)
                    val src = ctx.project.layers.getOrNull(srcIdx) ?: continue
                    val mode = runCatching { CelShadeMode.valueOf(call.preset.uppercase()) }.getOrDefault(CelShadeMode.DUAL_TONE)
                    val shadow = parseHexColor(call.colorHex) ?: 0xFF282048L
                    val rim = parseHexColor(call.secondaryHex) ?: 0xFFFFF5B8L
                    val cel = CelShadeEngine.generateCelPassLayer(src, mode, shadowColorArgb = shadow, rimColorArgb = rim, passOpacity = call.intensity.coerceIn(0.25f, 0.85f))
                    val nextLayers = ctx.project.layers.toMutableList()
                    nextLayers.add((srcIdx + 1).coerceAtMost(nextLayers.size), cel)
                    ctx.project = ctx.project.copy(layers = nextLayers)
                    ctx.task = ctx.task.copy(aiAuthoredLayerIds = ctx.task.aiAuthoredLayerIds + cel.id)
                    ctx.applied.add("Added ${mode.label} pass over \"${src.name}\"")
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
                    val fxLayer = LayerData(name = "FX ${preset.label}", frames = frames)
                    ctx.project = ctx.project.copy(layers = ctx.project.layers + fxLayer)
                    ctx.task = ctx.task.copy(aiAuthoredLayerIds = ctx.task.aiAuthoredLayerIds + fxLayer.id)
                    ctx.applied.add("Added ${preset.label} FX layer")
                }

                ArtistNativeToolKind.SET_DIRECTOR_STYLE -> {
                    parseHexColor(call.colorHex)?.let {
                        ctx.project = ctx.project.copy(backgroundColorArgb = it)
                        ctx.applied.add("BG ${call.colorHex}")
                    }
                    if (call.fps in 4..30) {
                        ctx.project = ctx.project.copy(fps = call.fps)
                        ctx.applied.add("${call.fps} FPS")
                    }
                    if (call.overlayMode.isNotBlank()) {
                        runCatching { ScreenOverlayMode.valueOf(call.overlayMode.uppercase()) }.getOrNull()?.let {
                            ctx.project = ctx.project.copy(screenOverlay = ScreenOverlayConfig(mode = it, intensity = call.intensity.coerceIn(0.12f, 0.8f)))
                            ctx.applied.add("Overlay: ${it.label}")
                        }
                    }
                    if (call.letterbox.isNotBlank()) {
                        runCatching { LetterboxPreset.valueOf(call.letterbox.uppercase()) }.getOrNull()?.let {
                            ctx.project = ctx.project.copy(letterboxPreset = it)
                            ctx.applied.add("Letterbox: ${it.label}")
                        }
                    }
                    if (call.safeZone.isNotBlank()) {
                        runCatching { SafeZoneMode.valueOf(call.safeZone.uppercase()) }.getOrNull()?.let {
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
                    val keepGoing = AiArtistExtendedToolOps.execute(ctx, call, ::matchesTarget)
                    if (!keepGoing) {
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
            val newErrors = ctx.errors.drop(errorsBefore)
            val newApplied = ctx.applied.drop(appliedBefore)
            val opStatus = when {
                ctx.pendingConfirm != null -> DrawingOpStatus.NEEDS_CONFIRMATION
                newErrors.isNotEmpty() && newApplied.isEmpty() -> DrawingOpStatus.FAILED
                else -> DrawingOpStatus.SUCCEEDED
            }
            ctx.opResults.add(
                DrawingOpResult(
                    operationId = opId,
                    tool = call.tool,
                    status = opStatus,
                    affectedLayerIds = if (ctx.createdLayerIds.size > createdLayersBefore) {
                        ctx.createdLayerIds.toList()
                    } else {
                        listOfNotNull(ctx.project.layers.getOrNull(ctx.activeLayerIdx)?.id)
                    },
                    affectedElementIds = if (ctx.createdElementIds.size > createdElsBefore) {
                        ctx.createdElementIds.toList().takeLast(ctx.createdElementIds.size - createdElsBefore)
                    } else emptyList(),
                    affectedFrameIndices = listOf(fi),
                    summary = newApplied.joinToString(" · "),
                    warnings = validation.warnings,
                    errors = newErrors,
                    recommendedNextInspection = if (call.tool == ArtistNativeToolKind.DRAW_ELEMENTS) ArtistViewportMode.FULL_CANVAS else null,
                )
            )
            if (ctx.pendingConfirm != null) break
        }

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
    fun toNativeStrokeElement(spec: ArtistElementSpec): StrokeElement? {
        if (spec.points.isEmpty()) return null
        if (spec.points.any { !it.x.isFinite() || !it.y.isFinite() }) return null
        if (!spec.opacity.isFinite()) return null
        val isEraser = spec.shape.uppercase() == "ERASER_PATH"
        val colorArgb = parseHexColor(spec.colorHex) ?: 0xFF16161DL
        val fillArgb = parseHexColor(spec.fillHex)
        val gradEnd = parseHexColor(spec.gradientEndHex)
        val rawPts = spec.points.map {
            NormalizedPoint(it.x.coerceIn(0.01f, 0.99f), it.y.coerceIn(0.01f, 0.99f), 1f)
        }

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
            )
        }

        val shapeKind = when (spec.shape.uppercase()) {
            "LINE" -> ShapeKind.LINE
            "OVAL" -> ShapeKind.OVAL
            "RECT" -> ShapeKind.RECT
            "TRIANGLE" -> ShapeKind.TRIANGLE
            "STAR" -> ShapeKind.STAR
            "ARROW" -> ShapeKind.ARROW
            else -> null
        }

        val finalPts = when {
            shapeKind != null && rawPts.size == 1 -> {
                val c = rawPts.first()
                listOf(
                    NormalizedPoint((c.x - 0.06f).coerceIn(0.01f, 0.99f), (c.y - 0.06f).coerceIn(0.01f, 0.99f)),
                    NormalizedPoint((c.x + 0.06f).coerceIn(0.01f, 0.99f), (c.y + 0.06f).coerceIn(0.01f, 0.99f)),
                )
            }
            shapeKind != null -> listOf(rawPts.first(), rawPts.last())
            spec.smoothCurve && rawPts.size >= 3 -> catmullRomSmooth(rawPts, subdivisions = 4)
            else -> rawPts
        }

        val brush = runCatching { BrushStyle.valueOf(spec.brushStyle.uppercase()) }
            .getOrDefault(if (spec.filled) BrushStyle.GOUACHE else BrushStyle.PEN)
        val gradStyle = when {
            gradEnd == null -> GradientStyle.NONE
            spec.gradientStyle.equals("RADIAL", ignoreCase = true) -> GradientStyle.RADIAL
            spec.gradientStyle.equals("LINEAR", ignoreCase = true) -> GradientStyle.LINEAR
            spec.filled -> GradientStyle.LINEAR
            else -> GradientStyle.NONE
        }

        return StrokeElement(
            points = finalPts,
            colorArgb = colorArgb,
            strokeWidthNorm = spec.strokeWidth.coerceIn(0.002f, 0.09f),
            opacity = spec.opacity.coerceIn(0.05f, 1f),
            brushStyle = brush,
            isEraser = isEraser,
            shapeKind = shapeKind,
            shapeFilled = shapeKind != null && spec.filled,
            fillColorArgb = if (shapeKind == null && spec.filled) (fillArgb ?: colorArgb) else fillArgb,
            gradientStyle = gradStyle,
            gradientEndColorArgb = if (gradStyle != GradientStyle.NONE) gradEnd else null,
            tapered = spec.tapered,
            alphaClipped = spec.alphaClipped,
            blurStrength = spec.blurStrength.coerceIn(0f, 1f),
            groupId = spec.groupTag.takeIf { it.isNotBlank() }?.let { "grp_${it.replace(" ", "_")}" },
            label = spec.label.takeIf { it.isNotBlank() },
            characterId = spec.characterId.takeIf { it.isNotBlank() },
            partId = spec.partId.takeIf { it.isNotBlank() },
            correspondenceGroupId = spec.correspondenceGroupId.takeIf { it.isNotBlank() },
            poseRole = spec.poseRole.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Smoothly subdivides control points using centripetal-like Catmull-Rom interpolation
     * so organic curves look hand-inked instead of jagged polygons.
     */
    internal fun catmullRomSmooth(
        pts: List<NormalizedPoint>,
        subdivisions: Int = 4,
    ): List<NormalizedPoint> {
        if (pts.size < 3 || subdivisions <= 1) return pts
        val out = ArrayList<NormalizedPoint>((pts.size - 1) * subdivisions + 1)
        for (i in 0 until pts.size - 1) {
            val p0 = pts[(i - 1).coerceAtLeast(0)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[(i + 2).coerceAtMost(pts.lastIndex)]
            for (s in 0 until subdivisions) {
                val t = s.toFloat() / subdivisions.toFloat()
                val t2 = t * t
                val t3 = t2 * t
                val x = 0.5f * (
                    (2f * p1.x) +
                        (-p0.x + p2.x) * t +
                        (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
                        (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3
                    )
                val y = 0.5f * (
                    (2f * p1.y) +
                        (-p0.y + p2.y) * t +
                        (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
                        (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3
                    )
                out.add(NormalizedPoint(x.coerceIn(0.01f, 0.99f), y.coerceIn(0.01f, 0.99f), 1f))
            }
        }
        out.add(pts.last())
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
        val l = call.regionLeft.coerceIn(0f, 1f)
        val t = call.regionTop.coerceIn(0f, 1f)
        val r = call.regionRight.coerceIn(l, 1f)
        val b = call.regionBottom.coerceIn(t, 1f)
        return el.points.any { p -> p.x in l..r && p.y in t..b }
    }

    fun parseHexColor(hex: String?): Long? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        return when (clean.length) {
            6 -> clean.toLongOrNull(16)?.let { 0xFF000000L or it }
            8 -> clean.toLongOrNull(16)
            else -> null
        }
    }
}
