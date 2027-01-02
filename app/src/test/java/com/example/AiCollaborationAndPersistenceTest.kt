package com.example

import com.example.ai.AiChatHistoryStore
import com.example.ai.AiChatMessage
import com.example.ai.AiChatMode
import com.example.ai.AiChatRole
import com.example.ai.AiToolCallBlockItem
import com.example.ai.AiToolCallStatus
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiStudioInspector
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistStageStatus
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.director.DirectorComponentSpec
import com.example.data.model.DrawingTool
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiCollaborationAndPersistenceTest {

    @Test
    fun retryLimits_defaultToTwenty() {
        val stage = ArtistStage(
            title = "Table Surface",
            targetLayerName = "Table",
            goal = "Draw solid tabletop surface",
        )
        val spec = DirectorComponentSpec(
            id = "comp_table",
            title = "Table Surface",
            purpose = "Support bouncing ball contact",
            layerSpecId = "layer_spec_table",
            targetLayerName = "Table",
            frameStart = 0,
            frameEnd = 11,
        )
        assertEquals(20, stage.maxAttempts)
        assertEquals(20, spec.maxAttempts)
    }

    @Test
    fun progressPercent_neverResetsToZeroWhenBlockedOrPaused() {
        val blockedFirstStage = ArtistTaskState(
            originalRequest = "Draw bouncing ball on table",
            mainObjective = "Solid table surface under bouncing ball",
            stages = listOf(
                ArtistStage(
                    title = "Table Surface",
                    targetLayerName = "Table",
                    goal = "Draw tabletop",
                    status = ArtistStageStatus.NEEDS_MANUAL_REVIEW,
                    attempts = 20,
                    maxAttempts = 20,
                ),
                ArtistStage(
                    title = "Ball",
                    targetLayerName = "Ball",
                    goal = "Animate bounce",
                    status = ArtistStageStatus.PENDING,
                ),
            ),
            activeStageIndex = 0,
            lastKnownProgressPercent = 42,
        )
        assertTrue(blockedFirstStage.progressPercent >= 42)

        val dir: File = createTempDirectory("ai_wm_progress_test").toFile()
        try {
            AiArtistWorkingMemory.save(dir, blockedFirstStage)
            val loaded = AiArtistWorkingMemory.load(dir)
            assertNotNull(loaded)
            assertTrue(loaded!!.lastKnownProgressPercent >= 42)
            assertTrue(loaded.progressPercent >= 42)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun chatHistoryStore_persistsResumeFlagAndNormalizesStaleRunningToolBlocks() {
        val dir: File = createTempDirectory("ai_chat_store_test").toFile()
        try {
            val msgs = listOf(
                AiChatMessage(role = AiChatRole.USER, text = "Draw a medieval knight", mode = AiChatMode.DRAW),
                AiChatMessage(
                    role = AiChatRole.ASSISTANT,
                    text = "Paused at retry limit",
                    mode = AiChatMode.DRAW,
                    canRetry = true,
                    isResumeTaskRetry = true,
                    toolBlocks = listOf(
                        AiToolCallBlockItem(
                            toolName = "DRAW_ELEMENTS",
                            displayTitle = "Draw Armor",
                            category = "Draw",
                            status = AiToolCallStatus.RUNNING,
                            summary = "In progress...",
                        ),
                    ),
                ),
            )
            AiChatHistoryStore.save(dir, "proj_42", msgs)
            val loaded = AiChatHistoryStore.load(dir, "proj_42")
            assertEquals(2, loaded.size)
            assertTrue(loaded[1].canRetry)
            assertTrue(loaded[1].isResumeTaskRetry)
            assertEquals(AiToolCallStatus.SKIPPED, loaded[1].toolBlocks[0].status)

            AiChatHistoryStore.clear(dir, "proj_42")
            assertTrue(AiChatHistoryStore.load(dir, "proj_42").isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun executor_guardsHumanElementsAndSkipsDeclinedSignatures() {
        val humanStroke = StrokeElement(
            id = "human_el_1",
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.5f, 0.5f)),
            colorArgb = 0xFF000000L,
            strokeWidthNorm = 0.01f,
        )
        val humanLayer = LayerData(
            id = "layer_human",
            name = "Human Sketch",
            frames = listOf(FrameData(elements = listOf(humanStroke))),
        )
        val project = ProjectData(
            id = "collab_proj",
            title = "Collab",
            frameCount = 1,
            layers = listOf(humanLayer),
        )
        val task = ArtistTaskState(
            originalRequest = "Polish sketch",
            mainObjective = "Polish existing sketch",
            aiAuthoredLayerIds = emptySet(),
            aiAuthoredElementIds = emptySet(),
        )
        val recolorCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.RECOLOR_ELEMENTS,
            layerId = "layer_human",
            layerName = "Human Sketch",
            colorHex = "#FF1F71",
        )

        // Without permission, modifying human elements pauses for confirmation.
        val pendingOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(recolorCall),
            userConfirmedDestructive = false,
        )
        assertNotNull(pendingOutcome.pendingConfirmation)
        assertTrue(pendingOutcome.pendingConfirmation!!.opSignature.isNotBlank())

        // Once declined, the exact signature is skipped and human art stays untouched.
        val declinedTask = task.copy(
            declinedOpSignatures = setOf(pendingOutcome.pendingConfirmation!!.opSignature),
        )
        val skippedOutcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = declinedTask,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(recolorCall),
            userConfirmedDestructive = false,
        )
        assertNull(skippedOutcome.pendingConfirmation)
        assertEquals(1, skippedOutcome.skippedDuplicates)
        val strokeAfter = skippedOutcome.updatedProject.layers[0].frames[0].elements[0]
        assertEquals(0xFF000000L, strokeAfter.colorArgb)
    }

    @Test
    fun studioInspector_tagsHumanAiAndMixedLayerOwnership() {
        val humanStroke = StrokeElement(id = "h1", points = listOf(NormalizedPoint(0.1f, 0.1f)))
        val aiStroke = StrokeElement(id = "a1", points = listOf(NormalizedPoint(0.2f, 0.2f)))
        val project = ProjectData(
            id = "own_proj",
            title = "Ownership",
            frameCount = 1,
            layers = listOf(
                LayerData(id = "l_human", name = "Human", frames = listOf(FrameData(elements = listOf(humanStroke)))),
                LayerData(id = "l_mixed", name = "Mixed", frames = listOf(FrameData(elements = listOf(humanStroke, aiStroke)))),
                LayerData(id = "l_ai", name = "AI", frames = listOf(FrameData(elements = listOf(aiStroke)))),
            ),
        )
        val snapshot = AiStudioInspector.buildStudioSnapshot(
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 0,
            activeTool = DrawingTool.DRAW,
            brushColorArgb = 0xFFFFFFFFL,
            brushSizeNorm = 0.01f,
            selectedElementCount = 0,
            symbols = emptyList(),
            aiAuthoredLayerIds = setOf("l_ai"),
            aiAuthoredElementIds = setOf("a1"),
        )
        val text = snapshot.toPromptText()
        assertTrue(text.contains("owner=HUMAN"))
        assertTrue(text.contains("owner=MIXED(human=1,ai=1)"))
        assertTrue(text.contains("owner=AI"))
    }
}
