package com.example

import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistLayerRole
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistStage
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.ArtistViewportMode
import com.example.ai.artist.director.AiAnimationDirector
import com.example.ai.artist.director.AiAnimationPlanner
import com.example.ai.artist.director.AiRecoveryManager
import com.example.ai.artist.director.AiVisualContextEngine
import com.example.ai.artist.director.DirectorCheckpoint
import com.example.ai.artist.director.DirectorCheckpointKind
import com.example.ai.artist.director.DirectorCompletionStatus
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

/**
 * Tests covering:
 *  - Director <-> Brush Tracker Tag <-> Non-destructive FX Studio range rules bridge
 *  - MotionSmearEngine tapered speed trails & idempotency
 *  - Default ink stroke tapering
 *  - DirectorUiSummary accuracy
 *  - Cold-restart / force-stop simulation preserving user layers and zero duplicate AI layers
 *  - AiVisualContextEngine bounded LRU bitmap recycling under burst load
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DirectorBridgeAndRecoveryTest {

    private var tmpDir: File? = null

    @After
    fun tearDown() {
        AiVisualContextEngine.clearCache()
        tmpDir?.deleteRecursively()
        tmpDir = null
    }

    private fun newProject(frameCount: Int = 6): ProjectData = ProjectData(
        id = "proj_bridge_test",
        title = "Bridge Test",
        frameCount = frameCount,
        fps = 12,
        layers = listOf(
            LayerData(
                id = "user_bg",
                name = "User Sketch",
                frames = List(frameCount) { fi ->
                    FrameData(
                        elements = listOf(
                            StrokeElement(
                                id = "user_el_$fi",
                                points = listOf(NormalizedPoint(0.1f, 0.8f), NormalizedPoint(0.9f, 0.8f)),
                                colorArgb = 0xFF334155L,
                                label = "Ground Line",
                                creationSource = "user",
                            )
                        )
                    )
                },
            )
        ),
    )

    private fun newTask(projectId: String): ArtistTaskState = ArtistTaskState(
        projectId = projectId,
        originalRequest = "Animate a dashing hero with glowing sword smear",
        mainObjective = "Hero dash with tracker FX and smear",
        stages = listOf(
            ArtistStage(
                id = "st_hero",
                title = "Hero Dash",
                layerRole = ArtistLayerRole.LINE_ART,
                targetLayerName = "Hero",
                goal = "Draw hero dash with glowing sword smear",
            )
        ),
        activeStageIndex = 0,
    )

    @Test
    fun trackerTag_andRangeFx_applyNonDestructively_andAliasResolves() {
        assertEquals(ArtistNativeToolKind.TAG_ELEMENTS_WITH_TRACKER, com.example.ai.artist.FirebaseAiArtistProvider.resolveToolKindAlias("TAG_TRACKER"))
        assertEquals(ArtistNativeToolKind.APPLY_TRACKER_FX_RANGE, com.example.ai.artist.FirebaseAiArtistProvider.resolveToolKindAlias("APPLY_TAG_FX"))
        assertEquals(ArtistNativeToolKind.CREATE_SMEAR_FRAME, com.example.ai.artist.FirebaseAiArtistProvider.resolveToolKindAlias("SMEAR_FRAME"))

        val project = newProject(frameCount = 5)
        val task = newTask(project.id)

        val exec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_LAYER,
                    layerName = "Hero Sword",
                    operationId = "op_create_sword",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Hero Sword",
                    frameIndex = 0,
                    elements = listOf(
                        ArtistElementSpec(
                            points = listOf(ArtistPoint(0.3f, 0.5f), ArtistPoint(0.5f, 0.4f)),
                            brushStyle = "INK",
                            colorHex = "#38BDF8",
                            label = "Blade",
                        )
                    ),
                    operationId = "op_draw_blade_f0",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Hero Sword",
                    frameIndex = 2,
                    elements = listOf(
                        ArtistElementSpec(
                            points = listOf(ArtistPoint(0.55f, 0.45f), ArtistPoint(0.75f, 0.35f)),
                            brushStyle = "G_PEN",
                            colorHex = "#38BDF8",
                            label = "Blade",
                        )
                    ),
                    operationId = "op_draw_blade_f2",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.TAG_ELEMENTS_WITH_TRACKER,
                    layerName = "Hero Sword",
                    trackerTagName = "Energy Blade",
                    targetLabel = "Blade",
                    applyToAllFrames = true,
                    colorHex = "#38BDF8",
                    operationId = "op_tag_blade",
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.APPLY_TRACKER_FX_RANGE,
                    trackerTagName = "Energy Blade",
                    preset = "GLOW",
                    intensity = 1.0f,
                    frameIndex = 0,
                    endFrameIndex = 2,
                    operationId = "op_fx_blade",
                ),
            ),
        )

        assertTrue("Unexpected errors: ${exec.errors}", exec.errors.isEmpty())
        val tag = exec.updatedProject.trackerTags.firstOrNull { it.name == "Energy Blade" }
        assertNotNull("Expected Energy Blade tracker tag to be created", tag)

        val swordLayer = exec.updatedProject.layers.first { it.name == "Hero Sword" }
        // Ink & G_PEN strokes default to tapered = true
        assertTrue(swordLayer.frames[0].elements.first().tapered)
        assertTrue(swordLayer.frames[2].elements.first().tapered)
        // Matched elements across frames carry the invisible trackerTagId
        assertEquals(tag!!.id, swordLayer.frames[0].elements.first().trackerTagId)
        assertEquals(tag.id, swordLayer.frames[2].elements.first().trackerTagId)
        // Non-destructive TagEffectRules cover F0..F2 only, not F3..F4
        assertEquals(setOf(0, 1, 2), swordLayer.tagEffectRules.filter { it.tagId == tag.id }.map { it.frameIndex }.toSet())
        assertTrue(swordLayer.tagEffectRules.all { it.effects.glowRadius > 0f })
        // User background layer remains untouched with no FX rules
        val userBg = exec.updatedProject.layers.first { it.id == "user_bg" }
        assertTrue(userBg.tagEffectRules.isEmpty())
    }

    @Test
    fun createSmearFrame_generatesDirectionalTaperedStreaks_andIsIdempotentOnRetry() {
        val layer = LayerData(
            id = "ai_hero",
            name = "Hero",
            frames = listOf(
                FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.26f, 0.5f)), label = "Body"))),
                FrameData(elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.58f, 0.5f)), label = "Body"))),
            ),
        )
        val project = newProject(frameCount = 2).copy(layers = newProject(2).layers + layer)
        val task = newTask(project.id)

        val smearCall = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.CREATE_SMEAR_FRAME,
            layerId = layer.id,
            frameIndex = 1,
            colorHex = "#FFFFFF",
            secondaryHex = "#38BDF8",
            intensity = 0.85f,
            spriteFrames = 5,
            operationId = "op_smear_f1",
        )
        val first = AiArtistNativeToolExecutor.executeBatch(project, task, 1, 1, listOf(smearCall))
        assertTrue("Unexpected errors: ${first.errors}", first.errors.isEmpty())
        val updatedEls = first.updatedProject.layers.first { it.id == layer.id }.frames[1].elements
        assertTrue("Expected smear ribbon + streaks added", updatedEls.size >= 7)
        assertTrue(updatedEls.filter { it.label?.startsWith("Smear Streak") == true }.all { it.tapered && it.brushStyle == BrushStyle.INK })

        // Re-running identical opId must skip as duplicate and avoid double-stacking streaks
        val retry = AiArtistNativeToolExecutor.executeBatch(first.updatedProject, first.updatedTask, 1, 1, listOf(smearCall))
        assertEquals(1, retry.skippedDuplicates)
        val retryEls = retry.updatedProject.layers.first { it.id == layer.id }.frames[1].elements
        assertEquals(updatedEls.size, retryEls.size)
    }

    @Test
    fun coldRestartSimulation_resumesDirectorState_andSafeRollbackPreservesUserArtwork() {
        val dir = Files.createTempDirectory("weanimate_cold_restart").toFile()
        tmpDir = dir

        val baseProject = newProject(frameCount = 4)
        val (session0, sizedProject) = AiAnimationDirector.initializeSession(
            userRequest = "4 frame jumping ninja with hair and fx",
            project = baseProject,
            projectRevision = 1L,
            memoryDir = dir,
        )

        // Execute AI layer creation & drawing
        val exec = AiArtistNativeToolExecutor.executeBatch(
            initialProject = sizedProject,
            initialTask = session0.task,
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(tool = ArtistNativeToolKind.CREATE_LAYER, layerName = "Ninja Body", operationId = "op_body_layer"),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Ninja Body",
                    frameIndex = 0,
                    elements = listOf(ArtistElementSpec(points = listOf(ArtistPoint(0.4f, 0.4f), ArtistPoint(0.45f, 0.6f)), colorHex = "#EF4444", label = "Torso")),
                    operationId = "op_body_f0",
                ),
            ),
        )
        assertTrue(exec.errors.isEmpty())

        // Persist project JSON & Director checkpoint to disk (simulating pre-force-stop flush)
        val savedJson = AnimationJsonSerializer.toJson(exec.updatedProject)
        AiRecoveryManager.savePlan(dir, session0.plan)
        com.example.ai.artist.AiArtistWorkingMemory.save(dir, exec.updatedTask)
        AiRecoveryManager.saveCheckpoint(
            dir,
            DirectorCheckpoint(
                kind = DirectorCheckpointKind.FRAME_SEQUENCE_COMPLETE,
                label = "Saved before force stop",
                projectId = exec.updatedProject.id,
                projectRevision = 2L,
                taskSnapshot = exec.updatedTask,
                planSnapshot = session0.plan,
                aiCreatedLayerIdsAtPoint = exec.updatedTask.aiAuthoredLayerIds,
                aiCreatedElementIdsAtPoint = exec.updatedTask.aiAuthoredElementIds,
            ),
        )

        // Simulate OS force-stop: clear in-memory caches and reload project JSON cold
        AiVisualContextEngine.clearCache()
        val coldProject = AnimationJsonSerializer.fromJson(savedJson)
        val resumed = AiAnimationDirector.resumeAnimationTask(dir, coldProject, liveRevision = 2L)
        assertNotNull("Expected Director session to recover after cold restart", resumed)

        val summary = AiAnimationDirector.buildUiSummary(resumed, coldProject, hasUnfinishedResume = true)
        assertNotNull(summary)
        assertTrue(summary!!.hasUnfinishedResume)
        assertTrue(summary.canRollback)
        assertTrue(summary.checkpointCount >= 1)
        assertEquals(1, summary.aiLayerCount)

        // Safe rollback removes AI layer but strictly keeps user_bg and all its strokes
        val (restoredPair, rollbackRes) = AiAnimationDirector.rollbackAiTask(dir, coldProject, resumed!!)
        val (safeProject, _) = restoredPair
        assertTrue(rollbackRes.succeeded)
        assertEquals(1, safeProject.layers.size)
        assertEquals("user_bg", safeProject.layers.first().id)
        assertEquals("Ground Line", safeProject.layers.first().frames[0].elements.first().label)
        assertFalse(safeProject.layers.any { it.name == "Ninja Body" })
    }

    @Test
    fun visualContextEngine_burstPreviewRendering_keepsCacheBoundedWithoutCrash() {
        val project = newProject(frameCount = 24)
        var cacheHits = 0
        for (i in 0 until 24) {
            val (bmp, hit) = AiVisualContextEngine.getOrRenderPreview(
                project = project,
                frameIndex = i,
                revision = 1L,
                mode = ArtistViewportMode.FULL_CANVAS,
            )
            assertFalse("Returned bitmap must not be recycled", bmp.isRecycled)
            if (hit) cacheHits++
        }
        // Frame 23 should still be cached (most recent), while frame 0 was evicted & recycled (> 16 entries)
        val (recentBmp, recentHit) = AiVisualContextEngine.getOrRenderPreview(project, 23, 1L, mode = ArtistViewportMode.FULL_CANVAS)
        assertTrue("Expected most recent frame to be a cache hit", recentHit)
        assertFalse(recentBmp.isRecycled)

        val (evictedBmp, evictedHit) = AiVisualContextEngine.getOrRenderPreview(project, 0, 1L, mode = ArtistViewportMode.FULL_CANVAS)
        assertFalse("Expected oldest frame beyond MAX_CACHED_PREVIEWS=16 to be evicted", evictedHit)
        assertFalse(evictedBmp.isRecycled)
    }
}
