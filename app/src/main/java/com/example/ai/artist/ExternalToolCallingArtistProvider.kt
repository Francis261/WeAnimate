package com.example.ai.artist

import android.graphics.Bitmap
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderProtocol
import com.example.ai.ExternalAiChatClient
import kotlinx.coroutines.CancellationException

/**
 * Unified native AI Artist adapter for OpenAI-compatible providers (OpenAI, Ollama,
 * NVIDIA NIM, Grok, OpenRouter, custom HTTPS endpoints) and Anthropic Claude (M8 / Phase E1).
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
        ExternalAiChatClient.executeArtistJsonPrompt(p, m, k, sys, usr, bmp)
    },
) : AiArtistProvider {

    override val capabilities: AiModelCapabilities = AiModelCapabilities(
        providerName = config.name,
        modelLabel = modelId.ifBlank { config.protocol.label },
        supportsReasoning = true,
        supportsVision = config.supportsVision,
        supportsToolCalling = true,
        supportsDirectImageGen = false,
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
            appendLine("Return ONLY a valid JSON object matching the planner schema (no markdown fences).")
        }
        val vision = if (config.supportsVision) canvasBitmap else null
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
        val userPrompt = buildString {
            appendLine(workingMemorySummary.take(2200))
            appendLine()
            appendLine(studioSnapshot.take(2400))
            appendLine()
            appendLine("CURRENT_STEP_GOAL: $stageInstruction")
            if (!config.supportsVision) {
                appendLine("NOTE: Vision is disabled for this model; rely strictly on STUDIO_STATE coordinates and structured feedback.")
            }
            appendLine("Return ONLY a valid JSON object matching the step tool schema (no markdown fences).")
        }
        val vision = if (config.supportsVision) canvasBitmap else null
        val raw = try {
            transport(config, modelId, apiKey, sys, userPrompt, vision)
        } catch (e: CancellationException) {
            throw e
        }
        return FirebaseAiArtistProvider.parseStepJson(raw, "${config.name}/$modelId")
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
