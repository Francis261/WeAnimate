package com.example.viewmodel

import com.example.data.model.AnimationClip
import com.example.data.model.BonePoseKeyframe
import com.example.data.model.CanvasAnnotation
import com.example.data.model.ClipActionType
import com.example.data.model.RigidAttachment
import com.example.data.model.SkeletonData
import com.example.data.model.StrokeElement
import com.example.engine.MotionAnalysisEngine
import com.example.engine.PathEditEngine
import com.example.engine.RigWeightBrushEngine
import com.example.engine.SkeletonEngine
import com.example.engine.WeightBrushMode

/**
 * ViewModel operations backing the Klad-inspired Rigging/Weight-Brush Workspace,
 * Path Control-Point Editor, Pinned Canvas Annotations, and Clips/QC/Export Hub.
 * Every mutation flows through [commitMutation] so full Undo/Redo is preserved.
 */
fun EditorViewModel.createRigPreset(humanoid: Boolean) {
    val label = if (humanoid) "Humanoid Rig" else "Arm Rig"
    commitMutation(historyLabel = "Create $label") { project ->
        val rig = if (humanoid) {
            RigWeightBrushEngine.createHumanoidRig("$label ${project.skeletons.size + 1}")
        } else {
            RigWeightBrushEngine.createArmRig("$label ${project.skeletons.size + 1}")
        }
        project.copy(skeletons = project.skeletons + rig)
    }
    if (!uiState.value.showRigOverlay) toggleRigOverlay()
}

fun EditorViewModel.deleteSkeleton(skeletonId: String) {
    commitMutation(historyLabel = "Delete rig") { project ->
        project.copy(skeletons = project.skeletons.filterNot { it.id == skeletonId })
    }
}

fun EditorViewModel.updateBoneRotation(skeletonId: String, boneId: String, rotationDeg: Float) {
    if (!rotationDeg.isFinite()) return
    commitMutation(recordUndo = false, historyLabel = "Rotate bone") { project ->
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id != skeletonId) sk
                else sk.copy(
                    bones = sk.bones.map { b ->
                        if (b.id != boneId || b.isLocked) b
                        else {
                            val clamped = rotationDeg.coerceIn(b.constraint.minRotationDeg, b.constraint.maxRotationDeg)
                            b.copy(poseTransform = b.poseTransform.copy(localRotationDeg = clamped))
                        }
                    }
                )
            }
        )
    }
}

fun EditorViewModel.updateIkTargetAndSolve(
    skeletonId: String,
    targetId: String,
    targetX: Float? = null,
    targetY: Float? = null,
    bendClockwise: Boolean? = null,
    enabled: Boolean? = null,
    poleX: Float? = null,
    poleY: Float? = null,
) {
    commitMutation(recordUndo = false, historyLabel = "Solve IK") { project ->
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id != skeletonId) sk
                else {
                    val nextTargets = sk.ikTargets.map { t ->
                        if (t.id != targetId) t
                        else t.copy(
                            targetX = targetX?.takeIf { it.isFinite() }?.coerceIn(0.02f, 0.98f) ?: t.targetX,
                            targetY = targetY?.takeIf { it.isFinite() }?.coerceIn(0.02f, 0.98f) ?: t.targetY,
                            bendClockwise = bendClockwise ?: t.bendClockwise,
                            enabled = enabled ?: t.enabled,
                            poleX = poleX?.takeIf { it.isFinite() }?.coerceIn(0.02f, 0.98f) ?: t.poleX,
                            poleY = poleY?.takeIf { it.isFinite() }?.coerceIn(0.02f, 0.98f) ?: t.poleY,
                        )
                    }
                    SkeletonEngine.applyIkTargets(sk.copy(ikTargets = nextTargets)).first
                }
            }
        )
    }
}

fun EditorViewModel.autoWeightSelectedElement(skeletonId: String) {
    val st = uiState.value
    val targetId = st.selectedElementId ?: st.selectedElementIds.firstOrNull() ?: return
    commitMutation(historyLabel = "Auto-weight element") { project ->
        val el = findElementInCurrentFrame(project, st.activeLayerIndex, st.currentFrameIndex, targetId) ?: return@commitMutation project
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id != skeletonId) sk
                else {
                    val binding = SkeletonEngine.computeAutoWeights(el, sk)
                    val rest = sk.skinBindings.filterNot { it.elementId == targetId }
                    sk.copy(skinBindings = rest + binding)
                }
            }
        )
    }
}

fun EditorViewModel.paintWeightBrushOnSelectedElement(
    skeletonId: String,
    boneId: String,
    mode: WeightBrushMode,
    strength: Float,
    centerX: Float,
    centerY: Float,
    radiusNorm: Float = 0.14f,
) {
    val st = uiState.value
    val targetId = st.selectedElementId ?: st.selectedElementIds.firstOrNull() ?: return
    commitMutation(historyLabel = "Paint skin weight (${mode.label})") { project ->
        val el = findElementInCurrentFrame(project, st.activeLayerIndex, st.currentFrameIndex, targetId) ?: return@commitMutation project
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id != skeletonId) sk
                else {
                    val existing = sk.skinBindings.firstOrNull { it.elementId == targetId }
                    val updated = RigWeightBrushEngine.applyWeightBrush(
                        element = el,
                        existingBinding = existing,
                        skeleton = sk,
                        targetBoneId = boneId,
                        centerX = centerX,
                        centerY = centerY,
                        radiusNorm = radiusNorm,
                        strength = strength,
                        mode = mode,
                    )
                    sk.copy(skinBindings = sk.skinBindings.filterNot { it.elementId == targetId } + updated)
                }
            }
        )
    }
}

fun EditorViewModel.rigidAttachSelectedElement(skeletonId: String, boneId: String) {
    val st = uiState.value
    val targetId = st.selectedElementId ?: st.selectedElementIds.firstOrNull() ?: return
    commitMutation(historyLabel = "Rigid attach prop") { project ->
        val el = findElementInCurrentFrame(project, st.activeLayerIndex, st.currentFrameIndex, targetId) ?: return@commitMutation project
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id != skeletonId) sk
                else {
                    val att = RigidAttachment(
                        name = el.label ?: el.partId ?: "Attached Prop",
                        boneId = boneId,
                        elementId = el.id,
                        partId = el.partId,
                    )
                    val cleaned = sk.rigidAttachments.filterNot { it.elementId == el.id }
                    sk.copy(rigidAttachments = cleaned + att)
                }
            }
        )
    }
}

fun EditorViewModel.resetSkeletonRestPose(skeletonId: String) {
    commitMutation(historyLabel = "Reset rig to rest pose") { project ->
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id == skeletonId) SkeletonEngine.resetToRestPose(sk) else sk
            }
        )
    }
}

fun EditorViewModel.saveSkeletonPoseKeyframe(skeletonId: String) {
    val fi = uiState.value.currentFrameIndex
    commitMutation(historyLabel = "Save pose keyframe F${fi + 1}") { project ->
        project.copy(
            skeletons = project.skeletons.map { sk ->
                if (sk.id != skeletonId) sk
                else {
                    val kf = BonePoseKeyframe(
                        frameIndex = fi,
                        boneTransforms = sk.bones.associate { it.id to it.poseTransform },
                        ikTargets = sk.ikTargets.associate { it.id to (it.targetX to it.targetY) },
                    )
                    val next = (sk.poseKeyframes.filterNot { it.frameIndex == fi } + kf).sortedBy { it.frameIndex }
                    sk.copy(poseKeyframes = next)
                }
            }
        )
    }
}

fun EditorViewModel.addCanvasAnnotation(
    text: String,
    frameScoped: Boolean,
    x: Float = 0.5f,
    y: Float = 0.5f,
) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return
    val st = uiState.value
    val safeX = (x.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0.05f, 0.95f)
    val safeY = (y.takeIf { it.isFinite() } ?: 0.5f).coerceIn(0.05f, 0.95f)
    commitMutation(historyLabel = "Add pinned note") { project ->
        val layerId = project.layers.getOrNull(st.activeLayerIndex)?.id
        val note = CanvasAnnotation(
            text = trimmed.take(240),
            x = safeX,
            y = safeY,
            targetLayerId = layerId,
            targetElementId = st.selectedElementId,
            frameIndex = if (frameScoped) st.currentFrameIndex else null,
        )
        project.copy(annotations = project.annotations + note)
    }
}

fun EditorViewModel.toggleCanvasAnnotationResolved(annotationId: String) {
    commitMutation(historyLabel = "Toggle note status") { project ->
        project.copy(
            annotations = project.annotations.map { note ->
                if (note.id == annotationId) note.copy(isResolved = !note.isResolved) else note
            }
        )
    }
}

fun EditorViewModel.deleteCanvasAnnotation(annotationId: String) {
    commitMutation(historyLabel = "Delete pinned note") { project ->
        project.copy(annotations = project.annotations.filterNot { it.id == annotationId })
    }
}

fun EditorViewModel.applyPathEditToSelected(
    historyLabel: String,
    transform: (StrokeElement) -> List<StrokeElement>,
) {
    val st = uiState.value
    val targetId = st.selectedElementId ?: st.selectedElementIds.firstOrNull() ?: return
    val li = st.activeLayerIndex
    val fi = st.currentFrameIndex
    commitMutation(historyLabel = historyLabel) { project ->
        val layer = project.layers.getOrNull(li) ?: return@commitMutation project
        val frame = layer.frames.getOrNull(fi) ?: return@commitMutation project
        val idx = frame.elements.indexOfFirst { it.id == targetId }
        if (idx < 0) return@commitMutation project
        val replacements = transform(frame.elements[idx])
        val nextElements = frame.elements.toMutableList().apply {
            removeAt(idx)
            addAll(idx, replacements)
        }
        val nextFrames = layer.frames.toMutableList().apply { set(fi, frame.copy(elements = nextElements)) }
        val nextLayers = project.layers.toMutableList().apply { set(li, layer.copy(frames = nextFrames)) }
        project.copy(layers = nextLayers)
    }
}

fun EditorViewModel.updateSelectedElementSemantics(
    characterId: String?,
    partId: String?,
    poseRole: String?,
) {
    applyPathEditToSelected("Update part metadata") { el ->
        listOf(
            el.copy(
                characterId = characterId?.trim()?.ifBlank { null },
                partId = partId?.trim()?.ifBlank { null },
                poseRole = poseRole?.trim()?.ifBlank { null },
            )
        )
    }
}

fun EditorViewModel.createClipPreset(actionType: ClipActionType) {
    val fi = uiState.value.currentFrameIndex
    var generatedPoseCount = 0
    var hasSkeleton = false
    commitMutation(historyLabel = "Create ${actionType.label} clip") { project ->
        val sk = project.skeletons.firstOrNull()
        hasSkeleton = sk != null
        val clipDuration = when (actionType) {
            ClipActionType.WALK -> project.frameCount.coerceIn(12, 24)
            ClipActionType.ATTACK -> (project.frameCount - fi).coerceAtLeast(14)
            ClipActionType.RUN -> (project.frameCount - fi).coerceAtLeast(10)
            ClipActionType.JUMP -> (project.frameCount - fi).coerceAtLeast(12)
            else -> (project.frameCount - fi).coerceAtLeast(8)
        }
        val clip = MotionAnalysisEngine.createActionClip(
            actionType = actionType,
            name = "${actionType.label} ${project.animationClips.size + 1}",
            startFrame = fi,
            frameCount = clipDuration,
            fps = project.fps,
            skeletonId = sk?.id,
        )
        val neededFrames = (clip.endFrame + 1).coerceAtLeast(project.frameCount)
        val expandedLayers = if (neededFrames > project.frameCount) {
            project.layers.map { layer ->
                if (layer.frames.size >= neededFrames) layer
                else layer.copy(
                    frames = layer.frames + List(neededFrames - layer.frames.size) { com.example.data.model.FrameData() }
                )
            }
        } else {
            project.layers
        }
        val updatedSkeletons = if (sk != null) {
            val actionKeys = MotionAnalysisEngine.generateActionPoseKeyframes(
                actionType = actionType,
                skeleton = sk,
                startFrame = clip.startFrame,
                frameCount = (clip.endFrame - clip.startFrame + 1).coerceAtLeast(4),
                choreography = clip.name,
            )
            generatedPoseCount = actionKeys.size
            if (actionKeys.isNotEmpty()) {
                val targetFrames = actionKeys.map { it.frameIndex }.toSet()
                val mergedKeys = (sk.poseKeyframes.filterNot { it.frameIndex in targetFrames } + actionKeys)
                    .sortedBy { it.frameIndex }
                val updatedSk = SkeletonEngine.evaluateSkeletonAtFrame(sk.copy(poseKeyframes = mergedKeys), fi)
                project.skeletons.mapIndexed { idx, s -> if (idx == 0) updatedSk else s }
            } else project.skeletons
        } else {
            project.skeletons
        }
        project.copy(
            frameCount = neededFrames,
            layers = expandedLayers,
            skeletons = updatedSkeletons,
            animationClips = project.animationClips + clip,
        )
    }
    if (hasSkeleton && generatedPoseCount > 0) {
        val contactNote = if (actionType == ClipActionType.WALK || actionType == ClipActionType.RUN) " & foot contacts" else ""
        showStatus("${actionType.label} clip created with $generatedPoseCount real pose keyframes$contactNote.")
    } else {
        showStatus("${actionType.label} markers created only (no rig). Add a Humanoid rig to auto-animate poses.")
    }
}

fun EditorViewModel.deleteAnimationClip(clipId: String) {
    commitMutation(historyLabel = "Delete animation clip") { project ->
        project.copy(animationClips = project.animationClips.filterNot { it.id == clipId })
    }
}

/**
 * Inserts a smooth semantic-correspondence in-between frame immediately after the current frame
 * (matching `partId` / `characterId` / `correspondenceGroupId` across start & next frames)
 * so human animators get direct access to the M3 tween engine with full Undo/Redo.
 */
fun EditorViewModel.applySemanticTweenFromCurrentFrame(inBetweenCount: Int = 1) {
    val st = uiState.value
    val li = st.activeLayerIndex
    val fi = st.currentFrameIndex
    val proj = st.project ?: return
    if (proj.frameCount < 2 || fi >= proj.frameCount - 1) return
    val count = inBetweenCount.coerceIn(1, 6)
    commitMutation(historyLabel = "Semantic tween F${fi + 1}→F${fi + 2}") { project ->
        val nextLayers = project.layers.mapIndexed { idx, layer ->
            val start = layer.frames.getOrNull(fi)
            val end = layer.frames.getOrNull(fi + 1)
            if (start == null || end == null) return@mapIndexed layer
            val generated = if (idx == li || start.elements.isNotEmpty() || end.elements.isNotEmpty()) {
                com.example.engine.TweenEngine.generateInBetweensDetailed(
                    startFrame = start,
                    endFrame = end,
                    inBetweenCount = count,
                    easing = com.example.data.model.TweenEasing.EASE_IN_OUT,
                ).frames
            } else {
                List(count) { com.example.data.model.FrameData() }
            }
            val updatedFrames = layer.frames.toMutableList().apply {
                addAll(fi + 1, generated)
            }
            layer.copy(frames = updatedFrames)
        }
        project.copy(
            frameCount = project.frameCount + count,
            layers = nextLayers,
        )
    }
    selectFrame(fi + 1)
}

private fun findElementInCurrentFrame(
    project: com.example.data.model.ProjectData,
    layerIdx: Int,
    frameIdx: Int,
    elementId: String,
): StrokeElement? {
    project.layers.getOrNull(layerIdx)?.frames?.getOrNull(frameIdx)?.elements
        ?.firstOrNull { it.id == elementId }?.let { return it }
    return project.layers.firstNotNullOfOrNull { layer ->
        layer.frames.getOrNull(frameIdx)?.elements?.firstOrNull { it.id == elementId }
    }
}

/**
 * In-process session holder for the authenticated project-scoped [com.example.ai.artist.StudioToolBridge].
 * Zero unauthenticated network listeners are opened.
 */
object StudioBridgeRuntime {
    @Volatile
    var activeSession: com.example.ai.artist.StudioBridgeSession? = null
}

fun EditorViewModel.createLocalBridgeSession(): com.example.ai.artist.StudioBridgeSession? {
    val proj = uiState.value.project ?: return null
    val session = com.example.ai.artist.StudioToolBridge.createSession(projectId = proj.id)
    StudioBridgeRuntime.activeSession = session
    showStatus("Local agent bridge session active for \"${proj.title}\" (30m TTL).")
    return session
}

fun EditorViewModel.revokeLocalBridgeSession() {
    StudioBridgeRuntime.activeSession = StudioBridgeRuntime.activeSession?.let {
        com.example.ai.artist.StudioToolBridge.revokeSession(it)
    }
    showStatus("Local agent bridge session revoked.")
}

fun EditorViewModel.cancelLocalBridgeSession() {
    StudioBridgeRuntime.activeSession = StudioBridgeRuntime.activeSession?.let {
        com.example.ai.artist.StudioToolBridge.cancelSession(it)
    }
    showStatus("Local agent bridge session cancelled.")
}

/**
 * Production entry point connecting callers to [com.example.ai.artist.StudioToolBridge.dispatchWithSession].
 * Every accepted mutation flows through [commitMutation] so full Undo/Redo and autosave apply identically.
 */
fun EditorViewModel.dispatchBridgeCommand(
    request: com.example.ai.artist.StudioBridgeRequest,
    sessionOverride: com.example.ai.artist.StudioBridgeSession? = null,
    bridgeEnabled: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
): com.example.ai.artist.StudioBridgeResponse {
    val st = uiState.value
    val project = st.project ?: return com.example.ai.artist.StudioBridgeResponse(
        ok = false,
        command = request.command,
        message = "No active project open.",
    )
    val session = sessionOverride ?: StudioBridgeRuntime.activeSession
    val resp = com.example.ai.artist.StudioToolBridge.dispatchWithSession(
        project = project,
        request = request,
        session = session,
        bridgeEnabled = bridgeEnabled,
        activeFrameIndex = st.currentFrameIndex,
        activeLayerIndex = st.activeLayerIndex,
        nowMs = nowMs,
    )
    val updated = resp.updatedProject
    if (resp.ok && updated != null && updated != project) {
        commitMutation(recordUndo = true, historyLabel = "Bridge: ${resp.command}") { updated }
    }
    return resp
}
