package com.example

import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistSystemPrompts
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.DrawingOpValidator
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.artist.spatial.SpatialContextFormatter
import com.example.ai.artist.spatial.SpatialGridEngine
import com.example.ai.artist.spatial.SpatialGridResolution
import com.example.ai.artist.spatial.SpatialObjectPlan
import com.example.ai.artist.spatial.SpatialPlanner
import com.example.ai.artist.spatial.SpatialRect
import com.example.ai.artist.spatial.SpatialVerifier
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.engine.CanvasRenderer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Env-gated live spatial placement benchmark against NVIDIA NIM or OpenRouter free models.
 *
 * ZERO API keys are stored in this repository. Provide one at runtime via:
 *   NVIDIA_API_KEY=... ./gradlew :app:testDebugUnitTest --tests "com.example.LiveSpatialGridBenchmarkTest"
 * or
 *   OPENROUTER_API_KEY=... ./gradlew :app:testDebugUnitTest --tests "com.example.LiveSpatialGridBenchmarkTest"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveSpatialGridBenchmarkTest {

    private data class ProviderConfig(
        val name: String,
        val baseUrl: String,
        val apiKey: String,
        val model: String,
    )

    private fun resolveProvider(): ProviderConfig? {
        val nvKey = System.getenv("NVIDIA_API_KEY")?.trim().orEmpty()
        if (nvKey.isNotEmpty()) {
            val model = System.getenv("NVIDIA_TEST_MODEL")?.trim().takeUnless { it.isNullOrEmpty() }
                ?: "nvidia/nemotron-3.5-lightning-30b-a3b"
            return ProviderConfig("NVIDIA", "https://integrate.api.nvidia.com/v1", nvKey, model)
        }
        val orKey = System.getenv("OPENROUTER_API_KEY")?.trim().orEmpty()
        if (orKey.isNotEmpty()) {
            val model = System.getenv("OPENROUTER_TEST_MODEL")?.trim().takeUnless { it.isNullOrEmpty() }
                ?: "openrouter/free"
            return ProviderConfig("OpenRouter", "https://openrouter.ai/api/v1", orKey, model)
        }
        return null
    }

    private fun postChatCompletion(cfg: ProviderConfig, systemPrompt: String, userPrompt: String): String {
        val url = URL("${cfg.baseUrl.trimEnd('/')}/chat/completions")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
            if (cfg.name == "OpenRouter") {
                setRequestProperty("HTTP-Referer", "https://weanimate.local")
                setRequestProperty("X-Title", "WeAnimate Spatial Benchmark")
            }
        }
        val payload = JSONObject()
            .put("model", cfg.model)
            .put("temperature", 0.1)
            .put("max_tokens", 2800)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userPrompt)),
            )
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            throw IllegalStateException("${cfg.name} HTTP $code for model=${cfg.model}: ${body.take(400)}")
        }
        val root = JSONObject(body)
        val choices = root.optJSONArray("choices") ?: JSONArray()
        val first = choices.optJSONObject(0) ?: JSONObject()
        val finishReason = first.optString("finish_reason", "unknown")
        val msg = first.optJSONObject("message") ?: JSONObject()
        val content = if (msg.isNull("content")) "" else msg.optString("content", "").trim()
        val reasoning = if (msg.isNull("reasoning_content")) "" else msg.optString("reasoning_content", "").trim()
        println("[LIVE_SPATIAL_META] provider=${cfg.name} model=${cfg.model} finish=$finishReason content_len=${content.length} reasoning_len=${reasoning.length}")
        return content.ifBlank { reasoning }
    }

    @Test
    fun liveModel_centeredBasketballUsingHybridSpatialGrid() {
        val cfg = resolveProvider()
        assumeTrue("Set NVIDIA_API_KEY or OPENROUTER_API_KEY to run live spatial benchmark", cfg != null)
        cfg!!

        val project = ProjectData(
            title = "Live Spatial Ball",
            aspectRatio = 1f,
            frameCount = 1,
            backgroundColorArgb = 0xFF1A1D2EL,
            layers = listOf(LayerData(name = "Ball", frames = listOf(FrameData()))),
        )
        val spatialSummary = SpatialContextFormatter.buildSpatialContextSummary(project, 0, resolution = SpatialGridResolution.MEDIUM)
        val userPrompt = """
            $spatialSummary

            Task: Draw a single centered orange basketball in the middle of the canvas (covering MEDIUM 10x10 cells [45, 46, 55, 56], center around (0.50, 0.50), radius about 0.14).
            Respond ONLY with raw JSON matching this exact schema (no markdown, no explanation):
            {
              "observation": "short note",
              "tools": [
                {
                  "tool": "DRAW_ELEMENTS",
                  "layerName": "Ball",
                  "grid_resolution": "MEDIUM",
                  "region_cells": [45, 46, 55, 56],
                  "elements": [
                    {
                      "shape": "OVAL",
                      "center": [0.5, 0.5],
                      "radius": 0.14,
                      "filled": true,
                      "fillHex": "#F97316",
                      "colorHex": "#1E293B",
                      "strokeWidth": 0.008,
                      "label": "basketball"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val raw = postChatCompletion(cfg, AiArtistSystemPrompts.STEP_SYSTEM_PROMPT.take(2600), userPrompt)
        println("[LIVE_SPATIAL] provider=${cfg.name} model=${cfg.model} raw_len=${raw.length}")
        val step = FirebaseAiArtistProvider.parseStepJson(raw, "${cfg.name}:${cfg.model}")
        assertTrue("Expected at least 1 tool call from ${cfg.name}/${cfg.model}", step.toolCalls.isNotEmpty())

        step.toolCalls.forEach { call ->
            val v = DrawingOpValidator.validateCall(call, project)
            assertTrue("Validation failed for ${cfg.name}/${cfg.model}: ${v.errors}", v.isValid)
        }

        val task = ArtistTaskState(originalRequest = "centered basketball", mainObjective = "draw basketball", activeFrameIndex = 0)
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = step.toolCalls,
        )
        val bmp = CanvasRenderer.renderProjectFrameToBitmap(outcome.updatedProject, 0, 400, 400)
        val outDir = File("build/spatial-grid-output").apply { mkdirs() }
        FileOutputStream(File(outDir, "live_${cfg.name.lowercase()}_basketball.png")).use {
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }

        val plan = SpatialPlanner.buildAndValidatePlan(
            resolution = SpatialGridResolution.MEDIUM,
            objects = listOf(
                SpatialObjectPlan(
                    id = "basketball",
                    name = "basketball",
                    layerName = "Ball",
                    regionCells = listOf(45, 46, 55, 56),
                    bounds = SpatialRect(0.36f, 0.36f, 0.64f, 0.64f),
                ),
            ),
        )
        val report = SpatialVerifier.verifyFrameWithBitmap(outcome.updatedProject, 0, plan, bmp)
        val drawnCount = outcome.updatedProject.layers.sumOf { it.frames.firstOrNull()?.elements?.size ?: 0 }
        val drawnBounds = outcome.updatedProject.layers.flatMap { it.frames.firstOrNull()?.elements.orEmpty() }
            .mapNotNull { SpatialGridEngine.computeElementBounds(it) }
            .reduceOrNull { a, b -> a.union(b) }
        println(
            "[LIVE_SPATIAL_RESULT] provider=${cfg.name} model=${cfg.model} elements=$drawnCount " +
                "bounds=$drawnBounds score=${report.score} passed=${report.passed} source=${report.source} issues=${report.issues.map { it.message }}",
        )
        assertTrue("Expected drawn basketball elements > 0", drawnCount > 0)
        assertTrue("Expected spatial + bitmap score >= 60 (got ${report.score}, issues=${report.issues})", report.score >= 60)
    }
}
