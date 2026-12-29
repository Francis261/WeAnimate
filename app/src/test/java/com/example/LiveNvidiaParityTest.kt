package com.example

import com.example.ai.AiDefaultProviders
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
 * Opt-in live end-to-end provider test for NVIDIA NIM.
 * Reads credentials strictly from the `NVIDIA_TEST_API_KEY` environment variable
 * (never hardcoded or logged). Automatically skipped when unset.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveNvidiaParityTest {

    @Test
    fun endToEndNvidiaNimPlanStepExecuteQcAndSerialize() = runBlocking {
        val apiKey = System.getenv("NVIDIA_TEST_API_KEY")?.trim().orEmpty()
        assumeTrue("NVIDIA_TEST_API_KEY not set — skipping live network test", apiKey.isNotBlank())

        val nvidia = AiDefaultProviders.byId(AiDefaultProviders.NVIDIA_ID)!!
        val modelId = "nvidia/nemotron-3.5-lightning-30b-a3b"

        // 1. Live connection test & model discovery
        val conn = ExternalAiChatClient.testConnection(nvidia, apiKey, modelId)
        println("[NVIDIA E2E] testConnection ok=${conn.ok} latency=${conn.latencyMs}ms msg=${conn.message}")
        assertTrue("testConnection failed: ${conn.message}", conn.ok)

        val modelsRes = ExternalAiChatClient.fetchModels(nvidia, apiKey)
        assertTrue("fetchModels failed", modelsRes.isSuccess)
        val liveModels = modelsRes.getOrThrow()
        println("[NVIDIA E2E] fetchModels count=${liveModels.size}")
        assertTrue(liveModels.any { it.id == modelId })

        // 2. Real ExternalToolCallingArtistProvider -> planArtwork
        val provider = ExternalToolCallingArtistProvider(
            config = nvidia,
            modelId = modelId,
            apiKey = apiKey,
        )
        val snapshot = """
            PROJECT: "Viking Walk Live Test" (fps=12, frameCount=24, activeFrame=0)
            LAYERS: ["Hero" (0 strokes)]
            SKELETONS: ["Viking Rig" (17 bones, 4 IK targets)]
            NOTES: none
        """.trimIndent()
        val plan = provider.planArtwork(
            userRequest = "Create a bold red Viking cape stroke on Hero and set up a 24-frame walk cycle at 12 FPS",
            studioSnapshot = snapshot,
            canvasBitmap = null,
        )
        println("[NVIDIA E2E] plan stages=${plan.stages.size} objective='${plan.mainObjective}'")
        assertTrue("Expected at least 1 planned stage", plan.stages.isNotEmpty())

        // 3. Real executeArtistStep -> native tool call JSON -> AiArtistNativeToolExecutor
        val task = ArtistTaskState(
            originalRequest = "Draw a Viking sword stroke and create a 24-frame walk cycle",
            mainObjective = plan.mainObjective,
            stages = plan.stages,
        )
        val step = provider.executeArtistStep(
            workingMemorySummary = AiArtistWorkingMemory.buildCompactSummary(task),
            studioSnapshot = snapshot,
            canvasBitmap = null,
            stageInstruction = "Use DRAW_ELEMENTS to draw a single cape/sword stroke on layer \"Hero\" (shape PATH, colorHex #D62828, 3 points between 0.25..0.75) and CREATE_ANIMATION_CLIP with clipActionType WALK, frameCount 24, fps 12.",
        )
        println("[NVIDIA E2E] step tools=${step.toolCalls.map { it.tool.name }} obs='${step.observation.take(80)}'")
        assertFalse("Expected at least 1 native tool call from live NVIDIA response", step.toolCalls.isEmpty())

        val initialProject = ProjectData(
            title = "Viking Walk Live Test",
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
        println("[NVIDIA E2E] exec applied=${exec.appliedOps} errors=${exec.errors} added=${exec.elementsAddedCount}")
        assertTrue("Unexpected executor errors: ${exec.errors}", exec.errors.isEmpty())
        assertTrue("Expected at least one applied op", exec.appliedOps.isNotEmpty())

        // 4. Real QC check & JSON round-trip persistence
        val qc = AnimationQcEngine.evaluateProject(exec.updatedProject, 0)
        println("[NVIDIA E2E] QC score=${qc.score} passed=${qc.passedGate} findings=${qc.findings.size}")
        assertNotNull(qc)

        val reopened = AnimationJsonSerializer.fromJson(AnimationJsonSerializer.toJson(exec.updatedProject))
        assertTrue(reopened.skeletons.isNotEmpty())
        println("[NVIDIA E2E] JSON round-trip OK layers=${reopened.layers.size} clips=${reopened.animationClips.size} poseKeys=${reopened.skeletons.first().poseKeyframes.size}")
    }
}
