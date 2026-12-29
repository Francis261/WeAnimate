package com.example.ai.artist

import com.example.data.model.AnimationClip
import com.example.data.model.CanvasAnnotation
import com.example.data.model.ClipActionType
import com.example.engine.MotionAnalysisEngine
import com.example.engine.PathEditEngine
import com.example.engine.SkeletonEngine

/**
 * Handlers for M2–M6 native studio operations:
 * - `EDIT_PATH_POINTS`: non-destructive control-point editing via [PathEditEngine]
 * - `ADD_ANNOTATION` / `RESOLVE_ANNOTATION`: pinned canvas notes on `ProjectData.annotations`
 * - `SOLVE_IK`: deterministic 2-bone IK solver via [SkeletonEngine]
 * - `CREATE_ANIMATION_CLIP`: reusable clip creation on `ProjectData.animationClips`
 * - `ANALYZE_MOTION`: foot-slide, jump, discontinuity, loop seam, and IK reachability checks
 */
internal object AiArtistRoadmapToolOps {

    fun execute(
        ctx: ArtistExecContext,
        call: ArtistNativeToolCall,
        fi: Int,
        matchesTarget: (com.example.data.model.StrokeElement, ArtistNativeToolCall) -> Boolean,
    ): Boolean {
        when (call.tool) {
            ArtistNativeToolKind.EDIT_PATH_POINTS -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val layer = ctx.project.layers.getOrNull(idx) ?: return true
                val frame = layer.frames.getOrNull(fi) ?: return true
                var editedCount = 0
                val mode = call.pathEditMode.uppercase().ifBlank { "SMOOTH" }
                val updatedEls = frame.elements.map { el ->
                    if (!matchesTarget(el, call)) el
                    else {
                        editedCount++
                        when (mode) {
                            "MOVE" -> PathEditEngine.movePoint(el, call.pointIndex.coerceAtLeast(0), call.targetX, call.targetY)
                            "INSERT" -> PathEditEngine.insertPoint(el, call.pointIndex.coerceAtLeast(0))
                            "DELETE" -> PathEditEngine.deletePoint(el, call.pointIndex.coerceAtLeast(0))
                            "SIMPLIFY" -> PathEditEngine.simplifyPoints(el, call.tolerance.coerceIn(0.0005f, 0.05f))
                            "TAPER" -> PathEditEngine.applyTaperProfile(el)
                            "TRANSFORM_SEGMENT" -> PathEditEngine.transformSegment(
                                el,
                                startIndex = call.pointIndex.coerceAtLeast(0),
                                endIndex = if (call.endPointIndex >= 0) call.endPointIndex else el.points.lastIndex,
                                offsetX = call.offsetX,
                                offsetY = call.offsetY,
                                scaleX = call.scaleX,
                                scaleY = call.scaleY,
                                rotationDeg = call.rotationDeg,
                            )
                            else -> PathEditEngine.smoothPoints(el, passes = 2, strength = call.intensity.coerceIn(0.1f, 0.9f))
                        }
                    }
                }
                if (editedCount == 0) {
                    ctx.errors.add("No matching element found to edit path points on \"${layer.name}\"")
                } else {
                    val nextFrames = layer.frames.toMutableList()
                    nextFrames[fi] = frame.copy(elements = updatedEls)
                    ctx.replaceLayer(idx, layer.copy(frames = nextFrames))
                    ctx.affectedLayerIds.add(layer.id)
                    ctx.applied.add("Edited path ($mode) on $editedCount element(s) on \"${layer.name}\"")
                }
            }

            ArtistNativeToolKind.ADD_ANNOTATION -> {
                val text = call.annotationText.trim()
                if (text.isEmpty()) {
                    ctx.errors.add("Annotation text cannot be empty")
                    return true
                }
                val layerId = if (call.layerName.isNotBlank()) {
                    ctx.project.layers.firstOrNull { it.name.equals(call.layerName.trim(), ignoreCase = true) }?.id
                } else null
                val note = CanvasAnnotation(
                    text = text.take(240),
                    x = call.targetX.coerceIn(0f, 1f),
                    y = call.targetY.coerceIn(0f, 1f),
                    targetLayerId = layerId,
                    frameIndex = if (call.frameIndex >= 0) fi else null,
                )
                ctx.project = ctx.project.copy(annotations = ctx.project.annotations + note)
                ctx.applied.add("Added pinned note: \"${note.text.take(40)}\"")
            }

            ArtistNativeToolKind.RESOLVE_ANNOTATION -> {
                val targetId = call.annotationId.trim()
                val matchIdx = ctx.project.annotations.indexOfFirst {
                    it.id == targetId || (targetId.isEmpty() && call.annotationText.isNotBlank() && it.text.equals(call.annotationText.trim(), ignoreCase = true))
                }
                if (matchIdx < 0) {
                    ctx.errors.add("Annotation not found to resolve")
                } else {
                    val list = ctx.project.annotations.toMutableList()
                    list[matchIdx] = list[matchIdx].copy(isResolved = true)
                    ctx.project = ctx.project.copy(annotations = list)
                    ctx.applied.add("Resolved note \"${list[matchIdx].text.take(36)}\"")
                }
            }

            ArtistNativeToolKind.SOLVE_IK -> {
                val skIdx = if (call.skeletonName.isNotBlank()) {
                    ctx.project.skeletons.indexOfFirst { it.name.equals(call.skeletonName.trim(), ignoreCase = true) }
                } else 0
                val sk = ctx.project.skeletons.getOrNull(skIdx)
                if (sk == null) {
                    ctx.errors.add("No skeleton found for SOLVE_IK")
                    return true
                }
                val updatedTargets = if (call.ikTargetName.isNotBlank()) {
                    sk.ikTargets.map { t ->
                        if (t.name.equals(call.ikTargetName.trim(), ignoreCase = true)) {
                            t.copy(targetX = call.targetX.coerceIn(0f, 1f), targetY = call.targetY.coerceIn(0f, 1f), enabled = true)
                        } else t
                    }
                } else sk.ikTargets
                val (solved, reach) = SkeletonEngine.applyIkTargets(sk.copy(ikTargets = updatedTargets))
                val nextSkeletons = ctx.project.skeletons.toMutableList().apply { set(skIdx, solved) }
                ctx.project = ctx.project.copy(skeletons = nextSkeletons)
                val unreachable = reach.count { !it.value }
                ctx.applied.add("Solved IK on \"${sk.name}\"${if (unreachable > 0) " ($unreachable unreachable/clamped)" else ""}")
            }

            ArtistNativeToolKind.CREATE_ANIMATION_CLIP -> {
                val action = runCatching { ClipActionType.valueOf(call.clipActionType.uppercase(java.util.Locale.ROOT)) }
                    .getOrDefault(ClipActionType.CUSTOM)
                val sk = ctx.project.skeletons.firstOrNull()
                val defaultDur = when (action) {
                    ClipActionType.WALK -> ctx.project.frameCount.coerceIn(12, 24)
                    ClipActionType.ATTACK -> 14
                    ClipActionType.RUN -> 10
                    ClipActionType.JUMP -> 12
                    ClipActionType.IDLE -> 8
                    else -> ((if (call.endFrameIndex >= fi) call.endFrameIndex else ctx.project.frameCount - 1) - fi + 1).coerceAtLeast(4)
                }
                val clipDur = when {
                    call.frameCount in 4..60 -> call.frameCount
                    call.endFrameIndex >= fi -> (call.endFrameIndex - fi + 1).coerceAtLeast(4)
                    else -> defaultDur
                }
                val clip = MotionAnalysisEngine.createActionClip(
                    actionType = action,
                    name = call.clipName,
                    startFrame = fi,
                    frameCount = clipDur,
                    fps = if (call.fps in 4..30) call.fps else ctx.project.fps,
                    skeletonId = sk?.id,
                )
                val neededFrames = (clip.endFrame + 1).coerceAtLeast(ctx.project.frameCount)
                val expandedLayers = if (neededFrames > ctx.project.frameCount) {
                    ctx.project.layers.map { layer ->
                        if (layer.frames.size >= neededFrames) layer
                        else layer.copy(
                            frames = layer.frames + List(neededFrames - layer.frames.size) { com.example.data.model.FrameData() }
                        )
                    }
                } else {
                    ctx.project.layers
                }
                var poseCount = 0
                val updatedSkeletons = if (sk != null) {
                    val choreographyText = listOf(call.clipName, call.reason).filter { it.isNotBlank() }.joinToString(" ")
                    val actionKeys = MotionAnalysisEngine.generateActionPoseKeyframes(
                        actionType = action,
                        skeleton = sk,
                        startFrame = clip.startFrame,
                        frameCount = (clip.endFrame - clip.startFrame + 1).coerceAtLeast(4),
                        choreography = choreographyText,
                    )
                    poseCount = actionKeys.size
                    if (actionKeys.isNotEmpty()) {
                        val keyFrames = actionKeys.map { it.frameIndex }.toSet()
                        val merged = (sk.poseKeyframes.filterNot { it.frameIndex in keyFrames } + actionKeys).sortedBy { it.frameIndex }
                        val posed = SkeletonEngine.evaluateSkeletonAtFrame(sk.copy(poseKeyframes = merged), fi)
                        ctx.project.skeletons.mapIndexed { idx, s -> if (idx == 0) posed else s }
                    } else ctx.project.skeletons
                } else {
                    ctx.project.skeletons
                }
                ctx.project = ctx.project.copy(
                    frameCount = neededFrames,
                    layers = expandedLayers,
                    skeletons = updatedSkeletons,
                    animationClips = ctx.project.animationClips + clip,
                )
                val poseNote = when {
                    poseCount > 0 -> " with $poseCount pose keyframes${if (clip.footContacts.isNotEmpty()) " & foot contacts" else ""}"
                    sk == null && action != ClipActionType.CUSTOM -> " (markers only — add a rig for auto-animated poses)"
                    else -> ""
                }
                ctx.applied.add("Created clip \"${clip.name}\" (F${clip.startFrame + 1}–F${clip.endFrame + 1})$poseNote")
            }

            ArtistNativeToolKind.ANALYZE_MOTION -> {
                val idx = ctx.resolveLayerIndex(call.layerName, call.layerId, call.layerPurpose, call.layerRole, call.characterId)
                val layer = ctx.project.layers.getOrNull(idx) ?: return true
                val report = MotionAnalysisEngine.analyzeMotion(
                    frames = layer.frames,
                    partId = call.targetLabel.takeIf { it.isNotBlank() },
                    skeleton = ctx.project.skeletons.firstOrNull(),
                )
                if (report.isClean) {
                    ctx.applied.add("Motion QC clean on \"${layer.name}\" (seam=${"%.3f".format(report.loopSeamDistance)})")
                } else {
                    val first = report.issues.first()
                    ctx.applied.add("Motion QC found ${report.issues.size} issue(s): ${first.detail}")
                }
            }

            ArtistNativeToolKind.REGISTER_CHARACTER -> {
                val cid = call.characterId.trim().ifBlank {
                    "char_" + call.characterName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "hero" }
                }
                val existing = ctx.project.characters.firstOrNull { it.characterId == cid }
                val base = existing ?: com.example.data.model.CharacterIdentity(
                    characterId = cid,
                    name = call.characterName.ifBlank { cid },
                )
                val style = if (call.artStyle.isNotBlank()) com.example.data.model.AnimeStyleProfile.resolve(call.artStyle) else base.styleProfile
                val ratio = if (call.headToBodyRatio in 2.0f..9.0f) call.headToBodyRatio else base.proportions.headToBodyRatio
                fun mergePalette(basePal: com.example.data.model.CharacterColorPalette, hex: String): com.example.data.model.CharacterColorPalette {
                    val clean = hex.trim()
                    if (clean.isEmpty()) return basePal
                    return basePal.copy(baseHex = if (clean.startsWith("#")) clean else "#$clean")
                }
                val updated = base.copy(
                    name = call.characterName.ifBlank { base.name },
                    description = call.characterDescription.ifBlank { base.description },
                    styleProfile = style,
                    proportions = base.proportions.copy(headToBodyRatio = ratio),
                    skinPalette = mergePalette(base.skinPalette, call.skinHex),
                    hairPalette = mergePalette(base.hairPalette, call.hairHex),
                    eyePalette = mergePalette(base.eyePalette, call.eyeHex),
                    outfitPalette = mergePalette(base.outfitPalette, call.outfitHex),
                    accentPalette = mergePalette(base.accentPalette, call.colorHex),
                    eyeShape = call.eyeShape.ifBlank { base.eyeShape },
                    hairstyle = call.hairstyle.ifBlank { base.hairstyle },
                    clothingDescription = call.clothingDescription.ifBlank { base.clothingDescription },
                    distinguishingFeatures = call.features.ifEmpty { base.distinguishingFeatures },
                    accessories = call.accessories.ifEmpty { base.accessories },
                )
                val nextChars = if (existing != null) {
                    ctx.project.characters.map { if (it.characterId == cid) updated else it }
                } else {
                    ctx.project.characters + updated
                }
                ctx.project = ctx.project.copy(characters = nextChars)
                ctx.applied.add("${if (existing != null) "Updated" else "Registered"} character \"${updated.name}\" ($cid, ${updated.styleProfile.name})")
            }

            ArtistNativeToolKind.CREATE_MODEL_SHEET -> {
                val cid = call.characterId.trim()
                val base = ctx.project.characters.firstOrNull {
                    (cid.isNotBlank() && it.characterId == cid) ||
                        (call.characterName.isNotBlank() && it.name.equals(call.characterName.trim(), ignoreCase = true))
                } ?: AiStudioSceneBuilders.defaultSilverWarriorIdentity().let { def ->
                    def.copy(
                        characterId = cid.ifBlank { def.characterId },
                        name = call.characterName.ifBlank { def.name },
                        description = call.characterDescription.ifBlank { def.description },
                        skinPalette = if (call.skinHex.isNotBlank()) def.skinPalette.copy(baseHex = call.skinHex) else def.skinPalette,
                        hairPalette = if (call.hairHex.isNotBlank()) def.hairPalette.copy(baseHex = call.hairHex) else def.hairPalette,
                        eyePalette = if (call.eyeHex.isNotBlank()) def.eyePalette.copy(baseHex = call.eyeHex) else def.eyePalette,
                        outfitPalette = if (call.outfitHex.isNotBlank()) def.outfitPalette.copy(baseHex = call.outfitHex) else def.outfitPalette,
                        accentPalette = if (call.colorHex.isNotBlank()) def.accentPalette.copy(baseHex = call.colorHex) else def.accentPalette,
                        distinguishingFeatures = call.features.ifEmpty { def.distinguishingFeatures },
                        accessories = call.accessories.ifEmpty { def.accessories },
                    )
                }
                val sheet = AiStudioSceneBuilders.buildCharacterModelSheet(base)
                val neededFrames = ctx.project.frameCount.coerceAtLeast(1)
                val addedLayerIds = mutableListOf<String>()
                var addedEls = 0
                val nextLayers = ctx.project.layers.toMutableList()
                sheet.layers.forEach { sheetLayer ->
                    val elList = sheetLayer.frames.firstOrNull()?.elements.orEmpty()
                    addedEls += elList.size
                    val frames = List(neededFrames) { com.example.data.model.FrameData(elements = elList) }
                    val existingIdx = nextLayers.indexOfFirst {
                        AnimationTaskManager.normalizeLayerKey(it.name) == AnimationTaskManager.normalizeLayerKey(sheetLayer.name)
                    }
                    val finalLayer: com.example.data.model.LayerData
                    val finalIdx: Int
                    val isNew: Boolean
                    if (existingIdx >= 0) {
                        finalIdx = existingIdx
                        finalLayer = nextLayers[existingIdx].copy(frames = frames)
                        nextLayers[existingIdx] = finalLayer
                        isNew = false
                    } else {
                        finalLayer = sheetLayer.copy(frames = frames)
                        nextLayers.add(finalLayer)
                        finalIdx = nextLayers.lastIndex
                        isNew = true
                        ctx.createdLayerIds.add(finalLayer.id)
                    }
                    addedLayerIds.add(finalLayer.id)
                    ctx.affectedLayerIds.add(finalLayer.id)
                    ctx.task = AnimationTaskManager.registerLayer(
                        task = ctx.task,
                        layer = finalLayer,
                        orderIndex = finalIdx,
                        frameCount = neededFrames,
                        purpose = "MODEL_SHEET",
                        role = "LINE_ART",
                        characterOrObject = base.characterId,
                        taskId = call.taskId,
                        isNewlyCreated = isNew,
                    )
                    ctx.task = AnimationTaskManager.recordFrameWork(ctx.task, finalLayer, 0 until neededFrames, neededFrames, call.taskId)
                }
                val nextChars = if (ctx.project.characters.any { it.characterId == base.characterId }) {
                    ctx.project.characters
                } else {
                    ctx.project.characters + base
                }
                ctx.project = ctx.project.copy(
                    layers = nextLayers,
                    characters = nextChars,
                )
                ctx.elementsAdded += addedEls
                ctx.activeLayerIdx = (ctx.project.layers.lastIndex).coerceAtLeast(0)
                ctx.applied.add("Created Front/3-4/Side/Back model sheet for \"${base.name}\" ($addedEls elements)")
            }

            else -> return true
        }
        return true
    }
}
