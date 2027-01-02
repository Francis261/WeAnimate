package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight zero-dependency HTTPS client for OpenAI-compatible providers
 * (OpenAI, Ollama Cloud, NVIDIA NIM, Grok, OpenRouter, custom endpoints)
 * and Anthropic Claude Messages API.
 *
 * Security safeguards:
 * - Validates HTTPS base URLs and blocks loopback/private/metadata targets.
 * - Never logs API keys or authorization headers.
 */
object ExternalAiChatClient {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 75_000
    private const val NVIDIA_VISION_READ_TIMEOUT_MS = 22_000
    private const val ANTHROPIC_VERSION = "2023-06-01"

    /**
     * Models that rejected a "reasoning disabled" request (some endpoints mandate reasoning).
     * The flag is skipped for them afterwards so no further call wastes a failed round trip.
     */
    private val reasoningRejectedModels = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Per-model output ceiling learned from a provider that prices the request against the
     * account balance (OpenRouter rejects a request whose max_tokens exceeds what the account
     * can currently afford). The learned ceiling is reused for later calls.
     */
    private val affordableTokenLimits = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Matches "but can only afford 3114 tokens" style balance errors. */
    private val AFFORDABLE_TOKENS_REGEX = Regex("can only afford (\\d+)", RegexOption.IGNORE_CASE)

    /** Extracts the output ceiling a provider says the account can currently afford, if any. */
    internal fun extractAffordableTokenLimit(message: String): Int? =
        AFFORDABLE_TOKENS_REGEX.find(message)?.groupValues?.getOrNull(1)?.toIntOrNull()

    /** True when the failure is a provider balance / credit problem rather than a transient one. */
    internal fun isInsufficientCreditError(error: Throwable): Boolean {
        val msg = generateSequence(error) { it.cause }.take(5)
            .joinToString(" | ") { it.message.orEmpty() }.lowercase()
        return "requires more credits" in msg ||
            "insufficient credit" in msg ||
            "not enough credit" in msg ||
            "http 402" in msg ||
            "payment required" in msg
    }

    /**
     * Executes a single structured-JSON prompt against an OpenAI-compatible or Anthropic provider
     * for the unified native AI Artist contract, reusing existing HTTPS/SSRF guards and key handling.
     */
    suspend fun executeArtistJsonPrompt(
        provider: AiProviderConfig,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        canvasBitmap: Bitmap?,
        maxTokens: Int = 4096,
    ): String = withContext(Dispatchers.IO) {
        // Honour the caller's budget; clamp so a misconfigured model cannot request an
        // unbounded response or a value the provider rejects outright.
        val maxOutputTokens = maxTokens.coerceIn(1024, 65_536)
        val baseUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
        require(baseUrl.isNotBlank()) { "${provider.name} base URL is empty." }
        if (provider.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException("API key is missing for ${provider.name}. Add it in AI Provider Settings.")
        }
        val isNvidia = isNvidiaNimHost(baseUrl)
        val isOpenRouter = isOpenRouterHost(baseUrl)
        val imageB64 = if (canvasBitmap != null && provider.supportsVision) {
            encodeBitmapJpegBase64(canvasBitmap)
        } else null

        val completion = when (provider.protocol) {
            AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = emptyList(),
                userPayload = userPrompt,
                imageBase64 = imageB64,
                maxTokens = maxOutputTokens,
                disableThinking = isNvidia,
                disableOpenRouterReasoning = isOpenRouter,
                useJsonMode = true,
            )
            AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = emptyList(),
                userPayload = userPrompt,
                imageBase64 = imageB64,
                maxTokens = maxOutputTokens,
            )
            AiProviderProtocol.FIREBASE_GEMINI -> throw IllegalArgumentException(
                "Use FirebaseAiArtistProvider for built-in Firebase Gemini."
            )
        }
        extractFirstJsonObject(completion.text) ?: completion.text.trim()
    }

    suspend fun fetchModels(
        provider: AiProviderConfig,
        apiKey: String,
    ): Result<List<AiProviderModelEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
            if (provider.requiresApiKey && apiKey.isBlank()) {
                throw IllegalStateException("Enter an API key first to fetch models from ${provider.name}.")
            }
            val conn = openConnection("$cleanUrl/models", "GET", provider.protocol, apiKey)
            val body = readResponseBody(conn)
            parseModelsListJson(
                rawJson = body,
                defaultVision = provider.supportsVision,
                isNvidia = isNvidiaNimHost(cleanUrl),
            ).ifEmpty { throw IllegalStateException("No chat models returned by ${provider.name}.") }
        }
    }

    suspend fun testConnection(
        provider: AiProviderConfig,
        apiKey: String,
        modelId: String,
    ): AiProviderConnectionResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        if (provider.protocol == AiProviderProtocol.FIREBASE_GEMINI) {
            return@withContext AiProviderConnectionResult(
                providerId = provider.id,
                ok = true,
                message = "Built-in Firebase Gemini is ready (no API key needed).",
                latencyMs = 0L,
            )
        }
        val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrElse { err ->
            return@withContext AiProviderConnectionResult(
                providerId = provider.id,
                ok = false,
                message = err.message ?: "Invalid base URL.",
            )
        }
        if (provider.requiresApiKey && apiKey.isBlank()) {
            return@withContext AiProviderConnectionResult(
                providerId = provider.id,
                ok = false,
                message = "API key is missing.",
            )
        }
        val isNvidia = isNvidiaNimHost(cleanUrl)
        val isOpenRouter = isOpenRouterHost(cleanUrl)
        return@withContext try {
            val conn = openConnection("$cleanUrl/models", "GET", provider.protocol, apiKey)
            val body = readResponseBody(conn)
            val count = parseModelsListJson(body, provider.supportsVision, isNvidia = isNvidia).size
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            AiProviderConnectionResult(
                providerId = provider.id,
                ok = true,
                message = if (count > 0) "Connected · $count chat models available (${elapsed}ms)" else "Connected (${elapsed}ms)",
                latencyMs = elapsed,
            )
        } catch (e: Exception) {
            // Some OpenAI-compatible hosts disable /models; verify with a tiny ping completion
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val msg = e.localizedMessage?.take(120).orEmpty()
            val fallbackOk = runCatching {
                when (provider.protocol) {
                    AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                        baseUrl = cleanUrl,
                        modelId = modelId,
                        apiKey = apiKey,
                        systemPrompt = "Reply with OK.",
                        recentHistory = emptyList(),
                        userPayload = "ping",
                        imageBase64 = null,
                        maxTokens = 16,
                        disableThinking = isNvidia,
                        disableOpenRouterReasoning = isOpenRouter,
                    )
                    AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                        baseUrl = cleanUrl,
                        modelId = modelId,
                        apiKey = apiKey,
                        systemPrompt = "Reply with OK.",
                        recentHistory = emptyList(),
                        userPayload = "ping",
                        imageBase64 = null,
                        maxTokens = 16,
                    )
                    AiProviderProtocol.FIREBASE_GEMINI -> null
                }
            }
            if (fallbackOk.isSuccess) {
                AiProviderConnectionResult(
                    providerId = provider.id,
                    ok = true,
                    message = "Connected via chat ping (${(System.currentTimeMillis() - started).coerceAtLeast(1L)}ms)",
                    latencyMs = (System.currentTimeMillis() - started).coerceAtLeast(1L),
                )
            } else {
                AiProviderConnectionResult(
                    providerId = provider.id,
                    ok = false,
                    message = fallbackOk.exceptionOrNull()?.localizedMessage?.take(140) ?: msg.ifBlank { "Connection failed." },
                    latencyMs = elapsed,
                )
            }
        }
    }

    private data class RawCompletion(
        val text: String,
        val hitMaxTokens: Boolean,
    )

    private fun callOpenAiWithFallbacks(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
        disableThinking: Boolean,
        disableOpenRouterReasoning: Boolean = false,
        retriedSafetyOnce: Boolean = false,
        useJsonMode: Boolean = systemPrompt.contains("ONLY a valid JSON object"),
    ): RawCompletion {
        try {
            return callOpenAiCompatible(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = imageBase64,
                maxTokens = maxTokens,
                disableThinking = disableThinking,
                disableOpenRouterReasoning = disableOpenRouterReasoning,
                useJsonMode = useJsonMode,
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            // The provider priced the request against the account balance and told us the
            // output ceiling it can afford. Retry once with that ceiling instead of giving up.
            val affordable = extractAffordableTokenLimit(msg)
            if (affordable != null && affordable in 512 until maxTokens) {
                affordableTokenLimits[modelId] = affordable
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = affordable,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Some endpoints reject response_format json_object — retry once without it.
            if (useJsonMode && ("response_format" in msg || "json_object" in msg || "structured" in msg || "unsupported parameter" in msg)) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = false,
                )
            }
            // Some custom/NVIDIA models reject chat_template_kwargs — retry once without it.
            if (disableThinking && ("chat_template_kwargs" in msg || "enable_thinking" in msg || "extra_forbidden" in msg || "unknown field" in msg)) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = maxTokens,
                    disableThinking = false,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Some OpenRouter models reject the reasoning control field — retry once without it
            // and remember the model so later calls skip the flag entirely.
            if (disableOpenRouterReasoning && ("reasoning" in msg || "extra_forbidden" in msg || "unknown field" in msg || "unsupported parameter" in msg)) {
                reasoningRejectedModels.add(modelId)
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = imageBase64,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = false,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Any model that rejects or hangs on multimodal inputs (e.g. "--enable-multimodal", NIM safety screen 503, vision timeout) — retry text-only.
            if (imageBase64 != null && (e is java.net.SocketTimeoutException || shouldRetryTextOnly(msg))) {
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = retriedSafetyOnce,
                    useJsonMode = useJsonMode,
                )
            }
            // Transient upstream content safety screening 503 — wait briefly and retry once.
            if (!retriedSafetyOnce && isTransientSafetyScreenError(msg)) {
                runCatching { Thread.sleep(700L) }
                return callOpenAiWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    disableThinking = disableThinking,
                    disableOpenRouterReasoning = disableOpenRouterReasoning,
                    retriedSafetyOnce = true,
                    useJsonMode = useJsonMode,
                )
            }
            throw e
        }
    }

    private fun callAnthropicWithFallbacks(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
        retriedSafetyOnce: Boolean = false,
    ): RawCompletion {
        return try {
            callAnthropicMessages(
                baseUrl = baseUrl,
                modelId = modelId,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = imageBase64,
                maxTokens = maxTokens,
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            if (imageBase64 != null && shouldRetryTextOnly(msg)) {
                callAnthropicWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    retriedSafetyOnce = retriedSafetyOnce,
                )
            } else if (!retriedSafetyOnce && isTransientSafetyScreenError(msg)) {
                runCatching { Thread.sleep(700L) }
                callAnthropicWithFallbacks(
                    baseUrl = baseUrl,
                    modelId = modelId,
                    apiKey = apiKey,
                    systemPrompt = systemPrompt,
                    recentHistory = recentHistory,
                    userPayload = userPayload,
                    imageBase64 = null,
                    maxTokens = maxTokens,
                    retriedSafetyOnce = true,
                )
            } else {
                throw e
            }
        }
    }

    internal fun shouldRetryTextOnly(errorMessage: String): Boolean {
        val lower = errorMessage.lowercase()
        return "content safety screening" in lower ||
            "received multimodal data" in lower ||
            "enable-multimodal" in lower ||
            "multimodal processing" in lower ||
            "not a multimodal" in lower ||
            "multimodal" in lower ||
            "image_url" in lower ||
            "does not support image" in lower ||
            "vision" in lower ||
            "unsupported media" in lower ||
            "read timed out" in lower ||
            "read operation timed out" in lower ||
            "sockettimeoutexception" in lower ||
            "timed out" in lower
    }

    internal fun isTransientSafetyScreenError(errorMessage: String): Boolean {
        val lower = errorMessage.lowercase()
        return "content safety screening" in lower || "safety screening is temporarily unavailable" in lower
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
        disableThinking: Boolean = false,
        disableOpenRouterReasoning: Boolean = false,
        useJsonMode: Boolean = false,
    ): RawCompletion {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        recentHistory
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() && !AiJsonRepair.looksLikeJsonPayload(it.text) }
            .takeLast(6)
            .forEach { msg ->
                val role = if (msg.role == AiChatRole.USER) "user" else "assistant"
                messages.put(JSONObject().put("role", role).put("content", msg.text.take(420)))
            }
        val userContent: Any = if (imageBase64 != null) {
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", userPayload))
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageBase64"))
                )
            }
        } else {
            userPayload
        }
        messages.put(JSONObject().put("role", "user").put("content", userContent))

        // A provider that prices against the account balance rejects a request whose
        // max_tokens exceeds what the account can afford. Honour the ceiling it reported
        // for this model instead of failing the same request again.
        val effectiveMaxTokens = affordableTokenLimits[modelId]
            ?.let { minOf(maxTokens, it) }
            ?: maxTokens
        val body = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("max_tokens", effectiveMaxTokens)
            if (useJsonMode) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            if (disableThinking) {
                put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            }
            if (disableOpenRouterReasoning && modelId !in reasoningRejectedModels) {
                put("reasoning", JSONObject().put("enabled", false))
            }
        }
        val readTimeoutOverride = if (imageBase64 != null && isNvidiaNimHost(baseUrl)) {
            NVIDIA_VISION_READ_TIMEOUT_MS
        } else {
            READ_TIMEOUT_MS
        }
        val conn = openConnection(
            fullUrl = "$baseUrl/chat/completions",
            method = "POST",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            apiKey = apiKey,
            readTimeoutMs = readTimeoutOverride,
        )
        writeJsonBody(conn, body.toString())
        val resp = readResponseBody(conn)
        return parseOpenAiCompletion(resp)
    }

    private fun callAnthropicMessages(
        baseUrl: String,
        modelId: String,
        apiKey: String,
        systemPrompt: String,
        recentHistory: List<AiChatMessage>,
        userPayload: String,
        imageBase64: String?,
        maxTokens: Int,
    ): RawCompletion {
        val messages = JSONArray()
        recentHistory
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() && !AiJsonRepair.looksLikeJsonPayload(it.text) }
            .takeLast(6)
            .forEach { msg ->
                val role = if (msg.role == AiChatRole.USER) "user" else "assistant"
                messages.put(JSONObject().put("role", role).put("content", msg.text.take(420)))
            }
        val contentBlocks = JSONArray().apply {
            if (imageBase64 != null) {
                put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", imageBase64)
                        )
                )
            }
            put(JSONObject().put("type", "text").put("text", userPayload))
        }
        messages.put(JSONObject().put("role", "user").put("content", contentBlocks))

        val body = JSONObject().apply {
            put("model", modelId)
            put("system", systemPrompt)
            put("max_tokens", maxTokens)
            put("messages", messages)
        }
        val conn = openConnection("$baseUrl/messages", "POST", AiProviderProtocol.ANTHROPIC, apiKey)
        writeJsonBody(conn, body.toString())
        val resp = readResponseBody(conn)
        return parseAnthropicCompletion(resp)
    }

    internal fun parseOpenAiCompletionJson(rawJson: String): Pair<String, Boolean> {
        val root = JSONObject(rawJson)
        val choice = root.optJSONArray("choices")?.optJSONObject(0)
            ?: throw IllegalStateException("Provider returned no completion choices.")
        val finish = choice.optString("finish_reason", "").lowercase()
        val msg = choice.optJSONObject("message")
        val contentAny = msg?.opt("content")
        val primaryText = when (contentAny) {
            is String -> contentAny
            is JSONArray -> buildString {
                for (i in 0 until contentAny.length()) {
                    val part = contentAny.optJSONObject(i) ?: continue
                    append(part.optString("text", ""))
                }
            }
            else -> ""
        }.trim()
        val rawReasoning = msg?.optString("reasoning_content", "")?.takeIf { it.isNotBlank() }
            ?: msg?.optString("reasoning", "")?.takeIf { it.isNotBlank() }
            ?: ""
        val reasoningFallback = if (primaryText.isBlank() && rawReasoning.isNotBlank()) {
            extractFirstJsonObject(rawReasoning.trim()).orEmpty()
        } else ""
        val effectiveText = primaryText.ifBlank { reasoningFallback }
        val hitLimit = finish == "length" || finish == "max_tokens" ||
            (effectiveText.isBlank() && rawReasoning.isNotBlank())
        return effectiveText to hitLimit
    }

    private fun parseOpenAiCompletion(rawJson: String): RawCompletion {
        val (text, hitLimit) = parseOpenAiCompletionJson(rawJson)
        return RawCompletion(text = text, hitMaxTokens = hitLimit)
    }

    private fun parseAnthropicCompletion(rawJson: String): RawCompletion {
        val root = JSONObject(rawJson)
        val stop = root.optString("stop_reason", "").lowercase()
        val contentArr = root.optJSONArray("content") ?: JSONArray()
        val text = buildString {
            for (i in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(i) ?: continue
                if (block.optString("type") == "text") {
                    append(block.optString("text", ""))
                }
            }
        }.trim()
        return RawCompletion(text = text, hitMaxTokens = stop == "max_tokens")
    }

    internal fun parseModelsListJson(
        rawJson: String,
        defaultVision: Boolean,
        isNvidia: Boolean = false,
    ): List<AiProviderModelEntry> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
        val scored = mutableListOf<Pair<Int, AiProviderModelEntry>>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", o.optString("name", "")).trim()
            if (id.isEmpty() || !seen.add(id)) continue
            val lower = id.lowercase()
            // Skip non-chat utility models (embeddings, guards, detectors, translators, decision endpoints).
            if (NON_CHAT_MODEL_TOKENS.any { token -> token in lower }) continue
            val endpoints = o.optJSONArray("supported_endpoints")
            if (endpoints != null && endpoints.length() > 0) {
                val hasChat = (0 until endpoints.length()).any { idx ->
                    val ep = endpoints.optString(idx, "").lowercase()
                    "chat" in ep || "completion" in ep
                }
                if (!hasChat) continue
            }
            val arch = o.optJSONObject("architecture")
            val outMods = arch?.optJSONArray("output_modalities")
            if (outMods != null && outMods.length() > 0) {
                val outputsText = (0 until outMods.length()).any { idx ->
                    outMods.optString(idx, "").equals("text", ignoreCase = true)
                }
                if (!outputsText) continue
            }
            val inMods = arch?.optJSONArray("input_modalities")
            val hasInputModalities = inMods != null && inMods.length() > 0
            val archSupportsImage = hasInputModalities && (0 until inMods!!.length()).any { idx ->
                inMods.optString(idx, "").equals("image", ignoreCase = true)
            }
            val display = o.optString("display_name", o.optString("name", id)).trim().ifBlank { id }
            val visionGuess = if (isNvidia) {
                defaultVision
            } else if (hasInputModalities) {
                archSupportsImage
            } else {
                defaultVision || "vision" in lower || "4o" in lower || "4.1" in lower ||
                    "claude" in lower || "gemini" in lower
            }
            val supportedParams = o.optJSONArray("supported_parameters")
            val hasStructuredParam = supportedParams != null && (0 until supportedParams.length()).any { idx ->
                val p = supportedParams.optString(idx, "").lowercase()
                p == "structured_outputs" || p == "response_format" || p == "tools"
            }
            val pricing = o.optJSONObject("pricing")
            val isFreeModel = pricing != null &&
                pricing.optString("prompt", "").trim().let { it == "0" || it == "0.0" } &&
                pricing.optString("completion", "").trim().let { it == "0" || it == "0.0" }
            val rank = when {
                id == "openrouter/free" || (isFreeModel && hasStructuredParam) -> 0
                "nemotron-3.5-lightning" in lower || "nemotron-3-nano-omni" in lower || "nemotron-3.5-super" in lower -> 0
                o.optBoolean("supports_structured_output", false) || o.optBoolean("supports_tools", false) -> 0
                isFreeModel || hasStructuredParam -> 1
                "cosmos-reason" in lower || "qwen4" in lower -> 2
                "instruct" in lower || "chat" in lower || "flash" in lower || "pro" in lower -> 1
                else -> 2
            }
            scored.add(rank to AiProviderModelEntry(id = id, displayName = display, supportsVision = visionGuess))
        }
        return scored
            .sortedWith(compareBy<Pair<Int, AiProviderModelEntry>> { it.first }.thenBy { it.second.id })
            .map { it.second }
            .take(80)
    }

    internal fun isNvidiaNimHost(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return "integrate.api.nvidia.com" in lower || ".api.nvidia.com" in lower
    }

    internal fun isOpenRouterHost(baseUrl: String): Boolean {
        val lower = baseUrl.lowercase()
        return "openrouter.ai" in lower
    }

    private val NON_CHAT_MODEL_TOKENS = listOf(
        "embed", "rerank", "nvclip", "clip", "guard", "safety", "pii",
        "decision", "detector", "calibration", "translate", "whisper",
        "nemoretriever", "parse", "reward", "tts", "asr", "ocr", "lyria",
    )

    internal fun extractFirstJsonObject(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }
        return null
    }

    private fun openConnection(
        fullUrl: String,
        method: String,
        protocol: AiProviderProtocol,
        apiKey: String,
        readTimeoutMs: Int = READ_TIMEOUT_MS,
    ): HttpURLConnection {
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            if (method == "POST") {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            if (apiKey.isNotBlank()) {
                if (protocol == AiProviderProtocol.ANTHROPIC) {
                    setRequestProperty("x-api-key", apiKey)
                    setRequestProperty("anthropic-version", ANTHROPIC_VERSION)
                } else {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }
        }
        return conn
    }

    private fun writeJsonBody(conn: HttpURLConnection, body: String) {
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(body)
            writer.flush()
        }
    }

    private fun readResponseBody(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val detail = extractErrorDetail(text)
            val lowerDetail = detail.lowercase()
            val friendly = when (code) {
                401, 403 -> "Authentication failed (HTTP $code). Check your API key."
                404 -> when {
                    "not found for account" in lowerDetail || ("function '" in lowerDetail && "not found" in lowerDetail) ->
                        "This model isn't enabled for your NVIDIA account (HTTP 404). Open Settings and pick Nemotron 3.5 Lightning 30B or Nemotron 3 Nano Omni 30B."
                    detail.isNotBlank() -> "Model or endpoint not found: $detail"
                    else -> "Endpoint or model not found (HTTP 404). Tap Fetch Models to pick a live model."
                }
                410 -> if (detail.isNotBlank()) "This model endpoint has been retired (HTTP 410): $detail" else "This model endpoint has been retired (HTTP 410). Pick a newer model in Settings."
                429 -> if (detail.isNotBlank() && !detail.equals("Provider returned error", ignoreCase = true)) {
                    "Rate limit or quota reached (HTTP 429): ${detail.take(140)}"
                } else {
                    "Rate limit or quota reached (HTTP 429). Retry shortly."
                }
                503 -> if (detail.isNotBlank()) "Provider temporarily unavailable (HTTP 503): $detail" else "Provider temporarily unavailable (HTTP 503). Retry shortly."
                else -> detail.ifBlank { text.take(160).ifBlank { "HTTP $code from provider." } }.take(200)
            }
            throw IllegalStateException(friendly)
        }
        return text
    }

    internal fun extractErrorDetail(rawErrorBody: String): String = runCatching {
        val obj = JSONObject(rawErrorBody)
        val errObj = obj.optJSONObject("error")
        val rawNested = errObj?.optJSONObject("metadata")?.optString("raw", "")?.trim().orEmpty()
        val unwrappedNested = if (rawNested.isNotBlank()) {
            runCatching {
                val inner = JSONObject(rawNested)
                inner.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: inner.optString("message").takeIf { it.isNotBlank() }
                    ?: rawNested
            }.getOrDefault(rawNested)
        } else ""
        val topMsg = errObj?.optString("message")?.takeIf { it.isNotBlank() }.orEmpty()
        when {
            unwrappedNested.isNotBlank() && (topMsg.isBlank() || topMsg.equals("Provider returned error", ignoreCase = true)) ->
                unwrappedNested
            topMsg.isNotBlank() -> topMsg
            else -> obj.optString("detail").takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: obj.optString("title").takeIf { it.isNotBlank() }
                ?: ""
        }
    }.getOrNull().orEmpty()

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
