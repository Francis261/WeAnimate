package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.ai.AiArtStylePreset
import com.example.ai.AiChatMessage
import com.example.ai.AiChatMode
import com.example.ai.AiChatRole
import com.example.ai.AiImageQuality
import com.example.ai.AiImageStudioEngine
import com.example.ai.AiMediaFallbackPolicy
import com.example.ai.AiPlanCardData
import com.example.ai.AiPlanStepItem
import com.example.ai.AiProviderProtocol
import com.example.ai.AiProviderStore
import com.example.ai.AiQuestionCardData
import com.example.ai.AiRetryPolicy
import com.example.ai.AiStudioMemoryManager
import com.example.ai.AiStudioModelOption
import com.example.ai.AiToolCallBlockItem
import com.example.ai.AiToolCallStatus
import com.example.ai.AiVideoReviewRequest
import com.example.ai.formatFriendlyAiError
import com.example.ai.isMaxTokenStop
import com.example.ai.artist.AiArtistContextManager
import com.example.ai.artist.AiArtistDefectDetector
import com.example.ai.artist.AiArtistExecutionPolicy
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistSceneBuilder
import com.example.ai.artist.SceneObjectKind
import com.example.ai.artist.AiContextLimitException
import com.example.ai.artist.AiArtistProvider
import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistUiState
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiBrushStateUpdate
import com.example.ai.artist.AiColorStateUpdate
import com.example.ai.artist.AiMediaRequest
import com.example.ai.artist.AiPlaybackCommand
import com.example.ai.artist.AiQcGatePolicy
import com.example.ai.artist.AiArtistStageIntegrityGuard
import com.example.ai.artist.AiStageOverridePolicy
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.AiToolEditorContext
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.AnimationTaskStatus
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPendingConfirmation
import com.example.ai.artist.ArtistRoutingDecision
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistStepResponse
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.CapabilityAwareArtistRouter
import com.example.ai.artist.DrawingOpResult
import com.example.ai.artist.DrawingTransaction
import com.example.ai.artist.ExternalToolCallingArtistProvider
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.artist.NativeArtistExecOutcome
import com.example.ai.artist.ProgressiveExecutionConfig
import com.example.ai.artist.TransactionUndoHelper
import com.example.ai.artist.director.AiAnimationDirector
import com.example.ai.artist.director.AiAnimationPlanner
import com.example.ai.artist.director.AiRecoveryManager
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.director.DirectorCheckpoint
import com.example.ai.artist.director.DirectorCheckpointKind
import com.example.ai.artist.director.DirectorCompletionStatus
import com.example.data.model.ExportFormat
import com.example.data.model.ExportResolution
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SceneMarker
import com.example.data.model.SceneTransition
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.AnimationQcEngine
import com.example.engine.CanvasRenderer
import com.example.ai.AiAgentForegroundService
import com.example.ai.AiChatHistoryStore
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.DrawingTool
import com.example.data.model.FillMode
import com.example.data.model.GradientStyle
import com.example.data.model.SymmetryMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val ARTIST_TAG = "AiArtistOrchestrator"
private const val MAX_CONSECUTIVE_FAILURES = 20

/**
 * Isolated internal tool/cursor state used ONLY by the AI Agent so AI brush/tool/selection/frame
 * operations never open user panels, change user brushes, or yank the user's viewed frame.
 */
internal data class AiInternalToolSession(
    val activeTool: DrawingTool = DrawingTool.DRAW,
    val brushStyle: BrushStyle = BrushStyle.PEN,
    val brushColorArgb: Long = 0xFF16161DL,
    val brushSizeNorm: Float = 0.014f,
    val brushOpacity: Float = 1f,
    val brushTuning: BrushTuning = BrushTuning(),
    val brushStabilizer: Float = 0.35f,
    val fillMode: FillMode = FillMode.BUCKET,
    val gradientStyle: GradientStyle = GradientStyle.NONE,
    val gradientEndColorArgb: Long = 0xFF3A7BD5L,
    val selectedElementIds: Set<String> = emptySet(),
    val clipboardElements: List<StrokeElement> = emptyList(),
    val activeSymmetry: SymmetryMode = SymmetryMode.OFF,
    val activeFrameIndex: Int = 0,
    val activeLayerIndex: Int = 0,
)

/**
 * Per-ViewModel / process runtime controller storing the sole unified AI Animator coroutine job,
 * background scope for uninterrupted off-screen work, isolated AI tool state, reversible
 * transaction checkpoints, and active provider configuration.
 */
internal object AiArtistRuntime {
    val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var activeJob: Job? = null
    val checkpoints = ArrayDeque<ProjectData>()
    val transactions = ArrayDeque<DrawingTransaction>()
    var progressiveConfig = ProgressiveExecutionConfig(enabled = true, pacingDelayMs = 0L, maxElementsPerBatch = 8)
    var pendingConfirmedOnce: Boolean = false
    var provider: AiArtistProvider = FirebaseAiArtistProvider()
    var activeDirectorSession: AiAnimationDirector.DirectorSession? = null
    var aiToolSession: AiInternalToolSession = AiInternalToolSession()
    // Production observability counters (used to verify single authoritative path & visual delivery)
    var directorStepsExecuted: Int = 0
    var visualImagesAttachedCount: Int = 0
    var visualUploadsSkippedCount: Int = 0
    var nonVisionFallbacksCount: Int = 0
    var postDrawingVisionReviewsCount: Int = 0
    var lastVisualReviewSource: String = "UNREVIEWED"
}

fun EditorViewModel.setAiArtistRunMode(mode: AiArtistRunMode) {
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(runMode = mode)) }
}

fun EditorViewModel.pauseResumeAiArtist() {
    val st = _uiState.value
    val task = st.aiArtistState.task ?: return
    val nextPaused = !task.isPaused
    val updated = task.copy(
        isPaused = nextPaused,
        lastOperation = if (nextPaused) "Paused by user" else "Resuming artwork…",
    )
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = updated)) }
    persistArtistTask(updated)
    if (!nextPaused && !st.aiArtistState.isRunning && !updated.isCompleted && !updated.isStopped) {
        resumeArtistLoopFromCurrentState()
    }
}

fun EditorViewModel.stopAiArtist() {
    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null
    aiChatJob?.cancel()
    aiChatJob = null
    activeLiveAiMsgId = null
    pendingAiSteeringNotes.clear()
    val cur = _uiState.value.aiArtistState.task
    if (cur == null || cur.isCompleted || cur.isStopped) {
        _uiState.update {
            it.copy(
                aiIsThinking = false,
                aiThinkingLabel = "",
                aiArtistState = AiArtistUiState(runMode = it.aiArtistState.runMode),
            )
        }
        return
    }
    val stopped = cur.copy(
        isStopped = true,
        isPaused = false,
        awaitingConfirmation = null,
        lastOperation = "Stopped by user",
    )
    _uiState.update {
        it.copy(
            aiIsThinking = false,
            aiThinkingLabel = "",
            aiArtistState = it.aiArtistState.copy(
                isRunning = false,
                task = stopped,
            ),
        )
    }
    AiAgentForegroundService.stop(getApplication())
    persistArtistTask(stopped)
}

/**
 * Resumes a blocked, paused, or retry-exhausted AI Artist task EXACTLY where it left off
 * without sending any "continue" user message to the model or replanning from scratch.
 * Progress percent, checkpoints, layer registries, scene model, and completed stages stay intact.
 */
fun EditorViewModel.resumeArtistFromExactCheckpoint() {
    val st = _uiState.value
    val task = st.aiArtistState.task ?: return
    val (provider, readinessError) = resolveUnifiedAiArtistProvider()
    if (provider == null) {
        showStatus(readinessError ?: "Configure an AI provider before retrying.")
        return
    }
    val preservedProgress = task.progressPercent
    val revivedStages = task.stages.mapIndexed { idx, s ->
        when {
            s.status == ArtistStageStatus.NEEDS_MANUAL_REVIEW || s.status == ArtistStageStatus.FAILED -> s.copy(
                status = if (idx == task.activeStageIndex) ArtistStageStatus.IN_PROGRESS else ArtistStageStatus.NEEDS_REVISION,
                attempts = 0,
                maxAttempts = maxOf(s.maxAttempts, 20),
            )
            idx == task.activeStageIndex && s.attempts >= s.maxAttempts -> s.copy(
                attempts = 0,
                maxAttempts = maxOf(s.maxAttempts, 20),
            )
            else -> s
        }
    }
    val revivedAnimTasks = task.animationTasks.map { comp ->
        if (comp.status == AnimationTaskStatus.BLOCKED) {
            comp.copy(status = AnimationTaskStatus.IN_PROGRESS)
        } else comp
    }
    val resumedTask = task.copy(
        stages = revivedStages,
        animationTasks = revivedAnimTasks,
        isPaused = false,
        isStopped = false,
        isCompleted = false,
        awaitingConfirmation = null,
        lastError = null,
        lastKnownProgressPercent = preservedProgress,
        lastOperation = "Resuming from exact checkpoint (${preservedProgress}%)…",
    )
    AiArtistRuntime.activeDirectorSession = AiArtistRuntime.activeDirectorSession?.let { ds ->
        ds.copy(
            overallStatus = DirectorCompletionStatus.IN_PROGRESS,
            task = resumedTask,
            lastError = null,
            plan = ds.plan.copy(
                components = ds.plan.components.map { cp ->
                    if (cp.status == DirectorCompletionStatus.BLOCKED || cp.attempts >= cp.maxAttempts) {
                        cp.copy(
                            status = DirectorCompletionStatus.IN_PROGRESS,
                            attempts = 0,
                            maxAttempts = maxOf(cp.maxAttempts, 20),
                        )
                    } else cp
                },
            ),
        )
    }
    persistArtistTask(resumedTask)
    _uiState.update {
        it.copy(
            aiIsThinking = true,
            aiThinkingLabel = "Resuming from checkpoint (${preservedProgress}%)…",
            aiArtistState = it.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                task = resumedTask,
                directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, it.project),
                logFeed = (it.aiArtistState.logFeed + "Resumed exactly from checkpoint (${preservedProgress}%).").takeLast(20),
            ),
        )
    }
    resumeArtistLoopFromCurrentState()
}

/**
 * Manual override: accept a stage (e.g., stuck near passing QC) and advance straight to the
 * next stage without sending a "continue" message or replanning.
 */
fun EditorViewModel.acceptArtistStageAndContinue(stageId: String) {
    applyStageOverrideCompletion(stageId = stageId, markCompleted = true)
}

/**
 * Manual override: skip a stage that isn't needed or keeps failing, and advance straight to
 * the next stage without losing existing artwork or progress.
 */
fun EditorViewModel.skipArtistStageAndContinue(stageId: String) {
    applyStageOverrideCompletion(stageId = stageId, markCompleted = false)
}

private fun EditorViewModel.applyStageOverrideCompletion(
    stageId: String,
    markCompleted: Boolean,
) {
    val st = _uiState.value
    val task = st.aiArtistState.task ?: return
    if (task.stages.isEmpty()) return

    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null

    val result = if (markCompleted) {
        AiStageOverridePolicy.acceptStage(task, stageId)
    } else {
        AiStageOverridePolicy.skipStage(task, stageId)
    }
    val nextTask = result.task
    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    val projectNow = st.project

    val updatedSession = AiArtistRuntime.activeDirectorSession?.let { ds ->
        val updatedComponents = ds.plan.components.map { cp ->
            if (cp.id == result.targetStage.id ||
                cp.targetLayerName.equals(result.targetStage.targetLayerName, ignoreCase = true)
            ) {
                cp.copy(
                    status = DirectorCompletionStatus.ACCEPTED,
                    outstandingCorrections = emptyList(),
                )
            } else cp
        }
        val nextOverall = if (result.completedAllStages) {
            DirectorCompletionStatus.ACCEPTED
        } else {
            DirectorCompletionStatus.IN_PROGRESS
        }
        val nextPlan = ds.plan.copy(components = updatedComponents)
        val checkpoints = if (projectNow != null) {
            AiRecoveryManager.saveCheckpoint(
                memDir,
                DirectorCheckpoint(
                    kind = DirectorCheckpointKind.MANUAL_USER_EDIT,
                    label = if (markCompleted) "User accepted: ${result.targetStage.title}" else "User skipped: ${result.targetStage.title}",
                    projectId = projectNow.id,
                    projectRevision = st.revision.toLong(),
                    taskSnapshot = nextTask,
                    planSnapshot = nextPlan,
                    aiCreatedLayerIdsAtPoint = nextTask.aiAuthoredLayerIds,
                    aiCreatedElementIdsAtPoint = nextTask.aiAuthoredElementIds,
                ),
            )
        } else ds.checkpoints
        AiRecoveryManager.savePlan(memDir, nextPlan)
        ds.copy(
            plan = nextPlan,
            task = nextTask,
            overallStatus = nextOverall,
            lastError = null,
            checkpoints = checkpoints,
        )
    }
    AiArtistRuntime.activeDirectorSession = updatedSession
    persistArtistTask(nextTask)

    val noteMsg = AiChatMessage(
        role = AiChatRole.ASSISTANT,
        text = result.logMessage,
        mode = AiChatMode.DRAW,
    )
    if (result.completedAllStages) {
        AiAgentForegroundService.stop(getApplication())
        _uiState.update {
            it.copy(
                aiIsThinking = false,
                aiThinkingLabel = "",
                aiChatMessages = it.aiChatMessages + noteMsg,
                aiArtistState = it.aiArtistState.copy(
                    isRunning = false,
                    task = nextTask,
                    directorSummary = AiAnimationDirector.buildUiSummary(updatedSession, it.project),
                    logFeed = (it.aiArtistState.logFeed + result.logMessage).takeLast(20),
                ),
            )
        }
        persistAiChatMessages()
        showStatus(result.logMessage)
        return
    }

    val (provider, readinessError) = resolveUnifiedAiArtistProvider()
    if (provider == null) {
        _uiState.update {
            it.copy(
                aiIsThinking = false,
                aiThinkingLabel = "",
                aiChatMessages = it.aiChatMessages + noteMsg,
                aiArtistState = it.aiArtistState.copy(
                    isRunning = false,
                    task = nextTask.copy(isPaused = true),
                    directorSummary = AiAnimationDirector.buildUiSummary(updatedSession, it.project),
                    logFeed = (it.aiArtistState.logFeed + result.logMessage).takeLast(20),
                ),
            )
        }
        persistAiChatMessages()
        showStatus(readinessError ?: result.logMessage)
        return
    }

    _uiState.update {
        it.copy(
            aiIsThinking = true,
            aiThinkingLabel = result.logMessage,
            aiChatMessages = it.aiChatMessages + noteMsg,
            aiArtistState = it.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                task = nextTask,
                directorSummary = AiAnimationDirector.buildUiSummary(updatedSession, it.project),
                logFeed = (it.aiArtistState.logFeed + result.logMessage).takeLast(20),
            ),
        )
    }
    persistAiChatMessages()
    resumeArtistLoopFromCurrentState()
}

/**
 * Manual override: reassign a stuck or blocked stage to either an existing project layer
 * or a freshly created unlocked layer (isolated from the user's currently selected layer)
 * and resume immediately from the current checkpoint.
 */
fun EditorViewModel.reassignArtistStageLayer(
    stageId: String,
    existingLayerId: String? = null,
    newLayerName: String? = null,
) {
    val st = _uiState.value
    val task = st.aiArtistState.task ?: return
    val proj = st.project ?: return
    val stage = task.stages.firstOrNull { it.id == stageId }
        ?: task.stages.getOrNull(task.activeStageIndex.coerceIn(0, (task.stages.size - 1).coerceAtLeast(0)))
        ?: return

    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null

    val chosenLayer: LayerData
    val chosenOrderIndex: Int
    val existing = existingLayerId?.let { id -> proj.layers.withIndex().firstOrNull { it.value.id == id } }
    if (existing != null) {
        chosenLayer = existing.value
        chosenOrderIndex = existing.index
    } else {
        val baseName = newLayerName?.trim()?.takeIf { it.isNotEmpty() }
            ?: "${stage.targetLayerName.ifBlank { stage.title }} Alt"
        val existingCount = proj.layers.count { it.name.startsWith(baseName, ignoreCase = true) }
        val finalName = if (existingCount == 0) baseName else "$baseName ${existingCount + 1}"
        val created = LayerData(
            name = finalName.take(36),
            frames = List(proj.frameCount.coerceAtLeast(1)) { FrameData() },
            isVisible = true,
            isLocked = false,
        )
        // Mutate the project WITHOUT switching the user's activeLayerIndex.
        commitMutation(recordUndo = true, historyLabel = "Create AI Layer: ${created.name}") { p ->
            p.copy(layers = p.layers + created)
        }
        chosenLayer = created
        chosenOrderIndex = (_uiState.value.project?.layers?.size ?: (proj.layers.size + 1)) - 1
    }

    val updatedProj = _uiState.value.project ?: proj
    val overrideResult = AiStageOverridePolicy.reassignStageLayer(
        task = task,
        stageId = stage.id,
        layerId = chosenLayer.id,
        layerName = chosenLayer.name,
        layerOrderIndex = chosenOrderIndex,
        projectFrameCount = updatedProj.frameCount,
    )
    val nextTask = if (existing == null) {
        overrideResult.task.copy(
            aiAuthoredLayerIds = overrideResult.task.aiAuthoredLayerIds + chosenLayer.id,
        )
    } else {
        overrideResult.task
    }

    // Isolate AI cursor so user's viewed layer stays untouched.
    AiArtistRuntime.aiToolSession = AiArtistRuntime.aiToolSession.copy(
        activeLayerIndex = chosenOrderIndex.coerceIn(0, (updatedProj.layers.size - 1).coerceAtLeast(0)),
    )

    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    val updatedSession = AiArtistRuntime.activeDirectorSession?.let { ds ->
        val updatedComponents = ds.plan.components.map { cp ->
            if (cp.id == stage.id || cp.targetLayerName.equals(stage.targetLayerName, ignoreCase = true)) {
                cp.copy(
                    targetLayerName = chosenLayer.name,
                    status = DirectorCompletionStatus.IN_PROGRESS,
                    attempts = 0,
                    maxAttempts = maxOf(cp.maxAttempts, 20),
                    outstandingCorrections = emptyList(),
                )
            } else cp
        }
        val nextPlan = ds.plan.copy(components = updatedComponents)
        val checkpoints = AiRecoveryManager.saveCheckpoint(
            memDir,
            DirectorCheckpoint(
                kind = DirectorCheckpointKind.LAYER_SETUP,
                label = "User switched \"${stage.title}\" to \"${chosenLayer.name}\"",
                projectId = updatedProj.id,
                projectRevision = _uiState.value.revision.toLong(),
                taskSnapshot = nextTask,
                planSnapshot = nextPlan,
                aiCreatedLayerIdsAtPoint = nextTask.aiAuthoredLayerIds,
                aiCreatedElementIdsAtPoint = nextTask.aiAuthoredElementIds,
            ),
        )
        AiRecoveryManager.savePlan(memDir, nextPlan)
        ds.copy(
            plan = nextPlan,
            task = nextTask,
            overallStatus = DirectorCompletionStatus.IN_PROGRESS,
            lastError = null,
            checkpoints = checkpoints,
        )
    }
    AiArtistRuntime.activeDirectorSession = updatedSession
    persistArtistTask(nextTask)

    val noteMsg = AiChatMessage(
        role = AiChatRole.ASSISTANT,
        text = overrideResult.logMessage,
        mode = AiChatMode.DRAW,
    )
    val (provider, readinessError) = resolveUnifiedAiArtistProvider()
    if (provider == null) {
        _uiState.update {
            it.copy(
                aiIsThinking = false,
                aiThinkingLabel = "",
                aiChatMessages = it.aiChatMessages + noteMsg,
                aiArtistState = it.aiArtistState.copy(
                    isRunning = false,
                    task = nextTask.copy(isPaused = true),
                    directorSummary = AiAnimationDirector.buildUiSummary(updatedSession, it.project),
                    logFeed = (it.aiArtistState.logFeed + overrideResult.logMessage).takeLast(20),
                ),
            )
        }
        persistAiChatMessages()
        showStatus(readinessError ?: overrideResult.logMessage)
        return
    }

    _uiState.update {
        it.copy(
            aiIsThinking = true,
            aiThinkingLabel = overrideResult.logMessage,
            aiChatMessages = it.aiChatMessages + noteMsg,
            aiArtistState = it.aiArtistState.copy(
                isActive = true,
                isRunning = true,
                task = nextTask,
                directorSummary = AiAnimationDirector.buildUiSummary(updatedSession, it.project),
                logFeed = (it.aiArtistState.logFeed + overrideResult.logMessage).takeLast(20),
            ),
        )
    }
    persistAiChatMessages()
    resumeArtistLoopFromCurrentState()
}

fun EditorViewModel.dismissAiArtistPanel() {
    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null
    AiArtistRuntime.checkpoints.clear()
    AiArtistRuntime.transactions.clear()
    AiArtistRuntime.activeDirectorSession = null
    AiVisualContextEngine.clearCache()
    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    AiArtistWorkingMemory.clear(memDir)
    AiRecoveryManager.clearPlan(memDir)
    AiRecoveryManager.clearCheckpoints(memDir)
    AiAgentForegroundService.stop(getApplication())
    _uiState.update {
        it.copy(
            aiIsThinking = false,
            aiThinkingLabel = "",
            aiArtistState = AiArtistUiState(
                runMode = it.aiArtistState.runMode,
                autoApproveDestructive = it.aiPermissions.autoApproveDestructiveActions,
            ),
        )
    }
}

/**
 * Safely rolls back AI-authored layers/elements created by the current Director assignment
 * while strictly preserving user-authored content and unrelated edits.
 */
fun EditorViewModel.rollbackCurrentAiDirectorTask() {
    val st = _uiState.value
    val project = st.project ?: return
    val task = st.aiArtistState.task ?: return
    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    val session = AiArtistRuntime.activeDirectorSession ?: AiAnimationDirector.DirectorSession(
        plan = AiRecoveryManager.loadPlan(memDir, project.id) ?: AiAnimationPlanner.createPlan(task.originalRequest, project),
        task = task,
        overallStatus = DirectorCompletionStatus.IN_PROGRESS,
        checkpoints = AiRecoveryManager.loadCheckpoints(memDir, project.id),
    )
    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null
    val (restoredPair, rollbackRes) = AiAnimationDirector.rollbackAiTask(memDir, project, session)
    val (safeProj, restoredSession) = restoredPair
    AiArtistRuntime.activeDirectorSession = restoredSession
    commitMutation(recordUndo = true, historyLabel = "AI Rollback") { safeProj }
    _uiState.update {
        it.copy(
            aiIsThinking = false,
            aiThinkingLabel = "",
            aiArtistState = it.aiArtistState.copy(
                isRunning = false,
                task = restoredSession.task,
                logFeed = (it.aiArtistState.logFeed + rollbackRes.message).takeLast(20),
                directorSummary = AiAnimationDirector.buildUiSummary(restoredSession, safeProj),
            ),
        )
    }
    showStatus(rollbackRes.message)
}

fun EditorViewModel.undoLastAiArtistStep() {
    val tx = AiArtistRuntime.transactions.removeLastOrNull()
    if (tx != null) {
        AiArtistRuntime.checkpoints.removeLastOrNull()
        val cur = _uiState.value.project
        if (cur != null) {
            val rolledBack = TransactionUndoHelper.rollbackPreservingLaterEdits(cur, tx)
            commitMutation(recordUndo = true, historyLabel = "Undo AI: ${tx.name}") { rolledBack }
            showStatus("Undid ${TransactionUndoHelper.formatSummary(tx)}")
            return
        }
    }
    val snapshot = AiArtistRuntime.checkpoints.removeLastOrNull()
    if (snapshot != null) {
        commitMutation(recordUndo = true, historyLabel = "Undo AI Artist Step") { snapshot }
        showStatus("Reverted last AI Artist step")
    } else {
        undo()
    }
}

fun EditorViewModel.sendAiArtistSteering(note: String) {
    val clean = note.trim()
    if (clean.isEmpty()) return
    val task = _uiState.value.aiArtistState.task
    if (task == null) {
        startAutonomousAiArtist(clean)
        return
    }
    val updated = task.copy(
        pendingUserNotes = task.pendingUserNotes + clean,
        lastOperation = "Received instruction: \"$clean\"",
        isCompleted = false,
        isStopped = false,
    )
    _uiState.update {
        it.copy(
            aiArtistState = it.aiArtistState.copy(
                isActive = true,
                task = updated,
                logFeed = (it.aiArtistState.logFeed + "You: $clean").takeLast(20),
            ),
        )
    }
    persistArtistTask(updated)
    if (!_uiState.value.aiArtistState.isRunning) {
        resumeArtistLoopFromCurrentState()
    }
}

/**
 * Grants or revokes the AI's full permission to run destructive actions without asking.
 *
 * With full permission the artist applies destructive tool calls (deleting or clearing existing
 * artwork, erasing regions, merging layers, flattening) immediately. Without it the task pauses
 * and the user approves or rejects the operation in the prompt above the chat input.
 */
fun EditorViewModel.setAiAutoApproveDestructiveActions(enabled: Boolean) {
    val settings = _uiState.value.aiPermissions.copy(autoApproveDestructiveActions = enabled)
    _uiState.update {
        it.copy(
            aiPermissions = settings,
            aiArtistState = it.aiArtistState.copy(autoApproveDestructive = enabled),
        )
    }
    runCatching {
        com.example.ai.AiPermissionStore(getApplication()).save(settings)
    }
    showStatus(if (enabled) "AI full permission granted" else "AI asks before destructive actions")
}

fun EditorViewModel.resolveAiArtistConfirmation(approved: Boolean) {
    val task = _uiState.value.aiArtistState.task ?: return
    val pending = task.awaitingConfirmation
    AiArtistRuntime.pendingConfirmedOnce = approved
    val updatedDeclined = if (!approved && pending != null && pending.opSignature.isNotBlank()) {
        task.declinedOpSignatures + pending.opSignature
    } else {
        task.declinedOpSignatures
    }
    val updated = task.copy(
        awaitingConfirmation = null,
        isPaused = false,
        declinedOpSignatures = updatedDeclined,
        lastOperation = if (approved) {
            "Approved — applying operation…"
        } else {
            "Declined \"${pending?.title ?: "edit"}\" — leaving your artwork intact and continuing…"
        },
        decisions = if (approved) {
            task.decisions + "User approved: ${pending?.title ?: "edit"}."
        } else {
            task.decisions + "User declined \"${pending?.title ?: "edit"}\" on human artwork — skip it and continue remaining work."
        },
        pendingUserNotes = if (!approved && pending != null) {
            task.pendingUserNotes + "Skip declined change \"${pending.title}\" on \"${pending.affectedLayerName}\" — preserve the human artwork and continue other tasks."
        } else task.pendingUserNotes,
    )
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = updated)) }
    persistArtistTask(updated)
}

/**
 * Resolves the single active [AiArtistProvider] (Firebase Gemini or configured External OpenAI/NVIDIA/OpenRouter/Anthropic).
 * Returns Pair(provider, null) when ready, or Pair(null, readinessErrorMessage) when missing API key or model config.
 */
internal fun EditorViewModel.resolveUnifiedAiArtistProvider(): Pair<AiArtistProvider?, String?> {
    val st = _uiState.value
    val activeProvider = st.aiProviderRegistry.activeProvider
    val activeModel = st.aiProviderRegistry.activeModel
    return if (activeProvider.protocol == AiProviderProtocol.FIREBASE_GEMINI) {
        val selectedOpt = AiStudioModelOption.fromId(activeModel.id)
        val curProvider = AiArtistRuntime.provider
        val resolved = if (curProvider is FirebaseAiArtistProvider && curProvider.selectedModelOption == selectedOpt) {
            curProvider
        } else {
            FirebaseAiArtistProvider(selectedModelOption = selectedOpt).also { AiArtistRuntime.provider = it }
        }
        resolved to null
    } else {
        val keyStore = AiProviderStore(getApplication())
        val apiKey = keyStore.getApiKey(activeProvider.id)
        val readinessError = ExternalToolCallingArtistProvider.validateProviderReady(activeProvider, apiKey)
        if (readinessError != null) {
            null to readinessError
        } else {
            val activeModelId = activeModel.id.ifBlank { activeProvider.models.firstOrNull()?.id.orEmpty() }
            val resolved = ExternalToolCallingArtistProvider(
                config = activeProvider,
                modelId = activeModelId,
                apiKey = apiKey,
            ).also { AiArtistRuntime.provider = it }
            resolved to null
        }
    }
}

/**
 * Single unified entry point for AI Studio chat (PLAN and DRAW modes).
 * Routes ALL drawing & animation work exclusively through Native AI Artist (`AiArtistProvider` + `AiArtistNativeToolExecutor`).
 */
internal fun EditorViewModel.startUnifiedAiAnimatorFromChat(prompt: String, attachFrame: Boolean) {
    val trimmed = prompt.trim()
    if (trimmed.isEmpty()) return

    // Live steering: typing while the unified AI Animator is running adapts the next step cleanly.
    if (_uiState.value.aiIsThinking || _uiState.value.aiArtistState.isRunning) {
        pendingAiSteeringNotes.add(trimmed)
        val activeTask = _uiState.value.aiArtistState.task
        if (activeTask != null) {
            val updatedTask = activeTask.copy(
                pendingUserNotes = activeTask.pendingUserNotes + trimmed,
                isPaused = false,
                lastOperation = "Steering queued: \"${trimmed.take(40)}\"",
            )
            persistArtistTask(updatedTask)
            _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = updatedTask)) }
        }
        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + AiChatMessage(
                    role = AiChatRole.USER,
                    text = trimmed,
                    mode = it.aiChatMode,
                ),
                aiThinkingLabel = "Steering queued · adapting next step…",
            )
        }
        return
    }

    val stateInitial = _uiState.value
    val project = stateInitial.project ?: return
    val chatMode = stateInitial.aiChatMode
    val (provider, readinessError) = resolveUnifiedAiArtistProvider()
    if (provider == null) {
        val errText = readinessError ?: "No AI provider is configured."
        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + AiChatMessage(
                    role = AiChatRole.USER,
                    text = trimmed,
                    mode = chatMode,
                ) + AiChatMessage(
                    role = AiChatRole.ASSISTANT,
                    text = errText,
                    mode = chatMode,
                    isError = true,
                    modelLabel = stateInitial.aiProviderRegistry.activeProvider.name,
                ),
            )
        }
        showStatus(errText)
        return
    }

    // Auto-compact older chat turns into persistent memory BEFORE hitting token limits.
    var autoCompacted = false
    if (AiStudioMemoryManager.needsCompaction(stateInitial.aiChatMessages, stateInitial.aiMemory)) {
        compactAiMemoryNow(silentIfNothing = true)
        autoCompacted = true
    }

    val stateBefore = _uiState.value
    val initialFrameIdx = stateBefore.currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
    pendingAiSteeringNotes.clear()

    val userMessage = AiChatMessage(
        role = AiChatRole.USER,
        text = trimmed,
        mode = chatMode,
        attachedFrameLabel = if (attachFrame) "Frame F${initialFrameIdx + 1}" else null,
    )
    val liveMsgId = UUID.randomUUID().toString()
    val livePlaceholder = AiChatMessage(
        id = liveMsgId,
        role = AiChatRole.ASSISTANT,
        text = if (chatMode == AiChatMode.PLAN) "Checking canvas & drafting plan…" else "Planning artwork…",
        mode = chatMode,
        toolBlocks = if (autoCompacted) {
            listOf(
                AiToolCallBlockItem(
                    toolName = "AUTO_COMPACT",
                    displayTitle = "Auto-Compact Memory",
                    category = "Memory",
                    status = AiToolCallStatus.DONE,
                    summary = "Saved older turns into studio memory",
                )
            )
        } else emptyList(),
        modelLabel = provider.capabilities.modelLabel,
    )
    _uiState.update {
        it.copy(
            aiChatMessages = it.aiChatMessages + userMessage + livePlaceholder,
            aiIsThinking = true,
            aiThinkingLabel = if (chatMode == AiChatMode.PLAN) "Checking project & drafting plan…" else "Planning artwork…",
        )
    }
    persistAiChatMessages()
    activeLiveAiMsgId = liveMsgId

    if (chatMode == AiChatMode.PLAN) {
        // Read-only Plan mode: inspects live canvas and returns an editable AiPlanCardData with ZERO canvas mutations.
        aiChatJob?.cancel()
        aiChatJob = viewModelScope.launch {
            val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
            var initBmp: Bitmap? = null
            try {
                val projNow = _uiState.value.project ?: project
                val frameIdx = _uiState.value.currentFrameIndex.coerceIn(0, (projNow.frameCount - 1).coerceAtLeast(0))
                val studioSnap = AiStudioInspector.buildStudioSnapshot(
                    project = projNow,
                    currentFrameIndex = frameIdx,
                    activeLayerIndex = _uiState.value.activeLayerIndex,
                    activeTool = _uiState.value.activeTool,
                    brushColorArgb = _uiState.value.brushColorArgb,
                    brushSizeNorm = _uiState.value.brushSizeNorm,
                    selectedElementCount = currentSelectionIds(_uiState.value).size,
                    symbols = _uiState.value.symbols,
                )
                initBmp = withContext(Dispatchers.Default) {
                    AiStudioInspector.renderInspectionBitmap(projNow, frameIdx, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
                }
                val visionPath = withContext(Dispatchers.IO) {
                    AiStudioInspector.saveVisionPreview(initBmp, memDir)
                }
                val plan = AiRetryPolicy.executeWithPacingAndRetry(
                    pacer = aiRequestPacer,
                    maxRetries = AiRetryPolicy.MAX_TRANSIENT_RETRIES,
                    onRetry = { ev ->
                        val sec = ((ev.delayMs + 999L) / 1000L).coerceAtLeast(1L)
                        _uiState.update { st ->
                            st.copy(
                                aiThinkingLabel = "Retrying plan ${ev.attempt}/${ev.maxRetries} in ${sec}s… · ${ev.reason.take(90)}",
                            )
                        }
                    },
                ) {
                    provider.planArtwork(trimmed, studioSnap.toPromptText(), initBmp)
                }
                val planCard = AiPlanCardData(
                    objective = plan.mainObjective,
                    summary = plan.summary,
                    existingContextCheck = "Checked ${projNow.layers.size} layers, ${projNow.frameCount}F, ${_uiState.value.symbols.size} saved assets.",
                    styleNotes = plan.styleNotes,
                    paletteHexes = plan.paletteHexes,
                    steps = plan.stages.mapIndexed { idx, st ->
                        AiPlanStepItem(
                            index = idx + 1,
                            title = st.title,
                            targetLayer = st.targetLayerName,
                            role = st.layerRole.name,
                            goal = st.goal,
                            alreadyExists = false,
                        )
                    },
                    isPreFlightForDraw = false,
                    isExecuted = false,
                )
                val finalMsg = AiChatMessage(
                    id = liveMsgId,
                    role = AiChatRole.ASSISTANT,
                    text = plan.summary.ifBlank { "Here is a step-by-step plan based on your current canvas." },
                    mode = AiChatMode.PLAN,
                    planCard = planCard,
                    visionPreviewPath = visionPath,
                    modelLabel = provider.capabilities.modelLabel,
                )
                val memDirChat = File(getApplication<Application>().filesDir, "ai_chat_memory")
                val nextMem = AiStudioMemoryManager.recordTurnOutcome(
                    memory = _uiState.value.aiMemory.copy(projectId = projNow.id),
                    userPrompt = trimmed,
                    assistantReply = finalMsg.text,
                    toolBlocks = emptyList(),
                    planCard = planCard,
                    currentMessages = _uiState.value.aiChatMessages.map { if (it.id == liveMsgId) finalMsg else it },
                )
                AiStudioMemoryManager.save(memDirChat, nextMem)
                _uiState.update { st ->
                    st.copy(
                        aiChatMessages = st.aiChatMessages.map { if (it.id == liveMsgId) finalMsg else it },
                        aiMemory = nextMem,
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
                persistAiChatMessages()
            } catch (e: TimeoutCancellationException) {
                val errMsg = AiChatMessage(
                    id = liveMsgId,
                    role = AiChatRole.ASSISTANT,
                    text = "Planning timed out. Try a faster model or retry.",
                    mode = AiChatMode.PLAN,
                    isError = true,
                    canRetry = true,
                    retryPrompt = trimmed,
                    retryAttachFrame = attachFrame,
                )
                _uiState.update {
                    it.copy(
                        aiChatMessages = it.aiChatMessages.map { m -> if (m.id == liveMsgId) errMsg else m },
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
                persistAiChatMessages()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(ARTIST_TAG, "Plan mode failed", e)
                val isMaxTok = e.isMaxTokenStop()
                if (isMaxTok) compactAiMemoryNow(silentIfNothing = true)
                val errMsg = AiChatMessage(
                    id = liveMsgId,
                    role = AiChatRole.ASSISTANT,
                    text = formatFriendlyAiError(e),
                    mode = AiChatMode.PLAN,
                    isError = true,
                    isMaxTokenError = isMaxTok,
                    canRetry = true,
                    retryPrompt = trimmed,
                    retryAttachFrame = attachFrame,
                )
                _uiState.update {
                    it.copy(
                        aiChatMessages = it.aiChatMessages.map { m -> if (m.id == liveMsgId) errMsg else m },
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                    )
                }
                persistAiChatMessages()
            } finally {
                initBmp?.recycle()
                if (activeLiveAiMsgId == liveMsgId) {
                    activeLiveAiMsgId = null
                    aiChatJob = null
                }
            }
        }
        return
    }

    // DRAW mode delegates directly to the ONE unified Native AI Artist loop.
    startAutonomousAiArtist(
        userRequest = trimmed,
        attachFrame = attachFrame,
        liveChatMsgId = liveMsgId,
        autoCompacted = autoCompacted,
    )
}

/**
 * Launches the sole unified AI Animator pipeline (Native AI Artist):
 * User instruction → Unified AI Animator → AI planning → Native AI Artist tools
 * → Editable canvas → Visual inspection & video review → Critique/QC & self-correction.
 */
fun EditorViewModel.startAutonomousAiArtist(
    userRequest: String,
    attachFrame: Boolean = false,
    liveChatMsgId: String? = null,
    autoCompacted: Boolean = false,
) {
    val cleanRequest = userRequest.trim()
    if (cleanRequest.isEmpty()) return
    val initialProject = _uiState.value.project ?: return
    val runMode = _uiState.value.aiArtistState.runMode
    val (provider, readinessError) = resolveUnifiedAiArtistProvider()
    if (provider == null) {
        val msg = readinessError ?: "No AI provider configured."
        _uiState.update { st ->
            val updatedChat = if (liveChatMsgId != null) {
                st.aiChatMessages.map {
                    if (it.id == liveChatMsgId) it.copy(text = msg, isError = true) else it
                }
            } else {
                st.aiChatMessages + AiChatMessage(
                    role = AiChatRole.ASSISTANT,
                    text = msg,
                    mode = AiChatMode.DRAW,
                    isError = true,
                    modelLabel = st.aiProviderRegistry.activeProvider.name,
                )
            }
            st.copy(
                aiChatMessages = updatedChat,
                aiIsThinking = false,
                aiThinkingLabel = "",
                aiArtistState = st.aiArtistState.copy(
                    isRunning = false,
                    logFeed = (st.aiArtistState.logFeed + msg).takeLast(20),
                ),
            )
        }
        persistAiChatMessages()
        showStatus(msg)
        return
    }

    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.checkpoints.clear()
    AiArtistRuntime.transactions.clear()
    AiArtistRuntime.pendingConfirmedOnce = false

    val seedTask = ArtistTaskState(
        projectId = initialProject.id,
        originalRequest = cleanRequest,
        mainObjective = cleanRequest,
        lastOperation = "Checking model capabilities…",
        activeModelLabel = provider.capabilities.modelLabel,
    )
    _uiState.update {
        it.copy(
            aiIsThinking = true,
            aiThinkingLabel = "Checking model capabilities…",
            aiArtistState = AiArtistUiState(
                isActive = true,
                isRunning = true,
                task = seedTask,
                runMode = runMode,
                capabilities = provider.capabilities,
                logFeed = listOf("Started: $cleanRequest"),
                autoApproveDestructive = _uiState.value.aiPermissions.autoApproveDestructiveActions,
            ),
        )
    }

    AiAgentForegroundService.onStopRequested = { stopAiArtist() }
    AiAgentForegroundService.startOrUpdate(
        context = getApplication(),
        title = "AI Artist working",
        detail = cleanRequest.take(90),
        progress = 0,
    )

    AiArtistRuntime.aiToolSession = AiInternalToolSession(
        activeFrameIndex = _uiState.value.currentFrameIndex.coerceIn(0, (initialProject.frameCount - 1).coerceAtLeast(0)),
        activeLayerIndex = _uiState.value.activeLayerIndex.coerceIn(0, (initialProject.layers.size - 1).coerceAtLeast(0)),
        activeSymmetry = initialProject.symmetryMode,
        brushColorArgb = _uiState.value.brushColorArgb,
    )

    AiArtistRuntime.activeJob = AiArtistRuntime.backgroundScope.launch {
        val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
        try {
            val routing = CapabilityAwareArtistRouter.resolveExecutionPath(
                provider = provider,
                runMode = runMode,
                userRequest = cleanRequest,
                projectAspectRatio = initialProject.aspectRatio,
            )

            if (routing is ArtistRoutingDecision.UseDirectImage) {
                val bmp = routing.bitmap
                val savedPath = withContext(Dispatchers.IO) {
                    val dir = File(getApplication<Application>().filesDir, "ai_assets").apply { mkdirs() }
                    val file = File(dir, "ai_direct_${System.currentTimeMillis()}.png")
                    FileOutputStream(file).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 95, fos) }
                    file.absolutePath
                }
                bmp.recycle()
                val createdDirectLayer = LayerData(
                    name = "AI Artwork",
                    frames = List(initialProject.frameCount.coerceAtLeast(1)) { FrameData(backgroundImagePath = savedPath) },
                    staticImagePath = savedPath,
                )
                commitMutation(recordUndo = true, historyLabel = "AI Artist Direct Image") { proj ->
                    val layer = createdDirectLayer.copy(
                        frames = List(proj.frameCount.coerceAtLeast(1)) { FrameData(backgroundImagePath = savedPath) },
                    )
                    proj.copy(layers = proj.layers + layer)
                }
                val regDoneTask = AnimationTaskManager.registerLayer(
                    task = seedTask,
                    layer = createdDirectLayer,
                    orderIndex = _uiState.value.project?.layers?.lastIndex ?: 0,
                    frameCount = _uiState.value.project?.frameCount ?: initialProject.frameCount,
                    purpose = "DETAILS",
                    role = "DETAILS",
                    isNewlyCreated = true,
                )
                val doneTask = regDoneTask.copy(
                    isCompleted = true,
                    lastOperation = "Created direct AI artwork layer",
                    activeModelLabel = "Direct Image Gen",
                )
                persistArtistTask(doneTask)
                val doneMsg = AiChatMessage(
                    id = liveChatMsgId ?: UUID.randomUUID().toString(),
                    role = AiChatRole.ASSISTANT,
                    text = "Created a direct AI artwork layer on your canvas.",
                    mode = AiChatMode.DRAW,
                    generatedImagePath = savedPath,
                    generatedTitle = "AI Artwork",
                    modelLabel = "Direct Image Gen",
                    hasExportAction = true,
                )
                _uiState.update { st ->
                    val msgs = if (liveChatMsgId != null) {
                        st.aiChatMessages.map { if (it.id == liveChatMsgId) doneMsg else it }
                    } else {
                        st.aiChatMessages + doneMsg
                    }
                    st.copy(
                        aiChatMessages = msgs,
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                        aiArtistState = st.aiArtistState.copy(
                            isRunning = false,
                            task = doneTask,
                            latestVisionPath = savedPath,
                        ),
                    )
                }
                persistAiChatMessages()
                return@launch
            }

            val fallbackNotice = (routing as ArtistRoutingDecision.UseNativeArtist).fallbackNotice
            var task = seedTask.copy(
                fallbackNotice = fallbackNotice,
                lastOperation = if (fallbackNotice != null) "Activating Native Studio Artist…" else "Planning multi-layer artwork…",
            )
            _uiState.update {
                it.copy(
                    aiThinkingLabel = task.lastOperation,
                    aiArtistState = it.aiArtistState.copy(task = task),
                )
            }
            persistArtistTask(task)

            // Capture initial studio snapshot & canvas vision
            val stateNow = _uiState.value
            val projNow = stateNow.project ?: initialProject
            val frameIdx = stateNow.currentFrameIndex.coerceIn(0, (projNow.frameCount - 1).coerceAtLeast(0))
            val studioSnap = AiStudioInspector.buildStudioSnapshot(
                project = projNow,
                currentFrameIndex = frameIdx,
                activeLayerIndex = stateNow.activeLayerIndex,
                activeTool = stateNow.activeTool,
                brushColorArgb = stateNow.brushColorArgb,
                brushSizeNorm = stateNow.brushSizeNorm,
                selectedElementCount = currentSelectionIds(stateNow).size,
                symbols = stateNow.symbols,
                aiAuthoredLayerIds = task.aiAuthoredLayerIds,
                aiAuthoredElementIds = task.aiAuthoredElementIds,
            )
            val initBmp = withContext(Dispatchers.Default) {
                AiStudioInspector.renderInspectionBitmap(projNow, frameIdx, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
            }
            val initVisionPath = withContext(Dispatchers.IO) {
                AiStudioInspector.saveVisionPreview(initBmp, memDir)
            }
            _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(latestVisionPath = initVisionPath)) }

            val plan = try {
                AiRetryPolicy.executeWithPacingAndRetry(
                    pacer = aiRequestPacer,
                    maxRetries = AiRetryPolicy.MAX_TRANSIENT_RETRIES,
                    onRetry = { ev ->
                        val sec = ((ev.delayMs + 999L) / 1000L).coerceAtLeast(1L)
                        _uiState.update { st ->
                            st.copy(
                                aiThinkingLabel = "Retrying plan ${ev.attempt}/${ev.maxRetries} in ${sec}s… · ${ev.reason.take(90)}",
                            )
                        }
                    },
                ) {
                    provider.planArtwork(cleanRequest, studioSnap.toPromptText(), initBmp)
                }
            } finally {
                if (!initBmp.isRecycled) initBmp.recycle()
            }

            val stages = plan.stages.mapIndexed { idx, st ->
                if (idx == 0) st.copy(status = ArtistStageStatus.IN_PROGRESS) else st
            }
            val initialAnimTasks = AnimationTaskManager.buildInitialAnimationTasks(stages, projNow)
            val seededTask = task.copy(
                // The planning request is a real model call - count it so the call budget and
                // the batch accounting reflect the actual provider traffic.
                totalModelCalls = task.totalModelCalls + 1,
                batchCallCount = task.batchCallCount + 1,
                mainObjective = plan.mainObjective,
                styleNotes = plan.styleNotes,
                paletteHexes = plan.paletteHexes,
                completionCriteria = plan.completionCriteria,
                stages = stages,
                activeStageIndex = 0,
                animationTasks = initialAnimTasks,
                activeFrameIndex = frameIdx,
                projectRevision = stateNow.revision.toLong(),
                lastOperation = stages.firstOrNull()?.title ?: "Beginning artwork",
                decisions = listOf(plan.summary),
            )
            val (reconciledSeed, _) = AnimationTaskManager.reconcile(seededTask, projNow, stateNow.revision.toLong())
            task = reconciledSeed
            val mergedDirectorPlan = AiAnimationPlanner.mergeWithModelPlan(
                existing = AiAnimationPlanner.createPlan(cleanRequest, projNow),
                modelPlan = plan,
            )
            AiRecoveryManager.savePlan(memDir, mergedDirectorPlan)
            val initCheckpoints = AiRecoveryManager.saveCheckpoint(
                memDir,
                DirectorCheckpoint(
                    kind = DirectorCheckpointKind.PLAN_CREATED,
                    label = "Plan created (${mergedDirectorPlan.components.size} components)",
                    projectId = projNow.id,
                    projectRevision = stateNow.revision.toLong(),
                    taskSnapshot = task,
                    planSnapshot = mergedDirectorPlan,
                    aiCreatedLayerIdsAtPoint = task.aiAuthoredLayerIds,
                    aiCreatedElementIdsAtPoint = task.aiAuthoredElementIds,
                ),
            )
            AiArtistRuntime.activeDirectorSession = AiAnimationDirector.DirectorSession(
                plan = mergedDirectorPlan,
                task = task,
                overallStatus = DirectorCompletionStatus.IN_PROGRESS,
                checkpoints = initCheckpoints,
            )
            persistArtistTask(task)
            _uiState.update {
                it.copy(
                    aiArtistState = it.aiArtistState.copy(
                        task = task,
                        logFeed = (it.aiArtistState.logFeed + "Plan: ${plan.stages.size} stages").takeLast(20),
                        directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, projNow),
                    ),
                )
            }

            val planCard = AiPlanCardData(
                objective = plan.mainObjective,
                summary = plan.summary,
                existingContextCheck = "Checked ${projNow.layers.size} existing layers, ${projNow.frameCount}F, ${stateNow.symbols.size} saved assets${if (stateNow.aiMemory.hasContent) " & ${stateNow.aiMemory.totalFactsCount} memories" else ""}.",
                styleNotes = plan.styleNotes,
                paletteHexes = plan.paletteHexes,
                steps = stages.mapIndexed { idx, st ->
                    AiPlanStepItem(
                        index = idx + 1,
                        title = st.title,
                        targetLayer = st.targetLayerName,
                        role = st.layerRole.name,
                        goal = st.goal,
                        alreadyExists = false,
                    )
                },
                isPreFlightForDraw = true,
                isExecuted = true,
            )
            val preFlightBlocks = buildList {
                if (autoCompacted) {
                    add(
                        AiToolCallBlockItem(
                            toolName = "AUTO_COMPACT",
                            displayTitle = "Auto-Compact Memory",
                            category = "Memory",
                            status = AiToolCallStatus.DONE,
                            summary = "Saved older turns into studio memory",
                        )
                    )
                }
                add(
                    AiToolCallBlockItem(
                        toolName = "PRE_FLIGHT_PLAN",
                        displayTitle = "Check Canvas & Draft Plan",
                        category = "Plan",
                        status = AiToolCallStatus.DONE,
                        summary = "${stages.size} stages planned across ${projNow.layers.size} existing layers",
                        detailLines = listOfNotNull(
                            "Objective: ${plan.mainObjective}",
                            plan.styleNotes.takeIf { it.isNotBlank() }?.let { "Style: $it" },
                            fallbackNotice?.let { "Routing: $it" },
                        ),
                    )
                )
            }
            val planMsg = AiChatMessage(
                id = liveChatMsgId ?: UUID.randomUUID().toString(),
                role = AiChatRole.ASSISTANT,
                text = plan.summary.ifBlank { "Checked your canvas first — starting ${stages.size}-stage drawing plan." },
                mode = AiChatMode.DRAW,
                toolBlocks = preFlightBlocks,
                planCard = planCard,
                visionPreviewPath = initVisionPath,
                modelLabel = provider.capabilities.modelLabel,
            )
            val memDirChat = File(getApplication<Application>().filesDir, "ai_chat_memory")
            val nextMsgs = if (liveChatMsgId != null) {
                stateNow.aiChatMessages.map { if (it.id == liveChatMsgId) planMsg else it }
            } else {
                stateNow.aiChatMessages + planMsg
            }
            val nextMem = AiStudioMemoryManager.recordTurnOutcome(
                memory = stateNow.aiMemory.copy(projectId = projNow.id),
                userPrompt = cleanRequest,
                assistantReply = planMsg.text,
                toolBlocks = preFlightBlocks,
                planCard = planCard,
                currentMessages = nextMsgs,
            )
            AiStudioMemoryManager.save(memDirChat, nextMem)
            _uiState.update {
                it.copy(
                    aiChatMessages = nextMsgs,
                    aiMemory = nextMem,
                )
            }
            persistAiChatMessages()

            runArtistExecutionLoop(memDir = memDir, provider = provider, attachFrameForRetry = attachFrame)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(ARTIST_TAG, "AI Artist planning failed", e)
            val isMaxTok = e.isMaxTokenStop()
            if (isMaxTok) compactAiMemoryNow(silentIfNothing = true)
            val cur = _uiState.value.aiArtistState.task ?: seedTask
            val errMsg = formatFriendlyAiError(e)
            val errTask = cur.copy(
                lastError = errMsg,
                lastOperation = "Stopped after error",
                isStopped = true,
            )
            persistArtistTask(errTask)
            val errChatMsg = AiChatMessage(
                id = liveChatMsgId ?: UUID.randomUUID().toString(),
                role = AiChatRole.ASSISTANT,
                text = errMsg,
                mode = AiChatMode.DRAW,
                isError = true,
                isMaxTokenError = isMaxTok,
                canRetry = true,
                retryPrompt = cleanRequest,
                retryAttachFrame = attachFrame,
            )
            _uiState.update { st ->
                val msgs = if (liveChatMsgId != null) {
                    st.aiChatMessages.map { if (it.id == liveChatMsgId) errChatMsg else it }
                } else {
                    st.aiChatMessages + errChatMsg
                }
                st.copy(
                    aiChatMessages = msgs,
                    aiIsThinking = false,
                    aiThinkingLabel = "",
                    aiArtistState = st.aiArtistState.copy(
                        isRunning = false,
                        task = errTask,
                    ),
                )
            }
            persistAiChatMessages()
        } finally {
            activeLiveAiMsgId = null
            aiChatJob = null
        }
    }
}

private fun EditorViewModel.resumeArtistLoopFromCurrentState() {
    AiArtistRuntime.activeJob?.cancel()
    val taskNow = _uiState.value.aiArtistState.task
    AiAgentForegroundService.onStopRequested = { stopAiArtist() }
    AiAgentForegroundService.startOrUpdate(
        context = getApplication(),
        title = "AI Artist · ${taskNow?.progressPercent ?: 0}%",
        detail = taskNow?.lastOperation ?: "Resuming artwork…",
        progress = taskNow?.progressPercent ?: 0,
    )
    _uiState.update {
        it.copy(
            aiIsThinking = true,
            aiThinkingLabel = "Resuming artwork…",
            aiArtistState = it.aiArtistState.copy(isRunning = true),
        )
    }
    AiArtistRuntime.activeJob = AiArtistRuntime.backgroundScope.launch {
        val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
        runArtistExecutionLoop(memDir = memDir, provider = AiArtistRuntime.provider, attachFrameForRetry = false)
    }
}

internal fun EditorViewModel.buildAiToolEditorContext(
    project: ProjectData,
    frameIndex: Int,
    liveSamplerBmp: Bitmap? = null,
): AiToolEditorContext {
    val st = _uiState.value
    val eyedropperSampler: (Float, Float) -> Long? = { nx, ny ->
        runCatching {
            val bmp = liveSamplerBmp ?: CanvasRenderer.renderProjectFrameToBitmap(
                project = project,
                frameIndex = frameIndex,
                width = 256,
                height = (256 / project.aspectRatio.coerceIn(0.5f, 2f)).toInt().coerceIn(128, 384),
                includeOnionSkin = false,
                includeGrid = false,
                applyCamera = true,
            )
            val px = (nx * (bmp.width - 1)).toInt().coerceIn(0, bmp.width - 1)
            val py = (ny * (bmp.height - 1)).toInt().coerceIn(0, bmp.height - 1)
            val c = bmp.getPixel(px, py).toLong() and 0xFFFFFFFFL
            if (liveSamplerBmp == null) bmp.recycle()
            c
        }.getOrNull()
    }
    val aiSess = AiArtistRuntime.aiToolSession
    return AiToolEditorContext(
        selectedElementIds = aiSess.selectedElementIds,
        clipboardElements = aiSess.clipboardElements,
        activeBrushStyle = aiSess.brushStyle,
        activeBrushColorArgb = aiSess.brushColorArgb,
        activeBrushSizeNorm = aiSess.brushSizeNorm,
        activeBrushOpacity = aiSess.brushOpacity,
        activeBrushTuning = aiSess.brushTuning,
        activeStabilizer = aiSess.brushStabilizer,
        activeSymmetry = aiSess.activeSymmetry,
        activeTool = aiSess.activeTool,
        activeGradientStyle = aiSess.gradientStyle,
        activeGradientEndColorArgb = aiSess.gradientEndColorArgb,
        activeFillMode = aiSess.fillMode,
        rasterCutoutDir = repository.fillsDir,
        eyedropperColorSampler = eyedropperSampler,
        availableSymbols = st.symbols,
    )
}

internal fun EditorViewModel.applyAiInteractiveState(
    selectedElementIds: Set<String>?,
    selectedLassoPolygon: List<NormalizedPoint>?,
    newClipboard: List<StrokeElement>?,
    brushUpdate: AiBrushStateUpdate?,
    colorUpdate: AiColorStateUpdate?,
    playbackCommand: AiPlaybackCommand?,
) {
    // STRICT USER-SIDE ISOLATION: Keep all AI tool/brush/selection/clipboard/symmetry changes
    // inside AiArtistRuntime.aiToolSession so the user's Brush & Symmetry sheet, active tool,
    // selected frame, and selections are NEVER hijacked while the AI works alongside them.
    var sess = AiArtistRuntime.aiToolSession
    if (selectedElementIds != null) {
        sess = sess.copy(selectedElementIds = selectedElementIds)
    }
    if (newClipboard != null) {
        sess = sess.copy(clipboardElements = newClipboard)
    }
    brushUpdate?.let { bu ->
        sess = sess.copy(
            activeTool = bu.activeTool ?: sess.activeTool,
            brushStyle = bu.brushStyle ?: sess.brushStyle,
            brushSizeNorm = bu.brushSizeNorm ?: sess.brushSizeNorm,
            brushOpacity = bu.brushOpacity ?: sess.brushOpacity,
            brushColorArgb = bu.brushColorArgb ?: sess.brushColorArgb,
            brushStabilizer = bu.brushStabilizer ?: sess.brushStabilizer,
            fillMode = bu.fillMode ?: sess.fillMode,
            brushTuning = bu.brushTuning ?: sess.brushTuning,
            gradientStyle = bu.gradientStyle ?: sess.gradientStyle,
            gradientEndColorArgb = bu.gradientEndColorArgb ?: sess.gradientEndColorArgb,
            activeSymmetry = bu.symmetryMode ?: sess.activeSymmetry,
        )
    }
    colorUpdate?.let { cu ->
        sess = sess.copy(
            brushColorArgb = cu.brushColorArgb ?: sess.brushColorArgb,
            gradientEndColorArgb = cu.gradientEndColorArgb ?: sess.gradientEndColorArgb,
            gradientStyle = cu.gradientStyle ?: sess.gradientStyle,
        )
    }
    playbackCommand?.let { cmd ->
        if (cmd.action == "JUMP_FRAME" && cmd.frameIndex != null) {
            sess = sess.copy(activeFrameIndex = cmd.frameIndex)
        }
    }
    AiArtistRuntime.aiToolSession = sess
}

private fun EditorViewModel.drainPendingAiSteeringNotes(): List<String> =
    synchronized(pendingAiSteeringNotes) {
        if (pendingAiSteeringNotes.isEmpty()) emptyList()
        else pendingAiSteeringNotes.toList().also { pendingAiSteeringNotes.clear() }
    }

private fun EditorViewModel.resolveGuidedFrameAndLayer(
    task: ArtistTaskState,
    projBefore: ProjectData,
    stBefore: EditorUiState,
): Pair<Int, EditorUiState> {
    val maxFrameIdx = (projBefore.frameCount - 1).coerceAtLeast(0)
    val aiFrameIdx = AiArtistRuntime.aiToolSession.activeFrameIndex.coerceIn(0, maxFrameIdx)
    val pendingAnimTask = AnimationTaskManager.nextActionableTask(task)
    val dirComp = AiArtistRuntime.activeDirectorSession?.plan?.components?.firstOrNull {
        pendingAnimTask == null || it.id == pendingAnimTask.id
    }
    // Prefer authoritative incomplete frame (NOT merely empty frame!) so IN_PROGRESS frames are continued.
    val nextIncomplete = (dirComp?.nextIncompleteFrame ?: pendingAnimTask?.nextIncompleteFrame)?.coerceIn(0, maxFrameIdx)
    val frameIdx = if (
        nextIncomplete != null &&
        ((dirComp?.totalFrames ?: pendingAnimTask?.totalPlannedFrames ?: 1) > 1) &&
        aiFrameIdx != nextIncomplete &&
        (aiFrameIdx in (dirComp?.drawnCompleteFrames ?: pendingAnimTask?.completedFrames.orEmpty()))
    ) {
        nextIncomplete
    } else {
        aiFrameIdx
    }
    val guidedLayerIdx = pendingAnimTask?.layerId?.takeIf { it.isNotBlank() }?.let { lid ->
        projBefore.layers.indexOfFirst { it.id == lid }.takeIf { it >= 0 }
    } ?: AiArtistRuntime.aiToolSession.activeLayerIndex.coerceIn(0, (projBefore.layers.size - 1).coerceAtLeast(0))
    // Keep AI cursor isolated — NEVER mutate _uiState.currentFrameIndex or _uiState.activeLayerIndex!
    AiArtistRuntime.aiToolSession = AiArtistRuntime.aiToolSession.copy(
        activeFrameIndex = frameIdx,
        activeLayerIndex = guidedLayerIdx,
    )
    val stEffective = stBefore.copy(currentFrameIndex = frameIdx, activeLayerIndex = guidedLayerIdx)
    return frameIdx to stEffective
}

private suspend fun EditorViewModel.executeExpandedArtistCalls(
    expandedCalls: List<ArtistNativeToolCall>,
    latestProj: ProjectData,
    initialTask: ArtistTaskState,
    frameIdx: Int,
    initialActiveLayer: Int,
    stage: ArtistStage,
    confirmApproved: Boolean,
    execCtx: AiToolEditorContext,
    expectedRevisionBeforeCall: Long = _uiState.value.revision.toLong(),
    completedFramesHint: Set<Int> = emptySet(),
): NativeArtistExecOutcome {
    val progressiveCfg = AiArtistRuntime.progressiveConfig
    var workingProj = latestProj
    var workingTask = initialTask
    var workingActiveLayer = initialActiveLayer
    var totalElementsAdded = 0
    var totalSkipped = 0
    val aggApplied = mutableListOf<String>()
    val aggErrors = mutableListOf<String>()
    val aggNewSymbols = mutableListOf<SymbolItem>()
    val aggNewPalettes = mutableListOf<Pair<String, List<Long>>>()
    val aggMediaRequests = mutableListOf<AiMediaRequest>()
    val aggOpResults = mutableListOf<DrawingOpResult>()
    val aggCreatedLayers = mutableSetOf<String>()
    val aggCreatedEls = mutableSetOf<String>()
    val aggAffectedLayers = mutableSetOf<String>()
    val aggAffectedFrames = mutableSetOf<Int>()
    var aggPendingConfirm: ArtistPendingConfirmation? = null
    var aggNewPalette: Pair<String, List<Long>>? = null
    var aggNextInspect: ArtistInspectionRequest? = null
    var aggReviewVideo: AiVideoReviewRequest? = null
    var aggJumpFrame: Int? = null
    var aggUndo = false
    var aggExport: String? = null
    var aggSelectedIds: Set<String>? = null
    var aggSelectedLasso: List<NormalizedPoint>? = null
    var aggCopiedElements: List<StrokeElement>? = null
    var aggBrushUpdate: AiBrushStateUpdate? = null
    var aggColorUpdate: AiColorStateUpdate? = null
    var aggPlaybackCmd: AiPlaybackCommand? = null

    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    var liveRev = _uiState.value.revision.toLong()
    // Keep expectedRev pinned to expectedRevisionBeforeCall for the first call so any manual user
    // edit that occurred while the provider was thinking triggers STALE_REVISION instead of overwriting!
    var expectedRevForNextCall = expectedRevisionBeforeCall
    var directorSession = AiArtistRuntime.activeDirectorSession?.copy(task = workingTask) ?: run {
        val (initSession, _) = AiAnimationDirector.initializeSession(
            userRequest = workingTask.originalRequest.ifBlank { stage.goal },
            project = workingProj,
            projectRevision = liveRev,
            memoryDir = memDir,
        )
        initSession.copy(task = workingTask)
    }

    for ((callIdx, singleCall) in expandedCalls.withIndex()) {
        var curTaskCheck = _uiState.value.aiArtistState.task ?: break
        while (curTaskCheck.isPaused && !curTaskCheck.isStopped) {
            delay(180L)
            curTaskCheck = _uiState.value.aiArtistState.task ?: break
        }
        if (curTaskCheck.isStopped) break

        // SINGLE AUTHORITATIVE PRODUCTION PATH: execute through AiAnimationDirector.executeDirectedStep
        val callTargetFrame = if (singleCall.frameIndex >= 0) singleCall.frameIndex else frameIdx
        val markCallFrameComplete = callTargetFrame in completedFramesHint
        val stepSessionInput = directorSession.copy(
            task = workingTask.copy(activeFrameIndex = frameIdx),
        )
        val directedResult = withContext(Dispatchers.Default) {
            AiAnimationDirector.executeDirectedStep(
                session = stepSessionInput,
                project = workingProj,
                liveRevision = liveRev,
                toolCalls = listOf(singleCall),
                operationId = singleCall.operationId,
                expectedRevision = expectedRevForNextCall,
                memoryDir = memDir,
                renderPreviewBitmaps = false,
                skipAutoVisualPreview = true,
                userConfirmedDestructive = confirmApproved,
                availableSymbols = _uiState.value.symbols,
                editorContext = execCtx.copy(
                    selectedElementIds = aggSelectedIds ?: execCtx.selectedElementIds,
                    clipboardElements = aggCopiedElements ?: execCtx.clipboardElements,
                ),
                markFrameDrawingComplete = markCallFrameComplete,
            )
        }
        AiArtistRuntime.directorStepsExecuted++
        directorSession = directedResult.session
        AiArtistRuntime.activeDirectorSession = directorSession
        val stepExec = directedResult.execOutcome
        val prevProj = workingProj
        workingProj = directedResult.project
        workingTask = directedResult.session.task
        workingActiveLayer = stepExec.activeLayerIndex
        liveRev = if (directedResult.project != prevProj) {
            maxOf(liveRev + 1L, directedResult.session.task.projectRevision)
        } else {
            maxOf(liveRev, directedResult.session.task.projectRevision)
        }
        // Only advance expectedRevForNextCall after the Director allowed this AI call cleanly
        if (directedResult.directive.canProceed || directedResult.directive.status != DirectorCompletionStatus.BLOCKED) {
            expectedRevForNextCall = liveRev
        }
        totalElementsAdded += stepExec.elementsAddedCount
        totalSkipped += stepExec.skippedDuplicates
        aggApplied.addAll(stepExec.appliedOps)
        aggErrors.addAll(stepExec.errors)
        if (!directedResult.directive.canProceed && directedResult.directive.status == DirectorCompletionStatus.BLOCKED) {
            // Stop executing remaining calls immediately when Director blocks (missing/locked layer or stale revision!)
            break
        }
        aggNewSymbols.addAll(stepExec.newSymbols)
        aggNewPalettes.addAll(stepExec.newPalettes)
        aggMediaRequests.addAll(stepExec.mediaRequestsToGenerate)
        aggOpResults.addAll(stepExec.opResults)
        aggCreatedLayers.addAll(stepExec.createdLayerIds)
        aggCreatedEls.addAll(stepExec.createdElementIds)
        aggAffectedLayers.addAll(stepExec.affectedLayerIds)
        aggAffectedFrames.addAll(stepExec.affectedFrameIndices)
        if (stepExec.newPalette != null) aggNewPalette = stepExec.newPalette
        if (stepExec.nextInspection != null) aggNextInspect = stepExec.nextInspection
        if (stepExec.requestedReviewVideo != null) aggReviewVideo = stepExec.requestedReviewVideo
        if (stepExec.requestedJumpToFrame != null) aggJumpFrame = stepExec.requestedJumpToFrame
        if (stepExec.requestedUndo) aggUndo = true
        if (stepExec.requestedExportFormat != null) aggExport = stepExec.requestedExportFormat
        if (stepExec.selectedElementIds != null) aggSelectedIds = stepExec.selectedElementIds
        if (stepExec.selectedLassoPolygon != null) aggSelectedLasso = stepExec.selectedLassoPolygon
        if (stepExec.copiedElements != null) aggCopiedElements = stepExec.copiedElements
        if (stepExec.brushUpdate != null) aggBrushUpdate = stepExec.brushUpdate
        if (stepExec.colorUpdate != null) aggColorUpdate = stepExec.colorUpdate
        if (stepExec.playbackCommand != null) aggPlaybackCmd = stepExec.playbackCommand
        if (stepExec.pendingConfirmation != null) {
            aggPendingConfirm = stepExec.pendingConfirmation
            break
        }

        if (expandedCalls.size > 1 && !stepExec.requestedUndo && stepExec.elementsAddedCount > 0) {
            val activeLayerName = workingProj.layers.getOrNull(workingActiveLayer)?.name ?: stage.targetLayerName
            commitMutation(recordUndo = (callIdx == 0), historyLabel = "AI: ${stage.title}") { workingProj }
            _uiState.update {
                it.copy(
                    aiThinkingLabel = "Drawing on \"$activeLayerName\" (${callIdx + 1}/${expandedCalls.size})…",
                    aiArtistState = it.aiArtistState.copy(
                        task = workingTask.copy(
                            lastOperation = "Drawing on \"$activeLayerName\" (${callIdx + 1}/${expandedCalls.size})…",
                        ),
                    ),
                )
            }
            AiArtistRuntime.aiToolSession = AiArtistRuntime.aiToolSession.copy(
                activeLayerIndex = workingActiveLayer.coerceIn(0, (workingProj.layers.size - 1).coerceAtLeast(0)),
            )
            if (progressiveCfg.pacingDelayMs > 0L) delay(progressiveCfg.pacingDelayMs)
        }
    }

    return NativeArtistExecOutcome(
        updatedProject = workingProj,
        updatedTask = workingTask,
        activeLayerIndex = workingActiveLayer,
        appliedOps = aggApplied,
        skippedDuplicates = totalSkipped,
        nextInspection = aggNextInspect,
        pendingConfirmation = aggPendingConfirm,
        newPalette = aggNewPalette,
        newSymbols = aggNewSymbols,
        requestedJumpToFrame = aggJumpFrame,
        requestedUndo = aggUndo,
        requestedExportFormat = aggExport,
        elementsAddedCount = totalElementsAdded,
        errors = aggErrors,
        opResults = aggOpResults,
        createdLayerIds = aggCreatedLayers,
        createdElementIds = aggCreatedEls,
        affectedLayerIds = aggAffectedLayers,
        affectedFrameIndices = aggAffectedFrames,
        newPalettes = aggNewPalettes,
        mediaRequestsToGenerate = aggMediaRequests,
        requestedReviewVideo = aggReviewVideo,
        selectedElementIds = aggSelectedIds,
        selectedLassoPolygon = aggSelectedLasso,
        copiedElements = aggCopiedElements,
        brushUpdate = aggBrushUpdate,
        colorUpdate = aggColorUpdate,
        playbackCommand = aggPlaybackCmd,
    )
}

private fun EditorViewModel.applyPostArtistExecState(
    exec: NativeArtistExecOutcome,
    latestProj: ProjectData,
    stage: ArtistStage,
    expandedCallsCount: Int,
): Boolean {
    val mutated = !exec.requestedUndo && exec.updatedProject != latestProj
    if (mutated) {
        if (AiArtistRuntime.transactions.size >= 16) AiArtistRuntime.transactions.removeFirst()
        AiArtistRuntime.transactions.addLast(
            DrawingTransaction(
                name = stage.title,
                beforeSnapshot = latestProj,
                affectedLayerIds = exec.affectedLayerIds,
                createdLayerIds = exec.createdLayerIds,
                createdElementIds = exec.createdElementIds,
                affectedFrameIndices = exec.affectedFrameIndices,
                opResults = exec.opResults,
            )
        )
        commitMutation(
            recordUndo = (expandedCallsCount <= 1 || exec.elementsAddedCount == 0),
            historyLabel = "AI: ${stage.title}",
        ) { exec.updatedProject }
        AiArtistRuntime.aiToolSession = AiArtistRuntime.aiToolSession.copy(
            activeLayerIndex = exec.activeLayerIndex.coerceIn(0, (exec.updatedProject.layers.size - 1).coerceAtLeast(0)),
        )
    }

    if (exec.requestedUndo) undoLastAiArtistStep()
    exec.requestedJumpToFrame?.let { jf ->
        AiArtistRuntime.aiToolSession = AiArtistRuntime.aiToolSession.copy(
            activeFrameIndex = jf.coerceIn(0, (exec.updatedProject.frameCount - 1).coerceAtLeast(0)),
        )
    }
    applyAiInteractiveState(
        selectedElementIds = exec.selectedElementIds,
        selectedLassoPolygon = exec.selectedLassoPolygon,
        newClipboard = exec.copiedElements,
        brushUpdate = exec.brushUpdate,
        colorUpdate = exec.colorUpdate,
        playbackCommand = exec.playbackCommand,
    )
    if (exec.newSymbols.isNotEmpty()) {
        val updatedSymbols = exec.newSymbols + _uiState.value.symbols
        repository.saveSymbols(updatedSymbols)
        _uiState.update { it.copy(symbols = updatedSymbols) }
    }
    exec.newPalette?.let { (palName, colors) ->
        savePaletteSet(palName, colors)
        applyPaletteSet(colors)
    }
    exec.newPalettes.forEach { (palName, colors) ->
        savePaletteSet(palName, colors)
        applyPaletteSet(colors)
    }
    return mutated
}

private fun buildArtistStepToolBlocks(
    stepResp: ArtistStepResponse,
    exec: NativeArtistExecOutcome,
    extraToolBlocks: List<AiToolCallBlockItem>,
    inspLabel: String,
): List<AiToolCallBlockItem> = buildList {
    stepResp.toolCalls.forEachIndexed { idx, call ->
        val opText = exec.appliedOps.getOrNull(idx).orEmpty()
        val errText = exec.errors.firstOrNull().takeIf { opText.isBlank() && idx == 0 }
        val isSkipped = exec.pendingConfirmation != null && idx == stepResp.toolCalls.lastIndex
        add(
            AiToolCallBlockItem(
                toolName = call.tool.name,
                displayTitle = call.tool.name.lowercase().split("_").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
                category = when {
                    call.tool.name.contains("LAYER") || call.tool.name.contains("BACKGROUND") || call.tool.name.contains("BACKDROP") -> "Layer"
                    call.tool.name.contains("DRAW") || call.tool.name.contains("CEL") || call.tool.name.contains("FILL") || call.tool.name.contains("TEXT") -> "Draw"
                    call.tool.name.contains("FX") || call.tool.name.contains("PARTICLE") || call.tool.name.contains("BURST") || call.tool.name.contains("TRANSITION") -> "FX"
                    call.tool.name.contains("INSPECT") || call.tool.name.contains("REVIEW") -> "Vision"
                    call.tool.name.contains("ASSET") || call.tool.name.contains("SYMBOL") || call.tool.name.contains("PROP") -> "Asset"
                    call.tool.name.contains("SCENE") || call.tool.name.contains("FRAME") || call.tool.name.contains("TWEEN") || call.tool.name.contains("KEYFRAME") || call.tool.name.contains("RIG") || call.tool.name.contains("PRODUCTION") -> "Motion"
                    call.tool.name.contains("EXPORT") -> "Export"
                    else -> "Edit"
                },
                status = when {
                    isSkipped -> AiToolCallStatus.SKIPPED
                    errText != null -> AiToolCallStatus.ERROR
                    else -> AiToolCallStatus.DONE
                },
                summary = opText.ifBlank { errText ?: call.layerName.ifBlank { "Applied" } },
                detailLines = listOfNotNull(
                    call.layerName.takeIf { it.isNotBlank() }?.let { "Layer: $it" },
                    call.elements.takeIf { it.isNotEmpty() }?.let { "Elements: ${it.size}" },
                    call.colorHex.takeIf { it.isNotBlank() }?.let { "Color: $it" },
                    call.reason.takeIf { it.isNotBlank() }?.let { "Reason: $it" },
                ),
            )
        )
    }
    addAll(extraToolBlocks)
    if (isEmpty()) {
        add(
            AiToolCallBlockItem(
                toolName = "INSPECT_CANVAS",
                displayTitle = "Inspect Canvas ($inspLabel)",
                category = "Vision",
                status = AiToolCallStatus.DONE,
                summary = stepResp.observation.take(90).ifBlank { "Verified visual state" },
            )
        )
    }
}

private data class ArtistStepFinalOutcome(
    val nextTask: ArtistTaskState,
    val finished: Boolean,
    val pauseForManualReview: Boolean,
    val extraFallbackObservation: String,
    val gateReason: String,
)

private suspend fun EditorViewModel.evaluateAndRecordArtistStepOutcome(
    exec: NativeArtistExecOutcome,
    stepResp: ArtistStepResponse,
    provider: AiArtistProvider,
    projectForInspect: ProjectData,
    frameIdx: Int,
    mutated: Boolean,
    changeRatio: Float,
    hasGeneratedMedia: Boolean,
    hasGeneratedSequence: Boolean,
    generatedImagePath: String?,
    generatedFramePaths: List<String>,
    generatedIsCutout: Boolean,
    generatedTitle: String,
    generatedFps: Int,
    forceQualityUpgrade: Boolean,
    hasPendingReviewBmp: Boolean,
    sparseWarnings: List<String>,
    extraToolBlocks: List<AiToolCallBlockItem>,
    inspLabel: String,
    afterVisionPath: String,
    attachFrameForRetry: Boolean,
    directorBlockedConflict: Boolean = false,
    directorBlockReason: String = "",
    completedFramesHint: Set<Int> = emptySet(),
): ArtistStepFinalOutcome {
    var nextTask = exec.updatedTask
    val updatedStages = nextTask.stages.toMutableList()
    val curIdx = nextTask.activeStageIndex.coerceIn(0, (updatedStages.size - 1).coerceAtLeast(0))
    val curStage = updatedStages[curIdx]
    val nextAttempts = curStage.attempts + 1

    val currentDocRevision = _uiState.value.revision.toLong()
    val qcReport = AnimationQcEngine.evaluateProject(projectForInspect, frameIdx)
    val qcMessages = qcReport.findings.take(4).map { "[QC ${it.category.label}] ${it.message}" }

    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    // P0: Validate explicit per-frame completion evidence ONLY for frames explicitly reported complete
    // (never bulk-mark comp.allPlannedFrames complete just because stageComplete=true or populated!)
    AiArtistRuntime.activeDirectorSession?.let { ds ->
        var syncedDs = ds.copy(task = nextTask)
        if (!directorBlockedConflict && completedFramesHint.isNotEmpty() && !forceQualityUpgrade && exec.errors.isEmpty()) {
            val comp = syncedDs.plan.components.firstOrNull { it.id == curStage.id }
            if (comp != null) {
                val allowedFrames = completedFramesHint.filter { it in comp.allPlannedFrames }.toSet()
                if (allowedFrames.isNotEmpty()) {
                    syncedDs = AiAnimationDirector.markComponentFramesComplete(
                        session = syncedDs,
                        componentId = curStage.id,
                        frameIndices = allowedFrames,
                        project = projectForInspect,
                        technicallyVerified = true,
                    )
                    nextTask = syncedDs.task
                }
            }
        }
        AiArtistRuntime.activeDirectorSession = syncedDs
    }

    val stageFramesComplete = !directorBlockedConflict &&
        AnimationTaskManager.canCompleteStage(nextTask, curStage.id, projectForInspect, requireVerified = true)
    val incompleteComp = nextTask.animationTasks.firstOrNull { it.id == curStage.id }
    // The director plan and the stage list use different id spaces, so an exact id match
    // frequently fails and the review silently collapses to a single frame. Resolve the
    // component by layer binding / layer name as well, so the review always covers the
    // component's real frame range.
    val activeLayerIdForReview = nextTask.activeLayerId.orEmpty()
    val activeLayerNameForReview = projectForInspect.layers
        .firstOrNull { it.id == activeLayerIdForReview }?.name.orEmpty()
    val directorComp = AiAnimationDirector.resolveComponentForStage(
        session = AiArtistRuntime.activeDirectorSession,
        stageId = curStage.id,
        layerId = activeLayerIdForReview,
        layerName = activeLayerNameForReview,
    )
    // ------------------------------------------------------------------
    // Deterministic artwork gate (Part 7).
    //
    // Every frame that is about to be accepted is checked against the real
    // document: background drift, missing character parts, floating limbs,
    // unfilled regions, leftover construction guides, duplicate objects and
    // empty frames. A frame is NOT accepted just because the drawing tool ran.
    // ------------------------------------------------------------------
    val plannedFrames = (directorComp?.allPlannedFrames?.sorted()
        ?: (incompleteComp?.let { (it.frameStart..it.frameEnd).toList() } ?: listOf(frameIdx)))
    val claimedComplete = (directorComp?.drawnCompleteFrames
        ?: incompleteComp?.completedFrames
        ?: emptySet()).toSet()
    // Only frames that are already drawn (or that the model claims are finished) are
    // critiqued. A frame that has simply not been drawn yet must not block the stage.
    val framesToCritique = plannedFrames.filter { f ->
        f in claimedComplete || projectForInspect.layers.any { layer ->
            layer.isVisible && layer.frames.getOrNull(f)?.elements?.any {
                !it.isHidden && !it.isEraser && it.points.isNotEmpty()
            } == true
        }
    }
    val deterministicCritiques = framesToCritique
        .map { f ->
            AiArtistDefectDetector.critiqueFrame(
                project = projectForInspect,
                frameIndex = f,
                scene = nextTask.sceneModel,
                characters = projectForInspect.characters,
            )
        }
    val animConsistencyIssues = AiArtistStageIntegrityGuard.analyzeCrossFrameAnimationConsistency(
        project = projectForInspect,
    )
    val deterministicIssues = deterministicCritiques.flatMap { it.issues } + animConsistencyIssues
    val deterministicBlocking = deterministicIssues.filter { it.severity.isBlocking }

    // Normal multi-step authoring (adding real artwork or applying real non-destructive project
    // mutations such as SET_BACKGROUND, CREATE_LAYER, SET_LAYER_PROPS, transforms, or tweens with
    // zero errors and passing QC before claiming stageComplete=true) is forward progress, NOT a
    // failed retry. Counting productive steps against maxAttempts=3 caused stages to halt at step 3-5!
    val hasProductiveMutation = hasProductiveNonDestructiveMutation(
        mutated = mutated,
        toolCalls = stepResp.toolCalls,
    )
    val effectiveStageCompleteRequested =
        !directorBlockedConflict && stepResp.stageComplete && !forceQualityUpgrade && !hasPendingReviewBmp
    val productiveInProgress = isProductiveInProgressStageStep(
        directorBlockedConflict = directorBlockedConflict,
        stageCompleteRequested = stepResp.stageComplete && !hasPendingReviewBmp,
        forceQualityUpgrade = forceQualityUpgrade,
        elementsAddedCount = exec.elementsAddedCount,
        hasGeneratedMedia = hasGeneratedMedia,
        execErrorCount = exec.errors.size,
        qcPassedGate = qcReport.passedGate,
        deterministicBlockingCount = deterministicBlocking.size,
        hasProductiveProjectMutation = hasProductiveMutation,
        hasPendingReview = hasPendingReviewBmp,
    )
    val effectiveNextAttempts = if (productiveInProgress) curStage.attempts else nextAttempts

    val gate = AiQcGatePolicy.evaluateStageGate(
        stage = curStage,
        nextAttempts = effectiveNextAttempts,
        stageCompleteRequested = effectiveStageCompleteRequested,
        mutated = mutated || hasGeneratedMedia,
        qcReport = qcReport,
        qcDocumentRevision = currentDocRevision,
        currentDocumentRevision = currentDocRevision,
    )

    val canAdvanceCandidate = gate.canAdvance && stageFramesComplete && !directorBlockedConflict

    var nextStageIdx = curIdx
    var finished = false
    var pauseForManualReview = false
    var extraObs = ""
    var actualReviewSource = "UNREVIEWED"
    var reviewApproved = false
    var reviewDefectSummary = emptyList<String>()
    // Tracks whether a real vision-review model call was issued for this step.
    var visionReviewCallMade = false

    // P1: Run ACTUAL post-drawing vision inspection when a stage/task is ready for review!
    // Never derive "VISION_MODEL" from provider.capabilities.supportsVision alone.
    if (canAdvanceCandidate) {
        val framesForReview = directorComp?.allPlannedFrames?.sorted()
            ?: (incompleteComp?.let { (it.frameStart..it.frameEnd).toList() } ?: listOf(frameIdx))
        val targetLayerIdForReview = directorComp?.let { dc ->
            AiArtistRuntime.activeDirectorSession?.plan?.layerSpecs?.firstOrNull { it.specId == dc.layerSpecId }?.boundLayerId
        }.orEmpty().ifBlank { incompleteComp?.layerId.orEmpty() }
        val visionInspection = if (provider.capabilities.supportsVision) {
            val postBmp = withContext(Dispatchers.Default) {
                AiVisualContextEngine.renderPostDrawingReviewBitmap(
                    project = projectForInspect,
                    frameIndices = framesForReview,
                    targetLayerId = targetLayerIdForReview,
                )
            }
            val reviewPropRatio = AiArtistQualityPolicy.inferCharacterProportionRatio(projectForInspect, curStage.title, nextTask.mainObjective)
            val rulerPostBmp = if (framesForReview.size == 1) {
                AiStudioInspector.drawVisionCoordinateRuler(
                    source = postBmp,
                    showProportionGuide = reviewPropRatio != null,
                    headUnits = reviewPropRatio ?: 5.5f,
                )
            } else null
            val reviewBmp = rulerPostBmp ?: postBmp
            try {
                val geomSummary = "stage=\"${curStage.title}\" frames=${framesForReview.joinToString(",") { "F${it + 1}" }} rev=$currentDocRevision qc=${qcReport.score}"
                visionReviewCallMade = true
                val rec = runCatching {
                    provider.reviewRenderedArtwork(
                        objective = nextTask.mainObjective,
                        frameIndices = framesForReview,
                        componentIds = listOf(curStage.id),
                        renderedBitmap = reviewBmp,
                        projectRevision = currentDocRevision,
                        geometrySummary = geomSummary,
                    )
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                if (rec != null && rec.isConfirmedVisionReviewForRevision(currentDocRevision)) {
                    AiArtistRuntime.postDrawingVisionReviewsCount++
                    rec
                } else {
                    // Vision model unavailable / failed / stale -> report DETERMINISTIC_GEOMETRY honestly!
                    com.example.ai.artist.director.VisionInspectionRecord(
                        visualCapabilitySupported = true,
                        imageDelivered = false,
                        actualInspectionPerformed = false,
                        source = "DETERMINISTIC_GEOMETRY",
                        projectRevision = currentDocRevision,
                        frameIndices = framesForReview,
                        affectedComponentIds = listOf(curStage.id),
                        passed = qcReport.passedGate,
                        summary = "Post-drawing vision review unavailable or returned no structured critique; fell back to deterministic geometry.",
                    )
                }
            } finally {
                if (rulerPostBmp != null && rulerPostBmp !== postBmp) {
                    rulerPostBmp.recycle()
                }
                postBmp.recycle()
            }
        } else {
            com.example.ai.artist.director.VisionInspectionRecord(
                visualCapabilitySupported = false,
                imageDelivered = false,
                actualInspectionPerformed = false,
                source = "DETERMINISTIC_GEOMETRY",
                projectRevision = currentDocRevision,
                frameIndices = framesForReview,
                affectedComponentIds = listOf(curStage.id),
                passed = qcReport.passedGate,
                summary = "Configured provider does not support vision; deterministic geometry inspection only.",
            )
        }

        // The vision review is a real model call as well - count it so the call budget and the
        // batch progress reflect the actual provider traffic.
        if (visionReviewCallMade) {
            nextTask = nextTask.copy(
                totalModelCalls = nextTask.totalModelCalls + 1,
                batchCallCount = nextTask.batchCallCount + 1,
            )
        }

        AiArtistRuntime.activeDirectorSession?.let { ds ->
            val (reviewed, eval) = AiAnimationDirector.runVisualReviewAndAdvance(
                session = ds.copy(task = nextTask),
                project = projectForInspect,
                liveRevision = currentDocRevision,
                memoryDir = memDir,
                visualReviewSource = visionInspection.source,
                expectedDocumentRevision = currentDocRevision,
                visionInspection = visionInspection,
            )
            AiArtistRuntime.activeDirectorSession = reviewed
            actualReviewSource = eval.visualReviewSource
            AiArtistRuntime.lastVisualReviewSource = actualReviewSource
            reviewApproved = eval.overallPassed
            reviewDefectSummary = eval.defectSummary
            if (!eval.overallPassed) {
                nextTask = reviewed.task.copy(
                    identifiedIssues = (nextTask.identifiedIssues + eval.defectSummary).distinct().takeLast(8),
                )
            }
        } ?: run {
            actualReviewSource = visionInspection.source
            AiArtistRuntime.lastVisualReviewSource = actualReviewSource
            reviewApproved = qcReport.passedGate && visionInspection.passed
        }
    }

    // The deterministic gate is a hard floor: even a passing vision review cannot
    // accept a frame whose background drifted or whose limbs are floating.
    if (deterministicBlocking.isNotEmpty()) {
        reviewApproved = false
        reviewDefectSummary = (reviewDefectSummary + deterministicBlocking.map { issue ->
            val box = issue.formattedBounds().let { if (it.isNotEmpty()) " $it" else "" }
            "[${issue.severity.label}] ${issue.component}$box: ${issue.problem} -> ${issue.suggestedCorrection}"
        }).distinct()
        extraObs = "Deterministic artwork gate rejected the stage:\n" +
            deterministicBlocking.joinToString("\n") { issue ->
                val box = issue.formattedBounds().let { if (it.isNotEmpty()) " $it" else "" }
                val layerHint = if (issue.layerId.isNotBlank()) " layerId=${issue.layerId}" else ""
                "- ${issue.component} (F${issue.frameIndex + 1}$layerHint$box): ${issue.problem} Fix: ${issue.suggestedCorrection}"
            } +
            "\nFix ONLY the affected components at those exact normalized coordinates; do not redraw unrelated artwork."
    }

    val canAdvanceStage = canAdvanceCandidate && reviewApproved
    var autoHiddenGuidesCount = 0
    if (directorBlockedConflict) {
        val reason = directorBlockReason.ifBlank { "Director blocked — missing/locked target layer or user edit conflict." }
        updatedStages[curIdx] = curStage.copy(
            status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
            attempts = curStage.attempts,
            verified = false,
            notes = AiArtistStageIntegrityGuard.trimCleanly(reason, 120),
            lastQcScore = qcReport.score,
        )
        pauseForManualReview = true
        extraObs = reason
    } else if (canAdvanceStage) {
        val (cleanedProject, hiddenGuides) = AiArtistStageIntegrityGuard.autoHideLeftoverGuides(
            project = _uiState.value.project ?: projectForInspect,
            aiAuthoredLayerIds = nextTask.aiAuthoredLayerIds,
            aiAuthoredElementIds = nextTask.aiAuthoredElementIds,
        )
        if (hiddenGuides > 0) {
            autoHiddenGuidesCount = hiddenGuides
            _uiState.update { it.copy(project = cleanedProject) }
        }
        val cleanStageNote = when {
            stepResp.correctionsNote.isNotBlank() && !AiArtistStageIntegrityGuard.isFuturePromiseNote(stepResp.correctionsNote) ->
                AiArtistStageIntegrityGuard.trimCleanly(stepResp.correctionsNote, 120)
            else ->
                AiArtistStageIntegrityGuard.trimCleanly("QC ${qcReport.score}/100 [$actualReviewSource] · ${stepResp.observation}", 120)
        }
        updatedStages[curIdx] = curStage.copy(
            status = ArtistStageStatus.COMPLETED,
            attempts = nextAttempts,
            verified = qcReport.passedGate && (changeRatio > 0.002f || curStage.verified || exec.elementsAddedCount > 0 || stageFramesComplete),
            notes = cleanStageNote,
            lastQcScore = qcReport.score,
        )
        if (curIdx < updatedStages.lastIndex) {
            nextStageIdx = curIdx + 1
            updatedStages[nextStageIdx] = updatedStages[nextStageIdx].copy(status = ArtistStageStatus.IN_PROGRESS)
        } else if (AiQcGatePolicy.canFinalizeTask(updatedStages, qcReport, currentDocRevision, currentDocRevision)) {
            finished = true
        }
    } else if (canAdvanceCandidate && !reviewApproved) {
        val defectNote = reviewDefectSummary.firstOrNull().orEmpty().ifBlank { "Post-drawing review found defects requiring revision." }
        // A rejected review is a failed retry and consumes the stage's attempt budget. Once the
        // budget is spent the stage must stop and ask for a human instead of redrawing forever.
        if (nextAttempts >= curStage.maxAttempts) {
            updatedStages[curIdx] = curStage.copy(
                status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                attempts = nextAttempts,
                verified = false,
                notes = "Review retry limit (${curStage.maxAttempts}) reached: $defectNote".take(96),
                lastQcScore = qcReport.score,
            )
            pauseForManualReview = true
            extraObs = "Stage \"${curStage.title}\" failed review $nextAttempts times (limit ${curStage.maxAttempts}). " +
                "Manual review required: $defectNote"
        } else {
            updatedStages[curIdx] = curStage.copy(
                status = ArtistStageStatus.NEEDS_REVISION,
                attempts = nextAttempts,
                verified = false,
                notes = defectNote.take(96),
                lastQcScore = qcReport.score,
            )
            extraObs = "Post-drawing review [$actualReviewSource] rejected stage \"${curStage.title}\": ${reviewDefectSummary.joinToString("; ")}. Fix the affected frames/components."
        }
    } else if (gate.canAdvance && !stageFramesComplete) {
        val nextF = (directorComp?.nextIncompleteFrame ?: incompleteComp?.nextIncompleteFrame)?.plus(1)
        val missingLayer = incompleteComp != null && incompleteComp.status == AnimationTaskStatus.BLOCKED
        if (missingLayer) {
            val blockNote = incompleteComp.outstandingCorrections.firstOrNull()
                ?: "Target layer \"${incompleteComp.layerName}\" is missing or locked — manual review required."
            updatedStages[curIdx] = curStage.copy(
                status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                attempts = curStage.attempts,
                verified = false,
                notes = blockNote.take(96),
                lastQcScore = qcReport.score,
            )
            pauseForManualReview = true
            extraObs = blockNote
        } else {
            val stateDesc = directorComp?.frameStateSummary().orEmpty()
            val doneCount = directorComp?.drawnCompleteFrames?.size ?: incompleteComp?.completedFrameCount ?: 0
            val totalCount = directorComp?.totalFrames ?: incompleteComp?.totalPlannedFrames ?: 1
            val progressNote = if (incompleteComp != null) {
                "Stage NOT advanced (frames still IN_PROGRESS/EMPTY): continue finishing \"${incompleteComp.title}\" on \"${incompleteComp.layerName}\" ($doneCount/$totalCount F done; next F${nextF ?: 1}). $stateDesc"
            } else {
                "Remaining frames incomplete or target layer unresolved — continue on current component."
            }
            updatedStages[curIdx] = curStage.copy(
                status = ArtistStageStatus.IN_PROGRESS,
                attempts = curStage.attempts, // frame progression is expected, not a failed retry
                verified = false,
                notes = progressNote.take(96),
                lastQcScore = qcReport.score,
            )
            extraObs = progressNote
        }
    } else {
        updatedStages[curIdx] = curStage.copy(
            status = gate.nextStatus,
            attempts = effectiveNextAttempts,
            verified = false,
            notes = gate.reason.take(96),
            lastQcScore = qcReport.score,
        )
        if (gate.requireManualReview) {
            pauseForManualReview = true
        }
    }

    // Full permission: when the user granted the AI the right to run destructive actions
    // without asking, the approval is granted immediately and the next execution carries it.
    // The task is never paused for a prompt the user already answered in the settings.
    val autoApproveDestructive = _uiState.value.aiPermissions.autoApproveDestructiveActions
    val requestedConfirm: ArtistPendingConfirmation? = exec.pendingConfirmation
    val pendingConfirm: ArtistPendingConfirmation? = if (autoApproveDestructive && requestedConfirm != null) {
        AiArtistRuntime.pendingConfirmedOnce = true
        null
    } else {
        requestedConfirm
    }
    val opSummary = when {
        directorBlockedConflict -> "Blocked: ${directorBlockReason.ifBlank { gate.reason }}"
        pauseForManualReview -> formatManualReviewSummary(extraObs.ifBlank { gate.reason })
        requestedConfirm != null && pendingConfirm == null ->
            "Auto-approved (full permission): ${requestedConfirm.title}"
        pendingConfirm != null -> "Awaiting approval: ${pendingConfirm.title}"
        exec.appliedOps.isNotEmpty() -> exec.appliedOps.joinToString(" · ")
        else -> stepResp.observation.take(80).ifBlank { "Evaluating canvas…" }
    }

    val (reconciledAfterStep, _) = AnimationTaskManager.reconcile(
        task = nextTask.copy(
            stages = updatedStages,
            activeStageIndex = nextStageIdx,
            iterationCount = nextTask.iterationCount + 1,
            activeModelLabel = stepResp.modelLabel.ifBlank { nextTask.activeModelLabel },
            lastOperation = opSummary,
            lastCritique = stepResp.critique,
            lastError = if (pauseForManualReview) extraObs.ifBlank { gate.reason } else exec.errors.firstOrNull(),
            pendingUserNotes = emptyList(),
            decisions = (nextTask.decisions + listOfNotNull(
                stepResp.decisionNote.takeIf { it.isNotBlank() },
                requestedConfirm?.takeIf { pendingConfirm == null }
                    ?.let { "Auto-approved (full permission): ${it.title}" },
            )).takeLast(12),
            identifiedIssues = (if (stepResp.detectedIssues.isNotEmpty()) stepResp.detectedIssues else nextTask.identifiedIssues)
                .plus(qcMessages)
                .plus(sparseWarnings)
                .plus(reviewDefectSummary)
                .distinct()
                .takeLast(8),
            correctionsApplied = (nextTask.correctionsApplied + listOfNotNull(stepResp.correctionsNote.takeIf { it.isNotBlank() })).takeLast(12),
            lastQcDocumentRevision = currentDocRevision,
            awaitingConfirmation = pendingConfirm,
            isPaused = pauseForManualReview || nextTask.isPaused,
            isCompleted = finished,
        ),
        project = projectForInspect,
        currentRevision = currentDocRevision,
    )
    nextTask = if (canAdvanceStage) {
        AnimationTaskManager.updateTaskStatus(reconciledAfterStep, curStage.id, AnimationTaskStatus.COMPLETED)
    } else if (directorBlockedConflict) {
        AnimationTaskManager.updateTaskStatus(reconciledAfterStep, curStage.id, AnimationTaskStatus.BLOCKED, correctionNote = directorBlockReason)
    } else {
        reconciledAfterStep
    }

    // The scene model is re-derived from the live document on every step so object
    // identity, per-frame presence and the accepted background stay authoritative.
    // It is applied HERE because the executor's task copy predates this step's drawing.
    nextTask = nextTask.copy(
        sceneModel = AiArtistSceneBuilder.sync(
            existing = nextTask.sceneModel,
            project = projectForInspect,
            layerPurposes = nextTask.layerEntries.values.associate { it.layerId to it.purpose },
            characterIds = nextTask.layerEntries.values
                .filter { it.characterOrObject.isNotBlank() }
                .associate { it.layerId to it.characterOrObject },
        ),
    )

    persistArtistTask(nextTask)
    AiArtistRuntime.activeDirectorSession = AiArtistRuntime.activeDirectorSession?.copy(
        task = nextTask,
        overallStatus = when {
            directorBlockedConflict || pauseForManualReview -> DirectorCompletionStatus.BLOCKED
            finished -> DirectorCompletionStatus.ACCEPTED
            else -> AiArtistRuntime.activeDirectorSession?.overallStatus ?: DirectorCompletionStatus.IN_PROGRESS
        },
    )

    val sayVsDoMismatch = AiArtistStageIntegrityGuard.detectStageSayVsDoMismatch(
        stepResp = stepResp,
        exec = exec,
        stageTitle = curStage.title,
    )
    if (!sayVsDoMismatch.isNullOrBlank()) {
        extraObs = listOf(extraObs, sayVsDoMismatch).filter { it.isNotBlank() }.joinToString("\n")
    }
    val stepToolBlocks = buildArtistStepToolBlocks(stepResp, exec, extraToolBlocks, inspLabel)
    val stepChatMsg = AiChatMessage(
        role = AiChatRole.ASSISTANT,
        text = AiArtistStageIntegrityGuard.buildHonestStepSummary(
            stepResp = stepResp,
            exec = exec,
            curStageIndex = curIdx,
            totalStages = updatedStages.size,
            stageTitle = curStage.title,
            autoHiddenGuides = autoHiddenGuidesCount,
            sayVsDoMismatch = sayVsDoMismatch,
            pauseForManualReview = pauseForManualReview,
            pauseReason = extraObs.ifBlank { gate.reason },
        ),
        mode = AiChatMode.DRAW,
        toolBlocks = stepToolBlocks,
        visionPreviewPath = afterVisionPath,
        generatedImagePath = generatedImagePath,
        generatedFramePaths = generatedFramePaths,
        generatedIsCutout = generatedIsCutout,
        generatedTitle = generatedTitle,
        generatedFps = generatedFps,
        modelLabel = nextTask.activeModelLabel,
        hasExportAction = finished || hasGeneratedSequence,
        canRetry = pauseForManualReview,
        isResumeTaskRetry = pauseForManualReview,
        retryPrompt = if (pauseForManualReview) nextTask.originalRequest else null,
        retryAttachFrame = attachFrameForRetry,
    )
    val memDirChat = File(getApplication<Application>().filesDir, "ai_chat_memory")
    val nextChatList = _uiState.value.aiChatMessages + stepChatMsg
    val updatedChatMemory = AiStudioMemoryManager.recordTurnOutcome(
        memory = _uiState.value.aiMemory.copy(projectId = projectForInspect.id),
        userPrompt = nextTask.mainObjective,
        assistantReply = stepChatMsg.text,
        toolBlocks = stepToolBlocks,
        extraAchieved = if (canAdvanceStage) listOf("Completed stage: ${curStage.title}") else emptyList(),
        extraNextSteps = if (!finished && nextStageIdx < updatedStages.size) listOf("Next: ${updatedStages[nextStageIdx].title}") else emptyList(),
        extraDecisions = listOfNotNull(stepResp.decisionNote.takeIf { it.isNotBlank() }),
        extraIssues = exec.errors,
        currentMessages = nextChatList,
    )
    AiStudioMemoryManager.save(memDirChat, updatedChatMemory)
    AiChatHistoryStore.save(memDirChat, projectForInspect.id, nextChatList)
    AiAgentForegroundService.updateProgressOnly(
        context = getApplication(),
        title = "AI Artist · ${nextTask.progressPercent}%",
        detail = opSummary,
        progress = nextTask.progressPercent,
    )

    _uiState.update {
        it.copy(
            aiChatMessages = it.aiChatMessages + stepChatMsg,
            aiMemory = updatedChatMemory,
            aiIsThinking = !finished && !pauseForManualReview,
            aiThinkingLabel = if (finished || pauseForManualReview) "" else opSummary,
            aiArtistState = it.aiArtistState.copy(
                isRunning = !finished && !pauseForManualReview,
                task = nextTask,
                latestVisionPath = afterVisionPath,
                logFeed = (it.aiArtistState.logFeed + opSummary).takeLast(20),
                directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, projectForInspect),
            ),
        )
    }
    return ArtistStepFinalOutcome(nextTask, finished, pauseForManualReview, extraObs, gate.reason)
}

private suspend fun EditorViewModel.runArtistExecutionLoop(
    memDir: File,
    provider: AiArtistProvider,
    attachFrameForRetry: Boolean,
) {
    var nextInspect = ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS)
    var consecutiveFailures = 0
    var imageGenFailedThisRun = false
    var pendingReviewContactBmp: Bitmap? = null
    var pendingReviewObservation = ""
    var pendingFallbackObservation = ""
    var reviewCyclesDone = 0
    var forcedQualityRetries = 0
    var lastSentVisualSignature: String? = null
    // Whether the CURRENT renewable batch produced any new artwork (no-progress guard).
    var batchProducedArtwork = false

    try {
        while (true) {
            var task = _uiState.value.aiArtistState.task ?: break
            if (task.isStopped || task.isCompleted) break

            while (task.isPaused || task.awaitingConfirmation != null) {
                delay(250L)
                task = _uiState.value.aiArtistState.task ?: return
                if (task.isStopped || task.isCompleted) return
            }

            val queuedNotes = drainPendingAiSteeringNotes()
            if (queuedNotes.isNotEmpty()) {
                task = task.copy(pendingUserNotes = (task.pendingUserNotes + queuedNotes).distinct())
            }

            // ------------------------------------------------------------------
            // Renewable execution (Part 9).
            //
            // A task runs in renewable batches. Ending a batch is NOT task
            // completion: the loop automatically starts the next batch while work
            // remains. The policy decides whether the loop continues, starts a new
            // batch, or hits a genuine blocking condition (safety ceiling, or
            // repeated no-progress).
            // ------------------------------------------------------------------
            Log.i(ARTIST_TAG, "Artist loop tick: uiCalls=${task.totalModelCalls} uiBatch=${task.executionBatch} attempts=${task.stages.getOrNull(task.activeStageIndex)?.attempts}")
            val executionDecision = AiArtistExecutionPolicy.evaluate(task)
            if (executionDecision.isBlocked) {
                val haltedTask = task.copy(
                    isCompleted = false,
                    isPaused = true,
                    lastOperation = executionDecision.blockedReason,
                    stages = task.stages.map {
                        if (it.status == ArtistStageStatus.IN_PROGRESS || it.status == ArtistStageStatus.PENDING || it.status == ArtistStageStatus.NEEDS_REVISION) {
                            it.copy(
                                status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                                notes = it.notes.ifBlank { executionDecision.blockedReason.take(96) },
                            )
                        } else it
                    },
                )
                AiArtistRuntime.activeDirectorSession = AiArtistRuntime.activeDirectorSession?.let { ds ->
                    ds.copy(overallStatus = DirectorCompletionStatus.BLOCKED, task = haltedTask)
                }
                persistArtistTask(haltedTask)
                _uiState.update {
                    it.copy(
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                        aiArtistState = it.aiArtistState.copy(
                            isRunning = false,
                            task = haltedTask,
                            directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, it.project),
                        ),
                    )
                }
                showStatus("AI Artist paused for manual review (${executionDecision.blockedReason.take(70)})")
                break
            }

            // Batch boundary: persist the checkpoint, record the batch, and continue.
            // A batch ending is NOT task completion - the next batch starts immediately.
            if (executionDecision.shouldStartNewBatch) {
                val recorded = AiArtistExecutionPolicy.recordBatchOutcome(task, batchProducedArtwork)
                val nextBatch = AiArtistExecutionPolicy.startNextBatch(recorded)
                    .copy(lastOperation = "Batch ${task.executionBatch + 1} complete - continuing automatically.")
                persistArtistTask(nextBatch)
                task = nextBatch
                batchProducedArtwork = false
                _uiState.update {
                    it.copy(
                        aiArtistState = it.aiArtistState.copy(
                            task = nextBatch,
                            logFeed = (it.aiArtistState.logFeed + "Batch ${nextBatch.executionBatch} complete - continuing.").takeLast(20),
                            directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, it.project),
                        ),
                    )
                }
            }

            val stBefore = _uiState.value
            val projBefore = stBefore.project ?: break
            val revisionBeforeCall = stBefore.revision.toLong()
            val (frameIdx, stEffective) = resolveGuidedFrameAndLayer(task, projBefore, stBefore)
            val prepared = prepareArtistStepContext(
                task = task,
                project = projBefore,
                state = stEffective,
                frameIdx = frameIdx,
                requestedInspect = nextInspect,
                extraObservation = listOf(pendingReviewObservation, pendingFallbackObservation).filter { it.isNotBlank() }.joinToString("\n"),
            ) ?: break
            task = prepared.task
            val stage = prepared.stage
            val effectiveInspect = prepared.effectiveInspect
            val inspLabel = prepared.inspLabel
            if (prepared.shouldPersistTask) persistArtistTask(task)

            // P0: If Director pre-flight detected a blocked state (e.g., deleted/missing planned layer
            // or locked target layer), pause IMMEDIATELY for reconciliation / manual review —
            // NEVER silently select an unrelated layer or mark the stage complete!
            val preDirectorSession = AiArtistRuntime.activeDirectorSession
            if (preDirectorSession?.overallStatus == DirectorCompletionStatus.BLOCKED &&
                preDirectorSession.lastError?.code in setOf("LAYER_MISSING", "LAYER_LOCKED")
            ) {
                val blockMsg = preDirectorSession.lastError?.message
                    ?: "Target layer is missing or locked — manual review required."
                val blockedStages = task.stages.mapIndexed { idx, s ->
                    if (idx == task.activeStageIndex) s.copy(status = ArtistStageStatus.NEEDS_MANUAL_REVIEW, verified = false, notes = blockMsg.take(96))
                    else s
                }
                val blockedTask = task.copy(
                    stages = blockedStages,
                    isPaused = true,
                    isCompleted = false,
                    lastError = blockMsg,
                    lastOperation = "Blocked: $blockMsg",
                )
                persistArtistTask(blockedTask)
                AiArtistRuntime.activeDirectorSession = preDirectorSession.copy(task = blockedTask)
                _uiState.update {
                    it.copy(
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                        aiArtistState = it.aiArtistState.copy(
                            isRunning = false,
                            task = blockedTask,
                            logFeed = (it.aiArtistState.logFeed + "Blocked: $blockMsg").takeLast(20),
                            directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, projBefore),
                        ),
                    )
                }
                showStatus("AI Artist paused: ${blockMsg.take(64)}")
                break
            }

            val targetLayerIdForPreview = task.activeLayerId.orEmpty().ifBlank {
                projBefore.layers.getOrNull(stEffective.activeLayerIndex)?.id.orEmpty()
            }
            val visualCtx = withContext(Dispatchers.Default) {
                AiVisualContextEngine.buildProviderVisualContext(
                    project = projBefore,
                    frameIndex = frameIdx,
                    projectRevision = revisionBeforeCall,
                    targetLayerId = targetLayerIdForPreview,
                    requestedMode = effectiveInspect.mode,
                    supportsVision = provider.capabilities.supportsVision,
                    lastSentSignature = lastSentVisualSignature,
                    forceUpload = pendingReviewContactBmp != null,
                    stageRole = stage.layerRole,
                    stageTitle = stage.title,
                )
            }
            val beforeBmp = visualCtx.bitmap ?: withContext(Dispatchers.Default) {
                AiStudioInspector.renderInspectionBitmap(projBefore, frameIdx, effectiveInspect)
            }
            val visionPath = withContext(Dispatchers.IO) {
                AiStudioInspector.saveVisionPreview(beforeBmp, memDir)
            }
            _uiState.update {
                it.copy(
                    aiThinkingLabel = task.lastOperation,
                    aiArtistState = it.aiArtistState.copy(
                        task = task,
                        latestVisionPath = visionPath,
                        directorSummary = AiAnimationDirector.buildUiSummary(AiArtistRuntime.activeDirectorSession, projBefore),
                    ),
                )
            }

            val rawVisionBmpToSend: Bitmap? = when {
                pendingReviewContactBmp != null -> pendingReviewContactBmp
                visualCtx.wasImageAttached -> visualCtx.bitmap
                else -> null
            }
            val shouldOverlayVisionRuler = rawVisionBmpToSend != null &&
                pendingReviewContactBmp == null &&
                effectiveInspect.mode in setOf(
                    ArtistViewportMode.FULL_CANVAS,
                    ArtistViewportMode.SINGLE_LAYER,
                    ArtistViewportMode.ONION_SKIN,
                    ArtistViewportMode.LINE_ART,
                    ArtistViewportMode.COLOR_PASS,
                    ArtistViewportMode.CHARACTER_ONLY,
                )
            val isFrameEmpty = com.example.ai.artist.spatial.SpatialContextFormatter.isFrameEmpty(projBefore, frameIdx)
            val activeGridRes = com.example.ai.artist.spatial.SpatialContextFormatter.resolveAdaptiveGridResolution(
                stageRole = stage.layerRole,
                stageTitle = stage.title,
                inspectionMode = effectiveInspect.mode,
                isFrameEmpty = isFrameEmpty,
            )
            val stepPropRatio = AiArtistQualityPolicy.inferCharacterProportionRatio(projBefore, stage.title, task.mainObjective)
            val disposableRulerBmp: Bitmap? = if (shouldOverlayVisionRuler) {
                rawVisionBmpToSend?.let { src ->
                    val stamped = AiStudioInspector.drawVisionCoordinateRuler(
                        source = src,
                        showProportionGuide = stepPropRatio != null,
                        headUnits = stepPropRatio ?: 5.5f,
                        showSpatialCells = true,
                        spatialResolution = activeGridRes,
                    )
                    if (stamped !== src) stamped else null
                }
            } else null
            val visionBmpToSend: Bitmap? = disposableRulerBmp ?: rawVisionBmpToSend
            if (visionBmpToSend != null) {
                AiArtistRuntime.visualImagesAttachedCount++
                lastSentVisualSignature = visualCtx.visualSignature
            } else if (visualCtx.skippedUnchangedUpload) {
                AiArtistRuntime.visualUploadsSkippedCount++
            } else if (!provider.capabilities.supportsVision) {
                AiArtistRuntime.nonVisionFallbacksCount++
            }
            val landmarkSummary = com.example.ai.artist.AiArtistAnchorEngine.buildLandmarkPromptSummary(projBefore, frameIdx)
            val layoutSummary = com.example.ai.artist.AiArtistSceneLayoutEngine.buildLayoutPromptSummary(projBefore, frameIdx)
            val enrichedStageGoal = listOf(
                prepared.stageGoal,
                visualCtx.structuredGeometrySummary,
                layoutSummary,
                landmarkSummary,
            ).filter { it.isNotBlank() }.joinToString("\n")
            pendingReviewObservation = ""
            pendingFallbackObservation = ""

            // Provider-aware context budgeting (Part 10). The prompt is assembled from
            // priority-ordered sections against the provider's real context window, so
            // the user's original request can never be cut away by a blind character trim.
            val contextBudget = AiArtistContextManager.budgetFor(provider.capabilities)
            val spatialSummary = com.example.ai.artist.spatial.SpatialContextFormatter.buildSpatialContextSummary(
                project = projBefore,
                frameIndex = frameIdx,
                sceneModel = task.sceneModel,
                resolution = activeGridRes,
                maxChars = 760,
            )
            val (budgetedMemory, memoryAssembly) = AiArtistWorkingMemory.buildCompactSummary(
                task,
                contextBudget,
                spatialContextSummary = spatialSummary,
            )
            task = task.copy(
                contextEstimateTokens = memoryAssembly.estimatedTokens,
                lastContextBudgetSource = contextBudget.source,
                contextCompactionCount = task.contextCompactionCount +
                    (if (memoryAssembly.wasCompacted) 1 else 0),
            )

            val stepResp = try {
                AiRetryPolicy.executeWithPacingAndRetry(
                    pacer = aiRequestPacer,
                    maxRetries = AiRetryPolicy.MAX_TRANSIENT_RETRIES,
                    onPacing = { waitMs ->
                        val sec = ((waitMs + 999L) / 1000L).coerceAtLeast(1L)
                        _uiState.update { it.copy(aiThinkingLabel = "Spacing request (${sec}s)…") }
                    },
                    onRetry = { ev ->
                        val sec = ((ev.delayMs + 999L) / 1000L).coerceAtLeast(1L)
                        _uiState.update { st ->
                            st.copy(
                                aiThinkingLabel = "Retrying ${ev.attempt}/${ev.maxRetries} in ${sec}s… · ${ev.reason.take(90)}",
                            )
                        }
                    },
                ) {
                    provider.executeArtistStep(budgetedMemory, prepared.studioSnap.toPromptText(), visionBmpToSend, enrichedStageGoal)
                }
            } catch (e: CancellationException) {
                if (visualCtx.bitmap == null) beforeBmp.recycle()
                pendingReviewContactBmp?.recycle()
                pendingReviewContactBmp = null
                throw e
            } catch (e: AiContextLimitException) {
                // The provider reported a real context-window overflow: compact the working
                // memory immediately and retry with a tighter budget, with one emergency fallback.
                Log.w(ARTIST_TAG, "Context limit hit - compacting working memory and retrying", e)
                val (compactedMemory, _) = AiArtistWorkingMemory.buildCompactSummary(
                    state = task,
                    budget = contextBudget,
                    tokenTarget = AiArtistContextManager.TIGHT_PROMPT_TOKEN_TARGET,
                )
                task = task.copy(contextCompactionCount = task.contextCompactionCount + 1)
                try {
                    AiRetryPolicy.executeWithPacingAndRetry(
                        pacer = aiRequestPacer,
                        maxRetries = 0,
                        onPacing = { waitMs ->
                            val sec = ((waitMs + 999L) / 1000L).coerceAtLeast(1L)
                            _uiState.update { it.copy(aiThinkingLabel = "Spacing compact retry (${sec}s)…") }
                        },
                    ) {
                        provider.executeArtistStep(
                            compactedMemory,
                            prepared.studioSnap.toPromptText(),
                            visionBmpToSend,
                            enrichedStageGoal,
                        )
                    }
                } catch (secondLimit: AiContextLimitException) {
                    Log.w(ARTIST_TAG, "Compact retry hit context limit - trying minimal emergency prompt", secondLimit)
                    val (emergencyMemory, _) = AiArtistWorkingMemory.buildCompactSummary(
                        state = task,
                        budget = contextBudget,
                        tokenTarget = 2_048,
                    )
                    task = task.copy(contextCompactionCount = task.contextCompactionCount + 1)
                    try {
                        AiRetryPolicy.executeWithPacingAndRetry(
                            pacer = aiRequestPacer,
                            maxRetries = 0,
                        ) {
                            provider.executeArtistStep(
                                emergencyMemory,
                                AiArtistContextManager.trimPreservingHead(prepared.studioSnap.toPromptText(), 2_048),
                                null,
                                AiArtistContextManager.trimPreservingHead(enrichedStageGoal, 1_536),
                            )
                        }
                    } catch (fatalLimit: AiContextLimitException) {
                        if (visualCtx.bitmap == null) beforeBmp.recycle()
                        pendingReviewContactBmp?.recycle()
                        pendingReviewContactBmp = null
                        val pausedTask = task.copy(
                            isPaused = true,
                            lastError = "Context window still exceeded after emergency compaction.",
                            lastOperation = "Paused — prompt exceeds provider context window even after compaction.",
                        )
                        persistArtistTask(pausedTask)
                        _uiState.update {
                            it.copy(
                                aiIsThinking = false,
                                aiThinkingLabel = "",
                                aiArtistState = it.aiArtistState.copy(isRunning = false, task = pausedTask),
                            )
                        }
                        showStatus("AI Artist paused: context window exceeded after compaction")
                        break
                    }
                }
            } catch (e: Exception) {
                if (visualCtx.bitmap == null) beforeBmp.recycle()
                pendingReviewContactBmp?.recycle()
                pendingReviewContactBmp = null
                consecutiveFailures++
                Log.w(ARTIST_TAG, "Artist step error ($consecutiveFailures/$MAX_CONSECUTIVE_FAILURES)", e)
                val errMsg = formatFriendlyAiError(e)
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    val failTask = task.copy(
                        lastError = errMsg,
                        lastOperation = "Paused after repeated errors — tap Resume to retry",
                        isPaused = true,
                        recoveryAttempts = task.recoveryAttempts + 1,
                    )
                    persistArtistTask(failTask)
                    _uiState.update {
                        it.copy(
                            aiIsThinking = false,
                            aiThinkingLabel = "",
                            aiArtistState = it.aiArtistState.copy(isRunning = false, task = failTask),
                        )
                    }
                    consecutiveFailures = 0
                    break
                }
                val liveProjOnErr = _uiState.value.project ?: projBefore
                val (reconciledErrTask, _) = AnimationTaskManager.reconcile(task, liveProjOnErr, _uiState.value.revision.toLong())
                task = reconciledErrTask.copy(
                    lastError = "Recovering: $errMsg",
                    recoveryAttempts = task.recoveryAttempts + 1,
                )
                persistArtistTask(task)
                _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = task)) }
                delay(1500L)
                continue
            } finally {
                disposableRulerBmp?.recycle()
                if (pendingReviewContactBmp != null) {
                    pendingReviewContactBmp.recycle()
                    pendingReviewContactBmp = null
                }
            }
            consecutiveFailures = 0

            // Renewable execution accounting (Part 9).
            // The counters are incremented BEFORE the tools run and the task is handed to the
            // executor, so every downstream copy (executor task, Director session, published UI
            // state, persisted file) carries the same numbers. Incrementing them after the
            // execution was silently clobbered by the next publish - that is why the panel
            // always showed "Calls 0" and the 240-call ceiling never engaged.
            task = task.copy(
                totalModelCalls = task.totalModelCalls + 1,
                batchCallCount = task.batchCallCount + 1,
            )
            persistArtistTask(task)
            _uiState.update { st -> st.copy(aiArtistState = st.aiArtistState.copy(task = task)) }
            Log.i(
                ARTIST_TAG,
                "Artist accounting: calls=${task.totalModelCalls} batch=${task.executionBatch} " +
                    "batchCalls=${task.batchCallCount} stage=${stage.title.take(24)} attempts=${stage.attempts}",
            )

            val questionCard: AiQuestionCardData? = stepResp.questionCard
            if (questionCard != null) {
                if (visualCtx.bitmap == null) beforeBmp.recycle()
                val pausedForQ = task.copy(
                    isPaused = true,
                    lastOperation = "Waiting for your choice: ${questionCard.question.take(48)}",
                    pendingUserNotes = emptyList(),
                )
                persistArtistTask(pausedForQ)
                val qMsg = AiChatMessage(
                    role = AiChatRole.ASSISTANT,
                    text = stepResp.reply.ifBlank { questionCard.question },
                    mode = AiChatMode.DRAW,
                    questionCard = questionCard,
                    visionPreviewPath = visionPath,
                    modelLabel = stepResp.modelLabel.ifBlank { provider.capabilities.modelLabel },
                )
                _uiState.update {
                    it.copy(
                        aiChatMessages = it.aiChatMessages + qMsg,
                        aiIsThinking = false,
                        aiThinkingLabel = "",
                        aiArtistState = it.aiArtistState.copy(
                            isRunning = false,
                            task = pausedForQ,
                            latestVisionPath = visionPath,
                        ),
                    )
                }
                persistAiChatMessages()
                break
            }

            val stLatest = _uiState.value
            val latestProj = stLatest.project ?: projBefore
            val userModifiedMidFlight = stLatest.revision.toLong() > revisionBeforeCall
            if (userModifiedMidFlight) {
                Log.i(ARTIST_TAG, "Detected mid-flight user edit (rev $revisionBeforeCall -> ${stLatest.revision}) — preserving user edit!")
            }
            if (AiArtistRuntime.checkpoints.size >= 16) AiArtistRuntime.checkpoints.removeFirst()
            AiArtistRuntime.checkpoints.addLast(latestProj)

            val confirmApproved = AiArtistRuntime.pendingConfirmedOnce
            AiArtistRuntime.pendingConfirmedOnce = false

            val progressiveCfg = AiArtistRuntime.progressiveConfig
            val expandedCalls = if (progressiveCfg.enabled) {
                AiArtistNativeToolExecutor.expandProgressiveCalls(stepResp.toolCalls, progressiveCfg.maxElementsPerBatch)
            } else {
                stepResp.toolCalls
            }

            // Explicit per-frame completion evidence ONLY from model's completedFrames or frameComplete
            // (never inferred merely from stageComplete=true or tool execution success!)
            val completedFramesHint = buildSet {
                addAll(stepResp.completedFrames.filter { it >= 0 })
                if (stepResp.frameComplete) add(frameIdx)
            }

            val execCtx = buildAiToolEditorContext(latestProj, frameIdx, liveSamplerBmp = beforeBmp)
            val exec = executeExpandedArtistCalls(
                expandedCalls = expandedCalls,
                latestProj = latestProj,
                initialTask = task,
                frameIdx = frameIdx,
                initialActiveLayer = stLatest.activeLayerIndex,
                stage = stage,
                confirmApproved = confirmApproved,
                execCtx = execCtx,
                expectedRevisionBeforeCall = revisionBeforeCall,
                completedFramesHint = completedFramesHint,
            )
            val postExecSession = AiArtistRuntime.activeDirectorSession
            val directorBlockedConflict = userModifiedMidFlight ||
                (postExecSession?.overallStatus == DirectorCompletionStatus.BLOCKED &&
                    postExecSession.lastError?.code in setOf("STALE_REVISION", "LAYER_MISSING", "LAYER_LOCKED"))
            val directorBlockReason = when {
                postExecSession?.lastError?.code in setOf("STALE_REVISION", "LAYER_MISSING", "LAYER_LOCKED") ->
                    postExecSession?.lastError?.message.orEmpty()
                userModifiedMidFlight ->
                    "Project modified manually during AI turn (rev $revisionBeforeCall -> ${stLatest.revision}) — preserved user edit."
                else -> ""
            }
            val mutated = if (directorBlockedConflict) false else applyPostArtistExecState(exec, latestProj, stage, expandedCalls.size)

            val extraToolBlocks = mutableListOf<AiToolCallBlockItem>()
            var generatedImagePath: String? = null
            var generatedFramePaths: List<String> = emptyList()
            var generatedIsCutout = false
            var generatedTitle = ""
            var generatedFps = exec.updatedProject.fps
            val hasReadyImgGen = _uiState.value.aiProviderRegistry.hasReadyImageGenerator() && !imageGenFailedThisRun
            if (exec.mediaRequestsToGenerate.isNotEmpty()) {
                if (hasReadyImgGen) {
                    val mediaRes = executeAiMediaRequests(
                        requests = exec.mediaRequestsToGenerate,
                        projectAspectRatio = exec.updatedProject.aspectRatio,
                        attachedFrameBitmap = null,
                    )
                    extraToolBlocks.addAll(mediaRes.toolBlocks)
                    generatedImagePath = mediaRes.primaryImagePath
                    generatedFramePaths = mediaRes.framePaths
                    generatedIsCutout = mediaRes.isCutout
                    generatedTitle = mediaRes.title
                    generatedFps = mediaRes.fps
                    if (mediaRes.errors.isNotEmpty() || (mediaRes.primaryImagePath == null && mediaRes.framePaths.isEmpty())) {
                        imageGenFailedThisRun = true
                        val fb = applyAiMediaDrawingFallback(
                            currentProject = _uiState.value.project ?: exec.updatedProject,
                            currentFrameIndex = frameIdx,
                            activeLayerIndex = exec.activeLayerIndex,
                            failedRequests = exec.mediaRequestsToGenerate,
                            editorContext = execCtx,
                            errorReasons = mediaRes.errors,
                            disabledMode = false,
                        )
                        extraToolBlocks.addAll(fb.toolBlocks)
                        extraToolBlocks.add(fb.block)
                        pendingFallbackObservation = fb.observation
                    }
                } else {
                    val fb = applyAiMediaDrawingFallback(
                        currentProject = _uiState.value.project ?: exec.updatedProject,
                        currentFrameIndex = frameIdx,
                        activeLayerIndex = exec.activeLayerIndex,
                        failedRequests = exec.mediaRequestsToGenerate,
                        editorContext = execCtx,
                        errorReasons = listOf("Image generation is disabled or failed earlier in this run"),
                        disabledMode = true,
                    )
                    extraToolBlocks.addAll(fb.toolBlocks)
                    extraToolBlocks.add(fb.block)
                    pendingFallbackObservation = fb.observation
                }
            }

            var latestReviewVisionPath: String? = null
            val reviewReq = exec.requestedReviewVideo
            if (reviewReq != null && reviewCyclesDone < 2) {
                reviewCyclesDone++
                val rv = runAiVideoReviewExport(
                    project = _uiState.value.project ?: exec.updatedProject,
                    request = reviewReq,
                    supportsVideoUnderstanding = false,
                )
                extraToolBlocks.add(rv.block)
                pendingReviewObservation = rv.observation
                latestReviewVisionPath = rv.contactSheetPath
                pendingReviewContactBmp?.recycle()
                pendingReviewContactBmp = rv.contactSheetBitmap
            }

            exec.requestedExportFormat?.let { fmt ->
                val targetFormat = when (fmt.uppercase()) {
                    "GIF" -> ExportFormat.GIF
                    "SPRITE_SHEET", "PNG" -> ExportFormat.SPRITE_SHEET
                    "TIMELAPSE" -> ExportFormat.TIMELAPSE
                    else -> ExportFormat.MP4
                }
                exportAnimationImpl(
                    format = targetFormat,
                    resolution = ExportResolution.HD_720,
                    fps = exec.updatedProject.fps.coerceIn(6, 30),
                    loopCount = 0,
                )
            }

            val projectForInspect = _uiState.value.project ?: exec.updatedProject
            val afterBmp = withContext(Dispatchers.Default) {
                AiStudioInspector.renderInspectionBitmap(projectForInspect, frameIdx, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
            }
            val changeRatio = AiStudioInspector.computeChangeRatio(beforeBmp, afterBmp)
            val afterVisionPath = latestReviewVisionPath ?: withContext(Dispatchers.IO) {
                AiStudioInspector.saveVisionPreview(afterBmp, memDir)
            }
            if (visualCtx.bitmap == null) beforeBmp.recycle()
            afterBmp.recycle()

            // ------------------------------------------------------------------
            // Scene representation maintenance (Parts 2 & 6).
            //
            // The scene model is re-derived from the live document after every
            // drawing step, so object identity, per-frame presence and the
            // accepted background stay authoritative. A background that drifted
            // away from the accepted reference is restored from that reference
            // instead of being left to flicker between frames.
            // ------------------------------------------------------------------
            var scene = task.sceneModel
            val layerPurposes = task.layerEntries.values.associate { it.layerId to it.purpose }
            val characterIds = task.layerEntries.values
                .filter { it.characterOrObject.isNotBlank() }
                .associate { it.layerId to it.characterOrObject }
            scene = AiArtistSceneBuilder.sync(
                existing = scene,
                project = projectForInspect,
                layerPurposes = layerPurposes,
                characterIds = characterIds,
            )
            val driftedFrames = AiArtistSceneBuilder.detectBackgroundDrift(scene, projectForInspect)
            if (driftedFrames.isNotEmpty()) {
                val (restoredProject, repaired) = AiArtistSceneBuilder.restoreAcceptedBackground(scene, projectForInspect)
                if (repaired.isNotEmpty()) {
                    _uiState.update { it.copy(project = restoredProject) }
                    Log.i(
                        ARTIST_TAG,
                        "Restored accepted background on ${repaired.size} frame(s): ${driftedFrames.joinToString(",")}",
                    )
                    pendingFallbackObservation = listOf(
                        pendingFallbackObservation,
                        "Background drift detected on F${driftedFrames.joinToString(", F") { (it + 1).toString() }} " +
                            "- the accepted background was restored. Keep the background layer identical on every frame.",
                    ).filter { it.isNotBlank() }.joinToString(" ")
                    scene = AiArtistSceneBuilder.sync(scene, _uiState.value.project ?: restoredProject, layerPurposes, characterIds)
                }
            }
            // Accept the environment artwork once it exists on its reference frame.
            if (!scene.hasAcceptedBackground) {
                val environmentObject = scene.objects.firstOrNull { it.kind == SceneObjectKind.ENVIRONMENT }
                if (environmentObject != null) {
                    val envLayer = projectForInspect.layers.firstOrNull { it.id == environmentObject.layerId }
                    val envFrameWithArt = envLayer?.frames?.indexOfFirst { fr ->
                        fr.elements.any { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
                    } ?: -1
                    if (envFrameWithArt >= 0) {
                        scene = AiArtistSceneBuilder.acceptBackground(scene, projectForInspect, envFrameWithArt)
                    }
                }
            }
            task = task.copy(sceneModel = scene)

            // Renewable execution accounting (Part 9).
            // The call counters were already incremented before the tools ran, so the executor
            // result - and therefore the task published below - carries them.
            if (exec.elementsAddedCount > 0 || generatedImagePath != null || generatedFramePaths.isNotEmpty()) {
                batchProducedArtwork = true
            }

            val sparseWarnings = AiArtistQualityPolicy.buildSparseDrawWarnings(
                AiArtistQualityPolicy.detectSparseDrawCalls(stepResp.toolCalls)
            )
            val forceQualityUpgrade = AiArtistQualityPolicy.shouldForceContinueForQuality(
                sparseWarnings = sparseWarnings,
                forcedRetriesSoFar = forcedQualityRetries,
                hasUserQuestion = false,
                chatMode = AiChatMode.DRAW,
            )
            if (forceQualityUpgrade) {
                forcedQualityRetries++
                pendingFallbackObservation = listOf(pendingFallbackObservation, sparseWarnings.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
            }
            val celPolishHints = AiArtistQualityPolicy.buildCelPolishHints(stepResp.toolCalls)
            if (celPolishHints.isNotEmpty()) {
                pendingFallbackObservation = listOf(pendingFallbackObservation, celPolishHints.joinToString(" "))
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
            }

            val outcome = evaluateAndRecordArtistStepOutcome(
                exec = exec,
                stepResp = stepResp,
                provider = provider,
                projectForInspect = projectForInspect,
                frameIdx = frameIdx,
                mutated = mutated,
                changeRatio = changeRatio,
                hasGeneratedMedia = generatedImagePath != null || generatedFramePaths.isNotEmpty(),
                hasGeneratedSequence = generatedFramePaths.size > 1,
                generatedImagePath = generatedImagePath,
                generatedFramePaths = generatedFramePaths,
                generatedIsCutout = generatedIsCutout,
                generatedTitle = generatedTitle,
                generatedFps = generatedFps,
                forceQualityUpgrade = forceQualityUpgrade,
                hasPendingReviewBmp = pendingReviewContactBmp != null,
                sparseWarnings = sparseWarnings,
                extraToolBlocks = extraToolBlocks,
                inspLabel = inspLabel,
                afterVisionPath = afterVisionPath,
                attachFrameForRetry = attachFrameForRetry,
                directorBlockedConflict = directorBlockedConflict,
                directorBlockReason = directorBlockReason,
                completedFramesHint = completedFramesHint,
            )
            if (outcome.extraFallbackObservation.isNotBlank()) {
                pendingFallbackObservation = listOf(pendingFallbackObservation, outcome.extraFallbackObservation).filter { it.isNotBlank() }.joinToString("\n")
            }

            nextInspect = stepResp.nextInspection ?: exec.nextInspection ?: ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS)

            if (outcome.finished) {
                // Part 12: Deterministic playback & export validation loop before finalizing.
                val latestForValidation = _uiState.value.project ?: projectForInspect
                val (repairedProj, validationReport) = com.example.ai.artist.AiPlaybackExportValidator.validateAndRepair(
                    project = latestForValidation,
                    scene = task.sceneModel,
                    checkAssetFilesOnDisk = true,
                )
                if (repairedProj !== latestForValidation) {
                    _uiState.update { it.copy(project = repairedProj) }
                }
                val finalTask = outcome.nextTask.copy(
                    lastOperation = validationReport.summaryText.take(180),
                    lastCritique = if (validationReport.issues.isNotEmpty()) validationReport.summaryText else outcome.nextTask.lastCritique,
                )
                persistArtistTask(finalTask)
                _uiState.update {
                    it.copy(
                        aiArtistState = it.aiArtistState.copy(
                            task = finalTask,
                            logFeed = (it.aiArtistState.logFeed + validationReport.summaryText).takeLast(20),
                        ),
                    )
                }
                val suffix = if (validationReport.passed) "" else " (${validationReport.blockingIssues.size} export issue(s) noted)"
                showStatus("AI Artist completed \"${outcome.nextTask.mainObjective.take(28)}\"$suffix!")
                break
            }
            if (outcome.pauseForManualReview) {
                showStatus("AI Artist paused for review: ${outcome.gateReason.take(60)}")
                break
            }
            delay(220L)
        }
    } finally {
        pendingReviewContactBmp?.recycle()
        AiAgentForegroundService.stop(getApplication())
        _uiState.update {
            it.copy(
                aiIsThinking = false,
                aiThinkingLabel = "",
                aiArtistState = it.aiArtistState.copy(isRunning = false),
            )
        }
    }
}

private val NON_PRODUCTIVE_OR_DESTRUCTIVE_TOOLS = setOf(
    ArtistNativeToolKind.CLEAR_LAYER,
    ArtistNativeToolKind.DELETE_LAYER,
    ArtistNativeToolKind.DELETE_ELEMENTS,
    ArtistNativeToolKind.UNDO_LAST_STEP,
    ArtistNativeToolKind.SELECT_LAYER,
    ArtistNativeToolKind.INSPECT_CANVAS,
    ArtistNativeToolKind.UPDATE_STAGE,
)

/**
 * True when a step mutated the project via at least one constructive tool (e.g. SET_BACKGROUND,
 * CREATE_LAYER, SET_LAYER_PROPS, transforms, tweens, FX, keyframes) rather than a no-op or delete.
 */
internal fun hasProductiveNonDestructiveMutation(
    mutated: Boolean,
    toolCalls: List<ArtistNativeToolCall>,
): Boolean = mutated && toolCalls.any { it.tool !in NON_PRODUCTIVE_OR_DESTRUCTIVE_TOOLS }

/**
 * Avoids duplicating the "Manual review required:" prefix when a gate reason already includes it.
 */
internal fun formatManualReviewSummary(rawReason: String): String {
    val trimmed = rawReason.trim()
    val prefix = "Manual review required:"
    return if (trimmed.startsWith(prefix, ignoreCase = true)) {
        trimmed
    } else {
        "$prefix $trimmed"
    }
}

/**
 * Pure classification helper: a multi-step drawing turn that adds real artwork, applies a real
 * non-destructive project mutation (e.g. SET_BACKGROUND, CREATE_LAYER, SET_LAYER_PROPS), generates
 * media, or completes a bounded video review with zero errors, passing QC, and zero blocking
 * defects before requesting `stageComplete` is forward progress rather than a failed retry — so it
 * must NOT consume the stage's `maxAttempts` retry budget.
 */
internal fun isProductiveInProgressStageStep(
    directorBlockedConflict: Boolean,
    stageCompleteRequested: Boolean,
    forceQualityUpgrade: Boolean,
    elementsAddedCount: Int,
    hasGeneratedMedia: Boolean,
    execErrorCount: Int,
    qcPassedGate: Boolean,
    deterministicBlockingCount: Int,
    hasProductiveProjectMutation: Boolean = false,
    hasPendingReview: Boolean = false,
): Boolean =
    !directorBlockedConflict &&
        !stageCompleteRequested &&
        !forceQualityUpgrade &&
        (elementsAddedCount > 0 || hasGeneratedMedia || hasProductiveProjectMutation || hasPendingReview) &&
        execErrorCount == 0 &&
        qcPassedGate &&
        deterministicBlockingCount == 0

/**
 * Unified AI Script-to-Multi-Scene Animatic builder using the active [AiArtistProvider].
 */
internal fun EditorViewModel.generateUnifiedAiAnimatic(
    premise: String,
    sceneCount: Int = 3,
    generateBgs: Boolean = true,
) {
    val trimmed = premise.trim()
    if (trimmed.isEmpty() || _uiState.value.aiIsThinking) return
    val project = _uiState.value.project ?: return
    val (provider, readinessError) = resolveUnifiedAiArtistProvider()
    if (provider == null) {
        val msg = readinessError ?: "No AI provider configured."
        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + AiChatMessage(
                    role = AiChatRole.ASSISTANT,
                    text = msg,
                    isError = true,
                ),
            )
        }
        return
    }

    val userMsg = AiChatMessage(
        role = AiChatRole.USER,
        text = "Build a $sceneCount-scene animatic: $trimmed${if (generateBgs) " (with AI backgrounds)" else ""}",
    )
    _uiState.update {
        it.copy(
            aiChatMessages = it.aiChatMessages + userMsg,
            aiIsThinking = true,
            aiThinkingLabel = "Planning $sceneCount-scene animatic script...",
        )
    }

    viewModelScope.launch {
        try {
            val plan = AiRetryPolicy.executeWithPacingAndRetry(
                pacer = aiRequestPacer,
                maxRetries = AiRetryPolicy.MAX_TRANSIENT_RETRIES,
            ) {
                provider.planAnimatic(trimmed, sceneCount)
            }
            if (plan.scenes.isEmpty()) {
                throw IllegalStateException("Animatic planner returned no scenes.")
            }

            var createdCount = 0
            var generatedBgCount = 0
            val toolBlocks = mutableListOf<AiToolCallBlockItem>()
            var working = _uiState.value.project ?: project

            for ((idx, spec) in plan.scenes.withIndex()) {
                val bgColor = runCatching { android.graphics.Color.parseColor(spec.bgHex).toLong() and 0xFFFFFFFFL }
                    .getOrDefault(0xFF181C2EL)
                val transition = runCatching { SceneTransition.valueOf(spec.transitionOut) }
                    .getOrDefault(SceneTransition.CROSSFADE)

                var bgFilePath: String? = null
                if (generateBgs && spec.bgImagePrompt.isNotBlank()) {
                    _uiState.update {
                        it.copy(aiThinkingLabel = "Painting BG ${idx + 1}/${plan.scenes.size}: ${spec.name}...")
                    }
                    var bmp: Bitmap? = null
                    try {
                        bmp = AiImageStudioEngine.generateBackgroundPlate(
                            userPrompt = spec.bgImagePrompt,
                            projectAspectRatio = working.aspectRatio,
                            style = AiArtStylePreset.ANIME_CEL,
                            quality = AiImageQuality.FAST,
                        )
                        bgFilePath = withContext(Dispatchers.IO) {
                            val dir = File(getApplication<Application>().filesDir, "ai_assets").apply { mkdirs() }
                            val outFile = File(dir, "animatic_${System.currentTimeMillis()}_${idx}.png")
                            FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 92, fos) }
                            outFile.absolutePath
                        }
                        generatedBgCount++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(ARTIST_TAG, "Animatic BG ${idx + 1} failed: ${e.message}")
                    } finally {
                        bmp?.recycle()
                    }
                }

                working = working.addScene(
                    name = spec.name,
                    newFrameCount = spec.frameCount,
                    newFps = spec.fps,
                    newBackgroundColorArgb = bgColor,
                    copyBackgroundLayers = false,
                )
                val newSceneIdx = working.activeSceneIndex
                working = working.updateSceneTransition(newSceneIdx, transition, durationFrames = 5)

                val topLayerIdx = (working.layers.size - 1).coerceAtLeast(0)
                val updatedLayers = working.layers.toMutableList()
                val topLayer = updatedLayers[topLayerIdx]
                val topFrames = topLayer.frames.toMutableList()
                while (topFrames.size < working.frameCount) topFrames.add(FrameData())
                topFrames[0] = topFrames[0].copy(
                    tag = FrameTag.KEY,
                    label = spec.keyframeCue.ifBlank { "Key Pose" },
                )
                updatedLayers[topLayerIdx] = topLayer.copy(frames = topFrames)
                val withBg = if (bgFilePath != null) {
                    val bgLayer = LayerData(
                        name = "AI BG",
                        frames = List(working.frameCount) { FrameData() },
                        staticImagePath = bgFilePath,
                    )
                    listOf(bgLayer) + updatedLayers
                } else updatedLayers
                val marker = SceneMarker(
                    frameIndex = 0,
                    name = spec.narration.take(28).ifBlank { spec.name },
                    colorArgb = 0xFF00D4FFL,
                )
                working = working.copy(
                    layers = withBg,
                    sceneMarkers = listOf(marker),
                )
                createdCount++
                toolBlocks.add(
                    AiToolCallBlockItem(
                        toolName = "ADD_SCENE",
                        displayTitle = spec.name,
                        category = "Motion",
                        status = AiToolCallStatus.DONE,
                        summary = "${spec.frameCount}f · ${transition.label}",
                    )
                )
            }

            val firstNewSceneIdx = (working.totalSceneCount - createdCount).coerceAtLeast(0)
            val finalProject = working.switchToScene(firstNewSceneIdx)
            commitMutation(recordUndo = true, historyLabel = "AI Animatic") { finalProject }
            audioPlayer.prepare(finalProject.audioTrack)
            voiceoverPlayer.prepare(finalProject.voiceoverTrack)

            val summary = buildString {
                append("Built \"${plan.title}\" with $createdCount scenes")
                if (generatedBgCount > 0) append(" and $generatedBgCount AI backgrounds")
                append("!")
                if (plan.logline.isNotBlank()) append("\n${plan.logline}")
            }
            _uiState.update { st ->
                st.copy(
                    currentFrameIndex = 0,
                    activeLayerIndex = (finalProject.layers.size - 1).coerceAtLeast(0),
                    playAllScenes = true,
                    aiChatMessages = st.aiChatMessages + AiChatMessage(
                        role = AiChatRole.ASSISTANT,
                        text = summary,
                        toolBlocks = toolBlocks,
                        hasExportAction = true,
                        modelLabel = provider.capabilities.modelLabel,
                    ),
                    aiIsThinking = false,
                    aiThinkingLabel = "",
                )
            }
            persistAiChatMessages()
            showStatus("Animatic ready ($createdCount scenes)!")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(ARTIST_TAG, "Animatic generation failed", e)
            _uiState.update {
                it.copy(
                    aiChatMessages = it.aiChatMessages + AiChatMessage(
                        role = AiChatRole.ASSISTANT,
                        text = formatFriendlyAiError(e),
                        isError = true,
                    ),
                    aiIsThinking = false,
                    aiThinkingLabel = "",
                )
            }
            persistAiChatMessages()
        }
    }
}

private data class PreparedArtistStepContext(
    val task: ArtistTaskState,
    val stage: com.example.ai.artist.ArtistStage,
    val effectiveInspect: ArtistInspectionRequest,
    val inspLabel: String,
    val studioSnap: com.example.ai.artist.StudioStateSnapshot,
    val memorySummary: String,
    val stageGoal: String,
    val shouldPersistTask: Boolean,
)

private fun EditorViewModel.prepareArtistStepContext(
    task: ArtistTaskState,
    project: ProjectData,
    state: com.example.viewmodel.EditorUiState,
    frameIdx: Int,
    requestedInspect: ArtistInspectionRequest,
    extraObservation: String,
): PreparedArtistStepContext? {
    val (reconciledBefore, reconReport) = AnimationTaskManager.reconcile(task, project, state.revision.toLong())
    val updated = reconciledBefore.copy(activeFrameIndex = frameIdx)
    val stage = updated.currentStage ?: return null
    val nextActionTask = AnimationTaskManager.nextActionableTask(updated)
    // The model must see the REAL composition it produced, not an onion-skin swap.
    // Onion skin is still available on demand through INSPECT_CANVAS(mode="ONION_SKIN"),
    // and the previous-frame geometry summary is always included in the step goal.
    val effectiveInspect = requestedInspect
    val inspLabel = when (effectiveInspect.mode) {
        ArtistViewportMode.ZOOM_REGION -> "Zoom"
        ArtistViewportMode.SINGLE_LAYER -> effectiveInspect.layerName.take(8).ifBlank { "Layer" }
        ArtistViewportMode.FULL_CANVAS -> "Full"
        ArtistViewportMode.SILHOUETTE -> "Silhouette"
        ArtistViewportMode.LINE_ART -> "LineArt"
        ArtistViewportMode.COLOR_PASS -> "Color"
        ArtistViewportMode.CHARACTER_ONLY -> "Char"
        ArtistViewportMode.MOTION_PATH -> "Motion"
        ArtistViewportMode.CONTACT_SHEET -> "Sheet"
        ArtistViewportMode.LOOP_SEAM -> "Seam"
        ArtistViewportMode.ONION_SKIN -> "Onion"
    }
    val progressText = AnimationTaskManager.formatProgressLabel(updated, project)
    val readyTask = updated.copy(
        activeLayerId = nextActionTask?.layerId?.takeIf { it.isNotBlank() } ?: updated.activeLayerId,
        lastProgressLabel = progressText,
        lastOperation = "$progressText · Inspecting $inspLabel…",
        lastInspectionMode = effectiveInspect.mode,
        lastInspectionLabel = inspLabel,
    )
    val studioSnap = AiStudioInspector.buildStudioSnapshot(
        project = project,
        currentFrameIndex = frameIdx,
        activeLayerIndex = state.activeLayerIndex,
        activeTool = state.activeTool,
        brushColorArgb = state.brushColorArgb,
        brushSizeNorm = state.brushSizeNorm,
        selectedElementCount = currentSelectionIds(state).size,
        symbols = state.symbols,
        activeLayerId = nextActionTask?.layerId?.takeIf { it.isNotBlank() } ?: readyTask.activeLayerId,
        layerEntries = readyTask.layerEntries,
        aiAuthoredLayerIds = readyTask.aiAuthoredLayerIds,
        aiAuthoredElementIds = readyTask.aiAuthoredElementIds,
    )
    val memorySummary = AiArtistWorkingMemory.buildCompactSummary(readyTask)
    val directorSession = AiArtistRuntime.activeDirectorSession?.copy(task = readyTask)
    val directorLine = if (directorSession != null) {
        val (syncedSession, directive) = AiAnimationDirector.prepareNextStepDirective(
            session = directorSession,
            project = project,
            liveRevision = state.revision.toLong(),
            editorFrameIndex = frameIdx,
            editorActiveLayerId = project.layers.getOrNull(state.activeLayerIndex)?.id,
        )
        AiArtistRuntime.activeDirectorSession = syncedSession
        AiAnimationDirector.buildDirectorPromptDirective(syncedSession, directive)
    } else ""
    val stageGoal = buildString {
        append("Stage ${readyTask.activeStageIndex + 1}/${readyTask.stages.size}: ${stage.title} (layer=\"${stage.targetLayerName}\", role=${stage.layerRole.name}). Goal: ${stage.goal}")
        if (directorLine.isNotBlank()) {
            append("\n$directorLine")
        }
        if (nextActionTask != null) {
            val reqId = if (nextActionTask.layerId.isNotBlank()) "layerId=\"${nextActionTask.layerId}\"" else "create once then reuse returned layerId"
            val nextF = nextActionTask.nextIncompleteFrame?.let { "F${it + 1}" } ?: "review"
            append("\nACTIVE_TASK: \"${nextActionTask.title}\" ($reqId, status=${nextActionTask.status.name}, nextFrame=$nextF/${nextActionTask.totalPlannedFrames}). Stay on this task & layer until finished.")
        }
        if (studioSnap.previousFrameSummary.isNotBlank()) {
            append("\nCONTINUITY_REF: ${studioSnap.previousFrameSummary}")
        }
        if (extraObservation.isNotBlank()) {
            append("\nRecent feedback: $extraObservation")
        }
    }
    return PreparedArtistStepContext(
        task = readyTask,
        stage = stage,
        effectiveInspect = effectiveInspect,
        inspLabel = inspLabel,
        studioSnap = studioSnap,
        memorySummary = memorySummary,
        stageGoal = stageGoal,
        shouldPersistTask = reconReport.hasIssues || reconReport.discoveredProjectLayers.isNotEmpty(),
    )
}

private fun EditorViewModel.persistArtistTask(task: ArtistTaskState) {
    val dir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    runCatching { AiArtistWorkingMemory.save(dir, task) }
}
