package com.example.ai.artist.director

import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.ArtistTaskState
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic Layer Manager facade over [ProjectData] + [AnimationTaskManager].
 * Enforces stable [LayerData.id] identity, deterministic reuse, and AI ownership checks.
 */
object AiLayerManager {

    fun findExistingLayer(
        project: ProjectData,
        task: ArtistTaskState,
        purpose: String = "",
        characterId: String = "",
        sceneId: String = "",
        taskId: String = "",
        layerName: String = "",
        layerId: String = "",
    ): LayerData? {
        // 1. Direct explicit layer ID
        if (layerId.isNotBlank()) {
            project.layers.firstOrNull { it.id == layerId.trim() }?.let { return it }
        }
        // 2. TaskId bound layer
        if (taskId.isNotBlank()) {
            task.animationTasks.firstOrNull { it.id == taskId }?.layerId?.takeIf { it.isNotBlank() }?.let { boundId ->
                project.layers.firstOrNull { it.id == boundId }?.let { return it }
            }
            task.layerEntries.values.firstOrNull { it.taskId == taskId }?.let { entry ->
                project.layers.firstOrNull { it.id == entry.layerId }?.let { return it }
            }
        }
        // 3. Delegate to AnimationTaskManager's strict multi-tier reuse resolver
        return AnimationTaskManager.findReusableLayer(
            project = project,
            task = task,
            requestedLayerId = layerId,
            requestedName = layerName,
            purpose = purpose,
            characterOrObject = characterId,
        )
    }

    fun getLayerById(project: ProjectData, layerId: String): LayerData? =
        if (layerId.isBlank()) null else project.layers.firstOrNull { it.id == layerId }

    fun selectLayerById(project: ProjectData, layerId: String): Int? =
        if (layerId.isBlank()) null else project.layers.indexOfFirst { it.id == layerId }.takeIf { it >= 0 }

    fun isAiOwned(task: ArtistTaskState, layerId: String): Boolean =
        layerId in task.aiAuthoredLayerIds
}

/**
 * Coordinates frame, cel, keyframe, layer, and scene addressing explicitly.
 * Never relies on implicit UI-selected layer state or confuses a new frame with a new layer.
 */
object AiFrameManager {

    data class CelTarget(
        val sceneId: String,
        val layerId: String,
        val layerIndex: Int,
        val layerName: String,
        val frameIndex: Int,
        val frame: FrameData,
    )

    fun resolveLayerAndCel(
        project: ProjectData,
        layerId: String,
        frameIndex: Int,
        sceneId: String = "scene_001",
    ): CelTarget? {
        val li = project.layers.indexOfFirst { it.id == layerId }
        if (li < 0) return null
        val layer = project.layers[li]
        val maxF = (project.frameCount - 1).coerceAtLeast(0)
        val fi = frameIndex.coerceIn(0, maxF)
        val frame = layer.frames.getOrNull(fi) ?: return null
        return CelTarget(
            sceneId = sceneId,
            layerId = layer.id,
            layerIndex = li,
            layerName = layer.name,
            frameIndex = fi,
            frame = frame,
        )
    }

    /**
     * Ensures [layer] has at least [frameCount] cels (padding empty trailing frames if needed)
     * without ever creating a duplicate layer.
     */
    fun ensureCelExists(project: ProjectData, layerId: String, targetFrameIndex: Int): ProjectData {
        val li = project.layers.indexOfFirst { it.id == layerId }
        if (li < 0) return project
        val layer = project.layers[li]
        if (targetFrameIndex < layer.frames.size && targetFrameIndex < project.frameCount) return project
        val neededFrames = max(project.frameCount, targetFrameIndex + 1)
        val updatedLayers = project.layers.map { l ->
            if (l.frames.size >= neededFrames) l
            else l.copy(frames = l.frames + List(neededFrames - l.frames.size) { FrameData() })
        }
        return project.copy(frameCount = neededFrames, layers = updatedLayers)
    }

    fun getFrameContents(
        project: ProjectData,
        layerId: String,
        frameIndex: Int,
        sceneId: String = "scene_001",
    ): FrameContentsSummary? {
        val target = resolveLayerAndCel(project, layerId, frameIndex, sceneId) ?: return null
        val f = target.frame
        val visible = f.elements.filter { !it.isHidden && !it.isEraser && it.points.isNotEmpty() }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var sumX = 0f
        var sumY = 0f
        var ptCount = 0
        val colorCounts = linkedMapOf<String, Int>()
        visible.forEach { el ->
            val primaryColor = el.fillColorArgb ?: el.colorArgb
            val hex = String.format(Locale.ROOT, "#%06X", 0xFFFFFF and primaryColor.toInt())
            colorCounts[hex] = (colorCounts[hex] ?: 0) + 1
            el.points.forEach { p ->
                val x = p.x * f.transform.scaleX + f.transform.offsetX
                val y = p.y * f.transform.scaleY + f.transform.offsetY
                minX = min(minX, x)
                maxX = max(maxX, x)
                minY = min(minY, y)
                maxY = max(maxY, y)
                sumX += x
                sumY += y
                ptCount++
            }
        }
        val dominantColors = colorCounts.entries.sortedByDescending { it.value }.take(4).map { it.key }
        val labels = visible.mapNotNull { it.label?.takeIf(String::isNotBlank) ?: it.partId?.takeIf(String::isNotBlank) }.distinct().take(12)
        return FrameContentsSummary(
            sceneId = target.sceneId,
            layerId = target.layerId,
            layerName = target.layerName,
            frameIndex = target.frameIndex,
            tag = f.tag,
            label = f.label,
            elementCount = visible.size,
            hasBackgroundImage = !f.backgroundImagePath.isNullOrBlank(),
            elementLabels = labels,
            centroidX = if (ptCount > 0) sumX / ptCount else null,
            centroidY = if (ptCount > 0) sumY / ptCount else null,
            bboxWidth = if (ptCount > 0) (maxX - minX).coerceAtLeast(0f) else null,
            bboxHeight = if (ptCount > 0) (maxY - minY).coerceAtLeast(0f) else null,
            dominantColorsHex = dominantColors,
        )
    }

    fun getKeyframeIndices(layer: LayerData): List<Int> =
        layer.frames.mapIndexedNotNull { idx, f -> if (f.tag == FrameTag.KEY) idx else null }

    fun verifyFrameChange(
        beforeProject: ProjectData,
        afterProject: ProjectData,
        layerId: String,
        frameIndex: Int,
        intent: DirectorOperationIntent,
        pixelChangeRatio: Float = 0f,
        resultingRevision: Long = 0L,
    ): VerificationResult {
        val beforeFrame = getFrameContents(beforeProject, layerId, frameIndex, intent.sceneId)
        val afterFrame = getFrameContents(afterProject, layerId, frameIndex, intent.sceneId)
        val beforeIds = beforeProject.layers.firstOrNull { it.id == layerId }
            ?.frames?.getOrNull(frameIndex)?.elements?.map { it.id }?.toSet().orEmpty()
        val afterIds = afterProject.layers.firstOrNull { it.id == layerId }
            ?.frames?.getOrNull(frameIndex)?.elements?.map { it.id }?.toSet().orEmpty()
        val createdIds = afterIds - beforeIds
        val beforeCount = beforeFrame?.elementCount ?: 0
        val afterCount = afterFrame?.elementCount ?: 0
        val frameMutated = createdIds.isNotEmpty() || beforeCount != afterCount || pixelChangeRatio > 0.001f ||
            beforeProject.layers.firstOrNull { it.id == layerId }?.frames?.getOrNull(frameIndex) !=
            afterProject.layers.firstOrNull { it.id == layerId }?.frames?.getOrNull(frameIndex)
        val verified = afterFrame != null && (frameMutated || intent.toolCall.layerId.isBlank() || createdIds.isNotEmpty())
        val phase = when {
            afterFrame == null -> OperationPhase.FAILED
            frameMutated -> OperationPhase.VERIFIED
            else -> OperationPhase.PARTIAL
        }
        val discrepancy = when {
            afterFrame == null -> "Target layer $layerId or frame F${frameIndex + 1} missing after execution."
            !frameMutated -> "No visible change detected on \"$layerId\" F${frameIndex + 1}."
            else -> ""
        }
        return VerificationResult(
            operationId = intent.operationId,
            phase = phase,
            intendedSummary = intent.description,
            executed = true,
            verified = verified && frameMutated,
            targetLayerId = layerId,
            targetFrameIndex = frameIndex,
            beforeElementCount = beforeCount,
            afterElementCount = afterCount,
            pixelChangeRatio = pixelChangeRatio,
            createdObjectIds = createdIds,
            resultingRevision = resultingRevision,
            discrepancyNote = discrepancy,
        )
    }
}

/**
 * Real-state workspace awareness interface giving the AI Animation Director and Native AI Artist
 * authoritative visibility into the live editor document, timeline, layers, revisions, and progress.
 */
object AiWorkspaceAwareness {

    fun getAnimationWorkspaceState(
        project: ProjectData,
        task: ArtistTaskState?,
        plan: AnimationPlan?,
        currentFrameIndex: Int,
        activeLayerIndex: Int,
        projectRevision: Long,
        completionStatus: DirectorCompletionStatus = DirectorCompletionStatus.IN_PROGRESS,
    ): WorkspaceSnapshot {
        val maxFrame = (project.frameCount - 1).coerceAtLeast(0)
        val safeFrame = currentFrameIndex.coerceIn(0, maxFrame)
        val safeLayerIdx = activeLayerIndex.coerceIn(0, (project.layers.size - 1).coerceAtLeast(0))
        val aiOwned = task?.aiAuthoredLayerIds.orEmpty()
        val entries = project.layers.mapIndexed { idx, l ->
            val pop = AnimationTaskManager.populatedFrameIndices(l).sorted()
            val purpose = task?.layerEntries?.get(l.id)?.purpose?.takeIf { it.isNotBlank() }
                ?: AnimationTaskManager.inferPurpose(l.name)
            val totalEls = l.frames.sumOf { f -> f.elements.count { !it.isHidden && !it.isEraser } }
            LayerWorkspaceEntry(
                layerId = l.id,
                name = l.name,
                orderIndex = idx,
                purpose = purpose,
                isVisible = l.isVisible,
                isLocked = l.isLocked,
                isBackgroundFill = l.isBackgroundFill,
                populatedFrames = pop,
                keyframeIndices = AiFrameManager.getKeyframeIndices(l),
                totalElementsAcrossFrames = totalEls,
                aiOwned = l.id in aiOwned,
            )
        }
        val activeComp = task?.let(AnimationTaskManager::nextActionableTask)
        val completedFrames = activeComp?.completedFrames
            ?: project.layers.getOrNull(safeLayerIdx)?.let(AnimationTaskManager::populatedFrameIndices).orEmpty()
        val allRange = (0..maxFrame).toSet()
        val pendingFrames = allRange - completedFrames
        val completedComps = plan?.components?.filter {
            it.status == DirectorCompletionStatus.ACCEPTED || it.status == DirectorCompletionStatus.VISUALLY_REVIEWED
        }?.map { it.title }
            ?: task?.animationTasks?.filter { it.status == com.example.ai.artist.AnimationTaskStatus.COMPLETED }?.map { it.title }.orEmpty()
        val pendingComps = plan?.components?.filter {
            it.status != DirectorCompletionStatus.ACCEPTED && it.status != DirectorCompletionStatus.VISUALLY_REVIEWED
        }?.map { it.title }
            ?: task?.animationTasks?.filter { it.status != com.example.ai.artist.AnimationTaskStatus.COMPLETED }?.map { it.title }.orEmpty()

        return WorkspaceSnapshot(
            projectId = project.id,
            projectTitle = project.title,
            projectRevision = projectRevision,
            sceneId = "scene_${String.format(Locale.ROOT, "%03d", project.activeSceneIndex + 1)}",
            sceneIndex = project.activeSceneIndex,
            sceneName = project.activeSceneName,
            currentFrameIndex = safeFrame,
            frameCount = project.frameCount,
            fps = project.fps,
            activeLayerId = project.layers.getOrNull(safeLayerIdx)?.id,
            activeLayerIndex = safeLayerIdx,
            layers = entries,
            onionSkinEnabled = project.onionSkin.enabled,
            onionSkinPrevFrames = project.onionSkin.prevFrames,
            onionSkinNextFrames = project.onionSkin.nextFrames,
            onionSkinOpacity = project.onionSkin.opacity,
            activeTaskId = task?.taskId,
            activeComponentId = activeComp?.id,
            completionStatus = completionStatus,
            completedFrames = completedFrames,
            pendingFrames = pendingFrames,
            completedComponents = completedComps,
            pendingComponents = pendingComps,
            outstandingErrors = listOfNotNull(task?.lastError?.takeIf { it.isNotBlank() }),
        )
    }

    fun getProjectRevision(task: ArtistTaskState?, currentRevision: Long): Long =
        max(currentRevision, task?.projectRevision ?: 0L)

    fun detectRevisionConflict(
        expectedRevision: Long,
        currentRevision: Long,
        targetLayerId: String,
        project: ProjectData,
    ): DirectorError? {
        if (targetLayerId.isNotBlank() && project.layers.none { it.id == targetLayerId }) {
            return DirectorError(
                code = "LAYER_MISSING",
                message = "Target layer $targetLayerId no longer exists in the project.",
                recoverable = true,
                relatedLayerId = targetLayerId,
            )
        }
        val layer = project.layers.firstOrNull { it.id == targetLayerId }
        if (layer != null && layer.isLocked) {
            return DirectorError(
                code = "LAYER_LOCKED",
                message = "Target layer \"${layer.name}\" is locked by the user.",
                recoverable = true,
                relatedLayerId = layer.id,
            )
        }
        if (expectedRevision > 0L && currentRevision > expectedRevision) {
            return DirectorError(
                code = "STALE_REVISION",
                message = "Project changed since planning (expected rev $expectedRevision, live rev $currentRevision). Reconciling before applying.",
                recoverable = true,
                relatedLayerId = targetLayerId,
            )
        }
        return null
    }

    fun getAnimationProgress(
        task: ArtistTaskState,
        plan: AnimationPlan?,
        project: ProjectData,
        status: DirectorCompletionStatus,
    ): DirectorProgressReport {
        val comps = plan?.components.orEmpty()
        val activeComp = task.let(AnimationTaskManager::nextActionableTask)
        val activePlanComp = plan?.let { AiAnimationPlanner.getRunnableComponents(it).firstOrNull() }
        val activeLayerId = activeComp?.layerId?.takeIf { it.isNotBlank() } ?: task.activeLayerId.orEmpty()
        val activeLayerName = project.layers.firstOrNull { it.id == activeLayerId }?.name
            ?: activePlanComp?.targetLayerName
            ?: activeComp?.layerName
            ?: "Layer"
        val totalFrames = activePlanComp?.totalFrames ?: activeComp?.totalPlannedFrames ?: project.frameCount.coerceAtLeast(1)
        val doneFrames = activeComp?.completedFrameCount
            ?: project.layers.firstOrNull { it.id == activeLayerId }?.let { AnimationTaskManager.populatedFrameIndices(it).size }
            ?: 0
        val currentF = activeComp?.nextIncompleteFrame ?: task.activeFrameIndex
        val totalComps = if (comps.isNotEmpty()) comps.size else task.animationTasks.size
        val doneComps = if (comps.isNotEmpty()) {
            comps.count { it.status == DirectorCompletionStatus.ACCEPTED || it.status == DirectorCompletionStatus.VISUALLY_REVIEWED }
        } else {
            task.animationTasks.count { it.status == com.example.ai.artist.AnimationTaskStatus.COMPLETED }
        }
        val pct = if (status == DirectorCompletionStatus.ACCEPTED) 100 else {
            val compPart = if (totalComps > 0) doneComps.toFloat() / totalComps.toFloat() else 0f
            val framePart = if (totalComps > 0 && totalFrames > 0) (doneFrames.toFloat() / totalFrames.toFloat()) / totalComps.toFloat() else 0f
            ((compPart + framePart) * 100f).toInt().coerceIn(0, 99)
        }
        val actionLabel = when (status) {
            DirectorCompletionStatus.ACCEPTED -> "Accepted — animation complete ($totalFrames F)"
            DirectorCompletionStatus.VISUALLY_REVIEWED -> "Visually reviewed — awaiting acceptance"
            DirectorCompletionStatus.TECHNICALLY_COMPLETE -> "Technically complete — running visual review"
            DirectorCompletionStatus.NEEDS_REVIEW -> "Reviewing \"$activeLayerName\" continuity"
            DirectorCompletionStatus.BLOCKED -> "Blocked on \"$activeLayerName\""
            DirectorCompletionStatus.NOT_STARTED -> "Planning animation…"
            DirectorCompletionStatus.IN_PROGRESS -> if (activePlanComp?.purpose == "POLISH") {
                "Completing final animation review"
            } else {
                "Drawing \"$activeLayerName\", Frame ${(currentF + 1).coerceIn(1, totalFrames)} of $totalFrames"
            }
        }
        return DirectorProgressReport(
            status = status,
            currentActionLabel = actionLabel,
            activeComponentTitle = activePlanComp?.title ?: activeComp?.title ?: task.currentStage?.title.orEmpty(),
            activeLayerId = activeLayerId,
            activeLayerName = activeLayerName,
            currentFrameIndex = currentF,
            totalFrames = totalFrames,
            completedFramesCount = doneFrames,
            completedComponentsCount = doneComps,
            totalComponentsCount = totalComps,
            overallPercent = pct,
            needsCorrectionsCount = task.animationTasks.sumOf { it.outstandingCorrections.size },
            lastReconciliation = task.lastReconciliationSummary,
        )
    }

    fun getAdjacentFramePreview(
        project: ProjectData,
        layerId: String,
        frameIndex: Int,
        projectRevision: Long,
        renderBitmaps: Boolean = true,
    ): AdjacentFramePreview = AiVisualContextEngine.buildAdjacentFramePreview(
        project = project,
        layerId = layerId,
        frameIndex = frameIndex,
        projectRevision = projectRevision,
        renderBitmaps = renderBitmaps,
    )

    fun verifyDrawingOperation(
        beforeProject: ProjectData,
        afterProject: ProjectData,
        intent: DirectorOperationIntent,
        pixelChangeRatio: Float = 0f,
        resultingRevision: Long = 0L,
    ): VerificationResult = AiFrameManager.verifyFrameChange(
        beforeProject = beforeProject,
        afterProject = afterProject,
        layerId = intent.targetLayerId,
        frameIndex = intent.targetFrameIndex,
        intent = intent,
        pixelChangeRatio = pixelChangeRatio,
        resultingRevision = resultingRevision,
    )
}
