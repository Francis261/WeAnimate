package com.example.ai.artist

import com.example.ai.AiAnimeBackdropEngine
import com.example.ai.AiArtStylePreset
import com.example.ai.AiImageQuality
import com.example.ai.AiMediaMode
import com.example.ai.AiMotionPreset
import com.example.ai.AiStudioPropEngine
import com.example.ai.AiVideoReviewRequest
import com.example.ai.AiVideoReviewScope
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import java.util.UUID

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

/**
 * Migrated studio scene, backdrop, prop, production, timeline, video review, and media asset
 * handlers executed inside the single unified Native AI Artist pipeline.
 */
internal object AiArtistSceneAndPropOps {

    fun execute(ctx: ArtistExecContext, call: ArtistNativeToolCall, fi: Int): Boolean = when (call.tool) {
        ArtistNativeToolKind.PAINT_ANIME_BACKDROP -> {
            val requestedPreset = call.preset.ifBlank { call.prompt.ifBlank { call.layerName } }
            val (resolvedPreset, elements) = AiAnimeBackdropEngine.generateBackdrop(
                preset = requestedPreset,
                primaryHex = call.colorHex,
                secondaryHex = call.secondaryHex,
                accentHex = call.gradientBottomHex,
            )
            val layerName = call.layerName.ifBlank {
                resolvedPreset.split('_').joinToString(" ") { w ->
                    w.lowercase().replaceFirstChar { it.uppercase() }
                } + " BG"
            }.take(28)
            val frames = List(ctx.project.frameCount.coerceAtLeast(1)) {
                FrameData(elements = elements.map { it.copy(id = UUID.randomUUID().toString()) })
            }
            val blend = runCatching { LayerBlendMode.valueOf(call.blendMode.uppercase()) }.getOrDefault(LayerBlendMode.NORMAL)
            val existing = AnimationTaskManager.findReusableLayer(
                project = ctx.project,
                task = ctx.task,
                requestedLayerId = call.layerId,
                requestedName = layerName,
                purpose = "BACKGROUND",
                role = "BACKGROUND",
                characterOrObject = call.characterId,
            )
            val targetIdx: Int
            val bgLayer: LayerData
            if (existing != null && !existing.isLocked) {
                targetIdx = ctx.project.layers.indexOfFirst { it.id == existing.id }
                bgLayer = existing.copy(
                    name = layerName,
                    frames = frames,
                    opacity = if (call.opacity in 0.2f..1f) call.opacity else existing.opacity,
                    blendMode = blend,
                )
                ctx.replaceLayer(targetIdx, bgLayer)
            } else {
                bgLayer = LayerData(
                    name = layerName,
                    frames = frames,
                    opacity = if (call.opacity in 0.2f..1f) call.opacity else 1f,
                    blendMode = blend,
                )
                ctx.project = ctx.project.copy(layers = listOf(bgLayer) + ctx.project.layers)
                targetIdx = 0
                ctx.createdLayerIds.add(bgLayer.id)
            }
            ctx.activeLayerIdx = targetIdx
            ctx.affectedLayerIds.add(bgLayer.id)
            ctx.elementsAdded += elements.size
            ctx.task = AnimationTaskManager.registerLayer(
                task = ctx.task,
                layer = bgLayer,
                orderIndex = targetIdx,
                frameCount = ctx.project.frameCount,
                purpose = "BACKGROUND",
                role = "BACKGROUND",
                characterOrObject = call.characterId,
                taskId = call.taskId,
                isNewlyCreated = existing == null || existing.isLocked,
            )
            ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, bgLayer, frames.indices, ctx.project.frameCount, call.taskId)
            ctx.applied.add("${if (existing != null && !existing.isLocked) "Updated" else "Painted"} backdrop \"$layerName\" (id=${bgLayer.id}, $resolvedPreset, ${elements.size} shapes × ${frames.size}F)")
            true
        }

        ArtistNativeToolKind.PLACE_STUDIO_PROP -> {
            val rawPreset = call.preset.ifBlank { call.layerName.ifBlank { "WOODEN_TABLE" } }
            val targetSy = call.targetSurfaceY ?: if (call.cameraCenterY != 0.5f) call.cameraCenterY else 0.66f
            val propWidth = if (call.scaleX != 1f) call.scaleX else 0.58f
            val prop = AiStudioPropEngine.generateProp(
                preset = rawPreset,
                centerX = call.cameraCenterX,
                surfaceY = targetSy,
                widthNorm = propWidth,
                primaryHex = call.colorHex,
                secondaryHex = call.secondaryHex,
            )
            val layerName = call.layerName.ifBlank { prop.displayName }.take(28)
            val frames = List(ctx.project.frameCount.coerceAtLeast(1)) {
                FrameData(elements = prop.elements.map { it.copy(id = UUID.randomUUID().toString()) })
            }
            val blend = runCatching { LayerBlendMode.valueOf(call.blendMode.uppercase()) }.getOrDefault(LayerBlendMode.NORMAL)
            val existing = AnimationTaskManager.findReusableLayer(
                project = ctx.project,
                task = ctx.task,
                requestedLayerId = call.layerId,
                requestedName = layerName,
                purpose = "PROP",
                role = call.layerRole,
                characterOrObject = call.characterId,
            )
            val insertIdx: Int
            val propLayer: LayerData
            if (existing != null && !existing.isLocked) {
                insertIdx = ctx.project.layers.indexOfFirst { it.id == existing.id }
                propLayer = existing.copy(
                    name = layerName,
                    frames = frames,
                    opacity = if (call.opacity in 0.05f..1f) call.opacity else existing.opacity,
                    blendMode = blend,
                )
                ctx.replaceLayer(insertIdx, propLayer)
            } else {
                propLayer = LayerData(
                    name = layerName,
                    frames = frames,
                    opacity = if (call.opacity in 0.05f..1f) call.opacity else 1f,
                    blendMode = blend,
                )
                insertIdx = AiArtistQualityPolicy.findInsertIndexForStaticLayer(ctx.project.layers, layerName)
                val nextLayers = ctx.project.layers.toMutableList().apply { add(insertIdx, propLayer) }
                ctx.project = ctx.project.copy(layers = nextLayers)
                ctx.createdLayerIds.add(propLayer.id)
            }
            ctx.activeLayerIdx = insertIdx
            ctx.affectedLayerIds.add(propLayer.id)
            ctx.elementsAdded += prop.elements.size
            ctx.task = AnimationTaskManager.registerLayer(
                task = ctx.task,
                layer = propLayer,
                orderIndex = insertIdx,
                frameCount = ctx.project.frameCount,
                purpose = "PROP",
                role = call.layerRole.ifBlank { "DETAILS" },
                characterOrObject = call.characterId,
                taskId = call.taskId,
                isNewlyCreated = existing == null || existing.isLocked,
            )
            ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, propLayer, frames.indices, ctx.project.frameCount, call.taskId)
            val alignNotes = mutableListOf<String>()
            if (call.alignLayerName.isNotBlank()) {
                val curLayers = ctx.project.layers
                val targetIdx = curLayers.indexOfFirst { it.id == call.alignLayerName.trim() }
                    .takeIf { it >= 0 }
                    ?: curLayers.indexOfFirst { it.name.equals(call.alignLayerName.trim(), ignoreCase = true) }
                        .takeIf { it >= 0 }
                    ?: curLayers.indexOfFirst { it.name.contains(call.alignLayerName.trim(), ignoreCase = true) }
                val targetLayer = curLayers.getOrNull(targetIdx)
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
                    ctx.replaceLayer(targetIdx, alignedLayer)
                    alignNotes.add("aligned \"${targetLayer.name}\" ($note)")
                }
            }
            ctx.applied.add("${if (existing != null && !existing.isLocked) "Updated" else "Placed"} \"$layerName\" (id=${propLayer.id}, ${prop.preset}, ${prop.elements.size} parts)${if (alignNotes.isNotEmpty()) " · ${alignNotes.joinToString(", ")}" else ""}")
            true
        }

        ArtistNativeToolKind.PLACE_OBJECT_BLUEPRINT -> {
            val rawPreset = call.preset.ifBlank { call.assetName.ifBlank { call.layerName.ifBlank { "ANIME_BUST" } } }
            val landmarks = AiArtistAnchorEngine.collectLandmarks(ctx.project, fi)
            var cx = call.centerX ?: if (call.cameraCenterX != 0.5f) call.cameraCenterX else 0.50f
            var cy = call.centerY ?: if (call.cameraCenterY != 0.5f) call.cameraCenterY else 0.54f
            if (call.attachTo.isNotBlank()) {
                AiArtistAnchorEngine.findLandmark(call.attachTo, landmarks)?.let { parent ->
                    val target = AiArtistAnchorEngine.resolveAnchorPoint(call.anchor, parent.bounds)
                    cx = target.x
                    cy = target.y
                }
            }
            val bpScale = if (call.scaleX != 1f) call.scaleX else 1.0f
            val bp = AiStudioBlueprintEngine.generateBlueprint(
                presetRaw = rawPreset,
                centerX = cx,
                centerY = cy,
                scale = bpScale,
                aspectRatio = ctx.project.aspectRatio,
                primaryHex = call.colorHex,
                secondaryHex = call.secondaryHex,
                accentHex = call.gradientBottomHex,
                skinHex = call.skinHex,
                hairHex = call.hairHex,
                eyeHex = call.eyeHex,
                outfitHex = call.outfitHex,
                features = (call.features + listOfNotNull(call.hairstyle.takeIf { it.isNotBlank() }, call.reason.takeIf { it.isNotBlank() })).joinToString(" "),
            )
            val layerName = call.layerName.ifBlank { bp.displayName }.take(28)
            val staged = if (call.attachTo.isBlank()) {
                AiArtistSceneLayoutEngine.stageElements(
                    elements = bp.elements,
                    project = ctx.project,
                    frameIndex = fi,
                    layerName = layerName,
                    existingLayerId = call.layerId,
                    placeRelation = call.placeRelation,
                    relativeTo = call.relativeTo,
                    depthPlaneRaw = call.depthPlane,
                    spacingRaw = call.spacing,
                    snapToSurface = call.snapToSurface || call.anchor.equals("ON_SURFACE", true) || call.anchor.equals("GROUND", true),
                    avoidOverlap = call.avoidOverlap,
                    allowOverlap = call.allowOverlap,
                    isSkyHint = bp.preset == "CLOUD" || bp.preset == "BIRD",
                )
            } else {
                // Attached blueprints (e.g., lantern mounted on house edge) stay locked to their anchor
                var attachedEls = bp.elements
                if (call.snapToSurface || call.anchor.equals("ON_SURFACE", true) || call.anchor.equals("GROUND", true)) {
                    AiArtistSceneLayoutEngine.unionBounds(attachedEls)?.let { uBox ->
                        AiArtistAnchorEngine.findNearestSurfaceY(uBox, landmarks)?.let { surfY ->
                            attachedEls = AiArtistSceneLayoutEngine.translateElements(attachedEls, 0f, surfY - uBox.maxY)
                        }
                    }
                }
                AiArtistSceneLayoutEngine.StagedResult(attachedEls, AiArtistSceneLayoutEngine.unionBounds(attachedEls), 1f, false, false)
            }
            val finalEls = staged.elements
            val targetIdx = ctx.findOrCreateLayer(
                name = layerName,
                role = call.layerRole.ifBlank { if (bp.isStatic) "DETAILS" else "CHARACTER" },
                layerId = call.layerId,
                purpose = call.layerPurpose.ifBlank { if (bp.isStatic) "PROP" else "CHARACTER" },
                characterOrObject = call.characterId.ifBlank { layerName },
                taskId = call.taskId,
                allowIndependentCreate = call.layerName.isNotBlank(),
            )
            val targetLayer = ctx.project.layers[targetIdx]
            if (targetLayer.isLocked) {
                ctx.errors.add("PLACE_OBJECT_BLUEPRINT skipped — \"${targetLayer.name}\" is locked")
            } else {
                val frames = targetLayer.frames.toMutableList()
                while (frames.size < ctx.project.frameCount) frames.add(FrameData())
                val spanAll = call.applyToAllFrames || bp.isStatic
                val targetFrames = if (spanAll) frames.indices.toList() else listOf(fi)
                val addedIds = mutableListOf<String>()
                targetFrames.forEach { tIdx ->
                    val els = if (targetFrames.size == 1) finalEls else finalEls.map { it.copy(id = UUID.randomUUID().toString()) }
                    addedIds.addAll(els.map { it.id })
                    frames[tIdx] = frames[tIdx].copy(elements = frames[tIdx].elements + els)
                }
                val updated = targetLayer.copy(frames = frames)
                ctx.replaceLayer(targetIdx, updated)
                val finalIdx = staged.zOrderRefLayerId?.let { refId ->
                    val reordered = AiArtistSceneLayoutEngine.reorderLayerRelative(
                        layers = ctx.project.layers,
                        movingLayerId = updated.id,
                        refLayerId = refId,
                        insertBelow = staged.insertBelowRef,
                    )
                    ctx.project = ctx.project.copy(layers = reordered)
                    reordered.indexOfFirst { it.id == updated.id }.takeIf { it >= 0 } ?: targetIdx
                } ?: targetIdx
                ctx.activeLayerIdx = finalIdx
                ctx.elementsAdded += finalEls.size
                ctx.createdElementIds.addAll(addedIds)
                ctx.affectedLayerIds.add(updated.id)
                ctx.affectedFrameIndices.addAll(targetFrames)
                ctx.task = ctx.task.copy(aiAuthoredElementIds = ctx.task.aiAuthoredElementIds + addedIds)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updated, targetFrames, ctx.project.frameCount, call.taskId)
                val stageTag = staged.summaryNote.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                ctx.applied.add("Placed blueprint \"$layerName\" (${bp.preset}, ${finalEls.size} editable parts × ${targetFrames.size}F$stageTag)")
            }
            true
        }

        ArtistNativeToolKind.ANIMATE_PARTS -> {
            val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
            val targetLayer = ctx.project.layers.getOrNull(idx)
            if (targetLayer == null) {
                ctx.errors.add("ANIMATE_PARTS skipped — no matching layer \"${call.layerName}\"")
            } else if (targetLayer.isLocked) {
                ctx.errors.add("ANIMATE_PARTS skipped — \"${targetLayer.name}\" is locked")
            } else {
                val presetRaw = call.motion.ifBlank { call.preset }
                val preset = com.example.engine.SmartMotionPreset.fromToken(presetRaw)
                    ?: com.example.engine.SmartPartMotionEngine.suggestPresetsForLayer(targetLayer, fi).first()
                val maxF = (ctx.project.frameCount - 1).coerceAtLeast(0)
                val fromF = if (call.frameIndex >= 0) call.frameIndex.coerceIn(0, maxF) else 0
                val toF = if (call.endFrameIndex >= 0) call.endFrameIndex.coerceIn(fromF, maxF) else maxF
                val animated = com.example.engine.SmartPartMotionEngine.animateLayer(
                    layer = targetLayer,
                    preset = preset,
                    startFrame = fromF,
                    endFrame = toF,
                    totalFrames = ctx.project.frameCount,
                    aspectRatio = ctx.project.aspectRatio,
                    intensity = if (call.intensity > 0f) call.intensity else 1.0f,
                    cycles = call.motionCycles,
                    travelX = call.motionTravelX,
                    sourceFrame = fi.coerceIn(0, maxF),
                )
                ctx.replaceLayer(idx, animated)
                ctx.activeLayerIdx = idx
                ctx.affectedLayerIds.add(animated.id)
                ctx.affectedFrameIndices.addAll(fromF..toF)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, animated, fromF..toF, ctx.project.frameCount, call.taskId)
                ctx.applied.add("Animated \"${animated.name}\" with ${preset.displayName} (F${fromF + 1}..F${toF + 1})")
            }
            true
        }

        ArtistNativeToolKind.SET_SCENE_LIGHTING -> {
            val presetToken = call.preset.ifBlank { call.motion.ifBlank { "GOLDEN_SUNSET" } }
            val preset = com.example.engine.SceneLightingPreset.fromToken(presetToken)
                ?: com.example.engine.SceneLightingPreset.GOLDEN_SUNSET
            val maxF = (ctx.project.frameCount - 1).coerceAtLeast(0)
            val targetFrames = if (call.applyToAllFrames || (call.frameIndex < 0 && call.endFrameIndex < 0)) {
                (0..maxF).toList()
            } else {
                val fromF = if (call.frameIndex >= 0) call.frameIndex.coerceIn(0, maxF) else fi
                val toF = if (call.endFrameIndex >= 0) call.endFrameIndex.coerceIn(fromF, maxF) else fromF
                (fromF..toF).toList()
            }
            ctx.project = com.example.engine.SceneLightingEngine.applySceneLighting(
                project = ctx.project,
                preset = preset,
                intensity = if (call.intensity > 0f) call.intensity else preset.defaultIntensity,
                customAngleDeg = call.lightAngleDeg,
                targetFrames = targetFrames,
                onlyLayerName = call.layerName,
            )
            ctx.affectedFrameIndices.addAll(targetFrames)
            ctx.applied.add("Applied unified ${preset.displayName} lighting across ${targetFrames.size} frame(s)")
            true
        }

        ArtistNativeToolKind.TRANSFORM_LAYER_FRAMES -> {
            val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
            val targetLayer = ctx.project.layers.getOrNull(idx)
            if (targetLayer == null) {
                ctx.errors.add("TRANSFORM_LAYER_FRAMES skipped — no matching layer")
            } else if (targetLayer.isLocked) {
                ctx.errors.add("TRANSFORM_LAYER_FRAMES skipped — \"${targetLayer.name}\" is locked")
            } else {
                val maxF = (targetLayer.frames.size - 1).coerceAtLeast(0)
                val fromF = if (call.frameIndex >= 0) call.frameIndex.coerceIn(0, maxF) else 0
                val toF = if (call.endFrameIndex >= 0) call.endFrameIndex.coerceIn(fromF, maxF) else maxF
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
                ctx.replaceLayer(idx, alignedLayer)
                ctx.activeLayerIdx = idx
                ctx.affectedLayerIds.add(targetLayer.id)
                ctx.applied.add("Aligned \"${targetLayer.name}\" F${fromF + 1}..F${toF + 1} ($note)")
            }
            true
        }

        ArtistNativeToolKind.CREATE_PRODUCTION -> {
            val targetCount = if (call.frameCount in 4..24) call.frameCount else ctx.project.frameCount.coerceIn(8, 16)
            val targetFps = if (call.fps in 6..30) call.fps else ctx.project.fps
            val bgArgb = AiArtistNativeToolExecutor.parseNamedOrHexColor(call.gradientBottomHex.ifBlank { call.colorHex })
                ?: ctx.project.backgroundColorArgb
            val resizedExisting = ctx.project.layers.map { layer ->
                val padded = layer.frames.toMutableList()
                while (padded.size < targetCount) padded.add(FrameData())
                layer.copy(frames = padded.take(targetCount))
            }
            val prodFrames = MutableList(targetCount) { FrameData() }
            var totalEls = 0
            val fallbackEls = call.elements.mapNotNull { AiArtistNativeToolExecutor.toNativeStrokeElement(it) }
            if (call.frames.isNotEmpty()) {
                val sorted = call.frames.sortedBy { it.frameIndex }
                val keyedIndices = sorted.map { it.frameIndex.coerceIn(0, targetCount - 1) }.distinct().sorted()
                sorted.forEach { spec ->
                    val idx = spec.frameIndex.coerceIn(0, targetCount - 1)
                    val els = spec.elements.mapNotNull { AiArtistNativeToolExecutor.toNativeStrokeElement(it) }.ifEmpty { fallbackEls }
                    totalEls += els.size
                    ctx.createdElementIds.addAll(els.map { it.id })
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
                interpolateProductionFrames(prodFrames, keyedIndices)
            } else if (fallbackEls.isNotEmpty()) {
                totalEls = fallbackEls.size
                for (i in 0 until targetCount) {
                    val cloned = fallbackEls.map { it.copy(id = UUID.randomUUID().toString()) }
                    ctx.createdElementIds.addAll(cloned.map { it.id })
                    prodFrames[i] = FrameData(elements = cloned)
                }
            }
            val layerName = call.layerName.ifBlank { "AI Production" }.take(28)
            val existingLayer = AnimationTaskManager.findReusableLayer(
                project = ctx.project.copy(frameCount = targetCount, layers = resizedExisting),
                task = ctx.task,
                requestedLayerId = call.layerId,
                requestedName = layerName,
                purpose = call.layerPurpose,
                role = call.layerRole,
                characterOrObject = call.characterId,
            )
            if (existingLayer != null && !existingLayer.isLocked) {
                val exIdx = resizedExisting.indexOfFirst { it.id == existingLayer.id }
                val updatedLayer = existingLayer.copy(frames = prodFrames)
                val nextLayers = resizedExisting.toMutableList().apply { set(exIdx, updatedLayer) }
                ctx.project = ctx.project.copy(
                    frameCount = targetCount,
                    fps = targetFps,
                    backgroundColorArgb = bgArgb,
                    layers = nextLayers,
                )
                ctx.activeLayerIdx = exIdx
                ctx.affectedLayerIds.add(updatedLayer.id)
                ctx.elementsAdded += totalEls
                ctx.task = AnimationTaskManager.registerLayer(ctx.task, updatedLayer, exIdx, targetCount, call.layerPurpose, call.layerRole, call.characterId, call.taskId, isNewlyCreated = false)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, updatedLayer, prodFrames.indices, targetCount, call.taskId)
                ctx.applied.add("Updated production \"${updatedLayer.name}\" (id=${updatedLayer.id}, $targetCount F @ ${targetFps}fps, $totalEls keyed shapes)")
            } else {
                val prodLayer = LayerData(name = layerName, frames = prodFrames)
                ctx.project = ctx.project.copy(
                    frameCount = targetCount,
                    fps = targetFps,
                    backgroundColorArgb = bgArgb,
                    layers = resizedExisting + prodLayer,
                )
                ctx.activeLayerIdx = ctx.project.layers.lastIndex
                ctx.createdLayerIds.add(prodLayer.id)
                ctx.affectedLayerIds.add(prodLayer.id)
                ctx.elementsAdded += totalEls
                ctx.task = AnimationTaskManager.registerLayer(ctx.task, prodLayer, ctx.activeLayerIdx, targetCount, call.layerPurpose, call.layerRole, call.characterId, call.taskId, isNewlyCreated = true)
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, prodLayer, prodFrames.indices, targetCount, call.taskId)
                ctx.applied.add("Built production \"$layerName\" (id=${prodLayer.id}, $targetCount F @ ${targetFps}fps, $totalEls keyed shapes)")
            }
            true
        }

        ArtistNativeToolKind.RENAME_LAYER -> {
            val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
            val newName = call.assetName.ifBlank { call.targetLayerName.ifBlank { call.prompt } }.trim().take(28)
            val target = ctx.project.layers.getOrNull(idx)
            if (target != null && newName.isNotEmpty()) {
                val renamed = target.copy(name = newName)
                ctx.replaceLayer(idx, renamed)
                ctx.activeLayerIdx = idx
                ctx.task = AnimationTaskManager.registerLayer(
                    task = ctx.task,
                    layer = renamed,
                    orderIndex = idx,
                    frameCount = ctx.project.frameCount,
                    isNewlyCreated = false,
                )
                ctx.applied.add("Renamed \"${target.name}\" → \"$newName\" (id=${target.id})")
            } else {
                ctx.errors.add("RENAME_LAYER skipped — provide layerName and assetName")
            }
            true
        }

        ArtistNativeToolKind.DUPLICATE_FRAME -> {
            val maxF = (ctx.project.frameCount - 1).coerceAtLeast(0)
            val srcF = if (call.frameIndex >= 0) call.frameIndex.coerceIn(0, maxF) else fi
            val dstF = if (call.endFrameIndex >= 0) call.endFrameIndex.coerceIn(0, maxF) else (srcF + 1).coerceIn(0, maxF)
            val targetLayerIdx = if (call.layerName.isNotBlank() || call.layerId.isNotBlank()) {
                ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
            } else -1
            val updatedLayers = ctx.project.layers.mapIndexed { lIdx, layer ->
                if (targetLayerIdx >= 0 && lIdx != targetLayerIdx) layer
                else {
                    val srcFrame = layer.frames.getOrNull(srcF) ?: FrameData()
                    val cloned = srcFrame.copy(elements = srcFrame.elements.map { it.copy(id = UUID.randomUUID().toString()) })
                    val nextFrames = layer.frames.toMutableList()
                    while (nextFrames.size <= dstF) nextFrames.add(FrameData())
                    nextFrames[dstF] = cloned
                    layer.copy(frames = nextFrames)
                }
            }
            ctx.project = ctx.project.copy(layers = updatedLayers)
            ctx.project.layers.getOrNull(targetLayerIdx.takeIf { it >= 0 } ?: ctx.activeLayerIdx)?.let { touched ->
                ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, touched, listOf(dstF), ctx.project.frameCount, call.taskId)
            }
            ctx.requestedJumpToFrame = dstF
            ctx.applied.add("Duplicated F${srcF + 1} → F${dstF + 1}")
            true
        }

        ArtistNativeToolKind.RESIZE_TIMELINE -> {
            val nextCount = if (call.frameCount in 1..120) call.frameCount else ctx.project.frameCount
            val nextFps = if (call.fps in 6..30) call.fps else ctx.project.fps
            val resizedLayers = ctx.project.layers.map { layer ->
                val padded = layer.frames.toMutableList()
                while (padded.size < nextCount) padded.add(FrameData())
                layer.copy(frames = padded.take(nextCount))
            }
            ctx.project = ctx.project.copy(frameCount = nextCount, fps = nextFps, layers = resizedLayers)
            ctx.applied.add("Resized timeline to ${nextCount}F @ ${nextFps}fps")
            true
        }

        ArtistNativeToolKind.REVIEW_VIDEO -> {
            val rawScope = call.scope.ifBlank { call.preset }.uppercase()
            val scope = when {
                "SCENE" in rawScope -> AiVideoReviewScope.SCENE
                "ALL" in rawScope -> AiVideoReviewScope.ALL
                else -> AiVideoReviewScope.RANGE
            }
            val startF = if (call.frameIndex >= 0) call.frameIndex else 0
            val durF = when {
                call.durationFrames > 0 -> call.durationFrames
                call.endFrameIndex >= 0 && call.frameIndex >= 0 -> (call.endFrameIndex - call.frameIndex + 1).coerceAtLeast(1)
                else -> 0
            }
            ctx.requestedReviewVideo = AiVideoReviewRequest(
                scope = scope,
                startFrame = startF,
                durationFrames = durF,
                sceneIndex = if (call.sceneIndex >= 0) call.sceneIndex else -1,
                fpsOverride = if (call.fps > 0) call.fps else 0,
            )
            ctx.applied.add("Queued video review (${scope.name})")
            true
        }

        ArtistNativeToolKind.GENERATE_IMAGE_ASSET -> {
            val imgPrompt = call.prompt.ifBlank { call.layerName }
            if (imgPrompt.isNotBlank()) {
                val mode = runCatching { AiMediaMode.valueOf(call.mediaMode.uppercase(java.util.Locale.ROOT)) }.getOrDefault(AiMediaMode.BACKGROUND)
                val quality = runCatching { AiImageQuality.valueOf(call.quality.uppercase(java.util.Locale.ROOT)) }
                    .getOrDefault(if (mode == AiMediaMode.SPRITE_CLIP) AiImageQuality.STUDIO_PRO else AiImageQuality.FAST)
                val style = runCatching { AiArtStylePreset.valueOf(call.artStyle.uppercase(java.util.Locale.ROOT)) }.getOrDefault(AiArtStylePreset.ANIME_CEL)
                val motion = runCatching { AiMotionPreset.valueOf(call.motion.uppercase(java.util.Locale.ROOT)) }.getOrDefault(AiMotionPreset.CUSTOM)
                ctx.mediaRequests.add(
                    AiMediaRequest(
                        prompt = imgPrompt,
                        layerName = call.layerName.ifBlank { call.assetName }.take(28),
                        mediaMode = mode,
                        quality = quality,
                        artStyle = style,
                        motion = motion,
                        spriteFrames = if (call.spriteFrames in listOf(4, 6, 8)) call.spriteFrames else 4,
                        removeBg = call.removeBg,
                    )
                )
                ctx.applied.add("Queued AI media: ${mode.name} (${style.name})")
            } else {
                ctx.errors.add("GENERATE_IMAGE_ASSET skipped — empty prompt")
            }
            true
        }

        else -> false
    }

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
            nextFrames.getOrNull(fi)?.let(AiArtistQualityPolicy::computeFrameWorldBounds)?.let { fi to it }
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
                "seated on y=${"%.2f".format(surfaceY)} (arc ${(arcScale * 100).toInt()}%, $updatedCount F)"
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

    internal fun interpolateProductionFrames(
        prodFrames: MutableList<FrameData>,
        keyedIndices: List<Int>,
    ) {
        if (prodFrames.isEmpty() || keyedIndices.isEmpty()) return
        val firstKey = keyedIndices.first()
        val lastKey = keyedIndices.last()

        for (i in 0 until firstKey) {
            prodFrames[i] = prodFrames[firstKey].copy(
                tag = FrameTag.NONE,
                elements = prodFrames[firstKey].elements.map { it.copy(id = UUID.randomUUID().toString()) },
            )
        }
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
                            id = UUID.randomUUID().toString(),
                            opacity = lerp(ea.opacity, eb.opacity, t),
                            strokeWidthNorm = lerp(ea.strokeWidthNorm, eb.strokeWidthNorm, t),
                            points = ea.points.zip(eb.points).map { (pa, pb) ->
                                NormalizedPoint(
                                    x = lerp(pa.x, pb.x, t),
                                    y = lerp(pa.y, pb.y, t),
                                    pressure = lerp(pa.pressure, pb.pressure, t),
                                )
                            },
                        )
                    }
                } else {
                    a.elements.map { it.copy(id = UUID.randomUUID().toString()) }
                }
                prodFrames[idx] = FrameData(
                    elements = nextEls,
                    transform = nextTransform,
                    tag = FrameTag.INBETWEEN,
                )
            }
        }
        for (i in (lastKey + 1) until prodFrames.size) {
            prodFrames[i] = prodFrames[lastKey].copy(
                tag = FrameTag.NONE,
                elements = prodFrames[lastKey].elements.map { it.copy(id = UUID.randomUUID().toString()) },
            )
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
