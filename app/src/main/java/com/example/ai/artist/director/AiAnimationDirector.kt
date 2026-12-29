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
import com.example.data.model.FrameData
import com.example.data.model.ProjectData
import com.example.data.model.SymbolItem
import java.io.File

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
        val verifications: List<VerificationResult> = emptyList(),
    )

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
            val blockMsg = if (allAccepted) "" else "No runnable components — check blocked dependencies or locked layers."
            val updated = session.copy(plan = syncedPlan, task = reconciledTask, overallStatus = nextStatus)
            return updated to DirectorStepDirective(
                canProceed = false,
                status = nextStatus,
                component = null,
                targetLayerId = "",
                targetLayerName = "",
                targetFrameIndex = editorFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0)),
                recommendedInspectMode = ArtistViewportMode.CONTACT_SHEET,
                poseInstruction = "",
                progressLabel = if (allAccepted) "Accepted — all components complete" else blockMsg,
                blockReason = blockMsg,
            )
        }

        // Resolve target layer deterministically via AiLayerManager (never duplicate!)
        val resolvedLayer = AiLayerManager.findExistingLayer(
            project = project,
            task = reconciledTask,
            purpose = activeComp.purpose,
            characterId = activeComp.characterId,
            sceneId = syncedPlan.sceneId,
            taskId = activeComp.id,
            layerName = activeComp.targetLayerName,
        )
        val targetLayerId = resolvedLayer?.id.orEmpty()
        val targetLayerName = resolvedLayer?.name ?: activeComp.targetLayerName

        // Compute the true next frame to work on (finish missing frames on active layer first!)
        val maxF = (project.frameCount - 1).coerceAtLeast(0)
        val fStart = activeComp.frameStart.coerceIn(0, maxF)
        val fEnd = activeComp.frameEnd.coerceIn(fStart, maxF)
        val populated = resolvedLayer?.let(AnimationTaskManager::populatedFrameIndices).orEmpty()
        val nextMissingFrame = (fStart..fEnd).firstOrNull { it !in populated }
        val targetFrame = when {
            activeComp.purpose == "POLISH" -> fStart
            nextMissingFrame != null -> nextMissingFrame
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
        val poseInstruction = buildString {
            append("${activeComp.title} — Layer \"$targetLayerName\"")
            if (targetLayerId.isNotBlank()) append(" (id=$targetLayerId)")
            append(" · Frame ${targetFrame + 1}/${activeComp.totalFrames}")
            if (poseSpec != null) {
                append(" · ${poseSpec.phase.label}: ${poseSpec.description}")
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

        // Check revision conflict before mutating
        val conflict = AiWorkspaceAwareness.detectRevisionConflict(
            expectedRevision = expectedRevision,
            currentRevision = liveRevision,
            targetLayerId = directive.targetLayerId,
            project = project,
        )
        if (conflict != null && conflict.code == "LAYER_LOCKED") {
            val blockedSession = preSession.copy(
                lastError = conflict,
                overallStatus = DirectorCompletionStatus.BLOCKED,
                task = preSession.task.copy(lastError = conflict.message),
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
            val intent = DirectorOperationIntent(
                operationId = primaryCall.operationId.ifBlank { "${activeComp?.id ?: "op"}_f${directive.targetFrameIndex}" },
                taskId = preSession.task.taskId,
                componentId = activeComp?.id.orEmpty(),
                sceneId = preSession.plan.sceneId,
                targetLayerId = resultingLayerId,
                targetFrameIndex = directive.targetFrameIndex,
                expectedRevision = liveRevision,
                description = directive.progressLabel,
                toolCall = primaryCall,
            )
            val baseVer = AiFrameManager.verifyFrameChange(
                beforeProject = project,
                afterProject = exec.updatedProject,
                layerId = resultingLayerId,
                frameIndex = directive.targetFrameIndex,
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

        // Record explicit frame completion & technical verification per frame
        val verifiedFrameSet = if (verification?.verified == true && verification.phase != OperationPhase.FAILED) {
            exec.affectedFrameIndices
        } else emptySet()
        val drawnDoneByCall = mutableSetOf<Int>()
        if (markFrameDrawingComplete) {
            drawnDoneByCall.addAll(exec.affectedFrameIndices)
            if (drawnDoneByCall.isEmpty() && directive.targetFrameIndex >= 0) {
                drawnDoneByCall.add(directive.targetFrameIndex)
            }
        }
        // Multi-frame generative tools that synthesize complete ranges mark those generated frames done
        enrichedCalls.forEach { c ->
            if (c.tool == com.example.ai.artist.ArtistNativeToolKind.CREATE_PRODUCTION ||
                c.tool == com.example.ai.artist.ArtistNativeToolKind.TWEEN_FRAMES ||
                c.tool == com.example.ai.artist.ArtistNativeToolKind.COPY_FRAME_ELEMENTS
            ) {
                val endF = if (c.endFrameIndex >= c.frameIndex) c.endFrameIndex else exec.updatedProject.frameCount - 1
                drawnDoneByCall.addAll((c.frameIndex.coerceAtLeast(0))..endF.coerceAtMost((exec.updatedProject.frameCount - 1).coerceAtLeast(0)))
            }
        }

        // Reconcile state & update plan component statuses (never auto-completing partially drawn frames!)
        val (reconciledTask, _) = AnimationTaskManager.reconcile(exec.updatedTask, exec.updatedProject, nextRev)
        var updatedPlan = syncPlanFromLiveState(
            plan = preSession.plan,
            task = reconciledTask,
            project = exec.updatedProject,
            newlyDrawnCompleteFrames = drawnDoneByCall,
            newlyVerifiedFrames = verifiedFrameSet,
            mutatedFrames = if (exec.elementsAddedCount > 0) exec.affectedFrameIndices else emptySet(),
            targetLayerIdHint = resultingLayerId,
        )

        // Check if active component just completed all its planned frames -> save checkpoint!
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

        // Keep ArtistTaskState.stages synchronized for UI compatibility
        val syncedStages = finalTask.stages.map { st ->
            val pc = updatedPlan.components.firstOrNull { it.id == st.id }
            when (pc?.status) {
                DirectorCompletionStatus.ACCEPTED,
                DirectorCompletionStatus.VISUALLY_REVIEWED -> st.copy(status = ArtistStageStatus.COMPLETED, verified = true)
                DirectorCompletionStatus.TECHNICALLY_COMPLETE,
                DirectorCompletionStatus.NEEDS_REVIEW -> st.copy(status = ArtistStageStatus.IN_PROGRESS)
                DirectorCompletionStatus.BLOCKED -> st.copy(status = ArtistStageStatus.NEEDS_MANUAL_REVIEW)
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
    ): Pair<DirectorSession, AiDirectorQualityEvaluation> {
        val eval = AiVisualContextEngine.evaluateQuality(
            project = project,
            plan = session.plan,
            frameIndex = session.task.activeFrameIndex,
            projectRevision = expectedDocumentRevision,
            visualReviewPerformed = true,
            visualReviewSource = visualReviewSource,
        )
        // Guard: Stale quality evaluation must NEVER approve a newer document revision!
        if (eval.projectRevision < liveRevision) {
            return session.copy(
                lastQualityEvaluation = eval,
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

        val defectsByLayerId = eval.continuityReports.associate { it.layerId to it.defects }
        val syncedBasePlan = syncPlanFromLiveState(session.plan, session.task, project)

        val updatedComps = syncedBasePlan.components.map { comp ->
            val boundLayerId = syncedBasePlan.layerSpecs.firstOrNull { it.specId == comp.layerSpecId }?.boundLayerId.orEmpty()
                .ifBlank { session.task.animationTasks.firstOrNull { it.id == comp.id }?.layerId.orEmpty() }
            val layerDefects = defectsByLayerId[boundLayerId].orEmpty()
            val blockers = layerDefects.filter { it.severity == "BLOCKER" }

            when {
                comp.purpose == "POLISH" -> if (eval.overallPassed && blockers.isEmpty()) {
                    comp.copy(status = DirectorCompletionStatus.ACCEPTED, outstandingCorrections = emptyList())
                } else {
                    comp.copy(status = DirectorCompletionStatus.NEEDS_REVIEW, outstandingCorrections = eval.suggestedFixes.take(4))
                }

                blockers.isNotEmpty() -> {
                    val nextAttempts = comp.attempts + 1
                    comp.copy(
                        status = if (nextAttempts >= comp.maxAttempts) DirectorCompletionStatus.BLOCKED else DirectorCompletionStatus.NEEDS_REVIEW,
                        attempts = nextAttempts,
                        outstandingCorrections = blockers.map { it.suggestedFix }.distinct().take(4),
                    )
                }

                // Never skip incomplete components or auto-accept partially drawn frames!
                !comp.hasAllFramesDrawnComplete -> {
                    val missing = (comp.allPlannedFrames - comp.drawnCompleteFrames).sorted()
                    val note = "Incomplete frame task(s): ${missing.take(6).joinToString(",") { "F${it + 1}" }}"
                    comp.copy(
                        status = if (comp.populatedFrames.isNotEmpty()) DirectorCompletionStatus.IN_PROGRESS else DirectorCompletionStatus.NOT_STARTED,
                        outstandingCorrections = (comp.outstandingCorrections + note).distinct().take(4),
                    )
                }

                comp.status == DirectorCompletionStatus.TECHNICALLY_COMPLETE ||
                    comp.status == DirectorCompletionStatus.VISUALLY_REVIEWED ||
                    comp.status == DirectorCompletionStatus.NEEDS_REVIEW -> {
                    val clean = eval.overallPassed && blockers.isEmpty()
                    val target = when {
                        clean -> DirectorCompletionStatus.ACCEPTED
                        eval.overallPassed -> DirectorCompletionStatus.VISUALLY_REVIEWED
                        else -> DirectorCompletionStatus.NEEDS_REVIEW
                    }
                    comp.copy(
                        status = target,
                        visuallyReviewedFrames = if (clean) comp.allPlannedFrames else comp.visuallyReviewedFrames,
                        outstandingCorrections = layerDefects.map { it.suggestedFix }.distinct().take(3),
                    )
                }

                else -> comp
            }
        }
        val nextPlan = syncedBasePlan.copy(components = updatedComps)
        val hasBlockers = nextPlan.components.any { it.status == DirectorCompletionStatus.BLOCKED }
        val hasNeedsReview = nextPlan.components.any { it.status == DirectorCompletionStatus.NEEDS_REVIEW }
        val hasIncomplete = nextPlan.components.any { !it.hasAllFramesDrawnComplete }
        val allAccepted = nextPlan.components.all { it.status == DirectorCompletionStatus.ACCEPTED }
        val overallStatus = when {
            allAccepted && eval.overallPassed && !hasBlockers && !hasIncomplete -> DirectorCompletionStatus.ACCEPTED
            hasBlockers -> DirectorCompletionStatus.BLOCKED
            hasNeedsReview || !eval.overallPassed -> DirectorCompletionStatus.NEEDS_REVIEW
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
                "Accepted — Tech ${eval.technicalScore} / Art ${eval.artisticScore} / Anim ${eval.animationScore}"
            } else {
                "Review: ${overallStatus.label} (${eval.defectSummary.size} finding(s))"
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
                    label = "Visual review (${overallStatus.label})",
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
            visualReviewCompleted = true,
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
    ): DirectorSession {
        val nextPlan = session.plan.copy(
            components = session.plan.components.map { comp ->
                if (comp.id != componentId) comp else {
                    val valid = frameIndices.filter { it in comp.allPlannedFrames }.toSet()
                    val mergedDone = comp.drawnCompleteFrames + valid
                    val allDone = comp.allPlannedFrames.all { it in mergedDone }
                    comp.copy(
                        drawnCompleteFrames = mergedDone,
                        status = when {
                            comp.status == DirectorCompletionStatus.ACCEPTED -> DirectorCompletionStatus.ACCEPTED
                            allDone && comp.outstandingCorrections.isEmpty() -> DirectorCompletionStatus.TECHNICALLY_COMPLETE
                            mergedDone.isNotEmpty() || comp.populatedFrames.isNotEmpty() -> DirectorCompletionStatus.IN_PROGRESS
                            else -> comp.status
                        },
                    )
                }
            },
        )
        val synced = syncPlanFromLiveState(nextPlan, session.task, project)
        return session.copy(plan = synced)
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
            val matched = spec.boundLayerId.takeIf { it.isNotBlank() }?.let { layersById[it] }
                ?: AiLayerManager.findExistingLayer(project, task, purpose = spec.purpose, characterId = spec.characterId, layerName = spec.layerName)
            if (matched != null) spec.copy(boundLayerId = matched.id, layerName = matched.name) else spec
        }
        val specById = updatedSpecs.associateBy { it.specId }
        val updatedComps = plan.components.map { comp ->
            val spec = specById[comp.layerSpecId]
            val layer = spec?.boundLayerId?.takeIf { it.isNotBlank() }?.let { layersById[it] }
                ?: task.animationTasks.firstOrNull { it.id == comp.id }?.layerId?.takeIf { it.isNotBlank() }?.let { layersById[it] }
            if (comp.purpose == "POLISH") {
                comp
            } else if (layer == null) {
                // Missing/deleted layer: never silently stay ACCEPTED
                if (comp.status == DirectorCompletionStatus.ACCEPTED) {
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
                    if (isTargetedLayer) newlyDrawnCompleteFrames.filter { it in rangeSet } else emptySet()
                val nextVerified = (comp.technicallyVerifiedFrames.filter { it in livePopulated }.toSet()) +
                    if (isTargetedLayer) newlyVerifiedFrames.filter { it in rangeSet } else emptySet()
                val nextReviewed = if (isTargetedLayer && mutatedFrames.isNotEmpty()) {
                    comp.visuallyReviewedFrames - mutatedFrames
                } else {
                    comp.visuallyReviewedFrames
                }.filter { it in livePopulated }.toSet()

                val allDrawnDone = rangeSet.all { it in nextDrawnComplete }
                val allReviewed = rangeSet.all { it in nextReviewed }
                val nextStatus = when {
                    comp.status == DirectorCompletionStatus.ACCEPTED && allDrawnDone && allReviewed -> DirectorCompletionStatus.ACCEPTED
                    comp.status == DirectorCompletionStatus.VISUALLY_REVIEWED && allDrawnDone && allReviewed -> DirectorCompletionStatus.VISUALLY_REVIEWED
                    comp.outstandingCorrections.isNotEmpty() -> DirectorCompletionStatus.NEEDS_REVIEW
                    allDrawnDone -> DirectorCompletionStatus.TECHNICALLY_COMPLETE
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
            appendLine("  INSTRUCTION: ${directive.poseInstruction}")
        }
        if (directive.discrepancyResolvedNote.isNotBlank()) {
            appendLine("  STATE_SYNCED: ${directive.discrepancyResolvedNote}")
        }
        session.lastQualityEvaluation?.let { ev ->
            appendLine("  LAST_QUALITY: Tech=${ev.technicalScore} Art=${ev.artisticScore} Anim=${ev.animationScore} (${ev.defectSummary.size} defect(s))")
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
        )
    }
}
