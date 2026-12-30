package com.example.ai.artist.director

import android.graphics.Bitmap
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.AnimationTaskStatus
import com.example.ai.artist.AiToolEditorContext
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistPlanResponse
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.DirectorUiSummary
import com.example.ai.artist.NativeArtistExecOutcome
import com.example.data.model.BonePoseKeyframe
import com.example.data.model.BoneTransform
import com.example.data.model.FrameData
import com.example.data.model.ProjectData
import com.example.data.model.SkeletonData
import com.example.data.model.SymbolItem
import com.example.engine.SkeletonEngine
import java.io.File
import java.util.Locale

/**
 * Central AI Animation Director coordinating WeAnimate's existing Native AI Artist pipeline.
 *
 * Architectural boundary:
 * - Does NOT independently implement drawing, rendering, layer storage, or project serialization.
 * - Delegates those responsibilities strictly to [ProjectData], [AnimationTaskManager],
 *   [AiArtistNativeToolExecutor], [AiStudioInspector]/[CanvasRenderer], and [AiArtistWorkingMemory].
 * - Enforces deterministic planning, dependency order, stable layer ID reuse, revision checking,
 *   Intent -> Execution -> Verification separation, milestone checkpoints, safe rollback,
 *   and 7-state completion gating ([DirectorCompletionStatus]).
 */
object AiAnimationDirector {

    data class DirectorSession(
        val plan: AnimationPlan,
        val task: ArtistTaskState,
        val overallStatus: DirectorCompletionStatus,
        val checkpoints: List<DirectorCheckpoint> = emptyList(),
        val lastQualityEvaluation: AiDirectorQualityEvaluation? = null,
        val lastError: DirectorError? = null,
        val visualReviewCompleted: Boolean = false,
        val lastVisionReviewRevision: Long = -1L,
        val lastVisionReviewSource: String = "UNREVIEWED",
        val verifications: List<VerificationResult> = emptyList(),
    )

    private val NON_CHARACTER_EXEMPT_PURPOSES = setOf(
        "BACKGROUND", "PROP", "POLISH", "FX", "SHADING", "HIGHLIGHT", "SHADOW", "SKETCH",
    )

    /**
     * Authoritative check distinguishing a real completed frame drawing from a single
     * accidental rough stroke (reusing [AiArtistQualityPolicy] sparse-draw standards).
     */
    fun hasMeaningfulFrameArtwork(frame: FrameData, purpose: String): Boolean {
        if (!AnimationTaskManager.frameHasVisibleArtwork(frame)) return false
        if (!frame.backgroundImagePath.isNullOrBlank()) return true
        val normPurpose = purpose.trim().uppercase()
        if (normPurpose in NON_CHARACTER_EXEMPT_PURPOSES) return true
        val visibleEls = frame.elements.filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
        if (visibleEls.isEmpty()) return false
        if (visibleEls.all { !it.textContent.isNullOrBlank() }) return true
        // Require at least 3 visible elements (matching AiArtistQualityPolicy sparse threshold 1..2)
        // or a multi-point filled illustration shape/bitmap fill.
        return visibleEls.size >= 3 || visibleEls.any { it.fillBitmapPath != null }
    }

    data class DirectedStepResult(
        val session: DirectorSession,
        val project: ProjectData,
        val execOutcome: NativeArtistExecOutcome,
        val verification: VerificationResult?,
        val adjacentPreview: AdjacentFramePreview?,
        val directive: DirectorStepDirective,
    )

    /**
     * Initializes a new Director session from a user request and live [ProjectData].
     * Reuses any pre-existing compatible layers, expands the timeline if the user asked for
     * more frames than the blank project currently has, and persists an initial checkpoint.
     */
    fun initializeSession(
        userRequest: String,
        project: ProjectData,
        projectRevision: Long = 1L,
        modelPlan: ArtistPlanResponse? = null,
        memoryDir: File? = null,
        sceneId: String = "scene_001",
    ): Pair<DirectorSession, ProjectData> {
        var basePlan = AiAnimationPlanner.createPlan(userRequest, project, sceneId)
        if (modelPlan != null) {
            basePlan = AiAnimationPlanner.mergeWithModelPlan(basePlan, modelPlan)
        }

        // Ensure project timeline has enough frames without duplicating layers.
        val neededFrames = basePlan.totalFrames.coerceAtLeast(project.frameCount)
        val sizedProject = if (neededFrames > project.frameCount) {
            project.copy(
                frameCount = neededFrames,
                fps = basePlan.fps,
                layers = project.layers.map { l ->
                    if (l.frames.size >= neededFrames) l
                    else l.copy(frames = l.frames + List(neededFrames - l.frames.size) { FrameData() })
                },
            )
        } else {
            project
        }

        // Bind any pre-existing layers deterministically before creating anything.
        val boundLayerSpecs = basePlan.layerSpecs.map { spec ->
            val existing = AiLayerManager.findExistingLayer(
                project = sizedProject,
                task = ArtistTaskState(originalRequest = userRequest, mainObjective = basePlan.objective),
                purpose = spec.purpose,
                characterId = spec.characterId,
                layerName = spec.layerName,
            )
            if (existing != null) spec.copy(boundLayerId = existing.id) else spec
        }
        val boundPlan = basePlan.copy(
            projectId = sizedProject.id,
            layerSpecs = boundLayerSpecs,
            totalFrames = sizedProject.frameCount,
        )

        val stages = AiAnimationPlanner.toArtistStages(boundPlan)
        val animTasks = AiAnimationPlanner.toAnimationTaskComponents(boundPlan, sizedProject)
        val seedTask = ArtistTaskState(
            projectId = sizedProject.id,
            originalRequest = userRequest,
            mainObjective = boundPlan.objective,
            styleNotes = boundPlan.styleNotes,
            paletteHexes = boundPlan.paletteHexes,
            completionCriteria = boundPlan.qualityCriteria,
            stages = stages,
            activeStageIndex = 0,
            animationTasks = animTasks,
            activeFrameIndex = 0,
            projectRevision = projectRevision,
            lastOperation = "Plan created: ${boundPlan.components.size} component(s), ${boundPlan.totalFrames}F @ ${boundPlan.fps}fps",
        )
        val (reconciledTask, _) = AnimationTaskManager.reconcile(seedTask, sizedProject, projectRevision)
        val syncedPlan = syncPlanFromLiveState(boundPlan, reconciledTask, sizedProject)

        val checkpoints = if (memoryDir != null) {
            AiArtistWorkingMemory.save(memoryDir, reconciledTask)
            AiRecoveryManager.savePlan(memoryDir, syncedPlan)
            val cp = DirectorCheckpoint(
                kind = DirectorCheckpointKind.PLAN_CREATED,
                label = "Animation plan created (${syncedPlan.components.size} components)",
                projectId = sizedProject.id,
                projectRevision = projectRevision,
                taskSnapshot = reconciledTask,
                planSnapshot = syncedPlan,
                aiCreatedLayerIdsAtPoint = reconciledTask.aiAuthoredLayerIds,
                aiCreatedElementIdsAtPoint = reconciledTask.aiAuthoredElementIds,
            )
            AiRecoveryManager.saveCheckpoint(memoryDir, cp)
        } else {
            emptyList()
        }

        return DirectorSession(
            plan = syncedPlan,
            task = reconciledTask,
            overallStatus = DirectorCompletionStatus.IN_PROGRESS,
            checkpoints = checkpoints,
        ) to sizedProject
    }

    /**
     * Reconciles persisted state against the real [ProjectData] and produces the next
     * authoritative [DirectorStepDirective]. Resolves discrepancies between model beliefs
     * and actual editor frame/layer state before issuing work.
     */
    fun prepareNextStepDirective(
        session: DirectorSession,
        project: ProjectData,
        liveRevision: Long,
        editorFrameIndex: Int,
        editorActiveLayerId: String? = null,
    ): Pair<DirectorSession, DirectorStepDirective> {
        val (reconciledTask, reconReport) = AnimationTaskManager.reconcile(session.task, project, liveRevision)
        val syncedPlan = syncPlanFromLiveState(session.plan, reconciledTask, project)
        val runnable = AiAnimationPlanner.getRunnableComponents(syncedPlan)
        val activeComp = runnable.firstOrNull()

        if (activeComp == null) {
            val allAccepted = syncedPlan.components.all { it.status == DirectorCompletionStatus.ACCEPTED }
            val nextStatus = if (allAccepted) DirectorCompletionStatus.ACCEPTED else DirectorCompletionStatus.BLOCKED
            val blockedComp = syncedPlan.components.firstOrNull { it.status == DirectorCompletionStatus.BLOCKED }
            val blockMsg = when {
                allAccepted -> ""
                blockedComp != null -> blockedComp.outstandingCorrections.firstOrNull()
                    ?: "Blocked on \"${blockedComp.title}\" — layer missing, locked, or awaiting reconciliation."
                else -> "No runnable components — check blocked dependencies or locked layers."
            }
            val errCode = when {
                blockMsg.contains("locked", ignoreCase = true) -> "LAYER_LOCKED"
                blockMsg.contains("missing", ignoreCase = true) || blockMsg.contains("deleted", ignoreCase = true) -> "LAYER_MISSING"
                else -> "DIRECTIVE_BLOCKED"
            }
            val blockErr = if (allAccepted) null else {
                session.lastError?.takeIf { it.code in setOf("LAYER_MISSING", "LAYER_LOCKED", "STALE_REVISION") }
                    ?: DirectorError(
                        code = errCode,
                        message = blockMsg,
                        recoverable = true,
                        relatedLayerId = blockedComp?.let { bc ->
                            syncedPlan.layerSpecs.firstOrNull { it.specId == bc.layerSpecId }?.boundLayerId
                        }.orEmpty(),
                    )
            }
            val updated = session.copy(plan = syncedPlan, task = reconciledTask, overallStatus = nextStatus, lastError = blockErr)
            return updated to DirectorStepDirective(
                canProceed = false,
                status = nextStatus,
                component = blockedComp,
                targetLayerId = "",
                targetLayerName = blockedComp?.targetLayerName.orEmpty(),
                targetFrameIndex = editorFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                recommendedInspectMode = ArtistViewportMode.CONTACT_SHEET,
                poseInstruction = "",
                progressLabel = if (allAccepted) "Accepted — all components complete" else blockMsg,
                blockReason = blockMsg,
            )
        }

        // Strict target resolution: if a layer ID was already bound to this component and disappeared,
        // BLOCK immediately — NEVER silently rebind to an unrelated layer!
        val boundSpec = syncedPlan.layerSpecs.firstOrNull { it.specId == activeComp.layerSpecId }
        val taskComp = reconciledTask.animationTasks.firstOrNull { it.id == activeComp.id }
        val expectedBoundId = boundSpec?.boundLayerId.orEmpty()
            .ifBlank { taskComp?.expectedLayerId.orEmpty() }
            .ifBlank { taskComp?.layerId.orEmpty() }
        if (expectedBoundId.isNotBlank()) {
            val liveBound = project.layers.firstOrNull { it.id == expectedBoundId }
            if (liveBound == null) {
                val msg = "Missing target layer \"${activeComp.targetLayerName}\" ($expectedBoundId) — reconciliation or manual review required."
                val blockedPlan = syncedPlan.copy(
                    components = syncedPlan.components.map { c ->
                        if (c.id == activeComp.id) c.copy(
                            status = DirectorCompletionStatus.BLOCKED,
                            outstandingCorrections = (c.outstandingCorrections + msg).distinct().takeLast(6),
                        ) else c
                    }
                )
                val blockedTask = AnimationTaskManager.updateTaskStatus(
                    reconciledTask,
                    activeComp.id,
                    AnimationTaskStatus.BLOCKED,
                    correctionNote = msg,
                )
                val blockedSession = session.copy(
                    plan = blockedPlan,
                    task = blockedTask.copy(lastError = msg),
                    overallStatus = DirectorCompletionStatus.BLOCKED,
                    lastError = DirectorError("LAYER_MISSING", msg, recoverable = true, relatedLayerId = expectedBoundId),
                )
                return blockedSession to DirectorStepDirective(
                    canProceed = false,
                    status = DirectorCompletionStatus.BLOCKED,
                    component = activeComp.copy(status = DirectorCompletionStatus.BLOCKED),
                    targetLayerId = expectedBoundId,
                    targetLayerName = activeComp.targetLayerName,
                    targetFrameIndex = editorFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                    recommendedInspectMode = ArtistViewportMode.FULL_CANVAS,
                    poseInstruction = "",
                    progressLabel = "Blocked on \"${activeComp.targetLayerName}\"",
                    blockReason = msg,
                )
            }
            if (liveBound.isLocked) {
                val msg = "Target layer \"${liveBound.name}\" is locked by the user — unlock or manually review before continuing."
                val blockedSession = session.copy(
                    plan = syncedPlan,
                    task = reconciledTask.copy(lastError = msg),
                    overallStatus = DirectorCompletionStatus.BLOCKED,
                    lastError = DirectorError("LAYER_LOCKED", msg, recoverable = true, relatedLayerId = liveBound.id),
                )
                return blockedSession to DirectorStepDirective(
                    canProceed = false,
                    status = DirectorCompletionStatus.BLOCKED,
                    component = activeComp.copy(status = DirectorCompletionStatus.BLOCKED),
                    targetLayerId = liveBound.id,
                    targetLayerName = liveBound.name,
                    targetFrameIndex = editorFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                    recommendedInspectMode = ArtistViewportMode.FULL_CANVAS,
                    poseInstruction = "",
                    progressLabel = "Blocked on \"${liveBound.name}\"",
                    blockReason = msg,
                )
            }
        }

        // Resolve target layer deterministically via AiLayerManager (never duplicate!)
        val resolvedLayer = if (expectedBoundId.isNotBlank()) {
            project.layers.firstOrNull { it.id == expectedBoundId }
        } else {
            AiLayerManager.findExistingLayer(
                project = project,
                task = reconciledTask,
                purpose = activeComp.purpose,
                characterId = activeComp.characterId,
                sceneId = syncedPlan.sceneId,
                taskId = activeComp.id,
                layerName = activeComp.targetLayerName,
            )
        }
        val targetLayerId = resolvedLayer?.id.orEmpty()
        val targetLayerName = resolvedLayer?.name ?: activeComp.targetLayerName

        // Compute the true next frame to work on using authoritative drawn/verified state
        // (NEVER skip partially drawn IN_PROGRESS frames merely because they are populated!)
        val maxF = (project.frameCount - 1).coerceAtLeast(0)
        val fStart = activeComp.frameStart.coerceIn(0, maxF)
        val fEnd = activeComp.frameEnd.coerceIn(fStart, maxF)
        val nextIncompleteFrame = (fStart..fEnd).firstOrNull {
            it !in activeComp.drawnCompleteFrames || it !in activeComp.technicallyVerifiedFrames
        }
        val targetFrame = when {
            activeComp.purpose == "POLISH" -> fStart
            nextIncompleteFrame != null -> nextIncompleteFrame
            else -> editorFrameIndex.coerceIn(fStart, fEnd)
        }

        // Detect and note discrepancy between editor's current state and authoritative task state
        val notes = mutableListOf<String>()
        if (editorFrameIndex != targetFrame) {
            notes.add("Synced frame F${editorFrameIndex + 1} -> F${targetFrame + 1} for \"${activeComp.title}\"")
        }
        if (editorActiveLayerId != null && targetLayerId.isNotBlank() && editorActiveLayerId != targetLayerId) {
            notes.add("Synced active layer -> \"$targetLayerName\" ($targetLayerId)")
        }
        if (reconReport.renamedLayers.isNotEmpty()) {
            notes.add("Renamed: ${reconReport.renamedLayers.joinToString(", ")}")
        }
        if (reconReport.missingLayerIds.isNotEmpty()) {
            notes.add("Missing layer(s): ${reconReport.missingLayerIds.size}")
        }

        val inspectMode = when {
            activeComp.purpose == "POLISH" -> ArtistViewportMode.CONTACT_SHEET
            targetFrame > 0 && resolvedLayer != null && !resolvedLayer.isBackgroundFill -> ArtistViewportMode.ONION_SKIN
            else -> ArtistViewportMode.FULL_CANVAS
        }
        val poseSpec = activeComp.poses.firstOrNull { it.frameIndex == targetFrame }
        val frameState = activeComp.frameCompletionState(targetFrame)
        val poseInstruction = buildString {
            append("${activeComp.title} — Layer \"$targetLayerName\"")
            if (targetLayerId.isNotBlank()) append(" (id=$targetLayerId)")
            append(" · Frame ${targetFrame + 1}/${activeComp.totalFrames} [${frameState.name}]")
            if (frameState == FrameCompletionState.IN_PROGRESS) {
                append(" (CONTINUE unfinished work on this same frame — do NOT skip or mark stageComplete)")
            }
            if (poseSpec != null) {
                append(" · ${poseSpec.phase.label}: ${poseSpec.description}")
                append(
                    String.format(
                        Locale.ROOT,
                        " [hipY=%.3f lean=%.1f° armSwing=%.2f lag=%.2f planted=%b]",
                        poseSpec.hipOffsetY,
                        poseSpec.torsoLeanDeg,
                        poseSpec.armSwingNorm,
                        poseSpec.secondaryLagNorm,
                        poseSpec.footPlanted,
                    ),
                )
            }
            if (activeComp.outstandingCorrections.isNotEmpty()) {
                append(" · FIX REQUIRED: ${activeComp.outstandingCorrections.joinToString("; ")}")
            }
        }
        val progressReport = AiWorkspaceAwareness.getAnimationProgress(reconciledTask, syncedPlan, project, session.overallStatus)
        val parallelReady = AiAnimationPlanner.getParallelReadyIds(syncedPlan, activeComp)

        val updatedTask = reconciledTask.copy(
            activeLayerId = targetLayerId.ifBlank { reconciledTask.activeLayerId },
            activeFrameIndex = targetFrame,
            lastProgressLabel = progressReport.currentActionLabel,
            lastReconciliationSummary = notes.joinToString("; ").ifBlank { reconciledTask.lastReconciliationSummary },
        )
        val updatedSession = session.copy(
            plan = syncedPlan,
            task = updatedTask,
            overallStatus = if (activeComp.purpose == "POLISH") DirectorCompletionStatus.TECHNICALLY_COMPLETE else DirectorCompletionStatus.IN_PROGRESS,
        )
        return updatedSession to DirectorStepDirective(
            canProceed = true,
            status = updatedSession.overallStatus,
            component = activeComp,
            targetLayerId = targetLayerId,
            targetLayerName = targetLayerName,
            targetFrameIndex = targetFrame,
            recommendedInspectMode = inspectMode,
            poseInstruction = poseInstruction,
            progressLabel = progressReport.currentActionLabel,
            parallelReadyComponentIds = parallelReady,
            discrepancyResolvedNote = notes.joinToString("; "),
        )
    }

    /**
     * Deterministic end-to-end execution step combining:
     * 1. Pre-flight revision & layer-resolution check
     * 2. Real onion-skin adjacent-frame preview acquisition
     * 3. Execution via the single production [AiArtistNativeToolExecutor]
     * 4. Intent -> Execution -> Verification check against live [ProjectData]
     * 5. Reconciliation + component status update + optional milestone checkpoint
     */
    fun executeDirectedStep(
        session: DirectorSession,
        project: ProjectData,
        liveRevision: Long,
        toolCalls: List<ArtistNativeToolCall>,
        operationId: String = "",
        expectedRevision: Long = liveRevision,
        memoryDir: File? = null,
        renderPreviewBitmaps: Boolean = false,
        userConfirmedDestructive: Boolean = false,
        availableSymbols: List<SymbolItem> = emptyList(),
        editorContext: AiToolEditorContext = AiToolEditorContext(availableSymbols = availableSymbols),
        markFrameDrawingComplete: Boolean = false,
        skipAutoVisualPreview: Boolean = false,
    ): DirectedStepResult {
        val (preSession, directive) = prepareNextStepDirective(
            session = session,
            project = project,
            liveRevision = liveRevision,
            editorFrameIndex = session.task.activeFrameIndex,
            editorActiveLayerId = session.task.activeLayerId,
        )

        // Check directive block first (e.g., missing planned layer or locked layer detected during reconciliation)
        if (!directive.canProceed && directive.status == DirectorCompletionStatus.BLOCKED) {
            val blockMsg = directive.blockReason.ifBlank { "Task blocked — reconciliation or manual review required." }
            val err = preSession.lastError ?: DirectorError("DIRECTIVE_BLOCKED", blockMsg, recoverable = true, directive.targetLayerId, directive.targetFrameIndex)
            val blockedSession = preSession.copy(
                lastError = err,
                overallStatus = DirectorCompletionStatus.BLOCKED,
                task = preSession.task.copy(lastError = blockMsg),
            )
            val emptyOutcome = NativeArtistExecOutcome(
                updatedProject = project,
                updatedTask = blockedSession.task,
                activeLayerIndex = 0,
                appliedOps = emptyList(),
                skippedDuplicates = 0,
                nextInspection = null,
                pendingConfirmation = null,
                newPalette = null,
                newSymbols = emptyList(),
                requestedJumpToFrame = null,
                requestedUndo = false,
                requestedExportFormat = null,
                elementsAddedCount = 0,
                errors = listOf(blockMsg),
            )
            return DirectedStepResult(
                session = blockedSession,
                project = project,
                execOutcome = emptyOutcome,
                verification = null,
                adjacentPreview = null,
                directive = directive,
            )
        }

        // Check revision & target-layer conflicts before mutating (block on LAYER_LOCKED, LAYER_MISSING, AND STALE_REVISION!)
        val conflict = AiWorkspaceAwareness.detectRevisionConflict(
            expectedRevision = expectedRevision,
            currentRevision = liveRevision,
            targetLayerId = directive.targetLayerId,
            project = project,
        )
        if (conflict != null) {
            val blockedSession = preSession.copy(
                lastError = conflict,
                overallStatus = DirectorCompletionStatus.BLOCKED,
                task = preSession.task.copy(lastError = conflict.message, isPaused = true),
            )
            val emptyOutcome = NativeArtistExecOutcome(
                updatedProject = project,
                updatedTask = blockedSession.task,
                activeLayerIndex = 0,
                appliedOps = emptyList(),
                skippedDuplicates = 0,
                nextInspection = null,
                pendingConfirmation = null,
                newPalette = null,
                newSymbols = emptyList(),
                requestedJumpToFrame = null,
                requestedUndo = false,
                requestedExportFormat = null,
                elementsAddedCount = 0,
                errors = listOf(conflict.message),
            )
            return DirectedStepResult(
                session = blockedSession,
                project = project,
                execOutcome = emptyOutcome,
                verification = null,
                adjacentPreview = null,
                directive = directive.copy(canProceed = false, status = DirectorCompletionStatus.BLOCKED, blockReason = conflict.message),
            )
        }

        // Acquire real adjacent-frame onion-skin context BEFORE executing drawing calls
        val adjPreview = if (!skipAutoVisualPreview && directive.targetLayerId.isNotBlank()) {
            AiVisualContextEngine.buildAdjacentFramePreview(
                project = project,
                layerId = directive.targetLayerId,
                frameIndex = directive.targetFrameIndex,
                projectRevision = liveRevision,
                renderBitmaps = renderPreviewBitmaps,
            )
        } else null

        // Enrich calls with authoritative layerId/frame/operationId without overwriting explicit targets
        val activeComp = directive.component
        val enrichedCalls = toolCalls.mapIndexed { idx, c ->
            val namesSameAsDirective = c.layerName.isBlank() ||
                AnimationTaskManager.normalizeLayerKey(c.layerName) == AnimationTaskManager.normalizeLayerKey(directive.targetLayerName)
            val isNewDistinctLayer = c.layerId.isBlank() && c.layerName.isNotBlank() && !namesSameAsDirective
            // Also handle renamed active layer: if the call uses the plan's original name for activeComp, keep directive.targetLayerId
            val matchesPlanOriginalName = activeComp != null &&
                AnimationTaskManager.normalizeLayerKey(c.layerName) == AnimationTaskManager.normalizeLayerKey(
                    preSession.plan.layerSpecs.firstOrNull { it.specId == activeComp.layerSpecId }?.layerName.orEmpty()
                )
            val resolvedId = when {
                c.layerId.isNotBlank() -> c.layerId
                c.tool == com.example.ai.artist.ArtistNativeToolKind.CREATE_LAYER && isNewDistinctLayer -> ""
                isNewDistinctLayer && !matchesPlanOriginalName && preSession.plan.layerSpecs.any {
                    AnimationTaskManager.normalizeLayerKey(it.layerName) == AnimationTaskManager.normalizeLayerKey(c.layerName)
                } -> ""
                else -> directive.targetLayerId
            }
            val resolvedFrame = if (c.frameIndex >= 0) c.frameIndex else directive.targetFrameIndex
            val resolvedOpId = if (c.operationId.isNotBlank()) c.operationId
            else if (operationId.isNotBlank()) "${operationId}_$idx" else ""
            c.copy(
                layerId = resolvedId,
                layerName = c.layerName.ifBlank { directive.targetLayerName },
                layerPurpose = c.layerPurpose.ifBlank { activeComp?.purpose.orEmpty() },
                characterId = c.characterId.ifBlank { activeComp?.characterId.orEmpty() },
                taskId = if (isNewDistinctLayer && c.taskId.isBlank()) "" else c.taskId.ifBlank { activeComp?.id.orEmpty() },
                frameIndex = resolvedFrame,
                operationId = resolvedOpId,
            )
        }

        val activeLayerIdx = directive.targetLayerId.takeIf { it.isNotBlank() }?.let { lid ->
            project.layers.indexOfFirst { it.id == lid }.takeIf { it >= 0 }
        } ?: (project.layers.size - 1).coerceAtLeast(0)

        // Execute through the SINGLE production Native AI Artist executor
        val exec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = preSession.task,
            frameIndex = directive.targetFrameIndex,
            initialActiveLayerIndex = activeLayerIdx,
            calls = enrichedCalls,
            userConfirmedDestructive = userConfirmedDestructive,
            availableSymbols = availableSymbols,
            editorContext = editorContext,
        )

        val nextRev = if (exec.updatedProject != project) liveRevision + 1L else liveRevision
        val resultingLayerId = exec.createdLayerIds.firstOrNull()
            ?: exec.affectedLayerIds.firstOrNull()
            ?: exec.updatedProject.layers.getOrNull(exec.activeLayerIndex)?.id
            ?: directive.targetLayerId

        // Separate Intent -> Execution -> Verification check
        val verification = enrichedCalls.firstOrNull()?.let { primaryCall ->
            val targetFrameForVer = primaryCall.frameIndex.takeIf { it >= 0 } ?: directive.targetFrameIndex
            val intent = DirectorOperationIntent(
                operationId = primaryCall.operationId.ifBlank { "${activeComp?.id ?: "op"}_f$targetFrameForVer" },
                taskId = preSession.task.taskId,
                componentId = activeComp?.id.orEmpty(),
                sceneId = preSession.plan.sceneId,
                targetLayerId = resultingLayerId,
                targetFrameIndex = targetFrameForVer,
                expectedRevision = liveRevision,
                description = directive.progressLabel,
                toolCall = primaryCall,
            )
            val baseVer = AiFrameManager.verifyFrameChange(
                beforeProject = project,
                afterProject = exec.updatedProject,
                layerId = resultingLayerId,
                frameIndex = targetFrameForVer,
                intent = intent,
                resultingRevision = nextRev,
            )
            if (exec.skippedDuplicates > 0 && exec.elementsAddedCount == 0 && exec.createdLayerIds.isEmpty()) {
                baseVer.copy(phase = OperationPhase.SKIPPED_DUPLICATE, verified = true, discrepancyNote = "Duplicate operation safely skipped.")
            } else if (exec.errors.isNotEmpty() && !baseVer.verified) {
                baseVer.copy(phase = OperationPhase.FAILED, discrepancyNote = exec.errors.joinToString("; "))
            } else {
                baseVer
            }
        }

        // Record explicit frame completion & technical verification per frame.
        // Never mark a frame drawn-complete unless the layer exists, is unlocked, verification succeeded,
        // no tool errors occurred, AND the frame passes meaningful-artwork checks!
        val stepVerifiedOk = verification?.verified == true && verification.phase != OperationPhase.FAILED && exec.errors.isEmpty()
        val resultingLayer = exec.updatedProject.layers.firstOrNull { it.id == resultingLayerId && !it.isLocked }
        val targetCompForLayer = preSession.plan.layerSpecs.firstOrNull { it.boundLayerId == resultingLayerId }
            ?.let { spec -> preSession.plan.components.firstOrNull { it.layerSpecId == spec.specId } }
            ?: activeComp
        val verifiedFrameSet = if (stepVerifiedOk && resultingLayer != null) {
            exec.affectedFrameIndices.filter { fi ->
                resultingLayer.frames.getOrNull(fi)?.let(AnimationTaskManager::frameHasVisibleArtwork) == true
            }.toSet()
        } else emptySet()

        val drawnDoneByCall = mutableSetOf<Int>()
        if (stepVerifiedOk && resultingLayer != null) {
            val purpose = targetCompForLayer?.purpose.orEmpty()
            if (markFrameDrawingComplete) {
                val candidateFrames = exec.affectedFrameIndices.ifEmpty {
                    if (verification.targetFrameIndex >= 0) setOf(verification.targetFrameIndex) else emptySet()
                }
                candidateFrames.forEach { fi ->
                    val fData = resultingLayer.frames.getOrNull(fi)
                    if (fData != null && hasMeaningfulFrameArtwork(fData, purpose)) {
                        drawnDoneByCall.add(fi)
                    }
                }
            }
            // Multi-frame generative tools that synthesize complete ranges mark those verified generated frames done
            enrichedCalls.forEach { c ->
                if (c.tool == com.example.ai.artist.ArtistNativeToolKind.CREATE_PRODUCTION ||
                    c.tool == com.example.ai.artist.ArtistNativeToolKind.TWEEN_FRAMES ||
                    c.tool == com.example.ai.artist.ArtistNativeToolKind.COPY_FRAME_ELEMENTS
                ) {
                    val endF = if (c.endFrameIndex >= c.frameIndex) c.endFrameIndex else exec.updatedProject.frameCount - 1
                    val range = (c.frameIndex.coerceAtLeast(0))..endF.coerceAtMost((exec.updatedProject.frameCount - 1).coerceAtLeast(0))
                    range.forEach { fi ->
                        val fData = resultingLayer.frames.getOrNull(fi)
                        if (fData != null && hasMeaningfulFrameArtwork(fData, purpose)) {
                            drawnDoneByCall.add(fi)
                        }
                    }
                }
            }
        }
        // Only count frames as technically verified in this step if they actually passed verification
        // and meaningful completion check when drawn-done is requested (keeps incomplete frames from advancing).
        val effectiveVerifiedFrames = verifiedFrameSet

        // Reconcile state & update plan component statuses (never auto-completing partially drawn frames!)
        var taskWithFrameEvidence = exec.updatedTask
        if (resultingLayer != null && effectiveVerifiedFrames.isNotEmpty()) {
            taskWithFrameEvidence = AnimationTaskManager.recordFrameWork(
                task = taskWithFrameEvidence,
                layer = resultingLayer,
                frameIndices = effectiveVerifiedFrames,
                frameCount = exec.updatedProject.frameCount,
                taskId = targetCompForLayer?.id.orEmpty(),
                markComplete = false,
                markVerified = true,
            )
        }
        if (resultingLayer != null && drawnDoneByCall.isNotEmpty()) {
            taskWithFrameEvidence = AnimationTaskManager.recordFrameWork(
                task = taskWithFrameEvidence,
                layer = resultingLayer,
                frameIndices = drawnDoneByCall,
                frameCount = exec.updatedProject.frameCount,
                taskId = targetCompForLayer?.id.orEmpty(),
                markComplete = true,
                markVerified = false,
            )
        }
        val (reconciledTask, _) = AnimationTaskManager.reconcile(taskWithFrameEvidence, exec.updatedProject, nextRev)
        var updatedPlan = syncPlanFromLiveState(
            plan = preSession.plan,
            task = reconciledTask,
            project = exec.updatedProject,
            newlyDrawnCompleteFrames = drawnDoneByCall,
            newlyVerifiedFrames = effectiveVerifiedFrames,
            mutatedFrames = if (exec.elementsAddedCount > 0) exec.affectedFrameIndices else emptySet(),
            targetLayerIdHint = resultingLayerId,
        )

        // Check if active component just completed AND verified all its planned frames -> save checkpoint!
        var checkpoints = preSession.checkpoints
        val updatedActiveComp = activeComp?.let { ac -> updatedPlan.components.firstOrNull { it.id == ac.id } }
        val completedComponentNow = updatedActiveComp != null &&
            updatedActiveComp.status == DirectorCompletionStatus.TECHNICALLY_COMPLETE &&
            activeComp.status != DirectorCompletionStatus.TECHNICALLY_COMPLETE

        val finalTask = if (completedComponentNow) {
            AnimationTaskManager.updateTaskStatus(reconciledTask, updatedActiveComp.id, AnimationTaskStatus.NEEDS_REVIEW)
        } else {
            reconciledTask
        }

        // Keep ArtistTaskState.stages synchronized honestly for UI compatibility
        val syncedStages = finalTask.stages.map { st ->
            val pc = updatedPlan.components.firstOrNull { it.id == st.id }
            when (pc?.status) {
                DirectorCompletionStatus.ACCEPTED -> st.copy(status = ArtistStageStatus.COMPLETED, verified = true)
                DirectorCompletionStatus.VISUALLY_REVIEWED -> st.copy(status = ArtistStageStatus.COMPLETED, verified = true)
                DirectorCompletionStatus.TECHNICALLY_COMPLETE,
                DirectorCompletionStatus.NEEDS_REVIEW -> st.copy(status = ArtistStageStatus.IN_PROGRESS, verified = false)
                DirectorCompletionStatus.BLOCKED -> st.copy(status = ArtistStageStatus.NEEDS_MANUAL_REVIEW, verified = false)
                else -> st
            }
        }
        val persistedTask = finalTask.copy(
            stages = syncedStages,
            activeLayerId = resultingLayerId.ifBlank { finalTask.activeLayerId },
            projectRevision = nextRev,
        )

        if (memoryDir != null) {
            AiArtistWorkingMemory.save(memoryDir, persistedTask)
            AiRecoveryManager.savePlan(memoryDir, updatedPlan)
            if (completedComponentNow) {
                checkpoints = AiRecoveryManager.saveCheckpoint(
                    memoryDir,
                    DirectorCheckpoint(
                        kind = DirectorCheckpointKind.FRAME_SEQUENCE_COMPLETE,
                        label = "Completed frames for ${updatedActiveComp.title}",
                        projectId = exec.updatedProject.id,
                        projectRevision = nextRev,
                        taskSnapshot = persistedTask,
                        planSnapshot = updatedPlan,
                        aiCreatedLayerIdsAtPoint = persistedTask.aiAuthoredLayerIds,
                        aiCreatedElementIdsAtPoint = persistedTask.aiAuthoredElementIds,
                    ),
                )
            }
        }

        val updatedVerifications = if (verification != null) (preSession.verifications + verification).takeLast(120) else preSession.verifications
        val nextSession = preSession.copy(
            plan = updatedPlan,
            task = persistedTask,
            checkpoints = checkpoints,
            lastError = exec.errors.firstOrNull()?.let { DirectorError("TOOL_ERROR", it, recoverable = true, resultingLayerId, directive.targetFrameIndex) },
            verifications = updatedVerifications,
        )
        return DirectedStepResult(
            session = nextSession,
            project = exec.updatedProject,
            execOutcome = exec,
            verification = verification,
            adjacentPreview = adjPreview,
            directive = directive,
        )
    }

    /**
     * Runs the 3-pillar quality evaluation (Technical, Artistic, Animation) and transitions
     * components through [DirectorCompletionStatus.VISUALLY_REVIEWED] -> [DirectorCompletionStatus.ACCEPTED]
     * ONLY when zero blockers remain and fresh continuity + QC pass.
     */
    fun runVisualReviewAndAdvance(
        session: DirectorSession,
        project: ProjectData,
        liveRevision: Long,
        memoryDir: File? = null,
        visualReviewSource: String = "DETERMINISTIC_GEOMETRY",
        expectedDocumentRevision: Long = liveRevision,
        visionInspection: VisionInspectionRecord? = null,
        requireVisionReview: Boolean = false,
    ): Pair<DirectorSession, AiDirectorQualityEvaluation> {
        // Guard: Stale vision inspection or stale quality revision must NEVER approve a newer revision!
        val effectiveEvalRevision = when {
            visionInspection != null && visionInspection.projectRevision < liveRevision -> visionInspection.projectRevision
            else -> expectedDocumentRevision
        }
        val eval = AiVisualContextEngine.evaluateQuality(
            project = project,
            plan = session.plan,
            frameIndex = session.task.activeFrameIndex,
            projectRevision = effectiveEvalRevision,
            visualReviewPerformed = true,
            visualReviewSource = if (visualReviewSource == "VISION_MODEL") "DETERMINISTIC_GEOMETRY" else visualReviewSource,
            visionInspection = visionInspection,
        )
        if (eval.projectRevision < liveRevision) {
            return session.copy(
                lastQualityEvaluation = eval,
                lastVisionReviewRevision = eval.projectRevision,
                lastVisionReviewSource = eval.visualReviewSource,
                lastError = DirectorError(
                    code = "STALE_QUALITY_RESULT",
                    message = "Quality evaluation for revision ${eval.projectRevision} is stale (current revision=$liveRevision).",
                    recoverable = true,
                ),
            ) to eval.copy(
                status = DirectorCompletionStatus.NEEDS_REVIEW,
                defectSummary = (eval.defectSummary + "Stale review revision ${eval.projectRevision} < $liveRevision").distinct(),
            )
        }

        val actualReviewSource = eval.visualReviewSource
        val confirmedVisionReview = actualReviewSource == "VISION_MODEL"
        val missingRequiredVision = requireVisionReview && !confirmedVisionReview

        val defectsByLayerId = eval.continuityReports.associate { it.layerId to it.defects }
        val visionFindings = if (confirmedVisionReview) eval.visionInspection?.findings.orEmpty() else emptyList()
        val syncedBasePlan = syncPlanFromLiveState(session.plan, session.task, project)

        val updatedComps = syncedBasePlan.components.map { comp ->
            val boundLayerId = syncedBasePlan.layerSpecs.firstOrNull { it.specId == comp.layerSpecId }?.boundLayerId.orEmpty()
                .ifBlank { session.task.animationTasks.firstOrNull { it.id == comp.id }?.expectedLayerId.orEmpty() }
                .ifBlank { session.task.animationTasks.firstOrNull { it.id == comp.id }?.layerId.orEmpty() }
            val layerDefects = defectsByLayerId[boundLayerId].orEmpty()
            val blockers = layerDefects.filter { it.severity == "BLOCKER" }
            val compVisionFindings = visionFindings.filter { f ->
                (f.componentId.isNotBlank() && f.componentId == comp.id) ||
                    (f.componentId.isBlank() && (f.frameIndex < 0 || f.frameIndex in comp.allPlannedFrames))
            }
            val visionBlockers = compVisionFindings.filter { it.severity == "BLOCKER" }
            val allFixes = (layerDefects.map { it.suggestedFix } +
                compVisionFindings.map { it.suggestedFix.ifBlank { it.message } })
                .filter { it.isNotBlank() }
                .distinct()

            when {
                comp.status == DirectorCompletionStatus.BLOCKED -> comp

                comp.purpose == "POLISH" -> if (eval.overallPassed && blockers.isEmpty() && visionBlockers.isEmpty() && !missingRequiredVision) {
                    comp.copy(status = DirectorCompletionStatus.ACCEPTED, outstandingCorrections = emptyList())
                } else {
                    val notes = if (missingRequiredVision) {
                        (eval.suggestedFixes + "Post-drawing vision review required but unavailable ($actualReviewSource).").distinct().take(4)
                    } else {
                        eval.suggestedFixes.take(4)
                    }
                    comp.copy(status = DirectorCompletionStatus.NEEDS_REVIEW, outstandingCorrections = notes)
                }

                blockers.isNotEmpty() || visionBlockers.isNotEmpty() -> {
                    val nextAttempts = comp.attempts + 1
                    val corr = (blockers.map { it.suggestedFix } + visionBlockers.map { it.suggestedFix.ifBlank { it.message } })
                        .filter { it.isNotBlank() }
                        .distinct()
                        .take(4)
                    comp.copy(
                        status = if (nextAttempts >= comp.maxAttempts) DirectorCompletionStatus.BLOCKED else DirectorCompletionStatus.NEEDS_REVIEW,
                        attempts = nextAttempts,
                        outstandingCorrections = corr,
                    )
                }

                // Never skip incomplete components or auto-accept partially drawn/unverified frames!
                !comp.hasAllFramesDrawnComplete -> {
                    val missing = (comp.allPlannedFrames - comp.drawnCompleteFrames).sorted()
                    val note = "Incomplete frame task(s): ${missing.take(6).joinToString(",") { "F${it + 1}" }}"
                    comp.copy(
                        status = if (comp.populatedFrames.isNotEmpty()) DirectorCompletionStatus.IN_PROGRESS else DirectorCompletionStatus.NOT_STARTED,
                        outstandingCorrections = (comp.outstandingCorrections + note).distinct().take(4),
                    )
                }

                !comp.hasAllFramesTechnicallyVerified -> {
                    val unverified = (comp.allPlannedFrames - comp.technicallyVerifiedFrames).sorted()
                    val note = "Unverified frame(s): ${unverified.take(6).joinToString(",") { "F${it + 1}" }}"
                    comp.copy(
                        status = DirectorCompletionStatus.NEEDS_REVIEW,
                        outstandingCorrections = (comp.outstandingCorrections + note).distinct().take(4),
                    )
                }

                missingRequiredVision -> {
                    val note = "Required post-drawing vision review was not executed (reported source: $actualReviewSource)."
                    comp.copy(
                        status = DirectorCompletionStatus.NEEDS_REVIEW,
                        outstandingCorrections = (comp.outstandingCorrections + note).distinct().take(4),
                    )
                }

                comp.status == DirectorCompletionStatus.TECHNICALLY_COMPLETE ||
                    comp.status == DirectorCompletionStatus.VISUALLY_REVIEWED ||
                    comp.status == DirectorCompletionStatus.NEEDS_REVIEW -> {
                    val clean = eval.overallPassed && blockers.isEmpty() && visionBlockers.isEmpty()
                    val target = when {
                        clean -> DirectorCompletionStatus.ACCEPTED
                        eval.overallPassed -> DirectorCompletionStatus.VISUALLY_REVIEWED
                        else -> DirectorCompletionStatus.NEEDS_REVIEW
                    }
                    comp.copy(
                        status = target,
                        visuallyReviewedFrames = if (clean) comp.allPlannedFrames else comp.visuallyReviewedFrames,
                        outstandingCorrections = allFixes.take(3),
                    )
                }

                else -> comp
            }
        }
        val nextPlan = syncedBasePlan.copy(components = updatedComps)
        val hasBlockers = nextPlan.components.any { it.status == DirectorCompletionStatus.BLOCKED }
        val hasNeedsReview = nextPlan.components.any { it.status == DirectorCompletionStatus.NEEDS_REVIEW }
        val hasIncomplete = nextPlan.components.any { !it.hasAllFramesDrawnComplete || !it.hasAllFramesTechnicallyVerified }
        val allAccepted = nextPlan.components.all { it.status == DirectorCompletionStatus.ACCEPTED }
        val overallStatus = when {
            allAccepted && eval.overallPassed && !hasBlockers && !hasIncomplete && !missingRequiredVision -> DirectorCompletionStatus.ACCEPTED
            hasBlockers -> DirectorCompletionStatus.BLOCKED
            hasNeedsReview || !eval.overallPassed || missingRequiredVision -> DirectorCompletionStatus.NEEDS_REVIEW
            hasIncomplete -> DirectorCompletionStatus.IN_PROGRESS
            eval.overallPassed -> DirectorCompletionStatus.VISUALLY_REVIEWED
            else -> DirectorCompletionStatus.NEEDS_REVIEW
        }

        val nextStages = session.task.stages.map { st ->
            val pc = nextPlan.components.firstOrNull { it.id == st.id }
            when (pc?.status) {
                DirectorCompletionStatus.ACCEPTED -> st.copy(status = ArtistStageStatus.COMPLETED, verified = true)
                DirectorCompletionStatus.VISUALLY_REVIEWED -> st.copy(status = ArtistStageStatus.COMPLETED, verified = true)
                DirectorCompletionStatus.BLOCKED -> st.copy(status = ArtistStageStatus.NEEDS_MANUAL_REVIEW, verified = false)
                DirectorCompletionStatus.NEEDS_REVIEW -> st.copy(status = ArtistStageStatus.NEEDS_REVISION, verified = false, notes = pc.outstandingCorrections.firstOrNull().orEmpty().take(96))
                else -> st
            }
        }
        val nextAnimTasks = session.task.animationTasks.map { at ->
            val pc = nextPlan.components.firstOrNull { it.id == at.id }
            if (pc == null) at else at.copy(
                status = when (pc.status) {
                    DirectorCompletionStatus.ACCEPTED, DirectorCompletionStatus.VISUALLY_REVIEWED -> AnimationTaskStatus.COMPLETED
                    DirectorCompletionStatus.BLOCKED -> AnimationTaskStatus.BLOCKED
                    DirectorCompletionStatus.NEEDS_REVIEW -> AnimationTaskStatus.NEEDS_REVIEW
                    DirectorCompletionStatus.TECHNICALLY_COMPLETE -> AnimationTaskStatus.NEEDS_REVIEW
                    DirectorCompletionStatus.IN_PROGRESS -> AnimationTaskStatus.IN_PROGRESS
                    DirectorCompletionStatus.NOT_STARTED -> AnimationTaskStatus.NOT_STARTED
                },
                completedFrames = pc.drawnCompleteFrames,
                populatedFrames = pc.populatedFrames,
                verifiedFrames = pc.technicallyVerifiedFrames,
                outstandingCorrections = pc.outstandingCorrections,
            )
        }
        val updatedTask = session.task.copy(
            stages = nextStages,
            animationTasks = nextAnimTasks,
            isCompleted = overallStatus == DirectorCompletionStatus.ACCEPTED,
            isPaused = overallStatus == DirectorCompletionStatus.BLOCKED,
            lastQcDocumentRevision = liveRevision,
            projectRevision = liveRevision,
            identifiedIssues = (session.task.identifiedIssues + eval.defectSummary).distinct().takeLast(8),
            lastOperation = if (overallStatus == DirectorCompletionStatus.ACCEPTED) {
                "Accepted ($actualReviewSource) — Tech ${eval.technicalScore} / Art ${eval.artisticScore} / Anim ${eval.animationScore}"
            } else {
                "Review [$actualReviewSource]: ${overallStatus.label} (${eval.defectSummary.size} finding(s))"
            },
        )
        var checkpoints = session.checkpoints
        if (memoryDir != null) {
            AiArtistWorkingMemory.save(memoryDir, updatedTask)
            AiRecoveryManager.savePlan(memoryDir, nextPlan)
            checkpoints = AiRecoveryManager.saveCheckpoint(
                memoryDir,
                DirectorCheckpoint(
                    kind = DirectorCheckpointKind.VISUAL_INSPECTION_COMPLETE,
                    label = "Review [$actualReviewSource] (${overallStatus.label})",
                    projectId = project.id,
                    projectRevision = liveRevision,
                    taskSnapshot = updatedTask,
                    planSnapshot = nextPlan,
                    aiCreatedLayerIdsAtPoint = updatedTask.aiAuthoredLayerIds,
                    aiCreatedElementIdsAtPoint = updatedTask.aiAuthoredElementIds,
                ),
            )
        }
        return session.copy(
            plan = nextPlan,
            task = updatedTask,
            overallStatus = overallStatus,
            checkpoints = checkpoints,
            lastQualityEvaluation = eval,
            visualReviewCompleted = confirmedVisionReview,
            lastVisionReviewRevision = liveRevision,
            lastVisionReviewSource = actualReviewSource,
        ) to eval
    }

    /**
     * Recovers an interrupted Director session from disk, validating `projectId` and reconciling
     * every layer ID, completed frame, and component status against the live [ProjectData].
     */
    fun resumeAnimationTask(
        memoryDir: File,
        project: ProjectData,
        liveRevision: Long,
    ): DirectorSession? {
        val loadedTask = AiArtistWorkingMemory.load(memoryDir) ?: return null
        if (!AnimationTaskManager.matchesProjectForRecovery(loadedTask, project.id)) return null
        val (reconciledTask, _) = AnimationTaskManager.reconcile(loadedTask, project, liveRevision)
        val loadedPlan = AiRecoveryManager.loadPlan(memoryDir, project.id)
            ?: AiAnimationPlanner.createPlan(reconciledTask.originalRequest, project)
        val syncedPlan = syncPlanFromLiveState(loadedPlan, reconciledTask, project)
        val checkpoints = AiRecoveryManager.loadCheckpoints(memoryDir, project.id)
        return DirectorSession(
            plan = syncedPlan,
            task = reconciledTask.copy(isPaused = true),
            overallStatus = if (reconciledTask.isCompleted) DirectorCompletionStatus.ACCEPTED else DirectorCompletionStatus.IN_PROGRESS,
            checkpoints = checkpoints,
        )
    }

    /**
     * Safely rolls back AI-created layers/elements without deleting any user content.
     */
    fun rollbackAiTask(
        memoryDir: File,
        currentProject: ProjectData,
        currentSession: DirectorSession,
    ): Pair<Pair<ProjectData, DirectorSession>, DirectorRollbackResult> {
        val (pair, result) = AiRecoveryManager.rollbackAiTask(memoryDir, currentProject, currentSession.task)
        val (safeProj, restoredTask) = pair
        val (reconciledTask, _) = AnimationTaskManager.reconcile(restoredTask, safeProj, result.restoredRevision)
        val syncedPlan = syncPlanFromLiveState(currentSession.plan, reconciledTask, safeProj)
        AiArtistWorkingMemory.save(memoryDir, reconciledTask)
        AiRecoveryManager.savePlan(memoryDir, syncedPlan)
        return (safeProj to currentSession.copy(
            plan = syncedPlan,
            task = reconciledTask,
            overallStatus = DirectorCompletionStatus.IN_PROGRESS,
        )) to result
    }

    fun markComponentFramesComplete(
        session: DirectorSession,
        componentId: String,
        frameIndices: Set<Int>,
        project: ProjectData,
        technicallyVerified: Boolean = true,
    ): DirectorSession {
        val layersById = project.layers.associateBy { it.id }
        val targetComp = session.plan.components.firstOrNull { it.id == componentId } ?: return session
        val boundSpec = session.plan.layerSpecs.firstOrNull { it.specId == targetComp.layerSpecId }
        val taskComp = session.task.animationTasks.firstOrNull { it.id == componentId }
        val expectedId = boundSpec?.boundLayerId.orEmpty()
            .ifBlank { taskComp?.expectedLayerId.orEmpty() }
            .ifBlank { taskComp?.layerId.orEmpty() }
        val layer = if (expectedId.isNotBlank()) layersById[expectedId] else {
            project.layers.firstOrNull { it.name.equals(targetComp.targetLayerName.trim(), ignoreCase = true) }
        }
        // Refuse to mark frames complete for missing or locked target layers!
        if (layer == null || layer.isLocked) {
            val synced = syncPlanFromLiveState(session.plan, session.task, project)
            return session.copy(plan = synced)
        }
        val validFrames = frameIndices.filter { fi ->
            fi in targetComp.allPlannedFrames &&
                layer.frames.getOrNull(fi)?.let { f -> hasMeaningfulFrameArtwork(f, targetComp.purpose) } == true
        }.toSet()
        val nextTask = if (validFrames.isNotEmpty()) {
            AnimationTaskManager.recordFrameWork(
                task = session.task,
                layer = layer,
                frameIndices = validFrames,
                frameCount = project.frameCount,
                taskId = componentId,
                markComplete = true,
                markVerified = technicallyVerified,
            )
        } else {
            session.task
        }
        val synced = syncPlanFromLiveState(
            plan = session.plan,
            task = nextTask,
            project = project,
            newlyDrawnCompleteFrames = validFrames,
            newlyVerifiedFrames = if (technicallyVerified) validFrames else emptySet(),
            targetLayerIdHint = layer.id,
        )
        return session.copy(plan = synced, task = nextTask)
    }

    /**
     * Resolves the plan component that a stage belongs to.
     *
     * The director plan and the model's stage list live in different id spaces, so an
     * exact id match often fails and downstream review silently falls back to a single
     * frame. Layer binding and layer name are used as equivalent fallbacks so that
     * frame-range-scoped work (review, in-between planning, continuity checks) always
     * addresses the component the stage is really working on.
     */
    fun resolveComponentForStage(
        session: DirectorSession?,
        stageId: String,
        layerId: String = "",
        layerName: String = "",
    ): DirectorComponentSpec? {
        val components = session?.plan?.components ?: return null
        components.firstOrNull { it.id == stageId }?.let { return it }
        if (layerId.isNotBlank()) {
            val boundLayerIds = session.plan.layerSpecs.mapNotNull { it.boundLayerId }.toSet()
            if (layerId in boundLayerIds) {
                components.firstOrNull { comp ->
                    session.plan.layerSpecs.firstOrNull { it.specId == comp.layerSpecId }?.boundLayerId == layerId
                }?.let { return it }
            }
        }
        if (layerName.isNotBlank()) {
            components.firstOrNull { it.targetLayerName.equals(layerName.trim(), ignoreCase = true) }
                ?.let { return it }
        }
        return null
    }

    private fun syncPlanFromLiveState(
        plan: AnimationPlan,
        task: ArtistTaskState,
        project: ProjectData,
        newlyDrawnCompleteFrames: Set<Int> = emptySet(),
        newlyVerifiedFrames: Set<Int> = emptySet(),
        mutatedFrames: Set<Int> = emptySet(),
        targetLayerIdHint: String = "",
    ): AnimationPlan {
        val layersById = project.layers.associateBy { it.id }
        val updatedSpecs = plan.layerSpecs.map { spec ->
            if (spec.boundLayerId.isNotBlank()) {
                // Strict identity: if a previously bound layer disappeared, DO NOT silently rebind to another layer!
                val live = layersById[spec.boundLayerId]
                if (live != null) spec.copy(layerName = live.name) else spec
            } else {
                val matched = AiLayerManager.findExistingLayer(project, task, purpose = spec.purpose, characterId = spec.characterId, layerName = spec.layerName)
                if (matched != null) spec.copy(boundLayerId = matched.id, layerName = matched.name) else spec
            }
        }
        val specById = updatedSpecs.associateBy { it.specId }
        val updatedComps = plan.components.map { comp ->
            val spec = specById[comp.layerSpecId]
            val taskComp = task.animationTasks.firstOrNull { it.id == comp.id }
            val expectedBoundId = spec?.boundLayerId.orEmpty()
                .ifBlank { taskComp?.expectedLayerId.orEmpty() }
                .ifBlank { taskComp?.layerId.orEmpty() }
            val layer = if (expectedBoundId.isNotBlank()) layersById[expectedBoundId] else null
            if (comp.purpose == "POLISH") {
                comp
            } else if (layer == null) {
                if (expectedBoundId.isNotBlank()) {
                    // Missing/deleted planned layer: ALWAYS BLOCK and clear verification/acceptance!
                    val missingNote = "Missing target layer \"${comp.targetLayerName}\" ($expectedBoundId) — reconciliation or manual review required."
                    comp.copy(
                        status = DirectorCompletionStatus.BLOCKED,
                        populatedFrames = emptySet(),
                        drawnCompleteFrames = emptySet(),
                        technicallyVerifiedFrames = emptySet(),
                        visuallyReviewedFrames = emptySet(),
                        outstandingCorrections = (comp.outstandingCorrections + missingNote).distinct().takeLast(6),
                    )
                } else if (comp.status == DirectorCompletionStatus.ACCEPTED) {
                    comp.copy(
                        status = DirectorCompletionStatus.IN_PROGRESS,
                        populatedFrames = emptySet(),
                        drawnCompleteFrames = emptySet(),
                        technicallyVerifiedFrames = emptySet(),
                        visuallyReviewedFrames = emptySet(),
                    )
                } else comp
            } else if (layer.isLocked && comp.status != DirectorCompletionStatus.ACCEPTED) {
                comp.copy(status = DirectorCompletionStatus.BLOCKED, targetLayerName = layer.name)
            } else {
                val maxF = (project.frameCount - 1).coerceAtLeast(0)
                val fStart = comp.frameStart.coerceIn(0, maxF)
                val fEnd = comp.frameEnd.coerceIn(fStart, maxF)
                val rangeSet = (fStart..fEnd).toSet()
                val livePopulated = AnimationTaskManager.populatedFrameIndices(layer).filter { it in rangeSet }.toSet()
                val isTargetedLayer = targetLayerIdHint.isNotBlank() && layer.id == targetLayerIdHint
                val nextDrawnComplete = (comp.drawnCompleteFrames.filter { it in livePopulated }.toSet()) +
                    if (isTargetedLayer) newlyDrawnCompleteFrames.filter { it in rangeSet && it in livePopulated } else emptySet()
                val nextVerified = (comp.technicallyVerifiedFrames.filter { it in livePopulated }.toSet()) +
                    if (isTargetedLayer) newlyVerifiedFrames.filter { it in rangeSet && it in livePopulated } else emptySet()
                val nextReviewed = if (isTargetedLayer && mutatedFrames.isNotEmpty()) {
                    comp.visuallyReviewedFrames - mutatedFrames
                } else {
                    comp.visuallyReviewedFrames
                }.filter { it in livePopulated }.toSet()

                val allDrawnDone = rangeSet.all { it in nextDrawnComplete }
                val allVerified = rangeSet.all { it in nextVerified }
                val allReviewed = rangeSet.all { it in nextReviewed }
                val nextStatus = when {
                    comp.status == DirectorCompletionStatus.ACCEPTED && allDrawnDone && allVerified && allReviewed -> DirectorCompletionStatus.ACCEPTED
                    comp.status == DirectorCompletionStatus.VISUALLY_REVIEWED && allDrawnDone && allVerified && allReviewed -> DirectorCompletionStatus.VISUALLY_REVIEWED
                    comp.outstandingCorrections.isNotEmpty() -> DirectorCompletionStatus.NEEDS_REVIEW
                    allDrawnDone && allVerified -> DirectorCompletionStatus.TECHNICALLY_COMPLETE
                    allDrawnDone -> DirectorCompletionStatus.NEEDS_REVIEW
                    livePopulated.isNotEmpty() -> DirectorCompletionStatus.IN_PROGRESS
                    else -> if (comp.status == DirectorCompletionStatus.BLOCKED) DirectorCompletionStatus.NOT_STARTED else comp.status
                }
                comp.copy(
                    targetLayerName = layer.name,
                    status = nextStatus,
                    populatedFrames = livePopulated,
                    drawnCompleteFrames = nextDrawnComplete,
                    technicallyVerifiedFrames = nextVerified,
                    visuallyReviewedFrames = nextReviewed,
                )
            }
        }
        return plan.copy(layerSpecs = updatedSpecs, components = updatedComps)
    }

    /**
     * Compact, high-priority director summary injected into model prompts so artistic
     * reasoning always honors the authoritative plan, poses, dependencies, and status.
     */
    fun buildDirectorPromptDirective(session: DirectorSession, directive: DirectorStepDirective): String = buildString {
        appendLine("ANIMATION_DIRECTOR_DIRECTIVE (authoritative — do NOT abandon or redefine this plan):")
        appendLine("  STATUS: ${session.overallStatus.label} | ACTION: ${session.plan.actionKind.label} | FRAMES: ${session.plan.totalFrames}@${session.plan.fps}fps")
        if (directive.component != null) {
            appendLine("  ACTIVE_COMPONENT: \"${directive.component.title}\" (layer=\"${directive.targetLayerName}\", id=${directive.targetLayerId.ifBlank { "CREATE_ONCE" }})")
            appendLine("  TARGET_FRAME: F${directive.targetFrameIndex + 1}/${session.plan.totalFrames}")
            appendLine("  FRAME_STATES: ${directive.component.frameStateSummary()}")
            appendLine("  INSTRUCTION: ${directive.poseInstruction}")
        }
        if (directive.discrepancyResolvedNote.isNotBlank()) {
            appendLine("  STATE_SYNCED: ${directive.discrepancyResolvedNote}")
        }
        session.lastQualityEvaluation?.let { ev ->
            appendLine("  LAST_QUALITY [${ev.visualReviewSource}]: Tech=${ev.technicalScore} Art=${ev.artisticScore} Anim=${ev.animationScore} (${ev.defectSummary.size} defect(s))")
        }
        val activePurpose = directive.component?.purpose.orEmpty().uppercase()
        if (activePurpose == "FX" || activePurpose == "SECONDARY_MOTION") {
            appendLine("  DIRECTOR_BRIDGE: Consider TAG_ELEMENTS_WITH_TRACKER for reusable part tracking, APPLY_TRACKER_FX_RANGE for frame-range FX, CREATE_SMEAR_FRAME on fast frames, and SAVE_TO_ASSET_LIBRARY for final character/prop reuse.")
        }
    }.trim()

    /**
     * Projects the authoritative DirectorSession and live project into a lightweight UI summary
     * for the Floating HUD and AI Studio Activity Panel.
     */
    fun buildUiSummary(
        session: DirectorSession?,
        project: ProjectData?,
        hasUnfinishedResume: Boolean = false,
    ): DirectorUiSummary? {
        if (session == null) return null
        val eval = session.lastQualityEvaluation
        val defectHighlights = eval?.defectSummary.orEmpty().take(3)
        val aiLayerCount = project?.let { p ->
            p.layers.count { AiLayerManager.isAiOwned(session.task, it.id) }
        } ?: session.task.aiAuthoredLayerIds.size
        val taggedElementCount = project?.layers?.sumOf { layer ->
            layer.frames.sumOf { f -> f.elements.count { !it.trackerTagId.isNullOrBlank() } }
        } ?: 0
        val canRollback = session.checkpoints.isNotEmpty() ||
            session.task.aiAuthoredLayerIds.isNotEmpty() ||
            session.task.aiAuthoredElementIds.isNotEmpty()
        return DirectorUiSummary(
            overallStatusLabel = session.overallStatus.label,
            isAccepted = session.overallStatus == DirectorCompletionStatus.ACCEPTED,
            hasUnfinishedResume = hasUnfinishedResume && !session.task.isCompleted,
            checkpointCount = session.checkpoints.size,
            continuityDefectCount = eval?.defectSummary?.size ?: 0,
            continuityHighlights = defectHighlights,
            canRollback = canRollback,
            aiLayerCount = aiLayerCount,
            taggedElementCount = taggedElementCount,
            visualReviewSource = eval?.visualReviewSource ?: session.lastVisionReviewSource,
        )
    }

    /**
     * Converts a [DirectorPoseSpec]'s numeric channels (`hipOffsetY`, `torsoLeanDeg`,
     * `armSwingNorm`, `secondaryLagNorm`, `footPlanted`) into joint-constrained
     * [BoneTransform] entries for a [SkeletonData] rig.
     */
    fun applyDirectorPoseToSkeleton(
        skeleton: SkeletonData,
        pose: DirectorPoseSpec,
    ): Map<String, BoneTransform> {
        val transforms = linkedMapOf<String, BoneTransform>()
        val armAngleDeg = pose.armSwingNorm * 55f
        val secondaryDeg = pose.secondaryLagNorm * 35f

        skeleton.bones.forEach { bone ->
            val name = bone.name.lowercase(Locale.ROOT)
            val rest = bone.restTransform
            val minR = bone.constraint.minRotationDeg
            val maxR = bone.constraint.maxRotationDeg

            val isHips = name.contains("hip") || name.contains("pelvis") || name.contains("root")
            val isSpine = name.contains("spine") || name.contains("torso") || name.contains("chest")
            val isLeft = name.contains("left") || name.endsWith("_l") || name.startsWith("l_")
            val isRight = name.contains("right") || name.endsWith("_r") || name.startsWith("r_")
            val isArm = name.contains("arm") || name.contains("shoulder") || name.contains("forearm")
            val isFoot = name.contains("foot") || name.contains("ankle") || name.contains("toe")
            val isSecondary = name.contains("hair") || name.contains("cape") || name.contains("coat") ||
                name.contains("scarf") || name.contains("tail") || name.contains("skirt")

            val updated = when {
                isHips -> rest.copy(
                    localY = rest.localY + pose.hipOffsetY,
                )
                isSpine -> rest.copy(
                    localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                        rest.localRotationDeg + pose.torsoLeanDeg,
                        minR,
                        maxR,
                    ),
                )
                isArm -> {
                    val delta = when {
                        isLeft -> armAngleDeg
                        isRight -> -armAngleDeg
                        else -> armAngleDeg
                    }
                    rest.copy(
                        localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                            rest.localRotationDeg + delta,
                            minR,
                            maxR,
                        ),
                    )
                }
                isSecondary -> rest.copy(
                    localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                        rest.localRotationDeg + secondaryDeg,
                        minR,
                        maxR,
                    ),
                )
                isFoot && pose.footPlanted -> rest.copy(
                    // Counter-rotate lean so planted foot stays flush on the ground plane
                    localRotationDeg = SkeletonEngine.wrapIntoConstraintRange(
                        rest.localRotationDeg - pose.torsoLeanDeg * 0.25f,
                        minR,
                        maxR,
                    ),
                )
                else -> rest
            }
            transforms[bone.id] = updated
        }
        return transforms
    }

    /**
     * Writes a [DirectorPoseSpec] as a [BonePoseKeyframe] onto the matching skeleton rig
     * in [project] (by [characterId] when provided, else the first available rig).
     */
    fun applyDirectorPoseToProject(
        project: ProjectData,
        pose: DirectorPoseSpec,
        characterId: String? = null,
    ): ProjectData {
        val targetIdx = project.skeletons.indexOfFirst { sk ->
            characterId.isNullOrBlank() || sk.characterId.equals(characterId, ignoreCase = true)
        }
        if (targetIdx < 0) return project
        val skeleton = project.skeletons[targetIdx]
        val boneTransforms = applyDirectorPoseToSkeleton(skeleton, pose)
        val kf = BonePoseKeyframe(
            frameIndex = pose.frameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
            boneTransforms = boneTransforms,
        )
        val nextKeyframes = (skeleton.poseKeyframes.filterNot { it.frameIndex == kf.frameIndex } + kf)
            .sortedBy { it.frameIndex }
        val updatedSkeleton = skeleton.copy(poseKeyframes = nextKeyframes)
        val nextSkeletons = project.skeletons.toMutableList()
        nextSkeletons[targetIdx] = updatedSkeleton
        return project.copy(skeletons = nextSkeletons)
    }
}
