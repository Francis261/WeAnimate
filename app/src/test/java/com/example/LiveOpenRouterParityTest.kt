package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.AiProviderConfig
import com.example.ai.AiProviderProtocol
import com.example.ai.ExternalAiChatClient
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ExternalToolCallingArtistProvider
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.engine.AnimationQcEngine
import com.example.engine.RigWeightBrushEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Opt-in live end-to-end provider test for OpenRouter.
 * Reads credentials strictly from the `OPENROUTER_TEST_API_KEY` environment variable
 * (never hardcoded or logged). Automatically skipped when unset.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveOpenRouterParityTest {

    @Test
    fun endToEndOpenRouterPlanStepVisionExecuteQcAndSerialize() = runBlocking {
        val apiKey = System.getenv("OPENROUTER_TEST_API_KEY")?.trim().orEmpty()
        assumeTrue("OPENROUTER_TEST_API_KEY not set — skipping live network test", apiKey.isNotBlank())

        val openRouter = AiProviderConfig(
            id = "custom_openrouter_test",
            name = "OpenRouter",
            protocol = AiProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            isBuiltIn = false,
            requiresApiKey = true,
            supportsVision = true,
        )
        val textModelId = "nvidia/nemotron-3.5-lightning:free"
        val visionModelId = "particle-ai/particle-1:free"

        // 1. Live connection test & model discovery
        val conn = ExternalAiChatClient.testConnection(openRouter, apiKey, textModelId)
        println("[OPENROUTER E2E] testConnection ok=${conn.ok} latency=${conn.latencyMs}ms msg=${conn.message}")
        assertTrue("testConnection failed: ${conn.message}", conn.ok)

        val modelsRes = ExternalAiChatClient.fetchModels(openRouter, apiKey)
        assertTrue("fetchModels failed: ${modelsRes.exceptionOrNull()?.message}", modelsRes.isSuccess)
        val liveModels = modelsRes.getOrThrow()
        println("[OPENROUTER E2E] fetchModels count=${liveModels.size} top5=${liveModels.take(5).map { "${it.id}(v=${it.supportsVision})" }}")
        assertTrue("Expected openrouter/free to rank inside top 80", liveModels.any { it.id == "openrouter/free" })
        assertFalse("Expected Lyria music models to be filtered out", liveModels.any { "lyria" in it.id.lowercase() })
        assertTrue("Expected text model in list", liveModels.any { it.id == textModelId })
        val lightningEntry = liveModels.first { it.id == textModelId }
        assertFalse("nemotron-3.5-lightning:free should be detected as text-only from input_modalities", lightningEntry.supportsVision)
        val particleEntry = liveModels.firstOrNull { it.id == visionModelId }
        if (particleEntry != null) {
            assertTrue("particle-1:free should be detected as vision-capable from input_modalities", particleEntry.supportsVision)
        }

        // 2. Real ExternalToolCallingArtistProvider -> planArtwork (with reasoning disabled)
        val textProvider = ExternalToolCallingArtistProvider(
            config = openRouter.copy(supportsVision = false),
            modelId = textModelId,
            apiKey = apiKey,
        )
        val snapshot = """
            PROJECT: "Viking Walk OpenRouter Test" (fps=12, frameCount=24, activeFrame=0)
            LAYERS: ["Hero" (0 strokes)]
            SKELETONS: ["Viking Rig" (17 bones, 4 IK targets)]
            NOTES: none
        """.trimIndent()
        val plan = textProvider.planArtwork(
            userRequest = "Create a bold red Viking cape stroke on Hero and set up a 24-frame walk cycle at 12 FPS",
            studioSnapshot = snapshot,
            canvasBitmap = null,
        )
        println("[OPENROUTER E2E] plan stages=${plan.stages.size} objective='${plan.mainObjective}'")
        assertTrue("Expected at least 1 planned stage", plan.stages.isNotEmpty())

        // 3. Real executeArtistStep -> native tool call JSON -> AiArtistNativeToolExecutor
        val task = ArtistTaskState(
            originalRequest = "Draw a Viking cape stroke and create a 24-frame walk cycle",
            mainObjective = plan.mainObjective,
            stages = plan.stages,
        )
        val step = textProvider.executeArtistStep(
            workingMemorySummary = AiArtistWorkingMemory.buildCompactSummary(task),
            studioSnapshot = snapshot,
            canvasBitmap = null,
            stageInstruction = "Use DRAW_ELEMENTS to draw a single cape stroke on layer \"Hero\" (shape PATH, colorHex #D62828, 3 points between 0.25..0.75) and CREATE_ANIMATION_CLIP with clipActionType WALK, frameCount 24, fps 12.",
        )
        println("[OPENROUTER E2E] step tools=${step.toolCalls.map { it.tool.name }} obs='${step.observation.take(80)}'")
        assertFalse("Expected at least 1 native tool call from live OpenRouter response", step.toolCalls.isEmpty())

        val initialProject = ProjectData(
            title = "Viking Walk OpenRouter Test",
            fps = 12,
            frameCount = 24,
            layers = listOf(LayerData(name = "Hero", frames = List(24) { FrameData() })),
            skeletons = listOf(RigWeightBrushEngine.createHumanoidRig("Viking Rig")),
        )
        val exec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = initialProject,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = step.toolCalls,
        )
        println("[OPENROUTER E2E] exec applied=${exec.appliedOps} errors=${exec.errors} added=${exec.elementsAddedCount}")
        assertTrue("Unexpected executor errors: ${exec.errors}", exec.errors.isEmpty())
        assertTrue("Expected at least one applied op", exec.appliedOps.isNotEmpty())

        // 4. Real Vision payload check on free vision model
        val redBitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(220, 30, 30))
        }
        val visionReply = ExternalAiChatClient.executeArtistJsonPrompt(
            provider = openRouter,
            modelId = visionModelId,
            apiKey = apiKey,
            systemPrompt = """Return ONLY a valid JSON object: {"color":"..."}""",
            userPrompt = "What single dominant color fills this image? Reply in JSON.",
            canvasBitmap = redBitmap,
            maxTokens = 128,
        )
        println("[OPENROUTER E2E] visionReply=$visionReply")
        assertTrue("Expected vision model to identify red, got: $visionReply", visionReply.lowercase().contains("red"))

        // 5. Real QC check & JSON round-trip persistence
        val qc = AnimationQcEngine.evaluateProject(exec.updatedProject, 0)
        println("[OPENROUTER E2E] QC score=${qc.score} passed=${qc.passedGate} findings=${qc.findings.size} details=${qc.findings.map { "${it.severity}/${it.category}:${it.message}" }}")
        assertNotNull(qc)

        val reopened = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(exec.updatedProject))
        assertTrue(reopened.skeletons.isNotEmpty())
        println("[OPENROUTER E2E] JSON round-trip OK layers=${reopened.layers.size} clips=${reopened.animationClips.size} poseKeys=${reopened.skeletons.first().poseKeyframes.size}")
    }
}
