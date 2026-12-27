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
    private const val READ_TIMEOUT_MS = 60_000
    private const val ANTHROPIC_VERSION = "2023-06-01"

    private fun buildSystemPrompt(chatMode: AiChatMode): String = buildString {
        appendLine("You are the AI Animation Director inside WeAnimate, a 2D frame-by-frame animation studio.")
        appendLine("ALWAYS inspect EXISTING_PROJECT_STATE and STUDIO_MEMORY first so you reuse completed layers/assets.")
        if (chatMode == AiChatMode.PLAN) {
            appendLine("MODE=PLAN: NEVER mutate the canvas. Respond with a strict JSON object with tools=[] and a full `plan` object.")
        } else {
            appendLine("MODE=DRAW: Respond with a strict JSON object containing a brief pre-flight `plan`, concise `reply`, and optional `tools`.")
        }
        appendLine("Return ONLY valid JSON matching:")
        appendLine(
            """{"reply":"2-3 concise sentences","tools":[],"plan":{"objective":"...","summary":"...","existingContextCheck":"...","styleNotes":"...","paletteHexes":["#FF1F71"],"steps":[{"title":"...","targetLayer":"...","role":"BACKGROUND|SKETCH|BASE_COLOR|LINE_ART|SHADING|HIGHLIGHTS|DETAILS|FX","goal":"...","alreadyExists":false}],"nextSuggestions":["..."],"risksOrQuestions":[]},"achievedSummary":["..."],"nextStepsSummary":["..."]}"""
        )
        appendLine("Available tool names for `tools`: DRAW_ARTWORK, SET_PALETTE, ADD_PARTICLES, ADD_ACTION_BURST, ADD_CYCLE_GUIDE, APPLY_SQUASH_STRETCH, ADD_CEL_SHADE, ADD_TRANSITION, SET_STORYBOARD_MARKERS, SET_DIRECTOR_STYLE, BRIDGE_LOOP, CLEANUP_LAYER, ADD_SCENE, SWITCH_SCENE, ADD_KEYFRAME, EXPORT_VIDEO.")
    }

    suspend fun runDirectorTurn(
        provider: AiProviderConfig,
        model: AiProviderModelEntry,
        apiKey: String,
        userMessage: String,
        recentHistory: List<AiChatMessage>,
        canvasInventory: String,
        memoryContext: String,
        chatMode: AiChatMode,
        attachedFrameBitmap: Bitmap? = null,
    ): AiAgentTurnResult = withContext(Dispatchers.IO) {
        val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
        if (provider.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException("No API key saved for ${provider.name}. Tap the settings icon to add your key.")
        }

        val maxTokens = model.maxOutputTokens.coerceIn(1024, 16_384)
        val systemPrompt = buildSystemPrompt(chatMode)
        val userPayload = buildString {
            appendLine(if (chatMode == AiChatMode.PLAN) "MODE=PLAN" else "MODE=DRAW")
            if (canvasInventory.isNotBlank()) {
                appendLine()
                appendLine(canvasInventory.take(1600))
            }
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext.take(1200))
            }
            appendLine()
            appendLine("USER_REQUEST: $userMessage")
        }

        val jpegBase64 = if (attachedFrameBitmap != null && provider.supportsVision && model.supportsVision) {
            encodeBitmapJpegBase64(attachedFrameBitmap)
        } else null

        val rawResult = when (provider.protocol) {
            AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                baseUrl = cleanUrl,
                modelId = model.id,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = jpegBase64,
                maxTokens = maxTokens,
            )
            AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                baseUrl = cleanUrl,
                modelId = model.id,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = jpegBase64,
                maxTokens = maxTokens,
            )
            AiProviderProtocol.FIREBASE_GEMINI -> {
                throw IllegalStateException("Built-in Gemini uses Firebase AI Logic directly.")
            }
        }

        val modelLabel = "${provider.name} · ${model.displayName.take(18)}"
        if (rawResult.hitMaxTokens) {
            // Automatic compact retry once with trimmed history & tighter token budget
            val compactRetry = runCatching {
                when (provider.protocol) {
                    AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                        baseUrl = cleanUrl,
                        modelId = model.id,
                        apiKey = apiKey,
                        systemPrompt = "$systemPrompt\nCOMPACT MODE: Reply in 1-2 short sentences. Minimal JSON.",
                        recentHistory = emptyList(),
                        userPayload = "${canvasInventory.take(600)}\nRequest: $userMessage",
                        imageBase64 = null,
                        maxTokens = maxTokens.coerceAtMost(4096),
                    )
                    AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                        baseUrl = cleanUrl,
                        modelId = model.id,
                        apiKey = apiKey,
                        systemPrompt = "$systemPrompt\nCOMPACT MODE: Reply in 1-2 short sentences. Minimal JSON.",
                        recentHistory = emptyList(),
                        userPayload = "${canvasInventory.take(600)}\nRequest: $userMessage",
                        imageBase64 = null,
                        maxTokens = maxTokens.coerceAtMost(4096),
                    )
                    AiProviderProtocol.FIREBASE_GEMINI -> rawResult
                }
            }.getOrNull()
            if (compactRetry != null && compactRetry.text.isNotBlank()) {
                return@withContext parseFlexibleTurnResponse(
                    rawText = compactRetry.text,
                    modelLabel = "$modelLabel (compact)",
                    chatMode = chatMode,
                )
            }
        }

        parseFlexibleTurnResponse(rawText = rawResult.text, modelLabel = modelLabel, chatMode = chatMode)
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
            parseModelsListJson(body, provider.supportsVision)
                .ifEmpty { throw IllegalStateException("No models returned by ${provider.name}.") }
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
        return@withContext try {
            val conn = openConnection("$cleanUrl/models", "GET", provider.protocol, apiKey)
            val body = readResponseBody(conn)
            val count = parseModelsListJson(body, provider.supportsVision).size
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            AiProviderConnectionResult(
                providerId = provider.id,
                ok = true,
                message = if (count > 0) "Connected · $count models available (${elapsed}ms)" else "Connected (${elapsed}ms)",
                latencyMs = elapsed,
            )
        } catch (e: Exception) {
            // Some OpenAI-compatible hosts disable /models; verify with a tiny ping completion
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            val msg = e.localizedMessage?.take(120).orEmpty()
            val fallbackOk = runCatching {
                when (provider.protocol) {
                    AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiCompatible(
                        baseUrl = cleanUrl,
                        modelId = modelId,
                        apiKey = apiKey,
                        systemPrompt = "Reply with OK.",
                        recentHistory = emptyList(),
                        userPayload = "ping",
                        imageBase64 = null,
                        maxTokens = 16,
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

    private fun callOpenAiCompatible(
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
        messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        recentHistory
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() }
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

        val body = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            put("max_tokens", maxTokens)
        }
        val conn = openConnection("$baseUrl/chat/completions", "POST", AiProviderProtocol.OPENAI_COMPATIBLE, apiKey)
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
            .filter { !it.isError && !it.wasCompacted && it.text.isNotBlank() }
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

    private fun parseOpenAiCompletion(rawJson: String): RawCompletion {
        val root = JSONObject(rawJson)
        val choice = root.optJSONArray("choices")?.optJSONObject(0)
            ?: throw IllegalStateException("Provider returned no completion choices.")
        val finish = choice.optString("finish_reason", "").lowercase()
        val msg = choice.optJSONObject("message")
        val contentAny = msg?.opt("content")
        val text = when (contentAny) {
            is String -> contentAny
            is JSONArray -> buildString {
                for (i in 0 until contentAny.length()) {
                    val part = contentAny.optJSONObject(i) ?: continue
                    append(part.optString("text", ""))
                }
            }
            else -> ""
        }.trim()
        return RawCompletion(text = text, hitMaxTokens = finish == "length" || finish == "max_tokens")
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

    internal fun parseFlexibleTurnResponse(
        rawText: String,
        modelLabel: String,
        chatMode: AiChatMode,
    ): AiAgentTurnResult {
        val candidateJson = extractFirstJsonObject(rawText)
        if (candidateJson != null) {
            val parsed = runCatching {
                AiAnimationAgent.parseAgentResponseJson(
                    jsonString = candidateJson,
                    modelLabel = modelLabel,
                    isPreFlightForDraw = chatMode == AiChatMode.DRAW,
                )
            }.getOrNull()
            if (parsed != null) {
                return if (chatMode == AiChatMode.PLAN) parsed.copy(toolCalls = emptyList()) else parsed
            }
        }
        // Clean prose fallback if a third-party model ignored strict JSON formatting
        val fallbackReply = rawText.trim().ifBlank { "Received an empty response from $modelLabel." }
        return AiAgentTurnResult(
            reply = fallbackReply,
            toolCalls = emptyList(),
            modelLabel = modelLabel,
        )
    }

    internal fun parseModelsListJson(rawJson: String, defaultVision: Boolean): List<AiProviderModelEntry> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
        val out = mutableListOf<AiProviderModelEntry>()
        val seen = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", o.optString("name", "")).trim()
            if (id.isEmpty() || !seen.add(id)) continue
            val display = o.optString("display_name", id).trim().ifBlank { id }
            val lower = id.lowercase()
            val visionGuess = defaultVision || "vision" in lower || "4o" in lower || "4.1" in lower ||
                "claude" in lower || "gemini" in lower
            out.add(AiProviderModelEntry(id = id, displayName = display, supportsVision = visionGuess))
        }
        return out.sortedBy { it.id }.take(80)
    }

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
    ): HttpURLConnection {
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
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
            val detail = runCatching {
                val obj = JSONObject(text)
                obj.optJSONObject("error")?.optString("message")
                    ?: obj.optString("message").takeIf { it.isNotBlank() }
            }.getOrNull().orEmpty()
            val friendly = when (code) {
                401, 403 -> "Authentication failed (HTTP $code). Check your API key."
                404 -> "Endpoint or model not found (HTTP 404). Verify base URL and model ID."
                429 -> "Rate limit or quota reached (HTTP 429). Retry shortly."
                else -> detail.ifBlank { "HTTP $code from provider." }.take(160)
            }
            throw IllegalStateException(friendly)
        }
        return text
    }

    private fun encodeBitmapJpegBase64(bitmap: Bitmap): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }
}
