package com.example

import com.example.ai.AiDefaultProviders
import com.example.ai.ExternalAiChatClient
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistSystemPrompts
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.formatFriendlyAiError
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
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
class AiNvidiaLiveFixesTest {

    @Test
    fun nvidiaDefaultsMatchLiveVerifiedFastModels() {
        val nvidia = AiDefaultProviders.byId(AiDefaultProviders.NVIDIA_ID)
        assertNotNull(nvidia)
        val ids = nvidia!!.models.map { it.id }
        assertEquals(
            listOf(
                "nvidia/nemotron-3.5-lightning-30b-a3b",
                "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
                "nvidia/nemotron-3.5-super-vl-120b-a12b",
            ),
            ids,
        )
        assertFalse("Timed-out qwen4 model should not be in defaults", ids.contains("qwen/qwen4-35b-a3b"))
        assertFalse("NVIDIA vision flag stays off by default due to live hangs/503", nvidia.supportsVision)
    }

    @Test
    fun visionTimeoutAndAccountErrorsHandleCleanly() {
        assertTrue(ExternalAiChatClient.shouldRetryTextOnly("Read timed out"))
        assertTrue(ExternalAiChatClient.shouldRetryTextOnly("java.net.SocketTimeoutException: read operation timed out"))
        assertFalse(ExternalAiChatClient.shouldRetryTextOnly("Authentication failed (HTTP 401)"))

        val err404 = formatFriendlyAiError(
            IllegalStateException("Model or endpoint not found: Function 'e199b43b-6c62-4a63-9379-f60e1a953236': Not found for account 'acct'")
        )
        assertTrue(err404.contains("Nemotron 3.5 Lightning 30B", ignoreCase = true))
        assertFalse(err404.contains("e199b43b"))

        val err410 = formatFriendlyAiError(
            IllegalStateException("This model endpoint has been retired (HTTP 410): This endpoint has reached its end of life on 2026-12-06T00:00:00Z")
        )
        assertTrue(err410.contains("410"))
        assertTrue(err410.contains("retired", ignoreCase = true))
    }

    @Test
    fun reasoningContentFallbackRecoversEmbeddedJsonWhenContentIsBlank() {
        val rawCompletion = """
            {
              "choices": [{
                "finish_reason": "length",
                "message": {
                  "content": "",
                  "reasoning_content": "Checking canvas first. {\"thought\":\"Setup anime canvas.\",\"intent\":\"ACT\",\"done\":false,\"reply\":\"Setting 12fps cinema frame.\",\"tools\":[{\"tool\":\"SET_DIRECTOR_STYLE\",\"bgHex\":\"#0F172A\",\"fps\":12,\"letterbox\":\"CINEMA_235\",\"overlayMode\":\"VIGNETTE\",\"intensity\":0.5}]}"
                }
              }]
            }
        """.trimIndent()

        val (text, hitLimit) = ExternalAiChatClient.parseOpenAiCompletionJson(rawCompletion)
        assertTrue(hitLimit)
        assertTrue(text.startsWith("{"))
        val turn = FirebaseAiArtistProvider.parseStepJson(text, "NVIDIA · Nemotron 3 Nano Omni 30B")
        assertEquals("ACT", turn.intent)
        assertFalse(turn.taskFinished)
        assertEquals(1, turn.toolCalls.size)
        assertEquals(ArtistNativeToolKind.SET_DIRECTOR_STYLE, turn.toolCalls.first().tool)

        val emptyReasoningCompletion = """
            {
              "choices": [{
                "finish_reason": "length",
                "message": {
                  "content": "",
                  "reasoning_content": "Thinking about anime shots without finishing JSON..."
                }
              }]
            }
        """.trimIndent()
        val (emptyText, emptyHitLimit) = ExternalAiChatClient.parseOpenAiCompletionJson(emptyReasoningCompletion)
        assertEquals("", emptyText)
        assertTrue("Should trigger compact retry when reasoning ate all tokens", emptyHitLimit)
    }

    @Test
    fun nvidiaModelRankingPrioritizesVerifiedFastModelsAheadOfCosmosAndQwen() {
        val raw = """
            {"data":[
              {"id":"nvidia/cosmos-reason2-8b"},
              {"id":"qwen/qwen4-35b-a3b","supports_structured_output":true},
              {"id":"nvidia/nemotron-3-nano-omni-30b-a3b-reasoning"},
              {"id":"nvidia/nemotron-3.5-lightning-30b-a3b"},
              {"id":"nvidia/nemotron-3.5-super-vl-120b-a12b"}
            ]}
        """.trimIndent()
        val ranked = ExternalAiChatClient.parseModelsListJson(raw, defaultVision = false, isNvidia = true).map { it.id }
        assertTrue(ranked.indexOf("nvidia/nemotron-3.5-lightning-30b-a3b") < ranked.indexOf("nvidia/cosmos-reason2-8b"))
        assertTrue(ranked.indexOf("nvidia/nemotron-3-nano-omni-30b-a3b-reasoning") < ranked.indexOf("qwen/qwen4-35b-a3b"))
    }

    @Test
    fun endToEndJapaneseTvAnimePipelineFromLiveNvidiaTurnSchemas() {
        var project = ProjectData(
            title = "Storm Blade Anime",
            frameCount = 8,
            fps = 12,
            layers = listOf(LayerData(name = "Layer 1", frames = List(8) { FrameData() })),
        )

        // Step 1 schema (exact shape returned live by Nemotron 3 Nano Omni 30B)
        val step1Json = """
            {"thought":"Empty project. Establish cinematic Japanese TV anime framing at 12fps.","intent":"ACT","done":false,"reply":"Setting up cinematic 12fps anime direction.","tools":[{"tool":"SET_DIRECTOR_STYLE","bgHex":"#0B132B","fps":12,"overlayMode":"VIGNETTE","letterbox":"CINEMA_235","intensity":0.45},{"tool":"PAINT_ANIME_BACKDROP","preset":"STORM_SEA","layerName":"Storm Fjord BG","colorHex":"#0F2A4B","secondaryHex":"#38BDF8","bgHex":"#FFE6A7"}]}
        """.trimIndent()

        // Step 2: Pressure-tapered chromatic anime lineart + cel shading
        val step2Json = """
            {"thought":"Backdrop spans all 8 frames. Draw anime hero silhouette with variable stylus pressure.","intent":"ACT","done":false,"reply":"Drawing hero katana arc with tapered G-Pen ink.","tools":[{"tool":"DRAW_ARTWORK","layerName":"Hero Ink","elements":[{"shape":"PATH","colorHex":"#1D1B38","brushStyle":"G_PEN","strokeWidth":0.012,"tapered":true,"points":[{"x":0.25,"y":0.75,"pressure":0.25},{"x":0.48,"y":0.42,"pressure":0.95},{"x":0.72,"y":0.22,"pressure":0.2}]},{"shape":"OVAL","colorHex":"#FFE8D6","gradientEndHex":"#F4A261","filled":true,"points":[{"x":0.44,"y":0.28},{"x":0.56,"y":0.44}]}]}]}
        """.trimIndent()

        // Step 3 schema (exact multi-tool shape returned live by Nemotron 3.5 Lightning 30B)
        val step3Json = """
            {"thought":"Finish with cel shading, embers, speed burst, camera push-in, kinetic title, and live playback.","intent":"ACT","done":true,"reply":"Polished Japanese anime shot ready to watch!","tools":[{"tool":"ADD_CEL_SHADE","preset":"DUAL_TONE","colorHex":"#282048","secondaryHex":"#FFF5B8","intensity":0.55},{"tool":"ADD_PARTICLES","preset":"EMBERS","intensity":0.75},{"tool":"ADD_ACTION_BURST","preset":"RADIAL_SPEED","colorHex":"#FFFFFF","secondaryHex":"#FF1F71","startFrame":0,"durationFrames":4},{"tool":"ADD_CAMERA_KEYFRAME","startFrame":0,"zoom":1.0,"centerX":0.5,"centerY":0.5},{"tool":"ADD_CAMERA_KEYFRAME","startFrame":7,"zoom":1.28,"centerX":0.52,"centerY":0.44},{"tool":"ADD_TEXT","text":"STORM BLADE","layerName":"Title","startFrame":0,"durationFrames":8,"pickX":0.5,"pickY":0.2,"textSize":0.11,"colorHex":"#FFFFFF","textFont":"CINZEL","textStyle":"BOLD","textEffect":"FIRE","textAnimation":"FADE_IN"},{"tool":"PLAYBACK_CONTROL","playbackAction":"PLAY"}]}
        """.trimIndent()

        var playRequested = false
        var task = ArtistTaskState(originalRequest = "Storm Blade Anime", mainObjective = "Storm Blade Anime")
        for (raw in listOf(step1Json, step2Json, step3Json)) {
            val turn = FirebaseAiArtistProvider.parseStepJson(raw, "NVIDIA · Nemotron 3.5 Lightning 30B")
            assertFalse("Raw JSON must never leak into chat reply", turn.reply.trim().startsWith("{"))
            assertTrue(turn.toolCalls.isNotEmpty())
            val out = AiArtistNativeToolExecutor.executeBatch(
                initialProject = project,
                initialTask = task,
                frameIndex = 0,
                initialActiveLayerIndex = 0,
                calls = turn.toolCalls,
            )
            project = out.updatedProject
            task = out.updatedTask
            if (out.playbackCommand?.action == "PLAY") {
                playRequested = true
            }
        }

        assertEquals(12, project.fps)
        assertTrue("Expected rich layered anime project (backdrop + hero + FX + title)", project.layers.size >= 5)
        assertTrue("Camera push-in keyframes should be recorded", project.cameraKeyframes.size >= 2)
        val heroLayer = project.layers.first { it.name == "Hero Ink" }
        val stroke = heroLayer.frames.first().elements.first()
        assertTrue("Hero ink stroke should preserve variable stylus pressure", stroke.points.any { it.pressure < 0.5f })
        assertTrue("Live playback should be triggered at completion", playRequested)

        // Also assert screenshot #4 JSON parses cleanly instead of leaking raw JSON
        val screenshot4Json = """{"thought":"Verified existing assets and layers; need to establish Act 1 opening sequence with cinematic Viking setting","intent":"ACT","done":false,"reply":"Let's build the opening shot of Act 1 - a cinematic aerial view of the Viking kingdom","tools":[{"tool":"DRAW_ARTWORK","layerName":"Act1_Ocean","elements":[{"shape":"LINE","colorHex":"#38BDF8","brushStyle":"PEN","filled":false,"strokeWidth":0.014,"opacity":1.0,"points":[{"x":0.2,"y":0.3},{"x":0.8,"y":0.7}]}]}]}"""
        val s4Turn = FirebaseAiArtistProvider.parseStepJson(screenshot4Json, "NVIDIA · Nemotron 3 Nano Omni 30B")
        assertEquals("Let's build the opening shot of Act 1 - a cinematic aerial view of the Viking kingdom", s4Turn.reply)
        assertEquals(1, s4Turn.toolCalls.size)
        assertEquals(ArtistNativeToolKind.DRAW_ELEMENTS, s4Turn.toolCalls.first().tool)

        // Verify system prompt contains anime craft guidance and backdrop tool
        val sysPrompt = AiArtistSystemPrompts.STEP_SYSTEM_PROMPT
        assertTrue(sysPrompt.contains("ARTISTIC QUALITY STANDARDS"))
        assertTrue(sysPrompt.contains("PAINT_ANIME_BACKDROP"))
    }
}
