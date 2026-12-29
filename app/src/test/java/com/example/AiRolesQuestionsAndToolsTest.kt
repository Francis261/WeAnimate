package com.example

import com.example.ai.AiDefaultProviders
import com.example.ai.AiImageGenMode
import com.example.ai.AiModelRole
import com.example.ai.AiModelRoleRef
import com.example.ai.AiProviderRegistryState
import com.example.ai.AiProviderStore
import com.example.ai.AiSecretCipher
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.ArtistFxSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.EnhancePreset
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ReflectionMode
import com.example.data.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiRolesQuestionsAndToolsTest {

    private val testCipher = object : AiSecretCipher {
        override fun encrypt(plainText: String): String =
            "ENC:" + Base64.getEncoder().encodeToString(plainText.toByteArray(Charsets.UTF_8))

        override fun decrypt(cipherText: String): String =
            String(Base64.getDecoder().decode(cipherText.removePrefix("ENC:")), Charsets.UTF_8)
    }

    private fun sampleProject(): ProjectData {
        val heroStroke = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.6f, 0.7f)),
            colorArgb = 0xFFFF1F71L,
            strokeWidthNorm = 0.012f,
        )
        return ProjectData(
            title = "Role Test Studio",
            frameCount = 6,
            fps = 12,
            layers = listOf(
                LayerData(
                    name = "BG",
                    frames = List(6) { FrameData() },
                ),
                LayerData(
                    name = "Hero",
                    frames = List(6) { idx ->
                        if (idx == 0) FrameData(elements = listOf(heroStroke)) else FrameData()
                    },
                ),
            ),
        )
    }

    @Test
    fun roleResolution_explicitAssignmentAutoVisionAndImageGenFallback() {
        val nvidia = AiDefaultProviders.byId(AiDefaultProviders.NVIDIA_ID)!!
        val textOnlyNvidiaModel = nvidia.models.firstOrNull { !it.supportsVision } ?: nvidia.models.first()
        val openai = AiDefaultProviders.byId(AiDefaultProviders.OPENAI_ID)!!
        val gemini = AiDefaultProviders.byId(AiDefaultProviders.GEMINI_ID)!!

        // Active model is text-only NVIDIA; Gemini is keyless & supports vision -> VISION auto-picks Gemini!
        val autoState = AiProviderRegistryState(
            providers = AiDefaultProviders.all,
            activeProviderId = nvidia.id,
            activeModelId = textOnlyNvidiaModel.id,
            configuredKeyIds = setOf(nvidia.id, openai.id),
            imageGenMode = AiImageGenMode.DISABLED,
        )
        assertFalse(autoState.hasReadyImageGenerator())
        assertTrue(autoState.canInspectCanvasVisually())

        val visionResolved = autoState.resolveForRole(AiModelRole.VISION)
        assertEquals(gemini.id, visionResolved.provider.id)
        assertTrue(visionResolved.isFallback)
        assertTrue(visionResolved.model.supportsVision)

        // Explicit REASONING assignment routes to OpenAI
        val explicitState = autoState.copy(
            roleAssignments = mapOf(
                AiModelRole.REASONING to AiModelRoleRef(openai.id, "gpt-4.1"),
                AiModelRole.VISION to AiModelRoleRef(openai.id, "gpt-4o"),
            ),
            imageGenMode = AiImageGenMode.AUTO,
        )
        assertTrue(explicitState.hasReadyImageGenerator())
        val reasoningResolved = explicitState.resolveForRole(AiModelRole.REASONING)
        assertEquals(openai.id, reasoningResolved.provider.id)
        assertEquals("gpt-4.1", reasoningResolved.model.id)
        assertFalse(reasoningResolved.isFallback)

        val explicitVision = explicitState.resolveForRole(AiModelRole.VISION)
        assertEquals(openai.id, explicitVision.provider.id)
        assertEquals("gpt-4o", explicitVision.model.id)
        assertFalse(explicitVision.isFallback)
    }

    @Test
    fun providerStore_persistsRoleAssignmentsAndImageGenMode() {
        val tempDir = Files.createTempDirectory("ai_roles_store_test").toFile()
        try {
            val store = AiProviderStore(storageDir = tempDir, cipher = testCipher)
            store.saveApiKey(AiDefaultProviders.OPENAI_ID, "sk-test-placeholder")
            store.saveRoleAssignment(
                AiModelRole.DRAWING,
                AiModelRoleRef(AiDefaultProviders.OPENAI_ID, "gpt-4o"),
            )
            store.saveImageGenMode(AiImageGenMode.DISABLED)

            val reloaded = AiProviderStore(storageDir = tempDir, cipher = testCipher).loadRegistry()
            assertEquals(AiImageGenMode.DISABLED, reloaded.imageGenMode)
            assertFalse(reloaded.hasReadyImageGenerator())
            assertEquals(
                AiModelRoleRef(AiDefaultProviders.OPENAI_ID, "gpt-4o"),
                reloaded.roleAssignments[AiModelRole.DRAWING],
            )

            // Clearing role returns to auto
            store.saveRoleAssignment(AiModelRole.DRAWING, null)
            val afterClear = AiProviderStore(storageDir = tempDir, cipher = testCipher).loadRegistry()
            assertNull(afterClear.roleAssignments[AiModelRole.DRAWING])
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun parseAgentResponseJson_parsesAskUserQuestionCardAndPausesLoop() {
        val json = """
            {
              "thought":"Before drawing the opening sequence, I should confirm the exact visual style.",
              "intent":"ACT",
              "done":false,
              "reply":"Quick style check before I start animating!",
              "askUser":{
                "title":"Choose Visual Style",
                "question":"Which look should I animate this story in?",
                "options":["Anime Cel-Shaded","Cartoon 2D","Painterly Film"],
                "allowCustom":true
              },
              "tools":[]
            }
        """.trimIndent()

        val result = FirebaseAiArtistProvider.parseStepJson(json, modelLabel = "TestModel")
        val qCard = requireNotNull(result.questionCard)
        assertEquals("Choose Visual Style", qCard.title)
        assertEquals("Which look should I animate this story in?", qCard.question)
        assertEquals(listOf("Anime Cel-Shaded", "Cartoon 2D", "Painterly Film"), qCard.options)
        assertTrue(qCard.allowCustom)
        assertTrue(result.taskFinished)
        assertEquals("CHAT", result.intent)
    }

    @Test
    fun parseAgentResponseJson_parsesLayerEffectFieldsAndHumanParityAliases() {
        val json = """
            {
              "thought":"Applying cinematic color grade and extending timeline.",
              "intent":"ACT",
              "done":false,
              "reply":"Upgrading look and timeline duration.",
              "tools":[
                {"tool":"REMOVE_LAYER","layerName":"BG"},
                {"tool":"SET_LAYER_NAME","layerName":"Hero","name":"MainHero"},
                {"tool":"COPY_FRAME","layerName":"MainHero","startFrame":0,"endFrame":1},
                {
                  "tool":"COLOR_GRADE",
                  "layerName":"MainHero",
                  "preset":"VIVID",
                  "intensity":0.8,
                  "brightness":12,
                  "contrast":1.25,
                  "saturation":1.3,
                  "glowRadius":9.5,
                  "dispersionAmount":0.35,
                  "reflectionMode":"BOTTOM",
                  "vignette":0.4,
                  "chromaticShift":0.2,
                  "colorHex":"#38BDF8"
                },
                {"tool":"SET_DURATION","frameCount":24,"fps":12}
              ]
            }
        """.trimIndent()

        val result = FirebaseAiArtistProvider.parseStepJson(json, modelLabel = "TestModel")
        assertEquals(5, result.toolCalls.size)
        assertEquals(ArtistNativeToolKind.DELETE_LAYER, result.toolCalls[0].tool)
        assertEquals(ArtistNativeToolKind.RENAME_LAYER, result.toolCalls[1].tool)
        assertEquals("MainHero", result.toolCalls[1].assetName)
        assertEquals(ArtistNativeToolKind.DUPLICATE_FRAME, result.toolCalls[2].tool)
        assertEquals(ArtistNativeToolKind.SET_LAYER_FX, result.toolCalls[3].tool)
        assertEquals("VIVID", result.toolCalls[3].preset)
        val parsedFx = requireNotNull(result.toolCalls[3].fx)
        assertEquals(12f, parsedFx.brightness, 0.01f)
        assertEquals(1.25f, parsedFx.contrast, 0.01f)
        assertEquals(9.5f, parsedFx.glowRadius, 0.01f)
        assertEquals("BOTTOM", parsedFx.reflectionMode)
        assertEquals(ArtistNativeToolKind.RESIZE_TIMELINE, result.toolCalls[4].tool)
        assertEquals(24, result.toolCalls[4].frameCount)
    }

    @Test
    fun toolExecutor_executesAllFiveHumanParityTools() {
        val project = sampleProject()
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = ArtistTaskState(originalRequest = "Parity", mainObjective = "Parity"),
            frameIndex = 0,
            initialActiveLayerIndex = 1,
            calls = listOf(
                ArtistNativeToolCall(tool = ArtistNativeToolKind.DELETE_LAYER, layerName = "BG", confirmed = true),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.RENAME_LAYER, layerName = "Hero", assetName = "MainHero"),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.DUPLICATE_FRAME, layerName = "MainHero", frameIndex = 0, endFrameIndex = 1),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_LAYER_FX,
                    layerName = "MainHero",
                    preset = "VIVID",
                    intensity = 0.75f,
                    colorHex = "#38BDF8",
                    fx = ArtistFxSpec(
                        enhancePreset = "VIVID",
                        enhanceStrength = 0.75f,
                        brightness = 15f,
                        contrast = 1.2f,
                        glowRadius = 8f,
                        glowColorHex = "#38BDF8",
                        dispersionAmount = 0.3f,
                        reflectionMode = "BOTTOM",
                        vignette = 0.35f,
                        chromaticShift = 0.15f,
                    ),
                ),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.RESIZE_TIMELINE, frameCount = 24, fps = 16),
            ),
            userConfirmedDestructive = true,
        )

        assertTrue("Expected no errors, got: ${outcome.errors}", outcome.errors.isEmpty())
        val updated = outcome.updatedProject
        assertEquals(1, updated.layers.size)
        val hero = updated.layers.first()
        assertEquals("MainHero", hero.name)
        assertEquals(24, updated.frameCount)
        assertEquals(16, updated.fps)
        assertEquals(24, hero.frames.size)
        assertEquals(1, hero.frames[1].elements.size) // duplicated from frame 0

        val fx = hero.effects
        assertEquals(EnhancePreset.VIVID, fx.enhancePreset)
        assertEquals(0.75f, fx.enhanceStrength, 0.01f)
        assertEquals(15f, fx.brightness, 0.01f)
        assertEquals(1.2f, fx.contrast, 0.01f)
        assertEquals(8f, fx.glowRadius, 0.01f)
        assertEquals(0.3f, fx.dispersionAmount, 0.01f)
        assertEquals(ReflectionMode.BOTTOM, fx.reflectionMode)
        assertEquals(0.35f, fx.vignette, 0.01f)
        assertEquals(0.15f, fx.chromaticShift, 0.01f)
    }
}
