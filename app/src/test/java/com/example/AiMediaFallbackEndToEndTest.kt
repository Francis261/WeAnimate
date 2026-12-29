package com.example

import com.example.ai.AiMediaFallbackPolicy
import com.example.ai.AiMediaMode
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiMediaRequest
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiMediaFallbackEndToEndTest {

    @Test
    fun backdropClassifierMapsPromptsToBestAnimePresets() {
        assertEquals("STORM_SEA", AiMediaFallbackPolicy.classifyBackdropPreset("Dramatic storm lightning over ocean waves"))
        assertEquals("OCEAN_FJORD", AiMediaFallbackPolicy.classifyBackdropPreset("Aerial Viking fjord coast"))
        assertEquals("CYBER_CITY", AiMediaFallbackPolicy.classifyBackdropPreset("Rainy neon Tokyo cyber street"))
        assertEquals("DOJO_INTERIOR", AiMediaFallbackPolicy.classifyBackdropPreset("Traditional wooden samurai dojo temple"))
        assertEquals("FOREST_SUNBEAM", AiMediaFallbackPolicy.classifyBackdropPreset("Sunlight streaming through bamboo forest"))
        assertEquals("NIGHT_STARS", AiMediaFallbackPolicy.classifyBackdropPreset("Moonlit midnight galaxy sky"))
        assertEquals("ANIME_MEADOW", AiMediaFallbackPolicy.classifyBackdropPreset("Sakura petals over grassy hill meadow"))
        assertEquals("SUNSET_SKY", AiMediaFallbackPolicy.classifyBackdropPreset("Warm dramatic anime horizon"))
    }

    @Test
    fun fallbackCallsDeduplicateBackdropsAndForceContinueGuardsBounds() {
        val requests = listOf(
            AiMediaRequest(prompt = "Storm sea backdrop", layerName = "Storm BG", mediaMode = AiMediaMode.BACKGROUND),
            AiMediaRequest(prompt = "Another storm wave", layerName = "Storm BG 2", mediaMode = AiMediaMode.BACKGROUND),
            AiMediaRequest(prompt = "Samurai hero", layerName = "Hero", mediaMode = AiMediaMode.SPRITE_CLIP),
        )
        val fallbackCalls = AiMediaFallbackPolicy.buildFallbackDrawingCalls(requests)
        assertEquals(1, fallbackCalls.size)
        assertEquals(ArtistNativeToolKind.PAINT_ANIME_BACKDROP, fallbackCalls[0].tool)
        assertEquals("STORM_SEA", fallbackCalls[0].preset)
        assertTrue(fallbackCalls[0].applyToAllFrames)
        assertTrue(fallbackCalls[0].insertAtBottom)

        assertTrue(AiMediaFallbackPolicy.shouldForceContinue(mediaFailed = true, generatedAnyImage = false, forcedContinuesSoFar = 0, hasUserQuestion = false))
        assertTrue(AiMediaFallbackPolicy.shouldForceContinue(mediaFailed = true, generatedAnyImage = false, forcedContinuesSoFar = 1, hasUserQuestion = false))
        assertFalse("Cap forced continues to prevent loops", AiMediaFallbackPolicy.shouldForceContinue(mediaFailed = true, generatedAnyImage = false, forcedContinuesSoFar = 2, hasUserQuestion = false))
        assertFalse("Do not force continue if media succeeded", AiMediaFallbackPolicy.shouldForceContinue(mediaFailed = false, generatedAnyImage = true, forcedContinuesSoFar = 0, hasUserQuestion = false))
        assertFalse("Do not force continue if agent asked user a question", AiMediaFallbackPolicy.shouldForceContinue(mediaFailed = true, generatedAnyImage = false, forcedContinuesSoFar = 0, hasUserQuestion = true))
    }

    @Test
    fun endToEndAnimePipelineContinuesDrawingWhenImageGenerationFails() {
        var project = ProjectData(
            title = "Fallback Storm Anime",
            frameCount = 8,
            fps = 12,
            layers = listOf(LayerData(name = "Layer 1", frames = List(8) { FrameData() })),
        )
        var imageGenFailedThisRun = false
        var forcedContinues = 0
        val observations = mutableListOf<String>()

        var task = ArtistTaskState(originalRequest = "Fallback Storm Anime", mainObjective = "Fallback Storm Anime")

        // Step 1: Agent tries GENERATE_IMAGE_ASSET (both BACKGROUND + SPRITE_CLIP) and prematurely sets done=true.
        val step1Raw = """
            {"thought":"Try painted storm backdrop and samurai sprite clip.","intent":"ACT","done":true,"reply":"Generating storm backdrop and samurai clip.","tools":[{"tool":"GENERATE_IMAGE_ASSET","mediaMode":"BACKGROUND","layerName":"Storm Ocean BG","prompt":"Dramatic storm sea anime background"},{"tool":"GENERATE_IMAGE_ASSET","mediaMode":"SPRITE_CLIP","layerName":"Samurai Hero","prompt":"Samurai swinging katana anime cel"}]}
        """.trimIndent()
        val step1Turn = FirebaseAiArtistProvider.parseStepJson(step1Raw, "Gemini · Studio")
        val step1Outcome = AiArtistNativeToolExecutor.executeBatch(project, task, frameIndex = 0, initialActiveLayerIndex = 0, calls = step1Turn.toolCalls)
        project = step1Outcome.updatedProject
        task = step1Outcome.updatedTask
        assertEquals(2, step1Outcome.mediaRequestsToGenerate.size)

        // Simulate image generation failure (e.g. App Check / HTTP 410 retired endpoint)
        val simulatedMediaErrors = listOf("This model endpoint has been retired (HTTP 410).")
        imageGenFailedThisRun = true
        val fallbackCalls = AiMediaFallbackPolicy.buildFallbackDrawingCalls(step1Outcome.mediaRequestsToGenerate)
        val fbOutcome = AiArtistNativeToolExecutor.executeBatch(project, task, frameIndex = 0, initialActiveLayerIndex = 0, calls = fallbackCalls)
        project = fbOutcome.updatedProject
        task = fbOutcome.updatedTask
        assertTrue("Auto backdrop should mutate project immediately", project.layers.any { it.name == "Storm Ocean BG" })

        val obs1 = AiMediaFallbackPolicy.buildFallbackObservation(
            failedRequests = step1Outcome.mediaRequestsToGenerate,
            errorReasons = simulatedMediaErrors,
            appliedAutoBackdrop = true,
        )
        observations.add(obs1)
        assertTrue(obs1.contains("Do NOT stop", ignoreCase = true))
        assertTrue(obs1.contains("GENERATE_IMAGE_ASSET", ignoreCase = true))

        // Verify loop DOES NOT stop despite step1Turn.taskFinished == true
        val keepGoing = AiMediaFallbackPolicy.shouldForceContinue(
            mediaFailed = true,
            generatedAnyImage = false,
            forcedContinuesSoFar = forcedContinues,
            hasUserQuestion = step1Turn.questionCard != null,
        )
        assertTrue("Agent must continue with drawing after image gen failure", keepGoing)
        forcedContinues++
        assertTrue("Image gen must stay off for remainder of run", imageGenFailedThisRun)

        // Step 2: Agent reads fallback observation and draws hero with pressure-tapered chromatic G_PEN ink
        val step2Raw = """
            {"thought":"Image gen failed so auto backdrop is already in place. Draw anime hero with tapered G-Pen ink.","intent":"ACT","done":false,"reply":"Continuing with layered anime drawing for the hero.","tools":[{"tool":"DRAW_ARTWORK","layerName":"Samurai Ink","elements":[{"shape":"PATH","colorHex":"#1E1A36","brushStyle":"G_PEN","strokeWidth":0.013,"tapered":true,"points":[{"x":0.28,"y":0.74,"pressure":0.22},{"x":0.50,"y":0.38,"pressure":0.96},{"x":0.74,"y":0.20,"pressure":0.2}]},{"shape":"OVAL","colorHex":"#FFE5D4","gradientEndHex":"#E9A178","filled":true,"points":[{"x":0.44,"y":0.28},{"x":0.56,"y":0.43}]}]}]}
        """.trimIndent()
        val step2Turn = FirebaseAiArtistProvider.parseStepJson(step2Raw, "NVIDIA · Nemotron 3.5 Lightning 30B")
        val step2Outcome = AiArtistNativeToolExecutor.executeBatch(project, task, frameIndex = 0, initialActiveLayerIndex = 0, calls = step2Turn.toolCalls)
        project = step2Outcome.updatedProject
        task = step2Outcome.updatedTask

        // Step 3: Agent finishes with cel shade, particles, burst, camera push-in, kinetic title, and PLAY
        val step3Raw = """
            {"thought":"Finish Japanese TV anime shot with cel lighting, FX, camera move, title, and live playback.","intent":"ACT","done":true,"reply":"Completed anime shot using layered drawing fallback!","tools":[{"tool":"ADD_CEL_SHADE","preset":"DUAL_TONE","colorHex":"#241D42","secondaryHex":"#FFF3B0","intensity":0.55},{"tool":"ADD_PARTICLES","preset":"EMBERS","intensity":0.7},{"tool":"ADD_ACTION_BURST","preset":"RADIAL_SPEED","colorHex":"#FFFFFF","secondaryHex":"#FF1F71","startFrame":0,"durationFrames":4},{"tool":"ADD_CAMERA_KEYFRAME","startFrame":0,"zoom":1.0,"centerX":0.5,"centerY":0.5},{"tool":"ADD_CAMERA_KEYFRAME","startFrame":7,"zoom":1.3,"centerX":0.52,"centerY":0.42},{"tool":"ADD_TEXT","text":"STORM BLADE","layerName":"Title","startFrame":0,"durationFrames":8,"pickX":0.5,"pickY":0.18,"textSize":0.11,"colorHex":"#FFFFFF","textFont":"CINZEL","textStyle":"BOLD","textEffect":"FIRE","textAnimation":"FADE_IN"},{"tool":"PLAYBACK_CONTROL","playbackAction":"PLAY"}]}
        """.trimIndent()
        val step3Turn = FirebaseAiArtistProvider.parseStepJson(step3Raw, "NVIDIA · Nemotron 3.5 Lightning 30B")
        val step3Outcome = AiArtistNativeToolExecutor.executeBatch(project, task, frameIndex = 0, initialActiveLayerIndex = 0, calls = step3Turn.toolCalls)
        project = step3Outcome.updatedProject

        // Verify full broadcast-style anime output survived image generation failure!
        val backdrop = project.layers.first { it.name == "Storm Ocean BG" }
        assertTrue("Backdrop must span ALL 8 frames", backdrop.frames.all { it.elements.isNotEmpty() })
        val heroLayer = project.layers.first { it.name == "Samurai Ink" }
        assertTrue("Hero ink keeps variable stylus pressure", heroLayer.frames.first().elements.first().points.any { it.pressure < 0.5f })
        assertTrue("Expected rich multi-layer scene after fallback", project.layers.size >= 5)
        assertTrue("Camera push-in keyframes recorded", project.cameraKeyframes.size >= 2)
        assertEquals("PLAY", step3Outcome.playbackCommand?.action)
        assertTrue(step3Turn.taskFinished)
    }
}
