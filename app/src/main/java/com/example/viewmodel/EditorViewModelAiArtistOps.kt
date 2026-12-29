package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.example.ai.AiChatMessage
import com.example.ai.AiChatMode
import com.example.ai.AiChatRole
import com.example.ai.AiPlanCardData
import com.example.ai.AiPlanStepItem
import com.example.ai.AiStudioMemoryManager
import com.example.ai.AiToolCallBlockItem
import com.example.ai.AiToolCallStatus
import com.example.ai.formatFriendlyAiError
import com.example.ai.isMaxTokenStop
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistProvider
import com.example.ai.artist.AiArtistRunMode
import com.example.ai.artist.AiArtistUiState
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistInspectionRequest
import com.example.ai.artist.ArtistPendingConfirmation
import com.example.ai.artist.ArtistRoutingDecision
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.CapabilityAwareArtistRouter
import com.example.ai.artist.DrawingOpResult
import com.example.ai.artist.DrawingTransaction
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.artist.ProgressiveExecutionConfig
import com.example.ai.artist.TransactionUndoHelper
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val ARTIST_TAG = "AiArtistOrchestrator"
private const val MAX_CONSECUTIVE_FAILURES = 3

/**
 * Per-ViewModel runtime controller storing the active artist coroutine job,
 * stage undo checkpoints, and pending confirmation call state.
 */
internal object AiArtistRuntime {
    var activeJob: Job? = null
    val checkpoints = ArrayDeque<ProjectData>()
    val transactions = ArrayDeque<DrawingTransaction>()
    var progressiveConfig = ProgressiveExecutionConfig(enabled = true, pacingDelayMs = 45L, maxElementsPerBatch = 1)
    var pendingConfirmedOnce: Boolean = false
    var provider: AiArtistProvider = FirebaseAiArtistProvider()
}

fun EditorViewModel.setAiArtistRunMode(mode: AiArtistRunMode) {
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(runMode = mode)) }
}

fun EditorViewModel.pauseResumeAiArtist() {
    val task = _uiState.value.aiArtistState.task ?: return
    val nextPaused = !task.isPaused
    val updated = task.copy(
        isPaused = nextPaused,
        lastOperation = if (nextPaused) "Paused by user" else "Resuming artwork…",
    )
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = updated)) }
    persistArtistTask(updated)
}

fun EditorViewModel.stopAiArtist() {
    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null
    val cur = _uiState.value.aiArtistState.task
    if (cur == null || cur.isCompleted || cur.isStopped) {
        _uiState.update { it.copy(aiArtistState = AiArtistUiState(runMode = it.aiArtistState.runMode)) }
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
            aiArtistState = it.aiArtistState.copy(
                isRunning = false,
                task = stopped,
            ),
        )
    }
    persistArtistTask(stopped)
}

fun EditorViewModel.dismissAiArtistPanel() {
    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.activeJob = null
    AiArtistRuntime.checkpoints.clear()
    AiArtistRuntime.transactions.clear()
    val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    AiArtistWorkingMemory.clear(memDir)
    _uiState.update { it.copy(aiArtistState = AiArtistUiState(runMode = it.aiArtistState.runMode)) }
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
    if (!(_uiState.value.aiArtistState.isRunning)) {
        resumeArtistLoopFromCurrentState()
    }
}

fun EditorViewModel.resolveAiArtistConfirmation(approved: Boolean) {
    val task = _uiState.value.aiArtistState.task ?: return
    AiArtistRuntime.pendingConfirmedOnce = approved
    val updated = task.copy(
        awaitingConfirmation = null,
        isPaused = false,
        lastOperation = if (approved) "Approved — applying operation…" else "Skipped destructive edit — continuing…",
        decisions = if (approved) task.decisions else task.decisions + "User skipped destructive edit on existing artwork.",
    )
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = updated)) }
    persistArtistTask(updated)
}

/**
 * Launches the autonomous Agentic AI Artist pipeline:
 * 1. Capability-aware routing (tries direct image gen if requested & available, otherwise
 *    seamlessly activates Native Studio Drawing Engine without dead-ending).
 * 2. Plans a multi-layer artistic workflow into persistent working memory.
 * 3. Runs the live Plan → Execute → Observe → Evaluate → Correct → Repeat loop.
 */
fun EditorViewModel.startAutonomousAiArtist(userRequest: String) {
    val cleanRequest = userRequest.trim()
    if (cleanRequest.isEmpty()) return
    val activeProvider = _uiState.value.aiProviderRegistry.activeProvider
    val initialProject = _uiState.value.project ?: return
    val runMode = _uiState.value.aiArtistState.runMode
    val selectedModel = _uiState.value.selectedAiModel
    val provider: AiArtistProvider = if (activeProvider.protocol == com.example.ai.AiProviderProtocol.FIREBASE_GEMINI) {
        val curProvider = AiArtistRuntime.provider
        if (curProvider is FirebaseAiArtistProvider && curProvider.selectedModelOption != selectedModel) {
            FirebaseAiArtistProvider(selectedModelOption = selectedModel).also { AiArtistRuntime.provider = it }
        } else {
            curProvider
        }
    } else {
        val keyStore = com.example.ai.AiProviderStore(getApplication())
        val apiKey = keyStore.getApiKey(activeProvider.id)
        val readinessError = com.example.ai.artist.ExternalToolCallingArtistProvider.validateProviderReady(activeProvider, apiKey)
        if (readinessError != null) {
            _uiState.update {
                it.copy(
                    aiChatMessages = it.aiChatMessages + AiChatMessage(
                        role = AiChatRole.ASSISTANT,
                        text = readinessError,
                        mode = AiChatMode.DRAW,
                        isError = true,
                        modelLabel = activeProvider.name,
                    ),
                    aiArtistState = it.aiArtistState.copy(
                        isRunning = false,
                        logFeed = (it.aiArtistState.logFeed + readinessError).takeLast(20),
                    ),
                )
            }
            showStatus(readinessError)
            return
        }
        val activeModelId = activeProvider.models.firstOrNull()?.id ?: ""
        com.example.ai.artist.ExternalToolCallingArtistProvider(
            config = activeProvider,
            modelId = activeModelId,
            apiKey = apiKey,
        ).also { AiArtistRuntime.provider = it }
    }

    AiArtistRuntime.activeJob?.cancel()
    AiArtistRuntime.checkpoints.clear()
    AiArtistRuntime.transactions.clear()
    AiArtistRuntime.pendingConfirmedOnce = false

    val seedTask = ArtistTaskState(
        originalRequest = cleanRequest,
        mainObjective = cleanRequest,
        lastOperation = "Checking model capabilities…",
        activeModelLabel = provider.capabilities.modelLabel,
    )
    _uiState.update {
        it.copy(
            aiArtistState = AiArtistUiState(
                isActive = true,
                isRunning = true,
                task = seedTask,
                runMode = runMode,
                capabilities = provider.capabilities,
                logFeed = listOf("Started: $cleanRequest"),
            ),
        )
    }

    AiArtistRuntime.activeJob = viewModelScope.launch {
        val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
        try {
            // 1. Intelligent capability-aware routing with transparent fallback!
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
                commitMutation(recordUndo = true, historyLabel = "AI Artist Direct Image") { proj ->
                    val layer = LayerData(
                        name = "AI Artwork",
                        frames = List(proj.frameCount) { FrameData(backgroundImagePath = savedPath) },
                        staticImagePath = savedPath,
                    )
                    proj.copy(layers = proj.layers + layer)
                }
                val doneTask = seedTask.copy(
                    isCompleted = true,
                    lastOperation = "Created direct AI artwork layer",
                    activeModelLabel = "Direct Image Gen",
                )
                persistArtistTask(doneTask)
                _uiState.update {
                    it.copy(
                        aiArtistState = it.aiArtistState.copy(
                            isRunning = false,
                            task = doneTask,
                            latestVisionPath = savedPath,
                        ),
                    )
                }
                return@launch
            }

            val fallbackNotice = (routing as ArtistRoutingDecision.UseNativeArtist).fallbackNotice
            var task = seedTask.copy(
                fallbackNotice = fallbackNotice,
                lastOperation = if (fallbackNotice != null) "Activating Native Studio Artist…" else "Planning multi-layer artwork…",
            )
            _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = task)) }
            persistArtistTask(task)

            // 2. Capture initial studio snapshot & canvas vision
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
            )
            val initBmp = withContext(Dispatchers.Default) {
                AiStudioInspector.renderInspectionBitmap(projNow, frameIdx, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
            }
            val initVisionPath = withContext(Dispatchers.IO) {
                AiStudioInspector.saveVisionPreview(initBmp, memDir)
            }
            _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(latestVisionPath = initVisionPath)) }

            val plan = try {
                provider.planArtwork(cleanRequest, studioSnap.toPromptText(), initBmp)
            } finally {
                if (!initBmp.isRecycled) initBmp.recycle()
            }

            val stages = plan.stages.mapIndexed { idx, st ->
                if (idx == 0) st.copy(status = ArtistStageStatus.IN_PROGRESS) else st
            }
            task = task.copy(
                mainObjective = plan.mainObjective,
                styleNotes = plan.styleNotes,
                paletteHexes = plan.paletteHexes,
                completionCriteria = plan.completionCriteria,
                stages = stages,
                activeStageIndex = 0,
                lastOperation = stages.firstOrNull()?.title ?: "Beginning artwork",
                decisions = listOf(plan.summary),
            )
            persistArtistTask(task)
            _uiState.update {
                it.copy(
                    aiArtistState = it.aiArtistState.copy(
                        task = task,
                        logFeed = (it.aiArtistState.logFeed + "Plan: ${plan.stages.size} stages").takeLast(20),
                    ),
                )
            }

            // Post user request + live pre-flight plan card into chat stream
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
            val preFlightBlock = AiToolCallBlockItem(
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
            val planMsg = AiChatMessage(
                role = AiChatRole.ASSISTANT,
                text = plan.summary.ifBlank { "Checked your canvas first — starting ${stages.size}-stage drawing plan." },
                mode = AiChatMode.DRAW,
                toolBlocks = listOf(preFlightBlock),
                planCard = planCard,
                visionPreviewPath = initVisionPath,
                modelLabel = provider.capabilities.modelLabel,
            )
            val memDirChat = File(getApplication<Application>().filesDir, "ai_chat_memory")
            val nextMem = AiStudioMemoryManager.recordTurnOutcome(
                memory = stateNow.aiMemory.copy(projectId = projNow.id),
                userPrompt = cleanRequest,
                assistantReply = planMsg.text,
                toolBlocks = listOf(preFlightBlock),
                planCard = planCard,
                currentMessages = stateNow.aiChatMessages + planMsg,
            )
            AiStudioMemoryManager.save(memDirChat, nextMem)
            _uiState.update {
                it.copy(
                    aiChatMessages = it.aiChatMessages + planMsg,
                    aiMemory = nextMem,
                )
            }

            runArtistExecutionLoop(memDir, provider)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(ARTIST_TAG, "AI Artist planning failed", e)
            val isMaxTok = e.isMaxTokenStop()
            if (isMaxTok) {
                compactAiMemoryNow(silentIfNothing = true)
            }
            val cur = _uiState.value.aiArtistState.task ?: seedTask
            val errMsg = formatFriendlyAiError(e)
            val errTask = cur.copy(
                lastError = errMsg,
                lastOperation = "Stopped after error",
                isStopped = true,
            )
            persistArtistTask(errTask)
            _uiState.update {
                it.copy(
                    aiChatMessages = it.aiChatMessages + AiChatMessage(
                        role = AiChatRole.ASSISTANT,
                        text = errMsg,
                        mode = AiChatMode.DRAW,
                        isError = true,
                        isMaxTokenError = isMaxTok,
                        canRetry = true,
                        retryPrompt = cleanRequest,
                    ),
                    aiArtistState = it.aiArtistState.copy(
                        isRunning = false,
                        task = errTask,
                    ),
                )
            }
        }
    }
}

private fun EditorViewModel.resumeArtistLoopFromCurrentState() {
    AiArtistRuntime.activeJob?.cancel()
    _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(isRunning = true)) }
    AiArtistRuntime.activeJob = viewModelScope.launch {
        val memDir = File(getApplication<Application>().filesDir, "ai_artist_memory")
        runArtistExecutionLoop(memDir, AiArtistRuntime.provider)
    }
}

private suspend fun EditorViewModel.runArtistExecutionLoop(
    memDir: File,
    provider: AiArtistProvider,
) {
    var nextInspect = ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS)
    var consecutiveFailures = 0

    while (true) {
        var task = _uiState.value.aiArtistState.task ?: break
        if (task.isStopped || task.isCompleted) break

        // Wait cleanly while paused or awaiting user confirmation.
        while (task.isPaused || task.awaitingConfirmation != null) {
            delay(250L)
            task = _uiState.value.aiArtistState.task ?: return
            if (task.isStopped || task.isCompleted) return
        }

        if (task.iterationCount >= task.maxIterations) {
            val haltedTask = task.copy(
                isCompleted = false,
                isPaused = true,
                lastOperation = "Manual review required — reached iteration limit with unfinished stages.",
                stages = task.stages.map {
                    if (it.status == ArtistStageStatus.IN_PROGRESS || it.status == ArtistStageStatus.PENDING || it.status == ArtistStageStatus.NEEDS_REVISION) {
                        it.copy(
                            status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                            notes = it.notes.ifBlank { "Stopped at iteration limit (${task.maxIterations}) — review required." },
                        )
                    } else it
                },
            )
            persistArtistTask(haltedTask)
            _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(isRunning = false, task = haltedTask)) }
            showStatus("AI Artist paused for manual review (iteration limit reached before all stages passed QC).")
            break
        }

        val stBefore = _uiState.value
        val projBefore = stBefore.project ?: break
        val frameIdx = stBefore.currentFrameIndex.coerceIn(0, (projBefore.frameCount - 1).coerceAtLeast(0))
        val stage = task.currentStage ?: break

        val inspLabel = when (nextInspect.mode) {
            ArtistViewportMode.ZOOM_REGION -> "Zoom"
            ArtistViewportMode.SINGLE_LAYER -> nextInspect.layerName.take(8).ifBlank { "Layer" }
            ArtistViewportMode.FULL_CANVAS -> "Full"
            ArtistViewportMode.SILHOUETTE -> "Silhouette"
            ArtistViewportMode.MOTION_PATH -> "Motion"
            ArtistViewportMode.CONTACT_SHEET -> "Sheet"
            ArtistViewportMode.LOOP_SEAM -> "Seam"
        }

        // 3. Observe current live canvas
        val beforeBmp = withContext(Dispatchers.Default) {
            AiStudioInspector.renderInspectionBitmap(projBefore, frameIdx, nextInspect)
        }
        val visionPath = withContext(Dispatchers.IO) {
            AiStudioInspector.saveVisionPreview(beforeBmp, memDir)
        }
        task = task.copy(
            lastOperation = "Inspecting $inspLabel & executing \"${stage.title}\"…",
            lastInspectionMode = nextInspect.mode,
            lastInspectionLabel = inspLabel,
        )
        _uiState.update {
            it.copy(
                aiArtistState = it.aiArtistState.copy(
                    task = task,
                    latestVisionPath = visionPath,
                ),
            )
        }

        val studioSnap = AiStudioInspector.buildStudioSnapshot(
            project = projBefore,
            currentFrameIndex = frameIdx,
            activeLayerIndex = stBefore.activeLayerIndex,
            activeTool = stBefore.activeTool,
            brushColorArgb = stBefore.brushColorArgb,
            brushSizeNorm = stBefore.brushSizeNorm,
            selectedElementCount = currentSelectionIds(stBefore).size,
            symbols = stBefore.symbols,
        )
        val memorySummary = AiArtistWorkingMemory.buildCompactSummary(task)
        val stageGoal = "Stage ${task.activeStageIndex + 1}/${task.stages.size}: ${stage.title} (layer=\"${stage.targetLayerName}\", role=${stage.layerRole.name}). Goal: ${stage.goal}"

        // 4. Ask vision-capable artist model for critique + native tool calls
        val stepResp = try {
            provider.executeArtistStep(memorySummary, studioSnap.toPromptText(), beforeBmp, stageGoal)
        } catch (e: CancellationException) {
            beforeBmp.recycle()
            throw e
        } catch (e: Exception) {
            beforeBmp.recycle()
            consecutiveFailures++
            Log.w(ARTIST_TAG, "Artist step error ($consecutiveFailures/$MAX_CONSECUTIVE_FAILURES)", e)
            val errMsg = e.localizedMessage?.ifBlank { null } ?: "Temporary AI error"
            if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                val failTask = task.copy(
                    lastError = errMsg,
                    lastOperation = "Paused after repeated errors — tap Resume to retry",
                    isPaused = true,
                    recoveryAttempts = task.recoveryAttempts + 1,
                )
                persistArtistTask(failTask)
                _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = failTask)) }
                consecutiveFailures = 0
                continue
            }
            task = task.copy(
                lastError = "Recovering: $errMsg",
                recoveryAttempts = task.recoveryAttempts + 1,
            )
            persistArtistTask(task)
            _uiState.update { it.copy(aiArtistState = it.aiArtistState.copy(task = task)) }
            delay(1500L)
            continue
        }
        consecutiveFailures = 0

        // Checkpoint before executing mutations on the real document (named reversible transaction).
        val latestProj = _uiState.value.project ?: projBefore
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

        var workingProj = latestProj
        var workingTask = task
        var workingActiveLayer = _uiState.value.activeLayerIndex
        var totalElementsAdded = 0
        var totalSkipped = 0
        val aggApplied = mutableListOf<String>()
        val aggErrors = mutableListOf<String>()
        val aggNewSymbols = mutableListOf<com.example.data.model.SymbolItem>()
        val aggOpResults = mutableListOf<DrawingOpResult>()
        val aggCreatedLayers = mutableSetOf<String>()
        val aggCreatedEls = mutableSetOf<String>()
        val aggAffectedLayers = mutableSetOf<String>()
        val aggAffectedFrames = mutableSetOf<Int>()
        var aggPendingConfirm: ArtistPendingConfirmation? = null
        var aggNewPalette: Pair<String, List<Long>>? = null
        var aggNextInspect: ArtistInspectionRequest? = null
        var aggJumpFrame: Int? = null
        var aggUndo = false
        var aggExport: String? = null

        for ((callIdx, singleCall) in expandedCalls.withIndex()) {
            // Honor pause/stop/takeover live between progressive strokes!
            var curTaskCheck = _uiState.value.aiArtistState.task ?: break
            while (curTaskCheck.isPaused && !curTaskCheck.isStopped) {
                delay(180L)
                curTaskCheck = _uiState.value.aiArtistState.task ?: break
            }
            if (curTaskCheck.isStopped) break

            val stepExec = withContext(Dispatchers.Default) {
                AiArtistNativeToolExecutor.executeBatch(
                    initialProject = workingProj,
                    initialTask = workingTask,
                    frameIndex = frameIdx,
                    initialActiveLayerIndex = workingActiveLayer,
                    calls = listOf(singleCall),
                    userConfirmedDestructive = confirmApproved,
                    availableSymbols = _uiState.value.symbols,
                )
            }
            workingProj = stepExec.updatedProject
            workingTask = stepExec.updatedTask
            workingActiveLayer = stepExec.activeLayerIndex
            totalElementsAdded += stepExec.elementsAddedCount
            totalSkipped += stepExec.skippedDuplicates
            aggApplied.addAll(stepExec.appliedOps)
            aggErrors.addAll(stepExec.errors)
            aggNewSymbols.addAll(stepExec.newSymbols)
            aggOpResults.addAll(stepExec.opResults)
            aggCreatedLayers.addAll(stepExec.createdLayerIds)
            aggCreatedEls.addAll(stepExec.createdElementIds)
            aggAffectedLayers.addAll(stepExec.affectedLayerIds)
            aggAffectedFrames.addAll(stepExec.affectedFrameIndices)
            if (stepExec.newPalette != null) aggNewPalette = stepExec.newPalette
            if (stepExec.nextInspection != null) aggNextInspect = stepExec.nextInspection
            if (stepExec.requestedJumpToFrame != null) aggJumpFrame = stepExec.requestedJumpToFrame
            if (stepExec.requestedUndo) aggUndo = true
            if (stepExec.requestedExportFormat != null) aggExport = stepExec.requestedExportFormat
            if (stepExec.pendingConfirmation != null) {
                aggPendingConfirm = stepExec.pendingConfirmation
                break
            }

            // Stream each progressive stroke straight onto the live canvas!
            if (expandedCalls.size > 1 && !stepExec.requestedUndo && stepExec.elementsAddedCount > 0) {
                val activeLayerName = workingProj.layers.getOrNull(workingActiveLayer)?.name ?: stage.targetLayerName
                commitMutation(recordUndo = (callIdx == 0), historyLabel = "AI: ${stage.title}") { workingProj }
                _uiState.update {
                    it.copy(
                        activeLayerIndex = workingActiveLayer.coerceIn(0, (workingProj.layers.size - 1).coerceAtLeast(0)),
                        aiArtistState = it.aiArtistState.copy(
                            task = workingTask.copy(
                                lastOperation = "Drawing on \"$activeLayerName\" (${callIdx + 1}/${expandedCalls.size})…",
                            ),
                        ),
                    )
                }
                if (progressiveCfg.pacingDelayMs > 0L) delay(progressiveCfg.pacingDelayMs)
            }
        }

        val exec = com.example.ai.artist.NativeArtistExecOutcome(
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
        )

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
            // Commit final snapshot if not already streamed as single-element commits
            if (expandedCalls.size <= 1 || exec.elementsAddedCount == 0) {
                commitMutation(recordUndo = true, historyLabel = "AI: ${stage.title}") { exec.updatedProject }
            } else {
                commitMutation(recordUndo = false, historyLabel = "AI: ${stage.title}") { exec.updatedProject }
            }
            _uiState.update {
                it.copy(activeLayerIndex = exec.activeLayerIndex.coerceIn(0, (exec.updatedProject.layers.size - 1).coerceAtLeast(0)))
            }
        }

        // Apply self-correction undo if the AI judged its prior step counterproductive.
        if (exec.requestedUndo) {
            undoLastAiArtistStep()
        }
        exec.requestedJumpToFrame?.let { jf ->
            selectFrame(jf.coerceIn(0, (exec.updatedProject.frameCount - 1).coerceAtLeast(0)))
        }
        if (exec.newSymbols.isNotEmpty()) {
            val updatedSymbols = exec.newSymbols + _uiState.value.symbols
            repository.saveSymbols(updatedSymbols)
            _uiState.update { it.copy(symbols = updatedSymbols) }
        }
        exec.newPalette?.let { (palName, colors) ->
            savePaletteSet(palName, colors)
            applyPaletteSet(colors)
        }
        exec.requestedExportFormat?.let { fmt ->
            val targetFormat = when (fmt.uppercase()) {
                "GIF" -> com.example.data.model.ExportFormat.GIF
                "SPRITE_SHEET", "PNG" -> com.example.data.model.ExportFormat.SPRITE_SHEET
                "TIMELAPSE" -> com.example.data.model.ExportFormat.TIMELAPSE
                else -> com.example.data.model.ExportFormat.MP4
            }
            exportAnimationImpl(
                format = targetFormat,
                resolution = com.example.data.model.ExportResolution.HD_720,
                fps = exec.updatedProject.fps.coerceIn(6, 30),
                loopCount = 0,
            )
        }

        // 5. Verify actual canvas pixel change after drawing
        val afterBmp = withContext(Dispatchers.Default) {
            AiStudioInspector.renderInspectionBitmap(exec.updatedProject, frameIdx, ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS))
        }
        val changeRatio = AiStudioInspector.computeChangeRatio(beforeBmp, afterBmp)
        val afterVisionPath = withContext(Dispatchers.IO) {
            AiStudioInspector.saveVisionPreview(afterBmp, memDir)
        }
        beforeBmp.recycle()
        afterBmp.recycle()

        // 6. Update persistent working memory & advance stages honestly
        var nextTask = exec.updatedTask
        val updatedStages = nextTask.stages.toMutableList()
        val curIdx = nextTask.activeStageIndex.coerceIn(0, (updatedStages.size - 1).coerceAtLeast(0))
        val curStage = updatedStages[curIdx]
        val nextAttempts = curStage.attempts + 1

        // P0.5 unbypassable verification gate: fresh QC run tied to current document revision
        val currentDocRevision = _uiState.value.revision.toLong()
        val qcReport = com.example.engine.AnimationQcEngine.evaluateProject(exec.updatedProject, frameIdx)
        val qcMessages = qcReport.findings.take(4).map { "[QC ${it.category.label}] ${it.message}" }

        val gate = com.example.ai.artist.AiQcGatePolicy.evaluateStageGate(
            stage = curStage,
            nextAttempts = nextAttempts,
            stageCompleteRequested = stepResp.stageComplete,
            mutated = mutated,
            qcReport = qcReport,
            qcDocumentRevision = currentDocRevision,
            currentDocumentRevision = currentDocRevision,
        )

        var nextStageIdx = curIdx
        var finished = false
        var pauseForManualReview = false
        if (gate.canAdvance) {
            updatedStages[curIdx] = curStage.copy(
                status = ArtistStageStatus.COMPLETED,
                attempts = nextAttempts,
                verified = qcReport.passedGate && (changeRatio > 0.002f || curStage.verified || exec.elementsAddedCount > 0),
                notes = stepResp.correctionsNote.ifBlank { "QC ${qcReport.score}/100 · ${stepResp.observation.take(52)}" },
            )
            if (curIdx < updatedStages.lastIndex) {
                nextStageIdx = curIdx + 1
                updatedStages[nextStageIdx] = updatedStages[nextStageIdx].copy(status = ArtistStageStatus.IN_PROGRESS)
            } else if (com.example.ai.artist.AiQcGatePolicy.canFinalizeTask(updatedStages, qcReport, currentDocRevision, currentDocRevision)) {
                finished = true
            }
        } else {
            updatedStages[curIdx] = curStage.copy(
                status = gate.nextStatus,
                attempts = nextAttempts,
                verified = false,
                notes = gate.reason.take(96),
            )
            if (gate.requireManualReview) {
                pauseForManualReview = true
            }
        }
        val canAdvanceStage = gate.canAdvance

        val pendingConfirm: ArtistPendingConfirmation? = exec.pendingConfirmation
        val opSummary = when {
            pauseForManualReview -> "Manual review required: ${gate.reason}"
            pendingConfirm != null -> "Awaiting approval: ${pendingConfirm.title}"
            exec.appliedOps.isNotEmpty() -> exec.appliedOps.joinToString(" · ")
            else -> stepResp.observation.take(80).ifBlank { "Evaluating canvas…" }
        }

        nextTask = nextTask.copy(
            stages = updatedStages,
            activeStageIndex = nextStageIdx,
            iterationCount = nextTask.iterationCount + 1,
            activeModelLabel = stepResp.modelLabel.ifBlank { nextTask.activeModelLabel },
            lastOperation = opSummary,
            lastCritique = stepResp.critique,
            lastError = if (pauseForManualReview) gate.reason else exec.errors.firstOrNull(),
            pendingUserNotes = emptyList(), // consumed in this step
            decisions = (nextTask.decisions + listOfNotNull(stepResp.decisionNote.takeIf { it.isNotBlank() })).takeLast(12),
            identifiedIssues = (if (stepResp.detectedIssues.isNotEmpty()) stepResp.detectedIssues else nextTask.identifiedIssues)
                .plus(qcMessages)
                .distinct()
                .takeLast(8),
            correctionsApplied = (nextTask.correctionsApplied + listOfNotNull(stepResp.correctionsNote.takeIf { it.isNotBlank() })).takeLast(12),
            lastQcDocumentRevision = currentDocRevision,
            awaitingConfirmation = pendingConfirm,
            isPaused = pauseForManualReview || nextTask.isPaused,
            isCompleted = finished,
        )

        persistArtistTask(nextTask)

        // Post live step tool-call blocks + vision preview into chat so users see every tool call!
        val stepToolBlocks = buildList {
            stepResp.toolCalls.forEachIndexed { idx, call ->
                val opText = exec.appliedOps.getOrNull(idx).orEmpty()
                val errText = exec.errors.firstOrNull().takeIf { opText.isBlank() && idx == 0 }
                val isSkipped = exec.pendingConfirmation != null && idx == stepResp.toolCalls.lastIndex
                add(
                    AiToolCallBlockItem(
                        toolName = call.tool.name,
                        displayTitle = call.tool.name.lowercase().split("_").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } },
                        category = when {
                            call.tool.name.contains("LAYER") || call.tool.name.contains("BACKGROUND") -> "Layer"
                            call.tool.name.contains("DRAW") || call.tool.name.contains("CEL") -> "Draw"
                            call.tool.name.contains("FX") || call.tool.name.contains("PARTICLE") || call.tool.name.contains("BURST") || call.tool.name.contains("TRANSITION") -> "FX"
                            call.tool.name.contains("INSPECT") -> "Vision"
                            call.tool.name.contains("ASSET") || call.tool.name.contains("SYMBOL") -> "Asset"
                            call.tool.name.contains("SCENE") || call.tool.name.contains("FRAME") || call.tool.name.contains("TWEEN") || call.tool.name.contains("KEYFRAME") || call.tool.name.contains("RIG") -> "Motion"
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
        val stepChatMsg = AiChatMessage(
            role = AiChatRole.ASSISTANT,
            text = buildString {
                append("Stage ${curIdx + 1}/${updatedStages.size}: ${curStage.title}")
                if (stepResp.observation.isNotBlank()) append(" — ${stepResp.observation.take(180)}")
                if (stepResp.correctionsNote.isNotBlank()) append("\nFix: ${stepResp.correctionsNote.take(120)}")
            },
            mode = AiChatMode.DRAW,
            toolBlocks = stepToolBlocks,
            visionPreviewPath = afterVisionPath,
            modelLabel = nextTask.activeModelLabel,
            hasExportAction = finished,
        )
        val memDirChat = File(getApplication<Application>().filesDir, "ai_chat_memory")
        val updatedChatMemory = AiStudioMemoryManager.recordTurnOutcome(
            memory = _uiState.value.aiMemory.copy(projectId = exec.updatedProject.id),
            userPrompt = nextTask.mainObjective,
            assistantReply = stepChatMsg.text,
            toolBlocks = stepToolBlocks,
            extraAchieved = if (canAdvanceStage) listOf("Completed stage: ${curStage.title}") else emptyList(),
            extraNextSteps = if (!finished && nextStageIdx < updatedStages.size) listOf("Next: ${updatedStages[nextStageIdx].title}") else emptyList(),
            extraDecisions = listOfNotNull(stepResp.decisionNote.takeIf { it.isNotBlank() }),
            extraIssues = exec.errors,
            currentMessages = _uiState.value.aiChatMessages + stepChatMsg,
        )
        AiStudioMemoryManager.save(memDirChat, updatedChatMemory)

        _uiState.update {
            it.copy(
                aiChatMessages = it.aiChatMessages + stepChatMsg,
                aiMemory = updatedChatMemory,
                aiArtistState = it.aiArtistState.copy(
                    isRunning = !finished,
                    task = nextTask,
                    latestVisionPath = afterVisionPath,
                    logFeed = (it.aiArtistState.logFeed + opSummary).takeLast(20),
                ),
            )
        }

        nextInspect = stepResp.nextInspection ?: exec.nextInspection ?: ArtistInspectionRequest(ArtistViewportMode.FULL_CANVAS)

        if (finished) {
            showStatus("AI Artist completed \"${nextTask.mainObjective.take(28)}\"!")
            break
        }
        // Small breather so the user can visibly watch each stage render on the canvas.
        delay(220L)
    }
}

private fun EditorViewModel.persistArtistTask(task: ArtistTaskState) {
    val dir = File(getApplication<Application>().filesDir, "ai_artist_memory")
    runCatching { AiArtistWorkingMemory.save(dir, task) }
}
