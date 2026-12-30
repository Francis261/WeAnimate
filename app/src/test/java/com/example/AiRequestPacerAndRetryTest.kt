package com.example

import com.example.ai.AiAnimeBackdropEngine
import com.example.ai.AiExhaustedRetriesException
import com.example.ai.AiJsonRepair
import com.example.ai.AiRequestPacer
import com.example.ai.AiRetryEvent
import com.example.ai.AiRetryPolicy
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.ProjectData
import com.example.data.model.FrameData
import com.example.data.model.LayerBlendMode
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.StrokeElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiRequestPacerAndRetryTest {

    private fun sampleProject(): ProjectData {
        val stroke = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.5f, 0.5f)),
            colorArgb = 0xFFFF1F71L,
            strokeWidthNorm = 0.01f,
        )
        return ProjectData(
            title = "Test Anime",
            frameCount = 6,
            fps = 12,
            layers = listOf(
                LayerData(
                    name = "Hero",
                    frames = List(6) { idx ->
                        if (idx == 0) FrameData(elements = listOf(stroke)) else FrameData()
                    },
                )
            ),
        )
    }

    @Test
    fun jsonRepair_fixesMissingFinalBraceFromScreenshotPayload() {
        val brokenFromScreenshot = """
            {"thought":"Verified existing assets and layers; need to establish Act 1 opening sequence with cinematic Viking setting","intent":"ACT","done":false,"reply":"Let's build the opening shot of Act 1 - a cinematic aerial view of the Viking kingdom","tools":
            [{"tool":"DRAW_ARTWORK","layerName":"Act1_Ocean","elements":
            [{"shape":"LINE","colorHex":"#38BDF8","brushStyle":"PEN","filled":false,"strokeWidth":0.014,"opacity":1.0,"points":[{"x":0.2,"y":0.3},{"x":0.8,"y":0.7}]}]}]
        """.trimIndent()

        val parsed = FirebaseAiArtistProvider.parseStepJson(
            rawJson = brokenFromScreenshot,
            modelLabel = "NVIDIA · Nemotron 3 nano 30b",
        )

        assertEquals("ACT", parsed.intent)
        assertFalse(parsed.taskFinished)
        assertEquals(1, parsed.toolCalls.size)
        assertEquals(ArtistNativeToolKind.DRAW_ELEMENTS, parsed.toolCalls.first().tool)
        assertEquals("Act1_Ocean", parsed.toolCalls.first().layerName)
        assertFalse(AiJsonRepair.looksLikeJsonPayload(parsed.reply))
        assertTrue(parsed.reply.contains("Viking kingdom"))
    }

    @Test
    fun jsonRepair_stripsThinkBlockMarkdownFenceAndTrailingCommas() {
        val messy = """
            <think>Checking layer stack first.</think>
            ```json
            {"thought":"Ready","intent":"ACT","done":true,"reply":"Painted ocean backdrop.","tools":[{"tool":"ANIME_BACKDROP","preset":"VIKING_FJORD",},],}
            ```
        """.trimIndent()

        val parsed = FirebaseAiArtistProvider.parseStepJson(
            rawJson = messy,
            modelLabel = "TestModel",
        )

        assertEquals(1, parsed.toolCalls.size)
        assertEquals(ArtistNativeToolKind.PAINT_ANIME_BACKDROP, parsed.toolCalls.first().tool)
        assertEquals("Painted ocean backdrop.", parsed.reply)
    }

    @Test(expected = IllegalStateException::class)
    fun parseStepJson_throwsOnUnrecoverableJsonInsteadOfDumpingRawText() {
        FirebaseAiArtistProvider.parseStepJson(
            rawJson = """{"thought":"corrupt","tools":[INVALID_TOKEN""",
            modelLabel = "TestModel",
        )
    }

    @Test
    fun retryPolicy_classifiesTransientVsPermanentErrors() {
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Rate limit or quota reached (HTTP 429).")))
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Provider temporarily unavailable (HTTP 503).")))
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Request timed out")))
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Content safety screening is temporarily unavailable")))
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Received an empty response")))
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Malformed JSON response from model.")))
        assertTrue(AiRetryPolicy.isRetryableAiError(IllegalStateException("Stopped due to MAX_TOKENS")))

        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("Authentication failed (HTTP 401).")))
        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("Authentication failed (HTTP 403).")))
        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("No API key saved for NVIDIA.")))
        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("Function 'abc': Not found for account 'xyz'")))
        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("Model retired (HTTP 410)")))
        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("Base URL must start with https://")))
        assertFalse(AiRetryPolicy.isRetryableAiError(IllegalStateException("App Check rejected this request.")))
        assertFalse(AiRetryPolicy.isRetryableAiError(CancellationException("cancelled")))
    }

    @Test
    fun retryPolicy_usesFixedFiveSecondDelayWithoutIncrementalBackoff() {
        val delays = (1..10).map { AiRetryPolicy.computeRetryDelayMs(it, isRateLimit = false) }
        val rateDelays = (1..10).map { AiRetryPolicy.computeRetryDelayMs(it, isRateLimit = true) }

        assertTrue(delays.all { it == 5_000L })
        assertTrue(rateDelays.all { it == 5_000L })
        assertTrue(delays.all { it <= 5_000L })
    }

    @Test
    fun retryPolicy_honorsExplicitProviderRetryAfter() {
        assertEquals(12_000L, AiRetryPolicy.retryAfterMs(IllegalStateException("HTTP 429 Retry-After: 12")))
        assertEquals(5_000L, AiRetryPolicy.computeRetryDelayMs(9, isRateLimit = true))
        assertEquals(null, AiRetryPolicy.retryAfterMs(IllegalStateException("HTTP 503 unavailable")))
    }

    @Test
    fun executeWithPacingAndRetry_enforcesGapAndRecoversOnAttemptFour() = runBlocking {
        var fakeNow = 1_000L
        val pacedWaits = mutableListOf<Long>()
        val retryEvents = mutableListOf<AiRetryEvent>()
        val pacer = AiRequestPacer(
            minGapMs = 1_600L,
            clockMs = { fakeNow },
            sleeper = { ms ->
                pacedWaits.add(ms)
                fakeNow += ms
            },
        )

        var calls = 0
        val result = AiRetryPolicy.executeWithPacingAndRetry(
            pacer = pacer,
            maxRetries = 10,
            sleeper = { ms -> fakeNow += ms },
            onRetry = { retryEvents.add(it) },
        ) {
            calls++
            if (calls < 4) {
                throw IllegalStateException("Provider temporarily unavailable (HTTP 503).")
            }
            "OK"
        }

        assertEquals("OK", result)
        assertEquals(4, calls)
        assertEquals(3, retryEvents.size)
        assertEquals(1, retryEvents[0].attempt)
        assertEquals(3, retryEvents[2].attempt)

        // Second consecutive turn immediately after should wait full 1.6s pacing gap
        AiRetryPolicy.executeWithPacingAndRetry(
            pacer = pacer,
            maxRetries = 10,
            sleeper = { ms -> fakeNow += ms },
        ) { "OK2" }
        assertTrue(pacedWaits.any { it == 1_600L })
    }

    @Test
    fun executeWithPacingAndRetry_serializesConcurrentTurnsSharingPacer() = runBlocking {
        val pacer = AiRequestPacer(minGapMs = 0L, sleeper = {})
        val firstEntered = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        var secondEntered = false

        val first = launch {
            AiRetryPolicy.executeWithPacingAndRetry(pacer = pacer, maxRetries = 0, sleeper = {}) {
                firstEntered.complete(Unit)
                releaseFirst.await()
                "first"
            }
        }
        firstEntered.await()
        val second = launch {
            AiRetryPolicy.executeWithPacingAndRetry(pacer = pacer, maxRetries = 0, sleeper = {}) {
                secondEntered = true
                "second"
            }
        }

        delay(25)
        assertFalse("Second request must wait while the first turn owns the pacer", secondEntered)
        releaseFirst.complete(Unit)
        first.join()
        second.join()
        assertTrue(secondEntered)
    }

    @Test
    fun executeWithPacingAndRetry_stopsImmediatelyOnPermanentAuthError() = runBlocking {
        val pacer = AiRequestPacer(minGapMs = 0L, sleeper = {})
        var calls = 0
        var caught: Throwable? = null
        try {
            AiRetryPolicy.executeWithPacingAndRetry(
                pacer = pacer,
                maxRetries = 10,
                sleeper = {},
            ) {
                calls++
                throw IllegalStateException("Authentication failed (HTTP 401).")
            }
        } catch (e: Throwable) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals(1, calls)
    }

    @Test
    fun executeWithPacingAndRetry_exhaustsExactlyTenRetriesAndReportsReason() = runBlocking {
        val pacer = AiRequestPacer(minGapMs = 0L, sleeper = {})
        var calls = 0
        var caught: AiExhaustedRetriesException? = null
        try {
            AiRetryPolicy.executeWithPacingAndRetry(
                pacer = pacer,
                maxRetries = 10,
                sleeper = {},
            ) {
                calls++
                throw IllegalStateException("Rate limit or quota reached (HTTP 429).")
            }
        } catch (e: AiExhaustedRetriesException) {
            caught = e
        }
        val exhausted = requireNotNull(caught)
        assertEquals(11, calls)
        assertEquals(10, exhausted.maxRetries)
        assertEquals(11, exhausted.attemptsMade)
        assertTrue(exhausted.message.orEmpty().contains("10 retries"))
        assertTrue(exhausted.message.orEmpty().contains("429"))
    }

    @Test
    fun animeBackdropEngine_generatesLayeredBroadcastVectors() {
        val (resolved, elements) = AiAnimeBackdropEngine.generateBackdrop("viking fjord ocean")
        assertEquals("OCEAN_FJORD", resolved)
        assertTrue("Expected rich multi-plane backdrop, got ${elements.size}", elements.size >= 25)
        for (preset in AiAnimeBackdropEngine.SUPPORTED_PRESETS) {
            val (name, list) = AiAnimeBackdropEngine.generateBackdrop(preset)
            assertEquals(preset, name)
            assertTrue("Preset $preset should emit rich layers, got ${list.size}", list.size >= 15)
        }
    }

    @Test
    fun toolExecutor_supportsBackdropHeldLayersBlendCameraAndNamedColors() {
        assertEquals(0xFFFFE047L, AiArtistNativeToolExecutor.parseNamedOrHexColor("yellow"))

        val project = sampleProject()
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = ArtistTaskState(originalRequest = "Backdrop", mainObjective = "Backdrop"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.PAINT_ANIME_BACKDROP,
                    preset = "OCEAN_FJORD",
                    layerName = "Viking Sky BG",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Rim Glow",
                    applyToAllFrames = true,
                    insertAtBottom = false,
                    blendMode = "MULTIPLY",
                    opacity = 0.65f,
                    elements = listOf(
                        ArtistElementSpec(
                            shape = "OVAL",
                            colorHex = "#282048",
                            filled = true,
                            points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.8f, 0.8f)),
                        )
                    ),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_CAMERA_KEYFRAME,
                    frameIndex = 0,
                    cameraZoom = 1.0f,
                    cameraCenterX = 0.5f,
                    cameraCenterY = 0.5f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_CAMERA_KEYFRAME,
                    frameIndex = 5,
                    cameraZoom = 1.35f,
                    cameraCenterX = 0.52f,
                    cameraCenterY = 0.44f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.COPY_FRAME_ELEMENTS,
                    layerName = "Hero",
                    frameIndex = 0,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_LAYER_PROPS,
                    layerName = "Rim Glow",
                    clipToBelow = true,
                    layerIndex = 0,
                    opacity = 0.5f,
                    blendMode = "SCREEN",
                ),
            ),
        )

        val updated = outcome.updatedProject
        assertEquals(3, updated.layers.size)
        // Rim Glow was moved to bottom via SET_LAYER_PROPS
        assertEquals("Rim Glow", updated.layers.first().name)
        assertTrue(updated.layers.first().clipToLayerBelow)
        assertEquals(LayerBlendMode.SCREEN, updated.layers.first().blendMode)

        // Backdrop spans all 6 frames
        val bg = updated.layers.first { it.name == "Viking Sky BG" }
        assertTrue(bg.frames.all { it.elements.size >= 25 })

        // Hero copied from F1 across all 6 frames
        val hero = updated.layers.first { it.name == "Hero" }
        assertTrue(hero.frames.all { it.elements.size == 1 })

        // Camera keyframes created cleanly
        assertEquals(2, updated.cameraKeyframes.size)
        assertEquals(1.35f, updated.cameraKeyframes.last().zoom, 0.01f)
    }

    @Test
    fun parseStepJson_parsesNewFieldsAndAliases() {
        val json = """
            {
              "thought":"Checking existing layers before creating camera move and backdrop",
              "intent":"ACT",
              "done":false,
              "reply":"Adding anime backdrop and dramatic push-in.",
              "tools":[
                {"tool":"ANIME_BACKDROP","preset":"SUNSET_SKY","layerName":"Sunset BG"},
                {"tool":"ADD_CAMERA","startFrame":4,"zoom":1.4,"centerX":0.48,"centerY":0.45},
                {"tool":"HOLD_FRAME","layerName":"Hero","startFrame":0},
                {"tool":"SET_LAYER","layerName":"Shadow","blendMode":"MULTIPLY","clipToBelow":true,"zOrder":"BOTTOM","opacity":0.55},
                {"tool":"DRAW_ARTWORK","layerName":"Clouds","applyToAllFrames":true,"insertAtBottom":true,"blendMode":"SCREEN","elements":[{"shape":"OVAL","colorHex":"#FFFFFF","filled":true,"points":[{"x":0.1,"y":0.1},{"x":0.4,"y":0.2}]}]}
              ]
            }
        """.trimIndent()

        val result = FirebaseAiArtistProvider.parseStepJson(json, modelLabel = "TestModel")
        assertEquals(5, result.toolCalls.size)
        assertEquals(ArtistNativeToolKind.PAINT_ANIME_BACKDROP, result.toolCalls[0].tool)
        assertEquals(ArtistNativeToolKind.SET_CAMERA_KEYFRAME, result.toolCalls[1].tool)
        assertEquals(1.4f, result.toolCalls[1].cameraZoom, 0.01f)
        assertEquals(0.48f, result.toolCalls[1].cameraCenterX, 0.01f)
        assertEquals(0.45f, result.toolCalls[1].cameraCenterY, 0.01f)
        assertEquals(ArtistNativeToolKind.COPY_FRAME_ELEMENTS, result.toolCalls[2].tool)
        assertEquals(ArtistNativeToolKind.SET_LAYER_PROPS, result.toolCalls[3].tool)
        assertEquals("MULTIPLY", result.toolCalls[3].blendMode)
        assertEquals(true, result.toolCalls[3].clipToBelow)
        assertEquals(0, result.toolCalls[3].layerIndex)
        assertTrue(result.toolCalls[4].applyToAllFrames)
        assertTrue(result.toolCalls[4].insertAtBottom)
        assertEquals("SCREEN", result.toolCalls[4].blendMode)
    }
}
