package com.example

import com.example.ai.AiChatMode
import com.example.ai.AiDefaultProviders
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderModelEntry
import com.example.ai.AiProviderProtocol
import com.example.ai.AiProviderStore
import com.example.ai.AiSecretCipher
import com.example.ai.ExternalAiChatClient
import com.example.ai.maskApiKeyHint
import com.example.ai.validateProviderBaseUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiProviderSettingsTest {

    private val testCipher = object : AiSecretCipher {
        override fun encrypt(plainText: String): String =
            "ENC:" + Base64.getEncoder().encodeToString(plainText.toByteArray(Charsets.UTF_8).reversedArray())

        override fun decrypt(cipherText: String): String {
            require(cipherText.startsWith("ENC:"))
            val decoded = Base64.getDecoder().decode(cipherText.removePrefix("ENC:"))
            return String(decoded.reversedArray(), Charsets.UTF_8)
        }
    }

    @Test
    fun defaultProvidersIncludeAllSixAndGeminiIsKeyless() {
        val names = AiDefaultProviders.all.map { it.name }
        assertEquals(6, names.size)
        assertTrue(names.containsAll(listOf("Gemini", "OpenAI", "Claude", "Ollama Cloud", "NVIDIA", "Grok")))

        val gemini = AiDefaultProviders.byId(AiDefaultProviders.GEMINI_ID)
        assertNotNull(gemini)
        assertEquals(AiProviderProtocol.FIREBASE_GEMINI, gemini!!.protocol)
        assertFalse(gemini.requiresApiKey)
        assertTrue(gemini.models.isNotEmpty())

        AiDefaultProviders.all.filter { it.id != AiDefaultProviders.GEMINI_ID }.forEach { provider ->
            assertTrue("${provider.name} should require an API key", provider.requiresApiKey)
            assertTrue("${provider.name} should have a valid HTTPS URL", validateProviderBaseUrl(provider.baseUrl).isSuccess)
            assertTrue("${provider.name} should include default models", provider.models.isNotEmpty())
        }
    }

    @Test
    fun validateProviderBaseUrlAcceptsPublicHttpsAndRejectsUnsafeUrls() {
        assertEquals(
            "https://api.openai.com/v1",
            validateProviderBaseUrl("https://api.openai.com/v1/").getOrThrow(),
        )
        assertEquals(
            "https://openrouter.ai/api/v1",
            validateProviderBaseUrl("https://openrouter.ai/api/v1").getOrThrow(),
        )
        assertEquals(
            "https://custom.example.com:8443/v1",
            validateProviderBaseUrl("https://custom.example.com:8443/v1/").getOrThrow(),
        )

        val rejected = listOf(
            "",
            "http://api.openai.com/v1",
            "https://localhost/v1",
            "https://127.0.0.1/v1",
            "https://169.254.169.254/latest/meta-data",
            "https://192.168.1.10/v1",
            "https://10.0.0.5/v1",
            "https://172.16.0.1/v1",
            "https://user:pass@api.openai.com/v1",
            "https://api.openai.com/v1?key=secret",
            "https://api.openai.com/v1#frag",
            "not-a-url",
        )
        rejected.forEach { bad ->
            assertTrue("Expected rejection for: $bad", validateProviderBaseUrl(bad).isFailure)
        }
    }

    @Test
    fun storePersistsCustomProvidersEncryptsKeysAndFallsBackOnDelete() {
        val dir = Files.createTempDirectory("ai_provider_store_test").toFile()
        try {
            val store = AiProviderStore(dir, testCipher)
            val initial = store.loadRegistry()
            assertEquals(AiDefaultProviders.GEMINI_ID, initial.activeProviderId)
            assertTrue(initial.isReady(initial.activeProvider))

            val custom = AiProviderConfig(
                id = "custom_openrouter",
                name = "OpenRouter",
                protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
                baseUrl = "https://openrouter.ai/api/v1",
                isBuiltIn = false,
                requiresApiKey = true,
                supportsVision = true,
                models = listOf(
                    AiProviderModelEntry("anthropic/claude-sonnet-4", "Claude Sonnet 4", supportsVision = true, maxOutputTokens = 16_384),
                ),
            )
            store.upsertProvider(custom)
            val secret = "sk-or-v1-test-1234567890abcdef"
            store.saveApiKey(custom.id, secret)

            // Verify raw key is never persisted in plaintext on disk
            val keyFileText = dir.resolve("provider_keys.enc").readText()
            assertFalse(keyFileText.contains(secret))

            store.selectActive(custom.id, "anthropic/claude-sonnet-4")
            val reloaded = store.loadRegistry()
            assertEquals(custom.id, reloaded.activeProviderId)
            assertEquals("anthropic/claude-sonnet-4", reloaded.activeModelId)
            assertTrue(reloaded.isReady(reloaded.activeProvider))
            assertEquals(secret, store.getApiKey(custom.id))
            assertEquals("sk-o••••cdef", reloaded.maskedKeyHints[custom.id])

            // Edit built-in OpenAI and reset it back to defaults
            val editedOpenAi = AiDefaultProviders.byId(AiDefaultProviders.OPENAI_ID)!!.copy(
                models = listOf(AiProviderModelEntry("custom-gpt", "Custom GPT")),
            )
            store.upsertProvider(editedOpenAi)
            assertEquals(listOf("custom-gpt"), store.loadRegistry().providers.first { it.id == AiDefaultProviders.OPENAI_ID }.models.map { it.id })
            store.resetBuiltInProvider(AiDefaultProviders.OPENAI_ID)
            assertTrue(store.loadRegistry().providers.first { it.id == AiDefaultProviders.OPENAI_ID }.models.any { it.id == "gpt-4.1" })

            // Clear API key
            store.clearApiKey(custom.id)
            assertEquals("", store.getApiKey(custom.id))
            assertFalse(store.loadRegistry().isReady(custom))

            // Delete active custom provider -> falls back to Gemini
            val afterDelete = store.deleteCustomProvider(custom.id)
            assertEquals(AiDefaultProviders.GEMINI_ID, afterDelete.activeProviderId)
            assertFalse(afterDelete.providers.any { it.id == custom.id })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun parseFlexibleTurnResponseHandlesJsonFencedProseAndPlanMode() {
        val drawJson = """
            ```json
            {"reply":"Adding a glowing background.","tools":[{"tool":"SET_PALETTE","paletteName":"Neon","colorsHex":["#FF1F71","#38BDF8"]}],"plan":{"objective":"Style scene","summary":"Create neon palette","existingContextCheck":"Checked layers","styleNotes":"Crisp ink","paletteHexes":["#FF1F71"],"steps":[{"title":"Palette","targetLayer":"Base","role":"BASE_COLOR","goal":"Apply colors","alreadyExists":false}]}}
            ```
        """.trimIndent()

        val drawTurn = ExternalAiChatClient.parseFlexibleTurnResponse(drawJson, "OpenAI · GPT-4.1", AiChatMode.DRAW)
        assertEquals("Adding a glowing background.", drawTurn.reply)
        assertEquals(1, drawTurn.toolCalls.size)
        assertNotNull(drawTurn.planCard)

        val planTurn = ExternalAiChatClient.parseFlexibleTurnResponse(drawJson, "Claude · Sonnet 4", AiChatMode.PLAN)
        assertTrue("Plan mode must remain read-only with no tool calls", planTurn.toolCalls.isEmpty())
        assertNotNull(planTurn.planCard)

        val proseTurn = ExternalAiChatClient.parseFlexibleTurnResponse(
            "Start with a 3-frame anticipation pose before the jump.",
            "Grok · Grok 3",
            AiChatMode.DRAW,
        )
        assertEquals("Start with a 3-frame anticipation pose before the jump.", proseTurn.reply)
        assertTrue(proseTurn.toolCalls.isEmpty())
    }

    @Test
    fun parseModelsListJsonAndMaskApiKeyHint() {
        val openAiJson = """
            {"data":[{"id":"gpt-4o-mini"},{"id":"gpt-4.1","display_name":"GPT-4.1"},{"id":"gpt-4o-mini"}]}
        """.trimIndent()
        val parsed = ExternalAiChatClient.parseModelsListJson(openAiJson, defaultVision = false)
        assertEquals(2, parsed.size)
        assertEquals("gpt-4.1", parsed[0].id)
        assertEquals("GPT-4.1", parsed[0].displayName)
        assertTrue(parsed[0].supportsVision)

        assertEquals("", maskApiKeyHint("   "))
        assertEquals("••••56", maskApiKeyHint("123456"))
        assertEquals("sk-a••••wxyz", maskApiKeyHint("sk-abcdefghwxyz"))
    }

    @Test
    fun nvidiaModelsFilterNonChatAndMigrateRetiredDefaults() {
        val nvidiaRaw = """
            {"data":[
              {"id":"nvidia/embed-qa-4"},
              {"id":"nvidia/llama-3.1-nemotron-safety-guard-8b-v3"},
              {"id":"nvidia/nemotron-3.5-decision-8b","supported_endpoints":["/v1/decisions"]},
              {"id":"nvidia/nvclip"},
              {"id":"fastino/gliner2-pii"},
              {"id":"nvidia/ai-synthetic-video-detector"},
              {"id":"nvidia/riva-translate-4b-instruct-v2"},
              {"id":"qwen/qwen4-35b-a3b","supports_structured_output":true,"supports_tools":true},
              {"id":"nvidia/nemotron-3.5-lightning-30b-a3b"},
              {"id":"bigcode/starcoder2-15b"}
            ]}
        """.trimIndent()

        val filtered = ExternalAiChatClient.parseModelsListJson(nvidiaRaw, defaultVision = false, isNvidia = true)
        val ids = filtered.map { it.id }
        assertTrue(ids.contains("nvidia/nemotron-3.5-lightning-30b-a3b"))
        assertTrue(ids.contains("qwen/qwen4-35b-a3b"))
        assertFalse(ids.any { "embed" in it || "guard" in it || "decision" in it || "nvclip" in it || "pii" in it || "detector" in it || "translate" in it })
        assertFalse("NVIDIA free models should stay text-only by default", filtered.any { it.supportsVision })
        assertTrue(ExternalAiChatClient.isNvidiaNimHost("https://integrate.api.nvidia.com/v1"))
        assertFalse(ExternalAiChatClient.isNvidiaNimHost("https://api.openai.com/v1"))

        val dir = Files.createTempDirectory("ai_nvidia_migrate_test").toFile()
        try {
            val store = AiProviderStore(dir, testCipher)
            val staleNvidia = AiDefaultProviders.byId(AiDefaultProviders.NVIDIA_ID)!!.copy(
                models = listOf(
                    AiProviderModelEntry("meta/llama-3.3-70b-instruct", "Old Llama"),
                    AiProviderModelEntry("deepseek-ai/deepseek-r1", "Old R1"),
                    AiProviderModelEntry("nvidia/llama-3.1-nemotron-70b-instruct", "Old Nemotron"),
                ),
            )
            store.upsertProvider(staleNvidia)
            store.selectActive(AiDefaultProviders.NVIDIA_ID, "meta/llama-3.3-70b-instruct")

            val migrated = store.loadRegistry()
            val nvidia = migrated.providers.first { it.id == AiDefaultProviders.NVIDIA_ID }
            assertEquals("nvidia/nemotron-3.5-lightning-30b-a3b", nvidia.models.first().id)
            assertEquals("nvidia/nemotron-3.5-lightning-30b-a3b", migrated.activeModelId)
        } finally {
            dir.deleteRecursively()
        }

        val emptyReplyJson = """{"reply":"","tools":[],"plan":{"objective":"Bounce","summary":"6-frame bounce cycle","existingContextCheck":"ok","styleNotes":"ink","paletteHexes":["#FF1F71"],"steps":[]}}"""
        val turn = ExternalAiChatClient.parseFlexibleTurnResponse(emptyReplyJson, "NVIDIA · Nemotron 3 Nano", AiChatMode.PLAN)
        assertEquals("6-frame bounce cycle", turn.reply)
    }

    @Test
    fun multimodalAndSafetyScreeningErrorsTriggerFallbackAndFriendlyMessages() {
        val mmError = "Received multimodal data but multimodal processing is not enabled. Use --enable-multimodal flag to enable multimodal processing."
        val safetyError = "Provider temporarily unavailable (HTTP 503): content safety screening is temporarily unavailable"

        assertTrue(ExternalAiChatClient.shouldRetryTextOnly(mmError))
        assertTrue(ExternalAiChatClient.shouldRetryTextOnly(safetyError))
        assertFalse(ExternalAiChatClient.shouldRetryTextOnly("Rate limit reached (HTTP 429)"))

        assertTrue(ExternalAiChatClient.isTransientSafetyScreenError(safetyError))
        assertFalse(ExternalAiChatClient.isTransientSafetyScreenError(mmError))

        val friendlyMm = com.example.ai.formatFriendlyAiError(IllegalStateException(mmError))
        assertFalse(friendlyMm.contains("--enable-multimodal"))
        assertTrue(friendlyMm.contains("text-only", ignoreCase = true))

        val friendlySafety = com.example.ai.formatFriendlyAiError(IllegalStateException(safetyError))
        assertTrue(friendlySafety.contains("safety screen", ignoreCase = true))

        // Verify legacy NVIDIA supportsVision=true resets when migrating retired defaults
        val dir = Files.createTempDirectory("ai_nvidia_vision_reset_test").toFile()
        try {
            val store = AiProviderStore(dir, testCipher)
            val staleVisionNvidia = AiDefaultProviders.byId(AiDefaultProviders.NVIDIA_ID)!!.copy(
                supportsVision = true,
                models = listOf(AiProviderModelEntry("meta/llama-3.3-70b-instruct", "Old Llama", supportsVision = true)),
            )
            store.upsertProvider(staleVisionNvidia)
            val migrated = store.loadRegistry().providers.first { it.id == AiDefaultProviders.NVIDIA_ID }
            assertFalse("Legacy NVIDIA supportsVision should reset to false on migration", migrated.supportsVision)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun unifiedAgentProtocolAliasesShortLabelsAndAccountError() {
        // 1. Casual greeting parses as CHAT, done=true, no tools, no plan
        val chatJson = """{"thought":"User only said hi.","intent":"CHAT","done":true,"reply":"Hey! What would you like to animate?","tools":[],"plan":null}"""
        val chatTurn = ExternalAiChatClient.parseFlexibleTurnResponse(chatJson, "NVIDIA · Nemotron 3.5 Lite", AiChatMode.DRAW)
        assertEquals("CHAT", chatTurn.intent)
        assertTrue(chatTurn.isDone)
        assertEquals("User only said hi.", chatTurn.thought)
        assertTrue(chatTurn.toolCalls.isEmpty())

        // 2. Action step with SET_BG_COLOR alias maps cleanly to SET_DIRECTOR_STYLE with bgHex
        val bgJson = """{"thought":"User wants a yellow background.","intent":"ACT","done":false,"reply":"Changing background to yellow.","tools":[{"tool":"SET_BG_COLOR","colorHex":"#FFE047"}]}"""
        val bgTurn = ExternalAiChatClient.parseFlexibleTurnResponse(bgJson, "NVIDIA · Qwen 4 35B", AiChatMode.DRAW)
        assertEquals("ACT", bgTurn.intent)
        assertFalse(bgTurn.isDone)
        assertEquals(1, bgTurn.toolCalls.size)
        assertEquals(com.example.ai.AiToolKind.SET_DIRECTOR_STYLE, bgTurn.toolCalls.first().tool)
        assertEquals("#FFE047", bgTurn.toolCalls.first().bgHex)

        // 3. System prompt exposes concrete JSON tool schemas and Think-First / no-plan-stall rules
        val drawSys = ExternalAiChatClient.buildSystemPrompt(AiChatMode.DRAW, stepIndex = 2)
        assertTrue(drawSys.contains("THINK FIRST"))
        assertTrue(drawSys.contains("SET_DIRECTOR_STYLE"))
        assertTrue(drawSys.contains("DRAW_ARTWORK"))
        assertTrue(drawSys.contains("PREVIOUS_STEP_OBSERVATIONS"))
        assertTrue(drawSys.contains("LIVE_USER_STEERING"))

        // 4. Short friendly model label strips vendor prefix and stays readable
        val shortNvidia = com.example.ai.formatShortModelLabel("nvidia/nemotron-3.5-lightning-30b-a3b")
        assertFalse(shortNvidia.contains("nvidia/"))
        assertTrue(shortNvidia.length <= 22)
        assertEquals("Qwen 4 35B", com.example.ai.formatShortModelLabel("Qwen 4 35B"))

        // 5. Unauthorized account model error translates to actionable message
        val accountErr = "Model or endpoint not found: Function 'e199b43b-6c62-4a63-9379-f60e1a953236': Not found for account 'abc'"
        val friendly = com.example.ai.formatFriendlyAiError(IllegalStateException(accountErr))
        assertTrue(friendly.contains("isn't enabled", ignoreCase = true))
        assertFalse(friendly.contains("e199b43b"))
    }

    @Test
    fun openRouterHostModelsReasoningAndNestedErrorParsing() {
        assertTrue(ExternalAiChatClient.isOpenRouterHost("https://openrouter.ai/api/v1"))
        assertFalse(ExternalAiChatClient.isOpenRouterHost("https://api.openai.com/v1"))

        // 1. OpenRouter wraps upstream errors inside error.metadata.raw
        val wrapped503 = """
            {"error":{"message":"Provider returned error","code":503,"metadata":{"raw":"{\"error\":{\"message\":\"content safety screening is temporarily unavailable\"}}","provider_name":"Nvidia"}}}
        """.trimIndent()
        val unwrapped503 = ExternalAiChatClient.extractErrorDetail(wrapped503)
        assertTrue(unwrapped503.contains("content safety screening", ignoreCase = true))
        assertTrue(ExternalAiChatClient.shouldRetryTextOnly(unwrapped503))
        assertTrue(ExternalAiChatClient.isTransientSafetyScreenError(unwrapped503))

        val wrapped429 = """
            {"error":{"message":"Provider returned error","code":429,"metadata":{"raw":"google/gemma-4-26b-a4b-it:free is temporarily rate-limited upstream."}}}
        """.trimIndent()
        assertTrue(ExternalAiChatClient.extractErrorDetail(wrapped429).contains("temporarily rate-limited upstream"))

        // 2. Model list uses architecture.input_modalities, filters non-text output models, and ranks free/structured models high
        val openRouterModels = """
            {"data":[
              {"id":"google/lyria-4","architecture":{"input_modalities":["text"],"output_modalities":["audio"]},"pricing":{"prompt":"0","completion":"0"}},
              {"id":"acme/paid-chat","architecture":{"input_modalities":["text"],"output_modalities":["text"]},"pricing":{"prompt":"0.001","completion":"0.002"}},
              {"id":"particle-ai/particle-1:free","name":"Particle 1 (free)","architecture":{"input_modalities":["text","image"],"output_modalities":["text"]},"pricing":{"prompt":"0","completion":"0"},"supported_parameters":["response_format","tools"]},
              {"id":"nvidia/nemotron-3.5-lightning:free","name":"Nemotron 3.5 Lightning (free)","architecture":{"input_modalities":["text"],"output_modalities":["text"]},"pricing":{"prompt":"0","completion":"0"},"supported_parameters":["reasoning","tools"]},
              {"id":"openrouter/free","name":"Free Models Router","architecture":{"input_modalities":["text","image"],"output_modalities":["text"]},"pricing":{"prompt":"0","completion":"0"}}
            ]}
        """.trimIndent()
        val parsed = ExternalAiChatClient.parseModelsListJson(openRouterModels, defaultVision = true)
        assertFalse("Audio-only output model should be excluded", parsed.any { it.id == "google/lyria-4" })
        val particle = parsed.first { it.id == "particle-ai/particle-1:free" }
        val lightning = parsed.first { it.id == "nvidia/nemotron-3.5-lightning:free" }
        assertTrue(particle.supportsVision)
        assertFalse("input_modalities=[text] must override defaultVision=true", lightning.supportsVision)
        assertTrue("Free/router models should appear before paid generic models", parsed.indexOfFirst { it.id == "openrouter/free" } < parsed.indexOfFirst { it.id == "acme/paid-chat" })

        // 3. OpenRouter uses message.reasoning instead of reasoning_content
        val reasoningOnlyJson = """
            {"choices":[{"finish_reason":"length","message":{"role":"assistant","content":null,"reasoning":"Thinking about how to draw a Viking..."}}]}
        """.trimIndent()
        val (text, hitLimit) = ExternalAiChatClient.parseOpenAiCompletionJson(reasoningOnlyJson)
        assertEquals("", text)
        assertTrue("Blank content with OpenRouter message.reasoning should trigger hitLimit retry", hitLimit)

        val reasoningWithJson = """
            {"choices":[{"finish_reason":"length","message":{"role":"assistant","content":null,"reasoning":"Draft: {\"ok\":true}"}}]}
        """.trimIndent()
        val (extracted, _) = ExternalAiChatClient.parseOpenAiCompletionJson(reasoningWithJson)
        assertEquals("""{"ok":true}""", extracted)
    }
}
