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
            append(call.layerName).append('|')
            append(call.colorHex).append('|')
            append(call.targetLabel).append('|')
            append(call.preset).append('|')
            append(call.elements.size).append('|')
            call.elements.take(6).forEach { el ->
                append(el.shape).append(':').append(el.colorHex).append(':')
                el.points.take(3).forEach { p ->
                    append("%.2f,%.2f;".format(p.x, p.y))
                }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * Compact, context-budget-friendly working memory summary fed into each autonomous step
     * so the model never forgets its objective, decisions, layers, or past corrections.
     */
    fun buildCompactSummary(state: ArtistTaskState): String = buildString {
        appendLine("OBJECTIVE: ${state.mainObjective}")
        appendLine("ORIGINAL_REQUEST: ${state.originalRequest}")
        if (state.styleNotes.isNotBlank()) appendLine("STYLE: ${state.styleNotes}")
        if (state.paletteHexes.isNotEmpty()) appendLine("PALETTE: ${state.paletteHexes.joinToString(", ")}")
        appendLine("ITERATION: ${state.iterationCount + 1}/${state.maxIterations} (${state.progressPercent}% done)")
        if (state.completionCriteria.isNotEmpty()) {
            appendLine("COMPLETION_CRITERIA: ${state.completionCriteria.joinToString(" | ")}")
        }
        appendLine("STAGES:")
        state.stages.forEachIndexed { idx, s ->
            val mark = if (idx == state.activeStageIndex) "-> " else "   "
            appendLine("$mark[${idx + 1}] ${s.title} (${s.layerRole.name} -> \"${s.targetLayerName}\") : ${s.status.name} (attempts ${s.attempts}/${s.maxAttempts})${if (s.notes.isNotBlank()) " — ${s.notes}" else ""}")
        }
        if (state.layerRegistry.isNotEmpty()) {
            appendLine("LAYER_REGISTRY: ${state.layerRegistry.entries.joinToString { "${it.key}=${it.value.take(8)}" }}")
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
        if (state.pendingUserNotes.isNotEmpty()) {
            appendLine("NEW_USER_STEERING_INSTRUCTIONS (HIGH PRIORITY — preserve completed work): ${state.pendingUserNotes.joinToString(" | ")}")
        }
    }.trim()

    fun toJson(state: ArtistTaskState): String {
        val o = JSONObject()
        o.put("taskId", state.taskId)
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
        return ArtistTaskState(
            taskId = o.optString("taskId"),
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
        )
    }
}
