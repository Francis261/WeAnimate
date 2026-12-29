package com.example

import com.example.ai.AiChatMessage
import com.example.ai.AiChatMode
import com.example.ai.AiChatRole
import com.example.ai.AiImageModelOption
import com.example.ai.AiLongTermMemory
import com.example.ai.AiPlanCardData
import com.example.ai.AiPlanStepItem
import com.example.ai.AiStudioMemoryManager
import com.example.ai.AiStudioModelOption
import com.example.ai.AiToolCallBlockItem
import com.example.ai.AiToolCallStatus
import com.example.ai.artist.FirebaseAiArtistProvider
import com.example.ai.formatFriendlyAiError
import com.example.ai.isMaxTokenStop
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.ProjectData
import com.example.data.model.SymbolItem
import com.google.firebase.ai.type.ThinkingLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiMemoryAndChatUpgradeTest {

    @Test
    fun modelOptions_useValidSupportedModelsAndThinkingLevels() {
        val deprecatedPrefixes = listOf("gemini-2.5", "gemini-2.0", "gemini-1.5", "gemini-3.1-flash-image")
        for (option in AiStudioModelOption.entries) {
            assertTrue(
                "Model ${option.modelId} should not be deprecated",
                deprecatedPrefixes.none { option.modelId.startsWith(it) },
            )
            assertTrue("Model ${option.modelId} needs generous output budget", option.maxOutputTokens >= 16_384)
            when (option.modelId) {
                "gemini-4-hydrogen", "gemini-3.8-flash" ->
                    assertEquals(ThinkingLevel.LOW, option.thinkingLevel)
                "gemini-3.5-flash-lite" ->
                    assertEquals(ThinkingLevel.MINIMAL, option.thinkingLevel)
            }
        }
        for (img in AiImageModelOption.entries) {
            assertTrue(
                "Image model ${img.modelId} should not be deprecated",
                deprecatedPrefixes.none { img.modelId.startsWith(it) },
            )
        }
        assertEquals(AiStudioModelOption.DEFAULT, AiStudioModelOption.fromId("unknown-model"))
        assertEquals(AiStudioModelOption.GEMINI_3_8_FLASH, AiStudioModelOption.fromId("gemini-3.8-flash"))
        assertEquals(AiImageModelOption.PRO_IMAGE_2K, AiImageModelOption.fromId("gemini-3-pro-image"))
    }

    @Test
    fun memoryCompaction_preservesRecentTurnsAndExtractsKeyFacts() {
        val history = mutableListOf<AiChatMessage>()
        history.add(
            AiChatMessage(
                role = AiChatRole.USER,
                text = "Always keep anime cel style with palette #FF1F71 and #1A1F38",
                mode = AiChatMode.PLAN,
            )
        )
        history.add(
            AiChatMessage(
                role = AiChatRole.ASSISTANT,
                text = "Planned hero knight character with layered rim lighting.",
                mode = AiChatMode.PLAN,
                planCard = AiPlanCardData(
                    objective = "Draw medieval knight",
                    summary = "5-stage plan",
                    existingContextCheck = "Checked 1 empty layer",
                    styleNotes = "Anime cel with crisp ink",
                    paletteHexes = listOf("#FF1F71", "#1A1F38"),
                    steps = listOf(
                        AiPlanStepItem(1, "Background", "BG", "BACKGROUND", "Gradient sky"),
                        AiPlanStepItem(2, "Line Art", "Ink", "LINE_ART", "Crisp contours"),
                    ),
                ),
            )
        )
        repeat(10) { i ->
            history.add(
                AiChatMessage(
                    role = if (i % 2 == 0) AiChatRole.USER else AiChatRole.ASSISTANT,
                    text = "Refinement turn $i",
                    mode = AiChatMode.DRAW,
                    toolBlocks = if (i % 2 == 1) {
                        listOf(
                            AiToolCallBlockItem(
                                toolName = "DRAW_ELEMENTS",
                                displayTitle = "Draw Layer $i",
                                category = "Draw",
                                status = AiToolCallStatus.DONE,
                                summary = "Drew 8 strokes",
                            )
                        )
                    } else emptyList(),
                )
            )
        }

        val initialMem = AiLongTermMemory(projectId = "proj_test")
        assertTrue(AiStudioMemoryManager.needsCompaction(history, initialMem))

        val result = AiStudioMemoryManager.compactLocally(history, initialMem, keepRecent = 4)
        assertEquals(4, result.keptRecentMessages.size)
        assertEquals(8, result.compactedMessageCount)
        assertTrue(result.updatedMemory.compactionCount == 1)
        assertTrue(result.updatedMemory.achievedItems.isNotEmpty())
        assertTrue(result.updatedMemory.nextSteps.isNotEmpty())
        assertTrue(result.updatedMemory.userPreferences.isNotEmpty())
        assertTrue(result.updatedMemory.styleAndPaletteFacts.any { "#FF1F71" in it })
        assertTrue(result.updatedMemory.keyDecisions.any { "Draw medieval knight" in it })
    }

    @Test
    fun memoryPersistence_roundTripsAndClearsCleanly() {
        val dir: File = createTempDirectory("ai_mem_test").toFile()
        try {
            val saved = AiLongTermMemory(
                projectId = "p-123",
                compactedSummary = "Built hero scene",
                achievedItems = listOf("Created Sky BG", "Drew Line Art"),
                nextSteps = listOf("Add rim light"),
                styleAndPaletteFacts = listOf("Style: anime cel"),
                userPreferences = listOf("Always use tapered ink"),
                keyDecisions = listOf("Key light top-left"),
                openIssues = listOf("Left hand slightly small"),
                lastCompactedAtMs = 42_000L,
                compactionCount = 2,
                estimatedTokens = 310,
            )
            AiStudioMemoryManager.save(dir, saved)
            val loaded = AiStudioMemoryManager.load(dir, "p-123")
            assertEquals(saved.projectId, loaded.projectId)
            assertEquals(saved.achievedItems, loaded.achievedItems)
            assertEquals(saved.nextSteps, loaded.nextSteps)
            assertEquals(saved.compactionCount, loaded.compactionCount)
            assertEquals(saved.openIssues, loaded.openIssues)

            val promptBlock = AiStudioMemoryManager.buildPromptMemoryBlock(loaded, "fix left hand rim light")
            assertTrue(promptBlock.contains("Achieved so far"))
            assertTrue(promptBlock.contains("Add rim light"))
            assertTrue(promptBlock.contains("Left hand slightly small"))

            AiStudioMemoryManager.clear(dir, "p-123")
            val emptyAfterClear = AiStudioMemoryManager.load(dir, "p-123")
            assertFalse(emptyAfterClear.hasContent)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun canvasInventory_reportsExistingLayersAndAssets() {
        val project = ProjectData(
            id = "inv1",
            title = "Knight Short",
            frameCount = 12,
            fps = 12,
            layers = listOf(
                LayerData(name = "Sky BG", frames = List(12) { FrameData() }, staticImagePath = "/tmp/sky.png"),
                LayerData(name = "Hero Ink", frames = List(12) { FrameData() }, isVisible = true),
            ),
        )
        val inventory = AiStudioMemoryManager.buildCompactCanvasInventory(
            project = project,
            currentFrameIndex = 0,
            activeLayerIndex = 1,
            symbols = listOf(SymbolItem(name = "Glowing Sword", elements = emptyList())),
        )
        assertTrue(inventory.contains("Knight Short"))
        assertTrue(inventory.contains("Sky BG"))
        assertTrue(inventory.contains("Hero Ink"))
        assertTrue(inventory.contains("active"))
        assertTrue(inventory.contains("Glowing Sword"))
    }

    @Test
    fun artistPlanParser_parsesStagesPaletteAndCriteria() {
        val json = """
            {
              "mainObjective": "Finish sunset hero scene",
              "summary": "Reuse sky and paint hero ink",
              "styleNotes": "Anime cel",
              "paletteHexes": ["#FF1F71", "#1B2238"],
              "completionCriteria": ["Clean silhouette", "Crisp cel shadow"],
              "stages": [
                {"title": "Sky BG", "targetLayerName": "Sky BG", "layerRole": "BACKGROUND", "goal": "Reuse existing sky"},
                {"title": "Hero Line Art", "targetLayerName": "Hero Ink", "layerRole": "LINE_ART", "goal": "Draw crisp contours"}
              ]
            }
        """.trimIndent()
        val parsed = FirebaseAiArtistProvider.parsePlanJson(json, fallbackRequest = "Hero scene")
        assertEquals("Finish sunset hero scene", parsed.mainObjective)
        assertEquals(2, parsed.stages.size)
        assertEquals("Sky BG", parsed.stages[0].targetLayerName)
        assertEquals("Hero Ink", parsed.stages[1].targetLayerName)
        assertEquals(listOf("#FF1F71", "#1B2238"), parsed.paletteHexes)
        assertEquals(listOf("Clean silhouette", "Crisp cel shadow"), parsed.completionCriteria)
    }

    @Test
    fun toolBlocksAndMaxTokenHelpers_workCleanly() {
        val block = AiToolCallBlockItem(
            toolName = "ADD_PARTICLES",
            displayTitle = "Rain FX",
            category = "FX",
            status = AiToolCallStatus.DONE,
            summary = "Added 24 raindrops",
        )
        assertEquals("FX", block.category)
        assertEquals(AiToolCallStatus.DONE, block.status)
        assertEquals("Rain FX", block.displayTitle)

        val msg = AiChatMessage(role = AiChatRole.ASSISTANT, text = "Done", toolBlocks = listOf(block))
        assertEquals(1, msg.toolBlocks.size)

        val maxTokEx = IllegalStateException("Content generation stopped, reason: MAX_TOKENS")
        assertTrue(maxTokEx.isMaxTokenStop())
        assertTrue(formatFriendlyAiError(maxTokEx).contains("Compact & Retry"))

        // Wrapped cause chain should also be detected.
        val wrapped = RuntimeException("Request failed", maxTokEx)
        assertTrue(wrapped.isMaxTokenStop())

        // Duration preserved on tool blocks.
        val timed = block.copy(durationMs = 1350L)
        assertEquals(1350L, timed.durationMs)
    }

    @Test
    fun compaction_skipsSyntheticCompactedDividersAndTracksTokenPressure() {
        val divider = AiChatMessage(
            role = AiChatRole.ASSISTANT,
            text = "Compacted 8 turns into memory (saved ~500 tokens)",
            wasCompacted = true,
        )
        val turns = buildList {
            add(divider)
            repeat(6) { i ->
                add(
                    AiChatMessage(
                        role = if (i % 2 == 0) AiChatRole.USER else AiChatRole.ASSISTANT,
                        text = "Turn $i content with animation staging details " + "x".repeat(40),
                    )
                )
            }
        }
        val mem = AiLongTermMemory(projectId = "p_div")
        val res = AiStudioMemoryManager.compactLocally(turns, mem, keepRecent = 3)
        assertFalse(res.updatedMemory.compactedSummary.contains("Compacted 8 turns"))

        val mediumHistory = List(8) {
            AiChatMessage(
                role = AiChatRole.USER,
                text = "a".repeat(900),
            )
        }
        assertTrue(AiStudioMemoryManager.isApproachingTokenLimit(mediumHistory, mem))
        assertFalse(AiStudioMemoryManager.needsCompaction(mediumHistory, mem))

        val heavyHistory = List(10) {
            AiChatMessage(
                role = AiChatRole.USER,
                text = "a".repeat(950),
            )
        }
        assertTrue(AiStudioMemoryManager.needsCompaction(heavyHistory, mem))
    }
}
