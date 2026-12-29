package com.example.ai

import com.example.ai.artist.AiMediaRequest
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind

/**
 * Pure Kotlin policy that keeps the autonomous Native AI Artist moving when raster/photo
 * image generation fails or is unavailable:
 * - Classifies failed BACKGROUND requests into WeAnimate's richest matching
 *   multi-plane `PAINT_ANIME_BACKDROP` preset (held across all frames at bottom).
 * - Produces explicit agent observations directing subsequent steps to rely on
 *   native layered drawing (`CREATE_PRODUCTION`, `DRAW_ELEMENTS`, `ADD_CEL_SHADE`,
 *   `SET_LAYER_FX`, `SET_CAMERA_KEYFRAME`, `ADD_TEXT`, `PLAYBACK_CONTROL`).
 * - Decides when to force-continue the loop instead of stopping early on a failed image call.
 */
object AiMediaFallbackPolicy {

    const val MAX_FORCED_CONTINUES = 2

    fun classifyBackdropPreset(prompt: String): String {
        val lower = prompt.lowercase()
        return when {
            "storm" in lower || "tempest" in lower || "lightning" in lower || "thunder" in lower || "rough sea" in lower -> "STORM_SEA"
            "fjord" in lower || "viking" in lower || "ocean" in lower || "sea" in lower || "coast" in lower || "wave" in lower -> "OCEAN_FJORD"
            "cyber" in lower || "neon" in lower || "city" in lower || "tokyo" in lower || "alley" in lower || "street" in lower -> "CYBER_CITY"
            "dojo" in lower || "temple" in lower || "shrine" in lower || "interior" in lower || "room" in lower || "hall" in lower -> "DOJO_INTERIOR"
            "forest" in lower || "woods" in lower || "bamboo" in lower || "jungle" in lower || "sunbeam" in lower || "trees" in lower -> "FOREST_SUNBEAM"
            "night" in lower || "star" in lower || "moon" in lower || "galaxy" in lower || "midnight" in lower -> "NIGHT_STARS"
            "meadow" in lower || "field" in lower || "grass" in lower || "hill" in lower || "sakura" in lower || "park" in lower || "country" in lower -> "ANIME_MEADOW"
            else -> "SUNSET_SKY"
        }
    }

    /**
     * Generates immediate native drawing tool calls to stand in for failed/skipped
     * background image requests so the canvas never stays blank.
     */
    fun buildFallbackDrawingCalls(failedRequests: List<AiMediaRequest>): List<ArtistNativeToolCall> {
        val seenPresets = mutableSetOf<String>()
        val calls = mutableListOf<ArtistNativeToolCall>()
        for (req in failedRequests) {
            if (req.mediaMode == AiMediaMode.BACKGROUND) {
                val preset = classifyBackdropPreset(req.prompt)
                if (seenPresets.add(preset)) {
                    calls.add(
                        ArtistNativeToolCall(
                            tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP,
                            preset = preset,
                            layerName = req.layerName.ifBlank { "Anime Backdrop" }.take(28),
                            applyToAllFrames = true,
                            insertAtBottom = true,
                        )
                    )
                }
            }
        }
        return calls
    }

    /**
     * Whether the autonomous loop should stay alive after media generation failed,
     * even if the model prematurely returned `done = true`.
     */
    fun shouldForceContinue(
        mediaFailed: Boolean,
        generatedAnyImage: Boolean,
        forcedContinuesSoFar: Int,
        hasUserQuestion: Boolean,
    ): Boolean {
        if (!mediaFailed || generatedAnyImage || hasUserQuestion) return false
        return forcedContinuesSoFar < MAX_FORCED_CONTINUES
    }

    /**
     * Concise, actionable observation fed back to the agent so it switches straight
     * to layered vector/anime drawing rather than retrying a failing image endpoint.
     */
    fun buildFallbackObservation(
        failedRequests: List<AiMediaRequest>,
        errorReasons: List<String>,
        appliedAutoBackdrop: Boolean,
    ): String {
        val reason = errorReasons.firstOrNull()?.take(110).orEmpty().ifBlank { "Image generation unavailable" }
        val modes = failedRequests.map { it.mediaMode.name }.distinct().joinToString("/")
        val autoNote = if (appliedAutoBackdrop) {
            "Automatically painted a layered multi-plane anime backdrop across all frames as fallback. "
        } else ""
        return "IMAGE GEN FAILED ($modes: $reason). " +
            autoNote +
            "Do NOT stop and do NOT call GENERATE_IMAGE_ASSET again this run. " +
            "Continue right now using native layered drawing tools (`CREATE_PRODUCTION`, `DRAW_ARTWORK` with pressure-tapered `G_PEN`/`DIP_PEN_HARD` ink, `PAINT_ANIME_BACKDROP`, `ADD_CEL_SHADE`, `APPLY_LAYER_EFFECT`, `ADD_CAMERA_KEYFRAME`, `ADD_PARTICLES`, `ADD_TEXT`, `PLAYBACK_CONTROL`)."
    }
}
