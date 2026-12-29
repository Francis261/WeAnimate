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
                val idx = ctx.resolveLayerIndex(call.layerName)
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
                val action = runCatching { ClipActionType.valueOf(call.clipActionType.uppercase()) }
                    .getOrDefault(ClipActionType.CUSTOM)
                val sk = ctx.project.skeletons.firstOrNull()
                val clipDur = if (action == ClipActionType.WALK) {
                    if (call.frameCount in 8..60) call.frameCount else ctx.project.frameCount.coerceIn(12, 24)
                } else {
                    ((if (call.endFrameIndex >= fi) call.endFrameIndex else ctx.project.frameCount - 1) - fi + 1).coerceAtLeast(1)
                }
                val clip = if (action == ClipActionType.WALK) {
                    MotionAnalysisEngine.createWalkCycleClip(
                        name = call.clipName.ifBlank { "Walk Cycle" }.take(32),
                        startFrame = fi,
                        frameCount = clipDur,
                        fps = if (call.fps in 4..30) call.fps else ctx.project.fps,
                        skeletonId = sk?.id,
                    )
                } else {
                    val endF = (if (call.endFrameIndex >= fi) call.endFrameIndex else ctx.project.frameCount - 1)
                        .coerceIn(fi, (ctx.project.frameCount - 1).coerceAtLeast(fi))
                    AnimationClip(
                        name = call.clipName.ifBlank { action.label }.take(32),
                        actionType = action,
                        startFrame = fi,
                        endFrame = endF,
                        fps = if (call.fps in 4..30) call.fps else ctx.project.fps,
                        loop = action in setOf(ClipActionType.IDLE, ClipActionType.WALK, ClipActionType.RUN),
                        skeletonId = sk?.id,
                    )
                }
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
                val updatedSkeletons = if (action == ClipActionType.WALK && sk != null) {
                    val walkKeys = MotionAnalysisEngine.generateWalkCyclePoseKeyframes(sk, clip.startFrame, clipDur)
                    poseCount = walkKeys.size
                    val walkFrames = walkKeys.map { it.frameIndex }.toSet()
                    val merged = (sk.poseKeyframes.filterNot { it.frameIndex in walkFrames } + walkKeys).sortedBy { it.frameIndex }
                    val posed = SkeletonEngine.evaluateSkeletonAtFrame(sk.copy(poseKeyframes = merged), fi)
                    ctx.project.skeletons.mapIndexed { idx, s -> if (idx == 0) posed else s }
                } else {
                    ctx.project.skeletons
                }
                ctx.project = ctx.project.copy(
                    frameCount = neededFrames,
                    layers = expandedLayers,
                    skeletons = updatedSkeletons,
                    animationClips = ctx.project.animationClips + clip,
                )
                val poseNote = if (action == ClipActionType.WALK) {
                    if (poseCount > 0) " with $poseCount pose keyframes & foot contacts"
                    else " (markers only — add a rig for auto-animated poses)"
                } else ""
                ctx.applied.add("Created clip \"${clip.name}\" (F${clip.startFrame + 1}–F${clip.endFrame + 1})$poseNote")
            }

            ArtistNativeToolKind.ANALYZE_MOTION -> {
                val idx = ctx.resolveLayerIndex(call.layerName)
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

            else -> return true
        }
        return true
    }
}
