package com.example.ai.artist

/**
 * Pure, checkpoint-safe state transitions for user manual overrides on AI Director stages:
 * - Accept a stage as-is and advance to the next stage
 * - Skip a stage and advance to the next stage
 * - Reassign a stuck stage to an existing or newly created layer and resume
 *
 * Preserves the task's progress high-water mark and records an explicit decision note so
 * the model respects the user's override on subsequent steps.
 */
object AiStageOverridePolicy {

    data class StageOverrideResult(
        val task: ArtistTaskState,
        val targetStage: ArtistStage,
        val completedAllStages: Boolean,
        val nextStageTitle: String?,
        val logMessage: String,
    )

    fun acceptStage(task: ArtistTaskState, stageId: String): StageOverrideResult =
        completeOrSkipStage(task = task, stageId = stageId, markCompleted = true)

    fun skipStage(task: ArtistTaskState, stageId: String): StageOverrideResult =
        completeOrSkipStage(task = task, stageId = stageId, markCompleted = false)

    fun reassignStageLayer(
        task: ArtistTaskState,
        stageId: String,
        layerId: String,
        layerName: String,
        layerOrderIndex: Int,
        projectFrameCount: Int,
    ): StageOverrideResult {
        val targetIdx = resolveStageIndex(task, stageId)
        val stage = task.stages[targetIdx]
        val preservedProgress = task.progressPercent
        val cleanName = layerName.trim().ifBlank { stage.targetLayerName }

        val updatedStages = task.stages.mapIndexed { idx, s ->
            when {
                idx == targetIdx -> s.copy(
                    targetLayerName = cleanName,
                    status = ArtistStageStatus.IN_PROGRESS,
                    attempts = 0,
                    maxAttempts = maxOf(s.maxAttempts, 20),
                    verified = false,
                    notes = "Switched to layer \"$cleanName\" by user",
                )
                else -> s
            }
        }

        val updatedAnimTasks = task.animationTasks.map { comp ->
            if (comp.id == stage.id || comp.layerName.equals(stage.targetLayerName, ignoreCase = true)) {
                comp.copy(
                    layerId = layerId,
                    layerName = cleanName,
                    status = AnimationTaskStatus.IN_PROGRESS,
                    outstandingCorrections = emptyList(),
                )
            } else {
                comp
            }
        }

        val updatedRegistry = task.layerRegistry.toMutableMap().apply {
            put(stage.targetLayerName, layerId)
            put(cleanName, layerId)
            put(stage.layerRole.name, layerId)
        }
        val updatedEntries = task.layerEntries.toMutableMap().apply {
            val prev = get(layerId)
            put(
                layerId,
                (prev ?: LayerRegistryEntry(
                    layerId = layerId,
                    name = cleanName,
                    purpose = stage.layerRole.name,
                    orderIndex = layerOrderIndex.coerceAtLeast(0),
                    taskId = stage.id,
                    frameStart = 0,
                    frameEnd = (projectFrameCount - 1).coerceAtLeast(0),
                )).copy(
                    name = cleanName,
                    taskId = stage.id,
                    status = AnimationTaskStatus.IN_PROGRESS,
                    isLocked = false,
                    isVisible = true,
                    isEditable = true,
                ),
            )
        }

        val logMsg = "Switched stage \"${stage.title}\" to layer \"$cleanName\" — resuming."
        val steering = "USER OVERRIDE: For stage \"${stage.title}\", work on layer \"$cleanName\" (id=$layerId). " +
            "Do not recreate or keep retrying the previously blocked layer."

        val updatedTask = task.copy(
            stages = updatedStages,
            activeStageIndex = targetIdx,
            animationTasks = updatedAnimTasks,
            layerRegistry = updatedRegistry,
            layerEntries = updatedEntries,
            activeLayerId = layerId,
            isPaused = false,
            isStopped = false,
            isCompleted = false,
            awaitingConfirmation = null,
            lastError = null,
            lastKnownProgressPercent = preservedProgress,
            lastOperation = logMsg,
            decisions = (task.decisions + "User reassigned \"${stage.title}\" to layer \"$cleanName\"").takeLast(12),
            pendingUserNotes = (task.pendingUserNotes + steering).takeLast(8),
        )
        return StageOverrideResult(
            task = updatedTask,
            targetStage = updatedStages[targetIdx],
            completedAllStages = false,
            nextStageTitle = stage.title,
            logMessage = logMsg,
        )
    }

    private fun completeOrSkipStage(
        task: ArtistTaskState,
        stageId: String,
        markCompleted: Boolean,
    ): StageOverrideResult {
        val targetIdx = resolveStageIndex(task, stageId)
        val stage = task.stages[targetIdx]
        val preservedProgress = task.progressPercent
        val qcSuffix = stage.lastQcScore?.let { " (QC $it/100)" }.orEmpty()
        val note = if (markCompleted) {
            "Accepted by user$qcSuffix"
        } else {
            "Skipped by user$qcSuffix"
        }
        val newStatus = if (markCompleted) ArtistStageStatus.COMPLETED else ArtistStageStatus.SKIPPED

        val updatedStages = task.stages.toMutableList()
        updatedStages[targetIdx] = stage.copy(
            status = newStatus,
            verified = markCompleted,
            notes = note,
        )

        val nextIdx = findNextPendingStageIndex(updatedStages, targetIdx)
        val completedAll = nextIdx == null
        var nextTitle: String? = null
        if (nextIdx != null) {
            val next = updatedStages[nextIdx]
            updatedStages[nextIdx] = next.copy(
                status = ArtistStageStatus.IN_PROGRESS,
                attempts = 0,
                maxAttempts = maxOf(next.maxAttempts, 20),
            )
            nextTitle = next.title
        }

        val updatedAnimTasks = AnimationTaskManager.updateTaskStatus(
            task = task,
            taskId = stage.id,
            newStatus = AnimationTaskStatus.COMPLETED,
        ).animationTasks

        val decisionText = if (markCompleted) {
            "User accepted stage \"${stage.title}\"$qcSuffix — do not redraw it."
        } else {
            "User skipped stage \"${stage.title}\"$qcSuffix — leave it as-is and move on."
        }
        val logMsg = when {
            completedAll && markCompleted -> "Accepted \"${stage.title}\" — all stages complete!"
            completedAll -> "Skipped \"${stage.title}\" — all remaining stages finished!"
            markCompleted -> "Accepted \"${stage.title}\" — moving to \"$nextTitle\"."
            else -> "Skipped \"${stage.title}\" — moving to \"$nextTitle\"."
        }

        val nextTask = task.copy(
            stages = updatedStages,
            activeStageIndex = nextIdx ?: targetIdx,
            animationTasks = updatedAnimTasks,
            isPaused = false,
            isStopped = false,
            isCompleted = completedAll,
            awaitingConfirmation = null,
            lastError = null,
            lastKnownProgressPercent = if (completedAll) 100 else maxOf(preservedProgress, task.progressPercent),
            lastOperation = logMsg,
            decisions = (task.decisions + decisionText).takeLast(12),
            pendingUserNotes = if (completedAll) {
                task.pendingUserNotes
            } else {
                (task.pendingUserNotes + "USER OVERRIDE: $decisionText Focus now on stage \"$nextTitle\".").takeLast(8)
            },
        )
        return StageOverrideResult(
            task = nextTask,
            targetStage = updatedStages[targetIdx],
            completedAllStages = completedAll,
            nextStageTitle = nextTitle,
            logMessage = logMsg,
        )
    }

    private fun resolveStageIndex(task: ArtistTaskState, stageId: String): Int {
        val byId = task.stages.indexOfFirst { it.id == stageId }
        if (byId >= 0) return byId
        return task.activeStageIndex.coerceIn(0, (task.stages.size - 1).coerceAtLeast(0))
    }

    private fun findNextPendingStageIndex(stages: List<ArtistStage>, fromIndex: Int): Int? {
        for (i in (fromIndex + 1) until stages.size) {
            if (!stages[i].status.isTerminalStage()) return i
        }
        for (i in 0 until fromIndex) {
            if (!stages[i].status.isTerminalStage()) return i
        }
        return null
    }

    private fun ArtistStageStatus.isTerminalStage(): Boolean =
        this == ArtistStageStatus.COMPLETED || this == ArtistStageStatus.SKIPPED
}
