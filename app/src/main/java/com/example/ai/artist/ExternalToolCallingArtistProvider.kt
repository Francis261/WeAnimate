package com.example.ai.artist

import android.graphics.Bitmap
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderProtocol
import com.example.ai.ExternalAiChatClient
import kotlinx.coroutines.CancellationException

/** Fallback output budget when a provider model does not declare one. */
private const val DEFAULT_ARTIST_MAX_OUTPUT_TOKENS = 16_384

/**
 * Unified native AI Artist adapter for OpenAI-compatible HTTPS endpoints (OpenAI,
 * NVIDIA NIM, Grok, OpenRouter, custom OpenAI-compatible servers) and Anthropic Claude (M8 / Phase E1).
 *
 * Guarantees provider parity:
 * - Uses the exact same [AiArtistSystemPrompts], [ArtistPlanResponse], [ArtistStepResponse],
 *   and [FirebaseAiArtistProvider.parsePlanJson] / [parseStepJson] contract as Firebase Gemini.
 * - Reports explicit [AiModelCapabilities] (vision, tool calling, direct image gen = false).
 * - Never silently downgrades to plain chat or raster generation.
 */
class ExternalToolCallingArtistProvider(
    val config: AiProviderConfig,
    val modelId: String,
    private val apiKey: String,
    private val transport: suspend (
        provider: AiProviderConfig,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        canvasBitmap: Bitmap?,
    ) -> String = { p, m, k, sys, usr, bmp ->
        ExternalAiChatClient.executeArtistJsonPrompt(
            provider = p,
            modelId = m,
            apiKey = k,
            systemPrompt = sys,
            userPrompt = usr,
            canvasBitmap = bmp,
            maxTokens = p.models.firstOrNull { it.id == m }?.maxOutputTokens ?: DEFAULT_ARTIST_MAX_OUTPUT_TOKENS,
        )
    },
) : AiArtistProvider {

    private val effectiveSupportsVision: Boolean =
        config.supportsVision && (config.models.firstOrNull { it.id == modelId }?.supportsVision ?: config.supportsVision)

    /** The model's own output budget; the request must honour it instead of a flat default. */
    private val effectiveMaxOutputTokens: Int =
        config.models.firstOrNull { it.id == modelId }?.maxOutputTokens ?: DEFAULT_ARTIST_MAX_OUTPUT_TOKENS

    override val capabilities: AiModelCapabilities = AiModelCapabilities(
        providerName = config.name,
        modelLabel = modelId.ifBlank { config.protocol.label },
        supportsReasoning = true,
        supportsVision = effectiveSupportsVision,
        supportsToolCalling = true,
        supportsDirectImageGen = false,
        maxOutputTokens = effectiveMaxOutputTokens,
    )

    override suspend fun planArtwork(
        userRequest: String,
        studioSnapshot: String,
        canvasBitmap: Bitmap?,
    ): ArtistPlanResponse {
        val sys = AiArtistSystemPrompts.PLAN_SYSTEM_PROMPT
        val userPrompt = buildString {
            appendLine("USER_REQUEST: $userRequest")
            appendLine()
            appendLine(studioSnapshot)
            appendLine()
            appendLine("Return ONLY a valid JSON object matching this exact schema (no markdown fences):")
            appendLine("""{"mainObjective":"...","styleNotes":"...","paletteHexes":["#16161D"],"completionCriteria":["..."],"summary":"...","stages":[{"title":"...","layerRole":"BACKGROUND|SKETCH|LINE_ART|BASE_COLOR|SHADING|HIGHLIGHTS|DETAILS|FX|POLISH","targetLayerName":"...","goal":"..."}]}""")
        }
        val vision = if (effectiveSupportsVision) canvasBitmap else null
        val raw = try {
            transport(config, modelId, apiKey, sys, userPrompt, vision)
        } catch (e: CancellationException) {
            throw e
        }
        return FirebaseAiArtistProvider.parsePlanJson(raw, userRequest)
    }

    override suspend fun executeArtistStep(
        workingMemorySummary: String,
        studioSnapshot: String,
        canvasBitmap: Bitmap?,
        stageInstruction: String,
    ): ArtistStepResponse {
        val sys = AiArtistSystemPrompts.STEP_SYSTEM_PROMPT
        // Budgeted against the provider's real context window instead of a blind character
        // cut, which used to delete the user's original request from long tasks.
        val budget = AiArtistContextManager.budgetFor(capabilities)
        val userPrompt = buildString {
            appendLine(AiArtistContextManager.trimPreservingHead(workingMemorySummary, budget.softTargetChars))
            appendLine()
            appendLine(AiArtistContextManager.trimPreservingHead(studioSnapshot, (budget.softTargetChars / 4).coerceAtLeast(4_000)))
            appendLine()
            appendLine("CURRENT_STEP_GOAL: $stageInstruction")
            if (!effectiveSupportsVision) {
                appendLine("NOTE: Vision is disabled for this model; rely strictly on STUDIO_STATE coordinates and structured feedback.")
            } else if (canvasBitmap != null) {
                appendLine("VISION_RULER: Single-frame views show subtle 0.2/0.4/0.6/0.8 edge ticks, faint 0.1 hairlines, and numbered Spatial Grid cell IDs matching SPATIAL_GRID (adaptive COARSE 6x6 / MEDIUM 10x10 / FINE 20x20). Read both edge ticks and numbered cell IDs (regionCells) directly off the image for exact placement.")
            }
            appendLine("Return ONLY a valid JSON object matching this exact schema (no markdown fences). Put ALL tool invocations in the \"tools\" array (prefer PLACE_STUDIO_PROP for tables/chairs/platforms and PLACE_OBJECT_BLUEPRINT for anime busts/cars/houses/trees/rockets/swords/lanterns/clouds/birds/flowers/crystals before custom DRAW_ELEMENTS):")
            appendLine("""{"observation":"...","critique":"...","detectedIssues":[],"correctionsNote":"","decisionNote":"","stageComplete":false,"taskFinished":false,"tools":[{"tool":"DRAW_ELEMENTS","layerName":"Hero","elements":[{"shape":"PATH","label":"hair_clump","partId":"hair_front","colorHex":"#1E1B2E","fillHex":"#3E4C8A","gradientEndHex":"#1E2547","gradientStyle":"LINEAR","brushStyle":"GOUACHE","filled":true,"isClosedPath":true,"smoothCurve":true,"tapered":false,"strokeWidth":0.005,"points":[{"x":0.42,"y":0.18,"pressure":0.55},{"x":0.50,"y":0.14,"pressure":0.9},{"x":0.58,"y":0.20,"pressure":1.0},{"x":0.55,"y":0.30,"pressure":0.75},{"x":0.48,"y":0.27,"pressure":0.5},{"x":0.43,"y":0.29,"pressure":0.35}]}]}]}""")
        }
        val vision = if (effectiveSupportsVision) canvasBitmap else null
        val raw = try {
            transport(config, modelId, apiKey, sys, userPrompt, vision)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A real context-window overflow must trigger compaction + retry, not a generic
            // provider failure. Ordinary HTTP 400 validation errors are not context limits.
            if (AiArtistContextManager.isContextLimitError(e)) {
                throw AiContextLimitException(e.message ?: "context limit exceeded", e)
            }
            throw e
        }
        return FirebaseAiArtistProvider.parseStepJson(raw, "${config.name}/$modelId")
    }

    override suspend fun reviewRenderedArtwork(
        objective: String,
        frameIndices: List<Int>,
        componentIds: List<String>,
        renderedBitmap: Bitmap,
        projectRevision: Long,
        geometrySummary: String,
    ): com.example.ai.artist.director.VisionInspectionRecord? {
        if (!effectiveSupportsVision || renderedBitmap.isRecycled) return null
        val sys = "You are a strict 2D animation visual QA reviewer. Inspect ONLY the attached newly rendered image pixels and return raw JSON findings."
        val userPrompt = buildString {
            appendLine("POST_DRAWING_VISUAL_INSPECTION")
            appendLine("OBJECTIVE: $objective")
            appendLine("FRAMES_SHOWN: ${frameIndices.sorted().joinToString(",") { "F${it + 1}" }}")
            appendLine("COMPONENTS: ${componentIds.joinToString(",")}")
            if (frameIndices.size == 1) {
                appendLine("NOTE: Subtle 0.2/0.4/0.6/0.8 edge ticks and 0.1 hairlines are an AI-only coordinate ruler; cite exact normalized [0..1] positions in suggestedFix.")
            }
            if (geometrySummary.isNotBlank()) appendLine("GEOMETRY_SUMMARY: $geometrySummary")
            appendLine("""Return ONLY raw JSON: {"passed":true,"summary":"...","findings":[{"frameIndex":0,"componentId":"","severity":"BLOCKER|WARNING|INFO","message":"...","suggestedFix":"..."}]}""")
        }
        return try {
            val raw = transport(config, modelId, apiKey, sys, userPrompt, renderedBitmap)
            FirebaseAiArtistProvider.parseVisionReviewJson(raw, projectRevision, frameIndices, componentIds)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun planAnimatic(
        storyIdea: String,
        sceneCount: Int,
    ): com.example.ai.AiAnimaticPlan {
        val clamped = sceneCount.coerceIn(2, 6)
        val userPrompt = "Plan a $clamped-scene animated storyboard / animatic for:\n$storyIdea"
        val raw = transport(config, modelId, apiKey, AiArtistSystemPrompts.ANIMATIC_SYSTEM_PROMPT, userPrompt, null)
        return FirebaseAiArtistProvider.parseAnimaticPlanJson(raw, storyIdea, clamped)
    }

    override suspend fun tryDirectImageGen(
        userRequest: String,
        projectAspectRatio: Float,
    ): Result<Bitmap> = Result.failure(
        UnsupportedOperationException("${config.name} does not expose built-in direct image generation.")
    )

    companion object {
        fun validateProviderReady(config: AiProviderConfig, apiKey: String): String? {
            if (config.protocol == AiProviderProtocol.FIREBASE_GEMINI) return null
            if (config.baseUrl.isBlank()) return "${config.name} has no base URL configured."
            if (config.requiresApiKey && apiKey.isBlank()) {
                return "Missing API key for ${config.name}. Add your key in AI Provider Settings to run the native artist loop."
            }
            return null
        }
    }
}
