package com.example.ai

import java.net.URI
import java.util.UUID

/**
 * Wire protocol supported for AI chat/planning/drawing providers.
 * - [FIREBASE_GEMINI]: Built-in keyless Gemini via Firebase AI Logic (no API key required).
 * - [OPENAI_COMPATIBLE]: OpenAI Chat Completions API (OpenAI, Ollama Cloud, NVIDIA, Grok, OpenRouter, custom).
 * - [ANTHROPIC]: Anthropic Messages API (Claude).
 */
enum class AiProviderProtocol(val label: String, val subtitle: String) {
    FIREBASE_GEMINI(
        label = "Firebase AI",
        subtitle = "Built-in Gemini · No key needed",
    ),
    OPENAI_COMPATIBLE(
        label = "OpenAI-Compatible",
        subtitle = "/chat/completions JSON API",
    ),
    ANTHROPIC(
        label = "Anthropic Claude",
        subtitle = "/messages JSON API",
    ),
}

data class AiProviderModelEntry(
    val id: String,
    val displayName: String = id,
    val supportsVision: Boolean = true,
    val maxOutputTokens: Int = 16_384,
) {
    val shortDisplayLabel: String
        get() = formatShortModelLabel(displayName.ifBlank { id })
}

fun formatShortModelLabel(rawLabel: String): String {
    val trimmed = rawLabel.trim()
    if (trimmed.isEmpty()) return "Model"
    val withoutVendor = if ('/' in trimmed) trimmed.substringAfterLast('/') else trimmed
    val cleaned = withoutVendor
        .replace(Regex("-a\\d+b\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("-reasoning\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("-instruct\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("-lightning\\b", RegexOption.IGNORE_CASE), " Lite")
        .replace(Regex("\\bLightning\\b", RegexOption.IGNORE_CASE), "Lite")
        .replace(Regex("\\bNemotron\\b", RegexOption.IGNORE_CASE), "Nemotron")
        .replace(Regex("-vl\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("-omni\\b", RegexOption.IGNORE_CASE), "")
        .replace('-', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    val pretty = if (cleaned.isNotEmpty() && cleaned == cleaned.lowercase()) {
        cleaned.split(' ').joinToString(" ") { part ->
            part.replaceFirstChar { ch -> ch.uppercaseChar() }
        }
    } else {
        cleaned
    }
    return if (pretty.length > 22) pretty.take(21).trimEnd() + "…" else pretty
}

data class AiProviderConfig(
    val id: String = "custom_${UUID.randomUUID().toString().take(8)}",
    val name: String,
    val protocol: AiProviderProtocol,
    val baseUrl: String,
    val isBuiltIn: Boolean = false,
    val requiresApiKey: Boolean = true,
    val supportsVision: Boolean = true,
    val models: List<AiProviderModelEntry> = emptyList(),
    val enabled: Boolean = true,
    val accentColorArgb: Long = 0xFFFF1F71L,
    val description: String = "",
) {
    val hostLabel: String
        get() = if (protocol == AiProviderProtocol.FIREBASE_GEMINI) {
            "Built-in Firebase AI"
        } else {
            runCatching { URI(baseUrl).host.orEmpty() }.getOrDefault("").ifBlank { baseUrl }
        }
}

data class AiProviderConnectionResult(
    val providerId: String,
    val ok: Boolean,
    val message: String,
    val latencyMs: Long = 0L,
)

/**
 * Specialized studio roles so users can pair the strongest model for each stage of production.
 * When [IMAGE_GEN] is unavailable or disabled, the agent automatically falls back to [VISION] +
 * layered vector/backdrop drawing tools instead of failing.
 */
enum class AiModelRole(val title: String, val shortLabel: String, val description: String) {
    REASONING(
        title = "Reasoning & Planner",
        shortLabel = "Reasoning",
        description = "Plans stories, checks canvas state, asks clarifying questions, and verifies progress.",
    ),
    DRAWING(
        title = "Drawing & Animator",
        shortLabel = "Drawing",
        description = "Executes layered strokes, backdrops, keyframes, FX, lighting, and camera moves.",
    ),
    VISION(
        title = "Vision Eye (Text + Image)",
        shortLabel = "Vision",
        description = "Inspects live rendered canvas frames after drawing to spot and fix visual issues.",
    ),
    IMAGE_GEN(
        title = "Photo / Image Generator",
        shortLabel = "Photo Gen",
        description = "Generates painted backgrounds, characters, props, and sprite sheets (falls back to Vision + Drawing if off).",
    ),
}

enum class AiImageGenMode(val label: String, val subtitle: String) {
    AUTO("Built-in Photo Engine", "Uses Gemini image model for backgrounds, cutouts & clips when available"),
    DISABLED("Off (Vision + Draw)", "Always draw editable vector layers, backdrops & keyframes using Vision feedback"),
}

data class AiModelRoleRef(
    val providerId: String,
    val modelId: String,
)

data class AiResolvedModelTarget(
    val provider: AiProviderConfig,
    val model: AiProviderModelEntry,
    val isFallback: Boolean = false,
)

data class AiProviderRegistryState(
    val providers: List<AiProviderConfig> = AiDefaultProviders.all,
    val activeProviderId: String = AiDefaultProviders.GEMINI_ID,
    val activeModelId: String = AiStudioModelOption.DEFAULT.modelId,
    val configuredKeyIds: Set<String> = emptySet(),
    val maskedKeyHints: Map<String, String> = emptyMap(),
    val roleAssignments: Map<AiModelRole, AiModelRoleRef> = emptyMap(),
    val imageGenMode: AiImageGenMode = AiImageGenMode.AUTO,
) {
    val activeProvider: AiProviderConfig
        get() = providers.firstOrNull { it.id == activeProviderId }
            ?: providers.firstOrNull { it.id == AiDefaultProviders.GEMINI_ID }
            ?: AiDefaultProviders.all.first()

    val activeModel: AiProviderModelEntry
        get() = activeProvider.models.firstOrNull { it.id == activeModelId }
            ?: activeProvider.models.firstOrNull()
            ?: AiProviderModelEntry(AiStudioModelOption.DEFAULT.modelId, AiStudioModelOption.DEFAULT.displayName)

    fun isReady(provider: AiProviderConfig): Boolean =
        !provider.requiresApiKey || provider.id in configuredKeyIds

    /**
     * Resolves the best ready provider/model for a specialized role:
     * 1) Explicit user assignment (if provider exists & has key or requires none)
     * 2) For [AiModelRole.VISION], auto-picks a ready vision-capable model if active model is text-only
     * 3) Falls back cleanly to active chat provider/model.
     */
    fun resolveForRole(role: AiModelRole): AiResolvedModelTarget {
        val explicit = roleAssignments[role]
        if (explicit != null) {
            val prov = providers.firstOrNull { it.id == explicit.providerId && it.enabled }
            val mod = prov?.models?.firstOrNull { it.id == explicit.modelId }
            if (prov != null && mod != null && isReady(prov)) {
                val visionOk = role != AiModelRole.VISION || (prov.supportsVision && mod.supportsVision)
                if (visionOk) return AiResolvedModelTarget(prov, mod, isFallback = false)
            }
        }
        if (role == AiModelRole.VISION) {
            if (activeProvider.supportsVision && activeModel.supportsVision) {
                return AiResolvedModelTarget(activeProvider, activeModel, isFallback = false)
            }
            val autoVisionProvider = providers.firstOrNull { p ->
                p.enabled && isReady(p) && p.supportsVision && p.models.any { it.supportsVision }
            }
            val autoVisionModel = autoVisionProvider?.models?.firstOrNull { it.supportsVision }
            if (autoVisionProvider != null && autoVisionModel != null) {
                return AiResolvedModelTarget(autoVisionProvider, autoVisionModel, isFallback = true)
            }
        }
        return AiResolvedModelTarget(activeProvider, activeModel, isFallback = explicit != null)
    }

    /** True only when a photo/image generator is enabled and ready; otherwise fall back to Vision + Drawing. */
    fun hasReadyImageGenerator(): Boolean = imageGenMode == AiImageGenMode.AUTO

    /** Human-readable description of whether the active Vision role can actually see rendered canvas frames. */
    fun canInspectCanvasVisually(): Boolean {
        val target = resolveForRole(AiModelRole.VISION)
        return target.provider.supportsVision && target.model.supportsVision && isReady(target.provider)
    }
}

object AiDefaultProviders {
    const val GEMINI_ID = "builtin_gemini"
    const val OPENAI_ID = "builtin_openai"
    const val CLAUDE_ID = "builtin_claude"
    const val OLLAMA_CLOUD_ID = "builtin_ollama_cloud"
    const val NVIDIA_ID = "builtin_nvidia"
    const val GROK_ID = "builtin_grok"

    val all: List<AiProviderConfig> = listOf(
        AiProviderConfig(
            id = GEMINI_ID,
            name = "Gemini",
            protocol = AiProviderProtocol.FIREBASE_GEMINI,
            baseUrl = "",
            isBuiltIn = true,
            requiresApiKey = false,
            supportsVision = true,
            accentColorArgb = 0xFF38BDF8L,
            description = "Built-in Firebase AI Logic — ready to use with no API key.",
            models = AiStudioModelOption.entries.map { opt ->
                AiProviderModelEntry(
                    id = opt.modelId,
                    displayName = opt.displayName,
                    supportsVision = opt.supportsVision,
                    maxOutputTokens = opt.maxOutputTokens,
                )
            },
        ),
        AiProviderConfig(
            id = OPENAI_ID,
            name = "OpenAI",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            isBuiltIn = true,
            requiresApiKey = true,
            supportsVision = true,
            accentColorArgb = 0xFF10A37FL,
            description = "GPT-4.1, GPT-4o, and reasoning models via api.openai.com.",
            models = listOf(
                AiProviderModelEntry("gpt-4.1", "GPT-4.1", supportsVision = true, maxOutputTokens = 16_384),
                AiProviderModelEntry("gpt-4o", "GPT-4o", supportsVision = true, maxOutputTokens = 16_384),
                AiProviderModelEntry("gpt-4o-mini", "GPT-4o Mini", supportsVision = true, maxOutputTokens = 16_384),
                AiProviderModelEntry("o4-mini", "o4-mini", supportsVision = true, maxOutputTokens = 16_384),
            ),
        ),
        AiProviderConfig(
            id = CLAUDE_ID,
            name = "Claude",
            protocol = AiProviderProtocol.ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            isBuiltIn = true,
            requiresApiKey = true,
            supportsVision = true,
            accentColorArgb = 0xFFD97757L,
            description = "Anthropic Claude Sonnet and Haiku models.",
            models = listOf(
                AiProviderModelEntry("claude-sonnet-4-20250514", "Claude Sonnet 4", supportsVision = true, maxOutputTokens = 16_384),
                AiProviderModelEntry("claude-3-7-sonnet-20250219", "Claude 3.7 Sonnet", supportsVision = true, maxOutputTokens = 16_384),
                AiProviderModelEntry("claude-3-5-haiku-20241022", "Claude 3.5 Haiku", supportsVision = true, maxOutputTokens = 8_192),
            ),
        ),
        AiProviderConfig(
            id = OLLAMA_CLOUD_ID,
            name = "Ollama Cloud",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://ollama.com/v1",
            isBuiltIn = true,
            requiresApiKey = true,
            supportsVision = false,
            accentColorArgb = 0xFFE5E7EBL,
            description = "Cloud-hosted open models via ollama.com/v1.",
            models = listOf(
                AiProviderModelEntry("gpt-oss:120b", "GPT-OSS 120B", supportsVision = false, maxOutputTokens = 16_384),
                AiProviderModelEntry("deepseek-v3.1:671b-cloud", "DeepSeek V3.1 671B", supportsVision = false, maxOutputTokens = 16_384),
                AiProviderModelEntry("qwen3-coder:480b-cloud", "Qwen3 Coder 480B", supportsVision = false, maxOutputTokens = 16_384),
            ),
        ),
        AiProviderConfig(
            id = NVIDIA_ID,
            name = "NVIDIA",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://integrate.api.nvidia.com/v1",
            isBuiltIn = true,
            requiresApiKey = true,
            supportsVision = false,
            accentColorArgb = 0xFF76B900L,
            description = "NVIDIA NIM hosted models via integrate.api.nvidia.com (text chat & planning).",
            models = listOf(
                AiProviderModelEntry("nvidia/nemotron-3.5-lightning-30b-a3b", "Nemotron 3.5 Lightning 30B", supportsVision = false, maxOutputTokens = 8_192),
                AiProviderModelEntry("nvidia/nemotron-3.5-super-vl-120b-a12b", "Nemotron 3.5 Super 120B", supportsVision = false, maxOutputTokens = 8_192),
                AiProviderModelEntry("qwen/qwen4-35b-a3b", "Qwen 4 35B", supportsVision = false, maxOutputTokens = 8_192),
                AiProviderModelEntry("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning", "Nemotron 3 Nano 30B", supportsVision = false, maxOutputTokens = 8_192),
            ),
        ),
        AiProviderConfig(
            id = GROK_ID,
            name = "Grok",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://api.x.ai/v1",
            isBuiltIn = true,
            requiresApiKey = true,
            supportsVision = true,
            accentColorArgb = 0xFFF59E0BL,
            description = "xAI Grok models via api.x.ai/v1.",
            models = listOf(
                AiProviderModelEntry("grok-3", "Grok 3", supportsVision = false, maxOutputTokens = 16_384),
                AiProviderModelEntry("grok-3-mini", "Grok 3 Mini", supportsVision = false, maxOutputTokens = 16_384),
                AiProviderModelEntry("grok-2-vision-1212", "Grok 2 Vision", supportsVision = true, maxOutputTokens = 8_192),
            ),
        ),
    )

    val retiredModelIdsByProvider: Map<String, Set<String>> = mapOf(
        NVIDIA_ID to setOf(
            "meta/llama-3.3-70b-instruct",
            "deepseek-ai/deepseek-r1",
            "nvidia/llama-3.1-nemotron-70b-instruct",
        ),
    )

    fun byId(id: String): AiProviderConfig? = all.firstOrNull { it.id == id }
}

/**
 * Validates user-supplied provider API base URLs:
 * - Enforces HTTPS (no plaintext HTTP credentials in transit)
 * - Blocks malformed URLs, embedded credentials, query/fragment injection,
 *   and loopback/private/link-local addresses.
 */
fun validateProviderBaseUrl(rawUrl: String): Result<String> {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Enter an HTTPS API base URL."))
    val uri = runCatching { URI(trimmed) }.getOrElse {
        return Result.failure(IllegalArgumentException("Invalid URL format."))
    }
    if (!uri.scheme.equals("https", ignoreCase = true)) {
        return Result.failure(IllegalArgumentException("Base URL must start with https://"))
    }
    if (!uri.userInfo.isNullOrEmpty()) {
        return Result.failure(IllegalArgumentException("Do not include credentials in the URL."))
    }
    if (!uri.query.isNullOrEmpty() || !uri.fragment.isNullOrEmpty()) {
        return Result.failure(IllegalArgumentException("Remove query parameters and fragments from the base URL."))
    }
    val host = uri.host?.lowercase().orEmpty()
    if (host.isBlank() || "." !in host) {
        return Result.failure(IllegalArgumentException("Enter a valid public domain name."))
    }
    if (isBlockedHost(host)) {
        return Result.failure(IllegalArgumentException("Private or local network URLs are not allowed."))
    }
    val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
    val pathPart = uri.rawPath.orEmpty().trimEnd('/')
    return Result.success("https://$host$portPart$pathPart")
}

private fun isBlockedHost(host: String): Boolean {
    if (host == "localhost" || host == "0.0.0.0" || host == "::1" || host.endsWith(".local") || host.endsWith(".internal")) {
        return true
    }
    val ipv4 = host.split('.')
    if (ipv4.size == 4 && ipv4.all { part -> part.toIntOrNull() in 0..255 }) {
        val a = ipv4[0].toInt()
        val b = ipv4[1].toInt()
        if (a == 127 || a == 10 || a == 0) return true
        if (a == 169 && b == 254) return true
        if (a == 172 && b in 16..31) return true
        if (a == 192 && b == 168) return true
        if (a == 100 && b in 64..127) return true
    }
    return false
}

fun maskApiKeyHint(rawKey: String): String {
    val clean = rawKey.trim()
    if (clean.isEmpty()) return ""
    return if (clean.length <= 8) {
        "••••" + clean.takeLast(2)
    } else {
        clean.take(4) + "••••" + clean.takeLast(4)
    }
}
