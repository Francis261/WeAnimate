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
            append(call.targetLabel).append('|')
            append(call.assetName).append('|')
            append(call.preset).append('|')
            append(call.prompt.take(64)).append('|')
            append(call.text.take(64)).append('|')
            append(call.fillMode).append('|')
            append(call.elements.size).append('|')
            call.elements.take(12).forEach { el ->
                append(el.shape).append(':').append(el.colorHex).append(':').append(el.label).append(':')
                el.points.take(4).forEach { p ->
                    append("%.2f,%.2f;".format(java.util.Locale.ROOT, p.x, p.y))
                }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * Compact, context-budget-friendly working memory summary fed into each autonomous step
     * so the model never forgets its objective, decisions, layers, or past corrections.
     * Critical identity fields (ACTIVE_LAYER_ID, LAYER_REGISTRY, ANIMATION_TASKS) are emitted
     * first so truncation under tight context limits never drops them.
     */
    fun buildCompactSummary(state: ArtistTaskState): String = buildString {
        appendLine("OBJECTIVE: ${state.mainObjective}")
        appendLine("ACTIVE_FRAME: F${state.activeFrameIndex + 1} | ACTIVE_LAYER_ID: ${state.activeLayerId ?: "none"} | PROJECT_REVISION: ${state.projectRevision}")
        if (state.lastProgressLabel.isNotBlank()) {
            appendLine("PROGRESS: ${state.lastProgressLabel}")
        }
        if (state.layerEntries.isNotEmpty()) {
            appendLine("LAYER_REGISTRY (reuse exact layerId — NEVER create duplicate layers for the same purpose or across frames):")
            state.layerEntries.values.sortedBy { it.orderIndex }.forEach { e ->
                val doneStr = if (e.completedFrames.isEmpty()) "empty" else e.completedFrames.sorted().joinToString(",") { "F${it + 1}" }
                val flags = buildList {
                    if (e.isLocked) add("locked")
                    if (!e.isVisible) add("hidden")
                    if (e.characterOrObject.isNotBlank()) add("char=${e.characterOrObject}")
                }.joinToString(",")
                appendLine("  - #${e.orderIndex} \"${e.name}\" id=${e.layerId} purpose=${e.purpose} frames=[$doneStr] status=${e.status.name}${if (flags.isNotEmpty()) " ($flags)" else ""}")
            }
        } else if (state.layerRegistry.isNotEmpty()) {
            appendLine("LAYER_REGISTRY: ${state.layerRegistry.entries.joinToString { "${it.key}=${it.value}" }}")
        }
        if (state.animationTasks.isNotEmpty()) {
            val nextTask = AnimationTaskManager.nextActionableTask(state)
            appendLine("ANIMATION_TASKS (finish active IN_PROGRESS task before switching; ALWAYS pass exact layerId):")
            state.animationTasks.forEach { t ->
                val mark = if (nextTask?.id == t.id) "-> " else "   "
                val doneStr = if (t.completedFrames.isEmpty()) "none" else t.completedFrames.sorted().joinToString(",") { "F${it + 1}" }
                val popStr = if (t.populatedFrames.isEmpty()) "none" else t.populatedFrames.sorted().joinToString(",") { "F${it + 1}" }
                val idStr = when {
                    t.layerId.isNotBlank() -> "id=${t.layerId}"
                    t.expectedLayerId.isNotBlank() -> "MISSING_LAYER_ID=${t.expectedLayerId}"
                    else -> "id=UNBOUND"
                }
                val depStr = if (t.dependencies.isNotEmpty()) " deps=${t.dependencies.size}" else ""
                val indepStr = if (t.requiresIndependentLayer) " [independent]" else " [shared]"
                val corrStr = if (t.outstandingCorrections.isNotEmpty()) " fixes=[${t.outstandingCorrections.joinToString("; ")}]" else ""
                appendLine("$mark\"${t.title}\" layer=\"${t.layerName}\" ($idStr, role=${t.purpose}$indepStr) F${t.frameStart + 1}-F${t.frameEnd + 1} populated=[$popStr] done=[$doneStr] : ${t.status.name}$depStr$corrStr")
            }
        }
        if (state.pendingUserNotes.isNotEmpty()) {
            appendLine("NEW_USER_STEERING_INSTRUCTIONS (HIGH PRIORITY — preserve completed work): ${state.pendingUserNotes.joinToString(" | ")}")
        }
        appendLine("STAGES:")
        state.stages.forEachIndexed { idx, s ->
            val mark = if (idx == state.activeStageIndex) "-> " else "   "
            appendLine("$mark[${idx + 1}] ${s.title} (${s.layerRole.name} -> \"${s.targetLayerName}\") : ${s.status.name} (attempts ${s.attempts}/${s.maxAttempts})${if (s.notes.isNotBlank()) " — ${s.notes}" else ""}")
        }
        if (state.lastReconciliationSummary.isNotBlank()) {
            appendLine("RECONCILIATION: ${state.lastReconciliationSummary}")
        }
        appendLine("ITERATION: ${state.iterationCount + 1}/${state.maxIterations} (${state.progressPercent}% done)")
        if (state.styleNotes.isNotBlank()) appendLine("STYLE: ${state.styleNotes}")
        if (state.paletteHexes.isNotEmpty()) appendLine("PALETTE: ${state.paletteHexes.joinToString(", ")}")
        if (state.completionCriteria.isNotEmpty()) {
            appendLine("COMPLETION_CRITERIA: ${state.completionCriteria.joinToString(" | ")}")
        }
        if (state.decisions.isNotEmpty()) {
            appendLine("RECENT_DECISIONS: ${state.decisions.takeLast(5).joinToString(" | ")}")
        }
        if (state.identifiedIssues.isNotEmpty()) {
            appendLine("OPEN_ISSUES: ${state.identifiedIssues.takeLast(5).joinToString(" | ")}")
        }
        if (state.correctionsApplied.isNotEmpty()) {
            appendLine("CORRECTIONS_DONE: ${state.correctionsApplied.takeLast(5).joinToString(" | ")}")
        }
        appendLine("ORIGINAL_REQUEST: ${state.originalRequest}")
    }.trim()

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
                    maxAttempts = s.optInt("maxAttempts", 3),
                    verified = s.optBoolean("verified", false),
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
        )
    }
}
