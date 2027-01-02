package com.example.ai.artist

import java.util.Locale

/**
 * Raised when a provider reports that the request did not fit in the model's context
 * window. This is distinct from an ordinary HTTP 400 validation failure and triggers an
 * immediate compaction + retry instead of the generic error path.
 */
class AiContextLimitException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/**
 * Token budget for one artist model call.
 *
 * The budget is derived from provider-reported model metadata when it exists, and from a
 * conservative configurable fallback otherwise. It never assumes a provider supports the
 * maximum allowed window.
 */
data class AiContextBudget(
    val contextWindowTokens: Int,
    val maxOutputTokens: Int,
    val reserveTokens: Int,
    val source: String,
) {
    /** Tokens available for the input prompt after reserving output capacity and overhead. */
    val inputCapacityTokens: Int
        get() = (contextWindowTokens - maxOutputTokens - reserveTokens).coerceAtLeast(1024)

    /** Character budget for the input prompt, using the manager's conservative ratio. */
    val inputCapacityChars: Int
        get() = (inputCapacityTokens * AiArtistContextManager.CHARS_PER_TOKEN).toInt()

    /**
     * Normal working target for the prompt.
     *
     * Staying well under the hard window keeps latency and cost sane while leaving
     * headroom for the studio snapshot, the stage directive and the rendered image.
     */
    val softTargetTokens: Int
        get() = minOf(inputCapacityTokens, AiArtistContextManager.DEFAULT_PROMPT_TOKEN_TARGET)

    /** Character budget for the normal working target. */
    val softTargetChars: Int
        get() = (softTargetTokens * AiArtistContextManager.CHARS_PER_TOKEN).toInt()
}

/**
 * One logical block of the artist working memory.
 *
 * Sections are assembled in priority order instead of being cut at an arbitrary character
 * offset, so a truncated prompt never loses the user's original request, the layer registry
 * or the active task in the middle of a block.
 */
data class AiContextSection(
    val name: String,
    val body: String,
    /** Protected sections are never dropped entirely; they are reduced instead. */
    val protected: Boolean,
    /** Higher priority survives reduction longest. */
    val priority: Int,
)

/**
 * Result of assembling a prompt within a character budget.
 */
data class AiContextAssembly(
    val text: String,
    val estimatedTokens: Int,
    val charBudget: Int,
    val compactedSections: List<String>,
    val droppedSections: List<String>,
    val wasCompacted: Boolean,
)

/**
 * Provider-aware context budgeting, section-aware compaction and context-limit recovery for
 * the Native AI Artist.
 *
 * Why this exists: the artist loop used to cut the working-memory summary with a blind
 * `take(4000)`. Because the original user request was emitted last, a long task silently
 * deleted the user's own instructions from the prompt, and input-context-overflow errors
 * were indistinguishable from ordinary HTTP 400 failures.
 */
object AiArtistContextManager {

    /** Conservative average characters per token for mixed English + JSON payloads. */
    const val CHARS_PER_TOKEN = 3.5

    /** Fallback context window when the provider does not report one. */
    const val DEFAULT_FALLBACK_CONTEXT_TOKENS = 230_000

    /** Hard ceiling the fallback may be configured up to. */
    const val MAX_FALLBACK_CONTEXT_TOKENS = 250_000

    /** Tokens reserved for provider-side overhead (system prompt, safety wrappers, framing). */
    const val DEFAULT_RESERVE_TOKENS = 3_072

    /**
     * Normal working target for one artist prompt, in tokens.
     *
     * The hard limit is the provider's real context window; this is the size we aim for
     * in normal operation so that a long task stays fast and cheap.
     */
    const val DEFAULT_PROMPT_TOKEN_TARGET = 24_000

    /** Target used when the provider reports an actual context-limit error. */
    const val TIGHT_PROMPT_TOKEN_TARGET = 6_000

    // ------------------------------------------------------------------------------------------
    // Estimation & budget
    // ------------------------------------------------------------------------------------------

    /** Estimates the token footprint of [text]. Deliberately conservative (rounds up). */
    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        val approx = text.length / CHARS_PER_TOKEN
        return kotlin.math.ceil(approx).toInt().coerceAtLeast(1)
    }

    /**
     * Builds the budget for a provider.
     *
     * Priority order:
     *  1. Provider-reported model context-window metadata.
     *  2. A configurable fallback (default 230 000), clamped to [MAX_FALLBACK_CONTEXT_TOKENS].
     */
    fun budgetFor(
        capabilities: AiModelCapabilities,
        fallbackContextTokens: Int = DEFAULT_FALLBACK_CONTEXT_TOKENS,
    ): AiContextBudget {
        val fallback = fallbackContextTokens.coerceIn(8_192, MAX_FALLBACK_CONTEXT_TOKENS)
        val declared = capabilities.contextWindowTokens
        val window = if (declared > 0) declared else fallback
        val output = capabilities.maxOutputTokens.coerceAtLeast(1_024)
        return AiContextBudget(
            contextWindowTokens = window,
            maxOutputTokens = output,
            reserveTokens = DEFAULT_RESERVE_TOKENS,
            source = if (declared > 0) "provider_metadata" else "fallback",
        )
    }

    // ------------------------------------------------------------------------------------------
    // Context-limit error detection
    // ------------------------------------------------------------------------------------------

    private val CONTEXT_MARKERS = listOf(
        "context", "token", "prompt", "input", "length", "too long", "too large", "window",
    )

    private val LIMIT_MARKERS = listOf(
        "exceed", "too long", "too large", "limit", "maximum", "overflow", "insufficient", "truncat",
    )

    /**
     * Detects a provider error that means "your input did not fit in the context window".
     *
     * Ordinary HTTP 400 / 401 / 403 validation failures are NOT context-limit errors and
     * must never be silently retried with a different prompt.
     */
    fun isContextLimitError(error: Throwable?): Boolean {
        if (error == null) return false
        val messages = buildList {
            var current: Throwable? = error
            var guard = 0
            while (current != null && guard < 6) {
                current.message?.let { add(it) }
                current = current.cause
                guard++
            }
        }
        return messages.any { raw ->
            val m = raw.lowercase(Locale.ROOT)
            val hasContextMarker = CONTEXT_MARKERS.any { m.contains(it) }
            val hasLimitMarker = LIMIT_MARKERS.any { m.contains(it) }
            hasContextMarker && hasLimitMarker
        }
    }

    // ------------------------------------------------------------------------------------------
    // Section-aware assembly
    // ------------------------------------------------------------------------------------------

    /**
     * Splits the artist working memory into priority-ordered sections.
     *
     * The original user request and the objective are emitted FIRST so that no amount of
     * reduction can remove them from the prompt.
     */
    fun buildSections(
        state: ArtistTaskState,
        spatialContextSummary: String = "",
    ): List<AiContextSection> {
        val sections = mutableListOf<AiContextSection>()

        val request = buildString {
            appendLine("ORIGINAL_REQUEST: ${state.originalRequest}")
            appendLine("OBJECTIVE: ${state.mainObjective}")
            if (state.styleNotes.isNotBlank()) appendLine("STYLE: ${state.styleNotes}")
            if (state.paletteHexes.isNotEmpty()) appendLine("PALETTE: ${state.paletteHexes.joinToString(", ")}")
            if (state.completionCriteria.isNotEmpty()) {
                appendLine("COMPLETION_CRITERIA: ${state.completionCriteria.joinToString(" | ")}")
            }
        }.trim()

        sections.add(AiContextSection("REQUEST", request, protected = true, priority = 0))

        val identity = buildString {
            appendLine(
                "ACTIVE_FRAME: F${state.activeFrameIndex + 1} | ACTIVE_LAYER_ID: ${state.activeLayerId ?: "none"}" +
                    " | PROJECT_REVISION: ${state.projectRevision}",
            )
            if (state.lastProgressLabel.isNotBlank()) appendLine("PROGRESS: ${state.lastProgressLabel}")
            appendLine("EXECUTION: batch=${state.executionBatch + 1} calls=${state.totalModelCalls}/${state.maxTotalModelCalls} compaction=${state.contextCompactionCount}")
        }.trim()

        sections.add(AiContextSection("IDENTITY", identity, protected = true, priority = 1))

        val scene = state.sceneModel.toPromptLines().joinToString("\n")
        if (scene.isNotBlank()) {
            sections.add(AiContextSection("SCENE", scene, protected = true, priority = 2))
        }

        val registry = buildLayerRegistrySection(state)
        if (registry.isNotBlank()) {
            sections.add(AiContextSection("LAYER_REGISTRY", registry, protected = true, priority = 3))
        }

        val tasks = buildAnimationTaskSection(state)
        if (tasks.isNotBlank()) {
            sections.add(AiContextSection("ANIMATION_TASKS", tasks, protected = true, priority = 4))
        }

        val stages = buildString {
            state.stages.forEachIndexed { idx, s ->
                val mark = if (idx == state.activeStageIndex) "-> " else "   "
                appendLine(
                    "$mark[${idx + 1}] ${s.title} (${s.layerRole.name} -> \"${s.targetLayerName}\")" +
                        " : ${s.status.name} (attempts ${s.attempts}/${s.maxAttempts})" +
                        if (s.notes.isNotBlank()) " - ${s.notes}" else "",
                )
            }
        }.trim()

        if (stages.isNotBlank()) {
            sections.add(AiContextSection("STAGES", stages, protected = true, priority = 5))
        }

        if (state.pendingUserNotes.isNotEmpty()) {
            sections.add(
                AiContextSection(
                    "USER_STEERING",
                    "NEW_USER_STEERING_INSTRUCTIONS (HIGH PRIORITY - preserve completed work): " +
                        state.pendingUserNotes.joinToString(" | "),
                    protected = true,
                    priority = 6,
                ),
            )
        }
        if (state.declinedOpSignatures.isNotEmpty()) {
            sections.add(
                AiContextSection(
                    "COLLABORATION_RULE",
                    "HUMAN_COLLAB_NOTE: ${state.declinedOpSignatures.size} requested edit(s) on human-authored artwork were DECLINED by the user. Leave those human edits untouched, do NOT retry them, and continue remaining work cleanly.",
                    protected = true,
                    priority = 7,
                ),
            )
        }

        // ---- optional sections (dropped first when the budget is tight) ----
        if (spatialContextSummary.isNotBlank()) {
            sections.add(
                AiContextSection(
                    "SPATIAL_GRID",
                    spatialContextSummary.take(600),
                    protected = false,
                    priority = 9,
                ),
            )
        }
        if (state.identifiedIssues.isNotEmpty()) {
            sections.add(
                AiContextSection(
                    "OPEN_ISSUES",
                    "OPEN_ISSUES: " + state.identifiedIssues.takeLast(5).joinToString(" | "),
                    protected = false,
                    priority = 10,
                ),
            )
        }
        if (state.correctionsApplied.isNotEmpty()) {
            sections.add(
                AiContextSection(
                    "CORRECTIONS_DONE",
                    "CORRECTIONS_DONE: " + state.correctionsApplied.takeLast(5).joinToString(" | "),
                    protected = false,
                    priority = 11,
                ),
            )
        }
        if (state.decisions.isNotEmpty()) {
            sections.add(
                AiContextSection(
                    "RECENT_DECISIONS",
                    "RECENT_DECISIONS: " + state.decisions.takeLast(4).joinToString(" | "),
                    protected = false,
                    priority = 12,
                ),
            )
        }
        if (state.lastReconciliationSummary.isNotBlank()) {
            sections.add(
                AiContextSection(
                    "RECONCILIATION",
                    "RECONCILIATION: ${state.lastReconciliationSummary}",
                    protected = false,
                    priority = 13,
                ),
            )
        }
        if (state.lastCritique.isNotBlank()) {
            sections.add(
                AiContextSection("LAST_CRITIQUE", "LAST_CRITIQUE: ${state.lastCritique.take(400)}", protected = false, priority = 14),
            )
        }

        return sections
    }

    private fun buildLayerRegistrySection(state: ArtistTaskState): String {
        if (state.layerEntries.isEmpty()) {
            if (state.layerRegistry.isEmpty()) return ""
            return "LAYER_REGISTRY: " + state.layerRegistry.entries.joinToString(", ") { "${it.key}=${it.value}" }
        }
        val sb = StringBuilder()
        sb.appendLine("LAYER_REGISTRY (reuse exact layerId - NEVER create duplicate layers for the same purpose or across frames):")
        state.layerEntries.values.sortedBy { it.orderIndex }.forEach { e ->
            val doneStr = if (e.completedFrames.isEmpty()) "empty" else e.completedFrames.sorted().joinToString(",") { "F${it + 1}" }
            val flags = buildList {
                if (e.isLocked) add("locked")
                if (!e.isVisible) add("hidden")
                if (e.characterOrObject.isNotBlank()) add("char=${e.characterOrObject}")
            }.joinToString(",")
            sb.appendLine(
                "  - #${e.orderIndex} \"${e.name}\" id=${e.layerId} purpose=${e.purpose}" +
                    " frames=[$doneStr] status=${e.status.name}" + if (flags.isNotEmpty()) " ($flags)" else "",
            )
        }
        return sb.toString().trim()
    }

    private fun buildAnimationTaskSection(state: ArtistTaskState): String {
        if (state.animationTasks.isEmpty()) return ""
        val nextTask = AnimationTaskManager.nextActionableTask(state)
        val sb = StringBuilder()
        sb.appendLine("ANIMATION_TASKS (finish active IN_PROGRESS task before switching; ALWAYS pass exact layerId):")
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
            val corrStr = if (t.outstandingCorrections.isNotEmpty()) " fixes=[${t.outstandingCorrections.joinToString("; ")}]" else ""
            sb.appendLine(
                "$mark\"${t.title}\" layer=\"${t.layerName}\" ($idStr, role=${t.purpose})" +
                    " F${t.frameStart + 1}-F${t.frameEnd + 1} populated=[$popStr] done=[$doneStr]" +
                    " : ${t.status.name}$depStr$corrStr",
            )
        }
        return sb.toString().trim()
    }

    /**
     * Assembles the sections into a prompt body that fits [charBudget].
     *
     * Protected sections are never dropped. When the budget is too small they are *reduced*
     * (fewer registry lines, fewer scene objects) instead of being cut mid-line, so the
     * prompt always stays syntactically and semantically coherent.
     */
    fun assemble(sections: List<AiContextSection>, charBudget: Int): AiContextAssembly {
        val compacted = mutableListOf<String>()
        val dropped = mutableListOf<String>()

        fun render(list: List<AiContextSection>): String =
            list.joinToString("\n") { it.body }
                .replace("\n\n\n", "\n\n")
                .trim()

        // 1. Try the full set.
        var full = render(sections)
        if (full.length <= charBudget) {
            return AiContextAssembly(
                text = full,
                estimatedTokens = estimateTokens(full),
                charBudget = charBudget,
                compactedSections = emptyList(),
                droppedSections = emptyList(),
                wasCompacted = false,
            )
        }

        // 2. Drop optional sections (lowest priority first) until it fits.
        val optional = sections.filter { !it.protected }.sortedByDescending { it.priority }
        var kept = sections.toMutableList()
        for (section in optional) {
            kept = kept.filterNot { it.name == section.name }.toMutableList()
            dropped.add(section.name)
            full = render(kept)
            if (full.length <= charBudget) {
                return AiContextAssembly(
                    text = full,
                    estimatedTokens = estimateTokens(full),
                    charBudget = charBudget,
                    compactedSections = emptyList(),
                    droppedSections = dropped.toList(),
                    wasCompacted = true,
                )
            }
        }

        // 3. Still too large: reduce protected sections instead of cutting them.
        val originalByName = kept.associate { it.name to it.body }
        val reduced = kept.map { reduceSection(it) }.filter { it.body.isNotBlank() }
        for (section in reduced) {
            val orig = originalByName[section.name]
            if (orig != null && orig != section.body) compacted.add(section.name)
        }
        full = render(reduced)
        if (full.length > charBudget) {
            // Last resort: reduce again, harder.
            val prevByName = reduced.associate { it.name to it.body }
            val harder = reduced.map { reduceSection(it, hard = true) }.filter { it.body.isNotBlank() }
            harder.forEach { section ->
                if (prevByName[section.name] != section.body) compacted.add(section.name)
            }
            full = render(harder)
        }
        return AiContextAssembly(
            text = full,
            estimatedTokens = estimateTokens(full),
            charBudget = charBudget,
            compactedSections = compacted.distinct(),
            droppedSections = dropped.toList(),
            wasCompacted = true,
        )
    }

    /** Reduces one section without ever cutting a line in half. */
    private fun reduceSection(section: AiContextSection, hard: Boolean = false): AiContextSection {
        val lines = section.body.lines()
        if (lines.size <= 1) return section
        val keep = when {
            hard -> 1
            section.name == "LAYER_REGISTRY" -> 6
            section.name == "ANIMATION_TASKS" -> 4
            section.name == "STAGES" -> 6
            section.name == "SCENE" -> 12
            else -> (lines.size / 2).coerceAtLeast(1)
        }
        val kept = lines.take(keep)
        val suffix = if (lines.size > keep) "\n... ${lines.size - keep} more line(s) omitted to fit context budget" else ""
        return section.copy(body = kept.joinToString("\n") + suffix)
    }

    /**
     * Trims [text] to [maxChars] while keeping its HEAD intact.
     *
     * The working memory is emitted in priority order (request -> identity -> scene ->
     * layer registry -> tasks), so a head-biased trim keeps the authoritative blocks
     * instead of deleting them from the tail. The cut always lands on a line boundary.
     */
    fun trimPreservingHead(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val head = text.take(maxChars)
        val lastBreak = head.lastIndexOf('\n')
        val kept = if (lastBreak > maxChars / 2) head.take(lastBreak) else head
        return kept.trimEnd() + "\n... [context budget reached - remaining detail omitted]"
    }

    /**
     * Convenience: builds the budgeted working-memory summary for [state].
     */
    fun buildWorkingMemory(
        state: ArtistTaskState,
        budget: AiContextBudget,
        tokenTarget: Int = budget.softTargetTokens,
        spatialContextSummary: String = "",
    ): Pair<String, AiContextAssembly> {
        val sections = buildSections(state, spatialContextSummary = spatialContextSummary)
        val charBudget = (tokenTarget.coerceIn(1_024, budget.inputCapacityTokens) * CHARS_PER_TOKEN).toInt()
        val assembly = assemble(sections, charBudget)
        return assembly.text to assembly
    }
}