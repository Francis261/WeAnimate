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
    private const val ANTHROPIC_VERSION = "2023-06-01"

    internal fun buildSystemPrompt(chatMode: AiChatMode, stepIndex: Int = 1): String = buildString {
        appendLine("You are the autonomous AI Animation Agent inside WeAnimate, a 2D frame-by-frame animation studio.")
        appendLine("CRITICAL RULES:")
        appendLine("1. THINK FIRST: Always start your JSON with a concise \"thought\" explaining what already exists in EXISTING_PROJECT_STATE / STUDIO_MEMORY and your exact next action BEFORE selecting tools.")
        appendLine("2. GREETINGS / PURE Q&A: If the user says \"Hi\", asks a question, or makes casual chat, respond naturally with intent=\"CHAT\", done=true, tools=[], and omit \"plan\" (set it to null). Do NOT invent plans or call tools for greetings.")
        if (chatMode == AiChatMode.PLAN) {
            appendLine("3. MODE=PLAN (Read-only): NEVER mutate the canvas. Always set tools=[] and done=true. For planning requests set intent=\"PLAN\" and populate \"plan\" with objective, existingContextCheck, and concrete steps.")
        } else {
            appendLine("3. MODE=DRAW (Autonomous Agent Step $stepIndex): NEVER stop after writing a plan! When the user asks to change, draw, animate, color, add FX, or polish anything, set intent=\"ACT\" and return real executable tool objects in \"tools\" right now.")
            appendLine("4. MULTI-STEP LOOP: After your tools run, you will receive PREVIOUS_STEP_OBSERVATIONS with exact results and updated canvas state. Verify your work. Set done=false if more steps remain; set done=true (and intent=\"DONE\" if no more tools are needed) once the whole request is finished.")
            appendLine("5. RESPECT STEERING: If LIVE_USER_STEERING is present, adapt your plan and next tools immediately.")
        }
        appendLine()
        appendLine("Return ONLY a valid JSON object (no markdown fences, no text outside JSON):")
        appendLine("""{"thought":"1-2 concise sentences checking canvas & deciding next step","intent":"CHAT|PLAN|ACT|DONE","done":true,"reply":"1-3 concise sentences for the user","tools":[...],"plan":null,"achievedSummary":[],"nextStepsSummary":[]}""")
        appendLine()
        appendLine("Optional \"plan\" object (only for MODE=PLAN or multi-stage tasks):")
        appendLine("""{"objective":"...","summary":"...","existingContextCheck":"...","styleNotes":"...","paletteHexes":["#FF1F71"],"steps":[{"title":"...","targetLayer":"...","role":"BACKGROUND|SKETCH|BASE_COLOR|LINE_ART|SHADING|HIGHLIGHTS|FX","goal":"...","alreadyExists":false}],"nextSuggestions":[],"risksOrQuestions":[]}""")
        appendLine()
        appendLine("TOOL SCHEMAS for \"tools\" array (use normalized x,y coordinates in 0.05..0.95):")
        appendLine("""- SET_DIRECTOR_STYLE: {"tool":"SET_DIRECTOR_STYLE","bgHex":"#FFE047","fps":12,"overlayMode":"NONE|VIGNETTE|FILM_GRAIN|SCANLINES|HALFTONE|PAPER_TEXTURE","letterbox":"OFF|CINEMA_235|WIDESCREEN_185|CLASSIC_43","safeZone":"OFF|TIKTOK_REELS|YOUTUBE_SHORTS|BROADCAST_TV","intensity":0.5} (Use this to change background color, FPS, grain, or framing!)""")
        appendLine("""- DRAW_ARTWORK: {"tool":"DRAW_ARTWORK","layerName":"Hero","elements":[{"shape":"OVAL|RECT|TRIANGLE|STAR|ARROW|LINE|PATH|TEXT","colorHex":"#FF1F71","gradientEndHex":"#B0124F","brushStyle":"PEN|INK|MARKER|AIRBRUSH_SOFT|GOUACHE|GLOW|SOFT_SHADE|PENCIL","filled":true,"strokeWidth":0.014,"opacity":1.0,"points":[{"x":0.3,"y":0.3},{"x":0.7,"y":0.7}],"text":""}]}""")
        appendLine("""- CREATE_PRODUCTION: {"tool":"CREATE_PRODUCTION","layerName":"Runner","frameCount":6,"fps":12,"bgHex":"#101320","frames":[{"frameIndex":0,"offsetX":0,"offsetY":0,"scaleX":1,"scaleY":1,"rotationDeg":0,"elements":[...]}]}""")
        appendLine("""- CREATE_SYMBOL_ASSET: {"tool":"CREATE_SYMBOL_ASSET","assetName":"Prop","elements":[...]}""")
        appendLine("""- SET_PALETTE: {"tool":"SET_PALETTE","assetName":"Retro Night","hexColors":["#111625","#FF1F71","#38BDF8","#FFD166","#F8FAFC"]}""")
        appendLine("""- ADD_PARTICLES: {"tool":"ADD_PARTICLES","preset":"RAIN|SNOW|SPARKLES|DUST|CONFETTI|EMBERS","intensity":0.7}""")
        appendLine("""- ADD_ACTION_BURST: {"tool":"ADD_ACTION_BURST","preset":"RADIAL_SPEED|WHIP_LINES|IMPACT_FLASH|STAR_BURST","colorHex":"#FFFFFF","secondaryHex":"#FF1F71","startFrame":0,"durationFrames":4}""")
        appendLine("""- ADD_CYCLE_GUIDE: {"tool":"ADD_CYCLE_GUIDE","preset":"WALK|RUN|SNEAK|JUMP|IDLE|WAVE","colorHex":"#38BDF8"}""")
        appendLine("""- APPLY_SQUASH_STRETCH: {"tool":"APPLY_SQUASH_STRETCH","preset":"BOUNCE_SQUASH|ANTICIPATION|OVERSHOOT|IMPACT_PULSE|SPEED_SMEAR","startFrame":0,"durationFrames":6,"intensity":0.7}""")
        appendLine("""- ADD_CEL_SHADE: {"tool":"ADD_CEL_SHADE","preset":"SHADOW|RIM_LIGHT|DUAL_TONE","colorHex":"#282048","secondaryHex":"#FFF5B8","intensity":0.55}""")
        appendLine("""- ADD_TRANSITION: {"tool":"ADD_TRANSITION","preset":"FADE_IN|FADE_OUT|IRIS_CLOSE|IRIS_OPEN|WIPE_LEFT|FLASH_WHITE|GLITCH_BARS|IMPACT_SHAKE","startFrame":0,"durationFrames":5,"colorHex":"#0A0A10","intensity":0.7}""")
        appendLine("""- SET_STORYBOARD_MARKERS: {"tool":"SET_STORYBOARD_MARKERS","markers":[{"frameNumber":1,"label":"Start"},{"frameNumber":4,"label":"Peak"}]}""")
        appendLine("""- BRIDGE_LOOP: {"tool":"BRIDGE_LOOP","durationFrames":2}""")
        appendLine("""- CLEANUP_LAYER: {"tool":"CLEANUP_LAYER","preset":"SMOOTH|MERGE_DOWN|FLATTEN|TRIM_TAIL"}""")
        appendLine("""- ADD_SCENE: {"tool":"ADD_SCENE","assetName":"Scene 2","frameCount":8,"fps":12,"bgHex":"#181C2E","transition":"CUT|CROSSFADE|DIP_BLACK|WIPE_LEFT|SLIDE_LEFT|FLASH_WHITE","copyBg":false}""")
        appendLine("""- SWITCH_SCENE: {"tool":"SWITCH_SCENE","sceneIndex":0}""")
        appendLine("""- ADD_KEYFRAME: {"tool":"ADD_KEYFRAME","startFrame":2,"assetName":"Peak","offsetX":0,"offsetY":-0.1,"scaleX":1,"scaleY":1,"rotationDeg":0,"easing":"LINEAR|SMOOTH|BOUNCE|HOLD"}""")
        appendLine("""- EXPORT_VIDEO: {"tool":"EXPORT_VIDEO","preset":"MP4|GIF|SPRITE_SHEET|CONTACT_SHEET"}""")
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
        stepObservations: List<String> = emptyList(),
        userSteeringNotes: List<String> = emptyList(),
        stepIndex: Int = 1,
    ): AiAgentTurnResult = withContext(Dispatchers.IO) {
        val cleanUrl = validateProviderBaseUrl(provider.baseUrl).getOrThrow()
        if (provider.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException("No API key saved for ${provider.name}. Tap the settings icon to add your key.")
        }

        val maxTokens = model.maxOutputTokens.coerceIn(1024, 16_384)
        val systemPrompt = buildSystemPrompt(chatMode, stepIndex = stepIndex)
        val userPayload = buildString {
            appendLine(if (chatMode == AiChatMode.PLAN) "MODE=PLAN" else "MODE=DRAW (Agent Step $stepIndex)")
            if (canvasInventory.isNotBlank()) {
                appendLine()
                appendLine(canvasInventory.take(1600))
            }
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext.take(1200))
            }
            if (stepObservations.isNotEmpty()) {
                appendLine()
                appendLine("PREVIOUS_STEP_OBSERVATIONS:")
                stepObservations.takeLast(6).forEach { obs -> appendLine("- ${obs.take(400)}") }
            }
            if (userSteeringNotes.isNotEmpty()) {
                appendLine()
                appendLine("LIVE_USER_STEERING (prioritize immediately):")
                userSteeringNotes.forEach { note -> appendLine("- ${note.take(260)}") }
            }
            appendLine()
            appendLine("USER_REQUEST: $userMessage")
        }

        val isNvidia = isNvidiaNimHost(cleanUrl)
        val jpegBase64 = if (attachedFrameBitmap != null && provider.supportsVision && model.supportsVision) {
            encodeBitmapJpegBase64(attachedFrameBitmap)
        } else null

        val rawResult = when (provider.protocol) {
            AiProviderProtocol.ANTHROPIC -> callAnthropicWithFallbacks(
                baseUrl = cleanUrl,
                modelId = model.id,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = jpegBase64,
                maxTokens = maxTokens,
            )
            AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                baseUrl = cleanUrl,
                modelId = model.id,
                apiKey = apiKey,
                systemPrompt = systemPrompt,
                recentHistory = recentHistory,
                userPayload = userPayload,
                imageBase64 = jpegBase64,
                maxTokens = maxTokens,
                disableThinking = isNvidia,
            )
            AiProviderProtocol.FIREBASE_GEMINI -> {
                throw IllegalStateException("Built-in Gemini uses Firebase AI Logic directly.")
            }
        }

        val modelLabel = "${provider.name} · ${model.shortDisplayLabel}"
        if (rawResult.hitMaxTokens || rawResult.text.isBlank()) {
            // Automatic compact retry once with trimmed history & tighter token budget
            val compactRetry = runCatching {
                when (provider.protocol) {
                    AiProviderProtocol.ANTHROPIC -> callAnthropicMessages(
                        baseUrl = cleanUrl,
                        modelId = model.id,
                        apiKey = apiKey,
                        systemPrompt = "$systemPrompt\nCOMPACT MODE: Reply in 1-2 short sentences. Minimal valid JSON.",
                        recentHistory = emptyList(),
                        userPayload = "${canvasInventory.take(600)}\nRequest: $userMessage",
                        imageBase64 = null,
                        maxTokens = maxTokens.coerceAtMost(4096),
                    )
                    AiProviderProtocol.OPENAI_COMPATIBLE -> callOpenAiWithFallbacks(
                        baseUrl = cleanUrl,
                        modelId = model.id,
                        apiKey = apiKey,
                        systemPrompt = "$systemPrompt\nCOMPACT MODE: Reply in 1-2 short sentences. Minimal valid JSON.",
                        recentHistory = emptyList(),
                        userPayload = "${canvasInventory.take(600)}\nRequest: $userMessage",
                        imageBase64 = null,
                        maxTokens = maxTokens.coerceAtMost(4096),
                        disableThinking = isNvidia,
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
        retriedSafetyOnce: Boolean = false,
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
            )
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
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
                    retriedSafetyOnce = retriedSafetyOnce,
                )
            }
            // Any model that rejects multimodal inputs (e.g. "--enable-multimodal", NIM safety screen 503) — retry text-only.
            if (imageBase64 != null && shouldRetryTextOnly(msg)) {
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
                    retriedSafetyOnce = retriedSafetyOnce,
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
                    retriedSafetyOnce = true,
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
            "unsupported media" in lower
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
            if (disableThinking) {
                put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
            }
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
                val safeReply = parsed.reply.ifBlank {
                    parsed.planCard?.summary?.takeIf { it.isNotBlank() }
                        ?: parsed.planCard?.objective?.takeIf { it.isNotBlank() }
                        ?: if (parsed.toolCalls.isNotEmpty()) "Executed ${parsed.toolCalls.size} studio action${if (parsed.toolCalls.size == 1) "" else "s"}." else ""
                }
                val normalized = parsed.copy(reply = safeReply)
                return if (chatMode == AiChatMode.PLAN) {
                    normalized.copy(toolCalls = emptyList(), isDone = true)
                } else {
                    normalized
                }
            }
        }
        // Clean prose fallback if a third-party model ignored strict JSON formatting
        val fallbackReply = rawText.trim().ifBlank { "Received an empty response from $modelLabel. Try a faster chat model or retry." }
        return AiAgentTurnResult(
            reply = fallbackReply,
            toolCalls = emptyList(),
            modelLabel = modelLabel,
            intent = "CHAT",
            isDone = true,
        )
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
            val display = o.optString("display_name", id).trim().ifBlank { id }
            val visionGuess = if (isNvidia) {
                defaultVision
            } else {
                defaultVision || "vision" in lower || "4o" in lower || "4.1" in lower ||
                    "claude" in lower || "gemini" in lower
            }
            val rank = when {
                o.optBoolean("supports_structured_output", false) || o.optBoolean("supports_tools", false) -> 0
                "nemotron-3.5-lightning" in lower || "nemotron-3.5-super" in lower || "qwen4" in lower || "nemotron-3-nano" in lower -> 0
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

    private val NON_CHAT_MODEL_TOKENS = listOf(
        "embed", "rerank", "nvclip", "clip", "guard", "safety", "pii",
        "decision", "detector", "calibration", "translate", "whisper",
        "nemoretriever", "parse", "reward", "tts", "asr", "ocr",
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
                obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: obj.optString("detail").takeIf { it.isNotBlank() }
                    ?: obj.optString("message").takeIf { it.isNotBlank() }
                    ?: obj.optString("title").takeIf { it.isNotBlank() }
            }.getOrNull().orEmpty()
            val lowerDetail = detail.lowercase()
            val friendly = when (code) {
                401, 403 -> "Authentication failed (HTTP $code). Check your API key."
                404 -> when {
                    "not found for account" in lowerDetail || ("function '" in lowerDetail && "not found" in lowerDetail) ->
                        "This model isn't enabled for your API key. Open Settings and pick a verified model like Nemotron 3.5 Lite or Qwen 4 35B."
                    detail.isNotBlank() -> "Model or endpoint not found: $detail"
                    else -> "Endpoint or model not found (HTTP 404). Tap Fetch Models to pick a live model."
                }
                410 -> if (detail.isNotBlank()) "Model retired (HTTP 410): $detail" else "This model has been retired (HTTP 410). Tap Reset Defaults or Fetch Models."
                429 -> "Rate limit or quota reached (HTTP 429). Retry shortly."
                503 -> if (detail.isNotBlank()) "Provider temporarily unavailable (HTTP 503): $detail" else "Provider temporarily unavailable (HTTP 503). Retry shortly."
                else -> detail.ifBlank { text.take(160).ifBlank { "HTTP $code from provider." } }.take(200)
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
