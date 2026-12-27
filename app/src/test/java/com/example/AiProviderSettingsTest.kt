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
}
