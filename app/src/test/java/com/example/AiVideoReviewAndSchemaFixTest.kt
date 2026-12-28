package com.example

import com.example.ai.AiAnimationAgent
import com.example.ai.AiChatMode
import com.example.ai.AiToolExecutor
import com.example.ai.AiToolKind
import com.example.ai.AiVideoReviewEngine
import com.example.ai.AiVideoReviewRequest
import com.example.ai.AiVideoReviewScope
import com.example.ai.ExternalAiChatClient
import com.example.ai.formatFriendlyAiError
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SceneData
import com.example.data.model.StrokeElement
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
class AiVideoReviewAndSchemaFixTest {

    private fun richFrame(shiftX: Float): FrameData = FrameData(
        elements = List(4) { idx ->
            StrokeElement(
                points = listOf(
                    NormalizedPoint((0.2f + shiftX + idx * 0.08f).coerceIn(0.05f, 0.9f), 0.3f, 0.3f),
                    NormalizedPoint((0.3f + shiftX + idx * 0.08f).coerceIn(0.05f, 0.95f), 0.6f, 0.9f),
                    NormalizedPoint((0.4f + shiftX + idx * 0.08f).coerceIn(0.05f, 0.95f), 0.7f, 0.25f),
                ),
                colorArgb = 0xFF1F2A44L,
                strokeWidthNorm = 0.014f,
            )
        }
    )

    @Test
    fun reviewVideoAliasesAndSchemasParseCleanly() {
        val raw = """
            {"thought":"Inspect Scene 2 frames 2-5 before finishing.","intent":"ACT","done":false,"reply":"Exporting a test video clip of frames 2-5.","tools":[{"tool":"REVIEW_VIDEO","scope":"RANGE","startFrame":1,"durationFrames":4,"sceneIndex":1,"fps":12},{"tool":"WATCH_VIDEO","scope":"ALL"}]}
        """.trimIndent()
        val turn = ExternalAiChatClient.parseFlexibleTurnResponse(raw, "Gemini · 4 Hydrogen", AiChatMode.DRAW)
        assertEquals(2, turn.toolCalls.size)
        assertEquals(AiToolKind.REVIEW_VIDEO, turn.toolCalls[0].tool)
        assertEquals(AiToolKind.REVIEW_VIDEO, turn.toolCalls[1].tool)
        assertEquals("RANGE", turn.toolCalls[0].scope)
        assertEquals(1, turn.toolCalls[0].startFrame)
        assertEquals(4, turn.toolCalls[0].durationFrames)

        // Verify friendly error handles schema branching if ever seen
        val friendly = formatFriendlyAiError(
            IllegalStateException("The specified schema produces a constraint that has too much branching for serving.")
        )
        assertTrue(friendly.contains("compact JSON", ignoreCase = true))

        // Verify parseAgentResponseJson accepts REVIEW_VIDEO cleanly too
        val direct = AiAnimationAgent.parseAgentResponseJson(raw, "4 Hydrogen", isPreFlightForDraw = true)
        assertEquals(AiToolKind.REVIEW_VIDEO, direct.toolCalls[0].tool)
    }

    @Test
    fun resolveReviewSpecSupportsRangeSceneAllAndDownsampling() {
        val scene1 = SceneData(
            name = "Act 1",
            fps = 12,
            frameCount = 6,
            layers = listOf(LayerData(name = "Hero", frames = List(6) { richFrame(it * 0.03f) })),
        )
        val scene2 = SceneData(
            name = "Act 2",
            fps = 12,
            frameCount = 6,
            layers = listOf(LayerData(name = "Hero", frames = List(6) { richFrame(it * 0.04f) })),
        )
        val project = ProjectData(
            title = "Knight Anime",
            frameCount = 6,
            fps = 12,
            layers = scene1.layers,
            scenes = listOf(scene1, scene2),
            activeSceneIndex = 0,
        )

        val rangeSpec = AiVideoReviewEngine.resolveReviewSpec(
            project,
            AiVideoReviewRequest(scope = AiVideoReviewScope.RANGE, startFrame = 1, durationFrames = 4, sceneIndex = 0),
        )
        assertEquals(listOf(1, 2, 3, 4), rangeSpec.segments.single().frameIndices)

        val sceneSpec = AiVideoReviewEngine.resolveReviewSpec(
            project,
            AiVideoReviewRequest(scope = AiVideoReviewScope.SCENE, sceneIndex = 1),
        )
        assertEquals("Act 2", sceneSpec.segments.single().sceneName)
        assertEquals(6, sceneSpec.totalFrames)

        val allSpec = AiVideoReviewEngine.resolveReviewSpec(
            project,
            AiVideoReviewRequest(scope = AiVideoReviewScope.ALL),
        )
        assertEquals(2, allSpec.segments.size)
        assertEquals(12, allSpec.totalFrames)

        // Down-sample huge timelines safely under MAX_REVIEW_FRAMES
        val hugeProject = ProjectData(
            title = "Long Anime",
            frameCount = 120,
            fps = 24,
            layers = listOf(LayerData(name = "Hero", frames = List(120) { FrameData() })),
        )
        val hugeSpec = AiVideoReviewEngine.resolveReviewSpec(hugeProject, AiVideoReviewRequest(scope = AiVideoReviewScope.ALL))
        assertTrue(hugeSpec.totalFrames <= AiVideoReviewEngine.MAX_REVIEW_FRAMES + 1)
    }

    @Test
    fun endToEndKnightRidingHorseAnimeSelfReviewAndFix() {
        var project = ProjectData(
            title = "Knight Anime",
            frameCount = 6,
            fps = 12,
            layers = listOf(LayerData(name = "Layer 1", frames = List(6) { FrameData() })),
        )

        // Step 1: Set anime direction + draw knight on only frame 1 (deliberately missing frames 2-6!)
        val step1Raw = """
            {"thought":"Build knight riding horse anime at 12fps.","intent":"ACT","done":false,"reply":"Setting up anime scene and sketching knight on horse.","tools":[{"tool":"SET_DIRECTOR_STYLE","bgHex":"#0B132B","fps":12,"letterbox":"CINEMA_235","overlayMode":"VIGNETTE"},{"tool":"DRAW_ARTWORK","layerName":"Knight","elements":[{"shape":"OVAL","colorHex":"#3B4252","gradientEndHex":"#1E293B","filled":true,"points":[{"x":0.3,"y":0.5},{"x":0.7,"y":0.78}]},{"shape":"PATH","colorHex":"#1D1B38","brushStyle":"G_PEN","strokeWidth":0.012,"tapered":true,"points":[{"x":0.42,"y":0.25,"pressure":0.25},{"x":0.48,"y":0.42,"pressure":0.95},{"x":0.52,"y":0.55,"pressure":0.2}]},{"shape":"TRIANGLE","colorHex":"#E11D48","filled":true,"points":[{"x":0.34,"y":0.36},{"x":0.48,"y":0.52}]}]}]}
        """.trimIndent()
        val step1Turn = AiAnimationAgent.parseAgentResponseJson(step1Raw, "4 Hydrogen", isPreFlightForDraw = true)
        project = AiToolExecutor.executeBatch(project, 0, 0, step1Turn.toolCalls).updatedProject

        // Step 2: Agent triggers REVIEW_VIDEO (ALL) to watch/check its own animation!
        val reviewCall = AiAnimationAgent.parseAgentResponseJson(
            """{"thought":"Export test video to inspect continuity and motion.","intent":"ACT","done":false,"reply":"Reviewing animation.","tools":[{"tool":"REVIEW_VIDEO","scope":"ALL"}]}""",
            "4 Hydrogen",
            isPreFlightForDraw = true,
        )
        val reviewOutcome = AiToolExecutor.executeBatch(project, 0, 0, reviewCall.toolCalls)
        assertNotNull(reviewOutcome.requestedReviewVideo)
        val specBefore = AiVideoReviewEngine.resolveReviewSpec(project, reviewOutcome.requestedReviewVideo!!)
        val reportBefore = AiVideoReviewEngine.analyzeQuality(specBefore)
        assertTrue("Review must catch blank frames 2-6", reportBefore.blankFrameLabels.isNotEmpty())
        assertTrue("Review must catch flickering Knight layer", reportBefore.flickeringLayers.contains("Knight"))
        assertFalse("Review must notice missing camera keyframes", reportBefore.hasCameraMove)

        // Step 3: Agent fixes every issue spotted in review (backdrop held all frames + knight held + camera push-in + fx + play)
        val fixTurn = AiAnimationAgent.parseAgentResponseJson(
            """{"thought":"Review flagged missing frames and no camera move. Fix backdrop, hold Knight across all frames, add anime push-in and embers.","intent":"ACT","done":true,"reply":"Fixed continuity, added lush anime backdrop and dynamic camera push-in!","tools":[{"tool":"PAINT_ANIME_BACKDROP","preset":"ANIME_MEADOW","layerName":"Anime Meadow BG","applyToAllFrames":true,"insertAtBottom":true},{"tool":"COPY_FRAME_TO_ALL","layerName":"Knight","startFrame":0},{"tool":"ADD_PARTICLES","preset":"EMBERS","intensity":0.6},{"tool":"ADD_CAMERA_KEYFRAME","startFrame":0,"zoom":1.0,"centerX":0.5,"centerY":0.5},{"tool":"ADD_CAMERA_KEYFRAME","startFrame":5,"zoom":1.26,"centerX":0.52,"centerY":0.46},{"tool":"PLAYBACK_CONTROL","playbackAction":"PLAY"}]}""",
            "4 Hydrogen",
            isPreFlightForDraw = true,
        )
        val fixOutcome = AiToolExecutor.executeBatch(project, 0, 0, fixTurn.toolCalls)
        project = fixOutcome.updatedProject

        val reportAfter = AiVideoReviewEngine.analyzeQuality(
            AiVideoReviewEngine.resolveReviewSpec(project, AiVideoReviewRequest(scope = AiVideoReviewScope.ALL))
        )
        assertTrue("All blank frames fixed", reportAfter.blankFrameLabels.isEmpty())
        assertTrue("Knight no longer flickers", !reportAfter.flickeringLayers.contains("Knight"))
        assertTrue("Camera push-in active", reportAfter.hasCameraMove)
        assertEquals("PLAY", fixOutcome.playbackCommand?.action)
    }
}
