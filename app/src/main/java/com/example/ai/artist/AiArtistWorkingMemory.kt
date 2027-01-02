package com.example.ai.artist

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Persistent structured working memory store for the Agentic AI Artist.
 * Saves/restores JSON snapshots under `filesDir/ai_artist_memory/` so task plans,
 * layer registries, issues, corrections, and deduplication signatures survive pauses,
 * model context limits, retries, and process interruptions.
 */
object AiArtistWorkingMemory {

    private const val ACTIVE_FILE = "active_artist_task.json"

    fun save(dir: File, state: ArtistTaskState) {
        dir.mkdirs()
        val file = File(dir, ACTIVE_FILE)
        val tmp = File(dir, "$ACTIVE_FILE.tmp")
        tmp.writeText(toJson(state.copy(updatedAtMs = System.currentTimeMillis())))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    fun load(dir: File): ArtistTaskState? {
        val file = File(dir, ACTIVE_FILE)
        if (!file.exists()) return null
        return runCatching { fromJson(file.readText()) }.getOrNull()
    }

    fun clear(dir: File) {
        runCatching { File(dir, ACTIVE_FILE).delete() }
    }

    fun computeOpSignature(stageId: String, call: ArtistNativeToolCall): String {
        val locale = java.util.Locale.ROOT
        val raw = buildString {
            append(stageId).append('|')
            append(call.tool.name).append('|')
            append(call.layerId).append('|')
            append(call.layerName).append('|')
            append(call.targetLayerName).append('|')
            append(call.layerPurpose).append('|')
            append(call.layerRole).append('|')
            append(call.characterId).append('|')
            append(call.taskId).append('|')
            append(call.frameIndex).append('|')
            append(call.endFrameIndex).append('|')
            append(call.colorHex).append('|')
            append(call.secondaryHex).append('|')
            append(call.brushStyle).append('|')
            append("%.4f".format(locale, call.opacity)).append('|')
            append(call.strokeWidth?.let { "%.5f".format(locale, it) } ?: "").append('|')
            append(call.gradientStyle).append('|')
            append(call.targetLabel).append('|')
            append(call.assetName).append('|')
            append(call.preset).append('|')
            append(call.prompt).append('|')
            append(call.text).append('|')
            append(call.fillMode).append('|')
            append(call.applyToAllFrames).append('|')
            append(call.insertAtBottom).append('|')
            append("%.4f,%.4f,%.4f,%.4f,%.3f".format(locale, call.offsetX, call.offsetY, call.scaleX, call.scaleY, call.rotationDeg)).append('|')
            append(call.gridResolution).append('|')
            append(call.regionCells.joinToString(",")).append('|')
            append(call.centerX?.let { "%.4f".format(locale, it) } ?: "").append(',')
            append(call.centerY?.let { "%.4f".format(locale, it) } ?: "").append(',')
            append(call.radius?.let { "%.4f".format(locale, it) } ?: "").append('|')
            append(call.points.size).append('[')
            call.points.forEach { p ->
                append("%.4f,%.4f,%.3f;".format(locale, p.x, p.y, p.pressure))
            }
            append("]|")
            append(call.elements.size).append('[')
            call.elements.forEach { el ->
                append(el.shape).append(':')
                append(el.colorHex).append(':')
                append(el.fillHex).append(':')
                append(el.gradientEndHex).append(':')
                append(el.gradientStyle).append(':')
                append(el.brushStyle).append(':')
                append(el.filled).append(':')
                append(el.isClosedPath).append(':')
                append("%.5f:".format(locale, el.strokeWidth))
                append("%.4f:".format(locale, el.opacity))
                append(el.label).append(':')
                append(el.text).append(':')
                append(el.partId).append(':')
                append(el.characterId).append(':')
                append(el.gridResolution).append(':')
                append(el.regionCells.joinToString(",")).append(':')
                append(el.centerX?.let { "%.4f".format(locale, it) } ?: "").append(':')
                append(el.centerY?.let { "%.4f".format(locale, it) } ?: "").append(':')
                append(el.radius?.let { "%.4f".format(locale, it) } ?: "").append(':')
                append(el.points.size).append('(')
                el.points.forEach { p ->
                    append("%.4f,%.4f,%.3f;".format(locale, p.x, p.y, p.pressure))
                }
                append(")|")
            }
            append(']')
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Compact, context-budget-friendly working memory summary fed into each autonomous step
     * so the model never forgets its objective, decisions, layers, or past corrections.
     *
     * The summary is assembled from priority-ordered sections by [AiArtistContextManager]
     * instead of being cut at an arbitrary character offset. The original user request is
     * emitted FIRST, so a long task can never lose the user's own instructions.
     */
    fun buildCompactSummary(
        state: ArtistTaskState,
        spatialContextSummary: String = "",
    ): String =
        AiArtistContextManager.buildWorkingMemory(state, defaultBudget(), spatialContextSummary = spatialContextSummary).first

    /**
     * Budget-aware variant used by the production loop. Returns the assembled prompt body
     * together with the compaction report so the caller can surface the compaction count.
     */
    fun buildCompactSummary(
        state: ArtistTaskState,
        budget: AiContextBudget,
        tokenTarget: Int = budget.softTargetTokens,
        spatialContextSummary: String = "",
    ): Pair<String, AiContextAssembly> =
        AiArtistContextManager.buildWorkingMemory(state, budget, tokenTarget, spatialContextSummary = spatialContextSummary)

    /** Default budget used when a caller does not know the provider's context window. */
    fun defaultBudget(): AiContextBudget = AiContextBudget(
        contextWindowTokens = AiArtistContextManager.DEFAULT_FALLBACK_CONTEXT_TOKENS,
        maxOutputTokens = 8_192,
        reserveTokens = AiArtistContextManager.DEFAULT_RESERVE_TOKENS,
        source = "fallback",
    )

    fun toJson(state: ArtistTaskState): String {
        val o = JSONObject()
        o.put("taskId", state.taskId)
        o.put("projectId", state.projectId)
        o.put("originalRequest", state.originalRequest)
        o.put("mainObjective", state.mainObjective)
        o.put("styleNotes", state.styleNotes)
        o.put("paletteHexes", JSONArray(state.paletteHexes))
        o.put("completionCriteria", JSONArray(state.completionCriteria))
        o.put("activeStageIndex", state.activeStageIndex)
        o.put("iterationCount", state.iterationCount)
        o.put("maxIterations", state.maxIterations)
        o.put("recoveryAttempts", state.recoveryAttempts)
        o.put("lastOperation", state.lastOperation)
        o.put("lastCritique", state.lastCritique)
        if (state.lastError != null) o.put("lastError", state.lastError)
        o.put("activeModelLabel", state.activeModelLabel)
        if (state.fallbackNotice != null) o.put("fallbackNotice", state.fallbackNotice)
        o.put("lastInspectionMode", state.lastInspectionMode.name)
        o.put("lastInspectionLabel", state.lastInspectionLabel)
        o.put("lastQcDocumentRevision", state.lastQcDocumentRevision)
        o.put("isPaused", state.isPaused)
        o.put("isStopped", state.isStopped)
        o.put("isCompleted", state.isCompleted)
        o.put("updatedAtMs", state.updatedAtMs)
        // Scene representation (Part 2)
        o.put("sceneModel", state.sceneModel.toJson())
        // Renewable execution (Part 9) + context management (Part 10)
        o.put("executionBatch", state.executionBatch)
        o.put("batchCallCount", state.batchCallCount)
        o.put("totalModelCalls", state.totalModelCalls)
        o.put("maxTotalModelCalls", state.maxTotalModelCalls)
        o.put("noProgressBatches", state.noProgressBatches)
        o.put("lastBatchCallCount", state.lastBatchCallCount)
        o.put("contextCompactionCount", state.contextCompactionCount)
        o.put("contextEstimateTokens", state.contextEstimateTokens)
        o.put("lastContextBudgetSource", state.lastContextBudgetSource)
        o.put("declinedOpSignatures", JSONArray(state.declinedOpSignatures.toList().takeLast(200)))
        o.put("lastKnownProgressPercent", state.progressPercent)

        val stagesArr = JSONArray()
        state.stages.forEach { s ->
            stagesArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("layerRole", s.layerRole.name)
                    put("targetLayerName", s.targetLayerName)
                    put("goal", s.goal)
                    put("status", s.status.name)
                    put("notes", s.notes)
                    put("attempts", s.attempts)
                    put("maxAttempts", s.maxAttempts)
                    put("verified", s.verified)
                    if (s.lastQcScore != null) put("lastQcScore", s.lastQcScore)
                }
            )
        }
        o.put("stages", stagesArr)

        val regObj = JSONObject()
        state.layerRegistry.forEach { (k, v) -> regObj.put(k, v) }
        o.put("layerRegistry", regObj)
        o.put("aiAuthoredLayerIds", JSONArray(state.aiAuthoredLayerIds.toList()))
        o.put("aiAuthoredElementIds", JSONArray(state.aiAuthoredElementIds.toList()))
        o.put("decisions", JSONArray(state.decisions))
        o.put("identifiedIssues", JSONArray(state.identifiedIssues))
        o.put("correctionsApplied", JSONArray(state.correctionsApplied))
        o.put("executedOpSignatures", JSONArray(state.executedOpSignatures.toList().takeLast(200)))
        o.put("pendingUserNotes", JSONArray(state.pendingUserNotes))
        if (state.activeLayerId != null) o.put("activeLayerId", state.activeLayerId)
        o.put("activeFrameIndex", state.activeFrameIndex)
        o.put("projectRevision", state.projectRevision)
        o.put("lastReconciliationSummary", state.lastReconciliationSummary)
        o.put("lastProgressLabel", state.lastProgressLabel)

        val entriesArr = JSONArray()
        state.layerEntries.values.forEach { e ->
            entriesArr.put(
                JSONObject().apply {
                    put("layerId", e.layerId)
                    put("name", e.name)
                    put("purpose", e.purpose)
                    put("characterOrObject", e.characterOrObject)
                    put("orderIndex", e.orderIndex)
                    put("taskId", e.taskId)
                    put("frameStart", e.frameStart)
                    put("frameEnd", e.frameEnd)
                    put("completedFrames", JSONArray(e.completedFrames.sorted()))
                    put("populatedFrames", JSONArray(e.populatedFrames.sorted()))
                    put("status", e.status.name)
                    put("isVisible", e.isVisible)
                    put("isLocked", e.isLocked)
                    put("isEditable", e.isEditable)
                }
            )
        }
        o.put("layerEntries", entriesArr)

        val tasksArr = JSONArray()
        state.animationTasks.forEach { t ->
            tasksArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("layerId", t.layerId)
                    put("expectedLayerId", t.expectedLayerId)
                    put("layerName", t.layerName)
                    put("purpose", t.purpose)
                    put("characterOrObject", t.characterOrObject)
                    put("frameStart", t.frameStart)
                    put("frameEnd", t.frameEnd)
                    put("keyFrames", JSONArray(t.keyFrames))
                    put("completedFrames", JSONArray(t.completedFrames.sorted()))
                    put("populatedFrames", JSONArray(t.populatedFrames.sorted()))
                    put("verifiedFrames", JSONArray(t.verifiedFrames.sorted()))
                    put("dependencies", JSONArray(t.dependencies))
                    put("requiresIndependentLayer", t.requiresIndependentLayer)
                    put("status", t.status.name)
                    put("outstandingCorrections", JSONArray(t.outstandingCorrections))
                }
            )
        }
        o.put("animationTasks", tasksArr)

        val ledgerArr = JSONArray()
        state.operationLedger.takeLast(150).forEach { r ->
            ledgerArr.put(
                JSONObject().apply {
                    put("operationId", r.operationId)
                    put("signature", r.signature)
                    put("toolName", r.toolName)
                    put("returnedLayerId", r.returnedLayerId)
                    put("frameIndex", r.frameIndex)
                    put("timestampMs", r.timestampMs)
                    put("succeeded", r.succeeded)
                    put("summary", r.summary)
                }
            )
        }
        o.put("operationLedger", ledgerArr)
        return o.toString()
    }

    fun fromJson(json: String): ArtistTaskState {
        val o = JSONObject(json)
        fun JSONObject.optStringList(key: String): List<String> {
            val arr = optJSONArray(key) ?: return emptyList()
            return List(arr.length()) { arr.optString(it, "") }.filter { it.isNotBlank() }
        }
        val stages = mutableListOf<ArtistStage>()
        val stagesArr = o.optJSONArray("stages") ?: JSONArray()
        for (i in 0 until stagesArr.length()) {
            val s = stagesArr.optJSONObject(i) ?: continue
            stages.add(
                ArtistStage(
                    id = s.optString("id"),
                    title = s.optString("title", "Stage ${i + 1}"),
                    layerRole = runCatching { ArtistLayerRole.valueOf(s.optString("layerRole")) }.getOrDefault(ArtistLayerRole.DETAILS),
                    targetLayerName = s.optString("targetLayerName", "AI Layer"),
                    goal = s.optString("goal", ""),
                    status = runCatching { ArtistStageStatus.valueOf(s.optString("status")) }.getOrDefault(ArtistStageStatus.PENDING),
                    notes = s.optString("notes", ""),
                    attempts = s.optInt("attempts", 0),
                    maxAttempts = s.optInt("maxAttempts", 20),
                    verified = s.optBoolean("verified", false),
                    lastQcScore = if (s.has("lastQcScore") && !s.isNull("lastQcScore")) s.optInt("lastQcScore") else null,
                )
            )
        }
        val regObj = o.optJSONObject("layerRegistry") ?: JSONObject()
        val reg = mutableMapOf<String, String>()
        val keys = regObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            reg[k] = regObj.optString(k, "")
        }
        fun JSONObject.optIntList(key: String): List<Int> {
            val arr = optJSONArray(key) ?: return emptyList()
            return List(arr.length()) { arr.optInt(it, 0) }
        }
        val entriesMap = linkedMapOf<String, LayerRegistryEntry>()
        val entriesArr = o.optJSONArray("layerEntries") ?: JSONArray()
        for (i in 0 until entriesArr.length()) {
            val e = entriesArr.optJSONObject(i) ?: continue
            val lid = e.optString("layerId").trim()
            if (lid.isEmpty()) continue
            entriesMap[lid] = LayerRegistryEntry(
                layerId = lid,
                name = e.optString("name", ""),
                purpose = e.optString("purpose", ""),
                characterOrObject = e.optString("characterOrObject", ""),
                orderIndex = e.optInt("orderIndex", i),
                taskId = e.optString("taskId", ""),
                frameStart = e.optInt("frameStart", 0),
                frameEnd = e.optInt("frameEnd", 0),
                completedFrames = e.optIntList("completedFrames").toSet(),
                populatedFrames = e.optIntList("populatedFrames").toSet(),
                status = runCatching { AnimationTaskStatus.valueOf(e.optString("status")) }.getOrDefault(AnimationTaskStatus.NOT_STARTED),
                isVisible = e.optBoolean("isVisible", true),
                isLocked = e.optBoolean("isLocked", false),
                isEditable = e.optBoolean("isEditable", true),
            )
        }
        val animTasks = mutableListOf<AnimationTaskComponent>()
        val tasksArr = o.optJSONArray("animationTasks") ?: JSONArray()
        for (i in 0 until tasksArr.length()) {
            val t = tasksArr.optJSONObject(i) ?: continue
            animTasks.add(
                AnimationTaskComponent(
                    id = t.optString("id"),
                    title = t.optString("title", "Task ${i + 1}"),
                    layerId = t.optString("layerId", ""),
                    expectedLayerId = t.optString("expectedLayerId", ""),
                    layerName = t.optString("layerName", ""),
                    purpose = t.optString("purpose", ""),
                    characterOrObject = t.optString("characterOrObject", ""),
                    frameStart = t.optInt("frameStart", 0),
                    frameEnd = t.optInt("frameEnd", 0),
                    keyFrames = t.optIntList("keyFrames"),
                    completedFrames = t.optIntList("completedFrames").toSet(),
                    populatedFrames = t.optIntList("populatedFrames").toSet(),
                    verifiedFrames = t.optIntList("verifiedFrames").toSet(),
                    dependencies = t.optStringList("dependencies"),
                    requiresIndependentLayer = t.optBoolean("requiresIndependentLayer", false),
                    status = runCatching { AnimationTaskStatus.valueOf(t.optString("status")) }.getOrDefault(AnimationTaskStatus.NOT_STARTED),
                    outstandingCorrections = t.optStringList("outstandingCorrections"),
                )
            )
        }
        val ledger = mutableListOf<OperationRecord>()
        val ledgerArr = o.optJSONArray("operationLedger") ?: JSONArray()
        for (i in 0 until ledgerArr.length()) {
            val r = ledgerArr.optJSONObject(i) ?: continue
            ledger.add(
                OperationRecord(
                    operationId = r.optString("operationId", ""),
                    signature = r.optString("signature", ""),
                    toolName = r.optString("toolName", ""),
                    returnedLayerId = r.optString("returnedLayerId", ""),
                    frameIndex = r.optInt("frameIndex", -1),
                    timestampMs = r.optLong("timestampMs", 0L),
                    succeeded = r.optBoolean("succeeded", true),
                    summary = r.optString("summary", ""),
                )
            )
        }
        return ArtistTaskState(
            taskId = o.optString("taskId"),
            projectId = o.optString("projectId", ""),
            originalRequest = o.optString("originalRequest"),
            mainObjective = o.optString("mainObjective"),
            styleNotes = o.optString("styleNotes"),
            paletteHexes = o.optStringList("paletteHexes"),
            completionCriteria = o.optStringList("completionCriteria"),
            stages = stages,
            activeStageIndex = o.optInt("activeStageIndex", 0),
            layerRegistry = reg,
            aiAuthoredLayerIds = o.optStringList("aiAuthoredLayerIds").toSet(),
            aiAuthoredElementIds = o.optStringList("aiAuthoredElementIds").toSet(),
            decisions = o.optStringList("decisions"),
            identifiedIssues = o.optStringList("identifiedIssues"),
            correctionsApplied = o.optStringList("correctionsApplied"),
            executedOpSignatures = o.optStringList("executedOpSignatures").toSet(),
            pendingUserNotes = o.optStringList("pendingUserNotes"),
            iterationCount = o.optInt("iterationCount", 0),
            maxIterations = o.optInt("maxIterations", 18),
            recoveryAttempts = o.optInt("recoveryAttempts", 0),
            lastOperation = o.optString("lastOperation"),
            lastCritique = o.optString("lastCritique"),
            lastError = o.optString("lastError", "").takeIf { it.isNotBlank() },
            activeModelLabel = o.optString("activeModelLabel"),
            fallbackNotice = o.optString("fallbackNotice", "").takeIf { it.isNotBlank() },
            lastInspectionMode = runCatching { ArtistViewportMode.valueOf(o.optString("lastInspectionMode")) }.getOrDefault(ArtistViewportMode.FULL_CANVAS),
            lastInspectionLabel = o.optString("lastInspectionLabel", "Full Canvas"),
            lastQcDocumentRevision = o.optLong("lastQcDocumentRevision", -1L),
            isPaused = o.optBoolean("isPaused", false),
            isStopped = o.optBoolean("isStopped", false),
            isCompleted = o.optBoolean("isCompleted", false),
            updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis()),
            layerEntries = entriesMap,
            animationTasks = animTasks,
            activeLayerId = o.optString("activeLayerId", "").takeIf { it.isNotBlank() },
            activeFrameIndex = o.optInt("activeFrameIndex", 0),
            operationLedger = ledger,
            projectRevision = o.optLong("projectRevision", 0L),
            lastReconciliationSummary = o.optString("lastReconciliationSummary", ""),
            lastProgressLabel = o.optString("lastProgressLabel", ""),
            sceneModel = AiArtistSceneModel.fromJson(o.optJSONObject("sceneModel")),
            executionBatch = o.optInt("executionBatch", 0),
            batchCallCount = o.optInt("batchCallCount", 0),
            totalModelCalls = o.optInt("totalModelCalls", 0),
            maxTotalModelCalls = o.optInt("maxTotalModelCalls", 240),
            noProgressBatches = o.optInt("noProgressBatches", 0),
            lastBatchCallCount = o.optInt("lastBatchCallCount", 0),
            contextCompactionCount = o.optInt("contextCompactionCount", 0),
            contextEstimateTokens = o.optInt("contextEstimateTokens", 0),
            lastContextBudgetSource = o.optString("lastContextBudgetSource", ""),
            declinedOpSignatures = o.optStringList("declinedOpSignatures").toSet(),
            lastKnownProgressPercent = o.optInt("lastKnownProgressPercent", 0),
        )
    }
}
