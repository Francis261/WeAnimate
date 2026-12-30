package com.example

import android.graphics.Color
import com.example.ai.artist.AiArtistContextManager
import com.example.ai.artist.AiArtistDefectDetector
import com.example.ai.artist.AiArtistExecutionPolicy
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.AiArtistQualityPolicy
import com.example.ai.artist.AiArtistSceneBuilder
import com.example.ai.artist.AiArtistSceneModel
import com.example.ai.artist.AiArtistWorkingMemory
import com.example.ai.artist.AiArtworkIssue
import com.example.ai.artist.AiModelCapabilities
import com.example.ai.artist.AnimationTaskManager
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.ai.artist.SceneObjectKind
import com.example.ai.artist.SceneObjectMotion
import com.example.ai.artist.director.AiAnimationPlanner
import com.example.ai.artist.director.DirectorActionKind
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.CanvasRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Deterministic regression tests for the Native AI Artist production pipeline.
 *
 * These cover the failure modes that produced "unrelated rough drawings": canvas-flooding
 * fills, backgrounds redrawn on every frame, the hard 18-call wall, prompt truncation that
 * deleted the user's request, and the missing deterministic artwork gate.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiArtistProductionPipelineTest {

    // ----------------------------------------------------------------------------------------
    // helpers
    // ----------------------------------------------------------------------------------------

    private fun task(
        request: String = "Create a bouncing ball animation",
        projectId: String = "p1",
    ) = ArtistTaskState(
        projectId = projectId,
        originalRequest = request,
        mainObjective = request,
    )

    private fun pt(x: Float, y: Float) = NormalizedPoint(x = x, y = y)

    private fun pathElement(
        label: String? = null,
        partId: String? = null,
        characterId: String? = null,
        x0: Float = 0.1f,
        y0: Float = 0.1f,
        x1: Float = 0.2f,
        y1: Float = 0.2f,
        closed: Boolean = false,
        filled: Boolean = false,
        fillColor: Long? = null,
        color: Long = 0xFF16161DL,
        creationSource: String? = null,
    ) = StrokeElement(
        points = listOf(pt(x0, y0), pt(x1, y0), pt(x1, y1), pt(x0, y1)),
        colorArgb = color,
        label = label,
        partId = partId,
        characterId = characterId,
        isClosedPath = closed,
        shapeFilled = filled,
        fillColorArgb = fillColor,
        creationSource = creationSource,
    )

    private fun projectWithBackground(frameCount: Int = 6): ProjectData {
        val bg = LayerData(
            name = "Background",
            frames = List(frameCount) { FrameData() },
        )
        return ProjectData(
            title = "Test",
            fps = 12,
            frameCount = frameCount,
            layers = listOf(bg),
        )
    }

    // ----------------------------------------------------------------------------------------
    // 1. Fills must never flood the canvas (the "flat colour field" root cause)
    // ----------------------------------------------------------------------------------------

    @Test
    fun `filled shape element keeps its geometry and does not flood the canvas`() {
        val shape = StrokeElement(
            points = listOf(pt(0.60f, 0.60f), pt(0.80f, 0.80f)),
            colorArgb = 0xFF000000L,
            shapeKind = ShapeKind.RECT,
            shapeFilled = true,
            fillColorArgb = 0xFFFF0000L,
        )
        val project = ProjectData(
            title = "Fill",
            frameCount = 1,
            layers = listOf(
                LayerData(name = "Art", frames = listOf(FrameData(elements = listOf(shape)))),
            ),
        )

        val bmp = CanvasRenderer.renderProjectFrameToBitmap(
            project = project,
            frameIndex = 0,
            width = 200,
            height = 200,
            applyCamera = false,
        )

        // The shape occupies the lower-right quadrant; the top-left corner must NOT be red.
        val corner = bmp.getPixel(10, 10)
        assertFalse(
            "A filled shape must not paint the whole canvas (got $corner)",
            Color.red(corner) > 200 && Color.green(corner) < 60 && Color.blue(corner) < 60,
        )
        // ... and the shape itself must be painted.
        val inside = bmp.getPixel(140, 140)
        assertTrue(
            "The filled shape itself must be rendered (got $inside)",
            Color.red(inside) > 200 && Color.green(inside) < 60 && Color.blue(inside) < 60,
        )
    }

    @Test
    fun `filled freehand contour still gets an outline`() {
        val filled = pathElement(closed = true, filled = true, fillColor = 0xFF00FF00L)
        val project = ProjectData(
            title = "Fill",
            frameCount = 1,
            layers = listOf(
                LayerData(name = "Art", frames = listOf(FrameData(elements = listOf(filled)))),
            ),
        )
        val bmp = CanvasRenderer.renderProjectFrameToBitmap(
            project = project,
            frameIndex = 0,
            width = 200,
            height = 200,
            applyCamera = false,
        )
        // The contour must be dark ink around the green fill, not the fill colour everywhere.
        val edge = bmp.getPixel(20, 20)
        assertFalse(
            "The outline of a filled contour must be drawn (got $edge)",
            Color.green(edge) > 200 && Color.red(edge) < 60,
        )
    }

    // ----------------------------------------------------------------------------------------
    // 2. Static background must hold the same artwork on every frame
    // ----------------------------------------------------------------------------------------

    @Test
    fun `drawing on a background layer spans every frame`() {
        val project = projectWithBackground(frameCount = 6)
        val t = task()
        val call = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Background",
            elements = listOf(
                ArtistElementSpec(
                    shape = "PATH",
                    colorHex = "#224466",
                    points = listOf(ArtistPoint(0.1f, 0.1f), ArtistPoint(0.9f, 0.1f), ArtistPoint(0.9f, 0.9f)),
                    isClosedPath = true,
                    filled = true,
                    fillHex = "#335577",
                ),
            ),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = t,
            frameIndex = 3,
            initialActiveLayerIndex = 0,
            calls = listOf(call),
        )
        val bg = outcome.updatedProject.layers.first { it.name == "Background" }
        val populated = bg.frames.count { f -> f.elements.isNotEmpty() }
        assertEquals("Background artwork must exist on every frame", 6, populated)
    }

    @Test
    fun `drawing on a character layer only affects the current frame`() {
        val project = ProjectData(
            title = "Test",
            frameCount = 6,
            layers = listOf(LayerData(name = "Hero", frames = List(6) { FrameData() })),
        )
        val call = ArtistNativeToolCall(
            tool = ArtistNativeToolKind.DRAW_ELEMENTS,
            layerName = "Hero",
            elements = listOf(
                ArtistElementSpec(
                    shape = "PATH",
                    colorHex = "#FFFFFF",
                    points = listOf(ArtistPoint(0.4f, 0.4f), ArtistPoint(0.5f, 0.5f)),
                ),
            ),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = project,
            initialTask = task(),
            frameIndex = 2,
            initialActiveLayerIndex = 0,
            calls = listOf(call),
        )
        val hero = outcome.updatedProject.layers.first { it.name == "Hero" }
        assertEquals(1, hero.frames.count { it.elements.isNotEmpty() })
    }

    // ----------------------------------------------------------------------------------------
    // 3. Scene representation and stable object identity
    // ----------------------------------------------------------------------------------------

    @Test
    fun `object identity is stable across scene rebuilds`() {
        val project = projectWithBackground()
        val first = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val second = AiArtistSceneBuilder.sync(first, project)
        assertEquals(first.objects.map { it.objectId }, second.objects.map { it.objectId })
        assertTrue(first.objects.isNotEmpty())
    }

    @Test
    fun `different layers produce different object identities`() {
        val project = ProjectData(
            title = "T",
            frameCount = 2,
            layers = listOf(
                LayerData(name = "Background", frames = List(2) { FrameData() }),
                LayerData(name = "Hero", frames = List(2) { FrameData() }),
            ),
        )
        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        assertEquals(2, scene.objects.size)
        assertNotEquals(scene.objects[0].objectId, scene.objects[1].objectId)
    }

    @Test
    fun `scene model round trips through json`() {
        val project = projectWithBackground()
        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val restored = AiArtistSceneModel.fromJson(scene.toJson())
        assertEquals(scene.objects.size, restored.objects.size)
        assertEquals(scene.objects.map { it.objectId }, restored.objects.map { it.objectId })
    }

    @Test
    fun `environment layer is classified as static background`() {
        assertEquals(
            SceneObjectMotion.STATIC,
            AiArtistQualityPolicy.classifyLayerMotion("Background", "BACKGROUND", "BACKGROUND"),
        )
        assertEquals(
            SceneObjectMotion.STATIC,
            AiArtistQualityPolicy.classifyLayerMotion("Wooden Table", "PROP", ""),
        )
        assertEquals(
            SceneObjectMotion.ANIMATED,
            AiArtistQualityPolicy.classifyLayerMotion("Hero Body", "BASE_COLOR", ""),
        )
    }

    // ----------------------------------------------------------------------------------------
    // 4. Background persistence and drift correction
    // ----------------------------------------------------------------------------------------

    @Test
    fun `background drift is detected and corrected without touching other layers`() {
        val frameCount = 4
        val bgElement = pathElement(label = "sky", x0 = 0.1f, y0 = 0.1f, x1 = 0.9f, y1 = 0.6f)
        val heroElement = pathElement(label = "hero", x0 = 0.4f, y0 = 0.4f, x1 = 0.5f, y1 = 0.9f)
        val bgFrames = List(frameCount) { f ->
            if (f == 2) {
                FrameData(elements = listOf(pathElement(label = "sky", x0 = 0.0f, y0 = 0.0f, x1 = 0.2f, y1 = 0.2f)))
            } else {
                FrameData(elements = listOf(bgElement))
            }
        }
        val project = ProjectData(
            title = "T",
            frameCount = frameCount,
            layers = listOf(
                LayerData(name = "Background", frames = bgFrames),
                LayerData(name = "Hero", frames = List(frameCount) { FrameData(elements = listOf(heroElement)) }),
            ),
        )

        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val accepted = AiArtistSceneBuilder.acceptBackground(scene, project, 0)
        assertTrue(accepted.hasAcceptedBackground)

        val drifted = AiArtistSceneBuilder.detectBackgroundDrift(accepted, project)
        assertEquals(listOf(2), drifted)

        val (restored, repaired) = AiArtistSceneBuilder.restoreAcceptedBackground(accepted, project)
        assertEquals(listOf(2), repaired)
        val restoredBg = restored.layers.first { it.name == "Background" }
        assertEquals(
            "The drifted background frame must be restored to the accepted artwork",
            AiArtistSceneBuilder.contentSignature(listOf(bgElement)),
            AiArtistSceneBuilder.contentSignature(restoredBg.frames[2].elements),
        )
        val hero = restored.layers.first { it.name == "Hero" }
        assertEquals(
            "Unrelated artwork must not be touched by the correction",
            1,
            hero.frames[2].elements.size,
        )
    }

    // ----------------------------------------------------------------------------------------
    // 5. Deterministic defect detection
    // ----------------------------------------------------------------------------------------

    @Test
    fun `floating limb is detected`() {
        val torso = pathElement(partId = "torso", characterId = "hero", x0 = 0.40f, y0 = 0.30f, x1 = 0.60f, y1 = 0.70f)
        val floatingArm = pathElement(partId = "arm_left", characterId = "hero", x0 = 0.05f, y0 = 0.05f, x1 = 0.15f, y1 = 0.20f)
        val project = ProjectData(
            title = "T",
            frameCount = 1,
            layers = listOf(
                LayerData(name = "Hero", frames = listOf(FrameData(elements = listOf(torso, floatingArm)))),
            ),
        )
        val issues = AiArtistDefectDetector.detectFloatingLimbs(project, 0)
        assertTrue("A disconnected arm must be reported", issues.isNotEmpty())
        assertTrue(issues.any { it.component.contains("arm_left") })
    }

    @Test
    fun `connected limb is not reported`() {
        val torso = pathElement(partId = "torso", characterId = "hero", x0 = 0.40f, y0 = 0.30f, x1 = 0.60f, y1 = 0.70f)
        val arm = pathElement(partId = "arm_left", characterId = "hero", x0 = 0.42f, y0 = 0.35f, x1 = 0.38f, y1 = 0.50f)
        val project = ProjectData(
            title = "T",
            frameCount = 1,
            layers = listOf(
                LayerData(name = "Hero", frames = listOf(FrameData(elements = listOf(torso, arm)))),
            ),
        )
        assertTrue(AiArtistDefectDetector.detectFloatingLimbs(project, 0).isEmpty())
    }

    @Test
    fun `unfilled region leftover guide and duplicate object are detected`() {
        val project = ProjectData(
            title = "T",
            frameCount = 1,
            layers = listOf(
                LayerData(
                    name = "Hero",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                pathElement(label = "body", closed = true),
                                pathElement(label = "guide", creationSource = "construction_guide"),
                                pathElement(label = "body", x0 = 0.7f, y0 = 0.7f, x1 = 0.8f, y1 = 0.8f),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertTrue(AiArtistDefectDetector.detectUnfilledRegions(project, 0).isNotEmpty())
        assertTrue(AiArtistDefectDetector.detectConstructionGuides(project, 0).isNotEmpty())
        assertTrue(AiArtistDefectDetector.detectDuplicateObjects(project, 0).isNotEmpty())
    }

    @Test
    fun `empty frame is reported as critical`() {
        val project = ProjectData(
            title = "T",
            frameCount = 2,
            layers = listOf(LayerData(name = "Hero", frames = List(2) { FrameData() })),
        )
        val issues = AiArtistDefectDetector.detectEmptyFrame(project, 1)
        assertEquals(1, issues.size)
        assertEquals(AiArtworkIssue.SOURCE_DETERMINISTIC, issues.first().source)
    }

    // ----------------------------------------------------------------------------------------
    // 6. Keyframe planning and animation trajectory
    // ----------------------------------------------------------------------------------------

    @Test
    fun `walk cycle produces contact passing and up poses`() {
        val poses = AiAnimationPlanner.buildPoseSequence(DirectorActionKind.WALK, 12, "Hero")
        assertEquals(12, poses.size)
        assertTrue(poses.any { it.phase.name.contains("CONTACT") })
        assertTrue(poses.any { it.phase.name == "PASSING" })
        assertTrue(poses.any { it.phase.name == "UP" })
        assertTrue("Some poses must be keyframes", poses.any { it.isKeyframe })
    }

    @Test
    fun `attack sequence covers anticipation strike impact follow through and recovery`() {
        val poses = AiAnimationPlanner.buildPoseSequence(DirectorActionKind.ATTACK, 5, "Hero")
        val phases = poses.map { it.phase.name }.toSet()
        assertTrue(phases.contains("ANTICIPATION"))
        assertTrue(phases.contains("STRIKE"))
        assertTrue(phases.contains("IMPACT"))
        assertTrue(phases.contains("FOLLOW_THROUGH"))
        assertTrue(phases.contains("RECOVERY"))
    }

    // ----------------------------------------------------------------------------------------
    // 7. Renewable execution: the 18-call wall must not exist
    // ----------------------------------------------------------------------------------------

    @Test
    fun `execution continues well beyond eighteen model calls`() {
        var t = task()
        var batches = 0
        repeat(40) {
            val decision = AiArtistExecutionPolicy.evaluate(t)
            assertTrue("The task must not be blocked at call ${t.totalModelCalls}", decision.shouldContinue)
            assertFalse("A normal run must not be a blocking condition", decision.isBlocked)
            t = t.copy(totalModelCalls = t.totalModelCalls + 1, batchCallCount = t.batchCallCount + 1)
            if (AiArtistExecutionPolicy.evaluate(t).shouldStartNewBatch) {
                t = AiArtistExecutionPolicy.startNextBatch(t)
                batches++
            }
        }
        assertTrue("The run must have crossed several batches", batches >= 3)
        assertTrue(t.totalModelCalls >= 40)
        assertEquals(batches, t.executionBatch)
    }

    @Test
    fun `batch boundary resets the per batch counter and increments the batch`() {
        val t = task().copy(batchCallCount = 12)
        val decision = AiArtistExecutionPolicy.evaluate(t)
        assertTrue(decision.shouldStartNewBatch)
        val next = AiArtistExecutionPolicy.startNextBatch(t)
        assertEquals(1, next.executionBatch)
        assertEquals(0, next.batchCallCount)
    }

    @Test
    fun `repeated no progress batches become a genuine blocking condition`() {
        var t = task().copy(noProgressBatches = 3)
        val decision = AiArtistExecutionPolicy.evaluate(t)
        assertTrue(decision.isBlocked)
        assertFalse(decision.shouldContinue)
        assertNotNull(decision.blockedReason)
    }

    @Test
    fun `safety ceiling blocks only at the configured call limit`() {
        val t = task().copy(totalModelCalls = 240, maxTotalModelCalls = 240)
        assertTrue(AiArtistExecutionPolicy.evaluate(t).isBlocked)
        assertFalse(AiArtistExecutionPolicy.evaluate(t.copy(totalModelCalls = 239)).isBlocked)
    }

    // ----------------------------------------------------------------------------------------
    // 8. Context budgeting and compaction
    // ----------------------------------------------------------------------------------------

    @Test
    fun `context budget uses provider metadata when available`() {
        val withMetadata = AiModelCapabilities(
            providerName = "p",
            modelLabel = "m",
            contextWindowTokens = 1_000_000,
            maxOutputTokens = 16_000,
        )
        val budget = AiArtistContextManager.budgetFor(withMetadata)
        assertEquals(1_000_000, budget.contextWindowTokens)
        assertEquals("provider_metadata", budget.source)
    }

    @Test
    fun `context budget falls back to the configurable default`() {
        val noMetadata = AiModelCapabilities(providerName = "p", modelLabel = "m", contextWindowTokens = 0)
        val budget = AiArtistContextManager.budgetFor(noMetadata)
        assertEquals(AiArtistContextManager.DEFAULT_FALLBACK_CONTEXT_TOKENS, budget.contextWindowTokens)
        assertEquals("fallback", budget.source)
    }

    @Test
    fun `context limit error is distinguished from an ordinary bad request`() {
        assertTrue(
            AiArtistContextManager.isContextLimitError(
                IllegalStateException("Request payload size exceeds the maximum context length of 250000 tokens"),
            ),
        )
        assertTrue(
            AiArtistContextManager.isContextLimitError(
                IllegalStateException("input is too long"),
            ),
        )
        assertFalse(
            "An ordinary HTTP 400 must not be treated as a context-limit error",
            AiArtistContextManager.isContextLimitError(IllegalStateException("400 Bad Request")),
        )
        assertFalse(
            AiArtistContextManager.isContextLimitError(IllegalStateException("Invalid JSON payload")),
        )
        assertFalse(AiArtistContextManager.isContextLimitError(null))
    }

    @Test
    fun `compaction keeps the original request and the layer registry`() {
        val manyLayers = (0 until 140).associate { idx ->
            "layer_$idx" to com.example.ai.artist.LayerRegistryEntry(
                layerId = "id_$idx",
                name = "Layer $idx",
                purpose = "BASE_COLOR",
                orderIndex = idx,
                frameStart = 0,
                frameEnd = 11,
            )
        }
        val t = task(request = "Create a 12 frame walk cycle of an anime hero in a park")
            .copy(
                layerEntries = manyLayers,
                decisions = List(50) { "decision $it" },
                identifiedIssues = List(30) { "issue $it" },
            )
        val budget = AiArtistContextManager.budgetFor(AiModelCapabilities(providerName = "p", modelLabel = "m", contextWindowTokens = 0))
        val (summary, assembly) = AiArtistWorkingMemory.buildCompactSummary(
            state = t,
            budget = budget,
            tokenTarget = 1_500,
        )
        assertTrue("The original request must survive compaction", summary.contains("12 frame walk cycle"))
        assertTrue("The layer registry must survive compaction", summary.contains("LAYER_REGISTRY"))
        assertTrue("Compaction must be reported honestly", assembly.wasCompacted)
        assertTrue(
            "The assembled prompt must respect the budget (${summary.length} chars)",
            summary.length <= (1_500 * AiArtistContextManager.CHARS_PER_TOKEN).toInt() + 600,
        )
    }

    @Test
    fun `context estimate is reported for the progress display`() {
        val t = task()
        val budget = AiArtistContextManager.budgetFor(AiModelCapabilities(providerName = "p", modelLabel = "m", contextWindowTokens = 0))
        val (_, assembly) = AiArtistWorkingMemory.buildCompactSummary(t, budget)
        assertTrue(assembly.estimatedTokens > 0)
    }

    // ----------------------------------------------------------------------------------------
    // 9. Checkpoint / interruption restoration
    // ----------------------------------------------------------------------------------------

    @Test
    fun `task state survives persistence including scene and batch counters`() {
        val project = projectWithBackground()
        val scene = AiArtistSceneBuilder.sync(AiArtistSceneModel(), project)
        val t = task().copy(
            sceneModel = scene,
            executionBatch = 3,
            totalModelCalls = 37,
            batchCallCount = 5,
            contextCompactionCount = 2,
            contextEstimateTokens = 1234,
            maxTotalModelCalls = 240,
        )
        val restored = AiArtistWorkingMemory.fromJson(AiArtistWorkingMemory.toJson(t))
        assertEquals(3, restored.executionBatch)
        assertEquals(37, restored.totalModelCalls)
        assertEquals(5, restored.batchCallCount)
        assertEquals(2, restored.contextCompactionCount)
        assertEquals(1234, restored.contextEstimateTokens)
        assertEquals(scene.objects.size, restored.sceneModel.objects.size)
        assertEquals(t.originalRequest, restored.originalRequest)
    }

    @Test
    fun `legacy task json without new fields still loads`() {
        val legacy = """{"taskId":"x","originalRequest":"old","mainObjective":"old"}"""
        val restored = AiArtistWorkingMemory.fromJson(legacy)
        assertEquals("old", restored.originalRequest)
        assertEquals(0, restored.executionBatch)
        assertTrue(restored.sceneModel.objects.isEmpty())
    }

    // ----------------------------------------------------------------------------------------
    // 10. User edits during execution are reconciled, not overwritten
    // ----------------------------------------------------------------------------------------

    @Test
    fun `reconciliation reports a layer the user deleted`() {
        val project = projectWithBackground(frameCount = 3)
        val layerId = project.layers.first().id
        val t = task().copy(
            projectId = project.id,
            layerEntries = mapOf(
                layerId to com.example.ai.artist.LayerRegistryEntry(
                    layerId = layerId,
                    name = "Background",
                    purpose = "BACKGROUND",
                    orderIndex = 0,
                    frameStart = 0,
                    frameEnd = 2,
                ),
            ),
        )
        val withoutLayer = project.copy(layers = emptyList())
        val (reconciled, report) = AnimationTaskManager.reconcile(t, withoutLayer, 0L)
        assertTrue(
            "Deleting a layer during execution must be detected (report=$report)",
            report.missingLayerIds.contains(layerId) || report.renamedLayers.isNotEmpty(),
        )
        assertNotNull(reconciled)
    }

    // ----------------------------------------------------------------------------------------
    // 11. Coordinate space handling
    // ----------------------------------------------------------------------------------------

    @Test
    fun `coordinate space detection handles normalized percentage and pixel answers`() {
        val normalized = AiArtistNativeToolExecutor.detectCoordinateScale(
            listOf(ArtistPoint(0.1f, 0.2f), ArtistPoint(0.8f, 0.9f)),
        )
        assertEquals(1.0, normalized.first.toDouble(), 0.0001)

        val percent = AiArtistNativeToolExecutor.detectCoordinateScale(
            listOf(ArtistPoint(10f, 20f), ArtistPoint(80f, 90f)),
        )
        assertEquals(0.01, percent.first.toDouble(), 0.0001)

        val pixels = AiArtistNativeToolExecutor.detectCoordinateScale(
            listOf(ArtistPoint(100f, 200f), ArtistPoint(800f, 900f)),
        )
        assertEquals((1.0 / AiArtistNativeToolExecutor.ASSUMED_PIXEL_CANVAS_SIZE), pixels.first.toDouble(), 0.0001)
    }

    @Test
    fun `pixel space coordinates land on the canvas instead of collapsing to a corner`() {
        val element = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "PATH",
                colorHex = "#FFFFFF",
                points = listOf(
                    ArtistPoint(200f, 200f),
                    ArtistPoint(700f, 200f),
                    ArtistPoint(700f, 700f),
                ),
                isClosedPath = true,
            ),
        )
        assertNotNull(element)
        val pts = element!!.points
        assertTrue("Points must stay inside the canvas", pts.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(
            "The drawing must not collapse into the bottom-right corner",
            pts.maxOf { it.x } > 0.3f && pts.maxOf { it.y } > 0.3f,
        )
    }
}