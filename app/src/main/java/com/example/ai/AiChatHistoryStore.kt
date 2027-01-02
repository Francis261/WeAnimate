package com.example.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Atomic per-project persistence store for AI Agent chat histories so conversations,
 * tool-call blocks, vision previews, plan cards, and resume buttons survive app restarts
 * and leaving/returning to the studio.
 */
object AiChatHistoryStore {

    private const val MAX_PERSISTED_MESSAGES = 160

    private fun historyFile(dir: File, projectId: String): File {
        val safeId = projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return File(dir, "$safeId.messages.json")
    }

    fun save(dir: File, projectId: String, messages: List<AiChatMessage>) {
        if (projectId.isBlank()) return
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            val file = historyFile(dir, projectId)
            val tmp = File(dir, "${file.name}.tmp")
            val trimmed = messages.takeLast(MAX_PERSISTED_MESSAGES)
            val arr = JSONArray()
            trimmed.forEach { arr.put(messageToJson(it)) }
            val root = JSONObject().apply {
                put("version", 1)
                put("projectId", projectId)
                put("updatedAtMs", System.currentTimeMillis())
                put("messages", arr)
            }
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    fun load(dir: File, projectId: String): List<AiChatMessage> {
        if (projectId.isBlank()) return emptyList()
        val file = historyFile(dir, projectId)
        if (!file.exists()) return emptyList()
        return runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("messages") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(jsonToMessage(obj))
                }
            }
        }.getOrElse { emptyList() }
    }

    fun clear(dir: File, projectId: String) {
        if (projectId.isBlank()) return
        runCatching {
            val file = historyFile(dir, projectId)
            if (file.exists()) file.delete()
        }
    }

    private fun messageToJson(m: AiChatMessage): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("role", m.role.name)
        put("text", m.text)
        put("timestampMs", m.timestampMs)
        put("mode", m.mode.name)
        if (m.attachedFrameLabel != null) put("attachedFrameLabel", m.attachedFrameLabel)
        if (m.visionPreviewPath != null) put("visionPreviewPath", m.visionPreviewPath)
        if (m.generatedImagePath != null) put("generatedImagePath", m.generatedImagePath)
        if (m.generatedFramePaths.isNotEmpty()) put("generatedFramePaths", JSONArray(m.generatedFramePaths))
        put("generatedIsCutout", m.generatedIsCutout)
        put("generatedTitle", m.generatedTitle)
        put("generatedFps", m.generatedFps)
        put("modelLabel", m.modelLabel)
        put("thought", m.thought)
        put("wasCompacted", m.wasCompacted)
        put("hasExportAction", m.hasExportAction)
        put("isError", m.isError)
        put("isMaxTokenError", m.isMaxTokenError)
        put("canRetry", m.canRetry)
        put("isResumeTaskRetry", m.isResumeTaskRetry)
        if (m.retryPrompt != null) put("retryPrompt", m.retryPrompt)
        put("retryAttachFrame", m.retryAttachFrame)
        if (m.toolBlocks.isNotEmpty()) {
            put("toolBlocks", JSONArray().apply {
                m.toolBlocks.forEach { put(toolBlockToJson(it)) }
            })
        }
        if (m.planCard != null) {
            put("planCard", planCardToJson(m.planCard))
        }
        if (m.questionCard != null) {
            put("questionCard", questionCardToJson(m.questionCard))
        }
    }

    private fun jsonToMessage(o: JSONObject): AiChatMessage = AiChatMessage(
        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
        role = runCatching { AiChatRole.valueOf(o.optString("role")) }.getOrDefault(AiChatRole.ASSISTANT),
        text = o.optString("text", ""),
        timestampMs = o.optLong("timestampMs", System.currentTimeMillis()),
        mode = runCatching { AiChatMode.valueOf(o.optString("mode")) }.getOrDefault(AiChatMode.DRAW),
        toolBlocks = o.optJSONArray("toolBlocks")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val b = arr.optJSONObject(i) ?: continue
                    add(jsonToToolBlock(b))
                }
            }
        } ?: emptyList(),
        planCard = o.optJSONObject("planCard")?.let(::jsonToPlanCard),
        questionCard = o.optJSONObject("questionCard")?.let(::jsonToQuestionCard),
        attachedFrameLabel = o.optString("attachedFrameLabel").takeIf { it.isNotBlank() },
        visionPreviewPath = o.optString("visionPreviewPath").takeIf { it.isNotBlank() },
        generatedImagePath = o.optString("generatedImagePath").takeIf { it.isNotBlank() },
        generatedFramePaths = optStringList(o.optJSONArray("generatedFramePaths")),
        generatedIsCutout = o.optBoolean("generatedIsCutout", false),
        generatedTitle = o.optString("generatedTitle", ""),
        generatedFps = o.optInt("generatedFps", 12),
        modelLabel = o.optString("modelLabel", ""),
        thought = o.optString("thought", ""),
        wasCompacted = o.optBoolean("wasCompacted", false),
        hasExportAction = o.optBoolean("hasExportAction", false),
        isError = o.optBoolean("isError", false),
        isMaxTokenError = o.optBoolean("isMaxTokenError", false),
        canRetry = o.optBoolean("canRetry", false),
        isResumeTaskRetry = o.optBoolean("isResumeTaskRetry", false),
        retryPrompt = o.optString("retryPrompt").takeIf { it.isNotBlank() },
        retryAttachFrame = o.optBoolean("retryAttachFrame", false),
    )

    private fun toolBlockToJson(b: AiToolCallBlockItem): JSONObject = JSONObject().apply {
        put("id", b.id)
        put("toolName", b.toolName)
        put("displayTitle", b.displayTitle)
        put("category", b.category)
        // A RUNNING block loaded from disk after process death should be marked SKIPPED.
        val persistedStatus = if (b.status == AiToolCallStatus.RUNNING) AiToolCallStatus.SKIPPED else b.status
        put("status", persistedStatus.name)
        put("summary", b.summary)
        put("detailLines", JSONArray(b.detailLines))
        put("durationMs", b.durationMs)
    }

    private fun jsonToToolBlock(o: JSONObject): AiToolCallBlockItem = AiToolCallBlockItem(
        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
        toolName = o.optString("toolName", "TOOL"),
        displayTitle = o.optString("displayTitle", "Tool"),
        category = o.optString("category", "Tool"),
        status = runCatching { AiToolCallStatus.valueOf(o.optString("status")) }.getOrDefault(AiToolCallStatus.DONE),
        summary = o.optString("summary", ""),
        detailLines = optStringList(o.optJSONArray("detailLines")),
        durationMs = o.optLong("durationMs", 0L),
    )

    private fun planCardToJson(p: AiPlanCardData): JSONObject = JSONObject().apply {
        put("objective", p.objective)
        put("summary", p.summary)
        put("existingContextCheck", p.existingContextCheck)
        put("styleNotes", p.styleNotes)
        put("paletteHexes", JSONArray(p.paletteHexes))
        put("isPreFlightForDraw", p.isPreFlightForDraw)
        put("isExecuted", p.isExecuted)
        put("steps", JSONArray().apply {
            p.steps.forEach { s ->
                put(JSONObject().apply {
                    put("index", s.index)
                    put("title", s.title)
                    put("targetLayer", s.targetLayer)
                    put("role", s.role)
                    put("goal", s.goal)
                    put("alreadyExists", s.alreadyExists)
                })
            }
        })
    }

    private fun jsonToPlanCard(o: JSONObject): AiPlanCardData = AiPlanCardData(
        objective = o.optString("objective", ""),
        summary = o.optString("summary", ""),
        existingContextCheck = o.optString("existingContextCheck", ""),
        styleNotes = o.optString("styleNotes", ""),
        paletteHexes = optStringList(o.optJSONArray("paletteHexes")),
        steps = o.optJSONArray("steps")?.let { arr ->
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    add(
                        AiPlanStepItem(
                            index = s.optInt("index", i + 1),
                            title = s.optString("title", "Step ${i + 1}"),
                            targetLayer = s.optString("targetLayer", ""),
                            role = s.optString("role", ""),
                            goal = s.optString("goal", ""),
                            alreadyExists = s.optBoolean("alreadyExists", false),
                        )
                    )
                }
            }
        } ?: emptyList(),
        isPreFlightForDraw = o.optBoolean("isPreFlightForDraw", false),
        isExecuted = o.optBoolean("isExecuted", false),
    )

    private fun questionCardToJson(q: AiQuestionCardData): JSONObject = JSONObject().apply {
        put("id", q.id)
        put("question", q.question)
        put("options", JSONArray(q.options))
        if (q.selectedOption != null) put("selectedOption", q.selectedOption)
    }

    private fun jsonToQuestionCard(o: JSONObject): AiQuestionCardData = AiQuestionCardData(
        id = o.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
        question = o.optString("question", ""),
        options = optStringList(o.optJSONArray("options")),
        selectedOption = o.optString("selectedOption").takeIf { it.isNotBlank() },
    )

    private fun optStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.optString(it, "") }.filter { it.isNotEmpty() }
    }
}
