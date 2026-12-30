package com.example.ai

import com.example.data.model.ProjectData
import com.example.data.model.SymbolItem
import com.google.firebase.ai.type.ThinkingLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Operating mode tab in the redesigned AI Studio Chat.
 * - [PLAN]: Inspects canvas & memory and produces a structured, reviewable plan with zero edits.
 * - [DRAW]: First checks existing canvas & memory, plans the remaining delta work, then executes live tools.
 */
enum class AiChatMode(val label: String, val subtitle: String) {
    PLAN(
        label = "Plan",
        subtitle = "Checks canvas & memory, outputs a reviewable step-by-step plan without editing",
    ),
    DRAW(
        label = "Draw",
        subtitle = "Checks what already exists, plans delta steps first, then executes live tools",
    ),
}

/**
 * User-selectable general/agent/vision models supported by Firebase AI Logic.
 * Thinking levels are strictly paired to each model's valid contract:
 * - `gemini-4-hydrogen` / `gemini-3.8-flash` -> `ThinkingLevel.LOW` (never `MINIMAL`)
 * - `gemini-3.5-flash-lite` -> `ThinkingLevel.MINIMAL`
 */
enum class AiStudioModelOption(
    val modelId: String,
    val displayName: String,
    val shortName: String,
    val badge: String,
    val description: String,
    val thinkingLevel: ThinkingLevel,
    val maxOutputTokens: Int,
    val supportsVision: Boolean = true,
    /**
     * Context window in tokens as reported by the provider for this model, or 0 when the
     * provider does not expose it. The Native AI Artist then falls back to its configurable
     * default instead of assuming a 250k window.
     */
    val contextWindowTokens: Int = 0,
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        shortName = "4 Hydrogen",
        badge = "Best",
        description = "Strongest reasoning, planning, vision critique & multi-layer drawing craft.",
        thinkingLevel = ThinkingLevel.LOW,
        maxOutputTokens = 24_576,
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortName = "3.8 Flash",
        badge = "Balanced",
        description = "Fast high-quality reasoning and reliable tool calling for everyday drawing.",
        thinkingLevel = ThinkingLevel.LOW,
        maxOutputTokens = 24_576,
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortName = "3.5 Lite",
        badge = "Fastest",
        description = "Ultra-low latency for quick edits, rapid planning, and memory compaction.",
        thinkingLevel = ThinkingLevel.MINIMAL,
        maxOutputTokens = 16_384,
    );

    companion object {
        val DEFAULT = GEMINI_4_HYDROGEN

        fun fromId(id: String?): AiStudioModelOption {
            if (id.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.modelId.equals(id.trim(), ignoreCase = true) || it.name.equals(id.trim(), ignoreCase = true) }
                ?: DEFAULT
        }
    }
}

/**
 * User-selectable image/sprite-sheet generation models supported by Firebase AI Logic.
 */
enum class AiImageModelOption(
    val modelId: String,
    val displayName: String,
    val shortName: String,
    val badge: String,
    val description: String,
) {
    NANO_BANANA_2_1(
        modelId = "gemini-nano-banana-2.1",
        displayName = "Nano Banana 2.1",
        shortName = "NB 2.1",
        badge = "Default",
        description = "Fast, high-consistency 1K character cutouts, backgrounds, and sprite sheets.",
    ),
    PRO_IMAGE_2K(
        modelId = "gemini-3-pro-image",
        displayName = "Nano Banana Pro",
        shortName = "Pro 2K",
        badge = "Studio 2K",
        description = "Highest 2K illustration craft for hero keyframes, scenes, and animation clips.",
    ),
    FLASH_LITE_IMAGE(
        modelId = "gemini-3.1-flash-lite-image",
        displayName = "Flash-Lite Image",
        shortName = "Lite Img",
        badge = "Ultra Fast",
        description = "Quick thumbnail plates, concept sketches, and rapid visual ideation.",
    );

    companion object {
        val DEFAULT = NANO_BANANA_2_1

        fun fromId(id: String?): AiImageModelOption {
            if (id.isNullOrBlank()) return DEFAULT
            return entries.firstOrNull { it.modelId.equals(id.trim(), ignoreCase = true) || it.name.equals(id.trim(), ignoreCase = true) }
                ?: DEFAULT
        }
    }
}

enum class AiToolCallStatus {
    RUNNING,
    DONE,
    SKIPPED,
    ERROR,
}

/**
 * Structured, expandable tool-execution record rendered directly inside chat messages.
 */
data class AiToolCallBlockItem(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val displayTitle: String,
    val category: String,
    val status: AiToolCallStatus = AiToolCallStatus.DONE,
    val summary: String,
    val detailLines: List<String> = emptyList(),
    val durationMs: Long = 0L,
) {
    val succeeded: Boolean get() = status == AiToolCallStatus.DONE
}

data class AiPlanStepItem(
    val index: Int,
    val title: String,
    val targetLayer: String = "",
    val role: String = "",
    val goal: String,
    val alreadyExists: Boolean = false,
)

/**
 * Interactive plan card shown in chat (Plan mode output or Draw mode pre-flight plan).
 */
data class AiPlanCardData(
    val objective: String,
    val summary: String,
    val existingContextCheck: String,
    val styleNotes: String = "",
    val paletteHexes: List<String> = emptyList(),
    val steps: List<AiPlanStepItem> = emptyList(),
    val nextSuggestions: List<String> = emptyList(),
    val risksOrQuestions: List<String> = emptyList(),
    val isPreFlightForDraw: Boolean = false,
    val isExecuted: Boolean = false,
)

/**
 * Persistent per-project long-term AI memory storing achieved work, next steps,
 * user preferences, creative decisions, palette/style facts, and open issues.
 */
data class AiLongTermMemory(
    val projectId: String = "",
    val compactedSummary: String = "",
    val achievedItems: List<String> = emptyList(),
    val nextSteps: List<String> = emptyList(),
    val styleAndPaletteFacts: List<String> = emptyList(),
    val userPreferences: List<String> = emptyList(),
    val keyDecisions: List<String> = emptyList(),
    val openIssues: List<String> = emptyList(),
    val lastCompactedAtMs: Long = 0L,
    val compactionCount: Int = 0,
    val estimatedTokens: Int = 0,
) {
    val totalFactsCount: Int
        get() = achievedItems.size + nextSteps.size + styleAndPaletteFacts.size +
            userPreferences.size + keyDecisions.size + openIssues.size

    val hasContent: Boolean
        get() = compactedSummary.isNotBlank() || totalFactsCount > 0
}

/**
 * Result of compacting older chat history into structured long-term memory.
 */
data class AiCompactionResult(
    val updatedMemory: AiLongTermMemory,
    val keptRecentMessages: List<AiChatMessage>,
    val compactedMessageCount: Int,
    val savedEstimatedTokens: Int,
)

object AiStudioMemoryManager {

    const val AUTO_COMPACT_MESSAGE_THRESHOLD = 10
    const val AUTO_COMPACT_TOKEN_THRESHOLD = 2_200
    const val KEEP_RECENT_MESSAGES = 4
    private const val MAX_ITEMS_PER_BUCKET = 12
    private const val MAX_SUMMARY_CHARS = 900

    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        return ((text.length + 3) / 4).coerceAtLeast(1)
    }

    fun estimateConversationTokens(messages: List<AiChatMessage>, memory: AiLongTermMemory): Int {
        val msgChars = messages.sumOf { msg ->
            msg.text.length +
                msg.toolBlocks.sumOf { it.displayTitle.length + it.summary.length + 24 } +
                (msg.planCard?.let { it.objective.length + it.summary.length + it.steps.sumOf { s -> s.title.length + s.goal.length } } ?: 0)
        }
        val memChars = memory.compactedSummary.length +
            memory.achievedItems.sumOf { it.length } +
            memory.nextSteps.sumOf { it.length } +
            memory.styleAndPaletteFacts.sumOf { it.length } +
            memory.userPreferences.sumOf { it.length } +
            memory.keyDecisions.sumOf { it.length } +
            memory.openIssues.sumOf { it.length }
        return ((msgChars + memChars + 3) / 4).coerceAtLeast(0)
    }

    fun isApproachingTokenLimit(messages: List<AiChatMessage>, memory: AiLongTermMemory): Boolean {
        return estimateConversationTokens(messages, memory) >= (AUTO_COMPACT_TOKEN_THRESHOLD * 65) / 100
    }

    fun needsCompaction(messages: List<AiChatMessage>, memory: AiLongTermMemory): Boolean {
        val nonSyntheticCount = messages.count { !it.isError && !it.wasCompacted }
        if (nonSyntheticCount <= KEEP_RECENT_MESSAGES) return false
        return nonSyntheticCount > AUTO_COMPACT_MESSAGE_THRESHOLD ||
            estimateConversationTokens(messages, memory) >= AUTO_COMPACT_TOKEN_THRESHOLD
    }

    /**
     * Deterministically compacts older messages into structured memory buckets so compaction
     * ALWAYS succeeds even offline, without token-limit failures, while preserving recent raw turns.
     */
    fun compactLocally(
        messages: List<AiChatMessage>,
        currentMemory: AiLongTermMemory,
        keepRecent: Int = KEEP_RECENT_MESSAGES,
        nowMs: Long = System.currentTimeMillis(),
    ): AiCompactionResult {
        if (messages.size <= keepRecent) {
            val est = estimateConversationTokens(messages, currentMemory)
            return AiCompactionResult(
                updatedMemory = currentMemory.copy(estimatedTokens = est),
                keptRecentMessages = messages,
                compactedMessageCount = 0,
                savedEstimatedTokens = 0,
            )
        }

        val tokensBefore = estimateConversationTokens(messages, currentMemory)
        val splitIdx = (messages.size - keepRecent).coerceAtLeast(1)
        val older = messages.subList(0, splitIdx)
        val recent = messages.subList(splitIdx, messages.size)

        val achieved = currentMemory.achievedItems.toMutableList()
        val nextSteps = currentMemory.nextSteps.toMutableList()
        val styleFacts = currentMemory.styleAndPaletteFacts.toMutableList()
        val prefs = currentMemory.userPreferences.toMutableList()
        val decisions = currentMemory.keyDecisions.toMutableList()
        val issues = currentMemory.openIssues.toMutableList()
        val summaryBits = mutableListOf<String>()
        if (currentMemory.compactedSummary.isNotBlank()) {
            summaryBits.add(currentMemory.compactedSummary.trim())
        }

        for (msg in older) {
            if (msg.wasCompacted) continue
            val clean = msg.text.replace(Regex("\\s+"), " ").trim()
            if (msg.isError) {
                if (clean.isNotBlank()) addUniqueCapped(issues, clean.take(110))
                continue
            }
            if (msg.role == AiChatRole.USER) {
                if (clean.isNotBlank()) {
                    summaryBits.add("User: ${clean.take(120)}")
                    extractUserPreferences(clean).forEach { addUniqueCapped(prefs, it) }
                    extractPaletteOrStyle(clean).forEach { addUniqueCapped(styleFacts, it) }
                }
            } else {
                if (clean.isNotBlank()) {
                    summaryBits.add("AI: ${clean.take(140)}")
                    extractPaletteOrStyle(clean).forEach { addUniqueCapped(styleFacts, it) }
                }
                msg.toolBlocks.forEach { block ->
                    when (block.status) {
                        AiToolCallStatus.DONE -> addUniqueCapped(achieved, "${block.displayTitle}: ${block.summary}".take(110))
                        AiToolCallStatus.ERROR -> addUniqueCapped(issues, "${block.displayTitle} failed: ${block.summary}".take(110))
                        else -> Unit
                    }
                }
                msg.planCard?.let { plan ->
                    addUniqueCapped(decisions, "Plan: ${plan.objective}".take(110))
                    if (plan.styleNotes.isNotBlank()) addUniqueCapped(styleFacts, plan.styleNotes.take(110))
                    if (plan.paletteHexes.isNotEmpty()) {
                        addUniqueCapped(styleFacts, "Palette: ${plan.paletteHexes.take(6).joinToString(", ")}")
                    }
                    if (!plan.isExecuted) {
                        plan.steps.take(4).forEach { s ->
                            if (!s.alreadyExists) addUniqueCapped(nextSteps, "${s.title}: ${s.goal}".take(110))
                        }
                    } else {
                        addUniqueCapped(achieved, "Executed plan: ${plan.objective}".take(110))
                    }
                    plan.nextSuggestions.take(3).forEach { addUniqueCapped(nextSteps, it.take(110)) }
                }
            }
        }

        val mergedSummary = summaryBits
            .distinct()
            .joinToString(" | ")
            .let { if (it.length > MAX_SUMMARY_CHARS) "…" + it.takeLast(MAX_SUMMARY_CHARS - 1) else it }

        val updated = currentMemory.copy(
            compactedSummary = mergedSummary,
            achievedItems = achieved.takeLast(MAX_ITEMS_PER_BUCKET),
            nextSteps = nextSteps.takeLast(MAX_ITEMS_PER_BUCKET),
            styleAndPaletteFacts = styleFacts.takeLast(MAX_ITEMS_PER_BUCKET),
            userPreferences = prefs.takeLast(MAX_ITEMS_PER_BUCKET),
            keyDecisions = decisions.takeLast(MAX_ITEMS_PER_BUCKET),
            openIssues = issues.takeLast(8),
            lastCompactedAtMs = nowMs,
            compactionCount = currentMemory.compactionCount + 1,
        )
        val tokensAfter = estimateConversationTokens(recent, updated)
        return AiCompactionResult(
            updatedMemory = updated.copy(estimatedTokens = tokensAfter),
            keptRecentMessages = recent,
            compactedMessageCount = older.size,
            savedEstimatedTokens = (tokensBefore - tokensAfter).coerceAtLeast(0),
        )
    }

    /**
     * Merges newly observed achievements, decisions, next steps, style notes, and issues after any turn.
     */
    fun recordTurnOutcome(
        memory: AiLongTermMemory,
        userPrompt: String,
        assistantReply: String,
        toolBlocks: List<AiToolCallBlockItem>,
        planCard: AiPlanCardData? = null,
        extraAchieved: List<String> = emptyList(),
        extraNextSteps: List<String> = emptyList(),
        extraDecisions: List<String> = emptyList(),
        extraIssues: List<String> = emptyList(),
        currentMessages: List<AiChatMessage> = emptyList(),
    ): AiLongTermMemory {
        val achieved = memory.achievedItems.toMutableList()
        val nextSteps = memory.nextSteps.toMutableList()
        val styleFacts = memory.styleAndPaletteFacts.toMutableList()
        val prefs = memory.userPreferences.toMutableList()
        val decisions = memory.keyDecisions.toMutableList()
        val issues = memory.openIssues.toMutableList()

        extractUserPreferences(userPrompt).forEach { addUniqueCapped(prefs, it) }
        extractPaletteOrStyle(userPrompt).forEach { addUniqueCapped(styleFacts, it) }
        extractPaletteOrStyle(assistantReply).forEach { addUniqueCapped(styleFacts, it) }

        toolBlocks.forEach { block ->
            when (block.status) {
                AiToolCallStatus.DONE -> addUniqueCapped(achieved, "${block.displayTitle}: ${block.summary}".take(110))
                AiToolCallStatus.ERROR -> addUniqueCapped(issues, "${block.displayTitle}: ${block.summary}".take(110))
                else -> Unit
            }
        }
        extraAchieved.forEach { addUniqueCapped(achieved, it.take(110)) }
        extraDecisions.forEach { addUniqueCapped(decisions, it.take(110)) }
        extraIssues.forEach { addUniqueCapped(issues, it.take(110)) }

        if (planCard != null) {
            addUniqueCapped(decisions, "Plan: ${planCard.objective}".take(110))
            if (planCard.styleNotes.isNotBlank()) addUniqueCapped(styleFacts, planCard.styleNotes.take(110))
            if (planCard.paletteHexes.isNotEmpty()) {
                addUniqueCapped(styleFacts, "Palette: ${planCard.paletteHexes.take(6).joinToString(", ")}")
            }
            if (!planCard.isExecuted) {
                nextSteps.clear()
                planCard.steps.filter { !it.alreadyExists }.take(8).forEach { s ->
                    addUniqueCapped(nextSteps, "${s.title}: ${s.goal}".take(110))
                }
            }
            planCard.nextSuggestions.take(4).forEach { addUniqueCapped(nextSteps, it.take(110)) }
        }
        if (extraNextSteps.isNotEmpty()) {
            extraNextSteps.forEach { addUniqueCapped(nextSteps, it.take(110)) }
        }

        val updated = memory.copy(
            achievedItems = achieved.takeLast(MAX_ITEMS_PER_BUCKET),
            nextSteps = nextSteps.takeLast(MAX_ITEMS_PER_BUCKET),
            styleAndPaletteFacts = styleFacts.takeLast(MAX_ITEMS_PER_BUCKET),
            userPreferences = prefs.takeLast(MAX_ITEMS_PER_BUCKET),
            keyDecisions = decisions.takeLast(MAX_ITEMS_PER_BUCKET),
            openIssues = issues.takeLast(8),
        )
        return updated.copy(estimatedTokens = estimateConversationTokens(currentMessages, updated))
    }

    /**
     * Retrieves the highest-signal subset of memory relevant to the current user request so prompts
     * stay compact (preventing MAX_TOKENS) while preserving continuity across long sessions.
     */
    fun buildPromptMemoryBlock(memory: AiLongTermMemory, userPrompt: String): String {
        if (!memory.hasContent) return "STUDIO_MEMORY: Empty (fresh session)."
        val keywords = userPrompt.lowercase()
            .split(Regex("[^a-z0-9#]+"))
            .filter { it.length >= 4 }
            .toSet()

        fun prioritize(items: List<String>, maxCount: Int): List<String> {
            if (items.size <= maxCount) return items
            val matched = items.filter { item -> keywords.any { kw -> item.lowercase().contains(kw) } }
            val recent = items.takeLast(maxCount)
            return (matched + recent).distinct().takeLast(maxCount)
        }

        return buildString {
            appendLine("STUDIO_MEMORY (compactions=${memory.compactionCount}):")
            if (memory.compactedSummary.isNotBlank()) {
                appendLine("- Session summary: ${memory.compactedSummary.take(480)}")
            }
            if (memory.userPreferences.isNotEmpty()) {
                appendLine("- User prefs: ${prioritize(memory.userPreferences, 5).joinToString("; ")}")
            }
            if (memory.styleAndPaletteFacts.isNotEmpty()) {
                appendLine("- Style & palette: ${prioritize(memory.styleAndPaletteFacts, 5).joinToString("; ")}")
            }
            if (memory.achievedItems.isNotEmpty()) {
                appendLine("- Achieved so far: ${prioritize(memory.achievedItems, 6).joinToString("; ")}")
            }
            if (memory.keyDecisions.isNotEmpty()) {
                appendLine("- Key decisions: ${prioritize(memory.keyDecisions, 4).joinToString("; ")}")
            }
            if (memory.nextSteps.isNotEmpty()) {
                appendLine("- Next steps: ${prioritize(memory.nextSteps, 5).joinToString("; ")}")
            }
            if (memory.openIssues.isNotEmpty()) {
                appendLine("- Open issues: ${memory.openIssues.takeLast(4).joinToString("; ")}")
            }
        }.trim()
    }

    /**
     * Compact live inventory of what ALREADY exists on the canvas so both Plan and Draw modes
     * inspect before acting and reuse existing layers/assets instead of duplicating work.
     */
    fun buildCompactCanvasInventory(
        project: ProjectData,
        currentFrameIndex: Int,
        activeLayerIndex: Int,
        symbols: List<SymbolItem>,
    ): String {
        val safeF = currentFrameIndex.coerceIn(0, (project.frameCount - 1).coerceAtLeast(0))
        val layerLines = project.layers.mapIndexed { idx, layer ->
            val frame = layer.frames.getOrNull(safeF)
            val strokes = frame?.elements?.size ?: 0
            val totalStrokes = layer.frames.sumOf { it.elements.size }
            val hasImg = !layer.staticImagePath.isNullOrBlank() || !frame?.backgroundImagePath.isNullOrBlank()
            val tags = buildList {
                if (idx == activeLayerIndex) add("active")
                if (!layer.isVisible) add("hidden")
                if (layer.isLocked) add("locked")
                if (layer.clipToLayerBelow) add("clipped")
                if (hasImg) add("image")
                if (layer.blendMode.name != "NORMAL") add(layer.blendMode.name)
            }
            val activeBounds = frame?.let(com.example.ai.artist.AiArtistQualityPolicy::computeFrameWorldBounds)
            val bboxNote = activeBounds?.let { b ->
                ", bbox=x[${"%.2f".format(b.minX)}..${"%.2f".format(b.maxX)}],y[${"%.2f".format(b.minY)}..${"%.2f".format(b.maxY)}]"
            }.orEmpty()
            val labelPreview = frame?.elements
                ?.asSequence()
                ?.filter { !it.isHidden && !it.isEraser }
                ?.mapNotNull { el ->
                    el.label?.trim()?.takeIf { it.isNotEmpty() } ?: el.shapeKind?.name
                }
                ?.distinct()
                ?.take(3)
                ?.joinToString(",")
                ?.takeIf { it.isNotEmpty() }
                ?.let { ", parts=$it" }
                .orEmpty()
            val frameBounds = layer.frames.mapIndexedNotNull { fIdx, f ->
                com.example.ai.artist.AiArtistQualityPolicy.computeFrameWorldBounds(f)?.let { fIdx to it }
            }
            val motionNote = if (frameBounds.size >= 2) {
                val lowest = frameBounds.maxByOrNull { it.second.maxY }
                val highest = frameBounds.minByOrNull { it.second.minY }
                val leftMost = frameBounds.minByOrNull { it.second.minX }
                val rightMost = frameBounds.maxByOrNull { it.second.maxX }
                if (lowest != null && highest != null && leftMost != null && rightMost != null) {
                    val ySpread = lowest.second.maxY - highest.second.maxY
                    val xSpread = rightMost.second.maxX - leftMost.second.maxX
                    if (ySpread > 0.02f || xSpread > 0.02f) {
                        val xPart = if (xSpread > 0.05f) {
                            ",x[${"%.2f".format(leftMost.second.minX)}..${"%.2f".format(rightMost.second.maxX)}]"
                        } else ""
                        ", motion=y[${"%.2f".format(highest.second.minY)}..${"%.2f".format(lowest.second.maxY)}]" +
                            " low@F${lowest.first + 1}:y=${"%.2f".format(lowest.second.maxY)}" +
                            " high@F${highest.first + 1}:y=${"%.2f".format(highest.second.minY)}$xPart"
                    } else ""
                } else ""
            } else ""
            "L$idx \"${layer.name}\" (F${safeF + 1}:${strokes}el, all:${totalStrokes}el" +
                "${if (tags.isNotEmpty()) ", ${tags.joinToString("/")}" else ""}$bboxNote$motionNote$labelPreview)"
        }
        val bgHex = "#%06X".format(project.backgroundColorArgb and 0xFFFFFFL)
        val assetPreview = symbols.take(10).joinToString(", ") { "\"${it.name}\"" }.ifBlank { "none" }
        val markerPreview = project.sceneMarkers.take(6).joinToString(", ") { "F${it.frameIndex + 1}:${it.name}" }.ifBlank { "none" }

        return buildString {
            appendLine("EXISTING_PROJECT_STATE:")
            appendLine("- Title: \"${project.title}\" | ${project.frameCount}F @ ${project.fps}fps | Active: F${safeF + 1} | Aspect: ${"%.2f".format(project.aspectRatio)} | BG: $bgHex")
            appendLine("- Layers (${project.layers.size}): ${if (layerLines.isEmpty()) "none" else layerLines.joinToString(" | ")}")
            appendLine("- Saved assets (${symbols.size}): $assetPreview")
            appendLine("- Markers: $markerPreview")
        }.trim()
    }

    private fun extractUserPreferences(text: String): List<String> {
        val lower = text.lowercase()
        val out = mutableListOf<String>()
        val cues = listOf("always ", "never ", "prefer ", "keep ", "style:", "make sure ", "don't ", "do not ", "remember ")
        if (cues.any { it in lower }) {
            out.add(text.trim().take(100))
        }
        return out
    }

    private fun extractPaletteOrStyle(text: String): List<String> {
        val hexes = Regex("#[0-9A-Fa-f]{6}").findAll(text).map { it.value.uppercase() }.distinct().toList()
        val out = mutableListOf<String>()
        if (hexes.isNotEmpty()) {
            out.add("Colors: ${hexes.take(6).joinToString(", ")}")
        }
        val lower = text.lowercase()
        val styleWords = listOf(
            "anime cel", "cartoon", "watercolor", "gouache", "comic ink", "chibi",
            "pixel art", "cyberpunk", "noir", "isometric", "cel-shaded", "storybook",
        ).filter { it in lower }
        if (styleWords.isNotEmpty()) {
            out.add("Style: ${styleWords.joinToString(", ")}")
        }
        return out
    }

    private fun addUniqueCapped(list: MutableList<String>, item: String) {
        val clean = item.trim()
        if (clean.isEmpty()) return
        val existingIdx = list.indexOfFirst { it.equals(clean, ignoreCase = true) }
        if (existingIdx >= 0) {
            list.removeAt(existingIdx)
        }
        list.add(clean)
        while (list.size > MAX_ITEMS_PER_BUCKET + 4) {
            list.removeAt(0)
        }
    }

    private fun memoryFile(dir: File, projectId: String): File {
        val safeId = projectId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return File(dir, "$safeId.json")
    }

    fun load(dir: File, projectId: String): AiLongTermMemory {
        val file = memoryFile(dir, projectId)
        if (!file.exists()) return AiLongTermMemory(projectId = projectId)
        return runCatching {
            val o = JSONObject(file.readText())
            AiLongTermMemory(
                projectId = o.optString("projectId", projectId),
                compactedSummary = o.optString("compactedSummary", ""),
                achievedItems = parseStringList(o.optJSONArray("achievedItems")),
                nextSteps = parseStringList(o.optJSONArray("nextSteps")),
                styleAndPaletteFacts = parseStringList(o.optJSONArray("styleAndPaletteFacts")),
                userPreferences = parseStringList(o.optJSONArray("userPreferences")),
                keyDecisions = parseStringList(o.optJSONArray("keyDecisions")),
                openIssues = parseStringList(o.optJSONArray("openIssues")),
                lastCompactedAtMs = o.optLong("lastCompactedAtMs", 0L),
                compactionCount = o.optInt("compactionCount", 0),
                estimatedTokens = o.optInt("estimatedTokens", 0),
            )
        }.getOrElse { AiLongTermMemory(projectId = projectId) }
    }

    fun save(dir: File, memory: AiLongTermMemory) {
        if (!dir.exists()) dir.mkdirs()
        val file = memoryFile(dir, memory.projectId)
        val tmp = File(dir, "${file.name}.tmp")
        val o = JSONObject().apply {
            put("projectId", memory.projectId)
            put("compactedSummary", memory.compactedSummary)
            put("achievedItems", JSONArray(memory.achievedItems))
            put("nextSteps", JSONArray(memory.nextSteps))
            put("styleAndPaletteFacts", JSONArray(memory.styleAndPaletteFacts))
            put("userPreferences", JSONArray(memory.userPreferences))
            put("keyDecisions", JSONArray(memory.keyDecisions))
            put("openIssues", JSONArray(memory.openIssues))
            put("lastCompactedAtMs", memory.lastCompactedAtMs)
            put("compactionCount", memory.compactionCount)
            put("estimatedTokens", memory.estimatedTokens)
        }
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(o.toString())
            tmp.delete()
        }
    }

    fun clear(dir: File, projectId: String) {
        val file = memoryFile(dir, projectId)
        if (file.exists()) file.delete()
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { arr.optString(it, "").trim() }.filter { it.isNotEmpty() }
    }
}

/**
 * Helper to detect `MAX_TOKENS` / `ResponseStoppedException` across Firebase AI Logic versions
 * and produce clean, user-friendly recovery messages.
 */
fun Throwable.isMaxTokenStop(): Boolean {
    val chain = generateSequence(this) { it.cause }.take(6).toList()
    // A provider balance refusal also mentions max_tokens ("you can only afford N tokens").
    // That is a credit problem, not a truncated response, so it must not be reported as one.
    val creditRefusal = chain.any { cur ->
        val msg = cur.message.orEmpty().lowercase()
        "requires more credits" in msg ||
            "insufficient credit" in msg ||
            "not enough credit" in msg ||
            "http 402" in msg ||
            "payment required" in msg
    }
    if (creditRefusal) return false
    return chain.any { cur ->
        val name = cur::class.simpleName.orEmpty().lowercase()
        val msg = cur.message.orEmpty().lowercase()
        "responsestopped" in name ||
            "max_token" in msg ||
            "max token" in msg ||
            "maximum token" in msg ||
            "token limit" in msg ||
            "content generation stopped" in msg
    }
}

fun formatFriendlyAiError(e: Throwable): String {
    if (e is AiExhaustedRetriesException) {
        return e.message ?: "Stopped after ${e.maxRetries} retries. Reason: ${e.lastReason}"
    }
    val raw = e.localizedMessage?.trim().orEmpty()
    val lower = raw.lowercase()
    return when {
        "requires more credits" in lower ||
            "insufficient credit" in lower ||
            "not enough credit" in lower ||
            "http 402" in lower ||
            "payment required" in lower ->
            "The provider account has no credit left for this request. Top up the provider account, or pick a cheaper model in Settings."
        e.isMaxTokenStop() ->
            "Response reached the model output limit. Tap Compact & Retry or switch to a shorter step."
        "quota" in lower || "billing" in lower || "blaze" in lower || "429" in lower || "rate limit" in lower ->
            "Rate limit or quota reached (HTTP 429). Wait briefly or switch models in Settings."
        "app check" in lower ->
            "App Check rejected this request. Verify App Check setup for this build."
        "timeout" in lower || "deadline" in lower ->
            "The model took too long to respond. Try Gemini 3.5 Flash-Lite or a simpler request."
        "not found for account" in lower || ("function '" in lower && "not found" in lower) ->
            "This model isn't enabled for your NVIDIA account (HTTP 404). Open Settings and pick Nemotron 3.5 Lightning 30B or Nemotron 3 Nano Omni 30B."
        "too much branching" in lower || "specified schema produces" in lower ->
            "The model rejected a complex response schema. Retrying in compact JSON mode usually fixes this — tap Retry."
        "http 410" in lower || "end of life" in lower || "endpoint has reached its end" in lower || "model retired" in lower ->
            "This model endpoint has been retired by the provider (HTTP 410). Pick a newer model in Settings."
        "enable-multimodal" in lower || "multimodal processing is not enabled" in lower || "received multimodal data" in lower || "does not support image" in lower ->
            "This model does not accept image attachments. We automatically switch to text-only, or choose a vision-capable model."
        "content safety screening" in lower ->
            "The provider's image safety screen is temporarily unavailable. Retry in a moment or send without an image attachment."
        raw.isNotBlank() -> raw.take(180)
        else -> "AI request could not complete. Please retry."
    }
}
